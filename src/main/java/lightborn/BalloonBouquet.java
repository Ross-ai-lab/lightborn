package lightborn;

import static lightborn.SpellUpgrades.Stat.AREA;
import static lightborn.SpellUpgrades.Stat.COUNT;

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
import org.joml.Quaternionf;

/**
 * Balloon Bouquet (Chaos, Epic, 2026-12-23). A balloon ties itself to every monster round the spot. Up they go, kicking,
 * out of reach and out of the fight; then the balloons burst one by one and down they come. What is too mighty to lift
 * keeps its balloon until it bursts in its face.
 */
final class BalloonBouquet extends SpellShow {
    static final int BUNCH = 6, RISE = 44, BETWEEN = 5;
    static final double ROUND = 5, HEIGHT = 7;

    private static final class Tied {
        final LivingEntity e;
        final Display.ItemDisplay model;
        final boolean heavy;
        final double base;
        final int popAt;
        boolean popped, down;
        int fell;

        Tied(LivingEntity e, Display.ItemDisplay model, int popAt) {
            this.e = e;
            this.model = model;
            this.popAt = popAt;
            heavy = SpellKit.mighty(e);
            base = e.getY();
        }
    }

    private final List<Tied> all = new ArrayList<>();
    private final double height;
    private final boolean high, confetti, loaded, party;

    private BalloonBouquet(ServerPlayer p, Vec3 at, List<LivingEntity> who, double dmg) {
        super(Spell.BALLOON_BOUQUET, p, dmg);
        high = perk("Sky High");
        confetti = perk("Confetti");
        loaded = perk("Loaded Balloons");
        party = perk("Party Favours");
        height = high ? HEIGHT * 1.5 : HEIGHT;
        int i = 0;
        for (var e : who) {
            all.add(new Tied(e, piece("balloon_" + i % 4, SpellKit.chest(e)), RISE + i * BETWEEN));
            if (!SpellKit.mighty(e)) SpellKit.daze(e, p, RISE + i * BETWEEN + 10);
            i++;
        }
    }

    static boolean cast(ServerPlayer p, double dmg) {
        Vec3 at = SpellKit.groundAim(p, 24);
        if (at == null) return false;
        double r = SpellUpgrades.scale(Spell.BALLOON_BOUQUET, AREA, ROUND);
        var who = p.level()
                .getEntitiesOfClass(
                        LivingEntity.class,
                        new net.minecraft.world.phys.AABB(at, at).inflate(r, r * .8, r),
                        e -> Spells.canHitArea(p, e) && !(e instanceof net.minecraft.world.entity.player.Player));
        who.sort(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(at)));
        int n = SpellUpgrades.add(Spell.BALLOON_BOUQUET, COUNT, BUNCH);
        var b = new BalloonBouquet(p, at, List.copyOf(who.subList(0, Math.min(n, who.size()))), dmg);
        Spells.ring(p.level(), at.add(0, .2, 0), r, dust(0xFF7090, 1.5));
        for (int c : new int[] {0xE8343E, 0x3684F0, 0xFAC832, 0x3CBE5A})
            b.puff(dust(c, 1.6), at.add(0, .6, 0), 10, r * .4, .4, r * .4, 0);
        b.sound(at, SoundEvents.BREEZE_JUMP, 1.2f, 1.6f);
        b.sound(at, SoundEvents.NOTE_BLOCK_FLUTE.value(), 1.4f, 1.5f);
        SpellKit.atFeet(p, dust(0xFFD060, 1.3), ParticleTypes.FIREWORK, 6);
        return true;
    }

    @Override
    boolean step() {
        boolean on = false;
        for (var t : all) on |= !t.down && carry(t);
        return on;
    }

    private boolean carry(Tied t) {
        var e = t.e;
        if (!t.popped) {
            if (!e.isAlive() || e.level() != level) {
                drop(t.model);
                return !(t.down = true);
            }
            double k = smooth(age / (double) RISE), sway = Math.sin(age * .11 + t.popAt) * .03;
            if (!t.heavy) {
                double want = t.base + height * k - e.getY();
                e.setDeltaMovement(sway, Math.clamp(want * .35, -.1, .5) + .08, sway * .7);
                e.needsSync = true;
                e.resetFallDistance();
            }
            Vec3 tie = e.position().add(0, e.getBbHeight() + 1.35, 0);
            double swell = spring(age / 10.0) * (age > t.popAt - 8 ? 1 + .3 * (age - t.popAt + 8) / 8.0 : 1);
            put(
                    t.model,
                    tie,
                    new Quaternionf().rotationXYZ((float) sway * 3, age * .03f, (float) sway * 4),
                    1.5 * swell);
            if (age % 10 == t.popAt % 10) puff(ParticleTypes.CLOUD, e.position(), 1, .1, 0, .1, .01);
            if (age >= t.popAt) pop(t, tie);
            return true;
        }
        t.fell++;
        if (!e.isAlive()) return !(t.down = true);
        if (!e.onGround() && !e.isInWater() && t.fell < 50) {
            if (t.fell % 2 == 0) puff(ParticleTypes.CLOUD, e.position().add(0, e.getBbHeight(), 0), 1, .1, .1, .1, 0);
            if (e.getDeltaMovement().y > -1.1) SpellKit.push(e, new Vec3(0, -.09, 0));
            return true;
        }
        t.down = true;
        e.resetFallDistance();
        hit(e, high ? dmg * 1.5 : dmg);
        puff(ParticleTypes.POOF, e.position(), 10, .4, .05, .4, .05);
        sound(e.position(), SoundEvents.GENERIC_BIG_FALL, 1.3f, .8f);
        if (party && !e.isAlive()) Perks.mana(owner, 5);
        return false;
    }

    private void pop(Tied t, Vec3 at) {
        t.popped = true;
        drop(t.model);
        hit(t.e, t.heavy ? dmg * 2 : dmg);
        t.e.resetFallDistance();
        puff(ParticleTypes.FIREWORK, at, 18, .1, .1, .1, .16);
        for (int c : new int[] {0xE8343E, 0x3684F0, 0xFAC832}) puff(dust(c, 1.2), at, 5, .4, .4, .4, 0);
        sound(at, SoundEvents.FIREWORK_ROCKET_BLAST, 1.3f, 1.5f);
        if (loaded || confetti)
            for (var o : near(t.e.position(), 4)) {
                if (o == t.e) continue;
                if (loaded) hit(o, dmg * .5);
                if (confetti) {
                    o.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 2), owner);
                    o.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 60, 0), owner);
                }
            }
        if (party && !t.e.isAlive()) Perks.mana(owner, 5);
        if (t.heavy) t.down = true;
    }

    int aloft() {
        return (int) all.stream().filter(t -> !t.popped).count();
    }
}
