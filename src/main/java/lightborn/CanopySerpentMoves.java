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
 * The Canopy Serpent (2026-12-12), roamer of jungles, bamboo jungles and mangrove swamps: a feathered serpent reared
 * out of its coils. Every move is drawn on the ground first: green circles where venom will land and pool, a scarlet
 * band where its coils will crush, and a green lane down which it strikes.
 */
final class CanopySerpentMoves {
    private CanopySerpentMoves() {}

    private static final DustParticleOptions VENOM = new DustParticleOptions(0x78FF50, 1.6f);
    private static final DustParticleOptions SCARLET = new DustParticleOptions(0xEC4638, 1.7f);
    static final double POOL_RADIUS = 2, COIL_INNER = 3.5, COIL_OUTER = 7.5, STRIKE_RANGE = 12, STRIKE_WIDTH = 1.5;

    static void cast(int move, ServerLevel level, Mob boss, ServerPlayer target) {
        switch (move) {
            case 0 -> venom(level, boss, target);
            case 1 -> constrict(level, boss);
            default -> strike(level, boss, target);
        }
    }

    /** It holds still for a move: no creeping or turning on the spot while it is slowed (that read as jitter). */
    private static void brace(Mob boss, int ticks) {
        boss.getNavigation().stop();
        boss.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ticks, 8, false, false));
        if (boss.level() instanceof ServerLevel level)
            for (int t = 1; t < ticks; t++)
                later(level, boss, t, () -> boss.getNavigation().stop());
    }

    /** Turns its heading toward {@code yaw} by at most {@code step} degrees, body and all. */
    private static void turnToward(Mob boss, float yaw, float step) {
        float now = boss.getYRot();
        float next = now + net.minecraft.util.Mth.clamp(net.minecraft.util.Mth.wrapDegrees(yaw - now), -step, step);
        boss.setYRot(next);
        boss.setYBodyRot(next);
        boss.setYHeadRot(next);
    }

    /** Venom Spit: three green circles round you; venom arcs onto each and pools there for three seconds. */
    private static void venom(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 40);
        Vec3 mouth = boss.position().add(0, 5.2, 0);
        sound(level, mouth, SoundEvents.LLAMA_SPIT);
        var rng = level.getRandom();
        for (int k = 0; k < 3; k++) {
            double a = k * 2.094 + rng.nextDouble() * .6;
            Vec3 aim = k == 0 ? target.position() : target.position().add(Math.cos(a) * 3.6, 0, Math.sin(a) * 3.6);
            var ground = SpellKit.standing(level, aim);
            Vec3 c = ground != null ? Vec3.atBottomCenterOf(ground) : aim;
            for (int t = 0; t < 26; t += 4)
                later(level, boss, 1 + t, () -> Bosses.ring(level, c.add(0, .1, 0), POOL_RADIUS, VENOM, 16));
            int launch = 8 + k * 5;
            for (int t = 0; t <= 14; t++) {
                int tick = t;
                later(level, boss, launch + tick, () -> {
                    double f = tick / 14.0;
                    Vec3 at = mouth.lerp(c, f).add(0, Math.sin(f * Math.PI) * 3, 0);
                    level.sendParticles(VENOM, at.x, at.y, at.z, 3, .1, .1, .1, 0);
                    level.sendParticles(ParticleTypes.ITEM_SLIME, at.x, at.y, at.z, 1, .05, .05, .05, 0);
                });
            }
            var struck = new HashSet<UUID>();
            for (int t = 0; t < 60; t += 2) {
                int tick = t;
                later(level, boss, launch + 15 + tick, () -> {
                    level.sendParticles(VENOM, c.x, c.y + .15, c.z, 4, POOL_RADIUS * .4, 0, POOL_RADIUS * .4, 0);
                    if (tick % 6 == 0)
                        level.sendParticles(ParticleTypes.BUBBLE_POP, c.x, c.y + .2, c.z, 3, .8, 0, .8, 0);
                    if (tick == 0) sound(level, c, SoundEvents.SLIME_SQUISH);
                    if (tick % 20 == 0) struck.clear();
                    area(level, c, POOL_RADIUS, p -> {
                        if (struck.add(p.getUUID()) && hit(level, boss, p, tick == 0 ? 6 : 3))
                            p.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 0, false, true), boss);
                    });
                });
            }
        }
    }

    /** Constrict: a scarlet band is drawn round it; its coils whip out and crush the band. Stand close or stand clear. */
    private static void constrict(ServerLevel level, Mob boss) {
        brace(boss, 40);
        Vec3 c = boss.position();
        sound(level, c, SoundEvents.ARMADILLO_ROLL);
        for (int t = 0; t < 26; t += 4)
            later(level, boss, t + 1, () -> {
                Bosses.ring(level, c.add(0, .12, 0), COIL_INNER, SCARLET, 26);
                Bosses.ring(level, c.add(0, .12, 0), COIL_OUTER, SCARLET, 52);
            });
        later(level, boss, 28, () -> {
            sound(level, c, SoundEvents.PLAYER_ATTACK_SWEEP);
            for (int k = 0; k < 48; k++) {
                double a = k * Math.PI * 2 / 48, r = (COIL_INNER + COIL_OUTER) / 2;
                level.sendParticles(
                        ParticleTypes.SWEEP_ATTACK,
                        c.x + Math.cos(a) * r,
                        c.y + .8,
                        c.z + Math.sin(a) * r,
                        1,
                        0,
                        0,
                        0,
                        0);
                level.sendParticles(SCARLET, c.x + Math.cos(a) * r, c.y + .5, c.z + Math.sin(a) * r, 3, 1, .3, 1, 0);
            }
            area(level, c, COIL_OUTER, p -> {
                double d = p.position().subtract(c).multiply(1, 0, 1).length();
                if (d < COIL_INNER || !hit(level, boss, p, 8)) return;
                p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 50, 2, false, true), boss);
            });
        });
    }

    /** Strike: a green lane runs from it to you; it lunges the length of the lane, fangs first. */
    private static void strike(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 46);
        Vec3 from = boss.position();
        Vec3 delta = target.position().subtract(from).multiply(1, 0, 1);
        Vec3 dir =
                delta.lengthSqr() < .01 ? boss.getLookAngle().multiply(1, 0, 1).normalize() : delta.normalize();
        Vec3 to = from.add(dir.scale(STRIKE_RANGE)), side = new Vec3(-dir.z, 0, dir.x).scale(STRIKE_WIDTH);
        sound(level, from, SoundEvents.CREEPER_PRIMED);
        // It swings round to face down the lane while the lane is drawn, then strikes head first along it.
        float laneYaw = (float) (Math.atan2(-dir.x, dir.z) * 180 / Math.PI);
        for (int t = 1; t <= 24; t++) later(level, boss, t, () -> turnToward(boss, laneYaw, 9));
        for (int t = 0; t < 24; t += 4)
            later(level, boss, t + 1, () -> {
                SpellKit.line(level, from.add(side).add(0, .15, 0), to.add(side).add(0, .15, 0), VENOM, .5);
                SpellKit.line(
                        level,
                        from.subtract(side).add(0, .15, 0),
                        to.subtract(side).add(0, .15, 0),
                        VENOM,
                        .5);
            });
        var struck = new HashSet<UUID>();
        for (int t = 0; t <= 6; t++) {
            int tick = t;
            later(level, boss, 26 + tick, () -> {
                if (!boss.isAlive()) return;
                Vec3 at = from.lerp(to, tick / 6.0);
                var ground = SpellKit.standing(level, at);
                double y = ground != null ? ground.getY() : at.y;
                boss.setPos(at.x, y, at.z);
                turnToward(boss, laneYaw, 180);
                boss.setDeltaMovement(Vec3.ZERO);
                boss.fallDistance = 0;
                level.sendParticles(VENOM, at.x, y + 1, at.z, 10, 1, .5, 1, 0);
                if (tick == 0) sound(level, at, SoundEvents.EVOKER_FANGS_ATTACK);
                area(level, at, STRIKE_WIDTH + 1.5, p -> {
                    if (!RoamingBossMoves.inLane(p.position(), from, to, STRIKE_WIDTH + .3)) return;
                    if (struck.add(p.getUUID()) && hit(level, boss, p, 9))
                        p.addEffect(new MobEffectInstance(MobEffects.POISON, 80, 0, false, true), boss);
                });
            });
        }
    }
}
