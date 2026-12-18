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
 * The Astral Choir's 8 Cosmic moves (zero text, long-range particles and sound only): Choir Judgement, Prism Hail,
 * Harmonic Waves, Aurora Breath, Wing Sweep, Bellfall, Sky Chord (siege), Hymn Pulse (shake-off).
 */
public final class AstralChoirMoves {
    private AstralChoirMoves() {}

    private static final DustParticleOptions CYAN = new DustParticleOptions(0x70F2FF, 2.5f);
    private static final DustParticleOptions ROSE = new DustParticleOptions(0xFF9AC8, 2.5f);
    private static final DustParticleOptions AMETHYST = new DustParticleOptions(0xCC82FF, 2.5f);
    private static final DustParticleOptions WARN = new DustParticleOptions(0xFF6A94, 2.4f);
    private static final BlockParticleOption AMETHYST_BLOCK =
            new BlockParticleOption(ParticleTypes.BLOCK, Blocks.AMETHYST_BLOCK.defaultBlockState());

    static void cast(int move, ServerLevel level, Mob boss, ServerPlayer target) {
        if (!(boss instanceof AstralChoir ac)) return;
        if (WorldBossBodies.under(target) == ac) {
            shakeOff(level, ac);
            return;
        }
        if (flat(target.position().subtract(ac.position())).length() < 15) {
            bellfall(level, ac);
            return;
        }
        castFor(move % 5, level, ac, target);
    }

    public static void castFor(int move, ServerLevel level, Mob boss, ServerPlayer target) {
        if (!(boss instanceof AstralChoir ac)) return;
        switch (move) {
            case 0 -> choirJudgement(level, ac, target);
            case 1 -> prismHail(level, ac, target);
            case 2 -> harmonicWaves(level, ac);
            case 3 -> auroraBreath(level, ac, target);
            case 4 -> wingSweep(level, ac, target);
            case 5 -> bellfall(level, ac);
            case 6 -> siege(level, ac, target);
            default -> shakeOff(level, ac);
        }
    }

    private static Vec3 flat(Vec3 v) {
        return new Vec3(v.x, 0, v.z);
    }

    private static Vec3 forward(AstralChoir ac) {
        double a = Math.toRadians(ac.getYRot());
        return new Vec3(-Math.sin(a), 0, Math.cos(a));
    }

    private static void loudRing(ServerLevel level, Vec3 c, double r, DustParticleOptions p, int n) {
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n;
            level.sendParticles(p, true, true, c.x + Math.cos(a) * r, c.y + .3, c.z + Math.sin(a) * r, 1, 0, 0, 0, 0);
        }
    }

    private static void choirJudgement(ServerLevel level, AstralChoir ac, ServerPlayer target) {
        ac.brace(46);
        Vec3 dir = forward(ac), c = ac.position(), end = c.add(dir.scale(46));
        level.playSound(null, c.x, c.y + 42, c.z, SoundEvents.BELL_RESONATE, SoundSource.HOSTILE, 5f, .72f);
        for (int t = 0; t < 32; t += 4)
            later(level, ac, t + 1, () -> {
                for (double d = 6; d <= 46; d += 3) {
                    Vec3 q = c.add(dir.scale(d));
                    level.sendParticles(ROSE, true, true, q.x, q.y + .35, q.z, 3, 2.4, .1, 2.4, 0);
                }
            });
        later(level, ac, 19, () -> ac.swingForAttack(InteractionHand.MAIN_HAND));
        later(level, ac, 34, () -> {
            level.playSound(null, end.x, end.y, end.z, SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 5f, .8f);
            for (double d = 6; d <= 46; d += 3) {
                Vec3 q = c.add(dir.scale(d));
                level.sendParticles(ParticleTypes.END_ROD, true, true, q.x, q.y + 1.5, q.z, 18, 2.2, 1.8, 2.2, .12);
                level.sendParticles(AMETHYST, true, true, q.x, q.y + .7, q.z, 10, 2.2, .4, 2.2, 0);
            }
            area(level, c.add(dir.scale(23)), 28, p -> {
                if (SpellKit.distToSegment(p.position(), c, end) < 5.5 && hit(level, ac, p, 11.5f)) {
                    double keep = 1 - p.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
                    p.setDeltaMovement(p.getDeltaMovement().add(0, .82 * keep, 0));
                    p.needsSync = true;
                }
            });
        });
    }

    private static void prismHail(ServerLevel level, AstralChoir ac, ServerPlayer target) {
        ac.brace(34);
        var rng = level.getRandom();
        for (int k = 0; k < 7; k++) {
            double a = k * (Math.PI * 2 / 7) + rng.nextDouble() * .35;
            double r = k == 0 ? 0 : 6 + rng.nextDouble() * 12;
            Vec3 spot = target.position().add(Math.cos(a) * r, 0, Math.sin(a) * r);
            spot = new Vec3(spot.x, CastleCrab.ground(level, spot.x, spot.z, target.getY()), spot.z);
            Vec3 c = spot;
            int fuse = 28 + k * 4;
            final DustParticleOptions ringCol = k % 2 == 0 ? AMETHYST : CYAN;
            for (int t = 0; t < fuse; t += 4)
                later(level, ac, t + 1, () -> {
                    loudRing(level, c, 3.6, ringCol, 22);
                    level.sendParticles(ParticleTypes.END_ROD, true, true, c.x, c.y + 32, c.z, 4, .4, 20, .4, 0);
                });
            later(level, ac, fuse, () -> {
                level.sendParticles(AMETHYST_BLOCK, true, true, c.x, c.y + .8, c.z, 36, 1.5, .8, 1.5, .25);
                level.sendParticles(ParticleTypes.END_ROD, true, true, c.x, c.y + 1.0, c.z, 30, 1.4, .8, 1.4, .18);
                level.playSound(
                        null, c.x, c.y, c.z, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.HOSTILE, 3.5f, .7f);
                area(level, c, 3.8, p -> {
                    if (hit(level, ac, p, 8f)) {
                        p.addEffect(new MobEffectInstance(MobEffects.GLOWING, 80, 0, false, true), ac);
                        p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 1, false, true), ac);
                    }
                });
            });
        }
    }

    private static void harmonicWaves(ServerLevel level, AstralChoir ac) {
        ac.brace(80);
        Vec3 c = ac.position();
        var struck = new HashSet<UUID>();
        DustParticleOptions[] cols = {CYAN, AMETHYST, ROSE};
        for (int k = 0; k < 3; k++) {
            int start = 18 + k * 16;
            DustParticleOptions col = cols[k];
            final float pitch = .6f + k * .15f;
            for (int t = 0; t <= 28; t++) {
                int tick = t;
                later(level, ac, start + tick, () -> {
                    double r = 14 + tick * 1.3;
                    loudRing(level, c, r, col, 44);
                    if (tick == 0)
                        level.playSound(
                                null, c.x, c.y + 20, c.z, SoundEvents.BELL_RESONATE, SoundSource.HOSTILE, 5f, pitch);
                    area(level, c, r + 1.5, p -> {
                        double d = flat(p.position().subtract(c)).length();
                        if (d < r - 1.5 || !p.onGround() || !struck.add(p.getUUID())) return;
                        hit(level, ac, p, 7.5f);
                    });
                });
            }
            later(level, ac, start + 29, struck::clear);
        }
    }

    private static void auroraBreath(ServerLevel level, AstralChoir ac, ServerPlayer target) {
        ac.brace(60);
        Vec3 dir = forward(ac);
        level.playSound(
                null,
                ac.getX(),
                ac.getY() + 36,
                ac.getZ(),
                SoundEvents.AMETHYST_BLOCK_RESONATE,
                SoundSource.HOSTILE,
                5f,
                .55f);
        for (int t = 14; t <= 54; t += 4) {
            later(level, ac, t, () -> {
                for (double d = 6; d <= 42; d += 3.5) {
                    Vec3 q = ac.position().add(dir.scale(d));
                    double sp = d * .32;
                    level.sendParticles(CYAN, true, true, q.x, q.y + 1.4, q.z, 6, sp * .32, .8, sp * .32, 0);
                    level.sendParticles(ROSE, true, true, q.x, q.y + 1.8, q.z, 5, sp * .32, .8, sp * .32, 0);
                }
            });
            if ((t - 14) % 10 == 0)
                later(
                        level,
                        ac,
                        t,
                        () -> area(level, ac.position().add(dir.scale(21)), 25, p -> {
                            Vec3 to = flat(p.position().subtract(ac.position()));
                            double d = to.length();
                            if (d < 1 || d > 42 || to.normalize().dot(dir) < .82) return;
                            if (hit(level, ac, p, 2.5f)) {
                                p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0, false, true), ac);
                                p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 40, 0, false, true), ac);
                            }
                        }));
        }
    }

    private static void wingSweep(ServerLevel level, AstralChoir ac, ServerPlayer target) {
        Vec3 fwd = forward(ac), side = new Vec3(-fwd.z, 0, fwd.x);
        if (target.position().subtract(ac.position()).dot(side) < 0) side = side.scale(-1);
        Vec3 start = ac.position(), end = start.add(side.scale(26));
        for (int t = 0; t < 18; t += 4)
            later(level, ac, t + 1, () -> SpellKit.line(level, start.add(0, .35, 0), end.add(0, .35, 0), WARN, 1.4));
        Vec3 step = side.scale(.52);
        later(level, ac, 18, () -> ac.sweep(step, 50));
        var struck = new HashSet<UUID>();
        for (int t = 18; t <= 68; t += 4)
            later(
                    level,
                    ac,
                    t,
                    () -> area(level, ac.position(), 17, p -> {
                        if (struck.add(p.getUUID())) hit(level, ac, p, 12f);
                    }));
    }

    private static void bellfall(ServerLevel level, AstralChoir ac) {
        ac.brace(34);
        Vec3 c = ac.position();
        for (int t = 0; t < 30; t += 4) later(level, ac, t + 1, () -> loudRing(level, c, 16, WARN, 40));
        later(level, ac, 32, () -> {
            level.playSound(null, c.x, c.y + 12, c.z, SoundEvents.BELL_RESONATE, SoundSource.HOSTILE, 5.5f, .4f);
            level.sendParticles(ParticleTypes.END_ROD, true, true, c.x, c.y + 2, c.z, 120, 8, 2, 8, .18);
            loudRing(level, c, 16, AMETHYST, 48);
            area(level, c, 16.5, p -> hit(level, ac, p, 12f));
        });
    }

    static void siege(ServerLevel level, AstralChoir ac, ServerPlayer quarry) {
        Vec3 at = quarry.position();
        for (int t = 0; t < 38; t += 4)
            later(level, ac, t + 1, () -> {
                loudRing(level, at, 3.5, WARN, 20);
                level.sendParticles(ParticleTypes.END_ROD, true, true, at.x, at.y + 16, at.z, 10, .6, 12, .6, 0);
            });
        later(level, ac, 40, () -> {
            if (level.getGameRules().get(GameRules.MOB_GRIEFING)) {
                BlockPos feet = BlockPos.containing(at);
                for (int y = feet.getY(); y <= feet.getY() + 22; y++)
                    for (int dx = -2; dx <= 2; dx++)
                        for (int dz = -2; dz <= 2; dz++)
                            CastleCrab.smash(level, new BlockPos(feet.getX() + dx, y, feet.getZ() + dz), true, true);
            }
            level.sendParticles(ParticleTypes.END_ROD, true, true, at.x, at.y + 1, at.z, 80, 1.5, 2, 1.5, .2);
            level.playSound(null, at.x, at.y, at.z, SoundEvents.BELL_RESONATE, SoundSource.HOSTILE, 4.5f, .55f);
            area(level, at, 4, p -> hit(level, ac, p, 8f));
        });
    }

    static void shakeOff(ServerLevel level, AstralChoir ac) {
        Vec3 c = ac.position();
        for (int t = 0; t < 28; t += 4)
            later(level, ac, t + 1, () -> {
                loudRing(level, c.add(0, 38.5, 0), 20, WARN, 32);
                level.sendParticles(ParticleTypes.END_ROD, true, true, c.x, c.y + 40, c.z, 26, 16, 2, 16, .06);
            });
        later(level, ac, 30, () -> {
            level.playSound(null, c.x, c.y + 38, c.z, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.HOSTILE, 5f, .5f);
            for (ServerPlayer p : ac.riders(level)) {
                if (hit(level, ac, p, 6f)) {
                    Vec3 out = flat(p.position().subtract(c));
                    if (out.lengthSqr() < .1) out = new Vec3(1, 0, 0);
                    SpellKit.pushPlayer(p, out.normalize().scale(1.35).add(0, .82, 0));
                }
            }
        });
    }
}
