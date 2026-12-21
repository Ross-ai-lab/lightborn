package lightborn;

import static lightborn.SpellUpgrades.Stat.AREA;
import static lightborn.SpellUpgrades.Stat.DURATION;
import static lightborn.SpellUpgrades.Stat.REACH;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * Kraken's Grasp (Summon, Mythic, 2026-12-22). A black whirlpool opens where you look, an eye turns in its depth, and
 * eight arms rise out of it: they sway, draw monsters in, and one at a time rear back and slam the nearest. At the end
 * all eight come down together and slide back under.
 */
final class KrakenGrasp extends SpellShow {
    static final int RISE = 16, HOLD = 120, SLAM_EVERY = 14, FINALE = 26, ARMS = 8, JOINTS = 5;
    private static final double[] LENGTH = {2.4, 2.1, 1.8, 1.4, 1.0}, WIDTH = {1.9, 1.55, 1.2, .85, .5};

    private final Vec3 centre;
    private final double radius, size;
    private final int hold;
    private final boolean ink, under, frenzy;
    private final Display.ItemDisplay pool, foam, eye;
    private final Display.ItemDisplay[][] arm = new Display.ItemDisplay[ARMS][JOINTS];
    /** Ticks into each arm's slam (-1 at rest), and the way it comes down. */
    private final int[] slam = new int[ARMS];

    private final double[] toward = new double[ARMS];
    private int next, quick;

    private KrakenGrasp(ServerPlayer p, Vec3 at, double dmg) {
        super(Spell.KRAKEN_GRASP, p, dmg);
        centre = at;
        size = SpellUpgrades.scale(spell, AREA, 1);
        radius = 7 * size;
        hold = SpellUpgrades.scaleInt(spell, DURATION, HOLD);
        ink = perk("Ink Cloud");
        under = perk("Dragged Under");
        frenzy = perk("Feeding Frenzy");
        pool = piece("kraken_pool", at.add(0, .06, 0));
        foam = piece("kraken_foam", at.add(0, .1, 0));
        eye = piece("kraken_eye", at);
        for (int i = 0; i < ARMS; i++) {
            slam[i] = -1;
            for (int j = 0; j < JOINTS; j++) arm[i][j] = piece(j == JOINTS - 1 ? "kraken_tip" : "kraken_arm", at);
        }
        next = RISE + 6;
    }

    static boolean cast(ServerPlayer p, double dmg) {
        Vec3 at = SpellKit.groundAim(p, SpellUpgrades.scale(Spell.KRAKEN_GRASP, REACH, 26));
        if (at == null) return false;
        var k = new KrakenGrasp(p, at, dmg);
        k.sound(at, SoundEvents.ELDER_GUARDIAN_CURSE, 1.2f, .5f);
        k.sound(at, SoundEvents.GENERIC_SPLASH, 2f, .5f);
        SpellKit.atFeet(p, dust(0x1C8C94, 1.4), ParticleTypes.SPLASH, 24);
        return true;
    }

    @Override
    boolean step() {
        int last = RISE + hold, over = last + FINALE;
        double up = age <= RISE ? spring(age / (double) RISE) : age <= last + 14 ? 1 : smooth((over - age) / 12.0);
        double wide = smooth(age / 10.0) * (age > over - 10 ? (over - age) / 10.0 : 1);
        var flat = new Quaternionf().rotationX((float) Math.PI / 2);
        put(
                pool,
                centre.add(0, .06, 0),
                new Quaternionf(flat).rotateZ(age * .11f),
                radius * 2.1 * wide,
                radius * 2.1 * wide,
                1);
        put(
                foam,
                centre.add(0, .12, 0),
                new Quaternionf(flat).rotateZ(-age * .07f),
                radius * 2.35 * wide,
                radius * 2.35 * wide,
                1);
        // The eye rises just clear of the water and looks about.
        double peek = smooth((age - 6) / 12.0) * (age > last + 8 ? Math.max(0, 1 - (age - last - 8) / 8.0) : 1);
        put(
                eye,
                centre.add(0, -1.2 + 1.7 * peek, 0),
                new Quaternionf().rotationY((float) Math.sin(age * .06) * 1.6f),
                2.6 * size * peek);
        water(wide);
        if (age > RISE && age < last) {
            if (age >= next) strike();
            if (age % 10 == 0) grip();
        }
        if (age == last)
            for (int i = 0; i < ARMS; i++) {
                slam[i] = 0;
                toward[i] = i * Math.PI * 2 / ARMS + .2;
            }
        for (int i = 0; i < ARMS; i++) pose(i, up, last);
        return age < over;
    }

    private void water(double wide) {
        if (age % 2 == 0) {
            Vec3 rim = centre.add(round(age * .37).scale(radius * wide));
            puff(ParticleTypes.SPLASH, rim.add(0, .3, 0), 8, .8, .1, .8, .1);
            puff(ParticleTypes.BUBBLE_POP, centre.add(0, .4, 0), 5, radius * .4, .1, radius * .4, .02);
        }
        if (age % 24 == 0) sound(centre, SoundEvents.GENERIC_SPLASH, .9f, .6f);
        if (ink && age % 3 == 0)
            puff(ParticleTypes.SQUID_INK, centre.add(0, .8, 0), 5, radius * .45, .3, radius * .45, .01);
    }

    /** The current draws every monster on the pool in and slows it. */
    private void grip() {
        for (var e : near(centre, radius)) {
            e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 25, 1), owner);
            if (ink) {
                e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 60, 0), owner);
                e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0), owner);
            }
            if (SpellKit.mighty(e)) continue;
            Vec3 in = centre.subtract(e.position()).multiply(1, 0, 1);
            if (in.length() > 2) SpellKit.push(e, in.normalize().scale(.22 * (1 - SpellKit.knockResist(e))));
        }
    }

    /** The free arm nearest to the nearest monster rears back over it. */
    private void strike() {
        next = age + Math.max(6, SLAM_EVERY - quick);
        var prey = monsters(centre, radius + 3);
        if (prey.isEmpty()) prey = near(centre, radius);
        if (prey.isEmpty()) return;
        Vec3 at = prey.get(level.getRandom().nextInt(Math.min(3, prey.size()))).position();
        int best = -1;
        double least = Double.MAX_VALUE;
        for (int i = 0; i < ARMS; i++) {
            double d = root(i).distanceToSqr(at);
            if (slam[i] < 0 && d < least) {
                least = d;
                best = i;
            }
        }
        if (best < 0) return;
        Vec3 way = at.subtract(root(best));
        slam[best] = 0;
        toward[best] = Math.atan2(way.z, way.x);
        sound(root(best), SoundEvents.SQUID_AMBIENT, 1.4f, .4f);
    }

    private Vec3 root(int i) {
        return centre.add(round(i * Math.PI * 2 / ARMS + .2).scale(radius * .62));
    }

    /** One arm this tick: a chain of joints leaning outward, curled at the tip, or on its way down. */
    private void pose(int i, double up, int last) {
        boolean all = age >= last;
        double lie = 0, rear = 0;
        if (slam[i] >= 0) {
            int s = slam[i]++;
            if (s < 7) rear = smooth(s / 7.0);
            else if (s < 10) {
                rear = 1 - (s - 7) / 3.0;
                lie = (s - 6) / 4.0;
            } else lie = s < 15 ? 1 : Math.max(0, 1 - (s - 15) / 9.0);
            if (s == 9) land(i, all);
            if (s >= 24) slam[i] = -1;
        }
        double home = i * Math.PI * 2 / ARMS + .2 + Math.sin(age * .05 + i) * .3;
        double turn = Math.atan2(Math.sin(toward[i] - home), Math.cos(toward[i] - home));
        double way = home + turn * Math.max(lie, rear);
        Vec3 out = round(way), at = root(i).add(0, -.4, 0);
        double lean = .1;
        for (int j = 0; j < JOINTS; j++) {
            double sway = Math.sin(age * .13 + i * 1.7 - j * .8) * .2;
            double idle = lean + .1 + j * .14 + sway + (j >= 3 ? .45 : 0);
            double angle = idle * (1 - lie) * (1 - rear) + rear * (-.35 - j * .16) + lie * (1.42 + j * .05);
            lean = idle - sway;
            Vec3 dir = out.scale(Math.sin(angle)).add(0, Math.cos(angle), 0);
            Vec3 to = at.add(dir.scale(LENGTH[j] * size * Math.max(.02, up)));
            SpellKit.span(
                    arm[i][j], at, to.add(dir.scale(.12)), (float) (WIDTH[j] * size * (.35 + .65 * up)), (float) -way);
            at = to;
        }
    }

    private void land(int i, boolean all) {
        Vec3 from = root(i), out = round(toward[i]);
        double reach = 8.4 * size, blow = all ? dmg * 2 : dmg;
        Vec3 to = from.add(out.scale(reach));
        for (var e : near(from.add(out.scale(reach / 2)), reach / 2 + 2)) {
            if (SpellKit.distToSegment(e.position(), from, to) > 1.8 * size + e.getBbWidth() / 2) continue;
            blow(e, blow, all);
        }
        for (double d = 1; d < reach; d += 1.4) {
            Vec3 q = from.add(out.scale(d));
            puff(ParticleTypes.SPLASH, q.add(0, .3, 0), 14, .7, .2, .7, .2);
            puff(ParticleTypes.CLOUD, q.add(0, .2, 0), 2, .5, .05, .5, .04);
        }
        sound(to, SoundEvents.GENERIC_SPLASH, 1.6f, .55f);
        sound(to, SoundEvents.MACE_SMASH_GROUND, 1.2f, .7f);
        if (all && i == 0) {
            for (var e : near(centre, radius * .75)) blow(e, dmg * 2, true);
            puff(ParticleTypes.EXPLOSION, centre.add(0, 1, 0), 10, 3, .6, 3, 0);
            puff(ParticleTypes.FALLING_WATER, centre.add(0, 6, 0), 160, 4, 3, 4, 0);
            sound(centre, SoundEvents.ELDER_GUARDIAN_DEATH, 1.6f, .6f);
        }
    }

    private void blow(LivingEntity e, double amount, boolean all) {
        if (!e.isAlive()) return;
        if (all && under && !SpellKit.mighty(e) && e.getHealth() < e.getMaxHealth() * .25f) {
            puff(ParticleTypes.BUBBLE_POP, e.position().add(0, .5, 0), 30, .4, .6, .4, .1);
            amount = Math.max(amount, e.getHealth() * 4);
        }
        hit(e, amount);
        if (frenzy && !e.isAlive()) quick = Math.min(8, quick + 2);
        SpellKit.throwFrom(e, centre, .25, .35);
    }
}
