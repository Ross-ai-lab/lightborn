package lightborn;

import static lightborn.BossAbilities.area;
import static lightborn.BossAbilities.hit;
import static lightborn.BossAbilities.later;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * The Temple Mammoth's moves (owner, 2026-12-14): Tusk Sweep (wide ivory crescent slash ahead), Sandstone Stampede
 * (crushing forward charge), Brazier Barrage (flaming temple meteors), Earthshaker Stomp (expanding sandstone rings)
 * and Sandstorm Trunk Blast, plus Trample Drop under its belly, Tusk Breach for hiding players, and Temple Quake to
 * buck riders off. Damage matches the post-nerf Castle Crab and Star Whale; all warnings are long-range sound and
 * particles only (no text).
 */
public final class TempleMammothMoves {
    private TempleMammothMoves() {}

    private static final DustParticleOptions GOLD = new DustParticleOptions(0xF5B942, 2.3f);
    private static final DustParticleOptions SAND_WARN = new DustParticleOptions(0xFF7B3A, 2.3f);
    private static final DustParticleOptions DUNE = new DustParticleOptions(0xE8C882, 2.4f);
    private static final BlockParticleOption SANDSTONE =
            new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SANDSTONE.defaultBlockState());
    private static final BlockParticleOption SAND =
            new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SAND.defaultBlockState());

    private static final int SWING_LEAD = 15;

    static void cast(int move, ServerLevel level, Mob boss, ServerPlayer target) {
        if (!(boss instanceof TempleMammoth m)) return;
        if (WorldBossBodies.under(target) == m) {
            shakeOff(level, m);
            return;
        }
        if (flat(target.position().subtract(m.position())).length() < 12) {
            trampleDrop(level, m);
            return;
        }
        double off = Math.abs(offAngle(m, target.position()));
        switch (move % 5) {
            case 0 -> {
                if (off <= 60) tuskSweep(level, m, target);
                else earthshaker(level, m);
            }
            case 1 -> brazierBarrage(level, m, target);
            case 2 -> earthshaker(level, m);
            case 3 -> {
                if (off <= 50) sandstorm(level, m, target);
                else brazierBarrage(level, m, target);
            }
            default -> {
                if (off <= 55) stampede(level, m, target);
                else if (off <= 125) tuskSweep(level, m, target);
                else earthshaker(level, m);
            }
        }
    }

    public static void castFor(int move, ServerLevel level, Mob boss, ServerPlayer target) {
        if (!(boss instanceof TempleMammoth m)) return;
        switch (move) {
            case 0 -> tuskSweep(level, m, target);
            case 1 -> brazierBarrage(level, m, target);
            case 2 -> earthshaker(level, m);
            case 3 -> sandstorm(level, m, target);
            case 4 -> stampede(level, m, target);
            case 5 -> trampleDrop(level, m);
            case 6 -> siege(level, m, target);
            default -> shakeOff(level, m);
        }
    }

    // ---------------------------------------------------------------- helpers

    private static Vec3 flat(Vec3 v) {
        return v.multiply(1, 0, 1);
    }

    private static Vec3 dir(Vec3 v) {
        Vec3 f = flat(v);
        return f.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : f.normalize();
    }

    private static void blowAt(ServerLevel level, TempleMammoth m, int hitTick) {
        later(level, m, Math.max(1, hitTick - SWING_LEAD), () -> m.swingForAttack(InteractionHand.MAIN_HAND));
    }

    private static double offAngle(TempleMammoth m, Vec3 at) {
        Vec3 d = dir(at.subtract(m.position()));
        return Mth.wrapDegrees(Math.toDegrees(Math.atan2(-d.x, d.z)) - m.getYRot());
    }

    private static Vec3 aim(TempleMammoth m, Vec3 at) {
        double off = Mth.clamp(offAngle(m, at), -25, 25);
        return dir(Vec3.directionFromRotation(0, (float) (m.getYRot() + off)));
    }

    private static void play(ServerLevel level, Vec3 at, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, at.x, at.y, at.z, sound, SoundSource.HOSTILE, volume, pitch);
    }

    private static Vec3 ground(ServerLevel level, Vec3 at) {
        var feet = SpellKit.standing(level, at);
        return feet != null ? Vec3.atBottomCenterOf(feet) : at;
    }

    private static boolean griefing(ServerLevel level) {
        return level.getGameRules().get(GameRules.MOB_GRIEFING);
    }

    private static void emit(
            ServerLevel level,
            ParticleOptions p,
            double x,
            double y,
            double z,
            int count,
            double dx,
            double dy,
            double dz,
            double speed) {
        level.sendParticles(p, true, true, x, y, z, count, dx, dy, dz, speed);
    }

    private static void line(ServerLevel level, Vec3 a, Vec3 b, ParticleOptions p, double spacing) {
        double len = a.distanceTo(b);
        int n = Math.max(1, (int) (len / spacing));
        for (int i = 0; i <= n; i++) {
            Vec3 q = a.lerp(b, i / (double) n);
            emit(level, p, q.x, q.y, q.z, 1, 0, 0, 0, 0);
        }
    }

    private static void ring(ServerLevel level, Vec3 c, double r, ParticleOptions p, int points) {
        for (int i = 0; i < points; i++) {
            double a = i * Math.PI * 2 / points;
            emit(level, p, c.x + Math.cos(a) * r, c.y, c.z + Math.sin(a) * r, 1, 0, 0, 0, 0);
        }
    }

    private static void outline(
            ServerLevel level, Vec3 a, Vec3 along, double length, double half, DustParticleOptions d) {
        Vec3 side = new Vec3(-along.z, 0, along.x).scale(half), end = a.add(along.scale(length));
        Vec3 up = new Vec3(0, .25, 0);
        line(level, a.add(side).add(up), end.add(side).add(up), d, .8);
        line(level, a.subtract(side).add(up), end.subtract(side).add(up), d, .8);
        line(level, end.add(side).add(up), end.subtract(side).add(up), d, .8);
        line(level, a.add(side).add(up), a.subtract(side).add(up), d, .8);
    }

    private static void smashBall(ServerLevel level, Vec3 c, double r, boolean ground) {
        if (!griefing(level)) return;
        int n = (int) Math.ceil(r), shown = 0;
        var pos = new BlockPos.MutableBlockPos();
        for (int dx = -n; dx <= n; dx++)
            for (int dy = 0; dy <= n + 1; dy++)
                for (int dz = -n; dz <= n; dz++) {
                    if (dx * dx + dy * dy * .5 + dz * dz > r * r) continue;
                    pos.set(Math.floor(c.x) + dx, Math.floor(c.y) + dy, Math.floor(c.z) + dz);
                    if (CastleCrab.smash(level, pos, ground, shown % 3 == 0)) shown++;
                }
    }

    private static void push(ServerPlayer p, Vec3 away, double strength, double lift) {
        double keep = 1 - p.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
        p.setDeltaMovement(p.getDeltaMovement().add(away.scale(strength * keep)).add(0, lift * keep, 0));
        p.needsSync = true;
    }

    // ---------------------------------------------------------------- moves

    /**
     * Tusk Sweep (signature): draws a sweeping 120-degree golden crescent 12 to 34 blocks ahead of the mammoth; then its
     * massive ivory tusks slash right across the arc, throwing everything skyward and smashing what is built there.
     */
    private static void tuskSweep(ServerLevel level, TempleMammoth m, ServerPlayer target) {
        m.brace(50);
        Vec3 along = aim(m, target.position());
        Vec3 c = ground(level, m.position());
        double base = Math.atan2(along.z, along.x), spread = Math.toRadians(60), inner = 12, outer = 34;
        play(level, m.position().add(0, 16, 0), SoundEvents.RAVAGER_ROAR, 4.5f, .4f);
        for (int t = 0; t < 32; t += 3)
            later(level, m, t, () -> {
                for (int i = 0; i <= 24; i++) {
                    double a = base - spread + (2 * spread * i / 24.0);
                    emit(
                            level,
                            SAND_WARN,
                            c.x + Math.cos(a) * outer,
                            c.y + .3,
                            c.z + Math.sin(a) * outer,
                            1,
                            0,
                            0,
                            0,
                            0);
                    emit(level, GOLD, c.x + Math.cos(a) * inner, c.y + .3, c.z + Math.sin(a) * inner, 1, 0, 0, 0, 0);
                }
                for (double a : new double[] {base - spread, base + spread})
                    line(
                            level,
                            c.add(Math.cos(a) * inner, .3, Math.sin(a) * inner),
                            c.add(Math.cos(a) * outer, .3, Math.sin(a) * outer),
                            GOLD,
                            .9);
            });
        blowAt(level, m, 32);
        later(level, m, 32, () -> {
            for (int i = 0; i <= 14; i++) {
                double a = base - spread + (2 * spread * i / 14.0);
                Vec3 mid = ground(level, c.add(Math.cos(a) * 24, 0, Math.sin(a) * 24));
                emit(level, SANDSTONE, mid.x, mid.y + 1, mid.z, 24, 2, .8, 2, .3);
                emit(level, GOLD, mid.x, mid.y + 1.5, mid.z, 10, 1.5, .8, 1.5, 0);
                if (i % 3 == 0) emit(level, ParticleTypes.EXPLOSION, mid.x, mid.y + 1, mid.z, 2, 1, .3, 1, 0);
                smashBall(level, mid, 3.0, false);
            }
            play(level, c.add(along.scale(22)), SoundEvents.GENERIC_EXPLODE.value(), 4.5f, .5f);
            play(level, c.add(along.scale(22)), SoundEvents.ANVIL_LAND, 3.5f, .45f);
            area(level, c, outer + 1, p -> {
                Vec3 rel = flat(p.position().subtract(c));
                double dist = rel.length();
                if (dist < inner - 1 || dist > outer + 1) return;
                double diff = Math.abs(Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(rel.z, rel.x) - base)));
                if (diff > 62) return;
                if (hit(level, m, p, 8.4f)) push(p, dir(rel), .9, .9);
            });
        });
    }

    /** Sandstone Stampede: lowers its tusks and charges 28 blocks straight ahead, crushing everything in its path. */
    private static void stampede(ServerLevel level, TempleMammoth m, ServerPlayer target) {
        m.brace(32);
        Vec3 along = aim(m, target.position());
        Vec3 start = ground(level, m.position());
        double length = 28, half = 14;
        play(level, m.position().add(0, 16, 0), SoundEvents.RAVAGER_ROAR, 4.5f, .35f);
        for (int t = 0; t < 30; t += 3)
            later(level, m, t, () -> outline(level, start, along, length + 8, half, SAND_WARN));
        Set<UUID> struck = new HashSet<>();
        later(level, m, 30, () -> {
            m.charge(along.scale(.55), 50);
            play(level, m.position(), SoundEvents.RAVAGER_STEP, 5f, .3f);
        });
        for (int t = 30; t <= 80; t++) {
            int tick = t;
            later(level, m, t, () -> {
                Vec3 c = m.position();
                emit(level, SAND, c.x, c.y + .6, c.z, 26, 12, .5, 12, .25);
                if (tick % 4 == 0) play(level, c, SoundEvents.RAVAGER_STEP, 4.5f, .35f);
                area(level, c, half + 1, p -> {
                    if (Math.abs(p.getY() - c.y) > 22 || !struck.add(p.getUUID())) return;
                    if (hit(level, m, p, 9.6f)) push(p, along, 1.3, .75);
                });
            });
        }
    }

    /** Brazier Barrage: six flaming temple braziers arc off its back and burst on marked circles. */
    private static void brazierBarrage(ServerLevel level, TempleMammoth m, ServerPlayer target) {
        m.brace(40);
        Vec3 centre = target.position();
        var rng = level.getRandom();
        Vec3 temple = m.position().add(0, 34, 0);
        Set<UUID> struck = new HashSet<>();
        for (int k = 0; k < 6; k++) {
            double a = rng.nextDouble() * Math.PI * 2, r = k == 0 ? 0 : 3.5 + rng.nextDouble() * 6;
            Vec3 spot = ground(level, centre.add(Math.cos(a) * r, 0, Math.sin(a) * r));
            int fire = 8 + k * 5, land = fire + 24;
            for (int t = 0; t < land; t += 3)
                later(level, m, t, () -> {
                    ring(level, spot.add(0, .15, 0), 3.2, SAND_WARN, 26);
                    ring(level, spot.add(0, .15, 0), 1.3, GOLD, 12);
                });
            later(level, m, fire, () -> {
                Vec3 muzzle = temple.add(
                        (rng.nextDouble() - .5) * 12, (rng.nextDouble() - .5) * 4, (rng.nextDouble() - .5) * 12);
                emit(level, ParticleTypes.FLAME, muzzle.x, muzzle.y, muzzle.z, 16, .8, .8, .8, .08);
                play(level, muzzle, SoundEvents.FIRECHARGE_USE, 3.5f, .65f);
                var orb = SpellKit.effectBlock(level, muzzle, Blocks.MAGMA_BLOCK.defaultBlockState());
                if (orb == null) return;
                var spin = new Quaternionf().rotationXYZ(.5f, .4f, .7f);
                SpellKit.centred(orb, 1.5f, spin, 0);
                for (int t = 1; t <= 24; t++) {
                    int tick = t;
                    Scheduler.later(t, () -> {
                        if (orb.isRemoved()) return;
                        double f = tick / 24.0;
                        Vec3 at = muzzle.lerp(spot, f).add(0, Math.sin(f * Math.PI) * 11, 0);
                        orb.setPos(at.x, at.y, at.z);
                        SpellKit.centred(orb, 1.5f, new Quaternionf(spin).rotateY(tick * .4f), 1);
                        emit(level, ParticleTypes.FLAME, at.x, at.y + .7, at.z, 2, .15, .15, .15, .02);
                    });
                }
                SpellKit.dropLater(orb, 25);
            });
            later(level, m, land, () -> {
                emit(level, ParticleTypes.EXPLOSION_EMITTER, spot.x, spot.y + .5, spot.z, 1, 0, 0, 0, 0);
                emit(level, SANDSTONE, spot.x, spot.y + .5, spot.z, 26, 1.2, .4, 1.2, .3);
                emit(level, ParticleTypes.FLAME, spot.x, spot.y + .6, spot.z, 18, 1.4, .5, 1.4, .1);
                play(level, spot, SoundEvents.GENERIC_EXPLODE.value(), 3f, .8f);
                smashBall(level, spot, 2.2, false);
                area(level, spot, 3.3, p -> {
                    if (struck.add(p.getUUID()) && hit(level, m, p, 6f)) {
                        Bosses.ignite(m, p, 3);
                        push(p, dir(p.position().subtract(spot)), .6, .5);
                    }
                });
            });
        }
    }

    /** Earthshaker Stomp: three sandstone shock rings roll out from 12 to 36 blocks; jump each ring. */
    private static void earthshaker(ServerLevel level, TempleMammoth m) {
        m.brace(80);
        Vec3 c = m.position();
        play(level, c, SoundEvents.WARDEN_SONIC_CHARGE, 4f, .45f);
        for (int t = 0; t < 22; t += 3) later(level, m, t, () -> ring(level, c.add(0, .25, 0), 12, SAND_WARN, 90));
        blowAt(level, m, 22);
        Set<UUID> struck = new HashSet<>();
        for (int k = 0; k < 3; k++) {
            int start = 22 + k * 14;
            for (int t = 0; t <= 24; t++) {
                int tick = t;
                later(level, m, start + tick, () -> {
                    double r = 12 + tick;
                    ring(level, c.add(0, .3, 0), r, DUNE, (int) (r * 5));
                    if (tick % 2 == 0) ring(level, c.add(0, .5, 0), r, SANDSTONE, (int) (r * 3));
                    if (tick == 0) {
                        play(level, c, SoundEvents.GENERIC_EXPLODE.value(), 4f, .45f);
                        emit(level, ParticleTypes.EXPLOSION, c.x, c.y + .5, c.z, 8, 10, .3, 10, 0);
                    }
                    area(level, c, r + 1, p -> {
                        double d = flat(p.position().subtract(c)).length();
                        if (d < r - 1 || !p.onGround() || !struck.add(p.getUUID())) return;
                        if (hit(level, m, p, 5.4f)) push(p, dir(p.position().subtract(c)), .3, .6);
                    });
                });
            }
            later(level, m, start + 25, struck::clear);
        }
    }

    /** Sandstorm Trunk Blast: trumpets a blinding sandstorm cone 32 blocks ahead for 2 seconds. */
    private static void sandstorm(ServerLevel level, TempleMammoth m, ServerPlayer target) {
        m.brace(64);
        Vec3 along = aim(m, target.position());
        Vec3 trunk = m.position().add(along.scale(22)).add(0, 12, 0);
        Vec3 origin = ground(level, m.position().add(along.scale(14)));
        double length = 32, spread = Math.toRadians(22), base = Math.atan2(along.z, along.x);
        play(level, trunk, SoundEvents.RAVAGER_ROAR, 4f, .55f);
        for (int t = 0; t < 24; t += 3)
            later(level, m, t, () -> {
                for (double a : new double[] {base - spread, base + spread})
                    line(
                            level,
                            origin.add(0, .25, 0),
                            origin.add(Math.cos(a) * length, .25, Math.sin(a) * length),
                            DUNE,
                            .8);
            });
        blowAt(level, m, 24);
        for (int t = 24; t <= 64; t += 2) {
            int tick = t;
            later(level, m, t, () -> {
                var rng = level.getRandom();
                for (int k = 0; k < 14; k++) {
                    double a = base + (rng.nextDouble() * 2 - 1) * spread, d = rng.nextDouble() * length;
                    Vec3 at = origin.add(Math.cos(a) * d, 1 + rng.nextDouble() * 2.6, Math.sin(a) * d);
                    emit(level, SAND, at.x, at.y, at.z, 5, .6, .4, .6, .12);
                    emit(level, DUNE, at.x, at.y, at.z, 3, .5, .3, .5, 0);
                }
                if (tick % 8 == 0) play(level, trunk, SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), 3f, .6f);
                if (tick % 10 != 4) return;
                area(level, origin, length, p -> {
                    Vec3 rel = flat(p.position().subtract(origin));
                    if (rel.length() > length
                            || Math.abs(Math.atan2(rel.z, rel.x) - base) > spread
                                    && Math.abs(Math.atan2(rel.z, rel.x) - base) < Math.PI * 2 - spread) return;
                    if (!hit(level, m, p, 1.8f)) return;
                    p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 1), m);
                    p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0), m);
                    push(p, along, .45, .1);
                });
            });
        }
    }

    static void shakeOff(ServerLevel level, TempleMammoth m) {
        m.brace(40);
        Vec3 c = m.position();
        play(level, c.add(0, 24, 0), SoundEvents.RAVAGER_ROAR, 5f, .3f);
        for (int t = 0; t < 30; t += 2) {
            int tick = t;
            later(level, m, t, () -> {
                Vec3 at = m.position();
                ring(level, at.add(0, 24.3, 0), 14, SAND_WARN, 70);
                var rng = level.getRandom();
                for (int k = 0; k < 6; k++)
                    emit(
                            level,
                            SANDSTONE,
                            at.x + (rng.nextDouble() - .5) * 24,
                            at.y + 24 + rng.nextDouble() * 14,
                            at.z + (rng.nextDouble() - .5) * 24,
                            4,
                            .6,
                            .4,
                            .6,
                            .05);
                if (tick % 6 == 0) play(level, at, SoundEvents.RAVAGER_STEP, 4f, .3f);
            });
        }
        blowAt(level, m, 30);
        later(level, m, 30, () -> {
            Vec3 at = m.position();
            emit(level, ParticleTypes.EXPLOSION_EMITTER, at.x, at.y + 25, at.z, 3, 8, 2, 8, 0);
            emit(level, SANDSTONE, at.x, at.y + 26, at.z, 140, 10, 6, 10, .3);
            play(level, at, SoundEvents.GENERIC_EXPLODE.value(), 5f, .4f);
            for (ServerPlayer p : m.riders(level))
                if (hit(level, m, p, 4.8f)) push(p, dir(p.position().subtract(at)), 2.2, 1);
        });
    }

    static void trampleDrop(ServerLevel level, TempleMammoth m) {
        m.brace(40);
        Vec3 c = m.position();
        double r = 13;
        play(level, c, SoundEvents.RAVAGER_ROAR, 4f, .35f);
        for (int t = 0; t < 30; t += 2)
            later(level, m, t, () -> {
                ring(level, c.add(0, .2, 0), r, SAND_WARN, 80);
                ring(level, c.add(0, .2, 0), r * .5, GOLD, 40);
            });
        blowAt(level, m, 30);
        later(level, m, 30, () -> {
            emit(level, ParticleTypes.EXPLOSION_EMITTER, c.x, c.y + .5, c.z, 3, 6, .2, 6, 0);
            emit(level, SANDSTONE, c.x, c.y + .5, c.z, 120, 8, .4, 8, .3);
            play(level, c, SoundEvents.GENERIC_EXPLODE.value(), 5f, .35f);
            area(level, c, r, p -> {
                if (hit(level, m, p, 9.6f)) push(p, dir(p.position().subtract(c)), 1.1, .6);
            });
        });
    }

    static void siege(ServerLevel level, TempleMammoth m, ServerPlayer quarry) {
        m.brace(46);
        Vec3 c = quarry.position();
        BlockPos feet = quarry.blockPosition();
        play(level, m.position(), SoundEvents.RAVAGER_ROAR, 5f, .35f);
        for (int t = 0; t < 40; t += 3)
            later(level, m, t, () -> {
                ring(level, c.add(0, .15, 0), 3.5, SAND_WARN, 30);
                line(level, c.add(0, 30, 0), c.add(0, .5, 0), GOLD, 1.2);
            });
        blowAt(level, m, 40);
        later(level, m, 40, () -> {
            if (griefing(level)) {
                int top = Math.min(feet.getY() + 32, level.getMaxY());
                var pos = new BlockPos.MutableBlockPos();
                int shown = 0;
                for (int y = feet.getY(); y <= top; y++)
                    for (int dx = -3; dx <= 3; dx++)
                        for (int dz = -3; dz <= 3; dz++) {
                            if (dx * dx + dz * dz > (y < feet.getY() + 4 ? 12.5 : 6.5)) continue;
                            pos.set(feet.getX() + dx, y, feet.getZ() + dz);
                            if (CastleCrab.smash(level, pos, true, shown % 3 == 0)) shown++;
                        }
            }
            emit(level, ParticleTypes.EXPLOSION_EMITTER, c.x, c.y + 1, c.z, 2, 1, 1, 1, 0);
            emit(level, SANDSTONE, c.x, c.y + 2, c.z, 60, 2, 3, 2, .3);
            play(level, c, SoundEvents.GENERIC_EXPLODE.value(), 4f, .6f);
            area(level, c, 3.5, p -> hit(level, m, p, 6f));
        });
    }
}
