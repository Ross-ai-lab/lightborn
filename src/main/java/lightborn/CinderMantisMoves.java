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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * The Cinder Mantis, volcanic ambush roamer: Scissor Guillotine (converging fiery X-blades that pull you inward),
 * Ember Pounce (leaping slam leaving a burning cinder cross), and Furnace Arcs (three fanning magma blade waves).
 */
final class CinderMantisMoves {
    private CinderMantisMoves() {}

    private static final DustParticleOptions EMBER = new DustParticleOptions(0xFF7B24, 1.8f);
    private static final DustParticleOptions GOLD = new DustParticleOptions(0xFFD66B, 1.6f);
    private static final BlockParticleOption MAGMA =
            new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MAGMA_BLOCK.defaultBlockState());

    static void cast(int move, ServerLevel level, Mob boss, ServerPlayer target) {
        switch (move) {
            case 0 -> scissorGuillotine(level, boss, target);
            case 1 -> emberPounce(level, boss, target);
            default -> furnaceArcs(level, boss, target);
        }
    }

    private static Vec3 flatDir(Mob boss, ServerPlayer target) {
        Vec3 d = target.position().subtract(boss.position()).multiply(1, 0, 1);
        return d.lengthSqr() < .01 ? new Vec3(1, 0, 0) : d.normalize();
    }

    private static void brace(Mob boss, int ticks) {
        boss.getNavigation().stop();
        boss.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ticks, 8, false, false));
    }

    /** Scissor Guillotine: two fiery blades converge into a diamond ahead, pulling prey into the snap. */
    private static void scissorGuillotine(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 34);
        Vec3 c = boss.position();
        Vec3 dir = flatDir(boss, target);
        Vec3 side = new Vec3(-dir.z, 0, dir.x);
        boss.setYRot((float) Math.toDegrees(Math.atan2(-dir.x, dir.z)));
        boss.setYBodyRot(boss.getYRot());
        Vec3 focus = c.add(dir.scale(6.5));
        Vec3 leftStart = c.add(side.scale(4.2));
        Vec3 rightStart = c.add(side.scale(-4.2));
        sound(level, c, SoundEvents.BLAZE_AMBIENT);
        for (int t = 0; t < 20; t += 4) {
            later(level, boss, t + 1, () -> {
                SpellKit.line(level, leftStart.add(0, .2, 0), focus.add(0, .2, 0), EMBER, .55);
                SpellKit.line(level, rightStart.add(0, .2, 0), focus.add(0, .2, 0), EMBER, .55);
                Bosses.ring(level, focus.add(0, .15, 0), 2.5, GOLD, 22);
            });
        }
        later(level, boss, 15, () -> boss.swingForAttack(InteractionHand.MAIN_HAND));
        later(level, boss, 22, () -> {
            sound(level, focus, SoundEvents.PLAYER_ATTACK_SWEEP);
            sound(level, focus, SoundEvents.FIRECHARGE_USE);
            for (int k = 0; k <= 12; k++) {
                Vec3 a = leftStart.lerp(focus, k / 12.0).add(0, 1.0, 0);
                Vec3 b = rightStart.lerp(focus, k / 12.0).add(0, 1.0, 0);
                level.sendParticles(ParticleTypes.SWEEP_ATTACK, a.x, a.y, a.z, 1, 0, 0, 0, 0);
                level.sendParticles(ParticleTypes.SWEEP_ATTACK, b.x, b.y, b.z, 1, 0, 0, 0, 0);
                level.sendParticles(ParticleTypes.FLAME, a.x, a.y, a.z, 2, .1, .2, .1, .02);
                level.sendParticles(ParticleTypes.FLAME, b.x, b.y, b.z, 2, .1, .2, .1, .02);
            }
            level.sendParticles(MAGMA, focus.x, focus.y + .5, focus.z, 35, .9, .5, .9, .2);
            var struck = new HashSet<UUID>();
            area(level, c.add(dir.scale(4.5)), 6.2, p -> {
                boolean inBlade = SpellKit.distToSegment(p.position(), leftStart, focus) < 1.35
                        || SpellKit.distToSegment(p.position(), rightStart, focus) < 1.35
                        || p.position().distanceTo(focus) < 2.6;
                if (!inBlade || !struck.add(p.getUUID())) return;
                if (hit(level, boss, p, 9)) {
                    Bosses.ignite(boss, p, 3);
                    double keep = 1 - p.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
                    Vec3 in = focus.subtract(p.position()).multiply(1, 0, 1);
                    if (in.lengthSqr() > .2)
                        p.setDeltaMovement(p.getDeltaMovement()
                                .add(in.normalize().scale(.45 * keep))
                                .add(0, .3 * keep, 0));
                    p.needsSync = true;
                }
            });
        });
    }

    /** Ember Pounce: crouches, leaps onto the marked magma circle, and leaves a burning cinder cross. */
    private static void emberPounce(ServerLevel level, Mob boss, ServerPlayer target) {
        var spot = SpellKit.standing(level, target.position());
        Vec3 c = spot != null ? Vec3.atBottomCenterOf(spot) : target.position();
        double radius = 4.2;
        boss.getNavigation().stop();
        sound(level, boss.position(), SoundEvents.RAVAGER_ROAR);
        for (int t = 0; t < 34; t += 3)
            later(level, boss, t, () -> Bosses.ring(level, c.add(0, .12, 0), radius, EMBER, 32));
        later(level, boss, 12, () -> {
            Vec3 from = boss.position();
            for (int t = 1; t <= 14; t++) {
                int tick = t;
                later(level, boss, t, () -> {
                    double f = tick / 14.0;
                    Vec3 at = from.lerp(c, f).add(0, Math.sin(f * Math.PI) * 6.5, 0);
                    boss.setPos(at.x, at.y, at.z);
                    boss.setDeltaMovement(Vec3.ZERO);
                    boss.fallDistance = 0;
                    level.sendParticles(ParticleTypes.FLAME, at.x, at.y + 1.0, at.z, 6, .5, .4, .5, .03);
                });
            }
        });
        later(level, boss, 20, () -> boss.swingForAttack(InteractionHand.MAIN_HAND));
        later(level, boss, 27, () -> {
            sound(level, c, SoundEvents.GENERIC_EXPLODE.value());
            level.sendParticles(MAGMA, c.x, c.y + .4, c.z, 60, 1.5, .4, 1.5, .25);
            level.sendParticles(ParticleTypes.FLAME, c.x, c.y + .5, c.z, 70, 2.0, .6, 2.0, .12);
            for (int k = 0; k < 4; k++) {
                double a = k * Math.PI / 2;
                SpellKit.line(level, c.add(0, .25, 0), c.add(Math.cos(a) * 6.5, .25, Math.sin(a) * 6.5), GOLD, .5);
            }
            area(level, c, radius, p -> {
                if (hit(level, boss, p, 9)) Bosses.ignite(boss, p, 4);
            });
        });
    }

    /** Furnace Arcs: fires three fanned magma crescent waves along the ground. */
    private static void furnaceArcs(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 42);
        Vec3 from = boss.position();
        Vec3 dir = flatDir(boss, target);
        double base = Math.atan2(dir.z, dir.x);
        double[] angles = {base - .42, base, base + .42};
        double len = 15.0;
        sound(level, from, SoundEvents.BLAZE_SHOOT);
        for (int t = 0; t < 18; t += 4)
            later(level, boss, t + 1, () -> {
                for (double a : angles)
                    SpellKit.line(
                            level,
                            from.add(0, .18, 0),
                            from.add(Math.cos(a) * len, .18, Math.sin(a) * len),
                            EMBER,
                            .65);
            });
        later(level, boss, 12, () -> boss.swingForAttack(InteractionHand.MAIN_HAND));
        var struck = new HashSet<UUID>();
        for (int t = 0; t <= 16; t++) {
            int tick = t;
            later(level, boss, 20 + tick, () -> {
                double d = 1.5 + (len - 1.5) * tick / 16.0;
                for (double a : angles) {
                    Vec3 head = from.add(Math.cos(a) * d, .6, Math.sin(a) * d);
                    level.sendParticles(ParticleTypes.FLAME, head.x, head.y, head.z, 5, .25, .3, .25, .04);
                    level.sendParticles(EMBER, head.x, head.y + .4, head.z, 3, .2, .2, .2, 0);
                    area(level, head, 1.55, p -> {
                        if (struck.add(p.getUUID()) && hit(level, boss, p, 5)) Bosses.ignite(boss, p, 2);
                    });
                }
                if (tick % 4 == 0) sound(level, from, SoundEvents.FIRECHARGE_USE);
            });
        }
    }
}
