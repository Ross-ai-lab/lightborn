package lightborn;

import static lightborn.BossAbilities.area;
import static lightborn.BossAbilities.hit;
import static lightborn.BossAbilities.later;
import static lightborn.BossAbilities.sound;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * The Tidebell (2026-12-12), roamer of beaches, shores, rivers and islands. Every move is drawn on the ground first:
 * a cyan ring shows how far its tide waves will roll (jump them), violet circles show where its stinging orbs will
 * fall, and four cyan lines show where its tentacles will lash and drag you in.
 */
final class TidebellMoves {
    private TidebellMoves() {}

    private static final DustParticleOptions TIDE = new DustParticleOptions(0x5FE8FF, 1.6f);
    private static final DustParticleOptions STING = new DustParticleOptions(0xC88CFF, 1.5f);
    static final double PULSE_RANGE = 11, ORB_RADIUS = 2, LASH_RANGE = 12, LASH_WIDTH = 1.3;
    static final double[] LASH_FAN = {-.5, -.17, .17, .5};

    static void cast(int move, ServerLevel level, Mob boss, ServerPlayer target) {
        switch (move) {
            case 0 -> pulse(level, boss);
            case 1 -> rain(level, boss, target);
            default -> lash(level, boss, target);
        }
    }

    private static Vec3 direction(Mob boss, ServerPlayer target) {
        Vec3 delta = target.position().subtract(boss.position()).multiply(1, 0, 1);
        return delta.lengthSqr() < .01 ? boss.getLookAngle().multiply(1, 0, 1).normalize() : delta.normalize();
    }

    private static void brace(Mob boss, int ticks) {
        boss.getNavigation().stop();
        boss.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ticks, 8, false, false));
    }

    /**
     * Tide Pulse: its bell clenches three times and each beat rolls a ring of surf out across the ground to the marked
     * edge. A wave hits only what stands on the ground, so a well-timed jump clears it.
     */
    private static void pulse(ServerLevel level, Mob boss) {
        brace(boss, 56);
        Vec3 c = boss.position();
        sound(level, c, SoundEvents.CONDUIT_ACTIVATE);
        for (int t = 0; t < 20; t += 4)
            later(level, boss, t + 1, () -> {
                Bosses.ring(level, c.add(0, .12, 0), PULSE_RANGE, TIDE, 60);
                Bosses.ring(level, c.add(0, .12, 0), 2.5, TIDE, 14);
                level.sendParticles(ParticleTypes.GLOW, c.x, c.y + 4.6, c.z, 12, 1.4, .3, 1.4, .02);
            });
        for (int w = 0; w < 3; w++) {
            int start = 22 + w * 11;
            var struck = new HashSet<UUID>();
            later(level, boss, start, () -> {
                sound(level, c, SoundEvents.PLAYER_SPLASH_HIGH_SPEED);
                level.sendParticles(ParticleTypes.BUBBLE_POP, c.x, c.y + 5, c.z, 30, 2, .5, 2, .05);
            });
            for (int t = 0; t <= 10; t++) {
                double r = 2.5 + (PULSE_RANGE - 2.5) * t / 10.0;
                later(level, boss, start + t, () -> {
                    int n = (int) (r * 7);
                    for (int k = 0; k < n; k++) {
                        double a = k * Math.PI * 2 / n;
                        double x = c.x + Math.cos(a) * r, z = c.z + Math.sin(a) * r;
                        level.sendParticles(ParticleTypes.SPLASH, x, c.y + .3, z, 2, .1, .1, .1, .1);
                        if (k % 3 == 0) level.sendParticles(ParticleTypes.GLOW, x, c.y + .5, z, 1, 0, 0, 0, 0);
                    }
                    area(level, c, r + .7, p -> {
                        Vec3 to = p.position().subtract(c).multiply(1, 0, 1);
                        if (to.length() < r - 1.1 || p.getY() - c.y > 1 || !struck.add(p.getUUID())) return;
                        if (hit(level, boss, p, 6)) {
                            Vec3 out = to.lengthSqr() < .01 ? new Vec3(1, 0, 0) : to.normalize();
                            p.setDeltaMovement(out.x * .9, .35, out.z * .9);
                            p.needsSync = true;
                        }
                    });
                });
            }
        }
    }

    /** Stinging Rain: six violet circles mark the ground round you; glowing orbs gather overhead, drop and burst. */
    private static void rain(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 40);
        sound(level, boss.position(), SoundEvents.ELDER_GUARDIAN_CURSE);
        var rng = level.getRandom();
        for (int k = 0; k < 6; k++) {
            double a = k * 1.257 + rng.nextDouble() * .5;
            Vec3 aim = k == 0 ? target.position() : target.position().add(Math.cos(a) * 4, 0, Math.sin(a) * 4);
            var ground = SpellKit.standing(level, aim);
            Vec3 c = ground != null ? Vec3.atBottomCenterOf(ground) : aim;
            for (int t = 0; t < 30; t += 5)
                later(level, boss, 1 + t, () -> Bosses.ring(level, c.add(0, .1, 0), ORB_RADIUS, STING, 18));
            int delay = 4 + k * 2;
            later(level, boss, delay, () -> drop(level, boss, c));
        }
    }

    private static void drop(ServerLevel level, Mob boss, Vec3 c) {
        var orb = SpellKit.effectItem(level, c.add(0, 9, 0), Items.HEART_OF_THE_SEA, "tide_orb");
        for (int t = 0; t <= 28; t++) {
            int tick = t;
            later(level, boss, tick, () -> {
                // It hangs and gathers light for 16 ticks, then falls faster and faster.
                double fall = tick < 16 ? 0 : Math.pow((tick - 16) / 12.0, 2) * 8.6;
                Vec3 at = c.add(0, 9 - fall + Math.sin(tick * .4) * .15, 0);
                if (orb != null && !orb.isRemoved()) {
                    orb.setPos(at.x, at.y, at.z);
                    SpellKit.poseItem(
                            orb, new Quaternionf().rotationY(tick * .3f).rotateX(.4f), 1.3f, 1.3f, 1.3f);
                }
                level.sendParticles(STING, at.x, at.y + .5, at.z, 2, .3, .3, .3, 0);
                if (tick >= 16)
                    level.sendParticles(ParticleTypes.DRIPPING_WATER, at.x, at.y + .8, at.z, 2, .2, .2, .2, 0);
            });
        }
        if (orb != null) SpellKit.dropLater(orb, 29);
        later(level, boss, 29, () -> {
            level.sendParticles(ParticleTypes.GLOW, c.x, c.y + .6, c.z, 30, 1, .5, 1, .1);
            level.sendParticles(ParticleTypes.SPLASH, c.x, c.y + .4, c.z, 60, 1.2, .3, 1.2, .3);
            level.sendParticles(STING, c.x, c.y + .5, c.z, 26, 1.1, .4, 1.1, 0);
            sound(level, c, SoundEvents.SLIME_SQUISH);
            area(level, c, ORB_RADIUS, p -> {
                if (hit(level, boss, p, 7)) {
                    p.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 0, false, true), boss);
                    p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 1, false, true), boss);
                }
            });
        });
    }

    /** Tentacle Lash: four cyan lines fan out toward you; then the tentacles crack down along them and drag you in. */
    private static void lash(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 40);
        Vec3 from = boss.position(), dir = direction(boss, target);
        sound(level, from, SoundEvents.GUARDIAN_ATTACK);
        List<Vec3> ends = new ArrayList<>();
        for (double fan : LASH_FAN) ends.add(from.add(dir.yRot((float) fan).scale(LASH_RANGE)));
        for (int t = 0; t < 24; t += 4)
            later(level, boss, t + 1, () -> {
                for (Vec3 end : ends) SpellKit.line(level, from.add(0, .15, 0), end.add(0, .15, 0), TIDE, .5);
            });
        later(level, boss, 26, () -> {
            sound(level, from, SoundEvents.PLAYER_ATTACK_SWEEP);
            sound(level, from, SoundEvents.GENERIC_SPLASH);
            for (Vec3 end : ends)
                for (int k = 1; k <= 12; k++) {
                    Vec3 p = from.lerp(end, k / 12.0);
                    level.sendParticles(ParticleTypes.SPLASH, p.x, p.y + .4, p.z, 6, .3, .2, .3, .2);
                    level.sendParticles(ParticleTypes.GLOW_SQUID_INK, p.x, p.y + .6, p.z, 1, .1, .1, .1, .02);
                    if (k % 3 == 0) level.sendParticles(ParticleTypes.SWEEP_ATTACK, p.x, p.y + .8, p.z, 1, 0, 0, 0, 0);
                }
            area(level, from, LASH_RANGE + 1, p -> {
                if (ends.stream().noneMatch(end -> nearLine(p.position(), from, end))) return;
                if (hit(level, boss, p, 8)) {
                    Vec3 in = from.subtract(p.position()).multiply(1, 0, 1).normalize();
                    p.setDeltaMovement(in.x * 1.1, .3, in.z * 1.1);
                    p.needsSync = true;
                }
            });
        });
    }

    static boolean nearLine(Vec3 at, Vec3 a, Vec3 b) {
        Vec3 ab = b.subtract(a).multiply(1, 0, 1), ap = at.subtract(a).multiply(1, 0, 1);
        double t = Math.max(0, Math.min(1, ap.dot(ab) / ab.lengthSqr()));
        return ap.subtract(ab.scale(t)).length() <= LASH_WIDTH && Math.abs(at.y - a.y) < 3;
    }
}
