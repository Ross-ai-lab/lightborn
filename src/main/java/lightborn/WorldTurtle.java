package lightborn;

import static lightborn.BossAbilities.area;
import static lightborn.BossAbilities.hit;
import static lightborn.BossAbilities.later;
import static lightborn.ColossusKit.*;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * The World Turtle, Cosmic boss (2026-12-22), from Hindu cosmology: the turtle on whose shell four elephants stand,
 * holding up a flat world. About 125 blocks tall: a shell (42 up), an elephant at each quarter, and on their backs a
 * 92-block disc of land and sea (69 up) whose rivers pour off the rim, with a stepped golden-topped mountain at its
 * heart. All of it can be walked on, and its belly is 22 blocks clear of the ground.
 */
public final class WorldTurtle extends Colossus {
    static final float WIDTH = 44, HEIGHT = 58, TURN = .50f;
    private static final ParticleOptions WARN = dust(0xFFB03C), SEA = dust(0x3FA8FF), LEAF = dust(0x6FD66A);
    private static final ParticleOptions EARTH = rubble(Blocks.GRASS_BLOCK), ROCK = rubble(Blocks.STONE);

    private static final float[][] SHAPE = shapeOf();

    /** A round platform tiled with small squares, so it stays true whichever way the turtle faces. */
    static void round(List<float[]> parts, double radius, float bottom, float top, float tile) {
        int n = (int) Math.ceil(radius / tile);
        for (int i = -n; i <= n; i++)
            for (int j = -n; j <= n; j++)
                if (Math.hypot(i * tile, j * tile) <= radius - tile * .3)
                    parts.add(new float[] {i * tile, j * tile, bottom, top, tile + .6f});
    }

    private static float[][] shapeOf() {
        var parts = new ArrayList<float[]>();
        for (int sx : new int[] {-1, 1})
            for (int sz : new int[] {-1, 1}) parts.add(new float[] {sx * 28, sz * 26, 0, 24, 13});
        round(parts, 40, 22, 34, 11);
        round(parts, 31, 34, 42, 10);
        round(parts, 35, 67, 69, 10);
        round(parts, 46, 61, 67, 10);
        for (int[] e : new int[][] {{0, -23}, {0, 23}, {-23, 0}, {23, 0}})
            parts.add(new float[] {e[0], e[1], 42, 61, 12});
        parts.add(new float[] {0, 0, 69, 79, 26});
        parts.add(new float[] {0, 0, 79, 90, 18});
        parts.add(new float[] {0, 0, 90, 101, 12});
        parts.add(new float[] {0, 0, 101, 112, 7});
        parts.add(new float[] {0, -52, 25, 44, 17}); // the head
        return parts.toArray(float[][]::new);
    }

    public WorldTurtle(EntityType<? extends Monster> type, Level level) {
        super(type, level, true, new Gait(TURN, 18, 22, 30, 46));
    }

    public static AttributeSupplier.Builder attributes() {
        return attributes(true, .072);
    }

    @Override
    protected float[][] shape() {
        return SHAPE;
    }

    @Override
    protected void stepSound(ServerLevel level, Vec3 at) {
        sound(level, at, SoundEvents.GENERIC_EXPLODE.value(), 4f, .35f);
        sound(level, at.add(0, 40, 0), SoundEvents.CONDUIT_AMBIENT, 6f, .5f);
    }

    @Override
    protected void farewell(ServerLevel level) {
        puff(level, SEA, position().add(0, 60, 0), 400, 34, 20, 34, 0);
        puff(level, ParticleTypes.CLOUD, position().add(0, 10, 0), 260, 34, 6, 34, .08);
        sound(level, position(), SoundEvents.CONDUIT_DEACTIVATE, 8f, .4f);
    }

    /** Water falls from the rim all the way to the ground. */
    @Override
    protected void ambient() {
        var rng = getRandom();
        for (int i = 0; i < 3; i++) {
            Vec3 rim = at(0, 60, 0)
                    .add(dir(rng.nextInt(4) * Math.PI / 2 + (rng.nextDouble() - .5) * .5 + Math.toRadians(getYRot()))
                            .scale(46.5));
            level().addAlwaysVisibleParticle(
                            ParticleTypes.FALLING_WATER, true, rim.x, rim.y - rng.nextDouble() * 30, rim.z, 0, -.4, 0);
        }
        if (tickCount % 4 == 0) {
            Vec3 mist = position().add(dir(rng.nextDouble() * Math.PI * 2).scale(44));
            level().addAlwaysVisibleParticle(ParticleTypes.CLOUD, true, mist.x, mist.y + 2, mist.z, 0, .02, 0);
        }
    }

    @Override
    protected void move(int move, ServerLevel level, ServerPlayer target) {
        switch (move) {
            case 0 -> continentalDrift(level);
            case 1 -> fallingMountains(level, target);
            case 2 -> turningTide(level);
            case 3 -> fourTrumpets(level);
            case 4 -> headRam(level);
            case 5 -> slam(level, this, 18, 36, new Look(WARN, ROCK, SoundEvents.GENERIC_EXPLODE.value(), .35f), 12);
            case 6 ->
                lance(
                        level,
                        this,
                        target.position(),
                        new Look(WARN, ParticleTypes.FALLING_WATER, SoundEvents.TRIDENT_THUNDER.value(), .5f),
                        8);
            default -> tideWash(level);
        }
    }

    /** Continental Drift: three rifts open side by side ahead of it, then the land between them slides and closes. */
    private void continentalDrift(ServerLevel level) {
        brace(70);
        Vec3 c = position(), dir = forward(this), side = new Vec3(-dir.z, 0, dir.x);
        sound(level, c, SoundEvents.WARDEN_DIG, 6f, .4f);
        for (int half = 0; half < 2; half++) {
            int beat = 32 + half * 26, second = half;
            // The three rifts first; then the two strips of land that were safe between them.
            double[] middles = half == 0 ? new double[] {-15, 0, 15} : new double[] {-7.5, 7.5};
            for (double m : middles) {
                Vec3 from = c.add(side.scale(m)).add(dir.scale(16));
                for (int t = second * 32 + 1; t < beat; t += 4)
                    later(level, this, t, () -> lane(level, from, dir, 44, 3.6, second == 0 ? WARN : LEAF));
                later(level, this, beat, () -> {
                    for (double d = 0; d <= 44; d += 3)
                        puff(level, EARTH, from.add(dir.scale(d)).add(0, .8, 0), 22, 1.6, .8, 1.6, .25);
                    area(level, from.add(dir.scale(22)), 26, p -> {
                        if (inLane(p.position(), from, dir, 44, 3.9) && hit(level, this, p, 11))
                            shove(p, new Vec3(0, .8, 0));
                    });
                });
            }
            later(level, this, beat - 17, () -> swingForAttack(InteractionHand.MAIN_HAND));
            later(level, this, beat, () -> sound(level, c, SoundEvents.GENERIC_EXPLODE.value(), 6f, .4f));
        }
    }

    /** Falling Mountains: seven peaks break off its world and land round you, each bigger than the last. */
    private void fallingMountains(ServerLevel level, ServerPlayer target) {
        brace(36);
        later(level, this, 12, () -> swingForAttack(InteractionHand.MAIN_HAND));
        var rng = level.getRandom();
        var look = new Look(WARN, ROCK, SoundEvents.DRAGON_FIREBALL_EXPLODE, .5f);
        for (int k = 0; k < 7; k++) {
            double a = k * 2.4 + rng.nextDouble() * .5, r = k == 0 ? 0 : 6 + rng.nextDouble() * 10;
            Vec3 at = ground(level, target.position().add(dir(a).scale(r)));
            fall(level, this, at, 3 + k * .45, 30 + k * 7, look, 8, p -> shove(p, new Vec3(0, .5, 0)));
            later(level, this, 30 + k * 7, () -> scar(level, at, 3));
        }
    }

    /** Turning Tide: a wave rushes in from the edge of the world to its feet, then rolls all the way back out. */
    private void turningTide(ServerLevel level) {
        brace(96);
        Vec3 c = position();
        sound(level, c, SoundEvents.CONDUIT_ACTIVATE, 6f, .5f);
        warn(level, this, 22, () -> {
            ring(level, c, 54, SEA);
            ring(level, c, 18, WARN);
        });
        roll(level, this, c, 54, 18, 22, 32, 0, Math.PI, SEA, 7.5f);
        later(level, this, 22, () -> sound(level, c, SoundEvents.GENERIC_SPLASH, 6f, .4f));
        later(level, this, 56, () -> {
            swingForAttack(InteractionHand.MAIN_HAND);
            sound(level, c, SoundEvents.GENERIC_SPLASH, 6f, .55f);
        });
        roll(level, this, c, 18, 54, 60, 30, 0, Math.PI, dust(0xD8F4FF), 7.5f);
    }

    /** Four Trumpets: each elephant blows down its own quarter, then all four turn half a quarter and blow again. */
    private void fourTrumpets(ServerLevel level) {
        brace(70);
        Vec3 c = position();
        double ahead = angle(forward(this)), half = Math.PI / 8;
        for (int k = 0; k < 2; k++) {
            int beat = 28 + k * 32, turn = k;
            for (int q = 0; q < 4; q++) {
                double mid = ahead + q * Math.PI / 2 + turn * Math.PI / 4;
                for (int t = turn * 30 + 1; t < beat; t += 4)
                    later(level, this, t, () -> cone(level, c, mid, half, 46, turn == 0 ? WARN : LEAF));
                later(level, this, beat, () -> {
                    for (double r = 16; r <= 46; r += 4) arc(level, c.add(0, 1, 0), r, mid, half, ParticleTypes.CLOUD);
                    area(level, c, 47, p -> {
                        if (inCone(p.position(), c, mid, half, 47) && hit(level, this, p, 8))
                            shove(p, dir(mid).scale(1.3).add(0, .5, 0));
                    });
                });
            }
            later(level, this, beat - 6, () -> sound(level, c.add(0, 55, 0), horn(5), 8f, .5f));
        }
    }

    /** Head Ram: its neck draws in, then its head shoots out down a broad lane. */
    private void headRam(ServerLevel level) {
        brace(50);
        Vec3 dir = forward(this), from = position().add(dir.scale(34));
        sound(level, from, SoundEvents.WARDEN_ROAR, 6f, .45f);
        warn(level, this, 34, () -> lane(level, from, dir, 34, 9, WARN));
        later(level, this, 17, () -> swingForAttack(InteractionHand.OFF_HAND));
        later(level, this, 34, () -> {
            sound(level, from.add(dir.scale(18)), SoundEvents.ANVIL_LAND, 6f, .3f);
            for (double d = 2; d <= 34; d += 4)
                puff(level, EARTH, from.add(dir.scale(d)).add(0, .8, 0), 50, 4, .7, 4, .25);
            area(level, from.add(dir.scale(17)), 22, p -> {
                if (inLane(p.position(), from, dir, 34, 9.3) && hit(level, this, p, 12))
                    shove(p, dir.scale(1.6).add(0, .7, 0));
            });
        });
    }

    /** Tide Wash: the sea on its disc rises round the mountain, then sweeps everyone off the edge of the world. */
    private void tideWash(ServerLevel level) {
        warn(level, this, 28, () -> {
            for (int r = 16; r <= 40; r += 8) ring(level, at(0, 69.3, 0), r, r == 40 ? WARN : SEA);
            ring(level, at(0, 42.3, 0), 28, WARN);
        });
        later(level, this, 30, () -> {
            sound(level, at(0, 69, 0), SoundEvents.GENERIC_SPLASH, 8f, .4f);
            for (int r = 14; r <= 44; r += 5) ring(level, at(0, 70, 0), r, ParticleTypes.SPLASH);
            buck(level, this, 6);
        });
    }
}
