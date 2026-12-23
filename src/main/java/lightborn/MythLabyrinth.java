package lightborn;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * The Labyrinth: a maze of old stone, its walls too high to jump, and the Minotaur awake in the middle of it. He knows
 * where you are and comes by the shortest way, but his charge ends in a wall. A red thread on the ground shows you the way
 * you came. At the heart lies what Daedalus made to get out: the {@link Relics#FEATHER}, taken with or without a fight.
 */
final class MythLabyrinth extends MythPlaces.Scene {
    /** Cells a side, and the blocks from one cell to the next: three to walk in and one of wall. */
    static final int CELLS = 11, STEP = 4, HALF = CELLS * STEP / 2, WALLS = 7;

    private static final int HEART = CELLS / 2;

    private Minotaur beast;
    private Display.ItemDisplay feather;
    private final Map<UUID, List<Vec3>> threads = new HashMap<>();
    private int hunts;

    MythLabyrinth(ServerLevel level, MythPlaces.Site site) {
        super(level, site);
    }

    /**
     * The walls of the maze by block, from the middle: true is wall. Drawn from where it stands, so always the same; of two
     * dozen drawings the one with the longest way to its heart.
     */
    static boolean[][] plan(BlockPos at) {
        boolean[][] best = null;
        int far = -1;
        for (int i = 0; i < 24; i++) {
            var one = draw(RandomSource.create(at.asLong() * 31 + 7 + i * 7919L));
            int steps = way(one);
            if (steps <= far) continue;
            far = steps;
            best = one;
        }
        return best;
    }

    /** Blocks walked from the gate to the middle by the shortest way, -1 for none. */
    static int way(boolean[][] wall) {
        int n = wall.length, mid = n / 2;
        var far = new int[n][n];
        var next = new ArrayDeque<int[]>();
        next.add(new int[] {mid, n - 1});
        far[mid][n - 1] = 1;
        while (!next.isEmpty()) {
            int[] q = next.poll();
            if (q[0] == mid && q[1] == mid) return far[mid][mid];
            for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int x = q[0] + d[0], z = q[1] + d[1];
                if (x < 0 || z < 0 || x >= n || z >= n || wall[x][z] || far[x][z] > 0) continue;
                far[x][z] = far[q[0]][q[1]] + 1;
                next.add(new int[] {x, z});
            }
        }
        return -1;
    }

    private static boolean[][] draw(RandomSource rng) {
        int n = CELLS * STEP + 1;
        var wall = new boolean[n][n];
        for (int x = 0; x < n; x++) for (int z = 0; z < n; z++) wall[x][z] = x % STEP == 0 || z % STEP == 0;
        var seen = new boolean[CELLS][CELLS];
        var way = new ArrayDeque<int[]>();
        way.push(new int[] {HEART, HEART});
        seen[HEART][HEART] = true;
        while (!way.isEmpty()) {
            int[] c = way.peek();
            var open = new ArrayList<int[]>();
            for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int x = c[0] + d[0], z = c[1] + d[1];
                if (x >= 0 && z >= 0 && x < CELLS && z < CELLS && !seen[x][z]) open.add(d);
            }
            if (open.isEmpty()) {
                way.pop();
                continue;
            }
            int[] d = open.get(rng.nextInt(open.size()));
            gap(wall, c[0], c[1], d);
            seen[c[0] + d[0]][c[1] + d[1]] = true;
            way.push(new int[] {c[0] + d[0], c[1] + d[1]});
        }
        // Ways round: without them there is no giving the beast the slip.
        for (int i = 0; i < 16; i++) {
            int x = 1 + rng.nextInt(CELLS - 2), z = 1 + rng.nextInt(CELLS - 2);
            gap(wall, x, z, new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}[rng.nextInt(4)]);
        }
        // The heart is one room, three cells wide.
        int from = (HEART - 1) * STEP + 1, to = (HEART + 2) * STEP - 1;
        for (int x = from; x <= to; x++) for (int z = from; z <= to; z++) wall[x][z] = false;
        // The gate, in the middle of the south side.
        for (int x = HEART * STEP + 1; x < (HEART + 1) * STEP; x++) wall[x][n - 1] = false;
        return wall;
    }

    private static void gap(boolean[][] wall, int cx, int cz, int[] d) {
        for (int k = 1; k < STEP; k++) {
            int x = d[0] == 0 ? cx * STEP + k : (cx + (d[0] > 0 ? 1 : 0)) * STEP,
                    z = d[1] == 0 ? cz * STEP + k : (cz + (d[1] > 0 ? 1 : 0)) * STEP;
            wall[x][z] = false;
        }
    }

    static void build(ServerLevel level, BlockPos at) {
        var wall = plan(at);
        int n = wall.length;
        for (int x = -2; x < n + 2; x++) {
            int bx = x;
            for (int z = -2; z < n + 2; z++) {
                int bz = z;
                MythPlaces.later(() -> column(level, at, wall, bx, bz));
            }
        }
        // Vines hang once every wall they cling to stands.
        for (int x = 1; x < n - 1; x++) {
            int bx = x;
            MythPlaces.later(() -> vines(level, at, wall, bx));
        }
        MythPlaces.later(() -> gate(level, at));
        MythPlaces.later(() -> heart(level, at));
    }

    private static void column(ServerLevel level, BlockPos at, boolean[][] wall, int x, int z) {
        int n = wall.length;
        BlockPos floor = at.offset(x - HALF, -1, z - HALF);
        boolean in = x >= 0 && z >= 0 && x < n && z < n;
        MythPlaces.level(level, floor, 14, Blocks.COBBLESTONE);
        MythPlaces.set(
                level,
                floor,
                in
                        ? MythPlaces.pick(
                                floor,
                                1,
                                Blocks.STONE_BRICKS,
                                Blocks.CRACKED_STONE_BRICKS,
                                Blocks.MOSSY_STONE_BRICKS,
                                Blocks.COBBLESTONE,
                                Blocks.GRAVEL,
                                Blocks.MOSSY_COBBLESTONE)
                        : MythPlaces.pick(floor, 1, Blocks.COARSE_DIRT, Blocks.MOSS_BLOCK, Blocks.MOSSY_COBBLESTONE));
        if (!in) return;
        if (!wall[x][z]) {
            if (MythPlaces.chance(floor, 2) < .035)
                MythPlaces.set(
                        level,
                        floor.above(),
                        MythPlaces.pick(floor, 3, Blocks.BONE_BLOCK, Blocks.MOSS_CARPET, Blocks.COBWEB));
            return;
        }
        boolean post = x % STEP == 0 && z % STEP == 0;
        int high = WALLS + (post ? 1 : MythPlaces.chance(floor, 4) < .16 ? -1 : 0);
        for (int y = 1; y <= high; y++) {
            BlockPos q = floor.above(y);
            Block b = post && y == high
                    ? Blocks.CHISELED_STONE_BRICKS
                    : y == 1
                            ? MythPlaces.pick(
                                    q, 5, Blocks.MOSSY_STONE_BRICKS, Blocks.MOSSY_COBBLESTONE, Blocks.STONE_BRICKS)
                            : MythPlaces.pick(
                                    q,
                                    5,
                                    Blocks.STONE_BRICKS,
                                    Blocks.STONE_BRICKS,
                                    Blocks.STONE_BRICKS,
                                    Blocks.STONE_BRICKS,
                                    Blocks.MOSSY_STONE_BRICKS,
                                    Blocks.CRACKED_STONE_BRICKS,
                                    Blocks.ANDESITE);
            MythPlaces.set(level, q, b);
        }
        if (post && MythPlaces.chance(floor, 6) < .3) MythPlaces.set(level, floor.above(high + 1), Blocks.SOUL_LANTERN);
    }

    private static void vines(ServerLevel level, BlockPos at, boolean[][] wall, int x) {
        for (int z = 1; z < wall.length - 1; z++) {
            if (wall[x][z]) continue;
            BlockPos floor = at.offset(x - HALF, -1, z - HALF);
            for (var side : MythPlaces.SIDES) {
                if (!wall[x + side.getStepX()][z + side.getStepZ()]
                        || MythPlaces.chance(floor, 7 + side.ordinal()) > .13) continue;
                // Never down to where they could be climbed.
                int low = 4 + (int) (MythPlaces.chance(floor, 20) * 3);
                for (int y = WALLS - 1; y >= low; y--)
                    if (level.getBlockState(floor.above(y)).isAir())
                        MythPlaces.set(
                                level,
                                floor.above(y),
                                Blocks.VINE
                                        .defaultBlockState()
                                        .setValue(VineBlock.PROPERTY_BY_DIRECTION.get(side), true));
                break;
            }
        }
    }

    /** Two pillars and a bull's head over the way in, its eyes alight. */
    private static void gate(ServerLevel level, BlockPos at) {
        BlockPos south = at.offset(0, 0, HALF);
        for (int s = -1; s <= 1; s += 2)
            for (int dx = 2; dx <= 3; dx++)
                for (int dz = 0; dz <= 1; dz++)
                    for (int y = 0; y < 9; y++)
                        MythPlaces.set(
                                level,
                                south.offset(s * dx, y, dz),
                                y == 0 || y == 8 ? Blocks.CHISELED_STONE_BRICKS : Blocks.POLISHED_ANDESITE);
        for (int x = -3; x <= 3; x++)
            for (int z = 0; z <= 1; z++) MythPlaces.set(level, south.offset(x, 9, z), Blocks.STONE_BRICKS);
        String[] head = {
            // From the brow down to the muzzle: o is hide, d dark hide, e an eye, n the nose.
            "..ooooo..", ".ooooooo.", ".oeoooeo.", "..ooooo..", "..odddo..", "...nnn..."
        };
        for (int row = 0; row < head.length; row++)
            for (int i = 0; i < 9; i++) {
                char c = head[row].charAt(i);
                if (c == '.') continue;
                Block b = c == 'e'
                        ? Blocks.SHROOMLIGHT
                        : c == 'n'
                                ? Blocks.BLACKSTONE
                                : c == 'd' ? Blocks.DARK_OAK_PLANKS : Blocks.DYED_TERRACOTTA.pick(DyeColor.BROWN);
                for (int z = 1; z <= (row >= 3 ? 3 : 2); z++)
                    MythPlaces.set(level, south.offset(i - 4, 15 - row, z), b);
            }
        // The horns, out and up.
        int[][] horn = {{4, 14}, {5, 14}, {6, 15}, {7, 16}, {7, 17}, {7, 18}, {6, 19}};
        for (int[] h : horn)
            for (int s = -1; s <= 1; s += 2) MythPlaces.set(level, south.offset(s * h[0], h[1], 1), Blocks.BONE_BLOCK);
        for (int s = -1; s <= 1; s += 2) MythPlaces.set(level, south.offset(s * 4, 0, 2), Blocks.SOUL_LANTERN);
    }

    /** The room in the middle: four pillars, and the maker's bench under the open sky. */
    private static void heart(ServerLevel level, BlockPos at) {
        for (int x = -5; x <= 5; x++)
            for (int z = -5; z <= 5; z++) {
                BlockPos floor = at.offset(x, -1, z);
                int r = Math.max(Math.abs(x), Math.abs(z));
                MythPlaces.set(
                        level,
                        floor,
                        r == 5
                                ? Blocks.POLISHED_DEEPSLATE
                                : (x + z) % 2 == 0 ? Blocks.POLISHED_ANDESITE : Blocks.POLISHED_DIORITE);
                if (r <= 5) for (int y = 0; y < 3; y++) MythPlaces.set(level, at.offset(x, y, z), Blocks.AIR);
            }
        for (int sx = -1; sx <= 1; sx += 2)
            for (int sz = -1; sz <= 1; sz += 2) {
                for (int y = 0; y < 5; y++)
                    MythPlaces.set(
                            level,
                            at.offset(sx * 4, y, sz * 4),
                            y == 0 || y == 4 ? Blocks.CHISELED_QUARTZ_BLOCK : Blocks.QUARTZ_PILLAR);
                MythPlaces.set(level, at.offset(sx * 4, 5, sz * 4), Blocks.LANTERN);
            }
        MythPlaces.set(level, at, Blocks.CHISELED_QUARTZ_BLOCK);
        for (var side : MythPlaces.SIDES)
            MythPlaces.set(
                    level,
                    at.relative(side),
                    Blocks.QUARTZ_STAIRS
                            .defaultBlockState()
                            .setValue(net.minecraft.world.level.block.StairBlock.FACING, side.getOpposite()));
    }

    /** Whether somebody stands between its walls. */
    boolean inside(Vec3 p) {
        return Math.abs(p.x - at.getX() - .5) < HALF + .5
                && Math.abs(p.z - at.getZ() - .5) < HALF + .5
                && p.y > at.getY() - 2
                && p.y < at.getY() + 14;
    }

    @Override
    void tick() {
        if (state() < 2) relic();
        var in = players(HALF * 1.5).stream().filter(p -> inside(p.position())).toList();
        thread(in);
        if (state() == 1 || state() == 2 && beast == null) return;
        if (beast == null && !players(HALF + 24).isEmpty()) {
            beast = MythPlaces.call(level, ModEntities.MINOTAUR, spot(0, 0, 2.6), 0);
            if (beast == null) return;
            beast.getAttribute(Attributes.MAX_HEALTH).setBaseValue(110);
            beast.setHealth(110);
            beast.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(80);
            beast.getNavigation().setMaxVisitedNodesMultiplier(8);
        }
        if (beast == null) return;
        if (!beast.isAlive()) {
            for (var p : in) SpellKit.say(p, "The Minotaur has fallen");
            beast = null;
            if (state() == 0) become(1);
            return;
        }
        if (age % 10 == 0) hunt(in);
    }

    /** He always knows who is in his maze, and goes back to its heart when nobody is. */
    private void hunt(List<ServerPlayer> in) {
        ServerPlayer prey = null;
        for (var p : in)
            if (!p.isCreative() && (prey == null || p.distanceToSqr(beast) < prey.distanceToSqr(beast))) prey = p;
        if (prey == null) {
            beast.setTarget(null);
            hunts = 0;
            if (beast.position().distanceTo(spot(0, 0, 0)) > 6)
                beast.getNavigation().moveTo(at.getX() + .5, at.getY(), at.getZ() + 2.5, 1);
            return;
        }
        if (hunts++ == 0) {
            sound(beast.position(), SoundEvents.RAVAGER_ROAR, 4, .6f);
            SpellKit.say(prey, "Something heavy has heard you");
        }
        beast.setTarget(prey);
        double d = prey.distanceTo(beast);
        // His own chase gives up behind a wall; in his maze he knows every turn.
        if (d > 3.5 || !beast.hasLineOfSight(prey)) beast.getNavigation().moveTo(prey, state() == 2 ? 1.15 : 1);
        // You hear him before you see him: a heart that beats faster the nearer he is.
        int beat = d < 8 ? 1 : d < 14 ? 2 : d < 22 ? 4 : 0;
        if (beat > 0 && hunts % beat == 0)
            level.playSound(
                    null,
                    prey.blockPosition(),
                    SoundEvents.WARDEN_HEARTBEAT,
                    net.minecraft.sounds.SoundSource.HOSTILE,
                    (float) (1.3 - d * .03),
                    .8f);
    }

    /** Ariadne's thread: the way each one came, laid on the ground for their eyes only. */
    private void thread(List<ServerPlayer> in) {
        if (age % 8 != 0) return;
        for (var p : players(HALF + 30)) if (!inside(p.position())) threads.remove(p.getUUID());
        for (var p : in) {
            var way = threads.computeIfAbsent(p.getUUID(), k -> new ArrayList<>());
            if (way.isEmpty()) SpellKit.say(p, "A red thread will show you the way you came");
            Vec3 here = new Vec3(p.getX(), at.getY() + .1, p.getZ());
            // Going back takes it up again.
            for (int i = 0; i < way.size() - 6; i++)
                if (way.get(i).distanceTo(here) < 1.2) {
                    way.subList(i + 1, way.size()).clear();
                    break;
                }
            if (way.isEmpty() || way.getLast().distanceTo(here) > 1) way.add(here);
            for (int i = 1; i < way.size(); i++) {
                Vec3 a = way.get(i - 1), b = way.get(i);
                if (a.distanceTo(here) > 14) continue;
                for (int k = 0; k < 3; k++) {
                    Vec3 q = a.lerp(b, k / 3.0);
                    level.sendParticles(
                            p, new DustParticleOptions(0xE0243A, .8f), false, false, q.x, q.y, q.z, 1, 0, 0, 0, 0);
                }
            }
        }
    }

    private void relic() {
        Vec3 c = spot(0, 1.75 + Math.sin(age * .06) * .12, 0);
        if (feather == null) feather = SpellKit.effectItem(level, c, Relics.FEATHER, "daedalus_feather");
        if (feather != null) {
            feather.setPos(c.x, c.y, c.z);
            SpellKit.poseItem(feather, new Quaternionf().rotationY(age * .05f), 1.5f, 1.5f, 1.5f);
        }
        if (age % 5 == 0) level.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 1, .3, .4, .3, .01);
        for (var p : players(2.6)) {
            if (Math.abs(p.getY() - at.getY()) > 3) continue;
            SpellKit.drop(feather);
            feather = null;
            become(2);
            MythPlaces.give(p, Relics.FEATHER, "Jump again in the air");
            MythPlaces.hoard(level, p, spot(0, 1.6, 0), 8);
            if (beast != null && beast.isAlive()) {
                sound(beast.position(), SoundEvents.RAVAGER_ROAR, 5, .5f);
                SpellKit.say(p, "He is furious. Run!");
                beast.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(.31);
            }
            return;
        }
    }

    Minotaur beast() {
        return beast;
    }

    @Override
    void close() {
        SpellKit.drop(feather);
        feather = null;
        if (beast != null) beast.discard();
        beast = null;
    }
}
