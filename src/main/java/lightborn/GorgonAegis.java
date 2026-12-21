package lightborn;

import static lightborn.SpellUpgrades.Stat.DURATION;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * Gorgon's Aegis (Nature, Rare, 2026-12-22). A bronze shield bearing the gorgon's face hangs in the air before you,
 * its snakes alive round the rim. It halves whatever strikes you from the front, and whoever strikes it meets her eyes
 * and turns to stone.
 */
final class GorgonAegis extends SpellShow {
    static final int LIFE = 160, STONE = 50, SNAKES = 9;
    private final int life, stone;
    private final boolean shatter, serpents, polish, round, stare;
    private final Display.ItemDisplay shield, eyes;
    private final Display.ItemDisplay[] snakes = new Display.ItemDisplay[SNAKES];
    private Vec3 at, face;
    private int flash;

    private GorgonAegis(ServerPlayer p) {
        super(Spell.GORGON_AEGIS, p, 0);
        life = SpellUpgrades.scaleInt(spell, DURATION, LIFE);
        stone = perk("Deep Stone") ? 80 : STONE;
        round = perk("Circling Guard");
        stare = perk("Cold Stare");
        shatter = perk("Shattered Statues");
        serpents = perk("Serpent Hair");
        polish = perk("Perfect Polish");
        face = p.getLookAngle();
        at = post();
        shield = piece("gorgon_shield", at);
        eyes = piece("gorgon_eyes", at);
        for (int i = 0; i < SNAKES; i++) snakes[i] = piece("gorgon_snake", at);
    }

    static boolean cast(ServerPlayer p) {
        for (var old : running(GorgonAegis.class)) if (old.owner == p) old.stop();
        var a = new GorgonAegis(p);
        a.sound(p.position(), SoundEvents.ARMOR_EQUIP_NETHERITE.value(), 1.6f, .7f);
        a.sound(p.position(), SoundEvents.SILVERFISH_AMBIENT, 1.2f, .6f);
        SpellKit.atFeet(p, dust(0xC79A5A, 1.4), ParticleTypes.CRIT, 12);
        return true;
    }

    /** Ahead of the caster and a little to the left, below the eye, so it never hides what the caster looks at. */
    private Vec3 post() {
        Vec3 flat = ahead(owner);
        return owner.position()
                .add(0, owner.getBbHeight() * .5, 0)
                .add(face.scale(1.9))
                .add(right(flat).scale(-.95))
                .add(0, Math.sin(age * .1) * .05, 0);
    }

    @Override
    boolean step() {
        if (!owner.isAlive()) return false;
        Vec3 look = round ? round(age * .16) : owner.getLookAngle();
        face = face.scale(.55).add(look.scale(.45)).normalize();
        at = at.scale(.35).add(post().scale(.65));
        double size = .85 * spring(age / 8.0) * (age > life - 8 ? Math.max(0, (life - age) / 8.0) : 1);
        double jolt = flash > 0 ? flash / 8.0 : 0;
        var turn = facing(face);
        put(
                shield,
                at.subtract(face.scale(.18 * jolt)),
                new Quaternionf(turn).rotateZ((float) (Math.sin(age * .07) * .05 + jolt * .2)),
                size);
        put(eyes, at.add(face.scale(.02)), new Quaternionf(turn), size * (1 + jolt * .5));
        Vec3 side = right(new Vec3(face.x, 0, face.z).normalize());
        Vec3 top = side.cross(face);
        for (int i = 0; i < SNAKES; i++) {
            // Round the upper rim, thickest over the brow, each weaving to its own beat.
            double a = Math.PI * (-.12 + 1.24 * i / (SNAKES - 1.0)),
                    weave = Math.sin(age * .33 + i * 1.9) * .34 + jolt * .3 * (i % 2 == 0 ? 1 : -1);
            Vec3 out = side.scale(Math.cos(a + weave * .5)).add(top.scale(Math.sin(a + weave * .5)));
            Vec3 lean = out.add(face.scale(.25 + .3 * Math.sin(age * .27 + i))).normalize();
            Vec3 root = at.add(side.scale(Math.cos(a) * .44 * size)).add(top.scale(Math.sin(a) * .44 * size));
            var q = new Quaternionf()
                    .rotationTo(0, 1, 0, (float) lean.x, (float) lean.y, (float) lean.z)
                    .rotateY((float) (weave * 2));
            snakes[i].setPos(root.x, root.y, root.z);
            SpellKit.poseFromBase(snakes[i], q, (float) (.62 * size), (float) (.72 * size), 1);
        }
        if (flash > 0) flash--;
        if (age % 26 == 0) sound(at, SoundEvents.SILVERFISH_AMBIENT, .35f, .8f);
        if (serpents && age % 20 == 0)
            for (var e : near(owner.position().add(0, 1, 0), 4))
                if (SpellKit.monster(owner, e)) {
                    e.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 1), owner);
                    puff(dust(0x7BD43A, 1.2), SpellKit.chest(e), 6, .3, .3, .3, 0);
                }
        if (stare && age % 10 == 0) {
            var seen = Spells.lookTarget(owner, 10);
            if (seen != null && SpellKit.monster(owner, seen))
                seen.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 20, 2), owner);
        }
        if (polish) turnShots();
        return age < life;
    }

    /** Perfect Polish: a shot about to strike the shield goes back the way it came. */
    private void turnShots() {
        for (var shot : level.getEntitiesOfClass(
                Projectile.class, owner.getBoundingBox().inflate(3.2))) {
            if (shot.getOwner() == owner || shot.getOwner() == null) continue;
            Vec3 v = shot.getDeltaMovement();
            if (v.lengthSqr() < .01 || v.dot(face) > 0) continue;
            shot.setOwner(owner);
            shot.setDeltaMovement(v.scale(-1.2));
            shot.needsSync = true;
            flash = 8;
            puff(ParticleTypes.CRIT, shot.position(), 12, .1, .1, .1, .3);
            sound(at, SoundEvents.SHIELD_BLOCK.value(), 1.2f, 1.4f);
        }
    }

    /** Every blow on a player before armour: one that comes at the shield is halved, and turns its striker to stone. */
    static float incoming(LivingEntity target, DamageSource source, float amount) {
        if (!(target instanceof ServerPlayer p) || amount <= 0) return amount;
        for (var a : running(GorgonAegis.class)) {
            if (a.owner != p) continue;
            Vec3 from = source.getSourcePosition();
            if (from == null) return amount;
            Vec3 to = from.subtract(p.position()).multiply(1, 0, 1);
            if (!a.round && to.lengthSqr() > 1e-4 && to.normalize().dot(ahead(p)) < .35) return amount;
            a.met(source.getEntity());
            return amount * .5f;
        }
        return amount;
    }

    private void met(net.minecraft.world.entity.Entity by) {
        flash = 8;
        sound(at, SoundEvents.SHIELD_BLOCK.value(), 1.2f, .7f);
        puff(ParticleTypes.CRIT, at, 8, .2, .2, .2, .2);
        if (!(by instanceof LivingEntity e) || !(e instanceof Enemy) || !e.isAlive() || Freeze.frozen(e)) return;
        Vec3 off = right(ahead(owner)).scale(.14);
        for (int s = -1; s <= 1; s += 2)
            SpellKit.line(level, at.add(off.scale(s)).add(0, .1, 0), SpellKit.chest(e), dust(0xBFFF6A, 1.1), .25);
        sound(at, SoundEvents.ELDER_GUARDIAN_CURSE, .5f, 1.8f);
        Vec3 where = e.position();
        Freeze.petrify(level, owner, e, stone, () -> crumble(e, where));
    }

    /** The stone falls away; Shattered Statues makes it burst. */
    private void crumble(LivingEntity e, Vec3 where) {
        if (!shatter || !owner.isAlive()) return;
        Vec3 mid = e.isRemoved() ? where.add(0, 1, 0) : SpellKit.chest(e);
        for (var o : near(mid, 3)) hit(o, Perks.flat(owner, 7, spell, cast));
        puff(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState()), mid, 90, .4, .7, .4, .4);
        sound(mid, SoundEvents.GENERIC_EXPLODE.value(), .7f, 1.3f);
    }
}
