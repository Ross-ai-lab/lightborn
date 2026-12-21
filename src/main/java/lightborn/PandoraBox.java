package lightborn;

import static lightborn.SpellUpgrades.Stat.COUNT;
import static lightborn.SpellUpgrades.Stat.DURATION;
import static lightborn.SpellUpgrades.Stat.REACH;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * Pandora's Box (Chaos, Legendary, 2026-12-22). A gold box sets itself down, rattles, and its lid flies up: seven
 * sorrows pour out one after another, each its own colour and its own curse, and hunt the monsters round it. When the
 * last has gone, what was left at the bottom comes out, and flies to you: hope.
 */
final class PandoraBox extends SpellShow {
    static final int OPEN = 14, EVERY = 4, SORROWS = 7, CURSE = 100;

    /** What each sorrow does and the colour it is; its model is {@code pandora_sorrow0} and on. */
    private record Sorrow(Holder<MobEffect> curse, int level, int colour) {}

    private static final List<Sorrow> KINDS = List.of(
            new Sorrow(MobEffects.WITHER, 1, 0x2E2A36),
            new Sorrow(MobEffects.POISON, 1, 0x7BD43A),
            new Sorrow(MobEffects.WEAKNESS, 1, 0xB79AE8),
            new Sorrow(MobEffects.SLOWNESS, 2, 0x5AB8E8),
            new Sorrow(MobEffects.BLINDNESS, 0, 0x5B3FB0),
            new Sorrow(MobEffects.NAUSEA, 0, 0xE85AA8),
            new Sorrow(null, 0, 0xFF7A2A)); // rage: it burns

    private static final class Flight {
        final int kind;
        final Display.ItemDisplay model;
        Vec3 at, vel;
        LivingEntity prey;
        int life = 70;

        Flight(int kind, Display.ItemDisplay model, Vec3 at, Vec3 vel) {
            this.kind = kind;
            this.model = model;
            this.at = at;
            this.vel = vel;
        }
    }

    private final Vec3 at, face;
    private final int sorrows, curse;
    private final boolean remains, spreads, slammed;
    private final Display.ItemDisplay box, lid, light;
    private final List<Flight> flights = new ArrayList<>();
    private final Set<LivingEntity> hunted = new HashSet<>(), cursed = new HashSet<>();
    private Display.ItemDisplay hope;
    private Vec3 hopeAt;
    private int sent, shut;

    private PandoraBox(ServerPlayer p, Vec3 at, double dmg) {
        super(Spell.PANDORA_BOX, p, dmg);
        this.at = at;
        face = ahead(p).scale(-1);
        sorrows = SpellUpgrades.add(spell, COUNT, SORROWS);
        curse = SpellUpgrades.scaleInt(spell, DURATION, CURSE);
        remains = perk("Hope Remains");
        spreads = perk("Misery Spreads");
        slammed = perk("Slammed Shut");
        box = piece("pandora_box", at);
        lid = piece("pandora_lid", at);
        light = piece("pandora_light", at);
    }

    static boolean cast(ServerPlayer p, double dmg) {
        Vec3 at = SpellKit.groundAim(p, SpellUpgrades.scale(Spell.PANDORA_BOX, REACH, 20));
        if (at == null) return false;
        var b = new PandoraBox(p, at, dmg);
        b.sound(at, SoundEvents.CHEST_LOCKED, 1.5f, .6f);
        SpellKit.atFeet(p, dust(0xE8C15A, 1.4), ParticleTypes.WITCH, 12);
        return true;
    }

    @Override
    boolean step() {
        int done = OPEN + sorrows * EVERY;
        double size = 1.9 * spring(age / 8.0), rattle = age > 6 && age < OPEN ? .09 * (age - 6) / 8 : 0;
        var turn = facing(face).rotateZ((float) (Math.sin(age * 2.4) * rattle)).rotateX((float)
                (Math.cos(age * 1.9) * rattle));
        if (shut > 0) size *= Math.max(0, 1 - (age - shut - 6) / 8.0 * (age > shut + 6 ? 1 : 0));
        double open = age < OPEN
                ? 0
                : shut > 0
                        ? Math.max(0, 1.9 - (age - shut) * .8)
                        : Math.min(1.9, (age - OPEN + 1) * .7) + Math.sin(age * .4) * .05;
        Vec3 stand = at.add(0, size * .5, 0);
        put(box, stand, turn, size);
        // The lid turns on the box's back edge: its model's middle is that hinge.
        Vec3 back = face.scale(-.38 * size);
        put(lid, stand.add(back).add(0, .22 * size, 0), new Quaternionf(turn).rotateX((float) -open), size);
        double shine = open / 1.9;
        put(
                light,
                stand.add(0, (.3 + .9 * shine) * size, 0),
                new Quaternionf().rotationY(age * .08f),
                size * 1.1 * shine,
                size * 1.7 * shine,
                size * 1.1 * shine);
        if (age < OPEN && age % 3 == 0) sound(at, SoundEvents.CHEST_LOCKED, .8f, .8f + age * .06f);
        if (age == OPEN) {
            sound(at, SoundEvents.CHEST_OPEN, 1.8f, .6f);
            sound(at, SoundEvents.VEX_CHARGE, 1.6f, .5f);
            puff(ParticleTypes.WITCH, stand.add(0, 1, 0), 40, .5, .6, .5, .1);
        }
        if (age >= OPEN && sent < sorrows && (age - OPEN) % EVERY == 0) release();
        flights.removeIf(f -> !fly(f));
        if (spreads) spread();
        if (sent >= sorrows && age >= done + 8 && hope == null && shut == 0) {
            hope = piece("pandora_hope", stand);
            hopeAt = stand.add(0, .4, 0);
            sound(at, SoundEvents.AMETHYST_BLOCK_CHIME, 2f, 1.2f);
        }
        if (hope != null) hope();
        return shut == 0 || age - shut < 15 || !flights.isEmpty();
    }

    private void release() {
        int kind = sent++ % KINDS.size();
        double a = sent * 2.4;
        Vec3 from = at.add(0, 1.6, 0);
        var f = new Flight(
                kind,
                piece("pandora_sorrow" + kind, from),
                from,
                round(a).scale(.35).add(0, .75, 0));
        flights.add(f);
        sound(from, SoundEvents.VEX_AMBIENT, 1.2f, .5f + kind * .13f);
        puff(dust(KINDS.get(kind).colour(), 1.8), from, 14, .3, .3, .3, 0);
    }

    private boolean fly(Flight f) {
        if (--f.life < 0) {
            drop(f.model);
            return false;
        }
        if (f.prey == null || !f.prey.isAlive()) {
            var all = monsters(f.at, 18);
            f.prey = all.stream()
                    .filter(e -> !hunted.contains(e))
                    .findFirst()
                    .orElse(all.isEmpty() ? null : all.getFirst());
            if (f.prey != null) hunted.add(f.prey);
            if (hunted.containsAll(all)) hunted.clear();
        }
        int flown = 70 - f.life;
        if (f.prey != null && flown > 5) {
            Vec3 to = SpellKit.chest(f.prey).subtract(f.at);
            if (to.length() < 1.1) {
                strike(f);
                drop(f.model);
                return false;
            }
            double keen = Math.min(.5, .1 + flown * .014);
            f.vel = f.vel.scale(1 - keen).add(to.normalize().scale(.95 * keen));
        } else f.vel = f.vel.scale(.93).add(round(age * .3 + f.kind).scale(.04));
        f.at = f.at.add(f.vel);
        double breath = 1 + Math.sin(age * .5 + f.kind) * .08;
        put(
                f.model,
                f.at,
                facing(f.vel).rotateZ((float) (Math.sin(age * .4 + f.kind) * .4)),
                1.15 * breath,
                1.15 / breath,
                1.35 * breath);
        puff(dust(KINDS.get(f.kind).colour(), 1.5), f.at.subtract(f.vel.scale(.8)), 3, .12, .12, .12, 0);
        if (age % 2 == 0) puff(ParticleTypes.WITCH, f.at, 1, .1, .1, .1, 0);
        return true;
    }

    private void strike(Flight f) {
        var kind = KINDS.get(f.kind);
        curse(f.prey, kind);
        hit(f.prey, dmg);
        cursed.add(f.prey);
        puff(dust(kind.colour(), 2), SpellKit.chest(f.prey), 26, .45, .6, .45, 0);
        sound(f.at, SoundEvents.VEX_HURT, 1.1f, .6f + f.kind * .1f);
    }

    private void curse(LivingEntity e, Sorrow kind) {
        if (kind.curse() == null) e.igniteForSeconds(curse / 20f);
        else e.addEffect(new MobEffectInstance(kind.curse(), curse, kind.level()), owner);
    }

    /** Misery Spreads: a cursed monster's death hands every curse on it to the two nearest. */
    private void spread() {
        for (var e : List.copyOf(cursed)) {
            if (e.isAlive()) continue;
            cursed.remove(e);
            int n = 0;
            for (var o : monsters(e.position(), 8)) {
                if (n++ == 2) break;
                for (var effect : e.getActiveEffects())
                    if (KINDS.stream()
                            .anyMatch(k -> k.curse() != null && k.curse().equals(effect.getEffect())))
                        o.addEffect(new MobEffectInstance(effect.getEffect(), curse, effect.getAmplifier()), owner);
                hit(o, dmg * .5);
                SpellKit.line(level, SpellKit.chest(e), SpellKit.chest(o), dust(0xB79AE8, 1.3), .4);
            }
        }
    }

    /** Hope comes out last: a small gold light on wings, straight to whoever opened the box. */
    private void hope() {
        Vec3 to = owner.position().add(0, owner.getBbHeight() * .4, 0).subtract(hopeAt);
        double gone = to.length();
        if (gone < .9 || age > OPEN + sorrows * EVERY + 120) {
            owner.heal(5);
            owner.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 0));
            if (remains) owner.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 400, 1));
            SpellKit.atFeet(owner, dust(0xFFE9A0, 1.4), ParticleTypes.END_ROD, 20);
            sound(owner.position(), SoundEvents.PLAYER_LEVELUP, .7f, 1.7f);
            drop(hope);
            hope = null;
            close();
            return;
        }
        hopeAt = hopeAt.add(to.normalize().scale(Math.min(.75, gone))).add(0, Math.sin(age * .45) * .07, 0);
        double beat = 1 + Math.sin(age * 1.3) * .35;
        put(hope, hopeAt, facing(to), 1.0 * beat, 1.0, 1.0);
        if (gone < 3) return;
        puff(ParticleTypes.END_ROD, hopeAt, 1, .05, .05, .05, .005);
        puff(dust(0xFFE08A, 1.2), hopeAt, 2, .08, .08, .08, 0);
    }

    private void close() {
        shut = age;
        sound(at, SoundEvents.CHEST_CLOSE, 1.8f, .6f);
        if (!slammed) return;
        for (var e : near(at.add(0, .5, 0), 5)) {
            hit(e, dmg * 2);
            SpellKit.throwFrom(e, at, .8, .4);
        }
        puff(ParticleTypes.EXPLOSION, at.add(0, 1, 0), 3, .6, .3, .6, 0);
        Spells.ring(level, at.add(0, .2, 0), 5, dust(0xE8C15A, 1.8));
        sound(at, SoundEvents.ANVIL_LAND, 1.2f, .6f);
    }
}
