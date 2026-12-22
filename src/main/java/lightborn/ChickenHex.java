package lightborn;

import static lightborn.SpellUpgrades.Stat.DURATION;
import static lightborn.SpellUpgrades.Stat.REACH;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.chicken.ChickenSoundVariant;
import net.minecraft.world.entity.animal.chicken.ChickenSoundVariants;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * Chicken Hex (Chaos, Basic; Weaken until 2026-12-22, when the owner chose it for a rework: halving a monster's blows
 * was nothing anyone could see). The monster looked at is a chicken for eight seconds. It is still that monster, with
 * its health and its loot: only its mind is stopped, as {@link Freeze} stops it, and it is drawn as a chicken
 * ({@code FormView}) while this class walks it about. It harms nobody. Bosses are too mighty and are only weakened, as
 * the old spell did ({@link ChaosSpells#enfeeble}).
 */
public final class ChickenHex {
    private ChickenHex() {}

    static final int TICKS = 160;
    static final double REACHES = 24, FLOCK_REACH = 4;
    static final int FLOCK_MORE = 2, GROGGY = 80;

    private static final class Hex {
        final ServerPlayer owner;
        final CastContext.Cast cast = CastContext.current();
        final long until;
        final boolean brittle, groggy, egg;
        /** Sitting Duck: the first blow it takes is doubled. */
        boolean duck;

        double heading;
        int hop;
        boolean strolling;

        Hex(ServerPlayer p, long until) {
            owner = p;
            this.until = until;
            brittle = SpellKit.perk(p, Spell.ENFEEBLE, "Brittle");
            groggy = SpellKit.perk(p, Spell.ENFEEBLE, "Groggy");
            egg = SpellKit.perk(p, Spell.ENFEEBLE, "Rotten Egg");
            duck = SpellKit.perk(p, Spell.ENFEEBLE, "Sitting Duck");
        }
    }

    private static final Map<Mob, Hex> HEXED = new IdentityHashMap<>();

    /** Whether {@code e} is a chicken now (server side; a client asks {@link ModData#CHICKEN}). */
    public static boolean hexed(Entity e) {
        return e instanceof Mob m && HEXED.containsKey(m);
    }

    static int count() {
        return HEXED.size();
    }

    static boolean cast(ServerLevel level, ServerPlayer p) {
        LivingEntity target = Spells.lookTarget(p, SpellUpgrades.scale(Spell.ENFEEBLE, REACH, REACHES));
        if (target == null || !SpellKit.monster(p, target)) {
            SpellKit.say(p, "Look at a monster to turn it into a chicken");
            return false;
        }
        SpellKit.line(
                level,
                p.getEyePosition().add(p.getLookAngle().scale(2.5)),
                SpellKit.chest(target),
                new DustParticleOptions(0xFFE08A, 1f),
                .4);
        SpellKit.sound(level, p.position(), SoundEvents.ILLUSIONER_CAST_SPELL, .8f, 1.6f);
        if (!(target instanceof Mob first) || Cage.mighty(first)) {
            ChaosSpells.enfeeble(level, p, target);
            SpellKit.say(p, "Too mighty to be a chicken: it is weakened instead");
            return true;
        }
        List<Mob> flock = new ArrayList<>(List.of(first));
        if (SpellKit.perk(p, Spell.ENFEEBLE, "Whole Flock"))
            for (var e : Perks.nearestMonsters(p, target, target.position(), FLOCK_REACH, 16))
                if (flock.size() <= FLOCK_MORE && e instanceof Mob m && !Cage.mighty(m)) flock.add(m);
        long until = level.getGameTime() + SpellUpgrades.scaleInt(Spell.ENFEEBLE, DURATION, TICKS);
        for (var m : flock) {
            HEXED.put(m, new Hex(p, until));
            m.setAttached(ModData.CHICKEN, true);
            m.setTarget(null);
            m.getNavigation().stop();
            m.stopUsingItem();
            poof(level, m);
        }
        return true;
    }

    private static void poof(ServerLevel level, Mob m) {
        Vec3 at = m.position().add(0, m.getBbHeight() * .5, 0);
        level.sendParticles(ParticleTypes.POOF, at.x, at.y, at.z, 24, .35, m.getBbHeight() * .3, .35, .04);
        level.sendParticles(
                new ItemParticleOption(ParticleTypes.ITEM, Items.FEATHER), at.x, at.y, at.z, 22, .3, .4, .3, .12);
        SpellKit.sound(level, at, voice().hurtSound().value(), 1f, 1f);
        SpellKit.sound(level, at, SoundEvents.CHICKEN_EGG, 1f, .7f);
    }

    private static ChickenSoundVariant.ChickenSoundSet voice() {
        return SoundEvents.CHICKEN_SOUNDS
                .get(ChickenSoundVariants.SoundSet.CLASSIC)
                .adultSounds();
    }

    static void tick() {
        if (HEXED.isEmpty()) return;
        for (var en : List.copyOf(HEXED.entrySet())) {
            var m = en.getKey();
            var h = en.getValue();
            if (m.isRemoved() || !(m.level() instanceof ServerLevel level)) {
                HEXED.remove(m);
                m.removeAttached(ModData.CHICKEN);
            } else if (!m.isAlive() || level.getGameTime() >= h.until) change(level, m, h);
            else strut(level, m, h);
        }
    }

    /** One tick as a chicken: it wanders, hops up steps, flutters down slowly, and clucks. */
    private static void strut(ServerLevel level, Mob m, Hex h) {
        m.setTarget(null);
        m.resetFallDistance();
        m.ambientSoundTime = -80; // no groans out of a chicken
        if (m instanceof Creeper c) c.setSwellDir(-1);
        var random = m.getRandom();
        if (random.nextInt(45) == 0)
            SpellKit.sound(level, m.position(), voice().ambientSound().value(), .9f, 1f);
        if (m.isNoAi() || Freeze.frozen(m)) return;
        if (--h.hop <= 0) {
            h.hop = 12 + random.nextInt(24);
            h.heading = random.nextDouble() * Math.PI * 2;
            h.strolling = random.nextInt(4) != 0;
        }
        Vec3 v = m.getDeltaMovement();
        double y = v.y;
        if (!m.onGround()) {
            if (m.isNoGravity() || Math.abs(y) < .02) y -= .05; // what flies on its own comes down too
            y = Math.max(y, -.16);
        } else if (h.strolling && m.horizontalCollision) y = .38;
        boolean thrown = v.horizontalDistance() > .25;
        double go = h.strolling ? .1 : 0;
        m.setDeltaMovement(
                thrown ? new Vec3(v.x, y, v.z) : new Vec3(Math.cos(h.heading) * go, y, Math.sin(h.heading) * go));
        float yaw = (float) Math.toDegrees(h.heading) - 90;
        m.setYRot(yaw);
        m.setYBodyRot(yaw);
        m.setYHeadRot(yaw);
        m.setXRot(0);
    }

    /** It is itself again, or died a chicken. */
    private static void change(ServerLevel level, Mob m, Hex h) {
        HEXED.remove(m);
        m.removeAttached(ModData.CHICKEN);
        poof(level, m);
        if (h.owner.isRemoved() || h.owner.level() != level) return;
        if (h.groggy && m.isAlive())
            m.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, GROGGY, 3, false, true, true), h.owner);
        if (!h.egg) return;
        Vec3 at = m.position().add(0, .4, 0);
        for (var e : Perks.nearestMonsters(h.owner, null, at, 3, 32))
            Spells.hit(h.owner, e, Perks.flat(h.owner, 4, Spell.ENFEEBLE, h.cast), Spell.ENFEEBLE, h.cast);
        level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z, 2, .4, .2, .4, 0);
        level.sendParticles(
                new ItemParticleOption(ParticleTypes.ITEM, Items.EGG), at.x, at.y, at.z, 40, .5, .3, .5, .2);
        SpellKit.sound(level, at, SoundEvents.TURTLE_EGG_BREAK, 1.2f, .7f);
        SpellKit.sound(level, at, SoundEvents.GENERIC_EXPLODE.value(), .5f, 1.7f);
    }

    /** Before armour: a chicken harms nobody, and Brittle and Sitting Duck make it easier to harm. */
    static float incoming(LivingEntity target, Entity by, float amount) {
        if (by != target && hexed(by)) return 0;
        var h = target instanceof Mob m ? HEXED.get(m) : null;
        if (h == null) return amount;
        if (h.brittle) amount *= 1.15f;
        if (h.duck && by instanceof ServerPlayer) {
            h.duck = false;
            amount *= 2;
        }
        return amount;
    }

    static void clear() {
        HEXED.keySet().forEach(m -> m.removeAttached(ModData.CHICKEN));
        HEXED.clear();
    }
}
