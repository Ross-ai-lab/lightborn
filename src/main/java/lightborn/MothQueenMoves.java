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
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The Moth Queen (2026-12-12), mother of the Lantern Moths, roamer of jungles, mushroom fields, flower forests, dark
 * forests and pale gardens. Her signature is a stare you must look away from: a gold ring closes in on her while her
 * wing-eyes brighten, and anyone still facing her when they flash is struck and dazed. She also calls her moths and
 * leaves blooms of glowing dust that linger on the ground.
 */
final class MothQueenMoves {
    private MothQueenMoves() {}

    private static final DustParticleOptions GOLD = new DustParticleOptions(0xFFD86A, 1.8f);
    private static final DustParticleOptions DUST = new DustParticleOptions(0xC9A2FF, 1.5f);
    static final double GAZE_RANGE = 24, GAZE_CONE = .55, BLOOM_RADIUS = 2.2;
    static final int BLOOM_TICKS = 70, MAX_MOTHS = 6;

    static void cast(int move, ServerLevel level, Mob boss, ServerPlayer target) {
        switch (move) {
            case 0 -> gaze(level, boss);
            case 1 -> call(level, boss, target);
            default -> blooms(level, boss, target);
        }
    }

    private static void brace(Mob boss, int ticks) {
        boss.getNavigation().stop();
        boss.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ticks, 8, false, false));
    }

    /** True when the player is looking toward the queen: her body inside their view cone. */
    static boolean facing(ServerPlayer p, Vec3 eyes) {
        Vec3 to = eyes.subtract(p.getEyePosition());
        return to.lengthSqr() > .01 && p.getLookAngle().dot(to.normalize()) > GAZE_CONE;
    }

    /**
     * Mesmerising Gaze: a gold ring shrinks in toward her over two seconds while her wing-eyes brighten; when it
     * reaches her they flash. Everyone within 24 blocks who is still facing her is struck and dazed. Turn away.
     */
    private static void gaze(ServerLevel level, Mob boss) {
        brace(boss, 50);
        Vec3 c = boss.position(), eyes = c.add(0, 4.5, 0);
        sound(level, c, SoundEvents.ALLAY_AMBIENT_WITHOUT_ITEM);
        for (int t = 0; t <= 40; t += 2) {
            int tick = t;
            later(level, boss, tick, () -> {
                Bosses.ring(level, c.add(0, .15, 0), 12 - tick * .25, GOLD, 50);
                level.sendParticles(ParticleTypes.END_ROD, eyes.x, eyes.y, eyes.z, 2 + tick / 6, 2.4, 1.4, 2.4, .01);
                if (tick % 10 == 0) sound(level, c, SoundEvents.AMETHYST_BLOCK_CHIME);
            });
        }
        later(level, boss, 42, () -> {
            sound(level, c, SoundEvents.ILLUSIONER_CAST_SPELL);
            level.sendParticles(ParticleTypes.END_ROD, eyes.x, eyes.y, eyes.z, 90, 2.5, 1.5, 2.5, .35);
            for (var p : level.getEntitiesOfClass(ServerPlayer.class, new AABB(c, c).inflate(GAZE_RANGE))) {
                if (p.isSpectator() || !facing(p, eyes) || !hit(level, boss, p, 7)) continue;
                p.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 120, 0, false, true), boss);
                p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 3, false, true), boss);
            }
        });
    }

    /** Moth Call: she beats her wings and three Lantern Moths come out of the dark to her, six at most round her. */
    private static void call(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 30);
        Vec3 c = boss.position();
        sound(level, c, SoundEvents.PHANTOM_FLAP);
        level.sendParticles(DUST, c.x, c.y + 4, c.z, 60, 3, 1.5, 3, 0);
        int near = level.getEntitiesOfClass(
                        LanternMoth.class, boss.getBoundingBox().inflate(24))
                .size();
        var rng = level.getRandom();
        for (int k = 0; k < Math.min(3, MAX_MOTHS - near); k++) {
            int n = k;
            later(level, boss, 10 + k * 6, () -> {
                var moth = ModEntities.LANTERN_MOTH.create(level, EntitySpawnReason.MOB_SUMMONED);
                if (moth == null) return;
                double a = n * 2.094 + rng.nextDouble();
                moth.snapTo(c.x + Math.cos(a) * 3, c.y + 4.5, c.z + Math.sin(a) * 3, 0, 0);
                if (level.addFreshEntity(moth)) {
                    moth.setTarget(target);
                    level.sendParticles(
                            ParticleTypes.END_ROD, moth.getX(), moth.getY(), moth.getZ(), 12, .4, .4, .4, .05);
                }
            });
        }
    }

    /**
     * Dust Bloom: violet circles mark four spots round you; glowing dust blooms on each and hangs there for three and
     * a half seconds, stinging whoever stands in it. Leave the circles and stay out until they fade.
     */
    private static void blooms(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 30);
        sound(level, boss.position(), SoundEvents.SPORE_BLOSSOM_PLACE);
        var rng = level.getRandom();
        for (int k = 0; k < 4; k++) {
            double a = k * 1.571 + rng.nextDouble() * .6;
            Vec3 aim = k == 0 ? target.position() : target.position().add(Math.cos(a) * 3.8, 0, Math.sin(a) * 3.8);
            var ground = SpellKit.standing(level, aim);
            Vec3 c = ground != null ? Vec3.atBottomCenterOf(ground) : aim;
            for (int t = 0; t < 20; t += 4)
                later(level, boss, 1 + t, () -> Bosses.ring(level, c.add(0, .1, 0), BLOOM_RADIUS, DUST, 18));
            var stung = new HashSet<UUID>();
            for (int t = 0; t < BLOOM_TICKS; t += 5) {
                int tick = t;
                later(level, boss, 22 + tick, () -> {
                    level.sendParticles(DUST, c.x, c.y + .8, c.z, 14, BLOOM_RADIUS * .5, .6, BLOOM_RADIUS * .5, 0);
                    level.sendParticles(ParticleTypes.SPORE_BLOSSOM_AIR, c.x, c.y + 1.2, c.z, 6, 1, .6, 1, 0);
                    Bosses.ring(level, c.add(0, .1, 0), BLOOM_RADIUS, DUST, 14);
                    if (tick % 20 == 0) stung.clear();
                    area(level, c, BLOOM_RADIUS, p -> {
                        if (stung.add(p.getUUID()) && hit(level, boss, p, 3))
                            p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0, false, true), boss);
                    });
                });
            }
        }
    }
}
