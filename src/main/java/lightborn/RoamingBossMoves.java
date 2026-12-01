package lightborn;

import static lightborn.BossAbilities.area;
import static lightborn.BossAbilities.hit;
import static lightborn.BossAbilities.later;
import static lightborn.BossAbilities.sound;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** The forest boss controls lanes and space, while the storm archer sets timed ground hazards. */
final class RoamingBossMoves {
    private RoamingBossMoves() {}

    private static final DustParticleOptions BRIAR = new DustParticleOptions(0xAADA52, 1.25f);
    private static final DustParticleOptions STORM = new DustParticleOptions(0x75D8FF, 1.25f);
    private static final BlockParticleOption LEAVES =
            new BlockParticleOption(ParticleTypes.BLOCK, Blocks.AZALEA_LEAVES.defaultBlockState());

    static void cast(BossKind kind, int move, ServerLevel level, Mob boss, ServerPlayer target) {
        if (kind == BossKind.BRAMBLEBACK) {
            switch (move) {
                case 0 -> charge(level, boss, target);
                case 1 -> briars(level, boss, target);
                default -> sweep(level, boss, target);
            }
        } else {
            switch (move) {
                case 0 -> strike(level, boss, target);
                case 1 -> crossedLanes(level, boss, target);
                default -> wave(level, boss);
            }
        }
    }

    private static Vec3 aim(Mob boss, ServerPlayer player) {
        return player.position().subtract(boss.position()).multiply(1, 0, 1).normalize();
    }

    private static void charge(ServerLevel level, Mob boss, ServerPlayer target) {
        Vec3 from = boss.position(), direction = aim(boss, target);
        if (direction.lengthSqr() < .1) return;
        double length = 0;
        for (int step = 1; step <= 16; step++) {
            Vec3 next = from.add(direction.scale(step * .5));
            if (!level.hasChunkAt(BlockPos.containing(next))
                    || LightWards.covers(level, BlockPos.containing(next))
                    || !grounded(level, next)
                    || level.getBlockCollisions(boss, boss.getBoundingBox().move(next.subtract(from)))
                            .iterator()
                            .hasNext()) break;
            length = step * .5;
        }
        if (length < 2) {
            sweep(level, boss, target);
            return;
        }
        Vec3 end = from.add(direction.scale(length));
        boss.getNavigation().stop();
        boss.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 24, 8, false, false));
        warnLane(level, from, end, BRIAR, 1.25);
        sound(level, from, SoundEvents.RAVAGER_ROAR);
        later(level, boss, 11, () -> warnLane(level, from, end, BRIAR, 1.25));
        double stride = length / 8;
        Set<UUID> hitPlayers = new HashSet<>();
        for (int tick = 0; tick < 8; tick++) {
            int step = tick;
            later(level, boss, 24 + step, () -> {
                Vec3 previous = boss.position();
                if (previous.distanceToSqr(from.add(direction.scale(stride * step))) > .38) return;
                boss.getNavigation().stop();
                var ahead = previous.add(direction.scale(stride));
                if (!grounded(level, ahead) || LightWards.covers(level, BlockPos.containing(ahead))) return;
                boss.move(MoverType.SELF, direction.scale(stride));
                Vec3 landed = boss.position();
                if (landed.distanceToSqr(previous) < .01) return;
                level.sendParticles(LEAVES, landed.x, landed.y + .4, landed.z, 12, .45, .32, .45, .07);
                area(level, previous.lerp(landed, .5), 3, p -> {
                    if (!inLane(p.position(), previous, landed, 1.35) || !hitPlayers.add(p.getUUID())) return;
                    if (hit(level, boss, p, 9)) {
                        p.setDeltaMovement(
                                p.getDeltaMovement().add(direction.scale(.62)).add(0, .28, 0));
                        p.needsSync = true;
                    }
                });
            });
        }
    }

    private static boolean grounded(ServerLevel level, Vec3 at) {
        var floor = BlockPos.containing(at).below();
        return level.getBlockState(floor).isFaceSturdy(level, floor, net.minecraft.core.Direction.UP);
    }

    private static void briars(ServerLevel level, Mob boss, ServerPlayer target) {
        Vec3 facing = aim(boss, target), side = new Vec3(-facing.z, 0, facing.x);
        sound(level, target.position(), SoundEvents.AZALEA_LEAVES_BREAK);
        for (int lane = -1; lane <= 1; lane++) {
            Vec3 guess = target.position().add(side.scale(3.15 * lane));
            if (!level.hasChunkAt(BlockPos.containing(guess))) continue;
            var feet = EarthSpells.standing(level, guess);
            if (feet == null) continue;
            Vec3 at = Vec3.atBottomCenterOf(feet);
            Bosses.ring(level, at, 1.55, BRIAR, 24);
            later(level, boss, 10, () -> Bosses.ring(level, at, 1.55, BRIAR, 24));
            for (int pulse = 0; pulse < 5; pulse++) {
                later(level, boss, 22 + pulse * 12, () -> {
                    level.sendParticles(LEAVES, at.x, at.y + .47, at.z, 20, .67, .38, .67, .035);
                    Bosses.ring(level, at, 1.55, BRIAR, 18);
                    area(level, at, 1.55, p -> {
                        if (hit(level, boss, p, 3))
                            p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 24, 1), boss);
                    });
                });
            }
        }
    }

    private static void sweep(ServerLevel level, Mob boss, ServerPlayer target) {
        Vec3 at = boss.position(), facing = aim(boss, target);
        if (facing.lengthSqr() < .1) return;
        boss.getNavigation().stop();
        boss.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 20, 8, false, false));
        sound(level, at, SoundEvents.RAVAGER_STEP);
        for (int i = -5; i <= 5; i++) {
            Vec3 mark = at.add(facing.yRot(i * .19f).scale(4.2));
            level.sendParticles(BRIAR, mark.x, mark.y + .18, mark.z, 2, .05, 0, .05, 0);
        }
        later(level, boss, 20, () -> {
            if (boss.position().distanceToSqr(at) > 2.25) return;
            level.sendParticles(LEAVES, at.x, at.y + 1, at.z, 32, .85, .42, .85, .09);
            sound(level, at, SoundEvents.RAVAGER_ATTACK);
            area(level, at, 4.2, p -> {
                var offset = p.position().subtract(at);
                if (offset.multiply(1, 0, 1).normalize().dot(facing) < .58 || !hit(level, boss, p, 7)) return;
                p.setDeltaMovement(
                        p.getDeltaMovement().add(offset.normalize().scale(.54)).add(0, .32, 0));
                p.needsSync = true;
            });
        });
    }

    private static void strike(ServerLevel level, Mob boss, ServerPlayer target) {
        Vec3 at = target.position(), ahead = at.add(aim(boss, target).scale(3.2));
        strikeAt(level, boss, at, 26);
        strikeAt(level, boss, ahead, 34);
    }

    private static void strikeAt(ServerLevel level, Mob boss, Vec3 at, int delay) {
        Bosses.ring(level, at, 2.15, STORM, 26);
        sound(level, at, SoundEvents.LIGHTNING_BOLT_IMPACT);
        later(level, boss, 13, () -> Bosses.ring(level, at, 2.15, STORM, 28));
        later(level, boss, delay, () -> {
            Vec3 root = at.add(0, .15, 0), tip = at.add(.45, 8.5, .65);
            SpellKit.line(level, tip, at.add(-.82, 5.1, .3), STORM, .27);
            SpellKit.line(level, at.add(-.82, 5.1, .3), at.add(.52, 2.75, -.48), STORM, .22);
            SpellKit.line(level, at.add(.52, 2.75, -.48), root, ParticleTypes.ELECTRIC_SPARK, .19);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y + .7, at.z, 24, .64, .58, .64, .085);
            sound(level, at, SoundEvents.LIGHTNING_BOLT_THUNDER);
            area(level, at, 2.15, p -> hit(level, boss, p, 8));
        });
    }

    private static void crossedLanes(ServerLevel level, Mob boss, ServerPlayer target) {
        Vec3 at = target.position(), direction = aim(boss, target).yRot((float) Math.PI / 4);
        if (direction.lengthSqr() < .1) return;
        Vec3 side = new Vec3(-direction.z, 0, direction.x);
        warnLane(level, at.subtract(direction.scale(8)), at.add(direction.scale(8)), STORM, .75);
        warnLane(level, at.subtract(side.scale(8)), at.add(side.scale(8)), STORM, .75);
        sound(level, at, SoundEvents.TRIDENT_THUNDER.value());
        later(level, boss, 27, () -> {
            for (Vec3 axis : new Vec3[] {direction, side}) {
                Vec3 from = at.subtract(axis.scale(8)), to = at.add(axis.scale(8));
                SpellKit.line(level, from.add(0, 1, 0), to.add(0, 1, 0), ParticleTypes.ELECTRIC_SPARK, .23);
            }
            area(level, at, 9, p -> {
                if ((inLane(p.position(), at.subtract(direction.scale(8)), at.add(direction.scale(8)), .8)
                                || inLane(p.position(), at.subtract(side.scale(8)), at.add(side.scale(8)), .8))
                        && level.clip(new ClipContext(
                                                at.add(0, .8, 0),
                                                p.getEyePosition(),
                                                ClipContext.Block.COLLIDER,
                                                ClipContext.Fluid.NONE,
                                                boss))
                                        .getType()
                                == HitResult.Type.MISS) hit(level, boss, p, 7);
            });
        });
    }

    private static void wave(ServerLevel level, Mob boss) {
        Vec3 at = boss.position();
        Bosses.ring(level, at, 8, STORM, 42);
        sound(level, at, SoundEvents.BREEZE_WIND_CHARGE_BURST.value());
        Set<UUID> hitPlayers = new HashSet<>();
        for (int i = 1; i <= 5; i++) {
            double radius = i * 1.6;
            later(level, boss, 22 + i * 3, () -> {
                Bosses.ring(level, at, radius, ParticleTypes.ELECTRIC_SPARK, 34);
                Bosses.ring(level, at, radius, STORM, 29);
                area(level, at, radius + .95, p -> {
                    if (onWave(p.position(), at, radius) && hitPlayers.add(p.getUUID())) hit(level, boss, p, 6);
                });
            });
        }
    }

    static boolean inLane(Vec3 point, Vec3 from, Vec3 to, double width) {
        return SpellKit.distToSegment(point, from, to) <= width;
    }

    static boolean onWave(Vec3 point, Vec3 center, double radius) {
        var offset = point.subtract(center);
        return Math.abs(offset.y) < .9 && Math.abs(offset.horizontalDistance() - radius) <= .95;
    }

    private static void warnLane(ServerLevel level, Vec3 from, Vec3 to, DustParticleOptions dust, double width) {
        Vec3 axis = to.subtract(from).normalize();
        Vec3 side = new Vec3(-axis.z, 0, axis.x).scale(width);
        for (int edge : new int[] {-1, 1}) {
            Vec3 offset = side.scale(edge).add(0, .14, 0);
            SpellKit.line(level, from.add(offset), to.add(offset), dust, .49);
        }
    }
}
