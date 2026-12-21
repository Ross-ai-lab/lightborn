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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Naglfar, world boss (2026-12-22), from Norse myth: the ship built of dead men's nails that sails at the world's end.
 * A 60-block ghost longship that crawls over the land on ten great oars, its dragon prow alight with soul fire. Its
 * deck (17 up) and crow's nest (45 up) can be boarded, and the ground under its keel is open.
 */
public final class Naglfar extends Colossus {
    static final float WIDTH = 34, HEIGHT = 40, TURN = .70f;
    private static final ParticleOptions SOUL = dust(0x5FF0E4), WARN = dust(0xFF5A48), PALE = dust(0xE6E2CC);
    private static final ParticleOptions FIRE = ParticleTypes.SOUL_FIRE_FLAME, WOOD = rubble(Blocks.DARK_OAK_PLANKS);

    private static final float[][] SHAPE = shapeOf();

    private static float[][] shapeOf() {
        var parts = new ArrayList<float[]>();
        WorldBossBodies.tileRect(parts, -7, 7, -14, 14, 9, 17.2f); // midships and its deck
        WorldBossBodies.tileRect(parts, -5.5f, 5.5f, -23, -14, 10, 18.2f);
        WorldBossBodies.tileRect(parts, -5.5f, 5.5f, 14, 23, 10, 18.2f);
        WorldBossBodies.tileRect(parts, -3, 3, -30, -23, 12, 20.2f);
        WorldBossBodies.tileRect(parts, -3, 3, 23, 30, 12, 20.2f);
        parts.add(new float[] {0, 0, 17.2f, 56, 2}); // the mast
        WorldBossBodies.tileRect(parts, -3, 3, -3, 3, 44, 45);
        return parts.toArray(float[][]::new);
    }

    public Naglfar(EntityType<? extends Monster> type, Level level) {
        super(type, level, false, new Gait(TURN, 14, 16, 24, 40));
    }

    public static AttributeSupplier.Builder attributes() {
        return attributes(false, .085);
    }

    @Override
    protected float[][] shape() {
        return SHAPE;
    }

    @Override
    protected void stepSound(ServerLevel level, Vec3 at) {
        sound(level, at.add(0, 12, 0), SoundEvents.WOOD_BREAK, 3.2f, .4f);
        sound(level, at.add(0, 16, 0), SoundEvents.SOUL_ESCAPE.value(), 4f, .5f);
    }

    @Override
    protected void farewell(ServerLevel level) {
        puff(level, FIRE, position().add(0, 18, 0), 260, 7, 10, 24, .06);
        puff(level, ParticleTypes.CLOUD, position().add(0, 10, 0), 160, 10, 5, 26, .05);
        sound(level, position(), SoundEvents.RAID_HORN.value(), 6f, .4f);
    }

    @Override
    protected void ambient() {
        if (tickCount % 2 != 0) return;
        var rng = getRandom();
        Vec3 mist = at((rng.nextDouble() - .5) * 18, 6 + rng.nextDouble() * 4, (rng.nextDouble() - .5) * 56);
        level().addParticle(ParticleTypes.CLOUD, mist.x, mist.y, mist.z, 0, -.02, 0);
        Vec3 lamp = at(0, rng.nextBoolean() ? 37 : 31, rng.nextBoolean() ? -34 : 32);
        level().addParticle(FIRE, lamp.x, lamp.y, lamp.z, 0, .04, 0);
    }

    @Override
    protected void move(int move, ServerLevel level, ServerPlayer target) {
        switch (move) {
            case 0 -> ram(level);
            case 1 -> ghostVolley(level, target);
            case 2 -> oarSweep(level);
            case 3 -> prowBreath(level);
            case 4 -> anchor(level, target);
            case 5 -> slam(level, this, 14, 30, new Look(WARN, WOOD, SoundEvents.WOOD_BREAK, .35f), 9.6f);
            case 6 ->
                lance(
                        level,
                        this,
                        target.position(),
                        new Look(WARN, FIRE, SoundEvents.TRIDENT_THUNDER.value(), .7f),
                        6);
            default -> broadsideRoll(level);
        }
    }

    /** Ram: a lane down its bow, then it surges the length of it. */
    private void ram(ServerLevel level) {
        brace(20);
        Vec3 dir = forward(this), from = position();
        sound(level, from, SoundEvents.RAID_HORN.value(), 5f, .55f);
        warn(level, this, 20, () -> lane(level, from, dir, 56, 8, WARN));
        later(level, this, 20, () -> rush(dir.scale(.6), 46));
        var struck = new HashSet<UUID>();
        for (int t = 22; t <= 66; t += 3)
            later(level, this, t, () -> {
                Vec3 bow = at(0, 1, -26);
                puff(level, SOUL, bow, 24, 5, 1.5, 5, 0);
                for (int k = 0; k < 3; k++)
                    area(level, position().add(dir.scale(k * 13)), 9.5, p -> {
                        if (!struck.contains(p.getUUID()) && hit(level, this, p, 9.6f)) {
                            struck.add(p.getUUID());
                            Vec3 side = new Vec3(-dir.z, 0, dir.x);
                            boolean left =
                                    flat(p.position().subtract(position())).dot(side) > 0;
                            shove(p, side.scale(left ? 1.2 : -1.2).add(0, .5, 0));
                        }
                    });
            });
    }

    /** Ghost Volley: three bands lie across you, near, on and beyond; dead archers rain on each in turn. */
    private void ghostVolley(ServerLevel level, ServerPlayer target) {
        brace(30);
        Vec3 dir = toward(this, target.position()), side = new Vec3(-dir.z, 0, dir.x), mid = target.position();
        for (int k = 0; k < 3; k++) {
            Vec3 band = ground(level, mid.add(dir.scale((k - 1) * 8))).subtract(side.scale(16));
            int fuse = 24 + k * 14;
            warn(level, this, fuse, () -> lane(level, band, side, 32, 3.6, SOUL));
            later(
                    level,
                    this,
                    fuse - 8,
                    () -> sound(level, band.add(side.scale(16)), SoundEvents.ARROW_SHOOT, 4f, .5f));
            for (int t = 0; t < 7; t++) {
                double up = (6 - t) * 3.2;
                later(level, this, fuse - 6 + t, () -> {
                    for (int i = 1; i < 32; i += 2) {
                        Vec3 q = band.add(side.scale(i))
                                .add(dir.scale((i * 7 % 5) - 2))
                                .add(0, up, 0);
                        puff(level, FIRE, q, 1, 0, .5, 0, 0);
                        puff(level, PALE, q.add(0, .8, 0), 1, 0, .4, 0, 0);
                    }
                });
            }
            later(level, this, fuse, () -> {
                sound(level, band.add(side.scale(16)), SoundEvents.ARROW_HIT, 4f, .6f);
                area(level, band.add(side.scale(16)), 19, p -> {
                    if (inLane(p.position(), band, side, 32, 3.8) && hit(level, this, p, 6))
                        p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 50, 1, false, true), this);
                });
            });
        }
    }

    /** Oar Sweep: a wide half-disc off each flank; the oars rake both, so stand off its bow or its stern. */
    private void oarSweep(ServerLevel level) {
        brace(38);
        Vec3 c = position();
        double ahead = angle(forward(this)), half = 1.05;
        sound(level, c, SoundEvents.WOOD_BREAK, 4f, .5f);
        warn(level, this, 32, () -> {
            for (int s : new int[] {-1, 1}) {
                cone(level, c, ahead + s * Math.PI / 2, half, 27, WARN);
                arc(level, c, 17, ahead + s * Math.PI / 2, half, WARN);
            }
        });
        later(level, this, 17, () -> swingForAttack(InteractionHand.OFF_HAND));
        later(level, this, 32, () -> {
            sound(level, c, SoundEvents.PLAYER_ATTACK_SWEEP, 5f, .4f);
            for (int s : new int[] {-1, 1})
                for (double r = 9; r <= 27; r += 3)
                    arc(level, c.add(0, .6, 0), r, ahead + s * Math.PI / 2, half, r % 2 == 0 ? WOOD : SOUL);
            area(level, c, 28, p -> {
                double a = angle(flat(p.position().subtract(c)));
                for (int s : new int[] {-1, 1})
                    if (apart(a, ahead + s * Math.PI / 2) < half && hit(level, this, p, 8.4f))
                        shove(p, dir(a).scale(1.1).add(0, .4, 0));
            });
        });
    }

    /** Dragon Prow: the figurehead breathes a narrow cone of soul fire that sweeps from one bow to the other. */
    private void prowBreath(ServerLevel level) {
        brace(76);
        Vec3 c = position();
        double ahead = angle(forward(this));
        int way = level.getRandom().nextBoolean() ? 1 : -1;
        sound(level, at(0, 34, -34), SoundEvents.ENDER_DRAGON_GROWL, 5f, .6f);
        warn(level, this, 20, () -> {
            cone(level, c, ahead, .95, 44, SOUL);
            cone(level, c, ahead - way * .75, .2, 44, WARN);
        });
        for (int t = 20; t <= 72; t += 2) {
            double mid = ahead + way * (-.75 + 1.5 * (t - 20) / 52.0);
            int tick = t;
            later(level, this, t, () -> {
                Vec3 mouth = at(0, 34, -35);
                for (double d = 14; d <= 44; d += 3) {
                    Vec3 q = c.add(dir(mid).scale(d));
                    puff(level, FIRE, q.add(0, 1, 0), 7, d * .05, .7, d * .05, .03);
                }
                line(level, mouth, c.add(dir(mid).scale(24)).add(0, 1, 0), FIRE, 2);
                if (tick % 10 == 0) {
                    sound(level, mouth, SoundEvents.FIRECHARGE_USE, 3f, .5f);
                    area(level, c, 46, p -> {
                        if (inCone(p.position(), c, mid, .24, 45) && hit(level, this, p, 2.6f))
                            p.addEffect(new MobEffectInstance(MobEffects.WITHER, 50, 0, false, true), this);
                    });
                }
            });
        }
    }

    /** Anchor Drop: an anchor crashes onto your circle, then its chain hauls whoever is near it toward the hull. */
    private void anchor(ServerLevel level, ServerPlayer target) {
        brace(80);
        Vec3 at = ground(level, target.position());
        sound(level, position(), SoundEvents.CHAIN_PLACE, 5f, .4f);
        fall(
                level,
                this,
                at,
                4.5,
                32,
                new Look(WARN, rubble(Blocks.IRON_BLOCK), SoundEvents.ANVIL_LAND, .4f),
                8.4f,
                null);
        later(level, this, 18, () -> swingForAttack(InteractionHand.MAIN_HAND));
        for (int t = 34; t < 76; t += 2) {
            int tick = t;
            later(level, this, t, () -> {
                line(level, at.add(0, .6, 0), at(0, 16, -20), PALE, 1.6);
                if (tick % 8 == 2) {
                    ring(level, at, 7, SOUL);
                    sound(level, at, SoundEvents.CHAIN_STEP, 3f, .6f);
                }
                Vec3 pull = flat(position().subtract(at));
                pull = pull.lengthSqr() < 1 ? Vec3.ZERO : pull.normalize();
                Vec3 haul = pull.scale(.16);
                area(level, at, 7, p -> shove(p, haul));
            });
        }
    }

    /** Broadside Roll: the deck lights along both rails, then the whole ship rolls and tips its boarders out. */
    private void broadsideRoll(ServerLevel level) {
        warn(level, this, 28, () -> {
            line(level, at(-6.5, 18.6, -14), at(-6.5, 18.6, 14), WARN, 1.2);
            line(level, at(6.5, 18.6, -14), at(6.5, 18.6, 14), WARN, 1.2);
        });
        later(level, this, 14, () -> swingForAttack(InteractionHand.OFF_HAND));
        later(level, this, 30, () -> {
            sound(level, position().add(0, 18, 0), SoundEvents.WOOD_BREAK, 5f, .3f);
            puff(level, SOUL, position().add(0, 19, 0), 90, 6, 1, 13, 0);
            buck(level, this, 4.8f);
        });
    }
}
