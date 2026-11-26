package lightborn;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

/** Discover existing tunnels from where they leave the ordinary home plug, including in pre-existing saves. */
final class HomeMine {
    private static final int CELL_LIMIT = 32768;
    private static final int SCAN_PER_TICK = 2048;
    private static final int ENCLOSURE_REACH = 6;

    private final ServerLevel level;
    private final BlockPos home;
    private final int radius;
    private final int floor;
    private final int roof;
    private final ArrayDeque<BlockPos> frontier = new ArrayDeque<>();
    private final Set<BlockPos> queued = new HashSet<>();
    private final Set<BlockPos> passage = new HashSet<>();
    private final Set<BlockPos> shell = new HashSet<>();
    private final Map<Long, Integer> surfaces = new HashMap<>();

    HomeMine(ServerLevel level, BlockPos home, int radius, int floor, int roof) {
        this.level = level;
        this.home = home;
        this.radius = radius;
        this.floor = floor;
        this.roof = roof;
        for (int x = -radius; x <= radius; x++)
            for (int z = -radius; z <= radius; z++) {
                var base = new BlockPos(home.getX() + x, floor, home.getZ() + z);
                if (!inPlug(base)) continue;
                if (passable(base)) enqueue(base.below());
                for (var side : Direction.Plane.HORIZONTAL) {
                    if (inPlug(base.relative(side))) continue;
                    for (int y = floor; y < home.getY() - 1; y++) {
                        var edge = new BlockPos(base.getX(), y, base.getZ());
                        if (passable(edge)) enqueue(edge.relative(side));
                    }
                }
            }
    }

    static boolean inFootprint(BlockPos home, int radius, BlockPos pos) {
        int dx = pos.getX() - home.getX(), dz = pos.getZ() - home.getZ();
        return Math.abs(dx) <= radius && Math.abs(dz) <= radius && dx * dx + dz * dz <= (radius + .5) * (radius + .5);
    }

    private boolean inPlug(BlockPos pos) {
        return pos.getY() >= floor && pos.getY() <= roof && inFootprint(home, radius, pos);
    }

    private void enqueue(BlockPos pos) {
        if (pos.getY() >= level.getMinY()
                && pos.getY() < home.getY() - 1
                && !inPlug(pos)
                && level.getWorldBorder().isWithinBounds(pos)
                && queued.add(pos)) frontier.add(pos);
    }

    private boolean passable(BlockPos pos) {
        var state = level.getBlockState(pos);
        if (state.is(Blocks.CAVE_AIR) || !state.getFluidState().isEmpty()) return false;
        return state.isAir()
                || state.is(Blocks.LADDER)
                || state.is(BlockTags.STAIRS)
                || state.is(BlockTags.DOORS)
                || state.is(BlockTags.TRAPDOORS)
                || state.getCollisionShape(level, pos).isEmpty();
    }

    private int surface(BlockPos pos) {
        long column = ChunkPos.pack(pos.getX(), pos.getZ());
        return surfaces.computeIfAbsent(
                column, key -> level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos.getX(), pos.getZ()));
    }

    /** Keep boundary blocks around the shaft so torches, rails, ladders and their supports arrive together. */
    boolean advance(HomeMove.Chunks chunks) {
        int steps = Math.min(frontier.size(), SCAN_PER_TICK);
        for (int i = 0; i < steps && !tooLarge(); i++) {
            var pos = frontier.removeFirst();
            if (!chunks.ready(pos)) {
                frontier.addLast(pos);
                continue;
            }
            var state = level.getBlockState(pos);
            if (!passable(pos)) {
                if (state.getDestroySpeed(level, pos) >= 0
                        && !state.is(Blocks.CAVE_AIR)
                        && surface(pos) > pos.getY() + 2) shell.add(pos);
                continue;
            }
            // Geometry probes on either side of a chunk seam must see the surrounding rock.
            if (!chunks.around(pos.getX(), pos.getZ(), ENCLOSURE_REACH)) {
                frontier.addLast(pos);
                continue;
            }
            if (!supported(pos)) continue;
            passage.add(pos);
            for (var face : Direction.values()) enqueue(pos.relative(face));
        }
        return frontier.isEmpty();
    }

    // An open drop below a raised platform is outdoors. A cut shaft has opposing walls, and a horizontal
    // tunnel has either opposing walls or a floor and roof.
    private boolean supported(BlockPos pos) {
        return (surface(pos) > pos.getY() + 2 && wall(pos, Direction.DOWN) && wall(pos, Direction.UP))
                || (wall(pos, Direction.NORTH) && wall(pos, Direction.SOUTH))
                || (wall(pos, Direction.WEST) && wall(pos, Direction.EAST));
    }

    private boolean wall(BlockPos pos, Direction direction) {
        for (int i = 1; i <= ENCLOSURE_REACH; i++) {
            var probe = pos.relative(direction, i);
            if (probe.getY() < level.getMinY() || probe.getY() > level.getMaxY()) return false;
            if (level.getBlockState(probe).isSolid()) return true;
        }
        return false;
    }

    boolean tooLarge() {
        return queued.size() > CELL_LIMIT;
    }

    Set<BlockPos> passage() {
        return passage;
    }

    List<BlockPos> cells() {
        var all = new ArrayList<BlockPos>(passage.size() + shell.size());
        all.addAll(passage);
        // Only include walls once an actual passage has been found.
        for (var pos : shell)
            for (var face : Direction.values())
                if (passage.contains(pos.relative(face))) {
                    all.add(pos);
                    break;
                }
        all.sort(Comparator.comparingInt(BlockPos::getY));
        return all;
    }
}
