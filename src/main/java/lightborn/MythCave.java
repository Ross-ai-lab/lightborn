package lightborn;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Display;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * The Cave of Wonders: a tiger's head of sand, stairs down its throat, and under the ground a hall of gold round the
 * {@link Relics#LAMP}. "Touch nothing but the lamp": whoever breaks one block of the treasure has a few breaths to grab
 * what he can before the hall fills with lava from below and the tiger shuts its mouth for good.
 */
final class MythCave extends MythPlaces.Scene {
    /** How deep the hall lies (as many steps lead there), how wide it is from its middle, and where that is. */
    static final int DEEP = 20, ROOM = 15, MIDDLE = -34;
    /** Ticks from the first touch to the first lava, and from one block of it to the next. */
    static final int GRACE = 220, RISE = 34;

    private Display.ItemDisplay lamp;
    private final Set<UUID> warned = new HashSet<>();
    /** Ticks since somebody touched the treasure, below nothing while nobody has. */
    private int sinking = -1;

    MythCave(ServerLevel level, MythPlaces.Site site) {
        super(level, site);
    }

    // ---------------------------------------------------------------- its shape

    /** Whether there is room at this block: the throat, the stairs, or the hall. */
    static boolean open(int x, int y, int z) {
        if (Math.abs(x) <= 2 && z <= 6 && z >= MIDDLE + ROOM - 2) {
            int floor = Math.max(-DEEP, Math.min(0, z));
            if (y >= floor && y <= floor + 4) return true;
        }
        double r = Math.hypot(x, z - MIDDLE) / ROOM;
        return r <= 1 && y >= -DEEP && y < -DEEP + 4 + 8 * Math.sqrt(1 - r * r);
    }

    private static boolean shell(int x, int y, int z) {
        for (var d : Direction.values()) if (open(x + d.getStepX(), y + d.getStepY(), z + d.getStepZ())) return true;
        return false;
    }

    /** How high the gold lies at this spot of the hall's floor. */
    private static int heap(BlockPos at, int x, int z) {
        int dz = z - MIDDLE;
        double r = Math.hypot(x, dz);
        if (r > ROOM - 1 || r < 6.5 || Math.abs(x) <= 2 && dz > 0) return 0;
        double high = 0;
        for (int i = 0; i < 9; i++) {
            BlockPos q = at.offset(i, 0, 0);
            double a = i * Math.PI * 2 / 9 + MythPlaces.chance(q, 40) * .5, far = 8.5 + MythPlaces.chance(q, 41) * 4;
            double d = Math.hypot(x - Math.cos(a) * far, dz - Math.sin(a) * far);
            high = Math.max(high, 2.4 + MythPlaces.chance(q, 42) * 3 - d * 1.15);
        }
        return (int) Math.round(high + MythPlaces.chance(at.offset(x, 0, z), 43) * .8 - .2);
    }

    static void build(ServerLevel level, BlockPos at) {
        for (int x = -ROOM - 1; x <= ROOM + 1; x++) {
            int bx = x;
            MythPlaces.later(() -> hall(level, at, bx));
        }
        for (int x = -10; x <= 10; x++) {
            int bx = x;
            MythPlaces.later(() -> head(level, at, bx));
        }
        MythPlaces.later(() -> furnish(level, at));
    }

    private static Block stone(BlockPos q) {
        return MythPlaces.pick(q, 1, Blocks.SANDSTONE, Blocks.SANDSTONE, Blocks.SMOOTH_SANDSTONE, Blocks.CUT_SANDSTONE);
    }

    private static void hall(ServerLevel level, BlockPos at, int x) {
        for (int z = MIDDLE - ROOM - 1; z <= 0; z++) {
            for (int y = -DEEP - 1; y <= -1; y++) {
                BlockPos q = at.offset(x, y, z);
                if (open(x, y, z)) MythPlaces.set(level, q, Blocks.AIR);
                else if (shell(x, y, z)) MythPlaces.set(level, q, stone(q));
            }
            if (Math.hypot(x, z - MIDDLE) < ROOM) {
                int heap = heap(at, x, z);
                for (int k = 0; k < heap; k++) {
                    BlockPos q = at.offset(x, -DEEP + k, z);
                    double c = MythPlaces.chance(q, 44);
                    MythPlaces.set(
                            level,
                            q,
                            c < .012
                                    ? Blocks.DIAMOND_BLOCK
                                    : c < .03
                                            ? Blocks.EMERALD_BLOCK
                                            : c < .09
                                                    ? Blocks.OCHRE_FROGLIGHT
                                                    : c < .22 ? Blocks.RAW_GOLD_BLOCK : Blocks.GOLD_BLOCK);
                }
            }
        }
    }

    private static void furnish(ServerLevel level, BlockPos at) {
        // Stairs down the throat, a strip of red over them.
        for (int k = 1; k <= DEEP; k++)
            for (int x = -2; x <= 2; x++)
                MythPlaces.set(
                        level,
                        at.offset(x, -k, -k),
                        Blocks.SANDSTONE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH));
        for (int k = 3; k <= DEEP; k += 4)
            for (int s = -3; s <= 3; s += 6) MythPlaces.set(level, at.offset(s, -k + 2, -k), Blocks.OCHRE_FROGLIGHT);
        for (int z = MIDDLE + 6; z < -DEEP; z++)
            for (int x = -1; x <= 1; x++)
                MythPlaces.set(level, at.offset(x, -DEEP, z), Blocks.CARPET.pick(DyeColor.RED));
        // The steps in the middle, half a block each.
        for (int x = -5; x <= 5; x++)
            for (int z = -5; z <= 5; z++) {
                double r = Math.hypot(x, z);
                int half = r <= 2.2 ? 4 : r <= 3.2 ? 3 : r <= 4.2 ? 2 : r <= 5.3 ? 1 : 0;
                BlockPos q = at.offset(x, -DEEP, z + MIDDLE);
                for (int k = 0; k < half / 2; k++) MythPlaces.set(level, q.above(k), Blocks.CUT_SANDSTONE);
                if (half % 2 == 1)
                    MythPlaces.set(
                            level,
                            q.above(half / 2),
                            Blocks.SMOOTH_SANDSTONE_SLAB
                                    .defaultBlockState()
                                    .setValue(
                                            SlabBlock.TYPE,
                                            net.minecraft.world.level.block.state.properties.SlabType.BOTTOM));
            }
        MythPlaces.set(level, at.offset(0, -DEEP + 1, MIDDLE), Blocks.CHISELED_SANDSTONE);
        for (int i = 0; i < 6; i++) {
            double a = i * Math.PI / 3; // None in the way from the stairs to the lamp.
            int x = (int) Math.round(Math.cos(a) * 11), z = MIDDLE + (int) Math.round(Math.sin(a) * 11);
            for (int y = -DEEP; open(x, y, z); y++)
                MythPlaces.set(
                        level,
                        at.offset(x, y, z),
                        y == -DEEP + 4
                                ? Blocks.OCHRE_FROGLIGHT
                                : y == -DEEP + 3 || y == -DEEP + 5 ? Blocks.CHISELED_SANDSTONE : Blocks.CUT_SANDSTONE);
        }
    }

    // ---------------------------------------------------------------- the tiger

    private static void head(ServerLevel level, BlockPos at, int x) {
        for (int z = -11; z <= 9; z++) {
            if (Math.hypot(x, z) <= 10 && !open(x, -1, z) && (z > 0 || !shell(x, -1, z))) {
                BlockPos floor = at.offset(x, -1, z);
                MythPlaces.level(level, floor, 15, Blocks.SANDSTONE);
                MythPlaces.set(level, floor, MythPlaces.pick(floor, 50, Blocks.SAND, Blocks.SANDSTONE, Blocks.SAND));
            }
            for (int y = 0; y <= 14; y++) {
                BlockPos q = at.offset(x, y, z);
                if (open(x, y, z)) {
                    if (z <= 4 || !level.getBlockState(q).isAir()) MythPlaces.set(level, q, Blocks.AIR);
                    continue;
                }
                double nx = x / 7.4, ny = (y - 5.5) / 7, nz = (z + 3) / 7.6;
                boolean ear =
                        Math.abs(Math.abs(x) - 5) + Math.max(0, y - 10) <= 2 && y >= 9 && y <= 13 && z >= -4 && z <= -2;
                if (nx * nx + ny * ny + nz * nz > 1 && !ear) continue;
                MythPlaces.set(level, q, fur(x, y, z, ear));
            }
        }
        if (Math.abs(x) > 7) return;
        // The face is laid on the front of the head, wherever that is at each spot.
        for (int y = 0; y <= 11; y++) {
            int front = -20;
            for (int z = 6; z >= -8; z--) {
                double nx = x / 7.4, ny = (y - 5.5) / 7, nz = (z + 3) / 7.6;
                if (nx * nx + ny * ny + nz * nz <= 1) {
                    front = z;
                    break;
                }
            }
            if (front == -20) continue;
            int ax = Math.abs(x);
            BlockPos q = at.offset(x, y, front);
            if (y >= 8 && y <= 9 && ax >= 2 && ax <= 4)
                MythPlaces.set(level, q, ax == 3 ? Blocks.OBSIDIAN : Blocks.SHROOMLIGHT);
            if (y == 10 && ax >= 2 && ax <= 5)
                MythPlaces.set(level, q.south(), Blocks.DYED_TERRACOTTA.pick(DyeColor.BROWN));
            if (y >= 6 && y <= 7 && ax <= 1)
                MythPlaces.set(level, q.south(), Blocks.DYED_TERRACOTTA.pick(y == 7 ? DyeColor.PINK : DyeColor.WHITE));
            if (y == 5 && ax <= 4) {
                MythPlaces.set(level, q, Blocks.SMOOTH_QUARTZ);
                MythPlaces.set(level, q.south(), Blocks.SMOOTH_QUARTZ);
            }
            if (y <= 4 && y >= 3 && ax == 2) MythPlaces.set(level, at.offset(x, y, 5), Blocks.BONE_BLOCK);
            if (y == 4 && ax == 1) MythPlaces.set(level, at.offset(x, y, 5), Blocks.BONE_BLOCK);
            if (y == 0 && ax == 3) MythPlaces.set(level, q.south(), Blocks.BONE_BLOCK);
        }
    }

    private static Block fur(int x, int y, int z, boolean ear) {
        int ax = Math.abs(x);
        if (ear)
            return ax == 5 && z == -2
                    ? Blocks.DYED_TERRACOTTA.pick(DyeColor.PINK)
                    : Blocks.DYED_TERRACOTTA.pick(DyeColor.ORANGE);
        boolean stripe = ax > 2 && Math.sin(y * 1.25 + ax * .55 - z * .5) > .62 || ax <= 1 && y > 10 && (z & 1) == 0;
        return stripe
                ? Blocks.DYED_TERRACOTTA.pick(DyeColor.BROWN)
                : y % 4 == 1 ? Blocks.SMOOTH_RED_SANDSTONE : Blocks.DYED_TERRACOTTA.pick(DyeColor.ORANGE);
    }

    // ---------------------------------------------------------------- what goes on there

    boolean within(Vec3 p) {
        int x = (int) Math.floor(p.x) - at.getX(),
                y = (int) Math.floor(p.y) - at.getY(),
                z = (int) Math.floor(p.z) - at.getZ();
        return z < 3 && (open(x, y, z) || open(x, y - 1, z) || open(x, y + 1, z));
    }

    @Override
    void tick() {
        if (state() == 3) return;
        if (sinking >= 0) {
            sink();
            return;
        }
        if (state() == 0) show();
        for (var p : players(60))
            if (within(p.position()) && warned.add(p.getUUID())) {
                SpellKit.say(
                        p, state() == 0 ? "\"Touch nothing but the lamp\"" : "\"You have the lamp. Touch nothing\"");
                sound(p.position(), SoundEvents.RAVAGER_AMBIENT, 2, .5f);
                sound(p.position(), SoundEvents.WARDEN_AMBIENT, 1.2f, .7f);
            }
        if (age % 12 == 0) {
            Vec3 m = spot(0, 2, 3);
            level.sendParticles(ParticleTypes.WAX_ON, m.x, m.y, m.z, 2, 1.4, 1, .4, 0);
        }
    }

    private void show() {
        Vec3 c = spot(0, -DEEP + 3.2 + Math.sin(age * .06) * .1, MIDDLE);
        if (lamp == null) lamp = SpellKit.effectItem(level, c, Relics.LAMP, "wonder_lamp");
        if (lamp != null) {
            lamp.setPos(c.x, c.y, c.z);
            SpellKit.poseItem(lamp, new Quaternionf().rotationY(age * .03f), 1.5f, 1.5f, 1.5f);
        }
        if (age % 3 == 0) level.sendParticles(ParticleTypes.END_ROD, c.x, c.y + .4, c.z, 1, .35, .5, .35, .01);
        for (var p : players(60)) {
            if (p.position().distanceTo(c) > 2.4) continue;
            SpellKit.drop(lamp);
            lamp = null;
            become(2);
            MythPlaces.give(p, Relics.LAMP, "Rub it: three wishes");
            return;
        }
    }

    /** A block of the hall was broken: whose, does not matter. */
    void touched(ServerPlayer by, BlockPos q) {
        int x = q.getX() - at.getX(), y = q.getY() - at.getY(), z = q.getZ() - at.getZ();
        if (sinking >= 0 || state() == 3 || y > -2 || !open(x, y, z) && !shell(x, y, z)) return;
        sinking = 0;
        SpellKit.drop(lamp);
        lamp = null;
        for (var p : players(60))
            if (within(p.position())) SpellKit.say(p, "\"You touched the treasure!\" Grab what you can, and run");
        Vec3 c = spot(0, -DEEP + 5, MIDDLE);
        sound(c, SoundEvents.RAVAGER_ROAR, 8, .45f);
        sound(c, SoundEvents.WARDEN_ROAR, 6, .6f);
    }

    /** The lava's top layer by now, counted from the hall's floor; below nothing before it comes. */
    int lava() {
        return sinking < GRACE ? -1 : (sinking - GRACE) / RISE;
    }

    private void sink() {
        sinking++;
        // Dust and stones from the roof, on everybody still in there.
        if (sinking % 5 == 0) {
            var crumbs = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SANDSTONE.defaultBlockState());
            for (var p : players(60)) {
                if (!within(p.position())) continue;
                level.sendParticles(crumbs, p.getX(), p.getY() + 4, p.getZ(), 26, 3, .3, 3, .1);
                if (sinking % 25 == 0) sound(p.position(), SoundEvents.GENERIC_EXPLODE.value(), 1.2f, .5f);
                if (sinking < GRACE && sinking % 40 == 0)
                    SpellKit.say(p, "The floor cracks in " + Math.max(1, (GRACE - sinking) / 20));
            }
            for (int i = 0; i < 3; i++) {
                double a = level.getRandom().nextDouble() * Math.PI * 2,
                        r = Math.sqrt(level.getRandom().nextDouble()) * 13;
                Vec3 c = spot(Math.cos(a) * r, -DEEP + .3, MIDDLE + Math.sin(a) * r);
                level.sendParticles(ParticleTypes.LAVA, c.x, c.y, c.z, 5, .3, .1, .3, 0);
            }
        }
        int layer = lava();
        if (layer >= 0 && (sinking - GRACE) % RISE == 0) {
            if (layer >= DEEP) {
                seal();
                return;
            }
            int y = -DEEP + layer;
            for (int x = -ROOM; x <= ROOM; x++) {
                int bx = x;
                MythPlaces.later(() -> {
                    for (int z = MIDDLE - ROOM; z <= 0; z++) {
                        BlockPos q = at.offset(bx, y, z);
                        if (open(bx, y, z)
                                && (level.getBlockState(q).isAir()
                                        || level.getBlockState(q).canBeReplaced()
                                        || level.getBlockState(q).is(net.minecraft.tags.BlockTags.WOOL_CARPETS)))
                            MythPlaces.set(level, q, Blocks.LAVA);
                    }
                });
            }
            sound(spot(0, y, MIDDLE), SoundEvents.LAVA_AMBIENT, 5, .6f);
        }
    }

    /** The mouth shuts, and there is nothing under the sand but sand. */
    private void seal() {
        become(3);
        sinking = -1;
        for (var p : players(60))
            if (within(p.position())) {
                Vec3 out = spot(0, .2, 9);
                p.teleportTo(out.x, out.y, out.z);
            }
        BlockState sand = Blocks.SANDSTONE.defaultBlockState();
        for (int x = -ROOM; x <= ROOM; x++)
            for (int z = MIDDLE - ROOM; z <= 4; z++) {
                int bx = x, bz = z;
                MythPlaces.later(() -> {
                    for (int y = -DEEP; y <= 4; y++)
                        if (open(bx, y, bz)) MythPlaces.set(level, at.offset(bx, y, bz), sand);
                });
            }
        Vec3 m = spot(0, 2, 5);
        sound(m, SoundEvents.RAVAGER_ROAR, 6, .4f);
        level.sendParticles(ParticleTypes.EXPLOSION, m.x, m.y, m.z, 12, 2, 1.5, 1, 0);
        for (var p : players(60)) SpellKit.say(p, "The tiger shuts its mouth for good");
    }

    int sinking() {
        return sinking;
    }

    @Override
    void close() {
        SpellKit.drop(lamp);
        lamp = null;
        if (sinking >= 0) seal();
    }
}
