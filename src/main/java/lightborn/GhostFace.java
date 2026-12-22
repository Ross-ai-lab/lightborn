package lightborn;

import static lightborn.SpellUpgrades.Stat.AREA;
import static lightborn.SpellUpgrades.Stat.DURATION;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * Fright (Chaos, Basic; reworked 2026-12-22 at the owner's choice: it was a dark ring at the feet, three seconds of
 * running and forty of waiting). A great ghost's face swells out of the caster and rushes ahead, screaming, through
 * walls and all. Every living thing it passes forgets what it was about and flees: monsters, animals,
 * villagers (owner, 2026-12-22: "all beings, including animals"). A boss is too mighty to run, so it falters instead:
 * slow, and dealing half its harm. The caster's own pets, mounts and thralls know the face and stay.
 */
final class GhostFace extends SpellShow {
    static final int LIFE = 22, FEAR = 120, FLEET = 100;
    static final double SPEED = .85, WIDE = 3.5, CLOSE = 3;
    private static final int WISPS = 5;

    private final int fear;
    private final double wide;
    private final boolean blow, cower, dread, marked;
    private final Vec3 start, dir;
    private final Set<LivingEntity> met = new HashSet<>();
    private final Display.ItemDisplay face, jaw;
    private final Display.ItemDisplay[] wisps = new Display.ItemDisplay[WISPS];
    private double ground;

    private GhostFace(ServerPlayer p) {
        super(Spell.FRIGHT, p, 0);
        fear = SpellUpgrades.scaleInt(spell, DURATION, FEAR);
        wide = SpellUpgrades.scale(spell, AREA, WIDE);
        blow = perk("Scattering Blow");
        cower = perk("Cowering");
        dread = perk("Dread");
        marked = perk("Marked Prey");
        dir = ahead(p);
        start = p.position().add(dir.scale(1.6));
        ground = p.getY();
        face = piece("ghost_face", start);
        jaw = piece("ghost_jaw", start);
        for (int i = 0; i < WISPS; i++) wisps[i] = piece("ghost_wisp", start);
    }

    static boolean cast(ServerPlayer p) {
        var g = new GhostFace(p);
        g.scare(p.position().add(0, 1, 0), CLOSE);
        if (g.perk("Fleet Foot")) p.addEffect(new MobEffectInstance(MobEffects.SPEED, FLEET, 0, false, false, true));
        g.sound(p.position(), SoundEvents.GHAST_SCREAM, 1f, .55f);
        g.sound(p.position(), SoundEvents.WARDEN_ROAR, .5f, 1.7f);
        SpellKit.atFeet(p, dust(0x9FE8F0, 1.4), ParticleTypes.SCULK_SOUL, 10);
        return true;
    }

    @Override
    boolean step() {
        Vec3 at = start.add(dir.scale(SPEED * age));
        double under = SpellKit.floor(level, new Vec3(at.x, ground + 2, at.z), 6).y;
        ground += Math.clamp(under - ground, -.6, .6);
        // It swells as it goes, and at the end stretches thin and is gone.
        double going = Math.max(0, (age - (LIFE - 5)) / 5.0), full = wide * 1.35;
        double size = (1 + (full - 1) * smooth(age / 8.0)) * (1 - .35 * going), thin = 1 - going;
        double howl = smooth(age / 5.0) * (.8 + .2 * Math.sin(age * 1.9));
        Vec3 mid = new Vec3(at.x, ground + size * .62 + .1, at.z);
        var turn = facing(dir).rotateZ((float) (Math.sin(age * .5) * .09)).rotateX((float) (-.1 * howl));
        put(face, mid, turn, size * thin, size * (1 + .25 * going), size);
        Vec3 top = new Vec3(turn.transform(new org.joml.Vector3f(0, 1, 0)));
        put(
                jaw,
                mid.subtract(top.scale(size * (.14 + .2 * howl))),
                new Quaternionf(turn),
                size * thin,
                size,
                size * .96);
        Vec3 side = right(dir);
        for (int i = 0; i < WISPS; i++) {
            // Cold fire standing on the crown, so the face is clear from before and from behind.
            double x = (i - (WISPS - 1) / 2.0) * .13, sway = Math.sin(age * .7 + i * 1.8);
            var flame = new Quaternionf(turn)
                    .rotateX((float) (-.35 + sway * .12))
                    .rotateZ((float) (Math.PI - x * 2.2 + sway * .16));
            double tall = size * (.62 - Math.abs(x) + .12 * sway);
            Vec3 up = new Vec3(flame.transform(new org.joml.Vector3f(0, -1, 0)));
            Vec3 root = mid.add(top.scale(size * (.46 - Math.abs(x) * .5))).add(side.scale(size * x * 1.3));
            put(wisps[i], root.add(up.scale(tall * .3)), flame, size * .36 * thin, tall, size * .4);
        }
        puff(ParticleTypes.SCULK_SOUL, mid, 3, size * .3, size * .3, size * .3, .03);
        puff(dust(0xBFF4F8, 1.6), mid.subtract(dir.scale(size * .5)), 5, size * .3, size * .3, size * .3, 0);
        if (age <= LIFE - 3) scare(new Vec3(at.x, ground + 1, at.z), wide);
        if (age == 9) sound(mid, SoundEvents.GHAST_SCREAM, 1f, .45f);
        if (age == LIFE) puff(ParticleTypes.SOUL, mid, 24, size * .3, size * .3, size * .3, .08);
        return age < LIFE;
    }

    /** Whatever has a mind and is not on the caster's side: no pets or mounts of anyone's, own thralls or story dragons. */
    static boolean scares(ServerPlayer p, Mob e) {
        return e.isAlive()
                && !(e instanceof LightDragon d && d.role() != 1)
                && !(e instanceof Taunt.Totem)
                && !Monsters.isAtmosphericProp(e)
                && SummonSpells.thrallOwner(e) != p
                && !(e instanceof OwnableEntity own && own.getOwner() != null);
    }

    private void scare(Vec3 at, double r) {
        for (var e : level.getEntitiesOfClass(
                Mob.class,
                new AABB(at, at).inflate(r),
                e -> scares(owner, e) && e.getBoundingBox().distanceToSqr(at) <= r * r)) {
            if (!met.add(e)) continue;
            if (blow && SpellKit.monster(owner, e)) { // it never harms a herd or a village
                hit(e, Perks.flat(owner, 3, spell, cast));
                SpellKit.throwFrom(e, owner.position(), .8, .3);
            }
            if (Cage.mighty(e)) ChaosSpells.falter(level, e, fear);
            else ChaosSpells.frighten(owner, e, fear, cower, dread);
            if (marked) e.addEffect(new MobEffectInstance(MobEffects.GLOWING, fear, 0, false, false, false));
            puff(ParticleTypes.SCULK_SOUL, SpellKit.chest(e), 5, .3, .4, .3, .04);
        }
    }
}
