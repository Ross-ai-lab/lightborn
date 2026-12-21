package lightborn;

import static lightborn.BossAbilities.area;
import static lightborn.BossAbilities.hit;
import static lightborn.BossAbilities.later;
import static lightborn.ColossusKit.*;

import java.util.HashSet;
import java.util.UUID;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * The Thunder Drummer (2026-12-22), from Japanese myth's storm drummer: On the Beat (three beats you jump in time),
 * Lightning Sticks (two drumsticks stand in the ground and a live wire snaps between them) and Rolling Drum (one of
 * its drums rolls down a lane and back).
 */
final class ThunderDrummerMoves {
    private ThunderDrummerMoves() {}

    private static final ParticleOptions BOLT = dust(0xFFF27A), CLOUD = dust(0x9FB4E8), RED = dust(0xF0533C);

    static void cast(int move, ServerLevel level, Mob boss, ServerPlayer target) {
        switch (move) {
            case 0 -> onTheBeat(level, boss);
            case 1 -> sticks(level, boss, target);
            default -> rollingDrum(level, boss, target);
        }
    }

    private static void brace(Mob boss, int ticks) {
        boss.getNavigation().stop();
        boss.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ticks, 8, false, false));
    }

    /** On the Beat: a ring closes on the drummer three times; as it reaches him the ground jolts, so be in the air. */
    private static void onTheBeat(ServerLevel level, Mob boss) {
        brace(boss, 78);
        Vec3 c = boss.position();
        double reach = 11;
        for (int k = 0; k < 3; k++) {
            int start = k * 24, beat = start + 24;
            for (int t = 1; t <= 23; t += 2) {
                double r = 1.5 + (reach - 1.5) * (1 - t / 23.0);
                later(level, boss, start + t, () -> {
                    ring(level, c, r, BOLT);
                    ring(level, c, reach, CLOUD);
                });
            }
            // Two soft taps count the beat in, so it can be heard as well as seen.
            for (int tap : new int[] {8, 16})
                later(
                        level,
                        boss,
                        start + tap,
                        () -> sound(level, c, SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 2f, .8f));
            later(level, boss, beat - 7, () -> boss.swingForAttack(InteractionHand.MAIN_HAND));
            later(level, boss, beat, () -> {
                sound(level, c, SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 3f, .5f);
                sound(level, c, SoundEvents.LIGHTNING_BOLT_IMPACT, 1.6f, 1.2f);
                for (double r = 2; r <= reach; r += 2.2) ring(level, c.add(0, .1, 0), r, BOLT);
                puff(level, ParticleTypes.ELECTRIC_SPARK, c.add(0, .4, 0), 90, reach * .45, .15, reach * .45, .3);
                area(level, c, reach + .3, p -> {
                    if (p.onGround()) hit(level, boss, p, 6);
                });
            });
        }
    }

    /** Lightning Sticks: twice, two sticks stab in either side of you and a wire of lightning snaps between them. */
    private static void sticks(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 40);
        double first = level.getRandom().nextDouble() * Math.PI;
        for (int k = 0; k < 2; k++) {
            int start = k * 22, turn = k;
            later(level, boss, start + 1, () -> {
                if (!target.isAlive() || target.level() != level) return;
                Vec3 c = target.position(), way = dir(first + turn * Math.PI / 2);
                Vec3 a = ground(level, c.subtract(way.scale(7))), b = ground(level, c.add(way.scale(7)));
                boss.swingForAttack(InteractionHand.MAIN_HAND);
                for (Vec3 end : new Vec3[] {a, b}) {
                    var stick = SpellKit.effectItem(level, end.add(0, 8, 0), Items.STICK, "drummer_stick");
                    if (stick == null) continue;
                    for (int t = 1; t <= 5; t++) {
                        double up = 8 * (1 - t / 5.0);
                        later(level, boss, t, () -> {
                            if (stick.isRemoved()) return;
                            stick.setPos(end.x, end.y + up, end.z);
                            SpellKit.poseFromBase(stick, new Quaternionf().rotationZ(.18f), 2.2f, 2.8f, 1);
                        });
                    }
                    SpellKit.dropLater(stick, 30);
                    later(level, boss, 5, () -> sound(level, end, SoundEvents.TRIDENT_HIT_GROUND, 1.6f, .7f));
                }
                for (int t = 6; t < 24; t += 3)
                    later(level, boss, t, () -> line(level, a.add(0, .25, 0), b.add(0, .25, 0), CLOUD, .8));
                later(level, boss, 24, () -> {
                    sound(level, c, SoundEvents.LIGHTNING_BOLT_IMPACT, 2f, 1.4f);
                    var rng = level.getRandom();
                    for (int strand = 0; strand < 3; strand++) {
                        Vec3 at = a.add(0, 1.4, 0);
                        for (int i = 1; i <= 9; i++) {
                            Vec3 next = a.lerp(b, i / 9.0).add(0, 1.4 + (rng.nextDouble() - .5) * 1.3, 0);
                            line(level, at, next, strand == 0 ? ParticleTypes.END_ROD : BOLT, .4);
                            at = next;
                        }
                    }
                    area(level, c, 9, p -> {
                        if (SpellKit.distToSegment(p.position(), a, b) < 1.3 && hit(level, boss, p, 8))
                            p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 30, 2, false, true), boss);
                    });
                });
            });
        }
    }

    /** Rolling Drum: a drum rolls out along its lane, bumps to a stop, and comes rolling home. */
    private static void rollingDrum(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 60);
        Vec3 from = boss.position(), dir = toward(boss, target.position());
        face(boss, dir);
        float yaw = (float) -angle(dir);
        sound(level, from, SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 2.6f, .6f);
        warn(level, boss, 18, () -> lane(level, from, dir, 18, 2, RED));
        later(level, boss, 11, () -> boss.swingForAttack(InteractionHand.MAIN_HAND));
        var drum = SpellKit.effectItem(level, from.add(0, 1.8, 0), Items.OAK_LOG, "thunder_drum");
        if (drum != null) SpellKit.poseItem(drum, new Quaternionf(), 0, 0, 0);
        var out = new HashSet<UUID>();
        var back = new HashSet<UUID>();
        for (int t = 18; t <= 58; t++) {
            double k = (t - 18) / 40.0, along = 1.5 + 16.5 * Math.sin(k * Math.PI);
            int tick = t;
            later(level, boss, t, () -> {
                Vec3 at = ground(level, from.add(dir.scale(along)));
                if (drum != null && !drum.isRemoved()) {
                    drum.setPos(at.x, at.y + 1.7, at.z);
                    // Its axle lies across the lane, so it turns as a wheel does.
                    SpellKit.poseItem(
                            drum, new Quaternionf().rotationY(yaw).rotateZ((float) (-along / 1.7)), 3.4f, 3.4f, 3.4f);
                }
                puff(level, ParticleTypes.ELECTRIC_SPARK, at.add(0, .3, 0), 6, .8, .2, .8, .15);
                if (tick % 6 == 0) sound(level, at, SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 1.6f, .7f);
                area(level, at, 2.3, p -> {
                    var struck = k < .5 ? out : back;
                    if (struck.add(p.getUUID()) && hit(level, boss, p, 7))
                        shove(p, dir.scale(k < .5 ? .7 : -.7).add(0, .4, 0));
                });
            });
        }
        if (drum != null) SpellKit.dropLater(drum, 60);
    }
}
