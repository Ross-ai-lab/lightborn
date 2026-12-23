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
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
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

    /** How hard a game is, chosen before it begins (owner, 2026-12-23), and what it pays for that. */
    public enum Challenge {
        EASY("Easy", "Weaker monsters. Good to learn.", 0xFF7CD66A, .6, .7, 0, .7),
        MEDIUM("Medium", "A fair fight.", 0xFFFFD86B, 1, 1, 0, 1),
        HARD("Hard", "Strong monsters, better loot.", 0xFFFF9A4A, 1.3, 1.25, 1, 1.6),
        NIGHTMARE("Nightmare", "For a high castle level. The best loot.", 0xFFFF5A5A, 1.8, 1.6, 2, 2.6);
        public final String label, words;
        public final int hue;
        /** Monster health, how hard they hit, how much rarer the loot is, and the experience. */
        final double health, blows;

        final int loot;
        public final double learning;

        Challenge(String label, String words, int hue, double health, double blows, int loot, double learning) {
            this.label = label;
            this.words = words;
            this.hue = hue;
            this.health = health;
            this.blows = blows;
            this.loot = loot;
            this.learning = learning;
        }

        static Challenge named(String name) {
            for (var c : values()) if (c.name().equals(name)) return c;
            return MEDIUM;
        }
    }

    static final int WAVES = 5, START_LIGHT = 160;
    static final float CRYSTAL = 500;

    /** The Defense Units there is room for, and how many more each later round. */
    static final int ROOM = 60, MORE_ROOM = 10;

    /** One tower as saved. {@code way} is where it looked before towers could look anywhere (before 1.0.66). */
    record Built(String kind, BlockPos at, int way, int rank, float yaw, Optional<BlockPos> end) {
        static final Codec<Built> CODEC = RecordCodecBuilder.create(i -> i.group(
                        Codec.STRING.fieldOf("kind").forGetter(Built::kind),
                        BlockPos.CODEC.fieldOf("at").forGetter(Built::at),
                        Codec.INT.optionalFieldOf("way", 2).forGetter(Built::way),
                        Codec.INT.fieldOf("rank").forGetter(Built::rank),
                        Codec.FLOAT.optionalFieldOf("yaw", Float.NaN).forGetter(Built::yaw),
                        BlockPos.CODEC.optionalFieldOf("end").forGetter(Built::end))
                .apply(i, Built::new));
    }

    /**
     * The game before the next wave: {@code offer} holds the spells still waiting to be chosen from, {@code chests} the
     * chests still shut and {@code purse} the Light in each.
     */
    record Save(
            int round,
            int wave,
            int light,
            List<Built> towers,
            List<String> offer,
            List<Integer> chests,
            int purse,
            CastleMap map,
            Challenge challenge) {
        static final Codec<Save> CODEC = RecordCodecBuilder.create(i -> i.group(
                        Codec.INT.fieldOf("round").forGetter(Save::round),
                        Codec.INT.fieldOf("wave").forGetter(Save::wave),
                        Codec.INT.fieldOf("light").forGetter(Save::light),
                        Built.CODEC.listOf().fieldOf("towers").forGetter(Save::towers),
                        Codec.STRING.listOf().fieldOf("offer").forGetter(Save::offer),
                        Codec.INT.listOf().optionalFieldOf("chests", List.of()).forGetter(Save::chests),
                        Codec.INT.optionalFieldOf("purse", 0).forGetter(Save::purse),
                        Codec.STRING
                                .xmap(CastleMap::named, CastleMap::name)
                                .optionalFieldOf("map", CastleMap.CASTLE)
                                .forGetter(Save::map),
                        Codec.STRING
                                .xmap(Challenge::named, Challenge::name)
                                .optionalFieldOf("challenge", Challenge.MEDIUM)
                                .forGetter(Save::challenge))
                .apply(i, Save::new));

        Save richer(int more) {
            return new Save(round, wave, light + more, towers, offer, chests, purse, map, challenge);
        }

        static Save fresh(int round) {
            return fresh(round, CastleMap.CASTLE, Challenge.MEDIUM, 0);
        }

        static Save fresh(int round, CastleMap map, Challenge challenge, int more) {
            return new Save(
                    round,
                    1,
                    START_LIGHT + 60 * (round - 1) + more,
                    List.of(),
                    List.of(),
                    List.of(),
                    0,
                    map,
                    challenge);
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
    /** On a player: the Defense Units in use and the room for them, as {@code used * 1000 + room}. */
    public static final AttachmentType<Integer> UNITS = AttachmentRegistry.<Integer>create(
            ModItems.id("siege_units"), b -> b.syncWith(ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.targetOnly()));
    /** On a player: the six towers in the hotbar, by name. */
    private static final AttachmentType<List<String>> PLANS = AttachmentRegistry.<List<String>>create(
            ModItems.id("siege_plans"), b -> b.persistent(Codec.STRING.listOf()).copyOnDeath());
    /** On a player: which version of the rules it has been told. */
    private static final AttachmentType<Integer> TOLD = AttachmentRegistry.<Integer>create(
            ModItems.id("siege_told"), b -> b.persistent(Codec.INT).copyOnDeath());
    /** On a player: has been given the kit. */
    private static final AttachmentType<Boolean> MET = AttachmentRegistry.<Boolean>create(
            ModItems.id("siege_met"), b -> b.persistent(Codec.BOOL).copyOnDeath());

    /** Marks the click boxes round the offered books: never kept in a saved world. */
    static final String TAG = "lightborn_siege";

    /** On a player: which castle game is on, as {@code map * 10 + challenge}, for the menu. */
    public static final AttachmentType<Integer> GAME = AttachmentRegistry.<Integer>create(
            ModItems.id("siege_game"), b -> b.syncWith(ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.targetOnly()));

    private static Siege game;

    /** What this player has to build with, or -1 where no siege is played; asked on either side. */
    public static int light(Player p) {
        Integer light = p == null ? null : p.getAttached(LIGHT);
        return light == null ? -1 : light;
    }

    static Siege current() {
        return game;
    }

    static void init() {
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> touched(player, hand, entity));
        AttackEntityCallback.EVENT.register(
                (player, level, hand, entity, hit) -> touched(player, InteractionHand.MAIN_HAND, entity));
        // The map table by the books opens the page where a game is chosen.
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (!(player instanceof ServerPlayer p)
                    || game == null
                    || !level.getBlockState(hit.getBlockPos()).is(Blocks.CARTOGRAPHY_TABLE))
                return InteractionResult.PASS;
            if (hand == InteractionHand.MAIN_HAND && ServerPlayNetworking.canSend(p, CastlePackets.Choose.TYPE))
                ServerPlayNetworking.send(p, new CastlePackets.Choose());
            return InteractionResult.SUCCESS;
        });
        // A chest of Light opens at a touch and shows no slots.
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (!(player instanceof ServerPlayer)
                    || game == null
                    || !level.getBlockState(hit.getBlockPos()).is(Blocks.CHEST)
                    || !Castle.chests().contains(hit.getBlockPos())) return InteractionResult.PASS;
            if (hand == InteractionHand.MAIN_HAND) game.loot.open(hit.getBlockPos());
            return InteractionResult.SUCCESS;
        });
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

    /** The game this world remembers. */
    static Save saved(ServerLevel level) {
        return level.getAttachedOrElse(SAVE, Save.fresh(1));
    }

    static void open(ServerLevel level) {
        game = new Siege(level);
        for (var b : level.getAttachedOrElse(BODIES, List.<BlockPos>of()))
            if (level.getBlockState(b).is(Blocks.BARRIER)
                    || level.getBlockState(b).is(SiegeBody.BLOCK)) level.setBlock(b, Blocks.AIR.defaultBlockState(), 3);
        game.restore(saved(level));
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
    final List<SiegeShot> shots = new ArrayList<>();
    final SiegeLoot loot = new SiegeLoot(this);
    /** Things that go on for a while and end with the wave: burning ground, a cloud of gas. */
    private final List<During> going = new ArrayList<>();
    /** Someone who plays without being on the player list: the castle test's stand-in. */
    ServerPlayer pilot;

    Phase phase = Phase.BUILD;
    int round = 1, wave = 1, light;
    CastleMap map = CastleMap.CASTLE;
    Challenge challenge = Challenge.MEDIUM;
    float crystal = CRYSTAL;
    /** Light lent after each failed try at a wave, the first five times. */
    static final int RETRY = 30;

    private int tries;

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
    private static final double[] TOUGH = {1, 1.1, 1.35, 1.9, 2.7, 3.8};

    /** How much more health the monsters have: from the third wave on, and a lot in later rounds. */
    double toughness() {
        return (1 + .6 * (round - 1)) * TOUGH[Math.clamp(wave, 1, WAVES)] * map.tough * challenge.health * trial;
    }

    /** Only the castle test turns this: how the waves would go with monsters so much tougher. */
    static double trial = 1;

    /** How much harder they hit the crystal and the towers in later rounds. */
    double fury() {
        return (1 + .3 * (round - 1)) * challenge.blows;
    }

    /** The most points anyone here has in a skill: what helps the towers helps them all. */
    int skill(CastleLevels.Skill skill) {
        int most = 0;
        for (var p : players()) most = Math.max(most, CastleLevels.rank(p, skill));
        return most;
    }

    /** The start of a round, on this map and as hard as now. */
    Save fresh(int round) {
        return Save.fresh(round, map, challenge, 20 * skill(CastleLevels.Skill.PURSE));
    }

    /** Another game: the towers and the wave go, the ground changes; spells, things and levels stay. */
    void anew(CastleMap to, Challenge hard) {
        tries = 0;
        boolean moves = to != Castle.map;
        map = to;
        challenge = hard;
        var start = fresh(1);
        if (moves) {
            sweep();
            CrystalCastle.lay(level, to);
        }
        restore(start);
        refresh();
        for (var p : level.getServer().getPlayerList().getPlayers()) {
            p.stopRiding();
            home(p);
            level.playSound(null, p.blockPosition(), SoundEvents.PORTAL_TRAVEL, SoundSource.PLAYERS, .25f, 1.4f);
        }
        title(to.label, hard.label + ". " + to.tip, ChatFormatting.LIGHT_PURPLE);
    }

    /** What a blow does to a tower, more each wave: later on a wall must be mended or doubled, not just stand there. */
    float wreck() {
        return 1 + .3f * wave;
    }

    List<ServerPlayer> players() {
        var out = new ArrayList<>(level.getServer().getPlayerList().getPlayers());
        if (pilot != null) out.add(pilot);
        return out;
    }

    /** Remembers the game as it stands now. Never called while a wave is fought. */
    private void keep() {
        var built = towers.stream()
                .map(t -> new Built(
                        t.kind.name(), t.at, t.way.get3DDataValue(), t.rank, t.yaw, Optional.ofNullable(t.end)))
                .toList();
        save = new Save(
                round,
                wave,
                // Gems still on their way count as yours.
                light + loot.lying(),
                built,
                phase == Phase.PICK ? books.stream().map(b -> b.spell.name()).toList() : List.of(),
                List.copyOf(loot.chests),
                loot.purse,
                map,
                challenge);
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
        going.clear();
        graves.clear();
        for (var q : List.copyOf(shots)) q.drop();
        shots.clear();
        loot.sweep();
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
        map = from.map();
        challenge = from.challenge();
        if (map != Castle.map) CrystalCastle.lay(level, map);
        crystal = CRYSTAL;
        for (var b : from.towers()) {
            try {
                var kind = SiegeTower.Kind.valueOf(b.kind());
                boolean square = kind.shape == SiegeTower.Shape.WALL || kind.shape == SiegeTower.Shape.STRIP;
                float yaw = !Float.isNaN(b.yaw())
                        ? b.yaw()
                        : square ? Direction.from3DDataValue(b.way()).toYRot() : lookout(b.at());
                towers.add(new SiegeTower(
                        this,
                        kind,
                        b.at(),
                        yaw,
                        b.end().orElse(b.at()),
                        Math.clamp(b.rank(), 1, SiegeTower.TOP_LEVEL)));
            } catch (IllegalArgumentException gone) {
                Lightborn.LOG.warn("The siege no longer has a tower called {}", b.kind());
            }
        }
        bodies();
        loot.restore(from.chests(), from.purse());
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
        for (var k : round == 1 ? SiegeWaves.news(map, wave) : List.<SiegeFoe.Kind>of())
            for (var p : level.getServer().getPlayerList().getPlayers())
                p.sendSystemMessage(Component.literal("New: " + k.one + ". ")
                        .withStyle(ChatFormatting.RED, ChatFormatting.BOLD)
                        .append(Component.literal(k.tip)
                                .withStyle(
                                        s -> s.withColor(ChatFormatting.WHITE).withBold(false))));
    }

    // ---------------------------------------------------------------- the player's hand

    /** Earned or paid. */
    void earn(int amount) {
        light = Math.max(0, light + amount);
    }

    /** Where a tower would stand and look if placed now, and why it may not. */
    record Spot(BlockPos at, float yaw, BlockPos end, String problem) {}

    /** The ground the player looks at; null when it is nothing at all. */
    BlockPos ground(ServerPlayer p) {
        Vec3 eye = p.getEyePosition(), end = eye.add(p.getLookAngle().scale(26));
        var hit = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        // A tower looked at is no ground: the plan would stand in the player's face.
        if (hit.getType() == HitResult.Type.MISS || bodyAt(hit.getBlockPos())) return null;
        // A wall or a drop looked at: the ground in front of it.
        Vec3 g = hit.getLocation()
                .add(Vec3.atLowerCornerOf(hit.getDirection().getUnitVec3i()).scale(.3));
        return BlockPos.containing(SpellKit.floor(level, g, 12).add(0, .01, 0));
    }

    /** The way to the nearest lane: where a tower looks when nobody has said. */
    static float lookout(BlockPos at) {
        Vec3 c = Vec3.atBottomCenterOf(at), best = null;
        for (var lane : Castle.lanes()) {
            Vec3 near = Castle.nearest(lane, c);
            if (best == null || near.distanceToSqr(c) < best.distanceToSqr(c)) best = near;
        }
        Vec3 out = best.subtract(c).multiply(1, 0, 1);
        return out.lengthSqr() < .5 ? 180 : SiegeTower.yaw(out);
    }

    /**
     * Whether this kind can stand here. Anywhere flat will do, on the floor and on the terrace, as in Dungeon Defenders
     * (owner, 2026-12-23); only the crystal's own ground, the gates, the books and the chests stay clear.
     */
    Spot spot(SiegeTower.Kind kind, BlockPos at, float yaw, BlockPos end) {
        if (kind.shape == SiegeTower.Shape.STRIP
                && Castle.run(at.getX(), at.getZ()) instanceof Castle.Run run
                && at.getY() < 2) {
            // In a lane it lies right across it, from wall to wall.
            at = new BlockPos(run.middle().getX(), at.getY(), run.middle().getZ());
            yaw = run.way().toYRot();
        }
        if (kind.shape == SiegeTower.Shape.BEAM && end != null) end = strung(kind, at, end);
        return new Spot(at, yaw, end, problem(kind, at, yaw, end));
    }

    /** Where a beam from here really ends: never too long, on the same floor, and square for a Physical Beam. */
    private static BlockPos strung(SiegeTower.Kind kind, BlockPos at, BlockPos to) {
        int dx = to.getX() - at.getX(), dz = to.getZ() - at.getZ();
        if (kind == SiegeTower.Kind.PHYSICAL) {
            if (Math.abs(dx) >= Math.abs(dz)) dz = 0;
            else dx = 0;
        }
        double len = Math.hypot(dx, dz);
        if (len > SiegeTower.BEAM_REACH) {
            dx = (int) Math.round(dx * SiegeTower.BEAM_REACH / len);
            dz = (int) Math.round(dz * SiegeTower.BEAM_REACH / len);
        }
        return at.offset(dx, 0, dz);
    }

    private String problem(SiegeTower.Kind kind, BlockPos at, float yaw, BlockPos end) {
        var way = Direction.fromYRot(yaw);
        boolean beam = kind.shape == SiegeTower.Shape.BEAM && end != null;
        if (beam && at.distSqr(end) < 3.9) return "Look further away: that is where the beam ends";
        var floor = new ArrayList<BlockPos>();
        if (kind == SiegeTower.Kind.PHYSICAL && beam)
            for (var b : BlockPos.betweenClosed(at, end)) floor.add(b.immutable());
        else if (beam) floor.addAll(List.of(at, end));
        else if (kind.shape == SiegeTower.Shape.WALL || kind.shape == SiegeTower.Shape.STRIP) {
            int half = kind.shape == SiegeTower.Shape.WALL ? 1 : SiegeTower.strip(at);
            for (int o = -half; o <= half; o++) floor.add(at.relative(way.getClockWise(), o));
        } else floor.add(at);
        for (var b : floor) {
            if (!Castle.inside(b.getX() + .5, b.getZ() + .5) || b.getY() > Castle.TOP + 3) return "Build on the ground";
            if (!level.getBlockState(b.below()).isFaceSturdy(level, b.below(), Direction.UP))
                return "Needs flat ground";
            for (int y = 0; y < (kind.shape == SiegeTower.Shape.BODY ? 3 : 2); y++)
                if (!taken(b.above(y)).isEmpty()) return "Something is in the way";
            Vec3 c = Vec3.atBottomCenterOf(b);
            if (b.getY() < 3 && kind != SiegeTower.Kind.HEALING && flat(c, Castle.crystal()) < 5.4)
                return "Too close to the crystal";
            for (var lane : Castle.lanes())
                if (b.getY() < 3 && flat(c, lane.corner(0)) < 11) return "Too close to the gate";
            for (var a : Castle.ALTARS) if (a.distanceTo(c) < 2) return "Keep the books clear";
            if (Castle.BASE.distSqr(b) < 4) return "Keep this spot clear: you arrive here";
            for (var chest : Castle.chests())
                if (chest.getY() == b.getY() && flat(Vec3.atBottomCenterOf(chest), c) < 1.8)
                    return "Chests of Light stand here";
        }
        double wide = room(kind);
        for (var t : towers) {
            if (kind == t.kind && kind.shape == SiegeTower.Shape.AURA && flat(t.foot, Vec3.atBottomCenterOf(at)) < 4)
                return "Too close to the other " + t.kind.label;
            if (Math.abs(t.at.getY() - at.getY()) > 2) continue;
            // Light passes everything: only a beam's posts need room, and only from what stands there.
            var mine = posts(kind, at, way, end);
            var its = posts(t.kind, t.at, t.way, t.end);
            for (var a : mine)
                for (var b : its) if (apart(a, b) < wide + room(t.kind)) return "Too close to the " + t.kind.label;
        }
        return null;
    }

    /** Every line a thing stands along: a beam of light only at its two posts. */
    private static List<Vec3[]> posts(SiegeTower.Kind kind, BlockPos at, Direction way, BlockPos end) {
        var line = SiegeTower.line(kind, at, way, end);
        return kind.shape == SiegeTower.Shape.BEAM && kind != SiegeTower.Kind.PHYSICAL
                ? List.of(new Vec3[] {line[0], line[0]}, new Vec3[] {line[1], line[1]})
                : List.<Vec3[]>of(line);
    }

    /** Half the ground a thing keeps for itself. */
    private static double room(SiegeTower.Kind kind) {
        return switch (kind.shape) {
            case WALL, STRIP, BEAM -> .45;
            case TRAP, AURA -> .7;
            case BODY -> kind.size > 2.5 ? 1.35 : kind.size > 1.85 ? 1.1 : .92;
        };
    }

    /** How far apart two lines on the ground lie, near enough. */
    private static double apart(Vec3[] a, Vec3[] b) {
        double least = Double.MAX_VALUE;
        for (int i = 0; i <= 8; i++)
            least = Math.min(least, SpellKit.distToSegment(a[0].lerp(a[1], i / 8.0), b[0], b[1]));
        for (int i = 0; i <= 8; i++)
            least = Math.min(least, SpellKit.distToSegment(b[0].lerp(b[1], i / 8.0), a[0], a[1]));
        return least;
    }

    /** What stands in a block, or nothing: a tower's own unseen body counts through its tower, not here. */
    private net.minecraft.world.phys.shapes.VoxelShape taken(BlockPos b) {
        var state = level.getBlockState(b);
        return state.is(Blocks.BARRIER) && bodyAt(b) || state.is(SiegeBody.BLOCK)
                ? net.minecraft.world.phys.shapes.Shapes.empty()
                : state.getCollisionShape(level, b);
    }

    private boolean bodyAt(BlockPos b) {
        return towers.stream().anyMatch(t -> t.blocks().contains(b));
    }

    /** The Defense Units in use, and the room there is. */
    int units() {
        return towers.stream().mapToInt(SiegeTower::units).sum();
    }

    int room() {
        return ROOM + MORE_ROOM * (round - 1) + 3 * skill(CastleLevels.Skill.ROOM);
    }

    /** Why this one cannot be paid for, or null. */
    private String poor(SiegeTower.Kind kind, int units) {
        if (light < kind.cost) return "Not enough Light: " + kind.label + " costs " + kind.cost;
        int free = room() - units();
        if (units > free) return "No room: it takes " + units + " space and only " + Math.max(0, free) + " is free";
        return null;
    }

    /** A right-click with a tower in hand: first where it stands, then (if it has a front) where it looks. */
    boolean place(ServerPlayer p, SiegeTower.Kind kind) {
        if (phase == Phase.FALLEN || phase == Phase.WON) return false;
        var ghost = ghosts.computeIfAbsent(p.getUUID(), id -> new Ghost());
        if (p.isShiftKeyDown() && ghost.first != null) {
            ghost.first = null;
            SpellKit.sound(level, p.position(), SoundEvents.UI_BUTTON_CLICK.value(), .3f, .8f);
            return true;
        }
        var spot = ghost.plan(p, kind);
        if (spot == null) return refuse(p, "Look at free ground");
        if (spot.problem != null) return refuse(p, spot.problem);
        String poor =
                poor(kind, kind.units(spot.end == null ? 0 : (int) Math.round(Math.sqrt(spot.at.distSqr(spot.end)))));
        if (poor != null) return refuse(p, poor);
        if (kind.solid()) {
            var way = Direction.fromYRot(spot.yaw);
            for (var b : SiegeTower.blocks(kind, spot.at, way, spot.end))
                for (var o : players())
                    if (o.getBoundingBox().intersects(new AABB(b))) return refuse(p, "You are in the way: step aside");
        }
        if (kind.aimed() && ghost.first == null) {
            ghost.first = spot.at;
            ghost.since = age;
            SpellKit.sound(level, Vec3.atBottomCenterOf(spot.at), SoundEvents.STONE_PLACE, .9f, 1.4f);
            return true;
        }
        // One held click must not place and aim it at once.
        if (kind.aimed() && age - ghost.since < 7) return false;
        ghost.first = null;
        return raise(kind, spot, p);
    }

    /** Pays for a tower and puts it up. */
    boolean raise(SiegeTower.Kind kind, Spot spot, ServerPlayer p) {
        int units = kind.units(spot.end == null ? 0 : (int) Math.round(Math.sqrt(spot.at.distSqr(spot.end))));
        String poor = poor(kind, units);
        if (poor != null) return p != null && refuse(p, poor);
        earn(-kind.cost);
        stand(kind, spot.at, spot.yaw, spot.end);
        if (phase != Phase.FIGHT) keep();
        return true;
    }

    /** Puts a tower up, paid for or not. */
    SiegeTower stand(SiegeTower.Kind kind, BlockPos at, float yaw, BlockPos end) {
        for (var b : SiegeTower.blocks(kind, at, Direction.fromYRot(yaw), end))
            if (!level.getBlockState(b).isAir()) level.setBlock(b, Blocks.AIR.defaultBlockState(), 3);
        var t = new SiegeTower(this, kind, at, yaw, end, 1);
        towers.add(t);
        bodies();
        SpellKit.sound(
                level,
                t.foot,
                kind.shape == SiegeTower.Shape.WALL || kind.present()
                        ? SoundEvents.WOOD_PLACE
                        : SoundEvents.ANVIL_PLACE,
                .7f,
                1.3f);
        level.sendParticles(ParticleTypes.POOF, t.foot.x, t.foot.y + .4, t.foot.z, 16, .7, .3, .7, .03);
        return t;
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
            boolean low = t.kind.shape == SiegeTower.Shape.STRIP || t.kind.shape == SiegeTower.Shape.TRAP;
            var line = SiegeTower.line(t.kind, t.at, t.way, t.end);
            Vec3 c = t.foot;
            double d = Double.MAX_VALUE;
            // A wide thing: any part of it will do.
            for (int i = 0; i <= 4; i++) {
                Vec3 q = line[0].lerp(line[1], i / 4.0).add(0, low ? .2 : 1.1, 0);
                double off = SpellKit.distToSegment(q, eye, end);
                if (off >= d) continue;
                d = off;
                c = q;
            }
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
        // What wears out by itself is cheap to renew.
        float dear = t.kind.solid() ? .4f : .25f;
        return whole <= 0 || t.health >= whole
                ? 0
                : Math.max(1, Math.round(t.kind.worth(t.rank) * dear * (1 - t.health / whole)));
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
                if (t.kind.present()) return refuse(p, "It opens by itself when the wave starts");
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
        String act = mend > 0
                ? "mend for " + mend
                : cost > 0
                        ? "level " + (t.rank + 1) + " for " + cost
                        : t.kind.present() ? "opens by itself" : "top level";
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
        ghosts.values().forEach(g -> g.first = null);
        phase = Phase.FIGHT;
        clock = straggle = 0;
        crystal = CRYSTAL;
        queue.addAll(SiegeWaves.queue(map, wave, round));
        horn(SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(2).value());
        level.playSound(
                null, BlockPos.containing(Castle.crystal()), SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 60, 1);
        title(
                "Wave " + wave,
                SiegeWaves.summary(map, wave, round),
                wave == WAVES ? ChatFormatting.RED : ChatFormatting.GOLD);
        for (var t : List.copyOf(towers))
            if (t.kind.present()) {
                t.remove();
                towers.remove(t);
                SiegeArms.unwrap(t);
            }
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
            loot.reward(foe);
            learn(foe.kind.light * (foe.raised ? 0 : 1));
            if (!foe.flies()) graves.add(new Grave(foe.mob.position(), age));
            var by = foe.slayer();
            Vec3 c = SpellKit.chest(foe.mob);
            level.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 5, .2, .3, .2, .05);
            // Every fall gives a little mana back, so the staff never stands idle long.
            for (var p : players()) if (p.isAlive()) Progression.setMana(p, Progression.mana(p) + (p == by ? 4 : 1.5f));
        }
        for (var foe : List.copyOf(foes)) foe.tick();
        graves.removeIf(g -> age - g.since > 300);
        twist();
        // The last few, if they hide: they glow until found.
        if (queue.isEmpty() && foes.size() <= 4 && ++straggle == 400) foes.forEach(f -> f.mob.setGlowingTag(true));
        if (crystal <= 0) fall();
        else if (queue.isEmpty() && foes.isEmpty()) held();
    }

    /** Experience for everyone here: more in a harder game and in later rounds. */
    private void learn(double amount) {
        for (var p : level.getServer().getPlayerList().getPlayers())
            CastleLevels.gain(p, amount * challenge.learning * (1 + .25 * (round - 1)));
    }

    /** Where a monster fell a moment ago: a Dark Mage can raise it there. */
    record Grave(Vec3 at, int since) {}

    final List<Grave> graves = new ArrayList<>();

    /** Up to so many of the fallen near a place, taken out of their graves. */
    List<Vec3> unearth(Vec3 near, double range, int most) {
        var out = new ArrayList<Vec3>();
        for (var g : List.copyOf(graves))
            if (out.size() < most && g.at.distanceTo(near) < range) {
                graves.remove(g);
                out.add(g.at);
            }
        return out;
    }

    /** What only this map does while a wave is fought. */
    private void twist() {
        if (clock % 40 != 0 || clock < 200) return;
        if (map == CastleMap.CAVE && clock % 280 == 0) {
            // Over the thickest crowd, and never over the crystal.
            SiegeFoe under = null;
            int most = 0;
            for (var f : foes) {
                if (f.flies() || flat(f.mob.position(), Castle.crystal()) < 7 || !f.target()) continue;
                int n = near(f.mob.position(), 3.5).size();
                if (n <= most) continue;
                most = n;
                under = f;
            }
            if (under != null) stalactite(under.mob.position().multiply(1, 0, 1));
        }
        if (map == CastleMap.SEA && clock % 440 == 0 && !foes.isEmpty()) {
            for (var f : foes) {
                f.mob.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100, 2, false, false, false));
                Vec3 c = SpellKit.chest(f.mob);
                level.sendParticles(ParticleTypes.BUBBLE_POP, c.x, c.y, c.z, 14, .5, .8, .5, .05);
                level.sendParticles(ParticleTypes.SPLASH, c.x, c.y, c.z, 10, .5, .6, .5, .1);
            }
            for (var p : players())
                level.playSound(
                        null, p.blockPosition(), SoundEvents.ELDER_GUARDIAN_CURSE, SoundSource.AMBIENT, .25f, 1.6f);
            tell("A wave rolls over them: they are slow now", ChatFormatting.AQUA);
        }
    }

    /** A stalactite breaks loose: dust first, then the fall. */
    private void stalactite(Vec3 at) {
        double top = CastleThemes.ceiling((int) Math.floor(at.x), (int) Math.floor(at.z)) - 3;
        var stone = new net.minecraft.core.particles.BlockParticleOption(
                ParticleTypes.BLOCK, Blocks.DRIPSTONE_BLOCK.defaultBlockState());
        var d = SpellKit.effectItem(level, new Vec3(at.x, top, at.z), Items.STICK, "castle_stalactite");
        SpellKit.sound(level, at.add(0, top * .5, 0), SoundEvents.DRIPSTONE_BLOCK_BREAK, 3, .5f);
        during(46, k -> {
            double y = k < 30 ? top : top - (k - 30) * (k - 30) * top / 225.0;
            if (k < 30 && k % 3 == 0) level.sendParticles(stone, at.x, top, at.z, 8, .6, .2, .6, 0);
            if (k < 30 && k % 3 == 0) level.sendParticles(stone, at.x, .3, at.z, 5, 1.6, .1, 1.6, 0);
            if (d != null) {
                d.setPos(at.x, y + 2, at.z);
                SpellKit.poseItem(d, new Quaternionf(), 3, 3, 3);
            }
            if (k != 45) return;
            SpellKit.drop(d);
            level.sendParticles(stone, at.x, .8, at.z, 90, 1.4, .8, 1.4, .15);
            level.sendParticles(ParticleTypes.EXPLOSION, at.x, .8, at.z, 3, .8, .3, .8, 0);
            SpellKit.sound(level, at, SoundEvents.GENERIC_EXPLODE.value(), 1, .7f);
            for (var f : near(at, 3.5)) {
                f.take(24 * toughness(), SiegeFoe.Harm.PLAIN);
                f.afflict(SiegeFoe.Ill.STUN, 30);
            }
        });
    }

    /** The wave is beaten. */
    private void held() {
        int bonus = 60 + 25 * wave;
        learn(40 * wave + (wave >= WAVES ? 150 : 0));
        loot.call();
        crystal = CRYSTAL;
        towers.forEach(SiegeTower::mend);
        refresh();
        horn(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE);
        if (wave >= WAVES) {
            victory();
            return;
        }
        loot.fill(bonus);
        title("Wave " + wave + " held", "Open the chests of Light, then choose a spell", ChatFormatting.AQUA);
        arm(wave);
        wave++;
        tries = 0;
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
            Vec3 at = Castle.crystal().add(Math.cos(a) * r, 14 + i % 5 * 2, Math.sin(a) * r);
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
        level.setAttached(SAVE, fresh(round + 1));
    }

    /** The crystal breaks: a moment to see it, then the same wave again. */
    private void fall() {
        phase = Phase.FALLEN;
        clock = 0;
        queue.clear();
        dropCrystal();
        Vec3 c = Castle.crystal().add(0, 4, 0);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, true, true, c.x, c.y, c.z, 3, 1, 1, 1, 0);
        level.sendParticles(new DustParticleOptions(0xE58AFF, 3), true, true, c.x, c.y, c.z, 200, 3, 3, 3, 0);
        level.sendParticles(ParticleTypes.END_ROD, true, true, c.x, c.y, c.z, 120, .5, 1.5, .5, .5);
        for (var p : players()) {
            level.playSound(null, p.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 2, .5f);
            level.playSound(null, p.blockPosition(), SoundEvents.WITHER_BREAK_BLOCK, SoundSource.PLAYERS, .8f, .6f);
        }
        // Whoever is stuck gets a little more to build with each time, so no wave holds anybody up for good.
        int gift = tries++ < 5 ? RETRY : 0;
        if (gift > 0) save = save.richer(gift);
        title(
                "The crystal broke",
                "Wave " + wave + " again, all as it was" + (gift > 0 ? ", and " + gift + " more Light" : ""),
                ChatFormatting.RED);
    }

    void hurtCrystal(float amount, Entity by) {
        if (!fighting()) return;
        crystal = Math.max(0, crystal - amount);
        Vec3 c = Castle.crystal().add(0, 3, 0);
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

    static double flat(Vec3 a, Vec3 b) {
        return Math.hypot(a.x - b.x, a.z - b.z);
    }

    List<SiegeFoe> near(Vec3 at, double range) {
        return foes.stream()
                .filter(f -> f.mob.isAlive()
                        && flat(f.mob.position(), at) <= range + f.mob.getBbWidth() * .5
                        && f.low(at.y, range))
                .toList();
    }

    SiegeFoe of(Mob mob) {
        for (var f : foes) if (f.mob == mob) return f;
        return null;
    }

    /** Whether something solid of the castle's is at a point. The towers' own unseen bodies never count. */
    boolean wall(Vec3 p) {
        var at = BlockPos.containing(p);
        var state = level.getBlockState(at);
        if (state.isAir() || state.is(Blocks.BARRIER) || state.is(SiegeBody.BLOCK)) return false;
        double x = p.x - at.getX(), y = p.y - at.getY(), z = p.z - at.getZ();
        for (var box : state.getCollisionShape(level, at).toAabbs()) if (box.contains(x, y, z)) return true;
        return false;
    }

    /** Whether a tower sees from one point to another. */
    boolean clear(Vec3 a, Vec3 b) {
        int n = Math.max(1, (int) Math.ceil(a.distanceTo(b) / .4));
        for (int i = 1; i < n; i++) if (wall(a.lerp(b, i / (double) n))) return false;
        return true;
    }

    /** The point of a tower's foot nearest to somewhere. */
    Vec3 closest(SiegeTower t, Vec3 to) {
        var line = SiegeTower.line(t.kind, t.at, t.way, t.end);
        Vec3 d = line[1].subtract(line[0]);
        double k = d.lengthSqr() < 1e-6 ? 0 : Math.clamp(to.subtract(line[0]).dot(d) / d.lengthSqr(), 0, 1);
        return line[0].add(d.scale(k));
    }

    /** What a monster can strike from where it stands. */
    SiegeTower blocker(Mob mob, double reach) {
        SiegeTower best = null;
        double least = reach + .75;
        for (var t : towers) {
            if (!t.kind.solid() || t.kind == SiegeTower.Kind.WARRIOR || Math.abs(t.foot.y - mob.getY()) > 2.2) continue;
            double d = flat(closest(t, mob.position()), mob.position());
            if (d >= least) continue;
            least = d;
            best = t;
        }
        return best;
    }

    /** A tower beside its way that it turns aside for: walls from further off. Never one it has already passed. */
    SiegeTower lure(Mob mob, Vec3 goal) {
        SiegeTower best = null;
        double least = Double.MAX_VALUE;
        Vec3 on = SpellKit.flat(goal.subtract(mob.position()));
        for (var t : towers) {
            if (!t.kind.solid() || t.kind == SiegeTower.Kind.WARRIOR || Math.abs(t.foot.y - mob.getY()) > 2.2) continue;
            boolean wall = t.kind.shape != SiegeTower.Shape.BODY
                    || t.kind == SiegeTower.Kind.BOUNCER
                    || t.kind == SiegeTower.Kind.SLICE;
            Vec3 to = closest(t, mob.position()).subtract(mob.position()).multiply(1, 0, 1);
            double d = to.length();
            if (d > (wall ? 5 : 3.4) || d >= least || to.dot(on) < -.5) continue;
            least = d;
            best = t;
        }
        return best;
    }

    /** Something that goes on for a while, tick by tick, and stops when the wave does. */
    void during(int ticks, java.util.function.IntConsumer each) {
        going.add(new During(ticks, each));
    }

    private static final class During {
        final int ticks;
        final java.util.function.IntConsumer each;
        int gone;

        During(int ticks, java.util.function.IntConsumer each) {
            this.ticks = ticks;
            this.each = each;
        }
    }

    /** What Tower Buff Beams, Nature Pylons and Empowering Shrines give the towers and players near them. */
    private void help() {
        for (var t : towers) {
            double might = 1 + .04 * skill(CastleLevels.Skill.POWER),
                    haste = 1 + .03 * skill(CastleLevels.Skill.HASTE),
                    sight = 1 + .02 * skill(CastleLevels.Skill.SIGHT),
                    guard = 1 - .04 * skill(CastleLevels.Skill.STURDY);
            t.might = t.haste = t.sight = t.guard = 1;
            for (var o : towers) {
                if (o == t) continue;
                if (o.kind == SiegeTower.Kind.BUFF
                        && Math.abs(o.foot.y - t.foot.y) < 2
                        && flat(closest(o, t.foot), t.foot) < 1.8) {
                    t.might = Math.max(t.might, 1.2 + .1 * o.rank);
                    t.haste = Math.max(t.haste, 1.1 + .1 * o.rank);
                }
                if (o.kind == SiegeTower.Kind.PYLON && flat(o.foot, t.foot) < o.range()) {
                    t.sight = Math.max(t.sight, 1.15 + .05 * o.rank);
                    t.guard = Math.min(t.guard, .75 - .1 * o.rank);
                }
            }
            t.might *= might;
            t.haste *= haste;
            t.sight *= sight;
            t.guard *= guard;
        }
        for (var p : players()) {
            double most = 0;
            for (var o : towers)
                if (o.kind == SiegeTower.Kind.SHRINE && p.position().distanceTo(o.foot) < o.range())
                    most = Math.max(most, .25 + .15 * o.rank);
            var power = p.getAttribute(ModAttributes.SPELL_POWER);
            if (power == null) continue;
            power.removeModifier(BLESSED);
            if (most == 0) continue;
            power.addTransientModifier(
                    new AttributeModifier(BLESSED, most, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 40, 0, true, false, true));
        }
    }

    private static final net.minecraft.resources.Identifier BLESSED = ModItems.id("castle_shrine");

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
            // A first visit begins with the choice of a map and how hard it is.
            if (ServerPlayNetworking.canSend(p, CastlePackets.Choose.TYPE))
                Scheduler.later(30, () -> ServerPlayNetworking.send(p, new CastlePackets.Choose()));
            p.connection.send(new ClientboundSetTitlesAnimationPacket(20, 90, 30));
            p.connection.send(new ClientboundSetSubtitleTextPacket(
                    Component.literal("Build towers, then blow the War Horn").withStyle(ChatFormatting.WHITE)));
            p.connection.send(new ClientboundSetTitleTextPacket(
                    Component.literal("Crystal Castle").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD)));
        }
        if (p.getAttachedOrElse(TOLD, 0) < 2) {
            // Told once, and once more to whoever played before towers could stand on the floor.
            p.setAttached(TOLD, 2);
            for (var line : List.of(
                    "1. Pick a tower in your hotbar. Press B to see all of them.",
                    "2. Right-click the floor to put it there, then right-click where it should shoot.",
                    "3. Monsters attack towers in their way. Put walls in front.",
                    "4. Run through the gems they drop: that is your Light.",
                    "5. Blow the War Horn, your last slot, to start a wave."))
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
        var plans = plans(p);
        for (int i = 1; i <= 8; i++) inv.setItem(i, new ItemStack(SiegeItem.at(plans, i)));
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

    /** The six towers a new player starts with: one of each sort. Any other is a key away in the build menu. */
    static final List<SiegeTower.Kind> FIRST_PLANS = List.of(
            SiegeTower.Kind.SPIKES,
            SiegeTower.Kind.MISSILE,
            SiegeTower.Kind.HARPOON,
            SiegeTower.Kind.FIREBALL,
            SiegeTower.Kind.MINE,
            SiegeTower.Kind.ENSNARE);

    static List<SiegeTower.Kind> plans(Player p) {
        var out = new ArrayList<>(FIRST_PLANS);
        var kept = p.getAttached(PLANS);
        if (kept != null)
            for (int i = 0; i < Math.min(out.size(), kept.size()); i++)
                for (var k : SiegeTower.Kind.values()) if (k.name().equals(kept.get(i))) out.set(i, k);
        return out;
    }

    /** Puts a tower from the build menu into a hotbar slot, 1 to 6; one already there changes places. */
    void plan(ServerPlayer p, int slot, SiegeTower.Kind kind) {
        if (slot < 1 || slot > 6) return;
        var plans = plans(p);
        int had = plans.indexOf(kind);
        if (had >= 0) plans.set(had, plans.get(slot - 1));
        plans.set(slot - 1, kind);
        p.setAttached(PLANS, plans.stream().map(Enum::name).toList());
        keepKit(p);
        p.level().playSound(null, p.blockPosition(), SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.PLAYERS, .7f, 1.2f);
    }

    /** The castle's own tools never leave the player: dropped or misplaced ones come back. */
    private void keepKit(ServerPlayer p) {
        for (var e : level.getEntitiesOfClass(
                ItemEntity.class,
                p.getBoundingBox().inflate(12),
                e -> e.getItem().getItem() instanceof SiegeItem)) e.discard();
        if (!p.isAlive() || p.containerMenu.getCarried().getItem() instanceof SiegeItem) return;
        var inv = p.getInventory();
        var plans = plans(p);
        for (int i = 0; i < inv.getContainerSize(); i++)
            if (inv.getItem(i).getItem() instanceof SiegeItem item
                    && (i < 1 || i > 8 || SiegeItem.at(plans, i) != item)) inv.setItem(i, ItemStack.EMPTY);
        for (int i = 1; i <= 8; i++) {
            var want = SiegeItem.at(plans, i);
            var had = inv.getItem(i);
            if (had.is(want)) continue;
            inv.setItem(i, new ItemStack(want));
            if (had.isEmpty()) continue;
            // The spells go back into the other hand if that is where they came from.
            if (Spellstone.is(had) && p.getOffhandItem().isEmpty()) p.setItemInHand(InteractionHand.OFF_HAND, had);
            else if (!inv.add(had)) level.addFreshEntity(new ItemEntity(level, p.getX(), p.getY(), p.getZ(), had));
        }
        if (p.isCreative()) return;
        for (var slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET))
            if (p.getItemBySlot(slot).isDamaged()) p.getItemBySlot(slot).setDamageValue(0);
        p.getFoodData().setFoodLevel(20);
        p.getFoodData().setSaturation(5);
    }

    // ---------------------------------------------------------------- what is shown

    /** A see-through tower where the next one would stand, and the ground it covers. */
    private final class Ghost {
        SiegeTower.Kind kind;
        /** Where it will stand, once the first click has said so. */
        BlockPos first;

        int since;
        final List<Display.ItemDisplay> shape = new ArrayList<>();

        void drop() {
            shape.forEach(SpellKit::drop);
            shape.clear();
            kind = null;
            first = null;
        }

        /** Where the next click would put it. */
        Spot plan(ServerPlayer p, SiegeTower.Kind want) {
            if (kind != want) first = null;
            var look = ground(p);
            float yaw = p.getYRot();
            if (first == null) return look == null ? null : spot(want, look, yaw, null);
            if (want.shape == SiegeTower.Shape.BEAM)
                return spot(want, first, yaw, look == null ? first : look.atY(first.getY()));
            if (look != null) {
                Vec3 to = Vec3.atBottomCenterOf(look).subtract(Vec3.atBottomCenterOf(first));
                if (to.horizontalDistance() > 1.2) yaw = SiegeTower.yaw(to);
            }
            return spot(want, first, yaw, null);
        }

        private void add(String model, Vec3 at) {
            var d = SpellKit.effectItem(level, at, Items.STICK, model);
            if (d == null) return;
            d.setGlowingTag(true);
            d.setViewRange(2);
            shape.add(d);
        }

        void show(ServerPlayer p, SiegeTower.Kind want) {
            if (first != null && Vec3.atBottomCenterOf(first).distanceTo(p.position()) > 30) first = null;
            var spot = plan(p, want);
            if (spot == null) {
                shape.forEach(SpellKit::drop);
                shape.clear();
                kind = null;
                if (age % 5 == 0)
                    p.sendSystemMessage(
                            Component.literal(want.label + "  ")
                                    .withStyle(ChatFormatting.GREEN)
                                    .append(Component.literal("Look at free ground to build")
                                            .withStyle(ChatFormatting.WHITE)),
                            true);
                return;
            }
            boolean beam = want.shape == SiegeTower.Shape.BEAM;
            Vec3 at = Vec3.atBottomCenterOf(spot.at);
            int parts = beam
                    ? (first == null ? 1 : 3)
                    : want == SiegeTower.Kind.FIRE && SiegeTower.strip(spot.at) == 4 ? 3 : 1;
            if (kind != want || shape.size() != parts) {
                shape.forEach(SpellKit::drop);
                shape.clear();
                kind = want;
                String post = want == SiegeTower.Kind.WEB_WALL ? "castle_web_post" : "castle_beam_post";
                for (int i = 0; i < parts; i++) add(beam ? i < 2 ? post : SiegeTower.glow(want) : want.id(), at);
            }
            int units = want.units(spot.end == null ? 0 : (int) Math.round(Math.sqrt(spot.at.distSqr(spot.end))));
            String poor = poor(want, units);
            boolean good = spot.problem == null && poor == null;
            boolean square = want.shape == SiegeTower.Shape.WALL || want.shape == SiegeTower.Shape.STRIP;
            Vec3 front = square ? Direction.fromYRot(spot.yaw).getUnitVec3() : SiegeTower.toward(spot.yaw);
            for (int i = 0; i < shape.size(); i++) {
                var d = shape.get(i);
                d.setGlowColorOverride(good ? 0x5CFF8A : 0xFF4A4A);
                if (beam) {
                    Vec3 b = spot.end == null ? at : Vec3.atBottomCenterOf(spot.end);
                    if (i < 2) {
                        d.setPos(i == 0 ? at : b);
                        SpellKit.poseFromBase(d, new Quaternionf(), 1.25f, 1.25f, 1);
                    } else if (at.distanceTo(b) > .5) SpellKit.span(d, at.add(0, .9, 0), b.add(0, .9, 0), 1, 0);
                    continue;
                }
                float s = (float) want.size;
                Vec3 side = Direction.fromYRot(spot.yaw).getClockWise().getUnitVec3();
                d.setPos(shape.size() == 3 ? at.add(side.scale((i - 1) * 3)) : at);
                SpellKit.poseFromBase(d, SiegeTower.along(front), s, s, 1);
            }
            if (age % 5 == 0) cover(p, want, at, front, good);
            if (age % 5 != 0) return;
            var line = Component.literal(want.label + " · " + want.cost + " Light · " + units + " space  ")
                    .withStyle(poor == null ? ChatFormatting.GREEN : ChatFormatting.RED);
            String more = spot.problem != null
                    ? spot.problem
                    : poor != null
                            ? poor
                            : !want.aimed()
                                    ? "Right-click to build"
                                    : first == null
                                            ? "Right-click: put it here"
                                            : (beam
                                                            ? "Look where the beam ends"
                                                            : square
                                                                    ? "Look which way it faces"
                                                                    : "Look where it should shoot")
                                                    + ", then right-click";
            p.sendSystemMessage(
                    line.append(Component.literal(more).withStyle(good ? ChatFormatting.WHITE : ChatFormatting.RED)),
                    true);
        }

        /** Beads of light round the ground it would cover: the whole round, or its slice once it has a front. */
        private void cover(ServerPlayer p, SiegeTower.Kind want, Vec3 at, Vec3 front, boolean good) {
            if (want.range <= 0 || want.shape == SiegeTower.Shape.BEAM) return;
            var dust = new DustParticleOptions(good ? 0x8AF0FF : 0xFF6A5A, 1.1f);
            double half = want.arc >= 360 ? Math.PI : Math.toRadians(want.arc / 2.0),
                    mid = Math.atan2(front.z, front.x);
            int n = Math.max(8, (int) (want.range * half * 1.7));
            for (int i = 0; i <= n; i++) {
                double a = mid - half + 2 * half * i / n;
                bead(p, dust, at.x + Math.cos(a) * want.range, at.z + Math.sin(a) * want.range);
            }
            if (want.arc >= 360) return;
            for (double k = 1; k < want.range; k += .8)
                for (int side = -1; side <= 1; side += 2)
                    bead(p, dust, at.x + Math.cos(mid + half * side) * k, at.z + Math.sin(mid + half * side) * k);
        }

        private void bead(ServerPlayer p, DustParticleOptions dust, double x, double z) {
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
        for (var lane : Castle.lanes()) {
            String who = SiegeWaves.sign(map, wave, round, lane);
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
        heart = SpellKit.effectItem(level, Castle.crystal().add(0, 4.4, 0), Items.STICK, "castle_crystal");
        halo = SpellKit.effectItem(level, Castle.crystal().add(0, 4.4, 0), Items.STICK, "castle_crystal_shards");
        shine = SpellKit.effectItem(level, Castle.crystal().add(0, 4.6, 0), Items.STICK, "castle_glow");
        for (var d : new Display.ItemDisplay[] {heart, halo, shine}) if (d != null) d.setViewRange(4);
        for (int x = -1; x <= 1; x++)
            for (int z = -1; z <= 1; z++)
                for (int y = 1; y < 8; y++) {
                    var b = BlockPos.containing(Castle.crystal()).offset(x, y, z);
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
        heart.setPos(Castle.crystal().add((r.nextFloat() - .5) * shake, 4.4 + bob, (r.nextFloat() - .5) * shake));
        SpellKit.poseItem(heart, new Quaternionf().rotationY(turn), 5, 5, 5);
        halo.setPos(Castle.crystal().add(0, 4.4 - bob, 0));
        SpellKit.poseItem(halo, new Quaternionf().rotationY(-turn * 1.6f).rotateX(.16f), 5, 5, 5);
        // Its light breathes, flares at every blow and shrinks as it fails.
        float wide = (sinceHurt < 8 ? 18 : 15) * (.55f + .45f * left) * (1 + .04f * (float) Math.sin(age * .06));
        SpellKit.poseItem(shine, new Quaternionf(), wide, wide, wide);
        if (age % 4 == 0) {
            double a = r.nextDouble() * Math.PI * 2;
            level.sendParticles(
                    ParticleTypes.END_ROD,
                    Castle.crystal().x + Math.cos(a) * 2.2,
                    1.2,
                    Castle.crystal().z + Math.sin(a) * 2.2,
                    0,
                    0,
                    1,
                    0,
                    .09);
        }
        if (left < .5f && age % 6 == 0)
            level.sendParticles(ParticleTypes.CRIT, Castle.crystal().x, 4, Castle.crystal().z, 5, .9, 1.6, .9, .1);
    }

    private static final DustParticleOptions WARNING = new DustParticleOptions(0xFF3B30, 1.6f);

    /** Beads of red light run down every lane the next wave will use. */
    private void showLanes() {
        if (age % 3 != 0) return;
        for (var lane : Castle.lanes()) {
            if (SiegeWaves.sign(map, wave, round, lane).isEmpty()) continue;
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
        String name = challenge.label + "  ·  " + (round > 1 ? "Round " + round + "  ·  " : "") + "Wave " + wave
                + " of " + WAVES + "  ·  ";
        int left = queue.size() + foes.size();
        name += switch (phase) {
            case BUILD ->
                loot.chests.isEmpty()
                        ? "build, then blow the War Horn"
                        : "open the chests of Light (" + loot.chests.size() + " left)";
            case PICK -> "choose a spell: the books by the keep";
            case FALLEN -> "the crystal broke";
            case WON -> "the crystal stands";
            case FIGHT -> left + (left == 1 ? " monster left" : " monsters left");
        };
        int all = SiegeWaves.queue(map, wave, round).size();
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
                if (++clock > 220) restore(fresh(round + 1));
            }
            case BUILD -> showLanes();
            case PICK -> showBooks();
        }
        if (age % 10 == 0) help();
        for (var t : List.copyOf(towers)) t.tick();
        shots.removeIf(q -> !q.tick());
        for (var d : List.copyOf(going)) {
            d.each.accept(d.gone);
            if (++d.gone >= d.ticks) going.remove(d);
        }
        loot.tick();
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
            int units = units() * 1000 + room();
            Integer told = p.getAttached(UNITS);
            if (told == null || told != units) p.setAttached(UNITS, units);
            int which = map.ordinal() * 10 + challenge.ordinal();
            Integer said = p.getAttached(GAME);
            if (said == null || said != which) p.setAttached(GAME, which);
            if (p.level() != level || !p.isAlive()) continue;
            // Nobody leaves the castle, whatever carried them.
            boolean free = p.isCreative() || p.isSpectator();
            int deep = map == CastleMap.SKY ? -14 : -2;
            if (!free && (!Castle.inside(p.getX(), p.getZ()) || p.getY() < deep || p.getY() > 44)) {
                p.stopRiding();
                p.setDeltaMovement(Vec3.ZERO);
                home(p);
                p.sendSystemMessage(
                        Component.literal(map == CastleMap.SKY ? "The clouds carry you back up" : "There is no way out")
                                .withStyle(ChatFormatting.GRAY),
                        true);
            }
            if (age % 20 == 0) {
                keepKit(p);
                CastleLevels.apply(p);
            }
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

    /** A chest has been emptied: the world remembers that, unless a wave is on. */
    void opened() {
        if (phase == Phase.BUILD || phase == Phase.PICK) keep();
    }

    /** An empty castle in the middle of a wave that never ends: the castle test's shooting range. */
    void drill() {
        sweep();
        crystalDisplay();
        phase = Phase.FIGHT;
        crystal = 1_000_000;
        light = 1_000_000;
        clock = 0;
        queue.add(new SiegeWaves.Coming(Integer.MAX_VALUE, Castle.lanes().getFirst(), SiegeFoe.Kind.ZOMBIE, null));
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

    void forget() {
        wins = 0;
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
