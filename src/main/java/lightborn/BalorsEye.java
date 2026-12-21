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
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * Balor's Eye, Cosmic boss (2026-12-22), from Irish myth: the Fomorian king whose one eye burned whatever it looked
 * on, and whose lid took men with hooks to lift. The eye fills the sky ({@code MythSkyViews}) and opens wider as it is
 * hurt; chained beneath it, a ring of eight standing stones (walkway 41 up) holds its smaller, fightable twin (70 up).
 * The middle of the ring is open ground.
 */
public final class BalorsEye extends Colossus {
    static final float WIDTH = 44, HEIGHT = 66, TURN = .66f;
    private static final ParticleOptions WARN = dust(0xFF5A28), EMBER = dust(0xFFB23C), SHADE = dust(0x3C5CFF);
    private static final ParticleOptions FIRE = ParticleTypes.FLAME, STONE = rubble(Blocks.DEEPSLATE);

    private static final float[][] SHAPE = shapeOf();

    private static float[][] shapeOf() {
        var parts = new ArrayList<float[]>();
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            parts.add(new float[] {(float) Math.cos(a) * 27, (float) Math.sin(a) * 27, 0, 36, 7});
            for (int s : new int[] {-1, 1}) {
                double mid = a + Math.PI / 8;
                float x = (float) (Math.cos(mid) * 25 - Math.sin(mid) * 5.2 * s);
                float z = (float) (Math.sin(mid) * 25 + Math.cos(mid) * 5.2 * s);
                parts.add(new float[] {x, z, 36, 41, 9});
            }
        }
        parts.add(new float[] {0, 0, 48, 70, 19}); // the eye
        return parts.toArray(float[][]::new);
    }

    public BalorsEye(EntityType<? extends Monster> type, Level level) {
        super(type, level, true, new Gait(TURN, 18, 20, 28, 40));
    }

    public static AttributeSupplier.Builder attributes() {
        return attributes(true, .076);
    }

    @Override
    protected float[][] shape() {
        return SHAPE;
    }

    @Override
    protected void stepSound(ServerLevel level, Vec3 at) {
        sound(level, at, SoundEvents.DEEPSLATE_BREAK, 5f, .35f);
        sound(level, at.add(0, 50, 0), SoundEvents.CHAIN_STEP, 6f, .4f);
    }

    @Override
    protected void farewell(ServerLevel level) {
        puff(level, ParticleTypes.LARGE_SMOKE, position().add(0, 40, 0), 320, 20, 22, 20, .06);
        puff(level, FIRE, position().add(0, 58, 0), 240, 9, 9, 9, .1);
        sound(level, position(), SoundEvents.BEACON_DEACTIVATE, 8f, .35f);
    }

    @Override
    protected void ambient() {
        var rng = getRandom();
        Vec3 tear = at((rng.nextDouble() - .5) * 12, 48, (rng.nextDouble() - .5) * 12);
        if (tickCount % 2 == 0)
            level().addAlwaysVisibleParticle(ParticleTypes.FALLING_LAVA, true, tear.x, tear.y, tear.z, 0, 0, 0);
        if (tickCount % 3 == 0)
            level().addAlwaysVisibleParticle(ParticleTypes.LARGE_SMOKE, true, tear.x, tear.y + 24, tear.z, 0, .07, 0);
    }

    @Override
    protected void move(int move, ServerLevel level, ServerPlayer target) {
        switch (move) {
            case 0 -> theGaze(level, target);
            case 1 -> burningTears(level, target);
            case 2 -> lidSlam(level);
            case 3 -> sweepingGlare(level);
            case 4 -> hookChains(level);
            case 5 -> slam(level, this, 18, 34, new Look(WARN, STONE, SoundEvents.GENERIC_EXPLODE.value(), .35f), 12);
            case 6 -> lance(level, this, target.position(), new Look(WARN, FIRE, SoundEvents.BLAZE_SHOOT, .4f), 8);
            default -> blindingFlash(level);
        }
    }

    /**
     * The Gaze: three standing stones heave up near you while the eye opens. When it does, everything it can see
     * burns; only the blue shadow behind each stone is safe.
     */
    private void theGaze(ServerLevel level, ServerPlayer target) {
        brace(104);
        Vec3 c = position(), away = toward(this, target.position()), side = new Vec3(-away.z, 0, away.x);
        var stones = new ArrayList<Vec3>();
        for (int k = -1; k <= 1; k++)
            stones.add(ground(level, target.position().add(side.scale(k * 9)).add(away.scale(k == 0 ? -7 : 2))));
        sound(level, at(0, 60, 0), SoundEvents.CHAIN_PLACE, 8f, .35f);
        for (Vec3 s : stones) {
            var stone = SpellKit.effectItem(level, s, Items.DEEPSLATE, "balor_menhir");
            if (stone == null) continue;
            float turn = (float) (-angle(away) + Math.PI / 2);
            for (int t = 1; t <= 14; t++) {
                float up = t / 14f;
                later(level, this, t, () -> {
                    if (!stone.isRemoved())
                        SpellKit.poseFromBase(stone, new Quaternionf().rotationY(turn), 4.2f, 7.5f * up, 1);
                });
            }
            SpellKit.dropLater(stone, 104);
            puff(level, STONE, s.add(0, .5, 0), 40, 1.6, .4, 1.6, .15);
        }
        double mid = angle(away), half = .62;
        for (int t = 1; t < 56; t += 4)
            later(level, this, t, () -> {
                cone(level, c, mid, half, 60, WARN);
                for (Vec3 s : stones) lane(level, s, toward(this, s), 8, 2.2, SHADE);
            });
        later(level, this, 40, () -> {
            swingForAttack(InteractionHand.MAIN_HAND);
            sound(level, at(0, 60, 0), SoundEvents.WARDEN_SONIC_CHARGE, 8f, .5f);
        });
        for (int t = 56; t <= 96; t += 4) {
            int tick = t;
            later(level, this, t, () -> {
                Vec3 eye = at(0, 58, -11);
                for (int k = -3; k <= 3; k++) {
                    Vec3 end = c.add(dir(mid + k * half / 3).scale(50)).add(0, .5, 0);
                    line(level, eye, end, k % 2 == 0 ? EMBER : FIRE, 3);
                }
                for (int k = 0; k < 24; k++) {
                    double a = mid + (level.getRandom().nextDouble() - .5) * 2 * half;
                    Vec3 q = c.add(dir(a).scale(14 + level.getRandom().nextDouble() * 44));
                    if (stones.stream().noneMatch(s -> shaded(q, s)))
                        puff(level, FIRE, q.add(0, .5, 0), 3, .8, .5, .8, .04);
                }
                if ((tick - 56) % 8 != 0) return;
                sound(level, eye, SoundEvents.BLAZE_BURN, 8f, .5f);
                area(level, c, 62, p -> {
                    if (!inCone(p.position(), c, mid, half, 61)) return;
                    if (stones.stream().anyMatch(s -> shaded(p.position(), s))) return;
                    if (hit(level, this, p, 4)) Bosses.ignite(this, p, 2);
                });
            });
        }
    }

    /** Whether {@code at} stands in the shadow {@code stone} casts away from the eye. */
    private boolean shaded(Vec3 at, Vec3 stone) {
        return inLane(at, stone, toward(this, stone), 8.5, 2.5);
    }

    /** Burning Tears: molten tears drip where you go, and each leaves its patch burning for three seconds. */
    private void burningTears(ServerLevel level, ServerPlayer target) {
        brace(40);
        later(level, this, 8, () -> swingForAttack(InteractionHand.MAIN_HAND));
        var look = new Look(WARN, ParticleTypes.FALLING_LAVA, SoundEvents.DRAGON_FIREBALL_EXPLODE, .6f);
        for (int k = 0; k < 6; k++) {
            int start = 1 + k * 9;
            later(level, this, start, () -> {
                if (!target.isAlive() || target.level() != level) return;
                Vec3 at = ground(level, target.position());
                fall(level, this, at, 3.6, 24, look, 8, p -> Bosses.ignite(this, p, 3));
                for (int t = 28; t <= 84; t += 4) {
                    int tick = t;
                    later(level, this, t, () -> {
                        puff(level, FIRE, at.add(0, .3, 0), 12, 1.7, .1, 1.7, .02);
                        ring(level, at, 3.4, EMBER);
                        if (tick % 12 == 4) area(level, at, 3.4, p -> hit(level, this, p, 2));
                    });
                }
            });
        }
    }

    /** Lid Slam: the lid crashes shut three times, and each crash sends a ring of embers out over the ground. */
    private void lidSlam(ServerLevel level) {
        brace(90);
        Vec3 c = position();
        for (int k = 0; k < 3; k++) {
            int beat = 22 + k * 18;
            later(level, this, beat - 16, () -> swingForAttack(InteractionHand.OFF_HAND));
            warn(level, this, beat, () -> ring(level, c, 20, WARN));
            later(level, this, beat, () -> sound(level, at(0, 58, 0), SoundEvents.ANVIL_LAND, 8f, .3f));
            roll(level, this, c, 20, 54, beat, 28, 0, Math.PI, k % 2 == 0 ? EMBER : WARN, 7.5f);
        }
    }

    /** Sweeping Glare: one beam goes right round the ring like a lighthouse; run ahead of it or let it pass over a jump. */
    private void sweepingGlare(ServerLevel level) {
        brace(120);
        Vec3 c = position();
        double start = angle(forward(this)) + Math.PI;
        int way = level.getRandom().nextBoolean() ? 1 : -1;
        sound(level, at(0, 58, 0), SoundEvents.BEACON_POWER_SELECT, 8f, .4f);
        warn(level, this, 26, () -> {
            line(level, c.add(dir(start).scale(18)), c.add(dir(start).scale(56)), WARN, 1.2);
            arc(level, c, 40, start + way * .35, .35, EMBER);
            arc(level, c, 28, start + way * .3, .3, EMBER);
        });
        var struck = new HashSet<UUID>();
        for (int t = 26; t <= 116; t++) {
            double a = start + way * Math.PI * 2 * (t - 26) / 90.0;
            int tick = t;
            later(level, this, t, () -> {
                Vec3 end = c.add(dir(a).scale(56));
                line(level, c.add(dir(a).scale(17)).add(0, .6, 0), end.add(0, .6, 0), FIRE, 1.3);
                if (tick % 3 == 0) line(level, at(0, 58, 0), end, EMBER, 3);
                area(level, c, 57, p -> {
                    Vec3 rel = flat(p.position().subtract(c));
                    if (rel.length() < 16 || !p.onGround() || !inLane(p.position(), c, dir(a), 57, 1.6)) return;
                    if (struck.add(p.getUUID()) && hit(level, this, p, 10)) Bosses.ignite(this, p, 3);
                });
            });
        }
    }

    /** Hook Chains: five hooks swing out down lanes and are dragged back in with whatever they caught. */
    private void hookChains(ServerLevel level) {
        brace(64);
        Vec3 c = position();
        double ahead = angle(forward(this));
        later(level, this, 16, () -> swingForAttack(InteractionHand.MAIN_HAND));
        for (int k = -2; k <= 2; k++) {
            Vec3 dir = dir(ahead + k * .42), from = c.add(dir.scale(18));
            warn(level, this, 32, () -> lane(level, from, dir, 32, 2.2, WARN));
            for (int t = 32; t <= 58; t += 2) {
                double out = t <= 38 ? (t - 32) / 6.0 : 1 - (t - 38) / 20.0;
                later(level, this, t, () -> {
                    Vec3 hook = from.add(dir.scale(32 * out)).add(0, 1, 0);
                    line(level, at(0, 40, 0), hook, dust(0x8A8FA0), 2.6);
                    puff(level, rubble(Blocks.IRON_BLOCK), hook, 12, .8, .4, .8, .05);
                });
            }
            later(level, this, 38, () -> {
                sound(level, from.add(dir.scale(16)), SoundEvents.CHAIN_HIT, 5f, .4f);
                area(level, from.add(dir.scale(16)), 18, p -> {
                    if (inLane(p.position(), from, dir, 33, 2.5) && hit(level, this, p, 9))
                        shove(p, dir.scale(-2.1).add(0, .45, 0));
                });
            });
        }
    }

    /** Blinding Flash: the stones under its riders glow white-hot, then the small eye flares wide. */
    private void blindingFlash(ServerLevel level) {
        warn(level, this, 28, () -> {
            ring(level, at(0, 41.3, 0), 25, WARN);
            ring(level, at(0, 70.3, 0), 9, WARN);
        });
        later(level, this, 14, () -> swingForAttack(InteractionHand.MAIN_HAND));
        later(level, this, 30, () -> {
            sound(level, at(0, 58, 0), SoundEvents.WARDEN_SONIC_BOOM, 8f, .5f);
            puff(level, FIRE, at(0, 44, 0), 160, 18, 2, 18, .2);
            for (ServerPlayer p : riders(level))
                p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0, false, true), this);
            buck(level, this, 6);
        });
    }
}
