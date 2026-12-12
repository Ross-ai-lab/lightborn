package lightborn;

import static lightborn.BossAbilities.area;
import static lightborn.BossAbilities.hit;
import static lightborn.BossAbilities.later;
import static lightborn.BossAbilities.sound;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.UUID;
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
 * Rimeshell (2026-12-12), the glacier tortoise of the snow lands. Every move is drawn on the ground before it lands:
 * a frost ring for the stomp, a pale circle under each falling icicle, two frost lines bounding the shell's slide.
 */
final class RimeshellMoves {
    private RimeshellMoves() {}

    private static final DustParticleOptions FROST = new DustParticleOptions(0xBFF4FF, 1.5f);
    static final double STOMP_RADIUS = 7.5, ICICLE_RADIUS = 1.7, SLIDE_HALF_WIDTH = 2.6;

    static void cast(int move, ServerLevel level, Mob boss, ServerPlayer target) {
        switch (move) {
            case 0 -> stomp(level, boss);
            case 1 -> icicles(level, boss, target);
            default -> slide(level, boss, target);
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

    /** Glacier Stomp: it rears, a frost ring marks the ground, and a wave of ice rolls out to the ring's edge. */
    private static void stomp(ServerLevel level, Mob boss) {
        Vec3 at = boss.position();
        brace(boss, 40);
        sound(level, at, SoundEvents.RAVAGER_ROAR);
        for (int t : new int[] {0, 10, 20})
            later(level, boss, t + 1, () -> Bosses.ring(level, at, STOMP_RADIUS, FROST, 60));
        var struck = new HashSet<UUID>();
        for (int step = 0; step <= 7; step++) {
            int s = step;
            later(level, boss, 26 + s, () -> {
                double r = 1.5 + s * (STOMP_RADIUS - 1.5) / 7;
                Bosses.ring(level, at, r, ParticleTypes.SNOWFLAKE, (int) (r * 9));
                Bosses.ring(level, at.add(0, .3, 0), r, ParticleTypes.END_ROD, (int) (r * 3));
                if (s == 0) {
                    sound(level, at, SoundEvents.GLASS_BREAK);
                    sound(level, at, SoundEvents.GENERIC_EXPLODE.value());
                }
                area(level, at, r + .6, p -> {
                    if (Math.abs(p.position().subtract(at).horizontalDistance() - r) < 1.3
                            && struck.add(p.getUUID())
                            && hit(level, boss, p, 9))
                        p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 2), boss);
                });
            });
        }
    }

    /** Icicle Barrage: the crags on its back loose a volley; each icicle falls on a circle marked a second before. */
    private static void icicles(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 50);
        sound(level, boss.position(), SoundEvents.AMETHYST_BLOCK_RESONATE);
        var rng = level.getRandom();
        var marks = new ArrayList<Vec3>();
        marks.add(target.position());
        for (int i = 0; i < 6; i++) {
            double a = rng.nextDouble() * Math.PI * 2, r = 2 + rng.nextDouble() * 4.5;
            Vec3 p = target.position().add(Math.cos(a) * r, 0, Math.sin(a) * r);
            Vec3 ground = SpellKit.standing(level, p) != null ? Vec3.atBottomCenterOf(SpellKit.standing(level, p)) : p;
            marks.add(ground);
        }
        // The volley rises from the shell.
        level.sendParticles(
                ParticleTypes.SNOWFLAKE, boss.getX(), boss.getY() + 6.5, boss.getZ(), 60, 1.5, .5, 1.5, .25);
        for (int k = 0; k < marks.size(); k++) {
            Vec3 m = marks.get(k);
            int delay = 4 + k * 3;
            for (int t = 0; t < 22; t += 6) {
                int tt = t;
                later(level, boss, delay + tt, () -> Bosses.ring(level, m.add(0, .1, 0), ICICLE_RADIUS, FROST, 18));
            }
            later(level, boss, delay + 14, () -> dropIcicle(level, boss, m));
        }
    }

    private static void dropIcicle(ServerLevel level, Mob boss, Vec3 at) {
        var icicle = SpellKit.effectItem(level, at.add(0, 12, 0), Items.PACKED_ICE, "rimeshell_icicle");
        for (int t = 0; t <= 8; t++) {
            int tick = t;
            later(level, boss, tick, () -> {
                if (icicle == null || icicle.isRemoved()) return;
                double fall = 12 * (1 - Math.pow(tick / 8.0, 2));
                icicle.setPos(at.x, at.y + fall, at.z);
                SpellKit.poseItem(icicle, new Quaternionf().rotationY(tick * .2f), 2.4f, 3.4f, 2.4f);
                if (tick < 8) return;
                level.sendParticles(ParticleTypes.ITEM_SNOWBALL, at.x, at.y + .4, at.z, 24, .7, .3, .7, .15);
                level.sendParticles(ParticleTypes.SNOWFLAKE, at.x, at.y + .6, at.z, 18, .6, .4, .6, .12);
                sound(level, at, SoundEvents.GLASS_BREAK);
                area(level, at, ICICLE_RADIUS, p -> {
                    if (hit(level, boss, p, 7)) p.setTicksFrozen(Math.max(p.getTicksFrozen(), 160));
                });
            });
        }
        if (icicle != null) SpellKit.dropLater(icicle, 30);
    }

    /** Shell Slide: it draws in its head, two frost lines mark its lane, then it spins down the lane like a sled. */
    private static void slide(ServerLevel level, Mob boss, ServerPlayer target) {
        Vec3 dir = direction(boss, target), start = boss.position();
        Vec3 side = new Vec3(-dir.z, 0, dir.x).scale(SLIDE_HALF_WIDTH);
        double length = 18;
        brace(boss, 24);
        sound(level, start, SoundEvents.SHULKER_CLOSE);
        for (int t = 0; t < 24; t += 6)
            later(level, boss, t + 1, () -> {
                SpellKit.line(
                        level, start.add(side).add(0, .15, 0), start.add(side).add(dir.scale(length)), FROST, .5);
                SpellKit.line(
                        level,
                        start.subtract(side).add(0, .15, 0),
                        start.subtract(side).add(dir.scale(length)),
                        FROST,
                        .5);
            });
        var struck = new HashSet<UUID>();
        for (int t = 0; t < 14; t++) {
            int tick = t;
            later(level, boss, 24 + tick, () -> {
                boss.setDeltaMovement(dir.x * 1.25, boss.getDeltaMovement().y, dir.z * 1.25);
                boss.needsSync = true;
                boss.setYRot(boss.getYRot() + 40);
                level.sendParticles(
                        ParticleTypes.SNOWFLAKE, boss.getX(), boss.getY() + .5, boss.getZ(), 14, 2, .3, 2, .05);
                level.sendParticles(
                        ParticleTypes.ITEM_SNOWBALL, boss.getX(), boss.getY() + .2, boss.getZ(), 8, 2.2, .1, 2.2, .1);
                if (tick % 4 == 0) sound(level, boss.position(), SoundEvents.POWDER_SNOW_BREAK);
                area(level, boss.position(), 3.4, p -> {
                    if (struck.add(p.getUUID()) && hit(level, boss, p, 9)) {
                        Vec3 push = p.position()
                                .subtract(boss.position())
                                .multiply(1, 0, 1)
                                .normalize();
                        p.setDeltaMovement(push.x * 1.1, .45, push.z * 1.1);
                        p.needsSync = true;
                    }
                });
            });
        }
    }
}
