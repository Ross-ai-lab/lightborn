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
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/**
 * The Hoarfrost Owl (2026-12-12), roamer of the snow lands and old taigas. Its signature is a frost beam it sweeps all
 * the way round by turning its head: a pale line on the ground shows where the beam starts and which way it turns.
 */
final class HoarfrostOwlMoves {
    private HoarfrostOwlMoves() {}

    private static final DustParticleOptions FROST = new DustParticleOptions(0xBFEFFF, 1.7f);
    private static final DustParticleOptions WARN = new DustParticleOptions(0x6FC8FF, 1.6f);
    static final double BEAM_RANGE = 13, BEAM_SAFE = 1.6, CONE_RANGE = 10, CONE_HALF = .5, SWOOP_RADIUS = 3;

    static void cast(int move, ServerLevel level, Mob boss, ServerPlayer target) {
        switch (move) {
            case 0 -> stare(level, boss, target);
            case 1 -> blizzard(level, boss, target);
            default -> swoop(level, boss, target);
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

    /**
     * Frost Stare: a pale line marks where its gaze starts, with arrows of frost showing the way it will turn. Then the
     * owl turns its head right round and a frost beam sweeps the full circle in three seconds. Move with the beam,
     * stand right at its feet, or stay beyond its reach.
     */
    private static void stare(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 90);
        Vec3 c = boss.position(), dir = direction(boss, target).yRot(-.9f);
        int turn = level.getRandom().nextBoolean() ? 1 : -1;
        sound(level, c, SoundEvents.SNOW_GOLEM_AMBIENT);
        for (int t = 0; t < 26; t += 4)
            later(level, boss, t + 1, () -> {
                SpellKit.line(
                        level,
                        c.add(dir.scale(BEAM_SAFE)).add(0, .15, 0),
                        c.add(dir.scale(BEAM_RANGE)).add(0, .15, 0),
                        WARN,
                        .45);
                Bosses.ring(level, c.add(0, .12, 0), BEAM_RANGE, FROST, 70);
                for (int k = 1; k <= 3; k++) {
                    Vec3 arrow = c.add(dir.yRot(turn * k * .18f).scale(BEAM_RANGE * .75));
                    level.sendParticles(WARN, arrow.x, arrow.y + .3, arrow.z, 2, .1, .1, .1, 0);
                }
            });
        var struck = new HashSet<UUID>();
        int sweep = 60;
        for (int t = 0; t <= sweep; t++) {
            int tick = t;
            later(level, boss, 28 + tick, () -> {
                Vec3 beam = dir.yRot((float) (turn * Math.PI * 2 * tick / sweep));
                boss.setYRot((float) Math.toDegrees(Math.atan2(-beam.x, beam.z)));
                boss.setYHeadRot(boss.getYRot());
                for (double r = BEAM_SAFE; r <= BEAM_RANGE; r += .8) {
                    Vec3 p = c.add(beam.scale(r));
                    level.sendParticles(ParticleTypes.SNOWFLAKE, p.x, p.y + 1, p.z, 1, .1, .15, .1, .01);
                    if (((int) r) % 3 == 0) level.sendParticles(FROST, p.x, p.y + .6, p.z, 1, 0, 0, 0, 0);
                }
                if (tick % 10 == 0) sound(level, c, SoundEvents.POWDER_SNOW_STEP);
                area(level, c, BEAM_RANGE, p -> {
                    Vec3 to = p.position().subtract(c).multiply(1, 0, 1);
                    double d = to.length();
                    if (d < BEAM_SAFE || d < .01 || to.normalize().dot(beam) < .985) return;
                    if (struck.add(p.getUUID()) && hit(level, boss, p, 7))
                        p.setTicksFrozen(p.getTicksRequiredToFreeze() + 120);
                });
            });
        }
    }

    /** Feather Blizzard: two pale lines mark a cone; it spreads its wings and a storm of ice feathers fills it. */
    private static void blizzard(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 40);
        Vec3 from = boss.position(), dir = direction(boss, target);
        sound(level, from, SoundEvents.PHANTOM_FLAP);
        for (int t = 0; t < 22; t += 4)
            later(level, boss, t + 1, () -> {
                for (float side : new float[] {(float) -CONE_HALF, (float) CONE_HALF})
                    SpellKit.line(
                            level,
                            from.add(0, .15, 0),
                            from.add(dir.yRot(side).scale(CONE_RANGE)).add(0, .15, 0),
                            WARN,
                            .45);
            });
        var struck = new HashSet<UUID>();
        for (int t = 0; t < 14; t++) {
            int tick = t;
            later(level, boss, 24 + tick, () -> {
                for (int k = 0; k < 10; k++) {
                    double a = (k / 9.0 - .5) * 2 * CONE_HALF, r = 1.5 + tick * .65;
                    Vec3 p = from.add(dir.yRot((float) a).scale(r));
                    level.sendParticles(ParticleTypes.SNOWFLAKE, p.x, p.y + 1.4, p.z, 2, .2, .3, .2, .05);
                    level.sendParticles(ParticleTypes.ITEM_SNOWBALL, p.x, p.y + 1.2, p.z, 1, .1, .1, .1, .05);
                }
                if (tick % 4 == 0) sound(level, from, SoundEvents.SNOWBALL_THROW);
                area(level, from, CONE_RANGE, p -> {
                    if (!BloomStagMoves.inCone(
                            p.position(), from, dir, Math.min(CONE_RANGE, 1.5 + tick * .65), CONE_HALF)) return;
                    if (struck.add(p.getUUID()) && hit(level, boss, p, 6))
                        p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 2, false, true), boss);
                });
            });
        }
    }

    /** Silent Swoop: a pale circle marks where you stand; it opens its wings and glides low onto it. */
    private static void swoop(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 44);
        Vec3 from = boss.position();
        var ground = SpellKit.standing(level, target.position());
        Vec3 land = ground != null ? Vec3.atBottomCenterOf(ground) : target.position();
        if (land.distanceTo(from) > 14)
            land = from.add(land.subtract(from).normalize().scale(14));
        Vec3 c = land;
        for (int t = 0; t < 30; t += 4)
            later(level, boss, t + 1, () -> Bosses.ring(level, c.add(0, .12, 0), SWOOP_RADIUS, FROST, 24));
        int glide = 12;
        for (int t = 0; t <= glide; t++) {
            int tick = t;
            later(level, boss, 18 + tick, () -> {
                if (!boss.isAlive()) return;
                double f = tick / (double) glide;
                Vec3 at = from.lerp(c, f).add(0, Math.sin(f * Math.PI) * 2.5, 0);
                boss.setPos(at.x, at.y, at.z);
                boss.setDeltaMovement(Vec3.ZERO);
                boss.fallDistance = 0;
                level.sendParticles(ParticleTypes.SNOWFLAKE, at.x, at.y + 2, at.z, 8, 1.5, .5, 1.5, .02);
            });
        }
        later(level, boss, 18 + glide + 1, () -> {
            sound(level, c, SoundEvents.POWDER_SNOW_BREAK);
            level.sendParticles(ParticleTypes.SNOWFLAKE, c.x, c.y + .5, c.z, 80, 2, .4, 2, .1);
            level.sendParticles(ParticleTypes.CLOUD, c.x, c.y + .3, c.z, 30, 1.5, .2, 1.5, .05);
            area(level, c, SWOOP_RADIUS, p -> {
                if (hit(level, boss, p, 8)) {
                    Vec3 out = p.position().subtract(c).multiply(1, 0, 1);
                    Vec3 d = out.lengthSqr() < .01 ? new Vec3(1, 0, 0) : out.normalize();
                    p.setDeltaMovement(d.x, .45, d.z);
                    p.needsSync = true;
                }
            });
        });
    }
}
