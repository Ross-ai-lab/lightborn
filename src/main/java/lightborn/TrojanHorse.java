package lightborn;

import static lightborn.SpellUpgrades.Stat.AREA;
import static lightborn.SpellUpgrades.Stat.DURATION;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * Trojan Horse (Summon, Legendary, 2026-12-22). A great wooden horse rolls out on its wheels and stands there, and
 * every monster near comes to see what it is. Then its flanks burst, and the soldiers hidden inside run down whoever
 * came to look.
 */
final class TrojanHorse extends SpellShow {
    static final int ROLL = 22, LURE = 90, SOLDIERS = 5, STRIKES = 3, REST = 12;
    static final double DRAW = 13, BLAST = 5;

    private static final class Soldier {
        final Display.ItemDisplay model;
        Vec3 at, from, face;
        LivingEntity prey;
        int run, struck;

        Soldier(Display.ItemDisplay model, Vec3 at, Vec3 face) {
            this.model = model;
            this.at = from = at;
            this.face = face;
        }
    }

    private record Plank(Display.ItemDisplay model, Vec3 from, Vec3 vel, int spin) {}

    private final Vec3 start, stand, dir;
    private final int lure, burstAt;
    private final double area;
    private final boolean fire, spoils, oak;
    private final Display.ItemDisplay horse, frontWheels, backWheels;
    private final List<Soldier> soldiers = new ArrayList<>();
    private final List<Plank> planks = new ArrayList<>();
    private final int army;

    private TrojanHorse(ServerPlayer p, Vec3 stand, double dmg) {
        super(Spell.TROJAN_HORSE, p, dmg);
        this.stand = stand;
        dir = ahead(p);
        start = SpellKit.floor(
                level,
                stand.subtract(dir.scale(Math.min(7, stand.distanceTo(p.position()) - 1)))
                        .add(0, 1.2, 0),
                6);
        lure = SpellUpgrades.scaleInt(spell, DURATION, LURE);
        burstAt = ROLL + lure;
        area = SpellUpgrades.scale(spell, AREA, 1);
        fire = perk("Greek Fire");
        spoils = perk("Hollow Victory");
        oak = perk("Splintered Oak");
        army = SOLDIERS + (perk("Bigger Army") ? 3 : 0);
        horse = piece("trojan_horse", start);
        frontWheels = piece("trojan_wheels", start);
        backWheels = piece("trojan_wheels", start);
    }

    static boolean cast(ServerPlayer p, double dmg) {
        Vec3 at = SpellKit.groundAim(p, 18);
        if (at == null) return false;
        if (at.distanceTo(p.position()) < 4)
            at = SpellKit.floor(p.level(), p.position().add(ahead(p).scale(5)).add(0, 1.2, 0), 6);
        var h = new TrojanHorse(p, at, dmg);
        h.sound(h.start, SoundEvents.WOOD_PLACE, 2f, .5f);
        SpellKit.atFeet(p, dust(0xC79A5A, 1.4), ParticleTypes.CRIT, 10);
        return true;
    }

    @Override
    boolean step() {
        if (age <= burstAt) {
            double k = smooth(age / (double) ROLL), size = 2 * spring(age / 9.0);
            Vec3 at = start.lerp(stand, k);
            double shudder = age > burstAt - 16 ? .05 * (age - burstAt + 16) / 16.0 : 0;
            var turn =
                    facing(dir).rotateZ((float) (Math.sin(age * 2.6) * shudder + Math.sin(age * .7) * .02 * (1 - k)));
            put(horse, at.add(0, 1.5 * size, 0), turn, size);
            float roll = (float) (start.distanceTo(stand) * k / 1.1);
            for (int i = 0; i < 2; i++)
                put(
                        i == 0 ? frontWheels : backWheels,
                        at.add(dir.scale((i == 0 ? .82 : -.82) * size)).add(0, .3 * size, 0),
                        new Quaternionf(turn).rotateX(roll),
                        size);
            if (age < ROLL) {
                if (age % 5 == 0) sound(at, SoundEvents.WOOD_STEP, 1.8f, .5f);
                puff(ParticleTypes.CAMPFIRE_COSY_SMOKE, at.add(0, .2, 0), 1, .6, .1, .6, .01);
            } else draw(at);
            if (age > burstAt - 16 && age % 4 == 0) sound(at, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, .9f, .7f);
            if (age == burstAt) burst();
            return true;
        }
        int t = age - burstAt;
        for (var q : planks) {
            Vec3 at = q.from.add(q.vel.scale(t)).add(0, -.032 * t * t, 0);
            boolean down = at.y < stand.y + .1;
            put(
                    q.model,
                    down ? new Vec3(at.x, stand.y + .1, at.z) : at,
                    new Quaternionf()
                            .rotationXYZ(t * .22f * (down ? 0 : 1) + q.spin, q.spin, t * .17f * (down ? 0 : 1)),
                    1.4 * (t > 30 ? Math.max(0, 1 - (t - 30) / 12.0) : 1));
        }
        boolean fighting = false;
        for (var s : soldiers) fighting |= fight(s, t);
        return fighting || t < 42;
    }

    /** The horse is all a monster can think about: it leaves you, walks to it and stands about. */
    private void draw(Vec3 at) {
        if (age % 5 != 0) return;
        for (var e : monsters(at, DRAW * area)) {
            if (!(e instanceof Mob m) || SpellKit.mighty(e) || Cage.caged(m) || SummonSpells.thrallOwner(m) != null)
                continue;
            m.setTarget(null);
            if (m.distanceToSqr(at) > 7) m.getNavigation().moveTo(at.x, at.y, at.z, 1.15);
            else m.getNavigation().stop();
            m.getLookControl().setLookAt(at.x, at.y + 3, at.z);
        }
        if (age % 30 == 0) {
            sound(at, SoundEvents.HORSE_AMBIENT, 1.4f, .5f);
            Spells.ring(level, at.add(0, .2, 0), 2.4, dust(0xE8C98A, 1.4));
        }
    }

    private void burst() {
        drop(horse);
        drop(frontWheels);
        drop(backWheels);
        Vec3 mid = stand.add(0, 2.6, 0);
        for (var e : near(stand.add(0, 1, 0), BLAST * area)) {
            hit(e, dmg * 1.5);
            if (fire) e.igniteForSeconds(6);
            if (oak) Perks.root(e, owner, 40);
            SpellKit.throwFrom(e, stand, .5, .35);
        }
        for (int i = 0; i < 14; i++) {
            Vec3 out = round(i * 2.4);
            planks.add(new Plank(
                    piece(i % 4 == 0 ? "trojan_wheels" : "trojan_plank", mid),
                    mid.add(out.scale(.6)),
                    out.scale(.16 + i % 3 * .07).add(0, .28 + i % 4 * .06, 0),
                    i));
        }
        puff(
                new BlockParticleOption(ParticleTypes.BLOCK, Blocks.OAK_PLANKS.defaultBlockState()),
                mid,
                160,
                1.1,
                1.3,
                1.1,
                .3);
        puff(ParticleTypes.EXPLOSION, mid, 4, .8, .8, .8, 0);
        if (fire) {
            puff(ParticleTypes.FLAME, mid, 120, 1, 1, 1, .25);
            puff(dust(0x5BE08A, 2), mid, 60, 1.6, 1.2, 1.6, 0);
        }
        sound(mid, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, 2f, .6f);
        sound(mid, SoundEvents.GENERIC_EXPLODE.value(), 1.2f, 1.1f);
        sound(mid, SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(1).value(), 1.6f, 1f);
        for (int i = 0; i < army; i++) {
            Vec3 out = round(i * Math.PI * 2 / army + .5);
            var s = new Soldier(piece("trojan_soldier", stand), stand.add(out.scale(1.2)), out);
            s.run = -i * 2;
            soldiers.add(s);
        }
    }

    /** One soldier: picks someone, runs him down in a few strides, strikes, draws breath, and goes for the next. */
    private boolean fight(Soldier s, int t) {
        if (s.struck >= STRIKES || t > 110) {
            s.run++;
            double left = Math.max(0, 1 - s.run / 10.0);
            put(
                    s.model,
                    s.at.add(0, 1.05 + (1 - left) * .8, 0),
                    facing(s.face),
                    1.25 * left,
                    1.25 * (2 - left) * Math.min(1, left * 3),
                    1.25 * left);
            if (left > 0) puff(ParticleTypes.SOUL, s.at.add(0, 1, 0), 1, .2, .5, .2, .02);
            else if (s.model != null) drop(s.model);
            return left > 0;
        }
        s.run++;
        if (s.prey == null && s.run >= 0) {
            var all = monsters(s.at, 16);
            if (all.isEmpty()) all = near(s.at, 6);
            if (!all.isEmpty()) {
                s.prey = all.get(Math.min(all.size() - 1, soldiers.indexOf(s) % 3));
                s.run = 0;
                s.from = s.at;
            } else if (s.run > 30) s.struck = STRIKES;
        }
        double lunge = 0, pop = Math.min(1, (t + 1) / 5.0);
        if (s.prey != null) {
            Vec3 to = s.prey.position().subtract(s.from).multiply(1, 0, 1);
            double far = Math.max(0, to.length() - 1.3 - s.prey.getBbWidth() / 2);
            int need = Math.max(3, (int) Math.ceil(far / .85));
            if (to.lengthSqr() > 1e-4) s.face = to.normalize();
            double k = Math.min(1, s.run / (double) need);
            Vec3 flat = s.from.add(s.face.scale(far * k));
            s.at = new Vec3(flat.x, s.from.y + (s.prey.getY() - s.from.y) * k, flat.z);
            lunge = k < 1 ? .25 : .6 * Math.max(0, 1 - (s.run - need) / 6.0);
            if (s.run == need) strike(s);
            if (s.run >= need + REST) {
                s.struck++;
                s.prey = null;
                s.run = s.struck >= STRIKES ? 0 : -1;
            }
        }
        double jog = s.prey != null ? Math.abs(Math.sin(t * .9)) * .14 : 0;
        put(s.model, s.at.add(0, 1.2 + jog, 0), facing(s.face).rotateX((float) lunge), 1.25 * pop);
        if (t % 3 == 0) puff(ParticleTypes.SOUL_FIRE_FLAME, s.at.add(0, .2, 0), 1, .2, .05, .2, .005);
        return true;
    }

    private void strike(Soldier s) {
        if (!s.prey.isAlive()) return;
        hit(s.prey, dmg);
        puff(ParticleTypes.SWEEP_ATTACK, SpellKit.chest(s.prey).subtract(s.face.scale(.5)), 1, 0, 0, 0, 0);
        puff(ParticleTypes.CRIT, SpellKit.chest(s.prey), 10, .3, .4, .3, .2);
        sound(s.at, SoundEvents.PLAYER_ATTACK_SWEEP, 1.1f, .8f);
        sound(s.at, SoundEvents.TRIDENT_HIT, .8f, 1f);
        if (spoils && !s.prey.isAlive()) {
            Perks.mana(owner, 5);
            owner.heal(1);
        }
    }
}
