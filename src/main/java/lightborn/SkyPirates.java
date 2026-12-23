package lightborn;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * A galleon that sails the sky on wings of red cloth. It drops its anchor over a player's head and fires at whoever comes
 * near; the anchor hauls you aboard. On deck wait two watches of bony pirates and their Captain, who calls broadsides
 * down on his own deck. Whoever is knocked over the rail is gone, a pirate for good; a player is caught by a cloud. When
 * the Captain falls his cabin is yours, and soon after the ship goes back into the clouds.
 */
final class SkyPirates extends WorldEvents.Event {
    static final int STAY = 9000, LOOT = 1500, STERN = -17, BOW = 17, HIGH = 24;
    private static final String[] SKULL = {
        "...#######...",
        "..#########..",
        ".###########.",
        ".##..###..##.",
        ".##..###..##.",
        ".###########.",
        "..####.####..",
        "...#######...",
        "...#.#.#.#...",
        "...#######..."
    };

    /** Where the bow points, and the side to its right. */
    private final Direction bow, side;

    private final List<Mob> crew = new ArrayList<>();
    private final List<Display> things = new ArrayList<>();
    private final Map<UUID, Integer> hauled = new HashMap<>();
    private final ServerBossEvent bar = new ServerBossEvent(
            UUID.randomUUID(),
            Component.literal("Captain Grimtide"),
            BossEvent.BossBarColor.RED,
            BossEvent.BossBarOverlay.NOTCHED_10);
    private Mob captain;
    private Display.ItemDisplay chest;
    /** 0 at anchor, 1 and 2 the watches, 3 the Captain, 4 his treasure lies open, 5 it is taken. */
    int stage;

    private int since, taken = -1, volley;
    private boolean built;

    SkyPirates(ServerLevel level, BlockPos at) {
        super(level, at);
        bow = Direction.from2DDataValue((int) (MythPlaces.chance(at, 1) * 4));
        side = bow.getClockWise();
        build();
        MythPlaces.later(() -> {
            ground.join();
            ground.keep();
            built = true;
            furnish();
        });
        sound(spot(0, 0, 0), SoundEvents.RAID_HORN.value(), 6, .55f);
    }

    /** High over the ground beside a player, clear of every tree and hill under it. */
    static BlockPos find(ServerLevel level, ServerPlayer p) {
        for (int i = 0; i < 12; i++) {
            double a = level.getRandom().nextDouble() * Math.PI * 2,
                    r = 42 + level.getRandom().nextInt(14);
            var at = BlockPos.containing(p.getX() + Math.cos(a) * r, 0, p.getZ() + Math.sin(a) * r);
            int top = Integer.MIN_VALUE;
            boolean ok = true;
            for (int x = -24; x <= 24 && ok; x += 8)
                for (int z = -24; z <= 24 && ok; z += 8) {
                    var q = at.offset(x, 0, z);
                    ok = level.hasChunkAt(q);
                    if (ok) top = Math.max(top, level.getHeight(Heightmap.Types.MOTION_BLOCKING, q.getX(), q.getZ()));
                }
            if (!ok || top + HIGH + 34 > level.getMaxY()) continue;
            return at.atY(top + HIGH);
        }
        return null;
    }

    // ---------------------------------------------------------------- the ship

    /** {@code u} toward the bow, {@code v} to starboard. */
    private BlockPos on(int u, int y, int v) {
        return at.relative(bow, u).relative(side, v).above(y);
    }

    Vec3 at(double u, double y, double v) {
        return spot(bow.getStepX() * u + side.getStepX() * v, y, bow.getStepZ() * u + side.getStepZ() * v);
    }

    /** Half the width of the hull at a place along it, {@code k} blocks under the deck. */
    private static double half(double u, int k) {
        double bowEnd = 17.5 - k * 1.25, w;
        if (u > bowEnd) return -1;
        if (u > 5) w = 5.4 * Math.sqrt(Math.max(0, 1 - Math.pow((u - 5) / (bowEnd - 5), 2)));
        else if (u < -10) w = 5.4 + (u + 10) * .14;
        else w = 5.4;
        return u < STERN + k * .45 ? -1 : w * (1 - Math.pow(k / 7.4, 2.4));
    }

    private void put(int u, int y, int v, BlockState s) {
        ground.set(on(u, y, v), s);
    }

    private void put(int u, int y, int v, Block b) {
        put(u, y, v, b.defaultBlockState());
    }

    private static Block wool(DyeColor c) {
        return Blocks.WOOL.pick(c);
    }

    private void build() {
        for (int slice = STERN; slice <= BOW; slice++) {
            int u = slice;
            MythPlaces.later(() -> hull(u));
        }
        MythPlaces.later(this::castles);
        MythPlaces.later(this::wings);
        MythPlaces.later(() -> mast(1, 0, 27, 6, 3, true));
        MythPlaces.later(() -> mast(10, 0, 21, 5, 3, false));
        MythPlaces.later(() -> mast(-12, 5, 20, 4, 9, false));
    }

    private void hull(int u) {
        for (int k = 0; k <= 7; k++) {
            double w = half(u, k);
            if (w < 0) continue;
            int wide = (int) Math.round(w);
            for (int v = -wide; v <= wide; v++) {
                double under = half(u, k + 1);
                boolean shell = Math.abs(v) == wide
                        || k == 7
                        || under < 0
                        || Math.abs(v) >= Math.round(under)
                        || half(u + 1, k) < 0
                        || half(u - 1, k) < 0
                        || Math.abs(v) > Math.round(half(u + 1, k));
                if (k == 0) put(u, 0, v, Math.floorMod(v, 2) == 0 ? Blocks.SPRUCE_PLANKS : Blocks.STRIPPED_SPRUCE_WOOD);
                else if (shell)
                    put(
                            u,
                            -k,
                            v,
                            k == 1
                                    ? Blocks.CRIMSON_PLANKS
                                    : k == 2
                                            ? (Math.floorMod(u, 4) == 0 ? Blocks.GOLD_BLOCK : Blocks.DARK_OAK_PLANKS)
                                            : k >= 6
                                                    ? (Math.floorMod(u, 3) == 0
                                                            ? Blocks.CRYING_OBSIDIAN
                                                            : Blocks.DARK_OAK_WOOD)
                                                    : MythPlaces.pick(
                                                            on(u, -k, v),
                                                            3,
                                                            Blocks.DARK_OAK_PLANKS,
                                                            Blocks.DARK_OAK_PLANKS,
                                                            Blocks.DARK_OAK_PLANKS,
                                                            Blocks.STRIPPED_DARK_OAK_WOOD));
            }
        }
        // The rail, with a gun at every fourth step.
        double w = half(u, 0);
        if (w < 0) return;
        int wide = (int) Math.round(w), next = (int) Math.round(Math.max(0, half(u + 1, 0)));
        for (int s : new int[] {-1, 1}) {
            boolean gun = u >= -7 && u <= 9 && Math.floorMod(u, 4) == 1;
            for (int v = Math.min(wide, next); v <= wide; v++) {
                if (v < wide && next >= wide) continue;
                put(u, 1, s * v, gun ? Blocks.AIR : Blocks.DARK_OAK_PLANKS);
                put(u, 2, s * v, Blocks.DARK_OAK_SLAB);
            }
            if (!gun) continue;
            var barrel = Blocks.POLISHED_BASALT.defaultBlockState().setValue(RotatedPillarBlock.AXIS, side.getAxis());
            put(u, 1, s * wide, barrel);
            put(u, 1, s * (wide + 1), barrel);
            put(u, 1, s * (wide - 1), Blocks.POLISHED_BLACKSTONE);
        }
    }

    private BlockState stairs(Block b, Direction up) {
        return b.defaultBlockState().setValue(StairBlock.FACING, up);
    }

    private void castles() {
        // Aft: the Captain's cabin under a high deck, its window looking back over the clouds.
        for (int u = STERN; u <= -9; u++) {
            int wide = (int) Math.round(half(u, 0));
            for (int v = -wide; v <= wide; v++) {
                boolean end = u == STERN || u == -9, edge = Math.abs(v) == wide;
                for (int y = 1; y <= 4; y++) {
                    if (!end && !edge) {
                        put(u, y, v, Blocks.AIR);
                        continue;
                    }
                    boolean door = u == -9 && Math.abs(v) <= 1 && y <= 3;
                    boolean window = u == STERN && Math.abs(v) <= 3 && (y == 2 || y == 3) && v % 2 != 0
                            || edge && !end && y == 2 && Math.floorMod(u, 3) == 0;
                    put(
                            u,
                            y,
                            v,
                            door
                                    ? Blocks.IRON_BARS
                                    : window
                                            ? Blocks.STAINED_GLASS.pick(DyeColor.ORANGE)
                                            : y == 4
                                                    ? Blocks.CRIMSON_PLANKS
                                                    : end && Math.floorMod(v, 2) == 0
                                                            ? Blocks.STRIPPED_DARK_OAK_WOOD
                                                            : Blocks.DARK_OAK_PLANKS);
                }
                put(u, 5, v, Math.floorMod(v, 2) == 0 ? Blocks.SPRUCE_PLANKS : Blocks.STRIPPED_SPRUCE_WOOD);
                if (edge || u == STERN) put(u, 6, v, Blocks.DARK_OAK_FENCE);
                if (u == -9 && Math.abs(v) < 3) put(u, 6, v, Blocks.DARK_OAK_FENCE);
            }
        }
        for (int v : new int[] {-3, 0, 3}) {
            put(STERN - 1, 3 + (v == 0 ? 1 : 0), v, Blocks.GOLD_BLOCK);
            put(STERN, 7, v, Blocks.LANTERN);
        }
        // Two flights of stairs up to it, one on each side.
        for (int s : new int[] {-1, 1})
            for (int i = 0; i < 5; i++)
                for (int v = 3; v <= 4; v++) {
                    for (int y = 1; y < 5 - i; y++) put(-8 + i, y, s * v, Blocks.SPRUCE_PLANKS);
                    put(-8 + i, 5 - i, s * v, stairs(Blocks.SPRUCE_STAIRS, bow.getOpposite()));
                    for (int y = 6 - i; y <= 7 - i; y++) put(-8 + i, y, s * v, Blocks.AIR);
                }
        // Forward: two steps up to the forecastle, and the long bowsprit with a gilded head under it.
        for (int u = 12; u <= BOW; u++) {
            int wide = (int) Math.round(half(u, 0));
            for (int v = -wide; v <= wide; v++) {
                put(u, 1, v, Blocks.DARK_OAK_PLANKS);
                put(u, 2, v, Blocks.SPRUCE_PLANKS);
                if (Math.abs(v) == wide || Math.abs(v) > half(u + 1, 0)) put(u, 3, v, Blocks.DARK_OAK_FENCE);
            }
        }
        for (int v = -1; v <= 1; v++) {
            put(10, 1, v, stairs(Blocks.SPRUCE_STAIRS, bow));
            put(11, 1, v, Blocks.SPRUCE_PLANKS);
            put(11, 2, v, stairs(Blocks.SPRUCE_STAIRS, bow));
        }
        for (int i = 0; i < 9; i++)
            put(
                    BOW + i,
                    3 + i / 2,
                    0,
                    Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, bow.getAxis()));
        for (int i = 0; i < 4; i++)
            put(
                    BOW + 1 + i / 2,
                    -2 + i,
                    0,
                    i == 3
                            ? Blocks.CARVED_PUMPKIN
                                    .defaultBlockState()
                                    .setValue(net.minecraft.world.level.block.CarvedPumpkinBlock.FACING, bow)
                            : Blocks.GOLD_BLOCK.defaultBlockState());
        // A hatch, barrels and coils, so the deck looks lived on.
        for (int u = -4; u <= -2; u++)
            for (int v = -1; v <= 1; v++)
                put(
                        u,
                        0,
                        v,
                        Blocks.IRON_TRAPDOOR
                                .defaultBlockState()
                                .setValue(
                                        net.minecraft.world.level.block.TrapDoorBlock.HALF,
                                        net.minecraft.world.level.block.state.properties.Half.TOP));
        for (int[] b : new int[][] {{7, 4}, {6, 4}, {7, -4}, {-6, 1}, {-7, -1}, {3, -4}})
            put(b[0], 1, b[1], MythPlaces.chance(on(b[0], 1, b[1]), 7) < .5 ? Blocks.SPRUCE_WOOD : Blocks.HAY_BLOCK);
        put(7, 2, 4, Blocks.LANTERN);
        put(3, 2, -4, Blocks.LANTERN);
    }

    /** What carries it: two ribbed wings of red cloth under the rail. */
    private void wings() {
        for (int s : new int[] {-1, 1})
            for (int j = 1; j <= 9; j++)
                for (int u = -8 + j / 2; u <= 6 - j / 3; u++) {
                    boolean rib = Math.floorMod(u + 8, 5) == 0;
                    // Its hem hangs in points between the ribs.
                    if (j >= 8 && !rib && Math.floorMod(u + 8, 5) > (j == 9 ? 1 : 2)) continue;
                    int y = -3 + (int) Math.round(Math.sin(j * .3) * 3.2);
                    put(
                            u,
                            y,
                            s * (5 + j),
                            rib || j == 1
                                    ? Blocks.STRIPPED_DARK_OAK_WOOD
                                    : wool(j % 4 == 0 ? DyeColor.ORANGE : DyeColor.RED));
                }
    }

    /** A mast at {@code u} from the deck {@code foot} to {@code top}, with one great sail and a small one above. */
    private void mast(int u, int foot, int top, int wide, int low, boolean main) {
        for (int y = foot + 1; y <= top; y++) put(u, y, 0, Blocks.STRIPPED_SPRUCE_LOG);
        var yard = Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, side.getAxis());
        int mid = low + (top - low) * 6 / 10, high = top - 2;
        int[][] sails = {{low + 1, mid, wide}, {mid + 2, high, wide - 2}};
        for (int[] s : sails) {
            int from = s[0], to = s[1], w = s[2];
            for (int v = -w - 1; v <= w + 1; v++) put(u + 1, to + 1, v, yard);
            for (int y = from; y <= to; y++)
                for (int v = -w; v <= w; v++) {
                    double k = Math.sin((y - from + .5) / (to - from + 1) * Math.PI)
                            * Math.cos(v / (w + 1.0) * Math.PI / 2);
                    int belly = (int) Math.round(k * 2.6);
                    DyeColor c = main ? DyeColor.BLACK : Math.floorMod(v, 4) < 2 ? DyeColor.RED : DyeColor.WHITE;
                    if (main && s == sails[0]) {
                        int row = to - y - 1, col = v + 6;
                        if (row >= 0 && row < SKULL.length && col >= 0 && col < 13 && SKULL[row].charAt(col) == '#')
                            c = DyeColor.WHITE;
                    }
                    // Old cloth: a hole here and there, never in the skull.
                    if (c != DyeColor.WHITE && y < from + 2 && MythPlaces.chance(on(u, y, v), 5) < .22) continue;
                    put(u + 1 + belly, y, v, wool(c));
                }
        }
        if (!main) return;
        for (int x = -1; x <= 1; x++)
            for (int v = -1; v <= 1; v++)
                if (x != 0 || v != 0) {
                    put(u + x, top - 1, v, Blocks.SPRUCE_PLANKS);
                    put(u + x, top, v, Blocks.DARK_OAK_FENCE);
                }
        for (int y = top + 1; y <= top + 5; y++) put(u, y, 0, Blocks.DARK_OAK_FENCE);
        for (int i = 1; i <= 5; i++)
            for (int y = 0; y < 3; y++)
                put(u - i, top + 3 + y - (i > 3 ? 1 : 0), 0, wool(i == 3 && y == 1 ? DyeColor.WHITE : DyeColor.BLACK));
    }

    // ---------------------------------------------------------------- what hangs on it

    /** The anchor's place: beside the hull, down on the ground. */
    private Vec3 anchor;

    private void furnish() {
        Vec3 up = at(6, -1, 13);
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(up.x), (int) Math.floor(up.z));
        anchor = new Vec3(up.x, y, up.z);
        var hook = SpellKit.effectItem(level, anchor.add(0, 1.5, 0), Items.STICK, "pirate_anchor");
        if (hook != null) {
            SpellKit.poseItem(hook, new Quaternionf().rotationY(.6f), 3, 3, 3);
            things.add(hook);
        }
        // Long links, one display for six blocks, so the chain does not blur.
        Vec3 from = anchor.add(0, 2.8, 0), to = at(6, .5, 5.8);
        int n = Math.max(1, (int) (from.distanceTo(to) / 6));
        for (int i = 0; i < n; i++) {
            var link = SpellKit.effectItem(level, from, Items.STICK, "pirate_chain");
            if (link == null) continue;
            SpellKit.span(link, from.lerp(to, i / (double) n), from.lerp(to, (i + 1) / (double) n), 1.2f, i % 2);
            things.add(link);
        }
        for (var d : things) d.setViewRange(6);
        chest = SpellKit.effectItem(level, at(-14, 1.7, 0), Items.STICK, "pirate_chest");
        if (chest != null)
            SpellKit.poseItem(
                    chest, new Quaternionf().rotationY((float) Math.toRadians(-bow.toYRot())), 1.8f, 1.8f, 1.8f);
    }

    // ---------------------------------------------------------------- its hours

    @Override
    double reach() {
        return 30;
    }

    boolean aboard(ServerPlayer p) {
        return flat(p) < 24 && p.getY() > at.getY() - 1.5 && p.getY() < at.getY() + 34;
    }

    @Override
    void tick() {
        since++;
        clouds();
        if (!built) return;
        var near = players(70);
        for (var p : near) {
            haul(p);
            // Nobody dies of a fall off a ship in the sky.
            if (flat(p) < 44
                    && p.getY() < at.getY() - 1
                    && !p.onGround()
                    && p.getDeltaMovement().y < -.7
                    && !p.isPassenger()) {
                p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 160, 0, false, false, true));
                p.resetFallDistance();
                level.sendParticles(ParticleTypes.CLOUD, p.getX(), p.getY(), p.getZ(), 24, .8, .2, .8, .03);
            }
        }
        crew.removeIf(m -> {
            if (!m.isAlive() || m.isRemoved()) return true;
            if (m.getY() > at.getY() - 5) return false;
            if (m == captain) {
                // He always climbs back.
                Vec3 back = at(-5, 1, 0);
                m.teleportTo(back.x, back.y, back.z);
                m.resetFallDistance();
                return false;
            }
            tell(40, "Man overboard!");
            sound(m.position(), SoundEvents.SKELETON_HURT, 2, 1.5f);
            m.discard();
            return true;
        });
        var on = near.stream().filter(this::aboard).toList();
        if (stage == 0) {
            if (age % 90 == 40) shell(near);
            if (!on.isEmpty()) watch(1);
        } else if (stage <= 2) {
            if (age % 20 == 0) hunt(on);
            if (crew.size() <= 1) {
                if (stage == 1) watch(2);
                else if (crew.isEmpty()) captain();
            }
        } else if (stage == 3) fight(on);
        else spoils(on);
        // An empty deck and a beaten player: the watch goes below and all begins again.
        if (stage > 0 && stage < 4 && on.isEmpty() && since > 600) {
            crew.forEach(Mob::discard);
            crew.clear();
            captain = null;
            bar.removeAllPlayers();
            stage = 0;
        }
        if (!on.isEmpty()) since = Math.min(since, 1);
    }

    /** It rides on a cloud of its own, and comes and goes in one. */
    private void clouds() {
        boolean thick = age < 90 || over(60);
        for (int i = 0; i < (thick ? 26 : 5); i++) {
            var r = level.getRandom();
            Vec3 c = at(
                    r.nextInt(38) - 19,
                    thick ? r.nextInt(30) - 7 : -7 - r.nextInt(2),
                    r.nextInt(thick ? 24 : 9) - (thick ? 12 : 4));
            level.sendParticles(ParticleTypes.CLOUD, true, true, c.x, c.y, c.z, thick ? 6 : 2, 1.8, .6, 1.8, .02);
        }
        if (age % 50 == 0) sound(spot(0, 0, 0), SoundEvents.PHANTOM_FLAP, 3, .4f);
    }

    /** Whoever touches the anchor is hauled up along its chain and set down on the deck. */
    private void haul(ServerPlayer p) {
        Integer began = hauled.get(p.getUUID());
        if (began == null) {
            if (anchor == null || p.isPassenger() || p.position().distanceTo(anchor) > 2.6 || over(120)) return;
            hauled.put(p.getUUID(), age);
            SpellKit.say(p, "Hold tight!");
            sound(p.position(), SoundEvents.CHAIN_PLACE, 2, .7f);
            return;
        }
        Vec3 top = at(6, 3.4, 12), deck = at(5, 1.2, 1.5);
        boolean high = p.getY() > at.getY() + 2.6;
        Vec3 to = high ? deck : new Vec3(top.x, top.y, top.z);
        Vec3 way = to.subtract(p.position());
        if (p.isShiftKeyDown() || age - began > 160 || high && way.horizontalDistance() < 5.5) {
            // One last push over the rail; the way down is theirs.
            if (high) SpellKit.pushPlayer(p, new Vec3(way.x * .12, .1, way.z * .12));
            hauled.remove(p.getUUID());
            p.resetFallDistance();
            return;
        }
        double fast = high ? .75 : Math.min(1.05, .3 + (age - began) * .04);
        SpellKit.pushPlayer(p, way.normalize().scale(Math.min(fast, way.length())));
        p.resetFallDistance();
        if ((age - began) % 5 == 0) sound(p.position(), SoundEvents.CHAIN_STEP, 1.4f, 1.2f);
    }

    /** From the rail at whoever comes near on the ground: a ring where it will strike, then the ball. */
    private void shell(List<ServerPlayer> near) {
        for (var p : near) {
            if (p.isCreative() || flat(p) > 36 || aboard(p) || hauled.containsKey(p.getUUID())) continue;
            if (anchor != null && p.position().distanceTo(anchor) < 7) continue;
            Vec3 to = p.position().add(p.getDeltaMovement().multiply(8, 0, 8));
            double along = Math.clamp(to.subtract(spot(0, 0, 0)).dot(bow.getUnitVec3()), -6, 8);
            double across = Math.signum(to.subtract(spot(0, 0, 0)).dot(side.getUnitVec3()));
            fire(at(Math.floor(along / 4) * 4 + 1.5, 1.5, across * 7), to, 34, 5, 2.4);
            return;
        }
    }

    private void fire(Vec3 from, Vec3 to, int ticks, float harm, double r) {
        sound(from, SoundEvents.GENERIC_EXPLODE.value(), 3, 1.4f);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, true, true, from.x, from.y, from.z, 24, .4, .4, .4, .05);
        level.sendParticles(ParticleTypes.FLAME, true, true, from.x, from.y, from.z, 12, .2, .2, .2, .06);
        var ball = SpellKit.effectItem(level, from, Items.STICK, "cannonball");
        double lift = 3 + from.distanceTo(to) * .12;
        for (int t = 0; t <= ticks; t++) {
            double k = t / (double) ticks;
            boolean last = t == ticks;
            Scheduler.later(t, () -> {
                Vec3 q = from.lerp(to, k).add(0, Math.sin(k * Math.PI) * lift, 0);
                if (ball != null) {
                    ball.setPos(q.x, q.y, q.z);
                    if (!last) SpellKit.poseItem(ball, new Quaternionf().rotationX((float) k * 9), 1.1f, 1.1f, 1.1f);
                }
                level.sendParticles(ParticleTypes.SMOKE, q.x, q.y, q.z, 2, .1, .1, .1, .01);
                for (int i = 0; i < 6; i++) {
                    double a = i * Math.PI / 3 + k * 4;
                    level.sendParticles(
                            new DustParticleOptions(0xFF4020, 1.3f),
                            to.x + Math.cos(a) * r,
                            to.y + .15,
                            to.z + Math.sin(a) * r,
                            1,
                            0,
                            0,
                            0,
                            0);
                }
                if (!last) return;
                SpellKit.drop(ball);
                level.sendParticles(ParticleTypes.EXPLOSION, to.x, to.y + .5, to.z, 3, .6, .2, .6, 0);
                level.sendParticles(ParticleTypes.LARGE_SMOKE, to.x, to.y + .4, to.z, 16, .8, .3, .8, .04);
                sound(to, SoundEvents.GENERIC_EXPLODE.value(), 1.6f, .9f);
                for (var p : level.players()) {
                    if (!p.isAlive() || p.isSpectator() || p.position().distanceTo(to) > r) continue;
                    p.hurtServer(
                            level,
                            captain != null && captain.isAlive()
                                    ? level.damageSources().mobAttack(captain)
                                    : level.damageSources().generic(),
                            harm);
                    SpellKit.throwFrom(p, to, .5, .35);
                }
            });
        }
    }

    // ---------------------------------------------------------------- the crew

    static ItemStack hat(String model) {
        var hat = new ItemStack(Items.LEATHER_HELMET);
        hat.set(DataComponents.ITEM_MODEL, ModItems.id(model));
        hat.remove(DataComponents.EQUIPPABLE); // Worn as a thing on the head, never as a helmet's skin.
        return hat;
    }

    private Mob step(
            EntityType<? extends Mob> type,
            Vec3 where,
            String name,
            double health,
            double size,
            String hat,
            Item hand) {
        var m = MythPlaces.call(level, type, where, bow.toYRot());
        if (m == null) return null;
        m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(health);
        m.setHealth((float) health);
        m.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(48);
        m.getAttribute(Attributes.SCALE).setBaseValue(size);
        m.setCustomName(Component.literal(name));
        m.setItemSlot(EquipmentSlot.HEAD, hat(hat));
        m.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(hand));
        for (var slot : EquipmentSlot.values()) m.setDropChance(slot, 0);
        crew.add(m);
        level.sendParticles(ParticleTypes.POOF, where.x, where.y + 1, where.z, 14, .3, .6, .3, .03);
        return m;
    }

    private void watch(int which) {
        stage = which;
        since = 0;
        double[][] posts = which == 1
                ? new double[][] {{-5, 3}, {-5, -3}, {2, -3}, {4, 3}, {8, 0}}
                : new double[][] {{-3, 2}, {-3, -2}, {7, 2}, {7, -2}, {0, 3}, {-6, 0}};
        for (int i = 0; i < posts.length; i++) {
            boolean gunner = which == 2 && i >= 4;
            step(
                    gunner ? EntityTypes.PILLAGER : i % 2 == 0 ? EntityTypes.SKELETON : EntityTypes.STRAY,
                    at(posts[i][0], 1.05, posts[i][1]),
                    gunner ? "Gunner" : "Deckhand",
                    gunner ? 26 : 30,
                    1,
                    "pirate_bandana",
                    gunner ? Items.CROSSBOW : i % 2 == 0 ? Items.IRON_SWORD : Items.GOLDEN_SWORD);
        }
        sound(spot(0, 2, 0), SoundEvents.BELL_BLOCK, 3, .8f);
        tell(60, which == 1 ? "All hands on deck! Knock them over the rail" : "The second watch comes up");
    }

    private void hunt(List<ServerPlayer> on) {
        for (var m : crew)
            if (m.getTarget() == null || !m.getTarget().isAlive())
                on.stream()
                        .filter(p -> !p.isCreative())
                        .min(java.util.Comparator.comparingDouble(m::distanceToSqr))
                        .ifPresent(m::setTarget);
    }

    private void captain() {
        stage = 3;
        since = 0;
        volley = 0;
        for (int v = -1; v <= 1; v++) for (int y = 1; y <= 3; y++) put(-9, y, v, Blocks.AIR);
        captain = step(
                EntityTypes.WITHER_SKELETON,
                at(-10.5, 1.05, 0),
                "Captain Grimtide",
                170,
                1.4,
                "pirate_hat",
                Items.IRON_SWORD);
        if (captain == null) return;
        captain.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(6);
        captain.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(.75);
        captain.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(.3);
        sound(captain.position(), SoundEvents.WITHER_SKELETON_AMBIENT, 3, .5f);
        sound(captain.position(), SoundEvents.IRON_DOOR_OPEN, 2, .6f);
        tell(60, "\"Who dares set foot on MY ship?\"");
    }

    private void fight(List<ServerPlayer> on) {
        if (captain == null || !captain.isAlive()) {
            stage = 4;
            since = 0;
            taken = age;
            bar.removeAllPlayers();
            crew.forEach(m -> m.hurtServer(level, level.damageSources().genericKill(), 10_000));
            sound(at(-14, 2, 0), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 3, 1);
            tell(60, "His cabin is open. Take his treasure");
            return;
        }
        bar.setProgress(captain.getHealth() / captain.getMaxHealth());
        for (var p : List.copyOf(bar.getPlayers())) if (!on.contains(p)) bar.removePlayer(p);
        on.forEach(bar::addPlayer);
        if (age % 20 == 0) hunt(on);
        var prey = on.stream()
                .filter(p -> !p.isCreative())
                .min(java.util.Comparator.comparingDouble(captain::distanceToSqr))
                .orElse(null);
        if (prey == null || ++volley % 110 != 60) return;
        boolean angry = captain.getHealth() < captain.getMaxHealth() / 2;
        if (volley / 110 % 2 == 0) {
            tell(50, "\"FIRE!\"");
            sound(captain.position(), SoundEvents.RAID_HORN.value(), 2, 1.3f);
            var r = level.getRandom();
            for (int i = 0; i < (angry ? 8 : 5); i++) {
                int n = i;
                Scheduler.later(i * 6, () -> {
                    if (stage != 3 || !prey.isAlive()) return;
                    // The first is meant for you, the rest for wherever you run.
                    Vec3 to = n == 0
                            ? prey.position()
                            : prey.position().add(r.nextDouble() * 11 - 5.5, 0, r.nextDouble() * 9 - 4.5);
                    to = new Vec3(to.x, at.getY() + 1.02, to.z);
                    fire(at(BOW + 8, 16, (n % 3 - 1) * 9), to, 26, 7, 2.1);
                });
            }
            return;
        }
        // His hook: a line to your chest, and you come to him.
        tell(50, "\"Come here!\"");
        var line = SpellKit.effectItem(level, captain.position(), Items.STICK, "pirate_chain");
        sound(captain.position(), SoundEvents.TRIDENT_THROW.value(), 2, .7f);
        for (int t = 0; t < 22; t++) {
            int tick = t;
            Scheduler.later(t, () -> {
                if (captain == null || !captain.isAlive() || !prey.isAlive() || !aboard(prey) || tick == 21) {
                    SpellKit.drop(line);
                    return;
                }
                Vec3 a = SpellKit.chest(captain), b = SpellKit.chest(prey);
                SpellKit.span(line, a, a.lerp(b, Math.min(1, tick / 9.0)), 1, 0);
                if (tick < 9) return;
                Vec3 in = a.subtract(b);
                if (in.length() > 2.6)
                    SpellKit.pushPlayer(prey, in.normalize().scale(.8).add(0, .08, 0));
                if (tick == 9) sound(b, SoundEvents.CHAIN_BREAK, 1.6f, .8f);
            });
        }
    }

    private void spoils(List<ServerPlayer> on) {
        if (chest != null && age % 5 == 0) {
            Vec3 c = at(-14, 2, 0);
            level.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 2, .5, .4, .5, .02);
        }
        if (stage != 4) return;
        for (var p : on) {
            if (p.position().distanceTo(at(-14, 1, 0)) > 2.4) continue;
            stage = 5;
            MythPlaces.hoard(level, p, at(-13, 1.6, 0), 12);
            EventLoot.pirates(p);
            SpellKit.drop(chest);
            chest = null;
            Scheduler.later(60, () -> tell(60, "The ship turns for the clouds. Jump, a cloud will catch you"));
            return;
        }
    }

    // ---------------------------------------------------------------- farewell

    /** Whether it is gone within so many ticks. */
    private boolean over(int within) {
        return taken >= 0 ? age - taken > LOOT - within : age > STAY - within && stage == 0;
    }

    @Override
    boolean over() {
        return over(0)
                || age > STAY * 3
                || age > 400 && level.players().stream().noneMatch(p -> flat(p) < 170);
    }

    @Override
    void close() {
        crew.forEach(Mob::discard);
        crew.clear();
        things.forEach(SpellKit::drop);
        things.clear();
        SpellKit.drop(chest);
        bar.removeAllPlayers();
        for (var p : players(40))
            if (aboard(p)) {
                p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 400, 0, false, false, true));
                p.resetFallDistance();
            }
        sound(spot(0, 0, 0), SoundEvents.RAID_HORN.value(), 6, .5f);
        tell(120, "The pirates are gone, back into the clouds");
    }

    Mob master() {
        return captain;
    }

    List<Mob> crew() {
        return crew;
    }

    Vec3 hook() {
        return anchor;
    }
}
