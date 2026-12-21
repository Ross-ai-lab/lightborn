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
 * The Witch's Hut (2026-12-22), from the Slavic tale of Baba Yaga's house on hen's legs: Hen Stomp (four great
 * three-toed footprints come after you), Mortar and Pestle (a giant pestle pounds three times, each wider) and Come
 * Inside (its door opens and the hut breathes you in, then slams).
 */
final class WitchHutMoves {
    private WitchHutMoves() {}

    private static final ParticleOptions CLAW = dust(0xF2B63A), BREW = dust(0x86E05A), GLOW = dust(0xFFA94A);
    private static final ParticleOptions MUD = rubble(Blocks.PODZOL);

    static void cast(int move, ServerLevel level, Mob boss, ServerPlayer target) {
        switch (move) {
            case 0 -> stomp(level, boss, target);
            case 1 -> pestle(level, boss, target);
            default -> comeInside(level, boss, target);
        }
    }

    private static void brace(Mob boss, int ticks) {
        boss.getNavigation().stop();
        boss.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ticks, 8, false, false));
    }

    /** Hen Stomp: a footprint is drawn where you stand, three toes and a spur; it lands, and the next is drawn. */
    private static void stomp(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 70);
        sound(level, boss.position(), SoundEvents.CHICKEN_HURT_BABY.value(), 2.4f, .35f);
        for (int k = 0; k < 4; k++) {
            int start = 1 + k * 14, foot = k % 2 == 0 ? 1 : -1;
            later(level, boss, start, () -> {
                if (!target.isAlive() || target.level() != level) return;
                Vec3 at = ground(level, target.position()), way = toward(boss, at);
                double ahead = angle(way) + foot * .15;
                for (int t = 1; t < 17; t += 3) later(level, boss, t, () -> print(level, at, ahead, CLAW));
                later(level, boss, 9, () -> boss.swingForAttack(InteractionHand.MAIN_HAND));
                later(level, boss, 17, () -> {
                    sound(level, at, SoundEvents.RAVAGER_STEP, 2.4f, .6f);
                    print(level, at.add(0, .3, 0), ahead, MUD);
                    puff(level, MUD, at.add(0, .3, 0), 46, 1.5, .2, 1.5, .2);
                    area(level, at, 4, p -> {
                        boolean under = p.position().distanceTo(at) < 1.7;
                        for (double toe : new double[] {-.62, 0, .62, Math.PI})
                            under |= SpellKit.distToSegment(
                                            p.position(),
                                            at,
                                            at.add(dir(ahead + toe).scale(toe > 3 ? 2.2 : 3.6)))
                                    < 1;
                        if (under && hit(level, boss, p, 7)) shove(p, new Vec3(0, .45, 0));
                    });
                });
            });
        }
    }

    private static void print(ServerLevel level, Vec3 at, double ahead, ParticleOptions p) {
        Vec3 c = at.add(0, .2, 0);
        for (double toe : new double[] {-.62, 0, .62})
            line(level, c, c.add(dir(ahead + toe).scale(3.6)), p, .45);
        line(level, c, c.subtract(dir(ahead).scale(2.2)), p, .45);
    }

    /** Mortar and Pestle: the pestle hangs over one spot and pounds it three times, the ring growing with each blow. */
    private static void pestle(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 74);
        Vec3 at = ground(level, target.position());
        var pestle = SpellKit.effectItem(level, at.add(0, 8, 0), Items.STONE, "hut_pestle");
        if (pestle != null) SpellKit.poseItem(pestle, new Quaternionf(), 0, 0, 0);
        for (int t = 1; t <= 66; t++) {
            int inBeat = (t - 1) % 22 + 1, blow = (t - 1) / 22;
            double radius = 3 + blow * 1.7;
            double up = inBeat < 17 ? Math.min(1, inBeat / 8.0) : 1 - (inBeat - 16) / 6.0;
            int tick = t;
            later(level, boss, t, () -> {
                if (inBeat % 3 == 1) {
                    ring(level, at, radius, BREW);
                    ring(level, at, radius * (1 - inBeat / 22.0), BREW);
                }
                if (pestle != null && !pestle.isRemoved()) {
                    pestle.setPos(at.x, at.y + 7 * up, at.z);
                    SpellKit.poseFromBase(pestle, new Quaternionf().rotationY(tick * .1f), 5, 6.5f, 1);
                }
                if (inBeat == 14) boss.swingForAttack(InteractionHand.MAIN_HAND);
                if (inBeat != 22) return;
                sound(level, at, SoundEvents.GENERIC_EXPLODE.value(), 1.4f, .8f);
                sound(level, at, SoundEvents.STONE_BREAK, 2f, .5f);
                ring(level, at, radius, MUD);
                puff(level, MUD, at.add(0, .4, 0), 60, radius * .45, .3, radius * .45, .2);
                area(level, at, radius + .2, p -> hit(level, boss, p, 7));
            });
        }
        if (pestle != null) SpellKit.dropLater(pestle, 72);
    }

    /** Come Inside: a cone of firelight opens from its door and draws you up it for two seconds; then the door bites. */
    private static void comeInside(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 66);
        Vec3 c = boss.position(), dir = toward(boss, target.position());
        face(boss, dir);
        double mid = angle(dir), half = .55, reach = 15;
        sound(level, c, SoundEvents.WOODEN_DOOR_OPEN, 2.4f, .5f);
        sound(level, c, SoundEvents.WITCH_CELEBRATE, 2f, .6f);
        // The swing's off hand opens the door in the model.
        later(level, boss, 6, () -> boss.swingForAttack(InteractionHand.OFF_HAND));
        for (int t = 1; t <= 56; t++) {
            int tick = t;
            later(level, boss, t, () -> {
                if (tick % 4 == 1) {
                    cone(level, c, mid, half, reach, GLOW);
                    arc(level, c, 4.6, mid, half + .2, dust(0xF04A2A));
                }
                if (tick < 14) return;
                for (int i = 0; i < 5; i++) {
                    double a = mid + (level.getRandom().nextDouble() - .5) * 2 * half;
                    Vec3 q = c.add(dir(a).scale(4 + level.getRandom().nextDouble() * 11))
                            .add(0, 1, 0);
                    Vec3 in = c.add(0, 3, 0).subtract(q).normalize();
                    level.sendParticles(ParticleTypes.SMALL_FLAME, true, true, q.x, q.y, q.z, 0, in.x, in.y, in.z, .45);
                }
                area(level, c, reach, p -> {
                    if (!inCone(p.position(), c, mid, half, reach)) return;
                    shove(p, flat(c.subtract(p.position())).normalize().scale(.085));
                });
            });
        }
        var struck = new HashSet<UUID>();
        later(level, boss, 49, () -> boss.swingForAttack(InteractionHand.MAIN_HAND));
        later(level, boss, 57, () -> {
            sound(level, c, SoundEvents.WOODEN_DOOR_CLOSE, 3f, .4f);
            sound(level, c, SoundEvents.EVOKER_FANGS_ATTACK, 2f, .5f);
            arc(level, c.add(0, .6, 0), 4.2, mid, half + .2, ParticleTypes.CRIT);
            puff(level, GLOW, c.add(dir.scale(3)).add(0, 1.4, 0), 40, 1.6, .8, 1.6, 0);
            area(level, c, 5, p -> {
                if (apart(angle(flat(p.position().subtract(c))), mid) > half + .35 || !struck.add(p.getUUID())) return;
                if (hit(level, boss, p, 9)) shove(p, dir.scale(1.3).add(0, .5, 0));
            });
        });
    }
}
