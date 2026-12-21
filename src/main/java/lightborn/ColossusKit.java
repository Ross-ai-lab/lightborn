package lightborn;

import static lightborn.BossAbilities.later;

import java.util.HashSet;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;

/**
 * What the mythology bosses draw and strike with: shapes on the ground seen from any distance (vanilla drops particles
 * past 32 blocks), far-carrying sounds, throws that respect knockback resistance, and the break-in every colossus
 * needs. The moves themselves, and what each looks like, stay in each boss's own class.
 */
final class ColossusKit {
    private ColossusKit() {}

    static DustParticleOptions dust(int colour) {
        return new DustParticleOptions(colour, 2.4f);
    }

    static ParticleOptions rubble(Block block) {
        return new BlockParticleOption(ParticleTypes.BLOCK, block.defaultBlockState());
    }

    static Vec3 flat(Vec3 v) {
        return new Vec3(v.x, 0, v.z);
    }

    static Vec3 dir(double angle) {
        return new Vec3(Math.cos(angle), 0, Math.sin(angle));
    }

    static double angle(Vec3 v) {
        return Math.atan2(v.z, v.x);
    }

    /** The shortest turn between two angles, 0 to pi. */
    static double apart(double a, double b) {
        return Math.abs(Math.atan2(Math.sin(a - b), Math.cos(a - b)));
    }

    static Vec3 forward(Mob boss) {
        double a = Math.toRadians(boss.getYRot());
        return new Vec3(-Math.sin(a), 0, Math.cos(a));
    }

    /** Flat direction from the boss to its target. */
    static Vec3 toward(Mob boss, Vec3 at) {
        Vec3 d = flat(at.subtract(boss.position()));
        return d.lengthSqr() < .01 ? forward(boss) : d.normalize();
    }

    /** Turns a roaming boss to face {@code dir} at once (a colossus never does this). */
    static void face(Mob boss, Vec3 dir) {
        boss.setYRot((float) Math.toDegrees(Math.atan2(-dir.x, dir.z)));
        boss.setYBodyRot(boss.getYRot());
        boss.setYHeadRot(boss.getYRot());
    }

    static void puff(ServerLevel level, ParticleOptions p, Vec3 at, int n, double sx, double sy, double sz, double v) {
        level.sendParticles(p, true, true, at.x, at.y, at.z, n, sx, sy, sz, v);
    }

    static void sound(ServerLevel level, Vec3 at, SoundEvent s, float volume, float pitch) {
        level.playSound(null, at.x, at.y, at.z, s, SoundSource.HOSTILE, volume, pitch);
    }

    /** One of the eight goat horn calls. */
    static SoundEvent horn(int call) {
        return net.minecraft.sounds.SoundEvents.GOAT_HORN_SOUND_VARIANTS
                .get(call)
                .value();
    }

    /** The natural ground at a flat spot, so shapes and blows lie on the land rather than on a roof or in the air. */
    static Vec3 ground(ServerLevel level, Vec3 at) {
        return new Vec3(at.x, CastleCrab.ground(level, at.x, at.z, at.y), at.z);
    }

    // ---------------------------------------------------------------- shapes

    static void ring(ServerLevel level, Vec3 c, double r, ParticleOptions p) {
        arc(level, c, r, 0, Math.PI, p);
    }

    /** Part of a ring: {@code half} radians each side of {@code mid}. */
    static void arc(ServerLevel level, Vec3 c, double r, double mid, double half, ParticleOptions p) {
        int n = Math.max(6, (int) (r * half * .8));
        for (int i = 0; i < n; i++) {
            Vec3 q = c.add(dir(mid - half + half * 2 * i / n).scale(r));
            puff(level, p, q.add(0, .25, 0), 1, 0, 0, 0, 0);
        }
    }

    static void line(ServerLevel level, Vec3 a, Vec3 b, ParticleOptions p, double spacing) {
        int n = Math.max(1, (int) (a.distanceTo(b) / spacing));
        for (int i = 0; i <= n; i++) puff(level, p, a.lerp(b, i / (double) n), 1, 0, 0, 0, 0);
    }

    /** The outline of a lane along the ground, {@code half} blocks either side of its middle. */
    static void lane(ServerLevel level, Vec3 from, Vec3 dir, double length, double half, ParticleOptions p) {
        Vec3 side = new Vec3(-dir.z, 0, dir.x).scale(half), up = new Vec3(0, .25, 0);
        Vec3 a = from.add(up), b = from.add(dir.scale(length)).add(up);
        line(level, a.add(side), b.add(side), p, 1.3);
        line(level, a.subtract(side), b.subtract(side), p, 1.3);
        line(level, b.add(side), b.subtract(side), p, 1.3);
    }

    /** The two edges and the far end of a cone. */
    static void cone(ServerLevel level, Vec3 from, double mid, double half, double length, ParticleOptions p) {
        Vec3 c = from.add(0, .25, 0);
        line(level, c.add(dir(mid - half).scale(3)), c.add(dir(mid - half).scale(length)), p, 1.4);
        line(level, c.add(dir(mid + half).scale(3)), c.add(dir(mid + half).scale(length)), p, 1.4);
        arc(level, from, length, mid, half, p);
    }

    /** Runs {@code draw} every four ticks up to {@code ticks}: a warning that stays on the ground until the blow. */
    static void warn(ServerLevel level, Mob boss, int ticks, Runnable draw) {
        for (int t = 1; t < ticks; t += 4) later(level, boss, t, draw);
    }

    // ---------------------------------------------------------------- blows

    static boolean inLane(Vec3 at, Vec3 from, Vec3 dir, double length, double half) {
        Vec3 rel = flat(at.subtract(from));
        double along = rel.dot(dir);
        return along > -1 && along < length && rel.subtract(dir.scale(along)).length() < half;
    }

    static boolean inCone(Vec3 at, Vec3 from, double mid, double half, double length) {
        Vec3 rel = flat(at.subtract(from));
        double d = rel.length();
        return d > .5 && d < length && apart(angle(rel), mid) < half;
    }

    static void shove(ServerPlayer p, Vec3 v) {
        double keep = 1 - p.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
        p.setDeltaMovement(p.getDeltaMovement().add(v.scale(keep)));
        p.needsSync = true;
    }

    /** Throws every rider of {@code boss} off, outward from its middle, for {@code damage}. */
    static void buck(ServerLevel level, Colossus boss, float damage) {
        for (ServerPlayer p : boss.riders(level)) {
            if (!BossAbilities.hit(level, boss, p, damage)) continue;
            Vec3 out = flat(p.position().subtract(boss.position()));
            out = out.lengthSqr() < .1 ? new Vec3(1, 0, 0) : out.normalize();
            SpellKit.pushPlayer(p, out.scale(1.3).add(0, .75, 0));
        }
    }

    /** Smashes a small crater of built blocks round {@code at}, sparing natural ground. */
    static void scar(ServerLevel level, Vec3 at, int r) {
        if (!level.getGameRules().get(GameRules.MOB_GRIEFING)) return;
        BlockPos c = BlockPos.containing(at);
        for (int dx = -r; dx <= r; dx++)
            for (int dz = -r; dz <= r; dz++)
                for (int dy = 0; dy <= r; dy++)
                    if (dx * dx + dz * dz <= r * r) CastleCrab.smash(level, c.offset(dx, dy, dz), false, false);
    }

    /** The break-in: a five-block shaft down to a hiding quarry's feet, roof and all, keeping the floor. */
    static void breach(ServerLevel level, Vec3 at) {
        if (!level.getGameRules().get(GameRules.MOB_GRIEFING)) return;
        BlockPos feet = BlockPos.containing(at);
        for (int y = 0; y <= 18; y++)
            for (int dx = -2; dx <= 2; dx++)
                for (int dz = -2; dz <= 2; dz++) CastleCrab.smash(level, feet.offset(dx, y, dz), true, true);
    }

    // ---------------------------------------------------------------- whole blows several bosses share the shape of

    /** A blow's look: its warning, what bursts when it lands, and its sound. */
    record Look(ParticleOptions warn, ParticleOptions burst, SoundEvent sound, float pitch) {}

    /** The close slam: a full ring marked round the boss, then everything inside it struck. */
    static void slam(ServerLevel level, Colossus boss, double radius, int fuse, Look look, float damage) {
        boss.brace(fuse + 4);
        Vec3 c = boss.position();
        warn(level, boss, fuse, () -> {
            ring(level, c, radius, look.warn());
            ring(level, c, radius * .55, look.warn());
        });
        later(level, boss, Math.max(1, fuse - 15), () -> boss.swingForAttack(InteractionHand.MAIN_HAND));
        later(level, boss, fuse, () -> {
            sound(level, c, look.sound(), 4.5f, look.pitch());
            puff(level, ParticleTypes.EXPLOSION_EMITTER, c.add(0, 1, 0), 3, radius * .4, 1, radius * .4, 0);
            for (double r = 3; r <= radius; r += 2.5) ring(level, c.add(0, .4, 0), r, look.burst());
            BossAbilities.area(level, c, radius, p -> BossAbilities.hit(level, boss, p, damage));
        });
    }

    /** Something falls on a marked circle: a ring shrinks inside it as the countdown, then it lands. */
    static void fall(
            ServerLevel level,
            Mob boss,
            Vec3 at,
            double radius,
            int fuse,
            Look look,
            float damage,
            Consumer<ServerPlayer> extra) {
        for (int t = 1; t < fuse; t += 4) {
            double left = 1 - t / (double) fuse;
            later(level, boss, t, () -> {
                ring(level, at, radius, look.warn());
                ring(level, at, Math.max(.4, radius * left), look.warn());
            });
        }
        for (int t = 1; t <= 8; t++) {
            Vec3 falling = at.add(0, (8 - t) * 4.5 + 1, 0);
            int tick = Math.max(1, fuse - 8 + t);
            later(level, boss, tick, () -> puff(level, look.burst(), falling, 14, radius * .28, .9, radius * .28, .01));
        }
        later(level, boss, fuse, () -> {
            sound(level, at, look.sound(), 3f, look.pitch());
            puff(level, ParticleTypes.EXPLOSION, at.add(0, .6, 0), 4, radius * .35, .3, radius * .35, 0);
            puff(level, look.burst(), at.add(0, .6, 0), 46, radius * .45, .5, radius * .45, .16);
            BossAbilities.area(level, at, radius + .2, p -> {
                if (BossAbilities.hit(level, boss, p, damage) && extra != null) extra.accept(p);
            });
        });
    }

    /** The siege: a shaft of its own stuff stands over a hiding quarry for two seconds, then breaks down to them. */
    static void lance(ServerLevel level, Colossus boss, Vec3 at, Look look, float damage) {
        warn(level, boss, 38, () -> {
            ring(level, at, 3, look.warn());
            puff(level, look.burst(), at.add(0, 14, 0), 26, .5, 9, .5, 0);
        });
        later(level, boss, 40, () -> {
            breach(level, at);
            sound(level, at, look.sound(), 3.6f, look.pitch());
            puff(level, ParticleTypes.EXPLOSION_EMITTER, at.add(0, 1, 0), 2, 1, 1, 1, 0);
            puff(level, look.burst(), at.add(0, 4, 0), 70, .8, 4, .8, .1);
            BossAbilities.area(level, at, 3.5, p -> BossAbilities.hit(level, boss, p, damage));
        });
    }

    /**
     * One ring, or the part of it within {@code half} of {@code mid}, rolling over the ground from {@code from} to
     * {@code to} blocks in {@code ticks}. It strikes only what stands on the ground as it passes, once, so it is jumped.
     */
    static void roll(
            ServerLevel level,
            Mob boss,
            Vec3 c,
            double from,
            double to,
            int start,
            int ticks,
            double mid,
            double half,
            ParticleOptions look,
            float damage) {
        var struck = new HashSet<UUID>();
        for (int t = 0; t <= ticks; t++) {
            double r = from + (to - from) * t / ticks;
            later(level, boss, start + t, () -> {
                arc(level, c, r, mid, half, look);
                BossAbilities.area(level, c, r + 1.2, p -> {
                    Vec3 rel = flat(p.position().subtract(c));
                    if (rel.length() < r - 1.2 || !p.onGround() || half < 3 && apart(angle(rel), mid) > half) return;
                    if (struck.add(p.getUUID())) BossAbilities.hit(level, boss, p, damage);
                });
            });
        }
    }
}
