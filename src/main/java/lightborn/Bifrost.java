package lightborn;

import static lightborn.SpellUpgrades.Stat.REACH;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Bifrost (Travel, Rare, 2026-12-22). A rainbow springs from your feet to where you look, up to forty blocks off, and
 * carries you over its arch. It hangs in the air a while after, then melts band by band from the end you left.
 */
final class Bifrost extends SpellShow {
    static final int RIDE = 26, STAND = 60, SAFE = 40, BANDS = 18;
    static final double REACHES = 40;
    private static final int[] COLOURS = {0xFF4A4A, 0xFF9A3C, 0xFFE24A, 0x5BE06A, 0x46C8F0, 0x5A6CF0, 0xB45AE8};

    private final Vec3 from, to;
    private final double rise;
    private final boolean end, guard, back, dazzle;
    private final Display.ItemDisplay[] bands = new Display.ItemDisplay[BANDS];
    private boolean riding = true;

    private Bifrost(ServerPlayer p, Vec3 to) {
        super(Spell.BIFROST, p, 0);
        from = p.position();
        this.to = to;
        double far = from.distanceTo(to);
        rise = 1.2 + far * .13;
        end = perk("Rainbow's End");
        guard = perk("Guarded Crossing");
        back = perk("Return Crossing");
        dazzle = perk("Dazzling Arrival");
        for (int i = 0; i < BANDS; i++) bands[i] = piece("bifrost_band", curve(i / (double) BANDS));
        if (perk("Clean Colours")) SpellKit.cleanse(p);
        if (perk("Fleet of Foot")) p.addEffect(new MobEffectInstance(MobEffects.SPEED, RIDE + 120, 1));
        if (guard) p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, RIDE + 60, 1));
    }

    static boolean cast(ServerPlayer p) {
        double reach = SpellUpgrades.scale(Spell.BIFROST, REACH, REACHES);
        Vec3 eye = p.getEyePosition(), far = eye.add(p.getLookAngle().scale(reach));
        var hit = p.level().clip(new ClipContext(eye, far, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        Vec3 aim = hit.getType() == HitResult.Type.MISS
                ? SpellKit.floor(p.level(), far, 24)
                : hit.getLocation()
                        .add(Vec3.atLowerCornerOf(hit.getDirection().getUnitVec3i())
                                .scale(.5));
        var feet = SpellKit.standing(p.level(), aim);
        if (feet == null) return false;
        Vec3 to = new Vec3(aim.x, feet.getY(), aim.z);
        if (to.distanceTo(p.position()) < 4) return false;
        for (var other : running(Bifrost.class)) if (other.owner == p) other.riding = false;
        var b = new Bifrost(p, to);
        if (b.back && !Perks.free(p, Spell.BIFROST)) Perks.grantFree(p, Spell.BIFROST, RIDE + 160);
        TravelSpells.DASH_SAFE.put(p, RIDE + SAFE);
        b.sound(p.position(), SoundEvents.AMETHYST_BLOCK_CHIME, 2f, .8f);
        b.sound(p.position(), SoundEvents.BEACON_POWER_SELECT, 1.2f, 1.6f);
        return true;
    }

    /** The arch: {@code k} of the way over, 0 at your feet, 1 where you land. */
    private Vec3 curve(double k) {
        return from.lerp(to, k).add(0, rise * 4 * k * (1 - k), 0);
    }

    @Override
    boolean step() {
        double drawn = smooth(age / 9.0) * 1.05, melted = Math.max(0, (age - RIDE - STAND + 24) / 24.0);
        Vec3 way = to.subtract(from).multiply(1, 0, 1).normalize();
        for (int i = 0; i < BANDS; i++) {
            double a = i / (double) BANDS, b = (i + 1.0) / BANDS;
            Vec3 p0 = curve(a), p1 = curve(b), along = p1.subtract(p0);
            double grow = Math.clamp((drawn - a) * BANDS / 2, 0, 1) * Math.clamp((a + .06 - melted * 1.1) * 14, 0, 1);
            Vec3 top = along.normalize().cross(right(way)).scale(-1);
            if (top.y < 0) top = top.scale(-1);
            double shimmer = 1 + Math.sin(age * .3 - i * .7) * .03;
            put(
                    bands[i],
                    p0.lerp(p1, .5).add(0, -.2, 0),
                    set(along, top),
                    3.4 * grow * shimmer,
                    3 * grow,
                    along.length() * 1.06);
        }
        if (age < RIDE + STAND && age % 2 == 0) {
            double k = level.getRandom().nextDouble();
            if (k < drawn && k > melted) {
                Vec3 q = curve(k).add(right(way).scale(random(2.6)));
                puff(dust(COLOURS[(int) (k * 6.99)], 1.3), q, 2, .1, .1, .1, 0);
                puff(ParticleTypes.END_ROD, q, 1, .1, .1, .1, .01);
            }
        }
        if (riding) ride();
        return age < RIDE + STAND + 4;
    }

    private void ride() {
        int t = age - 1;
        if (!owner.isAlive() || t >= RIDE) {
            arrive();
            return;
        }
        // Slow off the ground and slow to land; each push also mends any drift from the arch.
        Vec3 next = curve(smooth((t + 1) / (double) RIDE) * .75 + (t + 1) / (double) RIDE * .25)
                .add(0, .1, 0);
        Vec3 step = next.subtract(owner.position());
        if (t > 6
                && !SpellKit.clearLine(
                        level,
                        owner.position().add(0, .9, 0),
                        owner.position().add(0, .9, 0).add(step),
                        owner)) {
            arrive(); // something solid in the way: it sets you down there
            return;
        }
        SpellKit.pushPlayer(owner, step);
        Vec3 heel = owner.position();
        for (int i = 0; i < 7; i++)
            puff(dust(COLOURS[i], 1.2), heel.add(right(ahead(owner)).scale((i - 3) * .16)), 1, .02, .02, .02, 0);
        if (t % 4 == 0) sound(heel, SoundEvents.NOTE_BLOCK_CHIME.value(), 1f, .7f + t * .045f);
    }

    private void arrive() {
        riding = false;
        Vec3 at = owner.position();
        SpellKit.pushPlayer(owner, owner.getDeltaMovement().scale(.15));
        TravelSpells.DASH_SAFE.put(owner, SAFE);
        for (int i = 0; i < 7; i++) Spells.ring(level, at.add(0, .15, 0), .5 + i * .28, dust(COLOURS[i], 1.2));
        sound(at, SoundEvents.AMETHYST_CLUSTER_BREAK, 1.6f, 1.1f);
        if (end) owner.heal(4);
        if (end || dazzle)
            for (var e : near(at, 5)) {
                if (end) SpellKit.throwFrom(e, at, .9, .4);
                if (dazzle) e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 60, 0), owner);
            }
    }
}
