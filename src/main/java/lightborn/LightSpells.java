package lightborn;

import static lightborn.SpellKit.*;
import static lightborn.SpellKit.chest;
import static lightborn.SpellKit.sound;
import static lightborn.SpellUpgrades.Stat.*;
import static lightborn.SpellUpgrades.Stat.AREA;
import static lightborn.SpellUpgrades.Stat.COUNT;
import static lightborn.SpellUpgrades.Stat.DURATION;
import static lightborn.SpellUpgrades.Stat.REACH;
import static lightborn.Spells.ring;
import static lightborn.Spells.sound;

import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Light spells: radiance that strikes, guards and carries. Light, Incinerate, Wisps, Halo Disc, Starfall,
 * Smite, Dawnbreak, Lightbrand, Blade Ring, Ward, Light Bridge and Light Steed.
 */
public final class LightSpells {
    private LightSpells() {}

    static boolean perform(ServerLevel level, ServerPlayer p, Spell spell, double dmg) {
        return switch (spell) {
            case MENDING_LIGHT -> {
                light(level, p, dmg, SpellUpgrades.special(spell));
                yield true;
            }
            case SUNBEAM -> incinerate(level, p, dmg);
            case GUANYIN -> Guanyin.start(p, dmg);
            case WISPS -> wisps(level, p, dmg);
            case HALO_DISC -> haloDisc(level, p, dmg);
            case STARFALL -> starfall(level, p, dmg);
            case BANISH -> smite(level, p, dmg);
            case DAWNBREAK -> dawnbreak(level, p, dmg);
            case LIGHTBRAND -> lightbrand(level, p, dmg);
            case BLADE_RING -> bladeRing(level, p, dmg);
            case SANCTUARY -> sanctuary(level, p);
            case LIGHT_BRIDGE -> lightBridge(level, p);
            case SPIRIT_STEED -> spiritSteed(level, p);
            default -> throw new IllegalArgumentException(spell + " is not a light spell");
        };
    }

    static void tick(MinecraftServer server) {
        Guanyin.tick();
        tickPours();
        tickWisps();
        tickDiscs();
        tickStars();
        tickDomes();
        tickBridges();
        tickSteeds();
        tickBrands();
        tickRings();
        tickDawns();
    }

    static void clear() {
        Guanyin.clear();
        WISPS.clear();
        DISCS.clear();
        HALOS.values().forEach(SpellKit::drop);
        HALOS.clear();
        STARS.forEach(Star::drop);
        STARS.clear();
        DOMES.forEach(d -> {
            if (d.aura != null) d.aura.discard();
        });
        DOMES.clear();
        BRIDGES.clear();
        for (var s : new ArrayList<>(STEEDS.values())) s.horse.discard();
        STEEDS.clear();
        BRANDS.keySet().forEach(p -> p.removeAttached(ModData.BRANDED));
        BRANDS.clear();
        RINGS.values().forEach(LightSpells::sheathe);
        RINGS.clear();
        DAWN_SIGILS.values().forEach(SpellKit::drop);
        DAWN_SIGILS.clear();
        DAWNS.clear();
        SUNS.clear();
        POURS.clear();
    }

    /** How many of each effect are running, for the self-test. */
    static int live(String what) {
        return switch (what) {
            case "wisps" -> WISPS.size();
            case "discs" -> DISCS.size();
            case "stars" -> STARS.size();
            case "domes" -> DOMES.size();
            case "bridges" -> BRIDGES.size();
            case "steeds" -> STEEDS.size();
            case "brands" -> BRANDS.size();
            case "rings" -> RINGS.size();
            case "dawns" -> DAWNS.size();
            case "suns" -> SUNS.size();
            default -> -1;
        };
    }

    // ---------------------------------------------------------------- Light

    static int lightRadius() {
        return SpellUpgrades.scaleInt(Spell.MENDING_LIGHT, SpellUpgrades.Stat.AREA, LIGHT_RADIUS);
    }

    static final int LIGHT_RADIUS = 8;

    /**
     * Heals the caster and every friendly creature within 8 blocks (other players, pets, villagers, animals; never a
     * monster); with Purifying Light, it also cures every harmful effect. Always casts: the ring of light shows even when nobody
     * is hurt (owner rule: a spell that does nothing visible reads as broken).
     */
    static void light(ServerLevel level, ServerPlayer p, double power, boolean cures) {
        List<LivingEntity> friends = new ArrayList<>();
        friends.add(p);
        int radius = lightRadius();
        friends.addAll(friendsNear(level, p, p.position(), radius));
        for (LivingEntity e : friends) {
            boolean hurt = e.getHealth() < e.getMaxHealth();
            e.heal((float) power);
            if (cures) {
                for (var fx : List.copyOf(e.getActiveEffects())) {
                    if (fx.getEffect().value().getCategory() == MobEffectCategory.HARMFUL)
                        e.removeEffect(fx.getEffect());
                }
            }
            if (hurt) {
                e.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, 0, false, false, true));
                level.sendParticles(
                        ParticleTypes.HEART, e.getX(), e.getY() + e.getBbHeight() + 0.3, e.getZ(), 4, 0.4, 0.2, 0.4, 0);
            }
            level.sendParticles(
                    ParticleTypes.END_ROD,
                    e.getX(),
                    e.getY() + e.getBbHeight() * 0.5,
                    e.getZ(),
                    12,
                    0.4,
                    0.6,
                    0.4,
                    0.03);
        }
        ring(level, p.position().add(0, 0.2, 0), radius, ParticleTypes.END_ROD);
        if (SpellUpgrades.perk(p, Spell.MENDING_LIGHT, "Smite"))
            Spells.areaHit(
                    p,
                    p.position().add(0, 1, 0),
                    radius,
                    power * .5,
                    e -> level.sendParticles(
                            ParticleTypes.END_ROD, e.getX(), e.getY() + e.getBbHeight(), e.getZ(), 8, .2, .3, .2, .1));
        if (SpellUpgrades.perk(p, Spell.MENDING_LIGHT, "Restoring Light")) {
            Perks.mana(p, 25);
            p.getFoodData().eat(3, .6f);
        }
        if (SpellUpgrades.perk(p, Spell.MENDING_LIGHT, "Beacon of Hope")) {
            Vec3 at = p.position();
            for (int t = 0; t <= 160; t += 5) {
                int tick = t;
                Scheduler.later(t, () -> {
                    if (p.isRemoved() || p.level() != level) return;
                    for (int k = 0; k < 6; k++)
                        level.sendParticles(ParticleTypes.END_ROD, at.x, at.y + k * .8, at.z, 1, .08, .2, .08, .01);
                    if (tick % 20 == 0) for (LivingEntity e : friendsNear(level, p, at, LIGHT_RADIUS)) e.heal(1);
                    if (tick % 20 == 0 && p.position().distanceTo(at) <= LIGHT_RADIUS) p.heal(1);
                });
            }
        }
        level.sendParticles(
                ColorParticleOption.create(ParticleTypes.FLASH, 0xFFFFF4C0),
                p.getX(),
                p.getY() + 1,
                p.getZ(),
                1,
                0,
                0,
                0,
                0);
        sound(level, p, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.2f, 1.4f);
        sound(level, p, SoundEvents.BEACON_POWER_SELECT, 0.5f, 1.8f);
    }

    /** Friendly creatures round a point (other players, pets, villagers, animals; never a monster), not the caster. */
    private static List<LivingEntity> friendsNear(ServerLevel level, ServerPlayer p, Vec3 c, int r) {
        return level.getEntitiesOfClass(
                LivingEntity.class,
                new AABB(c, c).inflate(r),
                e -> e != p
                        && e.isAlive()
                        && !(e instanceof Enemy)
                        && !(e instanceof ArmorStand)
                        && e.position().distanceToSqr(c) <= r * r);
    }

    // ---------------------------------------------------------------- Incinerate

    static final int BEAM_REACH = 24;
    static final double BEAM_WIDTH = .8;
    /**
     * The charge (owner, 2026-11-29: no cooldown; power rises as you pour and the beam thickens). A pulse at most every
     * {@code BEAM_PULSE} ticks, the pace a held button or Spellstone key repeats at, so fast clicking cannot outpour
     * it. Each pulse of an unbroken pour charges it, full after {@code BEAM_FULL} pulses (6 seconds): power from
     * {@code BEAM_POWER_LOW} to {@code BEAM_POWER_HIGH} of the spell's, width from {@code BEAM_THIN} to
     * {@code BEAM_THICK} of its own. A gap longer than {@code BEAM_BREAK} ticks (the button let go, the mana run dry)
     * starts it over. The owner set 1% to 100% (2026-11-29), after 25% to 150% measured 2.9 times too strong, then a 6 s
     * charge (was 3) and no undead bonus (was double), at 1.75 times.
     */
    static final int BEAM_PULSE = 4, BEAM_FULL = 30, BEAM_BREAK = 10;

    static final double BEAM_POWER_LOW = .01, BEAM_POWER_HIGH = 1, BEAM_THIN = .5, BEAM_THICK = 2;

    static final class Pour {
        long last = Long.MIN_VALUE / 2;
        int pulses;
    }

    static final Map<ServerPlayer, Pour> POURS = new IdentityHashMap<>();

    /** How charged a pour is, 0 to 1: what the next pulse would carry. */
    static double charge(ServerPlayer p) {
        Pour pour = POURS.get(p);
        if (pour == null || Scheduler.now() - pour.last > BEAM_BREAK) return 0;
        return Math.min(1, pour.pulses / (double) (BEAM_FULL - 1));
    }

    /**
     * One pulse of the beam: held, the tome recasts every fifth of a second, so it pours. It runs from the book to the
     * first wall, striking every creature on the way. False, costing nothing, when it comes
     * sooner than {@link #BEAM_PULSE} after the last.
     */
    static boolean incinerate(ServerLevel level, ServerPlayer p, double dmg) {
        long now = Scheduler.now();
        Pour pour = POURS.computeIfAbsent(p, k -> new Pour());
        if (now - pour.last < BEAM_PULSE) return false;
        double c = charge(p);
        pour.pulses = c == 0 ? 1 : pour.pulses + 1;
        pour.last = now;
        dmg *= BEAM_POWER_LOW + (BEAM_POWER_HIGH - BEAM_POWER_LOW) * c;
        double reach = SpellUpgrades.scale(Spell.SUNBEAM, REACH, BEAM_REACH);
        double width =
                SpellUpgrades.scale(Spell.SUNBEAM, AREA, BEAM_WIDTH) * (BEAM_THIN + (BEAM_THICK - BEAM_THIN) * c);
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        var first = beam(level, p, eye.add(0, -.15, 0), look, reach, width, dmg, c, true);
        if (first != null && SpellUpgrades.perk(p, Spell.SUNBEAM, "Prism")) {
            Vec3 at = chest(first);
            for (double turn : new double[] {-.45, .45}) {
                Vec3 d = look.yRot((float) turn);
                beam(level, p, at.add(d.scale(.6)), d, reach / 2, width, dmg * .5, c, false);
            }
        }
        if (Scheduler.now() % 3 == 0) sound(level, eye, SoundEvents.BEACON_AMBIENT, .6f, 1.9f);
        return true;
    }

    /** One beam; the first creature it strikes, or null. */
    private static LivingEntity beam(
            ServerLevel level,
            ServerPlayer p,
            Vec3 from,
            Vec3 dir,
            double reach,
            double width,
            double dmg,
            double charge,
            boolean main) {
        BlockHitResult wall = level.clip(new ClipContext(
                from, from.add(dir.scale(reach)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        Vec3 end = wall.getType() == HitResult.Type.MISS ? from.add(dir.scale(reach)) : wall.getLocation();
        var struck = new ArrayList<LivingEntity>();
        for (LivingEntity e : level.getEntitiesOfClass(
                LivingEntity.class, new AABB(from, end).inflate(width + 1), e -> Spells.canHitDirect(p, e))) {
            if (distToSegment(e.getBoundingBox().getCenter(), from, end) <= width + e.getBbWidth() / 2) struck.add(e);
        }
        struck.sort((a, b) -> Double.compare(a.distanceToSqr(from), b.distanceToSqr(from)));
        boolean healed = false;
        for (var e : struck) {
            // A stream of fire burns; it does not shove (owner, 2026-12-10). Every pulse, even at 1% power, carried a
            // blow's full knockback, so the beam held a charging monster at its far end and barely hurt it.
            Vec3 motion = e.getDeltaMovement();
            Spells.hit(p, e, dmg, Spell.SUNBEAM); // no undead bonus since 2026-11-29 (owner)
            e.setDeltaMovement(motion);
            if (SpellUpgrades.perk(p, Spell.SUNBEAM, "Kindling Light")) e.igniteForSeconds(3);
            if (SpellUpgrades.perk(p, Spell.SUNBEAM, "Blinding Beam") && e instanceof Mob m && m.getTarget() == p)
                m.setTarget(null);
            if (SpellUpgrades.perk(p, Spell.SUNBEAM, "Solar Mana")) Perks.mana(p, 1);
            if (!healed && SpellUpgrades.perk(p, Spell.SUNBEAM, "Sun's Gift")) {
                p.heal(.5f);
                healed = true;
            }
            level.sendParticles(
                    ParticleTypes.SMALL_FLAME, e.getX(), e.getY() + e.getBbHeight() * .6, e.getZ(), 3, .2, .2, .2, .02);
        }
        StoryGlow.beam(level, from, end);
        showIncinerate(level, p, from, end, width, charge, main);
        return struck.isEmpty() ? null : struck.getFirst();
    }

    private static final DustParticleOptions HOT_CORE = new DustParticleOptions(0xFFB34A, .9f);

    private static void showIncinerate(
            ServerLevel level, ServerPlayer p, Vec3 from, Vec3 end, double width, double charge, boolean main) {
        if (main) {
            Vec3 look = p.getLookAngle();
            Vec3 side = Vec3.directionFromRotation(0, p.getYRot() + 90);
            double hand = p.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT ? -1 : 1;
            Vec3 book = p.getEyePosition()
                    .add(look.scale(.55))
                    .add(side.scale(hand * .38))
                    .add(0, -.46, 0);
            from = book.add(end.subtract(book).normalize().scale(1.2));
            if (end.subtract(book).lengthSqr() < 2.2 * 2.2) return;
        }
        Vec3 span = end.subtract(from);
        if (span.lengthSqr() < .06) return;
        Vec3 axis = span.normalize();
        Vec3 side = new Vec3(-axis.z, 0, axis.x).normalize();
        if (side.lengthSqr() < .01) side = Vec3.directionFromRotation(0, p.getYRot() + 90);
        Vec3 up = axis.cross(side);
        double growth = charge * charge * (3 - 2 * charge);
        int slices = Math.max(2, (int) Math.ceil(span.length() / (1.3 - .35 * growth)));
        double phase = Scheduler.now() * .66;
        for (int i = 0; i <= slices; i++) {
            double along = (double) i / slices;
            Vec3 at = from.lerp(end, along);
            if (main && at.distanceToSqr(p.getEyePosition()) < 2.2 * 2.2) continue;
            double spread = .012 + width * (.16 + .7 * along) * growth;
            Vec3 flicker = side.scale(Math.sin(phase + i * .8) * spread * .44)
                    .add(up.scale(Math.cos(phase + i * .8) * spread * .36));
            Vec3 flame = at.add(flicker);
            level.sendParticles(
                    growth < .4 || main && flame.distanceToSqr(p.getEyePosition()) < 25
                            ? ParticleTypes.SMALL_FLAME
                            : ParticleTypes.FLAME,
                    flame.x,
                    flame.y,
                    flame.z,
                    1 + (int) Math.round((2 + width * 2) * growth),
                    .012 + spread * .38,
                    .012 + spread * .32,
                    .012 + spread * .38,
                    .008 + growth * .02);
            if (growth > .2 && i % 2 == 0)
                level.sendParticles(
                        HOT_CORE,
                        at.x,
                        at.y,
                        at.z,
                        2,
                        .08 + spread * .16,
                        .08 + spread * .16,
                        .08 + spread * .16,
                        .006);
            if (growth > .55 && i % 4 == 2 && along > .42)
                level.sendParticles(ParticleTypes.SMOKE, at.x, at.y + spread * .4, at.z, 1, .18, .15, .18, .015);
        }
    }

    static void tickPours() {
        long now = Scheduler.now();
        POURS.entrySet().removeIf(en -> en.getKey().isRemoved() || now - en.getValue().last > BEAM_BREAK);
    }

    // ---------------------------------------------------------------- Wisps

    /**
     * Owner, 2026-11-23: wisps keep attacking instead of fading at their first strike: each lives 10 s and strikes once
     * a second for 1, bouncing off its prey between strikes.
     */
    static final int WISP_COUNT = 5, WISP_TICKS = 200, WISP_REST = 20;

    static final double WISP_SEEK = 16;

    static final class Wisp {
        final CastContext.Cast cast = CastContext.elemental();
        final ServerPlayer owner;
        final ServerLevel level;
        Vec3 pos, vel;
        LivingEntity target;
        int life, rest;
        final double dmg;
        final boolean child;
        final int index;

        Wisp(ServerPlayer owner, Vec3 pos, Vec3 vel, int life, double dmg, boolean child, int index) {
            this.owner = owner;
            this.level = owner.level();
            this.pos = pos;
            this.vel = vel;
            this.life = life;
            this.dmg = dmg;
            this.child = child;
            this.index = index;
        }
    }

    static final List<Wisp> WISPS = new ArrayList<>();

    /** Five motes of light leave the book and each hunts the nearest monster, spreading over the pack, again and again. */
    static boolean wisps(ServerLevel level, ServerPlayer p, double dmg) {
        int n = SpellUpgrades.add(Spell.WISPS, COUNT, WISP_COUNT);
        int life = SpellUpgrades.scaleInt(Spell.WISPS, DURATION, WISP_TICKS);
        Vec3 look = p.getLookAngle();
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n;
            Vec3 at = p.getEyePosition().add(Math.cos(a) * .8, -.2 + Math.sin(a) * .3, Math.sin(a) * .8);
            Vec3 v = look.scale(.35).add(Math.cos(a) * .15, .12, Math.sin(a) * .15);
            WISPS.add(new Wisp(p, at, v, life, dmg, false, i));
        }
        sound(level, p.getEyePosition(), SoundEvents.AMETHYST_BLOCK_CHIME, 1.2f, 1.9f);
        sound(level, p.getEyePosition(), SoundEvents.ALLAY_ITEM_TAKEN, .8f, 1.6f);
        return true;
    }

    static void tickWisps() {
        var chased = new IdentityHashMap<LivingEntity, Integer>();
        for (var w : WISPS) if (w.target != null && w.target.isAlive()) chased.merge(w.target, 1, Integer::sum);
        var born = new ArrayList<Wisp>();
        for (Iterator<Wisp> it = WISPS.iterator(); it.hasNext(); ) {
            var w = it.next();
            if (w.owner.isRemoved() || w.owner.level() != w.level || --w.life < 0) {
                w.level.sendParticles(ParticleTypes.END_ROD, w.pos.x, w.pos.y, w.pos.z, 3, .1, .1, .1, .02);
                it.remove();
                continue;
            }
            if (w.target == null || !w.target.isAlive() || w.target.distanceToSqr(w.pos) > 24 * 24) {
                if (w.target != null) chased.merge(w.target, -1, Integer::sum);
                w.target = null;
                LivingEntity best = null;
                double bestScore = Double.MAX_VALUE;
                for (var e : w.level.getEntitiesOfClass(
                        LivingEntity.class, new AABB(w.pos, w.pos).inflate(WISP_SEEK), e -> monster(w.owner, e))) {
                    double score = e.distanceToSqr(w.pos) + chased.getOrDefault(e, 0) * 64;
                    if (score < bestScore) {
                        bestScore = score;
                        best = e;
                    }
                }
                if (best != null) {
                    w.target = best;
                    chased.merge(best, 1, Integer::sum);
                }
            }
            if (w.rest > 0) {
                // Bounced off its prey: it drifts a moment before it dives again.
                w.rest--;
                w.vel = w.vel.scale(.85).add(0, .01, 0);
            } else if (w.target != null) {
                Vec3 dir = chest(w.target).subtract(w.pos).normalize();
                w.vel = w.vel.scale(.72).add(dir.scale(.3));
            } else {
                // Nothing to hunt: circle the caster's shoulders and wait.
                double a = Scheduler.now() * .15 + w.index * 1.3;
                Vec3 home = w.owner.position().add(Math.cos(a) * 1.3, 1.9, Math.sin(a) * 1.3);
                w.vel = w.vel.scale(.6).add(home.subtract(w.pos).scale(.12));
            }
            if (w.vel.length() > .8) w.vel = w.vel.normalize().scale(.8);
            w.pos = w.pos.add(w.vel);
            StoryGlow.projectile(w.level, w.pos, w.life - w.index);
            w.level.sendParticles(
                    new DustParticleOptions(0xCFF4FF, 1.2f), w.pos.x, w.pos.y, w.pos.z, 1, .02, .02, .02, 0);
            if (w.life % 2 == 0)
                w.level.sendParticles(ParticleTypes.END_ROD, w.pos.x, w.pos.y, w.pos.z, 1, .03, .03, .03, .005);
            if (w.rest == 0
                    && w.target != null
                    && w.target.getBoundingBox().inflate(.35).contains(w.pos)) {
                var t = w.target;
                Spells.hit(w.owner, t, w.dmg, Spell.WISPS, w.cast);
                if (SpellUpgrades.perk(w.owner, Spell.WISPS, "Bursting Wisps"))
                    Spells.withSpell(
                            Spell.WISPS,
                            () -> Perks.burst(w.owner, w.pos, 2, w.dmg * .5, new DustParticleOptions(0xCFF4FF, 1.2f)));
                if (SpellUpgrades.perk(w.owner, Spell.WISPS, "Leeching Motes")) Perks.mana(w.owner, 2);
                if (SpellUpgrades.perk(w.owner, Spell.WISPS, "Glowing Wisps") && t.isAlive())
                    t.addEffect(new MobEffectInstance(MobEffects.GLOWING, 100, 0, false, false, false));
                if (!t.isAlive() && !w.child && SpellUpgrades.perk(w.owner, Spell.WISPS, "Splitting Light"))
                    for (int k = 0; k < 2; k++)
                        born.add(new Wisp(w.owner, w.pos, new Vec3(k == 0 ? .2 : -.2, .2, 0), 60, w.dmg, true, k));
                sound(w.level, w.pos, SoundEvents.AMETHYST_CLUSTER_BREAK, .6f, 1.8f);
                w.rest = WISP_REST;
                Vec3 off = w.pos.subtract(chest(t));
                off = off.lengthSqr() < 1e-4 ? new Vec3(0, 1, 0) : off.normalize();
                w.vel = off.scale(.45).add(0, .25, 0);
            }
        }
        WISPS.addAll(born);
    }

    // ---------------------------------------------------------------- Halo Disc

    static final double DISC_REACH = 14, DISC_SPEED = 1.1, DISC_WIDTH = 1.0;

    static final class Disc {
        final CastContext.Cast cast = CastContext.elemental();
        final ServerPlayer owner;
        final ServerLevel level;
        Vec3 pos, dir;
        double travelled;
        int phase; // 0 out, 1 ricochet, 2 back
        LivingEntity ricochet;
        final double reach, width, dmg;
        final Set<LivingEntity> hitOut = new HashSet<>(), hitBack = new HashSet<>();
        int life = 160, age;

        Disc(ServerPlayer owner, Vec3 pos, Vec3 dir, double reach, double width, double dmg) {
            this.owner = owner;
            this.level = owner.level();
            this.pos = pos;
            this.dir = dir;
            this.reach = reach;
            this.width = width;
            this.dmg = dmg;
        }
    }

    static final List<Disc> DISCS = new ArrayList<>();

    /** A spinning blade of light flies out to its reach (or a wall) and comes back, cutting each creature both ways. */
    static boolean haloDisc(ServerLevel level, ServerPlayer p, double dmg) {
        double reach = SpellUpgrades.scale(Spell.HALO_DISC, REACH, DISC_REACH);
        double width = SpellUpgrades.scale(Spell.HALO_DISC, AREA, DISC_WIDTH);
        Vec3 look = p.getLookAngle(), from = p.getEyePosition().add(0, -.3, 0).add(look.scale(.8));
        boolean twin = SpellUpgrades.perk(p, Spell.HALO_DISC, "Twin Halos");
        for (double turn : twin ? new double[] {-.2, .2} : new double[] {0})
            DISCS.add(new Disc(p, from, look.yRot((float) turn), reach, width, dmg));
        sound(level, from, SoundEvents.PLAYER_ATTACK_SWEEP, 1f, 1.4f);
        sound(level, from, SoundEvents.AMETHYST_BLOCK_CHIME, 1f, 1.5f);
        return true;
    }

    /** Each disc's blade (2026-12-11, visuals first: it was sparkles): a flat golden saw-ring spinning as it flies. */
    private static final Map<Disc, Display.ItemDisplay> HALOS = new IdentityHashMap<>();

    private static void showHalo(Disc d) {
        var halo = HALOS.computeIfAbsent(d, k -> SpellKit.effectItem(d.level, d.pos, Items.GOLD_NUGGET, "halo_blade"));
        if (halo == null) return;
        halo.setPos(d.pos.x, d.pos.y, d.pos.z);
        float size = (float) Math.max(1.6, d.width * 2.2);
        // Hidden near the caster's eyes (it starts and ends at the hand), as particles keep 2.5 away.
        if (d.pos.distanceTo(d.owner.getEyePosition()) < 3) size = 0;
        // Tilted 50 degrees toward the caster, so it is never seen edge-on as a line, spinning about its own face.
        Vec3 toCaster = d.owner.position().subtract(d.pos);
        float yaw = (float) Math.atan2(toCaster.x, toCaster.z);
        SpellKit.poseItem(
                halo,
                new Quaternionf()
                        .rotationY(yaw)
                        .rotateX((float) (-Math.PI / 2 + .9))
                        .rotateZ(d.level.getGameTime() * .9f),
                size,
                size,
                .02f);
    }

    static void tickDiscs() {
        for (var it = HALOS.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            if (DISCS.contains(en.getKey())) continue;
            SpellKit.drop(en.getValue());
            it.remove();
        }
        for (Iterator<Disc> it = DISCS.iterator(); it.hasNext(); ) {
            var d = it.next();
            if (d.owner.isRemoved() || d.owner.level() != d.level || --d.life < 0) {
                it.remove();
                continue;
            }
            if (d.phase == 0) {
                Vec3 next = d.pos.add(d.dir.scale(DISC_SPEED));
                var wall = d.level.clip(
                        new ClipContext(d.pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, d.owner));
                d.travelled += DISC_SPEED;
                if (wall.getType() != HitResult.Type.MISS || d.travelled >= d.reach) {
                    if (wall.getType() != HitResult.Type.MISS)
                        d.pos = wall.getLocation().subtract(d.dir.scale(.3));
                    else d.pos = next;
                    d.phase = 2;
                    if (SpellUpgrades.perk(d.owner, Spell.HALO_DISC, "Ricochet")) {
                        LivingEntity best = null;
                        for (var e : d.level.getEntitiesOfClass(
                                LivingEntity.class, new AABB(d.pos, d.pos).inflate(8), e -> monster(d.owner, e)))
                            if (best == null || e.distanceToSqr(d.pos) < best.distanceToSqr(d.pos)) best = e;
                        if (best != null) {
                            d.ricochet = best;
                            d.phase = 1;
                        }
                    }
                } else d.pos = next;
            } else if (d.phase == 1) {
                if (d.ricochet == null || !d.ricochet.isAlive()) d.phase = 2;
                else {
                    Vec3 to = chest(d.ricochet).subtract(d.pos);
                    d.pos = d.pos.add(
                            to.length() < DISC_SPEED * 1.3 ? to : to.normalize().scale(DISC_SPEED * 1.3));
                    if (d.ricochet.getBoundingBox().inflate(d.width * .5).contains(d.pos)) {
                        Spells.hit(d.owner, d.ricochet, d.dmg, Spell.HALO_DISC, d.cast);
                        bleed(d.owner, d.ricochet, d.dmg);
                        d.phase = 2;
                    }
                }
            } else {
                Vec3 to = chest(d.owner).subtract(d.pos);
                if (to.length() < 1.4) {
                    sound(d.level, d.pos, SoundEvents.AMETHYST_BLOCK_RESONATE, .8f, 1.6f);
                    it.remove();
                    continue;
                }
                d.pos = d.pos.add(to.normalize().scale(Math.min(to.length(), DISC_SPEED * 1.2)));
            }
            StoryGlow.projectile(d.level, d.pos, ++d.age);
            var hit = d.phase == 0 ? d.hitOut : d.hitBack;
            for (var e : d.level.getEntitiesOfClass(
                    LivingEntity.class,
                    new AABB(d.pos, d.pos).inflate(d.width + 1),
                    e -> Spells.canHitDirect(d.owner, e) && !hit.contains(e))) {
                if (e.getBoundingBox().inflate(d.width * .6).contains(d.pos) || chest(e).distanceTo(d.pos) < d.width) {
                    hit.add(e);
                    Spells.hit(d.owner, e, d.dmg, Spell.HALO_DISC, d.cast);
                    bleed(d.owner, e, d.dmg);
                }
            }
            // A spinning ring of gold light, flat, with a bright heart.
            double spin = Scheduler.now() * .9;
            for (int k = 0; k < 8; k++) {
                double a = spin + k * Math.PI / 4;
                d.level.sendParticles(
                        new DustParticleOptions(0xFFD86B, .9f),
                        d.pos.x + Math.cos(a) * .55 * d.width,
                        d.pos.y,
                        d.pos.z + Math.sin(a) * .55 * d.width,
                        1,
                        0,
                        0,
                        0,
                        0);
            }
            d.level.sendParticles(ParticleTypes.END_ROD, d.pos.x, d.pos.y, d.pos.z, 1, 0, 0, 0, 0);
            showHalo(d);
            if (d.life % 5 == 0) sound(d.level, d.pos, SoundEvents.TRIDENT_RIPTIDE_1.value(), .25f, 2f);
        }
    }

    /** Bleeding Edge: a cut bleeds a fifth of the hit each second for 4 seconds. */
    private static void bleed(ServerPlayer owner, LivingEntity e, double dmg) {
        if (SpellUpgrades.perk(owner, Spell.HALO_DISC, "Dazzling Halo") && e.isAlive())
            e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 1, false, true, true), owner);
        if (!SpellUpgrades.perk(owner, Spell.HALO_DISC, "Bleeding Edge")) return;
        for (int k = 1; k <= 4; k++)
            Scheduler.later(20 * k, () -> {
                if (!e.isAlive() || owner.isRemoved()) return;
                Spells.hit(owner, e, dmg * .2, Spell.HALO_DISC);
                ((ServerLevel) e.level())
                        .sendParticles(
                                new DustParticleOptions(0xB01020, 1f),
                                e.getX(),
                                e.getY() + 1,
                                e.getZ(),
                                4,
                                .2,
                                .3,
                                .2,
                                0);
            });
    }

    // ---------------------------------------------------------------- Starfall

    static final double STAR_AREA = 6, STAR_BURST = 1.8;
    static final int STAR_TICKS = 120, STAR_COUNT = 35, STAR_FALL = 10; // owner, 2026-11-29: 35 stars (was 24)
    // owner, 2026-11-22: 6 s, was 3

    static final class Star {
        final ServerPlayer owner;
        final ServerLevel level;
        final Vec3 from, to;
        int t;
        final double dmg, radius;
        /** Its body and its comet tail (2026-12-11, visuals first: it was a dust line). */
        Display.ItemDisplay body, tail;

        void drop() {
            SpellKit.drop(body);
            SpellKit.drop(tail);
        }

        Star(ServerPlayer owner, Vec3 from, Vec3 to, double dmg, double radius) {
            this.owner = owner;
            this.level = owner.level();
            this.from = from;
            this.to = to;
            this.dmg = dmg;
            this.radius = radius;
        }
    }

    static final List<Star> STARS = new ArrayList<>();

    /** For 3 seconds small stars fall over the area you aim at, each bursting where it lands. */
    static boolean starfall(ServerLevel level, ServerPlayer p, double dmg) {
        Vec3 aim = SpellKit.aimPoint(p, 32);
        if (aim == null) return false;
        Vec3 centre = Perks.ground(level, aim);
        double area = SpellUpgrades.scale(Spell.STARFALL, AREA, STAR_AREA);
        int ticks = SpellUpgrades.scaleInt(Spell.STARFALL, DURATION, STAR_TICKS);
        StoryGlow.place(level, BlockPos.containing(centre.add(0, .4, 0)), 15, ticks + 40);
        int count = Math.max(1, Math.round(STAR_COUNT * ticks / (float) STAR_TICKS));
        boolean guiding = SpellUpgrades.perk(p, Spell.STARFALL, "Guiding Stars");
        var random = level.getRandom();
        for (int i = 0; i < count; i++) {
            Scheduler.later(1 + i * ticks / count, () -> {
                if (p.isRemoved() || p.level() != level) return;
                Vec3 to = null;
                if (guiding) {
                    var near = level.getEntitiesOfClass(
                            LivingEntity.class, new AABB(centre, centre).inflate(area, 4, area), e -> monster(p, e));
                    if (!near.isEmpty())
                        to = near.get(random.nextInt(near.size())).position();
                }
                if (to == null) {
                    double a = random.nextDouble() * Math.PI * 2, r = Math.sqrt(random.nextDouble()) * area;
                    to = Perks.ground(level, centre.add(Math.cos(a) * r, 2, Math.sin(a) * r));
                }
                launch(p, to, dmg, STAR_BURST);
            });
        }
        if (SpellUpgrades.perk(p, Spell.STARFALL, "Shooting Star"))
            Scheduler.later(ticks + 6, () -> {
                if (!p.isRemoved() && p.level() == level) launch(p, centre, dmg * 3, 3);
            });
        Bosses.ring(level, centre.add(0, .1, 0), area, new DustParticleOptions(0x9FC8FF, 1f), (int) (area * 8));
        sound(level, p.getEyePosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, 1.2f, .7f);
        return true;
    }

    static void launch(ServerPlayer p, Vec3 to, double dmg, double radius) {
        var random = p.level().getRandom();
        Vec3 from = to.add((random.nextDouble() - .5) * 8, 22, (random.nextDouble() - .5) * 8);
        STARS.add(new Star(p, from, to, dmg, radius));
    }

    /** The star itself: a six-spiked star of pale light tumbling down, a tapering comet tail streaming behind it. */
    private static void fly(Star s, Vec3 at) {
        if (s.body == null) {
            s.body = SpellKit.effectItem(s.level, at, Items.NETHER_STAR, "starfall_star");
            s.tail = SpellKit.effectItem(s.level, at, Items.NETHER_STAR, "starfall_tail");
        }
        if (s.body != null) {
            s.body.setPos(at.x, at.y, at.z);
            SpellKit.poseItem(s.body, new Quaternionf().rotationXYZ(s.t * .35f, s.t * .5f, 0), 2.3f, 2.3f, 2.3f);
        }
        Vec3 back = s.from.subtract(s.to).normalize();
        SpellKit.span(s.tail, at, at.add(back.scale(8)), 3.2f, s.t * .4f);
    }

    /** Where a star lands, a ring of eight points flashes out across the ground. */
    private static void starRing(ServerLevel level, Vec3 at, double radius) {
        var ring = SpellKit.effectItem(level, at.add(0, .09, 0), Items.NETHER_STAR, "starfall_ring");
        if (ring == null) return;
        float spin = (float) (level.getRandom().nextDouble() * Math.PI);
        for (int i = 0; i <= 6; i++) {
            float size = (float) (radius * 2.4 * (.25 + .75 * (1 - (1 - i / 6f) * (1 - i / 6f))));
            Scheduler.later(i, () -> {
                if (!ring.isRemoved())
                    SpellKit.poseItem(
                            ring, new Quaternionf().rotationY(spin).rotateX((float) (-Math.PI / 2)), size, size, .02f);
            });
        }
        SpellKit.dropLater(ring, 8);
    }

    static void tickStars() {
        for (Iterator<Star> it = STARS.iterator(); it.hasNext(); ) {
            var s = it.next();
            if (s.owner.isRemoved()) {
                it.remove();
                continue;
            }
            s.t++;
            Vec3 a = s.from.lerp(s.to, (s.t - 1) / (double) STAR_FALL), b = s.from.lerp(s.to, s.t / (double) STAR_FALL);
            StoryGlow.projectile(s.level, b, s.t);
            fly(s, b);
            SpellKit.line(s.level, a, b, new DustParticleOptions(0xBFD8FF, 1.4f), .5);
            s.level.sendParticles(ParticleTypes.END_ROD, b.x, b.y, b.z, 2, .05, .05, .05, .01);
            if (s.t < STAR_FALL) continue;
            it.remove();
            s.drop();
            starRing(s.level, s.to, s.radius);
            s.level.sendParticles(ParticleTypes.FIREWORK, s.to.x, s.to.y + .3, s.to.z, 18, .2, .2, .2, .18);
            s.level.sendParticles(
                    ParticleTypes.END_ROD, s.to.x, s.to.y + .3, s.to.z, 10, s.radius / 3, .2, s.radius / 3, .05);
            Bosses.ring(s.level, s.to.add(0, .15, 0), s.radius, new DustParticleOptions(0xDDE9FF, 1f), (int)
                    (s.radius * 10));
            sound(s.level, s.to, SoundEvents.FIREWORK_ROCKET_BLAST, 1.2f, 1.3f);
            boolean dust = SpellUpgrades.perk(s.owner, Spell.STARFALL, "Stardust");
            boolean dazed = SpellUpgrades.perk(s.owner, Spell.STARFALL, "Stardazed");
            Spells.withSpell(
                    Spell.STARFALL,
                    () -> Spells.areaHit(s.owner, s.to.add(0, .5, 0), s.radius, s.dmg, e -> {
                        if (dust && e instanceof net.minecraft.world.entity.monster.Enemy) {
                            SpellKit.line(
                                    s.level, SpellKit.chest(e), SpellKit.chest(s.owner), ParticleTypes.END_ROD, .8);
                            SchoolPerks.radiance(s.owner, 1);
                        }
                        if (dazed && e instanceof Mob m && m.getTarget() == s.owner) m.setTarget(null);
                    }));
        }
    }

    // ---------------------------------------------------------------- Ward

    static final double DOME_RADIUS = 5;
    static final int DOME_TICKS = 400;
    // owner, 2026-11-22: 20 s, was 6

    static final class Dome {
        final CastContext.Cast cast = CastContext.elemental();
        final ServerPlayer owner;
        final ServerLevel level;
        final Vec3 centre;
        final double radius;
        int ticks;
        final Set<LivingEntity> smitten = new HashSet<>();
        /** The dome itself, drawn as the Chest of Light's ward is (its own GPU shader). */
        WardAura aura;

        Dome(ServerPlayer owner, Vec3 centre, double radius, int ticks) {
            this.owner = owner;
            this.level = owner.level();
            this.centre = centre;
            this.radius = radius;
            this.ticks = ticks;
        }
    }

    static final List<Dome> DOMES = new ArrayList<>();

    /** A ward of light where you stand: monsters are thrust out and cannot step in, and their shots stop at its edge. */
    static boolean sanctuary(ServerLevel level, ServerPlayer p) {
        var dome = new Dome(
                p,
                p.position(),
                Math.round(SpellUpgrades.scale(Spell.SANCTUARY, AREA, DOME_RADIUS)),
                SpellUpgrades.scaleInt(Spell.SANCTUARY, DURATION, DOME_TICKS));
        DOMES.add(dome);
        StoryGlow.place(level, BlockPos.containing(dome.centre.add(0, .75, 0)), 15, dome.ticks);
        dome.aura = new WardAura(ModEntities.WARD_AURA, level);
        dome.aura.spell(dome.centre, (int) Math.round(dome.radius));
        level.addFreshEntity(dome.aura);
        Bosses.ring(level, dome.centre.add(0, .1, 0), dome.radius, new DustParticleOptions(0xFFE9A8, 1.3f), 60);
        Bosses.ring(
                level,
                dome.centre.add(0, .6, 0),
                dome.radius,
                ParticleTypes.END_ROD,
                40); // at the rim, not in your eyes
        sound(level, dome.centre, SoundEvents.BEACON_ACTIVATE, 1.2f, 1.4f);
        sound(level, dome.centre, SoundEvents.BELL_RESONATE, .8f, 1.6f);
        return true;
    }

    static boolean inDome(Dome d, Vec3 at) {
        return at.distanceTo(d.centre) < d.radius;
    }

    static void tickDomes() {
        for (Iterator<Dome> it = DOMES.iterator(); it.hasNext(); ) {
            var d = it.next();
            if (--d.ticks < 0 || d.owner.isRemoved() || d.owner.level() != d.level) {
                sound(d.level, d.centre, SoundEvents.BEACON_DEACTIVATE, 1f, 1.4f);
                if (d.aura != null) d.aura.discard();
                Bosses.ring(d.level, d.centre.add(0, .3, 0), d.radius, ParticleTypes.END_ROD, 40);
                it.remove();
                continue;
            }
            var box = new AABB(d.centre, d.centre).inflate(d.radius + 2);
            for (var e : d.level.getEntitiesOfClass(LivingEntity.class, box, e -> monster(d.owner, e))) {
                Vec3 c = e.position().add(0, e.getBbHeight() / 2, 0);
                double dist = c.distanceTo(d.centre), edge = d.radius + e.getBbWidth() / 2 + .4;
                if (dist >= edge) continue;
                Vec3 out = e.position().subtract(d.centre).multiply(1, 0, 1);
                out = out.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : out.normalize();
                if (dist < d.radius - .5) {
                    // Already inside (it was there when the dome rose): set at the edge.
                    Vec3 rim = d.centre.add(out.scale(edge));
                    e.teleportTo(rim.x, e.getY(), rim.z);
                }
                e.setDeltaMovement(out.scale(.7).add(0, .15, 0));
                e.needsSync = true;
                if (e instanceof Mob m && m.getNavigation().isInProgress())
                    m.getNavigation().stop();
                if (d.smitten.add(e) && SpellUpgrades.perk(d.owner, Spell.SANCTUARY, "Smiting Edge"))
                    Spells.hit(d.owner, e, Perks.flat(d.owner, 3, Spell.SANCTUARY, d.cast), Spell.SANCTUARY, d.cast);
            }
            for (var shot : d.level.getEntitiesOfClass(Projectile.class, box)) {
                if (shot.getOwner() instanceof Player) continue;
                if (!inDome(d, shot.position())) continue;
                d.level.sendParticles(ParticleTypes.END_ROD, shot.getX(), shot.getY(), shot.getZ(), 6, .1, .1, .1, .05);
                shot.discard();
            }
            if (d.ticks % 20 == 0 && SpellUpgrades.perk(d.owner, Spell.SANCTUARY, "Healing Ground"))
                for (var friend : d.level.getEntitiesOfClass(
                        LivingEntity.class,
                        box,
                        e -> inDome(d, e.position())
                                && (e instanceof Player
                                        || e instanceof net.minecraft.world.entity.TamableAnimal t && t.isTame())))
                    friend.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 50, 0, true, true));
            if (d.ticks % 20 == 0
                    && (SpellUpgrades.perk(d.owner, Spell.SANCTUARY, "Cleansing Ward")
                            || SpellUpgrades.perk(d.owner, Spell.SANCTUARY, "Swift Ward"))) {
                boolean cleansing = SpellUpgrades.perk(d.owner, Spell.SANCTUARY, "Cleansing Ward");
                for (var pl : d.level.getEntitiesOfClass(Player.class, box, e -> inDome(d, e.position()))) {
                    if (cleansing)
                        for (var fx : new ArrayList<>(pl.getActiveEffects()))
                            if (fx.getEffect().value().getCategory()
                                    == net.minecraft.world.effect.MobEffectCategory.HARMFUL) {
                                pl.removeEffect(fx.getEffect());
                                break;
                            }
                    if (SpellUpgrades.perk(d.owner, Spell.SANCTUARY, "Swift Ward"))
                        pl.addEffect(new MobEffectInstance(MobEffects.SPEED, 30, 0, true, false, true));
                }
            }
            if (inDome(d, d.owner.position()) && SpellUpgrades.perk(d.owner, Spell.SANCTUARY, "Mana Spring"))
                Perks.mana(d.owner, Balance.manaRegenPerSecond(d.owner) / 20.0);
        }
    }

    // ---------------------------------------------------------------- Light Bridge

    static final int BRIDGE_LENGTH = 24, BRIDGE_TICKS = 600;

    static final class Bridge {
        final ServerPlayer owner;
        final ServerLevel level;
        final Set<BlockPos> cells;
        int ticks;

        Bridge(ServerPlayer owner, Set<BlockPos> cells, int ticks) {
            this.owner = owner;
            this.level = owner.level();
            this.cells = cells;
            this.ticks = ticks;
        }
    }

    static final List<Bridge> BRIDGES = new ArrayList<>();

    /** The self-test raises a wall and lays a bridge at once instead of over a few ticks. */
    static boolean instant;

    /**
     * A path of light runs from your feet along your gaze, two blocks a tick, up or down a block in every two as you
     * look: over gaps, water, lava and goo, never through a wall. It fades from its start after 30 seconds.
     */
    static boolean lightBridge(ServerLevel level, ServerPlayer p) {
        int length = SpellUpgrades.scaleInt(Spell.LIGHT_BRIDGE, REACH, BRIDGE_LENGTH);
        int ticks = SpellUpgrades.scaleInt(Spell.LIGHT_BRIDGE, DURATION, BRIDGE_TICKS);
        int half = SpellUpgrades.special(Spell.LIGHT_BRIDGE) ? 1 : 0;
        boolean rails = SpellUpgrades.perk(p, Spell.LIGHT_BRIDGE, "Guard Rails");
        if (SpellUpgrades.perk(p, Spell.LIGHT_BRIDGE, "Warm Path"))
            p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 0, false, false, true));
        Vec3 look = p.getLookAngle();
        Vec3 flat = look.multiply(1, 0, 1);
        if (flat.lengthSqr() < 1e-4) return false; // looking straight up or down
        flat = flat.normalize();
        double slope = Math.max(-.5, Math.min(.5, look.y / Math.sqrt(1 - look.y * look.y)));
        Vec3 side = new Vec3(-flat.z, 0, flat.x);
        Vec3 start = new Vec3(p.getX(), p.getBlockY() - .5, p.getZ());
        var plan = new ArrayList<List<BlockPos>>();
        BlockPos last = null;
        for (int i = 1; i <= length; i++) {
            Vec3 q = start.add(flat.scale(i)).add(0, Math.round(slope * i), 0);
            BlockPos c = BlockPos.containing(q);
            if (c.equals(last)) continue;
            last = c;
            // Stop at a wall: the space a walker needs above the path is blocked.
            if (!level.getBlockState(c.above())
                            .getCollisionShape(level, c.above())
                            .isEmpty()
                    || !level.getBlockState(c.above(2))
                            .getCollisionShape(level, c.above(2))
                            .isEmpty()) break;
            var step = new ArrayList<BlockPos>();
            for (int w = -half; w <= half; w++) step.add(BlockPos.containing(q.add(side.scale(w))));
            if (rails) {
                step.add(BlockPos.containing(q.add(side.scale(half + 1))).above());
                step.add(BlockPos.containing(q.add(side.scale(-half - 1))).above());
            }
            plan.add(step);
        }
        boolean any = false;
        for (var step : plan)
            for (var c : step) {
                var s = level.getBlockState(c);
                if (s.isAir() || s.canBeReplaced() || !s.getFluidState().isEmpty()) any = true;
            }
        if (!any) return false;
        var cells = new HashSet<BlockPos>();
        var bridge = new Bridge(p, cells, ticks + plan.size() / 2 + 2);
        BRIDGES.add(bridge);
        for (int i = 0; i < plan.size(); i++) {
            var step = plan.get(i);
            int at = i / 2;
            Runnable lay = () -> {
                for (var c : step)
                    if (conjure(level, c, ConjuredBlock.LIGHT, ticks)) {
                        cells.add(c);
                        level.sendParticles(
                                ParticleTypes.END_ROD,
                                c.getX() + .5,
                                c.getY() + 1,
                                c.getZ() + .5,
                                2,
                                .25,
                                .1,
                                .25,
                                .01);
                    }
                sound(level, Vec3.atCenterOf(step.getFirst()), SoundEvents.AMETHYST_BLOCK_PLACE, .7f, 1.4f);
            };
            if (at == 0 || instant) lay.run();
            else Scheduler.later(at, lay);
        }
        sound(level, p.position(), SoundEvents.BEACON_POWER_SELECT, 1f, 1.6f);
        return true;
    }

    static void tickBridges() {
        for (Iterator<Bridge> it = BRIDGES.iterator(); it.hasNext(); ) {
            var b = it.next();
            if (--b.ticks < 0 || b.owner.isRemoved()) {
                it.remove();
                continue;
            }
            var p = b.owner;
            if (p.level() != b.level) continue;
            if (SpellUpgrades.perk(p, Spell.LIGHT_BRIDGE, "Swift Bridge")
                    && b.cells.contains(p.blockPosition().below()))
                p.addEffect(new MobEffectInstance(MobEffects.SPEED, 15, 1, true, false, true));
            if (SpellUpgrades.perk(p, Spell.LIGHT_BRIDGE, "Featherfall")
                    && !p.onGround()
                    && p.getDeltaMovement().y < -.5
                    && b.cells.stream().anyMatch(c -> c.distSqr(p.blockPosition()) < 64))
                p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 60, 0, true, false, true));
        }
    }

    // ---------------------------------------------------------------- Light Steed

    static final int STEED_TICKS = 2400, STEED_IDLE = 2;
    // gone the moment you leave it (owner, 2026-11-22)

    static final class Steed {
        final CastContext.Cast cast = CastContext.elemental();
        final SpiritSteed horse;
        int ticks, idle;
        final Map<LivingEntity, Long> trampled = new HashMap<>();

        Steed(SpiritSteed horse, int ticks) {
            this.horse = horse;
            this.ticks = ticks;
        }
    }

    static final Map<ServerPlayer, Steed> STEEDS = new IdentityHashMap<>();

    /**
     * A ghostly horse of light rises under you for 2 minutes: as fast as the swiftest horse, it never tires, takes no
     * fall and no player's blow, and fades the moment you leave it (or when you cast again, which calls a new one).
     */
    static boolean spiritSteed(ServerLevel level, ServerPlayer p) {
        var old = STEEDS.remove(p);
        if (old != null) vanish(old.horse);
        var horse = ModEntities.SPIRIT_STEED.create(level, EntitySpawnReason.MOB_SUMMONED);
        if (horse == null) return false;
        horse.snapTo(p.getX(), p.getY(), p.getZ(), p.getYRot(), 0);
        horse.setTamed(true);
        horse.setOwner(p);
        horse.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
        horse.getAttribute(Attributes.MAX_HEALTH).setBaseValue(30);
        horse.setHealth(30);
        horse.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(.3375);
        boolean windborne = SpellUpgrades.special(Spell.SPIRIT_STEED);
        horse.getAttribute(Attributes.JUMP_STRENGTH).setBaseValue(windborne ? 1.3 : 1.0);
        if (SpellUpgrades.perk(p, Spell.SPIRIT_STEED, "Swift Steed"))
            horse.addEffect(new MobEffectInstance(MobEffects.SPEED, 20 * 60 * 30, 1, false, false, false));
        level.addFreshEntity(horse);
        p.startRiding(horse);
        STEEDS.put(p, new Steed(horse, SpellUpgrades.scaleInt(Spell.SPIRIT_STEED, DURATION, STEED_TICKS)));
        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.getX(), p.getY() + .8, p.getZ(), 30, .6, .5, .6, .03);
        level.sendParticles(ParticleTypes.END_ROD, p.getX(), p.getY() + .8, p.getZ(), 20, .6, .5, .6, .05);
        sound(level, p.position(), SoundEvents.HORSE_AMBIENT, 1f, 1.4f);
        sound(level, p.position(), SoundEvents.BEACON_ACTIVATE, .7f, 1.8f);
        return true;
    }

    static void vanish(SpiritSteed horse) {
        if (horse.level() instanceof ServerLevel level && !horse.isRemoved()) {
            level.sendParticles(ParticleTypes.SOUL, horse.getX(), horse.getY() + 1, horse.getZ(), 24, .5, .6, .5, .04);
            sound(level, horse.position(), SoundEvents.HORSE_DEATH, .5f, 1.6f);
        }
        horse.ejectPassengers();
        horse.discard();
    }

    /** Riding one's own Light Steed: it lights the way like a Light piece. */
    static boolean riding(ServerPlayer p) {
        var horse = steedOf(p);
        return horse != null && p.getVehicle() == horse;
    }

    static SpiritSteed steedOf(ServerPlayer p) {
        var s = STEEDS.get(p);
        return s == null ? null : s.horse;
    }

    static void tickSteeds() {
        for (var it = STEEDS.entrySet().iterator(); it.hasNext(); ) {
            var entry = it.next();
            var p = entry.getKey();
            var s = entry.getValue();
            var horse = s.horse;
            if (horse.isRemoved() || !horse.isAlive()) {
                it.remove();
                continue;
            }
            boolean riding = p.getVehicle() == horse;
            s.idle = riding ? 0 : s.idle + 1;
            if (--s.ticks < 0 || s.idle > STEED_IDLE || p.isRemoved() || !p.isAlive() || p.level() != horse.level()) {
                vanish(horse);
                it.remove();
                continue;
            }
            if (!riding) continue;
            var level = (ServerLevel) horse.level();
            if (s.ticks % 60 == 0 && SpellUpgrades.perk(p, Spell.SPIRIT_STEED, "Healing Ride")) p.heal(2);
            if (SpellUpgrades.perk(p, Spell.SPIRIT_STEED, "Trample")
                    && horse.getDeltaMovement().horizontalDistance() > .2) {
                long now = Scheduler.now();
                for (var e : level.getEntitiesOfClass(
                        LivingEntity.class, horse.getBoundingBox().inflate(.6), e -> monster(p, e))) {
                    if (now - s.trampled.getOrDefault(e, -100L) < 20) continue;
                    s.trampled.put(e, now);
                    Spells.hit(p, e, Perks.flat(p, 6, Spell.SPIRIT_STEED, s.cast), Spell.SPIRIT_STEED, s.cast);
                    Vec3 away = e.position().subtract(horse.position()).multiply(1, 0, 1);
                    away = away.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : away.normalize();
                    e.setDeltaMovement(away.scale(.9).add(0, .4, 0));
                    e.needsSync = true;
                }
            }
            if (SpellUpgrades.perk(p, Spell.SPIRIT_STEED, "Ice Hooves")) {
                BlockPos under = horse.blockPosition().below();
                for (var q : BlockPos.betweenClosed(under.offset(-2, 0, -2), under.offset(2, 0, 2))) {
                    if (q.distSqr(under) > 5) continue;
                    var st = level.getBlockState(q);
                    if (st.is(Blocks.WATER)
                            && st.getFluidState().isSource()
                            && level.getBlockState(q.above()).isAir()) {
                        FrostSpells.frost(level, q, 60 + level.getRandom().nextInt(60));
                    }
                }
            }
        }
    }

    /** Steadfast: you take 30% less damage while riding your steed. */
    static float incoming(ServerPlayer p, DamageSource source, float amount) {
        var horse = steedOf(p);
        return horse != null && p.getVehicle() == horse && Perks.has(p, Spell.SPIRIT_STEED, "Steadfast")
                ? amount * .7f
                : amount;
    }

    // ---------------------------------------------------------------- Lightbrand

    static final int BRAND_TICKS = 3600;

    static final class Brand {
        final CastContext.Cast cast = CastContext.current();
        int ticks, weaponSlot = -1;
        net.minecraft.world.item.Item mainWeapon, offWeapon;
        final double dmg;
        final boolean cleave, thirst, mana;

        Brand(ServerPlayer player, int ticks, double dmg) {
            this.ticks = ticks;
            this.dmg = dmg;
            cleave = SpellUpgrades.perk(player, Spell.LIGHTBRAND, "Cleave");
            thirst = SpellUpgrades.perk(player, Spell.LIGHTBRAND, "Radiant Thirst");
            mana = SpellUpgrades.perk(player, Spell.LIGHTBRAND, "Mana Edge");
        }
    }

    record InfusedShot(ServerPlayer shooter, Brand brand) {}

    static final Map<ServerPlayer, Brand> BRANDS = new IdentityHashMap<>();
    private static boolean branding;

    /** Your weapon burns with light: every blow you strike deals more, as light, and sets what it hits alight. */
    static boolean lightbrand(ServerLevel level, ServerPlayer p, double dmg) {
        int brandTicks = SpellUpgrades.scaleInt(Spell.LIGHTBRAND, DURATION, BRAND_TICKS);
        BRANDS.put(p, new Brand(p, brandTicks, dmg));
        if (SpellUpgrades.perk(p, Spell.LIGHTBRAND, "Brand Guard"))
            p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, brandTicks, 0, false, false, true));
        p.setAttached(ModData.BRANDED, true);
        Vec3 at = hand(p);
        atFeet(p, new DustParticleOptions(0xFFD86B, 1f), ParticleTypes.SMALL_FLAME, 10);
        sound(level, at, SoundEvents.FIRECHARGE_USE, .7f, 1.5f);
        sound(level, at, SoundEvents.BEACON_ACTIVATE, .6f, 1.9f);
        return true;
    }

    static boolean branded(ServerPlayer p) {
        return BRANDS.containsKey(p);
    }

    static void tickBrands() {
        for (var it = BRANDS.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            var p = e.getKey();
            if (p.isRemoved() || !p.isAlive() || --e.getValue().ticks < 0) {
                if (!p.isRemoved()) {
                    p.removeAttached(ModData.BRANDED);
                    sound(p.level(), p.position(), SoundEvents.FIRE_EXTINGUISH, .4f, 1.6f);
                }
                it.remove();
                continue;
            }
            showBrandEquip(p, e.getValue());
        }
    }

    private static void showBrandEquip(ServerPlayer p, Brand brand) {
        var main = weapon(p.getMainHandItem()) ? p.getMainHandItem().getItem() : null;
        var off = weapon(p.getOffhandItem()) ? p.getOffhandItem().getItem() : null;
        int slot = p.getInventory().getSelectedSlot();
        boolean mainChanged = main != null && (slot != brand.weaponSlot || main != brand.mainWeapon);
        boolean offChanged = off != null && off != brand.offWeapon;
        brand.weaponSlot = slot;
        brand.mainWeapon = main;
        brand.offWeapon = off;
        if (!mainChanged && !offChanged) return;
        p.sendOverlayMessage(net.minecraft.network.chat.Component.literal(Spell.LIGHTBRAND.label + " active")
                .withStyle(net.minecraft.ChatFormatting.GOLD));
        Vec3 look = p.getLookAngle();
        Vec3 side = Vec3.directionFromRotation(0, p.getYRot() + 90)
                .scale((p.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT) == mainChanged ? 1 : -1);
        Vec3 grip =
                p.getEyePosition().add(look.scale(1.05)).add(side.scale(.48)).add(0, -.4, 0);
        p.level()
                .sendParticles(new DustParticleOptions(0xFFD16F, .68f), grip.x, grip.y, grip.z, 16, .12, .24, .13, .06);
        sound(p.level(), grip, SoundEvents.AMETHYST_BLOCK_CHIME, .45f, 1.55f);
    }

    /** Uses the shared gear types, including modded weapons and the vanilla spear and ranged families. */
    public static boolean weapon(ItemStack stack) {
        if (stack.isEmpty()) return false;
        return switch (LightGearTree.kind(stack)) {
            case LightGearTree.WEAPON,
                    LightGearTree.AXE,
                    LightGearTree.SPEAR,
                    LightGearTree.MACE,
                    LightGearTree.TRIDENT,
                    LightGearTree.RANGED,
                    LightGearTree.STAFF -> true;
            default -> false;
        };
    }

    /** Keep the infusion that was active when a shot left the weapon. */
    public static void infuseShot(Projectile shot) {
        if (!(shot.getOwner() instanceof ServerPlayer p)) return;
        var brand = BRANDS.get(p);
        if (brand == null) return;
        var weapon = shot.getWeaponItem();
        boolean launched = weapon != null && weapon(weapon)
                || shot instanceof net.minecraft.world.entity.projectile.FireworkRocketEntity rocket
                        && rocket.isShotAtAngle();
        if (launched) shot.setAttached(ModData.INFUSED_SHOT, new InfusedShot(p, brand));
    }

    /** Whether the brand lights the weapon {@code p} holds now (one Light piece's glow at night). */
    static boolean shining(ServerPlayer p) {
        return BRANDS.containsKey(p) && (weapon(p.getMainHandItem()) || weapon(p.getOffhandItem()));
    }

    /** A blow a branded player struck: the brand's light follows it. */
    static void afterDamage(LivingEntity hurt, DamageSource source, float taken) {
        if (branding || taken <= 0 || !(source.getEntity() instanceof ServerPlayer p)) return;
        Brand brand;
        if (source.getDirectEntity() instanceof Projectile shot) {
            var infusion = shot.getAttached(ModData.INFUSED_SHOT);
            brand = infusion != null && infusion.shooter() == p ? infusion.brand() : null;
        } else {
            var weapon = source.getWeaponItem();
            brand = source.getDirectEntity() == p
                            && Crits.isMelee(source)
                            && weapon(weapon == null ? p.getMainHandItem() : weapon)
                    ? BRANDS.get(p)
                    : null;
        }
        if (brand == null || !Spells.canHitDirect(p, hurt) && hurt.isAlive()) return;
        branding = true;
        try {
            brandSlash((ServerLevel) hurt.level(), p, hurt);
            if (hurt.isAlive()) {
                Spells.hit(p, hurt, brand.dmg, Spell.LIGHTBRAND, brand.cast);
                hurt.igniteForSeconds(3);
            }
            ((ServerLevel) hurt.level())
                    .sendParticles(
                            ParticleTypes.END_ROD,
                            hurt.getX(),
                            hurt.getY() + hurt.getBbHeight() * .6,
                            hurt.getZ(),
                            6,
                            .25,
                            .3,
                            .25,
                            .06);
            if (brand.cleave)
                for (var e : Perks.nearestMonsters(p, hurt, hurt.position(), 2.5, 6)) {
                    Spells.hit(p, e, brand.dmg, Spell.LIGHTBRAND, brand.cast);
                    e.igniteForSeconds(3);
                }
            if (brand.thirst) p.heal(1);
            if (brand.mana) Perks.mana(p, 2);
            if (SpellUpgrades.perk(p, Spell.LIGHTBRAND, "Searing Brand")) hurt.igniteForSeconds(3);
        } finally {
            branding = false;
        }
    }

    /**
     * Lightbrand's own mark (2026-12-12, visuals first: it was six sparkles): every branded blow carves a golden crescent
     * of light (`brand_slash`) across the target at a random swing angle. It flashes wide, then thins to a line and
     * goes. It sits just behind the target, and never nearer than 3 blocks to the caster's eyes.
     */
    private static void brandSlash(ServerLevel level, ServerPlayer p, LivingEntity hurt) {
        Vec3 eye = p.getEyePosition();
        Vec3 chest = hurt.position().add(0, hurt.getBbHeight() * .6, 0);
        Vec3 dir = chest.subtract(eye);
        if (dir.lengthSqr() < 1e-4) return;
        dir = dir.normalize();
        Vec3 at = chest.add(dir.scale(hurt.getBbWidth() * .5 + .3));
        if (at.distanceTo(eye) < 3) at = eye.add(dir.scale(3));
        var slash = SpellKit.effectItem(level, at, Items.GLOWSTONE_DUST, "brand_slash");
        if (slash == null) return;
        slash.setBrightnessOverride(new net.minecraft.util.Brightness(15, 15));
        float yaw = (float) Math.atan2(-dir.x, -dir.z), pitch = (float) Math.asin(dir.y);
        float roll = (float) ((level.getRandom().nextDouble() - .5) * Math.PI * 1.4);
        var turn = new Quaternionf().rotationYXZ(yaw, pitch, roll);
        float size = Math.max(3f, hurt.getBbHeight() * 2f);
        SpellKit.poseItem(slash, turn, size * .4f, size * .4f, .02f);
        Scheduler.later(1, () -> SpellKit.poseItem(slash, turn, size, size, .02f));
        Scheduler.later(5, () -> SpellKit.poseItem(slash, turn, size * 1.2f, size * .15f, .02f));
        SpellKit.dropLater(slash, 9);
    }

    // ---------------------------------------------------------------- Blade Ring

    static final double RING_RADIUS = 2.5;
    static final int RING_TICKS = 160, RING_BLADES = 3; // owner, 2026-11-29: 8 s (was 10 s)

    static final class Ring {
        final CastContext.Cast cast = CastContext.elemental();
        int ticks;
        final double dmg, radius;
        final int blades;
        double angle;
        final Map<LivingEntity, Long> cut = new HashMap<>();
        final List<Display.ItemDisplay> swords = new ArrayList<>();

        Ring(int ticks, double dmg, double radius, int blades) {
            this.ticks = ticks;
            this.dmg = dmg;
            this.radius = radius;
            this.blades = blades;
        }
    }

    static final Map<ServerPlayer, Ring> RINGS = new IdentityHashMap<>();

    /** Blades of light circle you, cutting every monster that comes near. */
    static boolean bladeRing(ServerLevel level, ServerPlayer p, double dmg) {
        var ring = new Ring(
                SpellUpgrades.scaleInt(Spell.BLADE_RING, DURATION, RING_TICKS),
                dmg,
                SpellUpgrades.scale(Spell.BLADE_RING, AREA, RING_RADIUS),
                SpellUpgrades.add(Spell.BLADE_RING, COUNT, RING_BLADES));
        var old = RINGS.put(p, ring);
        if (old != null) sheathe(old);
        var blade = new ItemStack(Items.IRON_SWORD);
        blade.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        for (int k = 0; k < ring.blades; k++) {
            var sword = EntityTypes.ITEM_DISPLAY.create(level, EntitySpawnReason.MOB_SUMMONED);
            if (sword == null) continue;
            sword.setItemStack(blade.copy());
            sword.setItemTransform(ItemDisplayContext.NONE);
            lay(sword, Math.PI * 2 * k / ring.blades, ring.radius);
            ring.swords.add(SpellKit.track(level, sword, p.position()));
        }
        atFeet(p, new DustParticleOptions(0xE8EEFF, 1f), ParticleTypes.END_ROD, 12);
        sound(level, p.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 1f, 1.2f);
        sound(level, p.position(), SoundEvents.AMETHYST_BLOCK_RESONATE, .8f, 1.6f);
        return true;
    }

    static final float RING_HEIGHT = 1.0f, SWORD_SIZE = 1.3f;

    /**
     * A sword lying flat at angle {@code a} round the caster, its tip pointing out: the item's diagonal blade turned
     * along x, laid flat, then swung round; set from the caster's feet so the display can follow them.
     */
    static void lay(Display.ItemDisplay sword, double a, double radius) {
        var rot = new Quaternionf()
                .rotateY((float) -a)
                .rotateX((float) (-Math.PI / 2))
                .rotateZ((float) (-Math.PI / 4));
        double mid = radius * .62;
        sword.setTransformation(new Transformation(
                new Vector3f((float) (Math.cos(a) * mid), RING_HEIGHT, (float) (Math.sin(a) * mid)),
                rot,
                new Vector3f(SWORD_SIZE),
                new Quaternionf()));
        sword.setTransformationInterpolationDelay(0);
        sword.setTransformationInterpolationDuration(1);
    }

    static void sheathe(Ring r) {
        r.swords.forEach(SpellKit::drop);
        r.swords.clear();
    }

    static void tickRings() {
        long now = Scheduler.now();
        for (var it = RINGS.entrySet().iterator(); it.hasNext(); ) {
            var entry = it.next();
            var p = entry.getKey();
            var r = entry.getValue();
            var level = p.level();
            if (p.isRemoved()
                    || !p.isAlive()
                    || --r.ticks < 0
                    || r.swords.stream().anyMatch(s -> s.level() != level)) {
                sheathe(r);
                if (!p.isRemoved() && p.isAlive() && SpellUpgrades.perk(p, Spell.BLADE_RING, "Bladestorm")) {
                    Vec3 from = p.position().add(0, 1, 0);
                    for (var e : Perks.nearestMonsters(p, null, from, 12, r.blades)) {
                        SpellKit.line(level, from, chest(e), new DustParticleOptions(0xE8EEFF, 1f), .3);
                        Spells.hit(p, e, r.dmg * 2, Spell.BLADE_RING, r.cast);
                    }
                    sound(level, from, SoundEvents.PLAYER_ATTACK_SWEEP, 1f, .8f);
                }
                it.remove();
                continue;
            }
            r.angle += .3;
            double y = p.getY() + RING_HEIGHT;
            for (int k = 0; k < r.swords.size(); k++) {
                double a = r.angle + Math.PI * 2 * k / r.swords.size();
                var sword = r.swords.get(k);
                sword.setPos(p.getX(), p.getY(), p.getZ());
                lay(sword, a, r.radius);
                if (r.ticks % 2 == 0)
                    level.sendParticles(
                            ParticleTypes.END_ROD,
                            p.getX() + Math.cos(a) * r.radius,
                            y,
                            p.getZ() + Math.sin(a) * r.radius,
                            1,
                            0,
                            0,
                            0,
                            0);
            }
            int every = Math.max(4, 30 / r.blades);
            boolean throwBack = SpellUpgrades.perk(p, Spell.BLADE_RING, "Whirling Guard");
            for (var e : level.getEntitiesOfClass(
                    LivingEntity.class,
                    p.getBoundingBox().inflate(r.radius + .6, 1.5, r.radius + .6),
                    e -> monster(p, e))) {
                double dx = e.getX() - p.getX(), dz = e.getZ() - p.getZ();
                if (dx * dx + dz * dz > (r.radius + .6) * (r.radius + .6)) continue;
                if (now - r.cut.getOrDefault(e, -1000L) < every) continue;
                r.cut.put(e, now);
                Spells.hit(p, e, r.dmg, Spell.BLADE_RING, r.cast);
                if (SpellUpgrades.perk(p, Spell.BLADE_RING, "Bleeding Blades"))
                    FormSpells.bleed(p, e, 60, Spell.BLADE_RING, r.cast);
                level.sendParticles(
                        ParticleTypes.SWEEP_ATTACK, e.getX(), e.getY() + e.getBbHeight() * .5, e.getZ(), 1, 0, 0, 0, 0);
                if (throwBack) {
                    Vec3 away = new Vec3(dx, 0, dz);
                    away = away.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : away.normalize();
                    e.setDeltaMovement(away.scale(.8).add(0, .3, 0));
                    e.needsSync = true;
                }
            }
            if (r.ticks % 6 == 0) sound(level, p.position(), SoundEvents.PLAYER_ATTACK_SWEEP, .25f, 1.8f);
            if (SpellUpgrades.perk(p, Spell.BLADE_RING, "Parry"))
                for (var shot : level.getEntitiesOfClass(
                        Projectile.class,
                        p.getBoundingBox().inflate(r.radius + 1),
                        s -> !(s.getOwner() instanceof Player) && s.isAlive())) {
                    level.sendParticles(ParticleTypes.CRIT, shot.getX(), shot.getY(), shot.getZ(), 6, .1, .1, .1, .2);
                    sound(level, shot.position(), SoundEvents.SHIELD_BLOCK.value(), .6f, 1.5f);
                    shot.discard();
                }
        }
    }

    // ---------------------------------------------------------------- Dawnbreak

    static final double DAWN_RADIUS = 16;
    static final int DAWN_GATHER = 30, SUN_TICKS = 120, DAWN_BURN = 10;

    static final class Dawn {
        final CastContext.Cast cast = CastContext.elemental();
        final ServerPlayer owner;
        final ServerLevel level;
        final double dmg;
        int ticks = DAWN_GATHER;

        Dawn(ServerPlayer owner, double dmg) {
            this.owner = owner;
            this.level = owner.level();
            this.dmg = dmg;
        }
    }

    static final class Sun {
        final CastContext.Cast cast = CastContext.elemental();
        final ServerPlayer owner;
        final ServerLevel level;
        final Vec3 pos;
        final double dmg;
        int ticks = SUN_TICKS;

        Sun(ServerPlayer owner, Vec3 pos, double dmg) {
            this.owner = owner;
            this.level = owner.level();
            this.pos = pos;
            this.dmg = dmg;
        }
    }

    static final List<Dawn> DAWNS = new ArrayList<>();
    static final List<Sun> SUNS = new ArrayList<>();

    /** You gather the light for a moment, then a sun bursts from you. */
    static boolean dawnbreak(ServerLevel level, ServerPlayer p, double dmg) {
        DAWNS.add(new Dawn(p, dmg));
        StoryGlow.place(level, p.blockPosition().above(), 15, DAWN_GATHER + 40);
        sound(level, p.position(), SoundEvents.BEACON_ACTIVATE, 1f, 1.4f);
        sound(level, p.position(), SoundEvents.AMETHYST_BLOCK_RESONATE, 1f, .6f);
        return true;
    }

    static void tickDawns() {
        for (Iterator<Dawn> it = DAWNS.iterator(); it.hasNext(); ) {
            var d = it.next();
            var p = d.owner;
            if (p.isRemoved() || !p.isAlive() || p.level() != d.level) {
                it.remove();
                continue;
            }
            if (--d.ticks > 0) {
                dawnSigil(d);
                // Light streams in toward the caster's feet from all round, never at the eyes.
                var random = d.level.getRandom();
                Vec3 heart = p.position().add(0, .2, 0);
                for (int k = 0; k < 6; k++) {
                    double a = random.nextDouble() * Math.PI * 2, r = 4 + random.nextDouble() * 2.5;
                    Vec3 from = heart.add(Math.cos(a) * r, random.nextDouble() * .5 - .2, Math.sin(a) * r);
                    Vec3 v = heart.subtract(from).scale(.07);
                    d.level.sendParticles(ParticleTypes.END_ROD, from.x, from.y, from.z, 0, v.x, v.y, v.z, 1);
                }
                Spells.ring(
                        d.level,
                        p.position().add(0, .1, 0),
                        .4 + (DAWN_GATHER - d.ticks) * .03,
                        new DustParticleOptions(0xFFE27A, 1.2f));
                if (d.ticks % 8 == 0)
                    sound(
                            d.level,
                            p.position(),
                            SoundEvents.BEACON_POWER_SELECT,
                            .6f,
                            1f + (DAWN_GATHER - d.ticks) * .03f);
                continue;
            }
            it.remove();
            SpellKit.drop(DAWN_SIGILS.remove(d));
            dawnRays(d.level, d.owner.position(), SpellUpgrades.scale(Spell.DAWNBREAK, AREA, DAWN_RADIUS));
            breakDawn(d);
        }
        for (Iterator<Sun> it = SUNS.iterator(); it.hasNext(); ) {
            var s = it.next();
            if (s.owner.isRemoved() || s.owner.level() != s.level || --s.ticks < 0) {
                it.remove();
                continue;
            }
            var random = s.level.getRandom();
            for (int k = 0; k < 8; k++) {
                double a = random.nextDouble() * Math.PI * 2, b = random.nextDouble() * Math.PI - Math.PI / 2;
                s.level.sendParticles(
                        new DustParticleOptions(k % 2 == 0 ? 0xFFF4C0 : 0xFFC94A, 1.5f),
                        s.pos.x + Math.cos(a) * Math.cos(b) * .7,
                        s.pos.y + Math.sin(b) * .7,
                        s.pos.z + Math.sin(a) * Math.cos(b) * .7,
                        1,
                        0,
                        0,
                        0,
                        0);
            }
            s.level.sendParticles(ParticleTypes.END_ROD, s.pos.x, s.pos.y, s.pos.z, 1, .2, .2, .2, .01);
            if (s.ticks % 20 != 0) continue;
            for (var e : Perks.nearestMonsters(s.owner, null, s.pos.add(0, -3, 0), 8, 64)) {
                SpellKit.line(s.level, s.pos, chest(e), new DustParticleOptions(0xFFE27A, .9f), .35);
                Spells.hit(s.owner, e, s.dmg, Spell.DAWNBREAK, s.cast);
                e.igniteForSeconds(3);
            }
            sound(s.level, s.pos, SoundEvents.FIRECHARGE_USE, .5f, 1.6f);
        }
    }

    /**
     * Dawnbreak's own shapes (2026-12-11, visuals first: it was sparkles): while you gather the light, a golden sunburst
     * (`dawn_sigil`) unfolds and turns on the ground beneath you; when the dawn breaks, twelve shafts of sunlight
     * (`dawn_ray`) burst up round its edge and fade.
     */
    private static final Map<Dawn, Display.ItemDisplay> DAWN_SIGILS = new IdentityHashMap<>();

    private static void dawnSigil(Dawn d) {
        var p = d.owner;
        var sigil = DAWN_SIGILS.computeIfAbsent(
                d, k -> SpellKit.effectItem(d.level, p.position().add(0, .06, 0), Items.SUNFLOWER, "dawn_sigil"));
        if (sigil == null) return;
        sigil.setPos(p.getX(), p.getY() + .06, p.getZ());
        double radius = SpellUpgrades.scale(Spell.DAWNBREAK, AREA, DAWN_RADIUS);
        float grow = 1 - d.ticks / (float) DAWN_GATHER, size = (float) (radius * 2.2) * grow;
        SpellKit.poseItem(
                sigil, new Quaternionf().rotationY(d.ticks * .08f).rotateX((float) (-Math.PI / 2)), size, size, .02f);
    }

    private static void dawnRays(ServerLevel level, Vec3 at, double radius) {
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI / 6;
            Vec3 foot = at.add(Math.cos(a) * radius * .85, 0, Math.sin(a) * radius * .85);
            var ray = SpellKit.effectItem(level, foot, Items.SUNFLOWER, "dawn_ray");
            if (ray == null) continue;
            float tall = 6 + (i % 3) * 1.5f;
            SpellKit.poseFromBase(ray, new Quaternionf(), .3f, .5f, 1);
            Scheduler.later(1, () -> SpellKit.poseFromBase(ray, new Quaternionf(), 2.2f, tall, 3));
            Scheduler.later(14, () -> SpellKit.poseFromBase(ray, new Quaternionf(), .05f, tall * 1.3f, 6));
            SpellKit.dropLater(ray, 21);
        }
    }

    private static void breakDawn(Dawn d) {
        var p = d.owner;
        var level = d.level;
        Vec3 at = p.position();
        double radius = SpellUpgrades.scale(Spell.DAWNBREAK, AREA, DAWN_RADIUS);
        boolean blind = SpellUpgrades.perk(p, Spell.DAWNBREAK, "Blinding Dawn");
        for (var e :
                level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(radius), e -> monster(p, e))) {
            if (e.distanceToSqr(p) > radius * radius) continue;
            // Owner, 2026-11-29: no undead bonus, and everything struck burns 10 s.
            Spells.hit(p, e, d.dmg, Spell.DAWNBREAK, d.cast);
            e.igniteForSeconds(DAWN_BURN);
            double near = 1 - Math.min(1, e.distanceTo(p) / radius);
            throwFrom(e, at, .6 + near * 1.2, .35 + near * .3);
            if (blind && e.isAlive()) {
                e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 100, 0), p);
                e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100, 1), p);
                if (e instanceof Mob m && m.getTarget() == p) m.setTarget(null);
            }
            level.sendParticles(ParticleTypes.END_ROD, e.getX(), chest(e).y, e.getZ(), 4, .2, .3, .2, .05);
        }
        if (SpellUpgrades.perk(p, Spell.DAWNBREAK, "Morning Warmth"))
            for (var friend : level.getEntitiesOfClass(
                    ServerPlayer.class, p.getBoundingBox().inflate(radius), Player::isAlive)) friend.heal(6);
        if (SpellUpgrades.perk(p, Spell.DAWNBREAK, "Lingering Sun"))
            CastContext.resume(d.cast, () -> SUNS.add(new Sun(p, at.add(0, 4, 0), d.dmg / 3)));
        if (SpellUpgrades.perk(p, Spell.DAWNBREAK, "Sun Ward"))
            p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 200, 1, false, false, true));
        if (SpellUpgrades.perk(p, Spell.DAWNBREAK, "Purging Light")) {
            for (var effect : new ArrayList<>(p.getActiveEffects()))
                if (effect.getEffect().value().getCategory() == net.minecraft.world.effect.MobEffectCategory.HARMFUL)
                    p.removeEffect(effect.getEffect());
            p.clearFire();
        }
        // The sunrise: rings rush out along the ground and a little above it; the flash itself only others see.
        for (int step = 0; step < 8; step++) {
            double r = 1.5 + (radius - 1.5) * step / 7.0;
            int s = step;
            Scheduler.later(step, () -> {
                if (p.isRemoved() || p.level() != level) return;
                Spells.ring(level, at.add(0, .15, 0), r, new DustParticleOptions(0xFFE27A, 1.6f));
                Spells.ring(level, at.add(0, .3, 0), r, ParticleTypes.END_ROD);
                if (s % 2 == 0) Spells.ring(level, at.add(0, 1.2, 0), r * .9, new DustParticleOptions(0xFFF6D0, 1.2f));
            });
        }
        for (int k = 0; k < 48; k++) {
            double a = k * Math.PI * 2 / 48;
            level.sendParticles(
                    ParticleTypes.END_ROD, at.x, at.y + .3, at.z, 0, Math.cos(a) * .7, .02, Math.sin(a) * .7, 1);
        }
        forOthers(
                p,
                net.minecraft.core.particles.ColorParticleOption.create(ParticleTypes.FLASH, 0xFFFFF4C0),
                at.add(0, 1, 0),
                1,
                0,
                0);
        sound(level, at, SoundEvents.LIGHTNING_BOLT_THUNDER, .7f, 1.8f);
        sound(level, at, SoundEvents.BEACON_POWER_SELECT, 1f, 2f);
        sound(level, at, SoundEvents.TOTEM_USE, .5f, 1.6f);
    }

    // ---------------------------------------------------------------- Smite

    static final double BANISH_REACH = 32;

    /** A pillar of light strikes the one monster looked at for a huge blow. Only that monster. */
    static boolean smite(ServerLevel level, ServerPlayer p, double dmg) {
        LivingEntity target = Spells.lookTarget(
                p,
                SpellUpgrades.scale(Spell.BANISH, REACH, BANISH_REACH),
                e -> e instanceof Enemy || StoryBosses.hostile(e));
        if (target == null) {
            say(p, "Look at a monster to smite it");
            return false;
        }
        if (SpellUpgrades.perk(p, Spell.BANISH, "Execution") && target.getHealth() < target.getMaxHealth() / 2)
            dmg *= 2;
        pillarOfLight(level, target.position(), target.getBbHeight());
        judgementBlade(level, target.position(), p.position());
        Spells.hit(p, target, dmg, Spell.BANISH);
        if (SpellUpgrades.perk(p, Spell.BANISH, "Searing Light") && target.isAlive()) {
            target.igniteForSeconds(6);
            target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 200, 0, false, false, false));
        }
        if (SpellUpgrades.perk(p, Spell.BANISH, "Soul Price") && !target.isAlive()) Perks.mana(p, 20);
        if (SpellUpgrades.perk(p, Spell.BANISH, "Stunning Light") && target.isAlive()) Perks.root(target, p, 40);
        if (SpellUpgrades.perk(p, Spell.BANISH, "Holy Ground"))
            for (var e : Perks.nearestMonsters(p, target, target.position(), 3, 32)) {
                if (mighty(e)) continue;
                Vec3 away = e.position().subtract(target.position()).multiply(1, 0, 1);
                away = away.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : away.normalize();
                double keep = 1 - SpellKit.knockResist(e);
                e.setDeltaMovement(away.scale(1.1 * keep).add(0, .4 * keep, 0));
                e.needsSync = true;
            }
        sound(level, target.position(), SoundEvents.TRIDENT_THUNDER.value(), 1f, 1.6f);
        sound(level, target.position(), SoundEvents.AMETHYST_BLOCK_RESONATE, 1.2f, .7f);
        return true;
    }

    private static void pillarOfLight(ServerLevel level, Vec3 at, double height) {
        boolean giant = height >= 10;
        double top = giant ? Math.min(height + 16, 80) : 14;
        double step = giant ? 1.0 : .35;
        for (double y = 0; y < top; y += step) {
            double w = giant ? 1.8 : .25 + Math.max(0, 1.4 - y * .1);
            level.sendParticles(ParticleTypes.END_ROD, giant, giant, at.x, at.y + y, at.z, 1, w * .25, .08, w * .25, 0);
            if ((int) (y / step) % 2 == 0)
                level.sendParticles(
                        new DustParticleOptions(0xFFF1B0, giant ? 2.4f : 1.6f),
                        giant,
                        giant,
                        at.x,
                        at.y + y,
                        at.z,
                        2,
                        w * .2,
                        .08,
                        w * .2,
                        0);
        }
        Spells.ring(level, at.add(0, .1, 0), giant ? 4.5 : 1.2, new DustParticleOptions(0xFFE27A, giant ? 2.4f : 1.4f));
        level.sendParticles(
                ParticleTypes.END_ROD,
                giant,
                giant,
                at.x,
                at.y + height / 2,
                at.z,
                40,
                giant ? 1.4 : .3,
                height / 3,
                giant ? 1.4 : .3,
                .25);
    }

    /**
     * Banish's own shape (2026-12-11, visuals first): a colossal blade of light, hilt up, plunges out of the sky in
     * three ticks and impales the monster to the ground, stands glowing while a gold ring spreads from its point, then
     * thins away. The blade is 9 blocks long and two wide.
     */
    private static void judgementBlade(ServerLevel level, Vec3 at, Vec3 caster) {
        // Turn the blade's broad face toward the caster, so it is never seen edge-on as a thin pole.
        Vec3 toward = caster.subtract(at);
        float spin = (float) Math.atan2(toward.x, -toward.z);
        double length = 9;
        Vec3 tip0 = at.add(0, 12, 0);
        var blade = SpellKit.effectItem(level, tip0.add(0, length, 0), Items.GOLDEN_SWORD, "banish_blade");
        if (blade == null) return;
        SpellKit.span(blade, tip0.add(0, length, 0), tip0, (float) length, spin);
        for (int t = 1; t <= 3; t++) {
            Vec3 tip = at.add(0, 12 - t * 4.2, 0);
            Scheduler.later(t, () -> {
                if (!blade.isRemoved()) SpellKit.span(blade, tip.add(0, length, 0), tip, (float) length, spin);
            });
        }
        Scheduler.later(3, () -> {
            var ring = SpellKit.effectItem(level, at.add(0, .08, 0), Items.GOLDEN_SWORD, "banish_ring");
            if (ring == null) return;
            Quaternionf flat = new Quaternionf().rotationX((float) (-Math.PI / 2));
            SpellKit.poseItem(ring, flat, .5f, .5f, .02f);
            for (int i = 1; i <= 8; i++) {
                float size = .5f + 6.5f * (1 - (1 - i / 8f) * (1 - i / 8f));
                Scheduler.later(i, () -> {
                    if (!ring.isRemoved()) SpellKit.poseItem(ring, flat, size, size, .02f);
                });
            }
            SpellKit.dropLater(ring, 10);
            level.sendParticles(ParticleTypes.END_ROD, at.x, at.y + .3, at.z, 50, 1.5, .1, 1.5, .2);
            sound(level, at, SoundEvents.ANVIL_LAND, .8f, 1.7f);
        });
        // It stands a second, then thins to nothing where it stands.
        Vec3 rest = at.add(0, 12 - 3 * 4.2, 0);
        for (int i = 0; i < 5; i++) {
            float w = (float) length * (1 - (i + 1) / 5f);
            Scheduler.later(24 + i, () -> {
                if (!blade.isRemoved()) SpellKit.span(blade, rest.add(0, length, 0), rest, Math.max(.05f, w), spin);
            });
        }
        SpellKit.dropLater(blade, 30);
    }
}
