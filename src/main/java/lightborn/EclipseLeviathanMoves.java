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
 * The Eclipse Leviathan's moves (Cosmic tier, owner 2026-12-14): Solar Judgement (a towering black-and-gold solar
 * pillar drops from the sky sun and sweeps down a 44-block lane ahead with flanking solar flares), Black Sun Meteors,
 * Corona Waves, Eclipse Beam and Horizon Sweep, plus Solar Implosion under its core, Sky Lance through roofs, and
 * Corona Flare to buck angered riders off. Long-range particles and sound only — never speaks.
 */
public final class EclipseLeviathanMoves {
    private EclipseLeviathanMoves() {}

    private static final DustParticleOptions SOLAR = new DustParticleOptions(0xFFBE3B, 2.6f);
    private static final DustParticleOptions CRIMSON = new DustParticleOptions(0xFF3E26, 2.6f);
    private static final DustParticleOptions ECLIPSE = new DustParticleOptions(0x1E0D28, 2.6f);
    private static final BlockParticleOption OBSIDIAN =
            new BlockParticleOption(ParticleTypes.BLOCK, Blocks.CRYING_OBSIDIAN.defaultBlockState());

    private static final int SWING_LEAD = 15;

    static void cast(int move, ServerLevel level, Mob boss, ServerPlayer target) {
        if (!(boss instanceof EclipseLeviathan lev)) return;
        if (WorldBossBodies.under(target) == lev) {
            shakeOff(level, lev);
            return;
        }
        if (flat(target.position().subtract(lev.position())).length() < 14) {
            solarImplosion(level, lev);
            return;
        }
        double off = Math.abs(offAngle(lev, target.position()));
        switch (move % 5) {
            case 0 -> {
                if (off <= 55) solarJudgement(level, lev, target);
                else if (off <= 130) horizonSweep(level, lev, target);
                else coronaWaves(level, lev);
            }
            case 1 -> blackSunMeteors(level, lev, target);
            case 2 -> coronaWaves(level, lev);
            case 3 -> {
                if (off <= 55) eclipseBeam(level, lev, target);
                else blackSunMeteors(level, lev, target);
            }
            default -> {
                if (off >= 40 && off <= 140) horizonSweep(level, lev, target);
                else if (off < 40) solarJudgement(level, lev, target);
                else coronaWaves(level, lev);
            }
        }
    }

    public static void castFor(int move, ServerLevel level, Mob boss, ServerPlayer target) {
        if (!(boss instanceof EclipseLeviathan lev)) return;
        switch (move) {
            case 0 -> solarJudgement(level, lev, target);
            case 1 -> blackSunMeteors(level, lev, target);
            case 2 -> coronaWaves(level, lev);
            case 3 -> eclipseBeam(level, lev, target);
            case 4 -> horizonSweep(level, lev, target);
            case 5 -> solarImplosion(level, lev);
            case 6 -> siege(level, lev, target);
            default -> shakeOff(level, lev);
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

    private static void blowAt(ServerLevel level, EclipseLeviathan lev, int hitTick) {
        later(level, lev, Math.max(1, hitTick - SWING_LEAD), () -> lev.swingForAttack(InteractionHand.MAIN_HAND));
    }

    private static double offAngle(EclipseLeviathan lev, Vec3 at) {
        Vec3 d = dir(at.subtract(lev.position()));
        return Mth.wrapDegrees(Math.toDegrees(Math.atan2(-d.x, d.z)) - lev.getYRot());
    }

    private static Vec3 aim(EclipseLeviathan lev, Vec3 at) {
        double off = Mth.clamp(offAngle(lev, at), -25, 25);
        return dir(Vec3.directionFromRotation(0, (float) (lev.getYRot() + off)));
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
        Vec3 up = new Vec3(0, .3, 0);
        line(level, a.add(side).add(up), end.add(side).add(up), d, .9);
        line(level, a.subtract(side).add(up), end.subtract(side).add(up), d, .9);
        line(level, end.add(side).add(up), end.subtract(side).add(up), d, .9);
        line(level, a.add(side).add(up), a.subtract(side).add(up), d, .9);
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
     * Solar Judgement (signature): a vertical pillar of eclipsed gold-and-crimson light descends from the sky sun and
     * scorches down a 44-block lane ahead, igniting and smashing everything while four solar meteors drop beside it.
     */
    private static void solarJudgement(ServerLevel level, EclipseLeviathan lev, ServerPlayer target) {
        lev.brace(56);
        Vec3 along = aim(lev, target.position());
        Vec3 sideVec = new Vec3(-along.z, 0, along.x);
        Vec3 start = ground(level, lev.position().add(along.scale(10)));
        double length = 44, half = 5;
        play(level, lev.position().add(0, 22, 0), SoundEvents.WITHER_SPAWN, 4.5f, .55f);
        for (int t = 0; t < 34; t += 3)
            later(level, lev, t, () -> {
                outline(level, start, along, length, half, SOLAR);
                outline(level, start.add(0, .4, 0), along, length, half * .5, CRIMSON);
                Vec3 beamFoot = start.add(along.scale(length * .5));
                line(level, beamFoot.add(0, 64, 0), beamFoot.add(0, .5, 0), SOLAR, 1.8);
            });
        blowAt(level, lev, 34);
        later(level, lev, 34, () -> {
            for (int k = 0; k <= 22; k++) {
                Vec3 at = ground(level, start.add(along.scale(k * 2)));
                emit(level, ParticleTypes.FLAME, at.x, at.y + 1, at.z, 22, 1.8, 1.2, 1.8, .12);
                emit(level, SOLAR, at.x, at.y + 1.6, at.z, 10, 1.6, .8, 1.6, 0);
                emit(level, ECLIPSE, at.x, at.y + 2.2, at.z, 8, 1.5, 1.2, 1.5, 0);
                if (k % 3 == 0) {
                    emit(level, ParticleTypes.EXPLOSION, at.x, at.y + .8, at.z, 2, 1, .3, 1, 0);
                    line(level, at.add(0, 56, 0), at.add(0, 1, 0), CRIMSON, 2.4);
                }
                smashBall(level, at, 3.4, false);
            }
            play(level, start.add(along.scale(22)), SoundEvents.GENERIC_EXPLODE.value(), 5f, .45f);
            play(level, start.add(along.scale(22)), SoundEvents.END_PORTAL_SPAWN, 3.5f, .7f);
            area(level, start.add(along.scale(22)), length / 2 + half, p -> {
                Vec3 rel = flat(p.position().subtract(start));
                double s = rel.dot(along), side = Math.abs(rel.dot(sideVec));
                if (s < -1 || s > length + 1 || side > half + .6) return;
                if (hit(level, lev, p, 11.5f)) {
                    Bosses.ignite(lev, p, 4);
                    push(p, along, .55, 1.0);
                }
            });
        });
        Set<UUID> flareStruck = new HashSet<>();
        for (int k = 0; k < 4; k++) {
            double dist = 10 + k * 9.5;
            double flank = (k % 2 == 0 ? 1 : -1) * 9.5;
            Vec3 spot = ground(level, start.add(along.scale(dist)).add(sideVec.scale(flank)));
            int fire = 16 + k * 4, land = fire + 24;
            for (int t = 12; t < land; t += 3)
                later(level, lev, t, () -> ring(level, spot.add(0, .2, 0), 3.4, CRIMSON, 26));
            dropMeteor(level, lev, spot, fire, land, flareStruck, 7f, 2.0);
        }
    }

    /** Black Sun Meteors: seven eclipsed obsidian-and-fire meteors plunge straight from the sky sun. */
    private static void blackSunMeteors(ServerLevel level, EclipseLeviathan lev, ServerPlayer target) {
        lev.brace(44);
        Vec3 centre = target.position();
        var rng = level.getRandom();
        Set<UUID> struck = new HashSet<>();
        for (int k = 0; k < 7; k++) {
            double a = rng.nextDouble() * Math.PI * 2, r = k == 0 ? 0 : 4 + rng.nextDouble() * 8;
            Vec3 spot = ground(level, centre.add(Math.cos(a) * r, 0, Math.sin(a) * r));
            int fire = 6 + k * 5, land = fire + 26;
            for (int t = 0; t < land; t += 3)
                later(level, lev, t, () -> {
                    ring(level, spot.add(0, .15, 0), 3.6, CRIMSON, 28);
                    ring(level, spot.add(0, .15, 0), 1.5, SOLAR, 12);
                });
            dropMeteor(level, lev, spot, fire, land, struck, 8f, 2.4);
        }
    }

    private static void dropMeteor(
            ServerLevel level,
            EclipseLeviathan lev,
            Vec3 spot,
            int fire,
            int land,
            Set<UUID> struck,
            float damage,
            double smashRadius) {
        int flight = Math.max(1, land - fire);
        later(level, lev, fire, () -> {
            Vec3 sky = spot.add(0, 64, 0);
            play(level, sky, SoundEvents.FIRECHARGE_USE, 4f, .55f);
            var rock = SpellKit.effectBlock(level, sky, Blocks.CRYING_OBSIDIAN.defaultBlockState());
            if (rock == null) return;
            var spin = new Quaternionf().rotationXYZ(.6f, .5f, .8f);
            SpellKit.centred(rock, 1.8f, spin, 0);
            for (int t = 1; t <= flight; t++) {
                int tick = t;
                Scheduler.later(t, () -> {
                    if (rock.isRemoved()) return;
                    double f = tick / (double) flight;
                    Vec3 at = sky.lerp(spot, f * f);
                    rock.setPos(at.x, at.y, at.z);
                    SpellKit.centred(rock, 1.8f, new Quaternionf(spin).rotateY(tick * .45f), 1);
                    emit(level, ParticleTypes.FLAME, at.x, at.y + 1, at.z, 3, .2, .2, .2, .03);
                });
            }
            SpellKit.dropLater(rock, flight + 1);
        });
        later(level, lev, land, () -> {
            emit(level, ParticleTypes.EXPLOSION_EMITTER, spot.x, spot.y + .6, spot.z, 1, 0, 0, 0, 0);
            emit(level, OBSIDIAN, spot.x, spot.y + .6, spot.z, 26, 1.4, .6, 1.4, .3);
            emit(level, ParticleTypes.FLAME, spot.x, spot.y + .9, spot.z, 24, 1.6, .8, 1.6, .12);
            play(level, spot, SoundEvents.GENERIC_EXPLODE.value(), 3.8f, .7f);
            smashBall(level, spot, smashRadius, false);
            area(level, spot, 3.6, p -> {
                if (struck.add(p.getUUID()) && hit(level, lev, p, damage)) {
                    Bosses.ignite(lev, p, 3);
                    push(p, dir(p.position().subtract(spot)), .65, .55);
                }
            });
        });
    }

    /** Corona Waves: three blazing gold-crimson eclipse shock rings roll outward from 12 to 48 blocks. */
    private static void coronaWaves(ServerLevel level, EclipseLeviathan lev) {
        lev.brace(84);
        Vec3 c = lev.position();
        play(level, c.add(0, 20, 0), SoundEvents.WARDEN_SONIC_CHARGE, 5f, .45f);
        for (int t = 0; t < 24; t += 3) later(level, lev, t, () -> ring(level, c.add(0, .3, 0), 12, SOLAR, 96));
        blowAt(level, lev, 24);
        Set<UUID> struck = new HashSet<>();
        for (int k = 0; k < 3; k++) {
            int start = 24 + k * 14;
            for (int t = 0; t <= 36; t++) {
                int tick = t;
                later(level, lev, start + tick, () -> {
                    double r = 12 + tick;
                    ring(level, c.add(0, .35, 0), r, CRIMSON, (int) (r * 4));
                    if (tick % 2 == 0) ring(level, c.add(0, .6, 0), r, SOLAR, (int) (r * 2.5));
                    if (tick == 0) {
                        play(level, c, SoundEvents.GENERIC_EXPLODE.value(), 5f, .4f);
                        emit(level, ParticleTypes.FLAME, c.x, c.y + 1, c.z, 36, 10, .4, 10, .12);
                    }
                    area(level, c, r + 1.2, p -> {
                        double d = flat(p.position().subtract(c)).length();
                        if (d < r - 1.2 || !p.onGround() || !struck.add(p.getUUID())) return;
                        if (hit(level, lev, p, 7.5f)) push(p, dir(p.position().subtract(c)), .4, .7);
                    });
                });
            }
            later(level, lev, start + 37, struck::clear);
        }
    }

    /** Eclipse Beam: focused solar-darkness cone 40 blocks ahead for 2.5 seconds. */
    private static void eclipseBeam(ServerLevel level, EclipseLeviathan lev, ServerPlayer target) {
        lev.brace(72);
        Vec3 along = aim(lev, target.position());
        Vec3 jaws = lev.position().add(along.scale(14)).add(0, 24, 0);
        Vec3 origin = ground(level, lev.position().add(along.scale(12)));
        double length = 40, spread = Math.toRadians(22), base = Math.atan2(along.z, along.x);
        play(level, jaws, SoundEvents.WITHER_SHOOT, 4.5f, .5f);
        for (int t = 0; t < 24; t += 3)
            later(level, lev, t, () -> {
                for (double a : new double[] {base - spread, base + spread})
                    line(
                            level,
                            origin.add(0, .3, 0),
                            origin.add(Math.cos(a) * length, .3, Math.sin(a) * length),
                            SOLAR,
                            .9);
            });
        blowAt(level, lev, 24);
        for (int t = 24; t <= 74; t += 2) {
            int tick = t;
            later(level, lev, t, () -> {
                var rng = level.getRandom();
                for (int k = 0; k < 16; k++) {
                    double a = base + (rng.nextDouble() * 2 - 1) * spread, d = rng.nextDouble() * length;
                    Vec3 at = origin.add(Math.cos(a) * d, 1 + rng.nextDouble() * 3.0, Math.sin(a) * d);
                    emit(level, ParticleTypes.FLAME, at.x, at.y, at.z, 3, .5, .4, .5, .08);
                    emit(level, SOLAR, at.x, at.y, at.z, 2, .5, .3, .5, 0);
                    emit(level, ECLIPSE, at.x, at.y, at.z, 2, .5, .3, .5, 0);
                }
                if (tick % 8 == 0) play(level, jaws, SoundEvents.BLAZE_SHOOT, 3.5f, .55f);
                if (tick % 10 != 4) return;
                area(level, origin, length, p -> {
                    Vec3 rel = flat(p.position().subtract(origin));
                    if (rel.length() > length
                            || Math.abs(Math.atan2(rel.z, rel.x) - base) > spread
                                    && Math.abs(Math.atan2(rel.z, rel.x) - base) < Math.PI * 2 - spread) return;
                    if (!hit(level, lev, p, 2.5f)) return;
                    Bosses.ignite(lev, p, 3);
                    p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0), lev);
                    push(p, along, .5, .15);
                });
            });
        }
    }

    /** Horizon Sweep: wide eclipsed rift sweeps 26 blocks sideways, crushing builds in its wake. */
    private static void horizonSweep(ServerLevel level, EclipseLeviathan lev, ServerPlayer target) {
        lev.brace(34);
        Vec3 facing = dir(Vec3.directionFromRotation(0, lev.getYRot()));
        Vec3 right = new Vec3(-facing.z, 0, facing.x);
        Vec3 to = flat(target.position().subtract(lev.position()));
        Vec3 side = to.dot(right) >= 0 ? right : right.scale(-1);
        double length = 26, half = 16;
        Vec3 start = ground(level, lev.position());
        play(level, lev.position().add(0, 20, 0), SoundEvents.WITHER_AMBIENT, 5f, .45f);
        for (int t = 0; t < 30; t += 3)
            later(level, lev, t, () -> outline(level, start, side, length + 8, half, CRIMSON));
        Set<UUID> struck = new HashSet<>();
        later(level, lev, 30, () -> {
            lev.sweep(side.scale(.52), 50);
            play(level, lev.position(), SoundEvents.ENDER_DRAGON_FLAP, 5f, .45f);
        });
        for (int t = 30; t <= 80; t++) {
            int tick = t;
            later(level, lev, t, () -> {
                Vec3 c = lev.position();
                emit(level, ParticleTypes.FLAME, c.x, c.y + 8, c.z, 24, 12, 3, 12, .12);
                if (tick % 8 == 0) play(level, c, SoundEvents.ENDER_DRAGON_FLAP, 4.5f, .5f);
                area(level, c, half + 1, p -> {
                    if (Math.abs(p.getY() - c.y) > 26 || !struck.add(p.getUUID())) return;
                    if (hit(level, lev, p, 12f)) {
                        Bosses.ignite(lev, p, 3);
                        push(p, side, 1.35, .8);
                    }
                });
            });
        }
    }

    static void shakeOff(ServerLevel level, EclipseLeviathan lev) {
        lev.brace(40);
        Vec3 c = lev.position();
        play(level, c.add(0, 26, 0), SoundEvents.WITHER_AMBIENT, 5.5f, .4f);
        for (int t = 0; t < 30; t += 2) {
            int tick = t;
            later(level, lev, t, () -> {
                Vec3 at = lev.position();
                ring(level, at.add(0, 23.3, 0), 15, CRIMSON, 72);
                ring(level, at.add(0, 34.3, 0), 8, SOLAR, 44);
                if (tick % 6 == 0) play(level, at.add(0, 26, 0), SoundEvents.BEACON_AMBIENT, 4f, .5f);
            });
        }
        blowAt(level, lev, 30);
        later(level, lev, 30, () -> {
            Vec3 at = lev.position();
            emit(level, ParticleTypes.EXPLOSION_EMITTER, at.x, at.y + 26, at.z, 3, 8, 3, 8, 0);
            emit(level, ParticleTypes.FLAME, at.x, at.y + 26, at.z, 160, 10, 6, 10, .25);
            play(level, at.add(0, 26, 0), SoundEvents.GENERIC_EXPLODE.value(), 5.5f, .45f);
            for (ServerPlayer p : lev.riders(level))
                if (hit(level, lev, p, 6f)) push(p, dir(p.position().subtract(at)), 2.3, 1.1);
        });
    }

    static void solarImplosion(ServerLevel level, EclipseLeviathan lev) {
        lev.brace(40);
        Vec3 c = lev.position();
        double r = 14;
        play(level, c.add(0, 14, 0), SoundEvents.WITHER_AMBIENT, 5f, .45f);
        for (int t = 0; t < 30; t += 2)
            later(level, lev, t, () -> {
                ring(level, c.add(0, .25, 0), r, CRIMSON, 84);
                ring(level, c.add(0, .25, 0), r * .5, SOLAR, 44);
            });
        blowAt(level, lev, 30);
        later(level, lev, 30, () -> {
            emit(level, ParticleTypes.EXPLOSION_EMITTER, c.x, c.y + .8, c.z, 3, 6, .4, 6, 0);
            emit(level, ParticleTypes.FLAME, c.x, c.y + 1, c.z, 140, 8, 1.5, 8, .22);
            play(level, c, SoundEvents.GENERIC_EXPLODE.value(), 5.5f, .4f);
            area(level, c, r, p -> {
                if (hit(level, lev, p, 12f)) {
                    Bosses.ignite(lev, p, 3);
                    push(p, dir(p.position().subtract(c)), 1.2, .7);
                }
            });
        });
    }

    static void siege(ServerLevel level, EclipseLeviathan lev, ServerPlayer quarry) {
        lev.brace(46);
        Vec3 c = quarry.position();
        BlockPos feet = quarry.blockPosition();
        play(level, lev.position().add(0, 20, 0), SoundEvents.WITHER_SPAWN, 5f, .5f);
        for (int t = 0; t < 40; t += 3)
            later(level, lev, t, () -> {
                ring(level, c.add(0, .2, 0), 3.8, CRIMSON, 32);
                line(level, c.add(0, 52, 0), c.add(0, .5, 0), SOLAR, 1.5);
            });
        blowAt(level, lev, 40);
        later(level, lev, 40, () -> {
            if (griefing(level)) {
                int top = Math.min(feet.getY() + 36, level.getMaxY());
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
            emit(level, ParticleTypes.FLAME, c.x, c.y + 2, c.z, 90, 2, 6, 2, .22);
            play(level, c, SoundEvents.GENERIC_EXPLODE.value(), 4.5f, .6f);
            area(level, c, 3.8, p -> hit(level, lev, p, 8f));
        });
    }
}
