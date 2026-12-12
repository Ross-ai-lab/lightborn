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
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * The Terracotta Titan (2026-12-12), roamer of the badlands and savanna plateaus: a clay statue in the canyon's strata.
 * Every move is drawn on the ground first: three coloured bands for its rippling quake, blue circles where glazed shards
 * will fall, and gold lanes along which veins of gold burst out of the ground.
 */
final class TerracottaTitanMoves {
    private TerracottaTitanMoves() {}

    private static final DustParticleOptions[] STRATA = {
        new DustParticleOptions(0xB0523A, 1.7f),
        new DustParticleOptions(0xD27A3C, 1.7f),
        new DustParticleOptions(0xE2AC4A, 1.7f)
    };
    private static final DustParticleOptions GLAZE = new DustParticleOptions(0x3C78D8, 1.6f);
    private static final DustParticleOptions GOLD = new DustParticleOptions(0xFFD23C, 1.6f);
    static final double BAND = 3, SHARD_RADIUS = 2, VEIN_RANGE = 13, VEIN_WIDTH = 1.1;

    static void cast(int move, ServerLevel level, Mob boss, ServerPlayer target) {
        switch (move) {
            case 0 -> quake(level, boss);
            case 1 -> shards(level, boss, target);
            default -> veins(level, boss, target);
        }
    }

    private static void brace(Mob boss, int ticks) {
        boss.getNavigation().stop();
        boss.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ticks, 8, false, false));
    }

    /**
     * Strata Quake: three bands are drawn round it, red inside, orange, then yellow outside; it stamps and the ground
     * heaves in each band in turn from the inside out, so step inward once the band you stand in has broken.
     */
    private static void quake(ServerLevel level, Mob boss) {
        brace(boss, 70);
        Vec3 c = boss.position();
        sound(level, c, SoundEvents.RAVAGER_ROAR);
        for (int t = 0; t < 26; t += 4)
            later(level, boss, t + 1, () -> {
                for (int b = 0; b < 3; b++) {
                    double inner = 1.5 + b * BAND;
                    Bosses.ring(level, c.add(0, .12, 0), inner, STRATA[b], (int) (inner * 8) + 8);
                    Bosses.ring(level, c.add(0, .12, 0), inner + BAND, STRATA[b], (int) ((inner + BAND) * 8));
                }
            });
        var clay = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.TERRACOTTA.defaultBlockState());
        for (int b = 0; b < 3; b++) {
            double inner = 1.5 + b * BAND, outer = inner + BAND;
            later(level, boss, 28 + b * 12, () -> {
                sound(level, c, SoundEvents.GENERIC_EXPLODE.value());
                for (int k = 0; k < 36; k++) {
                    double a = k * Math.PI * 2 / 36, r = (inner + outer) / 2;
                    level.sendParticles(
                            clay, c.x + Math.cos(a) * r, c.y + .3, c.z + Math.sin(a) * r, 6, .8, .3, .8, .2);
                }
                area(level, c, outer, p -> {
                    double d = p.position().subtract(c).multiply(1, 0, 1).length();
                    if (d < inner || !hit(level, boss, p, 7)) return;
                    p.setDeltaMovement(p.getDeltaMovement().add(0, .55, 0));
                    p.needsSync = true;
                });
            });
        }
    }

    /** Shard Rain: six blue circles round you; glazed shards drop out of the sky onto each and shatter. */
    private static void shards(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 46);
        sound(level, boss.position(), SoundEvents.DECORATED_POT_SHATTER);
        var rng = level.getRandom();
        var glass = new BlockParticleOption(
                ParticleTypes.BLOCK,
                Blocks.GLAZED_TERRACOTTA.pick(DyeColor.BLUE).defaultBlockState());
        for (int k = 0; k < 6; k++) {
            double a = k * 1.047 + rng.nextDouble() * .5;
            Vec3 aim = k == 0 ? target.position() : target.position().add(Math.cos(a) * 4.5, 0, Math.sin(a) * 4.5);
            var ground = SpellKit.standing(level, aim);
            Vec3 c = ground != null ? Vec3.atBottomCenterOf(ground) : aim;
            for (int t = 0; t < 34; t += 5)
                later(level, boss, 1 + t, () -> Bosses.ring(level, c.add(0, .1, 0), SHARD_RADIUS, GLAZE, 16));
            int land = 30 + k * 2;
            var shard = SpellKit.effectItem(
                    level, c.add(0, 12, 0), Items.GLAZED_TERRACOTTA.pick(DyeColor.BLUE), "glazed_shard");
            float spin = (float) (rng.nextDouble() * Math.PI * 2);
            for (int t = 0; t <= 14; t++) {
                int tick = t;
                later(level, boss, land - 14 + tick, () -> {
                    if (shard == null || shard.isRemoved()) return;
                    shard.setPos(c.x, c.y + 12 - 12 * (tick / 14.0), c.z);
                    SpellKit.poseItem(
                            shard, new Quaternionf().rotationYXZ(spin + tick * .3f, .5f, .3f), 1.8f, 1.8f, 1.8f);
                });
            }
            if (shard != null) SpellKit.dropLater(shard, land + 1);
            later(level, boss, land, () -> {
                level.sendParticles(glass, c.x, c.y + .5, c.z, 40, .7, .4, .7, .2);
                sound(level, c, SoundEvents.DECORATED_POT_SHATTER);
                area(level, c, SHARD_RADIUS, p -> {
                    if (hit(level, boss, p, 7))
                        p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 50, 1, false, true), boss);
                });
            });
        }
    }

    /** Gold Rush: five gold lanes fan out from it toward you; gold bursts out of the ground along each from root to tip. */
    private static void veins(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 54);
        Vec3 from = boss.position();
        Vec3 aim = target.position().subtract(from).multiply(1, 0, 1);
        double base = aim.lengthSqr() < .01 ? boss.getYRot() * Math.PI / 180 : Math.atan2(aim.z, aim.x);
        sound(level, from, SoundEvents.AMETHYST_BLOCK_RESONATE);
        var gold = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.RAW_GOLD_BLOCK.defaultBlockState());
        var struck = new HashSet<UUID>();
        for (int k = -2; k <= 2; k++) {
            double a = base + k * .42;
            Vec3 dir = new Vec3(Math.cos(a), 0, Math.sin(a));
            Vec3 to = from.add(dir.scale(VEIN_RANGE));
            for (int t = 0; t < 26; t += 4)
                later(
                        level,
                        boss,
                        t + 1,
                        () -> SpellKit.line(level, from.add(0, .15, 0), to.add(0, .15, 0), GOLD, .45));
            for (int s = 1; s <= 13; s++) {
                int step = s;
                later(level, boss, 28 + step, () -> {
                    Vec3 p = from.add(dir.scale(step));
                    level.sendParticles(gold, p.x, p.y + .4, p.z, 8, .3, .4, .3, .2);
                    level.sendParticles(ParticleTypes.WAX_OFF, p.x, p.y + .8, p.z, 3, .3, .5, .3, .05);
                    if (step % 3 == 0) sound(level, p, SoundEvents.AMETHYST_CLUSTER_BREAK);
                    area(level, p, VEIN_WIDTH + .5, q -> {
                        if (!RoamingBossMoves.inLane(q.position(), from, to, VEIN_WIDTH)) return;
                        if (struck.add(q.getUUID()) && hit(level, boss, q, 8)) {
                            q.setDeltaMovement(q.getDeltaMovement().add(0, .6, 0));
                            q.needsSync = true;
                        }
                    });
                });
            }
        }
    }
}
