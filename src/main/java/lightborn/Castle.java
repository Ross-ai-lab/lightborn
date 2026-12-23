package lightborn;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.Vec3;

/**
 * The ground a {@link Siege} is played on, built block by block from the chosen {@link CastleMap}: the ruined castle at
 * night (owner, 2026-12-22: in a flat world, walled so nobody gets out) here, the other places in {@link CastleThemes}. The whole inside is one terrace six blocks up, where the player walks
 * and builds; the monsters' three lanes and the crystal's court are cut into it like canyons, so no monster has any way
 * to go but its lane. North is -z; a lane's floor is y 0 and the terrace is y {@link #TOP}.
 */
final class Castle {
    private Castle() {}

    static final int HALF = 48, WALL = 45, TOP = 6, WIDE = 4, COURT = 12;
    /** Where players arrive, looking north over the crystal, on every map. */
    static final BlockPos BASE = new BlockPos(0, TOP, 41);
    /** Where the three spells to choose from float. */
    static final Vec3[] ALTARS = {new Vec3(-4.5, TOP, 37.5), new Vec3(-6.5, TOP, 40.5), new Vec3(-4.5, TOP, 43.5)};
    /** What {@link #floor} says where there is no ground at all, between the Sky Islands. */
    static final int VOID = -30;

    /** The map that stands now. */
    static CastleMap map = CastleMap.CASTLE;

    /** Where the crystal stands. */
    static Vec3 crystal() {
        return map.crystal;
    }

    static List<BlockPos> chests() {
        return map.chests;
    }

    static List<CastleMap.Lane> lanes() {
        return map.lanes;
    }

    // ---------------------------------------------------------------- shape

    static boolean inLane(int x, int z) {
        for (var lane : map.lanes)
            for (int i = 0; i + 1 < lane.corners(); i++) {
                int ax = lane.at[i * 2], az = lane.at[i * 2 + 1], bx = lane.at[i * 2 + 2], bz = lane.at[i * 2 + 3];
                if (x >= Math.min(ax, bx) - WIDE
                        && x <= Math.max(ax, bx) + WIDE
                        && z >= Math.min(az, bz) - WIDE
                        && z <= Math.max(az, bz) + WIDE
                        && Math.max(Math.abs(x), Math.abs(z)) <= HALF) return true;
            }
        return false;
    }

    static boolean inCourt(int x, int z) {
        double dx = x, dz = z - map.crystalZ();
        return dx * dx + dz * dz <= (COURT + .5) * (COURT + .5);
    }

    /** How high you stand on a column: a lane's floor 0, a stair 1 to 6, the terrace 6, or {@link #VOID}. */
    static int floor(int x, int z) {
        for (var f : map.flights) if (f.step(x, z) >= 0) return f.step(x, z) + 1;
        if (inLane(x, z) || inCourt(x, z)) return 0;
        return map == CastleMap.SKY && !CastleThemes.island(x, z) ? VOID : TOP;
    }

    /** How far a column lies outside the nearest road or the court; 0 on them. */
    static double off(int x, int z) {
        double least = Math.max(0, Math.hypot(x - map.crystalX(), z - map.crystalZ()) - COURT);
        for (var lane : map.lanes)
            for (int i = 0; i + 1 < lane.corners(); i++) {
                int dx = Math.max(
                        0,
                        Math.max(
                                Math.min(lane.x(i), lane.x(i + 1)) - WIDE - x,
                                x - Math.max(lane.x(i), lane.x(i + 1)) - WIDE));
                int dz = Math.max(
                        0,
                        Math.max(
                                Math.min(lane.z(i), lane.z(i + 1)) - WIDE - z,
                                z - Math.max(lane.z(i), lane.z(i + 1)) - WIDE));
                least = Math.min(least, Math.hypot(dx, dz));
            }
        return least;
    }

    /** A straight stretch of lane clear of its corners, the gate and the court: the way down it and its middle there. */
    record Run(Direction way, BlockPos middle) {}

    static Run run(int x, int z) {
        if (inCourt(x, z)) return null;
        for (var lane : map.lanes)
            for (int i = 0; i + 1 < lane.corners(); i++) {
                int ax = lane.at[i * 2], az = lane.at[i * 2 + 1], bx = lane.at[i * 2 + 2], bz = lane.at[i * 2 + 3];
                int dx = Integer.signum(bx - ax), dz = Integer.signum(bz - az);
                int along = (x - ax) * dx + (z - az) * dz, len = Math.abs(bx - ax) + Math.abs(bz - az);
                int off = Math.abs((x - ax) * dz - (z - az) * dx);
                int clear = i == 0 ? 9 : WIDE + 2;
                if (off > WIDE || along < clear || along > len - WIDE - 2) continue;
                return new Run(
                        Direction.getNearest(dx, 0, dz, Direction.NORTH),
                        new BlockPos(ax + dx * along, 0, az + dz * along));
            }
        return null;
    }

    /** The point of a lane's middle line nearest to a place. */
    static Vec3 nearest(CastleMap.Lane lane, Vec3 to) {
        Vec3 best = null;
        double least = Double.MAX_VALUE;
        for (int i = 0; i + 1 < lane.corners(); i++) {
            Vec3 a = lane.corner(i), way = lane.corner(i + 1).subtract(a);
            double k = Math.clamp(to.subtract(a).multiply(1, 0, 1).dot(way) / way.lengthSqr(), 0, 1);
            Vec3 p = a.add(way.scale(k));
            double d = Math.hypot(p.x - to.x, p.z - to.z);
            if (d >= least) continue;
            least = d;
            best = p;
        }
        return best;
    }

    static boolean inside(double x, double z) {
        return Math.abs(x - .5) < WALL && Math.abs(z - .5) < WALL;
    }

    // ---------------------------------------------------------------- chance

    static double noise(int x, int y, int z) {
        long h = x * 73428767L ^ y * 912931L ^ z * 42317861L;
        h = (h ^ (h >>> 13)) * 1274126177L;
        return ((h ^ (h >>> 16)) & 0xFFFFFF) / (double) 0x1000000;
    }

    /** Slow patches a few blocks wide, 0 to 1. */
    static double patch(int x, int y, int z, int size) {
        double fx = Math.floorMod(x, size) / (double) size, fz = Math.floorMod(z, size) / (double) size;
        int cx = Math.floorDiv(x, size), cz = Math.floorDiv(z, size), cy = Math.floorDiv(y, size);
        double a = noise(cx, cy, cz),
                b = noise(cx + 1, cy, cz),
                c = noise(cx, cy, cz + 1),
                d = noise(cx + 1, cy, cz + 1);
        return (a + (b - a) * fx) * (1 - fz) + (c + (d - c) * fx) * fz;
    }

    // ---------------------------------------------------------------- building

    static ServerLevel level;
    /** Walls, fences, panes and stairs that must take their shape from their neighbours, once all stand. */
    private static final Set<BlockPos> JOIN = new HashSet<>();

    static void set(int x, int y, int z, BlockState s) {
        var at = new BlockPos(x, y, z);
        if (level.getBlockState(at) != s)
            level.setBlock(at, s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SKIP_ON_PLACE);
    }

    static void set(int x, int y, int z, Block b) {
        set(x, y, z, b.defaultBlockState());
    }

    static void join(int x, int y, int z, Block b) {
        set(x, y, z, b);
        JOIN.add(new BlockPos(x, y, z));
    }

    /** A block by its full name: 26.3 keeps no field for each colour. */
    static Block dyed(String name) {
        return BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(name));
    }

    static BlockState stairs(Block b, Direction up, boolean flipped) {
        return b.defaultBlockState()
                .setValue(StairBlock.FACING, up)
                .setValue(StairBlock.HALF, flipped ? Half.TOP : Half.BOTTOM);
    }

    static BlockState slab(Block b, boolean top) {
        return b.defaultBlockState().setValue(SlabBlock.TYPE, top ? SlabType.TOP : SlabType.BOTTOM);
    }

    static BlockState leaves(Block b) {
        return b.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
    }

    static BlockState hanging(Block lantern) {
        return lantern.defaultBlockState().setValue(LanternBlock.HANGING, true);
    }

    /** Old masonry: dark and sound at the foot, weathered bricks above, moss where the damp sits. */
    static Block masonry(int x, int y, int z) {
        if (map != CastleMap.CASTLE) return CastleThemes.rock(x, y, z);
        double n = noise(x, y, z), damp = patch(x, y, z, 7);
        if (y <= 0)
            return n < .7 ? Blocks.DEEPSLATE_BRICKS : n < .9 ? Blocks.CRACKED_DEEPSLATE_BRICKS : Blocks.DEEPSLATE_TILES;
        if (damp > .62)
            return n < .5 ? Blocks.MOSSY_STONE_BRICKS : n < .7 ? Blocks.MOSSY_COBBLESTONE : Blocks.STONE_BRICKS;
        if (damp < .3) return n < .4 ? Blocks.CRACKED_STONE_BRICKS : n < .55 ? Blocks.ANDESITE : Blocks.STONE_BRICKS;
        return n < .74
                ? Blocks.STONE_BRICKS
                : n < .86 ? Blocks.CRACKED_STONE_BRICKS : n < .94 ? Blocks.TUFF_BRICKS : Blocks.STONE;
    }

    /** The trodden road the monsters come along. */
    private static Block road(int x, int z) {
        if (map != CastleMap.CASTLE) return CastleThemes.road(x, z);
        double n = noise(x, -1, z), p = patch(x, -1, z, 6);
        if (p > .66) return n < .5 ? Blocks.COARSE_DIRT : n < .8 ? Blocks.PACKED_MUD : Blocks.GRAVEL;
        if (p < .3) return n < .5 ? Blocks.COBBLESTONE : n < .8 ? Blocks.MOSSY_COBBLESTONE : Blocks.GRAVEL;
        return n < .42
                ? Blocks.STONE_BRICKS
                : n < .66 ? Blocks.COBBLESTONE : n < .84 ? Blocks.CRACKED_STONE_BRICKS : Blocks.ANDESITE;
    }

    static void build(ServerLevel in, CastleMap wanted) {
        level = in;
        map = wanted;
        look = Look.of(wanted);
        JOIN.clear();
        CastleThemes.below();
        if (map == CastleMap.SKY) CastleThemes.sky();
        else ground();
        court();
        flights();
        if (map == CastleMap.CASTLE) walls();
        else CastleThemes.bounds();
        for (var lane : map.lanes) gate(lane);
        if (map == CastleMap.CASTLE) {
            for (int sx = -1; sx <= 1; sx += 2) for (int sz = -1; sz <= 1; sz += 2) tower(sx * 43, sz * 43, 6, 22);
            keep();
        } else CastleThemes.back();
        map.bridges.forEach(Castle::bridge);
        edges();
        if (map == CastleMap.CASTLE) garden();
        else CastleThemes.garden();
        base();
        for (var at : JOIN) {
            var now = level.getBlockState(at);
            var shaped = Block.updateFromNeighbourShapes(now, level, at);
            if (shaped != now) level.setBlock(at, shaped, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        JOIN.clear();
        level = null;
    }

    /** What the parts every map has are made of. */
    private record Look(
            Block stairs,
            Block worn,
            Block slab,
            Block rail,
            Block post,
            Block lamp,
            Block hung,
            Block pillar,
            Block mark,
            Block inlay,
            Block court,
            Block court2,
            Block tileA,
            Block tileB,
            Block torch) {
        static Look of(CastleMap map) {
            return switch (map) {
                case CASTLE ->
                    new Look(
                            Blocks.STONE_BRICK_STAIRS,
                            Blocks.MOSSY_STONE_BRICK_STAIRS,
                            Blocks.POLISHED_DEEPSLATE_SLAB,
                            Blocks.STONE_BRICK_WALL,
                            Blocks.DEEPSLATE_BRICK_WALL,
                            Blocks.LANTERN,
                            Blocks.LANTERN,
                            Blocks.POLISHED_DEEPSLATE,
                            Blocks.CHISELED_STONE_BRICKS,
                            Blocks.CALCITE,
                            Blocks.TUFF_BRICKS,
                            Blocks.CHISELED_TUFF_BRICKS,
                            Blocks.DEEPSLATE_TILES,
                            Blocks.POLISHED_TUFF,
                            Blocks.WALL_TORCH);
                case CAVE ->
                    new Look(
                            Blocks.TUFF_BRICK_STAIRS,
                            Blocks.TUFF_STAIRS,
                            Blocks.POLISHED_TUFF_SLAB,
                            Blocks.TUFF_BRICK_WALL,
                            Blocks.TUFF_WALL,
                            Blocks.SOUL_LANTERN,
                            Blocks.SOUL_LANTERN,
                            Blocks.SMOOTH_BASALT,
                            Blocks.AMETHYST_BLOCK,
                            Blocks.AMETHYST_BLOCK,
                            Blocks.POLISHED_TUFF,
                            Blocks.CALCITE,
                            Blocks.POLISHED_TUFF,
                            Blocks.SMOOTH_BASALT,
                            Blocks.SOUL_WALL_TORCH);
                case SKY ->
                    new Look(
                            Blocks.QUARTZ_STAIRS,
                            Blocks.SMOOTH_QUARTZ_STAIRS,
                            Blocks.SMOOTH_QUARTZ_SLAB,
                            Blocks.DIORITE_WALL,
                            Blocks.DIORITE_WALL,
                            Blocks.LANTERN,
                            Blocks.LANTERN,
                            Blocks.QUARTZ_PILLAR,
                            Blocks.CHISELED_QUARTZ_BLOCK,
                            Blocks.GOLD_BLOCK,
                            Blocks.QUARTZ_BRICKS,
                            Blocks.CHISELED_QUARTZ_BLOCK,
                            Blocks.QUARTZ_BRICKS,
                            dyed("light_blue_glazed_terracotta"),
                            Blocks.WALL_TORCH);
                case SEA ->
                    new Look(
                            Blocks.PRISMARINE_BRICK_STAIRS,
                            Blocks.PRISMARINE_STAIRS,
                            Blocks.DARK_PRISMARINE_SLAB,
                            Blocks.PRISMARINE_WALL,
                            Blocks.PRISMARINE_WALL,
                            Blocks.SEA_LANTERN,
                            Blocks.SOUL_LANTERN,
                            Blocks.BONE_BLOCK,
                            Blocks.DARK_PRISMARINE,
                            Blocks.SEA_LANTERN,
                            Blocks.PRISMARINE_BRICKS,
                            Blocks.DARK_PRISMARINE,
                            Blocks.PRISMARINE_BRICKS,
                            Blocks.SMOOTH_SANDSTONE,
                            Blocks.SOUL_WALL_TORCH);
            };
        }
    }

    private static Look look;

    /** Clears the air and lays the terrace, the lanes cut into it. */
    private static void ground() {
        for (int x = -56; x <= 56; x++)
            for (int z = -56; z <= 56; z++) {
                boolean in = Math.max(Math.abs(x), Math.abs(z)) <= HALF;
                int floor = in ? floor(x, z) : 0;
                if (!in) {
                    for (int y = 0; y < 46; y++) set(x, y, z, Blocks.AIR);
                    continue;
                }
                set(x, -1, z, floor == 0 ? road(x, z) : Blocks.DEEPSLATE);
                // What the walls or a cave's roof fill afterwards is left to them: laid once, not twice.
                boolean wall = map == CastleMap.CASTLE && Math.max(Math.abs(x), Math.abs(z)) >= WALL;
                for (int y = wall ? 16 : 0, end = CastleThemes.clear(x, z); y < end; y++) {
                    if (y >= floor) set(x, y, z, Blocks.AIR);
                    else if (floor == TOP && y == TOP - 1) set(x, y, z, turf(x, z));
                    else set(x, y, z, masonry(x, y, z));
                }
            }
    }

    static boolean besideDrop(int x, int z) {
        for (var d : Direction.Plane.HORIZONTAL) if (floor(x + d.getStepX(), z + d.getStepZ()) < TOP) return true;
        return false;
    }

    private static Block turf(int x, int z) {
        if (map != CastleMap.CASTLE) return CastleThemes.turf(x, z);
        double n = noise(x, 5, z), p = patch(x, 5, z, 9);
        if (besideDrop(x, z))
            return n < .6 ? Blocks.POLISHED_ANDESITE : n < .85 ? Blocks.STONE_BRICKS : Blocks.CRACKED_STONE_BRICKS;
        if (p > .68) return n < .6 ? Blocks.MOSS_BLOCK : Blocks.GRASS_BLOCK;
        if (p < .24) return n < .5 ? Blocks.COARSE_DIRT : n < .75 ? Blocks.PODZOL : Blocks.GRASS_BLOCK;
        return n < .93 ? Blocks.GRASS_BLOCK : Blocks.MOSSY_COBBLESTONE;
    }

    /** The crystal's court: a paved round with its dais, and the ribs of the dome that once stood over it. */
    private static void court() {
        int cx = map.crystalX(), cz = map.crystalZ();
        for (int x = -COURT - 1; x <= COURT + 1; x++)
            for (int z = -COURT - 1; z <= COURT + 1; z++) {
                if (!inCourt(cx + x, cz + z)) continue;
                int ring = (int) Math.round(Math.hypot(x, z));
                boolean spoke = Math.abs(Math.sin(Math.atan2(z, x) * 4)) < .16;
                Block b = ring == 4 || ring == 11
                        ? look.pillar
                        : ring == 8
                                ? look.inlay
                                : spoke
                                        ? (ring % 3 == 0 ? Blocks.AMETHYST_BLOCK : look.inlay)
                                        : noise(cx + x, 0, cz + z) < .82 ? look.court : look.court2;
                set(cx + x, -1, cz + z, b);
            }
        // The dais: a step all round, light under the crystal.
        for (int x = -3; x <= 3; x++)
            for (int z = -3; z <= 3; z++) {
                int far = Math.max(Math.abs(x), Math.abs(z));
                if (Math.abs(x) + Math.abs(z) > 5) continue;
                if (far == 3 || Math.abs(x) + Math.abs(z) == 5) set(cx + x, 0, cz + z, slab(look.slab, false));
                else
                    set(
                            cx + x,
                            0,
                            cz + z,
                            far == 0 ? Blocks.SEA_LANTERN : far == 1 ? Blocks.AMETHYST_BLOCK : look.pillar);
            }
        for (int i = 0; i < 8; i++) {
            // Two columns in each corner, clear of the four ways in.
            double a = Math.toRadians(90 * (i / 2) + (i % 2 == 0 ? 36 : 54));
            int x = cx + (int) Math.round(Math.cos(a) * 11), z = cz + (int) Math.round(Math.sin(a) * 11);
            if (map == CastleMap.CAVE) {
                CastleThemes.crystal(x, 0, z, Math.cos(a) * .35, Math.sin(a) * .35, 8 + i * 5 % 5, 1);
                continue;
            }
            int tall = 7 + i * 5 % 4;
            for (int y = 0; y < tall; y++) set(x, y, z, y % 4 == 3 ? look.mark : look.pillar);
            // Its rib curves in toward the crystal and breaks off, some sooner than others.
            double reach = map == CastleMap.CASTLE ? new double[] {.72, .4, .95, .55, .3, .85, .62, .45}[i] : .8;
            for (double k = 0; k <= reach; k += .03) {
                double bend = k * Math.PI / 2;
                double r = 11 * Math.cos(bend), y = tall + 9 * Math.sin(bend);
                int bx = cx + (int) Math.round(Math.cos(a) * r), bz = cz + (int) Math.round(Math.sin(a) * r);
                set(
                        bx,
                        (int) Math.round(y),
                        bz,
                        map != CastleMap.CASTLE
                                ? look.pillar
                                : noise(bx, (int) y, bz) < .8 ? Blocks.STONE_BRICKS : Blocks.MOSSY_STONE_BRICKS);
            }
            double end = reach * Math.PI / 2;
            int lx = cx + (int) Math.round(Math.cos(a) * 11 * Math.cos(end)),
                    lz = cz + (int) Math.round(Math.sin(a) * 11 * Math.cos(end));
            int ly = (int) Math.round(tall + 9 * Math.sin(end)) - 1;
            if (level.getBlockState(new BlockPos(lx, ly, lz)).isAir()) set(lx, ly, lz, hanging(look.hung));
        }
    }

    private static void flights() {
        for (var f : map.flights)
            for (int s = 0; s < TOP; s++)
                for (int o = -f.half(); o <= f.half(); o++) {
                    int x = f.x() + f.way().getStepX() * s + (f.way().getStepX() == 0 ? o : 0);
                    int z = f.z() + f.way().getStepZ() * s + (f.way().getStepZ() == 0 ? o : 0);
                    set(x, s, z, stairs(noise(x, s, z) < .7 ? look.stairs : look.worn, f.way(), false));
                }
    }

    /** The curtain wall: sixteen high with teeth, buttresses inside, and nothing to climb out by. */
    private static void walls() {
        for (int x = -HALF; x <= HALF; x++)
            for (int z = -HALF; z <= HALF; z++) {
                int far = Math.max(Math.abs(x), Math.abs(z));
                if (far < WALL) continue;
                for (int y = 0; y < 16; y++) set(x, y, z, masonry(x, y, z));
                int along = Math.abs(x) >= WALL ? z : x;
                if (far == WALL || far == HALF) {
                    set(x, 16, z, Blocks.STONE_BRICKS);
                    if (Math.floorMod(along, 4) < 2)
                        set(x, 17, z, noise(x, 17, z) < .85 ? Blocks.STONE_BRICKS : Blocks.AIR);
                }
                // Out of sight above the teeth: no leap, wing or flight carries anyone over.
                if (far == WALL + 1) for (int y = 16; y < 60; y++) set(x, y, z, Blocks.BARRIER);
            }
        for (int a = -40; a <= 40; a += 8)
            for (int side = 0; side < 4; side++) {
                int x = side == 0 ? a : side == 1 ? a : side == 2 ? -44 : 44, z = side == 0 ? -44 : side == 1 ? 44 : a;
                if (floor(x, z) < TOP) continue;
                for (int y = TOP; y < 13; y++)
                    set(x, y, z, y == 12 ? Blocks.CHISELED_DEEPSLATE : Blocks.DEEPSLATE_BRICKS);
                int ix = x + (side == 2 ? 1 : side == 3 ? -1 : 0), iz = z + (side == 0 ? 1 : side == 1 ? -1 : 0);
                if (floor(ix, iz) == TOP) {
                    set(ix, 12, iz, slab(Blocks.DEEPSLATE_BRICK_SLAB, true));
                    set(ix, 11, iz, hanging(Blocks.LANTERN));
                }
            }
    }

    /** A monsters' gate: a dark tunnel through the wall between two squat towers, red banners and soul fire. */
    private static void gate(CastleMap.Lane lane) {
        var in = lane.in();
        boolean alongZ = in.getStepZ() != 0;
        int gx = lane.at[0], gz = lane.at[1];
        for (int back = -8; back <= 5; back++)
            for (int o = -9; o <= 9; o++) {
                int x = gx + in.getStepX() * back + (alongZ ? o : 0), z = gz + in.getStepZ() * back + (alongZ ? 0 : o);
                int off = Math.abs(o);
                if (off <= WIDE) {
                    // The tunnel, black at its end.
                    boolean end = back <= -6;
                    set(x, -1, z, Blocks.POLISHED_BLACKSTONE_BRICKS);
                    for (int y = 0; y < 20; y++) {
                        boolean hole = !end && y < (off == WIDE ? 6 : off == 3 ? 7 : 8);
                        if (hole) set(x, y, z, Blocks.AIR);
                        else if (back <= 4 && y < 17)
                            set(x, y, z, end && y < 8 ? dyed("black_concrete") : blackstone(x, y, z));
                    }
                } else if (back >= -6 && back <= 5) {
                    boolean rim = off == 9 || back == -6 || back == 5;
                    for (int y = 0; y < 21; y++) set(x, y, z, blackstone(x, y, z));
                    if (rim && Math.floorMod(o + back, 2) == 0) set(x, 21, z, Blocks.POLISHED_BLACKSTONE_BRICKS);
                    if (back == 5 && off == 7) {
                        for (int y = 13; y < 16; y++)
                            set(x, y, z, y == 15 ? Blocks.CHISELED_POLISHED_BLACKSTONE : dyed("red_stained_glass"));
                        int bx = gx + in.getStepX() * 4 + (alongZ ? o : 0),
                                bz = gz + in.getStepZ() * 4 + (alongZ ? 0 : o);
                        for (int y = 13; y < 15; y++) set(bx, y, bz, Blocks.SHROOMLIGHT);
                    }
                }
            }
        // The arch's face: a raised rim, chains and soul lanterns.
        for (int o = -WIDE; o <= WIDE; o++) {
            int x = gx + in.getStepX() * 5 + (alongZ ? o : 0), z = gz + in.getStepZ() * 5 + (alongZ ? 0 : o);
            int foot = Math.abs(o) == WIDE ? 6 : Math.abs(o) == 3 ? 7 : 8;
            for (int y = foot; y < foot + 2; y++) set(x, y, z, Blocks.CHISELED_POLISHED_BLACKSTONE);
            for (int y = foot + 2; y < 17; y++) set(x, y, z, blackstone(x, y, z));
            if (Math.floorMod(o, 2) == 0) set(x, 17, z, Blocks.POLISHED_BLACKSTONE_BRICKS);
        }
        for (int s = -1; s <= 1; s += 2) {
            int x = gx + in.getStepX() * 6 + (alongZ ? s * 6 : 0), z = gz + in.getStepZ() * 6 + (alongZ ? 0 : s * 6);
            for (int y = TOP + 3; y < TOP + 6; y += 5) {
                set(x, y + 1, z, slab(Blocks.POLISHED_BLACKSTONE_BRICK_SLAB, true));
                set(x, y, z, hanging(Blocks.SOUL_LANTERN));
            }
        }
    }

    private static Block blackstone(int x, int y, int z) {
        double n = noise(x, y, z);
        return n < .6
                ? Blocks.POLISHED_BLACKSTONE_BRICKS
                : n < .82
                        ? Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS
                        : n < .97 ? Blocks.BLACKSTONE : Blocks.GILDED_BLACKSTONE;
    }

    /** A round corner tower under a slate cone, its windows lit. */
    private static void tower(int cx, int cz, int radius, int tall) {
        for (int x = -radius - 1; x <= radius + 1; x++)
            for (int z = -radius - 1; z <= radius + 1; z++) {
                double r = Math.hypot(x, z);
                if (r <= radius + .4)
                    for (int y = TOP; y < tall; y++)
                        if (r > radius - 1.2)
                            set(
                                    cx + x,
                                    y,
                                    cz + z,
                                    y == 11 || y == 17 ? Blocks.CHISELED_STONE_BRICKS : masonry(cx + x, y, cz + z));
                for (int k = 0; k <= 12; k++) {
                    double at = (radius + 1.4) * (1 - k / 12.5);
                    if (r <= at && r > at - 1.6)
                        set(
                                cx + x,
                                tall + k,
                                cz + z,
                                noise(x, k, z) < .8 ? Blocks.DEEPSLATE_TILES : Blocks.CRACKED_DEEPSLATE_TILES);
                }
            }
        join(cx, tall + 12, cz, Blocks.IRON_BARS);
        set(cx, tall + 13, cz, Blocks.SOUL_LANTERN);
        for (var d : Direction.Plane.HORIZONTAL)
            for (int y : new int[] {13, 14, 19, 20}) {
                int x = cx + d.getStepX() * radius, z = cz + d.getStepZ() * radius;
                set(x, y, z, dyed("orange_stained_glass"));
                set(x - d.getStepX(), y, z - d.getStepZ(), Blocks.SHROOMLIGHT);
            }
    }

    /** The keep behind the players' base: a gabled front with a great rose window, and light behind it. */
    private static void keep() {
        for (int x = -15; x <= 15; x++) {
            int top = 30 - Math.abs(x) * 2 / 3 - (noise(x, 1, 0) < .25 ? 1 : 0);
            for (int z = 43; z <= HALF; z++)
                for (int y = TOP; y < top; y++)
                    set(
                            x,
                            y,
                            z,
                            z == 43 && (Math.abs(x) == 15 || Math.abs(x) == 9)
                                    ? Blocks.DEEPSLATE_BRICKS
                                    : masonry(x, y, z));
            set(x, top, 43, stairs(Blocks.DEEPSLATE_TILE_STAIRS, x < 0 ? Direction.EAST : Direction.WEST, false));
        }
        String[] glass = {
            "magenta_stained_glass", "purple_stained_glass", "pink_stained_glass", "light_blue_stained_glass"
        };
        for (int x = -6; x <= 6; x++)
            for (int y = -6; y <= 6; y++) {
                double r = Math.hypot(x, y), a = Math.atan2(y, x);
                if (r > 6.3) continue;
                boolean lead = r > 5.4 || Math.abs(r - 2.6) < .45 || r > 2.6 && Math.abs(Math.sin(a * 4)) < .2;
                set(
                        x,
                        18 + y,
                        43,
                        lead
                                ? Blocks.POLISHED_DEEPSLATE
                                : dyed(glass[(int) Math.floorMod(Math.round(r) + Math.round(a * 4 / Math.PI), 4)]));
                if (!lead) set(x, 18 + y, 44, Blocks.SEA_LANTERN);
            }
        for (int x = -2; x <= 2; x++)
            for (int y = 0; y < 5; y++) {
                if (y == 4 && Math.abs(x) == 2) continue;
                set(x, TOP + y, 43, Math.abs(x) == 2 || y == 4 ? Blocks.STRIPPED_DARK_OAK_LOG : Blocks.DARK_OAK_PLANKS);
            }
        for (int s = -1; s <= 1; s += 2) {
            for (int y = TOP; y < 33; y++)
                for (int x = 0; x < 3; x++)
                    for (int z = 42; z < 45; z++)
                        set(s * (13 + x), y, z, y % 6 == 5 ? Blocks.CHISELED_STONE_BRICKS : Blocks.DEEPSLATE_BRICKS);
            for (int k = 0; k < 4; k++)
                set(s * 14, 33 + k, 43, k == 3 ? Blocks.SOUL_LANTERN : Blocks.POLISHED_DEEPSLATE);
            for (int y = 9; y < 14; y++)
                set(s * 9, y, 42, y == 9 || y == 13 ? Blocks.CHISELED_STONE_BRICKS : dyed("purple_wool"));
            set(s * 4, 11, 42, hanging(Blocks.LANTERN));
            set(s * 4, 12, 42, slab(Blocks.DEEPSLATE_BRICK_SLAB, true));
        }
    }

    /** An arched footbridge from terrace to terrace, high enough for the tallest boss to walk under. */
    private static void bridge(CastleMap.Bridge b) {
        for (int d = -WIDE; d <= WIDE; d++)
            for (int o = -2; o <= 2; o++) {
                int x = b.x() + (b.alongX() ? d : o), z = b.z() + (b.alongX() ? o : d), far = Math.abs(d);
                var up = b.alongX()
                        ? (d < 0 ? Direction.EAST : Direction.WEST)
                        : (d < 0 ? Direction.SOUTH : Direction.NORTH);
                boolean rail = Math.abs(o) == 2;
                int deck = far == 4 ? 6 : 7;
                if (far == 4) set(x, 5, z, stairs(look.stairs, up.getOpposite(), true));
                if (far == 3) set(x, 6, z, stairs(look.stairs, up.getOpposite(), true));
                set(
                        x,
                        deck,
                        z,
                        far >= 3 && !rail
                                ? stairs(look.stairs, up, false)
                                : (map == CastleMap.CASTLE ? masonry(x, deck, z) : look.court).defaultBlockState());
                if (rail) {
                    join(x, deck + 1, z, look.rail);
                    if (far == 0) set(x, deck + 2, z, look.lamp);
                }
            }
    }

    /** Broken parapets and lamp posts along every drop, and torches on the lanes' walls. */
    private static void edges() {
        for (int x = -44; x <= 44; x++)
            for (int z = -44; z <= 42; z++) {
                if (floor(x, z) == TOP && besideDrop(x, z) && open(x, z)) {
                    if (Math.floorMod(x * 3 + z * 5, 23) == 0) {
                        join(x, TOP, z, look.post);
                        join(x, TOP + 1, z, look.post);
                        set(x, TOP + 2, z, look.lamp);
                    } else if (patch(x, 6, z, 5) > .6)
                        join(
                                x,
                                TOP,
                                z,
                                map == CastleMap.CASTLE && noise(x, 6, z) >= .6
                                        ? Blocks.MOSSY_STONE_BRICK_WALL
                                        : look.rail);
                }
                if (floor(x, z) == 0 && Math.floorMod(x * 5 + z * 7, 17) == 0)
                    for (var d : Direction.Plane.HORIZONTAL)
                        if (floor(x + d.getStepX(), z + d.getStepZ()) == TOP
                                && level.getBlockState(new BlockPos(x, 3, z)).isAir()) {
                            set(
                                    x,
                                    3,
                                    z,
                                    look.torch.defaultBlockState().setValue(WallTorchBlock.FACING, d.getOpposite()));
                            break;
                        }
            }
    }

    /** Nothing built stands on this terrace column yet, and no bridge or stair needs it clear. */
    static boolean open(int x, int z) {
        if (floor(x, z) != TOP || !level.getBlockState(new BlockPos(x, TOP, z)).isAir()) return false;
        for (var f : map.flights) {
            int tx = f.x() + f.way().getStepX() * TOP, tz = f.z() + f.way().getStepZ() * TOP;
            if (Math.abs(x - tx) <= f.half() + 1 && Math.abs(z - tz) <= f.half() + 1) return false;
        }
        for (var b : map.bridges) {
            int d = b.alongX() ? Math.abs(x - b.x()) : Math.abs(z - b.z()),
                    o = b.alongX() ? Math.abs(z - b.z()) : Math.abs(x - b.x());
            if (o <= 2 && d <= WIDE + 2) return false;
        }
        return true;
    }

    static boolean roomy(int x, int z, int r) {
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) if (!open(x + dx, z + dz)) return false;
        return true;
    }

    /** What the years left on the terrace: dead trees, fallen walls, graves, lamps and weeds. */
    private static void garden() {
        var taken = new ArrayList<BlockPos>();
        for (int i = 0; i < 900 && taken.size() < 46; i++) {
            int x = (int) (noise(i, 1, 7) * 86) - 43, z = (int) (noise(i, 2, 9) * 84) - 43;
            if (z > 33 && Math.abs(x) < 17) continue; // the base stays clear
            int kind = i % 6, room = kind == 0 ? 2 : kind == 1 ? 2 : 1;
            if (!roomy(x, z, room)) continue;
            var at = new BlockPos(x, TOP, z);
            if (taken.stream().anyMatch(t -> t.distSqr(at) < 36)) continue;
            taken.add(at);
            switch (kind) {
                case 0 -> tree(x, z, 5 + i % 4, i);
                case 1 -> ruin(x, z, i);
                case 2 -> {
                    for (int y = 0; y < 3; y++) join(x, TOP + y, z, Blocks.DARK_OAK_FENCE);
                    set(x, TOP + 3, z, Blocks.LANTERN);
                }
                case 3 -> {
                    set(x, TOP, z, Blocks.STONE_BRICK_SLAB);
                    join(x, TOP, z - 1, Blocks.COBBLESTONE_WALL);
                    set(x, TOP - 1, z + 1, Blocks.PODZOL);
                }
                case 4 -> {
                    set(x, TOP, z, Blocks.AMETHYST_BLOCK);
                    set(x, TOP + 1, z, Blocks.AMETHYST_CLUSTER);
                    set(x + 1, TOP, z, Blocks.MEDIUM_AMETHYST_BUD);
                }
                default -> {
                    set(x, TOP, z, Blocks.BARREL);
                    set(x + 1, TOP, z, Blocks.HAY_BLOCK);
                }
            }
        }
        for (int x = -44; x <= 44; x++)
            for (int z = -44; z <= 40; z++) {
                if (!open(x, z)) continue;
                var under = level.getBlockState(new BlockPos(x, TOP - 1, z));
                if (!under.is(Blocks.GRASS_BLOCK) && !under.is(Blocks.MOSS_BLOCK) && !under.is(Blocks.PODZOL)) continue;
                double n = noise(x, 40, z);
                if (n < .2) set(x, TOP, z, Blocks.SHORT_GRASS);
                else if (n < .25) set(x, TOP, z, Blocks.FERN);
                else if (n < .265) set(x, TOP, z, Blocks.ALLIUM);
                else if (n < .275) set(x, TOP, z, Blocks.CORNFLOWER);
            }
    }

    private static void tree(int x, int z, int tall, int seed) {
        for (int y = 0; y < tall; y++) set(x, TOP + y, z, Blocks.DARK_OAK_LOG);
        boolean dead = seed % 4 != 0;
        for (int i = 0; i < 5; i++) {
            double a = i * 1.26 + seed;
            int from = tall - 1 - i % 3;
            for (int k = 1; k <= 2; k++) {
                int bx = x + (int) Math.round(Math.cos(a) * k), bz = z + (int) Math.round(Math.sin(a) * k);
                int by = TOP + from + k / 2;
                if (dead) join(bx, by, bz, Blocks.DARK_OAK_FENCE);
                else
                    for (int l = 0; l < 3; l++)
                        if (level.getBlockState(new BlockPos(bx, by + l - 1, bz))
                                .isAir()) set(bx, by + l - 1, bz, leaves(Blocks.DARK_OAK_LEAVES));
            }
        }
        if (!dead) set(x, TOP + tall, z, leaves(Blocks.DARK_OAK_LEAVES));
    }

    private static void ruin(int x, int z, int seed) {
        for (int k = -2; k <= 2; k++) {
            int tall = 1 + (int) (noise(x + k, seed, z) * 4);
            for (int y = 0; y < tall; y++) {
                if (seed % 2 == 0) set(x + k, TOP + y, z - 2, masonry(x + k, TOP + y, z));
                else set(x - 2, TOP + y, z + k, masonry(x, TOP + y, z + k));
            }
        }
        set(x + 1, TOP, z + 1, Blocks.COBBLESTONE_SLAB);
    }

    /** The players' own ground before the keep: paved, lit, with three plinths for the spells. */
    private static void base() {
        for (int x = -12; x <= 12; x++)
            for (int z = 36; z <= 42; z++) {
                if (floor(x, z) != TOP) continue;
                boolean check = Math.floorMod(x + z, 2) == 0;
                if (!level.getBlockState(new BlockPos(x, TOP, z)).is(Blocks.DEEPSLATE_BRICKS) && z < 42)
                    for (int y = TOP; y < TOP + 3; y++) set(x, y, z, Blocks.AIR);
                set(x, TOP - 1, z, Math.abs(x) == 12 || z == 36 ? look.pillar : check ? look.tileA : look.tileB);
            }
        for (var a : ALTARS) {
            var at = BlockPos.containing(a);
            set(at.getX(), TOP - 1, at.getZ(), Blocks.AMETHYST_BLOCK);
            set(at.getX(), TOP, at.getZ(), slab(look.slab, false));
        }
        for (int s = -1; s <= 1; s += 2) {
            join(s * 11, TOP, 37, look.post);
            join(s * 11, TOP + 1, 37, look.post);
            set(s * 11, TOP + 2, 37, look.lamp);
        }
        for (var side : new int[] {5, 7}) set(side, TOP, 41, side == 5 ? Blocks.ANVIL : Blocks.CARTOGRAPHY_TABLE);
    }
}
