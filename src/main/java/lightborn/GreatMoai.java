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
 * The Great Moai, world boss (2026-12-22), from the tradition of Rapa Nui (Easter Island), where the statues are said
 * to have walked to their platforms: a 69-block stone figure that walks by rocking from one great foot to the other,
 * with coral eyes and a red stone topknot. Its shoulders (34 up) and topknot (67 up) can be stood on, and there is an
 * open vault between its feet.
 */
public final class GreatMoai extends Colossus {
    static final float WIDTH = 34, HEIGHT = 44, TURN = .68f;
    private static final ParticleOptions WARN = dust(0xFF7A3C), CORAL = dust(0xFFF4DC), SEA = dust(0x54D8E8);
    private static final ParticleOptions TUFF = rubble(Blocks.TUFF), SCORIA = rubble(Blocks.NETHERRACK);

    private static final float[][] SHAPE = shapeOf();

    private static float[][] shapeOf() {
        var parts = new ArrayList<float[]>();
        WorldBossBodies.tileRect(parts, -13, -4, -7, 7, 0, 12);
        WorldBossBodies.tileRect(parts, 4, 13, -7, 7, 0, 12);
        WorldBossBodies.tileRect(parts, -14, 14, -9, 9, 12, 15);
        WorldBossBodies.tileRect(parts, -12, 12, -7, 7, 15, 34);
        WorldBossBodies.tileRect(parts, -8.5f, 8.5f, -8, 7, 34, 59);
        WorldBossBodies.tileRect(parts, -7.5f, 7.5f, -7, 7, 59, 67);
        parts.add(new float[] {0, 0, 67, 69.5f, 7});
        return parts.toArray(float[][]::new);
    }

    public GreatMoai(EntityType<? extends Monster> type, Level level) {
        super(type, level, false, new Gait(TURN, 14, 17, 26, 34));
    }

    public static AttributeSupplier.Builder attributes() {
        return attributes(false, .078);
    }

    @Override
    protected float[][] shape() {
        return SHAPE;
    }

    @Override
    protected void stepSound(ServerLevel level, Vec3 at) {
        sound(level, at, SoundEvents.DEEPSLATE_BREAK, 4f, .35f);
        sound(level, at, SoundEvents.GENERIC_EXPLODE.value(), 1.6f, .45f);
        puff(level, TUFF, at(tickCount % 2 == 0 ? 8 : -8, .4, 0), 40, 4, .3, 6, .1);
    }

    @Override
    protected void farewell(ServerLevel level) {
        puff(level, TUFF, position().add(0, 24, 0), 400, 9, 22, 7, .1);
        puff(level, ParticleTypes.CLOUD, position().add(0, 4, 0), 140, 14, 2, 14, .06);
        sound(level, position(), horn(6), 6f, .5f);
    }

    @Override
    protected void ambient() {
        if (tickCount % 5 != 0) return;
        Vec3 eye = at(getRandom().nextBoolean() ? -4.4 : 4.4, 52, -9.5);
        level().addParticle(ParticleTypes.GLOW, eye.x, eye.y, eye.z, 0, -.03, 0);
    }

    @Override
    protected void move(int move, ServerLevel level, ServerPlayer target) {
        switch (move) {
            case 0 -> timber(level);
            case 1 -> topknotToss(level, target);
            case 2 -> walkingQuake(level);
            case 3 -> coralGaze(level, target);
            case 4 -> ahuFall(level, target);
            case 5 -> slam(level, this, 14, 32, new Look(WARN, TUFF, SoundEvents.GENERIC_EXPLODE.value(), .5f), 9.6f);
            case 6 ->
                lance(
                        level,
                        this,
                        target.position(),
                        new Look(WARN, rubble(Blocks.OBSIDIAN), SoundEvents.DEEPSLATE_BREAK, .4f),
                        6);
            default -> shudder(level);
        }
    }

    /** Timber: its whole outline is drawn on the ground before it, then it falls flat onto it and rocks back up. */
    private void timber(ServerLevel level) {
        brace(78);
        Vec3 dir = forward(this), from = position().add(dir.scale(8));
        sound(level, position(), SoundEvents.DEEPSLATE_BREAK, 5f, .3f);
        warn(level, this, 38, () -> {
            lane(level, from, dir, 28, 12, WARN);
            lane(level, from.add(dir.scale(28)), dir, 26, 8, WARN);
        });
        later(level, this, 14, () -> swingForAttack(InteractionHand.OFF_HAND));
        later(level, this, 38, () -> {
            Vec3 middle = from.add(dir.scale(27));
            sound(level, middle, SoundEvents.GENERIC_EXPLODE.value(), 6f, .4f);
            sound(level, middle, SoundEvents.ANVIL_LAND, 4f, .3f);
            for (double d = 2; d < 54; d += 4) {
                double half = d < 28 ? 11 : 7;
                puff(level, TUFF, from.add(dir.scale(d)).add(0, .6, 0), 34, half * .5, .5, half * .5, .2);
                puff(level, ParticleTypes.CLOUD, from.add(dir.scale(d)).add(0, .6, 0), 8, half * .6, .4, half * .6, .1);
            }
            area(level, middle, 32, p -> {
                boolean under = inLane(p.position(), from, dir, 28, 12.2)
                        || inLane(p.position(), from.add(dir.scale(28)), dir, 26, 8.2);
                if (under && hit(level, this, p, 9.6f)) shove(p, new Vec3(0, .8, 0));
            });
        });
    }

    /** Topknot Toss: the red stone hat spins out along a lane, hangs, and spins back down it. */
    private void topknotToss(ServerLevel level, ServerPlayer target) {
        brace(80);
        Vec3 dir = toward(this, target.position()), c = position();
        double length = 40;
        sound(level, c.add(0, 60, 0), horn(6), 5f, .7f);
        warn(level, this, 24, () -> lane(level, c.add(dir.scale(8)), dir, length - 4, 4, WARN));
        later(level, this, 10, () -> swingForAttack(InteractionHand.MAIN_HAND));
        var hat = SpellKit.effectItem(level, at(0, 63, 0), Items.NETHERRACK, "moai_topknot");
        if (hat != null) SpellKit.poseItem(hat, new Quaternionf(), 0, 0, 0);
        var out = new HashSet<UUID>();
        var back = new HashSet<UUID>();
        for (int t = 24; t <= 76; t++) {
            int tick = t;
            later(level, this, t, () -> {
                double k = (tick - 24) / 52.0, along = Math.sin(k * Math.PI);
                Vec3 q = c.add(dir.scale(8 + along * length));
                double high = Math.max(1.6, 40 * Math.pow(1 - Math.min(1, along * 1.7), 2));
                Vec3 g = ground(level, q).add(0, high, 0);
                if (hat != null && !hat.isRemoved()) {
                    hat.setPos(g.x, g.y + 1, g.z);
                    SpellKit.poseItem(hat, new Quaternionf().rotationY(tick * .55f), 7.5f, 7.5f, 7.5f);
                }
                puff(level, SCORIA, g, 10, 2.6, .6, 2.6, .05);
                if (tick % 5 == 0) sound(level, g, SoundEvents.GRINDSTONE_USE, 2.5f, .5f);
                if (high > 4) return;
                area(level, g.subtract(0, 1.6, 0), 4.4, p -> {
                    var struck = k < .5 ? out : back;
                    if (struck.add(p.getUUID()) && hit(level, this, p, 8.4f)) shove(p, dir.scale(k < .5 ? .9 : -.9));
                });
            });
        }
        if (hat != null) SpellKit.dropLater(hat, 78);
    }

    /** Walking Quake: it stamps left, right, left, and each foot sends half a ring out on its own side only. */
    private void walkingQuake(ServerLevel level) {
        brace(84);
        Vec3 c = position();
        double ahead = angle(forward(this));
        for (int k = 0; k < 3; k++) {
            int side = k % 2 == 0 ? 1 : -1, beat = 18 + k * 20;
            double mid = ahead + side * Math.PI / 2;
            warn(level, this, beat, () -> arc(level, c, 11, mid, Math.PI / 2, WARN));
            later(level, this, Math.max(1, beat - 14), () -> swingForAttack(InteractionHand.MAIN_HAND));
            later(level, this, beat, () -> {
                sound(level, c, SoundEvents.GENERIC_EXPLODE.value(), 4f, .5f);
                puff(level, TUFF, c.add(dir(mid).scale(9)), 60, 4, .5, 4, .2);
            });
            roll(level, this, c, 11, 38, beat, 24, mid, Math.PI / 2, k % 2 == 0 ? WARN : CORAL, 5.4f);
        }
    }

    /** Coral Gaze: two pale beams meet on the ground and crawl after you, slower than a sprint, setting feet to stone. */
    private void coralGaze(ServerLevel level, ServerPlayer target) {
        brace(96);
        Vec3[] spot = {ground(level, position().add(forward(this).scale(18)))};
        sound(level, at(0, 52, -9), SoundEvents.BEACON_POWER_SELECT, 5f, .5f);
        for (int t = 1; t <= 92; t++) {
            int tick = t;
            later(level, this, t, () -> {
                Vec3 to = flat(target.position().subtract(spot[0]));
                double pace = tick < 20 ? .25 : .23;
                if (to.length() > pace)
                    spot[0] = ground(level, spot[0].add(to.normalize().scale(pace)));
                if (tick % 3 == 0) {
                    line(level, at(-4.4, 52, -10), spot[0], SEA, 2.4);
                    line(level, at(4.4, 52, -10), spot[0], SEA, 2.4);
                    ring(level, spot[0], 3.2, tick < 20 ? WARN : SEA);
                }
                if (tick >= 20 && tick % 10 == 0)
                    area(level, spot[0], 3.4, p -> {
                        if (hit(level, this, p, 3)) {
                            p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 2, false, true), this);
                            sound(level, p.position(), SoundEvents.STONE_PLACE, 1.5f, .6f);
                        }
                    });
            });
        }
    }

    /** Ahu Fall: eight platform stones come down in a ring round you, then one last block in the middle. */
    private void ahuFall(ServerLevel level, ServerPlayer target) {
        brace(40);
        later(level, this, 12, () -> swingForAttack(InteractionHand.MAIN_HAND));
        var look = new Look(WARN, TUFF, SoundEvents.DEEPSLATE_BREAK, .5f);
        Vec3 c = target.position();
        for (int i = 0; i < 8; i++)
            fall(level, this, ground(level, c.add(dir(i * Math.PI / 4).scale(8))), 3.4, 26 + i * 3, look, 6, null);
        fall(level, this, ground(level, c), 4.6, 62, look, 8.4f, null);
    }

    /** Shudder: dust jumps off its shoulders and hat, then the whole statue shakes itself. */
    private void shudder(ServerLevel level) {
        warn(level, this, 28, () -> {
            ring(level, at(0, 34.2, 0), 11, WARN);
            ring(level, at(0, 67.2, 0), 7, WARN);
            puff(level, TUFF, at(0, 35, 0), 24, 9, .4, 5, .05);
        });
        later(level, this, 12, () -> swingForAttack(InteractionHand.MAIN_HAND));
        later(level, this, 30, () -> {
            sound(level, at(0, 40, 0), SoundEvents.DEEPSLATE_BREAK, 5f, .3f);
            puff(level, TUFF, at(0, 40, 0), 160, 10, 14, 7, .2);
            buck(level, this, 4.8f);
        });
    }
}
