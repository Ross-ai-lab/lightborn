package lightborn;

import static lightborn.SpellUpgrades.Stat.AREA;
import static lightborn.SpellUpgrades.Stat.DURATION;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Jolly Roger (Chaos, Legendary, 2026-12-23). The black flag drives into the ground. Every monster in its shadow is
 * cursed and takes more harm from everybody, a ghost skull leaves the flag for one of them each second, and whoever dies
 * there sends three more after the rest.
 */
final class JollyRoger extends SpellShow {
    static final int STANDS = 200, BEAT = 20, SKULLS = 3;
    static final double SHADOW = 9, CURSE = .25, SPEED = .62;

    private static final class Skull {
        final Display.ItemDisplay model;
        Vec3 at, vel;
        LivingEntity prey;
        int flown;

        Skull(Display.ItemDisplay model, Vec3 at, Vec3 vel, LivingEntity prey) {
            this.model = model;
            this.at = at;
            this.vel = vel;
            this.prey = prey;
        }
    }

    private final Vec3 at, face;
    private final int stands;
    private final double shadow, curse;
    private final boolean spot, plunder, colours;
    private final Display.ItemDisplay pole, near, far;
    private final List<Skull> skulls = new ArrayList<>();
    private Map<LivingEntity, Vec3> cursed = new HashMap<>();
    private int turn;

    private JollyRoger(ServerPlayer p, Vec3 at, double dmg) {
        super(Spell.JOLLY_ROGER, p, dmg);
        this.at = at;
        face = right(ahead(p)); // The cloth streams across the caster's view, so the skull on it is seen.
        stands = SpellUpgrades.scaleInt(spell, DURATION, STANDS);
        shadow = SpellUpgrades.scale(spell, AREA, SHADOW);
        curse = perk("Dead Man's Curse") ? .4 : CURSE;
        spot = perk("Black Spot");
        plunder = perk("Plunder");
        colours = perk("Under One Flag");
        pole = piece("roger_pole", at);
        near = piece("roger_cloth", at);
        far = piece("roger_tail", at);
    }

    static boolean cast(ServerPlayer p, double dmg) {
        Vec3 at = SpellKit.groundAim(p, 20);
        if (at == null) return false;
        for (var old : running(JollyRoger.class)) if (old.owner == p) old.stop();
        var j = new JollyRoger(p, at, dmg);
        SpellKit.atFeet(p, dust(0x2A2438, 1.6), ParticleTypes.SOUL, 8);
        j.sound(at, SoundEvents.ELYTRA_FLYING, .3f, 1.6f);
        return true;
    }

    @Override
    boolean step() {
        int left = stands - age;
        double drop = age < 7 ? 9 * (1 - age / 7.0) * (1 - age / 7.0) : 0,
                size = left < 10 ? Math.max(0, left / 10.0) : 1;
        double shake = age >= 7 && age < 20 ? Math.sin(age * 2.2) * .1 * (20 - age) / 13.0 : 0;
        Vec3 foot = at.add(0, drop, 0);
        var stand = facing(face).rotateX((float) shake);
        put(pole, foot.add(0, 2.4 * size, 0), stand, 2.4 * size);
        // Two lengths of cloth, the second swinging after the first.
        double wave = Math.sin(age * .22) * .22, after = Math.sin(age * .22 - .9) * .38;
        Vec3 out = turned(face, wave), on = turned(face, after);
        Vec3 hoist = foot.add(0, 3.75 * size, 0).add(face.scale(.12));
        put(near, hoist.add(out.scale(.72 * size)), facing(out), 1.44 * size);
        put(far, hoist.add(out.scale(1.44 * size)).add(on.scale(.6 * size)), facing(on), 1.44 * size);
        if (age == 7) {
            sound(at, SoundEvents.TRIDENT_HIT_GROUND, 1.8f, .6f);
            sound(at, SoundEvents.WITHER_AMBIENT, .8f, 1.5f);
            Spells.ring(level, at.add(0, .2, 0), shadow, dust(0x54407A, 1.8));
            puff(ParticleTypes.SOUL, at.add(0, .5, 0), 24, 1, .3, 1, .05);
        }
        if (age > 7 && left > 0) shade();
        skulls.removeIf(s -> !hunt(s));
        return left > 0 || !skulls.isEmpty() && left > -60;
    }

    private static Vec3 turned(Vec3 dir, double angle) {
        return dir.yRot((float) angle);
    }

    /** Who stands in the flag's shadow now, who has died there since, and whose turn it is. */
    private void shade() {
        // The dead go first: a monster cursed a tick ago and dead now died in the shadow.
        int fell = 0;
        for (var was : cursed.entrySet()) {
            if (was.getKey().isAlive() || !was.getKey().isDeadOrDying()) continue;
            fell++;
            Vec3 body = was.getValue().add(0, 1, 0);
            puff(ParticleTypes.SOUL, body, 10, .3, .4, .3, .04);
            for (int i = 0; i < SKULLS; i++) loose(body, i);
            if (plunder) {
                Perks.mana(owner, 6);
                owner.heal(1);
            }
        }
        if (fell > 0) sound(at, SoundEvents.VEX_CHARGE, 1.2f, .6f);
        var now = new HashMap<LivingEntity, Vec3>();
        for (var e : monsters(at, shadow)) {
            now.put(e, e.position());
            if (age % 10 == 0) {
                puff(ParticleTypes.SMOKE, e.position().add(0, e.getBbHeight() + .3, 0), 2, .15, .05, .15, .01);
                if (spot) e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 30, 1), owner);
            }
        }
        cursed = now;
        if (colours && age % 20 == 0 && owner.position().distanceTo(at) < shadow) {
            owner.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 30, 0, false, false, true));
            owner.addEffect(new MobEffectInstance(MobEffects.SPEED, 30, 1, false, false, true));
        }
        if (age % 6 == 0) {
            Vec3 rim = at.add(round(age * .35).scale(shadow)).add(0, .3, 0);
            puff(ParticleTypes.SOUL_FIRE_FLAME, rim, 2, .1, .1, .1, .01);
        }
        if (age % BEAT == 0 && !now.isEmpty()) {
            loose(at.add(0, 3.6, 0), turn++);
            sound(at, SoundEvents.WITHER_SHOOT, .45f, 1.6f);
        }
    }

    private void loose(Vec3 from, int i) {
        var all = monsters(at, shadow + 4);
        if (all.isEmpty()) return;
        skulls.add(new Skull(
                piece("ghost_skull", from),
                from,
                round(i * 2.1 + age).scale(.3).add(0, .35, 0),
                all.get(i % all.size())));
    }

    private boolean hunt(Skull s) {
        s.flown++;
        if (s.prey == null || !s.prey.isAlive()) {
            var all = monsters(s.at, 12);
            s.prey = all.isEmpty() ? null : all.getFirst();
        }
        if (s.prey == null || s.flown > 70) {
            puff(ParticleTypes.SOUL, s.at, 4, .1, .1, .1, .02);
            drop(s.model);
            return false;
        }
        Vec3 to = SpellKit.chest(s.prey).subtract(s.at);
        double grip = Math.min(1, .12 + s.flown * .02);
        s.vel = s.vel.scale(1 - grip).add(to.normalize().scale(SPEED * grip));
        s.at = s.at.add(s.vel);
        put(s.model, s.at, facing(s.vel), 1.1 * Math.min(1, s.flown / 5.0));
        puff(ParticleTypes.SOUL_FIRE_FLAME, s.at, 1, .05, .05, .05, .005);
        if (to.length() > .9 + s.prey.getBbWidth() / 2) return true;
        hit(s.prey, dmg);
        puff(ParticleTypes.SOUL, s.at, 8, .2, .2, .2, .05);
        sound(s.at, SoundEvents.SKELETON_HURT, 1, .7f);
        drop(s.model);
        return false;
    }

    /** What a cursed monster takes, whoever deals it. */
    static float incoming(LivingEntity e, DamageSource source, float amount) {
        if (source.getEntity() == null) return amount;
        double most = 0;
        for (var j : running(JollyRoger.class)) if (j.cursed.containsKey(e)) most = Math.max(most, j.curse);
        return (float) (amount * (1 + most));
    }

    int cursed() {
        return cursed.size();
    }

    int skulls() {
        return skulls.size();
    }
}
