package lightborn;

import static lightborn.SpellUpgrades.Stat.AREA;
import static lightborn.SpellUpgrades.Stat.COUNT;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Display;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Broadside (Summon, Mythic, 2026-12-23). The guns of a ghost ship run out of the air on either side of you. They follow
 * your look and fire one after another, two rounds each, and then every one of them at once.
 */
final class Broadside extends SpellShow {
    static final int GUNS = 6, RUN_OUT = 12, BEAT = 6, ROUNDS = 2, HUSH = 12;
    static final double REACH = 40, SPEED = 1.9, BLAST = 3;

    private static final class Gun {
        final Display.ItemDisplay model;
        final double side, up;
        int fired = 99;
        Vec3 at = Vec3.ZERO, dir = new Vec3(0, 0, 1);

        Gun(Display.ItemDisplay model, double side, double up) {
            this.model = model;
            this.side = side;
            this.up = up;
        }
    }

    private static final class Ball {
        final Display.ItemDisplay model;
        final double worth;
        Vec3 at, vel;
        int flown;

        Ball(Display.ItemDisplay model, Vec3 at, Vec3 vel, double worth) {
            this.model = model;
            this.at = at;
            this.vel = vel;
            this.worth = worth;
        }
    }

    private final List<Gun> guns = new ArrayList<>();
    private final List<Ball> balls = new ArrayList<>();
    private final double area;
    private final boolean chain, hot, grape, monkey;
    private int next = RUN_OUT, shots, last = -1;

    private Broadside(ServerPlayer p, double dmg) {
        super(Spell.BROADSIDE, p, dmg);
        area = SpellUpgrades.scale(spell, AREA, BLAST);
        chain = perk("Chain Shot");
        hot = perk("Hot Shot");
        grape = perk("Grapeshot");
        monkey = perk("Powder Monkey");
        int n = SpellUpgrades.add(spell, COUNT, GUNS);
        for (int i = 0; i < n; i++)
            guns.add(new Gun(
                    piece("ghost_cannon", chest()), (i % 2 == 0 ? -1 : 1) * (1.9 + i / 2 * 1.15), .55 + i / 2 * .5));
    }

    static boolean cast(ServerPlayer p, double dmg) {
        var b = new Broadside(p, dmg);
        b.sound(p.position(), SoundEvents.WOOD_PLACE, 2, .5f);
        b.sound(p.position(), SoundEvents.CHAIN_PLACE, 1.6f, .6f);
        SpellKit.atFeet(p, dust(0x7FE8D8, 1.4), ParticleTypes.SOUL, 10);
        return true;
    }

    private Vec3 chest() {
        return owner.position().add(0, 1.1, 0);
    }

    @Override
    boolean step() {
        Vec3 aim = mark(REACH), side = right(ahead(owner)), fore = ahead(owner);
        int all = guns.size() * ROUNDS;
        boolean over = last >= 0 && age > last + 14;
        for (int i = 0; i < guns.size(); i++) {
            var g = guns.get(i);
            g.at = chest().add(side.scale(g.side))
                    .add(0, g.up + Math.sin(age * .12 + i) * .05, 0)
                    .add(fore.scale(1.5 + Math.abs(g.side) * .45)); // Ahead of the eye, or you would never see them.
            g.dir = aim.subtract(g.at).normalize();
            g.fired++;
            double kick = g.fired < 6 ? .55 * (1 - g.fired / 6.0) : 0;
            double size = .95 * (over ? Math.max(0, 1 - (age - last - 14) / 8.0) : spring((age - i) / 9.0));
            put(g.model, g.at.subtract(g.dir.scale(kick)), facing(g.dir), size);
            if (age % 6 == i % 6) puff(ParticleTypes.SOUL_FIRE_FLAME, g.at, 1, .2, .1, .2, .005);
        }
        if (shots < all) {
            if (age >= next) {
                fire(guns.get(shots % guns.size()), 1);
                shots++;
                next = age + (shots == all ? HUSH : BEAT);
            }
        } else if (last < 0) {
            if (age == next - 6) sound(chest(), SoundEvents.TNT_PRIMED, 1.4f, 1.4f);
            if (age >= next) {
                last = age;
                for (var g : guns) fire(g, 1);
                sound(chest(), SoundEvents.GENERIC_EXPLODE.value(), 2, .7f);
            }
        }
        balls.removeIf(b -> !fly(b));
        return !balls.isEmpty() || last < 0 || age < last + 22;
    }

    private void fire(Gun g, double worth) {
        g.fired = 0;
        Vec3 mouth = g.at.add(g.dir.scale(.9));
        balls.add(new Ball(piece("cannonball", mouth), mouth, g.dir.scale(SPEED), worth));
        sound(mouth, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1.5f, .55f + shots % 3 * .05f);
        puff(ParticleTypes.CAMPFIRE_COSY_SMOKE, mouth, 4, .12, .12, .12, .02);
        puff(ParticleTypes.SOUL_FIRE_FLAME, mouth, 8, .1, .1, .1, .05);
        if (!grape) return;
        for (var e : monsters(owner.position(), 5)) {
            hit(e, dmg * .3 * worth);
            SpellKit.throwFrom(e, owner.position(), .5, .15);
        }
    }

    private boolean fly(Ball b) {
        Vec3 to = b.at.add(b.vel);
        var wall = level.clip(new ClipContext(b.at, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner));
        boolean struck = wall.getType() != HitResult.Type.MISS;
        if (struck) to = wall.getLocation();
        for (var e : near(b.at.lerp(to, .5), SPEED + .5)) {
            var box = e.getBoundingBox().inflate(.35);
            if (box.clip(b.at, to).isEmpty() && !box.contains(b.at)) continue;
            to = SpellKit.chest(e);
            struck = true;
            break;
        }
        b.at = to;
        b.flown++;
        if (struck || b.flown * SPEED > REACH + 8) {
            burst(b);
            drop(b.model);
            return false;
        }
        put(b.model, b.at, facing(b.vel).rotateX(b.flown * .5f), .62);
        puff(ParticleTypes.SMOKE, b.at, 2, .05, .05, .05, .01);
        if (hot) puff(ParticleTypes.FLAME, b.at, 2, .1, .1, .1, .01);
        return true;
    }

    private void burst(Ball b) {
        for (var e : near(b.at, area)) {
            hit(e, dmg * b.worth);
            if (chain) Perks.root(e, owner, 24);
            if (hot) e.igniteForSeconds(4);
            SpellKit.throwFrom(e, b.at, .25, .12);
            if (monkey && !e.isAlive() && last < 0) {
                next = Math.min(next, age + 1);
                Perks.mana(owner, 3);
            }
        }
        puff(ParticleTypes.EXPLOSION, b.at, 1, 0, 0, 0, 0);
        puff(ParticleTypes.SOUL_FIRE_FLAME, b.at, 14, .4, .3, .4, .06);
        puff(dust(0x7FE8D8, 1.5), b.at, 10, area * .4, .3, area * .4, 0);
        sound(b.at, SoundEvents.GENERIC_EXPLODE.value(), .9f, 1.3f);
    }

    int guns() {
        return guns.size();
    }
}
