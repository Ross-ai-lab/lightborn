package lightborn;

import static lightborn.BossAbilities.area;
import static lightborn.BossAbilities.hit;
import static lightborn.BossAbilities.later;
import static lightborn.BossAbilities.sound;

import java.util.HashSet;
import java.util.UUID;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/**
 * The Foxfire (2026-12-12), roamer of taigas, groves, birch and cherry forests. The first roamer that moves itself as
 * an attack: its pounce carries it across the field onto a marked circle. Every move is drawn on the ground first.
 */
final class FoxfireMoves {
    private FoxfireMoves() {}

    private static final DustParticleOptions FOXFIRE = new DustParticleOptions(0x8FE3FF, 1.6f);
    private static final DustParticleOptions EMBER = new DustParticleOptions(0xFF8A3C, 1.6f);
    static final double ORBIT_FROM = 3.5, ORBIT_TO = 9, ORB_HIT = 1.4, SWEEP_INNER = 2.2, SWEEP_OUTER = 6.5;
    static final double POUNCE_RADIUS = 3;

    static void cast(int move, ServerLevel level, Mob boss, ServerPlayer target) {
        switch (move) {
            case 0 -> orbit(level, boss);
            case 1 -> sweep(level, boss);
            default -> pounce(level, boss, target);
        }
    }

    private static void brace(Mob boss, int ticks) {
        boss.getNavigation().stop();
        boss.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ticks, 8, false, false));
    }

    /**
     * Foxfire Orbit: nine blue flames rise from its tails and circle it, then spiral outward from the inner marked ring
     * to the outer one over three seconds. Slip between them, hug the fox, or stand beyond the outer ring.
     */
    private static void orbit(ServerLevel level, Mob boss) {
        brace(boss, 76);
        Vec3 c = boss.position();
        sound(level, c, SoundEvents.FIRECHARGE_USE);
        for (int t = 0; t < 16; t += 4)
            later(level, boss, t + 1, () -> {
                Bosses.ring(level, c.add(0, .12, 0), ORBIT_FROM, FOXFIRE, 30);
                Bosses.ring(level, c.add(0, .12, 0), ORBIT_TO, FOXFIRE, 60);
            });
        var struck = new HashSet<UUID>();
        for (int t = 0; t <= 60; t++) {
            int tick = t;
            later(level, boss, 16 + tick, () -> {
                double r = ORBIT_FROM + (ORBIT_TO - ORBIT_FROM) * tick / 60.0, spin = tick * .09;
                for (int k = 0; k < 9; k++) {
                    double a = spin + k * Math.PI * 2 / 9;
                    Vec3 orb = c.add(Math.cos(a) * r, 1.2 + Math.sin(tick * .2 + k) * .2, Math.sin(a) * r);
                    level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, orb.x, orb.y, orb.z, 3, .15, .15, .15, .01);
                    if (tick % 2 == 0) level.sendParticles(FOXFIRE, orb.x, orb.y, orb.z, 1, .2, .2, .2, 0);
                    area(level, orb, ORB_HIT, p -> {
                        if (struck.add(p.getUUID()) && hit(level, boss, p, 6)) p.igniteForSeconds(2);
                    });
                }
                if (tick % 20 == 0) sound(level, c, SoundEvents.BLAZE_BURN);
            });
        }
    }

    /** Tail Sweep: an orange ring band is drawn round it; the nine tails lash the whole band at once. */
    private static void sweep(ServerLevel level, Mob boss) {
        brace(boss, 34);
        Vec3 c = boss.position();
        sound(level, c, SoundEvents.FOX_AGGRO);
        for (int t = 0; t < 24; t += 4)
            later(level, boss, t + 1, () -> {
                Bosses.ring(level, c.add(0, .12, 0), SWEEP_INNER, EMBER, 18);
                Bosses.ring(level, c.add(0, .12, 0), SWEEP_OUTER, EMBER, 44);
            });
        later(level, boss, 26, () -> {
            sound(level, c, SoundEvents.PLAYER_ATTACK_SWEEP);
            for (int k = 0; k < 36; k++) {
                double a = k * Math.PI * 2 / 36;
                for (double r = SWEEP_INNER + .5; r < SWEEP_OUTER; r += 1.4)
                    level.sendParticles(
                            ParticleTypes.FLAME,
                            c.x + Math.cos(a) * r,
                            c.y + .8,
                            c.z + Math.sin(a) * r,
                            1,
                            .1,
                            .2,
                            .1,
                            .02);
                if (k % 4 == 0)
                    level.sendParticles(
                            ParticleTypes.SWEEP_ATTACK,
                            c.x + Math.cos(a) * 4,
                            c.y + 1,
                            c.z + Math.sin(a) * 4,
                            1,
                            0,
                            0,
                            0,
                            0);
            }
            area(level, c, SWEEP_OUTER, p -> {
                Vec3 to = p.position().subtract(c).multiply(1, 0, 1);
                if (to.length() < SWEEP_INNER) return;
                if (hit(level, boss, p, 7)) {
                    Vec3 out = to.lengthSqr() < .01 ? new Vec3(1, 0, 0) : to.normalize();
                    p.setDeltaMovement(out.x * 1.3, .45, out.z * 1.3);
                    p.needsSync = true;
                }
            });
        });
    }

    /** Pounce: a blue circle marks where you stand; the fox crouches, leaps in a high arc, and lands on it. */
    private static void pounce(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 50);
        Vec3 from = boss.position();
        var ground = SpellKit.standing(level, target.position());
        Vec3 land = ground != null ? Vec3.atBottomCenterOf(ground) : target.position();
        if (land.distanceTo(from) > 16)
            land = from.add(land.subtract(from).normalize().scale(16));
        Vec3 c = land;
        sound(level, from, SoundEvents.FOX_SCREECH);
        for (int t = 0; t < 34; t += 4)
            later(level, boss, t + 1, () -> Bosses.ring(level, c.add(0, .12, 0), POUNCE_RADIUS, FOXFIRE, 24));
        int leap = 14;
        for (int t = 0; t <= leap; t++) {
            int tick = t;
            later(level, boss, 20 + tick, () -> {
                if (!boss.isAlive()) return;
                double f = tick / (double) leap;
                Vec3 at = from.lerp(c, f).add(0, Math.sin(f * Math.PI) * 6, 0);
                boss.setPos(at.x, at.y, at.z);
                boss.setDeltaMovement(Vec3.ZERO);
                boss.fallDistance = 0;
                level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, at.x, at.y + 1.5, at.z, 6, .8, .5, .8, .02);
            });
        }
        later(level, boss, 20 + leap + 1, () -> {
            sound(level, c, SoundEvents.GENERIC_EXPLODE.value());
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, c.x, c.y + .3, c.z, 60, 1.6, .2, 1.6, .08);
            level.sendParticles(ParticleTypes.EXPLOSION, c.x, c.y + .5, c.z, 3, 1, .2, 1, 0);
            area(level, c, POUNCE_RADIUS, p -> {
                if (hit(level, boss, p, 9)) {
                    Vec3 out = p.position().subtract(c).multiply(1, 0, 1);
                    Vec3 dir = out.lengthSqr() < .01 ? new Vec3(1, 0, 0) : out.normalize();
                    p.setDeltaMovement(dir.x * .9, .5, dir.z * .9);
                    p.needsSync = true;
                }
            });
        });
    }
}
