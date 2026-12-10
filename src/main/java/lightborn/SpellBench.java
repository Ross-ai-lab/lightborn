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
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The spell bench ({@code tools\build.ps1 -Bench}; README, Spell balance): a headless server that fights every
 * damaging spell for real and weighs it by {@link SpellBalance}. Each spell gets two fights of
 * {@link SpellBalance#FIGHT_SECONDS}: one dummy, and a pack of {@link SpellBalance#PACK}. A fake player starts with full
 * mana and casts whenever the tome's cooldown and its mana allow, regenerating mana as a player does. The dummies are
 * vindicators (monsters, not undead) with a great deal of health that hold their ground, so nothing dies and every
 * point of damage counts. Spell crits are off, so a run gives the same numbers twice. Eight lanes, far apart, fight at
 * once, and the server sprints through the ticks.
 */
final class SpellBench {
    private SpellBench() {}

    private static final int LANES = 8, LANE_SPACING = 96, SETTLE_TICKS = 20;
    /**
     * Between rounds: longer than any delayed blow cast late in a fight (Comet lands 3 s after its cast), which would
     * otherwise land on the next fight's dummies in that lane. The lanes are cleared again after it.
     */
    private static final int BETWEEN_TICKS = 120;
    /**
     * Each fight is fought this many times and averaged. Spells without chance give the same number every time; a
     * spell that lands at random ({@link #RANDOM}) is fought {@link #RANDOM_TRIALS} times (owner, 2026-11-29: Starfall
     * read 0.73, 1.19 and 1.55 over three runs of three fights; one fight once swung its pack damage from 28 to 189).
     * 64, not 8 (owner, 2026-12-10): at 8 Starfall still read 1.64 and 2.13 on the same numbers, wider than the 0.95 to 1.10
     * band; 64 cuts the swing to about a third, for about two more minutes a bench.
     */
    private static final int TRIALS = 3, RANDOM_TRIALS = 64;

    private static final Set<Spell> RANDOM =
            EnumSet.of(Spell.STARFALL, Spell.COLOSSUS); // the golem picks its own targets

    private static int trials(Spell s) {
        return s != null && RANDOM.contains(s) ? RANDOM_TRIALS : TRIALS;
    }

    private static final int FIGHT_TICKS = (int) (SpellBalance.FIGHT_SECONDS * 20);
    /**
     * A sword blow every 13 ticks (about an iron sword's 1.6 a second), as hard as the caster's Attack Damage: 1 bare
     * plus {@link #SWORD} for the iron sword, raised by a form's strength. The same blows with no spell are subtracted.
     */
    private static final int SWING_TICKS = 13;
    /**
     * Spells whose worth is in carrying monsters along (owner, 2026-11-29: Cyclone read 0.24 because its funnel
     * passed pinned dummies by). Their dummies are let go: the bench moves them by their own motion (a no-AI mob never
     * moves itself), with a monster's gravity and drag, and walks them back to their marks once they come to rest.
     */
    private static final Set<Spell> CARRIED = EnumSet.of(Spell.CYCLONE);
    /** How fast a let-go dummy walks back to its mark, in blocks a tick (about a vindicator's walk). */
    private static final double WALK_BACK = .2;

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

    private static final Map<Spell, int[]> CASTS = new EnumMap<>(Spell.class);
    /** Mana spent a fight, averaged over trials: alone, then pack. */
    private static final Map<Spell, double[]> SPENT = new EnumMap<>(Spell.class);

    private static final double[] BASELINE = new double[2];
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
        final List<Vec3> marks = new ArrayList<>();
        Vec3 stand;
        int tick, casts, heldTicks;
        /** Mana the caster spent on casts this fight. */
        double spent;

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
        try {
            BlockPos spawn = level.getRespawnData().pos();
            origin = new BlockPos(spawn.getX(), (int) Y, spawn.getZ() + 160);
            for (int i = 0; i < LANES; i++) {
                BlockPos at = origin.offset(i * LANE_SPACING, 0, 0);
                LANE_LIST.add(new Lane(i, at, casterFor(i)));
            }
            for (Spell s : Spell.values())
                if (s.kind == Spell.Kind.ATTACK) {
                    if (!SpellBalance.PROFILES.containsKey(s)) {
                        PROBLEMS.add(s.label + ": no profile in SpellBalance, not weighed");
                        continue;
                    }
                    for (int t = 0; t < trials(s); t++) {
                        QUEUE.add(new Job(s, false));
                        QUEUE.add(new Job(s, true));
                    }
                }
            for (int t = 0; t < TRIALS; t++) {
                QUEUE.addFirst(new Job(null, true));
                QUEUE.addFirst(new Job(null, false));
            }
            SelfTestSpells.withTestArena(
                    origin.offset(-16, 0, -24),
                    origin.offset((LANES - 1) * LANE_SPACING + 40, 0, 24),
                    "bench_arena_ready",
                    release -> {
                        for (Lane lane : LANE_LIST) floor(lane.at);
                        server.tickRateManager().requestGameToSprint(1_000_000);
                        later(SETTLE_TICKS, () -> round(release));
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

    /** A stone floor with clear air over it, the caster's mark at its west end. */
    private static void floor(BlockPos at) {
        for (int x = -8; x <= 30; x++)
            for (int z = -14; z <= 14; z++) {
                level.setBlock(at.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 2);
                for (int y = 0; y < 8; y++) level.setBlock(at.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2);
            }
    }

    private static void round(Runnable release) {
        if (QUEUE.isEmpty()) {
            server.tickRateManager().stopSprinting();
            release.run();
            return;
        }
        for (Lane lane : LANE_LIST) {
            lane.job = QUEUE.poll();
            if (lane.job != null) setUp(lane);
        }
        later(1, () -> fight(release));
    }

    private static void setUp(Lane lane) {
        Job job = lane.job;
        lane.profile = job.spell() == null
                ? new SpellBalance.Profile(SpellBalance.Aim.MELEE, 2.5, 3, 1, 0, "sword alone")
                : SpellBalance.PROFILES.get(job.spell());
        lane.tick = 0;
        lane.casts = 0;
        lane.spent = 0;
        lane.heldTicks = 0;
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
        double d = lane.profile.dist();
        boolean around = lane.profile.aim() == SpellBalance.Aim.AROUND;
        Vec3 centre = lane.stand.add(d, 0, 0);
        lane.marks.clear();
        if (!job.pack()) lane.marks.add(centre);
        else if (around)
            for (int i = 0; i < SpellBalance.PACK; i++) {
                double a = 2 * Math.PI * i / SpellBalance.PACK;
                lane.marks.add(lane.stand.add(d * Math.cos(a), 0, d * Math.sin(a)));
            }
        else {
            lane.marks.add(centre);
            lane.marks.add(centre.add(1.5, 0, 0));
            lane.marks.add(centre.add(-1.5, 0, 0));
            lane.marks.add(centre.add(0, 0, 1.5));
            lane.marks.add(centre.add(0, 0, -1.5));
        }
        lane.dummies.clear();
        for (Vec3 m : lane.marks) {
            Mob v = EntityTypes.VINDICATOR.create(level, EntitySpawnReason.COMMAND);
            v.snapTo(m.x, m.y, m.z, 90f, 0f);
            v.setNoAi(true);
            v.setPersistenceRequired();
            v.getAttribute(Attributes.MAX_HEALTH).setBaseValue(DUMMY_HEALTH);
            v.setHealth((float) DUMMY_HEALTH);
            level.addFreshEntity(v);
            lane.dummies.add(v);
        }
    }

    private static void fight(Runnable release) {
        boolean running = false;
        for (Lane lane : LANE_LIST)
            if (lane.job != null && lane.tick < FIGHT_TICKS) {
                try {
                    step(lane);
                } catch (RuntimeException e) {
                    Lightborn.LOG.error("LIGHTBORN BENCH lane crashed on {}", lane.job, e);
                    PROBLEMS.add(name(lane.job) + " crashed: " + e);
                    lane.tick = FIGHT_TICKS;
                }
                running |= lane.tick < FIGHT_TICKS;
            }
        if (running) {
            later(1, () -> fight(release));
            return;
        }
        for (Lane lane : LANE_LIST) if (lane.job != null) record(lane);
        clean();
        later(BETWEEN_TICKS, () -> {
            clean();
            round(release);
        });
    }

    /** One tick of one lane's fight: hold everyone on their marks, regenerate, then cast, use or swing. */
    private static void step(Lane lane) {
        FakePlayer c = lane.caster;
        Spell spell = lane.job.spell();
        // The caster moves only while a dash or a pounce carries it; otherwise it holds its mark.
        var shape = FormSpells.shape(c);
        if (TravelSpells.DASHES.containsKey(c)) c.move(MoverType.SELF, c.getDeltaMovement());
        else if (shape != null && shape.prey != null && shape.prey.isAlive())
            c.setPos(shape.prey.getX() - 1.2, shape.prey.getY(), shape.prey.getZ());
        else {
            c.setPos(lane.stand);
            c.setDeltaMovement(Vec3.ZERO);
        }
        c.resetFallDistance();
        boolean carried = CARRIED.contains(spell);
        for (int i = 0; i < lane.dummies.size(); i++) {
            Mob m = lane.dummies.get(i);
            if (!m.isAlive()) continue;
            Vec3 mark = lane.marks.get(i);
            if (carried) {
                carry(m, mark);
                continue;
            }
            m.setPos(mark.x, mark.y, mark.z);
            m.setDeltaMovement(Vec3.ZERO);
            m.resetFallDistance();
        }
        if (spell == Spell.GUANYIN) lane.spent += Math.max(0, lane.previousMana - Progression.mana(c));
        // Mana as Progression.tick gives it to a real player (a fake one is not in the player list).
        if (lane.tick % 5 == 0)
            Progression.setMana(c, (float) (Progression.mana(c) + Balance.manaRegenPerSecond(c) / 4.0));
        c.getCooldowns().tick();
        aim(lane);
        var aimKind = lane.profile.aim();
        boolean once = aimKind == SpellBalance.Aim.FORM || aimKind == SpellBalance.Aim.MELEE;
        if (spell != null && (!once || lane.tick == 0)) {
            ItemStack tome = c.getOffhandItem();
            if (!c.getCooldowns().isOnCooldown(tome) && Progression.mana(c) >= spell.mana) {
                if (StaffItem.chargeTicks(spell) == 0 || ++lane.heldTicks >= StaffItem.chargeTicks(spell)) {
                    float before = Progression.mana(c);
                    if (Spells.cast(c, tome, lane.heldTicks)) {
                        lane.casts++;
                        lane.spent += Math.max(0, before - Progression.mana(c));
                        if (spell == Spell.GUANYIN) c.startUsingItem(InteractionHand.MAIN_HAND);
                    }
                    lane.heldTicks = 0;
                }
            } else lane.heldTicks = 0;
        }
        if (aimKind == SpellBalance.Aim.FORM && lane.tick > 0) FormSpells.power(c);
        if (once && lane.tick % SWING_TICKS == SWING_TICKS - 1) swing(lane);
        lane.previousMana = Progression.mana(c);
        lane.tick++;
    }

    /**
     * One tick of a let-go dummy: it moves by its motion as a monster would (gravity 0.08, air drag 0.91, ground
     * friction 0.546), and once at rest on the ground it walks back toward its mark.
     */
    private static void carry(Mob m, Vec3 mark) {
        // Flung off the edge of the floor, a dummy would fall a few hundred blocks, harm no real fight has (the first
        // run read Cyclone at 2.64 from it): it lands back on its mark instead.
        if (m.getY() < mark.y - 1.5) {
            m.setPos(mark.x, mark.y, mark.z);
            m.setDeltaMovement(Vec3.ZERO);
            m.resetFallDistance();
            return;
        }
        Vec3 v = m.getDeltaMovement();
        if (m.onGround() && v.horizontalDistanceSqr() < .05 * .05) {
            Vec3 home = new Vec3(mark.x - m.getX(), 0, mark.z - m.getZ());
            double d = home.length();
            if (d > .1) m.move(MoverType.SELF, home.scale(Math.min(WALK_BACK, d) / d));
            v = new Vec3(0, v.y, 0);
        }
        m.move(MoverType.SELF, v);
        double drag = m.onGround() ? .546 : .91;
        m.setDeltaMovement(v.x * drag, (v.y - .08) * .98, v.z * drag);
    }

    /** Looks where the spell wants: the target's chest, the ground under it, or flat ahead. */
    private static void aim(Lane lane) {
        FakePlayer c = lane.caster;
        Mob target = lane.dummies.getFirst();
        Vec3 at = switch (lane.profile.aim()) {
            case GROUND -> target.position();
            case AROUND -> c.getEyePosition().add(10, 0, 0);
            default -> target.position().add(0, target.getBbHeight() * .5, 0);
        };
        Vec3 d = at.subtract(c.getEyePosition());
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
        c.setYRot(yaw);
        c.setYHeadRot(yaw);
        c.setXRot(pitch);
    }

    /** A sword blow on the first dummy when it is in reach: the same blow with or without the spell. */
    private static void swing(Lane lane) {
        FakePlayer c = lane.caster;
        Mob target = lane.dummies.getFirst();
        if (!target.isAlive() || c.distanceTo(target) > 3.5) return;
        target.damageCooldownTime = 0;
        target.hurtServer(
                level, level.damageSources().playerAttack(c), (float) c.getAttributeValue(Attributes.ATTACK_DAMAGE));
    }

    private static void record(Lane lane) {
        double lost = 0;
        for (Mob m : lane.dummies) lost += m.isAlive() ? m.getMaxHealth() - m.getHealth() : m.getMaxHealth();
        Spell spell = lane.job.spell();
        int slot = lane.job.pack() ? 1 : 0;
        if (spell == null) BASELINE[slot] += lost / TRIALS;
        else {
            SPELL_RESULTS.computeIfAbsent(spell, s -> new double[2])[slot] += lost / trials(spell);
            CASTS.computeIfAbsent(spell, s -> new int[2])[slot] += lane.casts;
            SPENT.computeIfAbsent(spell, s -> new double[2])[slot] += lane.spent / trials(spell);
            if (lane.casts == 0) PROBLEMS.add(name(lane.job) + ": never cast");
        }
        Lightborn.LOG.info("LIGHTBORN BENCH FIGHT {} casts={} damage={}", name(lane.job), lane.casts, round1(lost));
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
            Spells.forget(c);
            var box = new AABB(lane.at).inflate(48, 40, 48);
            for (Entity e : level.getEntitiesOfClass(Entity.class, box, e -> !(e instanceof Player))) e.discard();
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
            int casts,
            double mana,
            double availability,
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
            double single = Math.max(0, d[0] - (melee ? BASELINE[0] : 0));
            double pack = Math.max(0, d[1] - (melee ? BASELINE[1] : 0));
            int cd = Spells.cooldownTicks(c, s, new ItemStack(ModItems.TOMES.get(s)));
            double[] spent = SPENT.getOrDefault(s, new double[2]);
            double mana = (spent[0] + spent[1]) / 2;
            strengths.put(s, SpellBalance.strength(single, pack, mana, s, cd, p));
            rows.add(new Row(
                    s,
                    single,
                    pack,
                    Math.round(CASTS.get(s)[0] / (float) trials(s)),
                    mana,
                    SpellBalance.availability(s, cd),
                    strengths.get(s),
                    0,
                    ""));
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
                    r.availability(),
                    r.strength(),
                    b,
                    SpellBalance.verdict(b)));
        }
        done.sort(Comparator.comparingDouble(Row::balance).reversed());

        var md = new StringBuilder();
        md.append("# Spell bench\n\n");
        md.append(String.format(
                Locale.ROOT,
                "Fight %.0f s, one every %.0f s, pack of %d, tier step x%.2f, Basic target %.3f a second%s, Spell Power %.2f, crits off.%n%n",
                SpellBalance.FIGHT_SECONDS,
                SpellBalance.FIGHT_EVERY_SECONDS,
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
                "| Spell | Rarity | Alone | Pack | Casts | Mana | Ready | Strength | Target | Balance | Verdict | Why |\n");
        md.append("|---|---|---|---|---|---|---|---|---|---|---|---|\n");
        for (Row r : done) {
            var p = SpellBalance.PROFILES.get(r.spell());
            String line = String.format(
                    Locale.ROOT,
                    "| %s | %s | %.1f | %.1f | %d | %.0f | %.2f | %.2f | %.2f | %.2f | %s | %s (reach %.0f, sure %.2f, side %.2f) |",
                    r.spell().label,
                    r.spell().rarity().label,
                    r.single(),
                    r.pack(),
                    r.casts(),
                    r.mana(),
                    r.availability(),
                    r.strength(),
                    SpellBalance.target(basic, r.spell().tier),
                    r.balance(),
                    r.verdict(),
                    p.why(),
                    p.reach(),
                    p.reliability(),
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
