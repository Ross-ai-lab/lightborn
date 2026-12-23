package lightborn;

import static lightborn.SpellUpgrades.Stat.DURATION;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * Vanishing Act (Chaos, Epic, 2026-12-23). A red curtain sweeps round you, and when it opens only a cardboard magician
 * stands there. Every monster near goes for him while nobody sees you, until you strike or he goes off in a cloud of
 * confetti that leaves them reeling.
 */
final class VanishingAct extends SpellShow {
    static final int CLOSE = 7, HIDDEN = 100, REEL = 50;
    static final double DRAW = 16, PUFF = 4.5;

    private record Card(Display.ItemDisplay model, Vec3 at) {}

    private final Vec3 stage;
    private final int hidden;
    private final boolean sleight, blind;
    private final Display.ItemDisplay[] curtain = new Display.ItemDisplay[8];
    private final List<Card> cards = new ArrayList<>();
    private final float yaw;
    private boolean seen, burst;

    private VanishingAct(ServerPlayer p) {
        super(Spell.VANISHING_ACT, p, 0);
        stage = p.position();
        yaw = (float) Math.toRadians(-p.getYRot());
        hidden = SpellUpgrades.scaleInt(spell, DURATION, HIDDEN);
        sleight = perk("Sleight of Hand");
        blind = perk("Pie in the Face");
        for (int i = 0; i < curtain.length; i++) curtain[i] = piece("stage_curtain", stage);
        cards.add(new Card(piece("card_magician", stage), stage));
        if (perk("Two of You")) {
            Vec3 other = SpellKit.floor(level, stage.add(ahead(p).scale(6)).add(0, 1.5, 0), 6);
            cards.add(new Card(piece("card_magician", other), other));
        }
        if (perk("Escape Artist")) {
            SpellKit.cleanse(p);
            p.clearFire();
        }
        if (perk("Rabbit from the Hat")) p.heal(6);
        if (perk("Swift Exit"))
            p.addEffect(new MobEffectInstance(MobEffects.SPEED, hidden + CLOSE, 2, false, false, true));
        p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, hidden + CLOSE, 0, false, false, true));
    }

    static boolean cast(ServerPlayer p) {
        for (var old : running(VanishingAct.class)) if (old.owner == p) old.stop();
        var v = new VanishingAct(p);
        v.sound(v.stage, SoundEvents.ARMOR_EQUIP_LEATHER.value(), 2, .6f);
        v.sound(v.stage, SoundEvents.NOTE_BLOCK_SNARE.value(), 1.6f, 1);
        return true;
    }

    @Override
    void end() {
        if (!seen) reveal();
    }

    private void reveal() {
        seen = true;
        owner.removeEffect(MobEffects.INVISIBILITY);
        puff(ParticleTypes.POOF, SpellKit.chest(owner), 8, .3, .5, .3, .02);
    }

    @Override
    boolean step() {
        drapes();
        int left = hidden + CLOSE - age;
        for (var c : cards) {
            if (c.model == null || burst) continue;
            double up = spring((age - CLOSE + 3) / 6.0),
                    rock = Math.sin(age * .5) * .07 + (left < 16 ? Math.sin(age * 2.4) * .12 : 0);
            put(
                    c.model,
                    c.at.add(0, .95 * up, 0),
                    new Quaternionf().rotationY(yaw).rotateZ((float) rock),
                    1.9 * up);
        }
        if (!burst && age % 4 == 0) hide();
        if (age == CLOSE) {
            sound(stage, SoundEvents.ILLUSIONER_MIRROR_MOVE, 1.4f, 1.1f);
            sound(stage, SoundEvents.NOTE_BLOCK_PLING.value(), 1.4f, 1.6f);
        }
        if (left <= 0 && !burst) finale();
        return !burst || age < hidden + CLOSE + 4;
    }

    /** Eight lengths of velvet sweep in to a closed ring, hold a blink, and fall away. */
    private void drapes() {
        if (age > 24) return;
        double shut = smooth(age / (double) CLOSE), open = smooth((age - 13) / 10.0), r = 2.4 - 1.3 * shut + 1.8 * open;
        for (int i = 0; i < curtain.length; i++) {
            Vec3 out = round(i * Math.PI / 4 + age * .16);
            double tall = 2.7 * shut * (1 - open);
            put(
                    curtain[i],
                    stage.add(out.scale(r)).add(0, tall / 2, 0),
                    facing(out),
                    1.05 * (1 - open * .6),
                    Math.max(.01, tall),
                    1);
        }
        if (age == 24) for (var c : curtain) drop(c);
    }

    /** Nobody looks at you; everybody looks at him. */
    private void hide() {
        for (var c : cards)
            for (var e : monsters(c.at, DRAW)) {
                if (!(e instanceof Mob m) || SpellKit.mighty(e) || Cage.caged(m) || SummonSpells.thrallOwner(m) != null)
                    continue;
                if (!seen || m.getTarget() != owner) m.setTarget(null);
                if (seen && m.getTarget() == owner) continue;
                if (m.distanceToSqr(c.at) > 4) m.getNavigation().moveTo(c.at.x, c.at.y, c.at.z, 1.1);
                else {
                    m.getNavigation().stop();
                    if (age % 20 == 0) {
                        m.swing(
                                net.minecraft.world.InteractionHand.MAIN_HAND,
                                net.minecraft.world.item.component.SwingAnimation.DEFAULT,
                                false);
                        sound(c.at, SoundEvents.ARMOR_STAND_HIT, .8f, 1);
                    }
                }
                m.getLookControl().setLookAt(c.at.x, c.at.y + 1.4, c.at.z);
            }
        // Whoever still has you in mind from farther off forgets you too.
        if (!seen)
            for (var e : monsters(owner.position(), 24))
                if (e instanceof Mob m && !SpellKit.mighty(e) && m.getTarget() == owner) m.setTarget(null);
    }

    private void finale() {
        burst = true;
        if (!seen) reveal();
        for (var c : cards) {
            drop(c.model);
            Vec3 mid = c.at.add(0, 1.1, 0);
            for (int col : new int[] {0xE8343E, 0x3684F0, 0xFAC832, 0x3CBE5A, 0xF080D0})
                puff(dust(col, 1.5), mid, 22, 1.4, .9, 1.4, 0);
            puff(ParticleTypes.FIREWORK, mid, 40, .2, .3, .2, .2);
            sound(mid, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1.6f, 1.2f);
            sound(mid, SoundEvents.VILLAGER_CELEBRATE, 1, 1.2f);
            for (var e : monsters(c.at, PUFF)) {
                SpellKit.throwFrom(e, c.at, .7, .3);
                if (SpellKit.mighty(e)) continue;
                SpellKit.daze(e, owner, blind ? REEL * 2 : REEL);
                if (blind) e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, REEL * 2, 0), owner);
            }
        }
    }

    /** The first blow out of hiding gives you away. */
    static float incoming(LivingEntity e, DamageSource source, float amount) {
        if (!(source.getEntity() instanceof ServerPlayer p) || e == p) return amount;
        for (var v : running(VanishingAct.class)) {
            if (v.owner != p || v.seen) continue;
            v.reveal();
            if (v.sleight) return amount * 2;
        }
        return amount;
    }

    boolean unseen() {
        return !seen;
    }
}
