package lightborn;

import static lightborn.BossAbilities.area;
import static lightborn.BossAbilities.hit;
import static lightborn.BossAbilities.later;
import static lightborn.BossAbilities.sound;

import java.util.HashSet;
import java.util.UUID;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** Asterion fights in circles. Osskara projects the square geometry of its tomb onto the ground. */
final class AncientBossMoves {
    private AncientBossMoves() {}

    private static final DustParticleOptions SOLAR = new DustParticleOptions(0xFFCB4C, 1.4f);
    private static final DustParticleOptions CRYPT = new DustParticleOptions(0x63F0C6, 1.4f);

    static void cast(BossKind kind, int move, ServerLevel level, Mob boss, ServerPlayer target) {
        if (kind == BossKind.ASTERION) {
            switch (move) {
                case 0 -> sunbeam(level, boss, target);
                case 1 -> orbit(level, boss);
                default -> corona(level, boss);
            }
        } else {
            switch (move) {
                case 0 -> breath(level, boss, target);
                case 1 -> gates(level, boss, target);
                default -> bell(level, boss);
            }
        }
    }

    private static Vec3 direction(Mob boss, ServerPlayer target) {
        Vec3 delta = target.position().subtract(boss.position()).multiply(1, 0, 1);
        return delta.lengthSqr() < .01 ? boss.getLookAngle().multiply(1, 0, 1).normalize() : delta.normalize();
    }

    private static void brace(Mob boss, int duration) {
        boss.getNavigation().stop();
        boss.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, duration, 8, false, false));
    }

    private static void sunbeam(ServerLevel level, Mob boss, ServerPlayer target) {
        Vec3 facing = direction(boss, target), ground = boss.position();
        brace(boss, 55);
        sound(level, ground, SoundEvents.BEACON_POWER_SELECT);
        Vec3 start = ground.add(0, .2, 0);
        SpellKit.line(level, start, start.add(facing.yRot(-.85f).scale(15)), SOLAR, .48);
        SpellKit.line(level, start, start.add(facing.yRot(.85f).scale(15)), SOLAR, .48);
        var struck = new HashSet<UUID>();
        for (int sweep = 0; sweep <= 8; sweep++) {
            float angle = -.85f + sweep * 1.7f / 8;
            later(level, boss, 25 + sweep * 3, () -> {
                Vec3 from = ground.add(0, 1.05, 0);
                Vec3 end = from.add(facing.yRot(angle).scale(15));
                var wall = level.clip(
                        new ClipContext(from, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, boss));
                Vec3 lip = wall.getType() == HitResult.Type.MISS ? end : wall.getLocation();
                SpellKit.line(level, from, lip, SOLAR, .27);
                SpellKit.line(level, from.add(0, .13, 0), lip.add(0, .13, 0), ParticleTypes.END_ROD, .67);
                StoryGlow.near(level, lip, 15, 6);
                area(level, ground, 16, p -> {
                    if (SpellKit.distToSegment(SpellKit.chest(p), from, lip) <= .9 && struck.add(p.getUUID()))
                        hit(level, boss, p, 8);
                });
            });
        }
    }

    private static void orbit(ServerLevel level, Mob boss) {
        Vec3 center = boss.position();
        brace(boss, 80);
        Bosses.ring(level, center, 5.6, SOLAR, 42);
        sound(level, center, SoundEvents.AMETHYST_BLOCK_CHIME);
        var struck = new HashSet<UUID>();
        for (int tick = 0; tick < 46; tick += 3) {
            int step = tick;
            later(level, boss, 22 + step, () -> {
                for (int i = 0; i < 3; i++) {
                    double angle = i * 2 * Math.PI / 3 + step * .105;
                    Vec3 orb = center.add(Math.cos(angle) * 5.6, .7, Math.sin(angle) * 5.6);
                    level.sendParticles(ParticleTypes.FLAME, orb.x, orb.y, orb.z, 11, .21, .19, .21, .018);
                    level.sendParticles(SOLAR, orb.x, orb.y, orb.z, 5, .21, .21, .21, .014);
                    StoryGlow.near(level, orb, 14, 6);
                    area(level, orb, 1.05, p -> {
                        if (struck.add(p.getUUID())) hit(level, boss, p, 7);
                    });
                }
            });
        }
    }

    private static void corona(ServerLevel level, Mob boss) {
        Vec3 at = boss.position();
        brace(boss, 32);
        sound(level, at, SoundEvents.BEACON_ACTIVATE);
        for (int tick : new int[] {0, 13, 26}) {
            later(level, boss, tick + 1, () -> {
                Bosses.ring(level, at, 3.65, SOLAR, 30);
                Bosses.ring(level, at, 6.65, SOLAR, 44);
            });
        }
        later(level, boss, 32, () -> {
            for (double r = 3.8; r <= 6.65; r += .85) Bosses.ring(level, at, r, ParticleTypes.FLAME, 42);
            area(level, at, 7, p -> {
                if (inCorona(p.position(), at) && hit(level, boss, p, 9)) Bosses.ignite(boss, p, 2);
            });
        });
    }

    private static void breath(ServerLevel level, Mob boss, ServerPlayer target) {
        Vec3 facing = direction(boss, target), front = boss.position().add(facing.scale(2.5));
        Vec3 side = new Vec3(-facing.z, 0, facing.x);
        brace(boss, 46);
        sound(level, front, SoundEvents.SOUL_ESCAPE.value());
        for (int i : new int[] {-1, 1}) {
            Vec3 near = front.add(side.scale(1.8 * i)).add(0, .15, 0);
            SpellKit.line(level, near, near.add(facing.scale(13)), CRYPT, .52);
        }
        var struck = new HashSet<UUID>();
        for (int row = 1; row <= 8; row++) {
            int step = row;
            later(level, boss, 22 + row * 3, () -> {
                Vec3 center = front.add(facing.scale(1.55 * step));
                Vec3 left = center.subtract(side.scale(1.8)), right = center.add(side.scale(1.8));
                SpellKit.line(level, left.add(0, .75, 0), right.add(0, .75, 0), ParticleTypes.SOUL_FIRE_FLAME, .25);
                area(level, center, 2.4, p -> {
                    if (SpellKit.distToSegment(p.position(), left, right) <= .9
                            && struck.add(p.getUUID())
                            && hit(level, boss, p, 8))
                        p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 30, 0), boss);
                });
            });
        }
    }

    private static void gates(ServerLevel level, Mob boss, ServerPlayer target) {
        Vec3 facing = direction(boss, target), side = new Vec3(-facing.z, 0, facing.x);
        Vec3 at = target.position();
        sound(level, at, SoundEvents.DEEPSLATE_TILES_HIT);
        for (int line : new int[] {-1, 1}) {
            for (int depth = -1; depth <= 1; depth++) {
                Vec3 guess = at.add(side.scale(line * 2.7)).add(facing.scale(depth * 2.15));
                if (!level.hasChunkAt(BlockPos.containing(guess))) continue;
                BlockPos ground = EarthSpells.standing(level, guess);
                if (ground == null) continue;
                Vec3 foot = Vec3.atBottomCenterOf(ground);
                Bosses.ring(level, foot, 1.08, CRYPT, 16);
                later(level, boss, 26, () -> {
                    var slab = EntityTypes.BLOCK_DISPLAY.create(level, EntitySpawnReason.COMMAND);
                    if (slab != null) {
                        slab.setBlockState(Blocks.CHISELED_DEEPSLATE.defaultBlockState());
                        SpellKit.track(level, slab, foot.add(0, .75, 0));
                        SpellKit.centred(slab, 1.45f, new Quaternionf(), 1);
                        Scheduler.later(16, () -> SpellKit.drop(slab));
                    }
                    level.sendParticles(ParticleTypes.SOUL, foot.x, foot.y + .8, foot.z, 11, .3, .4, .3, .04);
                    area(level, foot, 1.25, p -> hit(level, boss, p, 9));
                });
            }
        }
    }

    private static void bell(ServerLevel level, Mob boss) {
        Vec3 at = boss.position();
        brace(boss, 47);
        square(level, at, 8.6, CRYPT);
        sound(level, at, SoundEvents.BELL_RESONATE);
        var struck = new HashSet<UUID>();
        for (int step = 1; step <= 5; step++) {
            double radius = step * 1.72;
            later(level, boss, 22 + step * 4, () -> {
                if (radius < 2) sound(level, at, SoundEvents.BELL_BLOCK);
                square(level, at, radius, CRYPT);
                area(level, at, 14, p -> {
                    if (onBellFront(p.position(), at, radius) && struck.add(p.getUUID())) hit(level, boss, p, 8);
                });
            });
        }
    }

    private static void square(ServerLevel level, Vec3 at, double distance, DustParticleOptions dust) {
        for (int side : new int[] {-1, 1}) {
            double offset = side * distance, edge = Math.max(0, distance - 1.05);
            SpellKit.line(level, at.add(-edge, .14, offset), at.add(edge, .14, offset), dust, .51);
            SpellKit.line(level, at.add(offset, .14, -edge), at.add(offset, .14, edge), dust, .51);
        }
    }

    static boolean inCorona(Vec3 position, Vec3 center) {
        var delta = position.subtract(center);
        return Math.abs(delta.y) < 1.7 && delta.horizontalDistance() >= 3.65 && delta.horizontalDistance() <= 6.65;
    }

    static boolean onBellFront(Vec3 position, Vec3 center, double radius) {
        var delta = position.subtract(center);
        double x = Math.abs(delta.x), z = Math.abs(delta.z);
        return Math.abs(delta.y) < 1.15 && Math.abs(Math.max(x, z) - radius) <= .9 && Math.abs(x - z) > 1.05;
    }
}
