package lightborn;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * What each school's upgrades play with (owner, 2026-12-11: "a perk pass: each school gets a signature flavour"):
 * Storm gathers <b>charge</b> that discharges, Frost <b>shatters</b> what it has frozen, Fire <b>spreads</b> from the
 * dead, Nature leaves <b>blossoms</b> to walk through, and Chaos asks for <b>blood</b>. The spells' own code calls in
 * here, and so does {@link Perks} for whatever rides on a hit.
 */
final class SchoolPerks {
    private SchoolPerks() {}

    // ---------------------------------------------------------------- Storm: charge

    static final int CHARGES = 3, CHARGE_TICKS = 200;

    private static final class Charge {
        int n;
        long until;
    }

    private static final Map<LivingEntity, Charge> CHARGED = new IdentityHashMap<>();

    /** Adds charges to a monster. At three, lightning strikes it for {@code power} and leaps to two others for half. */
    static void charge(ServerPlayer by, LivingEntity e, int n, double power, Spell spell, CastContext.Cast cast) {
        if (!(e.level() instanceof ServerLevel level) || !e.isAlive()) return;
        var c = CHARGED.computeIfAbsent(e, k -> new Charge());
        c.n += n;
        c.until = level.getGameTime() + CHARGE_TICKS;
        SpellKit.sound(level, e.position(), SoundEvents.COPPER_BULB_TURN_ON, .7f, 1 + c.n * .3f);
        if (c.n < CHARGES) return;
        CHARGED.remove(e);
        Vec3 at = SpellKit.chest(e);
        StoryGlow.near(level, at, 15, 8);
        bolt(level, at.add(0, 9, 0), at);
        SpellKit.sound(level, at, SoundEvents.TRIDENT_THUNDER.value(), .8f, 1.7f);
        var next = Perks.nearestMonsters(by, e, at, 6, 2);
        Perks.quietly(() -> Spells.hit(by, e, power, spell, cast));
        for (var o : next) {
            bolt(level, at, SpellKit.chest(o));
            Perks.quietly(() -> Spells.hit(by, o, power * .5, spell, cast));
        }
    }

    static int charges(LivingEntity e) {
        var c = CHARGED.get(e);
        return c == null ? 0 : c.n;
    }

    /** A jagged line of sparks. */
    private static void bolt(ServerLevel level, Vec3 from, Vec3 to) {
        var rng = level.getRandom();
        int n = Math.max(2, (int) (from.distanceTo(to) / 1.1));
        Vec3 last = from;
        for (int i = 1; i <= n; i++) {
            Vec3 p = i == n
                    ? to
                    : from.lerp(to, i / (double) n)
                            .add(rng.nextGaussian() * .3, rng.nextGaussian() * .2, rng.nextGaussian() * .3);
            SpellKit.line(level, last, p, ParticleTypes.ELECTRIC_SPARK, .16);
            SpellKit.line(level, last, p, new DustParticleOptions(0xD8E4FF, 1.1f), .3);
            last = p;
        }
    }

    // ---------------------------------------------------------------- Frost: shatter

    /** Whether cold has made it brittle enough to break: in a block of ice, or frostbitten. */
    static boolean brittle(LivingEntity e) {
        return Freeze.frozen(e) || Frostbite.bitten(e);
    }

    /** Breaks the ice on a monster: shards strike everything else within three blocks. */
    static void shatter(ServerPlayer by, LivingEntity e, double power, Spell spell, CastContext.Cast cast) {
        if (!(e.level() instanceof ServerLevel level)) return;
        if (e instanceof Mob m) Freeze.thaw(m);
        Frostbite.clear(e);
        Vec3 at = SpellKit.chest(e);
        level.sendParticles(
                new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BLUE_ICE.defaultBlockState()),
                at.x,
                at.y,
                at.z,
                60,
                .5,
                .6,
                .5,
                .3);
        SpellKit.sound(level, at, SoundEvents.GLASS_BREAK, 1.4f, .7f);
        SpellKit.sound(level, at, SoundEvents.AMETHYST_CLUSTER_BREAK, 1.2f, 1.4f);
        for (var o : Perks.nearestMonsters(by, e, at, 3, 8)) {
            SpellKit.line(level, at, SpellKit.chest(o), ParticleTypes.SNOWFLAKE, .3);
            Perks.quietly(() -> Spells.hit(by, o, power, spell, cast));
        }
    }

    private record Glass(long until, float more) {}

    private static final Map<LivingEntity, Glass> GLASS = new IdentityHashMap<>();

    /** Glass Cold: whatever strikes it next strikes harder. */
    static void glass(LivingEntity e, int ticks, float more) {
        GLASS.put(e, new Glass(e.level().getGameTime() + ticks, more));
    }

    /** Before any harm lands: Glass Cold breaks and lets it through harder. */
    static float incoming(LivingEntity e, float amount) {
        if (GLASS.isEmpty() || amount <= 0) return amount;
        var g = GLASS.get(e);
        if (g == null || e.level().getGameTime() > g.until) return amount;
        GLASS.remove(e);
        if (e.level() instanceof ServerLevel level) {
            Vec3 at = SpellKit.chest(e);
            level.sendParticles(ParticleTypes.ITEM_SNOWBALL, at.x, at.y, at.z, 12, .3, .4, .3, .1);
            SpellKit.sound(level, at, SoundEvents.GLASS_BREAK, .8f, 1.6f);
        }
        return amount * (1 + g.more);
    }

    private static final Map<LivingEntity, Long> PRIMED = new IdentityHashMap<>();

    /** Breaking Point: the next blow on it breaks the ice it stands in. */
    static void prime(LivingEntity e, int ticks) {
        PRIMED.put(e, e.level().getGameTime() + ticks);
    }

    /** A spell struck: ice at its breaking point bursts, and what its shards strike may burst in turn. */
    static void struck(ServerPlayer by, LivingEntity e, Spell spell, double amount) {
        Long until = PRIMED.remove(e);
        if (until == null || e.level().getGameTime() > until || !(e.level() instanceof ServerLevel level)) return;
        var cast = CastContext.current();
        var next = Perks.nearestMonsters(by, e, SpellKit.chest(e), 3, 8);
        shatter(by, e, amount * .6, spell, cast);
        Scheduler.later(4, () -> {
            for (var o : next)
                if (PRIMED.containsKey(o) && o.isAlive()) Spells.withSpell(spell, () -> struck(by, o, spell, amount));
        });
    }

    // ---------------------------------------------------------------- Fire: it spreads

    private record Tinder(ServerPlayer by, long until, double power, CastContext.Cast cast) {}

    private static final Map<LivingEntity, Tinder> TINDER = new IdentityHashMap<>();
    private static final Map<LivingEntity, int[]> KINDLED = new IdentityHashMap<>();

    /** Wildfire: should it die in the next seconds, its fire leaps on. */
    static void tinder(ServerPlayer by, LivingEntity e, double power, CastContext.Cast cast) {
        TINDER.put(e, new Tinder(by, e.level().getGameTime() + 120, power, cast));
    }

    /** Kindling: the fourth ember to strike one monster goes up in a blast. */
    static void kindle(ServerPlayer by, LivingEntity e, double power) {
        long now = e.level().getGameTime();
        var k = KINDLED.computeIfAbsent(e, x -> new int[2]);
        if (now - k[1] > 100) k[0] = 0;
        k[1] = (int) now;
        if (++k[0] < 4) return;
        KINDLED.remove(e);
        Perks.burst(by, SpellKit.chest(e), 3, power, ParticleTypes.FLAME);
    }

    // ---------------------------------------------------------------- Nature: blossoms

    private static final class Blossom {
        final ServerLevel level;
        final Vec3 at;
        final Display.ItemDisplay body;
        int age;

        Blossom(ServerLevel level, Vec3 at) {
            this.level = level;
            this.at = at;
            body = SpellKit.effectItem(level, at.add(0, .55, 0), Items.STICK, "blossom_heart");
        }
    }

    private static final List<Blossom> BLOSSOMS = new ArrayList<>();

    /** A flower of healing grows where something fell: the first player to walk through it gets two hearts. */
    static void blossom(ServerLevel level, Vec3 at) {
        BLOSSOMS.add(new Blossom(level, Perks.ground(level, at)));
        SpellKit.sound(level, at, SoundEvents.FLOWERING_AZALEA_PLACE, 1, 1.2f);
    }

    private static void tickBlossoms() {
        for (Iterator<Blossom> it = BLOSSOMS.iterator(); it.hasNext(); ) {
            var b = it.next();
            float size = Math.min(1, ++b.age / 12f) * (b.age > 380 ? (400 - b.age) / 20f : 1) * .9f;
            if (b.body != null) SpellKit.poseItem(b.body, new Quaternionf().rotationY(b.age * .03f), size, size, size);
            if (b.age % 10 == 0)
                b.level.sendParticles(ParticleTypes.CHERRY_LEAVES, b.at.x, b.at.y + 1.2, b.at.z, 1, .3, .1, .3, 0);
            ServerPlayer near = null;
            for (var p : b.level.players())
                if (p.isAlive() && !p.isSpectator() && p.position().distanceTo(b.at) < 1.6) near = p;
            if (near == null && b.age < 400) continue;
            if (near != null) {
                near.heal(4);
                b.level.sendParticles(ParticleTypes.HEART, b.at.x, b.at.y + 1, b.at.z, 5, .3, .3, .3, 0);
                SpellKit.sound(b.level, b.at, SoundEvents.AMETHYST_BLOCK_CHIME, 1, 1.4f);
            }
            SpellKit.drop(b.body);
            it.remove();
        }
    }

    static int blossoms() {
        return BLOSSOMS.size();
    }

    private record Sleeper(ServerPlayer by, ServerLevel level, Vec3 at, long until, Runnable wake) {}

    private static final List<Sleeper> SLEEPERS = new ArrayList<>();

    /** Sleeping Root: it lies there until the next monster walks over it. */
    static void sleep(ServerPlayer by, ServerLevel level, Vec3 at, int ticks, Runnable wake) {
        SLEEPERS.add(new Sleeper(by, level, at, level.getGameTime() + ticks, wake));
    }

    private static void tickSleepers() {
        for (var s : List.copyOf(SLEEPERS)) {
            long now = s.level.getGameTime();
            if (now > s.until || !s.by.isAlive() || s.by.level() != s.level) {
                SLEEPERS.remove(s);
                continue;
            }
            if (now % 6 == 0)
                s.level.sendParticles(
                        new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ROOTED_DIRT.defaultBlockState()),
                        s.at.x,
                        s.at.y + .15,
                        s.at.z,
                        5,
                        .8,
                        .05,
                        .8,
                        0);
            // It needs a moment to sink back before it can wake again.
            if (s.until - now > 260
                    || Perks.nearestMonsters(s.by, null, s.at, 2.2, 1).isEmpty()) continue;
            SLEEPERS.remove(s);
            s.wake.run();
        }
    }

    // ---------------------------------------------------------------- Chaos: blood

    /** Pays for power with hearts: false when it would kill. */
    static boolean pay(ServerPlayer p, float hearts) {
        if (p.isCreative()) return true;
        if (p.getHealth() <= hearts * 2 + 1) return false;
        p.setHealth(p.getHealth() - hearts * 2);
        var level = p.level();
        level.sendParticles(ParticleTypes.DAMAGE_INDICATOR, p.getX(), p.getY() + 1, p.getZ(), 6, .3, .3, .3, .1);
        SpellKit.sound(level, p.position(), SoundEvents.PLAYER_HURT, .6f, .7f);
        return true;
    }

    // ---------------------------------------------------------------- Light and Arcane

    static final float RADIANCE = 10;

    /** Heals; what a whole caster has no room for turns to golden hearts, up to five. */
    static void radiance(ServerPlayer p, float amount) {
        float room = p.getMaxHealth() - p.getHealth(), extra = amount - Math.max(0, room);
        if (room > 0) p.heal(Math.min(room, amount));
        if (extra <= 0 || p.getAbsorptionAmount() >= RADIANCE) return;
        float gold = Math.min(RADIANCE, p.getAbsorptionAmount() + extra);
        p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 400, 2, false, false, true));
        p.setAbsorptionAmount(gold);
    }

    /** Overflow: more than four fifths of the caster's mana is there as they cast. */
    static boolean brimming(ServerPlayer p) {
        return Progression.mana(p) >= Progression.maxMana(p) * .8;
    }

    // ---------------------------------------------------------------- deaths and the clock

    /** Any death: fire leaps on from what Wildfire marked. */
    static void died(LivingEntity dead) {
        var t = TINDER.remove(dead);
        if (t == null || !(dead.level() instanceof ServerLevel level) || level.getGameTime() > t.until) return;
        if (!t.by.isAlive() || t.by.level() != level) return;
        Vec3 from = SpellKit.chest(dead);
        for (var o : Perks.nearestMonsters(t.by, dead, from, 7, 2)) {
            leap(level, from, o, () -> {
                Perks.quietly(() -> Spells.hit(t.by, o, t.power, Spell.PHOENIX_DIVE, t.cast));
                if (!o.isAlive()) return;
                o.igniteForSeconds(4);
                // It goes on from there, a little weaker each time.
                if (t.power > 1) tinder(t.by, o, t.power * .7, t.cast);
            });
        }
    }

    /** A flame that flies in an arc from a place to a monster, then does what it came for. */
    static void leap(ServerLevel level, Vec3 from, LivingEntity to, Runnable then) {
        for (int k = 1; k <= 8; k++) {
            int tick = k;
            Scheduler.later(k, () -> {
                double f = tick / 8.0;
                Vec3 p = from.lerp(SpellKit.chest(to), f).add(0, Math.sin(f * Math.PI) * 1.8, 0);
                level.sendParticles(ParticleTypes.FLAME, p.x, p.y, p.z, 7, .1, .1, .1, .02);
                level.sendParticles(ParticleTypes.SMALL_FLAME, p.x, p.y, p.z, 4, .2, .2, .2, .01);
                if (tick < 8 || !to.isAlive()) return;
                level.sendParticles(ParticleTypes.LAVA, p.x, p.y, p.z, 5, .2, .2, .2, 0);
                SpellKit.sound(level, p, SoundEvents.FIRECHARGE_USE, .7f, 1.3f);
                then.run();
            });
        }
    }

    static void tick() {
        tickBlossoms();
        tickSleepers();
        if (CHARGED.isEmpty() && GLASS.isEmpty() && TINDER.isEmpty() && KINDLED.isEmpty() && PRIMED.isEmpty()) return;
        for (var it = CHARGED.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            var e = en.getKey();
            if (!e.isAlive() || e.isRemoved() || e.level().getGameTime() > en.getValue().until) {
                it.remove();
                continue;
            }
            // As many sparks as charges, turning over its head.
            if (e.tickCount % 3 == 0 && e.level() instanceof ServerLevel level)
                for (int i = 0; i < en.getValue().n; i++) {
                    double a = e.tickCount * .25 + i * Math.PI * 2 / CHARGES;
                    level.sendParticles(
                            ParticleTypes.ELECTRIC_SPARK,
                            e.getX() + Math.cos(a) * .5,
                            e.getY() + e.getBbHeight() + .35,
                            e.getZ() + Math.sin(a) * .5,
                            2,
                            .03,
                            .03,
                            .03,
                            0);
                }
        }
        if (Scheduler.now() % 40 != 0) return;
        GLASS.entrySet()
                .removeIf(en -> en.getKey().isRemoved() || en.getKey().level().getGameTime() > en.getValue().until);
        TINDER.entrySet()
                .removeIf(en -> en.getKey().isRemoved() || en.getKey().level().getGameTime() > en.getValue().until);
        KINDLED.keySet().removeIf(LivingEntity::isRemoved);
        PRIMED.entrySet()
                .removeIf(en -> en.getKey().isRemoved() || en.getKey().level().getGameTime() > en.getValue());
    }

    static void clear() {
        CHARGED.clear();
        GLASS.clear();
        TINDER.clear();
        KINDLED.clear();
        PRIMED.clear();
        SLEEPERS.clear();
        for (var b : BLOSSOMS) SpellKit.drop(b.body);
        BLOSSOMS.clear();
    }
}
