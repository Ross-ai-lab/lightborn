package lightborn;

import static lightborn.BossAbilities.area;
import static lightborn.BossAbilities.hit;
import static lightborn.BossAbilities.later;
import static lightborn.BossAbilities.sound;

import java.util.HashMap;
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
 * The Lightkeeper (2026-12-12), roamer of beaches, stony shores, ocean islands and mushroom fields: a lighthouse that
 * walked out of the sea. Its signature is a searchlight you must outrun: a lit circle follows you, slower than a sprint,
 * and anyone who stays in it a second and a half is struck.
 */
final class LightkeeperMoves {
    private LightkeeperMoves() {}

    private static final DustParticleOptions BEAM = new DustParticleOptions(0xFFF4C0, 1.4f);
    private static final DustParticleOptions FLARE = new DustParticleOptions(0xFF5A3C, 1.7f);
    private static final DustParticleOptions FOG = new DustParticleOptions(0xC8D4DC, 1.8f);
    static final double LIGHT_RADIUS = 2.4, LIGHT_SPEED = .17, HORN_RANGE = 9, FLARE_RADIUS = 2;
    static final int LIGHT_TICKS = 90, EXPOSURE = 30;

    static void cast(int move, ServerLevel level, Mob boss, ServerPlayer target) {
        switch (move) {
            case 0 -> searchlight(level, boss, target);
            case 1 -> foghorn(level, boss);
            default -> flares(level, boss, target);
        }
    }

    private static void brace(Mob boss, int ticks) {
        boss.getNavigation().stop();
        boss.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ticks, 8, false, false));
    }

    /**
     * Searchlight: a beam from its lantern lights a circle that follows you for four and a half seconds, slower than a
     * sprint. Stay in the light for a second and a half and you are struck and dazzled; the count starts again after.
     */
    private static void searchlight(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, LIGHT_TICKS + 10);
        sound(level, boss.position(), SoundEvents.BEACON_ACTIVATE);
        Vec3[] spot = {target.position()};
        var exposure = new HashMap<UUID, Integer>();
        for (int t = 0; t <= LIGHT_TICKS; t++) {
            int tick = t;
            later(level, boss, 6 + tick, () -> {
                if (!boss.isAlive()) return;
                if (target.isAlive() && target.level() == level) {
                    Vec3 to = target.position().subtract(spot[0]).multiply(1, 0, 1);
                    if (to.length() > .01)
                        spot[0] = spot[0].add(to.normalize().scale(Math.min(to.length(), LIGHT_SPEED)));
                }
                var ground = SpellKit.standing(level, spot[0]);
                Vec3 c = ground != null ? Vec3.atBottomCenterOf(ground) : spot[0];
                Vec3 lamp = boss.position().add(0, 6.2, 0);
                if (tick % 2 == 0) {
                    Bosses.ring(level, c.add(0, .12, 0), LIGHT_RADIUS, BEAM, 22);
                    SpellKit.line(level, lamp, c.add(0, .5, 0), BEAM, .7);
                    level.sendParticles(
                            ParticleTypes.END_ROD, c.x, c.y + .3, c.z, 2, LIGHT_RADIUS * .4, .1, LIGHT_RADIUS * .4, 0);
                }
                area(level, c, LIGHT_RADIUS, p -> {
                    int n = exposure.merge(p.getUUID(), 1, Integer::sum);
                    if (n % 10 == 0) sound(level, p.position(), SoundEvents.NOTE_BLOCK_PLING.value());
                    if (n < EXPOSURE) return;
                    exposure.put(p.getUUID(), 0);
                    level.sendParticles(ParticleTypes.END_ROD, p.getX(), p.getY() + 1, p.getZ(), 40, .4, 1, .4, .2);
                    sound(level, p.position(), SoundEvents.BEACON_POWER_SELECT);
                    if (hit(level, boss, p, 8))
                        p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0, false, true), boss);
                });
            });
        }
        later(level, boss, LIGHT_TICKS + 8, () -> sound(level, boss.position(), SoundEvents.BEACON_DEACTIVATE));
    }

    /** Foghorn: a grey ring marks 9 blocks round it; then a horn blast hurls everyone inside away and leaves them reeling. */
    private static void foghorn(ServerLevel level, Mob boss) {
        brace(boss, 40);
        Vec3 c = boss.position();
        for (int t = 0; t < 28; t += 4)
            later(level, boss, t + 1, () -> {
                Bosses.ring(level, c.add(0, .12, 0), HORN_RANGE, FOG, 60);
                level.sendParticles(ParticleTypes.CLOUD, c.x, c.y + 5.5, c.z, 6, 1, .3, 1, .02);
            });
        later(level, boss, 30, () -> {
            sound(level, c, SoundEvents.RAID_HORN.value());
            for (int w = 0; w < 3; w++) {
                double r = 3 + w * 3;
                Bosses.ring(level, c.add(0, 1, 0), r, FOG, (int) (r * 10));
                for (int k = 0; k < 24; k++) {
                    double a = k * Math.PI * 2 / 24;
                    level.sendParticles(
                            ParticleTypes.CLOUD,
                            c.x + Math.cos(a) * r,
                            c.y + 1,
                            c.z + Math.sin(a) * r,
                            2,
                            .2,
                            .3,
                            .2,
                            .05);
                }
            }
            area(level, c, HORN_RANGE, p -> {
                if (!hit(level, boss, p, 6)) return;
                Vec3 out = p.position().subtract(c).multiply(1, 0, 1);
                Vec3 d = out.lengthSqr() < .01 ? new Vec3(1, 0, 0) : out.normalize();
                p.setDeltaMovement(d.x * 1.8, .55, d.z * 1.8);
                p.needsSync = true;
                p.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 80, 0, false, true), boss);
            });
        });
    }

    /** Flare Mortar: five red circles round you; flares arc out of its lantern and burst on each. */
    private static void flares(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 50);
        Vec3 lamp = boss.position().add(0, 6.2, 0);
        sound(level, lamp, SoundEvents.FIREWORK_ROCKET_LAUNCH);
        var rng = level.getRandom();
        for (int k = 0; k < 5; k++) {
            double a = k * 1.257 + rng.nextDouble() * .5;
            Vec3 aim = k == 0 ? target.position() : target.position().add(Math.cos(a) * 4, 0, Math.sin(a) * 4);
            var ground = SpellKit.standing(level, aim);
            Vec3 c = ground != null ? Vec3.atBottomCenterOf(ground) : aim;
            for (int t = 0; t < 36; t += 5)
                later(level, boss, 1 + t, () -> Bosses.ring(level, c.add(0, .1, 0), FLARE_RADIUS, FLARE, 16));
            int launch = 6 + k * 4;
            for (int t = 0; t <= 20; t++) {
                int tick = t;
                later(level, boss, launch + tick, () -> {
                    double f = tick / 20.0;
                    Vec3 at = lamp.lerp(c, f).add(0, Math.sin(f * Math.PI) * 5, 0);
                    level.sendParticles(ParticleTypes.FIREWORK, at.x, at.y, at.z, 2, .05, .05, .05, .01);
                    level.sendParticles(FLARE, at.x, at.y, at.z, 1, 0, 0, 0, 0);
                });
            }
            later(level, boss, launch + 21, () -> {
                level.sendParticles(ParticleTypes.FLAME, c.x, c.y + .5, c.z, 40, 1, .4, 1, .08);
                level.sendParticles(ParticleTypes.FIREWORK, c.x, c.y + 1, c.z, 30, .6, .6, .6, .15);
                sound(level, c, SoundEvents.FIREWORK_ROCKET_BLAST);
                area(level, c, FLARE_RADIUS, p -> {
                    if (hit(level, boss, p, 7)) p.igniteForSeconds(3);
                });
            });
        }
    }
}
