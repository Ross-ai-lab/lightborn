package lightborn;

import static lightborn.SpellUpgrades.Stat.AREA;
import static lightborn.SpellUpgrades.Stat.REACH;

import java.util.List;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * Fenrir's Bite (Frost, Legendary, 2026-12-22). The chained wolf's head comes up through the ground round its prey, a
 * jaw to either side, holds a breath, and claps shut: what is badly hurt already takes the bite twice over. Then the
 * head throws itself back to howl and falls to frost.
 */
final class FenrirBite extends SpellShow {
    static final int SNAP = 17, HOWL = 24, OVER = 46;
    static final double WOUNDED = .35;

    private final Vec3 at, across, depth;
    private final double size;
    private final boolean fangs, chain, howl, lesser;
    private final Display.ItemDisplay upper, lower;
    private final Display.ItemDisplay[] links = new Display.ItemDisplay[6], spikes = new Display.ItemDisplay[7];

    private FenrirBite(ServerPlayer p, Vec3 at, double dmg, double size, boolean lesser) {
        super(Spell.FENRIR_BITE, p, dmg);
        this.at = at;
        this.size = size;
        this.lesser = lesser;
        fangs = perk("Frostbitten Fangs");
        chain = perk("Broken Chain") && !lesser;
        howl = perk("Dread Howl") && !lesser;
        Vec3 from = at.subtract(p.position()).multiply(1, 0, 1);
        depth = from.lengthSqr() < 1e-3 ? ahead(p) : from.normalize();
        across = right(depth);
        upper = piece("fenrir_upper", at.add(0, -3, 0));
        lower = piece("fenrir_lower", at.add(0, -3, 0));
        for (int i = 0; i < links.length; i++) links[i] = piece("fenrir_link", at);
        for (int i = 0; i < spikes.length; i++) spikes[i] = piece("fenrir_spike", at);
    }

    static boolean cast(ServerPlayer p, double dmg) {
        Vec3 at = SpellKit.groundAim(p, SpellUpgrades.scale(Spell.FENRIR_BITE, REACH, 24));
        if (at == null) return false;
        double size = SpellUpgrades.scale(Spell.FENRIR_BITE, AREA, 1);
        var bite = new FenrirBite(p, at, dmg, size, false);
        bite.sound(
                at,
                SoundEvents.WOLF_SOUNDS
                        .get(net.minecraft.world.entity.animal.wolf.WolfSoundVariants.SoundSet.ANGRY)
                        .adultSounds()
                        .growlSound()
                        .value(),
                2f,
                .45f);
        bite.sound(at, SoundEvents.GLASS_BREAK, 1.2f, .5f);
        if (bite.perk("Pack Hunger")) {
            int n = 0;
            for (var e : bite.monsters(at, 14)) {
                if (e.distanceToSqr(at) < 3.4 * 3.4 || n == 2) continue;
                n++;
                new FenrirBite(p, SpellKit.floor(p.level(), e.position().add(0, .3, 0), 6), dmg * .5, size * .62, true);
            }
        }
        SpellKit.atFeet(p, dust(0xBFEFFF, 1.4), ParticleTypes.SNOWFLAKE, 14);
        return true;
    }

    @Override
    boolean step() {
        double rise = spring(age / 11.0), gape, tilt = 0, height;
        if (age < SNAP - 3) gape = 1.02 * smooth(age / 10.0) + Math.sin(age * .9) * .03;
        else if (age <= SNAP) gape = 1.02 * (SNAP - age) / 3.0;
        else gape = age < HOWL ? 0 : .34 * smooth((age - HOWL) / 5.0);
        height = -3.4 + 3.1 * rise;
        if (age > HOWL) {
            tilt = .3 * smooth((age - HOWL) / 6.0);
            height += .9 * smooth((age - HOWL) / 6.0);
        }
        double fade = age > OVER - 10 ? Math.max(0, (OVER - age) / 10.0) : 1;
        if (age > OVER - 10) height -= (1 - fade) * 3;
        // The head points at the sky, its brow toward one side: a jaw closes in from left and from right.
        Vec3 up = new Vec3(0, 1, 0).scale(Math.cos(tilt)).add(across.scale(-Math.sin(tilt)));
        Vec3 brow = across.scale(Math.cos(tilt)).add(0, Math.sin(tilt), 0);
        var turn = set(up, brow);
        double w = 4.1 * size * (.3 + .7 * smooth(age / 8.0)) * (.4 + .6 * fade);
        Vec3 hinge = at.add(0, height * size, 0);
        put(upper, hinge, new Quaternionf(turn).rotateX((float) -gape), w);
        put(lower, hinge, new Quaternionf(turn).rotateX((float) gape), w);
        chainAndIce(fade);
        if (age < SNAP) {
            puff(
                    new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState()),
                    at.add(0, .2, 0),
                    10,
                    1.4 * size,
                    .1,
                    1.4 * size,
                    .1);
            if (age % 4 == 0) sound(at, SoundEvents.GLASS_BREAK, .6f, .5f + age * .04f);
            for (var e : near(at, 2.6 * size)) e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 12, 5), owner);
            if (howl && age == 8)
                for (var e : near(at, 8)) {
                    e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 2), owner);
                    e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0), owner);
                }
        }
        if (age == SNAP) snap();
        if (age == HOWL + 3 && !lesser)
            sound(
                    at,
                    SoundEvents.WOLF_SOUNDS
                            .get(net.minecraft.world.entity.animal.wolf.WolfSoundVariants.SoundSet.BIG)
                            .adultSounds()
                            .deathSound()
                            .value(),
                    1.8f,
                    .5f);
        if (age > HOWL && age % 2 == 0)
            puff(ParticleTypes.SNOWFLAKE, at.add(0, 4.4 * size * fade, 0), 8, .7, .9, .7, .04);
        return age < OVER;
    }

    /** The broken binding flies off as he comes; ice stands up where he broke through. */
    private void chainAndIce(double fade) {
        for (int i = 0; i < links.length; i++) {
            double a = i * Math.PI * 2 / links.length + .4, t = age;
            Vec3 q = at.add(round(a).scale((1 + t * .2) * size)).add(0, .4 + t * .5 - t * t * .024, 0);
            put(
                    links[i],
                    q,
                    new Quaternionf().rotationXYZ(age * .3f + i, (float) a, age * .22f),
                    q.y < at.y - .6 ? 0 : .9 * size);
        }
        for (int i = 0; i < spikes.length; i++) {
            double a = i * Math.PI * 2 / spikes.length, grow = spring((age - 2 - i % 3) / 7.0) * fade;
            Vec3 out = round(a);
            Vec3 lean = out.scale(.55).add(0, 1, 0).normalize();
            var turn = new Quaternionf()
                    .rotationTo(0, 1, 0, (float) lean.x, (float) lean.y, (float) lean.z)
                    .rotateY(i);
            spikes[i].setPos(at.x + out.x * 2.5 * size, at.y - .2, at.z + out.z * 2.5 * size);
            SpellKit.poseFromBase(
                    spikes[i], turn, (float) (1.1 * size * grow), (float) ((1.7 + i % 3 * .5) * size * grow), 1);
        }
    }

    private void snap() {
        List<LivingEntity> caught = near(at.add(0, 1.2, 0), 3 * size);
        boolean killed = false;
        for (var e : caught) {
            boolean wounded = e.getHealth() < e.getMaxHealth() * WOUNDED;
            hit(e, wounded ? dmg * 2 : dmg);
            killed |= !e.isAlive();
            if (!e.isAlive()) continue;
            if (fangs) Freeze.freeze(level, owner, e, 50);
            else Perks.chill(e, owner, 60, 30);
        }
        Vec3 mid = at.add(0, 2 * size, 0);
        puff(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ICE.defaultBlockState()), mid, 90, .9, 1, .9, .3);
        puff(ParticleTypes.SNOWFLAKE, mid, 60, .5, 1, .5, .3);
        puff(ParticleTypes.CLOUD, at.add(0, .3, 0), 24, 1.6 * size, .1, 1.6 * size, .08);
        sound(mid, SoundEvents.EVOKER_FANGS_ATTACK, 2f, .5f);
        sound(mid, SoundEvents.TRIDENT_HIT, 1.6f, .5f);
        sound(mid, SoundEvents.GLASS_BREAK, 1.6f, .7f);
        if (killed && chain && !Perks.free(owner, spell)) {
            Perks.grantFree(owner, spell, 120);
            sound(owner.position(), SoundEvents.CHAIN_BREAK, 1.4f, .8f);
            SpellKit.flourish(owner, 0xBFEFFF);
        }
    }
}
