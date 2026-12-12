package lightborn;

import static lightborn.BossAbilities.area;
import static lightborn.BossAbilities.hit;
import static lightborn.BossAbilities.later;
import static lightborn.BossAbilities.sound;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * The Lamplighter (2026-12-12), roamer of dark forests, pale gardens, swamps and taigas. It is the mod's light turned
 * against you: it swings its soul lantern, sends wisps after you, and snuffs out all light round it except three gold
 * circles it leaves lit. Every move is drawn on the ground first.
 */
final class LamplighterMoves {
    private LamplighterMoves() {}

    private static final DustParticleOptions SOUL = new DustParticleOptions(0x6FE6FF, 1.6f);
    private static final DustParticleOptions GOLD = new DustParticleOptions(0xFFD25A, 1.8f);
    static final double SWEEP_RANGE = 7.5, SWEEP_HALF_ANGLE = 1.25, SNUFF_RANGE = 10, HAVEN_RADIUS = 1.7;

    static void cast(int move, ServerLevel level, Mob boss, ServerPlayer target) {
        switch (move) {
            case 0 -> sweep(level, boss, target);
            case 1 -> wisps(level, boss, target);
            default -> snuff(level, boss, target);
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

    /** Lantern Sweep: a blue arc is drawn on the ground before it; the lantern swings through it in soul fire. */
    private static void sweep(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 34);
        Vec3 from = boss.position(), dir = direction(boss, target);
        sound(level, from, SoundEvents.SOUL_ESCAPE.value());
        for (int t = 0; t < 22; t += 4)
            later(level, boss, t + 1, () -> {
                for (int k = 0; k <= 24; k++) {
                    Vec3 p = from.add(dir.yRot((float) ((k / 24.0 - .5) * 2 * SWEEP_HALF_ANGLE))
                            .scale(SWEEP_RANGE));
                    level.sendParticles(SOUL, p.x, p.y + .15, p.z, 1, 0, 0, 0, 0);
                }
                for (float side : new float[] {(float) -SWEEP_HALF_ANGLE, (float) SWEEP_HALF_ANGLE})
                    SpellKit.line(
                            level,
                            from.add(0, .15, 0),
                            from.add(dir.yRot(side).scale(SWEEP_RANGE)).add(0, .15, 0),
                            SOUL,
                            .5);
            });
        for (int s = 0; s <= 8; s++) {
            int step = s;
            later(level, boss, 24 + step, () -> {
                // The swing travels from one edge of the arc to the other.
                double a = (step / 8.0 - .5) * 2 * SWEEP_HALF_ANGLE;
                for (double r = 1.5; r <= SWEEP_RANGE; r += .9) {
                    Vec3 p = from.add(dir.yRot((float) a).scale(r));
                    level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.x, p.y + 1.2, p.z, 3, .2, .3, .2, .03);
                }
                if (step == 0) sound(level, from, SoundEvents.BLAZE_SHOOT);
            });
        }
        later(
                level,
                boss,
                28,
                () -> area(level, from, SWEEP_RANGE, p -> {
                    if (!BloomStagMoves.inCone(p.position(), from, dir, SWEEP_RANGE, SWEEP_HALF_ANGLE)) return;
                    if (hit(level, boss, p, 8)) p.igniteForSeconds(3);
                }));
    }

    /**
     * Wisp Procession: five small lanterns float out of its robe and drift after you for three seconds, each casting a
     * blue circle under it; whatever a wisp touches it bursts on, and the rest burst where they hang.
     */
    private static void wisps(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 30);
        sound(level, boss.position(), SoundEvents.SOUL_ESCAPE.value());
        List<Vec3[]> wisps = new ArrayList<>();
        var rng = level.getRandom();
        for (int k = 0; k < 5; k++) {
            double a = k * 1.257 + rng.nextDouble() * .4;
            Vec3[] at = {boss.position().add(Math.cos(a) * 2.5, 3 + rng.nextDouble(), Math.sin(a) * 2.5)};
            var lamp = SpellKit.effectItem(level, at[0], Items.SOUL_LANTERN, "wisp_lantern");
            wisps.add(at);
            boolean[] done = {false};
            double speed = .16 + k * .015;
            for (int t = 0; t <= 64; t++) {
                int tick = t;
                later(level, boss, 6 + tick, () -> {
                    if (done[0]) return;
                    Vec3 aim = target.isAlive() && target.level() == level
                            ? target.position().add(0, 1, 0)
                            : at[0];
                    Vec3 to = aim.subtract(at[0]);
                    if (tick > 8 && to.length() > .01)
                        at[0] = at[0].add(to.normalize().scale(Math.min(to.length(), speed)));
                    Vec3 c = at[0];
                    if (lamp != null && !lamp.isRemoved()) {
                        lamp.setPos(c.x, c.y + Math.sin(tick * .3) * .15, c.z);
                        SpellKit.poseItem(lamp, new Quaternionf().rotationY(tick * .2f), 1.1f, 1.1f, 1.1f);
                    }
                    level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, c.x, c.y + .3, c.z, 1, .1, .1, .1, .01);
                    var ground = SpellKit.standing(level, c);
                    if (ground != null && tick % 3 == 0)
                        Bosses.ring(level, Vec3.atBottomCenterOf(ground).add(0, .1, 0), 1.2, SOUL, 10);
                    boolean touching = target.position().add(0, 1, 0).distanceTo(c) < 1.3;
                    if (touching || tick == 64) {
                        done[0] = true;
                        burst(level, boss, c);
                        if (lamp != null) lamp.discard();
                    }
                });
            }
        }
    }

    private static void burst(ServerLevel level, Mob boss, Vec3 c) {
        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, c.x, c.y, c.z, 30, .6, .6, .6, .08);
        level.sendParticles(ParticleTypes.SOUL, c.x, c.y, c.z, 8, .4, .4, .4, .02);
        sound(level, c, SoundEvents.SOUL_SAND_BREAK);
        area(level, c, 1.6, p -> {
            if (hit(level, boss, p, 6))
                p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 30, 0, false, true), boss);
        });
    }

    /**
     * Lights Out: it raises the lantern and a wide blue ring marks the dark it will make. Three gold circles stay lit
     * inside it. When the lantern closes, anyone in the ring but outside the gold is struck and left in Darkness.
     */
    private static void snuff(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 60);
        Vec3 c = boss.position();
        sound(level, c, SoundEvents.BEACON_DEACTIVATE);
        var rng = level.getRandom();
        List<Vec3> havens = new ArrayList<>();
        for (int k = 0; k < 3; k++) {
            double a = k * 2.094 + rng.nextDouble() * .8;
            Vec3 aim = c.add(Math.cos(a) * 6, 0, Math.sin(a) * 6);
            var ground = SpellKit.standing(level, aim);
            havens.add(ground != null ? Vec3.atBottomCenterOf(ground) : aim);
        }
        for (int t = 0; t < 44; t += 4)
            later(level, boss, t + 1, () -> {
                Bosses.ring(level, c.add(0, .12, 0), SNUFF_RANGE, SOUL, 64);
                for (Vec3 h : havens) {
                    Bosses.ring(level, h.add(0, .12, 0), HAVEN_RADIUS, GOLD, 18);
                    level.sendParticles(ParticleTypes.END_ROD, h.x, h.y + 1.6, h.z, 1, .2, .4, .2, .01);
                }
            });
        later(level, boss, 46, () -> {
            sound(level, c, SoundEvents.WARDEN_SONIC_CHARGE);
            for (int k = 0; k < 70; k++) {
                double a = k * Math.PI * 2 / 70;
                level.sendParticles(
                        ParticleTypes.LARGE_SMOKE,
                        c.x + Math.cos(a) * SNUFF_RANGE * .8,
                        c.y + 1,
                        c.z + Math.sin(a) * SNUFF_RANGE * .8,
                        2,
                        .6,
                        .6,
                        .6,
                        .01);
            }
            area(level, c, SNUFF_RANGE, p -> {
                if (havens.stream().anyMatch(h -> p.position().distanceTo(h) <= HAVEN_RADIUS + .3)) return;
                if (hit(level, boss, p, 7))
                    p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 120, 0, false, true), boss);
            });
        });
    }
}
