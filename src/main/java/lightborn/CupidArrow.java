package lightborn;

import static lightborn.SpellUpgrades.Stat.DURATION;
import static lightborn.SpellUpgrades.Stat.REACH;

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
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * Cupid's Arrow (Chaos, Uncommon, 2026-12-22). A winged gold arrow. The monster it strikes falls for you: for eight
 * seconds a heart beats over its head and it fights the monsters round it instead. A boss only feels the point.
 */
final class CupidArrow extends SpellShow {
    static final int CHARM = 160;
    static final double SPEED = 1.7, FLIES = 32, SIGHT = 14;

    /** Every monster in love now, and how long it lasts. */
    private static final Map<Mob, Love> LOVERS = new HashMap<>();

    private static final class Love {
        final Display.ItemDisplay heart;
        final int until;
        int beat;

        Love(Display.ItemDisplay heart, int until) {
            this.heart = heart;
            this.until = until;
        }
    }

    private final Display.ItemDisplay arrow;
    private final double flies;
    private final int charm;
    private final boolean heartbreak, twice, blind, tender;
    private final List<Mob> mine = new ArrayList<>();
    private Vec3 at, dir;
    private double flown;
    private boolean landed;

    private CupidArrow(ServerPlayer p, double dmg) {
        super(Spell.CUPID_ARROW, p, dmg);
        at = SpellKit.ahead(p);
        dir = SpellKit.aim(level, p, 48).subtract(at).normalize();
        flies = SpellUpgrades.scale(spell, REACH, FLIES);
        charm = SpellUpgrades.scaleInt(spell, DURATION, CHARM);
        heartbreak = perk("Heartbreak");
        twice = perk("Double Date");
        blind = perk("Blind Love");
        tender = perk("Tender Hearted");
        arrow = piece("cupid_arrow", at);
    }

    static boolean cast(ServerPlayer p, double dmg) {
        var c = new CupidArrow(p, dmg);
        c.sound(p.position(), SoundEvents.ARROW_SHOOT, 1.2f, 1.4f);
        c.sound(p.position(), SoundEvents.NOTE_BLOCK_HARP.value(), 1.2f, 1.5f);
        SpellKit.atFeet(p, dust(0xFF8AB8, 1.3), ParticleTypes.HEART, 3);
        return true;
    }

    @Override
    boolean step() {
        if (!landed) return fly();
        mine.removeIf(m -> !love(m));
        return !mine.isEmpty();
    }

    @Override
    void end() {
        for (var m : mine) forget(m);
    }

    private boolean fly() {
        Vec3 next = at.add(dir.scale(SPEED));
        var wall = level.clip(new net.minecraft.world.level.ClipContext(
                at,
                next,
                net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE,
                owner));
        LivingEntity struck = null;
        for (var e : near(at.lerp(next, .5), SPEED)) {
            if (e.getBoundingBox().inflate(.4).clip(at, next).isEmpty()
                    && !e.getBoundingBox().inflate(.4).contains(at)) continue;
            struck = e;
            break;
        }
        if (struck != null) {
            smite(struck);
            if (twice) {
                var first = struck;
                var second = monsters(struck.position(), 8).stream()
                        .filter(e -> e != first)
                        .findFirst();
                second.ifPresent(e -> {
                    SpellKit.line(level, SpellKit.chest(first), SpellKit.chest(e), dust(0xFF8AB8, 1.2), .3);
                    smite(e);
                });
            }
            landed = true;
            drop(arrow);
            return !mine.isEmpty();
        }
        flown += SPEED;
        if (wall.getType() != HitResult.Type.MISS || flown > flies) {
            puff(ParticleTypes.HEART, at, 4, .3, .3, .3, 0);
            return false;
        }
        at = next;
        double flap = 1 + Math.sin(age * 1.6) * .3;
        put(arrow, at, facing(dir), 1.1 * flap, 1.1, 1.1);
        puff(dust(0xFFB0D0, 1.1), at.subtract(dir.scale(.5)), 3, .06, .06, .06, 0);
        puff(ParticleTypes.END_ROD, at.subtract(dir.scale(.7)), 1, .03, .03, .03, .005);
        return true;
    }

    private void smite(LivingEntity e) {
        boolean boss = SpellKit.mighty(e);
        hit(e, boss ? dmg * 3 : dmg);
        puff(ParticleTypes.HEART, SpellKit.chest(e), 8, .4, .5, .4, 0);
        sound(e.position(), SoundEvents.ARROW_HIT_PLAYER, 1.2f, 1.2f);
        if (boss || !(e instanceof Mob m) || !m.isAlive() || !SpellKit.monster(owner, m) || LOVERS.containsKey(m))
            return;
        LOVERS.put(m, new Love(piece("cupid_heart", crown(m)), age + charm));
        mine.add(m);
        m.setTarget(null);
        if (tender) m.addEffect(new MobEffectInstance(MobEffects.REGENERATION, charm, 1), owner);
    }

    private static Vec3 crown(Mob m) {
        return m.position().add(0, m.getBbHeight() + .55, 0);
    }

    /** One tick of one monster's love; false once it is over. */
    private boolean love(Mob m) {
        var l = LOVERS.get(m);
        if (l == null) return false;
        if (!m.isAlive() || m.isRemoved() || age >= l.until) {
            if (m.isAlive()) part(m);
            forget(m);
            return false;
        }
        double beat = Math.pow(Math.max(0, Math.sin(++l.beat * .32)), 6) * .28,
                left = Math.min(1, (l.until - age) / 20.0);
        put(
                l.heart,
                crown(m).add(0, Math.sin(l.beat * .1) * .06, 0),
                new Quaternionf().rotationY(l.beat * .09f),
                (.62 + beat) * (.4 + .6 * left));
        LivingEntity rival = null;
        for (var e : monsters(m.position(), SIGHT)) {
            if (e == m || LOVERS.containsKey(e)) continue;
            rival = e;
            break;
        }
        aim(m, rival);
        if (rival != null && l.beat % 20 == 0 && rival instanceof Mob r && !SpellKit.mighty(r))
            aim(r, m); // and it fights back
        if (l.beat % 8 == 0) puff(ParticleTypes.HEART, crown(m), 1, .3, .1, .3, 0);
        return true;
    }

    /** Points a monster at another, goal-driven and brain-driven alike; null leaves it with nobody to fight. */
    private static void aim(Mob m, LivingEntity at) {
        if (m.getTarget() != at) m.setTarget(at);
        if (!m.getBrain().checkMemory(MemoryModuleType.ATTACK_TARGET, MemoryStatus.REGISTERED)) return;
        if (at == null) m.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
        else m.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET, at);
    }

    /** It wakes up: Heartbreak makes that hurt, it and whoever is near. */
    private void part(Mob m) {
        aim(m, null);
        sound(m.position(), SoundEvents.GLASS_BREAK, .8f, 1.5f);
        puff(dust(0xE0386A, 1.4), crown(m), 14, .3, .2, .3, 0);
        if (!heartbreak) return;
        for (var e : near(SpellKit.chest(m), 3)) hit(e, e == m ? dmg * 4 : dmg * 2);
        puff(ParticleTypes.DAMAGE_INDICATOR, SpellKit.chest(m), 12, .5, .5, .5, .2);
    }

    private void forget(Mob m) {
        var l = LOVERS.remove(m);
        if (l != null) drop(l.heart);
    }

    static boolean charmed(LivingEntity e) {
        return e instanceof Mob m && LOVERS.containsKey(m);
    }

    /** Blind Love: a charmed monster strikes its own kind twice as hard; and it never harms a player. */
    static float incoming(LivingEntity target, DamageSource source, float amount) {
        if (LOVERS.isEmpty() || !(source.getEntity() instanceof Mob m) || !LOVERS.containsKey(m)) return amount;
        if (target instanceof net.minecraft.world.entity.player.Player) return 0;
        for (var c : running(CupidArrow.class)) if (c.blind && c.mine.contains(m)) return amount * 2;
        return amount;
    }
}
