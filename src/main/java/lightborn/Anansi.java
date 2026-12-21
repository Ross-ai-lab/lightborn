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
 * Anansi, Cosmic boss (2026-12-22), from the Akan stories of Ghana: the spider who climbed to the sky god on a thread
 * and won every story in the world, kept in a golden box. A web spans the whole sky over him ({@code MythSkyViews})
 * and its threads come down to the 72-block spider below, black and gold, a gilded mask for a face and the story box
 * on his back (69 up). His back can be walked, and he stands high enough to pass beneath.
 */
public final class Anansi extends Colossus {
    static final float WIDTH = 44, HEIGHT = 62, TURN = .62f;
    private static final ParticleOptions WARN = dust(0xFF8A3C), SILK = dust(0xF4F0FF), GOLD = dust(0xFFD24A);
    private static final ParticleOptions STORY = dust(0xFF6FB8), HORNET = dust(0xFFC21E), WEB = rubble(Blocks.COBWEB);

    /** Each leg's splay about the body, radians from straight out to the side, front pair first. */
    static final float[] SPLAY = {.85f, .3f, -.25f, -.8f};

    private static final float[][] SHAPE = shapeOf();

    private static float[][] shapeOf() {
        var parts = new ArrayList<float[]>();
        WorldBossBodies.tileRect(parts, -11, 11, -20, 0, 32, 48);
        WorldBossBodies.tileRect(parts, -16, 16, 4, 38, 32, 56);
        WorldBossBodies.tileRect(parts, -12, 12, 8, 34, 56, 61);
        parts.add(new float[] {0, 20, 61, 69, 11}); // the story box
        WorldBossBodies.tileRect(parts, -8, 8, -31, -20, 30, 45);
        for (int i = 0; i < 4; i++)
            for (int s : new int[] {-1, 1}) {
                float x = s * (10 + 37 * (float) Math.cos(SPLAY[i])), z = -16 + 6 * i - 37 * (float) Math.sin(SPLAY[i]);
                parts.add(new float[] {x, z, 0, 22, 4});
            }
        return parts.toArray(float[][]::new);
    }

    public Anansi(EntityType<? extends Monster> type, Level level) {
        super(type, level, true, new Gait(TURN, 18, 20, 28, 26));
    }

    public static AttributeSupplier.Builder attributes() {
        return attributes(true, .082);
    }

    @Override
    protected float[][] shape() {
        return SHAPE;
    }

    @Override
    protected void stepSound(ServerLevel level, Vec3 at) {
        sound(level, at, SoundEvents.SPIDER_STEP, 6f, .35f);
        sound(level, at.add(0, 40, 0), SoundEvents.NOTE_BLOCK_XYLOPHONE.value(), 6f, .5f + (tickCount % 5) * .1f);
    }

    @Override
    protected void farewell(ServerLevel level) {
        for (int i = 0; i < 6; i++)
            line(
                    level,
                    at(0, 60, 10),
                    position().add(dir(i * Math.PI / 3).scale(24)).add(0, 130, 0),
                    SILK,
                    2.5);
        puff(level, GOLD, position().add(0, 44, 0), 320, 16, 14, 22, 0);
        sound(level, position(), SoundEvents.PLAYER_LEVELUP, 8f, .4f);
    }

    @Override
    protected void ambient() {
        if (tickCount % 2 != 0) return;
        var rng = getRandom();
        Vec3 box = at((rng.nextDouble() - .5) * 11, 70 + rng.nextDouble() * 3, 20 + (rng.nextDouble() - .5) * 9);
        level().addAlwaysVisibleParticle(ParticleTypes.END_ROD, true, box.x, box.y, box.z, 0, .09, 0);
    }

    @Override
    protected void move(int move, ServerLevel level, ServerPlayer target) {
        switch (move) {
            case 0 -> trippingThreads(level, target);
            case 1 -> skyWebFall(level, target);
            case 2 -> eightSteps(level, target);
            case 3 -> openTheBox(level, target);
            case 4 -> cocoon(level, target);
            case 5 -> slam(level, this, 18, 34, new Look(WARN, WEB, SoundEvents.SPIDER_DEATH, .35f), 12);
            case 6 ->
                lance(level, this, target.position(), new Look(WARN, SILK, SoundEvents.TRIDENT_THROW.value(), .4f), 8);
            default -> silkSnap(level);
        }
    }

    /** Tripping Threads: six long threads cross at your feet, pulled tight one after another; stand in a gap. */
    private void trippingThreads(ServerLevel level, ServerPlayer target) {
        brace(66);
        Vec3 c = target.position();
        double turn = level.getRandom().nextDouble() * Math.PI;
        for (int k = 0; k < 6; k++) {
            double a = turn + k * Math.PI / 6;
            Vec3 off = dir(a + Math.PI / 2).scale(k % 2 == 0 ? 2.5 : -2.5);
            Vec3 from = c.add(off).subtract(dir(a).scale(22)), to = c.add(off).add(dir(a).scale(22));
            int snap = 26 + k * 6;
            warn(level, this, snap, () -> line(level, from.add(0, .3, 0), to.add(0, .3, 0), SILK, 1.1));
            later(level, this, snap, () -> {
                sound(level, c, SoundEvents.CROSSBOW_SHOOT, 3.5f, .5f);
                line(level, from.add(0, 1.2, 0), to.add(0, 1.2, 0), GOLD, .7);
                area(level, c, 25, p -> {
                    if (inLane(p.position(), from, dir(a), 44, 1.5)) hit(level, this, p, 6.5f);
                });
            });
        }
        later(level, this, 10, () -> swingForAttack(InteractionHand.MAIN_HAND));
    }

    /** Sky Web: a whole web floats down out of the sky; its strands bite and the holes between them are safe. */
    private void skyWebFall(ServerLevel level, ServerPlayer target) {
        brace(50);
        Vec3 c = ground(level, target.position());
        double turn = level.getRandom().nextDouble() * Math.PI;
        int fuse = 46;
        sound(level, c.add(0, 20, 0), SoundEvents.AMETHYST_BLOCK_RESONATE, 6f, .5f);
        for (int t = 1; t <= fuse; t += 3) {
            double high = 30 * (1 - t / (double) fuse);
            later(level, this, t, () -> {
                web(level, c.add(0, .1, 0), turn, WARN);
                if (high > 2) web(level, c.add(0, high, 0), turn, SILK);
            });
        }
        later(level, this, fuse, () -> {
            web(level, c.add(0, .6, 0), turn, GOLD);
            sound(level, c, SoundEvents.COBWEB_PLACE, 6f, .4f);
            sound(level, c, SoundEvents.PLAYER_ATTACK_SWEEP, 5f, .4f);
            area(level, c, 23, p -> {
                Vec3 rel = flat(p.position().subtract(c));
                double r = rel.length(), a = angle(rel);
                boolean strand = false;
                for (int ringAt = 7; ringAt <= 21; ringAt += 7) strand |= Math.abs(r - ringAt) < 1.2;
                for (int s = 0; s < 8; s++)
                    strand |= r * Math.sin(Math.min(1.5, apart(a, turn + s * Math.PI / 4))) < 1.1;
                if (strand && hit(level, this, p, 10))
                    p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 50, 3, false, true), this);
            });
        });
    }

    private static void web(ServerLevel level, Vec3 c, double turn, ParticleOptions p) {
        for (int s = 0; s < 8; s++)
            line(level, c, c.add(dir(turn + s * Math.PI / 4).scale(21)), p, 1.8);
        for (int r = 7; r <= 21; r += 7) ring(level, c, r, p);
    }

    /** Eight Steps: his legs come down one after another, each where you were standing a moment before. */
    private void eightSteps(ServerLevel level, ServerPlayer target) {
        brace(104);
        var look = new Look(WARN, rubble(Blocks.GOLD_BLOCK), SoundEvents.SPIDER_HURT, .4f);
        for (int k = 0; k < 8; k++) {
            int start = 1 + k * 10;
            later(level, this, start, () -> {
                if (target.isAlive() && target.level() == level)
                    fall(level, this, ground(level, target.position()), 3.4, 19, look, 8, null);
            });
            if (k % 3 == 0) later(level, this, start + 4, () -> swingForAttack(InteractionHand.MAIN_HAND));
        }
    }

    /** Open the Box: the lid lifts and one story gets out: the python, the leopard or the hornets he once tricked. */
    private void openTheBox(ServerLevel level, ServerPlayer target) {
        brace(84);
        swingForAttack(InteractionHand.OFF_HAND);
        sound(level, at(0, 70, 20), SoundEvents.CHEST_OPEN, 6f, .5f);
        puff(level, STORY, at(0, 73, 20), 60, 3, 3, 3, 0);
        Vec3 c = target.position();
        switch (level.getRandom().nextInt(3)) {
            case 0 -> python(level, c);
            case 1 -> leopard(level, c);
            default -> hornets(level, target);
        }
    }

    /** The python draws a ring round you and tightens it to nothing; get out through its head before it closes. */
    private void python(ServerLevel level, Vec3 c) {
        double head = level.getRandom().nextDouble() * Math.PI * 2;
        var struck = new HashSet<UUID>();
        for (int t = 14; t <= 74; t++) {
            int tick = t;
            later(level, this, t, () -> {
                double r = Math.max(1.5, 12 - 10.5 * Math.max(0, tick - 26) / 48.0), gap = head + tick * .05;
                if (tick % 2 == 0) {
                    arc(level, c, r, gap + Math.PI, Math.PI - .45, dust(0x7BC142));
                    arc(level, c.add(0, .9, 0), r, gap + Math.PI, Math.PI - .5, dust(0x4C7F2A));
                    puff(level, GOLD, c.add(dir(gap - .45).scale(r)).add(0, 1, 0), 6, .4, .4, .4, 0);
                }
                if (tick >= 26)
                    area(level, c, 14, p -> {
                        Vec3 rel = flat(p.position().subtract(c));
                        if (Math.abs(rel.length() - r) > 1 || apart(angle(rel), gap) < .45) return;
                        if (struck.add(p.getUUID())) hit(level, this, p, 9);
                    });
            });
        }
    }

    /** The leopard leaps across you three times, each leap a lane from a new side. */
    private void leopard(ServerLevel level, Vec3 c) {
        double first = level.getRandom().nextDouble() * Math.PI * 2;
        for (int k = 0; k < 3; k++) {
            double a = first + k * 2.1;
            Vec3 from = c.subtract(dir(a).scale(15));
            int beat = 28 + k * 17;
            for (int t = 14 + k * 12; t < beat; t += 4)
                later(level, this, t, () -> lane(level, from, dir(a), 30, 3, WARN));
            for (int t = 0; t < 6; t++) {
                double along = t * 6;
                later(
                        level,
                        this,
                        beat - 3 + t,
                        () -> puff(
                                level,
                                dust(0xF0A83C),
                                from.add(dir(a).scale(along)).add(0, 1.6, 0),
                                40,
                                1.6,
                                .9,
                                1.6,
                                0));
            }
            later(level, this, beat, () -> {
                sound(level, c, SoundEvents.OCELOT_HURT, 5f, .5f);
                area(level, c, 18, p -> {
                    if (inLane(p.position(), from, dir(a), 30, 3.2) && hit(level, this, p, 8))
                        shove(p, dir(a).scale(.9));
                });
            });
        }
    }

    /** The hornets chase you for three seconds, a little slower than you run. */
    private void hornets(ServerLevel level, ServerPlayer target) {
        Vec3[] swarm = {
            target.position().add(dir(level.getRandom().nextDouble() * 6.28).scale(14))
        };
        for (int t = 14; t <= 80; t++) {
            int tick = t;
            later(level, this, t, () -> {
                Vec3 to = flat(target.position().subtract(swarm[0]));
                if (to.length() > .3)
                    swarm[0] = ground(level, swarm[0].add(to.normalize().scale(.25)));
                puff(level, HORNET, swarm[0].add(0, 1.2, 0), 16, 1.1, .7, 1.1, 0);
                puff(level, dust(0x2A2018), swarm[0].add(0, 1.2, 0), 8, 1.1, .7, 1.1, 0);
                if (tick % 4 == 0) ring(level, swarm[0], 2.6, WARN);
                if (tick % 12 == 0) sound(level, swarm[0], SoundEvents.BEE_LOOP_AGGRESSIVE, 3f, .7f);
                if (tick > 24 && tick % 8 == 0)
                    area(level, swarm[0], 2.8, p -> {
                        if (hit(level, this, p, 3)) Bosses.poison(this, p, 40);
                    });
            });
        }
    }

    /** Cocoon: silk circles you from the ground up; still inside when it shuts and you are bound where you stand. */
    private void cocoon(ServerLevel level, ServerPlayer target) {
        brace(48);
        Vec3 c = ground(level, target.position());
        for (int t = 1; t <= 34; t++) {
            double up = t * .12, a = t * .7;
            int tick = t;
            later(level, this, t, () -> {
                for (int k = 0; k < 3; k++)
                    puff(
                            level,
                            SILK,
                            c.add(dir(a + k * 2.09).scale(4.6 - tick * .06)).add(0, up, 0),
                            2,
                            .1,
                            .1,
                            .1,
                            0);
                if (tick % 4 == 0) ring(level, c, 4.6, WARN);
            });
        }
        later(level, this, 19, () -> swingForAttack(InteractionHand.MAIN_HAND));
        later(level, this, 34, () -> {
            sound(level, c, SoundEvents.COBWEB_PLACE, 5f, .4f);
            puff(level, WEB, c.add(0, 1.5, 0), 90, 1.8, 1.4, 1.8, .05);
            area(level, c, 4.8, p -> {
                if (hit(level, this, p, 7.5f))
                    p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 45, 6, false, true), this);
            });
        });
    }

    /** Silk Snap: threads tie to everyone on his back, then all snap at once. */
    private void silkSnap(ServerLevel level) {
        warn(level, this, 28, () -> {
            for (ServerPlayer p : riders(level)) line(level, p.position().add(0, 1, 0), at(0, 95, 10), SILK, 1.8);
            ring(level, at(0, 61.3, 21), 13, WARN);
        });
        later(level, this, 30, () -> {
            sound(level, at(0, 62, 20), SoundEvents.CROSSBOW_SHOOT, 6f, .4f);
            puff(level, SILK, at(0, 63, 20), 120, 10, 2, 14, 0);
            buck(level, this, 6);
        });
    }
}
