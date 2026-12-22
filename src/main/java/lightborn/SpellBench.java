package lightborn;

import com.mojang.authlib.GameProfile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The spell bench ({@code tools\build.ps1 -Bench}; README, Spell balance): a headless server that fights every
 * damaging spell for real and weighs it by {@link SpellBalance}. Each spell plays a chain of fights of
 * {@link SpellBalance#FIGHT_SECONDS} with rests of {@link SpellBalance#CHAIN_GAPS} between them, once against one dummy
 * and once against a pack of {@link SpellBalance#PACK}. A fake player starts with full mana and casts whenever the
 * tome's cooldown and its mana allow, regenerating mana as a player does; cooldowns, mana and lasting effects (forms,
 * Fire Infusion, placed spells) carry from fight to fight, and the dummies come for each fight and leave after it. The
 * chain is played {@link SpellBalance#CHAIN_PASSES} times and the first pass is not counted. The dummies are
 * vindicators (monsters, not undead) held by the bench, not their own minds (owner, 2026-12-10): they walk in from
 * {@link SpellBalance#START_DISTANCE}, the pack {@link SpellBalance#PACK_SPACING} apart with two archers that hold
 * back at {@link SpellBalance#ARCHER_RANGE}, strike the caster once a second when they reach him, and are knocked, flung and slowed as the spell does it. A caster with a spell to cast
 * steps back from them as a mage does, letting go of a held spell; a form or Fire Infusion stands and fights. A pack
 * monster has {@link SpellBalance#PACK_HEALTH} and dies, and another walks in; the single monster has a great deal
 * of health and stands for a boss. Spell crits are off, so a run gives the same numbers twice. Sixteen lanes, far
 * apart, fight at once, and the server sprints through the ticks.
 */
final class SpellBench {
    private SpellBench() {}

    private static final int LANES = 16, LANE_SPACING = 160, SETTLE_TICKS = 20;
    /** The floor's ends, east and west of the caster's mark: a melee chase drifts east, stepping back goes west. */
    private static final int FLOOR_WEST = 70, FLOOR_EAST = 85;
    /**
     * Between rounds: longer than any delayed blow cast late in a fight (Comet lands 3 s after its cast), which would
     * otherwise land on the next round's dummies in that lane. The lanes are cleared again after it.
     */
    private static final int BETWEEN_TICKS = 120;
    /**
     * A spell that lands at random ({@link #RANDOM}) plays this many chains, and its numbers are their average: 64
     * counted fights, as many as the 64 single fights it had before the chains (owner, 2026-12-10: at 8 fights
     * Starfall read 1.64 and 2.13 on the same numbers, wider than the 0.95 to 1.10 band). Every other spell plays one
     * chain, since it repeats exactly.
     */
    private static final int RANDOM_CHAINS = 8;

    private static final Set<Spell> RANDOM =
            EnumSet.of(Spell.STARFALL, Spell.COLOSSUS); // the golem picks its own targets

    private static int chains(Spell s) {
        return s != null && RANDOM.contains(s) ? RANDOM_CHAINS : 1;
    }

    /** One stretch of a chain: a fight (counted or the warm-up) or a rest, so many ticks long. */
    private record Segment(boolean fight, int ticks, boolean counted) {}

    /** The chain: fight, rest, fight, rest ... for every pass, without the last rest. */
    private static final List<Segment> CHAIN = new ArrayList<>();

    private static final int COUNTED_FIGHTS = (SpellBalance.CHAIN_PASSES - 1) * SpellBalance.CHAIN_GAPS.length;

    private static final int FIGHT_TICKS = (int) (SpellBalance.FIGHT_SECONDS * 20);
    /**
     * A sword blow every 13 ticks (about an iron sword's 1.6 a second), as hard as the caster's Attack Damage: 1 bare
     * plus {@link #SWORD} for the iron sword, raised by a form's strength. The same blows with no spell are subtracted.
     */
    private static final int SWING_TICKS = 13;
    /** A monster's walk, blocks a tick (2.4 a second, about a zombie's), slowed as its Movement Speed is. */
    private static final double WALK = .12;
    /** The caster's step back, blocks a tick: a player's walk, 4.3 a second. */
    private static final double STEP_BACK = .216;
    /**
     * A monster this close (blocks, flat) sets the caster stepping back (owner, 2026-12-10: "step back, costs time"); he stops
     * once the nearest is {@link #CLEAR} away, or far enough to finish a held spell's windup ({@link #clear}). A form
     * or Fire Infusion never steps back: it is made for melee, and walks after its target instead ({@link #CHASE}).
     */
    private static final double CLOSE = 2.5, CLEAR = 4.5;
    /** A melee caster walks after a monster farther than this, to {@link #STOP} plus a little, at a player's walk. */
    private static final double CHASE = 2.2;
    /** Monsters strike the caster within this reach, each once a second. */
    private static final double MONSTER_REACH = 2;
    /** Where monsters stop: this far from the caster, spread round the side they came from. */
    private static final double STOP = 1.6;
    /** How far back the floor lets the caster step, and how far east a chase may take him, in blocks. */
    private static final double BACK_ROOM = 64, CHASE_ROOM = 75;
    /**
     * Spells held down to cast: stepping back lets go of them, as a held use slows a player to a crawl (Guanyin also
     * roots him), so the charge or the windup starts over.
     */
    private static final Set<Spell> HELD = EnumSet.of(Spell.GUANYIN, Spell.SUNBEAM, Spell.BONESTORM);

    private static final double SWORD = 5;
    /** Under Minecraft's 1024 health cap: above it {@link Monsters#overflow} shrinks every hit to match. */
    private static final double DUMMY_HEALTH = 1000, Y = 250;

    private static ServerLevel level;
    private static MinecraftServer server;
    private static BlockPos origin;
    private static final List<Lane> LANE_LIST = new ArrayList<>();
    private static final Deque<Job> QUEUE = new ArrayDeque<>();
    /** Damage per fight, by spell; the melee baseline (sword blows alone) under null. */
    private static final Map<Spell, double[]> SPELL_RESULTS = new EnumMap<>(Spell.class);

    /** Casts a fight, alone then pack. */
    private static final Map<Spell, double[]> CASTS = new EnumMap<>(Spell.class);
    /** Mana spent a fight: alone, then pack. */
    private static final Map<Spell, double[]> SPENT = new EnumMap<>(Spell.class);
    /** The share of counted fights the spell was cast in at least once: alone, then pack. */
    private static final Map<Spell, double[]> CAST_IN = new EnumMap<>(Spell.class);

    private static final double[] BASELINE = new double[2];
    /**
     * Sword blows landed a fight: the baseline's (under null) and each melee spell's. A melee spell is worth its damage
     * less its own landed blows at the baseline's worth a blow (2026-12-10): once caster and monster both move, how
     * many blows land swings from fight to fight by as much as Fire Infusion adds, and subtracting the baseline's
     * whole damage read it and Warden Form at 0.
     */
    private static final double[] BASELINE_SWINGS = new double[2];

    private static final Map<Spell, double[]> SWINGS = new EnumMap<>(Spell.class);
    /**
     * For finding a fault, not for balance: a file {@code bench-only.txt} in the bench's run folder naming spells (enum
     * names, one a line) benches only those and the sword baseline, and logs a {@code LIGHTBORN BENCH TRACE} line for
     * every lane every half second of a counted fight. Delete the file for a real bench.
     */
    private static final Set<Spell> ONLY = readOnly();

    /**
     * Test switch: with {@code bench-noslow.txt} in the run folder, monsters walk at full pace whatever slows them, to
     * measure how much of a slow's worth the bench already counts (as damage from fewer steps back) against the side
     * value that also pays for it.
     */
    private static final boolean NO_SLOW = Files.exists(Path.of("bench-noslow.txt"));

    private static Set<Spell> readOnly() {
        Path f = Path.of("bench-only.txt");
        if (!Files.exists(f)) return Set.of();
        try {
            Set<Spell> only = EnumSet.noneOf(Spell.class);
            for (String line : Files.readAllLines(f, StandardCharsets.UTF_8))
                if (!line.isBlank()) only.add(Spell.valueOf(line.strip()));
            // Arcane Bolt is the yardstick every reading is measured against; without it a short run measured against
            // its own median, so two strong spells benched together both read as balanced (2026-12-11).
            if (!only.isEmpty()) only.add(SpellBalance.GOLDEN);
            return only;
        } catch (java.io.IOException | IllegalArgumentException e) {
            throw new IllegalStateException("bench-only.txt: " + e, e);
        }
    }

    private static final List<String> PROBLEMS = new ArrayList<>();

    /** One fight: a spell (null for the sword-only baseline), alone or against the pack. */
    record Job(Spell spell, boolean pack) {}

    private static final class Lane {
        final int index;
        final BlockPos at;
        final FakePlayer caster;
        Job job;
        SpellBalance.Profile profile;
        final List<Mob> dummies = new ArrayList<>();
        /** Where each monster comes in from, the angle round the caster it stops at, and how far off. */
        final List<Vec3> marks = new ArrayList<>();

        final List<Double> angles = new ArrayList<>();
        final List<Double> stops = new ArrayList<>();
        Vec3 stand;
        /** Health taken this fight from monsters that died (the living are added at its end). */
        double fightLost;
        /** Pack monsters spawned in this chain: each takes the next health in {@link SpellBalance#PACK_HEALTH}. */
        int spawned;
        /** Whether the caster is stepping back from a monster that came too close. */
        boolean backing;
        /** Whether a held spell is being poured (kept on a little past its reach). */
        boolean pouring;
        /** Ticks into this fight; ticks into the whole chain. */
        int tick, clock, heldTicks;
        /** Casts this fight. */
        int fightCasts;
        /** Whether this fight is counted (not the warm-up pass); a lane that crashed stops counting. */
        boolean counting, broken;
        /** Over the counted fights: casts, fights with a cast, fights, damage, and mana spent on casts. */
        int casts, castFights, fights;
        /** Sword blows landed: this fight, and over the counted fights. */
        int fightSwings, swings;

        double damage, spent;

        float previousMana;

        Lane(int index, BlockPos at, FakePlayer caster) {
            this.index = index;
            this.at = at;
            this.caster = caster;
        }
    }

    static void start(MinecraftServer started) {
        server = started;
        level = server.overworld();
        SelfTest.level = level; // SelfTestSpells.withTestArena loads chunks through it
        // Nothing but the bench's own monsters (2026-12-10): with lanes 160 apart the arena reached a village, and a
        // pillager raid there put the server 2,000 ticks behind.
        var rules = level.getGameRules();
        rules.set(GameRules.SPAWN_MOBS, false, server);
        rules.set(GameRules.RAIDS, false, server);
        rules.set(GameRules.SPAWN_PATROLS, false, server);
        rules.set(GameRules.SPAWN_PHANTOMS, false, server);
        rules.set(GameRules.SPAWN_WANDERING_TRADERS, false, server);
        try {
            BlockPos spawn = level.getRespawnData().pos();
            origin = new BlockPos(spawn.getX(), (int) Y, spawn.getZ() + 160);
            for (int i = 0; i < LANES; i++) {
                BlockPos at = origin.offset(i * LANE_SPACING, 0, 0);
                LANE_LIST.add(new Lane(i, at, casterFor(i)));
            }
            for (Spell s : Spell.values())
                if (s.kind == Spell.Kind.ATTACK && (ONLY.isEmpty() || ONLY.contains(s))) {
                    if (!SpellBalance.PROFILES.containsKey(s)) {
                        PROBLEMS.add(s.label + ": no profile in SpellBalance, not weighed");
                        continue;
                    }
                    for (int k = 0; k < chains(s); k++) {
                        QUEUE.add(new Job(s, false));
                        QUEUE.add(new Job(s, true));
                    }
                }
            QUEUE.addFirst(new Job(null, true));
            QUEUE.addFirst(new Job(null, false));
            for (int pass = 0; pass < SpellBalance.CHAIN_PASSES; pass++)
                for (int g = 0; g < SpellBalance.CHAIN_GAPS.length; g++) {
                    CHAIN.add(new Segment(true, FIGHT_TICKS, pass > 0));
                    boolean last = pass == SpellBalance.CHAIN_PASSES - 1 && g == SpellBalance.CHAIN_GAPS.length - 1;
                    if (!last) CHAIN.add(new Segment(false, SpellBalance.CHAIN_GAPS[g] * 20, false));
                }
            SelfTestSpells.withTestArena(
                    origin.offset(-FLOOR_WEST - 10, 0, -24),
                    origin.offset((LANES - 1) * LANE_SPACING + FLOOR_EAST + 10, 0, 24),
                    "bench_arena_ready",
                    release -> {
                        // Whatever the world had there (a village, its raiders) leaves, so it cannot tick or wander in.
                        var arena = new AABB(
                                origin.getX() - FLOOR_WEST - 10,
                                level.getMinY(),
                                origin.getZ() - 24,
                                origin.getX() + (LANES - 1) * LANE_SPACING + FLOOR_EAST + 10,
                                level.getMaxY(),
                                origin.getZ() + 24);
                        for (Entity e : level.getEntitiesOfClass(Entity.class, arena, e -> !(e instanceof Player)))
                            e.discard();
                        floors(0, () -> {
                            server.tickRateManager().requestGameToSprint(1_000_000);
                            later(SETTLE_TICKS, () -> round(release));
                        });
                    },
                    SpellBench::finish);
        } catch (RuntimeException e) {
            Lightborn.LOG.error("LIGHTBORN BENCH crashed", e);
            PROBLEMS.add("crash: " + e);
            finish();
        }
    }

    private static FakePlayer casterFor(int i) {
        FakePlayer p =
                FakePlayer.get(level, new GameProfile(UUID.nameUUIDFromBytes(("bench" + i).getBytes()), "Bench" + i));
        var noCrit = ModItems.id("bench_no_crit");
        p.getAttribute(ModAttributes.SPELL_CRIT)
                .addOrReplacePermanentModifier(
                        new AttributeModifier(noCrit, -1, AttributeModifier.Operation.ADD_VALUE));
        p.getAttribute(ModAttributes.WEAPON_CRIT)
                .addOrReplacePermanentModifier(
                        new AttributeModifier(noCrit, -1, AttributeModifier.Operation.ADD_VALUE));
        p.getAttribute(Attributes.ATTACK_DAMAGE)
                .addOrReplacePermanentModifier(new AttributeModifier(
                        ModItems.id("bench_sword"), SWORD, AttributeModifier.Operation.ADD_VALUE));
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.STARTER_STAFF));
        return p;
    }

    /** A stone floor with clear air over it: the monsters come from the east, the caster steps back west. */
    private static void floor(BlockPos at) {
        // Only blocks that change are set: every set wakes the mod's surface-light watch, and the 156-block floors set
        // whole kept one tick past the watchdog's five minutes (2026-12-10).
        for (int x = -FLOOR_WEST; x <= FLOOR_EAST; x++)
            for (int z = -14; z <= 14; z++) {
                BlockPos ground = at.offset(x, -1, z);
                if (!level.getBlockState(ground).is(Blocks.STONE))
                    level.setBlock(ground, Blocks.STONE.defaultBlockState(), 2);
                for (int y = 0; y < 8; y++) {
                    BlockPos air = at.offset(x, y, z);
                    if (!level.getBlockState(air).isAir()) level.setBlock(air, Blocks.AIR.defaultBlockState(), 2);
                }
            }
    }

    /** The lanes' floors, one lane a tick, then {@code then}. */
    private static void floors(int i, Runnable then) {
        if (i == LANE_LIST.size()) {
            then.run();
            return;
        }
        floor(LANE_LIST.get(i).at);
        later(1, () -> floors(i + 1, then));
    }

    private static void round(Runnable release) {
        if (QUEUE.isEmpty()) {
            server.tickRateManager().stopSprinting();
            release.run();
            return;
        }
        for (Lane lane : LANE_LIST) {
            lane.job = QUEUE.poll();
            if (lane.job != null) guarded(lane, () -> setUp(lane));
        }
        later(1, () -> segment(0, release));
    }

    /** The caster made fresh for a new chain: full health and mana, nothing on cooldown, the tome in its off hand. */
    private static void setUp(Lane lane) {
        Job job = lane.job;
        lane.profile = job.spell() == null
                ? new SpellBalance.Profile(SpellBalance.Aim.MELEE, 3, 0, "sword alone")
                : SpellBalance.PROFILES.get(job.spell());
        lane.tick = 0;
        lane.clock = 0;
        lane.heldTicks = 0;
        lane.fightCasts = 0;
        lane.casts = 0;
        lane.swings = 0;
        lane.castFights = 0;
        lane.fights = 0;
        lane.damage = 0;
        lane.spent = 0;
        lane.counting = false;
        lane.broken = false;
        lane.spawned = 0;
        lane.stand = Vec3.atBottomCenterOf(lane.at);
        FakePlayer c = lane.caster;
        c.setPos(lane.stand);
        c.setDeltaMovement(Vec3.ZERO);
        c.setHealth(c.getMaxHealth());
        Spells.forget(c);
        Progression.setMana(c, (float) Progression.maxMana(c));
        c.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.STARTER_STAFF));
        c.setItemInHand(
                InteractionHand.OFF_HAND,
                job.spell() == null ? ItemStack.EMPTY : new ItemStack(ModItems.TOMES.get(job.spell())));
        lane.previousMana = Progression.mana(c);
        double d = SpellBalance.START_DISTANCE, s = SpellBalance.PACK_SPACING;
        Vec3 centre = lane.stand.add(d, 0, 0);
        lane.marks.clear();
        lane.angles.clear();
        lane.stops.clear();
        lane.marks.add(centre);
        lane.angles.add(0.0);
        lane.stops.add(STOP);
        if (job.pack()) {
            // Melee in front and to one side; the two archers (the back and the other side) hold back and shoot.
            double archer = SpellBalance.ARCHER_RANGE;
            lane.marks.add(centre.add(-s, 0, 0));
            lane.angles.add(40.0);
            lane.stops.add(STOP);
            lane.marks.add(centre.add(s, 0, 0));
            lane.angles.add(-15.0);
            lane.stops.add(archer);
            lane.marks.add(centre.add(0, 0, s));
            lane.angles.add(80.0);
            lane.stops.add(STOP);
            lane.marks.add(centre.add(0, 0, -s));
            lane.angles.add(-40.0);
            lane.stops.add(archer);
        }
        lane.dummies.clear();
    }

    /** Starts segment i of the chain in every lane, or ends the round once the chain is over. */
    private static void segment(int i, Runnable release) {
        if (i == CHAIN.size()) {
            for (Lane lane : LANE_LIST) if (lane.job != null) record(lane);
            clean();
            later(BETWEEN_TICKS, () -> {
                clean();
                round(release);
            });
            return;
        }
        Segment s = CHAIN.get(i);
        if (s.fight())
            for (Lane lane : LANE_LIST)
                if (lane.job != null && !lane.broken) guarded(lane, () -> startFight(lane, s.counted()));
        tickSegment(i, 0, release);
    }

    private static void tickSegment(int i, int t, Runnable release) {
        Segment s = CHAIN.get(i);
        if (t < s.ticks()) {
            for (Lane lane : LANE_LIST)
                if (lane.job != null && !lane.broken) guarded(lane, () -> step(lane, s.fight()));
            later(1, () -> tickSegment(i, t + 1, release));
            return;
        }
        if (s.fight())
            for (Lane lane : LANE_LIST) if (lane.job != null && !lane.broken) guarded(lane, () -> endFight(lane));
        segment(i + 1, release);
    }

    /** The dummies come; a companion is sent off and made ready again, so it is recast and pays for every fight. */
    private static void startFight(Lane lane, boolean counted) {
        FakePlayer c = lane.caster;
        if (SpellBalance.COMPANIONS.contains(lane.job.spell())) {
            dismissAll(lane);
            Spells.forget(c);
        }
        lane.tick = 0;
        lane.fightCasts = 0;
        lane.heldTicks = 0;
        lane.counting = counted;
        lane.fightSwings = 0;
        lane.fightLost = 0;
        lane.backing = false;
        lane.pouring = false;
        c.setPos(lane.stand);
        c.setDeltaMovement(Vec3.ZERO);
        lane.dummies.clear();
        for (int i = 0; i < lane.marks.size(); i++) lane.dummies.add(spawn(lane, i));
    }

    /**
     * Monster i, at its start distance from where the caster now stands. A pack monster has real health; the single
     * one stands for a boss. It drops nothing and wakes no tome, like a spawner's monster.
     */
    private static Mob spawn(Lane lane, int i) {
        Vec3 m = lane.marks.get(i);
        double x = startX(lane, m);
        Mob v = EntityTypes.VINDICATOR.create(level, EntitySpawnReason.COMMAND);
        v.snapTo(x, m.y, m.z, 90f, 0f);
        v.setNoAi(true);
        v.setPersistenceRequired();
        v.setAttached(ModData.SPAWNER_MONSTER, true);
        double health = lane.job.pack()
                ? SpellBalance.PACK_HEALTH[lane.spawned++ % SpellBalance.PACK_HEALTH.length]
                : DUMMY_HEALTH;
        v.getAttribute(Attributes.MAX_HEALTH).setBaseValue(health);
        v.setHealth((float) health);
        level.addFreshEntity(v);
        return v;
    }

    /** Where a monster with this mark comes in: its start distance east of the caster, on the floor. */
    private static double startX(Lane lane, Vec3 mark) {
        return Math.min(lane.caster.getX() + (mark.x - lane.stand.x), lane.stand.x + FLOOR_EAST - 3);
    }

    private static boolean living(Mob m) {
        return m.isAlive() && !m.isDeadOrDying();
    }

    /** The fight is counted (unless it was the warm-up), the monsters leave, and a held spell is let go. */
    private static void endFight(Lane lane) {
        double lost = lane.fightLost;
        for (Mob m : lane.dummies) lost += living(m) ? m.getMaxHealth() - m.getHealth() : m.getMaxHealth();
        if (lane.counting) {
            lane.damage += lost;
            lane.casts += lane.fightCasts;
            lane.swings += lane.fightSwings;
            lane.fights++;
            if (lane.fightCasts > 0) lane.castFights++;
        }
        for (Mob m : lane.dummies) m.discard();
        lane.dummies.clear();
        for (Entity e : level.getEntitiesOfClass(
                Entity.class, box(lane), e -> e instanceof ItemEntity || e instanceof ExperienceOrb)) e.discard();
        lane.caster.stopUsingItem();
        lane.heldTicks = 0;
        lane.counting = false;
        lane.backing = false;
    }

    /** A lane's ground, and nothing of the next lane's. */
    private static AABB box(Lane lane) {
        BlockPos at = lane.at;
        return new AABB(
                at.getX() - FLOOR_WEST - 1,
                at.getY() - 40,
                at.getZ() - 48,
                at.getX() + FLOOR_EAST + .9,
                at.getY() + 40,
                at.getZ() + 48);
    }

    /** Runs one piece of a lane's work; a crash ends that lane's chain and is reported, the others go on. */
    private static void guarded(Lane lane, Runnable r) {
        try {
            r.run();
        } catch (RuntimeException e) {
            Lightborn.LOG.error("LIGHTBORN BENCH lane crashed on {}", lane.job, e);
            PROBLEMS.add(name(lane.job) + " crashed: " + e);
            lane.broken = true;
        }
    }

    /**
     * One tick of one lane. In a fight: the monsters walk in (or fly, knocked or flung), the caster steps back from
     * any that came too close, casts, uses or swings, the monsters within reach strike him, and the dead are counted
     * and replaced. In a rest there is nothing to fight, but mana, cooldowns and lasting effects run on.
     */
    private static void step(Lane lane, boolean fighting) {
        FakePlayer c = lane.caster;
        Spell spell = lane.job.spell();
        var aimKind = lane.profile.aim();
        boolean melee = aimKind == SpellBalance.Aim.FORM || aimKind == SpellBalance.Aim.MELEE;
        var shape = FormSpells.shape(c);
        if (TravelSpells.DASHES.containsKey(c)) c.move(MoverType.SELF, c.getDeltaMovement());
        else if (shape != null && shape.prey != null && shape.prey.isAlive())
            c.setPos(shape.prey.getX() - 1.2, shape.prey.getY(), shape.prey.getZ());
        else if (!fighting) {
            c.setPos(lane.stand);
            c.setDeltaMovement(Vec3.ZERO);
        } else {
            Mob near = nearest(lane);
            Vec3 to = near == null ? null : near.position();
            boolean stands = standsAndFights(lane);
            lane.backing = !stands && to != null && flat(c.position(), to) < (lane.backing ? clear(lane) : CLOSE);
            Vec3 at = casterStep(lane, c.position(), to, stands, lane.backing);
            // Pinned at the floor's end there is nowhere to step: he stands and casts.
            if (lane.backing && flat(at, c.position()) < 1e-3) lane.backing = false;
            c.setPos(at.x, lane.stand.y, at.z);
            c.setDeltaMovement(Vec3.ZERO);
        }
        c.resetFallDistance();
        for (int i = 0; i < lane.dummies.size(); i++) {
            Mob m = lane.dummies.get(i);
            if (living(m)) move(lane, m, i);
        }
        if ((spell == Spell.GUANYIN || spell == Spell.SUN_CHARIOT) && lane.counting)
            lane.spent += Math.max(0, lane.previousMana - Progression.mana(c));
        // Mana as Progression.tick gives it to a real player (a fake one is not in the player list).
        if (lane.clock % 5 == 0)
            Progression.setMana(c, (float) (Progression.mana(c) + Balance.manaRegenPerSecond(c) / 4.0));
        c.getCooldowns().tick();
        if (fighting) {
            aim(lane);
            // A form or Fire Infusion still running from an earlier fight is not cast over.
            boolean running = aimKind == SpellBalance.Aim.FORM
                    ? FormSpells.shape(c) != null
                    : spell == Spell.LIGHTBRAND && LightSpells.branded(c);
            // Stepping back lets go of a held spell; its charge or windup starts over.
            boolean letGo = lane.backing && HELD.contains(spell);
            if (letGo) {
                c.stopUsingItem();
                lane.heldTicks = 0;
            }
            // A spell is cast with a monster in its reach, as a player would; Fire Infusion goes on the blade at once.
            Mob near = nearest(lane);
            // A held stream, once poured, is kept pouring while the monster is a little past its reach: every pulse
            // throws it back, and a player holds on rather than let the power climb start over (2026-12-10: let go at
            // the edge, Incinerate stayed at 1% power and read 0.06).
            double reach = lane.profile.reach() + (HELD.contains(spell) && lane.pouring ? 4 : 0);
            boolean inReach =
                    aimKind == SpellBalance.Aim.MELEE || near != null && flat(c.position(), near.position()) <= reach;
            lane.pouring = inReach && !letGo && HELD.contains(spell);
            // Crystals are hurled by a second press, as soon as they have risen and there is something to hit.
            if (spell == Spell.RUNIC_ORBIT && inReach && CrystalOrbit.wheeling(c)) CrystalOrbit.press(c);
            if (spell != null && !running && !letGo && inReach) {
                ItemStack tome = c.getOffhandItem();
                if (!c.getCooldowns().isOnCooldown(tome) && Progression.mana(c) >= spell.mana) {
                    if (StaffItem.chargeTicks(spell) == 0 || ++lane.heldTicks >= StaffItem.chargeTicks(spell)) {
                        float before = Progression.mana(c), blood = c.getHealth();
                        if (Spells.cast(c, tome, lane.heldTicks)) {
                            lane.fightCasts++;
                            if (lane.counting) lane.spent += Math.max(0, before - Progression.mana(c));
                            // Blood Price's health, priced as mana and given back so the caster stays whole.
                            float paid = blood - c.getHealth();
                            if (paid > 0) {
                                if (lane.counting) lane.spent += paid * SpellBalance.MANA_PER_HEALTH;
                                c.setHealth(blood);
                            }
                            if (spell == Spell.GUANYIN) c.startUsingItem(InteractionHand.MAIN_HAND);
                        }
                        lane.heldTicks = 0;
                    }
                } else lane.heldTicks = 0;
            }
            if (aimKind == SpellBalance.Aim.FORM && FormSpells.shape(c) != null && lane.tick > 0 && worthPower(lane))
                FormSpells.power(c);
            if (melee && lane.tick % SWING_TICKS == SWING_TICKS - 1) swing(lane);
            // The monsters within reach strike, each once a second; the caster is made whole again, since what a hit
            // costs here is the time spent stepping back (owner, 2026-12-10).
            for (int i = 0; i < lane.dummies.size(); i++) {
                Mob m = lane.dummies.get(i);
                if (living(m)
                        && lane.stops.get(i) <= STOP
                        && (lane.tick + 4 * i) % 20 == 0
                        && flat(c.position(), m.position()) < MONSTER_REACH) m.doHurtTarget(level, c);
            }
            c.setHealth(c.getMaxHealth());
            if (!ONLY.isEmpty() && lane.counting && lane.tick % 10 == 0) trace(lane);
            for (int i = 0; i < lane.dummies.size(); i++) {
                Mob m = lane.dummies.get(i);
                if (living(m)) continue;
                lane.fightLost += m.getMaxHealth();
                m.discard();
                lane.dummies.set(i, spawn(lane, i));
            }
            lane.tick++;
        }
        lane.previousMana = Progression.mana(c);
        lane.clock++;
    }

    private static void trace(Lane lane) {
        FakePlayer c = lane.caster;
        var sb = new StringBuilder();
        for (Mob m : lane.dummies)
            sb.append(String.format(
                    Locale.ROOT,
                    " [d%.1f y%.1f g%s v%.2f,%.2f hp%.0f spd%.2f]",
                    flat(c.position(), m.position()),
                    m.getY() - lane.stand.y,
                    m.onGround() ? "1" : "0",
                    m.getDeltaMovement().horizontalDistance(),
                    m.getDeltaMovement().y,
                    m.getHealth(),
                    pace(m)));
        Lightborn.LOG.info(
                "LIGHTBORN BENCH TRACE {} t={} x={} back={} shape={} lost={}{}",
                name(lane.job),
                lane.tick,
                round1(c.getX() - lane.stand.x),
                lane.backing,
                FormSpells.shape(c) != null,
                round1(lane.fightLost),
                sb);
    }

    /**
     * Whether a player would use the form's power now. Bear's roar throws every monster round him away: on a lone
     * monster it only sends his own prey out of reach of his claws (the first real-fight bench lost a third of Bear
     * Form's blows to it), so he roars on a crowd of two or more ({D}). Every other power is used when it is ready.
     */
    private static boolean worthPower(Lane lane) {
        if (lane.job.spell() != Spell.BEAR_FORM) return true;
        int near = 0;
        for (Mob m : lane.dummies)
            if (living(m) && flat(lane.caster.position(), m.position()) <= FormSpells.ROAR_RADIUS) near++;
        return near >= 2;
    }

    /**
     * Whether the caster stands in melee and gives chase rather than stepping back: a form, Fire Infusion, the sword
     * alone, or a spell centred on him that reaches no farther than he would step back from (Blade Ring's 2.5 blocks:
     * stepping back at 2.5 kept every monster just out of its blades, 0.40; 2026-12-10).
     */
    private static boolean standsAndFights(Lane lane) {
        var aim = lane.profile.aim();
        return aim == SpellBalance.Aim.FORM
                || aim == SpellBalance.Aim.MELEE
                || aim == SpellBalance.Aim.AROUND && lane.profile.reach() <= CLEAR;
    }

    private static double flat(Vec3 a, Vec3 b) {
        return Math.hypot(a.x - b.x, a.z - b.z);
    }

    /** The living monster nearest the caster, or null. */
    private static Mob nearest(Lane lane) {
        Vec3 at = lane.caster.position();
        Mob best = null;
        for (Mob m : lane.dummies)
            if (living(m) && (best == null || flat(at, m.position()) < flat(at, best.position()))) best = m;
        return best;
    }

    /**
     * One tick of a monster (a no-AI mob never moves itself). Knocked or flung, it moves by its motion as a monster
     * would (gravity 0.08, air drag 0.91, ground friction 0.546); at rest on the ground it walks at {@link #WALK},
     * slowed as its Movement Speed is slowed, to its place beside the caster. One flung off the floor comes back in
     * from its start distance.
     */
    private static void move(Lane lane, Mob m, int i) {
        if (m.getY() < lane.stand.y - 1.5) {
            Vec3 mark = lane.marks.get(i);
            m.setPos(startX(lane, mark), mark.y, mark.z);
            m.setDeltaMovement(Vec3.ZERO);
            m.resetFallDistance();
            return;
        }
        Vec3 v = m.getDeltaMovement();
        if (m.onGround() && v.horizontalDistanceSqr() < .05 * .05) {
            Vec3 next = walk(m.position(), stopFor(lane, lane.caster.position(), i), pace(m));
            m.move(MoverType.SELF, new Vec3(next.x - m.getX(), 0, next.z - m.getZ()));
            v = new Vec3(0, v.y, 0);
        }
        // Gravity first, then the move, then the ground stops the fall: Minecraft's own order. Stopping the fall
        // without pulling first left a walker off the ground every other tick, walking at half pace (2026-12-10).
        v = new Vec3(v.x, (v.y - .08) * .98, v.z);
        m.move(MoverType.SELF, v);
        double drag = m.onGround() ? .546 : .91;
        m.setDeltaMovement(v.x * drag, m.onGround() ? 0 : v.y, v.z * drag);
    }

    /** Where monster i is walking to, the caster standing at c: its place round him. */
    private static Vec3 stopFor(Lane lane, Vec3 c, int i) {
        double a = Math.toRadians(lane.angles.get(i)), r = lane.stops.get(i);
        return new Vec3(c.x + r * Math.cos(a), c.y, c.z + r * Math.sin(a));
    }

    /** One tick's walk from a toward b at this pace, stopping on b. */
    private static Vec3 walk(Vec3 a, Vec3 b, double pace) {
        Vec3 to = new Vec3(b.x - a.x, 0, b.z - a.z);
        double d = to.length();
        return d < .05 || pace <= 0 ? a : a.add(to.scale(Math.min(pace, d) / d));
    }

    /**
     * Where the caster, at c, moves this tick: a melee caster walks after the monster at {@code to} once it is past
     * {@link #CHASE}; another steps straight back from it while {@code backing}, as far as the floor allows.
     */
    private static Vec3 casterStep(Lane lane, Vec3 c, Vec3 to, boolean melee, boolean backing) {
        if (to == null) return c;
        double gap = flat(c, to);
        if (melee) {
            if (gap <= CHASE) return c;
            Vec3 next = walk(c, to, Math.min(STEP_BACK, gap - STOP - .2));
            return new Vec3(
                    Math.clamp(next.x, lane.stand.x - BACK_ROOM, lane.stand.x + CHASE_ROOM),
                    c.y,
                    Math.clamp(next.z, lane.stand.z - 12, lane.stand.z + 12));
        }
        if (!backing) return c;
        Vec3 away = new Vec3(c.x - to.x, 0, c.z - to.z);
        away = away.lengthSqr() < 1e-6 ? new Vec3(-1, 0, 0) : away.normalize();
        return new Vec3(
                Math.clamp(c.x + away.x * STEP_BACK, lane.stand.x - BACK_ROOM, lane.stand.x + 22),
                c.y,
                Math.clamp(c.z + away.z * STEP_BACK, lane.stand.z - 12, lane.stand.z + 12));
    }

    /**
     * How far the caster steps back to: {@link #CLEAR}, or for a held spell far enough that the monster cannot reach
     * him before its windup or charge is done (Guanyin's first palm, Bonestorm's full charge), as a player would.
     */
    private static double clear(Lane lane) {
        Spell s = lane.job.spell();
        if (s == null || !HELD.contains(s)) return CLEAR;
        // Incinerate's power climbs from 1% to full over 30 unbroken pulses and starts over once let go: a player
        // backs off far enough to pour it whole (2026-12-10: letting go every two seconds held it near 15%, at 0.06).
        int ramp = s == Spell.SUNBEAM ? LightSpells.BEAM_FULL * LightSpells.BEAM_PULSE : 0;
        int hold = StaffItem.chargeTicks(s) + (s == Spell.GUANYIN ? Guanyin.WINDUP : 0) + ramp;
        return Math.max(CLEAR, CLOSE + WALK * (hold + 10));
    }

    /** A monster's walk this tick, slowed as its Movement Speed is slowed. */
    private static double pace(Mob m) {
        if (NO_SLOW) return WALK;
        var speed = m.getAttribute(Attributes.MOVEMENT_SPEED);
        return WALK * Math.max(0, speed.getValue() / speed.getBaseValue());
    }

    /**
     * Where a monster will stand in so many seconds: the bench's own rules run forward for the caster and every monster
     * (he steps back or gives chase, they walk to their places round him), as a practised player reads the fight. No
     * spell's knock or pull is foreseen.
     */
    private static Vec3 ahead(Lane lane, Mob target, double seconds) {
        int n = lane.dummies.size(), want = lane.dummies.indexOf(target);
        if (want < 0) return target.position();
        Vec3[] at = new Vec3[n];
        double[] pace = new double[n];
        boolean[] alive = new boolean[n];
        for (int i = 0; i < n; i++) {
            Mob m = lane.dummies.get(i);
            at[i] = m.position();
            pace[i] = pace(m);
            alive[i] = living(m);
        }
        boolean melee = standsAndFights(lane);
        Vec3 c = lane.caster.position();
        boolean backing = lane.backing;
        for (int t = 0; t < seconds * 20; t++) {
            Vec3 near = null;
            for (int i = 0; i < n; i++) if (alive[i] && (near == null || flat(c, at[i]) < flat(c, near))) near = at[i];
            backing = !melee && near != null && flat(c, near) < (backing ? clear(lane) : CLOSE);
            c = casterStep(lane, c, near, melee, backing);
            for (int i = 0; i < n; i++) if (alive[i]) at[i] = walk(at[i], stopFor(lane, c, i), pace[i]);
        }
        return new Vec3(at[want].x, target.getY(), at[want].z);
    }

    /**
     * Looks where the spell wants, at the nearest monster: its chest, the ground under it (ahead of it for a placed
     * spell that hurts late, {@link SpellBalance#LEAD_SECONDS}), or flat toward it.
     */
    private static void aim(Lane lane) {
        FakePlayer c = lane.caster;
        double lead = lane.job.spell() == null ? 0 : SpellBalance.LEAD_SECONDS.getOrDefault(lane.job.spell(), 0.0);
        Mob target = lead > 0 ? steadiest(lane, lead) : nearest(lane);
        if (target == null) return;
        Vec3 at = switch (lane.profile.aim()) {
            case GROUND -> ahead(lane, target, lead);
            case AROUND -> new Vec3(target.getX(), c.getEyeY(), target.getZ());
            default -> target.position().add(0, target.getBbHeight() * .5, 0);
        };
        Vec3 d = at.subtract(c.getEyePosition());
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
        c.setYRot(yaw);
        c.setYHeadRot(yaw);
        c.setXRot(pitch);
    }

    /**
     * For a placed spell that hurts late: the monster that will have moved least by then, the nearest among equals,
     * as a player drops a slow blow on what stands still (an archer) rather than on what chases him (owner, 2026-12-10).
     */
    private static Mob steadiest(Lane lane, double seconds) {
        Mob best = null;
        double bestMove = Double.MAX_VALUE, bestGap = Double.MAX_VALUE;
        for (Mob m : lane.dummies) {
            if (!living(m)) continue;
            double moved = flat(ahead(lane, m, seconds), m.position()),
                    gap = flat(lane.caster.position(), m.position());
            if (gap > lane.profile.reach()) continue;
            if (moved < bestMove - .5 || Math.abs(moved - bestMove) <= .5 && gap < bestGap) {
                best = m;
                bestMove = moved;
                bestGap = gap;
            }
        }
        return best != null ? best : nearest(lane);
    }

    /** A sword blow on the nearest monster when it is in reach: the same blow with or without the spell. */
    private static void swing(Lane lane) {
        FakePlayer c = lane.caster;
        Mob target = nearest(lane);
        if (target == null || c.distanceTo(target) > 3.5) return;
        target.damageCooldownTime = 0;
        boolean landed = target.hurtServer(
                level, level.damageSources().playerAttack(c), (float) c.getAttributeValue(Attributes.ATTACK_DAMAGE));
        if (landed && lane.counting) lane.fightSwings++;
    }

    /** A finished chain: its damage, casts and mana a counted fight, averaged into the spell's numbers. */
    private static void record(Lane lane) {
        Spell spell = lane.job.spell();
        if (lane.broken || lane.fights == 0) return;
        int slot = lane.job.pack() ? 1 : 0;
        double perFight = lane.damage / lane.fights;
        double swingsPerFight = (double) lane.swings / lane.fights;
        if (spell == null) {
            BASELINE[slot] += perFight;
            BASELINE_SWINGS[slot] += swingsPerFight;
        } else {
            double share = 1.0 / chains(spell);
            SWINGS.computeIfAbsent(spell, s -> new double[2])[slot] += swingsPerFight * share;
            SPELL_RESULTS.computeIfAbsent(spell, s -> new double[2])[slot] += perFight * share;
            CASTS.computeIfAbsent(spell, s -> new double[2])[slot] += (double) lane.casts / lane.fights * share;
            SPENT.computeIfAbsent(spell, s -> new double[2])[slot] += lane.spent / lane.fights * share;
            CAST_IN.computeIfAbsent(spell, s -> new double[2])[slot] += (double) lane.castFights / lane.fights * share;
            if (lane.casts == 0) PROBLEMS.add(name(lane.job) + ": never cast");
        }
        Lightborn.LOG.info(
                "LIGHTBORN BENCH CHAIN {} fights={} casts={} damage a fight={}",
                name(lane.job),
                lane.fights,
                lane.casts,
                round1(perFight));
    }

    /** A lane's summons and leftovers gone (its caster stays as it is). */
    private static void dismissAll(Lane lane) {
        FakePlayer c = lane.caster;
        c.removeAttached(ModData.BOUND_THRALLS);
        c.removeAttached(ModData.COMMAND_ROSTER);
        c.removeAttached(ModData.BOUND_WOLVES);
        c.removeAttached(ModData.BOUND_GOLEM);
        for (Entity e : level.getEntitiesOfClass(Entity.class, box(lane), e -> !(e instanceof Player))) {
            if (e instanceof Mob m) SummonSpells.THRALLS.remove(m);
            e.discard();
        }
    }

    /** Every dummy, summon and leftover gone, every spell effect ended, the casters plain. */
    private static void clean() {
        FormSpells.clearAll();
        SpellSchools.clear();
        SummonSpells.THRALLS.keySet().forEach(Mob::discard);
        SummonSpells.THRALLS.clear();
        for (Lane lane : LANE_LIST) {
            FakePlayer c = lane.caster;
            c.removeAttached(ModData.BOUND_THRALLS);
            c.removeAttached(ModData.COMMAND_ROSTER);
            c.removeAttached(ModData.BOUND_WOLVES);
            c.removeAttached(ModData.BOUND_GOLEM);
            c.removeAllEffects();
            c.clearFire();
            c.stopUsingItem();
            Spells.forget(c);
            for (Entity e : level.getEntitiesOfClass(Entity.class, box(lane), e -> !(e instanceof Player))) e.discard();
            lane.dummies.clear();
            lane.job = null;
        }
        Spells.PROJECTILES.clear();
    }

    // ---------------------------------------------------------------- report

    private record Row(
            Spell spell,
            double single,
            double pack,
            double casts,
            double mana,
            double castIn,
            double strength,
            double balance,
            String verdict) {}

    private static void finish() {
        try {
            report();
        } catch (RuntimeException e) {
            Lightborn.LOG.error("LIGHTBORN BENCH report crashed", e);
        }
        Lightborn.LOG.info("LIGHTBORN BENCH DONE");
        server.halt(false);
    }

    private static void report() {
        ServerPlayer c = LANE_LIST.getFirst().caster;
        var rows = new ArrayList<Row>();
        var strengths = new EnumMap<Spell, Double>(Spell.class);
        for (var en : SPELL_RESULTS.entrySet()) {
            Spell s = en.getKey();
            var p = SpellBalance.PROFILES.get(s);
            double[] d = en.getValue();
            boolean melee = p.aim() == SpellBalance.Aim.FORM || p.aim() == SpellBalance.Aim.MELEE;
            double[] spent = SPENT.getOrDefault(s, new double[2]);
            double[] castIn = CAST_IN.getOrDefault(s, new double[2]);
            // What a cast brings (its damage over the chain, spill into later fights included, per fight it was cast
            // in), times how often it is cast over a long session (owner, 2026-12-10; SpellBalance.castShare).
            int cd = Spells.cooldownTicks(c, s, new ItemStack(ModItems.TOMES.get(s)));
            double often = SpellBalance.castShare(s, cd);
            double[] blows = SWINGS.getOrDefault(s, new double[2]);
            double sword0 = melee ? blows[0] * BASELINE[0] / Math.max(1e-9, BASELINE_SWINGS[0]) : 0;
            double sword1 = melee ? blows[1] * BASELINE[1] / Math.max(1e-9, BASELINE_SWINGS[1]) : 0;
            double single = castIn[0] > 0 ? Math.max(0, d[0] - sword0) / castIn[0] * often : 0;
            double pack = castIn[1] > 0 ? Math.max(0, d[1] - sword1) / castIn[1] * often : 0;
            // Mana in a fight it is cast in (owner, 2026-12-10): its full price where it is paid, not spread over quiet
            // fights.
            double share = (castIn[0] + castIn[1]) / 2;
            double mana = share > 0 ? (spent[0] + spent[1]) / 2 / share : 0;
            strengths.put(s, SpellBalance.strength(single, pack, mana, p));
            rows.add(new Row(s, single, pack, CASTS.get(s)[0], mana, often, strengths.get(s), 0, ""));
        }
        // The golden yardstick: Arcane Bolt's own strength is the Basic target. Without it (not measured), the median.
        Double golden = strengths.get(SpellBalance.GOLDEN);
        boolean fitted = golden == null || golden <= 0;
        double basic;
        if (!fitted) basic = golden / Math.pow(SpellBalance.TIER_STEP, SpellBalance.GOLDEN.tier - 1);
        else {
            PROBLEMS.add(SpellBalance.GOLDEN.label + " (the golden yardstick) was not measured; the median stands in");
            var norm = strengths.entrySet().stream()
                    .filter(e -> e.getValue() > 0)
                    .mapToDouble(e -> e.getValue() / Math.pow(SpellBalance.TIER_STEP, e.getKey().tier - 1))
                    .sorted()
                    .toArray();
            basic = norm.length == 0 ? 1 : norm[norm.length / 2];
        }
        var done = new ArrayList<Row>();
        for (Row r : rows) {
            double b = r.strength() / SpellBalance.target(basic, r.spell().tier);
            done.add(new Row(
                    r.spell(),
                    r.single(),
                    r.pack(),
                    r.casts(),
                    r.mana(),
                    r.castIn(),
                    r.strength(),
                    b,
                    SpellBalance.verdict(b)));
        }
        done.sort(Comparator.comparingDouble(Row::balance).reversed());

        var md = new StringBuilder();
        md.append("# Spell bench\n\n");
        md.append(String.format(
                Locale.ROOT,
                "Fights of %.0f s in a chain with rests of %s s between them, played %d times (the first not counted):"
                        + " %d counted fights a spell, %d for one that lands at random. Pack of %d, tier step x%.2f,"
                        + " Basic target %.3f a second%s, Spell Power %.2f, crits off.%n%n",
                SpellBalance.FIGHT_SECONDS,
                java.util.Arrays.stream(SpellBalance.CHAIN_GAPS)
                        .mapToObj(String::valueOf)
                        .collect(java.util.stream.Collectors.joining(", ")),
                SpellBalance.CHAIN_PASSES,
                COUNTED_FIGHTS,
                COUNTED_FIGHTS * RANDOM_CHAINS,
                SpellBalance.PACK,
                SpellBalance.TIER_STEP,
                basic,
                fitted
                        ? " (median of this run: the golden yardstick was missing)"
                        : " (" + SpellBalance.GOLDEN.label + ", the golden yardstick)",
                c.getAttributeValue(ModAttributes.SPELL_POWER)));
        md.append(String.format(
                Locale.ROOT,
                "Sword-alone baseline subtracted from forms and Lightbrand: %.1f alone, %.1f pack.%n%n",
                BASELINE[0],
                BASELINE[1]));
        md.append(
                "| Spell | Rarity | Alone | Pack | Casts | Mana | Cast in | Strength | Target | Balance | Verdict | Why |\n");
        md.append("|---|---|---|---|---|---|---|---|---|---|---|---|\n");
        for (Row r : done) {
            var p = SpellBalance.PROFILES.get(r.spell());
            String line = String.format(
                    Locale.ROOT,
                    "| %s | %s | %.1f | %.1f | %.1f | %.0f | %.2f | %.2f | %.2f | %.2f | %s | %s (reach %.0f, side %.2f) |",
                    r.spell().label,
                    r.spell().rarity().label,
                    r.single(),
                    r.pack(),
                    r.casts(),
                    r.mana(),
                    r.castIn(),
                    r.strength(),
                    SpellBalance.target(basic, r.spell().tier),
                    r.balance(),
                    r.verdict(),
                    p.why(),
                    p.reach(),
                    p.side());
            md.append(line).append('\n');
            Lightborn.LOG.info("LIGHTBORN BENCH ROW {}", line);
        }
        if (!PROBLEMS.isEmpty()) {
            md.append("\n## Problems\n\n");
            for (String p : PROBLEMS) {
                md.append("- ").append(p).append('\n');
                Lightborn.LOG.warn("LIGHTBORN BENCH PROBLEM {}", p);
            }
        }
        try {
            Files.writeString(Path.of("spell-bench.md"), md.toString(), StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            Lightborn.LOG.error("LIGHTBORN BENCH could not write spell-bench.md", e);
        }
    }

    // ---------------------------------------------------------------- helpers

    private static void later(int ticks, Runnable r) {
        Scheduler.later(ticks, () -> {
            try {
                r.run();
            } catch (RuntimeException e) {
                Lightborn.LOG.error("LIGHTBORN BENCH crashed", e);
                PROBLEMS.add("crash: " + e);
                finish();
            }
        });
    }

    private static String name(Job j) {
        return (j.spell() == null ? "Sword alone" : j.spell().label) + (j.pack() ? " (pack)" : " (alone)");
    }

    private static double round1(double v) {
        return Math.round(v * 10) / 10.0;
    }
}
