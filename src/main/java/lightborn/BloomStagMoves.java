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
 * The Bloom Stag (2026-12-12), roamer of savannas, meadows, cherry groves and flower fields. Every move is drawn on
 * the ground first: pink circles under the travelling petal whirls, green circles where roots will burst, and two
 * pink lines bounding the cone of its antler toss.
 */
final class BloomStagMoves {
    private BloomStagMoves() {}

    private static final DustParticleOptions BLOOM = new DustParticleOptions(0xFF9CCB, 1.5f);
    private static final DustParticleOptions SAP = new DustParticleOptions(0x7FD15A, 1.5f);
    static final double WHIRL_RADIUS = 1.9, ROOT_RADIUS = 1.8, TOSS_RANGE = 7, TOSS_HALF_ANGLE = .62;

    static void cast(int move, ServerLevel level, Mob boss, ServerPlayer target) {
        switch (move) {
            case 0 -> whirls(level, boss, target);
            case 1 -> roots(level, boss, target);
            default -> toss(level, boss, target);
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

    /** Petal Whirls: it shakes its antler tree and three whirlwinds of petals set off across the ground at you. */
    private static void whirls(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 30);
        Vec3 from = boss.position(), dir = direction(boss, target);
        sound(level, from, SoundEvents.CHERRY_LEAVES_BREAK);
        level.sendParticles(ParticleTypes.CHERRY_LEAVES, from.x, from.y + 6, from.z, 80, 2.5, 1, 2.5, .1);
        for (int w = 0; w < 3; w++) {
            Vec3 heading = dir.yRot((w - 1) * .38f);
            var struck = new HashSet<UUID>();
            for (int t = 0; t < 70; t += 2) {
                int tick = t;
                later(level, boss, 14 + tick, () -> {
                    Vec3 at = from.add(heading.scale(2.5 + tick * .3));
                    var ground = SpellKit.standing(level, at);
                    Vec3 c = ground != null ? Vec3.atBottomCenterOf(ground) : at;
                    Bosses.ring(level, c.add(0, .1, 0), WHIRL_RADIUS, BLOOM, 16);
                    for (int k = 0; k < 6; k++) {
                        double a = tick * .7 + k * Math.PI / 3, h = (k % 3) * .9 + .3;
                        double r = WHIRL_RADIUS * (.4 + h * .2);
                        level.sendParticles(
                                ParticleTypes.CHERRY_LEAVES,
                                c.x + Math.cos(a) * r,
                                c.y + h,
                                c.z + Math.sin(a) * r,
                                1,
                                0,
                                0,
                                0,
                                0);
                    }
                    if (tick % 8 == 0) sound(level, c, SoundEvents.ELYTRA_FLYING);
                    area(level, c, WHIRL_RADIUS, p -> {
                        if (struck.add(p.getUUID()) && hit(level, boss, p, 6)) {
                            p.setDeltaMovement(p.getDeltaMovement().add(0, .9, 0));
                            p.needsSync = true;
                        }
                    });
                });
            }
        }
    }

    /** Root Snare: green circles mark five spots round you; a second later roots burst from each and hold you fast. */
    private static void roots(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 40);
        sound(level, boss.position(), SoundEvents.ROOTED_DIRT_BREAK);
        var rng = level.getRandom();
        for (int k = 0; k < 5; k++) {
            Vec3 aim = k == 0
                    ? target.position()
                    : target.position().add(Math.cos(k * 1.257 + rng.nextDouble()) * 3.2, 0, Math.sin(k * 1.257) * 3.2);
            var ground = SpellKit.standing(level, aim);
            Vec3 c = ground != null ? Vec3.atBottomCenterOf(ground) : aim;
            for (int t = 0; t < 24; t += 6)
                later(level, boss, 2 + t, () -> Bosses.ring(level, c.add(0, .1, 0), ROOT_RADIUS, SAP, 18));
            later(level, boss, 26, () -> burstRoots(level, boss, c));
        }
    }

    private static void burstRoots(ServerLevel level, Mob boss, Vec3 c) {
        var dirt = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ROOTED_DIRT.defaultBlockState());
        level.sendParticles(dirt, c.x, c.y + .3, c.z, 40, .8, .3, .8, .2);
        level.sendParticles(ParticleTypes.CHERRY_LEAVES, c.x, c.y + 1, c.z, 14, .8, .6, .8, .05);
        sound(level, c, SoundEvents.ROOTED_DIRT_BREAK);
        for (int r = 0; r < 4; r++) {
            float yaw = r * 1.571f + .3f;
            var root = SpellKit.effectItem(level, c, Items.MANGROVE_ROOTS, "bloom_root");
            if (root == null) continue;
            for (int t = 0; t <= 30; t++) {
                int tick = t;
                later(level, boss, tick, () -> {
                    if (root.isRemoved()) return;
                    float grow = tick < 5 ? tick / 5f : tick > 24 ? Math.max(0, (30 - tick) / 6f) : 1;
                    SpellKit.poseItem(
                            root,
                            new Quaternionf().rotationY(yaw).rotateX(.35f),
                            1.6f * grow,
                            2.6f * grow,
                            1.6f * grow);
                });
            }
            SpellKit.dropLater(root, 32);
        }
        area(level, c, ROOT_RADIUS, p -> {
            if (hit(level, boss, p, 7))
                p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 6, false, true), boss);
        });
    }

    /** Antler Toss: it lowers its head; two pink lines mark the cone ahead; then it flings everything in it skyward. */
    private static void toss(ServerLevel level, Mob boss, ServerPlayer target) {
        Vec3 from = boss.position(), dir = direction(boss, target);
        brace(boss, 30);
        sound(level, from, SoundEvents.GOAT_SCREAMING_PREPARE_RAM);
        for (int t = 0; t < 20; t += 5)
            later(level, boss, t + 1, () -> {
                for (float side : new float[] {(float) -TOSS_HALF_ANGLE, (float) TOSS_HALF_ANGLE})
                    SpellKit.line(
                            level,
                            from.add(0, .15, 0),
                            from.add(dir.yRot(side).scale(TOSS_RANGE)).add(0, .15, 0),
                            BLOOM,
                            .45);
            });
        later(level, boss, 22, () -> {
            sound(level, from, SoundEvents.GOAT_RAM_IMPACT);
            for (int k = 0; k < 24; k++) {
                Vec3 p = from.add(dir.yRot((float) ((k / 23.0 - .5) * 2 * TOSS_HALF_ANGLE))
                        .scale(2 + (k % 4) * 1.4));
                level.sendParticles(ParticleTypes.CHERRY_LEAVES, p.x, p.y + .5, p.z, 4, .3, .4, .3, .2);
                level.sendParticles(ParticleTypes.SWEEP_ATTACK, p.x, p.y + 1, p.z, 1, 0, 0, 0, 0);
            }
            area(level, from, TOSS_RANGE, p -> {
                if (inCone(p.position(), from, dir) && hit(level, boss, p, 8)) {
                    p.setDeltaMovement(dir.x * .6, 1.25, dir.z * .6);
                    p.needsSync = true;
                }
            });
        });
    }

    static boolean inCone(Vec3 at, Vec3 from, Vec3 dir) {
        return inCone(at, from, dir, TOSS_RANGE, TOSS_HALF_ANGLE);
    }

    static boolean inCone(Vec3 at, Vec3 from, Vec3 dir, double range, double halfAngle) {
        Vec3 to = at.subtract(from).multiply(1, 0, 1);
        double d = to.length();
        if (d > range || d < .01) return d < .01;
        return Math.acos(Math.max(-1, Math.min(1, to.normalize().dot(dir)))) <= halfAngle;
    }
}
