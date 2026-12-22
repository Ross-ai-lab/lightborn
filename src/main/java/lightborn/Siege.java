package lightborn;

import com.mojang.math.Transformation;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The game played in the {@link CrystalCastle}: build towers with Light, blow the horn, hold the crystal, choose a spell,
 * five times over, a boss at the end (owner, 2026-12-22). The world keeps the state as it stood before the wave being
 * fought, so losing one, or leaving in the middle of one, always comes back to there.
 */
public final class Siege {
    enum Phase {
        BUILD,
        FIGHT,
        PICK,
        FALLEN,
        WON
    }

    static final int WAVES = 5, START_LIGHT = 160;
    static final float CRYSTAL = 500;

    /** One tower as saved. */
    record Built(String kind, BlockPos at, int way, int rank) {
        static final Codec<Built> CODEC = RecordCodecBuilder.create(i -> i.group(
                        Codec.STRING.fieldOf("kind").forGetter(Built::kind),
                        BlockPos.CODEC.fieldOf("at").forGetter(Built::at),
                        Codec.INT.fieldOf("way").forGetter(Built::way),
                        Codec.INT.fieldOf("rank").forGetter(Built::rank))
                .apply(i, Built::new));
    }

    /** The game before the next wave: {@code offer} holds the spells still waiting to be chosen from. */
    record Save(int round, int wave, int light, List<Built> towers, List<String> offer) {
        static final Codec<Save> CODEC = RecordCodecBuilder.create(i -> i.group(
                        Codec.INT.fieldOf("round").forGetter(Save::round),
                        Codec.INT.fieldOf("wave").forGetter(Save::wave),
                        Codec.INT.fieldOf("light").forGetter(Save::light),
                        Built.CODEC.listOf().fieldOf("towers").forGetter(Save::towers),
                        Codec.STRING.listOf().fieldOf("offer").forGetter(Save::offer))
                .apply(i, Save::new));

        static Save fresh(int round) {
            return new Save(round, 1, START_LIGHT + 60 * (round - 1), List.of(), List.of());
        }
    }

    private static final AttachmentType<Save> SAVE =
            AttachmentRegistry.<Save>create(ModItems.id("siege"), b -> b.persistent(Save.CODEC));
    /** Every invisible block the towers stand in now, so none outlives its tower when a wave is left half fought. */
    private static final AttachmentType<List<BlockPos>> BODIES = AttachmentRegistry.<List<BlockPos>>create(
            ModItems.id("siege_bodies"), b -> b.persistent(BlockPos.CODEC.listOf()));
    /** On a player: the Light to build with. Its presence tells the client to draw the siege's own display. */
    public static final AttachmentType<Integer> LIGHT = AttachmentRegistry.<Integer>create(
            ModItems.id("siege_light"), b -> b.syncWith(ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.targetOnly()));
    /** On a player: has been given the kit. */
    private static final AttachmentType<Boolean> MET = AttachmentRegistry.<Boolean>create(
            ModItems.id("siege_met"), b -> b.persistent(Codec.BOOL).copyOnDeath());

    /** Marks the click boxes round the offered books: never kept in a saved world. */
    static final String TAG = "lightborn_siege";

    private static Siege game;

    static Siege current() {
        return game;
    }

    static void init() {
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> touched(player, hand, entity));
        AttackEntityCallback.EVENT.register(
                (player, level, hand, entity, hit) -> touched(player, InteractionHand.MAIN_HAND, entity));
    }

    private static InteractionResult touched(Player player, InteractionHand hand, Entity entity) {
        if (!(entity instanceof Interaction) || !entity.entityTags().contains(TAG)) return InteractionResult.PASS;
        if (hand == InteractionHand.MAIN_HAND && player instanceof ServerPlayer p && game != null)
            for (int i = 0; i < game.books.size(); i++) if (game.books.get(i).box == entity) game.choose(p, i);
        return InteractionResult.SUCCESS;
    }

    /** A click box a crash left in the saved world. */
    static boolean leftover(Entity box) {
        return game == null || !game.offers(box);
    }

    static void open(ServerLevel level) {
        game = new Siege(level);
        for (var b : level.getAttachedOrElse(BODIES, List.<BlockPos>of()))
            if (level.getBlockState(b).is(Blocks.BARRIER)) level.setBlock(b, Blocks.AIR.defaultBlockState(), 3);
        game.restore(level.getAttachedOrElse(SAVE, Save.fresh(1)));
    }

    static void close() {
        if (game == null) return;
        game.sweep();
        game.crystalBar.removeAllPlayers();
        game.waveBar.removeAllPlayers();
        game = null;
    }

    // ---------------------------------------------------------------- state

    final ServerLevel level;
    final List<SiegeTower> towers = new ArrayList<>();
    final List<SiegeFoe> foes = new ArrayList<>();
    /** Someone who plays without being on the player list: the castle test's stand-in. */
    ServerPlayer pilot;

    Phase phase = Phase.BUILD;
    int round = 1, wave = 1, light;
    float crystal = CRYSTAL;
    /** The state before the wave being fought. */
    Save save;

    private final ArrayDeque<SiegeWaves.Coming> queue = new ArrayDeque<>();
    private int age, clock, sinceHurt = 999, sinceWarned = 999, straggle, wins;
    private Display.ItemDisplay heart, halo, shine;
    private float turn;
    private final List<Display> signs = new ArrayList<>();
    private final List<Book> books = new ArrayList<>();
    private final Set<UUID> chose = new HashSet<>();
    private final Map<UUID, Ghost> ghosts = new HashMap<>();
    private final ServerBossEvent crystalBar = new ServerBossEvent(
            UUID.randomUUID(), Component.empty(), BossEvent.BossBarColor.PINK, BossEvent.BossBarOverlay.PROGRESS);
    private final ServerBossEvent waveBar = new ServerBossEvent(
            UUID.randomUUID(), Component.empty(), BossEvent.BossBarColor.WHITE, BossEvent.BossBarOverlay.PROGRESS);

    private Siege(ServerLevel level) {
        this.level = level;
    }

    boolean fighting() {
        return phase == Phase.FIGHT;
    }

    /** Monster health by wave, so each asks more of the towers than the one before it. */
    private static final double[] TOUGH = {1, 1, 1, 1.2, 1.5, 1.5};

    /** How much more health the monsters have: from the third wave on, and a lot in later rounds. */
    double toughness() {
        return (1 + .6 * (round - 1)) * TOUGH[Math.clamp(wave, 1, WAVES)];
    }

    /** How much harder they hit the crystal and the towers in later rounds. */
    double fury() {
        return 1 + .3 * (round - 1);
    }

    List<ServerPlayer> players() {
        var out = new ArrayList<>(level.getServer().getPlayerList().getPlayers());
        if (pilot != null) out.add(pilot);
        return out;
    }

    /** Remembers the game as it stands now. Never called while a wave is fought. */
    private void keep() {
        var built = towers.stream()
                .map(t -> new Built(t.kind.name(), t.at, t.way.get3DDataValue(), t.rank))
                .toList();
        save = new Save(
                round,
                wave,
                light,
                built,
                phase == Phase.PICK ? books.stream().map(b -> b.spell.name()).toList() : List.of());
        level.setAttached(SAVE, save);
    }

    private void bodies() {
        level.setAttached(
                BODIES, towers.stream().flatMap(t -> t.blocks().stream()).toList());
    }

    /** Everything this game put into the world, gone. */
    private void sweep() {
        for (var t : List.copyOf(towers)) t.remove();
        towers.clear();
        for (var f : List.copyOf(foes)) f.mob.discard();
        foes.clear();
        queue.clear();
        clearSigns();
        clearBooks();
        ghosts.values().forEach(Ghost::drop);
        ghosts.clear();
        dropCrystal();
        bodies();
    }

    void restore(Save from) {
        sweep();
        // Whatever else was called up in the wave: a boss's helpers, stray arrows, dropped things.
        for (var e : level.getEntitiesOfClass(
                Entity.class, new AABB(-60, -4, -60, 60, 70, 60), e -> e instanceof Mob m && Monsters.isMonster(m)))
            e.discard();
        save = from;
        round = from.round();
        wave = from.wave();
        light = from.light();
        crystal = CRYSTAL;
        for (var b : from.towers()) {
            try {
                towers.add(new SiegeTower(
                        this,
                        SiegeTower.Kind.valueOf(b.kind()),
                        b.at(),
                        Direction.from3DDataValue(b.way()),
                        Math.clamp(b.rank(), 1, SiegeTower.TOP_LEVEL)));
            } catch (IllegalArgumentException gone) {
                Lightborn.LOG.warn("The siege no longer has a tower called {}", b.kind());
            }
        }
        bodies();
        crystalDisplay();
        if (from.offer().isEmpty()) build();
        else {
            phase = Phase.PICK;
            offer(from.offer().stream().map(Siege::spell).filter(s -> s != null).toList());
        }
        level.setAttached(SAVE, save);
    }

    private static Spell spell(String name) {
        for (var s : Spell.values()) if (s.name().equals(name)) return s;
        return null;
    }

    private void build() {
        phase = Phase.BUILD;
        clearBooks();
        showSigns();
        keep();
    }

    // ---------------------------------------------------------------- the player's hand

    /** Earned or paid. */
    void earn(int amount) {
        light = Math.max(0, light + amount);
    }

    /** Where a tower would stand if placed now, and why it may not. */
    record Spot(BlockPos at, Direction way, String problem) {}

    /** What the player looks at on the ground, for a tower of this kind; null when it is nothing at all. */
    Spot spot(ServerPlayer p, SiegeTower.Kind kind) {
        Vec3 eye = p.getEyePosition(), end = eye.add(p.getLookAngle().scale(26));
        var hit = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (hit.getType() == HitResult.Type.MISS) return null;
        // A wall or a drop looked at: the ground in front of it.
        Vec3 g = hit.getLocation()
                .add(Vec3.atLowerCornerOf(hit.getDirection().getUnitVec3i()).scale(.3));
        return spot(kind, BlockPos.containing(SpellKit.floor(level, g, 12).add(0, .01, 0)));
    }

    Spot spot(SiegeTower.Kind kind, BlockPos at) {
        int floor = Castle.floor(at.getX(), at.getZ());
        if (kind.lane) {
            var run = Castle.run(at.getX(), at.getZ());
            if (floor != 0 || at.getY() > 1 || run == null) {
                String why =
                        floor != 0 || at.getY() > 1 ? "Goes in a lane" : "Too close to a corner, gate or the crystal";
                return new Spot(at, Direction.NORTH, why);
            }
            var way = run.way();
            var side = way.getClockWise();
            // Snapped across the lane: the trap to its middle, barricades to its three thirds.
            int off = (at.getX() - run.middle().getX()) * side.getStepX()
                    + (at.getZ() - run.middle().getZ()) * side.getStepZ();
            int third = kind == SiegeTower.Kind.WALL ? Math.clamp(Math.round(off / 3f), -1, 1) : 0;
            var spot = at.atY(0).relative(side, third * 3 - off);
            for (int o = kind == SiegeTower.Kind.WALL ? -1 : -4; o <= (kind == SiegeTower.Kind.WALL ? 1 : 4); o++) {
                var b = spot.relative(side, o);
                if (Castle.floor(b.getX(), b.getZ()) != 0) return new Spot(spot, way, "No room there");
            }
            for (var t : towers) {
                if (!t.kind.lane) continue;
                int along = Math.abs(
                        (t.at.getX() - spot.getX()) * way.getStepX() + (t.at.getZ() - spot.getZ()) * way.getStepZ());
                int across = Math.abs(
                        (t.at.getX() - spot.getX()) * side.getStepX() + (t.at.getZ() - spot.getZ()) * side.getStepZ());
                boolean strip = t.kind == SiegeTower.Kind.FIRE || kind == SiegeTower.Kind.FIRE;
                if (along < 3 && across < (strip ? 7 : 3))
                    return new Spot(spot, way, "Too close to the " + t.kind.label);
            }
            return new Spot(spot, way, null);
        }
        if (floor != Castle.TOP || at.getY() != Castle.TOP)
            return new Spot(at, Direction.NORTH, "Goes up on the ramparts");
        for (int y = 0; y < 3; y++)
            if (!level.getBlockState(at.above(y))
                    .getCollisionShape(level, at.above(y))
                    .isEmpty()) return new Spot(at, Direction.NORTH, "No room there");
        for (var t : towers)
            if (!t.kind.lane && t.at.distSqr(at) < SiegeTower.SPACE * SiegeTower.SPACE)
                return new Spot(at, Direction.NORTH, "Too close to the " + t.kind.label);
        for (var a : Castle.ALTARS)
            if (a.distanceTo(Vec3.atBottomCenterOf(at)) < 2.5)
                return new Spot(at, Direction.NORTH, "Keep the books clear");
        return new Spot(at, Direction.NORTH, null);
    }

    boolean place(ServerPlayer p, SiegeTower.Kind kind) {
        var spot = spot(p, kind);
        if (spot == null) return refuse(p, "Look at the ground");
        if (spot.problem != null) return refuse(p, spot.problem);
        if (phase == Phase.FALLEN || phase == Phase.WON) return false;
        var body = new AABB(spot.at)
                .expandTowards(0, 2, 0)
                .inflate(kind == SiegeTower.Kind.WALL ? 1 : 0, 0, kind == SiegeTower.Kind.WALL ? 1 : 0);
        for (var o : players())
            if (kind != SiegeTower.Kind.FIRE && o.getBoundingBox().intersects(body))
                return refuse(p, "You are in the way");
        return raise(kind, spot, p);
    }

    /** Pays for a tower and puts it up. */
    boolean raise(SiegeTower.Kind kind, Spot spot, ServerPlayer p) {
        if (light < kind.cost) return p != null && refuse(p, "Not enough Light: " + kind.label + " costs " + kind.cost);
        earn(-kind.cost);
        for (var b : SiegeTower.blocks(kind, spot.at, spot.way))
            if (!level.getBlockState(b).isAir()) level.setBlock(b, Blocks.AIR.defaultBlockState(), 3);
        var t = new SiegeTower(this, kind, spot.at, spot.way, 1);
        towers.add(t);
        bodies();
        SpellKit.sound(
                level,
                t.foot,
                kind == SiegeTower.Kind.WALL ? SoundEvents.WOOD_PLACE : SoundEvents.ANVIL_PLACE,
                .7f,
                1.3f);
        level.sendParticles(ParticleTypes.POOF, t.foot.x, t.foot.y + .4, t.foot.z, 16, .7, .3, .7, .03);
        if (phase != Phase.FIGHT) keep();
        return true;
    }

    private static boolean refuse(ServerPlayer p, String why) {
        p.sendSystemMessage(Component.literal(why).withStyle(ChatFormatting.RED), true);
        p.level()
                .playSound(null, p.blockPosition(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, .4f, .6f);
        return false;
    }

    /** The tower the player points at, near enough to work on. */
    SiegeTower aimed(ServerPlayer p) {
        Vec3 eye = p.getEyePosition(), end = eye.add(p.getLookAngle().scale(9));
        SiegeTower best = null;
        double near = 1.5;
        for (var t : towers) {
            Vec3 c = t.foot.add(0, t.kind == SiegeTower.Kind.FIRE ? .2 : 1.1, 0);
            double d = SpellKit.distToSegment(c, eye, end);
            if (t.kind == SiegeTower.Kind.FIRE) // nine blocks wide: any part of it will do
            for (int o = -3; o <= 3; o += 6)
                    d = Math.min(
                            d,
                            SpellKit.distToSegment(
                                    c.add(Vec3.atLowerCornerOf(
                                                    t.way.getClockWise().getUnitVec3i())
                                            .scale(o)),
                                    eye,
                                    end));
            if (d < near && c.distanceTo(eye) < 10) {
                near = d;
                best = t;
            }
        }
        return best;
    }

    /** What selling one gives back: everything between waves, three quarters while one is fought. */
    int refund(SiegeTower t) {
        int worth = t.kind.worth(t.rank);
        return phase == Phase.FIGHT ? worth * 3 / 4 : worth;
    }

    private int mending(SiegeTower t) {
        float whole = t.kind.health(t.rank);
        return whole <= 0 || t.health >= whole
                ? 0
                : Math.max(1, Math.round(t.kind.worth(t.rank) * .4f * (1 - t.health / whole)));
    }

    /** The hammer: mends a damaged tower, else raises it a level; sneaking sells it. */
    boolean hammer(ServerPlayer p, boolean sell) {
        var t = aimed(p);
        if (t == null) return refuse(p, "Point the hammer at a tower");
        if (phase == Phase.FALLEN || phase == Phase.WON) return false;
        if (sell) {
            earn(refund(t));
            t.remove();
            towers.remove(t);
            bodies();
            SpellKit.sound(level, t.foot, SoundEvents.GRINDSTONE_USE, .8f, 1.2f);
            level.sendParticles(ParticleTypes.POOF, t.foot.x, t.foot.y + 1, t.foot.z, 20, .5, .7, .5, .03);
        } else {
            int mend = mending(t);
            if (mend > 0) {
                if (light < mend) return refuse(p, "Not enough Light to mend it (" + mend + ")");
                earn(-mend);
                t.mend();
                SpellKit.sound(level, t.foot, SoundEvents.ANVIL_USE, .6f, 1.3f);
                level.sendParticles(
                        ParticleTypes.HAPPY_VILLAGER, t.foot.x, t.foot.y + 1.2, t.foot.z, 14, .6, .7, .6, 0);
            } else {
                int cost = t.kind.upgrade(t.rank);
                if (cost == 0) return refuse(p, "Already at the top level");
                if (light < cost) return refuse(p, "Not enough Light: level " + (t.rank + 1) + " costs " + cost);
                earn(-cost);
                t.raise();
            }
        }
        if (phase != Phase.FIGHT) keep();
        return true;
    }

    /** One line about the tower under the hammer. */
    Component describe(SiegeTower t) {
        var out = Component.literal(t.kind.label + " " + "★".repeat(t.rank)).withStyle(ChatFormatting.GOLD);
        int mend = mending(t), cost = t.kind.upgrade(t.rank);
        String act = mend > 0 ? "Mend " + mend : cost > 0 ? "Level " + (t.rank + 1) + ": " + cost : "Top level";
        out.append(Component.literal("  Right-click: " + act)
                .withStyle(light >= (mend > 0 ? mend : cost) ? ChatFormatting.GREEN : ChatFormatting.RED));
        return out.append(Component.literal("  Sneak + right-click: sell for " + refund(t))
                .withStyle(ChatFormatting.GRAY));
    }

    // ---------------------------------------------------------------- waves

    /** The horn. */
    boolean begin(ServerPlayer p) {
        if (phase == Phase.PICK) return p != null && refuse(p, "Choose a spell first: the glowing books by the keep");
        if (phase != Phase.BUILD) return p != null && refuse(p, "The wave is already here");
        keep();
        clearSigns();
        phase = Phase.FIGHT;
        clock = straggle = 0;
        crystal = CRYSTAL;
        queue.addAll(SiegeWaves.queue(wave, round));
        horn(SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(2).value());
        level.playSound(
                null, BlockPos.containing(Castle.CRYSTAL), SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 60, 1);
        title("Wave " + wave, SiegeWaves.summary(wave), wave == WAVES ? ChatFormatting.RED : ChatFormatting.GOLD);
        return true;
    }

    private void horn(SoundEvent s) {
        for (var p : players()) level.playSound(null, p.blockPosition(), s, SoundSource.PLAYERS, 2, 1);
    }

    /** A monster gone up with its own bomb pays nothing. */
    void spent(SiegeFoe foe) {
        foes.remove(foe);
    }

    private void fight() {
        clock++;
        while (!queue.isEmpty() && queue.peek().at() <= clock) {
            var next = queue.poll();
            SiegeFoe.spawn(this, next.kind(), next.lane(), next.boss());
        }
        for (var foe : List.copyOf(foes)) {
            if (!foe.over()) continue;
            foes.remove(foe);
            earn(foe.kind.light);
            var by = foe.slayer();
            Vec3 c = SpellKit.chest(foe.mob);
            level.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 5, .2, .3, .2, .05);
            // Every fall gives a little mana back, so the staff never stands idle long.
            for (var p : players()) if (p.isAlive()) Progression.setMana(p, Progression.mana(p) + (p == by ? 4 : 1.5f));
        }
        // The last few, if they hide: they glow until found.
        if (queue.isEmpty() && foes.size() <= 4 && ++straggle == 400) foes.forEach(f -> f.mob.setGlowingTag(true));
        if (crystal <= 0) fall();
        else if (queue.isEmpty() && foes.isEmpty()) held();
    }

    /** The wave is beaten. */
    private void held() {
        int bonus = 30 + 15 * wave;
        earn(bonus);
        crystal = CRYSTAL;
        towers.forEach(SiegeTower::mend);
        refresh();
        horn(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE);
        if (wave >= WAVES) {
            victory();
            return;
        }
        title("Wave " + wave + " held", "+" + bonus + " Light · now choose a spell", ChatFormatting.AQUA);
        arm(wave);
        wave++;
        phase = Phase.PICK;
        offer(roll(wave - 1));
        if (books.isEmpty()) build();
        else keep();
    }

    /** Everyone whole again. */
    private void refresh() {
        for (var p : players()) {
            if (!p.isAlive()) continue;
            p.setHealth(p.getMaxHealth());
            Progression.setMana(p, (float) Progression.maxMana(p));
        }
    }

    private void victory() {
        wins++;
        title(
                "The crystal stands",
                "Round " + (round + 1) + " awaits: stronger monsters, your spells stay",
                ChatFormatting.LIGHT_PURPLE);
        for (int i = 0; i < 14; i++) {
            double a = i * 2.4, r = 5 + i % 4 * 4;
            Vec3 at = Castle.CRYSTAL.add(Math.cos(a) * r, 14 + i % 5 * 2, Math.sin(a) * r);
            int hue = new int[] {0xFF7AE0, 0x8AD8FF, 0xFFE08A, 0xB08AFF}[i % 4];
            Scheduler.later(10 + i * 9, () -> {
                level.sendParticles(
                        new DustParticleOptions(hue, 2), true, true, at.x, at.y, at.z, 90, 2.2, 2.2, 2.2, 0);
                level.sendParticles(ParticleTypes.FIREWORK, true, true, at.x, at.y, at.z, 60, .2, .2, .2, .28);
                level.playSound(
                        null,
                        BlockPos.containing(at),
                        SoundEvents.FIREWORK_ROCKET_LARGE_BLAST,
                        SoundSource.AMBIENT,
                        6,
                        1);
            });
        }
        // The next round is what the world remembers from here on; the towers stand through the fireworks.
        phase = Phase.WON;
        clock = 0;
        level.setAttached(SAVE, Save.fresh(round + 1));
    }

    /** The crystal breaks: a moment to see it, then the same wave again. */
    private void fall() {
        phase = Phase.FALLEN;
        clock = 0;
        queue.clear();
        dropCrystal();
        Vec3 c = Castle.CRYSTAL.add(0, 4, 0);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, true, true, c.x, c.y, c.z, 3, 1, 1, 1, 0);
        level.sendParticles(new DustParticleOptions(0xE58AFF, 3), true, true, c.x, c.y, c.z, 200, 3, 3, 3, 0);
        level.sendParticles(ParticleTypes.END_ROD, true, true, c.x, c.y, c.z, 120, .5, 1.5, .5, .5);
        for (var p : players()) {
            level.playSound(null, p.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 2, .5f);
            level.playSound(null, p.blockPosition(), SoundEvents.WITHER_BREAK_BLOCK, SoundSource.PLAYERS, .8f, .6f);
        }
        title("The crystal broke", "Wave " + wave + " again: everything is as it was before it", ChatFormatting.RED);
    }

    void hurtCrystal(float amount, Entity by) {
        if (!fighting()) return;
        crystal = Math.max(0, crystal - amount);
        Vec3 c = Castle.CRYSTAL.add(0, 3, 0);
        if (sinceHurt > 5) {
            level.playSound(
                    null, BlockPos.containing(c), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.HOSTILE, 4, .7f);
            level.sendParticles(ParticleTypes.CRIT, c.x, c.y, c.z, 14, .8, 1.4, .8, .3);
        }
        sinceHurt = 0;
        if (sinceWarned < 160) return;
        sinceWarned = 0;
        for (var p : players()) {
            p.sendSystemMessage(
                    Component.literal("The crystal is under attack!")
                            .withStyle(ChatFormatting.RED, ChatFormatting.BOLD),
                    true);
            level.playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 1, .5f);
        }
    }

    // ---------------------------------------------------------------- finding things

    /** The living monster nearest the crystal along its lane, of those within reach. */
    SiegeFoe first(Vec3 from, double range, boolean sight) {
        SiegeFoe best = null;
        double least = Double.MAX_VALUE;
        for (var f : foes) {
            if (!f.mob.isAlive() || flat(f.mob.position(), from) > range || !Castle.inside(f.mob.getX(), f.mob.getZ()))
                continue;
            double go = f.toGo();
            if (go >= least) continue;
            if (sight && !SpellKit.clearLine(level, from, SpellKit.chest(f.mob), f.mob)) continue;
            least = go;
            best = f;
        }
        return best;
    }

    private static double flat(Vec3 a, Vec3 b) {
        return Math.hypot(a.x - b.x, a.z - b.z);
    }

    List<SiegeFoe> near(Vec3 at, double range) {
        return foes.stream()
                .filter(f -> f.mob.isAlive() && flat(f.mob.position(), at) <= range + f.mob.getBbWidth() * .5)
                .toList();
    }

    SiegeTower wallNear(Mob mob, double reach) {
        for (var t : towers) {
            if (t.kind != SiegeTower.Kind.WALL) continue;
            for (var b : t.blocks())
                if (b.getY() == 0 && flat(Vec3.atBottomCenterOf(b), mob.position()) < reach + .3) return t;
        }
        return null;
    }

    ServerPlayer prey(Mob mob, double range) {
        return players().stream()
                .filter(p -> p.isAlive() && !p.isCreative() && !p.isSpectator() && p.distanceTo(mob) < range)
                .min(Comparator.comparingDouble(p -> p.distanceToSqr(mob)))
                .orElse(null);
    }

    static void strike(ServerLevel level, Mob mob, double amount) {
        if (!mob.isAlive()) return;
        // Many towers, one monster: no blow is swallowed by the one before it.
        int cooldown = mob.damageCooldownTime;
        mob.damageCooldownTime = 0;
        mob.hurtServer(level, level.damageSources().magic(), (float) amount);
        mob.damageCooldownTime = cooldown;
    }

    // ---------------------------------------------------------------- spells to choose from

    private static final class Book {
        final Spell spell;
        Display.ItemDisplay tome;
        Display.TextDisplay label;
        Interaction box;

        Book(Spell spell) {
            this.spell = spell;
        }
    }

    /**
     * Left out of the choice: what needs a sword in hand, walls the monsters could never pass, wards made for a home, what
     * points monsters somewhere else than the crystal, and what only pays outside.
     */
    private static final Set<Spell> LEFT_OUT = Set.of(
            Spell.LIGHTBRAND,
            Spell.STONE_WALL,
            Spell.SANCTUARY,
            Spell.TAUNT,
            Spell.POOR_MANS_ROSE,
            Spell.PURIFY,
            Spell.EMBERWALK,
            Spell.GUANYIN,
            Spell.TROJAN_HORSE,
            Spell.CAGE,
            Spell.REWIND);

    /** Three spells nobody here has, better ones the later the wave, at least two of them attacks. */
    private List<Spell> roll(int beaten) {
        var owned = new HashSet<Spell>();
        for (var p : players()) owned.addAll(spells(p));
        int from = List.of(2, 2, 3, 4).get(Math.clamp(beaten, 1, 4) - 1), to = Math.min(5, from + 1);
        if (round > 1) from = Math.min(4, from + 1);
        var pool = new ArrayList<Spell>();
        for (var s : Spell.values())
            if (s.tier >= from
                    && s.tier <= Math.max(to, from + 1)
                    && (s.kind == Spell.Kind.ATTACK || s.kind == Spell.Kind.DEFENCE)
                    && !LEFT_OUT.contains(s)
                    && !owned.contains(s)
                    && ModItems.TOMES.containsKey(s)) pool.add(s);
        Collections.shuffle(pool, new java.util.Random(level.getRandom().nextLong()));
        var out = new ArrayList<Spell>();
        for (var s : pool)
            if (out.size() < 3
                    && (s.kind == Spell.Kind.ATTACK || out.stream().allMatch(o -> o.kind == Spell.Kind.ATTACK)))
                out.add(s);
        return out;
    }

    static List<Spell> spells(Player p) {
        var out = new ArrayList<Spell>();
        var stacks = new ArrayList<ItemStack>();
        for (var s : p.getInventory()) stacks.add(s); // the off hand is one of its slots
        for (var s : stacks) {
            if (Spellstone.is(s))
                for (var t : Spellstone.tomes(s)) if (TomeItem.spellOf(t) != null) out.add(TomeItem.spellOf(t));
            if (TomeItem.spellOf(s) != null) out.add(TomeItem.spellOf(s));
        }
        return out;
    }

    List<Spell> offered() {
        return books.stream().map(b -> b.spell).toList();
    }

    private void offer(List<Spell> spells) {
        clearBooks();
        chose.clear();
        for (int i = 0; i < spells.size() && i < Castle.ALTARS.length; i++) {
            var book = new Book(spells.get(i));
            books.add(book); // before its click box enters the world, which lets in only boxes on offer
            Vec3 at = Castle.ALTARS[i];
            book.tome =
                    SpellKit.effectItem(level, at.add(0, 1.35, 0), ModItems.TOMES.get(book.spell), book.spell.tomeId());
            var rarity = LootRoller.Rarity.ofTier(book.spell.tier);
            book.label = text(
                    at.add(0, 2.05, 0),
                    Component.literal(book.spell.label)
                            .withStyle(rarity.color, ChatFormatting.BOLD)
                            .append(Component.literal("\n" + wrap(book.spell.description, 34))
                                    .withStyle(s ->
                                            s.withColor(ChatFormatting.WHITE).withBold(false))),
                    .55f,
                    0x90100818);
            if (book.label != null) book.label.setViewRange(.35f);
            book.box = EntityTypes.INTERACTION.create(level, EntitySpawnReason.COMMAND);
            if (book.box != null) {
                book.box.setWidth(1.5f);
                book.box.setHeight(2.2f);
                book.box.setResponse(true);
                book.box.setPos(at.x, at.y + .4, at.z);
                book.box.addTag(TAG);
                level.addFreshEntity(book.box);
            }
        }
    }

    /** Breaks a sentence into lines of about {@code width} letters: a floating text never wraps by itself this narrow. */
    static String wrap(String text, int width) {
        var out = new StringBuilder();
        int line = 0;
        for (var word : text.split(" ")) {
            if (line > 0 && line + word.length() > width) {
                out.append('\n');
                line = 0;
            } else if (line > 0) {
                out.append(' ');
                line++;
            }
            out.append(word);
            line += word.length();
        }
        return out.toString();
    }

    /** Whether a click box belongs to a book on offer now (any other is a leftover of a crash). */
    boolean offers(Entity box) {
        return books.stream().anyMatch(b -> b.box == box);
    }

    boolean choose(ServerPlayer p, int index) {
        if (phase != Phase.PICK || index >= books.size()) return false;
        if (!chose.add(p.getUUID())) return refuse(p, "You have chosen already: wait for the others");
        var spell = books.get(index).spell;
        var tome = new ItemStack(ModItems.TOMES.get(spell));
        boolean stored = store(p, tome);
        if (!stored) p.getInventory().add(tome);
        Vec3 at = Castle.ALTARS[index].add(0, 1.3, 0);
        level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, at.x, at.y, at.z, 40, .3, .4, .3, .3);
        level.playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1, 1.2f);
        p.sendSystemMessage(Component.literal(
                        spell.label + (stored ? " is in your Spellstone" : " is in your bag: your Spellstone is full"))
                .withStyle(ChatFormatting.AQUA));
        if (players().stream().allMatch(o -> chose.contains(o.getUUID()))) build();
        return true;
    }

    /** Into the first empty slot of the Spellstone. */
    private static boolean store(ServerPlayer p, ItemStack tome) {
        var stones = new ArrayList<ItemStack>(List.of(p.getOffhandItem()));
        for (var s : p.getInventory()) stones.add(s);
        for (var stone : stones) {
            if (!Spellstone.is(stone)) continue;
            var slots = new ArrayList<>(Spellstone.tomes(stone));
            for (int i = 0; i < slots.size(); i++)
                if (slots.get(i).isEmpty()) {
                    slots.set(i, tome.copy());
                    Spellstone.store(stone, slots);
                    return true;
                }
        }
        return false;
    }

    private void clearBooks() {
        for (var b : books) {
            SpellKit.drop(b.tome);
            SpellKit.drop(b.label);
            if (b.box != null) b.box.discard();
        }
        books.clear();
    }

    // ---------------------------------------------------------------- the player's things

    void join(ServerPlayer p) {
        if (!Boolean.TRUE.equals(p.getAttached(MET))) {
            p.setAttached(MET, true);
            kit(p);
            home(p);
            p.connection.send(new ClientboundSetTitlesAnimationPacket(20, 90, 30));
            p.connection.send(new ClientboundSetSubtitleTextPacket(
                    Component.literal("Build towers, then blow the War Horn").withStyle(ChatFormatting.WHITE)));
            p.connection.send(new ClientboundSetTitleTextPacket(
                    Component.literal("Crystal Castle").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD)));
            for (var line : List.of(
                    "1. Pick a tower in your hotbar and right-click to build it.",
                    "2. Blow the War Horn, your last slot, to start a wave.",
                    "3. Don't let them break the crystal."))
                p.sendSystemMessage(Component.literal(line).withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        if (p.gameMode() == GameType.SURVIVAL) p.setGameMode(GameType.ADVENTURE);
        p.setAttached(LIGHT, light);
    }

    void home(ServerPlayer p) {
        p.teleportTo(
                level, Castle.BASE.getX() + .5, Castle.BASE.getY(), Castle.BASE.getZ() + .5, Set.of(), 180, 8, false);
    }

    /** The spells everyone starts with: the Bolt and one of these at random. */
    private static final List<Spell> FIRST = List.of(Spell.BOULDER, Spell.WINTERS_BREATH, Spell.THUNDERPEAL);

    void kit(ServerPlayer p) {
        var inv = p.getInventory();
        inv.setItem(0, LootRoller.starterStaff(p.getRandom()));
        for (var item : SiegeItem.ALL) inv.setItem(item.slot, new ItemStack(item));
        var stone = new ItemStack(Spellstone.ITEM);
        Spellstone.store(
                stone,
                List.of(
                        new ItemStack(ModItems.TOMES.get(Spell.ARCANE_BOLT)),
                        new ItemStack(ModItems.TOMES.get(FIRST.get(p.getRandom().nextInt(FIRST.size()))))));
        p.setItemInHand(InteractionHand.OFF_HAND, stone);
        p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        p.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
        p.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
    }

    /** A better staff after the second and the fourth wave of the first round. */
    private void arm(int beaten) {
        if (round > 1 || beaten % 2 != 0) return;
        var tier = beaten == 2 ? ModItems.Tier.IRON : ModItems.Tier.DIAMOND;
        for (var p : players()) {
            var staff = LootRoller.rollShopStaff(
                    p.getRandom(), beaten == 2 ? LootRoller.Rarity.RARE : LootRoller.Rarity.LEGENDARY, tier);
            var inv = p.getInventory();
            var old = inv.getItem(0);
            inv.setItem(0, staff);
            if (!old.isEmpty() && !old.is(ModItems.STARTER_STAFF)) inv.add(old);
            p.sendSystemMessage(Component.literal("A better staff: ")
                    .withStyle(ChatFormatting.AQUA)
                    .append(staff.getHoverName()));
        }
    }

    /** The castle's own tools never leave the player: dropped or misplaced ones come back. */
    private void keepKit(ServerPlayer p) {
        for (var e : level.getEntitiesOfClass(
                ItemEntity.class,
                p.getBoundingBox().inflate(12),
                e -> e.getItem().getItem() instanceof SiegeItem)) e.discard();
        if (p.isCreative() || !p.isAlive()) return;
        var inv = p.getInventory();
        for (var item : SiegeItem.ALL) {
            boolean has = p.containerMenu.getCarried().is(item);
            for (var s : inv) has |= s.is(item);
            if (has) continue;
            if (inv.getItem(item.slot).isEmpty()) inv.setItem(item.slot, new ItemStack(item));
            else inv.add(new ItemStack(item));
        }
        for (var slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET))
            if (p.getItemBySlot(slot).isDamaged()) p.getItemBySlot(slot).setDamageValue(0);
        p.getFoodData().setFoodLevel(20);
        p.getFoodData().setSaturation(5);
    }

    // ---------------------------------------------------------------- what is shown

    /** A see-through tower where the next one would stand, and its reach. */
    private final class Ghost {
        SiegeTower.Kind kind;
        final List<Display.ItemDisplay> shape = new ArrayList<>();

        void drop() {
            shape.forEach(SpellKit::drop);
            shape.clear();
            kind = null;
        }

        void show(ServerPlayer p, SiegeTower.Kind want) {
            var spot = spot(p, want);
            if (spot == null) {
                drop();
                return;
            }
            if (kind != want) {
                drop();
                kind = want;
                for (int i = 0; i < (want == SiegeTower.Kind.FIRE ? 3 : 1); i++) {
                    var d = SpellKit.effectItem(
                            level,
                            Vec3.atBottomCenterOf(spot.at),
                            Items.STICK,
                            want.lane ? want.id() : want.id() + "_ghost");
                    if (d == null) continue;
                    d.setGlowingTag(true);
                    d.setViewRange(2);
                    shape.add(d);
                }
            }
            boolean rich = light >= want.cost, good = spot.problem == null && rich;
            float s = want.lane ? 1 : 1.5f;
            var side = Vec3.atLowerCornerOf(spot.way.getClockWise().getUnitVec3i());
            for (int i = 0; i < shape.size(); i++) {
                var d = shape.get(i);
                Vec3 at = Vec3.atBottomCenterOf(spot.at).add(shape.size() == 3 ? side.scale((i - 1) * 3) : Vec3.ZERO);
                d.setPos(at);
                d.setGlowColorOverride(good ? 0x5CFF8A : 0xFF4A4A);
                SpellKit.poseFromBase(d, want.lane ? SiegeTower.across(spot.way) : new Quaternionf(), s, s, 1);
            }
            if (want.range > 0 && age % 6 == 0) {
                var dust = new DustParticleOptions(good ? 0x8AF0FF : 0xFF6A5A, 1.1f);
                int n = (int) (want.range * 5);
                for (int i = 0; i < n; i++) {
                    double a = Math.PI * 2 * i / n;
                    double x = spot.at.getX() + .5 + Math.cos(a) * want.range,
                            z = spot.at.getZ() + .5 + Math.sin(a) * want.range;
                    if (Castle.inside(x, z))
                        level.sendParticles(
                                p,
                                dust,
                                true,
                                true,
                                x,
                                Castle.floor((int) Math.floor(x), (int) Math.floor(z)) + .3,
                                z,
                                1,
                                0,
                                0,
                                0,
                                0);
                }
            }
            if (age % 5 != 0) return;
            var line = Component.literal(want.label + " · " + want.cost + " Light")
                    .withStyle(rich ? ChatFormatting.GREEN : ChatFormatting.RED);
            String more = spot.problem != null ? spot.problem : rich ? "Right-click to build" : "Not enough Light";
            p.sendSystemMessage(
                    line.append(
                            Component.literal("  " + more).withStyle(good ? ChatFormatting.WHITE : ChatFormatting.RED)),
                    true);
        }
    }

    private Display.TextDisplay text(Vec3 at, Component words, float size, int back) {
        var d = EntityTypes.TEXT_DISPLAY.create(level, EntitySpawnReason.COMMAND);
        if (d == null) return null;
        d.setText(words);
        d.setBackgroundColor(back);
        d.setFlags(Display.TextDisplay.FLAG_SHADOW);
        d.setBillboardConstraints(Display.BillboardConstraints.CENTER);
        d.setTransformation(
                new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(size), new Quaternionf()));
        return SpellKit.track(level, d, at);
    }

    /** Over each gate the next wave uses: what is coming. */
    private void showSigns() {
        clearSigns();
        for (var lane : Castle.Lane.values()) {
            String who = SiegeWaves.sign(wave, lane);
            if (who.isEmpty()) continue;
            var d = text(
                    lane.sign(),
                    Component.literal("Wave " + wave)
                            .withStyle(ChatFormatting.RED, ChatFormatting.BOLD)
                            .append(Component.literal("\n" + who)
                                    .withStyle(s ->
                                            s.withColor(ChatFormatting.WHITE).withBold(false))),
                    4.2f,
                    0xA0180408);
            if (d == null) continue;
            d.setViewRange(3);
            signs.add(d);
        }
    }

    private void clearSigns() {
        signs.forEach(SpellKit::drop);
        signs.clear();
    }

    private void dropCrystal() {
        for (var d : new Display.ItemDisplay[] {heart, halo, shine}) SpellKit.drop(d);
        heart = halo = shine = null;
    }

    private void crystalDisplay() {
        dropCrystal();
        heart = SpellKit.effectItem(level, Castle.CRYSTAL.add(0, 4.4, 0), Items.STICK, "castle_crystal");
        halo = SpellKit.effectItem(level, Castle.CRYSTAL.add(0, 4.4, 0), Items.STICK, "castle_crystal_shards");
        shine = SpellKit.effectItem(level, Castle.CRYSTAL.add(0, 4.6, 0), Items.STICK, "castle_glow");
        for (var d : new Display.ItemDisplay[] {heart, halo, shine}) if (d != null) d.setViewRange(4);
        for (int x = -1; x <= 1; x++)
            for (int z = -1; z <= 1; z++)
                for (int y = 1; y < 8; y++) {
                    var b = BlockPos.containing(Castle.CRYSTAL).offset(x, y, z);
                    if (level.getBlockState(b).isAir())
                        level.setBlock(b, Blocks.BARRIER.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
    }

    private void showCrystal() {
        if (heart == null || halo == null || shine == null) return;
        // It turns faster and shakes as it weakens.
        float left = crystal / CRYSTAL;
        turn += .02f + .05f * (1 - left);
        float shake = sinceHurt < 6 ? .12f : 0;
        double bob = Math.sin(age * .05) * .18;
        var r = level.getRandom();
        heart.setPos(Castle.CRYSTAL.add((r.nextFloat() - .5) * shake, 4.4 + bob, (r.nextFloat() - .5) * shake));
        SpellKit.poseItem(heart, new Quaternionf().rotationY(turn), 5, 5, 5);
        halo.setPos(Castle.CRYSTAL.add(0, 4.4 - bob, 0));
        SpellKit.poseItem(halo, new Quaternionf().rotationY(-turn * 1.6f).rotateX(.16f), 5, 5, 5);
        // Its light breathes, flares at every blow and shrinks as it fails.
        float wide = (sinceHurt < 8 ? 18 : 15) * (.55f + .45f * left) * (1 + .04f * (float) Math.sin(age * .06));
        SpellKit.poseItem(shine, new Quaternionf(), wide, wide, wide);
        if (age % 4 == 0) {
            double a = r.nextDouble() * Math.PI * 2;
            level.sendParticles(
                    ParticleTypes.END_ROD,
                    Castle.CRYSTAL.x + Math.cos(a) * 2.2,
                    1.2,
                    Castle.CRYSTAL.z + Math.sin(a) * 2.2,
                    0,
                    0,
                    1,
                    0,
                    .09);
        }
        if (left < .5f && age % 6 == 0)
            level.sendParticles(ParticleTypes.CRIT, Castle.CRYSTAL.x, 4, Castle.CRYSTAL.z, 5, .9, 1.6, .9, .1);
    }

    private static final DustParticleOptions WARNING = new DustParticleOptions(0xFF3B30, 1.6f);

    /** Beads of red light run down every lane the next wave will use. */
    private void showLanes() {
        if (age % 3 != 0) return;
        for (var lane : Castle.Lane.values()) {
            if (SiegeWaves.sign(wave, lane).isEmpty()) continue;
            double from = 0, bead = age * .35 % 11;
            for (int i = 0; i + 1 < lane.corners(); i++) {
                Vec3 a = lane.corner(i), b = lane.corner(i + 1);
                double len = a.distanceTo(b);
                for (; bead < from + len; bead += 11) {
                    Vec3 p = a.lerp(b, (bead - from) / len);
                    level.sendParticles(WARNING, true, true, p.x, .35, p.z, 2, .12, .05, .12, 0);
                }
                from += len;
            }
        }
    }

    private void bars() {
        crystalBar.setProgress(Math.clamp(crystal / CRYSTAL, 0, 1));
        crystalBar.setColor(crystal < CRYSTAL * .35f ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.PINK);
        crystalBar.setName(Component.literal("Crystal  " + Math.round(crystal) + " / " + Math.round(CRYSTAL))
                .withStyle(ChatFormatting.LIGHT_PURPLE));
        String name = (round > 1 ? "Round " + round + "  ·  " : "") + "Wave " + wave + " of " + WAVES + "  ·  ";
        int left = queue.size() + foes.size();
        name += switch (phase) {
            case BUILD -> "build, then blow the War Horn";
            case PICK -> "choose a spell: the books by the keep";
            case FALLEN -> "the crystal broke";
            case WON -> "the crystal stands";
            case FIGHT -> left + (left == 1 ? " monster left" : " monsters left");
        };
        int all = SiegeWaves.queue(wave, round).size();
        waveBar.setProgress(phase == Phase.FIGHT ? Math.clamp(left / (float) Math.max(1, all), 0, 1) : 1);
        waveBar.setColor(phase == Phase.FIGHT ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.WHITE);
        waveBar.setName(Component.literal(name));
        for (var p : level.getServer().getPlayerList().getPlayers()) {
            crystalBar.addPlayer(p);
            waveBar.addPlayer(p);
        }
    }

    void tell(String words, ChatFormatting colour) {
        for (var p : players()) p.sendSystemMessage(Component.literal(words).withStyle(colour), true);
    }

    private void title(String big, String small, ChatFormatting colour) {
        for (var p : level.getServer().getPlayerList().getPlayers()) {
            p.connection.send(new ClientboundSetTitlesAnimationPacket(8, 60, 20));
            p.connection.send(new ClientboundSetSubtitleTextPacket(
                    Component.literal(small).withStyle(ChatFormatting.WHITE)));
            p.connection.send(
                    new ClientboundSetTitleTextPacket(Component.literal(big).withStyle(colour, ChatFormatting.BOLD)));
        }
    }

    String mood() {
        return switch (phase) {
            case BUILD, PICK, FALLEN -> "stirring";
            case WON -> "finale";
            case FIGHT -> wave == WAVES ? "boss" : "hunt";
        };
    }

    // ---------------------------------------------------------------- the clock

    void tick() {
        age++;
        sinceHurt++;
        sinceWarned++;
        switch (phase) {
            case FIGHT -> fight();
            case FALLEN -> {
                if (++clock <= 90) break;
                restore(save);
                refresh();
            }
            case WON -> {
                if (++clock > 220) restore(Save.fresh(round + 1));
            }
            case BUILD -> showLanes();
            case PICK -> showBooks();
        }
        for (var t : List.copyOf(towers)) t.tick();
        showCrystal();
        if (age % 5 == 0) bars();
        var here = level.getServer().getPlayerList().getPlayers();
        ghosts.entrySet().removeIf(e -> {
            boolean gone = here.stream().noneMatch(p -> p.getUUID().equals(e.getKey()));
            if (gone) e.getValue().drop();
            return gone;
        });
        for (var p : here) {
            Integer shown = p.getAttached(LIGHT);
            if (shown == null || shown != light) p.setAttached(LIGHT, light);
            if (p.level() != level || !p.isAlive()) continue;
            // Nobody leaves the castle, whatever carried them.
            boolean free = p.isCreative() || p.isSpectator();
            if (!free && (!Castle.inside(p.getX(), p.getZ()) || p.getY() < -2 || p.getY() > 44)) {
                p.stopRiding();
                p.setDeltaMovement(Vec3.ZERO);
                home(p);
                p.sendSystemMessage(
                        Component.literal("There is no way out of the castle").withStyle(ChatFormatting.GRAY), true);
            }
            if (age % 20 == 0) keepKit(p);
            var held = p.getMainHandItem().getItem();
            var ghost = ghosts.computeIfAbsent(p.getUUID(), id -> new Ghost());
            if (held instanceof SiegeItem s && s.tower != null && phase != Phase.FALLEN && phase != Phase.WON)
                ghost.show(p, s.tower);
            else ghost.drop();
            if (held == SiegeItem.HAMMER && age % 5 == 0) {
                var t = aimed(p);
                p.sendSystemMessage(
                        t == null
                                ? Component.literal("Point at a tower to upgrade, mend or sell it")
                                        .withStyle(ChatFormatting.GRAY)
                                : describe(t),
                        true);
            }
            if (held == SiegeItem.HORN && phase == Phase.BUILD && age % 5 == 0)
                p.sendSystemMessage(
                        Component.literal("Right-click to call wave " + wave).withStyle(ChatFormatting.GOLD), true);
        }
    }

    private void showBooks() {
        for (int i = 0; i < books.size(); i++) {
            var b = books.get(i);
            if (b.tome == null) continue;
            Vec3 at = Castle.ALTARS[i];
            b.tome.setPos(at.add(0, 1.35 + Math.sin(age * .07 + i) * .08, 0));
            SpellKit.poseItem(b.tome, new Quaternionf().rotationY(age * .04f + i), .9f, .9f, .9f);
            if (age % 3 == 0)
                level.sendParticles(
                        ParticleTypes.END_ROD, true, true, at.x, at.y + 3.4 + age % 60 * .2, at.z, 1, .05, .05, .05, 0);
        }
    }

    // ---------------------------------------------------------------- for the castle test

    Map<String, Object> state() {
        var out = new LinkedHashMap<String, Object>();
        out.put("phase", phase);
        out.put("wave", wave);
        out.put("light", light);
        out.put("crystal", Math.round(crystal));
        out.put("foes", foes.size() + "+" + queue.size());
        out.put("towers", towers.size());
        out.put("wins", wins);
        return out;
    }

    /** Everyone still to come, now. */
    void rush() {
        while (!queue.isEmpty()) {
            var next = queue.poll();
            SiegeFoe.spawn(this, next.kind(), next.lane(), next.boss());
        }
    }

    /** Only this kind comes, at once. */
    void only(SiegeFoe.Kind kind) {
        queue.removeIf(c -> c.kind() != kind);
        rush();
    }

    int wins() {
        return wins;
    }

    /** The barriers that ought to stand now, and only those. */
    boolean tidy() {
        return new HashSet<>(level.getAttachedOrElse(BODIES, List.<BlockPos>of()))
                .equals(new HashSet<>(
                        towers.stream().flatMap(t -> t.blocks().stream()).toList()));
    }

    static String names(Object[] all) {
        return String.join(", ", Arrays.stream(all).map(Object::toString).toList());
    }
}
