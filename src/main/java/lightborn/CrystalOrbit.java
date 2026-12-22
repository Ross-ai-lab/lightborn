package lightborn;

import static lightborn.SpellUpgrades.Stat.COUNT;
import static lightborn.SpellUpgrades.Stat.DURATION;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * Crystal Orbit (Arcane, Legendary; reworked 2026-12-22 at the owner's choice: three crystals that each struck once and
 * were gone made it a lesser Blade Ring). Six great crystals wheel round the caster. Each is a shield or a missile, never
 * both: a monster's shot that comes at the caster is met by the nearest crystal, which breaks on it; a second cast draws
 * what is left into a ring before the caster's eyes and hurls it, spiralling, where the caster looks. Crystals nobody
 * hurls go by themselves when the time is up, so waiting never wastes them. It was Runic Orbit, with letters on stone
 * slabs, until the owner recalled the ban the same day: no runes in Lightborn, in words or in art.
 */
final class CrystalOrbit extends SpellShow {
    static final int CRYSTALS = 6, LIFE = 200, RISE = 8, GATHER = 8, READY = 12, BRUSH_WAIT = 20;
    static final double RADIUS = 2.5, SPEED = 1.35, FLIES = 36, GUARD = 4, BEND = 7, BRUSH = .3;
    private static final double SIZE = 1.15, RING = 1.45, RING_AHEAD = 3.1;
    private static final DustParticleOptions TRAIL = new DustParticleOptions(0xA070FF, 1f);

    private final int life;
    private final boolean seek, burst, wake, siphon;
    private final double radius;
    private final Display.ItemDisplay[] crystals;
    private final Vec3[] at;
    private final Map<LivingEntity, Integer> brushed = new HashMap<>();
    private Display.ItemDisplay flare;
    private long pressed;
    /** The age it was hurled at, 0 while it still wheels. */
    private int hurled;

    private Vec3 heart, dir;
    private double flown, faceX, faceZ;

    private CrystalOrbit(ServerPlayer p, double dmg) {
        super(Spell.RUNIC_ORBIT, p, dmg);
        life = SpellUpgrades.scaleInt(spell, DURATION, LIFE);
        seek = perk("Seeking Crystals");
        burst = perk("Crystal Burst");
        wake = perk("Arcane Wake");
        siphon = perk("Siphoning Crystals");
        radius = RADIUS + .9 * (wheels(p) - 1); // a twinned wheel turns outside the first
        crystals = new Display.ItemDisplay[SpellUpgrades.add(spell, COUNT, CRYSTALS)];
        at = new Vec3[crystals.length];
        for (int i = 0; i < crystals.length; i++) {
            at[i] = p.position();
            crystals[i] = piece("orbit_crystal", p.position());
        }
        pressed = level.getGameTime();
        Vec3 look = p.getLookAngle();
        faceX = look.x;
        faceZ = look.z;
    }

    static boolean cast(ServerPlayer p, double dmg) {
        var w = new CrystalOrbit(p, dmg);
        rising(w.level, p.position());
        w.sound(p.position(), SoundEvents.AMETHYST_BLOCK_RESONATE, 1.2f, .8f);
        w.sound(p.position(), SoundEvents.BEACON_ACTIVATE, .6f, 1.8f);
        SpellKit.say(p, "Cast again to hurl the crystals");
        return true;
    }

    private static int wheels(ServerPlayer p) {
        int n = 0;
        for (var w : running(CrystalOrbit.class)) if (w.owner == p && w.hurled == 0) n++;
        return n;
    }

    /** Whether {@code p} has crystals wheeling that a second cast would hurl. */
    static boolean wheeling(ServerPlayer p) {
        return wheels(p) > 0;
    }

    /**
     * A second cast: hurls every crystal still wheeling, free and whatever the tome's cooldown. A button held down repeats
     * itself, so only a fresh press counts.
     */
    static boolean press(ServerPlayer p) {
        if (WardCombat.inside(p)) {
            WardCombat.warn(p);
            return false;
        }
        boolean any = false;
        long now = p.level().getGameTime();
        for (var w : running(CrystalOrbit.class)) {
            if (w.owner != p || w.hurled != 0) continue;
            boolean held = now - w.pressed <= 5 && now != w.pressed;
            w.pressed = now;
            if (held || w.age < READY) continue;
            w.hurl();
            any = true;
        }
        return any;
    }

    int left() {
        int n = 0;
        for (var r : crystals) if (r != null) n++;
        return n;
    }

    private void hurl() {
        hurled = age;
        flare = piece("crystal_flare", owner.getEyePosition());
        sound(owner.position(), SoundEvents.EVOKER_PREPARE_ATTACK, .8f, 1.6f);
        sound(owner.position(), SoundEvents.AMETHYST_BLOCK_RESONATE, 1.2f, 1.3f);
    }

    @Override
    boolean step() {
        if (left() == 0) return false;
        if (hurled == 0) {
            if (!owner.isAlive()) return false;
            wheel();
            guard();
            if (age >= life) hurl();
            return true;
        }
        int t = age - hurled;
        if (t <= GATHER) {
            if (!owner.isAlive()) return false;
            gather(t / (double) GATHER);
            return true;
        }
        return fly(t - GATHER);
    }

    @Override
    void end() {
        for (int i = 0; i < crystals.length; i++)
            if (crystals[i] != null) puff(ParticleTypes.REVERSE_PORTAL, at[i], 8, .1, .1, .1, .06);
    }

    // ---------------------------------------------------------------- wheeling

    /** Low before the caster's knees and high behind the head, so no crystal ever crosses the caster's own sight. */
    private Vec3 post(int i) {
        double a = age * .13 + i * Math.PI * 2 / crystals.length, len = Math.max(1e-4, Math.hypot(faceX, faceZ));
        double front = (Math.cos(a) * faceX + Math.sin(a) * faceZ) / len, up = smooth(age / (double) RISE);
        double r = radius * (.5 + .5 * up);
        return owner.position()
                .add(
                        Math.cos(a) * r,
                        .15 + (1.05 - front * .7 + Math.sin(age * .11 + i * 1.7) * .09) * up,
                        Math.sin(a) * r);
    }

    private void wheel() {
        Vec3 look = owner.getLookAngle();
        faceX += (look.x - faceX) * .2;
        faceZ += (look.z - faceZ) * .2;
        double size = SIZE * spring(age / (double) RISE);
        for (int i = 0; i < crystals.length; i++) {
            if (crystals[i] == null) continue;
            at[i] = post(i);
            Vec3 out = at[i].subtract(owner.position()).multiply(1, 0, 1);
            var turn = facing(out.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : out.normalize())
                    .rotateZ((float) (Math.sin(age * .09 + i) * .22))
                    .rotateY((float) (age * .1 + i));
            put(crystals[i], at[i], turn, size);
            if ((age + i) % 3 == 0) puff(TRAIL, at[i], 1, .12, .2, .12, 0);
            for (var e : monsters(at[i], .8)) {
                Integer last = brushed.get(e);
                if (last != null && age - last < BRUSH_WAIT) continue;
                brushed.put(e, age);
                hit(e, dmg * BRUSH);
                SpellKit.throwFrom(e, owner.position(), .5, .2);
                puff(ParticleTypes.END_ROD, at[i], 4, .2, .2, .2, .06);
                sound(at[i], SoundEvents.AMETHYST_BLOCK_HIT, 1f, .8f);
            }
        }
        if (age % 40 == 0) sound(owner.position(), SoundEvents.AMETHYST_BLOCK_RESONATE, .35f, 1.5f);
    }

    /** A monster's shot coming at the caster is met by the nearest crystal, and both are gone. */
    private void guard() {
        Vec3 mid = owner.position().add(0, owner.getBbHeight() * .5, 0);
        for (var shot : level.getEntitiesOfClass(
                Projectile.class, owner.getBoundingBox().inflate(GUARD))) {
            if (!(shot.getOwner() instanceof Enemy) || shot.isRemoved()) continue;
            Vec3 v = shot.getDeltaMovement();
            if (v.lengthSqr() < .01 || v.dot(mid.subtract(shot.position())) <= 0) continue;
            int best = -1;
            for (int i = 0; i < crystals.length; i++)
                if (crystals[i] != null
                        && (best < 0 || at[i].distanceToSqr(shot.position()) < at[best].distanceToSqr(shot.position())))
                    best = i;
            if (best < 0) return;
            Vec3 where = shot.position();
            SpellKit.line(level, at[best], where, TRAIL, .25);
            shot.discard();
            spend(best, where, false);
        }
    }

    // ---------------------------------------------------------------- the volley

    /** The crystals swing round into a ring before the caster's eyes, a great star of light opening within it, and level their points. */
    private void gather(double k) {
        Vec3 look = owner.getLookAngle();
        heart = owner.getEyePosition().add(look.scale(RING_AHEAD));
        dir = look;
        for (int i = 0; i < crystals.length; i++) {
            if (crystals[i] == null) continue;
            at[i] = at[i].lerp(ring(i, RING), .3 + .7 * k * k);
            put(crystals[i], at[i], aimed(i, k), SIZE);
        }
        double wide = RING * 1.9 * spring(k);
        put(flare, heart, facing(dir).rotateZ((float) (age * .2)), wide, wide, .02);
        if (k >= 1) {
            drop(flare);
            sound(owner.position(), SoundEvents.WARDEN_SONIC_BOOM, .45f, 1.9f);
            sound(owner.position(), SoundEvents.ILLUSIONER_CAST_SPELL, 1.1f, 1.3f);
            puff(ParticleTypes.REVERSE_PORTAL, heart, 40, .7, .7, .7, .25);
        }
    }

    /** Turned from standing up (k 0) to pointing where the volley goes (k 1), spinning on its own length. */
    private Quaternionf aimed(int i, double k) {
        return facing(dir).rotateX((float) (Math.PI / 2 * k)).rotateY((float) (spin(i) * 1.6));
    }

    private double spin(int i) {
        return i * Math.PI * 2 / crystals.length + (age - hurled) * .42;
    }

    private Vec3 ring(int i, double r) {
        Vec3 side = right(flat(dir)), top = side.cross(dir).normalize();
        double a = spin(i);
        return heart.add(side.scale(Math.cos(a) * r)).add(top.scale(Math.sin(a) * r));
    }

    private Vec3 flat(Vec3 v) {
        Vec3 f = v.multiply(1, 0, 1);
        return f.lengthSqr() < 1e-4 ? ahead(owner) : f.normalize();
    }

    private boolean fly(int t) {
        if (seek) {
            LivingEntity prey = null;
            for (var e : monsters(heart.add(dir.scale(BEND * .7)), BEND)) {
                prey = e;
                break;
            }
            if (prey != null)
                dir = dir.scale(.72)
                        .add(SpellKit.chest(prey).subtract(heart).normalize().scale(.28))
                        .normalize();
        }
        heart = heart.add(dir.scale(SPEED));
        flown += SPEED;
        double r = .35 + (RING - .35) * (1 - smooth(t / 12.0));
        for (int i = 0; i < crystals.length; i++) {
            if (crystals[i] == null) continue;
            Vec3 from = at[i], to = ring(i, r);
            LivingEntity struck = null;
            for (var e : near(from.lerp(to, .5), SPEED + .6)) {
                var box = e.getBoundingBox().inflate(.45);
                if (box.clip(from, to).isEmpty() && !box.contains(from)) continue;
                struck = e;
                break;
            }
            if (struck != null) {
                land(i, struck);
                continue;
            }
            var wall = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner));
            if (wall.getType() != HitResult.Type.MISS) {
                spend(i, wall.getLocation(), burst);
                if (burst) splash(null, wall.getLocation());
                continue;
            }
            at[i] = to;
            put(crystals[i], to, aimed(i, 1), SIZE);
            puff(TRAIL, from.lerp(to, .5), 3, .1, .1, .1, 0);
            if (age % 2 == 0) puff(ParticleTypes.END_ROD, from, 1, .02, .02, .02, .01);
        }
        return flown < FLIES;
    }

    private void land(int i, LivingEntity e) {
        Vec3 where = SpellKit.chest(e);
        hit(e, dmg);
        if (wake && e.isAlive()) e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 1), owner);
        if (siphon) Perks.mana(owner, 2);
        if (burst) splash(e, where);
        spend(i, where, burst);
    }

    private void splash(LivingEntity but, Vec3 where) {
        for (var e : near(where, 2)) if (e != but) hit(e, dmg * .5);
    }

    private void spend(int i, Vec3 where, boolean wide) {
        drop(crystals[i]);
        crystals[i] = null;
        shatter(level, where, owner.position(), wide);
    }

    // ---------------------------------------------------------------- its light and its shards

    /** A spell display that starts at zero size: an unposed model draws full size for its first tick. */
    private static Display.ItemDisplay hidden(ServerLevel level, Vec3 at, String model) {
        var d = SpellKit.effectItem(level, at, Items.AMETHYST_SHARD, model);
        if (d != null) SpellKit.poseItem(d, new Quaternionf(), 0, 0, 0);
        return d;
    }

    /** The summoning: rings of light run out over the ground and streams of it rise where the crystals stand up. */
    private static void rising(ServerLevel level, Vec3 feet) {
        for (int t = 1; t <= RISE; t++) {
            int tick = t;
            Scheduler.later(tick, () -> {
                Spells.ring(level, feet.add(0, .12, 0), RADIUS * tick / RISE, TRAIL);
                for (int k = 0; k < CRYSTALS; k++) {
                    double a = k * Math.PI * 2 / CRYSTALS + tick * .13;
                    level.sendParticles(
                            ParticleTypes.REVERSE_PORTAL,
                            feet.x + Math.cos(a) * RADIUS,
                            feet.y + .2,
                            feet.z + Math.sin(a) * RADIUS,
                            0,
                            0,
                            1,
                            0,
                            .09);
                }
            });
        }
    }

    /**
     * A crystal's shatter: a starburst (`crystal_flare`, 2.4 blocks; 4 with Crystal Burst, to show its wider reach) blooms
     * facing the caster and spins out, six crystal shards (`crystal_shard`) burst outward tumbling and shrink away, and
     * light sprays from the heart.
     */
    private static void shatter(ServerLevel level, Vec3 at, Vec3 caster, boolean burst) {
        Vec3 toward = caster.subtract(at);
        float face = (float) Math.atan2(toward.x, toward.z);
        float width = burst ? 4f : 2.4f;
        var flash = hidden(level, at, "crystal_flare");
        if (flash != null) {
            for (int t = 1; t <= 10; t++) {
                int tick = t;
                float open = tick <= 4 ? 1 - (1 - tick / 4f) * (1 - tick / 4f) : 1 - (tick - 4) / 6f;
                float s = width * open;
                Scheduler.later(tick, () -> {
                    if (!flash.isRemoved())
                        SpellKit.poseItem(
                                flash, new Quaternionf().rotationY(face).rotateZ(tick * .35f), s, s, .02f);
                });
            }
            SpellKit.dropLater(flash, 11);
        }
        var rng = level.getRandom();
        for (int k = 0; k < 6; k++) {
            double a = k * Math.PI / 3 + rng.nextDouble() * .5;
            Vec3 dir = new Vec3(Math.cos(a), .35 + rng.nextDouble() * .5, Math.sin(a)).normalize();
            var shard = hidden(level, at, "crystal_shard");
            if (shard == null) continue;
            float spinX = (float) (rng.nextDouble() * 2 - 1), spinZ = (float) (rng.nextDouble() * 2 - 1);
            for (int t = 1; t <= 9; t++) {
                int tick = t;
                double go = 1.7 * (1 - (1 - tick / 9.0) * (1 - tick / 9.0));
                Vec3 pos = at.add(dir.scale(go)).add(0, -.02 * tick * tick / 3.0, 0);
                float s = .4f * (tick <= 6 ? 1 : 1 - (tick - 6) / 3f);
                Scheduler.later(tick, () -> {
                    if (shard.isRemoved()) return;
                    shard.setPos(pos.x, pos.y, pos.z);
                    SpellKit.poseItem(
                            shard,
                            new Quaternionf().rotationXYZ(spinX * tick * .5f, tick * .4f, spinZ * tick * .5f),
                            s,
                            s,
                            s);
                });
            }
            SpellKit.dropLater(shard, 10);
        }
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, at.x, at.y, at.z, 14, .1, .1, .1, .05);
        level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 3, .1, .1, .1, .08);
        level.sendParticles(new DustParticleOptions(0xD4B8FF, 1.3f), at.x, at.y, at.z, 16, .3, .3, .3, .05);
        SpellKit.sound(level, at, SoundEvents.AMETHYST_CLUSTER_BREAK, 1f, 1.3f);
        SpellKit.sound(level, at, SoundEvents.AMETHYST_BLOCK_CHIME, 1f, 1.7f);
    }
}
