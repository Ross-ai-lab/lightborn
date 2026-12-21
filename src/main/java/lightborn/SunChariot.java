package lightborn;

import static lightborn.SpellUpgrades.Stat.AREA;
import static lightborn.SpellUpgrades.Stat.DURATION;
import static lightborn.SpellUpgrades.Stat.REACH;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * Sun Chariot (Fire, Mythic, 2026-12-22). A sun comes up before you behind two burning horses and their gold chariot:
 * they gallop straight ahead, throwing aside what they run down, leave a burning track, then leap into the air, where
 * the sun bursts.
 */
final class SunChariot extends SpellShow {
    static final int DAWN = 12, LEAP = 12, TRACK = 100;
    static final double SPEED = 1.5, RUN = 36;
    private final Vec3 dir, side;
    private final double run, lane;
    private final int track;
    private final boolean lap, noon, wake;
    private final Display.ItemDisplay sun, rays, car;
    private final Display.ItemDisplay[] wheels = new Display.ItemDisplay[2], horses = new Display.ItemDisplay[2];
    private final Display.ItemDisplay[] legs = new Display.ItemDisplay[4];
    private final List<Vec3> path = new ArrayList<>();
    private final Set<LivingEntity> struck = new HashSet<>();
    private Vec3 at;
    private double gone, heading = 1;
    private int leapt, laps, burst;

    private SunChariot(ServerPlayer p, double dmg) {
        super(Spell.SUN_CHARIOT, p, dmg);
        dir = ahead(p);
        side = right(dir);
        run = SpellUpgrades.scale(spell, REACH, RUN);
        lane = SpellUpgrades.scale(spell, AREA, 2.4);
        track = SpellUpgrades.scaleInt(spell, DURATION, TRACK);
        lap = perk("Second Lap");
        noon = perk("Noon Blaze");
        wake = perk("Golden Wake");
        at = SpellKit.floor(level, p.position().add(dir.scale(7.5)).add(0, .5, 0), 5);
        sun = piece("sun_disc", at);
        rays = piece("sun_rays", at);
        car = piece("sun_car", at);
        for (int i = 0; i < 2; i++) {
            wheels[i] = piece("sun_wheel", at);
            horses[i] = piece("sun_horse", at);
        }
        for (int i = 0; i < 4; i++) legs[i] = piece("sun_legs", at);
    }

    static boolean cast(ServerPlayer p, double dmg) {
        var c = new SunChariot(p, dmg);
        c.sound(p.position(), SoundEvents.BEACON_ACTIVATE, 1.6f, 1.4f);
        c.sound(p.position(), SoundEvents.HORSE_ANGRY, 1.4f, 1.1f);
        SpellKit.atFeet(p, dust(0xFFC23C, 1.6), ParticleTypes.FLAME, 16);
        return true;
    }

    @Override
    boolean step() {
        if (burst == 0) {
            if (age <= DAWN) draw(smooth(age / (double) DAWN), 0, .35 * Math.sin(age * .5));
            else if (leapt == 0) gallop();
            else leap();
        } else if (age - burst <= 14) {
            // The sun opens like a flower and goes out.
            double k = (age - burst) / 14.0, wide = (3.4 + 13 * smooth(k * 1.6)) * (k > .6 ? (1 - k) / .4 : 1);
            var turn = facing(dir);
            put(sun, at, new Quaternionf(turn), wide * .7, wide * .7, 1);
            put(rays, at.add(dir.scale(-.1)), new Quaternionf(turn), wide * 1.25, wide * 1.25, 1);
        }
        embers();
        return burst == 0 || age - burst < track;
    }

    private void gallop() {
        Vec3 ahead = at.add(dir.scale(SPEED * heading));
        Vec3 floor = SpellKit.floor(level, ahead.add(0, 1.6, 0), 5);
        double climb = Math.clamp(floor.y - at.y, -.6, .6);
        Vec3 to = new Vec3(ahead.x, at.y + climb, ahead.z);
        boolean wall = !SpellKit.clearLine(level, at.add(0, 2.2, 0), to.add(0, 2.2, 0), owner);
        gone += SPEED;
        if (!wall) {
            at = to;
            path.add(at);
        }
        for (var e : near(at.add(0, 1, 0), lane + 1.2)) {
            if (!struck.add(e)) continue;
            hit(e, laps == 0 ? dmg : dmg * .5);
            e.igniteForSeconds(5);
            Vec3 off = e.position().subtract(at);
            Vec3 aside = side.scale(off.dot(side) >= 0 ? 1 : -1).add(dir.scale(.5 * heading));
            if (!SpellKit.mighty(e)) SpellKit.fling(e, aside, 1.1, .5);
            puff(ParticleTypes.LAVA, SpellKit.chest(e), 6, .3, .3, .3, 0);
        }
        draw(1, age * .95, 0);
        puff(ParticleTypes.FLAME, at.add(0, .4, 0), 12, lane * .45, .2, lane * .45, .03);
        if (age % 3 == 0) sound(at, SoundEvents.HORSE_GALLOP, 1.5f, .8f);
        if (age % 6 == 0) sound(at, SoundEvents.FIRECHARGE_USE, .8f, .7f);
        if (!wall && gone < run) return;
        if (lap && laps++ == 0) {
            heading = -1;
            gone = 0;
            struck.clear();
            sound(at, SoundEvents.HORSE_ANGRY, 1.6f, 1.2f);
            return;
        }
        leapt = age;
        sound(at, SoundEvents.HORSE_ANGRY, 1.8f, 1.3f);
    }

    private void leap() {
        int t = age - leapt;
        at = at.add(dir.scale(.55 * heading)).add(0, .62 - t * .025, 0);
        draw(1, age * .6, -.55);
        puff(ParticleTypes.FLAME, at, 10, .8, .4, .8, .05);
        if (t < LEAP) return;
        burst = age;
        at = at.add(0, 1.4, 0);
        for (var d : new Display.ItemDisplay[] {
            car, wheels[0], wheels[1], horses[0], horses[1], legs[0], legs[1], legs[2], legs[3]
        }) drop(d);
        double r = 7 * lane / 2.4;
        Vec3 under = SpellKit.floor(level, at, 14);
        for (var e : near(under, r)) {
            boolean dead = e.getType().builtInRegistryHolder().is(EntityTypeTags.UNDEAD);
            hit(e, dmg * .8 * (noon && dead ? 1.5 : 1));
            e.igniteForSeconds(noon ? 10 : 5);
            if (noon) e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 120, 0), owner);
            SpellKit.throwFrom(e, under, .9, .5);
        }
        puff(ParticleTypes.EXPLOSION_EMITTER, at, 1, 0, 0, 0, 0);
        puff(ParticleTypes.FLAME, at, 160, 1.4, 1.4, 1.4, .35);
        puff(ParticleTypes.END_ROD, at, 70, 1, 1, 1, .4);
        for (double a = 0; a < 6.28; a += .12)
            puff(dust(0xFFD25A, 2.2), under.add(round(a).scale(r)).add(0, .3, 0), 2, .2, .3, .2, 0);
        sound(at, SoundEvents.GENERIC_EXPLODE.value(), 2f, .8f);
        sound(at, SoundEvents.BEACON_POWER_SELECT, 2f, 1.5f);
    }

    /** The whole team this tick: {@code size} of full, {@code stride} its gait, {@code pitch} how far it climbs. */
    private void draw(double size, double stride, double pitch) {
        Vec3 way = dir.scale(heading), off = right(way);
        var turn = facing(way).rotateX((float) pitch);
        var up = turn.transform(new org.joml.Vector3f(0, 1, 0));
        var fore = turn.transform(new org.joml.Vector3f(0, 0, 1));
        Vec3 u = new Vec3(up.x, up.y, up.z), f = new Vec3(fore.x, fore.y, fore.z);
        double bob = Math.abs(Math.sin(stride)) * .22;
        for (int i = 0; i < 2; i++) {
            double s = i == 0 ? -.95 : .95, beat = stride + i * .7;
            Vec3 h = at.add(off.scale(s)).add(f.scale(2.6)).add(u.scale(1.62 + bob));
            put(horses[i], h, new Quaternionf(turn).rotateX((float) (Math.sin(beat) * .1)), 1.75 * size);
            for (int k = 0; k < 2; k++) {
                float swing = (float) (Math.sin(beat + k * 1.9) * .95);
                put(
                        legs[i * 2 + k],
                        h.add(f.scale(k == 0 ? .78 : -.86)).add(u.scale(-.28)),
                        new Quaternionf(turn).rotateX(swing),
                        1.75 * size);
            }
            put(
                    wheels[i],
                    at.add(off.scale(s * 1.12)).add(f.scale(-1)).add(u.scale(.95)),
                    new Quaternionf(turn).rotateX((float) (stride * 1.1)),
                    1.9 * size);
        }
        put(car, at.add(f.scale(-1)).add(u.scale(1.5)), new Quaternionf(turn), 1.9 * size);
        // The sun it carries stands up behind the car.
        Vec3 disc = at.add(f.scale(-2)).add(u.scale(3));
        double beat = 1 + Math.sin(age * .35) * .05;
        put(sun, disc, new Quaternionf(turn), 3.6 * size * beat, 3.6 * size * beat, 1);
        put(rays, disc.subtract(f.scale(.12)), new Quaternionf(turn), 6.2 * size * beat, 6.2 * size * beat, 1);
    }

    /** The track it leaves: embers, and harm to what stands on it. */
    private void embers() {
        if (path.isEmpty()) return;
        double left = burst == 0 ? 1 : 1 - (age - burst) / (double) track;
        var rng = level.getRandom();
        for (int i = 0; i < 1 + path.size() * .22 * left; i++) {
            Vec3 q = path.get(rng.nextInt(path.size())).add(side.scale(random(lane * 1.5)));
            puff(
                    i % 3 == 0 ? ParticleTypes.SMALL_FLAME : dust(i % 2 == 0 ? 0xFFB02E : 0xFF6A1C, 1.6),
                    q.add(0, .15, 0),
                    1,
                    .2,
                    .05,
                    .2,
                    .004);
        }
        if (age % 10 != 0) return;
        var burned = new HashSet<LivingEntity>();
        Vec3 a = path.getFirst(), b = path.getLast(), mid = a.lerp(b, .5);
        for (var e : near(mid, a.distanceTo(b) / 2 + lane))
            if (SpellKit.distToSegment(e.position(), a, b) < lane && burned.add(e)) hit(e, dmg * .06);
        if (wake && SpellKit.distToSegment(owner.position(), a, b) < lane) {
            if (age % 20 == 0) owner.heal(1);
            owner.addEffect(new MobEffectInstance(MobEffects.SPEED, 40, 1));
        }
    }
}
