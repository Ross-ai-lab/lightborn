package lightborn;

import static lightborn.SpellKit.*;
import static lightborn.SpellKit.sound;
import static lightborn.SpellUpgrades.Stat.*;
import static lightborn.SpellUpgrades.Stat.AREA;
import static lightborn.SpellUpgrades.Stat.DURATION;
import static lightborn.Spells.CONTEXT;
import static lightborn.Spells.areaHit;
import static lightborn.Spells.canHitArea;
import static lightborn.Spells.impact;
import static lightborn.Spells.sound;
import static lightborn.Spells.withSpell;
import static lightborn.WorkSpells.GLOWS;

import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Brightness;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Fire spells: Fireball, Meteor and Emberwalk.
 */
public final class FireSpells {
    private FireSpells() {}

    static boolean perform(ServerLevel level, ServerPlayer p, Spell spell, double dmg) {
        return switch (spell) {
            case FIREBALL -> fireball(level, p, spell, dmg);
            case METEOR -> meteor(level, p, dmg, SpellUpgrades.scale(spell, AREA, METEOR_RADIUS));
            case FLAME_WALL -> flameWall(level, p, dmg);
            case EMBER_FUSILLADE -> emberFusillade(p, dmg);
            case EMBERWALK -> emberwalk(level, p);
            case POOR_MANS_ROSE -> false; // Arming pays up front; a fatal hit triggers the blast.
            case CINDERSEED -> cinderseed(level, p, dmg);
            case PHOENIX_DIVE -> phoenixDive(level, p, dmg);
            case SUN_CHARIOT -> SunChariot.cast(p, dmg);
            case RING_OF_FIRE -> RingOfFire.cast(p, dmg);
            default -> throw new IllegalArgumentException(spell + " is not a fire spell");
        };
    }

    static void tick(MinecraftServer server) {
        tickCinders();
        tickPhoenixes();
        PoorMansRose.tick(server);
        tickFlameWalls();
        tickFusillades();
        tickWalks();
    }

    static void clear() {
        CINDERS.values().forEach(c -> SpellKit.drop(c.bud));
        PHOENIXES.forEach(Phoenix::drop);
        PHOENIXES.clear();
        CINDERS.clear();
        PoorMansRose.clear();
        FLAME_WALLS.clear();
        FUSILLADES.forEach(Fusillade::clear);
        FUSILLADES.clear();
        WALKS.clear();
    }

    /** How many of each effect are running, for the self-test. */
    static int live(String what) {
        return switch (what) {
            case "walks" -> WALKS.size();
            default -> -1;
        };
    }

    private static final List<Fusillade> FUSILLADES = new ArrayList<>();
    private static final DustParticleOptions EMBER_TRACE = new DustParticleOptions(0xFF852C, .48f);

    private static final class Fusillade {
        final ServerPlayer owner;
        final ServerLevel level;
        final CastContext.Cast cast = CastContext.current();
        final List<Display.ItemDisplay> embers = new ArrayList<>();
        final double damage, radius;
        final int count, gather;
        final boolean seeking;
        int age;

        Fusillade(ServerPlayer owner, double damage) {
            this.owner = owner;
            level = owner.level();
            this.damage = damage;
            radius = SpellUpgrades.scale(Spell.EMBER_FUSILLADE, AREA, 1.25);
            count = SpellUpgrades.add(Spell.EMBER_FUSILLADE, COUNT, 8);
            gather = perk(owner, Spell.EMBER_FUSILLADE, "Quick Ignition") ? 40 : 60;
            seeking = perk(owner, Spell.EMBER_FUSILLADE, "Seeking Volley");
        }

        void clear() {
            embers.forEach(SpellKit::drop);
        }
    }

    private static boolean emberFusillade(ServerPlayer owner, double damage) {
        FUSILLADES.add(new Fusillade(owner, damage));
        return true;
    }

    static void tickFusillades() {
        for (var it = FUSILLADES.iterator(); it.hasNext(); ) {
            var f = it.next();
            if (!f.owner.isAlive() || f.owner.isRemoved() || f.owner.level() != f.level) {
                f.clear();
                it.remove();
                continue;
            }
            f.age++;
            int formed = Math.min(f.count, 1 + f.age * f.count / f.gather);
            for (int i = 0; i < formed; i++) {
                Vec3 at = emberAnchor(f, i);
                if (i == f.embers.size()) {
                    f.embers.add(emberDisplay(f.level, at, .4f));
                    sound(f.level, at, SoundEvents.BLAZE_AMBIENT, .25f, 1.3f + i * .065f);
                    f.level.sendParticles(ParticleTypes.SMALL_FLAME, at.x, at.y, at.z, 6, .13, .1, .13, .023);
                }
                var model = f.embers.get(i);
                if (model != null) model.setPos(at.x, at.y, at.z);
                if ((f.age + i) % 4 == 0) {
                    StoryGlow.near(f.level, at, 13, 7);
                    f.level.sendParticles(EMBER_TRACE, at.x, at.y, at.z, 2, .12, .09, .12, .014);
                    if ((f.age + i) % 8 == 0)
                        f.level.sendParticles(ParticleTypes.SMALL_FLAME, at.x, at.y, at.z, 1, .03, .05, .03, .008);
                }
            }
            if (f.age < f.gather) continue;
            CastContext.resume(f.cast, () -> releaseFusillade(f));
            f.clear();
            it.remove();
        }
    }

    private static Vec3 emberAnchor(Fusillade f, int index) {
        Vec3 eye = f.owner.getEyePosition();
        Vec3 forward = Vec3.directionFromRotation(0, f.owner.getYRot());
        Vec3 side = Vec3.directionFromRotation(0, f.owner.getYRot() + 90);
        int wing = (index + 1) / 2;
        double angle = (index % 2 == 0 ? 1 : -1) * wing * 2.3 / f.count;
        Vec3 at = eye.add(forward.scale(.78 + Math.cos(angle) * 1.34))
                .add(side.scale(Math.sin(angle) * 1.36))
                .add(0, .43 + .24 * Math.cos(angle) + .09 * Math.sin(f.age * .41 + index), 0);
        var ceiling =
                f.level.clip(new ClipContext(eye, at, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, f.owner));
        return ceiling.getType() == HitResult.Type.MISS
                ? at
                : ceiling.getLocation().subtract(at.subtract(eye).normalize().scale(.055));
    }

    private static void releaseFusillade(Fusillade f) {
        var p = f.owner;
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        LivingEntity target = Spells.lookTarget(p, 20);
        Vec3 aim = target != null ? chest(target) : eye.add(look.scale(14));
        var split = f.seeking
                ? Perks.nearestMonsters(p, target, aim, 6, f.count).stream()
                        .filter(e -> e.distanceToSqr(p) <= 20 * 20 && p.hasLineOfSight(e))
                        .toList()
                : List.<LivingEntity>of();
        for (int i = 0; i < f.count; i++) {
            Vec3 at = emberAnchor(f, i);
            Vec3 mark = i > 0 && i <= split.size() ? chest(split.get(i - 1)) : aim;
            Vec3 toward = mark.subtract(at).normalize();
            if (toward.lengthSqr() < .01) toward = look;
            Spells.shoot(p, Spell.EMBER_FUSILLADE, at, toward.scale(1.06), f.damage, f.radius, 19);
        }
        sound(f.level, eye, SoundEvents.BLAZE_SHOOT, 1f, .9f);
    }

    static Display.ItemDisplay emberDisplay(ServerLevel level, Vec3 at, float size) {
        var ember = effectItem(level, at, Items.FIRE_CHARGE, "fusillade_ember");
        if (ember != null) {
            ember.setBillboardConstraints(Display.BillboardConstraints.CENTER);
            poseItem(ember, new Quaternionf(), size, size, .24f);
        }
        return ember;
    }

    static void emberTrail(Spells.Projectile ember, Vec3 at) {
        var a = ember.pos.lerp(at, .35);
        ember.level.sendParticles(EMBER_TRACE, at.x, at.y, at.z, 4, .09, .09, .09, .015);
        ember.level.sendParticles(ParticleTypes.SMALL_FLAME, a.x, a.y, a.z, 2, .07, .07, .07, .019);
    }

    static void emberImpact(Spells.Projectile ember, Vec3 at, LivingEntity direct) {
        var level = ember.level;
        var p = ember.owner;
        Vec3 center = direct == null ? at.subtract(ember.vel.normalize().scale(.08)) : at;
        double damage = ember.damage * (ember.heat == 2 ? 1.25 : 1);
        boolean burn = ember.heat > 0 || perk(p, Spell.EMBER_FUSILLADE, "Cinders");
        boolean kindle = perk(p, Spell.EMBER_FUSILLADE, "Kindling");
        for (var enemy : level.getEntitiesOfClass(
                LivingEntity.class,
                new AABB(center, center).inflate(ember.radius),
                e -> SpellKit.monster(p, e)
                        && e.getBoundingBox().getCenter().distanceToSqr(center) <= ember.radius * ember.radius
                        && e != direct)) {
            if (level.clip(new ClipContext(
                                    center,
                                    enemy.getBoundingBox().getCenter(),
                                    ClipContext.Block.COLLIDER,
                                    ClipContext.Fluid.NONE,
                                    p))
                            .getType()
                    == HitResult.Type.MISS) hurtWithEmber(p, enemy, damage, burn, kindle);
        }
        if (direct != null) hurtWithEmber(p, direct, damage, burn, kindle);
        StoryGlow.near(level, center, 15, 8);
        level.sendParticles(ParticleTypes.SMALL_FLAME, center.x, center.y, center.z, 11, .18, .16, .18, .055);
        level.sendParticles(ParticleTypes.SMOKE, center.x, center.y, center.z, 6, .14, .14, .14, .045);
        sound(level, center, SoundEvents.FIRECHARGE_USE, .48f, 1.4f);
    }

    private static void hurtWithEmber(ServerPlayer p, LivingEntity enemy, double damage, boolean burn, boolean kindle) {
        Spells.hit(p, enemy, damage);
        if (burn) enemy.igniteForSeconds(3);
        if (kindle) SchoolPerks.kindle(p, enemy, damage * 2);
    }

    private static final Map<ServerPlayer, FlameWall> FLAME_WALLS = new IdentityHashMap<>();
    private static final String KINDLED_ARROW = "lightborn_wall_kindled";

    private static final class FlameWall {
        final ServerPlayer owner;
        final ServerLevel level;
        final CastContext.Cast cast = CastContext.current();
        Vec3 at;
        final Vec3 normal, along;
        final int life, heat;
        final double damage, halfWidth;
        final AABB bounds;
        final boolean slow, walks, cross;
        /** When each creature was last burned, by the wall's age: once a second while it stays in. */
        final Map<LivingEntity, Integer> burned = new IdentityHashMap<>();

        int age;

        FlameWall(ServerPlayer owner, Vec3 at, Vec3 normal, double damage) {
            this.owner = owner;
            this.level = owner.level();
            this.at = at;
            this.normal = normal;
            this.along = new Vec3(-normal.z, 0, normal.x);
            this.damage = damage;
            halfWidth = SpellUpgrades.scale(Spell.FLAME_WALL, AREA, 3.5);
            life = SpellUpgrades.scaleInt(Spell.FLAME_WALL, DURATION, 100);
            heat = perk(owner, Spell.FLAME_WALL, "Kindled Shots") ? 2 : 1;
            slow = perk(owner, Spell.FLAME_WALL, "Hot Foot");
            walks = perk(owner, Spell.FLAME_WALL, "Walking Wall");
            cross = perk(owner, Spell.FLAME_WALL, "Cross Wall");
            bounds = new AABB(-halfWidth, -.15, -1.65, halfWidth, 2.5, 1.65);
        }

        private Vec3 local(Vec3 point, Vec3 side, Vec3 forward) {
            Vec3 offset = point.subtract(at);
            return new Vec3(offset.dot(side), offset.y, offset.dot(forward));
        }

        private boolean intersects(Vec3 from, Vec3 to, Vec3 side, Vec3 forward) {
            Vec3 a = local(from, side, forward), b = local(to, side, forward);
            return bounds.contains(a) || bounds.contains(b) || bounds.clip(a, b).isPresent();
        }

        boolean touches(Vec3 from, Vec3 to) {
            return intersects(from, to, along, normal) || cross && intersects(from, to, normal, along);
        }
    }

    static boolean flameWall(ServerLevel level, ServerPlayer p, double damage) {
        Vec3 at = groundAim(p, 18);
        if (at == null) return false;
        Vec3 horizontal = Vec3.directionFromRotation(0, p.getYRot());
        FLAME_WALLS.put(p, new FlameWall(p, at, horizontal, damage));
        sound(level, at, SoundEvents.FIRECHARGE_USE, 1.2f, .85f);
        return true;
    }

    static int passingHeat(ServerPlayer p, Vec3 from, Vec3 to) {
        var wall = FLAME_WALLS.get(p);
        return wall != null && wall.level == p.level() && wall.age < wall.life && wall.touches(from, to)
                ? wall.heat
                : 0;
    }

    public static void kindleArrow(AbstractArrow arrow, Vec3 from, Vec3 to) {
        if (!(arrow.getOwner() instanceof ServerPlayer p)
                || p.level() != arrow.level()
                || arrow.entityTags().contains(KINDLED_ARROW)) return;
        int heat = passingHeat(p, from, to);
        if (heat == 0) return;
        arrow.addTag(KINDLED_ARROW);
        arrow.igniteForSeconds(5);
        if (heat == 2) arrow.setBaseDamage(((lightborn.mixin.ArrowDamageAccessor) arrow).lightborn$baseDamage() * 1.25);
    }

    static void tickFlameWalls() {
        for (var it = FLAME_WALLS.values().iterator(); it.hasNext(); ) {
            var wall = it.next();
            if (!wall.owner.isAlive()
                    || wall.owner.level() != wall.level
                    || !wall.level.hasChunkAt(BlockPos.containing(wall.at))
                    || ++wall.age > wall.life) {
                it.remove();
                continue;
            }
            if (wall.walks) walk(wall);
            if (wall.age % 3 == 1) {
                showWall(wall, wall.along);
                if (wall.cross) showWall(wall, wall.normal);
            }
            // A real wall of fire (owner, 2026-12-10): whatever touches it, or steps across it between two ticks, burns
            // at once, then once a second while it stays in. Burning only on every twentieth tick let a monster walk
            // through between two burns, and one standing on the spot where the wall rose walked out before the first.
            for (var enemy : Perks.nearestMonsters(wall.owner, null, wall.at, wall.halfWidth + 3, 64)) {
                Vec3 base = enemy.position(), top = base.add(0, enemy.getBbHeight(), 0);
                Vec3 was = new Vec3(enemy.xo, enemy.yo + .5, enemy.zo);
                if (!wall.touches(base, top) && !wall.touches(was, base.add(0, .5, 0))) continue;
                Integer last = wall.burned.get(enemy);
                if (last != null && wall.age - last < 20) continue;
                wall.burned.put(enemy, wall.age);
                Spells.hit(wall.owner, enemy, wall.damage, Spell.FLAME_WALL, wall.cast);
                if (wall.slow) enemy.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 0), wall.owner);
            }
        }
    }

    /** Walking Wall: it goes on away from whoever raised it, over the ground, until something stands in its way. */
    private static void walk(FlameWall wall) {
        Vec3 next = wall.at.add(wall.normal.scale(.09));
        BlockPos chest = BlockPos.containing(next.add(0, 1.2, 0));
        if (!wall.level
                .getBlockState(chest)
                .getCollisionShape(wall.level, chest)
                .isEmpty()) return;
        Vec3 floor = SpellKit.floor(wall.level, next.add(0, 1.1, 0), 4);
        if (Math.abs(floor.y - wall.at.y) > 2.5) return;
        wall.at = new Vec3(next.x, wall.at.y + Math.clamp(floor.y - wall.at.y, -.3, .3), next.z);
    }

    private static void showWall(FlameWall wall, Vec3 along) {
        int columns = (int) Math.ceil(wall.halfWidth * 4);
        for (int i = 0; i <= columns; i++) {
            Vec3 at = wall.at.add(along.scale(wall.halfWidth * (2.0 * i / columns - 1)));
            if (i == 0 || i == columns / 2 || i == columns) StoryGlow.near(wall.level, at.add(0, 1, 0), 15, 6);
            wall.level.sendParticles(ParticleTypes.FLAME, at.x, at.y + .8, at.z, 4, .11, .42, .11, .065);
            wall.level.sendParticles(ParticleTypes.FLAME, at.x, at.y + 1.85, at.z, 2, .08, .27, .08, .045);
            if (i % 2 == 0) {
                Vec3 across = new Vec3(-along.z, 0, along.x);
                wall.level.sendParticles(
                        ParticleTypes.SMALL_FLAME,
                        at.x,
                        at.y + .3,
                        at.z,
                        3,
                        .08 + Math.abs(across.x) * .61,
                        .16,
                        .08 + Math.abs(across.z) * .61,
                        .035);
            }
            if (i % 3 == 0) wall.level.sendParticles(ParticleTypes.LAVA, at.x, at.y + .16, at.z, 1, .06, .06, .06, .01);
        }
    }

    // ---------------------------------------------------------------- Fireball

    static boolean fireball(ServerLevel level, ServerPlayer p, Spell spell, double dmg) {
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        Spells.sound(level, p, SoundEvents.BLAZE_SHOOT, 1.0f, 1.0f);
        // A 2-block blast (owner, 2026-11-18: a little stronger), widened by Wider Blast / Firestorm.
        double radius = SpellUpgrades.scale(spell, AREA, 2.0);
        boolean inferno = TomeAwakening.awake(p, spell);
        int balls = SpellUpgrades.perk(p, spell, "Twin Fireball") ? 2 : 1;
        // Twin Fireball: the extra balls leave side by side, a little splayed, so both can land on a pack.
        Vec3 side = look.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : side.normalize();
        for (int b = 0; b < balls; b++) {
            double off = balls == 1 ? 0 : (b - (balls - 1) / 2.0);
            Vec3 dir = look.add(side.scale(off * .06)).normalize();
            var ball = new Spells.Projectile(
                    p,
                    spell,
                    eye.add(look.scale(0.5)).add(side.scale(off * .6)),
                    dir.scale(1.4),
                    dmg,
                    inferno ? radius * 1.5 : radius,
                    30);
            // A 2 s burn (owner, 2026-12-10; it was 4 s): half of Fireball's damage was its burn, which power does not
            // scale.
            ball.burnSeconds = SpellUpgrades.scaleInt(spell, DURATION, inferno ? 4 : 2);
            Spells.PROJECTILES.add(ball);
        }
        return true;
    }

    // ---------------------------------------------------------------- Meteor

    static boolean meteor(ServerLevel level, ServerPlayer p, double dmg, double radius) {
        Vec3 eye = p.getEyePosition();
        Vec3 end = eye.add(p.getLookAngle().scale(48));
        BlockHitResult hitResult =
                level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        // Aimed by hand (owner, 2026-12-10: "no lock, aim it yourself"): it falls exactly where the crosshair meets the
        // ground, or straight under where it meets a creature's body. It locked on to any monster within about 1.5
        // blocks of the gaze and fell where that monster stood, so it landed behind anything walking.
        Vec3 target;
        Vec3 onBody =
                crosshairOnBody(p, eye, hitResult.getType() == HitResult.Type.MISS ? end : hitResult.getLocation());
        if (onBody != null) {
            BlockHitResult under = level.clip(new ClipContext(
                    onBody, onBody.add(0, -16, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
            target = under.getType() == HitResult.Type.MISS ? onBody : under.getLocation();
        } else if (hitResult.getType() != HitResult.Type.MISS) {
            target = hitResult.getLocation();
        } else {
            p.sendSystemMessage(
                    Component.literal("Too far: aim at the ground within 48 blocks")
                            .withStyle(ChatFormatting.GRAY),
                    true);
            return false;
        }
        sound(level, p, SoundEvents.EVOKER_CAST_SPELL, 1.2f, 0.7f);
        level.playSound(
                null, target.x, target.y, target.z, SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 2.0f, 0.5f);
        // The rock drops straight down from high above, landing three seconds after the cast: the burning ring
        // marks the spot the whole time, and the long fall gives the eye time to find it coming.
        int fall = Math.max(10, SpellUpgrades.scaleInt(Spell.METEOR, SpellUpgrades.Stat.DURATION, METEOR_FALL));
        int stars = SpellUpgrades.perk(p, Spell.METEOR, "Twin Stars") ? 2 : 1;
        boolean crater = SpellUpgrades.perk(p, Spell.METEOR, "Molten Crater");
        boolean gravity = SpellUpgrades.perk(p, Spell.METEOR, "Gravity Stone");
        for (int s = 0; s < stars; s++) {
            // Twin Stars: the extra stone lands a few blocks off the aimed one, on the ground beneath that spot.
            Vec3 spot = s == 0 ? target : besideOnGround(level, target, s, radius);
            meteorAt(level, spot, fall, radius, () -> {
                if (!p.isAlive() || p.level() != level) return;
                areaHit(p, spot, radius, dmg, e -> {
                    e.igniteForSeconds(5);
                    e.setDeltaMovement(e.getDeltaMovement().add(0, 0.6, 0));
                });
                if (crater) Perks.firePatch(p, Spell.METEOR, spot, radius, 100, dmg * .15);
            });
            // Gravity Stone: the last second and a half of the fall drags monsters near the circle into it.
            if (gravity)
                for (int t = Math.max(0, fall - 30); t < fall; t += 2)
                    Scheduler.later(t, () -> {
                        if (!p.isAlive() || p.level() != level) return;
                        for (LivingEntity e : level.getEntitiesOfClass(
                                LivingEntity.class,
                                new net.minecraft.world.phys.AABB(spot, spot).inflate(radius * 2.5, 3, radius * 2.5),
                                e -> e instanceof net.minecraft.world.entity.monster.Enemy && canHitArea(p, e))) {
                            Vec3 in = spot.subtract(e.position()).multiply(1, 0, 1);
                            if (in.lengthSqr() < .5) continue;
                            double k = 1 - SpellKit.knockResist(e);
                            e.setDeltaMovement(e.getDeltaMovement()
                                    .scale(.5)
                                    .add(in.normalize().scale(.25 * k)));
                        }
                        Bosses.ring(level, spot.add(0, .3, 0), radius * 2.5, ParticleTypes.REVERSE_PORTAL, 24);
                    });
        }
        return true;
    }

    /** Where the crosshair line from eye to end first meets a creature's body, or null if it meets none. */
    private static Vec3 crosshairOnBody(ServerPlayer p, Vec3 eye, Vec3 end) {
        Vec3 best = null;
        double bestDist = Double.MAX_VALUE;
        for (LivingEntity e : p.level()
                .getEntitiesOfClass(
                        LivingEntity.class, new AABB(eye, end).inflate(1), e -> Spells.canHitDirect(p, e))) {
            var hit = e.getBoundingBox().clip(eye, end);
            if (hit.isEmpty()) continue;
            double d = hit.get().distanceToSqr(eye);
            if (d < bestDist) {
                bestDist = d;
                best = hit.get();
            }
        }
        return best;
    }

    /** Where the {@code n}-th extra meteor lands: a blast-width and a bit away from {@code t}, on the ground there. */
    private static Vec3 besideOnGround(ServerLevel level, Vec3 t, int n, double radius) {
        double a = n * 2.4 + level.getRandom().nextDouble() * .6;
        double d = radius * 1.3 + 1;
        BlockPos column = BlockPos.containing(t.x + Math.cos(a) * d, t.y, t.z + Math.sin(a) * d);
        for (int dy = 4; dy >= -8; dy--) {
            BlockPos at = column.above(dy);
            if (!level.getBlockState(at).isAir()
                    && level.getBlockState(at.above()).isAir()) return Vec3.atBottomCenterOf(at.above());
        }
        return new Vec3(column.getX() + .5, t.y, column.getZ() + .5);
    }

    /** A meteor dropping vertically onto {@code t}, landing after {@code fall} ticks. */
    static void meteorAt(ServerLevel level, Vec3 t, int fall, double radius, Runnable impact) {
        StoryGlow.place(level, BlockPos.containing(t).above(), 15, fall + 60);
        var school = CONTEXT.get();
        final Vec3 start = t.add(0, METEOR_HEIGHT * fall / (double) METEOR_FALL, 0);
        final Display.BlockDisplay rock = meteorRock(level, start);
        meteorOutline(level, t, radius);
        for (int i = 1; i <= fall; i++) {
            int tick = i;
            Scheduler.later(tick, () -> {
                Vec3 prev = start.lerp(t, fallCurve(tick - 1, fall));
                Vec3 at = start.lerp(t, fallCurve(tick, fall));
                StoryGlow.projectile(level, at, tick);
                if (rock != null && !rock.isRemoved()) {
                    rock.setPos(at.x, at.y, at.z);
                    spin(rock, tick);
                }
                for (int k = 0; k < 4; k++) {
                    Vec3 q = prev.lerp(at, k / 4.0);
                    level.sendParticles(ParticleTypes.FLAME, true, true, q.x, q.y, q.z, 6, 0.5, 0.5, 0.5, 0.02);
                    level.sendParticles(
                            ParticleTypes.LARGE_SMOKE, true, true, q.x, q.y + 0.4, q.z, 3, 0.4, 0.4, 0.4, 0.01);
                }
                if (tick % 2 == 0) meteorOutline(level, t, radius);
            });
        }
        Scheduler.later(fall + 1, () -> {
            if (rock != null) {
                rock.discard();
                ROCKS.remove(rock);
            }
            meteorImpact(level, t, radius);
            withSpell(school, impact);
        });
    }

    // ---- Meteor visuals ----

    /** Marks the falling rock, so one saved into a chunk (crash, stop mid-fall) is removed when it loads again. */
    static final String ROCK_TAG = "lightborn_meteor_rock";

    private static final List<Display.BlockDisplay> ROCKS = new ArrayList<>();
    /** Ticks from cast to impact (owner, 2026-11-15: three seconds, straight down). */
    static final int METEOR_FALL = 60;
    /** Height the player's meteor falls from; shorter falls (a boss's) start proportionally lower. */
    private static final double METEOR_HEIGHT = 60;

    private static final float ROCK_SIZE = 2.4f;
    /** Impact radius before Cataclysm ranks (+1 each, 3 ranks back to the first version's 6). */
    static final double METEOR_RADIUS = 3;

    /** Share of the fall covered after {@code tick} ticks: it speeds up as it comes down. */
    private static double fallCurve(int tick, int fall) {
        return Math.pow(Math.max(0, tick) / (double) fall, 1.6);
    }

    /** A glowing magma block the size of a small boulder, drawn by a block display. */
    private static Display.BlockDisplay meteorRock(ServerLevel level, Vec3 at) {
        return trackedRock(level, at, Blocks.MAGMA_BLOCK.defaultBlockState());
    }

    static void thrownRock(ServerLevel level, Vec3 from, Vec3 to, int ticks, Runnable impact) {
        var school = CONTEXT.get();
        var rock = trackedRock(level, from, Blocks.STONE.defaultBlockState());
        for (int i = 1; i <= ticks; i++) {
            int tick = i;
            Scheduler.later(i, () -> {
                double t = tick / (double) ticks;
                Vec3 at = from.lerp(to, t).add(0, 12 * t * (1 - t), 0);
                StoryGlow.projectile(level, at, tick);
                if (rock != null && !rock.isRemoved()) {
                    rock.setPos(at.x, at.y, at.z);
                    spin(rock, tick);
                }
                if (tick == ticks) {
                    if (rock != null) {
                        rock.discard();
                        ROCKS.remove(rock);
                    }
                    level.sendParticles(
                            new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState()),
                            to.x,
                            to.y,
                            to.z,
                            32,
                            0.7,
                            0.3,
                            0.7,
                            0.12);
                    withSpell(school, impact);
                }
            });
        }
    }

    private static Display.BlockDisplay trackedRock(ServerLevel level, Vec3 at, BlockState block) {
        Display.BlockDisplay d = EntityTypes.BLOCK_DISPLAY.create(level, EntitySpawnReason.COMMAND);
        if (d == null) return null;
        d.setBlockState(block);
        d.setBrightnessOverride(new Brightness(15, 15));
        d.setPosRotInterpolationDuration(1);
        d.setViewRange(4f);
        d.setPos(at.x, at.y, at.z);
        spin(d, 0);
        d.addTag(ROCK_TAG);
        ROCKS.add(d);
        level.addFreshEntity(d);
        return d;
    }

    /** Tumbles the rock about its own centre; the client interpolates between ticks. */
    private static void spin(Display.BlockDisplay d, int tick) {
        Quaternionf rot = new Quaternionf().rotateAxis(tick * 0.35f, new Vector3f(1, 0.6f, 0.3f).normalize());
        // Display transform is translation * rotation * scale: shift by the rotated half-size to spin round the centre.
        Vector3f offset = rot.transform(new Vector3f(ROCK_SIZE / 2)).negate();
        d.setTransformation(new Transformation(offset, rot, new Vector3f(ROCK_SIZE), new Quaternionf()));
        d.setTransformationInterpolationDelay(0);
        d.setTransformationInterpolationDuration(1);
    }

    /** A meteor rock or ore glow this server spawned and still tracks; any other tagged one is a leftover. */
    static boolean isLiveDisplay(Entity e) {
        return ROCKS.contains(e) || GLOWS.containsKey(e);
    }

    /** Server stopping: no rock or ore glow is saved into the world. */
    static void clearDisplays() {
        for (Display.BlockDisplay d : ROCKS) d.discard();
        ROCKS.clear();
        for (Display.BlockDisplay d : GLOWS.keySet()) d.discard();
        GLOWS.clear();
    }

    /**
     * The warning circle: six close rings of small embers make a thick band, plus a self-lit flame edge. Small embers
     * on purpose: a dust particle lives longer the bigger it is (8 to 40 ticks at scale 1), so the band clears within
     * about a second of the impact instead of hanging around.
     */
    private static void meteorOutline(ServerLevel level, Vec3 c, double radius) {
        DustParticleOptions ember = new DustParticleOptions(0xFF6A00, 1.0f);
        int points = (int) (26 * radius);
        for (int i = 0; i < 6; i++) Bosses.ring(level, c, radius - 0.12 * i, ember, points);
        Bosses.ring(
                level,
                c,
                radius - 0.3,
                ParticleTypes.SMALL_FLAME,
                points / 2); // dust takes the world's light; flame reads at night
    }

    /** A random point inside the impact disc, at most {@code within} from the centre. */
    private static Vec3 inDisc(ServerLevel level, Vec3 c, double within) {
        double a = level.getRandom().nextDouble() * Math.PI * 2;
        double r = Math.sqrt(level.getRandom().nextDouble()) * within;
        return new Vec3(c.x + Math.cos(a) * r, c.y, c.z + Math.sin(a) * r);
    }

    /**
     * Blast, ground debris, a burning shockwave out to the edge and a smoke column. Everything spawns inside the
     * warning circle with little sideways speed, so the splash never spills past the outline.
     */
    private static void meteorImpact(ServerLevel level, Vec3 t, double radius) {
        for (int i = 0; i < 3 + (int) (radius * 1.5); i++) {
            Vec3 q = inDisc(level, t, radius * 0.6);
            level.sendParticles(ParticleTypes.EXPLOSION, true, true, q.x, q.y + 0.6, q.z, 1, 0, 0, 0, 0);
        }
        BlockState ground = level.getBlockState(BlockPos.containing(t.x, t.y - 0.5, t.z));
        if (ground.isAir()) ground = Blocks.DIRT.defaultBlockState();
        BlockParticleOption debris = new BlockParticleOption(ParticleTypes.BLOCK, ground);
        for (int i = 0; i < (int) (radius * 30); i++) {
            Vec3 q = inDisc(level, t, radius * 0.8);
            // count 0: the three numbers are the velocity. Mostly up, barely sideways.
            level.sendParticles(
                    debris,
                    true,
                    true,
                    q.x,
                    q.y + 0.2,
                    q.z,
                    0,
                    (level.getRandom().nextDouble() - 0.5) * 0.1,
                    0.35 + level.getRandom().nextDouble() * 0.35,
                    (level.getRandom().nextDouble() - 0.5) * 0.1,
                    1.0);
        }
        for (int i = 0; i < (int) (radius * 25); i++) {
            Vec3 q = inDisc(level, t, radius * 0.9);
            level.sendParticles(ParticleTypes.FLAME, q.x, q.y + 0.2, q.z, 1, 0, 0.1, 0, 0.01);
        }
        for (int i = 0; i < (int) (radius * 6); i++) {
            Vec3 q = inDisc(level, t, Math.max(0.5, radius - 1.2)); // lava pops hop about a block
            level.sendParticles(ParticleTypes.LAVA, q.x, q.y + 0.3, q.z, 1, 0, 0, 0, 0);
        }
        level.playSound(null, t.x, t.y, t.z, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 3.0f, 0.6f);
        level.playSound(null, t.x, t.y, t.z, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 1.5f, 0.5f);
        for (int i = 0; i <= 6; i++) {
            int step = i;
            Scheduler.later(step + 1, () -> {
                double r = 0.5 + (radius - 0.5) * step / 6.0;
                Bosses.ring(level, t, r, ParticleTypes.FLAME, (int) (12 * r) + 4);
                Bosses.ring(level, t, r, ParticleTypes.SMOKE, (int) (6 * r) + 2);
            });
        }
        for (int i = 0; i < 40; i += 4) {
            Scheduler.later(
                    i + 2,
                    () -> level.sendParticles(
                            ParticleTypes.CAMPFIRE_SIGNAL_SMOKE,
                            true,
                            true,
                            t.x,
                            t.y + 0.5,
                            t.z,
                            2,
                            0.4,
                            0.1,
                            0.4,
                            0.01));
        }
    }

    // ---------------------------------------------------------------- Emberwalk

    static final double WALK_RADIUS = 1.3;
    static final int WALK_TICKS = 1200;

    static final class Walk {
        int ticks;
        final double radius;

        Walk(int ticks, double radius) {
            this.ticks = ticks;
            this.radius = radius;
        }
    }

    static final Map<ServerPlayer, Walk> WALKS = new IdentityHashMap<>();

    /** For a minute you cannot burn, and lava hardens under your feet as you walk on it. */
    static boolean emberwalk(ServerLevel level, ServerPlayer p) {
        int ticks = SpellUpgrades.scaleInt(Spell.EMBERWALK, DURATION, WALK_TICKS);
        WALKS.put(p, new Walk(ticks, SpellUpgrades.scale(Spell.EMBERWALK, AREA, WALK_RADIUS)));
        p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, ticks, 0, false, false, true));
        p.clearFire();
        crust(level, p, WALKS.get(p).radius);
        atFeet(p, new DustParticleOptions(0xFF8A3A, 1f), ParticleTypes.FLAME, 14);
        sound(level, p.position(), SoundEvents.FIRECHARGE_USE, .8f, .8f);
        sound(level, p.position(), SoundEvents.BASALT_PLACE, 1f, .7f);
        return true;
    }

    static boolean walking(ServerPlayer p) {
        return WALKS.containsKey(p);
    }

    /** A monster that strikes an Emberwalker, up close or from afar, catches fire (owner, 2026-11-22). */
    static void afterDamage(LivingEntity hurt, DamageSource source, float baseTaken, float taken, boolean blocked) {
        if (!(hurt instanceof ServerPlayer p) || !WALKS.containsKey(p)) return;
        if (!(source.getEntity() instanceof LivingEntity attacker) || !monster(p, attacker)) return;
        attacker.igniteForSeconds(4);
        ((ServerLevel) attacker.level())
                .sendParticles(
                        ParticleTypes.FLAME,
                        attacker.getX(),
                        attacker.getY() + attacker.getBbHeight() * .5,
                        attacker.getZ(),
                        10,
                        .25,
                        .4,
                        .25,
                        .02);
    }

    static void tickWalks() {
        for (var it = WALKS.entrySet().iterator(); it.hasNext(); ) {
            var entry = it.next();
            var p = entry.getKey();
            var w = entry.getValue();
            if (p.isRemoved() || !p.isAlive() || --w.ticks < 0) {
                it.remove();
                continue;
            }
            p.clearFire();
            var level = p.level();
            crust(level, p, w.radius);
            if (w.ticks % 40 == 0) {
                if (SpellUpgrades.perk(p, Spell.EMBERWALK, "Smouldering Aura"))
                    for (var e : Perks.nearestMonsters(p, null, p.position(), 3, 64)) e.igniteForSeconds(3);
                if (SpellUpgrades.perk(p, Spell.EMBERWALK, "Lava Heart")
                        && (p.isInLava()
                                || level.getBlockState(p.blockPosition().below())
                                        .is(EmberCrust.CRUST))) p.heal(1);
            }
            if (w.ticks % 10 == 0) {
                if (SpellUpgrades.perk(p, Spell.EMBERWALK, "Ember Speed")
                        && level.getBlockState(p.blockPosition().below()).is(EmberCrust.CRUST))
                    p.addEffect(new MobEffectInstance(MobEffects.SPEED, 20, 0, false, false, true));
                if (SpellUpgrades.perk(p, Spell.EMBERWALK, "Cinder Shield"))
                    p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 20, 0, false, false, true));
            }
            if (w.ticks % 3 == 0)
                level.sendParticles(ParticleTypes.SMALL_FLAME, p.getX(), p.getY() + .1, p.getZ(), 1, .3, 0, .3, .01);
        }
    }

    /** Hardens the lava round and under the walker's feet; each crust melts back on its own once left. */
    static int crust(ServerLevel level, ServerPlayer p, double radius) {
        BlockPos feet = BlockPos.containing(p.getX(), p.getY() - .2, p.getZ());
        int r = (int) Math.ceil(radius), made = 0;
        for (int dx = -r; dx <= r; dx++)
            for (int dz = -r; dz <= r; dz++) {
                if (dx * dx + dz * dz > radius * radius) continue;
                BlockPos at = feet.offset(dx, 0, dz);
                var fluid = level.getFluidState(at);
                if (!fluid.is(FluidTags.LAVA) || !level.getBlockState(at).is(Blocks.LAVA)) continue;
                if (!level.mayInteract(p, at)) continue;
                level.setBlockAndUpdate(
                        at, EmberCrust.CRUST.defaultBlockState().setValue(EmberCrust.SOURCE, fluid.isSource()));
                level.scheduleTick(at, EmberCrust.CRUST, EmberCrust.HOLD_TICKS);
                made++;
            }
        if (made > 0) {
            level.sendParticles(ParticleTypes.LARGE_SMOKE, p.getX(), p.getY() + .05, p.getZ(), 2, .5, 0, .5, .01);
            if (level.getRandom().nextInt(4) == 0) sound(level, p.position(), SoundEvents.LAVA_EXTINGUISH, .3f, 1.4f);
        }
        return made;
    }

    // ---------------------------------------------------------------- Cinderseed (owner, 2026-12-11)

    static final Map<LivingEntity, Cinder> CINDERS = new IdentityHashMap<>();

    /** A burning seed in one creature: it bursts and seeds the nearest monsters, which burst in turn. */
    static final class Cinder {
        final ServerPlayer owner;
        final ServerLevel level;
        final CastContext.Cast cast;
        final double dmg, radius;
        final int fuse, depth, maxDepth, spread;
        final Set<LivingEntity> chain;
        final boolean smolder, heart;
        Vec3 last = Vec3.ZERO;
        int age;
        /** The seed made visible (2026-12-12; it was a few flame specks): a burning bud over the creature's head. */
        Display.ItemDisplay bud;

        Cinder(ServerPlayer owner, double dmg, CastContext.Cast cast) {
            this.owner = owner;
            this.level = owner.level();
            this.cast = cast;
            this.dmg = dmg;
            radius = SpellUpgrades.scale(Spell.CINDERSEED, SpellUpgrades.Stat.AREA, 3);
            fuse = SpellUpgrades.perk(owner, Spell.CINDERSEED, "Short Fuse") ? 40 : 60;
            depth = 0;
            maxDepth = SpellUpgrades.perk(owner, Spell.CINDERSEED, "Spreading Blaze") ? 5 : 3;
            spread = SpellUpgrades.add(Spell.CINDERSEED, SpellUpgrades.Stat.COUNT, 2);
            chain = new HashSet<>();
            smolder = SpellUpgrades.perk(owner, Spell.CINDERSEED, "Lingering Embers");
            heart = SpellUpgrades.perk(owner, Spell.CINDERSEED, "Kindling Soul");
        }

        /** The next link: the same fire, one step further along the chain. */
        Cinder(Cinder from) {
            owner = from.owner;
            level = from.level;
            cast = from.cast;
            dmg = from.dmg;
            radius = from.radius;
            fuse = from.fuse;
            depth = from.depth + 1;
            maxDepth = from.maxDepth;
            spread = from.spread;
            chain = from.chain;
            smolder = from.smolder;
            heart = from.heart;
        }
    }

    static boolean cinderseed(ServerLevel level, ServerPlayer p, double dmg) {
        LivingEntity t = Spells.lookTarget(p, 24);
        if (t == null) {
            SpellKit.say(p, "Look at a creature to plant the seed");
            return false;
        }
        plant(new Cinder(p, dmg, CastContext.current()), t);
        SpellKit.sound(level, t.position(), SoundEvents.FIRECHARGE_USE, 1f, 1.3f);
        return true;
    }

    private static void plant(Cinder c, LivingEntity t) {
        c.chain.add(t);
        c.last = SpellKit.chest(t);
        CINDERS.put(t, c);
    }

    /** The bud rides above the head, swelling and spinning faster as the fuse burns down. */
    private static void cinderBud(Cinder c, LivingEntity e) {
        Vec3 over = c.last.add(0, e.getBbHeight() * .5 + .7, 0);
        if (c.bud == null) {
            c.bud = SpellKit.effectItem(c.level, over, Items.TORCHFLOWER_SEEDS, "cinder_bud");
            if (c.bud == null) return;
        }
        c.bud.setPos(over.x, over.y, over.z);
        float ripe = Math.min(1, c.age / (float) c.fuse);
        float size = .55f + ripe * .75f + (float) Math.sin(c.age * (.3 + ripe)) * .08f * (1 + ripe * 2);
        SpellKit.poseItem(c.bud, new Quaternionf().rotationY(c.age * (.08f + ripe * .35f)), size, size, size);
    }

    /** The burst: a lotus of eight fire petals opens flat round the seed, then burns away. */
    private static void fireLotus(ServerLevel level, Vec3 at, double radius) {
        for (int i = 0; i < 8; i++) {
            float a = (float) (i * Math.PI / 4);
            var petal = SpellKit.effectItem(level, at, Items.BLAZE_POWDER, "cinder_petal");
            if (petal == null) continue;
            float len = (float) radius * 1.1f;
            SpellKit.poseFromBase(petal, new Quaternionf().rotationY(a).rotateX(.15f), .6f, .3f, 1);
            Scheduler.later(
                    1,
                    () -> SpellKit.poseFromBase(
                            petal, new Quaternionf().rotationY(a).rotateX(1.25f), 1.8f, len, 3));
            Scheduler.later(
                    9,
                    () -> SpellKit.poseFromBase(
                            petal, new Quaternionf().rotationY(a).rotateX(1.5f), .2f, len * 1.15f, 6));
            SpellKit.dropLater(petal, 15);
        }
    }

    /** A seed flies on to the next creature it kindles. */
    private static void flyingSeed(ServerLevel level, Vec3 from, LivingEntity to) {
        var seed = SpellKit.effectItem(level, from, Items.TORCHFLOWER_SEEDS, "cinder_bud");
        if (seed == null) return;
        for (int t = 0; t <= 6; t++) {
            int tick = t;
            Scheduler.later(tick, () -> {
                if (seed.isRemoved()) return;
                Vec3 end = SpellKit.chest(to).add(0, to.getBbHeight() * .5 + .7, 0);
                Vec3 p = from.lerp(end, tick / 6.0).add(0, Math.sin(Math.PI * tick / 6.0) * 1.5, 0);
                seed.setPos(p.x, p.y, p.z);
                SpellKit.poseItem(seed, new Quaternionf().rotationY(tick * .8f), .5f, .5f, .5f);
            });
        }
        SpellKit.dropLater(seed, 7);
    }

    // ---------------------------------------------------------------- Phoenix Dive

    /**
     * A phoenix of item displays (2026-12-12): a body, two flat flame wings that flap from the shoulders, and a streaming
     * tail. It rises from the caster's side through a curve overhead (RISE ticks), then dives in a straight line to
     * where they looked (DIVE ticks), searing monsters within 2.5 blocks of its path once each, and bursts.
     */
    static final List<Phoenix> PHOENIXES = new ArrayList<>();

    static final int PHOENIX_RISE = 16, PHOENIX_DIVE_TICKS = 12;

    static final class Phoenix {
        final ServerPlayer owner;
        final ServerLevel level;
        final CastContext.Cast cast = CastContext.current();
        final double dmg, radius;
        final Vec3 target;
        Vec3 start, bend, high;
        /** Born Again: how many dives it has made. */
        int dives = 1;

        /** Its wings killed something on the way down: as good as the burst for {@code Born Again}. */
        boolean slew;

        final Set<LivingEntity> seared = new HashSet<>();
        Vec3 pos, last;
        int age;
        Display.ItemDisplay body, wingL, wingR, tail;

        Phoenix(ServerPlayer owner, double dmg, Vec3 target) {
            this.owner = owner;
            this.level = owner.level();
            this.dmg = dmg;
            this.target = target;
            radius = SpellUpgrades.scale(Spell.PHOENIX_DIVE, SpellUpgrades.Stat.AREA, 4);
            Vec3 flat = new Vec3(owner.getLookAngle().x, 0, owner.getLookAngle().z);
            flat = flat.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : flat.normalize();
            Vec3 side = new Vec3(-flat.z, 0, flat.x);
            start = owner.position().add(side.scale(1.4)).add(0, 1, 0);
            bend = owner.position().add(side.scale(-7)).add(flat.scale(-2)).add(0, 11, 0);
            high = owner.position().add(flat.scale(5)).add(0, 10, 0);
            pos = last = start;
        }

        void drop() {
            SpellKit.drop(body);
            SpellKit.drop(wingL);
            SpellKit.drop(wingR);
            SpellKit.drop(tail);
        }
    }

    static boolean phoenixDive(ServerLevel level, ServerPlayer p, double dmg) {
        double reach = SpellUpgrades.scale(Spell.PHOENIX_DIVE, SpellUpgrades.Stat.REACH, 30);
        LivingEntity t = Spells.lookTarget(p, reach);
        Vec3 target = t != null ? t.position() : SpellKit.groundAim(p, reach);
        if (target == null) target = p.getEyePosition().add(p.getLookAngle().scale(reach));
        hatch(p, dmg, target);
        SpellKit.sound(level, p.position(), SoundEvents.BLAZE_SHOOT, 1.2f, .6f);
        SpellKit.sound(level, p.position(), SoundEvents.ENDER_DRAGON_FLAP, 1f, 1.4f);
        return true;
    }

    private static Phoenix hatch(ServerPlayer p, double dmg, Vec3 target) {
        ServerLevel level = p.level();
        var bird = new Phoenix(p, dmg, target);
        bird.body = SpellKit.effectItem(level, bird.start, Items.FIRE_CHARGE, "phoenix_body");
        bird.wingL = SpellKit.effectItem(level, bird.start, Items.FIRE_CHARGE, "phoenix_wing");
        bird.wingR = SpellKit.effectItem(level, bird.start, Items.FIRE_CHARGE, "phoenix_wing");
        bird.tail = SpellKit.effectItem(level, bird.start, Items.FIRE_CHARGE, "phoenix_tail");
        for (var part : new Display.ItemDisplay[] {bird.body, bird.wingL, bird.wingR, bird.tail})
            if (part != null) SpellKit.poseItem(part, new Quaternionf(), 0, 0, 0);
        PHOENIXES.add(bird);
        return bird;
    }

    /** Born Again: out of its own burst it climbs, turns and dives at the next monster. */
    private static void rise(Phoenix b) {
        var next = Perks.nearestMonsters(b.owner, null, b.target, 16, 1);
        if (next.isEmpty()) return;
        Vec3 to = next.getFirst().position();
        CastContext.resume(b.cast, () -> {
            var bird = hatch(b.owner, b.dmg, to);
            bird.dives = b.dives + 1;
            bird.start = b.target.add(0, .5, 0);
            Vec3 way = to.subtract(b.target).multiply(1, 0, 1);
            way = way.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : way.normalize();
            bird.bend = b.target.add(way.scale(-5)).add(0, 9, 0);
            bird.high = to.add(way.scale(-3)).add(0, 10, 0);
            bird.pos = bird.last = bird.start;
        });
        SpellKit.sound(b.level, b.target, SoundEvents.BLAZE_SHOOT, 1f, .8f);
    }

    static void tickPhoenixes() {
        var again = new ArrayList<Phoenix>();
        for (var it = PHOENIXES.iterator(); it.hasNext(); ) {
            var b = it.next();
            if (!b.owner.isAlive() || b.owner.level() != b.level) {
                b.drop();
                it.remove();
                continue;
            }
            b.age++;
            b.last = b.pos;
            boolean diving = b.age > PHOENIX_RISE;
            if (!diving) {
                double k = b.age / (double) PHOENIX_RISE;
                // A quadratic curve: out to the side and up, round behind, to the top of the dive.
                b.pos = b.start
                        .scale((1 - k) * (1 - k))
                        .add(b.bend.scale(2 * k * (1 - k)))
                        .add(b.high.scale(k * k));
            } else {
                double k = Math.min(1, (b.age - PHOENIX_RISE) / (double) PHOENIX_DIVE_TICKS);
                b.pos = b.high.lerp(b.target.add(0, .6, 0), Math.pow(k, 1.5));
                searPath(b);
            }
            showPhoenix(b, diving);
            if (b.age % 2 == 0)
                b.level.sendParticles(ParticleTypes.FLAME, b.pos.x, b.pos.y, b.pos.z, 6, .5, .3, .5, .02);
            if (b.age % 6 == 0) SpellKit.sound(b.level, b.pos, SoundEvents.ENDER_DRAGON_FLAP, .8f, 1.6f);
            if (b.age >= PHOENIX_RISE + PHOENIX_DIVE_TICKS) {
                b.drop();
                it.remove();
                if (phoenixBurst(b, 1) && b.dives < 3 && SpellUpgrades.perk(b.owner, Spell.PHOENIX_DIVE, "Born Again"))
                    again.add(b);
            }
        }
        again.forEach(FireSpells::rise);
    }

    private static void searPath(Phoenix b) {
        double share = SpellUpgrades.perk(b.owner, Spell.PHOENIX_DIVE, "Searing Wings") ? 1 : .5;
        for (LivingEntity e : b.level.getEntitiesOfClass(
                LivingEntity.class,
                new net.minecraft.world.phys.AABB(b.last, b.pos).inflate(2.5),
                e -> Spells.canHitDirect(b.owner, e) && !b.seared.contains(e))) {
            if (SpellKit.distToSegment(e.getBoundingBox().getCenter(), b.last, b.pos) > 2.5) continue;
            b.seared.add(e);
            Spells.hit(b.owner, e, b.dmg * share, Spell.PHOENIX_DIVE, b.cast);
            if (!e.isAlive()) b.slew = true;
            if (e.isAlive()) e.igniteForSeconds(4);
        }
    }

    /** Poses the four parts along the flight direction; all hidden within 3 blocks of the caster's eyes. */
    private static void showPhoenix(Phoenix b, boolean diving) {
        Vec3 d = b.pos.subtract(b.last);
        if (d.lengthSqr() < 1e-6) d = b.high.subtract(b.start);
        d = d.normalize();
        boolean near = b.pos.distanceTo(b.owner.getEyePosition()) < 3;
        float s = near ? 0 : 1;
        Vec3 side = new Vec3(-d.z, 0, d.x);
        side = side.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : side.normalize();
        Vec3 up = side.cross(d).normalize();
        if (up.y < 0) up = up.scale(-1);
        if (b.body != null) {
            b.body.setPos(b.pos.x, b.pos.y, b.pos.z);
            float yaw = (float) Math.atan2(-d.x, -d.z), pitch = (float) Math.asin(Math.max(-1, Math.min(1, d.y)));
            SpellKit.poseItem(b.body, new Quaternionf().rotationYXZ(yaw, pitch, 0), 2.8f * s, 2.8f * s, 2.8f * s);
        }
        double flap = diving ? -.25 : Math.sin(b.age * .9) * .7;
        double sweep = diving ? 1.6 : .6, span = 3.6;
        for (int sign : new int[] {1, -1}) {
            var wing = sign == 1 ? b.wingR : b.wingL;
            if (wing == null) continue;
            Vec3 shoulder = b.pos.add(side.scale(sign * .35)).add(up.scale(.25));
            Vec3 tip = shoulder.add(side.scale(sign * span * Math.cos(flap)))
                    .add(up.scale(span * Math.sin(flap)))
                    .subtract(d.scale(sweep));
            Vec3 axis = tip.subtract(shoulder).normalize();
            SpellKit.span(wing, shoulder, tip, 2.4f * s, flatSpin(axis, up));
            // Fire traced along the wing every tick. Displays are lit from above, so a wing seen from below draws at
            // about 40% brightness; particles are always full-bright, so the wing reads as burning from any angle.
            if (!near) {
                var rng = b.level.getRandom();
                for (int k = 0; k < 6; k++) {
                    double along = rng.nextDouble();
                    Vec3 at = shoulder.lerp(tip, along).subtract(d.scale(rng.nextDouble() * 1.1 * (1 - along * .5)));
                    b.level.sendParticles(
                            k % 3 == 0 ? ParticleTypes.SMALL_FLAME : ParticleTypes.FLAME,
                            at.x,
                            at.y,
                            at.z,
                            1,
                            .05,
                            .05,
                            .05,
                            .004);
                }
            }
        }
        if (b.tail != null) {
            Vec3 root = b.pos.subtract(d.scale(.6));
            Vec3 end = root.subtract(d.scale(3.4)).add(up.scale(Math.sin(b.age * .7) * .4));
            SpellKit.span(
                    b.tail, root, end, 1.8f * s, flatSpin(end.subtract(root).normalize(), up));
        }
    }

    /** The spin about {@code axis} that turns a flat (generated) model's face toward {@code up}. */
    private static float flatSpin(Vec3 axis, Vec3 up) {
        var q = new Quaternionf().rotationTo(0, 1, 0, (float) axis.x, (float) axis.y, (float) axis.z);
        var x = q.transform(new org.joml.Vector3f(1, 0, 0));
        var z = q.transform(new org.joml.Vector3f(0, 0, 1));
        return (float) Math.atan2(x.x * up.x + x.y * up.y + x.z * up.z, z.x * up.x + z.y * up.y + z.z * up.z);
    }

    /** True when the burst killed something. */
    private static boolean phoenixBurst(Phoenix b, double share) {
        Vec3 at = b.target;
        boolean killed = b.slew;
        boolean wild = SpellUpgrades.perk(b.owner, Spell.PHOENIX_DIVE, "Wildfire");
        for (LivingEntity m : Perks.nearestMonsters(b.owner, null, at, b.radius, 32)) {
            if (wild) SchoolPerks.tinder(b.owner, m, b.dmg * .5, b.cast);
            Spells.hit(b.owner, m, b.dmg * share, Spell.PHOENIX_DIVE, b.cast);
            if (m.isAlive()) m.igniteForSeconds(4);
            else killed = true;
        }
        if (share >= 1 && SpellUpgrades.perk(b.owner, Spell.PHOENIX_DIVE, "Rebirth Flame")) b.owner.heal(4);
        var ring = SpellKit.effectItem(b.level, at.add(0, .15, 0), Items.FIRE_CHARGE, "phoenix_burst");
        if (ring != null) {
            var flat = new Quaternionf().rotationX((float) (-Math.PI / 2));
            float full = (float) (b.radius * 2.3 * (share >= 1 ? 1 : .7));
            SpellKit.poseItem(ring, flat, full * .2f, full * .2f, .02f);
            Scheduler.later(1, () -> SpellKit.poseItem(ring, new Quaternionf(flat).rotateZ(.4f), full, full, .02f));
            Scheduler.later(
                    8,
                    () -> SpellKit.poseItem(
                            ring, new Quaternionf(flat).rotateZ(.9f), full * 1.15f, full * 1.15f, .02f));
            SpellKit.dropLater(ring, 14);
        }
        b.level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, at.x, at.y + .5, at.z, 1, 0, 0, 0, 0);
        b.level.sendParticles(ParticleTypes.FLAME, at.x, at.y + 1, at.z, 90, b.radius * .4, 1.2, b.radius * .4, .12);
        b.level.sendParticles(ParticleTypes.LAVA, at.x, at.y + .5, at.z, 12, b.radius * .3, .3, b.radius * .3, 0);
        SpellKit.sound(b.level, at, SoundEvents.GENERIC_EXPLODE.value(), 1.2f, .8f);
        SpellKit.sound(b.level, at, SoundEvents.BLAZE_DEATH, 1f, .7f);
        return killed;
    }

    static void tickCinders() {
        // Keys, not entries: an IdentityHashMap's entries go stale once its iteration ends.
        List<LivingEntity> due = new ArrayList<>();
        for (var entry : CINDERS.entrySet()) {
            LivingEntity e = entry.getKey();
            Cinder c = entry.getValue();
            c.age++;
            if (e.isAlive() && !e.isRemoved()) c.last = SpellKit.chest(e);
            cinderBud(c, e);
            if (c.age % 3 == 0) {
                double a = c.age * .5;
                c.level.sendParticles(
                        ParticleTypes.SMALL_FLAME,
                        c.last.x + Math.cos(a) * .5,
                        c.last.y,
                        c.last.z + Math.sin(a) * .5,
                        1,
                        0,
                        0,
                        0,
                        0);
            }
            if (c.age % 12 == 0) c.level.sendParticles(ParticleTypes.LAVA, c.last.x, c.last.y, c.last.z, 1, 0, 0, 0, 0);
            if (c.age >= c.fuse || !e.isAlive()) due.add(e);
        }
        for (LivingEntity done : due) {
            Cinder c = CINDERS.remove(done);
            SpellKit.drop(c.bud);
            Vec3 at = c.last;
            fireLotus(c.level, at, c.radius);
            for (LivingEntity m : Perks.nearestMonsters(c.owner, null, at, c.radius, 16)) {
                Spells.hit(c.owner, m, c.dmg, Spell.CINDERSEED, c.cast);
                if (m.isAlive()) m.igniteForSeconds(c.smolder ? 6 : 3);
            }
            c.level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z, 1, 0, 0, 0, 0);
            c.level.sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 40, c.radius * .4, .4, c.radius * .4, .08);
            SpellKit.sound(c.level, at, SoundEvents.GENERIC_EXPLODE.value(), .7f, 1.4f);
            if (c.heart) Perks.mana(c.owner, 2);
            if (c.depth >= c.maxDepth || !c.owner.isAlive()) continue;
            int planted = 0;
            for (LivingEntity n : Perks.nearestMonsters(c.owner, null, at, 6, 16)) {
                if (planted >= c.spread) break;
                if (c.chain.contains(n) || CINDERS.containsKey(n) || !n.isAlive()) continue;
                plant(new Cinder(c), n);
                SpellKit.line(c.level, at, SpellKit.chest(n), ParticleTypes.FLAME, .4);
                flyingSeed(c.level, at, n);
                planted++;
            }
        }
    }
}
