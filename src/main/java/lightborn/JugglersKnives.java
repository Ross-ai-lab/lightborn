package lightborn;

import static lightborn.SpellUpgrades.Stat.COUNT;
import static lightborn.SpellUpgrades.Stat.DURATION;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Juggler's Knives (Chaos, Uncommon, 2026-12-23). Five knives go round over your head. One after another flies at the
 * monster you look at, and one that strikes comes back into the round to be thrown again: the act lasts as long as there
 * is somebody to throw at.
 */
final class JugglersKnives extends SpellShow {
    static final int KNIVES = 5, ACT = 140, BEAT = 6, THROWS = 4;
    static final double SIGHT = 24, SPEED = 1.7;

    private enum At {
        ROUND,
        OUT,
        BACK
    }

    private static final class Knife {
        final Display.ItemDisplay model;
        At where = At.ROUND;
        Vec3 at, vel = new Vec3(0, 1, 0);
        LivingEntity prey;
        int thrown, flown;

        Knife(Display.ItemDisplay model, Vec3 at) {
            this.model = model;
            this.at = at;
        }
    }

    private final List<Knife> knives = new ArrayList<>();
    private final int act, beat, first;
    private final boolean show, eyes, fourth;
    private int next = 12, hits;
    private boolean bow;

    private JugglersKnives(ServerPlayer p, double dmg) {
        super(Spell.JUGGLERS_KNIVES, p, dmg);
        act = SpellUpgrades.scaleInt(spell, DURATION, ACT);
        beat = perk("Quick Hands") ? 4 : BEAT;
        show = perk("Showstopper");
        eyes = perk("Between the Eyes");
        fourth = perk("Trick Throw");
        first = SpellUpgrades.add(spell, COUNT, KNIVES);
        for (int i = 0; i < first; i++)
            knives.add(new Knife(piece("juggler_knife", SpellKit.chest(p)), SpellKit.chest(p)));
    }

    static boolean cast(ServerPlayer p, double dmg) {
        for (var old : running(JugglersKnives.class)) if (old.owner == p) old.stop();
        var j = new JugglersKnives(p, dmg);
        j.sound(p.position(), SoundEvents.TRIDENT_RIPTIDE_1.value(), .5f, 1.9f);
        SpellKit.atFeet(p, dust(0xFFD060, 1.2), ParticleTypes.CRIT, 8);
        return true;
    }

    /** A juggler's path: up one side, over the head, down the other, and quickly across below. */
    private Vec3 place(double t) {
        t -= Math.floor(t);
        double x, y;
        if (t < .72) {
            double k = t / .72;
            x = -1.05 + 2.1 * k;
            y = 2.05 + Math.sin(k * Math.PI) * 1.15;
        } else {
            double k = (t - .72) / .28;
            x = 1.05 - 2.1 * k;
            y = 2.05 - Math.sin(k * Math.PI) * .22;
        }
        return owner.position()
                .add(right(ahead(owner)).scale(x))
                .add(ahead(owner).scale(.35))
                .add(0, y, 0);
    }

    @Override
    boolean step() {
        if (!owner.isAlive()) return false;
        boolean over = age > act;
        if (!over && age >= next) {
            var prey = target();
            if (prey != null) {
                // The one that has been thrown least goes next, so every knife has its turn.
                knives.stream()
                        .filter(k -> k.where == At.ROUND && k.thrown < THROWS)
                        .min(Comparator.comparingInt(k -> k.thrown))
                        .ifPresent(k -> toss(k, prey));
                next = age + beat;
            }
        }
        if (over && !bow) {
            bow = true;
            if (show) {
                var prey = target();
                if (prey != null) for (var k : knives) if (k.where == At.ROUND) toss(k, prey);
            }
        }
        int i = 0;
        for (var k : List.copyOf(knives))
            if (!move(k, i++, over)) {
                knives.remove(k);
                drop(k.model);
            }
        return !knives.isEmpty();
    }

    /** The monster nearest the middle of the view, near enough to it and in plain sight. */
    private LivingEntity target() {
        Vec3 eye = owner.getEyePosition(), look = owner.getLookAngle();
        LivingEntity best = null;
        double least = .72;
        for (var e : monsters(eye, SIGHT)) {
            Vec3 to = SpellKit.chest(e).subtract(eye);
            double on = to.normalize().dot(look);
            if (to.length() < 4) on += .25;
            if (on <= least || !SpellKit.clearLine(level, eye, SpellKit.chest(e), owner)) continue;
            least = on;
            best = e;
        }
        return best;
    }

    private void toss(Knife k, LivingEntity prey) {
        k.where = At.OUT;
        k.prey = prey;
        k.flown = 0;
        k.thrown++;
        sound(k.at, SoundEvents.PLAYER_ATTACK_SWEEP, .6f, 1.7f);
    }

    private boolean move(Knife k, int i, boolean over) {
        switch (k.where) {
            case ROUND -> {
                if (over || k.thrown >= THROWS) {
                    // Spent, or the act is over: it winks out.
                    puff(ParticleTypes.CRIT, k.at, 6, .1, .1, .1, .1);
                    return false;
                }
                Vec3 to = place(age * .034 + i / (double) first), was = k.at;
                k.at = was.lerp(to, age < 8 ? .4 : .75);
                Vec3 step = k.at.subtract(was);
                put(k.model, k.at, facing(ahead(owner)).rotateX(-(age * .55f + i)), .95 * spring(age / 8.0));
                if (step.lengthSqr() > 1e-5 && age % 4 == i % 4) puff(dust(0xFFE9A8, .8), k.at, 1, 0, 0, 0, 0);
            }
            case OUT -> {
                k.flown++;
                boolean gone = !k.prey.isAlive() || k.flown > 30;
                Vec3 to = gone ? k.at : SpellKit.chest(k.prey), way = to.subtract(k.at);
                if (gone || way.length() <= SPEED + k.prey.getBbWidth() / 2) {
                    if (!gone) strike(k, to);
                    k.where = At.BACK;
                    k.flown = 0;
                    return true;
                }
                k.vel = way.normalize();
                k.at = k.at.add(k.vel.scale(SPEED));
                put(k.model, k.at, facing(k.vel).rotateX(-k.flown * 1.1f), 1.1);
                puff(ParticleTypes.CRIT, k.at, 1, .02, .02, .02, 0);
            }
            case BACK -> {
                k.flown++;
                Vec3 to = owner.position().add(0, 2.4, 0), way = to.subtract(k.at);
                double pace = Math.min(2.2, .7 + k.flown * .12);
                if (way.length() <= pace || k.flown > 40) {
                    k.where = At.ROUND;
                    sound(owner.position(), SoundEvents.ITEM_PICKUP, .35f, 1.7f);
                    return true;
                }
                k.at = k.at.add(way.normalize().scale(pace)).add(0, .12 * Math.max(0, 1 - k.flown / 8.0), 0);
                put(k.model, k.at, facing(way).rotateX(k.flown * .8f), 1);
            }
        }
        return true;
    }

    private void strike(Knife k, Vec3 at) {
        hits++;
        double worth = bow ? 2 : 1;
        if (fourth && hits % 4 == 0) worth *= 2;
        if (eyes && k.prey.getHealth() > k.prey.getMaxHealth() * .8) worth *= 1.5;
        hit(k.prey, dmg * worth);
        puff(ParticleTypes.CRIT, at, worth > 1 ? 14 : 6, .2, .2, .2, .2);
        sound(at, SoundEvents.TRIDENT_HIT, .6f, 1.6f);
    }

    int hits() {
        return hits;
    }
}
