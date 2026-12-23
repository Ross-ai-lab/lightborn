package lightborn;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.illager.Vindicator;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * The Beanstalk: seventy blocks of twisting stalk with a dewdrop on each great leaf that throws you up to the next, and
 * on top a cloud where a giant snores in his bed. On his table sits the {@link Relics#GOOSE}. Walk and he stirs, run and he
 * wakes; crouch, and she is yours without a blow.
 */
final class MythBeanstalk extends MythPlaces.Scene {
    /** The cloud's floor over the ground, the leaves on the way, the height from one to the next. */
    static final int CLOUD = 76, LEAVES = 6, RISE = 12;

    static final int ISLE = 23;
    /** The cloud's middle lies north of the stalk, which comes up at its rim. */
    static final int NORTH = -21;

    static final float LOUD = 100;

    private Vindicator giant;
    /** Him in his bed: a creature that lies down is drawn from a few blocks away only, so this is a body of its own. */
    private Display.ItemDisplay asleep;

    private Display.ItemDisplay goose;
    private final Map<UUID, Vec3> steps = new HashMap<>();
    private final Map<UUID, Integer> thrown = new HashMap<>();
    private final Map<UUID, Double> mana = new HashMap<>();
    private final ServerBossEvent bar = new ServerBossEvent(
            UUID.randomUUID(),
            Component.literal("The giant sleeps"),
            BossEvent.BossBarColor.GREEN,
            BossEvent.BossBarOverlay.NOTCHED_10);
    private float noise;
    private boolean awake;

    MythBeanstalk(ServerLevel level, MythPlaces.Site site) {
        super(level, site);
    }

    // ---------------------------------------------------------------- the stalk

    private static double sway(int y) {
        return 1.6 * Math.min(1, y / 12.0);
    }

    private static Vec3 stem(int y) {
        return new Vec3(Math.cos(y * .16) * sway(y), y, Math.sin(y * .16) * sway(y));
    }

    /** The middle of a leaf; the first is the ground's own, the one after the last lies on the cloud. */
    static Vec3 leaf(int i) {
        if (i > LEAVES) return new Vec3(-7, CLOUD, -5); // Past the stalk, not into it.
        double a = Math.PI / 2 - (LEAVES - i) * Math.toRadians(76);
        return new Vec3(Math.cos(a) * 7, i * RISE, Math.sin(a) * 7);
    }

    static void build(ServerLevel level, BlockPos at) {
        for (int y = -6; y <= CLOUD + 9; y++) {
            int h = y;
            MythPlaces.later(() -> trunk(level, at, h));
        }
        for (int i = 0; i <= LEAVES; i++) {
            int n = i;
            MythPlaces.later(() -> spread(level, at, n));
        }
        for (int x = -ISLE - 2; x <= ISLE + 2; x++) {
            int bx = x;
            MythPlaces.later(() -> cloud(level, at, bx));
        }
        MythPlaces.later(() -> bed(level, at));
        MythPlaces.later(() -> table(level, at));
        MythPlaces.later(() -> odds(level, at));
    }

    private static void trunk(ServerLevel level, BlockPos at, int y) {
        Vec3 c = stem(y);
        double r = y < 4 ? 3.4 - y * .15 : y > CLOUD ? Math.max(.8, 2.4 - (y - CLOUD) * .2) : 2.4;
        for (int x = -7; x <= 7; x++)
            for (int z = -7; z <= 7; z++) {
                double d = Math.hypot(x - c.x, z - c.z);
                BlockPos q = at.offset(x, y, z);
                if (d <= r) {
                    double twist = Math.sin(Math.atan2(z - c.z, x - c.x) * 2 + y * .45);
                    MythPlaces.set(
                            level,
                            q,
                            twist > .55
                                    ? Blocks.DYED_TERRACOTTA.pick(DyeColor.LIME)
                                    : MythPlaces.chance(q, 1) < .25
                                            ? Blocks.MOSS_BLOCK
                                            : Blocks.DYED_TERRACOTTA.pick(DyeColor.GREEN));
                } else if (y >= 0 && d <= r + 1.5 && level.getBlockState(q).canBeReplaced()) {
                    // A ladder of vines all the way, for whoever would rather climb.
                    BlockState vine = Blocks.VINE.defaultBlockState();
                    boolean clings = false;
                    for (var side : MythPlaces.SIDES)
                        if (Math.hypot(x + side.getStepX() - c.x, z + side.getStepZ() - c.z) <= r) {
                            vine = vine.setValue(VineBlock.PROPERTY_BY_DIRECTION.get(side), true);
                            clings = true;
                        }
                    if (clings && (y < 4 || MythPlaces.chance(q.atY(0), 2) < .5)) MythPlaces.set(level, q, vine);
                }
            }
    }

    /** One great leaf, cupped, its rib running back to the stalk, and the dewdrop on it. */
    private static void spread(ServerLevel level, BlockPos at, int i) {
        Vec3 c = leaf(i);
        int y = (int) c.y;
        var green = Blocks.AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        if (i > 0) {
            for (int x = -4; x <= 4; x++)
                for (int z = -4; z <= 4; z++) {
                    double d = Math.hypot(x, z);
                    if (d > 4.2) continue;
                    BlockPos q = at.offset((int) Math.round(c.x) + x, y - 1, (int) Math.round(c.z) + z);
                    if (level.getBlockState(q).canBeReplaced()) MythPlaces.set(level, q, green);
                    if (d > 3.3 && level.getBlockState(q.above()).canBeReplaced())
                        MythPlaces.set(level, q.above(), green);
                }
            Vec3 s = stem(y - 3);
            for (int k = 0; k <= 10; k++) {
                Vec3 q = s.lerp(new Vec3(c.x, y - 1, c.z), k / 10.0);
                MythPlaces.set(
                        level,
                        at.offset((int) Math.round(q.x), (int) Math.round(q.y), (int) Math.round(q.z)),
                        Blocks.DYED_TERRACOTTA.pick(DyeColor.GREEN));
            }
        }
        for (int x = -1; x <= 1; x++)
            for (int z = -1; z <= 1; z++) {
                BlockPos q = at.offset((int) Math.round(c.x) + x, y - 1, (int) Math.round(c.z) + z);
                MythPlaces.set(
                        level, q, x == 0 && z == 0 ? Blocks.SLIME_BLOCK : Blocks.STAINED_GLASS.pick(DyeColor.LIME));
                for (int up = 1; up <= 3; up++) MythPlaces.set(level, q.above(up), Blocks.AIR);
            }
    }

    // ---------------------------------------------------------------- the cloud

    private static void cloud(ServerLevel level, BlockPos at, int x) {
        for (int z = -ISLE - 2; z <= ISLE + 2; z++) {
            double a = Math.atan2(z, x), rim = ISLE + Math.sin(a * 5) * 1.4 + Math.sin(a * 9 + 1) * 1.1;
            double d = Math.hypot(x, z) / rim;
            if (d > 1) continue;
            // Nothing over the last leaves: a head bumped there is a long way down.
            if (z + NORTH > -1 && Math.hypot(x, z + NORTH) > 3.4) continue;
            int deep = 1 + (int) Math.round((1 - d * d) * 6 + MythPlaces.chance(at.offset(x / 3, 0, z / 3), 3) * 2);
            for (int k = 0; k < deep; k++) {
                BlockPos q = at.offset(x, CLOUD - 1 - k, z + NORTH);
                if (!level.getBlockState(q).canBeReplaced()) continue;
                MythPlaces.set(
                        level,
                        q,
                        k == 0
                                ? MythPlaces.pick(
                                        q,
                                        4,
                                        Blocks.SNOW_BLOCK,
                                        Blocks.WOOL.pick(DyeColor.WHITE),
                                        Blocks.WOOL.pick(DyeColor.WHITE))
                                : k == deep - 1
                                        ? Blocks.WOOL.pick(DyeColor.LIGHT_GRAY)
                                        : MythPlaces.pick(q, 4, Blocks.WOOL.pick(DyeColor.WHITE), Blocks.SNOW_BLOCK));
            }
            // Puffs along the rim keep a careless step from being the last.
            if (d > .9 && Math.hypot(x, z + NORTH) > 11)
                for (int k = 0; k < 1 + (int) (MythPlaces.chance(at.offset(x, 0, z), 5) * 2.4); k++)
                    MythPlaces.set(level, at.offset(x, CLOUD + k, z + NORTH), Blocks.WOOL.pick(DyeColor.WHITE));
        }
    }

    private static void box(
            ServerLevel level, BlockPos at, int x0, int y0, int z0, int x1, int y1, int z1, BlockState s) {
        for (int x = x0; x <= x1; x++)
            for (int y = y0; y <= y1; y++)
                for (int z = z0; z <= z1; z++) MythPlaces.set(level, at.offset(x, CLOUD + y, z + NORTH), s);
    }

    private static void box(ServerLevel level, BlockPos at, int x0, int y0, int z0, int x1, int y1, int z1, Block b) {
        box(level, at, x0, y0, z0, x1, y1, z1, b.defaultBlockState());
    }

    /** His bed, along the west side: he lies on his back with his head to the north. */
    private static void bed(ServerLevel level, BlockPos at) {
        box(level, at, -15, 0, -9, -8, 0, 7, Blocks.SPRUCE_PLANKS);
        box(level, at, -15, 1, -9, -8, 1, 7, Blocks.WOOL.pick(DyeColor.WHITE));
        box(level, at, -14, 2, -8, -9, 2, -6, Blocks.WOOL.pick(DyeColor.LIGHT_BLUE));
        for (int[] post : new int[][] {{-16, -10}, {-7, -10}, {-16, 8}, {-7, 8}})
            box(level, at, post[0], 0, post[1], post[0], post[1] < 0 ? 7 : 3, post[1], Blocks.STRIPPED_SPRUCE_LOG);
        box(level, at, -15, 1, -10, -8, 6, -10, Blocks.SPRUCE_PLANKS);
        box(level, at, -15, 1, 8, -8, 2, 8, Blocks.SPRUCE_PLANKS);
        for (int s = -1; s <= 1; s += 2)
            MythPlaces.set(level, at.offset(s < 0 ? -16 : -7, CLOUD + 8, NORTH - 10), Blocks.LANTERN);
    }

    /** The table on the east side, as high as a house; the fork leaning on it is the way up. */
    private static void table(ServerLevel level, BlockPos at) {
        for (int[] leg : new int[][] {{5, -8}, {14, -8}, {5, 1}, {14, 1}})
            box(level, at, leg[0], 0, leg[1], leg[0] + 1, 6, leg[1] + 1, Blocks.STRIPPED_DARK_OAK_LOG);
        box(level, at, 4, 7, -9, 16, 7, 3, Blocks.DARK_OAK_PLANKS);
        box(level, at, 7, 8, -9, 13, 8, 3, Blocks.WOOL.pick(DyeColor.RED));
        // The goose's nest of straw in the middle.
        box(level, at, 9, 8, -4, 11, 8, -2, Blocks.HAY_BLOCK);
        // A mug, a loaf and a candle, all to his measure.
        for (int y = 8; y <= 11; y++)
            for (int x = 0; x <= 3; x++)
                for (int z = 0; z <= 3; z++)
                    if (x == 0 || z == 0 || x == 3 || z == 3 || y == 8)
                        if (!((x == 0 || x == 3) && (z == 0 || z == 3)))
                            box(level, at, 13 + x - 1, y, 0 + z - 1, 13 + x - 1, y, z - 1, Blocks.TERRACOTTA);
        box(level, at, 13, 10, 0, 14, 10, 1, Blocks.WATER);
        box(level, at, 5, 8, 0, 8, 9, 1, Blocks.DYED_TERRACOTTA.pick(DyeColor.BROWN));
        box(level, at, 5, 10, 0, 7, 10, 1, Blocks.DYED_TERRACOTTA.pick(DyeColor.ORANGE));
        box(level, at, 13, 8, -8, 14, 12, -7, Blocks.CALCITE);
        box(level, at, 13, 13, -8, 14, 13, -7, Blocks.SHROOMLIGHT);
        // The fork: rungs of iron with a ladder up its back.
        for (int y = 0; y <= 8; y++) {
            box(level, at, 3, y, -3, 3, y, -3, Blocks.IRON_BLOCK);
            box(
                    level,
                    at,
                    2,
                    y,
                    -3,
                    2,
                    y,
                    -3,
                    Blocks.LADDER
                            .defaultBlockState()
                            .setValue(
                                    net.minecraft.world.level.block.LadderBlock.FACING,
                                    net.minecraft.core.Direction.WEST));
        }
        // His stool.
        box(level, at, 8, 3, 7, 12, 3, 11, Blocks.SPRUCE_PLANKS);
        for (int[] leg : new int[][] {{8, 7}, {12, 7}, {8, 11}, {12, 11}})
            box(level, at, leg[0], 0, leg[1], leg[0], 2, leg[1], Blocks.STRIPPED_SPRUCE_LOG);
    }

    /** His boots by the bed, and a rug between: wool does not creak. */
    private static void odds(ServerLevel level, BlockPos at) {
        for (int k = 0; k <= 4; k += 4) {
            box(level, at, -5, 0, 2 + k, -2, 1, 4 + k, Blocks.WOOL.pick(DyeColor.BROWN));
            box(level, at, -5, 2, 2 + k, -4, 4, 4 + k, Blocks.WOOL.pick(DyeColor.BROWN));
            box(level, at, -5, 5, 2 + k, -4, 5, 4 + k, Blocks.WOOL.pick(DyeColor.ORANGE));
        }
        for (int x = -4; x <= 1; x++)
            for (int z = -9; z <= -1; z++)
                box(
                        level,
                        at,
                        x,
                        -1,
                        z,
                        x,
                        -1,
                        z,
                        (x + z & 1) == 0 ? Blocks.WOOL.pick(DyeColor.PURPLE) : Blocks.WOOL.pick(DyeColor.MAGENTA));
        box(
                level,
                at,
                6,
                0,
                -14,
                6,
                6,
                -14,
                Blocks.OAK_LOG
                        .defaultBlockState()
                        .setValue(RotatedPillarBlock.AXIS, net.minecraft.core.Direction.Axis.Y));
        box(level, at, 5, 7, -15, 7, 9, -13, Blocks.IRON_BLOCK);
    }

    // ---------------------------------------------------------------- what goes on there

    @Override
    void tick() {
        for (var p : players(12)) bounce(p);
        if (state() < 2) nest();
        if (state() == 1 || state() == 2 && giant == null && asleep == null) {
            bar.removeAllPlayers();
            return;
        }
        var up = players(60).stream().filter(p -> aloft(p.position())).toList();
        for (var p : level.players())
            if (up.contains(p)) bar.addPlayer(p);
            else bar.removePlayer(p);
        if (giant == null) {
            if (asleep == null) asleep = SpellKit.effectItem(level, bed(1), Relics.GOOSE, "sleeping_giant");
            if (asleep != null) {
                float breath = 1 + (float) Math.sin(age * Math.PI * 2 / SNORE) * .035f;
                Vec3 lies = bed(breath);
                asleep.setPos(lies.x, lies.y, lies.z);
                SpellKit.poseItem(asleep, new Quaternionf().rotationY((float) Math.PI), 5, 5 * breath, 5);
            }
            listen(up);
            return;
        }
        if (!giant.isAlive()) {
            bar.removeAllPlayers();
            for (var p : up) SpellKit.say(p, "The giant has fallen");
            if (!up.isEmpty())
                MythPlaces.hoard(level, up.getFirst(), giant.position().add(0, 1, 0), 10);
            giant = null;
            if (state() == 0) become(1);
            return;
        }
        rage(up);
    }

    /** One breath, in and out, in ticks. */
    private static final int SNORE = 70;

    /** The middle of his body when a breath has made it this much taller. */
    private Vec3 bed(float breath) {
        return spot(-11.5, CLOUD + 2 + 2.5 * breath, NORTH - .4);
    }

    boolean aloft(Vec3 p) {
        return p.y > at.getY() + CLOUD - 4 && Math.hypot(p.x - at.getX(), p.z - at.getZ() - NORTH) < ISLE + 6;
    }

    /** A dewdrop throws you to the next leaf: straight up first, then over. */
    private void bounce(ServerPlayer p) {
        Integer last = thrown.get(p.getUUID());
        if (last != null && age - last < 30 || p.isShiftKeyDown() || !p.onGround()) return;
        for (int i = 0; i <= LEAVES; i++) {
            Vec3 c = leaf(i);
            Vec3 from = new Vec3(at.getX() + .5 + Math.round(c.x), at.getY() + c.y, at.getZ() + .5 + Math.round(c.z));
            if (Math.abs(p.getX() - from.x) > 1.5
                    || Math.abs(p.getZ() - from.z) > 1.5
                    || Math.abs(p.getY() - from.y) > .6) continue;
            thrown.put(p.getUUID(), age);
            Vec3 to = spot(0, 0, 0).add(leaf(i + 1));
            SpellKit.push(p, new Vec3(0, last(i) ? 1.35 : 1.62, 0));
            p.resetFallDistance();
            p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 70, 0, false, false, true));
            sound(p.position(), SoundEvents.SLIME_BLOCK_FALL, 1, .7f);
            sound(p.position(), SoundEvents.BREEZE_JUMP, .8f, 1.2f);
            level.sendParticles(ParticleTypes.ITEM_SLIME, p.getX(), p.getY() + .1, p.getZ(), 24, .7, .1, .7, .1);
            Scheduler.later(15, () -> {
                if (!p.isAlive() || p.getY() < from.y + 3) return;
                Vec3 way = to.subtract(p.position());
                double flat = Math.hypot(way.x, way.z);
                // What is left of a push after the air has had its share: about eleven times its first tick.
                double push = Math.min(1.3, flat / 9.5);
                SpellKit.push(p, new Vec3(way.x / Math.max(.01, flat) * push, .16, way.z / Math.max(.01, flat) * push));
                level.sendParticles(ParticleTypes.GUST, p.getX(), p.getY(), p.getZ(), 1, 0, 0, 0, 0);
            });
            return;
        }
    }

    private static boolean last(int i) {
        return i == LEAVES;
    }

    /** Feet, falls and spells add to the noise; stillness lets it die away. */
    private void listen(java.util.List<ServerPlayer> up) {
        Vec3 head = spot(-11, CLOUD + 3, NORTH - 6);
        for (var p : up) {
            Vec3 was = steps.put(p.getUUID(), p.position());
            Double had = mana.put(p.getUUID(), (double) Progression.mana(p));
            if (was == null || p.isCreative()) continue;
            double moved = p.position().subtract(was).multiply(1, 0, 1).length();
            double near = Math.clamp(1.5 - p.position().distanceTo(head) / 32, .4, 1.4);
            if (moved > .02 && !p.isShiftKeyDown()) noise += (float) (near * (p.isSprinting() ? 1.5 : .55));
            // Whoever swings at him in his bed finds out soon enough.
            if (p.isSwinging() && p.position().distanceTo(spot(-11.5, CLOUD + 3, NORTH)) < 11) noise += 4;
            if (p.position().y - was.y < -.55) noise += (float) (near * 1.4);
            if (had != null && had - Progression.mana(p) > 4) noise += (float) (near * 22);
        }
        noise = Math.max(0, noise - .16f);
        bar.setProgress(Math.clamp(noise / LOUD, 0, 1));
        bar.setName(Component.literal(
                        noise > 70
                                ? "The giant is about to wake!"
                                : noise > 35 ? "The giant stirs" : "The giant sleeps: crouch")
                .withStyle(
                        noise > 70 ? ChatFormatting.RED : noise > 35 ? ChatFormatting.YELLOW : ChatFormatting.WHITE));
        bar.setColor(
                noise > 70
                        ? BossEvent.BossBarColor.RED
                        : noise > 35 ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.GREEN);
        if (age % SNORE == SNORE / 2) {
            sound(head, SoundEvents.PANDA_SNEEZE, 3, .4f);
            sound(head, SoundEvents.RAVAGER_AMBIENT, 2.5f, .45f);
            level.sendParticles(ParticleTypes.CLOUD, head.x, head.y + 1.5, head.z, 14, .4, .3, .4, .03);
        }
        if (noise >= LOUD && !up.isEmpty()) wake(up);
    }

    private void wake(java.util.List<ServerPlayer> up) {
        Vec3 by = spot(-3, CLOUD + .1, NORTH + 1);
        giant = MythPlaces.call(level, EntityTypes.VINDICATOR, by, -90);
        if (giant == null) return;
        awake = true;
        SpellKit.drop(asleep);
        asleep = null;
        giant.getAttribute(Attributes.SCALE).setBaseValue(5);
        giant.getAttribute(Attributes.MAX_HEALTH).setBaseValue(220);
        giant.setHealth(220);
        giant.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(5);
        giant.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(.9);
        giant.getAttribute(Attributes.STEP_HEIGHT).setBaseValue(3);
        giant.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(60);
        giant.setItemInHand(
                net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_AXE));
        giant.setDropChance(net.minecraft.world.entity.EquipmentSlot.MAINHAND, 0);
        for (var p : up) {
            SpellKit.say(p, "Fee-fi-fo-fum!");
            if (!p.isCreative()) giant.setTarget(p);
        }
        sound(giant.position(), SoundEvents.RAVAGER_ROAR, 6, .4f);
        level.sendParticles(ParticleTypes.CLOUD, by.x, by.y + .3, by.z, 80, 3, .2, 3, .12);
    }

    private void rage(java.util.List<ServerPlayer> up) {
        bar.setName(Component.literal("The Giant").withStyle(ChatFormatting.RED));
        bar.setColor(BossEvent.BossBarColor.RED);
        bar.setProgress(Math.clamp(giant.getHealth() / giant.getMaxHealth(), 0, 1));
        // Off his cloud he falls, as in the story.
        if (giant.getY() < at.getY() + CLOUD - 12 && giant.onGround()) {
            level.sendParticles(
                    ParticleTypes.EXPLOSION_EMITTER, giant.getX(), giant.getY(), giant.getZ(), 3, 2, .5, 2, 0);
            sound(giant.position(), SoundEvents.GENERIC_EXPLODE.value(), 5, .5f);
            for (var p : players(80)) SpellKit.say(p, "The ground shakes. The giant has fallen");
            if (!players(80).isEmpty())
                MythPlaces.hoard(level, players(80).getFirst(), giant.position().add(0, 1, 0), 10);
            giant.discard();
            giant = null;
            bar.removeAllPlayers();
            if (state() == 0) become(1);
            return;
        }
        if (giant.getTarget() == null && age % 20 == 0) for (var p : up) if (!p.isCreative()) giant.setTarget(p);
        // Each step of his is felt.
        if (giant.getDeltaMovement().horizontalDistance() > .04 && age % 12 == 0) {
            sound(giant.position(), SoundEvents.RAVAGER_STEP, 3, .5f);
            level.sendParticles(
                    ParticleTypes.CLOUD, giant.getX(), giant.getY() + .1, giant.getZ(), 10, 1.4, .1, 1.4, .02);
        }
    }

    private void nest() {
        Vec3 c = spot(10, CLOUD + 9.55, NORTH - 3);
        if (goose == null) {
            if (!watched()) return;
            goose = SpellKit.effectItem(level, c, Relics.GOOSE, "golden_goose");
        }
        if (goose != null) {
            goose.setPos(c.x, c.y + Math.abs(Math.sin(age * .08)) * .08, c.z);
            SpellKit.poseItem(
                    goose,
                    new Quaternionf().rotationY((float) (Math.PI / 2 + Math.sin(age * .03) * .5)),
                    1.6f,
                    1.6f,
                    1.6f);
        }
        if (age % 6 == 0) level.sendParticles(ParticleTypes.WAX_ON, c.x, c.y, c.z, 1, .5, .5, .5, 0);
        for (var p : players(40)) {
            if (p.getEyePosition().subtract(0, .8, 0).distanceTo(c) > 2.2) continue;
            SpellKit.drop(goose);
            goose = null;
            become(2);
            MythPlaces.give(p, Relics.GOOSE, "She lays Sparks while you carry her");
            sound(c, SoundEvents.CHICKEN_HURT_BABY.value(), 1.5f, .5f);
            if (!awake) {
                noise += 30;
                SpellKit.say(p, "She honks. Hush, and away with you!");
            }
            return;
        }
    }

    Vindicator giant() {
        return giant;
    }

    boolean roused() {
        return awake;
    }

    float noise() {
        return noise;
    }

    @Override
    void close() {
        SpellKit.drop(asleep);
        asleep = null;
        SpellKit.drop(goose);
        goose = null;
        bar.removeAllPlayers();
        if (giant != null) giant.discard();
        giant = null;
    }
}
