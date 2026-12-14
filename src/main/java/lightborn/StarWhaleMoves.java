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
 * The Star Whale's moves (owner, 2026-12-14): five in turn — Tail Crash (its signature shockwave lane with falling
 * star-orbs from its back shrines), Starfall Rain, Astral Song, Starlight Breath and Fin Sweep — plus Gravity Drop
 * beneath its belly, Starlance when its quarry hides under a roof, and Shrine Pulse when an angered player rides its
 * back. Damage matches the Castle Crab after its 40% reduction, and every cue is sound and particles only (no text).
 */
public final class StarWhaleMoves {
    private StarWhaleMoves() {}

    private static final DustParticleOptions STAR_GOLD = new DustParticleOptions(0xFFE07A, 2.3f);
    private static final DustParticleOptions STAR_CYAN = new DustParticleOptions(0x7CE8FF, 2.4f);
    private static final DustParticleOptions ASTRAL = new DustParticleOptions(0xA684FF, 2.3f);
    private static final DustParticleOptions WARN = new DustParticleOptions(0xFF6A5A, 2.2f);
    private static final BlockParticleOption AMETHYST =
            new BlockParticleOption(ParticleTypes.BLOCK, Blocks.AMETHYST_BLOCK.defaultBlockState());
    private static final BlockParticleOption MOONSTONE =
            new BlockParticleOption(ParticleTypes.BLOCK, Blocks.QUARTZ_BRICKS.defaultBlockState());

    /** Ticks from the whale's tail swing to its blow: the middle of its 30-tick strike on screen. */
    private static final int SWING_LEAD = 15;

    /**
     * Picks the next move by where the quarry stands round its slow-turning body: on its back, Shrine Pulse; under its
     * belly, Gravity Drop; ahead, Tail Crash and Starlight Breath; to its flank, Fin Sweep; behind, Astral Song and
     * Starfall Rain.
     */
    static void cast(int move, ServerLevel level, Mob boss, ServerPlayer target) {
        if (!(boss instanceof StarWhale whale)) return;
        if (WorldBossBodies.under(target) == whale) {
            shakeOff(level, whale);
            return;
        }
        if (flat(target.position().subtract(whale.position())).length() < 12) {
            gravityDrop(level, whale);
            return;
        }
        double off = Math.abs(offAngle(whale, target.position()));
        switch (move % 5) {
            case 0 -> {
                if (off <= 55) tailCrash(level, whale, target);
                else if (off <= 130) finSweep(level, whale, target);
                else astralSong(level, whale);
            }
            case 1 -> starfallRain(level, whale, target);
            case 2 -> astralSong(level, whale);
            case 3 -> {
                if (off <= 55) starlightBreath(level, whale, target);
                else starfallRain(level, whale, target);
            }
            default -> {
                if (off >= 40 && off <= 140) finSweep(level, whale, target);
                else if (off < 40) tailCrash(level, whale, target);
                else astralSong(level, whale);
            }
        }
    }

    /** Fires one of its moves by number (5 Gravity Drop, 6 Starlance, 7 Shrine Pulse), for tests and photos. */
    public static void castFor(int move, ServerLevel level, Mob boss, ServerPlayer target) {
        if (!(boss instanceof StarWhale whale)) return;
        switch (move) {
            case 0 -> tailCrash(level, whale, target);
            case 1 -> starfallRain(level, whale, target);
            case 2 -> astralSong(level, whale);
            case 3 -> starlightBreath(level, whale, target);
            case 4 -> finSweep(level, whale, target);
            case 5 -> gravityDrop(level, whale);
            case 6 -> siege(level, whale, target);
            default -> shakeOff(level, whale);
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

    private static void blowAt(ServerLevel level, StarWhale whale, int hitTick) {
        later(level, whale, Math.max(1, hitTick - SWING_LEAD), () -> whale.swingForAttack(InteractionHand.MAIN_HAND));
    }

    /** Degrees from its facing round to {@code at}: 0 dead ahead, 180 behind. */
    private static double offAngle(StarWhale whale, Vec3 at) {
        Vec3 d = dir(at.subtract(whale.position()));
        return Mth.wrapDegrees(Math.toDegrees(Math.atan2(-d.x, d.z)) - whale.getYRot());
    }

    private static final double REACH_ROUND = 25;

    /** The way a frontal strike goes: along its facing, leaning toward {@code at} by at most 25 degrees. */
    private static Vec3 aim(StarWhale whale, Vec3 at) {
        double off = Mth.clamp(offAngle(whale, at), -REACH_ROUND, REACH_ROUND);
        return dir(Vec3.directionFromRotation(0, (float) (whale.getYRot() + off)));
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

    private static void emit(
            ServerLevel level,
            ParticleOptions particle,
            double x,
            double y,
            double z,
            int count,
            double dx,
            double dy,
            double dz,
            double speed) {
        level.sendParticles(particle, true, true, x, y, z, count, dx, dy, dz, speed);
    }

    private static void line(ServerLevel level, Vec3 a, Vec3 b, ParticleOptions particle, double spacing) {
        double len = a.distanceTo(b);
        int n = Math.max(1, (int) (len / spacing));
        for (int i = 0; i <= n; i++) {
            Vec3 q = a.lerp(b, i / (double) n);
            emit(level, particle, q.x, q.y, q.z, 1, 0, 0, 0, 0);
        }
    }

    private static void ring(ServerLevel level, Vec3 c, double r, ParticleOptions particle, int points) {
        for (int i = 0; i < points; i++) {
            double a = i * Math.PI * 2 / points;
            emit(level, particle, c.x + Math.cos(a) * r, c.y, c.z + Math.sin(a) * r, 1, 0, 0, 0, 0);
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

    private static void push(ServerPlayer p, Vec3 away, double strength, double lift) {
        double keep = 1 - p.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
        p.setDeltaMovement(p.getDeltaMovement().add(away.scale(strength * keep)).add(0, lift * keep, 0));
        p.needsSync = true;
    }

    // ---------------------------------------------------------------- the five moves

    /**
     * Tail Crash (signature): its great flukes rear and slam a starlit shockwave lane 8 wide and 32 long ahead of it,
     * smashing what is built there while four star-orbs rain down from its back shrines onto either side of the lane.
     */
    private static void tailCrash(ServerLevel level, StarWhale whale, ServerPlayer target) {
        whale.brace(54);
        Vec3 along = aim(whale, target.position());
        Vec3 sideVec = new Vec3(-along.z, 0, along.x);
        Vec3 start = ground(level, whale.position().add(along.scale(10)));
        double length = 32, half = 4;
        play(level, whale.position().add(0, 14, 0), SoundEvents.WARDEN_ROAR, 4f, .55f);
        play(level, whale.position().add(0, 26, 0), SoundEvents.BELL_RESONATE, 3f, .7f);
        for (int t = 0; t < 34; t += 3)
            later(level, whale, t, () -> {
                outline(level, start, along, length, half, STAR_GOLD);
                outline(level, start.add(0, .4, 0), along, length, half * .55, STAR_CYAN);
            });
        blowAt(level, whale, 34);
        later(level, whale, 34, () -> {
            for (int k = 0; k <= 16; k++) {
                Vec3 at = ground(level, start.add(along.scale(k * 2)));
                emit(level, AMETHYST, at.x, at.y + .6, at.z, 26, 1.8, .5, 1.8, .3);
                emit(level, STAR_GOLD, at.x, at.y + 1.2, at.z, 12, 1.5, .7, 1.5, 0);
                emit(level, ParticleTypes.END_ROD, at.x, at.y + 1.4, at.z, 6, 1.4, 1.2, 1.4, .08);
                if (k % 3 == 0) emit(level, ParticleTypes.EXPLOSION, at.x, at.y + .6, at.z, 2, 1, .2, 1, 0);
                smashBall(level, at, 3.2, false);
            }
            play(level, start.add(along.scale(16)), SoundEvents.GENERIC_EXPLODE.value(), 4f, .55f);
            play(level, start.add(along.scale(16)), SoundEvents.AMETHYST_CLUSTER_BREAK, 4f, .5f);
            area(level, start.add(along.scale(16)), length / 2 + half, p -> {
                Vec3 rel = flat(p.position().subtract(start));
                double s = rel.dot(along), side = Math.abs(rel.dot(sideVec));
                if (s < -1 || s > length + 1 || side > half + .6) return;
                if (hit(level, whale, p, 8.4f)) push(p, along, .45, .9);
            });
        });
        // Four star-orbs fall from its back shrines onto flanking spots right after the crash.
        Vec3 shrine = whale.position().add(0, 32, 0);
        Set<UUID> orbStruck = new HashSet<>();
        for (int k = 0; k < 4; k++) {
            double dist = 10 + k * 6.5;
            double flank = (k % 2 == 0 ? 1 : -1) * 7.5;
            Vec3 spot = ground(level, start.add(along.scale(dist)).add(sideVec.scale(flank)));
            int fire = 20 + k * 4, land = fire + 22;
            for (int t = 14; t < land; t += 3)
                later(level, whale, t, () -> ring(level, spot.add(0, .15, 0), 3.0, STAR_GOLD, 24));
            dropStarOrb(level, whale, shrine, spot, fire, land, orbStruck, 5.5f, 1.8);
        }
    }

    /**
     * Starfall Rain: six golden-violet circles mark the ground round you; glowing star-orbs arc out of the whale's
     * back shrines and burst on each, smashing what is built there.
     */
    private static void starfallRain(ServerLevel level, StarWhale whale, ServerPlayer target) {
        whale.brace(40);
        Vec3 centre = target.position();
        var rng = level.getRandom();
        Vec3 shrine = whale.position().add(0, 32, 0);
        Set<UUID> struck = new HashSet<>();
        for (int k = 0; k < 6; k++) {
            double a = rng.nextDouble() * Math.PI * 2, r = k == 0 ? 0 : 3.5 + rng.nextDouble() * 6.5;
            Vec3 spot = ground(level, centre.add(Math.cos(a) * r, 0, Math.sin(a) * r));
            int fire = 8 + k * 5, land = fire + 24;
            for (int t = 0; t < land; t += 3)
                later(level, whale, t, () -> {
                    ring(level, spot.add(0, .1, 0), 3.2, STAR_GOLD, 26);
                    ring(level, spot.add(0, .1, 0), 1.3, ASTRAL, 12);
                });
            dropStarOrb(level, whale, shrine, spot, fire, land, struck, 6f, 2.2);
        }
    }

    private static void dropStarOrb(
            ServerLevel level,
            StarWhale whale,
            Vec3 from,
            Vec3 spot,
            int fire,
            int land,
            Set<UUID> struck,
            float damage,
            double smashRadius) {
        int flight = Math.max(1, land - fire);
        later(level, whale, fire, () -> {
            var rng = level.getRandom();
            Vec3 launch =
                    from.add((rng.nextDouble() - .5) * 12, (rng.nextDouble() - .5) * 4, (rng.nextDouble() - .5) * 14);
            level.sendParticles(ParticleTypes.END_ROD, launch.x, launch.y, launch.z, 12, .8, .8, .8, .08);
            play(level, launch, SoundEvents.AMETHYST_BLOCK_CHIME, 3f, 1.1f);
            var orb = SpellKit.effectBlock(level, launch, Blocks.SEA_LANTERN.defaultBlockState());
            if (orb == null) return;
            var spin = new Quaternionf().rotationXYZ(.5f, .4f, .8f);
            SpellKit.centred(orb, 1.4f, spin, 0);
            for (int t = 1; t <= flight; t++) {
                int tick = t;
                Scheduler.later(t, () -> {
                    if (orb.isRemoved()) return;
                    double f = tick / (double) flight;
                    Vec3 at = launch.lerp(spot, f).add(0, Math.sin(f * Math.PI) * 10, 0);
                    orb.setPos(at.x, at.y, at.z);
                    SpellKit.centred(orb, 1.4f, new Quaternionf(spin).rotateY(tick * .45f), 1);
                    level.sendParticles(ParticleTypes.END_ROD, at.x, at.y + .7, at.z, 2, .15, .15, .15, .02);
                });
            }
            SpellKit.dropLater(orb, flight + 1);
        });
        later(level, whale, land, () -> {
            emit(level, ParticleTypes.EXPLOSION_EMITTER, spot.x, spot.y + .5, spot.z, 1, 0, 0, 0, 0);
            emit(level, AMETHYST, spot.x, spot.y + .5, spot.z, 26, 1.2, .4, 1.2, .25);
            emit(level, ParticleTypes.END_ROD, spot.x, spot.y + .8, spot.z, 18, 1.2, 1.0, 1.2, .12);
            play(level, spot, SoundEvents.GENERIC_EXPLODE.value(), 3f, .9f);
            play(level, spot, SoundEvents.AMETHYST_CLUSTER_BREAK, 3f, .7f);
            smashBall(level, spot, smashRadius, false);
            area(level, spot, 3.3, p -> {
                if (struck.add(p.getUUID()) && hit(level, whale, p, damage))
                    push(p, dir(p.position().subtract(spot)), .55, .5);
            });
        });
    }

    /**
     * Astral Song: a deep resonant call sends three luminous star-rings rolling outward from 12 to 36 blocks along the
     * ground; a ring hurts only what stands on the ground as it passes. Jump each ring.
     */
    private static void astralSong(ServerLevel level, StarWhale whale) {
        whale.brace(80);
        Vec3 c = whale.position();
        play(level, c.add(0, 14, 0), SoundEvents.WARDEN_SONIC_CHARGE, 4f, .55f);
        play(level, c.add(0, 26, 0), SoundEvents.BELL_RESONATE, 3.5f, .5f);
        for (int t = 0; t < 22; t += 3) later(level, whale, t, () -> ring(level, c.add(0, .25, 0), 12, STAR_GOLD, 90));
        blowAt(level, whale, 22);
        Set<UUID> struck = new HashSet<>();
        for (int k = 0; k < 3; k++) {
            int start = 22 + k * 14;
            for (int t = 0; t <= 24; t++) {
                int tick = t;
                later(level, whale, start + tick, () -> {
                    double r = 12 + tick;
                    ring(level, c.add(0, .3, 0), r, STAR_CYAN, (int) (r * 5));
                    if (tick % 2 == 0) ring(level, c.add(0, .5, 0), r, ASTRAL, (int) (r * 3));
                    if (tick == 0) {
                        play(level, c, SoundEvents.BEACON_POWER_SELECT, 4f, .5f);
                        emit(level, ParticleTypes.END_ROD, c.x, c.y + 1.0, c.z, 24, 10, .4, 10, .06);
                    }
                    area(level, c, r + 1, p -> {
                        double d = flat(p.position().subtract(c)).length();
                        if (d < r - 1 || !p.onGround() || !struck.add(p.getUUID())) return;
                        if (hit(level, whale, p, 5.4f)) push(p, dir(p.position().subtract(c)), .3, .6);
                    });
                });
            }
            later(level, whale, start + 25, struck::clear);
        }
    }

    /**
     * Starlight Breath: two cyan-gold lines mark a cone 32 blocks ahead; it breathes a torrent of stardust down the
     * whole cone for two seconds, slowing, illuminating and shoving back everything inside.
     */
    private static void starlightBreath(ServerLevel level, StarWhale whale, ServerPlayer target) {
        whale.brace(64);
        Vec3 along = aim(whale, target.position());
        Vec3 mouth = whale.position().add(along.scale(20)).add(0, 12, 0);
        Vec3 origin = ground(level, whale.position().add(along.scale(14)));
        double length = 32, spread = Math.toRadians(22), base = Math.atan2(along.z, along.x);
        play(level, mouth, SoundEvents.ELDER_GUARDIAN_AMBIENT, 4f, .55f);
        for (int t = 0; t < 24; t += 3)
            later(level, whale, t, () -> {
                for (double a : new double[] {base - spread, base + spread})
                    line(
                            level,
                            origin.add(0, .25, 0),
                            origin.add(Math.cos(a) * length, .25, Math.sin(a) * length),
                            STAR_CYAN,
                            .8);
            });
        blowAt(level, whale, 24);
        for (int t = 24; t <= 64; t += 2) {
            int tick = t;
            later(level, whale, t, () -> {
                var rng = level.getRandom();
                for (int k = 0; k < 14; k++) {
                    double a = base + (rng.nextDouble() * 2 - 1) * spread, d = rng.nextDouble() * length;
                    Vec3 at = origin.add(Math.cos(a) * d, 1 + rng.nextDouble() * 2.8, Math.sin(a) * d);
                    level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 4, .5, .4, .5, .06);
                    level.sendParticles(STAR_CYAN, at.x, at.y, at.z, 3, .5, .3, .5, 0);
                    level.sendParticles(STAR_GOLD, at.x, at.y, at.z, 2, .4, .3, .4, 0);
                }
                level.sendParticles(ParticleTypes.CLOUD, mouth.x, mouth.y, mouth.z, 5, 1, .6, 1, .05);
                if (tick % 8 == 0) play(level, mouth, SoundEvents.AMETHYST_BLOCK_CHIME, 3.5f, .7f);
                if (tick % 10 != 4) return;
                area(level, origin, length, p -> {
                    Vec3 rel = flat(p.position().subtract(origin));
                    if (rel.length() > length
                            || Math.abs(Math.atan2(rel.z, rel.x) - base) > spread
                                    && Math.abs(Math.atan2(rel.z, rel.x) - base) < Math.PI * 2 - spread) return;
                    if (!hit(level, whale, p, 1.8f)) return;
                    p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 2), whale);
                    p.addEffect(new MobEffectInstance(MobEffects.GLOWING, 80, 0), whale);
                    push(p, along, .45, .1);
                });
            });
        }
    }

    /**
     * Fin Sweep: a wide lane is drawn out to the flank you stand on; the whale banks and glides 24 blocks sideways
     * down it, crushing everything built or grown and hurling aside whoever it catches.
     */
    private static void finSweep(ServerLevel level, StarWhale whale, ServerPlayer target) {
        whale.brace(32);
        Vec3 facing = dir(Vec3.directionFromRotation(0, whale.getYRot()));
        Vec3 right = new Vec3(-facing.z, 0, facing.x);
        Vec3 to = flat(target.position().subtract(whale.position()));
        Vec3 side = to.dot(right) >= 0 ? right : right.scale(-1);
        double length = 24, half = 15;
        Vec3 start = ground(level, whale.position());
        play(level, whale.position().add(0, 14, 0), SoundEvents.WARDEN_ROAR, 4f, .6f);
        for (int t = 0; t < 30; t += 3)
            later(level, whale, t, () -> outline(level, start, side, length + 8, half, ASTRAL));
        Set<UUID> struck = new HashSet<>();
        later(level, whale, 30, () -> {
            whale.sweep(side.scale(.5), 48);
            play(level, whale.position(), SoundEvents.ENDER_DRAGON_FLAP, 5f, .55f);
        });
        for (int t = 30; t <= 78; t++) {
            int tick = t;
            later(level, whale, t, () -> {
                Vec3 c = whale.position();
                level.sendParticles(ParticleTypes.END_ROD, c.x, c.y + 8, c.z, 20, 12, 3, 12, .08);
                level.sendParticles(ParticleTypes.CLOUD, c.x, c.y + 4, c.z, 18, 12, 2, 12, .12);
                if (tick % 8 == 0) play(level, c, SoundEvents.ENDER_DRAGON_FLAP, 4f, .6f);
                area(level, c, half + 1, p -> {
                    if (Math.abs(p.getY() - c.y) > 22 || !struck.add(p.getUUID())) return;
                    if (hit(level, whale, p, 9.6f)) push(p, side, 1.2, .7);
                });
            });
        }
    }

    // ---------------------------------------------------------------- back, belly and hiding

    /**
     * Shrine Pulse (Shake-off): golden-red rings pulse round the shrines on its back and stardust rises from its
     * sanctuary beacon for 1.5 seconds with resonant chimes; then the beacon detonates and flings riders off. No text.
     */
    static void shakeOff(ServerLevel level, StarWhale whale) {
        whale.brace(40);
        Vec3 c = whale.position();
        play(level, c.add(0, 24, 0), SoundEvents.WARDEN_ROAR, 5f, .4f);
        play(level, c.add(0, 28, 0), SoundEvents.BELL_RESONATE, 4f, .6f);
        for (int t = 0; t < 30; t += 2) {
            int tick = t;
            later(level, whale, t, () -> {
                Vec3 at = whale.position();
                ring(level, at.add(0, 21.5, 0), 14, WARN, 70);
                ring(level, at.add(0, 35.3, 0), 7, STAR_GOLD, 36);
                var rng = level.getRandom();
                for (int k = 0; k < 6; k++)
                    level.sendParticles(
                            MOONSTONE,
                            at.x + (rng.nextDouble() - .5) * 24,
                            at.y + 21 + rng.nextDouble() * 14,
                            at.z + (rng.nextDouble() - .5) * 28,
                            4,
                            .6,
                            .4,
                            .6,
                            .05);
                if (tick % 6 == 0) play(level, at.add(0, 26, 0), SoundEvents.AMETHYST_BLOCK_CHIME, 4f, .5f);
            });
        }
        blowAt(level, whale, 30);
        later(level, whale, 30, () -> {
            Vec3 at = whale.position();
            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, at.x, at.y + 26, at.z, 3, 8, 3, 8, 0);
            level.sendParticles(ParticleTypes.END_ROD, at.x, at.y + 26, at.z, 140, 10, 6, 12, .25);
            play(level, at.add(0, 26, 0), SoundEvents.GENERIC_EXPLODE.value(), 5f, .5f);
            play(level, at.add(0, 26, 0), SoundEvents.BEACON_DEACTIVATE, 4f, .5f);
            for (ServerPlayer p : whale.riders(level))
                if (hit(level, whale, p, 4.8f)) push(p, dir(p.position().subtract(at)), 2.2, 1);
        });
    }

    /**
     * Gravity Drop (Belly Slam): concentric astral rings pulse under its hovering belly; it slams downward with a
     * shockwave of stardust. Step out from underneath.
     */
    static void gravityDrop(ServerLevel level, StarWhale whale) {
        whale.brace(40);
        Vec3 c = whale.position();
        double r = 13;
        play(level, c.add(0, 10, 0), SoundEvents.WARDEN_ROAR, 4f, .45f);
        for (int t = 0; t < 30; t += 2)
            later(level, whale, t, () -> {
                ring(level, c.add(0, .2, 0), r, ASTRAL, 80);
                ring(level, c.add(0, .2, 0), r * .5, STAR_GOLD, 40);
            });
        blowAt(level, whale, 30);
        later(level, whale, 30, () -> {
            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y + .8, c.z, 3, 6, .4, 6, 0);
            level.sendParticles(AMETHYST, c.x, c.y + .6, c.z, 100, 8, .5, 8, .3);
            level.sendParticles(ParticleTypes.END_ROD, c.x, c.y + 1.2, c.z, 80, 8, 1.5, 8, .15);
            play(level, c, SoundEvents.GENERIC_EXPLODE.value(), 5f, .4f);
            area(level, c, r, p -> {
                if (hit(level, whale, p, 9.6f)) push(p, dir(p.position().subtract(c)), 1.1, .6);
            });
        });
    }

    /**
     * Starlance (Siege): when its quarry hides out of sight or under a roof for two seconds, a bright shaft of
     * starlight drops from the sky onto their hiding spot with a deep call; then a lance shatters a shaft straight
     * down through roof and stone alike, leaving their floor. No chat text.
     */
    static void siege(ServerLevel level, StarWhale whale, ServerPlayer quarry) {
        whale.brace(46);
        Vec3 c = quarry.position();
        BlockPos feet = quarry.blockPosition();
        play(level, whale.position().add(0, 14, 0), SoundEvents.WARDEN_ROAR, 5f, .4f);
        play(level, c.add(0, 10, 0), SoundEvents.BEACON_POWER_SELECT, 4f, .6f);
        for (int t = 0; t < 40; t += 3)
            later(level, whale, t, () -> {
                ring(level, c.add(0, .15, 0), 3.5, STAR_GOLD, 30);
                line(level, c.add(0, 32, 0), c.add(0, .5, 0), STAR_CYAN, 1.2);
            });
        blowAt(level, whale, 40);
        later(level, whale, 40, () -> {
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
            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y + 1, c.z, 2, 1, 1, 1, 0);
            level.sendParticles(ParticleTypes.END_ROD, c.x, c.y + 2, c.z, 80, 2, 6, 2, .2);
            level.sendParticles(AMETHYST, c.x, c.y + 2, c.z, 50, 2, 3, 2, .3);
            play(level, c, SoundEvents.GENERIC_EXPLODE.value(), 4f, .65f);
            play(level, c, SoundEvents.AMETHYST_CLUSTER_BREAK, 4f, .5f);
            area(level, c, 3.5, p -> hit(level, whale, p, 6f));
        });
    }
}
