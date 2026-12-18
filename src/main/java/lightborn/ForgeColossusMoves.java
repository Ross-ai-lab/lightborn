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
 * The Forge Colossus's 8 moves (zero text, long-range particles and sound only): Hammer Drop, Slag Mortar,
 * Quake Waves, Bellows Blast, Shoulder Charge, Crucible Slam, Molten Breach (siege), Furnace Vent (shake-off).
 */
public final class ForgeColossusMoves {
    private ForgeColossusMoves() {}

    private static final DustParticleOptions MOLTEN = new DustParticleOptions(0xFF8A24, 2.5f);
    private static final DustParticleOptions GOLD = new DustParticleOptions(0xFFE07A, 2.3f);
    private static final DustParticleOptions WARN = new DustParticleOptions(0xFF4228, 2.3f);
    private static final BlockParticleOption BASALT =
            new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BASALT.defaultBlockState());

    static void cast(int move, ServerLevel level, Mob boss, ServerPlayer target) {
        if (!(boss instanceof ForgeColossus fc)) return;
        if (WorldBossBodies.under(target) == fc) {
            shakeOff(level, fc);
            return;
        }
        if (flat(target.position().subtract(fc.position())).length() < 12) {
            crucibleSlam(level, fc);
            return;
        }
        castFor(move % 5, level, fc, target);
    }

    public static void castFor(int move, ServerLevel level, Mob boss, ServerPlayer target) {
        if (!(boss instanceof ForgeColossus fc)) return;
        switch (move) {
            case 0 -> hammerDrop(level, fc, target);
            case 1 -> slagMortar(level, fc, target);
            case 2 -> quakeWaves(level, fc);
            case 3 -> bellowsBlast(level, fc, target);
            case 4 -> shoulderCharge(level, fc, target);
            case 5 -> crucibleSlam(level, fc);
            case 6 -> siege(level, fc, target);
            default -> shakeOff(level, fc);
        }
    }

    private static Vec3 flat(Vec3 v) {
        return new Vec3(v.x, 0, v.z);
    }

    private static Vec3 forward(ForgeColossus fc) {
        double a = Math.toRadians(fc.getYRot());
        return new Vec3(-Math.sin(a), 0, Math.cos(a));
    }

    private static void loudRing(ServerLevel level, Vec3 c, double r, DustParticleOptions p, int n) {
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n;
            level.sendParticles(p, true, true, c.x + Math.cos(a) * r, c.y + .25, c.z + Math.sin(a) * r, 1, 0, 0, 0, 0);
        }
    }

    private static void hammerDrop(ServerLevel level, ForgeColossus fc, ServerPlayer target) {
        fc.brace(44);
        Vec3 dir = forward(fc), c = fc.position(), end = c.add(dir.scale(32));
        level.playSound(null, c.x, c.y + 18, c.z, SoundEvents.ANVIL_USE, SoundSource.HOSTILE, 3.5f, .45f);
        for (int t = 0; t < 32; t += 4)
            later(level, fc, t + 1, () -> {
                for (double d = 4; d <= 32; d += 2) {
                    Vec3 q = c.add(dir.scale(d));
                    level.sendParticles(WARN, true, true, q.x, q.y + .3, q.z, 2, 1.8, .1, 1.8, 0);
                }
            });
        later(level, fc, 19, () -> fc.swingForAttack(InteractionHand.MAIN_HAND));
        later(level, fc, 34, () -> {
            level.playSound(null, end.x, end.y, end.z, SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 4.5f, .4f);
            level.playSound(
                    null, end.x, end.y, end.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 3.5f, .6f);
            for (double d = 4; d <= 32; d += 2.2) {
                Vec3 q = c.add(dir.scale(d));
                level.sendParticles(ParticleTypes.FLAME, true, true, q.x, q.y + .6, q.z, 18, 1.6, .6, 1.6, .1);
                level.sendParticles(BASALT, true, true, q.x, q.y + .5, q.z, 16, 1.4, .4, 1.4, .2);
            }
            area(level, c.add(dir.scale(16)), 20, p -> {
                if (SpellKit.distToSegment(p.position(), c, end) < 4.5 && hit(level, fc, p, 8.4f)) {
                    double keep = 1 - p.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
                    p.setDeltaMovement(p.getDeltaMovement().add(0, .75 * keep, 0));
                    p.needsSync = true;
                }
            });
        });
    }

    private static void slagMortar(ServerLevel level, ForgeColossus fc, ServerPlayer target) {
        fc.brace(32);
        var rng = level.getRandom();
        boolean grief = level.getGameRules().get(GameRules.MOB_GRIEFING);
        for (int k = 0; k < 6; k++) {
            double a = k * (Math.PI * 2 / 6) + rng.nextDouble() * .4;
            double r = k == 0 ? 0 : 4 + rng.nextDouble() * 8;
            Vec3 spot = target.position().add(Math.cos(a) * r, 0, Math.sin(a) * r);
            spot = new Vec3(spot.x, CastleCrab.ground(level, spot.x, spot.z, target.getY()), spot.z);
            Vec3 c = spot;
            int fuse = 26 + k * 5;
            for (int t = 0; t < fuse; t += 4) later(level, fc, t + 1, () -> loudRing(level, c, 3.0, MOLTEN, 20));
            later(level, fc, fuse, () -> {
                level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, true, true, c.x, c.y + .6, c.z, 1, 0, 0, 0, 0);
                level.sendParticles(ParticleTypes.FLAME, true, true, c.x, c.y + .8, c.z, 40, 1.5, .8, 1.5, .15);
                level.playSound(
                        null, c.x, c.y, c.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 3f, .65f);
                if (grief) {
                    var bp = BlockPos.containing(c);
                    for (int dx = -2; dx <= 2; dx++)
                        for (int dz = -2; dz <= 2; dz++)
                            for (int dy = 0; dy <= 2; dy++)
                                if (dx * dx + dz * dz <= 4)
                                    CastleCrab.smash(level, bp.offset(dx, dy, dz), false, false);
                }
                area(level, c, 3.2, p -> {
                    if (hit(level, fc, p, 6f)) Bosses.ignite(fc, p, 3);
                });
            });
        }
    }

    private static void quakeWaves(ServerLevel level, ForgeColossus fc) {
        fc.brace(72);
        Vec3 c = fc.position();
        var struck = new HashSet<UUID>();
        for (int k = 0; k < 3; k++) {
            int start = 18 + k * 14;
            final DustParticleOptions ringCol = k % 2 == 0 ? MOLTEN : GOLD;
            for (int t = 0; t <= 24; t++) {
                int tick = t;
                later(level, fc, start + tick, () -> {
                    double r = 12 + tick * 1.0;
                    loudRing(level, c, r, ringCol, 36);
                    if (tick == 0)
                        level.playSound(null, c.x, c.y, c.z, SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 3.5f, .5f);
                    area(level, c, r + 1.2, p -> {
                        double d = flat(p.position().subtract(c)).length();
                        if (d < r - 1.2 || !p.onGround() || !struck.add(p.getUUID())) return;
                        hit(level, fc, p, 5.4f);
                    });
                });
            }
            later(level, fc, start + 25, struck::clear);
        }
    }

    private static void bellowsBlast(ServerLevel level, ForgeColossus fc, ServerPlayer target) {
        fc.brace(58);
        Vec3 c = fc.position().add(0, 14, 0), dir = forward(fc);
        level.playSound(null, c.x, c.y, c.z, SoundEvents.BLAZE_AMBIENT, SoundSource.HOSTILE, 4f, .45f);
        for (int t = 14; t <= 54; t += 4) {
            later(level, fc, t, () -> {
                for (double d = 4; d <= 34; d += 3) {
                    Vec3 q = fc.position().add(dir.scale(d));
                    double spread = d * .36;
                    level.sendParticles(
                            ParticleTypes.FLAME,
                            true,
                            true,
                            q.x,
                            q.y + 1.2,
                            q.z,
                            12,
                            spread * .35,
                            .8,
                            spread * .35,
                            .05);
                }
            });
            if ((t - 14) % 10 == 0)
                later(
                        level,
                        fc,
                        t,
                        () -> area(level, fc.position().add(dir.scale(17)), 20, p -> {
                            Vec3 to = flat(p.position().subtract(fc.position()));
                            double d = to.length();
                            if (d < 1 || d > 34 || to.normalize().dot(dir) < .82) return;
                            if (hit(level, fc, p, 1.8f)) {
                                Bosses.ignite(fc, p, 2);
                                p.setDeltaMovement(p.getDeltaMovement().add(dir.scale(.45)));
                                p.needsSync = true;
                            }
                        }));
        }
    }

    private static void shoulderCharge(ServerLevel level, ForgeColossus fc, ServerPlayer target) {
        Vec3 dir = forward(fc);
        Vec3 start = fc.position(), end = start.add(dir.scale(24));
        for (int t = 0; t < 18; t += 4)
            later(level, fc, t + 1, () -> SpellKit.line(level, start.add(0, .3, 0), end.add(0, .3, 0), WARN, 1.2));
        later(level, fc, 18, () -> fc.rush(dir.scale(.52), 46));
        var struck = new HashSet<UUID>();
        for (int t = 18; t <= 64; t += 4)
            later(
                    level,
                    fc,
                    t,
                    () -> area(level, fc.position(), 13, p -> {
                        if (struck.add(p.getUUID())) hit(level, fc, p, 9.6f);
                    }));
    }

    private static void crucibleSlam(ServerLevel level, ForgeColossus fc) {
        fc.brace(32);
        Vec3 c = fc.position();
        for (int t = 0; t < 28; t += 4) later(level, fc, t + 1, () -> loudRing(level, c, 13, WARN, 36));
        later(level, fc, 30, () -> {
            level.playSound(null, c.x, c.y, c.z, SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 4.5f, .35f);
            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, true, true, c.x, c.y + 1, c.z, 3, 5, 1, 5, 0);
            loudRing(level, c, 13, MOLTEN, 44);
            area(level, c, 13.5, p -> hit(level, fc, p, 9.6f));
        });
    }

    static void siege(ServerLevel level, ForgeColossus fc, ServerPlayer quarry) {
        Vec3 at = quarry.position();
        for (int t = 0; t < 38; t += 4)
            later(level, fc, t + 1, () -> {
                loudRing(level, at, 3.0, WARN, 18);
                level.sendParticles(ParticleTypes.FLAME, true, true, at.x, at.y + 12, at.z, 8, .5, 10, .5, 0);
            });
        later(level, fc, 40, () -> {
            if (level.getGameRules().get(GameRules.MOB_GRIEFING)) {
                BlockPos feet = BlockPos.containing(at);
                for (int y = feet.getY(); y <= feet.getY() + 18; y++)
                    for (int dx = -2; dx <= 2; dx++)
                        for (int dz = -2; dz <= 2; dz++)
                            CastleCrab.smash(level, new BlockPos(feet.getX() + dx, y, feet.getZ() + dz), true, true);
            }
            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, true, true, at.x, at.y + 1, at.z, 2, 1, 1, 1, 0);
            level.playSound(
                    null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 3.5f, .55f);
            area(level, at, 3.5, p -> hit(level, fc, p, 6f));
        });
    }

    static void shakeOff(ServerLevel level, ForgeColossus fc) {
        Vec3 c = fc.position();
        for (int t = 0; t < 28; t += 4)
            later(level, fc, t + 1, () -> {
                loudRing(level, c.add(0, 34.5, 0), 14, WARN, 28);
                level.sendParticles(ParticleTypes.LARGE_SMOKE, true, true, c.x, c.y + 35, c.z, 20, 12, 1, 8, .05);
            });
        later(level, fc, 30, () -> {
            level.playSound(null, c.x, c.y + 34, c.z, SoundEvents.BLAZE_SHOOT, SoundSource.HOSTILE, 4f, .5f);
            level.sendParticles(ParticleTypes.FLAME, true, true, c.x, c.y + 35, c.z, 90, 14, 1.5, 9, .15);
            for (ServerPlayer p : fc.riders(level)) {
                if (hit(level, fc, p, 4.8f)) {
                    Vec3 out = flat(p.position().subtract(c));
                    if (out.lengthSqr() < .1) out = new Vec3(1, 0, 0);
                    SpellKit.pushPlayer(p, out.normalize().scale(1.25).add(0, .75, 0));
                    p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 0, false, true), fc);
                }
            }
        });
    }
}
