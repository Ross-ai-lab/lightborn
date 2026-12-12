package lightborn;

import static lightborn.BossAbilities.area;
import static lightborn.BossAbilities.hit;
import static lightborn.BossAbilities.later;
import static lightborn.BossAbilities.sound;

import java.util.HashSet;
import java.util.UUID;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * The Sun Scarab (2026-12-12), roamer of deserts, badlands and savannas. Every move is drawn on the ground first:
 * three orange lanes where sun fragments will roll, sand-coloured circles where scarabs will burst out, and for its
 * Heat Dome a wide orange ring with one gold circle of shade under its own body, the only safe place.
 */
final class SunScarabMoves {
    private SunScarabMoves() {}

    private static final DustParticleOptions SUNLIGHT = new DustParticleOptions(0xFF9A2E, 1.7f);
    private static final DustParticleOptions SAND = new DustParticleOptions(0xE8D29A, 1.6f);
    private static final DustParticleOptions SHADE = new DustParticleOptions(0xFFF2B0, 1.8f);
    static final double ROLL_RANGE = 18, ROLL_WIDTH = 1.7, SWARM_RADIUS = 1.8, DOME_RANGE = 10, SHADE_RADIUS = 3.2;
    static final double[] ROLL_FAN = {-.3, 0, .3};

    static void cast(int move, ServerLevel level, Mob boss, ServerPlayer target) {
        switch (move) {
            case 0 -> roll(level, boss, target);
            case 1 -> swarm(level, boss, target);
            default -> dome(level, boss);
        }
    }

    private static Vec3 direction(Mob boss, ServerPlayer target) {
        Vec3 delta = target.position().subtract(boss.position()).multiply(1, 0, 1);
        return delta.lengthSqr() < .01 ? boss.getLookAngle().multiply(1, 0, 1).normalize() : delta.normalize();
    }

    private static void brace(Mob boss, int ticks) {
        boss.getNavigation().stop();
        boss.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ticks, 8, false, false));
    }

    /** Sun Roll: three orange lanes fan out toward you; it breaks three fragments off its sun and rolls them down them. */
    private static void roll(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 50);
        Vec3 from = boss.position(), dir = direction(boss, target);
        sound(level, from, SoundEvents.BLAZE_AMBIENT);
        for (int t = 0; t < 24; t += 4)
            later(level, boss, t + 1, () -> {
                for (double fan : ROLL_FAN) {
                    Vec3 d = dir.yRot((float) fan), side = new Vec3(-d.z, 0, d.x).scale(ROLL_WIDTH * .6);
                    Vec3 end = from.add(d.scale(ROLL_RANGE));
                    SpellKit.line(
                            level, from.add(side).add(0, .15, 0), end.add(side).add(0, .15, 0), SUNLIGHT, .6);
                    SpellKit.line(
                            level,
                            from.subtract(side).add(0, .15, 0),
                            end.subtract(side).add(0, .15, 0),
                            SUNLIGHT,
                            .6);
                }
            });
        for (double fan : ROLL_FAN) {
            Vec3 d = dir.yRot((float) fan);
            var ball = SpellKit.effectItem(level, from.add(0, 4.5, 0), Items.SUNFLOWER, "sun_fragment");
            var struck = new HashSet<UUID>();
            for (int t = 0; t <= 34; t++) {
                int tick = t;
                later(level, boss, 6 + tick, () -> {
                    // It drops from the sun to the ground in front, then rolls the lane's length.
                    Vec3 at = tick < 14
                            ? from.add(0, 4.5, 0).lerp(from.add(d.scale(2)).add(0, 1.2, 0), tick / 14.0)
                            : from.add(d.scale(2 + (ROLL_RANGE - 2) * (tick - 14) / 20.0))
                                    .add(0, 1.2, 0);
                    if (ball != null && !ball.isRemoved()) {
                        ball.setPos(at.x, at.y, at.z);
                        float spin = tick < 14 ? tick * .2f : (tick - 14) * .55f;
                        SpellKit.poseItem(
                                ball,
                                new Quaternionf()
                                        .rotationY((float) Math.atan2(d.x, d.z))
                                        .rotateX(spin),
                                2.4f,
                                2.4f,
                                2.4f);
                    }
                    level.sendParticles(ParticleTypes.FLAME, at.x, at.y - .6, at.z, 4, .5, .2, .5, .02);
                    if (tick < 14) return;
                    if (tick % 4 == 0) sound(level, at, SoundEvents.FIRECHARGE_USE);
                    area(level, at, ROLL_WIDTH, p -> {
                        if (!struck.add(p.getUUID()) || !hit(level, boss, p, 8)) return;
                        p.igniteForSeconds(3);
                        Vec3 out = new Vec3(-d.z, 0, d.x);
                        if (p.position().subtract(at).dot(out) < 0) out = out.reverse();
                        p.setDeltaMovement(out.x * 1.1, .4, out.z * 1.1);
                        p.needsSync = true;
                    });
                });
            }
            if (ball != null) SpellKit.dropLater(ball, 42);
        }
    }

    /** Scarab Swarm: six sand circles round you; a second later golden scarabs burst out of each and bite. */
    private static void swarm(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 40);
        sound(level, boss.position(), SoundEvents.SILVERFISH_AMBIENT);
        var rng = level.getRandom();
        var sand = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SAND.defaultBlockState());
        for (int k = 0; k < 6; k++) {
            double a = k * 1.047 + rng.nextDouble() * .5;
            Vec3 aim = k == 0 ? target.position() : target.position().add(Math.cos(a) * 3.6, 0, Math.sin(a) * 3.6);
            var ground = SpellKit.standing(level, aim);
            Vec3 c = ground != null ? Vec3.atBottomCenterOf(ground) : aim;
            for (int t = 0; t < 26; t += 4)
                later(level, boss, 1 + t, () -> {
                    Bosses.ring(level, c.add(0, .1, 0), SWARM_RADIUS, SAND, 16);
                    level.sendParticles(sand, c.x, c.y + .1, c.z, 3, .6, 0, .6, .02);
                });
            later(level, boss, 28, () -> {
                level.sendParticles(sand, c.x, c.y + .4, c.z, 50, .8, .4, .8, .2);
                sound(level, c, SoundEvents.SAND_BREAK);
                for (int b = 0; b < 3; b++) {
                    double ba = b * 2.094 + rng.nextDouble();
                    Vec3 bp = c.add(Math.cos(ba) * .7, 0, Math.sin(ba) * .7);
                    var beetle = SpellKit.effectItem(level, bp, Items.GOLD_NUGGET, "sand_scarab");
                    for (int t = 0; t <= 16; t++) {
                        int tick = t;
                        later(level, boss, tick, () -> {
                            if (beetle == null || beetle.isRemoved()) return;
                            double h = Math.sin(tick / 16.0 * Math.PI) * 1.6;
                            beetle.setPos(bp.x, bp.y + h, bp.z);
                            SpellKit.poseItem(
                                    beetle, new Quaternionf().rotationY((float) (ba + tick * .5)), 1f, 1f, 1f);
                        });
                    }
                    if (beetle != null) SpellKit.dropLater(beetle, 18);
                }
                area(level, c, SWARM_RADIUS, p -> {
                    if (hit(level, boss, p, 6))
                        p.addEffect(new MobEffectInstance(MobEffects.HUNGER, 100, 1, false, true), boss);
                });
            });
        }
    }

    /**
     * Heat Dome: its sun blazes up; a wide orange ring marks the heat and a gold circle marks the shade under its own
     * shell. When the sun flares, everyone in the ring but outside that shade burns.
     */
    private static void dome(ServerLevel level, Mob boss) {
        brace(boss, 56);
        Vec3 c = boss.position();
        sound(level, c, SoundEvents.BEACON_POWER_SELECT);
        for (int t = 0; t < 40; t += 4)
            later(level, boss, t + 1, () -> {
                Bosses.ring(level, c.add(0, .12, 0), DOME_RANGE, SUNLIGHT, 64);
                Bosses.ring(level, c.add(0, .12, 0), SHADE_RADIUS, SHADE, 26);
                level.sendParticles(ParticleTypes.END_ROD, c.x, c.y + 4.8, c.z, 6, .6, .6, .6, .04);
            });
        later(level, boss, 42, () -> {
            sound(level, c, SoundEvents.BLAZE_SHOOT);
            sound(level, c, SoundEvents.GENERIC_EXPLODE.value());
            for (int k = 0; k < 48; k++) {
                double a = k * Math.PI * 2 / 48;
                for (double r = SHADE_RADIUS + .6; r <= DOME_RANGE; r += 1.6)
                    level.sendParticles(
                            ParticleTypes.FLAME,
                            c.x + Math.cos(a) * r,
                            c.y + .4,
                            c.z + Math.sin(a) * r,
                            1,
                            .1,
                            .4,
                            .1,
                            .03);
            }
            level.sendParticles(ParticleTypes.END_ROD, c.x, c.y + 4.8, c.z, 80, .5, .5, .5, .5);
            area(level, c, DOME_RANGE, p -> {
                if (p.position().subtract(c).multiply(1, 0, 1).length() <= SHADE_RADIUS) return;
                if (hit(level, boss, p, 7)) p.igniteForSeconds(4);
            });
        });
    }
}
