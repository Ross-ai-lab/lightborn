package lightborn;

import static lightborn.SpellKit.*;
import static lightborn.SpellKit.chest;
import static lightborn.SpellKit.sound;
import static lightborn.SpellUpgrades.Stat.*;
import static lightborn.SpellUpgrades.Stat.AREA;
import static lightborn.SpellUpgrades.Stat.DURATION;
import static lightborn.SpellUpgrades.Stat.REACH;
import static lightborn.Spells.ring;
import static lightborn.Spells.sound;
import static lightborn.Spells.withSpell;

import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Frost spells: ice and cold, each building frostbite ({@link Frostbite}). Frost Nova, Blizzard, Sentinel and
 * Frostwalk.
 */
public final class FrostSpells {
    private FrostSpells() {}

    static boolean perform(ServerLevel level, ServerPlayer p, Spell spell, double dmg) {
        return switch (spell) {
            case FROST_NOVA -> {
                frostNova(level, p, dmg, SpellUpgrades.scale(spell, AREA, 6));
                yield true;
            }
            case EYE_OF_WINTER -> eyeOfWinter(level, p, dmg);
            case FROST_BOMB -> frostBomb(level, p, dmg);
            case FROSTBOLT -> frostbolt(level, p, dmg);
            case BLIZZARD -> blizzard(level, p, dmg);
            case SENTINEL -> sentinel(level, p, dmg);
            case FROSTWALK -> frostwalk(level, p);
            case WINTERS_BREATH -> wintersBreath(level, p, dmg);
            case RIMEWYRM -> rimewyrm(level, p, dmg);
            case FENRIR_BITE -> FenrirBite.cast(p, dmg);
            default -> throw new IllegalArgumentException(spell + " is not a frost spell");
        };
    }

    static void tick(MinecraftServer server) {
        tickWinterEyes();
        tickFrostBombs();
        tickSentries();
        tickBlizzards();
        tickChill();
        tickFrost();
        tickWyrms();
    }

    static void clear() {
        WINTER_EYES.forEach(eye -> drop(eye.core));
        WINTER_EYES.clear();
        FROST_BOMBS.forEach(bomb -> drop(bomb.core));
        FROST_BOMBS.clear();
        SENTRIES.forEach(s -> s.parts.forEach(SpellKit::drop));
        SENTRIES.clear();
        BLIZZARDS.forEach(Blizzard::drop);
        BLIZZARDS.clear();
        CHILLED.clear();
        FROST.clear();
        WYRMS.forEach(w -> w.parts.forEach(SpellKit::drop));
        WYRMS.clear();
    }

    /** How many of each effect are running, for the self-test. */
    static int live(String what) {
        return switch (what) {
            case "sentries" -> SENTRIES.size();
            case "blizzards" -> BLIZZARDS.size();
            case "chilled" -> CHILLED.size();
            case "frost" -> FROST.size();
            default -> -1;
        };
    }

    /** Before armour: a monster the Sentinel chilled takes more from everything but the crystal's own shard. */
    static float sentryIncoming(LivingEntity target, float amount) {
        if (!shardLanding && sentryChilled(target)) amount *= (float) CHILL_HARM;
        return amount;
    }

    private static final DustParticleOptions WINTER = new DustParticleOptions(0xA3EDFF, 1.1f);
    private static final DustParticleOptions WINTER_TRACE = new DustParticleOptions(0xD0F0FF, .48f);
    private static final List<WinterEye> WINTER_EYES = new ArrayList<>();
    private static final List<FrostBomb> FROST_BOMBS = new ArrayList<>();
    private static final int FROST_BOMB_TICKS = 80;
    private static final int WINTER_EYE_TICKS = 120;
    private static final double WINTER_EYE_SPEED = .31 * .30;

    private static final class WinterEye {
        final ServerPlayer owner;
        final ServerLevel level;
        final CastContext.Cast cast = CastContext.current();
        final Display.ItemDisplay core;
        final int life, shardLife;
        final double damage;
        final boolean wake, flurry;
        final Set<LivingEntity> freezeAttempts;
        final Vec3 heading;
        Vec3 position;
        int age, heat;

        WinterEye(ServerPlayer owner, Vec3 position, Vec3 heading, double damage, Set<LivingEntity> freezeAttempts) {
            this.owner = owner;
            this.level = owner.level();
            this.position = position;
            this.heading = heading;
            this.freezeAttempts = freezeAttempts;
            this.damage = damage;
            life = SpellUpgrades.scaleInt(Spell.EYE_OF_WINTER, DURATION, WINTER_EYE_TICKS);
            shardLife = SpellUpgrades.scaleInt(Spell.EYE_OF_WINTER, REACH, 7);
            wake = perk(owner, Spell.EYE_OF_WINTER, "Frozen Wake");
            flurry = perk(owner, Spell.EYE_OF_WINTER, "Last Flurry");
            core = effectItem(level, position, Items.SNOWBALL, "winter_eye");
            if (core != null) {
                core.addTag("lightborn_winter_vortex");
                core.setBillboardConstraints(Display.BillboardConstraints.CENTER);
            }
        }
    }

    static boolean eyeOfWinter(ServerLevel level, ServerPlayer p, double damage) {
        Vec3 look = p.getLookAngle();
        Vec3 start = p.getEyePosition().add(look.scale(.75));
        Set<LivingEntity> freezeAttempts = new java.util.HashSet<>();
        if (perk(p, Spell.EYE_OF_WINTER, "Twin Eyes")) {
            WINTER_EYES.add(new WinterEye(p, start, look.yRot(-.17f), damage * .65, freezeAttempts));
            WINTER_EYES.add(new WinterEye(p, start, look.yRot(.17f), damage * .65, freezeAttempts));
        } else WINTER_EYES.add(new WinterEye(p, start, look, damage, freezeAttempts));
        sound(level, start, SoundEvents.AMETHYST_BLOCK_CHIME, 1f, 1.6f);
        return true;
    }

    static void tickWinterEyes() {
        for (var it = WINTER_EYES.iterator(); it.hasNext(); ) {
            var eye = it.next();
            var level = eye.level;
            if (!eye.owner.isAlive() || eye.owner.level() != level || ++eye.age > eye.life) {
                drop(eye.core);
                it.remove();
                continue;
            }
            Vec3 from = eye.position, next = from.add(eye.heading.scale(WINTER_EYE_SPEED));
            if (!level.hasChunkAt(BlockPos.containing(next))
                    || level.clip(new ClipContext(
                                            from, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, eye.owner))
                                    .getType()
                            != HitResult.Type.MISS) {
                drop(eye.core);
                it.remove();
                continue;
            }
            eye.heat = Math.max(eye.heat, FireSpells.passingHeat(eye.owner, from, next));
            eye.position = next;
            if (eye.core != null) {
                eye.core.setPos(next.x, next.y, next.z);
                poseItem(eye.core, new Quaternionf().rotateZ(eye.age * .092f), 1.38f, 1.16f, .4f);
            }
            StoryGlow.projectile(level, next, eye.age);
            line(level, from, next, WINTER_TRACE, .29);
            if (eye.age % 3 == 1) level.sendParticles(WINTER_TRACE, next.x, next.y, next.z, 2, .3, .14, .3, .015);
            if (eye.age % 4 == 0 || eye.flurry && eye.age == eye.life) {
                int count = eye.flurry && eye.age == eye.life ? 10 : 4;
                CastContext.resume(eye.cast, () -> winterVolley(eye, count));
                if (eye.wake)
                    for (var target : Perks.nearestMonsters(eye.owner, null, next, 3.5, 8))
                        target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 35, 1), eye.owner);
            }
        }
    }

    private static void winterVolley(WinterEye eye, int count) {
        double phase = eye.age * .43;
        for (int i = 0; i < count; i++) {
            double angle = phase + i * Math.PI * 2 / count;
            Vec3 direction = new Vec3(Math.cos(angle), Math.sin(2 * angle) * .055, Math.sin(angle));
            Vec3 start = eye.position.add(direction.scale(.22));
            var shard = Spells.shoot(
                    eye.owner, Spell.EYE_OF_WINTER, start, direction.scale(.94), eye.damage, 0, eye.shardLife);
            shard.heat = eye.heat;
            shard.freezeAttempts = eye.freezeAttempts;
            line(eye.level, start, start.add(direction.scale(.72)), WINTER_TRACE, .27);
        }
    }

    static void winterShardHit(
            ServerPlayer owner, LivingEntity target, double damage, Set<LivingEntity> freezeAttempts) {
        Spells.hit(owner, target, damage);
        target.addEffect(
                new MobEffectInstance(MobEffects.SLOWNESS, 35, perk(owner, Spell.EYE_OF_WINTER, "Deep Chill") ? 1 : 0),
                owner);
        if (target.isAlive()
                && target instanceof net.minecraft.world.entity.monster.Enemy
                && freezeAttempts != null
                && freezeAttempts.add(target)
                && owner.getRandom().nextFloat() < .35f) Freeze.freeze(owner.level(), owner, target, 40);
    }

    private static final DustParticleOptions FROSTBOLT_SHARD = new DustParticleOptions(0xDCF5FF, .48f);

    private static boolean frostbolt(ServerLevel level, ServerPlayer p, double damage) {
        Vec3 look = p.getLookAngle();
        Vec3 origin = p.getEyePosition().add(0, -.15, 0);
        double radius = SpellUpgrades.scale(Spell.FROSTBOLT, AREA, 2.25);
        int life = SpellUpgrades.scaleInt(Spell.FROSTBOLT, REACH, 55);
        Spells.shoot(p, Spell.FROSTBOLT, origin, look.scale(.31), damage, radius, life);
        sound(level, origin, SoundEvents.AMETHYST_BLOCK_CHIME, .85f, 1.35f);
        return true;
    }

    static Display.ItemDisplay frostboltDisplay(ServerLevel level, Vec3 at) {
        var display = effectItem(level, at, Items.SNOWBALL, "frostbolt_core");
        if (display != null) {
            display.setBillboardConstraints(Display.BillboardConstraints.CENTER);
            poseItem(display, new Quaternionf(), .92f, .92f, .28f);
        }
        return display;
    }

    static void frostboltTrail(Spells.Projectile bolt, Vec3 at) {
        if (bolt.model != null) poseItem(bolt.model, new Quaternionf().rotateZ(bolt.age * .17f), .92f, .92f, .28f);
        bolt.level.sendParticles(FROSTBOLT_SHARD, at.x, at.y, at.z, 3, .13, .12, .13, .014);
        if (bolt.age % 2 == 0)
            bolt.level.sendParticles(ParticleTypes.SNOWFLAKE, at.x, at.y, at.z, 2, .18, .12, .18, .014);
    }

    static void pierceFrostbolt(Spells.Projectile bolt, Vec3 end) {
        var targets = bolt.level.getEntitiesOfClass(
                LivingEntity.class,
                new AABB(bolt.pos, end).inflate(.36),
                e -> Spells.canHitDirect(bolt.owner, e) && !bolt.pierced.contains(e));
        targets.sort(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(bolt.pos)));
        for (var target : targets) {
            var box = target.getBoundingBox().inflate(.26);
            var contact =
                    box.contains(bolt.pos) ? bolt.pos : box.clip(bolt.pos, end).orElse(null);
            if (contact == null) continue;
            Spells.impact(bolt.level, bolt, contact, target);
            bolt.pierced.add(target);
        }
    }

    static void frostboltImpact(Spells.Projectile bolt, Vec3 at, LivingEntity direct) {
        var p = bolt.owner;
        var level = bolt.level;
        double damage = bolt.damage * (bolt.heat == 2 ? 1.25 : 1);
        if (direct != null) {
            if (perk(p, Spell.FROSTBOLT, "Gathering Rime")) damage *= 1 + .12 * Math.min(5, bolt.pierced.size());
            hurtWithFrostbolt(bolt, direct, damage);
            level.sendParticles(FROSTBOLT_SHARD, at.x, at.y, at.z, 8, .18, .16, .18, .042);
            return;
        }
        Vec3 center = at.subtract(bolt.vel.normalize().scale(.055));
        double radius = bolt.radius;
        StoryGlow.near(level, center, 15, 10);
        Bosses.ring(level, center, radius, FROSTBOLT_SHARD, 28);
        level.sendParticles(ParticleTypes.SNOWFLAKE, center.x, center.y, center.z, 27, .32, .24, .32, .15);
        sound(level, center, SoundEvents.GLASS_BREAK, 1.0f, .83f);
        boolean freeze = perk(p, Spell.FROSTBOLT, "Flash Freeze");
        for (var enemy : level.getEntitiesOfClass(
                LivingEntity.class,
                new AABB(center, center).inflate(radius),
                e -> SpellKit.monster(p, e)
                        && e.getBoundingBox().getCenter().distanceToSqr(center) <= radius * radius)) {
            if (level.clip(new ClipContext(
                                    center,
                                    enemy.getBoundingBox().getCenter(),
                                    ClipContext.Block.COLLIDER,
                                    ClipContext.Fluid.NONE,
                                    p))
                            .getType()
                    != HitResult.Type.MISS) continue;
            hurtWithFrostbolt(bolt, enemy, damage * .75);
            if (freeze && enemy.isAlive()) Freeze.freeze(level, p, enemy, 30);
        }
    }

    private static void hurtWithFrostbolt(Spells.Projectile bolt, LivingEntity enemy, double damage) {
        var p = bolt.owner;
        Spells.hit(p, enemy, damage);
        if (!enemy.isAlive()) return;
        int chill = perk(p, Spell.FROSTBOLT, "Lingering Chill") ? 80 : 40;
        enemy.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, chill, 1), p);
        if (perk(p, Spell.FROSTBOLT, "Brittle Ice")) enemy.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60), p);
        if (bolt.heat > 0) enemy.igniteForSeconds(3);
    }

    private static final class FrostBomb {
        final ServerPlayer owner;
        final ServerLevel level;
        final CastContext.Cast cast = CastContext.current();
        final Display.ItemDisplay core;
        final Vec3 at;
        final double damage, radius;
        final boolean deep, lock, scatter, aftershock;
        int age;

        FrostBomb(ServerPlayer owner, Vec3 at, double damage) {
            this.owner = owner;
            this.level = owner.level();
            this.at = at;
            this.damage = damage;
            radius = SpellUpgrades.scale(Spell.FROST_BOMB, AREA, 3.5);
            deep = perk(owner, Spell.FROST_BOMB, "Deep Frost");
            lock = perk(owner, Spell.FROST_BOMB, "Crystal Lock");
            scatter = perk(owner, Spell.FROST_BOMB, "Shatter Ring");
            aftershock = perk(owner, Spell.FROST_BOMB, "Ice Aftershock");
            core = effectItem(level, at, Items.PACKED_ICE, "frost_bomb_spire");
        }
    }

    static boolean frostBomb(ServerLevel level, ServerPlayer p, double damage) {
        Vec3 at = groundAim(p, SpellUpgrades.scale(Spell.FROST_BOMB, REACH, 20));
        if (at == null) return false;
        FROST_BOMBS.add(new FrostBomb(p, at, damage));
        sound(level, at, SoundEvents.POWDER_SNOW_PLACE, 1.1f, .65f);
        return true;
    }

    static void tickFrostBombs() {
        for (var it = FROST_BOMBS.iterator(); it.hasNext(); ) {
            var b = it.next();
            if (!b.owner.isAlive() || b.owner.level() != b.level) {
                drop(b.core);
                it.remove();
                continue;
            }
            b.age++;
            Vec3 heart = b.at.add(0, .48, 0);
            if (b.core != null) {
                // A cluster of ice spires grows out of the ground over half a second, swells at each pulse and
                // shivers harder as the burst nears (2026-12-12, visuals first: the old crystal hid behind monsters).
                double lift = Math.min(1, b.age / 11.0);
                int sincePulse = b.age % (FROST_BOMB_TICKS / 4);
                float swell = sincePulse < 4 ? .08f * (4 - sincePulse) / 4f : 0;
                float shiver = b.age > FROST_BOMB_TICKS - 20 ? (float) Math.sin(b.age * 2.7) * .06f : 0;
                // One block tall when grown (owner, 2026-12-13: it stood about 3 blocks, too big for its damage).
                float width = (float) (.25 + lift * .75) + swell, height = (float) (.25 + lift * .75) + swell;
                poseFromBase(
                        b.core, new Quaternionf().rotateY(b.age * .02f + shiver).rotateX(shiver), width, height, 2);
            }
            if (b.age % 3 == 1) StoryGlow.near(b.level, heart, 15, 6);
            b.level.sendParticles(ParticleTypes.SNOWFLAKE, heart.x, heart.y, heart.z, 3, .28, .15, .28, .035);
            if (b.age < FROST_BOMB_TICKS) {
                if (b.age % (FROST_BOMB_TICKS / 4) == 0) frostBombPulse(b, .25, false);
                continue;
            }
            drop(b.core);
            it.remove();
            frostBombPulse(b, 1, true);
            frostBombNeedles(b);
            if (b.aftershock)
                Scheduler.later(20, () -> {
                    if (b.owner.isAlive()
                            && b.owner.level() == b.level
                            && b.level.hasChunkAt(BlockPos.containing(b.at))) frostBombPulse(b, .5, false);
                });
        }
    }

    /** The burst: twelve ice needles blast out of the spire in every direction, spinning, and break off. */
    private static void frostBombNeedles(FrostBomb b) {
        var rng = b.level.getRandom();
        Vec3 heart = b.at.add(0, .6, 0);
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI / 6 + rng.nextDouble() * .4, up = .15 + rng.nextDouble() * .55;
            Vec3 dir = new Vec3(Math.cos(a), up, Math.sin(a)).normalize();
            var needle = effectItem(b.level, heart, Items.PACKED_ICE, "frost_bomb_needle");
            if (needle == null) continue;
            // 40% shorter than the first throw (owner, 2026-12-13): a visual change only, the burst still reaches its
            // radius.
            double reach = b.radius * (1.1 + rng.nextDouble() * .5) * .6;
            for (int t = 0; t <= 8; t++) {
                int tick = t;
                Scheduler.later(tick, () -> {
                    if (needle.isRemoved()) return;
                    double k = 1 - Math.pow(1 - tick / 8.0, 2);
                    Vec3 at = heart.add(dir.scale(reach * k)).add(0, -tick * tick * .012, 0);
                    span(needle, at, at.add(dir.scale(1.6)), 1.1f, tick * .6f);
                });
            }
            dropLater(needle, 10);
        }
    }

    private static void frostBombPulse(FrostBomb b, double share, boolean burst) {
        Vec3 heart = b.at.add(0, .48, 0);
        frostRipple(b.level, b.at, b.radius, burst);
        Bosses.ring(b.level, b.at.add(0, .18, 0), b.radius, WINTER, burst ? 40 : 22);
        b.level.sendParticles(
                ParticleTypes.SNOWFLAKE,
                heart.x,
                heart.y,
                heart.z,
                burst ? 40 : 12,
                b.radius / 3,
                .35,
                b.radius / 3,
                burst ? .19 : .04);
        StoryGlow.near(b.level, heart, 15, burst ? 14 : 6);
        for (var enemy : Perks.nearestMonsters(b.owner, null, b.at, b.radius, 64)) {
            Spells.hit(b.owner, enemy, b.damage * share, Spell.FROST_BOMB, b.cast);
            enemy.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 35, b.deep ? 1 : 0), b.owner);
            if (burst && b.lock) Perks.root(enemy, b.owner, 40);
            if (burst && b.scatter) {
                Vec3 away = enemy.position().subtract(b.at).multiply(1, 0, 1).normalize();
                enemy.setDeltaMovement(enemy.getDeltaMovement()
                        .add(away.scale(.85 * (1 - knockResist(enemy))).add(0, .38, 0)));
            }
        }
        sound(b.level, heart, burst ? SoundEvents.GLASS_BREAK : SoundEvents.POWDER_SNOW_HIT, .95f, burst ? .9f : 1.45f);
    }

    private static void frostRipple(ServerLevel level, Vec3 at, double radius, boolean burst) {
        var ripple = effectItem(level, at.add(0, .11, 0), Items.SNOWBALL, "frost_ripple");
        if (ripple == null) return;
        int life = burst ? 12 : 8;
        Quaternionf flat = new Quaternionf().rotationX((float) (-Math.PI / 2));
        poseItem(ripple, flat, .5f, .5f, .025f);
        for (int i = 1; i < life; i++) {
            float progress = (float) i / (life - 1);
            Scheduler.later(i, () -> {
                if (ripple.isRemoved()) return;
                float size = (float) (radius * 2.08 * (1 - (1 - progress) * (1 - progress)));
                poseItem(ripple, flat, size, size, .025f);
            });
        }
        Scheduler.later(life, () -> drop(ripple));
    }

    // ---------------------------------------------------------------- Frost Nova

    /**
     * Frost Nova freezes what it hits solid, in a block of ice, for 3 seconds (4 with Longer Freeze); 5 with Ice Prison
     * (owner, 2026-11-18).
     */
    static final int NOVA_FREEZE_TICKS = 60, ICE_PRISON_TICKS = 100;

    static void frostNova(ServerLevel level, ServerPlayer p, double dmg, double radius) {
        frostNova(level, p, dmg, radius, true);
    }

    /** {@code first}: the cast itself, not Second Ring's echo, which never echoes again. */
    private static void frostNova(ServerLevel level, ServerPlayer p, double dmg, double radius, boolean first) {
        sound(level, p, SoundEvents.GLASS_BREAK, 1.2f, 0.6f);
        sound(level, p, SoundEvents.POWDER_SNOW_BREAK, 1.5f, 0.8f);
        Vec3 c = p.position();
        for (int ring = 1; ring <= 3; ring++) {
            double r = radius * ring / 3.0;
            Bosses.ring(level, c, r, ParticleTypes.SNOWFLAKE, 24 + ring * 12);
            Bosses.ring(level, c.add(0, 0.6, 0), r, new DustParticleOptions(0x9FE8FF, 1.2f), 16 + ring * 8);
        }
        level.sendParticles(ParticleTypes.ITEM_SNOWBALL, c.x, c.y + 1, c.z, 40, radius / 3, 0.4, radius / 3, 0.1);
        int struck = 0;
        int freeze = SpellUpgrades.perk(p, Spell.FROST_NOVA, "Ice Prison")
                ? ICE_PRISON_TICKS
                : SpellUpgrades.scaleInt(Spell.FROST_NOVA, DURATION, NOVA_FREEZE_TICKS);
        // No damage at all (owner, 2026-11-29): no blow, no frostbite, and frost held just short of vanilla's freezing
        // harm, so the creature still looks frost-pale.
        for (LivingEntity e : level.getEntitiesOfClass(
                LivingEntity.class, new AABB(c, c).inflate(radius), e -> Spells.canHitArea(p, e))) {
            if (e.distanceToSqr(c) > radius * radius) continue;
            Vec3 away = e.position().subtract(c).multiply(1, 0, 1);
            if (away.lengthSqr() > 0.01)
                e.push(away.normalize().scale(0.9).add(0, 0.3, 0)); // twice the 0.45 shove (owner, 2026-11-18)
            e.setTicksFrozen(Math.max(e.getTicksFrozen(), e.getTicksRequiredToFreeze() - 1));
            Freeze.freeze(level, p, e, freeze); // after the shove: it slides back as a block of ice
            if (e instanceof net.minecraft.world.entity.monster.Enemy) struck++;
            if (SpellUpgrades.perk(p, Spell.FROST_NOVA, "Glacial Mana")) Perks.mana(p, 1);
        }
        if (struck > 0 && SpellUpgrades.perk(p, Spell.FROST_NOVA, "Frost Armour")) {
            float shield = Math.min(10, 2 * struck);
            p.addEffect(new MobEffectInstance(
                    MobEffects.ABSORPTION, 200, Math.max(0, (int) Math.ceil(shield / 4) - 1)));
            p.setAbsorptionAmount(Math.max(p.getAbsorptionAmount(), shield));
        }
        if (first && SpellUpgrades.perk(p, Spell.FROST_NOVA, "Second Ring"))
            Scheduler.later(20, () -> {
                if (p.isAlive() && p.level() == level)
                    withSpell(Spell.FROST_NOVA, () -> frostNova(level, p, 0, radius, false));
            });
    }

    // ---------------------------------------------------------------- Sentinel

    static final double SENTRY_REACH = 24, SENTRY_SEEK = 16, CHILL_HARM = 1.3;
    static final int SENTRY_TICKS = 600, SENTRY_PERIOD = 20, SENTRY_CHILL_TICKS = 80;
    /** How tall the crystal stands; its shots leave from near the top. */
    static final float SPIRE = 3.6f;

    static final class Sentry {
        final CastContext.Cast cast = CastContext.elemental();
        final ServerPlayer owner;
        final ServerLevel level;
        final Vec3 pos, tip;
        final List<Display.BlockDisplay> parts = new ArrayList<>();
        final List<Transformation> shapes = new ArrayList<>();
        final double dmg, seek;
        final boolean split, shatter;
        int ticks, age;

        Sentry(ServerPlayer owner, Vec3 pos, double dmg, double seek, int ticks, boolean split, boolean shatter) {
            this.owner = owner;
            this.level = owner.level();
            this.pos = pos;
            this.tip = pos.add(0, SPIRE * .85, 0);
            this.dmg = dmg;
            this.seek = seek;
            this.ticks = ticks;
            this.split = split;
            this.shatter = shatter;
        }
    }

    static final List<Sentry> SENTRIES = new ArrayList<>();

    /** A chilled monster: slowed, and taking more harm from everything but the crystal that chilled it. */
    record Chill(ServerPlayer owner, long until, double dmg, boolean shatter) {}

    static final Map<LivingEntity, Chill> CHILLED = new IdentityHashMap<>();
    /** True while a crystal's own shard lands, so the chill it leaves does not raise that same blow. */
    private static boolean shardLanding;

    /** A great crystal of ice rises where you look and shoots chilling shards at the nearest monster it sees. */
    static boolean sentinel(ServerLevel level, ServerPlayer p, double dmg) {
        Vec3 aim = SpellKit.aimPoint(p, SpellUpgrades.scale(Spell.SENTINEL, REACH, SENTRY_REACH));
        if (aim == null) {
            say(p, "Look at a place within " + Math.round(SENTRY_REACH) + " blocks to raise the Sentinel");
            return false;
        }
        // One cast's crystals at a time: a new cast takes the old ones down.
        for (Iterator<Sentry> it = SENTRIES.iterator(); it.hasNext(); ) {
            var s = it.next();
            if (s.owner == p) {
                s.parts.forEach(SpellKit::drop);
                it.remove();
            }
        }
        Vec3 ground = SpellKit.floor(level, aim.add(0, .5, 0), 6);
        Vec3 look = p.getLookAngle().multiply(1, 0, 1);
        Vec3 side = look.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : new Vec3(-look.z, 0, look.x).normalize();
        boolean twin = SpellUpgrades.perk(p, Spell.SENTINEL, "Twin Crystals");
        int ticks = SpellUpgrades.scaleInt(Spell.SENTINEL, DURATION, SENTRY_TICKS);
        double seek = SpellUpgrades.scale(Spell.SENTINEL, AREA, SENTRY_SEEK);
        for (double off : twin ? new double[] {-2.2, 2.2} : new double[] {0}) {
            Vec3 at = SpellKit.floor(level, ground.add(side.scale(off)).add(0, .5, 0), 4);
            var s = new Sentry(
                    p,
                    at,
                    dmg,
                    seek,
                    ticks,
                    SpellUpgrades.perk(p, Spell.SENTINEL, "Splitting Shards"),
                    SpellUpgrades.perk(p, Spell.SENTINEL, "Shatter"));
            raise(s, level.getRandom().nextFloat() * (float) Math.PI);
            SENTRIES.add(s);
            if (SpellUpgrades.perk(p, Spell.SENTINEL, "Chilling Rise"))
                for (var e : Perks.nearestMonsters(p, null, at, 4, 32)) Perks.chill(e, p, 60, 50);
            level.sendParticles(ParticleTypes.SNOWFLAKE, at.x, at.y + 1, at.z, 40, .6, 1, .6, .05);
            level.sendParticles(
                    new net.minecraft.core.particles.BlockParticleOption(
                            ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState()),
                    at.x,
                    at.y + .2,
                    at.z,
                    40,
                    .8,
                    .1,
                    .8,
                    .1);
        }
        sound(level, ground, SoundEvents.GLASS_PLACE, 1.4f, .5f);
        sound(level, ground, SoundEvents.AMETHYST_CLUSTER_PLACE, 1.2f, .6f);
        sound(level, ground, SoundEvents.POWDER_SNOW_PLACE, 1.2f, .6f);
        return true;
    }

    /**
     * Builds the crystal out of block displays of ice: a tall spire of blue ice capped by a point, four leaning shards
     * of packed ice and clear ice round it, and chunks at its foot. Each starts flat in the ground and rises.
     */
    private static void raise(Sentry s, float turn) {
        Quaternionf spin = new Quaternionf().rotateY(turn);
        shard(s, Blocks.BLUE_ICE, new Vector3f(), .95f, SPIRE, new Quaternionf(spin).rotateY((float) Math.PI / 4));
        // The point: a cube standing on its corner, on top of the spire.
        float c = .62f;
        var point = new Quaternionf(spin)
                .rotateY((float) Math.PI / 4)
                .rotateX((float) Math.atan(1 / Math.sqrt(2)))
                .rotateZ((float) Math.PI / 4);
        Vector3f centre = new Vector3f(0, SPIRE + c * .35f, 0);
        Vector3f off = point.transform(new Vector3f(c / 2)).negate().add(centre);
        part(s, Blocks.BLUE_ICE, new Transformation(off, point, new Vector3f(c), new Quaternionf()));
        float[][] leaners = {
            {0, .62f, 2.3f, .34f}, {1.6f, .5f, 1.8f, .42f}, {3.1f, .55f, 2.6f, .3f}, {4.6f, .45f, 1.5f, .5f}
        };
        for (int i = 0; i < leaners.length; i++) {
            float yaw = turn + leaners[i][0], w = leaners[i][1], h = leaners[i][2], lean = leaners[i][3];
            var rot = new Quaternionf().rotateY(yaw).rotateZ(-lean).rotateY((float) Math.PI / 4);
            Vector3f foot = new Vector3f((float) Math.cos(-yaw) * .45f, 0, (float) Math.sin(-yaw) * .45f);
            shard(s, i % 2 == 0 ? Blocks.PACKED_ICE : Blocks.ICE, foot, w, h, rot);
        }
        for (int i = 0; i < 5; i++) {
            float yaw = turn + i * 1.26f + .4f;
            Vector3f foot = new Vector3f((float) Math.cos(yaw) * 1.05f, -.12f, (float) Math.sin(yaw) * 1.05f);
            var rot = new Quaternionf().rotateY(yaw * 2).rotateX(.3f).rotateZ(.25f);
            shard(s, i % 2 == 0 ? Blocks.PACKED_ICE : Blocks.BLUE_ICE, foot, .42f, .42f, rot);
        }
    }

    /** One upright shard {@code w} across and {@code h} tall, its foot's centre at {@code foot}, turned by {@code rot}. */
    private static void shard(Sentry s, Block block, Vector3f foot, float w, float h, Quaternionf rot) {
        Vector3f t = rot.transform(new Vector3f(w / 2, 0, w / 2)).negate().add(foot);
        part(s, block, new Transformation(t, rot, new Vector3f(w, h, w), new Quaternionf()));
    }

    private static void part(Sentry s, Block block, Transformation shape) {
        var d = EntityTypes.BLOCK_DISPLAY.create(s.level, EntitySpawnReason.MOB_SUMMONED);
        if (d == null) return;
        d.setBlockState(block.defaultBlockState());
        // Born squashed into the ground; tickSentries lets it rise to its full shape.
        d.setTransformation(new Transformation(
                new Vector3f(shape.translation()),
                new Quaternionf(shape.leftRotation()),
                new Vector3f(shape.scale()).mul(1, .04f, 1),
                new Quaternionf(shape.rightRotation())));
        s.parts.add(SpellKit.track(s.level, d, s.pos));
        s.shapes.add(shape);
    }

    static void tickSentries() {
        for (Iterator<Sentry> it = SENTRIES.iterator(); it.hasNext(); ) {
            var s = it.next();
            if (s.owner.isRemoved()
                    || s.owner.level() != s.level
                    || --s.ticks < 0
                    || s.parts.isEmpty()
                    || s.parts.get(0).isRemoved()) {
                s.level.sendParticles(
                        new net.minecraft.core.particles.BlockParticleOption(
                                ParticleTypes.BLOCK, Blocks.BLUE_ICE.defaultBlockState()),
                        s.pos.x,
                        s.pos.y + 1.5,
                        s.pos.z,
                        60,
                        .6,
                        1.2,
                        .6,
                        .1);
                sound(s.level, s.pos, SoundEvents.GLASS_BREAK, 1.2f, .7f);
                s.parts.forEach(SpellKit::drop);
                it.remove();
                continue;
            }
            s.age++;
            if (s.age == 2)
                for (int i = 0; i < s.parts.size(); i++) {
                    var d = s.parts.get(i);
                    d.setTransformation(s.shapes.get(i));
                    d.setTransformationInterpolationDelay(0);
                    d.setTransformationInterpolationDuration(10);
                }
            // Frost breathes off it: snowflakes drift from the crystal, a glint now and then at the point.
            if (s.age % 5 == 0)
                s.level.sendParticles(ParticleTypes.SNOWFLAKE, s.pos.x, s.pos.y + 1.6, s.pos.z, 2, .5, .9, .5, .01);
            if (s.age % 16 == 0)
                s.level.sendParticles(ParticleTypes.END_ROD, s.tip.x, s.tip.y + .5, s.tip.z, 1, .15, .2, .15, .01);
            if (s.age < 12 || s.age % SENTRY_PERIOD != 0) continue;
            LivingEntity target = null;
            for (var e : Perks.nearestMonsters(s.owner, null, s.tip, s.seek, 8))
                if (clearLine(s.level, s.tip, chest(e), s.owner)) {
                    target = e;
                    break;
                }
            if (target == null) continue;
            strike(s, s.tip, target, s.dmg);
            if (s.split)
                for (var next : Perks.nearestMonsters(s.owner, target, target.position(), 6, 1))
                    strike(s, chest(target), next, s.dmg / 2);
        }
    }

    /** An ice shard flies from the crystal to {@code e}, strikes it and leaves it chilled. */
    private static void strike(Sentry s, Vec3 from, LivingEntity e, double dmg) {
        StoryGlow.beam(s.level, from, chest(e));
        SpellKit.line(s.level, from, chest(e), ParticleTypes.SNOWFLAKE, .3);
        SpellKit.line(s.level, from, chest(e), ParticleTypes.END_ROD, 1.4);
        shardLanding = true;
        try {
            Spells.hit(s.owner, e, dmg, Spell.SENTINEL, s.cast);
        } finally {
            shardLanding = false;
        }
        chill(s.owner, e, s.dmg, s.shatter);
        s.level.sendParticles(
                new net.minecraft.core.particles.BlockParticleOption(
                        ParticleTypes.BLOCK, Blocks.ICE.defaultBlockState()),
                e.getX(),
                chest(e).y,
                e.getZ(),
                12,
                .25,
                .3,
                .25,
                .1);
        sound(s.level, from, SoundEvents.AMETHYST_BLOCK_CHIME, 1f, 1.9f);
        sound(s.level, chest(e), SoundEvents.PLAYER_HURT_FREEZE, .8f, 1.3f);
    }

    // ---------------------------------------------------------------- Rimewyrm (2026-12-11)

    static final List<Wyrm> WYRMS = new ArrayList<>();
    static final int WYRM_SEGMENTS = 20, WYRM_SPACING = 1, WYRM_COIL = 24;
    static final double WYRM_SPEED = .85;

    /**
     * An ice serpent of twenty display segments (a horned head, diamond body, fanned tail). It winds out of the air
     * ahead of you toward its prey, weaving as it flies, strikes each monster it passes through once, then coils round
     * the prey, rising, and bursts in a ring of ice. Each segment follows the head's own path, so the body bends.
     */
    static final class Wyrm {
        final ServerPlayer owner;
        final ServerLevel level;
        final CastContext.Cast cast = CastContext.current();
        final double dmg, burst;
        final float scale;
        final boolean hoarfrost, frozenCoil, heart;
        final List<Display.ItemDisplay> parts = new ArrayList<>();
        /** The head's past positions, newest first: segment i sits {@link #WYRM_SPACING} ticks behind segment i-1. */
        final List<Vec3> trail = new ArrayList<>();

        final Set<LivingEntity> passed = new java.util.HashSet<>();
        LivingEntity prey;
        Vec3 aim, head, heading, centre;
        int age, coil = -1;

        Wyrm(ServerPlayer owner, LivingEntity prey, Vec3 aim, Vec3 start, Vec3 heading, double dmg, float scale) {
            this.owner = owner;
            this.level = owner.level();
            this.prey = prey;
            this.aim = aim;
            this.head = start;
            this.heading = heading;
            this.dmg = dmg;
            this.scale = scale;
            burst = SpellUpgrades.scale(Spell.RIMEWYRM, AREA, 3.5);
            hoarfrost = SpellUpgrades.perk(owner, Spell.RIMEWYRM, "Hoarfrost Trail");
            frozenCoil = SpellUpgrades.perk(owner, Spell.RIMEWYRM, "Frozen Coil");
            heart = SpellUpgrades.perk(owner, Spell.RIMEWYRM, "Glacial Heart");
            trail.add(start);
        }

        Vec3 target() {
            return prey != null && prey.isAlive() ? chest(prey) : aim;
        }
    }

    static boolean rimewyrm(ServerLevel level, ServerPlayer p, double dmg) {
        double reach = SpellUpgrades.scale(Spell.RIMEWYRM, REACH, 28);
        LivingEntity prey = Spells.lookTarget(p, reach);
        Vec3 aim = prey != null ? chest(prey) : SpellKit.groundAim(p, reach);
        if (aim == null) {
            SpellKit.say(p, "Look at a monster or the ground for the wyrm");
            return false;
        }
        Vec3 look = p.getLookAngle();
        // Out of the air 3 blocks ahead (particles and shapes stay 2.5 blocks from the eye), first rising.
        Vec3 start = p.getEyePosition().add(look.scale(3)).add(0, -.3, 0);
        WYRMS.add(new Wyrm(p, prey, aim, start, look.add(0, .5, 0).normalize(), dmg, 1f));
        if (SpellUpgrades.perk(p, Spell.RIMEWYRM, "Twin Wyrms")) {
            LivingEntity second = prey == null
                    ? null
                    : Perks.nearestMonsters(p, prey, prey.position(), 16, 1).stream()
                            .findFirst()
                            .orElse(null);
            if (second != null) {
                Vec3 side = new Vec3(-look.z, 0, look.x).normalize().scale(1.5);
                WYRMS.add(new Wyrm(
                        p,
                        second,
                        chest(second),
                        start.add(side),
                        look.add(side).normalize(),
                        dmg * .5,
                        .7f));
            }
        }
        sound(level, start, SoundEvents.ENDER_DRAGON_GROWL, .6f, 1.8f);
        sound(level, start, SoundEvents.GLASS_BREAK, 1f, .6f);
        return true;
    }

    static void tickWyrms() {
        for (Iterator<Wyrm> it = WYRMS.iterator(); it.hasNext(); ) {
            Wyrm w = it.next();
            w.age++;
            if (!w.owner.isAlive() || w.owner.level() != w.level) {
                w.parts.forEach(SpellKit::drop);
                it.remove();
                continue;
            }
            if (w.coil < 0) {
                Vec3 to = w.target().subtract(w.head);
                if (to.length() < 1.8 || w.age > 50) {
                    w.coil = 0;
                    w.centre = w.prey != null && w.prey.isAlive() ? w.prey.position() : w.aim;
                } else {
                    // Steer toward the prey, and weave from side to side as a serpent swims.
                    w.heading =
                            w.heading.scale(.82).add(to.normalize().scale(.18)).normalize();
                    Vec3 side = new Vec3(-w.heading.z, 0, w.heading.x);
                    if (side.lengthSqr() > 1e-4) side = side.normalize();
                    w.head = w.head.add(w.heading.scale(WYRM_SPEED)).add(side.scale(Math.cos(w.age * .45) * .32));
                }
            }
            if (w.coil >= 0) {
                if (w.prey != null && w.prey.isAlive()) w.centre = w.prey.position();
                double a = w.coil * .45, rise = .3 + w.coil * .1;
                w.head = w.centre.add(Math.cos(a) * 1.9 * w.scale, rise, Math.sin(a) * 1.9 * w.scale);
                if (w.frozenCoil && w.prey != null && w.prey.isAlive()) Perks.root(w.prey, w.owner, 10);
                w.coil++;
            }
            w.trail.addFirst(w.head);
            while (w.trail.size() > WYRM_SEGMENTS * WYRM_SPACING + 2) w.trail.removeLast();
            poseWyrm(w);
            // It strikes each monster it passes through once.
            for (LivingEntity e : Perks.nearestMonsters(w.owner, null, w.head, 1.7 * w.scale, 8)) {
                if (!w.passed.add(e)) continue;
                Spells.hit(w.owner, e, w.dmg * .5, Spell.RIMEWYRM, w.cast);
                if (!e.isAlive()) continue;
                Perks.chill(e, w.owner, w.hoarfrost ? 100 : 50, 20);
                if (w.hoarfrost) e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 2), w.owner);
            }
            if (w.age % 2 == 0)
                w.level.sendParticles(ParticleTypes.SNOWFLAKE, w.head.x, w.head.y, w.head.z, 4, .4, .4, .4, .02);
            if (w.coil > WYRM_COIL) {
                wyrmBurst(w);
                it.remove();
            }
        }
    }

    private static void poseWyrm(Wyrm w) {
        // A segment appears once the path behind the head is long enough to hold it: the wyrm emerges from the air.
        while (w.parts.size() < WYRM_SEGMENTS && w.trail.size() > w.parts.size() * WYRM_SPACING) {
            int i = w.parts.size();
            String model = i == 0 ? "rimewyrm_head" : i == WYRM_SEGMENTS - 1 ? "rimewyrm_tail" : "rimewyrm_body";
            w.parts.add(effectItem(w.level, w.trail.get(i * WYRM_SPACING), Items.BLUE_ICE, model));
        }
        for (int i = 0; i < w.parts.size(); i++) {
            var part = w.parts.get(i);
            if (part == null) continue;
            int k = Math.min(i * WYRM_SPACING, w.trail.size() - 1);
            Vec3 at = w.trail.get(k);
            Vec3 ahead = w.trail.get(Math.max(0, k - 1)), behind = w.trail.get(Math.min(w.trail.size() - 1, k + 1));
            Vec3 dir = ahead.subtract(behind);
            if (dir.lengthSqr() < 1e-6) dir = w.heading;
            dir = dir.normalize();
            part.setPos(at.x, at.y, at.z);
            // An item display draws its model turned half round, so the model's +Z (snout) faces along dir this way.
            float yaw = (float) Math.atan2(-dir.x, -dir.z), pitch = (float) Math.asin(Math.max(-1, Math.min(1, dir.y)));
            // The head is biggest; the body tapers to the tail.
            float size = w.scale * (i == 0 ? 1.5f : 1.2f - .033f * i);
            poseItem(part, new Quaternionf().rotationYXZ(yaw, pitch, 0), size, size, size);
        }
    }

    private static void wyrmBurst(Wyrm w) {
        Vec3 c = w.centre;
        for (LivingEntity e : Perks.nearestMonsters(w.owner, null, c, w.burst, 32)) {
            Spells.hit(w.owner, e, w.dmg, Spell.RIMEWYRM, w.cast);
            if (!e.isAlive()) continue;
            Perks.chill(e, w.owner, 80, 34);
            if (w.frozenCoil) Perks.root(e, w.owner, 60);
        }
        if (w.heart) w.owner.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 100, 0));
        // The body breaks into ice: each segment is a shard flung outward from the coil.
        for (var part : w.parts) {
            if (part == null) continue;
            Vec3 from = part.position(), out = from.subtract(c).multiply(1, 0, 1);
            out = out.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : out.normalize();
            var shard = SpellKit.effectBlock(w.level, from, Blocks.PACKED_ICE.defaultBlockState());
            drop(part);
            if (shard == null) continue;
            var spin = new Quaternionf()
                    .rotationXYZ(
                            (float) w.level.getRandom().nextDouble() * 3,
                            (float) w.level.getRandom().nextDouble() * 3,
                            0);
            centred(shard, .7f * w.scale, spin, 1);
            Vec3 dir = out;
            for (int t = 1; t <= 8; t++) {
                int tick = t;
                Scheduler.later(tick, () -> {
                    if (shard.isRemoved()) return;
                    Vec3 at = from.add(dir.scale(tick * .45)).add(0, tick * .25 - tick * tick * .05, 0);
                    shard.setPos(at.x, at.y, at.z);
                    centred(shard, (.7f - tick * .07f) * w.scale, spin.rotateY(.4f), 1);
                });
            }
            SpellKit.dropLater(shard, 9);
        }
        w.parts.clear();
        w.level.sendParticles(ParticleTypes.SNOWFLAKE, c.x, c.y + 1, c.z, 80, w.burst * .4, .6, w.burst * .4, .15);
        w.level.sendParticles(
                new net.minecraft.core.particles.BlockParticleOption(
                        ParticleTypes.BLOCK, Blocks.BLUE_ICE.defaultBlockState()),
                c.x,
                c.y + 1,
                c.z,
                60,
                w.burst * .4,
                .5,
                w.burst * .4,
                .2);
        sound(w.level, c, SoundEvents.GLASS_BREAK, 1.2f, .5f);
        sound(w.level, c, SoundEvents.PLAYER_HURT_FREEZE, 1f, .7f);
    }

    /** Slowed and open to harm for four seconds (renewed by each shard); never frozen in a block. */
    static void chill(ServerPlayer owner, LivingEntity e, double dmg, boolean shatter) {
        if (!e.isAlive()) return;
        CHILLED.put(e, new Chill(owner, e.level().getGameTime() + SENTRY_CHILL_TICKS, dmg, shatter));
        e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, SENTRY_CHILL_TICKS, 1, false, false, false));
        Frostbite.add(e, owner, 34);
    }

    static boolean sentryChilled(LivingEntity e) {
        var c = CHILLED.get(e);
        return c != null && e.level().getGameTime() < c.until();
    }

    static void tickChill() {
        for (Iterator<Map.Entry<LivingEntity, Chill>> it = CHILLED.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            LivingEntity e = en.getKey();
            if (e.isRemoved()
                    || !e.isAlive()
                    || e.level().getGameTime() >= en.getValue().until()) {
                it.remove();
                continue;
            }
            if ((e.level().getGameTime() + e.getId()) % 5 == 0 && e.level() instanceof ServerLevel l)
                l.sendParticles(
                        ParticleTypes.SNOWFLAKE, e.getX(), e.getY() + e.getBbHeight() * .6, e.getZ(), 2, .3, .4, .3, 0);
        }
    }

    /** Shatter: a chilled monster that dies bursts into shards that strike and chill the monsters round it. */
    static void shatter(LivingEntity dying) {
        var c = CHILLED.remove(dying);
        if (c == null || !c.shatter() || c.owner().isRemoved() || !(dying.level() instanceof ServerLevel level)) return;
        Vec3 at = chest(dying);
        level.sendParticles(
                new net.minecraft.core.particles.BlockParticleOption(
                        ParticleTypes.BLOCK, Blocks.BLUE_ICE.defaultBlockState()),
                at.x,
                at.y,
                at.z,
                40,
                .5,
                .5,
                .5,
                .2);
        sound(level, at, SoundEvents.GLASS_BREAK, 1.2f, 1.2f);
        for (var e : Perks.nearestMonsters(c.owner(), dying, at, 3, 16)) {
            SpellKit.line(level, at, chest(e), ParticleTypes.SNOWFLAKE, .4);
            shardLanding = true;
            try {
                Spells.hit(c.owner(), e, c.dmg(), Spell.SENTINEL);
            } finally {
                shardLanding = false;
            }
            chill(c.owner(), e, c.dmg(), false);
        }
    }

    // ---------------------------------------------------------------- Blizzard

    static final double STORM_REACH = 32, STORM_RADIUS = 6;
    static final int STORM_TICKS = 160;

    static final class Blizzard {
        final CastContext.Cast cast = CastContext.elemental();
        final ServerPlayer owner;
        final ServerLevel level;
        Vec3 pos;
        final double dmg, radius;
        final boolean hail, whiteout, eye;
        int ticks, age;
        /** The vortex (2026-12-11, visuals first: it was snow dust): ice shards whirling round, a frost spiral below. */
        final List<Display.ItemDisplay> shards = new ArrayList<>();

        Display.ItemDisplay swirl;

        void drop() {
            shards.forEach(SpellKit::drop);
            shards.clear();
            SpellKit.drop(swirl);
        }

        Blizzard(
                ServerPlayer owner,
                Vec3 pos,
                double dmg,
                double radius,
                int ticks,
                boolean hail,
                boolean whiteout,
                boolean eye) {
            this.owner = owner;
            this.level = owner.level();
            this.pos = pos;
            this.dmg = dmg;
            this.radius = radius;
            this.ticks = ticks;
            this.hail = hail;
            this.whiteout = whiteout;
            this.eye = eye;
        }
    }

    static final List<Blizzard> BLIZZARDS = new ArrayList<>();

    /** A snowstorm rages over a place: monsters in it are slowed, frozen through and bitten every half second. */
    static boolean blizzard(ServerLevel level, ServerPlayer p, double dmg) {
        boolean eye = SpellUpgrades.perk(p, Spell.BLIZZARD, "Eye of the Storm");
        Vec3 at;
        if (eye) at = p.position();
        else {
            Vec3 aim = SpellKit.aimPoint(p, SpellUpgrades.scale(Spell.BLIZZARD, REACH, STORM_REACH));
            if (aim == null) {
                say(p, "Look at a place within " + Math.round(STORM_REACH) + " blocks to call the Blizzard");
                return false;
            }
            at = SpellKit.floor(level, aim.add(0, .5, 0), 8);
        }
        BLIZZARDS.add(new Blizzard(
                p,
                at,
                dmg,
                SpellUpgrades.scale(Spell.BLIZZARD, AREA, STORM_RADIUS),
                SpellUpgrades.scaleInt(Spell.BLIZZARD, DURATION, STORM_TICKS),
                SpellUpgrades.perk(p, Spell.BLIZZARD, "Hailstones"),
                SpellUpgrades.perk(p, Spell.BLIZZARD, "Whiteout"),
                eye));
        if (SpellUpgrades.perk(p, Spell.BLIZZARD, "Snowblind"))
            for (var e :
                    Perks.nearestMonsters(p, null, at, SpellUpgrades.scale(Spell.BLIZZARD, AREA, STORM_RADIUS), 64))
                if (e instanceof Mob m && m.getTarget() == p) m.setTarget(null);
        sound(level, at, SoundEvents.ELYTRA_FLYING, 1f, .6f);
        sound(level, at, SoundEvents.POWDER_SNOW_STEP, 1.5f, .5f);
        return true;
    }

    static final int VORTEX_SHARDS = 16;

    /**
     * Sixteen jagged ice shards whirl round the storm's edge at their own heights and speeds, each tilted into the
     * wind like a hurricane wall, and a frost spiral turns on the ground beneath; the storm swells in over 10 ticks
     * and the shards fly outward in its last 10.
     */
    private static void vortex(Blizzard b) {
        if (b.swirl == null) {
            b.swirl = effectItem(b.level, b.pos.add(0, .1, 0), Items.PACKED_ICE, "blizzard_swirl");
            for (int i = 0; i < VORTEX_SHARDS; i++)
                b.shards.add(effectItem(b.level, b.pos, Items.PACKED_ICE, "blizzard_shard"));
        }
        float grow = Math.min(1, b.age / 10f), fade = Math.min(1, b.ticks / 10f);
        if (b.swirl != null) {
            b.swirl.setPos(b.pos.x, b.pos.y + .1, b.pos.z);
            float w = (float) (b.radius * 2.1) * grow;
            poseItem(b.swirl, new Quaternionf().rotationY(-b.age * .12f).rotateX((float) (-Math.PI / 2)), w, w, .02f);
        }
        for (int i = 0; i < b.shards.size(); i++) {
            var s = b.shards.get(i);
            if (s == null) continue;
            double speed = .16 + (i % 4) * .03, a = i * Math.PI * 2 / VORTEX_SHARDS + b.age * speed;
            double r = b.radius * (.55 + .4 * ((i * 7) % 5) / 4.0) * grow * (1 + (1 - fade) * .8);
            double y = .6 + ((i * 3) % 8) * .5 + Math.sin(b.age * .2 + i) * .3;
            s.setPos(b.pos.x + Math.cos(a) * r, b.pos.y + y, b.pos.z + Math.sin(a) * r);
            // Long axis along the wind (the orbit's tangent), tipped down into it, tumbling about that axis.
            float yaw = (float) -a, size = (1.1f + (i % 3) * .35f) * grow * fade;
            // A shard passing within 3 blocks of the caster's eyes hides, as particles keep 2.5 away.
            if (s.position().distanceTo(b.owner.getEyePosition()) < 3) size = 0;
            poseItem(s, new Quaternionf().rotationY(yaw).rotateZ(1.25f).rotateY(b.age * .3f + i), size, size, size);
        }
    }

    static void tickBlizzards() {
        for (Iterator<Blizzard> it = BLIZZARDS.iterator(); it.hasNext(); ) {
            var b = it.next();
            if (b.owner.isRemoved() || b.owner.level() != b.level || --b.ticks < 0) {
                b.drop();
                it.remove();
                continue;
            }
            b.age++;
            if (b.eye) b.pos = b.owner.position();
            vortex(b);
            var random = b.level.getRandom();
            // Snow driven sideways through the whole storm, a pale cloud roof over it, and gusts at the edge.
            for (int k = 0; k < 26; k++) {
                double a = random.nextDouble() * Math.PI * 2, r = Math.sqrt(random.nextDouble()) * b.radius;
                double x = b.pos.x + Math.cos(a) * r, z = b.pos.z + Math.sin(a) * r;
                double y = b.pos.y + random.nextDouble() * 4.5;
                b.level.sendParticles(ParticleTypes.SNOWFLAKE, x, y, z, 0, .35, -.25, .12, 1);
            }
            if (b.age % 3 == 0)
                for (int k = 0; k < 6; k++) {
                    double a = random.nextDouble() * Math.PI * 2, r = Math.sqrt(random.nextDouble()) * b.radius;
                    b.level.sendParticles(
                            ParticleTypes.CLOUD,
                            b.pos.x + Math.cos(a) * r,
                            b.pos.y + 4.8,
                            b.pos.z + Math.sin(a) * r,
                            1,
                            .4,
                            .1,
                            .4,
                            .01);
                }
            if (b.age % 2 == 0)
                Spells.ring(b.level, b.pos.add(0, .15, 0), b.radius, new DustParticleOptions(0xE6F4FF, 1.2f));
            if (b.age % 30 == 0) sound(b.level, b.pos, SoundEvents.ELYTRA_FLYING, .6f, .5f);
            if (b.age % 10 != 0) continue;
            List<LivingEntity> inside = new ArrayList<>();
            for (var e : b.level.getEntitiesOfClass(
                    LivingEntity.class,
                    new AABB(b.pos, b.pos).inflate(b.radius, 5, b.radius),
                    e -> monster(b.owner, e))) {
                double dx = e.getX() - b.pos.x, dz = e.getZ() - b.pos.z;
                if (dx * dx + dz * dz > b.radius * b.radius || e.getY() < b.pos.y - 2) continue;
                inside.add(e);
                Spells.hit(b.owner, e, b.dmg, Spell.BLIZZARD, b.cast);
                e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 30, 2), b.owner);
                // Frozen through, as powder snow leaves them.
                e.setTicksFrozen(Math.max(e.getTicksFrozen(), e.getTicksRequiredToFreeze() + 20));
                Frostbite.add(e, b.owner, 20);
                if (b.whiteout && e instanceof Mob m && m.getTarget() instanceof Player) m.setTarget(null);
            }
            if (b.hail && b.age % 20 == 0 && !inside.isEmpty()) {
                var e = inside.get(random.nextInt(inside.size()));
                Vec3 top = e.position().add(0, 6, 0);
                SpellKit.line(b.level, top, chest(e), ParticleTypes.SNOWFLAKE, .4);
                b.level.sendParticles(
                        new net.minecraft.core.particles.BlockParticleOption(
                                ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState()),
                        e.getX(),
                        e.getY() + e.getBbHeight(),
                        e.getZ(),
                        14,
                        .3,
                        .2,
                        .3,
                        .1);
                Spells.hit(b.owner, e, b.dmg * 3, Spell.BLIZZARD, b.cast);
                sound(b.level, e.position(), SoundEvents.GLASS_BREAK, .8f, 1.4f);
            }
        }
    }

    // ---------------------------------------------------------------- Frostwalk

    static final int FROST_TICKS = 1200;
    /** Owner, 2026-11-23: wider (was 3), so a quick jump still lands on ice. */
    static final double FROST_RADIUS = 5;

    /** How far below a jumping player Frostwalk looks for the water, and how many ticks ahead it freezes. */
    static final int FROST_DROP = 4, FROST_LEAD = 3;

    record Frost(
            long until, double radius, boolean skates, boolean lasting, boolean chill, boolean warm, boolean armour) {}

    static final Map<ServerPlayer, Frost> FROST = new IdentityHashMap<>();

    /** Water freezes under your feet as you walk, as on Frost Walker boots, and melts behind you. */
    static boolean frostwalk(ServerLevel level, ServerPlayer p) {
        int ticks = SpellUpgrades.scaleInt(Spell.FROSTWALK, DURATION, FROST_TICKS);
        FROST.put(
                p,
                new Frost(
                        level.getGameTime() + ticks,
                        SpellUpgrades.scale(Spell.FROSTWALK, AREA, FROST_RADIUS),
                        perk(p, Spell.FROSTWALK, "Ice Skates"),
                        perk(p, Spell.FROSTWALK, "Lasting Ice"),
                        perk(p, Spell.FROSTWALK, "Chill Steps"),
                        perk(p, Spell.FROSTWALK, "Warm Heart"),
                        perk(p, Spell.FROSTWALK, "Ice Armour")));
        flourish(p, 0xBFE8FF);
        level.sendParticles(ParticleTypes.SNOWFLAKE, p.getX(), p.getY() + .2, p.getZ(), 20, .5, .1, .5, .02);
        sound(level, p.position(), SoundEvents.POWDER_SNOW_STEP, 1.2f, .8f);
        return true;
    }

    /**
     * Freezes the water surface round {@code at}: the block under your feet, or, in the air, the first water surface up
     * to {@link #FROST_DROP} blocks below.
     */
    private static void freeze(ServerLevel level, ServerPlayer p, Frost f, Vec3 at) {
        BlockPos feet = BlockPos.containing(at.x, at.y - .05, at.z); // the block under your feet
        for (int down = 0; down < FROST_DROP && !p.onGround(); down++) {
            var s = level.getBlockState(feet);
            if (s.getFluidState().is(Fluids.WATER) || !s.isAir()) break;
            feet = feet.below();
        }
        int r = (int) Math.ceil(f.radius());
        var random = level.getRandom();
        for (BlockPos pos : BlockPos.betweenClosed(feet.offset(-r, 0, -r), feet.offset(r, 0, r))) {
            if (pos.distToCenterSqr(at.x, pos.getY() + .5, at.z) > f.radius() * f.radius()) continue;
            var state = level.getBlockState(pos);
            if (!state.is(Blocks.WATER)
                    || !state.getFluidState().is(Fluids.WATER)
                    || !state.getFluidState().isSource()) continue;
            if (!level.getBlockState(pos.above()).isAir() || !level.mayInteract(p, pos)) continue;
            frost(level, pos, Mth.nextInt(random, 60, 120) * (f.lasting() ? 3 : 1));
        }
    }

    /**
     * Turns the water at {@code pos} to frosted ice that melts after {@code melt} ticks, without the block's own "placed"
     * step. The Sounds mod (`FrostWalkerSoundsMixin`) plays a client sound from that step on the server's thread; a spell
     * freezing dozens of blocks a tick set that off often enough to crash the game's sound engine (owner, 2026-11-23,
     * jumping into water with Frostwalk). Frosted ice needs nothing from that step.
     */
    static void frost(ServerLevel level, BlockPos pos, int melt) {
        level.setBlock(
                pos,
                Blocks.FROSTED_ICE.defaultBlockState(),
                net.minecraft.world.level.block.Block.UPDATE_ALL
                        | net.minecraft.world.level.block.Block.UPDATE_SKIP_ON_PLACE);
        level.scheduleTick(pos.immutable(), Blocks.FROSTED_ICE, melt);
    }

    static void tickFrost() {
        for (Iterator<Map.Entry<ServerPlayer, Frost>> it = FROST.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            ServerPlayer p = en.getKey();
            Frost f = en.getValue();
            ServerLevel level = p.level();
            long now = level.getGameTime();
            if (p.isRemoved() || !p.isAlive() || now >= f.until()) {
                it.remove();
                continue;
            }
            if (!p.isUnderWater() && !p.isPassenger()) {
                // Where you stand now, and where you will be in a moment: a jump lands on ice already made.
                Vec3 v = p.getDeltaMovement();
                freeze(level, p, f, p.position());
                freeze(
                        level,
                        p,
                        f,
                        p.position().add(v.x * FROST_LEAD, Math.min(0, v.y) * FROST_LEAD, v.z * FROST_LEAD));
            }
            if (f.skates()
                    && now % 10 == 0
                    && level.getBlockState(p.blockPosition().below()).is(net.minecraft.tags.BlockTags.ICE))
                p.addEffect(new MobEffectInstance(MobEffects.SPEED, 20, 1, false, false, true));
            if (f.warm()) p.setTicksFrozen(0);
            if (f.armour()
                    && now % 10 == 0
                    && level.getBlockState(p.blockPosition().below()).is(net.minecraft.tags.BlockTags.ICE))
                p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 20, 0, false, false, true));
            if (f.chill() && now % 20 == 0)
                for (var e : Perks.nearestMonsters(p, null, p.position(), 3, 16)) {
                    e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 30, 1, false, true, true));
                    Frostbite.add(e, p, 20);
                }
        }
    }

    // ---------------------------------------------------------------- Winter's Breath and Shatter (owner, 2026-12-11)

    static final double BREATH_REACH = 8, BREATH_HALF_ANGLE = 35;

    /** A cone of freezing breath: every creature in it that you can see is struck and chilled. */
    static boolean wintersBreath(ServerLevel level, ServerPlayer p, double dmg) {
        Spell s = Spell.WINTERS_BREATH;
        double reach = SpellUpgrades.scale(s, SpellUpgrades.Stat.REACH, BREATH_REACH);
        double half = Math.toRadians(SpellUpgrades.scale(s, SpellUpgrades.Stat.AREA, BREATH_HALF_ANGLE));
        boolean deep = SpellUpgrades.perk(p, s, "Bitter Breath"),
                freezing = SpellUpgrades.perk(p, s, "Frozen Breath"),
                hoarfrost = SpellUpgrades.perk(p, s, "Hoarfrost"),
                lungs = SpellUpgrades.perk(p, s, "Ice Lungs");
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        for (LivingEntity e : level.getEntitiesOfClass(
                LivingEntity.class, p.getBoundingBox().inflate(reach + 1), e -> Spells.canHitArea(p, e))) {
            if (!inCone(eye, look, SpellKit.chest(e), reach + e.getBbWidth() / 2, half) || !p.hasLineOfSight(e))
                continue;
            Spells.hit(p, e, dmg, s);
            if (!e.isAlive()) continue;
            Perks.chill(e, p, deep ? 80 : 40, deep ? 40 : 25);
            if (freezing && level.getRandom().nextFloat() < .25f) Freeze.freeze(level, p, e, 30);
            if (hoarfrost) e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0), p);
            if (lungs) Perks.mana(p, 1);
        }
        Vec3 right = look.cross(new Vec3(0, 1, 0));
        right = right.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : right.normalize();
        Vec3 up = right.cross(look).normalize();
        double spread = Math.tan(half);
        var rng = level.getRandom();
        for (int i = 0; i < 80; i++) {
            double a = rng.nextDouble() * Math.PI * 2, r = Math.sqrt(rng.nextDouble()) * spread;
            Vec3 dir = look.add(right.scale(Math.cos(a) * r))
                    .add(up.scale(Math.sin(a) * r))
                    .normalize();
            // Out of the caster's face: a particle within a block or two of the eye fills the screen.
            double d = 2.5 + rng.nextDouble() * (reach - 2.5);
            Vec3 q = eye.add(dir.scale(d));
            level.sendParticles(
                    i % 3 == 0 && d > 3 ? ParticleTypes.CLOUD : ParticleTypes.SNOWFLAKE,
                    q.x,
                    q.y,
                    q.z,
                    1,
                    0,
                    0,
                    0,
                    .01);
        }
        SpellKit.sound(level, eye, SoundEvents.POWDER_SNOW_STEP, 1.2f, .6f);
        SpellKit.sound(level, eye, SoundEvents.POWDER_SNOW_HIT, 1f, .5f);
        return true;
    }

    /** Whether {@code at} lies within {@code reach} of {@code eye} and {@code half} radians of {@code look}. */
    static boolean inCone(Vec3 eye, Vec3 look, Vec3 at, double reach, double half) {
        Vec3 to = at.subtract(eye);
        double d = to.length();
        if (d < 1e-4) return true;
        return d <= reach && Math.acos(Math.max(-1, Math.min(1, to.dot(look) / d))) <= half;
    }
}
