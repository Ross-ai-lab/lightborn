package lightborn;

import static lightborn.BossAbilities.area;
import static lightborn.BossAbilities.hit;
import static lightborn.BossAbilities.later;

import java.util.HashSet;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;

/**
 * The Astral Sentinel's 8 Cosmic moves (zero text, long-range particles and sound only): Horizon Cleave,
 * Constellation Rain, Nebula Pulse, Starlight Furnace, Bastion Sweep, Core Implosion, Zenith Lance (siege),
 * Gyroscope Discharge (shake-off).
 */
public final class AstralSentinelMoves {
    private AstralSentinelMoves() {}

    private static final DustParticleOptions CYAN = new DustParticleOptions(0x64F0FF, 2.6f);
    private static final DustParticleOptions GOLD = new DustParticleOptions(0xFFE47A, 2.5f);
    private static final DustParticleOptions VIOLET = new DustParticleOptions(0xB478FF, 2.6f);
    private static final DustParticleOptions WARN = new DustParticleOptions(0xFF5A78, 2.4f);
    private static final BlockParticleOption LAPIS =
            new BlockParticleOption(ParticleTypes.BLOCK, Blocks.LAPIS_BLOCK.defaultBlockState());

    static void cast(int move, ServerLevel level, Mob boss, ServerPlayer target) {
        if (!(boss instanceof AstralSentinel as)) return;
        if (WorldBossBodies.under(target) == as) {
            shakeOff(level, as);
            return;
        }
        if (flat(target.position().subtract(as.position())).length() < 16) {
            coreImplosion(level, as);
            return;
        }
        castFor(move % 5, level, as, target);
    }

    public static void castFor(int move, ServerLevel level, Mob boss, ServerPlayer target) {
        if (!(boss instanceof AstralSentinel as)) return;
        switch (move) {
            case 0 -> horizonCleave(level, as, target);
            case 1 -> constellationRain(level, as, target);
            case 2 -> nebulaPulse(level, as);
            case 3 -> starlightFurnace(level, as, target);
            case 4 -> bastionSweep(level, as, target);
            case 5 -> coreImplosion(level, as);
            case 6 -> siege(level, as, target);
            default -> shakeOff(level, as);
        }
    }

    private static Vec3 flat(Vec3 v) {
        return new Vec3(v.x, 0, v.z);
    }

    private static Vec3 forward(AstralSentinel as) {
        double a = Math.toRadians(as.getYRot());
        return new Vec3(-Math.sin(a), 0, Math.cos(a));
    }

    private static void loudRing(ServerLevel level, Vec3 c, double r, DustParticleOptions p, int n) {
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n;
            level.sendParticles(p, true, true, c.x + Math.cos(a) * r, c.y + .3, c.z + Math.sin(a) * r, 1, 0, 0, 0, 0);
        }
    }

    private static void horizonCleave(ServerLevel level, AstralSentinel as, ServerPlayer target) {
        as.brace(46);
        Vec3 dir = forward(as), c = as.position(), end = c.add(dir.scale(48));
        level.playSound(null, c.x, c.y + 40, c.z, SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 5f, .45f);
        for (int t = 0; t < 32; t += 4)
            later(level, as, t + 1, () -> {
                for (double d = 6; d <= 48; d += 3) {
                    Vec3 q = c.add(dir.scale(d));
                    level.sendParticles(GOLD, true, true, q.x, q.y + .35, q.z, 3, 2.5, .1, 2.5, 0);
                }
            });
        later(level, as, 19, () -> as.swingForAttack(InteractionHand.MAIN_HAND));
        later(level, as, 34, () -> {
            level.playSound(null, end.x, end.y, end.z, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 5.5f, .5f);
            for (double d = 6; d <= 48; d += 3) {
                Vec3 q = c.add(dir.scale(d));
                level.sendParticles(ParticleTypes.END_ROD, true, true, q.x, q.y + 1.4, q.z, 18, 2.2, 1.5, 2.2, .12);
                level.sendParticles(CYAN, true, true, q.x, q.y + .6, q.z, 10, 2.2, .4, 2.2, 0);
            }
            area(level, c.add(dir.scale(24)), 28, p -> {
                if (SpellKit.distToSegment(p.position(), c, end) < 5.5 && hit(level, as, p, 11.5f)) {
                    double keep = 1 - p.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
                    p.setDeltaMovement(p.getDeltaMovement().add(0, .85 * keep, 0));
                    p.needsSync = true;
                }
            });
        });
    }

    private static void constellationRain(ServerLevel level, AstralSentinel as, ServerPlayer target) {
        as.brace(34);
        var rng = level.getRandom();
        for (int k = 0; k < 7; k++) {
            double a = k * (Math.PI * 2 / 7) + rng.nextDouble() * .35;
            double r = k == 0 ? 0 : 6 + rng.nextDouble() * 12;
            Vec3 spot = target.position().add(Math.cos(a) * r, 0, Math.sin(a) * r);
            spot = new Vec3(spot.x, CastleCrab.ground(level, spot.x, spot.z, target.getY()), spot.z);
            Vec3 c = spot;
            int fuse = 28 + k * 4;
            for (int t = 0; t < fuse; t += 4)
                later(level, as, t + 1, () -> {
                    loudRing(level, c, 3.6, CYAN, 22);
                    level.sendParticles(ParticleTypes.END_ROD, true, true, c.x, c.y + 30, c.z, 4, .4, 18, .4, 0);
                });
            later(level, as, fuse, () -> {
                level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, true, true, c.x, c.y + .6, c.z, 1, 0, 0, 0, 0);
                level.sendParticles(LAPIS, true, true, c.x, c.y + .8, c.z, 36, 1.5, .8, 1.5, .25);
                level.playSound(
                        null, c.x, c.y, c.z, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.HOSTILE, 3.5f, .5f);
                area(level, c, 3.8, p -> {
                    if (hit(level, as, p, 8f))
                        p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 50, 1, false, true), as);
                });
            });
        }
    }

    private static void nebulaPulse(ServerLevel level, AstralSentinel as) {
        as.brace(80);
        Vec3 c = as.position();
        var struck = new HashSet<UUID>();
        for (int k = 0; k < 3; k++) {
            int start = 18 + k * 16;
            final DustParticleOptions ringCol = k % 2 == 0 ? VIOLET : CYAN;
            for (int t = 0; t <= 28; t++) {
                int tick = t;
                later(level, as, start + tick, () -> {
                    double r = 14 + tick * 1.45;
                    loudRing(level, c, r, ringCol, 44);
                    if (tick == 0)
                        level.playSound(
                                null,
                                c.x,
                                c.y + 18,
                                c.z,
                                SoundEvents.BEACON_POWER_SELECT,
                                SoundSource.HOSTILE,
                                5f,
                                .4f);
                    area(level, c, r + 1.5, p -> {
                        double d = flat(p.position().subtract(c)).length();
                        if (d < r - 1.5 || !p.onGround() || !struck.add(p.getUUID())) return;
                        hit(level, as, p, 7.5f);
                    });
                });
            }
            later(level, as, start + 29, struck::clear);
        }
    }

    private static void starlightFurnace(ServerLevel level, AstralSentinel as, ServerPlayer target) {
        as.brace(60);
        Vec3 dir = forward(as);
        level.playSound(
                null,
                as.getX(),
                as.getY() + 62,
                as.getZ(),
                SoundEvents.BEACON_ACTIVATE,
                SoundSource.HOSTILE,
                5.5f,
                .38f);
        for (int t = 14; t <= 54; t += 4) {
            later(level, as, t, () -> {
                for (double d = 6; d <= 44; d += 3.5) {
                    Vec3 q = as.position().add(dir.scale(d));
                    double sp = d * .32;
                    level.sendParticles(
                            ParticleTypes.END_ROD, true, true, q.x, q.y + 1.6, q.z, 10, sp * .35, .9, sp * .35, .05);
                    level.sendParticles(CYAN, true, true, q.x, q.y + 1.2, q.z, 4, sp * .3, .5, sp * .3, 0);
                }
            });
            if ((t - 14) % 10 == 0)
                later(
                        level,
                        as,
                        t,
                        () -> area(level, as.position().add(dir.scale(22)), 26, p -> {
                            Vec3 to = flat(p.position().subtract(as.position()));
                            double d = to.length();
                            if (d < 1 || d > 44 || to.normalize().dot(dir) < .82) return;
                            if (hit(level, as, p, 2.5f)) {
                                p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0, false, true), as);
                                p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 1, false, true), as);
                            }
                        }));
        }
    }

    private static void bastionSweep(ServerLevel level, AstralSentinel as, ServerPlayer target) {
        Vec3 fwd = forward(as), side = new Vec3(-fwd.z, 0, fwd.x);
        if (target.position().subtract(as.position()).dot(side) < 0) side = side.scale(-1);
        Vec3 start = as.position(), end = start.add(side.scale(28));
        for (int t = 0; t < 18; t += 4)
            later(level, as, t + 1, () -> SpellKit.line(level, start.add(0, .35, 0), end.add(0, .35, 0), WARN, 1.4));
        Vec3 step = side.scale(.56);
        later(level, as, 18, () -> as.sweep(step, 50));
        var struck = new HashSet<UUID>();
        for (int t = 18; t <= 68; t += 4)
            later(
                    level,
                    as,
                    t,
                    () -> area(level, as.position(), 18, p -> {
                        if (struck.add(p.getUUID())) hit(level, as, p, 12f);
                    }));
    }

    private static void coreImplosion(ServerLevel level, AstralSentinel as) {
        as.brace(34);
        Vec3 c = as.position();
        for (int t = 0; t < 30; t += 4) later(level, as, t + 1, () -> loudRing(level, c, 17, WARN, 40));
        later(level, as, 32, () -> {
            level.playSound(null, c.x, c.y + 12, c.z, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 5f, .42f);
            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, true, true, c.x, c.y + 2, c.z, 4, 7, 2, 7, 0);
            loudRing(level, c, 17, GOLD, 48);
            area(level, c, 17.5, p -> hit(level, as, p, 12f));
        });
    }

    static void siege(ServerLevel level, AstralSentinel as, ServerPlayer quarry) {
        Vec3 at = quarry.position();
        for (int t = 0; t < 38; t += 4)
            later(level, as, t + 1, () -> {
                loudRing(level, at, 3.5, WARN, 20);
                level.sendParticles(ParticleTypes.END_ROD, true, true, at.x, at.y + 16, at.z, 10, .6, 12, .6, 0);
            });
        later(level, as, 40, () -> {
            if (level.getGameRules().get(GameRules.MOB_GRIEFING)) {
                BlockPos feet = BlockPos.containing(at);
                for (int y = feet.getY(); y <= feet.getY() + 22; y++)
                    for (int dx = -2; dx <= 2; dx++)
                        for (int dz = -2; dz <= 2; dz++)
                            CastleCrab.smash(level, new BlockPos(feet.getX() + dx, y, feet.getZ() + dz), true, true);
            }
            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, true, true, at.x, at.y + 1, at.z, 2, 1, 1, 1, 0);
            level.playSound(null, at.x, at.y, at.z, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 4f, .6f);
            area(level, at, 4, p -> hit(level, as, p, 8f));
        });
    }

    static void shakeOff(ServerLevel level, AstralSentinel as) {
        Vec3 c = as.position();
        for (int t = 0; t < 28; t += 4)
            later(level, as, t + 1, () -> {
                loudRing(level, c.add(0, 78.5, 0), 28, WARN, 36);
                level.sendParticles(ParticleTypes.END_ROD, true, true, c.x, c.y + 79, c.z, 30, 26, 1.5, 10, .06);
            });
        later(level, as, 30, () -> {
            level.playSound(null, c.x, c.y + 78, c.z, SoundEvents.BEACON_DEACTIVATE, SoundSource.HOSTILE, 5f, .45f);
            for (ServerPlayer p : as.riders(level)) {
                if (hit(level, as, p, 6f)) {
                    Vec3 out = flat(p.position().subtract(c));
                    if (out.lengthSqr() < .1) out = new Vec3(1, 0, 0);
                    SpellKit.pushPlayer(p, out.normalize().scale(1.35).add(0, .85, 0));
                }
            }
        });
    }
}
