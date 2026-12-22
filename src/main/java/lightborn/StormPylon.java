package lightborn;

import static lightborn.SpellUpgrades.Stat.AREA;
import static lightborn.SpellUpgrades.Stat.DURATION;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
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
 * Storm Pylons (Storm, Rare; Orb of Storms until 2026-12-22, when the owner chose it for a rework: it was one more thing
 * that zaps whatever is near). Each cast raises a pylon, three at most, and a fence of lightning joins every two of
 * them that stand within reach. A monster that crosses a fence is shocked and thrown back to the side it came from. A
 * pylon on its own still picks off the nearest monster. A fourth cast takes down the oldest.
 */
final class StormPylon extends SpellShow {
    static final int MOST = 3, LIFE = 300, SHOCK_WAIT = 14, ZAP_EVERY = 20;
    static final double REACH = 24, FENCE = 14, ZAP = 5, ZAP_SHARE = .5, TALL = 2.4, SPACE = 1.5;
    private static final int RAILS = 3, KNOTS = 5;

    private final int life;
    private final double fence;
    private final boolean slow, fork, discharge, surge;
    private final Vec3 at;
    private final Display.ItemDisplay pylon, orb;
    /** The fences to the pylons that stood here before this one. */
    private final List<Fence> fences = new ArrayList<>();

    private boolean gone, over;
    private int surged = -20;

    private final class Fence {
        final StormPylon other;
        final Display.ItemDisplay[][] rails = new Display.ItemDisplay[RAILS][KNOTS];
        /** Which side of the fence each monster near it was last clear on. */
        final Map<LivingEntity, Integer> sides = new HashMap<>();

        final Map<LivingEntity, Integer> shocked = new HashMap<>();

        Fence(StormPylon other) {
            this.other = other;
            for (var rail : rails) for (int k = 0; k < KNOTS; k++) rail[k] = piece("storm_strand", at);
        }

        void drop() {
            for (var rail : rails) for (var d : rail) StormPylon.this.drop(d);
        }

        /** Every rail leaps to a new crooked line between the two posts. */
        void draw() {
            for (int r = 0; r < RAILS; r++) {
                double up = .5 + r * .68;
                Vec3 a = at.add(0, up, 0), b = other.at.add(0, up, 0), from = a;
                for (int k = 0; k < KNOTS; k++) {
                    Vec3 to = a.lerp(b, (k + 1.0) / KNOTS);
                    if (k < KNOTS - 1) to = to.add(random(.5), random(.55), random(.5));
                    float thick = .26f + level.getRandom().nextFloat() * .2f;
                    SpellKit.span(
                            rails[r][k], from, to, thick, level.getRandom().nextFloat() * 3);
                    from = to;
                }
            }
        }

        void guard() {
            Vec3 along = other.at.subtract(at), flat = along.multiply(1, 0, 1);
            double len = flat.length();
            if (len < SPACE) return;
            Vec3 out = right(flat.scale(1 / len));
            for (var e : monsters(at.add(along.scale(.5)).add(0, 1, 0), along.length() * .5 + 2)) {
                Vec3 off = e.position().subtract(at);
                double t = off.dot(flat) / (len * len), gap = off.dot(out), foot = at.y + along.y * t;
                if (t < 0 || t > 1 || e.getY() > foot + 2.6 || e.getY() + e.getBbHeight() < foot) continue;
                int side = gap >= 0 ? 1 : -1;
                if (Math.abs(gap) > .45 + e.getBbWidth() * .5) {
                    sides.put(e, side);
                    continue;
                }
                Integer last = shocked.get(e);
                if (last != null && age - last < SHOCK_WAIT) continue;
                shocked.put(e, age);
                shock(e, dmg);
                if (e.isAlive() && !SpellKit.mighty(e))
                    SpellKit.fling(e, out.scale(sides.getOrDefault(e, side)), .85, .3);
                if (fork)
                    for (var o : monsters(SpellKit.chest(e), 4))
                        if (o != e) {
                            StormSpells.bolt(level, SpellKit.chest(e), SpellKit.chest(o));
                            shock(o, dmg * .5);
                            break;
                        }
            }
        }
    }

    private StormPylon(ServerPlayer p, Vec3 at, double dmg) {
        super(Spell.ORB_OF_STORMS, p, dmg);
        this.at = at;
        life = SpellUpgrades.scaleInt(spell, DURATION, LIFE);
        fence = SpellUpgrades.scale(spell, AREA, FENCE);
        slow = perk("Conduction");
        fork = perk("Forked Storm");
        discharge = perk("Final Discharge");
        surge = perk("Storm Surge");
        pylon = piece("storm_pylon", at);
        orb = piece("storm_orb", at.add(0, TALL, 0));
        if (orb != null) orb.setBillboardConstraints(Display.BillboardConstraints.CENTER);
    }

    Vec3 where() {
        return at;
    }

    static List<StormPylon> of(ServerPlayer p) {
        var mine = running(StormPylon.class);
        mine.removeIf(s -> s.owner != p || s.over);
        return mine;
    }

    static boolean cast(ServerPlayer p, double dmg) {
        Vec3 at = SpellKit.groundAim(p, REACH);
        if (at == null) {
            SpellKit.say(p, "Look at the ground to raise a pylon");
            return false;
        }
        var old = of(p);
        for (var s : old)
            if (s.at.distanceTo(at) < SPACE) {
                SpellKit.say(p, "Too close to another pylon");
                return false;
            }
        if (old.size() >= MOST) old.removeFirst().over = true;
        var s = new StormPylon(p, at, dmg);
        for (var o : old) if (o.at.distanceTo(at) <= s.fence) s.fences.add(s.new Fence(o));
        s.sound(at, SoundEvents.COPPER_PLACE, 1.4f, .7f);
        s.sound(at, SoundEvents.TRIDENT_THUNDER.value(), .5f, 1.7f);
        s.puff(ParticleTypes.ELECTRIC_SPARK, at.add(0, .4, 0), 24, .4, .3, .4, .2);
        if (old.isEmpty()) SpellKit.say(p, "Raise another pylon to join them with a fence");
        else if (s.fences.isEmpty()) SpellKit.say(p, "Too far from your other pylon for a fence");
        return true;
    }

    @Override
    boolean step() {
        if (!owner.isAlive() || !level.hasChunkAt(BlockPos.containing(at))) return false;
        if (over || age >= life) {
            if (discharge) burst();
            return false;
        }
        double rise = spring(age / 7.0), sink = Math.min(1, (life - age) / 8.0);
        pylon.setPos(at.x, at.y, at.z);
        SpellKit.poseFromBase(pylon, new Quaternionf(), 1.25f, (float) (TALL * rise * sink), 1);
        double size = (.62 + .08 * Math.sin(age * .3)) * Math.min(1, age / 7.0) * sink;
        put(orb, at.add(0, TALL * rise * sink + .12, 0), new Quaternionf().rotationZ(age * -.13f), size, size, .2);
        if (age % 3 == 1) StoryGlow.near(level, at.add(0, TALL, 0), 15, 6);
        if (age % 5 == 0) puff(ParticleTypes.ELECTRIC_SPARK, at.add(0, TALL, 0), 2, .2, .2, .2, .04);
        fences.removeIf(f -> {
            if (f.other.gone) f.drop();
            return f.other.gone;
        });
        if (age >= 6)
            for (var f : fences) {
                if (age % 2 == 0) f.draw();
                f.guard();
            }
        if (age % ZAP_EVERY == 0) {
            Vec3 top = at.add(0, TALL, 0);
            for (var e : monsters(at.add(0, 1, 0), ZAP)) {
                StormSpells.bolt(level, top, SpellKit.chest(e));
                shock(e, dmg * ZAP_SHARE);
                break;
            }
            if (!fences.isEmpty()) sound(at, SoundEvents.BEACON_AMBIENT, .5f, 1.9f);
        }
        return true;
    }

    @Override
    void end() {
        gone = true;
        puff(ParticleTypes.ELECTRIC_SPARK, at.add(0, 1, 0), 16, .3, .8, .3, .12);
    }

    private void shock(LivingEntity e, double amount) {
        hit(e, amount);
        if (slow && e.isAlive()) e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 1), owner);
        puff(ParticleTypes.ELECTRIC_SPARK, SpellKit.chest(e), 14, .3, .5, .3, .25);
        sound(e.position(), SoundEvents.LIGHTNING_BOLT_IMPACT, .7f, 1.5f);
    }

    /** Final Discharge: the pylon goes with a clap. */
    private void burst() {
        for (var e : monsters(at.add(0, 1, 0), 3.5)) shock(e, dmg * 1.5);
        puff(ParticleTypes.ELECTRIC_SPARK, at.add(0, 1, 0), 70, .8, .8, .8, .5);
        sound(at, SoundEvents.TRIDENT_THUNDER.value(), .9f, 1.4f);
    }

    /** Storm Surge: another Storm spell cast near makes each fence lash out at what stands by it, once a second. */
    static void feed(ServerPlayer p, Spell by) {
        if (by == Spell.ORB_OF_STORMS || SpellSchools.school(by) != SpellSchools.School.STORM) return;
        for (var s : of(p)) {
            if (!s.surge
                    || s.level != p.level()
                    || s.age - s.surged < 20
                    || p.position().distanceTo(s.at) > REACH) continue;
            for (var f : s.fences)
                for (var e : s.monsters(s.at.lerp(f.other.at, .5).add(0, 1, 0), s.fence)) {
                    if (SpellKit.distToSegment(e.position(), s.at, f.other.at) > 3) continue;
                    s.surged = s.age;
                    Vec3 a = f.other.at.subtract(s.at);
                    double t = Math.clamp(e.position().subtract(s.at).dot(a) / a.lengthSqr(), 0, 1);
                    StormSpells.bolt(s.level, s.at.add(a.scale(t)).add(0, 1.2, 0), SpellKit.chest(e));
                    s.shock(e, s.dmg);
                }
        }
    }
}
