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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * The Jackal Judge (2026-12-22), from Egyptian myth's weighing of the heart: Weighing (two great pans fall in turn, so
 * you cross from one to the other), Burial Wraps (three linen strips lash out and drag you in) and Sealed Tomb (a
 * coffin of light closes round you with one side left open).
 */
final class JackalJudgeMoves {
    private JackalJudgeMoves() {}

    private static final ParticleOptions GOLD = dust(0xFFD35A), DARK = dust(0x5A3A8C), LINEN = dust(0xE9DDC0);
    private static final ParticleOptions SAND = rubble(Blocks.SAND);

    static void cast(int move, ServerLevel level, Mob boss, ServerPlayer target) {
        switch (move) {
            case 0 -> weighing(level, boss, target);
            case 1 -> wraps(level, boss, target);
            default -> tomb(level, boss, target);
        }
    }

    private static void brace(Mob boss, int ticks) {
        boss.getNavigation().stop();
        boss.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ticks, 8, false, false));
    }

    /** Weighing: a gold pan and a dark pan hang either side of you. The dark one drops first, the gold one after. */
    private static void weighing(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 50);
        Vec3 dir = toward(boss, target.position()), side = new Vec3(-dir.z, 0, dir.x), c = target.position();
        int first = level.getRandom().nextBoolean() ? 1 : -1;
        sound(level, c, SoundEvents.BELL_BLOCK, 2f, .6f);
        for (int k = 0; k < 2; k++) {
            int beat = 26 + k * 20;
            boolean gold = k == 1;
            // The pans meet under your feet, so standing still is caught by the first and crossing late by the second.
            Vec3 at = ground(level, c.add(side.scale((gold ? -first : first) * 3.6)));
            var pan = SpellKit.effectItem(
                    level, at.add(0, 9, 0), Items.GOLD_BLOCK, gold ? "judge_pan_gold" : "judge_pan_dark");
            if (pan != null) SpellKit.poseItem(pan, new Quaternionf(), 0, 0, 0);
            for (int t = 1; t <= beat; t++) {
                int tick = t;
                later(level, boss, t, () -> {
                    if (tick % 3 == 1) {
                        ring(level, at, 4.2, gold ? GOLD : DARK);
                        ring(level, at, 4.2 * (1 - tick / (double) beat), gold ? GOLD : DARK);
                    }
                    if (pan == null || pan.isRemoved()) return;
                    double fall = tick < beat - 5 ? 0 : (tick - beat + 5) / 5.0;
                    pan.setPos(at.x, at.y + 8.4 * (1 - fall * fall) + .5 + Math.sin(tick * .3) * .2 * (1 - fall), at.z);
                    SpellKit.poseItem(pan, new Quaternionf().rotationY(tick * .04f), 8, 8, 8);
                });
            }
            if (pan != null) SpellKit.dropLater(pan, beat + 8);
            later(level, boss, beat - 7, () -> boss.swingForAttack(InteractionHand.MAIN_HAND));
            later(level, boss, beat, () -> {
                sound(level, at, SoundEvents.ANVIL_LAND, 1.6f, gold ? .9f : .6f);
                puff(level, SAND, at.add(0, .4, 0), 60, 1.8, .3, 1.8, .15);
                area(level, at, 4.3, p -> hit(level, boss, p, 7.5f));
            });
        }
    }

    /** Burial Wraps: three strips of linen are drawn along the ground, then snap out and haul back what they catch. */
    private static void wraps(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 40);
        Vec3 from = boss.position(), dir = toward(boss, target.position());
        face(boss, dir);
        double base = angle(dir);
        sound(level, from, SoundEvents.HUSK_AMBIENT, 2f, .5f);
        var struck = new HashSet<UUID>();
        for (int k = -1; k <= 1; k++) {
            Vec3 way = dir(base + k * .5);
            warn(level, boss, 22, () -> lane(level, from, way, 15, 1.1, LINEN));
            for (int t = 22; t <= 34; t++) {
                double out = t <= 25 ? (t - 21) / 4.0 : 1 - (t - 25) / 9.0;
                later(level, boss, t, () -> {
                    for (double d = 1; d <= 15 * out; d += .7)
                        puff(
                                level,
                                LINEN,
                                from.add(way.scale(d)).add(0, 1.1 + Math.sin(d * 1.3) * .25, 0),
                                1,
                                0,
                                0,
                                0,
                                0);
                });
            }
            later(
                    level,
                    boss,
                    25,
                    () -> area(level, from, 16, p -> {
                        if (!inLane(p.position(), from, way, 15, 1.4) || !struck.add(p.getUUID())) return;
                        if (!hit(level, boss, p, 7)) return;
                        shove(p, toward(boss, p.position()).scale(-1.15).add(0, .35, 0));
                        p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 50, 1, false, true), boss);
                    }));
        }
        later(level, boss, 15, () -> boss.swingForAttack(InteractionHand.MAIN_HAND));
        later(level, boss, 25, () -> sound(level, from, SoundEvents.PLAYER_ATTACK_SWEEP, 2f, .6f));
    }

    /** Sealed Tomb: gold walls rise in a long box round you, one end open; get out before the lid comes down. */
    private static void tomb(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 46);
        Vec3 way = dir(level.getRandom().nextInt(4) * Math.PI / 2), side = new Vec3(-way.z, 0, way.x);
        Vec3 c = target.position(), foot = c.subtract(way.scale(4));
        sound(level, c, SoundEvents.GRINDSTONE_USE, 2f, .5f);
        for (int t = 1; t < 40; t += 3) {
            double high = Math.min(2.6, t * .12);
            boolean closing = t > 24;
            later(level, boss, t, () -> {
                for (double y = .2; y <= high; y += .8) {
                    Vec3 up = new Vec3(0, y, 0);
                    line(
                            level,
                            foot.add(side.scale(2.8)).add(up),
                            foot.add(side.scale(2.8)).add(way.scale(8)).add(up),
                            GOLD,
                            .9);
                    line(
                            level,
                            foot.subtract(side.scale(2.8)).add(up),
                            foot.subtract(side.scale(2.8)).add(way.scale(8)).add(up),
                            GOLD,
                            .9);
                    line(
                            level,
                            foot.add(side.scale(2.8)).add(up),
                            foot.subtract(side.scale(2.8)).add(up),
                            GOLD,
                            .9);
                }
                if (closing) puff(level, DARK, c.add(0, 3.2, 0), 40, 2.4, .1, 2.4, 0);
            });
        }
        later(level, boss, 33, () -> boss.swingForAttack(InteractionHand.MAIN_HAND));
        later(level, boss, 40, () -> {
            sound(level, c, SoundEvents.DEEPSLATE_BREAK, 2.4f, .5f);
            for (double d = 0; d <= 8; d++)
                puff(level, SAND, foot.add(way.scale(d)).add(0, .6, 0), 14, 1.4, .4, 1.4, .1);
            puff(level, ParticleTypes.SOUL, c.add(0, 1, 0), 24, 2, .5, 2, .05);
            area(level, c, 7, p -> {
                if (inLane(p.position(), foot, way, 8, 2.9) && hit(level, boss, p, 8))
                    p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 50, 0, false, true), boss);
            });
        });
    }
}
