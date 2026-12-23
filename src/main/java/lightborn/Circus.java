package lightborn;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * A travelling circus: a striped tent on open ground by day, with a ringmaster and two acts. In the ring balloons rise for
 * thirty seconds and burst at any blow, arrow or spell; outside a cannon fires whoever climbs into it through three hoops
 * in the sky. Each act pays bronze, silver or gold, once a player, and gold in both wins the ringmaster's own whistle. At
 * dusk it packs up and leaves the grass as it was.
 */
final class Circus extends WorldEvents.Event {
    static final int R = 12, STAY = 10800, SHOW = 600, BALLOONS = 16, SHOTS = 3;
    static final double POWER = 3.1;

    /** The way in, and the middle of the ring. */
    private static final Vec3 GUN = new Vec3(-17, 2.2, 15);

    /** What somebody has won so far in each act: 0 nothing yet, 1 to 3 bronze to gold. */
    private static final class Guest {
        int balloons, cannon, shots, hoops;
        boolean prized;
    }

    private final Map<UUID, Guest> guests = new HashMap<>();
    private final Map<Mob, Display.ItemDisplay> balloons = new HashMap<>();
    private final List<Display> things = new ArrayList<>();
    private final List<Display.ItemDisplay> hoops = new ArrayList<>();
    private net.minecraft.world.entity.npc.villager.Villager master;
    private Display.ItemDisplay coat;
    private boolean built;

    /** The balloon act: who plays, ticks left, popped. */
    private ServerPlayer star;

    private int show, popped, risen, asked;

    /** The cannon: who sits in it, how far the fuse has burnt, and the flight after. */
    private ServerPlayer shell;

    private int fuse, flight = -1;
    /** Where the flyer was a tick ago: the server never learns a player's speed, only where they are. */
    private Vec3 was = Vec3.ZERO;

    private final Set<Integer> passed = new HashSet<>();
    private float ideal, lift;
    private int music;

    Circus(ServerLevel level, BlockPos at) {
        super(level, at);
        for (int r = 0; r <= R + 1; r++) {
            int ring = r;
            MythPlaces.later(() -> tent(ring));
        }
        MythPlaces.later(this::ring);
        MythPlaces.later(this::light);
        MythPlaces.later(this::outside);
        MythPlaces.later(() -> {
            ground.join();
            ground.keep();
            built = true;
            furnish();
        });
        for (var p : players(130))
            level.playSound(
                    null,
                    p.blockPosition(),
                    SoundEvents.FIREWORK_ROCKET_LAUNCH,
                    net.minecraft.sounds.SoundSource.AMBIENT,
                    1,
                    1);
    }

    /** Level natural ground, by day, near a player. */
    static BlockPos find(ServerLevel level, ServerPlayer p) {
        if (LightDragons.night(level) || level.getOverworldClockTime() % 24000 > 8000) return null;
        for (int i = 0; i < 40; i++) {
            double a = level.getRandom().nextDouble() * Math.PI * 2,
                    r = 44 + level.getRandom().nextInt(50);
            int x = (int) (p.getX() + Math.cos(a) * r), z = (int) (p.getZ() + Math.sin(a) * r);
            int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE, sum = 0, n = 0;
            boolean ok = true;
            for (int dx = -21; dx <= 18 && ok; dx += 3)
                for (int dz = -15; dz <= 21 && ok; dz += 3) {
                    if (!level.hasChunkAt(new BlockPos(x + dx, 64, z + dz))) {
                        ok = false;
                        break;
                    }
                    var top = TreasureHunt.top(level, x + dx, z + dz);
                    ok = TreasureHunt.natural(level, top);
                    low = Math.min(low, top.getY());
                    high = Math.max(high, top.getY());
                    ok &= high - low <= 5;
                    sum += top.getY();
                    n++;
                }
            if (ok) return new BlockPos(x, Math.round(sum / (float) n) + 1, z);
        }
        return null;
    }

    // ---------------------------------------------------------------- the tent

    private static Block wool(DyeColor c) {
        return Blocks.WOOL.pick(c);
    }

    private static boolean red(double x, double z) {
        return Math.floorMod((int) Math.floor((Math.atan2(z, x) + Math.PI) / (Math.PI / 8)), 2) == 0;
    }

    private static Block stripe(double x, double z) {
        return wool(red(x, z) ? DyeColor.RED : DyeColor.WHITE);
    }

    private void put(int x, int y, int z, BlockState s) {
        ground.set(at.offset(x, y, z), s);
    }

    private void put(int x, int y, int z, Block b) {
        put(x, y, z, b.defaultBlockState());
    }

    /** Levels one column: nothing above the floor, ground right under it. */
    private void clear(int x, int z, int up, Block floor) {
        for (int y = up; y >= 0; y--)
            if (!level.getBlockState(at.offset(x, y, z)).isAir()) put(x, y, z, Blocks.AIR);
        put(x, -1, z, floor);
        for (int y = -2; y > -9; y--) {
            var s = level.getBlockState(at.offset(x, y, z));
            if (!MythPlaces.soft(s) && s.getFluidState().isEmpty()) break;
            put(x, y, z, Blocks.DIRT);
        }
    }

    private void tent(int ring) {
        for (int x = -R - 1; x <= R + 1; x++)
            for (int z = -R - 1; z <= R + 1; z++) {
                double d = Math.hypot(x, z);
                if ((int) Math.round(d) != ring || d > R + 1.4) continue;
                boolean in = d < R - .5, wall = !in && d < R + .5;
                clear(x, z, 19, in ? floor(x, z, d) : Blocks.GRASS_BLOCK);
                boolean door = z > 0 && Math.abs(x) <= 2;
                if (wall)
                    for (int y = 0; y < 6; y++) {
                        if (door && y < 4) continue;
                        put(x, y, z, y == 5 ? wool(DyeColor.YELLOW) : stripe(x, z));
                    }
                // The roof hangs from the mast in a long curve.
                double h = 6 + 11 * Math.pow(Math.max(0, 1 - d / (R + 1.4)), 1.35),
                        inner = 6 + 11 * Math.pow(Math.max(0, 1 - (d + 1) / (R + 1.4)), 1.35);
                for (int y = (int) Math.floor(inner); y <= (int) Math.floor(h); y++)
                    if (y >= 5) put(x, y, z, stripe(x, z));
                // A scalloped hem round the eaves.
                if (d > R + .5 && red(x, z)) put(x, 5, z, wool(DyeColor.YELLOW));
            }
    }

    private static Block floor(int x, int z, double d) {
        if (d < 1.5) return Blocks.CONCRETE.pick(DyeColor.YELLOW);
        if (d < 7.5) {
            // A great star in the sand.
            double a = Math.atan2(z, x), star = 4.4 + 2.2 * Math.cos(a * 5 + Math.PI / 2);
            return d < star ? Blocks.RED_SAND : Blocks.SAND;
        }
        return d < 8.5 ? Blocks.CONCRETE.pick(DyeColor.RED) : Blocks.SPRUCE_PLANKS;
    }

    private void ring() {
        for (int x = -R; x <= R; x++)
            for (int z = -R; z <= R; z++) {
                double d = Math.hypot(x, z);
                boolean way = z > 0 && Math.abs(x) <= 2;
                // Seats in two rows behind the ring, all looking in.
                if (!way && d >= 9.5 && d < R - .5) {
                    int row = d < 10.5 ? 0 : 1;
                    var in = Direction.getApproximateNearest(-x, 0, -z);
                    if (row == 1) put(x, 0, z, Blocks.SPRUCE_PLANKS);
                    put(
                            x,
                            row,
                            z,
                            Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, in.getOpposite()));
                }
                if (!way && d >= 7.5 && d < 8.5)
                    put(x, 0, z, Blocks.CARPET.pick(red(x, z) ? DyeColor.RED : DyeColor.YELLOW));
            }
        for (int y = 14; y <= 22; y++) put(0, y, 0, y < 19 ? Blocks.STRIPPED_SPRUCE_LOG : Blocks.SPRUCE_FENCE);
        for (int i = 1; i <= 4; i++)
            for (int y = 0; y < 2; y++) put(i, 21 + y - i / 3, 0, wool(i % 2 == 0 ? DyeColor.YELLOW : DyeColor.RED));
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4 + .39;
            int x = (int) Math.round(Math.cos(a) * 8), z = (int) Math.round(Math.sin(a) * 8);
            int y = 7;
            while (y < 18 && level.getBlockState(at.offset(x, y, z)).isAir()) y++;
            put(
                    x,
                    y - 1,
                    z,
                    Blocks.LANTERN
                            .defaultBlockState()
                            .setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true));
        }
    }

    /** The ring is a stage: bright, whatever the sky does. */
    private void light() {
        for (int i = 0; i < 6; i++) {
            double a = i * Math.PI / 3;
            put((int) Math.round(Math.cos(a) * 6), 4, (int) Math.round(Math.sin(a) * 6), Blocks.LIGHT);
        }
        put(1, 9, 1, Blocks.LIGHT);
    }

    private void outside() {
        // The way in: a carpet between lamps and hay.
        for (int z = R + 2; z <= R + 8; z++)
            for (int x = -2; x <= 2; x++) {
                clear(
                        x,
                        z,
                        12,
                        Math.abs(x) == 2 ? Blocks.CONCRETE.pick(DyeColor.YELLOW) : Blocks.CONCRETE.pick(DyeColor.RED));
            }
        for (int s : new int[] {-1, 1})
            for (int z : new int[] {R + 2, R + 8}) {
                for (int y = 0; y < 4; y++) put(s * 3, y, z, y == 0 ? Blocks.HAY_BLOCK : Blocks.SPRUCE_FENCE);
                put(s * 3, 4, z, Blocks.LANTERN);
            }
        // The cannon's stand.
        int gx = (int) GUN.x, gz = (int) GUN.z;
        for (int x = -3; x <= 3; x++)
            for (int z = -3; z <= 3; z++) {
                if (Math.hypot(x, z) > 3.6) continue;
                clear(gx + x, gz + z, 14, Blocks.CONCRETE.pick(DyeColor.RED));
                boolean step = z == 3 && Math.abs(x) <= 1, edge = Math.hypot(x, z) > 2.5;
                if (step) continue;
                put(
                        gx + x,
                        0,
                        gz + z,
                        z == 2 && Math.abs(x) <= 1
                                ? Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH)
                                : (edge ? stripe(x, z) : Blocks.SPRUCE_PLANKS).defaultBlockState());
                if (!edge && z < 2)
                    put(
                            gx + x,
                            1,
                            gz + z,
                            Math.abs(x) + Math.abs(z) == 0
                                    ? Blocks.CONCRETE.pick(DyeColor.BLACK)
                                    : z == 1 ? Blocks.SPRUCE_SLAB : Blocks.SPRUCE_PLANKS);
            }
        // A wagon and some boxes, painted like everything else.
        for (int x = 14; x <= 18; x++)
            for (int z = 8; z <= 10; z++) {
                clear(x, z, 8, Blocks.GRASS_BLOCK);
                boolean end = x == 14 || x == 18;
                put(x, 1, z, Blocks.SPRUCE_PLANKS);
                for (int y = 2; y <= 3; y++)
                    if (end || z != 9)
                        put(
                                x,
                                y,
                                z,
                                end
                                        ? wool(DyeColor.YELLOW)
                                        : y == 2 || x % 2 == 0
                                                ? Blocks.CRIMSON_PLANKS
                                                : Blocks.STAINED_GLASS.pick(DyeColor.YELLOW));
                put(x, 4, z, stripe(x % 2 == 0 ? 1 : -1, .1));
            }
        for (int[] w : new int[][] {{15, 7}, {17, 7}, {15, 11}, {17, 11}}) {
            clear(w[0], w[1], 6, Blocks.GRASS_BLOCK);
            for (int y = 0; y < 2; y++)
                put(w[0], y, w[1], y == 0 ? Blocks.STRIPPED_DARK_OAK_WOOD : Blocks.DARK_OAK_SLAB);
        }
    }

    private void furnish() {
        master = (net.minecraft.world.entity.npc.villager.Villager)
                MythPlaces.call(level, EntityTypes.VILLAGER, spot(0, 0, -3), 0);
        if (master != null) {
            master.setNoAi(true);
            master.setPermanentlyInvulnerable(true);

            master.setCustomName(Component.literal("Ringmaster Barnaby"));
            master.setCustomNameVisible(true);
            master.setItemSlot(EquipmentSlot.HEAD, SkyPirates.hat("top_hat"));
        }
        coat = SpellKit.effectItem(level, spot(0, .72, -3), Items.STICK, "ringmaster_coat");
        if (coat != null) things.add(coat);
        hang(
                spot(0, 3.1, -3),
                "Balloons!\nStand in the ring and crouch.\nPop them all in 30 seconds",
                ChatFormatting.YELLOW,
                .9f);
        hang(
                spot(GUN.x, 5.4, GUN.z),
                "The Human Cannonball!\nClimb in, aim at the hoops, crouch",
                ChatFormatting.YELLOW,
                1);
        hang(spot(0, 8.2, R + 2.5), "BARNABY'S FLYING CIRCUS", ChatFormatting.GOLD, 2.6f);
        var gun = SpellKit.effectItem(level, spot(GUN.x, 1.6, GUN.z - .4), Items.STICK, "circus_cannon");
        if (gun != null) {
            SpellKit.poseItem(gun, new Quaternionf().rotationX(-.6f), 3.4f, 3.4f, 3.4f);
            things.add(gun);
        }
        set();
    }

    private void hang(Vec3 where, String words, ChatFormatting colour, float size) {
        var d = MythPlaces.words(level, where, Component.literal(words).withStyle(colour), size);
        if (d != null) things.add(d);
    }

    // ---------------------------------------------------------------- the show

    @Override
    double reach() {
        return 24;
    }

    private Guest guest(ServerPlayer p) {
        return guests.computeIfAbsent(p.getUUID(), k -> new Guest());
    }

    @Override
    void tick() {
        if (!built) return;
        var near = players(60);
        tune(near);
        if (age % 26 == 0) {
            var r = level.getRandom();
            level.sendParticles(
                    ParticleTypes.FIREWORK,
                    true,
                    true,
                    spot(0, 22, 0).x,
                    spot(0, 22, 0).y,
                    spot(0, 22, 0).z,
                    10,
                    2,
                    1,
                    2,
                    .12);
            Vec3 c = spot(r.nextInt(17) - 8, 5, r.nextInt(17) - 8);
            level.sendParticles(
                    new DustParticleOptions(java.awt.Color.HSBtoRGB(r.nextFloat(), .8f, 1) & 0xFFFFFF, 1.4f),
                    c.x,
                    c.y,
                    c.z,
                    14,
                    1,
                    1,
                    1,
                    0);
        }
        greet(near);
        act(near);
        cannon(near);
    }

    private void greet(List<ServerPlayer> near) {
        if (master == null) return;
        if (coat != null)
            SpellKit.poseItem(
                    coat, SpellShow.facing(Vec3.directionFromRotation(0, master.getYRot())), .94f, .94f, .94f);
        var close = near.stream()
                .min(java.util.Comparator.comparingDouble(master::distanceToSqr))
                .orElse(null);
        if (close == null || close.distanceTo(master) > 14) return;
        float yaw = SunTeam.yawOf(close.position().subtract(master.position()));
        master.setYRot(yaw);
        master.setYHeadRot(yaw);
        master.setYBodyRot(yaw);
        if (age - asked < 500 || star != null || guests.containsKey(close.getUUID()) && age - asked < 3000) return;
        asked = age;
        guest(close);
        SpellKit.say(close, "\"Welcome, welcome! Two acts, two prizes, and one grand prize for gold in both!\"");
        sound(master.position(), SoundEvents.VILLAGER_YES, 1, 1);
    }

    @Override
    boolean talk(net.minecraft.world.entity.Entity who, ServerPlayer p) {
        if (who != master || master == null) return false;
        var g = guest(p);
        String balloon = g.balloons > 0
                ? "You won " + MEDALS[g.balloons] + " with the balloons. "
                : "Crouch in the ring and the balloons rise. ";
        String gun = g.cannon > 0
                ? "The cannon brought you " + MEDALS[g.cannon] + "."
                : g.shots >= SHOTS
                        ? "The cannon is out of powder."
                        : "The cannon outside fires you through three hoops: " + (SHOTS - g.shots) + " flights left.";
        SpellKit.say(p, "\"" + balloon + gun + "\"");
        sound(master.position(), SoundEvents.VILLAGER_YES, 1, 1.1f);
        return true;
    }

    /** An old march of clowns and elephants, a few bars of it, over and over while somebody listens. */
    private void tune(List<ServerPlayer> near) {
        if (near.isEmpty() || age % 3 != 0) return;
        int[] song = {
            12, 11, 10, 11, 10, 9, 8, -1, 7, -1, 6, -1, 7, -1, -1, -1, 9, 8, 7, 8, 7, 6, 5, -1, 4, -1, 3, -1, 4, -1, -1,
                    -1,
            4, -1, 7, -1, 12, -1, -1, 12, 14, -1, 12, -1, 11, -1, 9, -1, 7, -1, 9, 11, 12, -1, 7, -1, 12, -1, -1, -1,
                    -1, -1, -1, -1
        };
        int i = music++ % (song.length + 60);
        if (i >= song.length) return;
        Vec3 c = spot(0, 6, 0);
        if (song[i] >= 0)
            level.playSound(
                    null,
                    c.x,
                    c.y,
                    c.z,
                    SoundEvents.NOTE_BLOCK_FLUTE.value(),
                    net.minecraft.sounds.SoundSource.RECORDS,
                    1.6f,
                    pitch(song[i]));
        if (i % 4 == 0)
            level.playSound(
                    null,
                    c.x,
                    c.y,
                    c.z,
                    SoundEvents.NOTE_BLOCK_BASS.value(),
                    net.minecraft.sounds.SoundSource.RECORDS,
                    1.2f,
                    pitch(i % 8 == 0 ? 0 : 7));
        if (i % 4 == 2)
            level.playSound(
                    null,
                    c.x,
                    c.y,
                    c.z,
                    SoundEvents.NOTE_BLOCK_SNARE.value(),
                    net.minecraft.sounds.SoundSource.RECORDS,
                    .5f,
                    1.4f);
    }

    private static float pitch(int note) {
        return (float) Math.pow(2, (note - 12) / 12.0 + .42);
    }

    private static final String[] MEDALS = {"nothing", "bronze", "silver", "gold"};

    private void award(ServerPlayer p, int medal, String act) {
        var g = guest(p);
        sound(p.position(), medal == 0 ? SoundEvents.VILLAGER_NO : SoundEvents.PLAYER_LEVELUP, 1.4f, 1);
        if (medal == 0) {
            SpellKit.say(p, "\"Oh dear. Try again!\"");
            return;
        }
        Vec3 out = p.position().add(0, 1.4, 0);
        if (medal == 1) MythPlaces.drop(level, out, new net.minecraft.world.item.ItemStack(ModItems.SPARK, 2));
        else
            EventLoot.small(
                    level,
                    p,
                    out,
                    medal == 2 ? 4 : 7,
                    medal == 2 ? LootRoller.Rarity.UNCOMMON : LootRoller.Rarity.RARE);
        for (var q : players(60))
            q.sendSystemMessage(
                    Component.literal(p.getName().getString() + " wins " + MEDALS[medal] + " in " + act + "!")
                            .withStyle(ChatFormatting.GOLD));
        for (int i = 0; i < 4; i++) {
            Vec3 c = p.position().add(i % 2 * 4 - 2, 3, i / 2 * 4 - 2);
            level.sendParticles(ParticleTypes.FIREWORK, c.x, c.y, c.z, 22, .1, .1, .1, .16);
        }
        if (g.balloons == 3 && g.cannon == 3 && !g.prized) {
            g.prized = true;
            Scheduler.later(50, () -> {
                SpellKit.say(p, "\"Gold in both acts! The grand prize!\"");
                EventLoot.circus(p);
            });
        }
    }

    // ---------------------------------------------------------------- balloons

    private void act(List<ServerPlayer> near) {
        if (star == null) {
            for (var p : near) {
                if (p.position().distanceTo(spot(0, 0, 0)) > 7 || !p.isShiftKeyDown()) continue;
                if (guest(p).balloons > 0) {
                    if (age % 30 == 0) SpellKit.say(p, "\"You have had your turn, my friend\"");
                    continue;
                }
                star = p;
                show = SHOW + 40;
                popped = risen = 0;
                SpellKit.say(p, "\"Ladies and gentlemen... BALLOONS!\"");
                sound(spot(0, 3, 0), SoundEvents.NOTE_BLOCK_BIT.value(), 2, 1);
                return;
            }
            return;
        }
        show--;
        for (var it = balloons.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            var b = e.getKey();
            if (!b.isAlive() || b.isRemoved()) {
                pop(b.position(), e.getValue());
                popped++;
                it.remove();
                continue;
            }
            // Up it drifts, swaying, and is lost under the roof.
            double sway = Math.sin((age + b.getId() * 13) * .07) * .05;
            b.snapTo(b.getX() + sway, b.getY() + .045 + risen * .0012, b.getZ() + sway * .6, 0, 0);
            if (e.getValue() != null) e.getValue().setPos(b.getX(), b.getY() + .5, b.getZ());
            if (b.getY() > at.getY() + 11) {
                b.discard();
                SpellKit.drop(e.getValue());
                it.remove();
            }
        }
        if (!star.isAlive() || flat(star) > 20) show = 0;
        int out = SHOW - show;
        if (out >= 0 && risen < BALLOONS && out % (SHOW * 3 / 4 / BALLOONS) == 0) balloon();
        if (show % 20 == 0 && show > 0)
            SpellKit.say(star, "Popped " + popped + " of " + BALLOONS + "   " + show / 20 + " s");
        if (show > 0 && (risen < BALLOONS || !balloons.isEmpty())) return;
        balloons.forEach((b, d) -> {
            b.discard();
            SpellKit.drop(d);
        });
        balloons.clear();
        int medal = popped >= BALLOONS - 2 ? 3 : popped >= 10 ? 2 : popped >= 5 ? 1 : 0;
        guest(star).balloons = medal;
        award(star, medal, "Balloons, " + popped + " of " + BALLOONS);
        star = null;
    }

    private void balloon() {
        double a = level.getRandom().nextDouble() * Math.PI * 2,
                r = 2 + level.getRandom().nextDouble() * 4.5;
        var b = MythPlaces.call(level, EntityTypes.VEX, spot(Math.cos(a) * r, .4, Math.sin(a) * r), 0);
        if (b == null) return;
        b.setNoAi(true);
        b.setSilent(true);
        b.setNoGravity(true);
        b.setInvisible(true);
        b.setItemSlot(EquipmentSlot.MAINHAND, net.minecraft.world.item.ItemStack.EMPTY);
        b.getAttribute(Attributes.SCALE).setBaseValue(1.5);
        b.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1);
        b.setHealth(1);
        b.setCustomNameVisible(false);
        var d = SpellKit.effectItem(level, b.position().add(0, .5, 0), Items.STICK, "balloon_" + risen % 4);
        if (d != null) SpellKit.poseItem(d, new Quaternionf().rotationY(risen), 1.7f, 1.7f, 1.7f);
        balloons.put(b, d);
        risen++;
        sound(b.position(), SoundEvents.BREEZE_JUMP, .4f, 1.8f);
    }

    private void pop(Vec3 c, Display.ItemDisplay d) {
        SpellKit.drop(d);
        level.sendParticles(ParticleTypes.FIREWORK, c.x, c.y + .5, c.z, 16, .1, .1, .1, .14);
        level.sendParticles(ParticleTypes.POOF, c.x, c.y + .5, c.z, 5, .2, .2, .2, .02);
        sound(c, SoundEvents.FIREWORK_ROCKET_BLAST, 1, 1.6f);
        sound(c, SoundEvents.NOTE_BLOCK_BELL.value(), 1, pitch(popped % 13 + 6));
    }

    // ---------------------------------------------------------------- the human cannonball

    /** What the stand under somebody's feet leaves of their speed in the first step off it (the game's own .6). */
    private static final double FEET = .6;

    /** Where somebody fired from the cannon is after so many ticks: the game's own falling, step by step. */
    static Vec3 fall(Vec3 from, Vec3 v, int ticks) {
        Vec3 q = from;
        for (int i = 0; i < ticks; i++) {
            q = q.add(v);
            double keep = i == 0 ? .91 * FEET : .91;
            v = new Vec3(v.x * keep, (v.y - .08) * .98, v.z * keep);
        }
        return q;
    }

    static Vec3 way(float yaw, float pitch) {
        return Vec3.directionFromRotation(pitch, yaw).scale(POWER).multiply(1 / FEET, 1, 1 / FEET);
    }

    /** Hangs the hoops anew, along a flight that can be flown. */
    private void set() {
        hoops.forEach(SpellKit::drop);
        hoops.clear();
        var r = level.getRandom();
        ideal = 180 + (r.nextFloat() * 90 - 25); // Away to the north and east, over the tent's shoulder or beside it.
        lift = -42 - r.nextFloat() * 20;
        Vec3 v = way(ideal, lift), from = spot(GUN.x, GUN.y, GUN.z);
        for (int i = 0; i < 3; i++) {
            var d = SpellKit.effectItem(level, hoop(i), Items.STICK, "circus_hoop");
            if (d != null) {
                Vec3 on = fall(from, v, tick(i) + 1).subtract(hoop(i));
                SpellKit.poseItem(
                        d,
                        new Quaternionf().rotationTo(0, 0, 1, (float) on.x, (float) on.y, (float) on.z),
                        4.4f,
                        4.4f,
                        4.4f);
            }
            hoops.add(d);
        }
    }

    private static int tick(int i) {
        return 5 + i * 7;
    }

    Vec3 hoop(int i) {
        return fall(spot(GUN.x, GUN.y, GUN.z), way(ideal, lift), tick(i)).add(0, 1, 0);
    }

    float[] ideal() {
        return new float[] {ideal, lift};
    }

    private void cannon(List<ServerPlayer> near) {
        for (int i = 0; i < 3; i++)
            if (age % 5 == i && !passed.contains(i)) {
                Vec3 h = hoop(i);
                level.sendParticles(ParticleTypes.FLAME, true, true, h.x, h.y, h.z, 3, 1.2, 1.2, 1.2, .01);
            }
        if (flight >= 0) {
            fly();
            return;
        }
        ServerPlayer in = null;
        for (var p : near) if (p.position().distanceTo(spot(GUN.x, 2, GUN.z)) < 1.5 && !p.isPassenger()) in = p;
        if (in == null) {
            shell = null;
            fuse = 0;
            return;
        }
        var g = guest(in);
        if (g.cannon > 0 || g.shots >= SHOTS) {
            if (age % 40 == 0) SpellKit.say(in, "\"Three flights is all the powder I have for you\"");
            return;
        }
        // The path you would fly, dotted into the air.
        Vec3 v = way(in.getYRot(), Math.clamp(in.getXRot(), -75, -15)), from = spot(GUN.x, GUN.y, GUN.z);
        if (age % 2 == 0)
            for (int t = 1; t < 24; t += 1) {
                Vec3 q = fall(from, v, t).add(0, 1, 0);
                level.sendParticles(
                        in, new DustParticleOptions(0x60FF80, 1.2f), true, true, q.x, q.y, q.z, 1, 0, 0, 0, 0);
            }
        if (!in.isShiftKeyDown() && fuse == 0) {
            if (age % 40 == 0)
                SpellKit.say(in, "Aim through the hoops, then crouch. Flight " + (g.shots + 1) + " of " + SHOTS);
            return;
        }
        shell = in;
        if (fuse++ == 0) sound(from, SoundEvents.TNT_PRIMED, 1.6f, 1);
        level.sendParticles(ParticleTypes.SMALL_FLAME, from.x, from.y - 1, from.z + 1.4, 3, .1, .1, .1, .02);
        if (fuse < 16) return;
        fuse = 0;
        flight = 0;
        passed.clear();
        was = from.add(0, 1, 0);
        g.shots++;
        sound(from, SoundEvents.GENERIC_EXPLODE.value(), 2.4f, 1.2f);
        level.sendParticles(ParticleTypes.EXPLOSION, from.x, from.y, from.z, 3, .4, .4, .4, 0);
        level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, from.x, from.y, from.z, 24, .5, .3, .5, .05);
        in.teleportTo(from.x, from.y + .1, from.z);
        SpellKit.pushPlayer(in, v);
    }

    private void fly() {
        flight++;
        var p = shell;
        if (p == null || !p.isAlive() || p.hasDisconnected() || p.level() != level) {
            flight = -1;
            return;
        }
        p.resetFallDistance();
        Vec3 c = p.position().add(0, 1, 0);
        level.sendParticles(ParticleTypes.FIREWORK, c.x, c.y, c.z, 3, .2, .2, .2, .02);
        for (int i = 0; i < 3; i++) {
            // A quick flyer crosses a hoop between two ticks: the whole step counts.
            if (passed.contains(i) || SpellKit.distToSegment(hoop(i), was, c) > 2.7) continue;
            passed.add(i);
            Vec3 h = hoop(i);
            level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, true, true, h.x, h.y, h.z, 40, .8, .8, .8, .4);
            sound(h, SoundEvents.NOTE_BLOCK_CHIME.value(), 4, pitch(8 + passed.size() * 4));
            SpellKit.say(p, passed.size() + " of 3 hoops!");
        }
        was = c;
        if (flight == 34) p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 200, 0, false, false, true));
        if (flight < 40 && !(flight > 8 && p.onGround())) return;
        flight = -1;
        var g = guest(p);
        g.hoops = Math.max(g.hoops, passed.size());
        boolean done = passed.size() == 3 || g.shots >= SHOTS;
        if (done) {
            g.cannon = Math.max(g.hoops, 0);
            award(p, g.cannon, "the Human Cannonball");
        } else SpellKit.say(p, passed.size() + " of 3 hoops. The cannon is loaded again");
        passed.clear();
        shell = null;
        set();
    }

    // ---------------------------------------------------------------- farewell

    @Override
    boolean over() {
        if (star != null || flight >= 0) return false;
        return age > STAY
                || age > 200 && LightDragons.night(level)
                || age > 400 && level.players().stream().noneMatch(p -> flat(p) < 180);
    }

    @Override
    void close() {
        if (master != null) master.discard();
        balloons.forEach((b, d) -> {
            b.discard();
            SpellKit.drop(d);
        });
        balloons.clear();
        things.forEach(SpellKit::drop);
        hoops.forEach(SpellKit::drop);
        for (var p : players(R + 1)) {
            // The seats and the floor go from under them: stand them on the grass.
            p.teleportTo(p.getX(), at.getY() + 1.2, p.getZ());
            p.resetFallDistance();
        }
        tell(120, "\"Farewell, farewell!\" The circus packs up and rolls away");
        for (int i = 0; i < 40; i++) {
            Vec3 c = spot(
                    level.getRandom().nextInt(25) - 12,
                    level.getRandom().nextInt(16),
                    level.getRandom().nextInt(25) - 12);
            level.sendParticles(ParticleTypes.POOF, true, true, c.x, c.y, c.z, 12, 1, 1, 1, .03);
        }
    }

    Vec3 gun() {
        return spot(GUN.x, GUN.y, GUN.z);
    }

    Map<Mob, Display.ItemDisplay> balloons() {
        return balloons;
    }

    int[] medals(ServerPlayer p) {
        var g = guest(p);
        return new int[] {g.balloons, g.cannon, popped, g.shots};
    }
}
