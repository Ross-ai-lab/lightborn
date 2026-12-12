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
 * The Harvest Wight (2026-12-12), roamer of plains, sunflower plains, forests and birch forests: a scarecrow that
 * walked off its pole. Every move is drawn on the ground first: a gold disc then a gold band for its double reap, a
 * dark lane for its crows, and straw-coloured circles where burning effigies rise.
 */
final class HarvestWightMoves {
    private HarvestWightMoves() {}

    private static final DustParticleOptions HARVEST = new DustParticleOptions(0xFFB43C, 1.7f);
    private static final DustParticleOptions FEATHER = new DustParticleOptions(0x1A1A22, 1.8f);
    private static final DustParticleOptions STRAW = new DustParticleOptions(0xF0D278, 1.6f);
    static final double REAP_INNER = 4, REAP_OUTER = 8.5, LANE_RANGE = 16, LANE_WIDTH = 1.6, EFFIGY_RADIUS = 2;

    static void cast(int move, ServerLevel level, Mob boss, ServerPlayer target) {
        switch (move) {
            case 0 -> reap(level, boss);
            case 1 -> crows(level, boss, target);
            default -> effigies(level, boss, target);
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
     * Double Reap: a gold disc marks the ground close round it, and the scythe sweeps it; at once a gold band beyond it
     * is marked and swept in turn. Step out of the disc, then back in before the band.
     */
    private static void reap(ServerLevel level, Mob boss) {
        brace(boss, 56);
        Vec3 c = boss.position();
        sound(level, c, SoundEvents.CROSSBOW_LOADING_START.value());
        for (int t = 0; t < 22; t += 4)
            later(level, boss, t + 1, () -> {
                Bosses.ring(level, c.add(0, .12, 0), REAP_INNER, HARVEST, 30);
                Bosses.ring(level, c.add(0, .12, 0), REAP_INNER * .5, HARVEST, 14);
            });
        later(level, boss, 24, () -> swing(level, boss, c, 0, REAP_INNER));
        for (int t = 0; t < 18; t += 4)
            later(level, boss, 26 + t, () -> {
                Bosses.ring(level, c.add(0, .12, 0), REAP_INNER, HARVEST, 30);
                Bosses.ring(level, c.add(0, .12, 0), REAP_OUTER, HARVEST, 60);
            });
        later(level, boss, 46, () -> swing(level, boss, c, REAP_INNER, REAP_OUTER));
    }

    private static void swing(ServerLevel level, Mob boss, Vec3 c, double inner, double outer) {
        sound(level, c, SoundEvents.PLAYER_ATTACK_SWEEP);
        for (int k = 0; k < 40; k++) {
            double a = k * Math.PI * 2 / 40;
            for (double r = Math.max(1, inner + .5); r < outer; r += 1.2)
                level.sendParticles(
                        ParticleTypes.SWEEP_ATTACK,
                        c.x + Math.cos(a) * r,
                        c.y + 1,
                        c.z + Math.sin(a) * r,
                        1,
                        0,
                        0,
                        0,
                        0);
        }
        area(level, c, outer, p -> {
            double d = p.position().subtract(c).multiply(1, 0, 1).length();
            if (d < inner || !hit(level, boss, p, 8)) return;
            p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 1, false, true), boss);
        });
    }

    /** Murder of Crows: a dark lane runs from it to you; then a flock of crows pours down the lane. */
    private static void crows(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 46);
        Vec3 from = boss.position(), dir = direction(boss, target), side = new Vec3(-dir.z, 0, dir.x).scale(LANE_WIDTH);
        Vec3 end = from.add(dir.scale(LANE_RANGE));
        sound(level, from, SoundEvents.PARROT_IMITATE_PHANTOM);
        for (int t = 0; t < 24; t += 4)
            later(level, boss, t + 1, () -> {
                SpellKit.line(
                        level, from.add(side).add(0, .15, 0), end.add(side).add(0, .15, 0), FEATHER, .5);
                SpellKit.line(
                        level,
                        from.subtract(side).add(0, .15, 0),
                        end.subtract(side).add(0, .15, 0),
                        FEATHER,
                        .5);
            });
        var struck = new HashSet<UUID>();
        for (int t = 0; t <= 18; t++) {
            int tick = t;
            later(level, boss, 26 + tick, () -> {
                Vec3 front = from.add(dir.scale(LANE_RANGE * tick / 18.0));
                for (int k = 0; k < 6; k++) {
                    Vec3 p = front.add(side.scale((level.getRandom().nextDouble() - .5) * 1.6))
                            .add(0, 1 + level.getRandom().nextDouble() * 1.6, 0);
                    level.sendParticles(FEATHER, p.x, p.y, p.z, 2, .2, .2, .2, 0);
                    level.sendParticles(ParticleTypes.SMOKE, p.x, p.y, p.z, 1, .1, .1, .1, .02);
                }
                if (tick % 4 == 0) sound(level, front, SoundEvents.PARROT_FLY);
                area(level, front, LANE_WIDTH + .6, p -> {
                    if (struck.add(p.getUUID()) && hit(level, boss, p, 6))
                        p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0, false, true), boss);
                });
            });
        }
    }

    /** Straw Men: four straw circles round you; straw effigies with lit pumpkin heads rise in them, then burst alight. */
    private static void effigies(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 40);
        sound(level, boss.position(), SoundEvents.WITCH_CELEBRATE);
        var rng = level.getRandom();
        var hay = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.HAY_BLOCK.defaultBlockState());
        for (int k = 0; k < 4; k++) {
            double a = k * 1.571 + rng.nextDouble() * .6;
            Vec3 aim = k == 0 ? target.position() : target.position().add(Math.cos(a) * 3.8, 0, Math.sin(a) * 3.8);
            var ground = SpellKit.standing(level, aim);
            Vec3 c = ground != null ? Vec3.atBottomCenterOf(ground) : aim;
            for (int t = 0; t < 34; t += 5)
                later(level, boss, 1 + t, () -> Bosses.ring(level, c.add(0, .1, 0), EFFIGY_RADIUS, STRAW, 18));
            var effigy = SpellKit.effectItem(level, c, Items.CARVED_PUMPKIN, "straw_effigy");
            float yaw = (float) (rng.nextDouble() * Math.PI * 2);
            for (int t = 0; t <= 34; t++) {
                int tick = t;
                later(level, boss, tick, () -> {
                    if (effigy == null || effigy.isRemoved()) return;
                    float rise = Math.min(1, tick / 14f);
                    effigy.setPos(c.x, c.y - 1.4 + rise * 2.4, c.z);
                    SpellKit.poseItem(effigy, new Quaternionf().rotationY(yaw), 1.6f, 2.4f, 1.6f);
                });
            }
            if (effigy != null) SpellKit.dropLater(effigy, 36);
            later(level, boss, 35, () -> {
                level.sendParticles(ParticleTypes.FLAME, c.x, c.y + 1.2, c.z, 50, .8, 1, .8, .06);
                level.sendParticles(hay, c.x, c.y + 1, c.z, 40, .6, .8, .6, .2);
                level.sendParticles(ParticleTypes.LARGE_SMOKE, c.x, c.y + 1.5, c.z, 10, .5, .6, .5, .02);
                sound(level, c, SoundEvents.FIRECHARGE_USE);
                area(level, c, EFFIGY_RADIUS, p -> {
                    if (hit(level, boss, p, 6)) p.igniteForSeconds(3);
                });
            });
        }
    }
}
