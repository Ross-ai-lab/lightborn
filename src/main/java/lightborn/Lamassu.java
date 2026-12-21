package lightborn;

import static lightborn.BossAbilities.area;
import static lightborn.BossAbilities.hit;
import static lightborn.BossAbilities.later;
import static lightborn.ColossusKit.*;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.UUID;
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
 * The Lamassu, world boss (2026-12-22), from Mesopotamia: the winged bull with a bearded king's head that guarded city
 * gates, 53 blocks to its crown, carved with the five legs the old sculptors gave it. It carries a blue-glazed gate
 * and a hanging garden in three terraces (34, 37 and 40 up) between its wings. Its belly is open to walk under.
 */
public final class Lamassu extends Colossus {
    static final float WIDTH = 34, HEIGHT = 42, TURN = .74f;
    private static final ParticleOptions WARN = dust(0xFF9A3C), LAPIS = dust(0x3F7DFF), GOLD = dust(0xFFD76A);
    private static final ParticleOptions CLAY = rubble(Blocks.BRICKS), STONE = rubble(Blocks.SMOOTH_SANDSTONE);

    private static final float[][] SHAPE = shapeOf();

    private static float[][] shapeOf() {
        var parts = new ArrayList<float[]>();
        for (int s : new int[] {-1, 1}) {
            parts.add(new float[] {s * 6, -12, 0, 16, 6});
            parts.add(new float[] {s * 6, 13, 0, 16, 6});
            parts.add(new float[] {s * 6.5f, -7, 31, 41, 4}); // the gate's towers
        }
        WorldBossBodies.tileRect(parts, -9, 9, -15, 17, 16, 31);
        WorldBossBodies.tileRect(parts, -8.5f, 8.5f, -4, 15, 31, 34);
        WorldBossBodies.tileRect(parts, -6, 6, 1, 13, 34, 37);
        WorldBossBodies.tileRect(parts, -3.5f, 3.5f, 4, 11, 37, 40);
        WorldBossBodies.tileRect(parts, -8.5f, 8.5f, -9, -5, 38, 41);
        WorldBossBodies.tileRect(parts, -5, 5, -26, -16, 25, 53);
        return parts.toArray(float[][]::new);
    }

    public Lamassu(EntityType<? extends Monster> type, Level level) {
        super(type, level, false, new Gait(TURN, 14, 16, 26, 32));
    }

    public static AttributeSupplier.Builder attributes() {
        return attributes(false, .088);
    }

    @Override
    protected float[][] shape() {
        return SHAPE;
    }

    @Override
    protected void stepSound(ServerLevel level, Vec3 at) {
        sound(level, at, SoundEvents.RAVAGER_STEP, 4f, .4f);
        sound(level, at, SoundEvents.STONE_PLACE, 4f, .35f);
    }

    @Override
    protected void farewell(ServerLevel level) {
        puff(level, GOLD, position().add(0, 26, 0), 300, 12, 14, 18, 0);
        puff(level, STONE, position().add(0, 12, 0), 200, 9, 8, 16, .1);
        sound(level, position(), SoundEvents.BELL_RESONATE, 6f, .45f);
    }

    @Override
    protected void ambient() {
        if (tickCount % 3 != 0) return;
        var rng = getRandom();
        Vec3 q = at((rng.nextDouble() - .5) * 16, 34 + rng.nextDouble() * 7, -2 + rng.nextDouble() * 16);
        level().addParticle(ParticleTypes.CHERRY_LEAVES, q.x, q.y, q.z, 0, -.02, 0);
        Vec3 spill = at(rng.nextBoolean() ? -9 : 9, 33, rng.nextDouble() * 12);
        level().addParticle(ParticleTypes.FALLING_WATER, spill.x, spill.y, spill.z, 0, 0, 0);
    }

    @Override
    protected void move(int move, ServerLevel level, ServerPlayer target) {
        switch (move) {
            case 0 -> wingGale(level);
            case 1 -> clayTablets(level, target);
            case 2 -> fiveHooves(level, target);
            case 3 -> closingGate(level, target);
            case 4 -> bullRush(level);
            case 5 -> slam(level, this, 13, 30, new Look(WARN, STONE, SoundEvents.RAVAGER_ROAR, .4f), 9.6f);
            case 6 -> lance(level, this, target.position(), new Look(WARN, LAPIS, SoundEvents.BELL_BLOCK, .4f), 6);
            default -> gardenBurst(level);
        }
    }

    /** Wing Gale: two beats of its wings blow a wide cone clear; the second reaches where the first threw you. */
    private void wingGale(ServerLevel level) {
        brace(58);
        Vec3 c = position();
        double ahead = angle(forward(this));
        for (int k = 0; k < 2; k++) {
            int beat = 24 + k * 26;
            double near = k == 0 ? 8 : 22, far = k == 0 ? 24 : 42;
            warn(level, this, beat, () -> {
                arc(level, c, near, ahead, .85, GOLD);
                cone(level, c, ahead, .85, far, WARN);
            });
            later(level, this, beat - 15, () -> swingForAttack(InteractionHand.OFF_HAND));
            later(level, this, beat, () -> {
                sound(level, c.add(0, 20, 0), SoundEvents.ENDER_DRAGON_FLAP, 6f, .4f);
                for (double r = near; r <= far; r += 3) {
                    arc(level, c.add(0, .8, 0), r, ahead, .85, ParticleTypes.CLOUD);
                    arc(level, c.add(0, 2, 0), r, ahead, .85, GOLD);
                }
                area(level, c, far + 1, p -> {
                    double d = horizontal(p.position());
                    if (d < near - 1 || !inCone(p.position(), c, ahead, .88, far + 1)) return;
                    if (hit(level, this, p, 6))
                        shove(
                                p,
                                dir(angle(flat(p.position().subtract(c))))
                                        .scale(1.7)
                                        .add(0, .55, 0));
                });
            });
        }
    }

    /** Clay Tablets: a five by five board is drawn round you; its dark squares slam, then its light ones. */
    private void clayTablets(ServerLevel level, ServerPlayer target) {
        brace(60);
        double cell = 5;
        Vec3 dir = toward(this, target.position()), side = new Vec3(-dir.z, 0, dir.x), c = target.position();
        sound(level, c, SoundEvents.BOOK_PAGE_TURN, 5f, .4f);
        for (int half = 0; half < 2; half++) {
            int odd = half, fuse = 30 + half * 22;
            for (int i = -2; i <= 2; i++)
                for (int j = -2; j <= 2; j++) {
                    if (Math.floorMod(i + j, 2) != odd) continue;
                    Vec3 at = ground(level, c.add(dir.scale(i * cell)).add(side.scale(j * cell)));
                    Vec3 edge = at.subtract(dir.scale(cell / 2 - .3));
                    // The second half shows itself only once the first has gone, so the board reads as two beats.
                    for (int t = odd * 30 + 1; t < fuse; t += 5)
                        later(
                                level,
                                this,
                                t,
                                () -> lane(level, edge, dir, cell - .6, cell / 2 - .3, odd == 0 ? WARN : LAPIS));
                    later(level, this, fuse, () -> {
                        puff(level, CLAY, at.add(0, .5, 0), 26, 1.4, .3, 1.4, .15);
                        area(level, at, 4, p -> {
                            if (inLane(p.position(), edge, dir, cell - .4, cell / 2)) hit(level, this, p, 6.5f);
                        });
                    });
                }
            later(level, this, fuse - 15, () -> swingForAttack(InteractionHand.MAIN_HAND));
            later(level, this, fuse, () -> sound(level, c, SoundEvents.DEEPSLATE_BRICKS_BREAK, 4f, .4f));
        }
    }

    /** Five Hooves: five prints march out from it toward you, one for each leg, each stamping as it lands. */
    private void fiveHooves(ServerLevel level, ServerPlayer target) {
        brace(66);
        Vec3 dir = toward(this, target.position()), side = new Vec3(-dir.z, 0, dir.x), c = position();
        double reach = Math.max(18, horizontal(target.position()) + 5);
        var look = new Look(WARN, STONE, SoundEvents.RAVAGER_ATTACK, .4f);
        for (int k = 0; k < 5; k++) {
            Vec3 at = c.add(dir.scale(10 + (reach - 10) * k / 4)).add(side.scale(k % 2 == 0 ? 2.6 : -2.6));
            fall(level, this, ground(level, at), 5, 24 + k * 9, look, 8.4f, p -> shove(p, new Vec3(0, .6, 0)));
        }
        later(level, this, 10, () -> swingForAttack(InteractionHand.MAIN_HAND));
        later(level, this, 46, () -> swingForAttack(InteractionHand.MAIN_HAND));
    }

    /** Closing Gate: two blue walls rise either side of you and slide shut; leave by an open end. */
    private void closingGate(ServerLevel level, ServerPlayer target) {
        brace(52);
        Vec3 c = target.position(), dir = dir(level.getRandom().nextDouble() * Math.PI);
        Vec3 side = new Vec3(-dir.z, 0, dir.x);
        sound(level, c, SoundEvents.IRON_DOOR_OPEN, 5f, .4f);
        for (int t = 1; t <= 46; t += 3) {
            double gap = t < 22 ? 9 : 9 * (1 - (t - 22) / 24.0);
            later(level, this, t, () -> {
                for (int s : new int[] {-1, 1})
                    for (double y = .3; y < 5; y += 1.5) {
                        Vec3 wall = c.add(side.scale(s * gap)).add(0, y, 0);
                        line(level, wall.subtract(dir.scale(11)), wall.add(dir.scale(11)), y > 4 ? GOLD : LAPIS, 1.6);
                    }
                lane(level, c.subtract(dir.scale(11)), dir, 22, 1.4, WARN);
            });
        }
        later(level, this, 31, () -> swingForAttack(InteractionHand.MAIN_HAND));
        later(level, this, 46, () -> {
            sound(level, c, SoundEvents.IRON_DOOR_CLOSE, 5f, .35f);
            sound(level, c, SoundEvents.ANVIL_LAND, 3f, .5f);
            for (double d = -11; d <= 11; d += 2)
                puff(level, rubble(Blocks.LAPIS_BLOCK), c.add(dir.scale(d)).add(0, 1.5, 0), 18, .5, 1.4, .5, .15);
            area(level, c, 14, p -> {
                if (inLane(p.position(), c.subtract(dir.scale(11)), dir, 22, 9.5)) hit(level, this, p, 9);
            });
        });
    }

    /** Bull Rush: it lowers its horns down a lane and charges it. */
    private void bullRush(ServerLevel level) {
        brace(24);
        Vec3 dir = forward(this), from = position();
        sound(level, from, SoundEvents.RAVAGER_ROAR, 5f, .45f);
        warn(level, this, 24, () -> lane(level, from, dir, 50, 9, WARN));
        later(level, this, 24, () -> rush(dir.scale(.66), 40));
        var struck = new HashSet<UUID>();
        for (int t = 26; t <= 64; t += 3)
            later(level, this, t, () -> {
                puff(level, STONE, position().add(0, .5, 0), 40, 7, .4, 9, .15);
                area(level, position().add(dir.scale(10)), 11.5, p -> {
                    if (struck.add(p.getUUID()) && hit(level, this, p, 9.6f))
                        shove(p, dir.scale(1.1).add(0, .7, 0));
                });
            });
    }

    /** Garden Burst: every terrace fills with petals, then the vines whip and throw its visitors off. */
    private void gardenBurst(ServerLevel level) {
        warn(level, this, 28, () -> {
            ring(level, at(0, 34.3, 6), 9, WARN);
            puff(level, ParticleTypes.CHERRY_LEAVES, at(0, 38, 6), 40, 7, 3, 8, .02);
        });
        later(level, this, 15, () -> swingForAttack(InteractionHand.OFF_HAND));
        later(level, this, 30, () -> {
            sound(level, at(0, 36, 5), SoundEvents.AZALEA_LEAVES_BREAK, 6f, .4f);
            puff(level, rubble(Blocks.AZALEA_LEAVES), at(0, 37, 5), 160, 8, 3, 9, .25);
            buck(level, this, 4.8f);
        });
    }
}
