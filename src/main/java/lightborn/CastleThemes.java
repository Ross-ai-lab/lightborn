package lightborn;

import static lightborn.Castle.TOP;
import static lightborn.Castle.WALL;
import static lightborn.Castle.besideDrop;
import static lightborn.Castle.dyed;
import static lightborn.Castle.floor;
import static lightborn.Castle.join;
import static lightborn.Castle.noise;
import static lightborn.Castle.patch;
import static lightborn.Castle.set;

import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** How the places other than the ruined castle look: the Crystal Cave, the Sky Islands and the Sunken City. */
final class CastleThemes {
    private CastleThemes() {}

    /** The bed of clouds under the Sky Islands, and how deep the ground is dug out for them. */
    static final int CLOUDS = -24, DEEP = -27;
    /** The surface of the sea over the Sunken City. */
    private static final int SURFACE = 40;

    private static int far(int x, int z) {
        return Math.max(Math.abs(x), Math.abs(z));
    }

    private static <T> T pick(double n, T often, T some, T few) {
        return n < .62 ? often : n < .88 ? some : few;
    }

    // ---------------------------------------------------------------- what the ground is made of

    static Block rock(int x, int y, int z) {
        double n = noise(x, y, z), p = patch(x, y, z, 8);
        return switch (Castle.map) {
            case CAVE ->
                p > .72
                        ? pick(n, Blocks.CALCITE, Blocks.CALCITE, Blocks.AMETHYST_BLOCK)
                        : p < .3
                                ? pick(n, Blocks.DEEPSLATE, Blocks.COBBLED_DEEPSLATE, Blocks.TUFF)
                                : pick(n, Blocks.TUFF, Blocks.SMOOTH_BASALT, Blocks.DEEPSLATE);
            case SKY ->
                y >= TOP - 3
                        ? Blocks.DIRT
                        : p > .6
                                ? pick(n, Blocks.CALCITE, Blocks.DIORITE, Blocks.STONE)
                                : pick(n, Blocks.STONE, Blocks.ANDESITE, Blocks.CALCITE);
            default ->
                p > .6
                        ? pick(n, Blocks.PRISMARINE, Blocks.PRISMARINE_BRICKS, Blocks.DARK_PRISMARINE)
                        : p < .3
                                ? pick(n, Blocks.SANDSTONE, Blocks.SMOOTH_SANDSTONE, Blocks.CUT_SANDSTONE)
                                : pick(n, Blocks.PRISMARINE_BRICKS, Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS);
        };
    }

    static Block road(int x, int z) {
        double n = noise(x, -1, z), p = patch(x, -1, z, 6);
        return switch (Castle.map) {
            case CAVE ->
                p > .66
                        ? pick(n, Blocks.GRAVEL, Blocks.TUFF, Blocks.COBBLED_DEEPSLATE)
                        : pick(n, Blocks.POLISHED_TUFF, Blocks.TUFF_BRICKS, Blocks.SMOOTH_BASALT);
            case SKY ->
                p > .72
                        ? pick(n, Blocks.GRASS_BLOCK, Blocks.CALCITE, Blocks.QUARTZ_BRICKS)
                        : pick(n, Blocks.QUARTZ_BRICKS, Blocks.SMOOTH_QUARTZ, Blocks.CALCITE);
            default ->
                p > .6
                        ? pick(n, Blocks.SANDSTONE, Blocks.SMOOTH_SANDSTONE, Blocks.GRAVEL)
                        : pick(n, Blocks.PRISMARINE_BRICKS, Blocks.PRISMARINE, Blocks.SMOOTH_SANDSTONE);
        };
    }

    static Block turf(int x, int z) {
        double n = noise(x, 5, z), p = patch(x, 5, z, 9);
        boolean rim = besideDrop(x, z);
        return switch (Castle.map) {
            case CAVE ->
                rim
                        ? pick(n, Blocks.POLISHED_TUFF, Blocks.TUFF_BRICKS, Blocks.SMOOTH_BASALT)
                        : p > .55
                                ? Blocks.MOSS_BLOCK
                                : p < .22
                                        ? pick(n, Blocks.SMOOTH_BASALT, Blocks.CALCITE, Blocks.AMETHYST_BLOCK)
                                        : pick(n, Blocks.TUFF, Blocks.MOSS_BLOCK, Blocks.GRAVEL);
            case SKY -> rim && n < .3 ? Blocks.MOSS_BLOCK : p > .75 ? Blocks.MOSS_BLOCK : Blocks.GRASS_BLOCK;
            default ->
                rim
                        ? pick(n, Blocks.PRISMARINE_BRICKS, Blocks.DARK_PRISMARINE, Blocks.PRISMARINE)
                        : p > .74
                                ? pick(n, coral(x / 5 + z / 5), Blocks.SANDSTONE, Blocks.SAND)
                                : pick(n, Blocks.SAND, Blocks.SANDSTONE, Blocks.GRAVEL);
        };
    }

    private static Block coral(int which) {
        return dyed(new String[] {
                    "tube_coral_block",
                    "brain_coral_block",
                    "bubble_coral_block",
                    "fire_coral_block",
                    "horn_coral_block"
                }
                [Math.floorMod(which, 5)]);
    }

    // ---------------------------------------------------------------- what lies round it

    /** Fills in again what the Sky Islands dug out; nothing to do where the ground is whole. */
    static void below() {
        if (Castle.map == CastleMap.SKY) return;
        for (int x = -64; x < 64; x++)
            for (int z = -64; z < 64; z++) {
                var sound = Castle.level.getBlockState(new BlockPos(x, -20, z));
                if (sound.is(Blocks.STONE) || sound.is(Blocks.DEEPSLATE)) continue;
                for (int y = DEEP; y < -1; y++) set(x, y, z, y < -4 ? Blocks.STONE : Blocks.DIRT);
                set(x, -1, z, Blocks.GRASS_BLOCK);
                if (far(x, z) > 56) for (int y = 0; y < 46; y++) set(x, y, z, Blocks.AIR);
            }
    }

    /** The cave's roof over a column. */
    static int ceiling(int x, int z) {
        double r = Math.min(1, far(x, z) / 46.0);
        return Math.clamp((int) Math.round(18 + 19 * (1 - Math.pow(r, 2.2)) + (patch(x, 3, z, 11) - .5) * 8), 16, 39);
    }

    /** Up to where a column stays open, for the pass that clears the air: the rest is laid by {@link #bounds}. */
    static int clear(int x, int z) {
        if (Castle.map != CastleMap.CAVE) return 46;
        return rocky(x, z) ? TOP : ceiling(x, z);
    }

    /** Where the cave's wall comes in over the terrace. */
    private static boolean rocky(int x, int z) {
        return far(x, z) >= WALL || floor(x, z) == TOP && far(x, z) > 44 - 4 * patch(x, 21, z, 9) && z < 40;
    }

    /** What keeps everyone in: the cave's rock, the sea held back all round and over the city, or only the sky. */
    static void bounds() {
        int half = Castle.HALF;
        for (int x = -half; x <= half; x++)
            for (int z = -half; z <= half; z++) {
                int far = far(x, z);
                if (Castle.map == CastleMap.CAVE) {
                    int c = ceiling(x, z);
                    for (int y = rocky(x, z) ? 0 : c; y < 46; y++)
                        if (y <= c + 5) set(x, y, z, rock(x, y, z));
                        else set(x, y, z, Blocks.AIR);
                }
                if (Castle.map == CastleMap.SEA) {
                    if (far > WALL + 1) for (int y = 0; y < SURFACE; y++) set(x, y, z, sea(x, y, z));
                    else {
                        set(x, SURFACE - 4, z, Blocks.BARRIER);
                        for (int y = SURFACE - 3; y < SURFACE; y++) set(x, y, z, Blocks.WATER);
                    }
                }
                if (far == WALL + 1)
                    for (int y = Castle.map == CastleMap.SKY ? DEEP : Castle.map == CastleMap.SEA ? 0 : 46; y < 60; y++)
                        if (Castle.map != CastleMap.SEA || y <= SURFACE - 4 || y >= SURFACE)
                            set(x, y, z, Blocks.BARRIER);
            }
        if (Castle.map == CastleMap.CAVE) roof();
        if (Castle.map != CastleMap.SEA) return;
        // Beyond the ring the water goes on, and ends in a blue so deep that nothing shows behind it.
        for (int x = -56; x <= 56; x++)
            for (int z = -56; z <= 56; z++) {
                int far = far(x, z);
                if (far <= half) continue;
                set(x, -1, z, far % 3 == 0 ? Blocks.GRAVEL : Blocks.SAND);
                for (int y = 0; y < SURFACE; y++)
                    set(x, y, z, far == 56 ? dyed("blue_concrete").defaultBlockState() : sea(x, y, z));
            }
    }

    /** The open water round the city: weeds and reefs on its floor, and here and there a light. */
    private static BlockState sea(int x, int y, int z) {
        double n = noise(x, 77, z), reef = patch(x, 78, z, 6);
        if (reef > .6 && y < (reef - .6) * 26 + n * 2)
            return (n < .06 ? Blocks.SEA_LANTERN : coral(x / 4 + z / 4)).defaultBlockState();
        if (n < .12 && y < 6 + n * 170) return Blocks.KELP_PLANT.defaultBlockState();
        if (n > .996 && y == 9 + (int) (reef * 30)) return Blocks.SEA_LANTERN.defaultBlockState();
        return Blocks.WATER.defaultBlockState();
    }

    /** Stalactites, hanging vines with glowing berries, and clusters of light under the cave's roof. */
    private static void roof() {
        for (int x = -42; x <= 42; x++)
            for (int z = -42; z <= 42; z++) {
                if (rocky(x, z)) continue;
                double n = noise(x, 91, z);
                int c = ceiling(x, z);
                if (n < .012) {
                    // A thick one, tapering to a point.
                    int len = 5 + (int) (noise(x, 92, z) * 7);
                    for (int k = -2; k < len; k++) {
                        double r = 1.9 * (1 - (k + 2) / (len + 2.0));
                        for (int dx = -2; dx <= 2; dx++)
                            for (int dz = -2; dz <= 2; dz++)
                                if (Math.hypot(dx, dz) <= r + .3) set(x + dx, c - k, z + dz, Blocks.DRIPSTONE_BLOCK);
                    }
                    set(x, c - len, z, tip());
                } else if (n < .03) {
                    set(x, c - 1, z, Blocks.DRIPSTONE_BLOCK);
                    set(x, c - 2, z, tip());
                } else if (n < .05) {
                    int len = 3 + (int) (noise(x, 93, z) * 8);
                    for (int k = 1; k <= len; k++)
                        set(
                                x,
                                c - k,
                                z,
                                Blocks.CAVE_VINES_PLANT
                                        .defaultBlockState()
                                        .setValue(BlockStateProperties.BERRIES, noise(x, k, z) < .5));
                } else if (n < .056) crystal(x, c + 1, z, .2, .15, -(4 + (int) (noise(x, 94, z) * 4)), 1);
                else if (n > .994)
                    for (int dx = -1; dx <= 1; dx++)
                        set(x + dx, c - 1, z, dx == 0 ? Blocks.SHROOMLIGHT : Blocks.GLOWSTONE);
            }
    }

    private static BlockState tip() {
        return Blocks.POINTED_DRIPSTONE
                .defaultBlockState()
                .setValue(BlockStateProperties.VERTICAL_DIRECTION, Direction.DOWN);
    }

    /** A leaning crystal, as long as {@code len} (downwards when less than nothing). */
    static void crystal(int x, int y, int z, double leanX, double leanZ, int len, double thick) {
        int n = Math.abs(len), up = Integer.signum(len);
        for (int k = 0; k < n; k++) {
            double r = thick * (1 - k / (double) n) + .35;
            double cx = x + leanX * k, cz = z + leanZ * k;
            for (int dx = -2; dx <= 2; dx++)
                for (int dz = -2; dz <= 2; dz++) {
                    int bx = (int) Math.round(cx) + dx, bz = (int) Math.round(cz) + dz;
                    if (Math.hypot(bx - cx, bz - cz) > r) continue;
                    double g = noise(bx, y + k, bz);
                    set(
                            bx,
                            y + up * k,
                            bz,
                            k == 0 && dx == 0 && dz == 0
                                    ? Blocks.SEA_LANTERN
                                    : g < .72
                                            ? Blocks.AMETHYST_BLOCK
                                            : dyed(g < .88 ? "purple_stained_glass" : "magenta_stained_glass"));
                }
        }
        set(
                (int) Math.round(x + leanX * n),
                y + up * n,
                (int) Math.round(z + leanZ * n),
                Blocks.AMETHYST_CLUSTER
                        .defaultBlockState()
                        .setValue(BlockStateProperties.FACING, up > 0 ? Direction.UP : Direction.DOWN));
    }

    // ---------------------------------------------------------------- the Sky Islands

    /** Whether there is land here off the roads: strips along them with gaps to fall through, and the players' isle. */
    static boolean island(int x, int z) {
        if (far(x, z) > Castle.HALF) return false;
        if (Math.abs(x) <= 17 && z >= 29 || Math.abs(x) <= 5 && z >= 12) return true;
        // A way round for the players, from their isle to both sides.
        if (Math.abs(z - 31 - 1.5 * Math.sin(x * .3)) < 3 && Math.abs(x) <= 42) return true;
        for (var f : Castle.map.flights) {
            int tx = f.x() + f.way().getStepX() * TOP, tz = f.z() + f.way().getStepZ() * TOP;
            if (Math.hypot(x - tx, z - tz) < 5.5) return true;
        }
        for (var b : Castle.map.bridges)
            for (int s = -1; s <= 1; s += 2) {
                int tx = b.x() + (b.alongX() ? s * 8 : 0), tz = b.z() + (b.alongX() ? 0 : s * 8);
                if (Math.hypot(x - tx, z - tz) < 5 + patch(x, 8, z, 4)) return true;
            }
        for (var lane : Castle.map.lanes)
            if (Math.abs(x - lane.x(0)) <= 11 && Math.abs(z - lane.z(0)) <= 11) return true;
        return Castle.off(x, z) < (patch(x, 9, z, 15) - .42) * 26 && far(x, z) < 45;
    }

    static void sky() {
        for (int x = -64; x < 64; x++)
            for (int z = -64; z < 64; z++) {
                int far = far(x, z), f = far <= Castle.HALF ? floor(x, z) : Castle.VOID;
                double bank = Math.max(0, (far - 49) / 14.0);
                int cloud =
                        (int) Math.round(CLOUDS + patch(x, 31, z, 9) * 3 + bank * 30 + bank * patch(x, 32, z, 7) * 12);
                int bottom = f == Castle.VOID ? 99 : -3 - (int) Math.round(edge(x, z) * 1.5 + noise(x, 6, z) * 2);
                for (int y = DEEP; y < 46; y++) {
                    if (f != Castle.VOID && y >= bottom && y < f)
                        set(x, y, z, y == TOP - 1 ? turf(x, z) : f == 0 && y == -1 ? road(x, z) : rock(x, y, z));
                    else if (y <= cloud) {
                        if (y >= cloud - 8) set(x, y, z, cloud(x, y, z));
                    } else set(x, y, z, Blocks.AIR);
                }
            }
        // Small isles out of reach, some with a stream that falls into the clouds.
        int[][] isles = {
            {-53, 9, -14, 5}, {54, 13, -4, 6}, {4, 11, -54, 6}, {-55, 17, 38, 5}, {53, 6, 41, 4}, {-6, 20, -58, 3}
        };
        for (var i : isles) {
            for (int dx = -i[3]; dx <= i[3]; dx++)
                for (int dz = -i[3]; dz <= i[3]; dz++) {
                    double r = Math.hypot(dx, dz) / i[3];
                    int x = i[0] + dx, z = i[2] + dz;
                    if (r > 1 || far(x, z) > 62 || far(x, z) <= WALL + 1) continue;
                    int deep = 1 + (int) Math.round((1 - r) * i[3] * 1.5 + noise(x, 7, z));
                    for (int k = 0; k <= deep; k++)
                        set(x, i[1] - k, z, k == 0 ? Blocks.GRASS_BLOCK : k < 2 ? Blocks.DIRT : rock(x, -k, z));
                }
            if (i[3] > 4) {
                blossom(i[0], i[1] + 1, i[2], 4);
                int sx = i[0] - Integer.signum(i[0]) * (Math.abs(i[0]) > 20 ? i[3] - 1 : 0),
                        sz = i[2] - Integer.signum(i[2]) * (Math.abs(i[0]) > 20 ? 0 : i[3] - 1);
                if (far(sx, sz) > WALL + 1) for (int y = i[1]; y > CLOUDS + 3; y--) set(sx, y, sz, Blocks.WATER);
            }
        }
    }

    /** How far a column of land lies from the open sky, up to 5. */
    private static int edge(int x, int z) {
        for (int r = 1; r <= 5; r++)
            for (int a = 0; a < 8; a++) {
                int bx = x + (int) Math.round(Math.cos(a * Math.PI / 4) * r),
                        bz = z + (int) Math.round(Math.sin(a * Math.PI / 4) * r);
                if (far(bx, bz) > Castle.HALF || floor(bx, bz) == Castle.VOID) return r - 1;
            }
        return 5;
    }

    private static Block cloud(int x, int y, int z) {
        double n = noise(x, y, z);
        return n < .012 ? Blocks.PEARLESCENT_FROGLIGHT : n < .7 ? Blocks.SNOW_BLOCK : dyed("white_wool");
    }

    private static void blossom(int x, int y, int z, int tall) {
        for (int k = 0; k < tall; k++) set(x, y + k, z, Blocks.CHERRY_LOG);
        for (int dx = -3; dx <= 3; dx++)
            for (int dz = -3; dz <= 3; dz++)
                for (int dy = -1; dy <= 2; dy++) {
                    double r = Math.hypot(Math.hypot(dx, dz), dy * 1.5);
                    if (r > 3.3 || r > 2.6 && noise(x + dx, dy, z + dz) < .4) continue;
                    var at = new BlockPos(x + dx, y + tall + dy, z + dz);
                    if (Castle.level.getBlockState(at).isAir())
                        set(at.getX(), at.getY(), at.getZ(), Castle.leaves(Blocks.CHERRY_LEAVES));
                }
    }

    // ---------------------------------------------------------------- behind the players' base

    /** What rises behind the base in place of the castle's keep. */
    static void back() {
        switch (Castle.map) {
            case CAVE -> geode();
            case SKY -> temple();
            default -> shell();
        }
        for (int x = -2; x <= 2; x++)
            for (int y = 0; y < 5; y++) {
                if (y == 4 && Math.abs(x) == 2) continue;
                boolean frame = Math.abs(x) == 2 || y == 4;
                set(
                        x,
                        TOP + y,
                        43,
                        Castle.map == CastleMap.CAVE
                                ? (frame ? Blocks.SMOOTH_BASALT : Blocks.POLISHED_TUFF)
                                : Castle.map == CastleMap.SKY
                                        ? (frame ? Blocks.CHISELED_QUARTZ_BLOCK : Blocks.CHERRY_PLANKS)
                                        : frame ? Blocks.DARK_PRISMARINE : Blocks.WARPED_PLANKS);
            }
    }

    /** A cut geode as wide as the base: basalt, calcite, then crystal with light behind it. */
    private static void geode() {
        for (int x = -16; x <= 16; x++)
            for (int y = TOP; y < 32; y++) {
                double r = Math.hypot(x, (y - 15) * 1.15) + (noise(x, y, 43) - .5) * 1.4;
                for (int z = 43; z <= 45; z++) set(x, y, z, rock(x, y, z));
                if (r > 13) continue;
                Block b = r > 11.4
                        ? Blocks.SMOOTH_BASALT
                        : r > 9.8
                                ? Blocks.CALCITE
                                : noise(x, y, 7) < .6
                                        ? Blocks.AMETHYST_BLOCK
                                        : dyed(noise(x, y, 8) < .5 ? "purple_stained_glass" : "magenta_stained_glass");
                set(x, y, 43, b);
                if (r <= 9.8) set(x, y, 44, noise(x, y, 9) < .5 ? Blocks.SEA_LANTERN : Blocks.AMETHYST_BLOCK);
                if (r < 9 && y > TOP + 5 && noise(x, y, 10) < .2)
                    set(
                            x,
                            y,
                            42,
                            Blocks.AMETHYST_CLUSTER
                                    .defaultBlockState()
                                    .setValue(BlockStateProperties.FACING, Direction.NORTH));
            }
    }

    /** A white temple front: pillars, a gable, and a golden sun. */
    private static void temple() {
        for (int x = -16; x <= 16; x++) {
            for (int z = 43; z <= 45; z++)
                for (int y = TOP; y < 19; y++)
                    set(x, y, z, y == TOP || y > 16 ? Blocks.QUARTZ_BRICKS : Blocks.SMOOTH_QUARTZ);
            int gable = 19 + (16 - Math.abs(x)) / 2;
            for (int y = 19; y <= gable; y++)
                for (int z = 42; z <= 45; z++) set(x, y, z, y == gable ? Blocks.GOLD_BLOCK : Blocks.QUARTZ_BRICKS);
            if (Math.floorMod(x, 4) == 0 && Math.abs(x) > 2)
                for (int y = TOP; y < 19; y++)
                    set(x, y, 42, y == TOP || y == 18 ? Blocks.CHISELED_QUARTZ_BLOCK : Blocks.QUARTZ_PILLAR);
            if (Math.floorMod(x, 4) == 2 && Math.abs(x) > 2)
                for (int y = 9; y < 15; y++) {
                    set(x, y, 43, dyed("light_blue_stained_glass"));
                    set(x, y, 44, Blocks.SEA_LANTERN);
                }
        }
        for (int x = -3; x <= 3; x++)
            for (int y = -3; y <= 3; y++)
                if (Math.hypot(x, y) <= 3.2)
                    set(x, 22 + y, 42, Math.hypot(x, y) < 2.3 ? Blocks.SHROOMLIGHT : Blocks.GOLD_BLOCK);
    }

    /** A scallop shell as wide as the base, a pearl of light at its foot. */
    private static void shell() {
        for (int x = -17; x <= 17; x++)
            for (int y = TOP; y < 30; y++) {
                for (int z = 43; z <= 45; z++) set(x, y, z, rock(x, y, z));
                double r = Math.hypot(x, y - 11), a = Math.atan2(y - 11, x);
                double brim = 16 + .9 * Math.cos(a * 16);
                if (y < 11 || r > brim) continue;
                boolean groove = Math.cos(a * 16) < -.55;
                set(
                        x,
                        y,
                        43,
                        r > brim - 1.2
                                ? Blocks.SMOOTH_QUARTZ
                                : groove
                                        ? dyed("magenta_terracotta")
                                        : r % 5 < 2.5 ? dyed("pink_terracotta") : dyed("white_terracotta"));
            }
        for (int x = -3; x <= 3; x++)
            for (int y = -3; y <= 3; y++)
                for (int z = 41; z <= 43; z++)
                    if (Math.hypot(Math.hypot(x, y), (z - 43) * 1.3) <= 3.1)
                        set(x, 15 + y, z, Blocks.PEARLESCENT_FROGLIGHT);
    }

    // ---------------------------------------------------------------- what stands on the terrace

    static void garden() {
        var taken = new ArrayList<BlockPos>();
        for (int i = 0; i < 1100 && taken.size() < 54; i++) {
            int x = (int) (noise(i, 1, 7) * 86) - 43, z = (int) (noise(i, 2, 9) * 84) - 43;
            // The base stays clear, and so does the view from it to the crystal.
            if (z > 33 && Math.abs(x) < 17 || z > Castle.map.crystalZ() && Math.abs(x) < 10) continue;
            int kind = i % 6, room = kind < 2 ? 2 : 1;
            if (!Castle.roomy(x, z, room)) continue;
            var at = new BlockPos(x, TOP, z);
            if (taken.stream().anyMatch(t -> t.distSqr(at) < 36)) continue;
            taken.add(at);
            switch (Castle.map) {
                case CAVE -> cavePiece(kind, x, z, i);
                case SKY -> skyPiece(kind, x, z, i);
                default -> seaPiece(kind, x, z, i);
            }
        }
        for (int x = -44; x <= 44; x++)
            for (int z = -44; z <= 40; z++) {
                if (!Castle.open(x, z)) continue;
                var under = Castle.level.getBlockState(new BlockPos(x, TOP - 1, z));
                double n = noise(x, 40, z);
                switch (Castle.map) {
                    case CAVE -> {
                        if (!under.is(Blocks.MOSS_BLOCK)) continue;
                        if (n < .22) set(x, TOP, z, Blocks.MOSS_CARPET);
                        else if (n < .3) set(x, TOP, z, Blocks.SHORT_GRASS);
                        else if (n < .33) set(x, TOP, z, Blocks.BROWN_MUSHROOM);
                        else if (n < .35) set(x, TOP, z, Blocks.AZALEA);
                    }
                    case SKY -> {
                        if (n < .22) set(x, TOP, z, Blocks.SHORT_GRASS);
                        else if (n < .27) set(x, TOP, z, Blocks.OXEYE_DAISY);
                        else if (n < .3) set(x, TOP, z, Blocks.ALLIUM);
                        else if (n < .33) set(x, TOP, z, Blocks.WHITE_TULIP);
                    }
                    default -> {
                        if (n > .16) continue;
                        String c = new String[] {"tube", "brain", "bubble", "fire", "horn"}[(int) (n * 1000) % 5];
                        set(
                                x,
                                TOP,
                                z,
                                dyed(c + (n < .08 ? "_coral" : "_coral_fan"))
                                        .defaultBlockState()
                                        .setValue(BlockStateProperties.WATERLOGGED, false));
                    }
                }
            }
    }

    private static void lampPost(int x, int z, Block pole, Block lamp) {
        for (int y = 0; y < 3; y++) join(x, TOP + y, z, pole);
        set(x, TOP + 3, z, lamp);
    }

    private static void cavePiece(int kind, int x, int z, int i) {
        switch (kind) {
            case 0 -> mushroom(x, z, 4 + i % 4, i % 4 < 2);
            case 1 -> crystal(x, TOP, z, .25 * (i % 3 - 1), .25 * (i / 3 % 3 - 1), 5 + i % 4, 1);
            case 2 -> lampPost(x, z, Blocks.TUFF_WALL, Blocks.SHROOMLIGHT);
            case 3 -> {
                for (int y = 0; y < 2 + i % 3; y++) set(x, TOP + y, z, Blocks.DRIPSTONE_BLOCK);
                set(
                        x,
                        TOP + 2 + i % 3,
                        z,
                        Blocks.POINTED_DRIPSTONE
                                .defaultBlockState()
                                .setValue(BlockStateProperties.VERTICAL_DIRECTION, Direction.UP));
            }
            case 4 -> {
                set(x, TOP, z, Blocks.AMETHYST_BLOCK);
                set(x, TOP + 1, z, Blocks.AMETHYST_CLUSTER);
                set(x + 1, TOP, z, Blocks.LARGE_AMETHYST_BUD);
            }
            default -> {
                set(x, TOP, z, Blocks.BARREL);
                set(x, TOP + 1, z, Blocks.SOUL_LANTERN);
                set(x + 1, TOP, z, Blocks.RAW_GOLD_BLOCK);
            }
        }
    }

    private static void mushroom(int x, int z, int tall, boolean red) {
        for (int y = 0; y < tall; y++) set(x, TOP + y, z, Blocks.MUSHROOM_STEM);
        Block cap = red ? Blocks.RED_MUSHROOM_BLOCK : Blocks.BROWN_MUSHROOM_BLOCK;
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++) {
                int far = Math.max(Math.abs(dx), Math.abs(dz));
                if (Math.abs(dx) + Math.abs(dz) == 4) continue;
                if (far == 2 && red) set(x + dx, TOP + tall - 1, z + dz, cap);
                if (far < 2 || !red) set(x + dx, TOP + tall, z + dz, cap);
                if (far == 1 && red) set(x + dx, TOP + tall - 1, z + dz, Blocks.SHROOMLIGHT);
            }
    }

    private static void skyPiece(int kind, int x, int z, int i) {
        switch (kind) {
            case 0 -> blossom(x, TOP, z, 4 + i % 3);
            case 1 -> {
                int tall = 2 + i % 5;
                for (int y = 0; y < tall; y++) set(x, TOP + y, z, Blocks.QUARTZ_PILLAR);
                if (tall > 4) set(x, TOP + tall, z, Blocks.CHISELED_QUARTZ_BLOCK);
                set(x + 1, TOP, z + 1, Blocks.QUARTZ_BRICKS);
                set(x + 1, TOP, z, Castle.slab(Blocks.SMOOTH_QUARTZ_SLAB, false));
            }
            case 2 -> lampPost(x, z, Blocks.CHERRY_FENCE, Blocks.LANTERN);
            case 3 -> {
                set(x, TOP, z, Blocks.FLOWERING_AZALEA);
                set(x + 1, TOP, z, Blocks.AZALEA);
            }
            case 4 -> {
                set(x, TOP, z, Blocks.AMETHYST_BLOCK);
                set(x, TOP + 1, z, Blocks.AMETHYST_CLUSTER);
            }
            default -> {
                set(x, TOP, z, Blocks.BEE_NEST);
                set(x + 1, TOP, z, Blocks.HAY_BLOCK);
            }
        }
    }

    private static void seaPiece(int kind, int x, int z, int i) {
        switch (kind) {
            case 0 -> {
                // A coral tree: a stem and four arms that turn up.
                Block c = coral(i / 6);
                int tall = 3 + i % 3;
                for (int y = 0; y < tall; y++) set(x, TOP + y, z, c);
                for (int a = 0; a < 4; a++) {
                    var d = Direction.from2DDataValue(a);
                    int y = TOP + 1 + (a + i) % tall;
                    set(x + d.getStepX(), y, z + d.getStepZ(), c);
                    set(x + d.getStepX() * 2, y, z + d.getStepZ() * 2, c);
                    set(x + d.getStepX() * 2, y + 1, z + d.getStepZ() * 2, a == 0 ? Blocks.SEA_LANTERN : c);
                }
            }
            case 1 -> {
                int tall = 2 + i % 6;
                for (int y = 0; y < tall; y++)
                    set(x, TOP + y, z, y == 0 || y == 6 ? Blocks.CHISELED_SANDSTONE : Blocks.CUT_SANDSTONE);
                set(x + 1, TOP, z + 1, Blocks.CUT_SANDSTONE);
                set(x - 1, TOP, z + 1, Castle.slab(Blocks.CUT_SANDSTONE_SLAB, false));
            }
            case 2 -> lampPost(x, z, Blocks.PRISMARINE_WALL, Blocks.SEA_LANTERN);
            case 3 -> {
                for (int y = 0; y < 4; y++) set(x - 1 + (y > 2 ? 1 : 0), TOP + y, z, Blocks.BONE_BLOCK);
            }
            case 4 -> {
                set(x, TOP, z, Blocks.DECORATED_POT);
                set(x + 1, TOP, z, Blocks.WET_SPONGE);
            }
            default -> {
                set(x, TOP, z, Blocks.BARREL);
                set(x + 1, TOP, z, Blocks.GOLD_BLOCK);
            }
        }
    }
}
