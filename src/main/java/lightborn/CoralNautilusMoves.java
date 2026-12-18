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
 * The Coral Nautilus's 8 moves (zero text, long-range particles and sound only): Tentacle Crush, Pearl Barrage,
 * Tidal Shock, Boiling Vents, Reef Roll, Abyssal Drop, Geyser Breach (siege), Coral Burst (shake-off).
 */
public final class CoralNautilusMoves {
    private CoralNautilusMoves() {}

    private static final DustParticleOptions AQUA = new DustParticleOptions(0x52EFE8, 2.4f);
    private static final DustParticleOptions PINK = new DustParticleOptions(0xFF7EC2, 2.3f);
    private static final DustParticleOptions WARN = new DustParticleOptions(0xFF5A6E, 2.2f);
    private static final BlockParticleOption PRISMARINE =
            new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PRISMARINE.defaultBlockState());

    static void cast(int move, ServerLevel level, Mob boss, ServerPlayer target) {
        if (!(boss instanceof CoralNautilus cn)) return;
        if (WorldBossBodies.under(target) == cn) {
            shakeOff(level, cn);
            return;
        }
        if (flat(target.position().subtract(cn.position())).length() < 12) {
            abyssalDrop(level, cn);
            return;
        }
        castFor(move % 5, level, cn, target);
    }

    public static void castFor(int move, ServerLevel level, Mob boss, ServerPlayer target) {
        if (!(boss instanceof CoralNautilus cn)) return;
        switch (move) {
            case 0 -> tentacleCrush(level, cn, target);
            case 1 -> pearlBarrage(level, cn, target);
            case 2 -> tidalShock(level, cn);
            case 3 -> boilingVents(level, cn, target);
            case 4 -> reefRoll(level, cn, target);
            case 5 -> abyssalDrop(level, cn);
            case 6 -> siege(level, cn, target);
            default -> shakeOff(level, cn);
        }
    }

    private static Vec3 flat(Vec3 v) {
        return new Vec3(v.x, 0, v.z);
    }

    private static Vec3 forward(CoralNautilus cn) {
        double a = Math.toRadians(cn.getYRot());
        return new Vec3(-Math.sin(a), 0, Math.cos(a));
    }

    private static void loudRing(ServerLevel level, Vec3 c, double r, DustParticleOptions p, int n) {
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n;
            level.sendParticles(p, true, true, c.x + Math.cos(a) * r, c.y + .25, c.z + Math.sin(a) * r, 1, 0, 0, 0, 0);
        }
    }

    private static void tentacleCrush(ServerLevel level, CoralNautilus cn, ServerPlayer target) {
        cn.brace(44);
        Vec3 dir = forward(cn), c = cn.position(), end = c.add(dir.scale(32));
        level.playSound(null, c.x, c.y + 14, c.z, SoundEvents.ELDER_GUARDIAN_CURSE, SoundSource.HOSTILE, 2.5f, .7f);
        for (int t = 0; t < 32; t += 4)
            later(level, cn, t + 1, () -> {
                for (double d = 4; d <= 32; d += 2) {
                    Vec3 q = c.add(dir.scale(d));
                    level.sendParticles(PINK, true, true, q.x, q.y + .3, q.z, 2, 1.8, .1, 1.8, 0);
                }
            });
        later(level, cn, 19, () -> cn.swingForAttack(InteractionHand.MAIN_HAND));
        later(level, cn, 34, () -> {
            level.playSound(null, end.x, end.y, end.z, SoundEvents.GENERIC_SPLASH, SoundSource.HOSTILE, 4.5f, .48f);
            for (double d = 4; d <= 32; d += 2.2) {
                Vec3 q = c.add(dir.scale(d));
                level.sendParticles(ParticleTypes.SPLASH, true, true, q.x, q.y + .8, q.z, 20, 1.6, .8, 1.6, .18);
                level.sendParticles(ParticleTypes.GLOW, true, true, q.x, q.y + 1.0, q.z, 6, 1.2, .5, 1.2, .08);
            }
            area(level, c.add(dir.scale(16)), 20, p -> {
                if (SpellKit.distToSegment(p.position(), c, end) < 4.8 && hit(level, cn, p, 8.4f)) {
                    double keep = 1 - p.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
                    p.setDeltaMovement(p.getDeltaMovement().add(0, .72 * keep, 0));
                    p.needsSync = true;
                }
            });
        });
    }

    private static void pearlBarrage(ServerLevel level, CoralNautilus cn, ServerPlayer target) {
        cn.brace(32);
        var rng = level.getRandom();
        boolean grief = level.getGameRules().get(GameRules.MOB_GRIEFING);
        for (int k = 0; k < 6; k++) {
            double a = k * (Math.PI * 2 / 6) + rng.nextDouble() * .4;
            double r = k == 0 ? 0 : 4 + rng.nextDouble() * 8;
            Vec3 spot = target.position().add(Math.cos(a) * r, 0, Math.sin(a) * r);
            spot = new Vec3(spot.x, CastleCrab.ground(level, spot.x, spot.z, target.getY()), spot.z);
            Vec3 c = spot;
            int fuse = 26 + k * 5;
            for (int t = 0; t < fuse; t += 4) later(level, cn, t + 1, () -> loudRing(level, c, 3.0, AQUA, 20));
            later(level, cn, fuse, () -> {
                level.sendParticles(ParticleTypes.GLOW, true, true, c.x, c.y + .8, c.z, 36, 1.4, .8, 1.4, .18);
                level.sendParticles(PRISMARINE, true, true, c.x, c.y + .6, c.z, 30, 1.2, .6, 1.2, .22);
                level.playSound(
                        null, c.x, c.y, c.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 3f, .85f);
                if (grief) {
                    var bp = BlockPos.containing(c);
                    for (int dx = -2; dx <= 2; dx++)
                        for (int dz = -2; dz <= 2; dz++)
                            for (int dy = 0; dy <= 2; dy++)
                                if (dx * dx + dz * dz <= 4)
                                    CastleCrab.smash(level, bp.offset(dx, dy, dz), false, false);
                }
                area(level, c, 3.2, p -> hit(level, cn, p, 6f));
            });
        }
    }

    private static void tidalShock(ServerLevel level, CoralNautilus cn) {
        cn.brace(72);
        Vec3 c = cn.position();
        var struck = new HashSet<UUID>();
        for (int k = 0; k < 3; k++) {
            int start = 18 + k * 14;
            final DustParticleOptions ringCol = k % 2 == 0 ? AQUA : PINK;
            for (int t = 0; t <= 24; t++) {
                int tick = t;
                later(level, cn, start + tick, () -> {
                    double r = 12 + tick * 1.0;
                    loudRing(level, c, r, ringCol, 36);
                    if (tick == 0)
                        level.playSound(
                                null, c.x, c.y, c.z, SoundEvents.GENERIC_SPLASH, SoundSource.HOSTILE, 3.5f, .6f);
                    area(level, c, r + 1.2, p -> {
                        double d = flat(p.position().subtract(c)).length();
                        if (d < r - 1.2 || !p.onGround() || !struck.add(p.getUUID())) return;
                        hit(level, cn, p, 5.4f);
                    });
                });
            }
            later(level, cn, start + 25, struck::clear);
        }
    }

    private static void boilingVents(ServerLevel level, CoralNautilus cn, ServerPlayer target) {
        cn.brace(58);
        Vec3 c = cn.position().add(0, 12, 0), dir = forward(cn);
        level.playSound(null, c.x, c.y, c.z, SoundEvents.BUBBLE_COLUMN_WHIRLPOOL_AMBIENT, SoundSource.HOSTILE, 4f, .5f);
        for (int t = 14; t <= 54; t += 4) {
            later(level, cn, t, () -> {
                for (double d = 4; d <= 32; d += 3) {
                    Vec3 q = cn.position().add(dir.scale(d));
                    double spread = d * .36;
                    level.sendParticles(
                            ParticleTypes.BUBBLE_POP,
                            true,
                            true,
                            q.x,
                            q.y + 1.2,
                            q.z,
                            12,
                            spread * .35,
                            .8,
                            spread * .35,
                            .06);
                    level.sendParticles(AQUA, true, true, q.x, q.y + 1.0, q.z, 4, spread * .3, .5, spread * .3, 0);
                }
            });
            if ((t - 14) % 10 == 0)
                later(
                        level,
                        cn,
                        t,
                        () -> area(level, cn.position().add(dir.scale(16)), 20, p -> {
                            Vec3 to = flat(p.position().subtract(cn.position()));
                            double d = to.length();
                            if (d < 1 || d > 32 || to.normalize().dot(dir) < .82) return;
                            if (hit(level, cn, p, 1.8f)) {
                                p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 1, false, true), cn);
                                p.addEffect(new MobEffectInstance(MobEffects.GLOWING, 60, 0, false, true), cn);
                            }
                        }));
        }
    }

    private static void reefRoll(ServerLevel level, CoralNautilus cn, ServerPlayer target) {
        Vec3 fwd = forward(cn);
        Vec3 side = new Vec3(-fwd.z, 0, fwd.x);
        if (target.position().subtract(cn.position()).dot(side) < 0) side = side.scale(-1);
        Vec3 start = cn.position(), end = start.add(side.scale(24));
        for (int t = 0; t < 18; t += 4)
            later(level, cn, t + 1, () -> SpellKit.line(level, start.add(0, .3, 0), end.add(0, .3, 0), WARN, 1.2));
        Vec3 step = side.scale(.52);
        later(level, cn, 18, () -> cn.roll(step, 46));
        var struck = new HashSet<UUID>();
        for (int t = 18; t <= 64; t += 4)
            later(
                    level,
                    cn,
                    t,
                    () -> area(level, cn.position(), 13, p -> {
                        if (struck.add(p.getUUID())) hit(level, cn, p, 9.6f);
                    }));
    }

    private static void abyssalDrop(ServerLevel level, CoralNautilus cn) {
        cn.brace(32);
        Vec3 c = cn.position();
        for (int t = 0; t < 28; t += 4) later(level, cn, t + 1, () -> loudRing(level, c, 13, WARN, 36));
        later(level, cn, 30, () -> {
            level.playSound(null, c.x, c.y, c.z, SoundEvents.GENERIC_SPLASH, SoundSource.HOSTILE, 4.5f, .38f);
            level.sendParticles(ParticleTypes.GLOW, true, true, c.x, c.y + 1, c.z, 90, 6, 1, 6, .15);
            loudRing(level, c, 13, AQUA, 44);
            area(level, c, 13.5, p -> hit(level, cn, p, 9.6f));
        });
    }

    static void siege(ServerLevel level, CoralNautilus cn, ServerPlayer quarry) {
        Vec3 at = quarry.position();
        for (int t = 0; t < 38; t += 4)
            later(level, cn, t + 1, () -> {
                loudRing(level, at, 3.0, WARN, 18);
                level.sendParticles(ParticleTypes.GLOW, true, true, at.x, at.y + 12, at.z, 8, .5, 10, .5, 0);
            });
        later(level, cn, 40, () -> {
            if (level.getGameRules().get(GameRules.MOB_GRIEFING)) {
                BlockPos feet = BlockPos.containing(at);
                for (int y = feet.getY(); y <= feet.getY() + 18; y++)
                    for (int dx = -2; dx <= 2; dx++)
                        for (int dz = -2; dz <= 2; dz++)
                            CastleCrab.smash(level, new BlockPos(feet.getX() + dx, y, feet.getZ() + dz), true, true);
            }
            level.sendParticles(ParticleTypes.SPLASH, true, true, at.x, at.y + 1, at.z, 80, 1.5, 1.5, 1.5, .2);
            level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_SPLASH, SoundSource.HOSTILE, 3.5f, .6f);
            area(level, at, 3.5, p -> hit(level, cn, p, 6f));
        });
    }

    static void shakeOff(ServerLevel level, CoralNautilus cn) {
        Vec3 c = cn.position();
        for (int t = 0; t < 28; t += 4)
            later(level, cn, t + 1, () -> {
                loudRing(level, c.add(0, 25.2, 0), 11, WARN, 24);
                level.sendParticles(ParticleTypes.GLOW, true, true, c.x, c.y + 26, c.z, 18, 9, 1, 9, .05);
            });
        later(level, cn, 30, () -> {
            level.playSound(null, c.x, c.y + 25, c.z, SoundEvents.CONDUIT_DEACTIVATE, SoundSource.HOSTILE, 4f, .6f);
            level.sendParticles(ParticleTypes.SPLASH, true, true, c.x, c.y + 26, c.z, 90, 10, 1.5, 10, .18);
            for (ServerPlayer p : cn.riders(level)) {
                if (hit(level, cn, p, 4.8f)) {
                    Vec3 out = flat(p.position().subtract(c));
                    if (out.lengthSqr() < .1) out = new Vec3(1, 0, 0);
                    SpellKit.pushPlayer(p, out.normalize().scale(1.25).add(0, .75, 0));
                }
            }
        });
    }
}
