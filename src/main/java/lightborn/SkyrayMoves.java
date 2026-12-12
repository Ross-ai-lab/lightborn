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
 * The Skyray (2026-12-12), roamer of mountains, windswept hills and stony peaks: a manta of the high winds. Every move
 * is drawn on the ground first: white circles where downdrafts will slam, two lanes where crosswinds will blow, and a
 * pale lane along which it will glide, leaving a crackling wake that lingers.
 */
final class SkyrayMoves {
    private SkyrayMoves() {}

    private static final DustParticleOptions WIND = new DustParticleOptions(0xEAF6FF, 1.7f);
    private static final DustParticleOptions STATIC = new DustParticleOptions(0x8FD8FF, 1.5f);
    static final double DRAFT_RADIUS = 2.6, CROSS_LENGTH = 18, CROSS_WIDTH = 1.6, GLIDE_RANGE = 14, WAKE_WIDTH = 1.4;

    static void cast(int move, ServerLevel level, Mob boss, ServerPlayer target) {
        switch (move) {
            case 0 -> downdraft(level, boss, target);
            case 1 -> crosswind(level, boss, target);
            default -> glide(level, boss, target);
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

    /** Downdraft: four white circles round you; it beats its wings and the wind slams down on each. */
    private static void downdraft(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 40);
        sound(level, boss.position(), SoundEvents.ENDER_DRAGON_FLAP);
        var rng = level.getRandom();
        for (int k = 0; k < 4; k++) {
            double a = k * 1.571 + rng.nextDouble() * .5;
            Vec3 aim = k == 0 ? target.position() : target.position().add(Math.cos(a) * 4.2, 0, Math.sin(a) * 4.2);
            var ground = SpellKit.standing(level, aim);
            Vec3 c = ground != null ? Vec3.atBottomCenterOf(ground) : aim;
            for (int t = 0; t < 26; t += 4)
                later(level, boss, 1 + t, () -> {
                    Bosses.ring(level, c.add(0, .1, 0), DRAFT_RADIUS, WIND, 20);
                    level.sendParticles(ParticleTypes.CLOUD, c.x, c.y + 6, c.z, 3, 1, .2, 1, 0);
                });
            later(level, boss, 28 + k * 2, () -> {
                sound(level, c, SoundEvents.BREEZE_WIND_CHARGE_BURST.value());
                level.sendParticles(ParticleTypes.GUST, c.x, c.y + 1, c.z, 3, .8, .5, .8, 0);
                level.sendParticles(
                        ParticleTypes.CLOUD, c.x, c.y + .4, c.z, 40, DRAFT_RADIUS * .5, .2, DRAFT_RADIUS * .5, .15);
                area(level, c, DRAFT_RADIUS, p -> {
                    if (!hit(level, boss, p, 7)) return;
                    p.setDeltaMovement(p.getDeltaMovement().multiply(.2, 0, .2).add(0, -.8, 0));
                    p.needsSync = true;
                    p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 2, false, true), boss);
                });
            });
        }
    }

    /**
     * Crosswind: two lanes are drawn across the ground on either side of you, crossing your path to it; then gales
     * blow down both lanes and throw whoever is in them far to the side. Stand between them.
     */
    private static void crosswind(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 40);
        Vec3 dir = direction(boss, target), across = new Vec3(-dir.z, 0, dir.x);
        Vec3 centre = target.position();
        Vec3[] mids = {centre.add(dir.scale(-2.6)), centre.add(dir.scale(2.6))};
        sound(level, boss.position(), SoundEvents.ELYTRA_FLYING);
        for (int t = 0; t < 24; t += 4)
            later(level, boss, t + 1, () -> {
                for (Vec3 m : mids)
                    for (double s : new double[] {-CROSS_WIDTH, CROSS_WIDTH}) {
                        Vec3 off = dir.scale(s);
                        SpellKit.line(
                                level,
                                m.add(off).add(across.scale(-CROSS_LENGTH / 2)).add(0, .15, 0),
                                m.add(off).add(across.scale(CROSS_LENGTH / 2)).add(0, .15, 0),
                                WIND,
                                .55);
                    }
            });
        int blow = level.getRandom().nextBoolean() ? 1 : -1;
        later(level, boss, 26, () -> {
            sound(level, centre, SoundEvents.BREEZE_WIND_CHARGE_BURST.value());
            var struck = new HashSet<UUID>();
            for (Vec3 m : mids) {
                for (int k = -9; k <= 9; k++) {
                    Vec3 p = m.add(across.scale(k));
                    level.sendParticles(ParticleTypes.GUST, p.x, p.y + 1, p.z, 1, .2, .3, .2, 0);
                    level.sendParticles(ParticleTypes.CLOUD, p.x, p.y + .8, p.z, 2, .3, .3, .3, .2);
                }
                area(level, m, CROSS_LENGTH / 2 + 1, p -> {
                    Vec3 rel = p.position().subtract(m).multiply(1, 0, 1);
                    if (Math.abs(rel.dot(dir)) > CROSS_WIDTH + .3 || Math.abs(rel.dot(across)) > CROSS_LENGTH / 2)
                        return;
                    if (struck.add(p.getUUID()) && hit(level, boss, p, 7)) {
                        p.setDeltaMovement(across.x * 2 * blow, .5, across.z * 2 * blow);
                        p.needsSync = true;
                    }
                });
            }
        });
    }

    /** Static Glide: a pale lane runs toward you; it glides the length of it and its wake crackles there for two seconds. */
    private static void glide(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 70);
        Vec3 from = boss.position(), dir = direction(boss, target), to = from.add(dir.scale(GLIDE_RANGE));
        Vec3 side = new Vec3(-dir.z, 0, dir.x).scale(WAKE_WIDTH);
        sound(level, from, SoundEvents.PHANTOM_SWOOP);
        for (int t = 0; t < 22; t += 4)
            later(level, boss, t + 1, () -> {
                SpellKit.line(level, from.add(side).add(0, .15, 0), to.add(side).add(0, .15, 0), WIND, .5);
                SpellKit.line(
                        level,
                        from.subtract(side).add(0, .15, 0),
                        to.subtract(side).add(0, .15, 0),
                        WIND,
                        .5);
            });
        int glide = 16;
        for (int t = 0; t <= glide; t++) {
            int tick = t;
            later(level, boss, 22 + tick, () -> {
                if (!boss.isAlive()) return;
                Vec3 at = from.lerp(to, tick / (double) glide);
                var ground = SpellKit.standing(level, at);
                double y = ground != null ? ground.getY() : at.y;
                boss.setPos(at.x, y, at.z);
                boss.setDeltaMovement(Vec3.ZERO);
                boss.fallDistance = 0;
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, y + 2.5, at.z, 8, 2, .5, 2, .1);
            });
        }
        var struck = new HashSet<UUID>();
        for (int t = 0; t < 40; t += 2) {
            int tick = t;
            later(level, boss, 22 + glide + tick, () -> {
                for (int k = 0; k <= 14; k++) {
                    Vec3 p = from.lerp(to, k / 14.0);
                    level.sendParticles(STATIC, p.x, p.y + .4, p.z, 1, WAKE_WIDTH * .4, .2, WAKE_WIDTH * .4, 0);
                    if (k % 3 == tick % 3)
                        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.x, p.y + .3, p.z, 1, .3, .1, .3, .05);
                }
                if (tick % 10 == 0) struck.clear();
                area(level, from.lerp(to, .5), GLIDE_RANGE / 2 + 1, p -> {
                    if (!RoamingBossMoves.inLane(p.position(), from, to, WAKE_WIDTH)) return;
                    if (struck.add(p.getUUID())) hit(level, boss, p, 4);
                });
            });
        }
    }
}
