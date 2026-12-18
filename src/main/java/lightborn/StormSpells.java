package lightborn;

import static lightborn.SpellKit.*;
import static lightborn.SpellKit.chest;
import static lightborn.SpellKit.knockResist;
import static lightborn.SpellKit.sound;
import static lightborn.SpellUpgrades.Stat.*;
import static lightborn.SpellUpgrades.Stat.AREA;
import static lightborn.SpellUpgrades.Stat.COUNT;
import static lightborn.SpellUpgrades.Stat.DURATION;
import static lightborn.Spells.canHitArea;
import static lightborn.Spells.hit;
import static lightborn.Spells.lookTarget;
import static lightborn.Spells.sound;

import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Storm spells: lightning, wind and water. Chain Lightning, Ball Lightning, Tempest, Cyclone and Water Splash.
 */
public final class StormSpells {
    private StormSpells() {}

    static boolean perform(ServerLevel level, ServerPlayer p, Spell spell, double dmg) {
        return switch (spell) {
            case CHAIN_LIGHTNING -> {
                int stormcaller = TomeAwakening.awake(p, spell) ? 3 : 0;
                yield chainLightning(level, p, dmg, SpellUpgrades.add(spell, COUNT, 4 + stormcaller));
            }
            case BALL_LIGHTNING -> ballLightning(level, p, dmg);
            case ORB_OF_STORMS -> orbOfStorms(level, p, dmg);
            case SPARK -> spark(level, p, dmg);
            case TEMPEST -> tempest(level, p, dmg);
            case CYCLONE -> cyclone(level, p, dmg);
            case WATER_SPLASH ->
                waterSplash(level, p, dmg, SpellUpgrades.special(spell)) && waterSplashBranches(p, spell);
            case THUNDERPEAL -> thunderpeal(level, p, dmg);
            case STORMCLOUD -> stormcloud(level, p, dmg);
            case TIDAL_WAVE -> tidalWave(level, p, dmg);
            case SKY_ANVIL -> skybreaker(level, p, dmg);
            default -> throw new IllegalArgumentException(spell + " is not a storm spell");
        };
    }

    static void tick(MinecraftServer server) {
        tickClouds();
        tickTides();
        tickWaves();
        tickOrbs();
        tickStormOrbs();
        tickSparks();
        tickGales();
        tickTempests();
        tickSkybreakers();
    }

    static void clear() {
        CLOUDS.clear();
        TIDES.clear();
        WAVES.clear();
        ORBS.clear();
        STORM_ORBS.values().forEach(StormOrb::clear);
        STORM_ORBS.clear();
        SPARKS.forEach(s -> drop(s.orb));
        SPARKS.clear();
        GALES.clear();
        TEMPESTS.clear();
        SKYBREAKERS.forEach(Skybreaker::drop);
        SKYBREAKERS.clear();
    }

    /** How many of each effect are running, for the self-test. */
    static int live(String what) {
        return switch (what) {
            case "waves" -> WAVES.size();
            case "orbs" -> ORBS.size();
            case "sparks" -> SPARKS.size();
            case "gales" -> GALES.size();
            case "tempests" -> TEMPESTS.size();
            default -> -1;
        };
    }

    private static final Map<ServerPlayer, StormOrb> STORM_ORBS = new HashMap<>();

    private static final class StormOrb {
        final ServerPlayer owner;
        final ServerLevel level;
        final CastContext.Cast cast = CastContext.current();
        final Vec3 at;
        final double damage, radius;
        final int life;
        final boolean slow, fork, clap, surge;
        final Display.ItemDisplay core, aura;
        int age, bonusReady;

        StormOrb(ServerPlayer owner, Vec3 at, double damage) {
            this.owner = owner;
            this.level = owner.level();
            this.at = at;
            this.damage = damage;
            radius = SpellUpgrades.scale(Spell.ORB_OF_STORMS, AREA, 6);
            life = SpellUpgrades.scaleInt(Spell.ORB_OF_STORMS, DURATION, 120);
            slow = perk(owner, Spell.ORB_OF_STORMS, "Conduction");
            fork = perk(owner, Spell.ORB_OF_STORMS, "Forked Storm");
            clap = perk(owner, Spell.ORB_OF_STORMS, "Final Discharge");
            surge = perk(owner, Spell.ORB_OF_STORMS, "Storm Surge");
            core = effectItem(level, at, Items.AMETHYST_SHARD, "storm_orb");
            if (core != null) {
                core.setBillboardConstraints(Display.BillboardConstraints.CENTER);
                poseItem(core, new Quaternionf(), 1.12f, 1.12f, .25f);
            }
            aura = effectItem(level, at.add(0, -1.13, 0), Items.AMETHYST_SHARD, "storm_aura");
            if (aura != null) {
                aura.addTag("lightborn_storm_aura");
                float width = (float) (radius * 2.08);
                poseItem(aura, new Quaternionf().rotationX((float) (-Math.PI / 2)), width, width, .025f);
            }
        }

        void clear() {
            drop(core);
            drop(aura);
        }
    }

    static boolean orbOfStorms(ServerLevel level, ServerPlayer p, double damage) {
        Vec3 base = groundAim(p, 20);
        if (base == null) return false;
        Vec3 at = base.add(0, 1.25, 0);
        var previous = STORM_ORBS.put(p, new StormOrb(p, at, damage));
        if (previous != null) previous.clear();
        StoryGlow.near(level, at, 15, 8);
        sound(level, at, SoundEvents.AMETHYST_BLOCK_CHIME, 1, .8f);
        return true;
    }

    static void feedStormOrb(ServerPlayer p, Spell spell) {
        var orb = STORM_ORBS.get(p);
        if (orb == null
                || spell == Spell.ORB_OF_STORMS
                || SpellSchools.school(spell) != SpellSchools.School.STORM
                || orb.level != p.level()
                || orb.age >= orb.life
                || orb.age < orb.bonusReady
                || p.position().distanceToSqr(orb.at) > orb.radius * orb.radius) return;
        if (stormStrike(orb, orb.surge ? 1 : .5)) orb.bonusReady = orb.age + 20;
    }

    static void tickStormOrbs() {
        for (var it = STORM_ORBS.values().iterator(); it.hasNext(); ) {
            var orb = it.next();
            var level = orb.level;
            if (!orb.owner.isAlive() || orb.owner.level() != level || !level.hasChunkAt(BlockPos.containing(orb.at))) {
                orb.clear();
                it.remove();
                continue;
            }
            orb.age++;
            if (orb.core != null) {
                float size = 1.12f + .13f * (float) Math.sin(orb.age * .3);
                poseItem(orb.core, new Quaternionf().rotationZ(orb.age * -.13f), size, size, .24f);
            }
            if (orb.age % 3 == 1) StoryGlow.near(level, orb.at, 15, 6);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, orb.at.x, orb.at.y, orb.at.z, 3, .3, .29, .3, .045);
            if (orb.age % 4 == 0) stormAuraSparks(orb);
            if (orb.age % 20 == 0) stormStrike(orb, 1);
            if (orb.age < orb.life) continue;
            if (orb.clap) {
                for (var target : stormTargets(orb, orb.radius))
                    Spells.hit(orb.owner, target, orb.damage * .5, Spell.ORB_OF_STORMS, orb.cast);
                StoryGlow.near(level, orb.at, 15, 10);
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, orb.at.x, orb.at.y, orb.at.z, 28, .45, .45, .45, .18);
            }
            orb.clear();
            it.remove();
        }
    }

    private static void stormAuraSparks(StormOrb orb) {
        for (int i = 0; i < 4; i++) {
            double angle = orb.age * .23 + i * Math.PI / 2;
            Vec3 left = stormAuraPoint(orb, angle, orb.radius);
            Vec3 right = stormAuraPoint(orb, angle + .15, orb.radius * .96);
            line(orb.level, left, right, ParticleTypes.ELECTRIC_SPARK, .22);
        }
    }

    private static Vec3 stormAuraPoint(StormOrb orb, double angle, double radius) {
        Vec3 at = orb.at.add(Math.cos(angle) * radius, -.9, Math.sin(angle) * radius);
        BlockPos floor = SpellKit.standing(orb.level, at);
        return floor == null ? at : new Vec3(at.x, floor.getY() + .16, at.z);
    }

    private static List<LivingEntity> stormTargets(StormOrb orb, double radius) {
        Vec3 center = orb.at.add(0, -1.25, 0);
        return Perks.nearestMonsters(orb.owner, null, center, radius, Integer.MAX_VALUE);
    }

    private static boolean stormStrike(StormOrb orb, double share) {
        var targets = stormTargets(orb, orb.radius);
        for (var enemy : targets) stormStrike(orb, enemy, share);
        if (orb.fork && !targets.isEmpty()) {
            Vec3 center = orb.at.add(0, -1.25, 0);
            stormTargets(orb, orb.radius + 3).stream()
                    .filter(e -> e.distanceToSqr(center) > orb.radius * orb.radius)
                    .findFirst()
                    .ifPresent(e -> stormStrike(orb, e, share * .5));
        }
        return !targets.isEmpty();
    }

    private static void stormStrike(StormOrb orb, LivingEntity enemy, double share) {
        bolt(orb.level, orb.at, chest(enemy));
        Spells.hit(orb.owner, enemy, orb.damage * share, Spell.ORB_OF_STORMS, orb.cast);
        if (orb.slow) enemy.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 20, 0), orb.owner);
    }

    private static final DustParticleOptions SPARK_CORE = new DustParticleOptions(0xE2EFFF, .42f);
    private static final DustParticleOptions SPARK_EDGE = new DustParticleOptions(0x6D89FF, .66f);
    private static final List<FlyingSpark> SPARKS = new ArrayList<>();

    private record SparkVolley(
            ServerPlayer owner,
            ServerLevel level,
            CastContext.Cast cast,
            double damage,
            boolean slow,
            boolean chain,
            boolean liveWire,
            boolean aftershock) {}

    private static final class FlyingSpark {
        /** Spark's own shape (2026-12-12; it was a dust line): a tumbling ball of electric yellow. */
        Display.ItemDisplay orb;

        final SparkVolley volley;
        final double phase;
        final Set<LivingEntity> struck = new HashSet<>();
        Vec3 at, heading;
        final int life;
        int age, heat;
        double speed;

        FlyingSpark(SparkVolley volley, Vec3 at, Vec3 heading, int life, double phase) {
            this.volley = volley;
            this.at = at;
            this.heading = heading;
            this.life = life;
            this.phase = phase;
            speed = .29;
        }
    }

    private static boolean spark(ServerLevel level, ServerPlayer p, double damage) {
        Vec3 heading = p.getLookAngle();
        Vec3 origin = p.getEyePosition().add(0, -.36, 0);
        int count = SpellUpgrades.add(Spell.SPARK, COUNT, 7);
        int life = SpellUpgrades.scaleInt(Spell.SPARK, DURATION, 100);
        var volley = new SparkVolley(
                p,
                level,
                CastContext.current(),
                damage,
                perk(p, Spell.SPARK, "Static Shock"),
                perk(p, Spell.SPARK, "Fork on Hit"),
                perk(p, Spell.SPARK, "Live Wire"),
                perk(p, Spell.SPARK, "Ground Surge"));
        for (int i = 0; i < count; i++) {
            double centered = i - (count - 1) / 2.0;
            SPARKS.add(new FlyingSpark(volley, origin, heading.yRot((float) (centered * .13)), life, centered * 2.13));
        }
        StoryGlow.near(level, origin, 15, 7);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, origin.x, origin.y, origin.z, 12, .2, .13, .2, .08);
        sound(level, origin, SoundEvents.AMETHYST_BLOCK_CHIME, .65f, 1.7f);
        return true;
    }

    static void tickSparks() {
        SPARKS.removeIf(shot -> {
            if (advanceSpark(shot)) {
                sparkOrb(shot);
                return false;
            }
            drop(shot.orb);
            return true;
        });
    }

    /** Each spark's orb: hidden within 3 blocks of the caster's eyes, then tumbling and flickering as it flies. */
    private static void sparkOrb(FlyingSpark shot) {
        var v = shot.volley;
        if (shot.orb == null) {
            shot.orb = effectItem(v.level, shot.at, Items.GLOWSTONE_DUST, "spark_orb");
            if (shot.orb == null) return;
            poseItem(shot.orb, new Quaternionf(), 0, 0, 0);
        }
        shot.orb.setPos(shot.at.x, shot.at.y + .1, shot.at.z);
        boolean near = shot.at.distanceTo(v.owner.getEyePosition()) < 3;
        float size = near ? 0 : (float) (.75 + .15 * Math.sin(shot.age * 2.1 + shot.phase));
        poseItem(
                shot.orb,
                new Quaternionf().rotationXYZ(shot.age * .5f, shot.age * .37f + (float) shot.phase, shot.age * .23f),
                size,
                size,
                size);
    }

    private static boolean advanceSpark(FlyingSpark shot) {
        var v = shot.volley;
        if (!v.owner.isAlive() || v.owner.level() != v.level || ++shot.age > shot.life) return false;
        Vec3 from = shot.at;
        Vec3 drift = shot.heading.yRot((float) (.24 * Math.sin(shot.age * .55 + shot.phase)));
        Vec3 ahead = from.add(drift.scale(shot.speed));
        if (!v.level.hasChunkAt(BlockPos.containing(ahead))) return false;

        BlockHitResult wall = sparkClip(v.level, v.owner, from, ahead);
        Vec3 to = ahead;
        if (wall.getType() != HitResult.Type.MISS) {
            Vec3 normal = wall.getDirection().getUnitVec3();
            shot.heading = drift.subtract(normal.scale(2 * drift.dot(normal)));
            if (v.liveWire) shot.speed = .40;
            to = wall.getLocation().add(normal.scale(.025));
        }
        shot.heat = Math.max(shot.heat, FireSpells.passingHeat(v.owner, from, to));
        shot.at = to;

        Vec3 tip = to.add(0, .10 + .055 * Math.sin(shot.age * 1.5 + shot.phase), 0);
        Vec3 tail = from.subtract(drift.scale(.24)).add(0, .08, 0);
        Vec3 bend = tip.lerp(tail, .54)
                .add(
                        -drift.z * .11 * Math.sin(shot.phase + shot.age),
                        .09,
                        drift.x * .11 * Math.sin(shot.phase + shot.age));
        line(v.level, tail, bend, SPARK_EDGE, .12);
        line(v.level, bend, tip, SPARK_CORE, .08);
        StoryGlow.projectile(v.level, to, shot.age);
        if ((shot.age & 3) == 0)
            v.level.sendParticles(ParticleTypes.ELECTRIC_SPARK, tip.x, tip.y, tip.z, 1, .03, .03, .03, .025);

        var targets = v.level.getEntitiesOfClass(
                LivingEntity.class,
                new AABB(from, to).inflate(.38),
                e -> e instanceof Enemy && !shot.struck.contains(e) && Spells.canHitDirect(v.owner, e));
        for (var target : targets) {
            var box = target.getBoundingBox().inflate(.23);
            var contact = box.contains(from) ? from : box.clip(from, to).orElse(null);
            if (contact != null && shot.struck.add(target)) sparkImpact(shot, target, contact);
        }
        return true;
    }

    private static BlockHitResult sparkClip(ServerLevel level, ServerPlayer owner, Vec3 from, Vec3 to) {
        return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner));
    }

    private static void sparkImpact(FlyingSpark shot, LivingEntity target, Vec3 at) {
        var v = shot.volley;
        double damage = v.damage * (shot.heat == 2 ? 1.25 : 1);
        Spells.hit(v.owner, target, damage, Spell.SPARK, v.cast);
        if (shot.heat > 0) target.igniteForSeconds(3);
        if (v.slow) target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 30, 1), v.owner);
        v.level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 9, .22, .2, .22, .085);
        if (v.chain)
            for (var next : Perks.nearestMonsters(v.owner, target, at, 3, 1)) {
                bolt(v.level, at, chest(next));
                Spells.hit(v.owner, next, damage * .5, Spell.SPARK, v.cast);
            }
        if (v.aftershock)
            Scheduler.later(10, () -> {
                if (!v.owner.isAlive() || v.owner.level() != v.level || !v.level.hasChunkAt(BlockPos.containing(at)))
                    return;
                v.level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 12, .43, .19, .43, .055);
                for (var enemy : Perks.nearestMonsters(v.owner, null, at, 1.8, Integer.MAX_VALUE))
                    Spells.hit(v.owner, enemy, damage * .35, Spell.SPARK, v.cast);
            });
    }

    /** Water Splash's tier II branch, acting once as it is cast: Ride the Wave carries you forward. */
    private static boolean waterSplashBranches(ServerPlayer p, Spell spell) {
        if (SpellUpgrades.perk(p, spell, "Ride the Wave")) {
            Vec3 v = p.getLookAngle().multiply(1, 0, 1);
            v = v.lengthSqr() < 1e-4 ? Vec3.ZERO : v.normalize().scale(1.2);
            p.setDeltaMovement(v.add(0, .3, 0));
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(p));
            p.resetFallDistance();
        }
        return true;
    }

    // ---------------------------------------------------------------- Chain Lightning

    static boolean chainLightning(ServerLevel level, ServerPlayer p, double dmg, int jumps) {
        LivingEntity first = lookTarget(p, 24);
        if (first == null) {
            p.sendSystemMessage(Component.literal("No target in sight").withStyle(ChatFormatting.GRAY), true);
            return false;
        }
        sound(level, p, SoundEvents.LIGHTNING_BOLT_IMPACT, 1.0f, 1.4f);
        level.playSound(
                null,
                first.getX(),
                first.getY(),
                first.getZ(),
                SoundEvents.TRIDENT_THUNDER,
                SoundSource.PLAYERS,
                0.5f,
                1.6f);
        Set<LivingEntity> hitSet = new HashSet<>();
        Vec3 from = p.getEyePosition().add(0, -0.3, 0);
        LivingEntity current = first, last = first;
        double amount = dmg;
        for (int i = 0; i <= jumps && current != null; i++) {
            Vec3 to = current.position().add(0, current.getBbHeight() * 0.6, 0);
            // The first link starts 2.5 blocks out from the eyes (the particle rule): its sparks filled the view.
            double near = from.distanceTo(p.getEyePosition());
            Vec3 start = near < 2.5 && to.distanceTo(from) > 2.6
                    ? from.add(to.subtract(from).normalize().scale(2.5 - near))
                    : from;
            bolt(level, start, to);
            chainArc(level, start, to, p);
            hit(p, current, amount);
            hitSet.add(current);
            last = current;
            amount *= 0.85;
            from = to;
            LivingEntity next = null;
            double best = 8 * 8;
            for (LivingEntity e : level.getEntitiesOfClass(
                    LivingEntity.class,
                    current.getBoundingBox().inflate(8),
                    e -> canHitArea(p, e) && !hitSet.contains(e))) {
                double d = e.distanceToSqr(current);
                if (d < best) {
                    best = d;
                    next = e;
                }
            }
            current = next;
        }
        if (SpellUpgrades.perk(p, Spell.CHAIN_LIGHTNING, "Overload")) {
            Vec3 at = last.position().add(0, last.getBbHeight() * .5, 0);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 40, 1.2, .6, 1.2, .3);
            Perks.burst(p, at, 3, dmg * .6, ParticleTypes.ELECTRIC_SPARK);
        }
        if (SpellUpgrades.perk(p, Spell.CHAIN_LIGHTNING, "Ball Lightning")) chainBall(level, p, first, dmg * .25);
        return true;
    }

    /** Ball Lightning: an orb at the first target's spot, zapping the nearest monster each half second for 3 s. */
    private static void chainBall(ServerLevel level, ServerPlayer p, LivingEntity first, double zap) {
        Vec3 orb = first.position().add(0, first.getBbHeight() * .6 + .5, 0);
        for (int t = 0; t <= 60; t += 2) {
            int tick = t;
            Scheduler.later(t, () -> {
                if (!p.isAlive() || p.level() != level) return;
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, orb.x, orb.y, orb.z, 6, .2, .2, .2, .05);
                level.sendParticles(new DustParticleOptions(0xBFE6FF, 1.4f), orb.x, orb.y, orb.z, 3, .12, .12, .12, 0);
                if (tick % 10 != 0) return;
                StoryGlow.near(level, orb, 14, 14);
                var near = Perks.nearestMonsters(p, null, orb, 5, 1);
                if (near.isEmpty()) return;
                LivingEntity e = near.getFirst();
                bolt(level, orb, e.position().add(0, e.getBbHeight() * .6, 0));
                Perks.quietly(() -> hit(p, e, zap, Spell.CHAIN_LIGHTNING));
                level.playSound(
                        null, orb.x, orb.y, orb.z, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, .4f, 2f);
            });
        }
    }

    /** A jagged line of sparks between two points. */
    /**
     * Chain Lightning's own arc (2026-12-11, visuals first: it was a thread of sparks): two jagged strands, cyan and
     * white, twisted round each other from link to link, flickering four ticks. The first link starts 2.5 blocks out
     * from the caster's eyes, as particles do.
     */
    private static void chainArc(ServerLevel level, Vec3 from, Vec3 to, ServerPlayer caster) {
        Vec3 eye = caster.getEyePosition();
        if (from.distanceTo(eye) < 2.5) {
            Vec3 dir = to.subtract(from);
            if (dir.length() < 2.6) return;
            from = from.add(dir.normalize().scale(2.5 - from.distanceTo(eye)));
        }
        Vec3 a = from;
        float len = (float) a.distanceTo(to);
        var arc = effectItem(level, a, Items.COPPER_INGOT, "chain_arc");
        var rng = level.getRandom();
        for (int k = 0; k < 4; k++) {
            int tick = k;
            Scheduler.later(tick, () -> {
                if (arc != null && !arc.isRemoved())
                    span(arc, a, to, len * (tick % 2 == 0 ? .55f : .4f), (float) (rng.nextDouble() * Math.PI * 2));
            });
        }
        span(arc, a, to, len * .55f, 0);
        dropLater(arc, 4);
    }

    private static void bolt(ServerLevel level, Vec3 a, Vec3 b) {
        StoryGlow.near(level, a, 15, 12);
        StoryGlow.near(level, b, 15, 12);
        Vec3 d = b.subtract(a);
        int steps = Math.max(4, (int) (d.length() * 4));
        Vec3 prev = a;
        for (int i = 1; i <= steps; i++) {
            Vec3 point = a.add(d.scale((double) i / steps));
            if (i < steps)
                point = point.add(
                        (level.getRandom().nextDouble() - 0.5) * 0.4,
                        (level.getRandom().nextDouble() - 0.5) * 0.4,
                        (level.getRandom().nextDouble() - 0.5) * 0.4);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, point.x, point.y, point.z, 2, 0.02, 0.02, 0.02, 0);
            level.sendParticles(
                    new DustParticleOptions(0xBFE6FF, 0.9f),
                    (prev.x + point.x) / 2,
                    (prev.y + point.y) / 2,
                    (prev.z + point.z) / 2,
                    1,
                    0,
                    0,
                    0,
                    0);
            prev = point;
        }
    }

    // ---------------------------------------------------------------- Water Splash

    /** How far the wave runs and its full width in degrees; upgraded (Wider Wave) it runs further and wider. */
    static final double WAVE_RANGE = 8, WAVE_LONG = 12, WAVE_ARC = 70, WAVE_WIDE = 100;
    /** Blocks the wave front moves each tick. */
    static final double WAVE_SPEED = 1.0;
    /** Fire-born creatures (blazes, magma cubes, striders) and water-shy ones (endermen) take this many times the damage. */
    static final double WAVE_DOUSE = 2;

    private static final class Wave {
        final CastContext.Cast cast = CastContext.elemental();
        final ServerPlayer owner;
        final ServerLevel level;
        final Vec3 origin, dir;
        final double half, range, dmg;
        final boolean undertow;
        double r = 0.6;
        int age;
        final Set<UUID> struck = new HashSet<>();
        final Set<BlockPos> quenched = new HashSet<>();

        Wave(ServerPlayer owner, ServerLevel level, Vec3 origin, Vec3 dir, double half, double range, double dmg) {
            this.owner = owner;
            this.level = level;
            this.origin = origin;
            this.dir = dir;
            this.half = half;
            this.range = range;
            this.dmg = dmg;
            this.undertow = SpellUpgrades.perk(owner, Spell.WATER_SPLASH, "Undertow");
        }
    }

    static final List<Wave> WAVES = new ArrayList<>();

    /**
     * A wave bursts from you across a 70-degree arc and runs 8 blocks (upgraded 12, 100 degrees), a block a tick,
     * hugging the ground. Every creature it reaches is struck once, doused and thrown back; fire-born and water-shy
     * creatures take double. It puts out fire and campfires, turns lava it crosses to obsidian (a source) or
     * cobblestone (a flow), and puts you out too.
     */
    static boolean waterSplash(ServerLevel level, ServerPlayer p, double dmg, boolean upgraded) {
        Vec3 look = p.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0, look.z);
        if (flat.lengthSqr() < 1e-4) flat = Vec3.directionFromRotation(0, p.getYRot());
        flat = flat.normalize();
        p.clearFire();
        if (SpellUpgrades.perk(p, Spell.WATER_SPLASH, "Healing Spring")) {
            p.heal(4);
            for (LivingEntity f : level.getEntitiesOfClass(
                    LivingEntity.class,
                    p.getBoundingBox().inflate(8),
                    f -> f != p && f.isAlive() && !(f instanceof Enemy) && f.distanceTo(p) <= 8)) {
                f.heal(4);
                f.clearFire();
                level.sendParticles(
                        ParticleTypes.HEART, f.getX(), f.getY() + f.getBbHeight(), f.getZ(), 2, .3, .2, .3, 0);
            }
            level.sendParticles(ParticleTypes.HEART, p.getX(), p.getY() + 2, p.getZ(), 3, .4, .2, .4, 0);
        }
        WAVES.add(new Wave(
                p,
                level,
                p.position(),
                flat,
                Math.toRadians((upgraded ? WAVE_WIDE : WAVE_ARC) / 2),
                upgraded ? WAVE_LONG : WAVE_RANGE,
                dmg));
        Vec3 hands = p.getEyePosition().add(flat.scale(0.8)).add(0, -0.4, 0);
        level.sendParticles(ParticleTypes.SPLASH, hands.x, hands.y, hands.z, 40, 0.4, 0.2, 0.4, 0.3);
        sound(level, p.position(), SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 1.4f, 0.8f);
        sound(level, p.position(), SoundEvents.BUCKET_EMPTY, 1.2f, 0.7f);
        return true;
    }

    static void tickWaves() {
        for (Iterator<Wave> it = WAVES.iterator(); it.hasNext(); ) {
            Wave w = it.next();
            ServerLevel level = w.level;
            if (w.owner.isRemoved() || w.owner.level() != level) {
                it.remove();
                continue;
            }
            double r0 = w.r;
            w.age++;
            w.r = Math.min(w.range, w.r + WAVE_SPEED);
            // The front: an arc of deep blue water with a white crest, sinking as it spends itself.
            double crest = 1.4 - 0.7 * (w.r / w.range);
            int n = Math.max(6, (int) (w.half * 2 * w.r * 2.4));
            for (int i = 0; i <= n; i++) {
                double a = -w.half + 2 * w.half * i / n;
                Vec3 q = w.origin.add(w.dir.yRot((float) a).scale(w.r));
                BlockPos spot = SpellKit.standing(level, q.add(0, 0.5, 0));
                double y = spot != null ? spot.getY() : w.origin.y;
                if (i == 0 || i == n / 2 || i == n) StoryGlow.projectile(level, new Vec3(q.x, y + crest, q.z), w.age);
                level.sendParticles(new DustParticleOptions(0x1F5FC8, 1.8f), q.x, y + 0.25, q.z, 1, 0.1, 0.12, 0.1, 0);
                level.sendParticles(
                        new DustParticleOptions(0x3F8CF0, 1.5f), q.x, y + crest * 0.6, q.z, 1, 0.1, 0.12, 0.1, 0);
                if (i % 2 == 0)
                    level.sendParticles(
                            new DustParticleOptions(0xE8F6FF, 1.1f), q.x, y + crest, q.z, 1, 0.08, 0.05, 0.08, 0);
                if (i % 3 == 0) level.sendParticles(ParticleTypes.SPLASH, q.x, y + crest, q.z, 4, 0.2, 0.1, 0.2, 0.15);
                if (i % 4 == 0)
                    level.sendParticles(ParticleTypes.FALLING_WATER, q.x, y + crest + 0.2, q.z, 1, 0.15, 0.05, 0.15, 0);
                quench(w, BlockPos.containing(q.x, y, q.z));
            }
            if ((int) (w.r * 2) % 3 == 0)
                sound(
                        level,
                        w.origin.add(w.dir.scale(w.r)),
                        SoundEvents.GENERIC_SPLASH,
                        0.8f,
                        0.8f + level.getRandom().nextFloat() * 0.3f);
            // Everything the front passed this tick, inside the arc.
            for (LivingEntity e : level.getEntitiesOfClass(
                    LivingEntity.class,
                    new AABB(w.origin, w.origin).inflate(w.r + 1, 4, w.r + 1),
                    e -> Spells.canHitArea(w.owner, e))) {
                if (w.struck.contains(e.getUUID())) continue;
                Vec3 to = new Vec3(e.getX() - w.origin.x, 0, e.getZ() - w.origin.z);
                double d = to.length();
                if (d > w.r + e.getBbWidth() / 2 || Math.abs(e.getY() - w.origin.y) > 4) continue;
                if (d > 0.5
                        && Math.acos(Math.max(-1, Math.min(1, to.normalize().dot(w.dir))))
                                > w.half + Math.atan2(e.getBbWidth() / 2, d)) continue;
                w.struck.add(e.getUUID());
                boolean doused = e.fireImmune() || e.isSensitiveToWater();
                Spells.hit(w.owner, e, w.dmg * (doused ? WAVE_DOUSE : 1), Spell.WATER_SPLASH, w.cast);
                e.clearFire();
                Vec3 away = d > 0.3 ? to.normalize() : w.dir;
                double k = 1 - knockResist(e);
                // Undertow: dragged toward the caster instead, never past them.
                double shove = w.undertow ? -Math.min(1.1, d * .25) : 1.1;
                e.setDeltaMovement(e.getDeltaMovement()
                        .scale(0.2)
                        .add(away.scale(shove * k))
                        .add(0, 0.35 * k, 0));
                e.needsSync = true;
                Vec3 at = chest(e);
                level.sendParticles(ParticleTypes.SPLASH, at.x, at.y, at.z, 24, 0.3, 0.4, 0.3, 0.2);
                if (doused) level.sendParticles(ParticleTypes.CLOUD, at.x, at.y, at.z, 8, 0.3, 0.3, 0.3, 0.04);
                sound(level, at, doused ? SoundEvents.FIRE_EXTINGUISH : SoundEvents.PLAYER_SPLASH, 1.0f, 1.0f);
            }
            if (w.r >= w.range) it.remove();
        }
    }

    /** Puts out fire and campfires and hardens lava at and just around the wave's footing. */
    private static void quench(Wave w, BlockPos at) {
        ServerLevel level = w.level;
        for (int dy = -1; dy <= 1; dy++) {
            BlockPos q = at.offset(0, dy, 0);
            if (!w.quenched.add(q)) continue;
            BlockState state = level.getBlockState(q);
            if (state.is(BlockTags.FIRE)) {
                level.removeBlock(q, false);
                sound(level, Vec3.atCenterOf(q), SoundEvents.FIRE_EXTINGUISH, 0.6f, 1.2f);
            } else if (state.getBlock() instanceof CampfireBlock && state.getValue(CampfireBlock.LIT)) {
                level.setBlockAndUpdate(q, state.setValue(CampfireBlock.LIT, false));
                sound(level, Vec3.atCenterOf(q), SoundEvents.FIRE_EXTINGUISH, 0.6f, 1.0f);
            } else if (state.getFluidState().is(FluidTags.LAVA)) {
                level.setBlockAndUpdate(
                        q,
                        state.getFluidState().isSource()
                                ? Blocks.OBSIDIAN.defaultBlockState()
                                : Blocks.COBBLESTONE.defaultBlockState());
                Vec3 c = Vec3.atCenterOf(q);
                level.sendParticles(ParticleTypes.LARGE_SMOKE, c.x, c.y + 0.5, c.z, 4, 0.3, 0.1, 0.3, 0.02);
                sound(level, c, SoundEvents.LAVA_EXTINGUISH, 0.8f, 1.0f);
            }
        }
    }

    // ---------------------------------------------------------------- Ball Lightning

    static final double ORB_SPEED = .104, ORB_ZAP = 5;
    static final int ORB_TICKS = 160, ORB_TARGETS = 3;
    private static final int ORB_ZAP_RATE = 2, ORB_ZAP_PERIOD = 25;

    static final class Orb {
        final CastContext.Cast cast = CastContext.elemental();
        final ServerPlayer owner;
        final ServerLevel level;
        Vec3 pos, dir;
        int ticks, age;
        final double dmg, zap;
        final int targets;

        Orb(ServerPlayer owner, Vec3 pos, Vec3 dir, int ticks, double dmg, double zap, int targets) {
            this.owner = owner;
            this.level = owner.level();
            this.pos = pos;
            this.dir = dir;
            this.ticks = ticks;
            this.dmg = dmg;
            this.zap = zap;
            this.targets = targets;
        }
    }

    static final List<Orb> ORBS = new ArrayList<>();

    /** A crackling orb drifts slowly along your aim, zapping the nearest monsters around it twice every 25 ticks. */
    static boolean ballLightning(ServerLevel level, ServerPlayer p, double dmg) {
        Vec3 look = p.getLookAngle();
        ORBS.add(new Orb(
                p,
                p.getEyePosition().add(look.scale(2.4)),
                look,
                SpellUpgrades.scaleInt(Spell.BALL_LIGHTNING, DURATION, ORB_TICKS),
                dmg,
                SpellUpgrades.scale(Spell.BALL_LIGHTNING, AREA, ORB_ZAP),
                SpellUpgrades.add(Spell.BALL_LIGHTNING, COUNT, ORB_TARGETS)));
        sound(level, p.getEyePosition(), SoundEvents.BEACON_POWER_SELECT, .8f, 1.8f);
        sound(level, p.getEyePosition(), SoundEvents.FIRECHARGE_USE, .5f, 2f);
        return true;
    }

    static void tickOrbs() {
        for (Iterator<Orb> it = ORBS.iterator(); it.hasNext(); ) {
            var o = it.next();
            if (o.owner.isRemoved() || o.owner.level() != o.level || --o.ticks < 0) {
                if (!o.owner.isRemoved() && SpellUpgrades.perk(o.owner, Spell.BALL_LIGHTNING, "Thunderclap")) {
                    for (var e : Perks.nearestMonsters(o.owner, null, o.pos, 4, 64))
                        Spells.hit(o.owner, e, o.dmg * 3, Spell.BALL_LIGHTNING, o.cast);
                    o.level.sendParticles(ParticleTypes.EXPLOSION, o.pos.x, o.pos.y, o.pos.z, 1, 0, 0, 0, 0);
                    o.level.sendParticles(
                            ParticleTypes.ELECTRIC_SPARK, o.pos.x, o.pos.y, o.pos.z, 40, 1.2, 1.2, 1.2, .3);
                    sound(o.level, o.pos, SoundEvents.LIGHTNING_BOLT_IMPACT, 1f, 1.4f);
                } else
                    o.level.sendParticles(ParticleTypes.ELECTRIC_SPARK, o.pos.x, o.pos.y, o.pos.z, 12, .3, .3, .3, .1);
                it.remove();
                continue;
            }
            o.age++;
            if (SpellUpgrades.perk(o.owner, Spell.BALL_LIGHTNING, "Homing Orb")) {
                var prey = Perks.nearestMonsters(o.owner, null, o.pos, 12, 1);
                if (!prey.isEmpty())
                    o.dir = o.dir.lerp(chest(prey.getFirst()).subtract(o.pos).normalize(), .1)
                            .normalize();
            }
            Vec3 next = o.pos.add(o.dir.scale(ORB_SPEED));
            if (!o.level.isLoaded(BlockPos.containing(next))) {
                it.remove();
                continue;
            }
            o.pos = next;
            if (o.age % 4 == 1) StoryGlow.near(o.level, o.pos, 15, 10);
            if (o.age * ORB_ZAP_RATE / ORB_ZAP_PERIOD > (o.age - 1) * ORB_ZAP_RATE / ORB_ZAP_PERIOD) {
                var prey = Perks.nearestMonsters(o.owner, null, o.pos, o.zap, o.targets);
                for (var e : prey) {
                    zigzag(o.level, o.pos, chest(e));
                    Spells.hit(o.owner, e, o.dmg, Spell.BALL_LIGHTNING, o.cast);
                    if (SpellUpgrades.perk(o.owner, Spell.BALL_LIGHTNING, "Stunning Arc")) Perks.root(e, o.owner, 20);
                    if (SpellUpgrades.perk(o.owner, Spell.BALL_LIGHTNING, "Mana Spark")) Perks.mana(o.owner, 1);
                }
                if (!prey.isEmpty()) sound(o.level, o.pos, SoundEvents.LIGHTNING_BOLT_IMPACT, .35f, 2f);
            }
            var random = o.level.getRandom();
            for (int k = 0; k < 6; k++) {
                double a = random.nextDouble() * Math.PI * 2, b = random.nextDouble() * Math.PI - Math.PI / 2;
                o.level.sendParticles(
                        new DustParticleOptions(0x9FD8FF, 1.1f),
                        o.pos.x + Math.cos(a) * Math.cos(b) * .45,
                        o.pos.y + Math.sin(b) * .45,
                        o.pos.z + Math.sin(a) * Math.cos(b) * .45,
                        1,
                        0,
                        0,
                        0,
                        0);
            }
            o.level.sendParticles(ParticleTypes.END_ROD, o.pos.x, o.pos.y, o.pos.z, 1, .05, .05, .05, 0);
            o.level.sendParticles(ParticleTypes.ELECTRIC_SPARK, o.pos.x, o.pos.y, o.pos.z, 3, .35, .35, .35, .05);
            if (o.age % 12 == 0) sound(o.level, o.pos, SoundEvents.BEEHIVE_WORK, .5f, 2f);
        }
    }

    /** A jagged bolt of light between two points. */
    static void zigzag(ServerLevel level, Vec3 a, Vec3 b) {
        var random = level.getRandom();
        Vec3 last = a;
        int steps = Math.max(2, (int) (a.distanceTo(b) / 1.2));
        for (int i = 1; i <= steps; i++) {
            Vec3 at = a.lerp(b, (double) i / steps);
            if (i < steps)
                at = at.add(
                        (random.nextDouble() - .5) * .6,
                        (random.nextDouble() - .5) * .6,
                        (random.nextDouble() - .5) * .6);
            SpellKit.line(level, last, at, new DustParticleOptions(0xD8F0FF, .8f), .25);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 1, 0, 0, 0, 0);
            last = at;
        }
    }

    // ---------------------------------------------------------------- Cyclone

    static final double GALE_SPEED = .11,
            GALE_RADIUS = 1.8; // owner, 2026-11-29: half as fast, holding monsters longer (was .22)
    static final int GALE_TICKS = 100; // owner, 2026-11-29: 5 s (was 4 s; 6 s read 1.36)

    static final class Gale {
        final CastContext.Cast cast = CastContext.elemental();
        final ServerPlayer owner;
        final ServerLevel level;
        Vec3 pos, dir;
        int ticks, age;
        final double dmg, radius;
        final Map<LivingEntity, Long> cut = new HashMap<>();
        final Set<LivingEntity> held = new HashSet<>();

        Gale(ServerPlayer owner, Vec3 pos, Vec3 dir, int ticks, double dmg, double radius) {
            this.owner = owner;
            this.level = owner.level();
            this.pos = pos;
            this.dir = dir;
            this.ticks = ticks;
            this.dmg = dmg;
            this.radius = radius;
        }
    }

    static final List<Gale> GALES = new ArrayList<>();

    /** A whirlwind spins away along the ground, catching monsters, lifting and cutting them, then flinging them out. */
    static boolean cyclone(ServerLevel level, ServerPlayer p, double dmg) {
        Vec3 dir = flat(p.getLookAngle());
        int ticks = SpellUpgrades.scaleInt(Spell.CYCLONE, DURATION, GALE_TICKS);
        double radius = SpellUpgrades.scale(Spell.CYCLONE, AREA, GALE_RADIUS);
        boolean twin = SpellUpgrades.perk(p, Spell.CYCLONE, "Twin Cyclones");
        for (double turn : twin ? new double[] {-.22, .22} : new double[] {0}) {
            Vec3 d = dir.yRot((float) turn);
            Vec3 at = SpellKit.floor(level, p.position().add(d.scale(2)).add(0, .5, 0), 4);
            GALES.add(new Gale(p, at, d, ticks, dmg, radius));
        }
        sound(level, p.position(), SoundEvents.ELYTRA_FLYING, .6f, 1.6f);
        sound(level, p.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 1f, .7f);
        return true;
    }

    static void tickGales() {
        long now = Scheduler.now();
        for (Iterator<Gale> it = GALES.iterator(); it.hasNext(); ) {
            var g = it.next();
            var p = g.owner;
            if (p.isRemoved() || p.level() != g.level || --g.ticks < 0) {
                for (var e : g.held)
                    if (e.isAlive()) throwFrom(e, g.pos, 2.0, 1.1); // twice as hard (owner, 2026-11-22)
                g.level.sendParticles(ParticleTypes.CLOUD, g.pos.x, g.pos.y + 1, g.pos.z, 20, .6, .8, .6, .08);
                it.remove();
                continue;
            }
            g.age++;
            if (SpellUpgrades.perk(p, Spell.CYCLONE, "Steering Wind"))
                g.dir = g.dir.lerp(flat(p.getLookAngle()), .12).normalize();
            Vec3 next = g.pos.add(g.dir.scale(GALE_SPEED));
            Vec3 ground = SpellKit.floor(g.level, next.add(0, 1, 0), 3);
            boolean wall = g.level
                            .clip(new ClipContext(
                                    g.pos.add(0, .6, 0),
                                    next.add(0, .6, 0),
                                    ClipContext.Block.COLLIDER,
                                    ClipContext.Fluid.NONE,
                                    p))
                            .getType()
                    != HitResult.Type.MISS;
            if (!wall && Math.abs(ground.y - g.pos.y) <= 1.1) g.pos = ground;
            boolean fire = SpellUpgrades.perk(p, Spell.CYCLONE, "Firestorm");
            g.held.removeIf(e -> !e.isAlive());
            for (var e : g.level.getEntitiesOfClass(
                    LivingEntity.class,
                    new AABB(g.pos, g.pos).inflate(g.radius, 0, g.radius).expandTowards(0, 3.2, 0),
                    e -> monster(p, e))) {
                double dx = e.getX() - g.pos.x, dz = e.getZ() - g.pos.z, d = Math.sqrt(dx * dx + dz * dz);
                if (d > g.radius + e.getBbWidth() / 2) continue;
                g.held.add(e);
                if (SpellUpgrades.perk(p, Spell.CYCLONE, "Dust Devil"))
                    e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 30, 0, false, true, true), p);
                if (!mighty(e)) {
                    // Round and in toward the funnel's heart, and up to about two blocks.
                    Vec3 in = d < 1e-3 ? Vec3.ZERO : new Vec3(-dx / d, 0, -dz / d);
                    Vec3 round = new Vec3(-in.z, 0, in.x);
                    double lift = e.getY() < g.pos.y + 2.2 ? .16 : -.02;
                    push(
                            e,
                            round.scale(.32)
                                    .add(in.scale(.12 * Math.min(1, d)))
                                    .add(g.dir.scale(GALE_SPEED))
                                    .add(0, lift, 0));
                    e.resetFallDistance();
                }
                if (now - g.cut.getOrDefault(e, -1000L) < 10) continue;
                g.cut.put(e, now);
                Spells.hit(p, e, g.dmg, Spell.CYCLONE, g.cast);
                if (fire) e.igniteForSeconds(3);
                g.level.sendParticles(ParticleTypes.SWEEP_ATTACK, e.getX(), chest(e).y, e.getZ(), 1, 0, 0, 0, 0);
            }
            // The funnel: two arms wound round a column, wider as it rises.
            for (int arm = 0; arm < 2; arm++)
                for (int k = 0; k < 12; k++) {
                    double h = k * .28, r = .25 + h * .32 * g.radius / GALE_RADIUS;
                    double a = g.age * .55 + k * .7 + arm * Math.PI;
                    g.level.sendParticles(
                            new DustParticleOptions(k % 3 == 0 ? 0xB8C8D8 : 0xEEF6FF, 1.3f),
                            g.pos.x + Math.cos(a) * r,
                            g.pos.y + .1 + h,
                            g.pos.z + Math.sin(a) * r,
                            1,
                            0,
                            0,
                            0,
                            0);
                }
            if (g.age % 3 == 0)
                g.level.sendParticles(ParticleTypes.CLOUD, g.pos.x, g.pos.y + .15, g.pos.z, 2, .4, .05, .4, .02);
            if (fire && g.age % 2 == 0)
                g.level.sendParticles(ParticleTypes.FLAME, g.pos.x, g.pos.y + 1, g.pos.z, 3, .4, .8, .4, .02);
            if (g.age % 12 == 0) sound(g.level, g.pos, SoundEvents.PLAYER_ATTACK_SWEEP, .5f, 1.4f);
        }
    }

    // ---------------------------------------------------------------- Tempest

    static final double TEMPEST_RADIUS = 20;
    static final int TEMPEST_TICKS = 300, TEMPEST_BOLTS = 3;

    static final class Tempest {
        final CastContext.Cast cast = CastContext.elemental();
        final ServerPlayer owner;
        final ServerLevel level;
        final double dmg, radius;
        final int bolts;
        final boolean chain, charged, clap;
        int ticks, age;

        Tempest(
                ServerPlayer owner,
                double dmg,
                double radius,
                int bolts,
                int ticks,
                boolean chain,
                boolean charged,
                boolean clap) {
            this.owner = owner;
            this.level = owner.level();
            this.dmg = dmg;
            this.radius = radius;
            this.bolts = bolts;
            this.ticks = ticks;
            this.chain = chain;
            this.charged = charged;
            this.clap = clap;
        }
    }

    static final List<Tempest> TEMPESTS = new ArrayList<>();

    /** A storm gathers over you: each second lightning strikes the monsters nearest you. */
    static boolean tempest(ServerLevel level, ServerPlayer p, double dmg) {
        TEMPESTS.removeIf(t -> t.owner == p);
        TEMPESTS.add(new Tempest(
                p,
                dmg,
                SpellUpgrades.scale(Spell.TEMPEST, AREA, TEMPEST_RADIUS),
                SpellUpgrades.add(Spell.TEMPEST, COUNT, TEMPEST_BOLTS),
                SpellUpgrades.scaleInt(Spell.TEMPEST, DURATION, TEMPEST_TICKS),
                SpellUpgrades.perk(p, Spell.TEMPEST, "Chain Bolts"),
                SpellUpgrades.perk(p, Spell.TEMPEST, "Charged Air"),
                SpellUpgrades.perk(p, Spell.TEMPEST, "Battering Winds")));
        if (SpellUpgrades.perk(p, Spell.TEMPEST, "Storm Ward"))
            p.addEffect(new MobEffectInstance(
                    MobEffects.RESISTANCE,
                    SpellUpgrades.scaleInt(Spell.TEMPEST, DURATION, TEMPEST_TICKS),
                    0,
                    false,
                    false,
                    true));
        atFeet(p, new DustParticleOptions(0xB8C4FF, 1.3f), ParticleTypes.ELECTRIC_SPARK, 30);
        sound(level, p.position(), SoundEvents.TRIDENT_THUNDER.value(), 1.2f, 1f);
        return true;
    }

    static void tickTempests() {
        for (Iterator<Tempest> it = TEMPESTS.iterator(); it.hasNext(); ) {
            var t = it.next();
            var p = t.owner;
            if (p.isRemoved() || !p.isAlive() || p.level() != t.level || --t.ticks < 0) {
                it.remove();
                continue;
            }
            t.age++;
            var random = t.level.getRandom();
            // A dark roof of cloud turning over you.
            if (t.age % 2 == 0)
                for (int k = 0; k < 8; k++) {
                    double a = random.nextDouble() * Math.PI * 2, r = 1.5 + random.nextDouble() * 6;
                    t.level.sendParticles(
                            ParticleTypes.LARGE_SMOKE,
                            p.getX() + Math.cos(a) * r,
                            p.getY() + 9 + random.nextDouble(),
                            p.getZ() + Math.sin(a) * r,
                            1,
                            .3,
                            .1,
                            .3,
                            .005);
                }
            if (t.age % 5 == 0)
                t.level.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.getX(), p.getY() + 9, p.getZ(), 6, 3, .3, 3, .1);
            if (t.age % 20 != 1) continue;
            for (var e : Perks.nearestMonsters(p, null, p.position(), t.radius, t.bolts)) {
                tempestBolt(t, e, t.dmg);
                if (t.chain)
                    for (var next : Perks.nearestMonsters(p, e, e.position(), 5, 1)) {
                        SpellKit.line(t.level, chest(e), chest(next), ParticleTypes.ELECTRIC_SPARK, .3);
                        Spells.hit(p, next, t.dmg / 2, Spell.TEMPEST, t.cast);
                    }
            }
        }
    }

    private static void tempestBolt(Tempest t, LivingEntity e, double dmg) {
        var tempestBolt = EntityTypes.LIGHTNING_BOLT.create(t.level, EntitySpawnReason.TRIGGERED);
        if (tempestBolt != null) {
            tempestBolt.setVisualOnly(true); // the light and the thunder; the harm is the spell's own
            tempestBolt.setPos(e.getX(), e.getY(), e.getZ());
            t.level.addFreshEntity(tempestBolt);
        }
        Spells.hit(t.owner, e, dmg, Spell.TEMPEST, t.cast);
        e.igniteForSeconds(3);
        if (t.clap) e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 3), t.owner);
        if (t.charged) Perks.mana(t.owner, 2);
    }

    // ---------------------------------------------------------------- Thunderpeal, Stormcloud, Tidal Wave (owner,
    // 2026-12-11)

    static final double CLAP_RADIUS = 4.5;

    /** A peal of thunder round you: every monster near is struck, thrown back and dazed. */
    static boolean thunderpeal(ServerLevel level, ServerPlayer p, double dmg) {
        Spell s = Spell.THUNDERPEAL;
        double r = SpellUpgrades.scale(s, SpellUpgrades.Stat.AREA, CLAP_RADIUS);
        int dazed = SpellUpgrades.scaleInt(s, SpellUpgrades.Stat.DURATION, 40);
        boolean charge = SpellUpgrades.perk(p, s, "Static Charge"),
                rolling = SpellUpgrades.perk(p, s, "Rolling Thunder");
        var cast = CastContext.current();
        List<LivingEntity> struck = Perks.nearestMonsters(p, null, p.position(), r, 32);
        for (LivingEntity e : struck) {
            Spells.hit(p, e, dmg, s);
            SpellKit.throwFrom(e, p.position(), 1.1, .35);
            SpellKit.daze(e, p, dazed);
            if (charge)
                Scheduler.later(20, () -> {
                    if (e.isAlive()) Spells.hit(p, e, dmg * .5, s, cast);
                });
        }
        clap(p, level, p.position(), r, struck);
        if (rolling)
            Scheduler.later(20, () -> {
                if (!p.isAlive()) return;
                List<LivingEntity> again = Perks.nearestMonsters(p, null, p.position(), r, 32);
                for (LivingEntity e : again) Spells.hit(p, e, dmg * .5, s, cast);
                clap(p, level, p.position(), r, again);
            });
        if (SpellUpgrades.perk(p, s, "Thunder Ward")) p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 80, 0));
        if (SpellUpgrades.perk(p, s, "Shock Step")) p.addEffect(new MobEffectInstance(MobEffects.SPEED, 60, 1));
        return true;
    }

    /**
     * The peal made visible (owner, 2026-12-11: "I hear thunder, I don't see it"): two rings of sound race out over
     * the ground from your feet, a crown of standing arcs crackles up where the first ring stops, and a jagged arc
     * leaps from the wave front into every monster struck.
     */
    private static void clap(ServerPlayer p, ServerLevel level, Vec3 at, double r, List<LivingEntity> struck) {
        // The burst at the caster's body goes to everyone else: in his own view it would fill the screen.
        for (ServerPlayer viewer : level.players())
            if (viewer != p)
                level.sendParticles(viewer, ParticleTypes.EXPLOSION, false, false, at.x, at.y + 1, at.z, 1, 0, 0, 0, 0);
        Quaternionf flat = new Quaternionf().rotationX((float) (-Math.PI / 2));
        for (int ring = 0; ring < 2; ring++) {
            int delay = ring * 4;
            float reach = (float) (r * (ring == 0 ? 2.1 : 1.6));
            Scheduler.later(delay, () -> {
                var wave = effectItem(level, at.add(0, .08 + delay * .01, 0), Items.AMETHYST_SHARD, "thunderpeal_wave");
                if (wave == null) return;
                poseItem(wave, flat, 1.2f, 1.2f, .02f);
                for (int i = 1; i <= 7; i++) {
                    float grow = 1.2f + (reach - 1.2f) * (1 - (1 - i / 7f) * (1 - i / 7f));
                    Scheduler.later(i, () -> {
                        if (wave.isRemoved()) return;
                        wave.setTransformation(new Transformation(
                                new Vector3f(), flat, new Vector3f(grow, grow, .02f), new Quaternionf()));
                        wave.setTransformationInterpolationDelay(0);
                        wave.setTransformationInterpolationDuration(1);
                    });
                }
                dropLater(wave, 10);
            });
        }
        // The crown: eight arcs standing round the edge, each flickering on its own.
        var rng = level.getRandom();
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4 + rng.nextDouble() * .3;
            Vec3 foot = at.add(Math.cos(a) * r, 0, Math.sin(a) * r);
            Scheduler.later(5, () -> {
                var arc = effectItem(level, foot, Items.AMETHYST_SHARD, "thunderpeal_arc");
                if (arc == null) return;
                poseFromBase(arc, new Quaternionf(), 2.4f, 3.4f, 1);
                for (int k = 0; k < 6; k++) {
                    int tick = k;
                    Scheduler.later(tick, () -> {
                        if (arc.isRemoved()) return;
                        float h = 2.2f + (float) rng.nextDouble() * 1.6f - tick * .2f;
                        poseFromBase(
                                arc,
                                new Quaternionf().rotationY((float) (rng.nextDouble() * Math.PI * 2)),
                                h * .9f,
                                h,
                                0);
                    });
                }
                dropLater(arc, 6);
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, foot.x, foot.y + 1.2, foot.z, 8, .25, .9, .25, .08);
            });
        }
        // An arc leaps from the wave front into each monster.
        for (LivingEntity e : struck) {
            Vec3 toward = e.position().subtract(at).multiply(1, 0, 1);
            if (toward.lengthSqr() < 1e-4) continue;
            Vec3 from = at.add(toward.normalize().scale(Math.min(2.5, toward.length() * .5)))
                    .add(0, .2, 0);
            var leap = effectItem(level, from, Items.AMETHYST_SHARD, "thunderpeal_arc");
            span(leap, from, chest(e), (float) from.distanceTo(chest(e)) * .55f, 0);
            for (int k = 0; k < 4; k++) {
                int tick = k;
                Scheduler.later(tick, () -> {
                    if (leap != null && !leap.isRemoved() && e.isAlive())
                        span(leap, from, chest(e), (float) from.distanceTo(chest(e)) * (.55f - tick * .1f), (float)
                                (rng.nextDouble() * Math.PI * 2));
                });
            }
            dropLater(leap, 4);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, chest(e).x, chest(e).y, chest(e).z, 14, .3, .4, .3, .2);
        }
        level.sendParticles(ParticleTypes.END_ROD, at.x, at.y + .3, at.z, 40, r * .5, .1, r * .5, .12);
        SpellKit.sound(level, at, SoundEvents.LIGHTNING_BOLT_THUNDER, .8f, 1.7f);
        SpellKit.sound(level, at, SoundEvents.LIGHTNING_BOLT_IMPACT, 1f, .8f);
    }

    static final List<Stormcloud> CLOUDS = new ArrayList<>();

    /** A storm cloud over one creature, striking it every second; when it dies the cloud moves on (once). */
    static final class Stormcloud {
        final ServerPlayer owner;
        final ServerLevel level;
        final CastContext.Cast cast = CastContext.current();
        final double dmg;
        final int life, every;
        final boolean soak, fork, wander;
        /** The storm head: three dark puffs that churn over the target (owner, 2026-12-11: a thunder cloud is dark). */
        final List<Display.ItemDisplay> heads = new ArrayList<>();

        LivingEntity target;
        int age, jumps;

        void drop() {
            heads.forEach(SpellKit::drop);
            heads.clear();
        }

        Stormcloud(ServerPlayer owner, LivingEntity target, double dmg) {
            this.owner = owner;
            this.level = owner.level();
            this.target = target;
            this.dmg = dmg;
            life = SpellUpgrades.scaleInt(Spell.STORMCLOUD, SpellUpgrades.Stat.DURATION, 160);
            every = SpellUpgrades.perk(owner, Spell.STORMCLOUD, "Downpour") ? 15 : 20;
            soak = SpellUpgrades.perk(owner, Spell.STORMCLOUD, "Soaking Rain");
            fork = SpellUpgrades.perk(owner, Spell.STORMCLOUD, "Forked Bolts");
            wander = SpellUpgrades.perk(owner, Spell.STORMCLOUD, "Wandering Storm");
        }
    }

    static boolean stormcloud(ServerLevel level, ServerPlayer p, double dmg) {
        LivingEntity t = lookTarget(p, SpellUpgrades.scale(Spell.STORMCLOUD, SpellUpgrades.Stat.REACH, 24));
        if (t == null) {
            SpellKit.say(p, "Look at a creature to call the cloud over it");
            return false;
        }
        var cloud = new Stormcloud(p, t, dmg);
        Vec3 top = cloudTop(t);
        for (int i = 0; i < 5; i++) cloud.heads.add(effectItem(level, top, Items.AMETHYST_SHARD, "stormcloud_head"));
        CLOUDS.add(cloud);
        SpellKit.sound(level, t.position(), SoundEvents.LIGHTNING_BOLT_THUNDER, .5f, 1.3f);
        return true;
    }

    static void tickClouds() {
        for (Iterator<Stormcloud> it = CLOUDS.iterator(); it.hasNext(); ) {
            Stormcloud c = it.next();
            c.age++;
            if (!c.owner.isAlive() || c.age > c.life) {
                c.drop();
                it.remove();
                continue;
            }
            if (!c.target.isAlive() || c.target.isRemoved() || c.target.level() != c.level) {
                LivingEntity next = c.wander || c.jumps == 0
                        ? Perks.nearestMonsters(c.owner, c.target, c.target.position(), 8, 1).stream()
                                .findFirst()
                                .orElse(null)
                        : null;
                if (next == null) {
                    c.drop();
                    it.remove();
                    continue;
                }
                c.target = next;
                c.jumps++;
            }
            Vec3 top = cloudTop(c.target);
            // The head swells in over its first half second, then churns: each puff turns its own way.
            float grow = Math.min(1, c.age / 10f);
            for (int i = 0; i < c.heads.size(); i++) {
                var head = c.heads.get(i);
                if (head == null) continue;
                double a = i * Math.PI * 2 / 4 + c.age * .03, out = i == 0 ? 0 : 1.6;
                head.setPos(
                        top.x + Math.cos(a) * out * grow,
                        top.y + (i == 0 ? .5 : (i % 2) * .3),
                        top.z + Math.sin(a) * out * grow);
                float w = (i == 0 ? 3.6f : 2.4f + (i % 3) * .5f) * grow;
                poseItem(
                        head,
                        new Quaternionf().rotationY(c.age * (.02f + i * .015f) * (i % 2 == 0 ? 1 : -1)),
                        w,
                        w * .8f,
                        w);
            }
            if (c.age % 2 == 0) {
                c.level.sendParticles(ParticleTypes.FALLING_WATER, top.x, top.y - .9, top.z, 6, 1.3, 0, 1.3, 0);
                c.level.sendParticles(ParticleTypes.LARGE_SMOKE, top.x, top.y + .3, top.z, 2, 1.4, .2, 1.4, .005);
            }
            if (c.age % c.every != 0) continue;
            Spells.hit(c.owner, c.target, c.dmg, Spell.STORMCLOUD, c.cast);
            strikeFromCloud(c.level, top, c.target);
            SpellKit.sound(c.level, top, SoundEvents.LIGHTNING_BOLT_IMPACT, .6f, 1.4f);
            if (c.soak && c.target.isAlive())
                c.target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 30, 0), c.owner);
            if (c.fork)
                for (LivingEntity n : Perks.nearestMonsters(c.owner, c.target, c.target.position(), 4, 1)) {
                    Spells.hit(c.owner, n, c.dmg * .5, Spell.STORMCLOUD, c.cast);
                    strikeFromCloud(c.level, top, n);
                }
        }
    }

    private static Vec3 cloudTop(LivingEntity target) {
        return target.position().add(0, target.getBbHeight() + 3.2, 0);
    }

    /** The cloud's own forked bolt, white-hot to the feet, flickering three ticks, with a flash where it lands. */
    private static void strikeFromCloud(ServerLevel level, Vec3 top, LivingEntity e) {
        Vec3 from = top.add(0, -.8, 0), to = e.position();
        var bolt = effectItem(level, from, Items.AMETHYST_SHARD, "stormcloud_bolt");
        var rng = level.getRandom();
        span(bolt, from, to, (float) from.distanceTo(to), 0);
        for (int k = 0; k < 6; k++) {
            int tick = k;
            Scheduler.later(tick, () -> {
                if (bolt != null && !bolt.isRemoved())
                    span(bolt, from, to, (float) from.distanceTo(to) * (tick % 2 == 0 ? 1f : .8f), (float)
                            (rng.nextDouble() * Math.PI * 2));
            });
        }
        dropLater(bolt, 6);
        level.sendParticles(ParticleTypes.END_ROD, to.x, to.y + .2, to.z, 18, .3, .1, .3, .15);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, to.x, to.y + .5, to.z, 16, .4, .5, .4, .2);
    }

    static final List<Tide> TIDES = new ArrayList<>();
    static final double TIDE_SPEED = .55;

    /** A wall of water rolling along the ground, striking each creature once and sweeping it along. */
    static final class Tide {
        final ServerPlayer owner;
        final ServerLevel level;
        final CastContext.Cast cast;
        final Vec3 dir, along;
        final double dmg, halfWidth;
        final int life;
        final boolean surf, undertow, lost;
        final Set<LivingEntity> struck = new HashSet<>(), carried = new HashSet<>();
        Vec3 pos;
        int age;

        Tide(ServerPlayer owner, Vec3 start, Vec3 dir, double dmg, CastContext.Cast cast) {
            this.owner = owner;
            this.level = owner.level();
            this.cast = cast;
            this.pos = start;
            this.dir = dir;
            this.along = new Vec3(-dir.z, 0, dir.x);
            this.dmg = dmg;
            halfWidth = SpellUpgrades.scale(Spell.TIDAL_WAVE, SpellUpgrades.Stat.AREA, 3.5);
            life = (int) (SpellUpgrades.scale(Spell.TIDAL_WAVE, SpellUpgrades.Stat.REACH, 16) / TIDE_SPEED);
            surf = SpellUpgrades.perk(owner, Spell.TIDAL_WAVE, "Crashing Surf");
            undertow = SpellUpgrades.perk(owner, Spell.TIDAL_WAVE, "Riptide");
            lost = SpellUpgrades.perk(owner, Spell.TIDAL_WAVE, "Lost at Sea");
        }

        void end() {
            if (surf) {
                for (LivingEntity e : Perks.nearestMonsters(owner, null, pos, 3, 16))
                    Spells.hit(owner, e, dmg * .5, Spell.TIDAL_WAVE, cast);
                level.sendParticles(ParticleTypes.SPLASH, pos.x, pos.y + .5, pos.z, 120, 1.5, .5, 1.5, .4);
            }
            if (undertow)
                for (LivingEntity e : carried)
                    if (e.isAlive()) e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 2), owner);
        }
    }

    static boolean tidalWave(ServerLevel level, ServerPlayer p, double dmg) {
        Vec3 look = p.getLookAngle();
        Vec3 dir = new Vec3(look.x, 0, look.z);
        if (dir.lengthSqr() < 1e-4) {
            SpellKit.say(p, "Look ahead, not straight up or down, to send the wave");
            return false;
        }
        dir = dir.normalize();
        Vec3 start = p.position().add(dir.scale(1.5));
        var cast = CastContext.current();
        TIDES.add(new Tide(p, start, dir, dmg, cast));
        if (SpellUpgrades.perk(p, Spell.TIDAL_WAVE, "Tidecaller")) {
            // Built now, while the cast's upgrades can still be read; it sets off a second later.
            var second = new Tide(p, start, dir, dmg * .5, cast);
            Scheduler.later(20, () -> {
                if (p.isAlive()) TIDES.add(second);
            });
        }
        SpellKit.sound(level, start, SoundEvents.GENERIC_SPLASH, 1.5f, .5f);
        return true;
    }

    static void tickTides() {
        for (Iterator<Tide> it = TIDES.iterator(); it.hasNext(); ) {
            Tide t = it.next();
            t.age++;
            Vec3 next = t.pos.add(t.dir.scale(TIDE_SPEED));
            BlockPos ahead = BlockPos.containing(next.add(0, .6, 0));
            boolean wall = !t.level
                    .getBlockState(ahead)
                    .getCollisionShape(t.level, ahead)
                    .isEmpty();
            if (t.age > t.life || wall || !t.owner.isAlive()) {
                t.end();
                it.remove();
                continue;
            }
            t.pos = next;
            for (LivingEntity e : t.level.getEntitiesOfClass(
                    LivingEntity.class,
                    new AABB(t.pos, t.pos).inflate(t.halfWidth + 1, 3, t.halfWidth + 1),
                    e -> Spells.canHitArea(t.owner, e))) {
                Vec3 rel = e.position().subtract(t.pos);
                double side = rel.dot(t.along), fwd = rel.dot(t.dir);
                if (Math.abs(side) > t.halfWidth || fwd < -1.5 || fwd > 1 || Math.abs(rel.y) > 2.5) continue;
                if (t.struck.add(e)) {
                    Spells.hit(t.owner, e, t.dmg, Spell.TIDAL_WAVE, t.cast);
                    e.clearFire();
                    if (t.lost && e instanceof net.minecraft.world.entity.Mob m) m.setTarget(null);
                }
                if (e.isAlive() && !SpellKit.mighty(e)) {
                    SpellKit.push(e, new Vec3(t.dir.x * TIDE_SPEED, .08, t.dir.z * TIDE_SPEED));
                    t.carried.add(e);
                }
            }
            // A standing sheet of spray with a crest thrown high, so it reads as a wall of water, not scattered drops.
            // Held back its first two ticks, while it is still in the caster's face: it strikes there all the same.
            for (double w = -t.halfWidth; t.age > 2 && w <= t.halfWidth; w += .5) {
                Vec3 q = t.pos.add(t.along.scale(w));
                for (double h = .1; h <= 2.1; h += .4)
                    t.level.sendParticles(ParticleTypes.SPLASH, q.x, q.y + h, q.z, 3, .12, .15, .12, .05);
                t.level.sendParticles(ParticleTypes.FALLING_WATER, q.x, q.y + 2.2, q.z, 2, .15, .1, .15, 0);
                t.level.sendParticles(ParticleTypes.SPLASH, q.x, q.y + 2.4, q.z, 4, .15, .05, .15, .15);
            }
            if (t.age % 5 == 1) SpellKit.sound(t.level, t.pos, SoundEvents.GENERIC_SPLASH, .7f, .7f);
        }
    }

    // ---------------------------------------------------------------- Skybreaker (Mythic, SKY_ANVIL)

    private static final List<Skybreaker> SKYBREAKERS = new ArrayList<>();
    private static final DustParticleOptions SKY_BLUE = new DustParticleOptions(0x52C8FF, 1.9f);
    private static final DustParticleOptions SKY_WHITE = new DustParticleOptions(0xECF8FF, 1.6f);

    private static final class Skybreaker {
        final ServerPlayer owner;
        final ServerLevel level;
        final Vec3 ground;
        final CastContext.Cast cast;
        final double dmg, radius;
        final int stormTicks;
        final boolean chain, overcharged, magnetize;
        final Display.ItemDisplay ring, hammer;
        Display.ItemDisplay shock;
        final List<Display.BlockDisplay> slabs = new ArrayList<>();
        final List<Display.ItemDisplay> arcs = new ArrayList<>();
        int age;
        boolean slammed;

        Skybreaker(ServerPlayer owner, Vec3 ground, double dmg) {
            this.owner = owner;
            this.level = owner.level();
            this.ground = ground;
            this.cast = CastContext.current();
            this.dmg = dmg;
            this.radius = SpellUpgrades.scale(Spell.SKY_ANVIL, AREA, 5.5);
            this.stormTicks = Math.max(24, SpellUpgrades.scaleInt(Spell.SKY_ANVIL, DURATION, 50));
            this.chain = SpellUpgrades.perk(owner, Spell.SKY_ANVIL, "Chain Fracture");
            this.overcharged = SpellUpgrades.perk(owner, Spell.SKY_ANVIL, "Overcharged");
            this.magnetize = SpellUpgrades.perk(owner, Spell.SKY_ANVIL, "Magnetize");
            Vec3 sky = ground.add(0, 11.5, 0);
            this.ring = SpellKit.effectItem(level, sky, Items.COPPER_INGOT, "skybreaker_ring");
            this.hammer = SpellKit.effectItem(level, sky.add(0, 1.2, 0), Items.ANVIL, "skybreaker_hammer");
            if (ring != null) SpellKit.poseItem(ring, new Quaternionf().rotationX((float) Math.PI / 2), 0, 0, 0);
            if (hammer != null) SpellKit.poseItem(hammer, new Quaternionf(), 0, 0, 0);
        }

        void drop() {
            SpellKit.drop(ring);
            SpellKit.drop(hammer);
            SpellKit.drop(shock);
            slabs.forEach(SpellKit::drop);
            slabs.clear();
            arcs.forEach(SpellKit::drop);
            arcs.clear();
        }
    }

    static boolean skybreaker(ServerLevel level, ServerPlayer p, double dmg) {
        double reach = SpellUpgrades.scale(Spell.SKY_ANVIL, REACH, 28.0);
        Vec3 aim = SpellKit.groundAim(p, reach);
        if (aim == null) aim = SpellKit.floor(level, SpellKit.aim(level, p, reach), 14);
        if (aim.distanceToSqr(p.position()) < 3.0 * 3.0) {
            aim = SpellKit.floor(
                    level,
                    p.position()
                            .add(p.getLookAngle().multiply(1, 0, 1).normalize().scale(5.5)),
                    8);
        }
        SKYBREAKERS.add(new Skybreaker(p, aim, dmg));
        SpellKit.sound(level, aim.add(0, 10, 0), SoundEvents.BEACON_ACTIVATE, 1.8f, 1.1f);
        SpellKit.sound(level, aim, SoundEvents.LIGHTNING_BOLT_THUNDER, 1.2f, 1.35f);
        SpellKit.atFeet(p, SKY_BLUE, ParticleTypes.ELECTRIC_SPARK, 10);
        return true;
    }

    private static final int SKY_FORGE = 20, SKY_SLAM = 24;

    static void tickSkybreakers() {
        for (Iterator<Skybreaker> it = SKYBREAKERS.iterator(); it.hasNext(); ) {
            Skybreaker sb = it.next();
            sb.age++;
            if (sb.level.players().isEmpty() && !sb.owner.isAlive()) {
                sb.drop();
                it.remove();
                continue;
            }
            if (sb.age <= SKY_FORGE) {
                float p = sb.age / (float) SKY_FORGE;
                if (sb.ring != null) {
                    float rs = 7.4f * Math.min(1f, p * 2.0f);
                    SpellKit.poseItem(
                            sb.ring,
                            new Quaternionf().rotationX((float) Math.PI / 2).rotateZ(sb.age * .12f),
                            rs,
                            rs,
                            1f);
                }
                if (sb.hammer != null) {
                    float hs = 5.4f * Math.min(1f, p * 1.6f);
                    sb.hammer.setPos(sb.ground.x, sb.ground.y + 12.2 + Math.sin(p * Math.PI * .5) * 1.8, sb.ground.z);
                    // Head-down upside-down warhammer tilts back slightly as it charges!
                    var rot = new Quaternionf().rotationY(sb.age * .06f).rotateX((float) Math.PI - p * .32f);
                    SpellKit.poseItem(sb.hammer, rot, hs, hs * 1.35f, hs);
                }
                if (sb.age % 2 == 0) {
                    Bosses.ring(sb.level, sb.ground.add(0, .15, 0), sb.radius, SKY_BLUE, 28);
                    sb.level.sendParticles(
                            ParticleTypes.ELECTRIC_SPARK,
                            true,
                            true,
                            sb.ground.x,
                            sb.ground.y + 11.5,
                            sb.ground.z,
                            10,
                            2.4,
                            .5,
                            2.4,
                            .06);
                }
                if (sb.age % 5 == 0) {
                    var preview = SpellKit.effectItem(sb.level, sb.ground, Items.IRON_INGOT, "skybreaker_arc");
                    if (preview != null) {
                        double a = sb.level.getRandom().nextDouble() * Math.PI * 2;
                        Vec3 top = sb.ground.add(Math.cos(a) * 2.4, 11.5, Math.sin(a) * 2.4);
                        SpellKit.span(
                                preview, sb.ground.add(Math.cos(a) * 1.2, .1, Math.sin(a) * 1.2), top, .65f, sb.age);
                        SpellKit.dropLater(preview, 4);
                    }
                }
            } else if (sb.age < SKY_SLAM) {
                float f = (sb.age - SKY_FORGE) / (float) (SKY_SLAM - SKY_FORGE);
                if (sb.hammer != null) {
                    double y = sb.ground.y + 14.0 * (1 - f * f) + 1.0;
                    sb.hammer.setPos(sb.ground.x, y, sb.ground.z);
                    SpellKit.poseItem(
                            sb.hammer, new Quaternionf().rotationY(.3f).rotateX((float) Math.PI), 5.6f, 7.6f, 5.6f);
                }
            } else if (!sb.slammed) {
                sb.slammed = true;
                slamSkybreaker(sb);
            } else {
                int after = sb.age - SKY_SLAM;
                if (sb.shock != null) {
                    float f = Math.min(1f, after / 8f);
                    float ss = 1.6f + f * (float) (sb.radius * 2.45);
                    SpellKit.poseItem(
                            sb.shock,
                            new Quaternionf().rotationX((float) Math.PI / 2).rotateZ(after * .1f),
                            ss,
                            ss,
                            1f);
                    if (after == 9) {
                        SpellKit.drop(sb.shock);
                        sb.shock = null;
                    }
                }
                if (sb.ring != null && after <= 12) {
                    float rs = Math.max(0f, 1f - after / 12f) * 7.4f;
                    SpellKit.poseItem(
                            sb.ring,
                            new Quaternionf().rotationX((float) Math.PI / 2).rotateZ(sb.age * .14f),
                            rs,
                            rs,
                            1f);
                    if (after == 12) SpellKit.drop(sb.ring);
                }
                if (sb.magnetize) {
                    var pullBox = new AABB(sb.ground, sb.ground).inflate(8.0, 4.0, 8.0);
                    for (LivingEntity e : sb.level.getEntitiesOfClass(
                            LivingEntity.class, pullBox, e -> Spells.canHitArea(sb.owner, e))) {
                        if (SpellKit.mighty(e)) continue;
                        Vec3 in = sb.ground.subtract(e.position()).multiply(1, 0, 1);
                        if (in.lengthSqr() < .5) continue;
                        double keep = 1 - SpellKit.knockResist(e);
                        e.setDeltaMovement(
                                e.getDeltaMovement().add(in.normalize().scale(.06 * keep)));
                        e.needsSync = true;
                    }
                }
                if (after % 12 == 0 && after <= sb.stormTicks) {
                    aftershockBolts(sb);
                }
                if (after % 4 == 0 && after < sb.stormTicks) {
                    sb.level.sendParticles(
                            ParticleTypes.ELECTRIC_SPARK,
                            true,
                            true,
                            sb.ground.x,
                            sb.ground.y + 1.8,
                            sb.ground.z,
                            8,
                            1.5,
                            1.6,
                            1.5,
                            .08);
                }
                // Fade crater slabs and embedded hammer cleanly at the end.
                if (after >= sb.stormTicks) {
                    float fade = Math.max(0f, 1f - (after - sb.stormTicks) / 10f);
                    if (sb.hammer != null)
                        SpellKit.poseItem(
                                sb.hammer,
                                new Quaternionf().rotationY(.3f).rotateX((float) Math.PI - .18f),
                                5.6f * fade,
                                7.6f * fade,
                                5.6f * fade);
                    if (after >= sb.stormTicks + 10) {
                        sb.drop();
                        it.remove();
                    }
                }
            }
        }
    }

    private static void slamSkybreaker(Skybreaker sb) {
        if (sb.hammer != null) {
            sb.hammer.setPos(sb.ground.x, sb.ground.y + 4.4, sb.ground.z);
            // Embedded slightly tilted in the cracked earth!
            SpellKit.poseItem(
                    sb.hammer, new Quaternionf().rotationY(.3f).rotateX((float) Math.PI - .18f), 5.6f, 7.6f, 5.6f);
        }
        sb.shock = SpellKit.effectItem(sb.level, sb.ground.add(0, .25, 0), Items.PACKED_ICE, "skybreaker_shock");
        if (sb.shock != null)
            SpellKit.poseItem(sb.shock, new Quaternionf().rotationX((float) Math.PI / 2), 1.8f, 1.8f, 1f);
        // 8 tilted real block slabs erupting around the crater rim.
        BlockPos below = BlockPos.containing(sb.ground.add(0, -.5, 0));
        BlockState slabState = sb.level.getBlockState(below);
        if (slabState.isAir() || slabState.getCollisionShape(sb.level, below).isEmpty())
            slabState = Blocks.DEEPSLATE.defaultBlockState();
        for (int i = 0; i < 8; i++) {
            double a = i * (Math.PI / 4);
            Vec3 at = sb.ground.add(Math.cos(a) * 3.1, .15, Math.sin(a) * 3.1);
            var slab = SpellKit.effectBlock(sb.level, at, slabState);
            if (slab == null) continue;
            var tilt = new Quaternionf().rotationY((float) -a).rotateZ(-.52f);
            SpellKit.centred(slab, 1.35f, tilt, 2);
            sb.slabs.add(slab);
        }
        // 6 radial ground-crawling lightning arcs shooting outward like tectonic cracks!
        double crackLen = sb.radius * 1.65;
        for (int i = 0; i < 6; i++) {
            double a = i * (Math.PI / 3) + .22;
            Vec3 tip = sb.ground.add(Math.cos(a) * crackLen, .35, Math.sin(a) * crackLen);
            var arc = SpellKit.effectItem(sb.level, sb.ground, Items.IRON_INGOT, "skybreaker_arc");
            if (arc != null) {
                SpellKit.span(arc, sb.ground.add(0, .35, 0), tip, 1.0f, i);
                SpellKit.dropLater(arc, 9);
            }
            for (LivingEntity e : sb.level.getEntitiesOfClass(
                    LivingEntity.class,
                    new AABB(sb.ground, sb.ground).inflate(crackLen + 1, 3, crackLen + 1),
                    e -> Spells.canHitArea(sb.owner, e))) {
                if (SpellKit.distToSegment(e.position(), sb.ground, tip) <= 1.25
                        && e.position().distanceTo(sb.ground) > sb.radius) {
                    Spells.hit(sb.owner, e, sb.dmg * .45, Spell.SKY_ANVIL, sb.cast);
                }
            }
        }
        SpellKit.sound(sb.level, sb.ground, SoundEvents.ANVIL_LAND, 2.0f, .52f);
        SpellKit.sound(sb.level, sb.ground, SoundEvents.LIGHTNING_BOLT_THUNDER, 2.4f, .78f);
        SpellKit.sound(sb.level, sb.ground, SoundEvents.GENERIC_EXPLODE.value(), 1.8f, .72f);
        sb.level.sendParticles(
                ParticleTypes.EXPLOSION_EMITTER,
                true,
                true,
                sb.ground.x,
                sb.ground.y + .6,
                sb.ground.z,
                2,
                .5,
                .2,
                .5,
                0);
        sb.level.sendParticles(
                ParticleTypes.ELECTRIC_SPARK,
                true,
                true,
                sb.ground.x,
                sb.ground.y + .8,
                sb.ground.z,
                85,
                sb.radius * .55,
                .8,
                sb.radius * .55,
                .28);
        sb.level.sendParticles(
                SKY_WHITE, sb.ground.x, sb.ground.y + .6, sb.ground.z, 40, sb.radius * .4, .4, sb.radius * .4, 0);
        for (LivingEntity e : sb.level.getEntitiesOfClass(
                LivingEntity.class,
                new AABB(sb.ground, sb.ground).inflate(sb.radius, 4, sb.radius),
                e -> Spells.canHitArea(sb.owner, e))) {
            Spells.hit(sb.owner, e, sb.dmg, Spell.SKY_ANVIL, sb.cast);
            if (sb.overcharged) {
                e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 1, false, true, true), sb.owner);
                e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0, false, true, true), sb.owner);
            }
            SpellKit.throwFrom(e, sb.ground, .95, .62);
        }
    }

    private static void aftershockBolts(Skybreaker sb) {
        double reach = sb.radius + 1.8;
        var foes = sb.level.getEntitiesOfClass(
                LivingEntity.class,
                new AABB(sb.ground, sb.ground).inflate(reach, 6, reach),
                e -> Spells.canHitArea(sb.owner, e));
        if (foes.isEmpty()) return;
        int hits = Math.min(3, foes.size());
        Set<LivingEntity> struck = new HashSet<>();
        for (int i = 0; i < hits; i++) {
            LivingEntity t = foes.get(i);
            struck.add(t);
            dropSkyBolt(sb, t);
            if (sb.chain) {
                var nearby = sb.level.getEntitiesOfClass(
                        LivingEntity.class,
                        t.getBoundingBox().inflate(5.5),
                        e -> Spells.canHitArea(sb.owner, e) && !struck.contains(e));
                for (int j = 0; j < Math.min(2, nearby.size()); j++) {
                    LivingEntity next = nearby.get(j);
                    struck.add(next);
                    var link = SpellKit.effectItem(sb.level, t.position(), Items.IRON_INGOT, "skybreaker_arc");
                    if (link != null) {
                        SpellKit.span(link, SpellKit.chest(t), SpellKit.chest(next), .65f, j);
                        SpellKit.dropLater(link, 5);
                    }
                    Spells.hit(sb.owner, next, sb.dmg * .18, Spell.SKY_ANVIL, sb.cast);
                }
            }
        }
        SpellKit.sound(sb.level, sb.ground, SoundEvents.LIGHTNING_BOLT_IMPACT, 1.3f, 1.15f);
    }

    private static void dropSkyBolt(Skybreaker sb, LivingEntity t) {
        Vec3 foot = t.position();
        Vec3 top = foot.add(0, 14, 0);
        var bolt = SpellKit.effectItem(sb.level, foot, Items.IRON_INGOT, "skybreaker_arc");
        if (bolt != null) {
            SpellKit.span(bolt, foot, top, .85f, sb.age);
            SpellKit.dropLater(bolt, 5);
        }
        sb.level.sendParticles(
                ParticleTypes.ELECTRIC_SPARK, true, true, foot.x, foot.y + 1.0, foot.z, 18, .4, .7, .4, .18);
        Spells.hit(sb.owner, t, sb.dmg * .24, Spell.SKY_ANVIL, sb.cast);
    }
}
