package lightborn;

import static lightborn.SpellUpgrades.Stat.AREA;
import static lightborn.SpellUpgrades.Stat.COUNT;
import static lightborn.SpellUpgrades.Stat.REACH;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Ring of Fire (Fire, Legendary, 2026-12-23). A burning hoop opens before you, and lions of flame leap through it one
 * after another. Each lands on a monster in a burst of fire and springs on at the next, three leaps in all.
 */
final class RingOfFire extends SpellShow {
    static final int LIONS = 3, EACH = 12, OPEN = 10, LEAPS = 3, CROUCH = 5;
    static final double FAR = 28, POUNCE = 2.6, PACE = 1.15;

    private static final class Lion {
        final Display.ItemDisplay model;
        Vec3 at, from, to, dir;
        LivingEntity prey, before;
        int run, need, leaps, wait, encores;
        final List<LivingEntity> grazed = new ArrayList<>();

        Lion(Display.ItemDisplay model, Vec3 at, Vec3 dir) {
            this.model = model;
            this.at = from = to = at;
            this.dir = dir;
        }
    }

    private final Vec3 hoop, dir;
    private final double far, pounce;
    private final int lions;
    private final boolean roar, encore, mane;
    private final Display.ItemDisplay ring;
    private final List<Lion> pride = new ArrayList<>();
    private int sent;

    private RingOfFire(ServerPlayer p, double dmg) {
        super(Spell.RING_OF_FIRE, p, dmg);
        far = SpellUpgrades.scale(spell, REACH, FAR);
        pounce = SpellUpgrades.scale(spell, AREA, POUNCE);
        lions = SpellUpgrades.add(spell, COUNT, LIONS);
        roar = perk("King's Roar");
        encore = perk("Encore");
        mane = perk("Burning Mane");
        Vec3 look = ahead(p);
        hoop = p.position().add(look.scale(5)).add(right(look).scale(2.6)).add(0, 2.2, 0);
        dir = mark(far).subtract(hoop).normalize();
        ring = piece("circus_hoop", hoop);
    }

    static boolean cast(ServerPlayer p, double dmg) {
        var r = new RingOfFire(p, dmg);
        r.sound(r.hoop, SoundEvents.FIRECHARGE_USE, 1.4f, .7f);
        SpellKit.atFeet(p, dust(0xFF9A30, 1.4), ParticleTypes.FLAME, 12);
        return true;
    }

    @Override
    boolean step() {
        boolean closing = sent >= lions && age > OPEN + (sent - 1) * EACH + 8;
        int shut = OPEN + (lions - 1) * EACH + 8;
        double size = closing ? Math.max(0, 1 - (age - shut) / 8.0) : spring(age / 9.0);
        put(ring, hoop, facing(dir).rotateZ(age * .05f), 2.3 * size);
        if (size > .1) {
            Vec3 side = right(ahead(owner)), up = side.cross(dir).normalize();
            for (int i = 0; i < 3; i++) {
                double a = age * .5 + i * 2.1;
                puff(
                        ParticleTypes.FLAME,
                        hoop.add(side.scale(Math.cos(a) * 1.25)).add(up.scale(Math.sin(a) * 1.25)),
                        1,
                        .05,
                        .05,
                        .05,
                        .01);
            }
        }
        if (sent < lions && age >= OPEN + sent * EACH) {
            var l = new Lion(piece("fire_lion", hoop), hoop.subtract(dir.scale(1.4)), dir);
            pride.add(l);
            sent++;
            aim(l, first());
            sound(hoop, SoundEvents.RAVAGER_ROAR, .7f, 1.5f);
            sound(hoop, SoundEvents.BLAZE_SHOOT, .9f, .8f);
            puff(ParticleTypes.LAVA, hoop, 5, .5, .5, .5, 0);
        }
        pride.removeIf(l -> !prowl(l));
        return !pride.isEmpty() || sent < lions || age < shut + 9;
    }

    /** What the hoop faces: monsters near the line of sight first, so a lion goes where you looked. */
    private LivingEntity first() {
        Vec3 end = mark(far);
        var all = monsters(end, 9);
        if (all.isEmpty()) all = near(end, 4);
        return all.isEmpty() ? null : all.get((sent - 1) % all.size());
    }

    private void aim(Lion l, LivingEntity prey) {
        l.from = l.at;
        l.prey = prey;
        l.to = prey != null ? prey.position() : SpellKit.floor(level, mark(far).add(0, .5, 0), 8);
        l.run = 0;
        l.need = Math.max(7, (int) Math.ceil(l.from.distanceTo(l.to) / PACE));
        l.grazed.clear();
    }

    private boolean prowl(Lion l) {
        if (l.wait > 0) {
            // It gathers itself where it landed.
            l.wait--;
            put(l.model, l.at.add(0, .75, 0), facing(l.dir), 1.9, 1.5, 1.9);
            if (l.wait > 0) return true;
            LivingEntity next = null;
            var all = monsters(l.at, 11);
            for (var e : all)
                if (e != l.before) {
                    next = e;
                    break;
                }
            if (next == null && !all.isEmpty()) next = all.getFirst();
            if (next == null || l.leaps >= LEAPS) {
                puff(ParticleTypes.FLAME, l.at.add(0, .8, 0), 26, .5, .4, .5, .06);
                sound(l.at, SoundEvents.FIRE_EXTINGUISH, .7f, 1.2f);
                drop(l.model);
                return false;
            }
            aim(l, next);
        }
        l.run++;
        if (l.prey != null && l.prey.isAlive()) l.to = l.prey.position();
        double k = Math.min(1, l.run / (double) l.need), arch = Math.min(4, 1 + l.from.distanceTo(l.to) * .16);
        Vec3 was = l.at;
        l.at = l.from.lerp(l.to, k).add(0, Math.sin(k * Math.PI) * arch, 0);
        Vec3 step = l.at.subtract(was);
        if (step.lengthSqr() > 1e-4) l.dir = step.normalize();
        put(l.model, l.at.add(0, .9, 0), facing(l.dir), 1.9 * Math.min(1, .4 + l.run / 6.0 + l.leaps));
        puff(ParticleTypes.FLAME, l.at.subtract(l.dir.scale(.9)).add(0, .9, 0), 3, .2, .2, .2, .01);
        if (mane)
            for (var e : near(l.at.add(0, .8, 0), 1.8)) {
                if (e == l.prey || l.grazed.contains(e)) continue;
                l.grazed.add(e);
                hit(e, dmg * .4);
                e.igniteForSeconds(3);
            }
        if (k >= 1) land(l);
        return true;
    }

    private void land(Lion l) {
        l.leaps++;
        l.wait = CROUCH;
        l.before = l.prey;
        l.at = l.to;
        l.dir = l.dir.multiply(1, 0, 1).lengthSqr() < 1e-4
                ? dir
                : l.dir.multiply(1, 0, 1).normalize();
        boolean killed = false;
        for (var e : near(l.at.add(0, .6, 0), pounce)) {
            hit(e, dmg);
            e.igniteForSeconds(4);
            killed |= !e.isAlive();
            SpellKit.throwFrom(e, l.at, .2, .16);
            if (roar && l.leaps == 1) {
                e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 2), owner);
                e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0), owner);
            }
        }
        if (killed && encore && l.leaps >= LEAPS && l.encores++ < 3) l.leaps--;
        if (roar && l.leaps == 1) sound(l.at, SoundEvents.RAVAGER_ROAR, 1.2f, 1.1f);
        puff(ParticleTypes.FLAME, l.at.add(0, .4, 0), 30, pounce * .4, .2, pounce * .4, .07);
        puff(ParticleTypes.LAVA, l.at.add(0, .3, 0), 4, .4, .1, .4, 0);
        Spells.ring(level, l.at.add(0, .2, 0), pounce, dust(0xFF8A2A, 1.6));
        sound(l.at, SoundEvents.FIREWORK_ROCKET_BLAST, 1, .6f);
    }

    int pride() {
        return sent;
    }
}
