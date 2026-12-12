package lightborn;

import static lightborn.BossAbilities.area;
import static lightborn.BossAbilities.hit;
import static lightborn.BossAbilities.later;
import static lightborn.BossAbilities.sound;

import java.util.HashSet;
import java.util.UUID;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * The Stormcrest Roc (2026-12-12), roamer of mountains, windswept hills, beaches, stony shores and savannas. Every move
 * is drawn on the ground first: yellow circles where its thrown feathers will call lightning, two white lines bounding
 * the cone of its wingbeat, and a yellow circle that chases you before each bolt of its storm.
 */
final class StormcrestMoves {
    private StormcrestMoves() {}

    private static final DustParticleOptions SPARK = new DustParticleOptions(0xFFE85A, 1.6f);
    private static final DustParticleOptions GALE = new DustParticleOptions(0xE8F4FF, 1.5f);
    static final double STRIKE_RADIUS = 2.2, GALE_RANGE = 9, GALE_HALF_ANGLE = .7;

    static void cast(int move, ServerLevel level, Mob boss, ServerPlayer target) {
        switch (move) {
            case 0 -> volley(level, boss, target);
            case 1 -> gale(level, boss, target);
            default -> storm(level, boss, target);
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

    /** A bolt of lightning on a marked spot: the flash and thunder are vanilla's, the harm is the roc's. */
    private static void strike(ServerLevel level, Mob boss, Vec3 c, float damage) {
        var bolt = EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.TRIGGERED);
        if (bolt != null) {
            bolt.setPos(c);
            bolt.setVisualOnly(true);
            level.addFreshEntity(bolt);
        }
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y + .6, c.z, 40, 1.2, .8, 1.2, .3);
        level.sendParticles(ParticleTypes.END_ROD, c.x, c.y + 1, c.z, 24, .3, 1.5, .3, .12);
        area(level, c, STRIKE_RADIUS, p -> hit(level, boss, p, damage));
    }

    /**
     * Thunder Volley: it rears and flings five storm feathers in a fan; each lands point-down in a yellow circle, and
     * lightning finds every feather a second later.
     */
    private static void volley(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 46);
        Vec3 from = boss.position().add(0, 4.2, 0), dir = direction(boss, target);
        double reach = Math.max(5, Math.min(11, target.position().distanceTo(boss.position())));
        sound(level, from, SoundEvents.PHANTOM_FLAP);
        for (int k = 0; k < 5; k++) {
            Vec3 aim = boss.position().add(dir.yRot((float) ((k - 2) * .3)).scale(reach + (k % 2) * 1.5));
            var ground = SpellKit.standing(level, aim);
            Vec3 c = ground != null ? Vec3.atBottomCenterOf(ground) : aim;
            var feather = SpellKit.effectItem(level, from, Items.FEATHER, "storm_feather");
            float yaw = (float) Math.atan2(c.x - from.x, c.z - from.z);
            for (int t = 0; t <= 14; t++) {
                int tick = t;
                later(level, boss, 4 + tick, () -> {
                    double f = tick / 14.0;
                    Vec3 at = from.lerp(c.add(0, .6, 0), f).add(0, Math.sin(f * Math.PI) * 2.5, 0);
                    if (feather != null && !feather.isRemoved()) {
                        feather.setPos(at.x, at.y, at.z);
                        SpellKit.poseItem(
                                feather, new Quaternionf().rotationY(yaw).rotateX(2.4f), 1.4f, 1.4f, 1.4f);
                    }
                    level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 2, .1, .1, .1, .02);
                });
            }
            for (int t = 0; t < 36; t += 5)
                later(level, boss, 2 + t, () -> Bosses.ring(level, c.add(0, .1, 0), STRIKE_RADIUS, SPARK, 18));
            if (feather != null) SpellKit.dropLater(feather, 44);
            later(level, boss, 40 + k * 2, () -> strike(level, boss, c, 7));
        }
    }

    /** Gale Wingbeat: it spreads its wings; two white lines mark the cone; one beat throws everything in it away. */
    private static void gale(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 34);
        Vec3 from = boss.position(), dir = direction(boss, target);
        sound(level, from, SoundEvents.ENDER_DRAGON_FLAP);
        for (int t = 0; t < 22; t += 4)
            later(level, boss, t + 1, () -> {
                for (float side : new float[] {(float) -GALE_HALF_ANGLE, (float) GALE_HALF_ANGLE})
                    SpellKit.line(
                            level,
                            from.add(0, .15, 0),
                            from.add(dir.yRot(side).scale(GALE_RANGE)).add(0, .15, 0),
                            GALE,
                            .45);
            });
        later(level, boss, 24, () -> {
            sound(level, from, SoundEvents.BREEZE_WIND_CHARGE_BURST.value());
            for (int k = 0; k < 30; k++) {
                Vec3 p = from.add(dir.yRot((float) ((k / 29.0 - .5) * 2 * GALE_HALF_ANGLE))
                        .scale(1.5 + (k % 5) * 1.6));
                level.sendParticles(ParticleTypes.GUST, p.x, p.y + 1, p.z, 1, .2, .3, .2, 0);
                level.sendParticles(ParticleTypes.CLOUD, p.x, p.y + .6, p.z, 3, .3, .3, .3, .15);
            }
            var struck = new HashSet<UUID>();
            area(level, from, GALE_RANGE, p -> {
                if (!BloomStagMoves.inCone(p.position(), from, dir, GALE_RANGE, GALE_HALF_ANGLE)
                        || !struck.add(p.getUUID())) return;
                if (hit(level, boss, p, 6)) {
                    p.setDeltaMovement(dir.x * 2.2, .5, dir.z * 2.2);
                    p.needsSync = true;
                }
            });
        });
    }

    /** Storm Call: thunderclouds gather over you; three times a yellow circle marks where you stand and lightning follows. */
    private static void storm(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 60);
        sound(level, boss.position(), SoundEvents.TRIDENT_THUNDER.value());
        level.sendParticles(
                ParticleTypes.LARGE_SMOKE, boss.getX(), boss.getY() + 6, boss.getZ(), 40, 1.5, .5, 1.5, .02);
        for (int w = 0; w < 3; w++) {
            later(level, boss, 4 + w * 16, () -> {
                if (!target.isAlive() || target.level() != level) return;
                var ground = SpellKit.standing(level, target.position());
                Vec3 c = ground != null ? Vec3.atBottomCenterOf(ground) : target.position();
                level.sendParticles(ParticleTypes.LARGE_SMOKE, c.x, c.y + 9, c.z, 30, 1.6, .3, 1.6, .01);
                for (int t = 0; t < 18; t += 4)
                    later(level, boss, t, () -> Bosses.ring(level, c.add(0, .1, 0), STRIKE_RADIUS, SPARK, 20));
                later(level, boss, 20, () -> strike(level, boss, c, 8));
            });
        }
    }
}
