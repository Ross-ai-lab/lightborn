package lightborn;

import static lightborn.BossAbilities.area;
import static lightborn.BossAbilities.hit;
import static lightborn.BossAbilities.later;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * The Castle Crab's moves, five in turn (owner, 2026-12-13: at least five, every one shown before it lands), plus a
 * Belly Slam when its quarry stands beneath it and the Siege, its break-in when the quarry hides. Every shape is drawn
 * on the ground at the crab's own scale (its body is 34 blocks across) and the blow is shown where it lands. The claw
 * swings into each blow, timed so the blow lands as the hit does.
 */
public final class CastleCrabMoves {
    private CastleCrabMoves() {}

    private static final DustParticleOptions WARN = new DustParticleOptions(0xFF5A36, 2.2f);
    private static final DustParticleOptions CORAL = new DustParticleOptions(0xFF9A6A, 2.4f);
    private static final DustParticleOptions BRINE = new DustParticleOptions(0x8FE9FF, 2.4f);
    private static final BlockParticleOption STONE =
            new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE_BRICKS.defaultBlockState());
    private static final BlockParticleOption SAND =
            new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SAND.defaultBlockState());

    /** Ticks from the claw's swing to its blow: the middle of its 30-tick strike on screen (CastleCrabRenderer). */
    private static final int SWING_LEAD = 15;

    static void cast(int move, ServerLevel level, Mob boss, ServerPlayer target) {
        if (!(boss instanceof CastleCrab crab)) return;
        if (flat(target.position().subtract(crab.position())).length() < 12) {
            bellySlam(level, crab);
            return;
        }
        switch (move) {
            case 0 -> clawSlam(level, crab, target);
            case 1 -> cannons(level, crab, target);
            case 2 -> tremor(level, crab);
            case 3 -> brine(level, crab, target);
            default -> sidelong(level, crab, target);
        }
    }

    /** Fires one of its moves (5 is the Belly Slam, 6 the Siege), for the photo scenes. */
    public static void castFor(int move, ServerLevel level, Mob boss, ServerPlayer target) {
        if (!(boss instanceof CastleCrab crab)) return;
        switch (move) {
            case 5 -> bellySlam(level, crab);
            case 6 -> siege(level, crab, target);
            default -> cast(move, level, crab, target);
        }
    }

    // ---------------------------------------------------------------- helpers

    private static Vec3 flat(Vec3 v) {
        return v.multiply(1, 0, 1);
    }

    private static Vec3 dir(Vec3 v) {
        Vec3 f = flat(v);
        return f.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : f.normalize();
    }

    private static void blowAt(ServerLevel level, CastleCrab crab, int hit) {
        later(level, crab, Math.max(1, hit - SWING_LEAD), () -> crab.swingForAttack(InteractionHand.MAIN_HAND));
    }

    private static void face(CastleCrab crab, Vec3 toward) {
        Vec3 d = dir(toward.subtract(crab.position()));
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        crab.setYRot(yaw);
        crab.setYBodyRot(yaw);
        crab.setYHeadRot(yaw);
    }

    private static void play(ServerLevel level, Vec3 at, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, at.x, at.y, at.z, sound, SoundSource.HOSTILE, volume, pitch);
    }

    private static Vec3 ground(ServerLevel level, Vec3 at) {
        var feet = SpellKit.standing(level, at);
        return feet != null ? Vec3.atBottomCenterOf(feet) : at;
    }

    private static boolean griefing(ServerLevel level) {
        return level.getGameRules().get(GameRules.MOB_GRIEFING);
    }

    /** Breaks what is built or grown in a ball, for good (natural ground too when {@code ground}). */
    private static void smashBall(ServerLevel level, Vec3 c, double r, boolean ground) {
        if (!griefing(level)) return;
        int n = (int) Math.ceil(r), shown = 0;
        var pos = new BlockPos.MutableBlockPos();
        for (int dx = -n; dx <= n; dx++)
            for (int dy = 0; dy <= n + 1; dy++)
                for (int dz = -n; dz <= n; dz++) {
                    if (dx * dx + dy * dy * .5 + dz * dz > r * r) continue;
                    pos.set(Math.floor(c.x) + dx, Math.floor(c.y) + dy, Math.floor(c.z) + dz);
                    if (CastleCrab.smash(level, pos, ground, shown % 3 == 0)) shown++;
                }
    }

    /** A rectangle on the ground: from {@code a} along {@code along}, {@code length} long and {@code half} each side. */
    private static void outline(
            ServerLevel level, Vec3 a, Vec3 along, double length, double half, DustParticleOptions d) {
        Vec3 side = new Vec3(-along.z, 0, along.x).scale(half), end = a.add(along.scale(length));
        Vec3 up = new Vec3(0, .2, 0);
        SpellKit.line(level, a.add(side).add(up), end.add(side).add(up), d, .8);
        SpellKit.line(level, a.subtract(side).add(up), end.subtract(side).add(up), d, .8);
        SpellKit.line(level, end.add(side).add(up), end.subtract(side).add(up), d, .8);
        SpellKit.line(level, a.add(side).add(up), a.subtract(side).add(up), d, .8);
    }

    private static void push(ServerPlayer p, Vec3 away, double strength, double lift) {
        double keep = 1 - p.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
        p.setDeltaMovement(p.getDeltaMovement().add(away.scale(strength * keep)).add(0, lift * keep, 0));
        p.needsSync = true;
    }

    // ---------------------------------------------------------------- the five

    /**
     * Claw Slam: it raises its great claw; a lane 7 wide and 30 long is drawn from its front toward you; the claw comes
     * down along the whole lane, smashing what is built in it and throwing you up.
     */
    private static void clawSlam(ServerLevel level, CastleCrab crab, ServerPlayer target) {
        crab.brace(50);
        face(crab, target.position());
        Vec3 along = dir(target.position().subtract(crab.position()));
        Vec3 start = ground(level, crab.position().add(along.scale(10)));
        double length = 30, half = 3.5;
        play(level, crab.position(), SoundEvents.RAVAGER_ROAR, 4f, .45f);
        for (int t = 0; t < 34; t += 3) later(level, crab, t, () -> outline(level, start, along, length, half, WARN));
        blowAt(level, crab, 34);
        later(level, crab, 34, () -> {
            for (int k = 0; k <= 15; k++) {
                Vec3 at = ground(level, start.add(along.scale(k * 2)));
                level.sendParticles(STONE, at.x, at.y + .5, at.z, 30, 1.6, .4, 1.6, .3);
                level.sendParticles(CORAL, at.x, at.y + 1, at.z, 10, 1.4, .6, 1.4, 0);
                if (k % 3 == 0) level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + .5, at.z, 2, 1, .2, 1, 0);
                smashBall(level, at, 3.2, false);
            }
            play(level, start.add(along.scale(15)), SoundEvents.GENERIC_EXPLODE.value(), 4f, .5f);
            play(level, start.add(along.scale(15)), SoundEvents.ANVIL_LAND, 3f, .4f);
            area(level, start.add(along.scale(15)), length / 2 + half, p -> {
                Vec3 rel = flat(p.position().subtract(start));
                double s = rel.dot(along), side = Math.abs(rel.dot(new Vec3(-along.z, 0, along.x)));
                if (s < -1 || s > length + 1 || side > half + .6) return;
                if (hit(level, crab, p, 14)) push(p, along, .4, .9);
            });
        });
    }

    /**
     * Cannon Volley: the castle's guns fire; six circles mark the ground round you; a cannonball arcs out of the castle
     * onto each and bursts, breaking what is built there.
     */
    private static void cannons(ServerLevel level, CastleCrab crab, ServerPlayer target) {
        crab.brace(40);
        Vec3 centre = target.position();
        var rng = level.getRandom();
        Vec3 gun = crab.position().add(0, 34, 0);
        Set<UUID> struck = new HashSet<>();
        for (int k = 0; k < 6; k++) {
            double a = rng.nextDouble() * Math.PI * 2, r = k == 0 ? 0 : 3 + rng.nextDouble() * 6;
            Vec3 spot = ground(level, centre.add(Math.cos(a) * r, 0, Math.sin(a) * r));
            int fire = 8 + k * 5, land = fire + 24;
            for (int t = 0; t < land; t += 3)
                later(level, crab, t, () -> {
                    Bosses.ring(level, spot.add(0, .1, 0), 3.2, WARN, 26);
                    Bosses.ring(level, spot.add(0, .1, 0), 1.2, CORAL, 10);
                });
            later(level, crab, fire, () -> {
                Vec3 muzzle = gun.add(
                        (rng.nextDouble() - .5) * 14, (rng.nextDouble() - .5) * 6, (rng.nextDouble() - .5) * 10);
                level.sendParticles(ParticleTypes.LARGE_SMOKE, muzzle.x, muzzle.y, muzzle.z, 14, .8, .8, .8, .05);
                level.sendParticles(ParticleTypes.FLAME, muzzle.x, muzzle.y, muzzle.z, 10, .5, .5, .5, .05);
                play(level, muzzle, SoundEvents.GENERIC_EXPLODE.value(), 3f, 1.3f);
                var ball = SpellKit.effectBlock(level, muzzle, Blocks.POLISHED_BLACKSTONE.defaultBlockState());
                if (ball == null) return;
                var spin = new Quaternionf().rotationXYZ(.6f, .3f, .9f);
                SpellKit.centred(ball, 1.6f, spin, 0);
                for (int t = 1; t <= 24; t++) {
                    int tick = t;
                    Scheduler.later(t, () -> {
                        if (ball.isRemoved()) return;
                        double f = tick / 24.0;
                        Vec3 at = muzzle.lerp(spot, f).add(0, Math.sin(f * Math.PI) * 12, 0);
                        ball.setPos(at.x, at.y, at.z);
                        SpellKit.centred(ball, 1.6f, new Quaternionf(spin).rotateY(tick * .4f), 1);
                        level.sendParticles(ParticleTypes.SMOKE, at.x, at.y + .8, at.z, 2, .1, .1, .1, 0);
                    });
                }
                SpellKit.dropLater(ball, 25);
            });
            later(level, crab, land, () -> {
                level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, spot.x, spot.y + .5, spot.z, 1, 0, 0, 0, 0);
                level.sendParticles(STONE, spot.x, spot.y + .5, spot.z, 30, 1.2, .4, 1.2, .3);
                play(level, spot, SoundEvents.GENERIC_EXPLODE.value(), 3f, .8f);
                smashBall(level, spot, 2.2, false);
                area(level, spot, 3.3, p -> {
                    if (struck.add(p.getUUID()) && hit(level, crab, p, 10))
                        push(p, dir(p.position().subtract(spot)), .6, .5);
                });
            });
        }
    }

    /**
     * Tremor: it rears and brings all eight legs down; three shock rings of stone roll out from 12 to 36 blocks, one
     * after another. A ring hurts only what stands on the ground as it passes: jump it.
     */
    private static void tremor(ServerLevel level, CastleCrab crab) {
        crab.brace(80);
        Vec3 c = crab.position();
        play(level, c, SoundEvents.WARDEN_SONIC_CHARGE, 4f, .5f);
        for (int t = 0; t < 22; t += 3) later(level, crab, t, () -> Bosses.ring(level, c.add(0, .2, 0), 12, WARN, 90));
        blowAt(level, crab, 22);
        Set<UUID> struck = new HashSet<>();
        for (int k = 0; k < 3; k++) {
            int start = 22 + k * 14;
            for (int t = 0; t <= 24; t++) {
                int tick = t;
                later(level, crab, start + tick, () -> {
                    double r = 12 + tick;
                    Bosses.ring(level, c.add(0, .3, 0), r, CORAL, (int) (r * 5));
                    if (tick % 2 == 0) Bosses.ring(level, c.add(0, .5, 0), r, STONE, (int) (r * 3));
                    if (tick == 0) {
                        play(level, c, SoundEvents.GENERIC_EXPLODE.value(), 4f, .45f);
                        level.sendParticles(ParticleTypes.EXPLOSION, c.x, c.y + .5, c.z, 8, 10, .3, 10, 0);
                    }
                    area(level, c, r + 1, p -> {
                        double d = flat(p.position().subtract(c)).length();
                        if (d < r - 1 || !p.onGround() || !struck.add(p.getUUID())) return;
                        if (hit(level, crab, p, 9)) push(p, dir(p.position().subtract(c)), .3, .6);
                    });
                });
            }
            later(level, crab, start + 25, struck::clear);
        }
    }

    /**
     * Brine Torrent: two pale lines mark a cone 32 blocks ahead; it sprays a foaming torrent down the whole cone for
     * two seconds, stinging, slowing and shoving back everything in it. Step out of the cone.
     */
    private static void brine(ServerLevel level, CastleCrab crab, ServerPlayer target) {
        crab.brace(64);
        face(crab, target.position());
        Vec3 along = dir(target.position().subtract(crab.position()));
        Vec3 mouth = crab.position().add(along.scale(12)).add(0, 8, 0);
        Vec3 origin = ground(level, crab.position().add(along.scale(12)));
        double length = 32, spread = Math.toRadians(22), base = Math.atan2(along.z, along.x);
        play(level, mouth, SoundEvents.ELDER_GUARDIAN_AMBIENT, 4f, .6f);
        for (int t = 0; t < 24; t += 3)
            later(level, crab, t, () -> {
                for (double a : new double[] {base - spread, base + spread})
                    SpellKit.line(
                            level,
                            origin.add(0, .2, 0),
                            origin.add(Math.cos(a) * length, .2, Math.sin(a) * length),
                            BRINE,
                            .8);
            });
        blowAt(level, crab, 24);
        for (int t = 24; t <= 64; t += 2) {
            int tick = t;
            later(level, crab, t, () -> {
                var rng = level.getRandom();
                for (int k = 0; k < 14; k++) {
                    double a = base + (rng.nextDouble() * 2 - 1) * spread, d = rng.nextDouble() * length;
                    Vec3 at = origin.add(Math.cos(a) * d, 1 + rng.nextDouble() * 2.5, Math.sin(a) * d);
                    level.sendParticles(ParticleTypes.SPLASH, at.x, at.y, at.z, 6, .6, .4, .6, .1);
                    level.sendParticles(ParticleTypes.BUBBLE_POP, at.x, at.y, at.z, 3, .4, .3, .4, 0);
                    level.sendParticles(BRINE, at.x, at.y, at.z, 2, .5, .3, .5, 0);
                }
                level.sendParticles(ParticleTypes.CLOUD, mouth.x, mouth.y, mouth.z, 6, 1, .6, 1, .05);
                if (tick % 8 == 0) play(level, mouth, SoundEvents.GENERIC_SPLASH, 3f, .6f);
                if (tick % 10 != 4) return;
                area(level, origin, length, p -> {
                    Vec3 rel = flat(p.position().subtract(origin));
                    if (rel.length() > length
                            || Math.abs(Math.atan2(rel.z, rel.x) - base) > spread
                                    && Math.abs(Math.atan2(rel.z, rel.x) - base) < Math.PI * 2 - spread) return;
                    if (!hit(level, crab, p, 3)) return;
                    p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 2), crab);
                    push(p, along, .45, .1);
                });
            });
        }
    }

    /**
     * Sidelong Rush: a lane as wide as its body is drawn out to the side you are on; it scuttles 26 blocks sideways
     * down it in a second and a half, crushing everything built or grown and trampling what it catches. Get out ahead
     * of it or behind it.
     */
    private static void sidelong(ServerLevel level, CastleCrab crab, ServerPlayer target) {
        crab.brace(32);
        Vec3 facing = dir(Vec3.directionFromRotation(0, crab.getYRot()));
        Vec3 right = new Vec3(-facing.z, 0, facing.x);
        Vec3 to = flat(target.position().subtract(crab.position()));
        Vec3 side = to.dot(right) >= 0 ? right : right.scale(-1);
        double length = 26, half = 15;
        Vec3 start = ground(level, crab.position());
        play(level, crab.position(), SoundEvents.RAVAGER_ROAR, 4f, .6f);
        for (int t = 0; t < 30; t += 3)
            later(level, crab, t, () -> outline(level, start, side, length + 8, half, WARN));
        Set<UUID> struck = new HashSet<>();
        later(level, crab, 30, () -> {
            crab.rush(side.scale(1), 26);
            play(level, crab.position(), SoundEvents.RAVAGER_STEP, 5f, .3f);
        });
        for (int t = 30; t <= 56; t++) {
            int tick = t;
            later(level, crab, t, () -> {
                Vec3 c = crab.position();
                level.sendParticles(SAND, c.x, c.y + .5, c.z, 30, 12, .3, 12, .2);
                if (tick % 4 == 0) play(level, c, SoundEvents.RAVAGER_STEP, 4f, .4f);
                area(level, c, half + 1, p -> {
                    if (Math.abs(p.getY() - c.y) > CastleCrab.HEIGHT || !struck.add(p.getUUID())) return;
                    if (hit(level, crab, p, 16)) push(p, side, 1.2, .7);
                });
            });
        }
    }

    // ---------------------------------------------------------------- beneath it, and the break-in

    /**
     * Belly Slam, when you stand under it: a ring marks the ground beneath its body; it drops its whole weight onto it.
     * Run out from under it.
     */
    static void bellySlam(ServerLevel level, CastleCrab crab) {
        crab.brace(40);
        Vec3 c = crab.position();
        double r = 13;
        play(level, c, SoundEvents.RAVAGER_ROAR, 4f, .4f);
        for (int t = 0; t < 30; t += 2)
            later(level, crab, t, () -> {
                Bosses.ring(level, c.add(0, .2, 0), r, WARN, 80);
                Bosses.ring(level, c.add(0, .2, 0), r * .5, WARN, 40);
            });
        blowAt(level, crab, 30);
        later(level, crab, 30, () -> {
            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y + .5, c.z, 3, 6, .2, 6, 0);
            level.sendParticles(STONE, c.x, c.y + .5, c.z, 120, 8, .4, 8, .3);
            play(level, c, SoundEvents.GENERIC_EXPLODE.value(), 5f, .35f);
            area(level, c, r, p -> {
                if (hit(level, crab, p, 16)) push(p, dir(p.position().subtract(c)), 1.1, .6);
            });
        });
    }

    /**
     * Siege, when its quarry hides out of sight or under a roof for two seconds: a red ring marks the hiding place and
     * a red shaft drops onto it from the sky; then its claw drives down through the roof, breaking a shaft open to the
     * sky over the quarry and a hollow round them, natural ground included, for good (owner, 2026-12-13: it breaks
     * blocks "for real"). The floor under their feet is left.
     */
    static void siege(ServerLevel level, CastleCrab crab, ServerPlayer quarry) {
        crab.brace(46);
        face(crab, quarry.position());
        Vec3 c = quarry.position();
        BlockPos feet = quarry.blockPosition();
        play(level, crab.position(), SoundEvents.RAVAGER_ROAR, 5f, .35f);
        for (var p : level.players())
            if (p.distanceTo(quarry) < 24)
                p.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                                "The Castle Crab knows where you are hiding. Its claw rises.")
                        .withStyle(net.minecraft.ChatFormatting.RED));
        for (int t = 0; t < 40; t += 3)
            later(level, crab, t, () -> {
                Bosses.ring(level, c.add(0, .1, 0), 3.5, WARN, 30);
                SpellKit.line(level, c.add(0, 30, 0), c.add(0, .5, 0), WARN, 1.2);
            });
        blowAt(level, crab, 40);
        later(level, crab, 40, () -> {
            if (griefing(level)) {
                int top = Math.min(feet.getY() + 32, level.getMaxY());
                var pos = new BlockPos.MutableBlockPos();
                int shown = 0;
                for (int y = feet.getY(); y <= top; y++)
                    for (int dx = -3; dx <= 3; dx++)
                        for (int dz = -3; dz <= 3; dz++) {
                            if (dx * dx + dz * dz > (y < feet.getY() + 4 ? 12.5 : 6.5)) continue;
                            pos.set(feet.getX() + dx, y, feet.getZ() + dz);
                            if (CastleCrab.smash(level, pos, true, shown % 3 == 0)) shown++;
                        }
            }
            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y + 1, c.z, 2, 1, 1, 1, 0);
            level.sendParticles(STONE, c.x, c.y + 2, c.z, 60, 2, 3, 2, .3);
            play(level, c, SoundEvents.GENERIC_EXPLODE.value(), 4f, .6f);
            play(level, c, SoundEvents.ANVIL_LAND, 3f, .5f);
            area(level, c, 3.5, p -> hit(level, crab, p, 10));
        });
    }
}
