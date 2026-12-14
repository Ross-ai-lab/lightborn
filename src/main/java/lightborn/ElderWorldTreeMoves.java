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
 * The Elder World-Tree's moves (Cosmic tier, owner 2026-12-14): Root Quake (its signature 48-block thorny root lane
 * plus falling seed-pods from its high canopy), Canopy Meteor Seeds, World-Pulse Rings, Spore Gale and Bough Sweep,
 * plus Root Crush under its vaulted arch, Deep-Root Breach for hiding players, and Canopy Shake for angered riders.
 * Long-range particles and sound only — never speaks.
 */
public final class ElderWorldTreeMoves {
    private ElderWorldTreeMoves() {}

    private static final DustParticleOptions HEART_GOLD = new DustParticleOptions(0xFFE066, 2.5f);
    private static final DustParticleOptions EMERALD = new DustParticleOptions(0x52D669, 2.5f);
    private static final DustParticleOptions WARN = new DustParticleOptions(0xFF6B3D, 2.4f);
    private static final BlockParticleOption WOOD =
            new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DARK_OAK_LOG.defaultBlockState());
    private static final BlockParticleOption LEAVES =
            new BlockParticleOption(ParticleTypes.BLOCK, Blocks.OAK_LEAVES.defaultBlockState());

    private static final int SWING_LEAD = 15;

    static void cast(int move, ServerLevel level, Mob boss, ServerPlayer target) {
        if (!(boss instanceof ElderWorldTree tree)) return;
        if (WorldBossBodies.under(target) == tree) {
            shakeOff(level, tree);
            return;
        }
        if (flat(target.position().subtract(tree.position())).length() < 16) {
            rootCrush(level, tree);
            return;
        }
        double off = Math.abs(offAngle(tree, target.position()));
        switch (move % 5) {
            case 0 -> {
                if (off <= 55) rootQuake(level, tree, target);
                else if (off <= 130) boughSweep(level, tree, target);
                else worldPulse(level, tree);
            }
            case 1 -> canopySeeds(level, tree, target);
            case 2 -> worldPulse(level, tree);
            case 3 -> {
                if (off <= 55) sporeGale(level, tree, target);
                else canopySeeds(level, tree, target);
            }
            default -> {
                if (off >= 40 && off <= 140) boughSweep(level, tree, target);
                else if (off < 40) rootQuake(level, tree, target);
                else worldPulse(level, tree);
            }
        }
    }

    public static void castFor(int move, ServerLevel level, Mob boss, ServerPlayer target) {
        if (!(boss instanceof ElderWorldTree tree)) return;
        switch (move) {
            case 0 -> rootQuake(level, tree, target);
            case 1 -> canopySeeds(level, tree, target);
            case 2 -> worldPulse(level, tree);
            case 3 -> sporeGale(level, tree, target);
            case 4 -> boughSweep(level, tree, target);
            case 5 -> rootCrush(level, tree);
            case 6 -> siege(level, tree, target);
            default -> shakeOff(level, tree);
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

    private static void blowAt(ServerLevel level, ElderWorldTree tree, int hitTick) {
        later(level, tree, Math.max(1, hitTick - SWING_LEAD), () -> tree.swingForAttack(InteractionHand.MAIN_HAND));
    }

    private static double offAngle(ElderWorldTree tree, Vec3 at) {
        Vec3 d = dir(at.subtract(tree.position()));
        return Mth.wrapDegrees(Math.toDegrees(Math.atan2(-d.x, d.z)) - tree.getYRot());
    }

    private static Vec3 aim(ElderWorldTree tree, Vec3 at) {
        double off = Mth.clamp(offAngle(tree, at), -25, 25);
        return dir(Vec3.directionFromRotation(0, (float) (tree.getYRot() + off)));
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
     * Root Quake (signature): slams its titanic bough-arms; a 12-wide, 48-long thorny root fissure erupts ahead while
     * five glowing seed-pods drop from its towering canopy onto flanking circles.
     */
    private static void rootQuake(ServerLevel level, ElderWorldTree tree, ServerPlayer target) {
        tree.brace(56);
        Vec3 along = aim(tree, target.position());
        Vec3 sideVec = new Vec3(-along.z, 0, along.x);
        Vec3 start = ground(level, tree.position().add(along.scale(14)));
        double length = 48, half = 6;
        play(level, tree.position().add(0, 36, 0), SoundEvents.WARDEN_ROAR, 5.5f, .35f);
        for (int t = 0; t < 34; t += 3)
            later(level, tree, t, () -> {
                outline(level, start, along, length, half, EMERALD);
                outline(level, start.add(0, .4, 0), along, length, half * .55, HEART_GOLD);
            });
        blowAt(level, tree, 34);
        later(level, tree, 34, () -> {
            for (int k = 0; k <= 24; k++) {
                Vec3 at = ground(level, start.add(along.scale(k * 2)));
                emit(level, WOOD, at.x, at.y + 1, at.z, 26, 2.2, 1.0, 2.2, .35);
                emit(level, LEAVES, at.x, at.y + 2, at.z, 14, 2.0, 1.2, 2.0, .15);
                emit(level, HEART_GOLD, at.x, at.y + 1.4, at.z, 8, 1.8, .8, 1.8, 0);
                if (k % 4 == 0) emit(level, ParticleTypes.EXPLOSION, at.x, at.y + .8, at.z, 2, 1.2, .4, 1.2, 0);
                smashBall(level, at, 3.6, false);
            }
            play(level, start.add(along.scale(24)), SoundEvents.GENERIC_EXPLODE.value(), 5f, .45f);
            play(level, start.add(along.scale(24)), SoundEvents.WOOD_BREAK, 5f, .4f);
            area(level, start.add(along.scale(24)), length / 2 + half, p -> {
                Vec3 rel = flat(p.position().subtract(start));
                double s = rel.dot(along), side = Math.abs(rel.dot(sideVec));
                if (s < -1 || s > length + 1 || side > half + .6) return;
                if (hit(level, tree, p, 11f)) push(p, along, .55, 1.05);
            });
        });
        Vec3 canopy = tree.position().add(0, 88, 0);
        Set<UUID> podStruck = new HashSet<>();
        for (int k = 0; k < 5; k++) {
            double dist = 10 + k * 8.5;
            double flank = (k % 2 == 0 ? 1 : -1) * 10;
            Vec3 spot = ground(level, start.add(along.scale(dist)).add(sideVec.scale(flank)));
            int fire = 16 + k * 4, land = fire + 26;
            for (int t = 12; t < land; t += 3)
                later(level, tree, t, () -> ring(level, spot.add(0, .2, 0), 3.4, HEART_GOLD, 26));
            dropSeedPod(level, tree, canopy, spot, fire, land, podStruck, 7.5f, 2.2);
        }
    }

    /** Canopy Meteor Seeds: seven glowing seed-pods drop from 88 blocks up in the canopy onto marked circles. */
    private static void canopySeeds(ServerLevel level, ElderWorldTree tree, ServerPlayer target) {
        tree.brace(44);
        Vec3 centre = target.position();
        var rng = level.getRandom();
        Vec3 canopy = tree.position().add(0, 88, 0);
        Set<UUID> struck = new HashSet<>();
        for (int k = 0; k < 7; k++) {
            double a = rng.nextDouble() * Math.PI * 2, r = k == 0 ? 0 : 4 + rng.nextDouble() * 8;
            Vec3 spot = ground(level, centre.add(Math.cos(a) * r, 0, Math.sin(a) * r));
            int fire = 6 + k * 5, land = fire + 28;
            for (int t = 0; t < land; t += 3)
                later(level, tree, t, () -> {
                    ring(level, spot.add(0, .15, 0), 3.6, EMERALD, 28);
                    ring(level, spot.add(0, .15, 0), 1.5, HEART_GOLD, 12);
                });
            dropSeedPod(level, tree, canopy, spot, fire, land, struck, 8f, 2.4);
        }
    }

    private static void dropSeedPod(
            ServerLevel level,
            ElderWorldTree tree,
            Vec3 from,
            Vec3 spot,
            int fire,
            int land,
            Set<UUID> struck,
            float damage,
            double smashRadius) {
        int flight = Math.max(1, land - fire);
        later(level, tree, fire, () -> {
            var rng = level.getRandom();
            Vec3 start =
                    from.add((rng.nextDouble() - .5) * 36, (rng.nextDouble() - .5) * 8, (rng.nextDouble() - .5) * 36);
            emit(level, LEAVES, start.x, start.y, start.z, 16, 1.5, 1.5, 1.5, .1);
            var pod = SpellKit.effectBlock(level, start, Blocks.SHROOMLIGHT.defaultBlockState());
            if (pod == null) return;
            var spin = new Quaternionf().rotationXYZ(.4f, .7f, .5f);
            SpellKit.centred(pod, 1.8f, spin, 0);
            for (int t = 1; t <= flight; t++) {
                int tick = t;
                Scheduler.later(t, () -> {
                    if (pod.isRemoved()) return;
                    double f = tick / (double) flight;
                    Vec3 at = start.lerp(spot, f * f);
                    pod.setPos(at.x, at.y, at.z);
                    SpellKit.centred(pod, 1.8f, new Quaternionf(spin).rotateY(tick * .35f), 1);
                    emit(level, ParticleTypes.SPORE_BLOSSOM_AIR, at.x, at.y + 1, at.z, 2, .2, .2, .2, .02);
                });
            }
            SpellKit.dropLater(pod, flight + 1);
        });
        later(level, tree, land, () -> {
            emit(level, ParticleTypes.EXPLOSION_EMITTER, spot.x, spot.y + .6, spot.z, 1, 0, 0, 0, 0);
            emit(level, WOOD, spot.x, spot.y + .6, spot.z, 26, 1.5, .6, 1.5, .3);
            emit(level, EMERALD, spot.x, spot.y + .9, spot.z, 22, 1.6, .8, 1.6, 0);
            play(level, spot, SoundEvents.GENERIC_EXPLODE.value(), 3.5f, .75f);
            smashBall(level, spot, smashRadius, false);
            area(level, spot, 3.6, p -> {
                if (struck.add(p.getUUID()) && hit(level, tree, p, damage)) {
                    Bosses.poison(tree, p, 80);
                    push(p, dir(p.position().subtract(spot)), .65, .55);
                }
            });
        });
    }

    /** World-Pulse Rings: three huge golden-emerald shock rings roll out from 16 to 52 blocks. */
    private static void worldPulse(ServerLevel level, ElderWorldTree tree) {
        tree.brace(84);
        Vec3 c = tree.position();
        play(level, c.add(0, 30, 0), SoundEvents.WARDEN_SONIC_CHARGE, 5f, .4f);
        for (int t = 0; t < 24; t += 3) later(level, tree, t, () -> ring(level, c.add(0, .3, 0), 16, HEART_GOLD, 110));
        blowAt(level, tree, 24);
        Set<UUID> struck = new HashSet<>();
        for (int k = 0; k < 3; k++) {
            int start = 24 + k * 14;
            for (int t = 0; t <= 36; t++) {
                int tick = t;
                later(level, tree, start + tick, () -> {
                    double r = 16 + tick;
                    ring(level, c.add(0, .35, 0), r, EMERALD, (int) (r * 4));
                    if (tick % 2 == 0) ring(level, c.add(0, .6, 0), r, HEART_GOLD, (int) (r * 2.5));
                    if (tick == 0) {
                        play(level, c, SoundEvents.GENERIC_EXPLODE.value(), 5f, .35f);
                        emit(level, ParticleTypes.EXPLOSION, c.x, c.y + .8, c.z, 10, 14, .4, 14, 0);
                    }
                    area(level, c, r + 1.2, p -> {
                        double d = flat(p.position().subtract(c)).length();
                        if (d < r - 1.2 || !p.onGround() || !struck.add(p.getUUID())) return;
                        if (hit(level, tree, p, 7.5f)) push(p, dir(p.position().subtract(c)), .4, .7);
                    });
                });
            }
            later(level, tree, start + 37, struck::clear);
        }
    }

    /** Spore Gale: blasts a 42-block emerald-and-gold spore cone ahead for 2.5 seconds. */
    private static void sporeGale(ServerLevel level, ElderWorldTree tree, ServerPlayer target) {
        tree.brace(72);
        Vec3 along = aim(tree, target.position());
        Vec3 heart = tree.position().add(along.scale(14)).add(0, 32, 0);
        Vec3 origin = ground(level, tree.position().add(along.scale(16)));
        double length = 42, spread = Math.toRadians(24), base = Math.atan2(along.z, along.x);
        play(level, heart, SoundEvents.WARDEN_ROAR, 5f, .45f);
        for (int t = 0; t < 24; t += 3)
            later(level, tree, t, () -> {
                for (double a : new double[] {base - spread, base + spread})
                    line(
                            level,
                            origin.add(0, .3, 0),
                            origin.add(Math.cos(a) * length, .3, Math.sin(a) * length),
                            EMERALD,
                            .9);
            });
        blowAt(level, tree, 24);
        for (int t = 24; t <= 74; t += 2) {
            int tick = t;
            later(level, tree, t, () -> {
                var rng = level.getRandom();
                for (int k = 0; k < 16; k++) {
                    double a = base + (rng.nextDouble() * 2 - 1) * spread, d = rng.nextDouble() * length;
                    Vec3 at = origin.add(Math.cos(a) * d, 1 + rng.nextDouble() * 3.2, Math.sin(a) * d);
                    emit(level, EMERALD, at.x, at.y, at.z, 3, .6, .4, .6, 0);
                    emit(level, HEART_GOLD, at.x, at.y, at.z, 2, .5, .3, .5, 0);
                }
                if (tick % 8 == 0) play(level, heart, SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), 4f, .5f);
                if (tick % 10 != 4) return;
                area(level, origin, length, p -> {
                    Vec3 rel = flat(p.position().subtract(origin));
                    if (rel.length() > length
                            || Math.abs(Math.atan2(rel.z, rel.x) - base) > spread
                                    && Math.abs(Math.atan2(rel.z, rel.x) - base) < Math.PI * 2 - spread) return;
                    if (!hit(level, tree, p, 2.5f)) return;
                    p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 1), tree);
                    Bosses.poison(tree, p, 60);
                    push(p, along, .5, .15);
                });
            });
        }
    }

    /** Bough Sweep: sweeps 28 blocks sideways, crushing builds and knocking aside everything in reach. */
    private static void boughSweep(ServerLevel level, ElderWorldTree tree, ServerPlayer target) {
        tree.brace(34);
        Vec3 facing = dir(Vec3.directionFromRotation(0, tree.getYRot()));
        Vec3 right = new Vec3(-facing.z, 0, facing.x);
        Vec3 to = flat(target.position().subtract(tree.position()));
        Vec3 side = to.dot(right) >= 0 ? right : right.scale(-1);
        double length = 28, half = 18;
        Vec3 start = ground(level, tree.position());
        play(level, tree.position().add(0, 36, 0), SoundEvents.WARDEN_ROAR, 5f, .4f);
        for (int t = 0; t < 30; t += 3)
            later(level, tree, t, () -> outline(level, start, side, length + 10, half, WARN));
        Set<UUID> struck = new HashSet<>();
        later(level, tree, 30, () -> {
            tree.sweep(side.scale(.5), 56);
            play(level, tree.position(), SoundEvents.RAVAGER_STEP, 6f, .25f);
        });
        for (int t = 30; t <= 86; t++) {
            int tick = t;
            later(level, tree, t, () -> {
                Vec3 c = tree.position();
                emit(level, LEAVES, c.x, c.y + 8, c.z, 26, 16, 4, 16, .2);
                if (tick % 6 == 0) play(level, c, SoundEvents.RAVAGER_STEP, 5f, .3f);
                area(level, c, half + 2, p -> {
                    if (Math.abs(p.getY() - c.y) > 28 || !struck.add(p.getUUID())) return;
                    if (hit(level, tree, p, 12f)) push(p, side, 1.4, .8);
                });
            });
        }
    }

    static void shakeOff(ServerLevel level, ElderWorldTree tree) {
        tree.brace(42);
        Vec3 c = tree.position();
        play(level, c.add(0, 60, 0), SoundEvents.WARDEN_ROAR, 6f, .35f);
        for (int t = 0; t < 30; t += 2) {
            int tick = t;
            later(level, tree, t, () -> {
                Vec3 at = tree.position();
                ring(level, at.add(0, 63.3, 0), 22, WARN, 80);
                ring(level, at.add(0, 86.3, 0), 34, HEART_GOLD, 96);
                var rng = level.getRandom();
                for (int k = 0; k < 8; k++)
                    emit(
                            level,
                            LEAVES,
                            at.x + (rng.nextDouble() - .5) * 48,
                            at.y + 34 + rng.nextDouble() * 58,
                            at.z + (rng.nextDouble() - .5) * 48,
                            5,
                            1,
                            .8,
                            1,
                            .1);
                if (tick % 6 == 0) play(level, at.add(0, 50, 0), SoundEvents.WOOD_BREAK, 5f, .4f);
            });
        }
        blowAt(level, tree, 30);
        later(level, tree, 30, () -> {
            Vec3 at = tree.position();
            emit(level, ParticleTypes.EXPLOSION_EMITTER, at.x, at.y + 62, at.z, 4, 14, 10, 14, 0);
            emit(level, LEAVES, at.x, at.y + 72, at.z, 220, 22, 16, 22, .35);
            play(level, at.add(0, 50, 0), SoundEvents.GENERIC_EXPLODE.value(), 6f, .35f);
            for (ServerPlayer p : tree.riders(level))
                if (hit(level, tree, p, 6f)) push(p, dir(p.position().subtract(at)), 2.4, 1.1);
        });
    }

    static void rootCrush(ServerLevel level, ElderWorldTree tree) {
        tree.brace(40);
        Vec3 c = tree.position();
        double r = 16;
        play(level, c, SoundEvents.WARDEN_ROAR, 5f, .35f);
        for (int t = 0; t < 30; t += 2)
            later(level, tree, t, () -> {
                ring(level, c.add(0, .25, 0), r, WARN, 90);
                ring(level, c.add(0, .25, 0), r * .5, HEART_GOLD, 48);
            });
        blowAt(level, tree, 30);
        later(level, tree, 30, () -> {
            emit(level, ParticleTypes.EXPLOSION_EMITTER, c.x, c.y + .8, c.z, 3, 8, .4, 8, 0);
            emit(level, WOOD, c.x, c.y + .6, c.z, 130, 10, .6, 10, .35);
            play(level, c, SoundEvents.GENERIC_EXPLODE.value(), 6f, .3f);
            area(level, c, r, p -> {
                if (hit(level, tree, p, 12f)) push(p, dir(p.position().subtract(c)), 1.2, .7);
            });
        });
    }

    static void siege(ServerLevel level, ElderWorldTree tree, ServerPlayer quarry) {
        tree.brace(46);
        Vec3 c = quarry.position();
        BlockPos feet = quarry.blockPosition();
        play(level, tree.position().add(0, 30, 0), SoundEvents.WARDEN_ROAR, 5.5f, .35f);
        for (int t = 0; t < 40; t += 3)
            later(level, tree, t, () -> {
                ring(level, c.add(0, .2, 0), 3.8, WARN, 32);
                line(level, c.add(0, 36, 0), c.add(0, .5, 0), EMERALD, 1.2);
            });
        blowAt(level, tree, 40);
        later(level, tree, 40, () -> {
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
            emit(level, WOOD, c.x, c.y + 2, c.z, 70, 2, 3, 2, .35);
            play(level, c, SoundEvents.GENERIC_EXPLODE.value(), 4.5f, .55f);
            area(level, c, 3.8, p -> hit(level, tree, p, 8f));
        });
    }
}
