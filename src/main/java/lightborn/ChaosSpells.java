package lightborn;

import static lightborn.SpellKit.*;
import static lightborn.SpellKit.chest;
import static lightborn.SpellKit.line;
import static lightborn.SpellKit.sound;
import static lightborn.SpellUpgrades.Stat.*;
import static lightborn.SpellUpgrades.Stat.AREA;
import static lightborn.SpellUpgrades.Stat.COUNT;
import static lightborn.SpellUpgrades.Stat.DURATION;
import static lightborn.SpellUpgrades.Stat.REACH;

import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Hexes: curses, fear and binding laid on monsters. Siphon, Contagion, Chain Link, Doom, Weaken and Fright
 * (Eclipse, Cage and Taunt live in their own classes and are dispatched from here).
 */
public final class ChaosSpells {
    private ChaosSpells() {}

    static boolean perform(ServerLevel level, ServerPlayer p, Spell spell, double dmg) {
        return switch (spell) {
            case SIPHON -> siphon(level, p, dmg, SpellUpgrades.add(spell, COUNT, 3));
            case BONESTORM -> bonestorm(level, p, dmg);
            case CONTAGION -> contagion(level, p, dmg, SpellUpgrades.scaleInt(spell, REACH, SPREAD));
            case SOUL_LINK -> soulLink(level, p);
            case DOOM -> doom(level, p);
            case ENFEEBLE -> enfeeble(level, p);
            case FRIGHT -> fright(level, p);
            case ECLIPSE -> {
                BossTrophies.eclipse(level, p);
                yield true;
            }
            case CAGE -> Cage.cast(p);
            case TAUNT -> Taunt.cast(p);
            case EVENT_HORIZON -> singularity(level, p, dmg);
            case PANDORA_BOX -> PandoraBox.cast(p, dmg);
            case CUPID_ARROW -> CupidArrow.cast(p, dmg);
            default -> throw new IllegalArgumentException(spell + " is not a chaos spell");
        };
    }

    static final int BONE_CHARGE_TICKS = 100;
    private static final int MAX_BONE_SPIKES = 35;
    private static final Map<ServerPlayer, BoneCharge> BONE_CHARGES = new IdentityHashMap<>();

    private static final class BoneCharge {
        final ServerLevel level;
        final int slot;
        final long start;
        final List<Display.ItemDisplay> spikes = new ArrayList<>();

        BoneCharge(ServerPlayer player, int slot) {
            this.level = player.level();
            this.slot = slot;
            this.start = level.getGameTime();
        }

        void clear() {
            spikes.forEach(SpellKit::drop);
        }
    }

    static void startBoneKey(ServerPlayer p, int slot, ItemStack tome) {
        var old = BONE_CHARGES.put(p, new BoneCharge(p, slot));
        if (old != null) old.clear();
        previewBones(p, BONE_CHARGES.get(p), tome, 0);
    }

    static void previewBoneStaff(ServerPlayer p, ItemStack tome, int held) {
        var charge = BONE_CHARGES.get(p);
        if (charge == null || charge.slot != 0 || charge.level != p.level()) {
            if (charge != null) charge.clear();
            charge = new BoneCharge(p, 0);
            BONE_CHARGES.put(p, charge);
        }
        previewBones(p, charge, tome, held);
    }

    static int releaseBoneKey(ServerPlayer p, int slot, int requested) {
        var charge = BONE_CHARGES.get(p);
        if (charge == null || charge.slot != slot || charge.level != p.level()) return 0;
        int held = Math.clamp(charge.level.getGameTime() - charge.start + 2, 0, BONE_CHARGE_TICKS);
        cancelBoneCharge(p, slot);
        return Math.clamp(requested, 0, held);
    }

    static void cancelBoneCharge(ServerPlayer p, int slot) {
        var charge = BONE_CHARGES.get(p);
        if (charge != null && charge.slot == slot) BONE_CHARGES.remove(p).clear();
    }

    private static void tickBoneCharges() {
        for (var it = BONE_CHARGES.entrySet().iterator(); it.hasNext(); ) {
            var entry = it.next();
            var p = entry.getKey();
            var charge = entry.getValue();
            int held = Math.clamp(charge.level.getGameTime() - charge.start, 0, BONE_CHARGE_TICKS + 12);
            if (p.level() != charge.level
                    || !p.isAlive()
                    || p.isRemoved()
                    || !ModItems.isStaff(p.getMainHandItem())
                    || charge.slot == 0 && !p.isUsingItem()
                    || charge.slot != 0 && (!Spellstone.casting(p) || held >= BONE_CHARGE_TICKS + 12)) {
                charge.clear();
                it.remove();
                continue;
            }
            ItemStack tome = charge.slot == 0
                    ? Spellstone.rightClick(p)
                    : Spellstone.tomes(p.getOffhandItem()).get(charge.slot);
            if (TomeItem.spellOf(tome) != Spell.BONESTORM) {
                charge.clear();
                it.remove();
            } else if (charge.slot != 0) previewBones(p, charge, tome, held);
        }
    }

    private static void previewBones(ServerPlayer owner, BoneCharge charge, ItemStack tome, int held) {
        int count = boneCount(held) + (int) SpellUpgrades.total(Spell.BONESTORM, SpellUpgrades.chosen(tome), COUNT);
        while (charge.spikes.size() > count) drop(charge.spikes.removeLast());
        for (int i = 0; i < count; i++) {
            Vec3 at = boneAnchor(owner, i);
            Vec3 dir = boneDirection(owner, at);
            if (i == charge.spikes.size()) {
                charge.spikes.add(boneDisplay(charge.level, at, dir));
                charge.level.sendParticles(
                        new DustParticleOptions(0x8FD4A9, .7f), at.x, at.y, at.z, 7, .15, .12, .12, .04);
                sound(charge.level, at, SoundEvents.SKELETON_STEP, .65f, 1.05f + .025f * i);
            }
            var model = charge.spikes.get(i);
            if (model == null) continue;
            model.setPos(at.x, at.y, at.z);
            orientBone(model, dir, .56f + .12f * Math.min(1, held / (float) BONE_CHARGE_TICKS));
        }
    }

    private static int boneCount(int held) {
        return 1 + (MAX_BONE_SPIKES - 1) * Math.clamp(held, 0, BONE_CHARGE_TICKS) / BONE_CHARGE_TICKS;
    }

    private static Vec3 boneAnchor(ServerPlayer p, int index) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        Vec3 side = Vec3.directionFromRotation(0, p.getYRot() + 90);
        Vec3 up = side.cross(look);
        int row = index / 7, column = index % 7;
        int wing = (column + 1) / 2;
        int rise = (row % 2 == 0 ? 1 : -1) * ((row + 1) / 2);
        double offset = (column % 2 == 0 ? 1 : -1) * wing * .47;
        Vec3 at = eye.add(look.scale(2.7 - wing * .12 - row * .09))
                .add(side.scale(offset))
                .add(up.scale(rise * .39 + wing * .065));
        var hit = p.level().clip(new ClipContext(eye, at, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        Vec3 end = hit.getType() == HitResult.Type.MISS ? at : hit.getLocation();
        for (var target : p.level()
                .getEntitiesOfClass(
                        LivingEntity.class, new AABB(eye, end).inflate(.45), e -> Spells.canHitDirect(p, e))) {
            var contact = target.getBoundingBox().inflate(.35).clip(eye, end);
            if (contact.isPresent()) end = contact.get();
        }
        return end == at ? at : end.subtract(at.subtract(eye).normalize().scale(.17));
    }

    private static Vec3 boneDirection(ServerPlayer p, Vec3 from) {
        return p.getEyePosition().add(p.getLookAngle().scale(7)).subtract(from).normalize();
    }

    static Display.ItemDisplay boneDisplay(ServerLevel level, Vec3 at, Vec3 direction) {
        var model = effectItem(level, at, Items.BONE, "bonestorm_spike");
        if (model != null) orientBone(model, direction, .68f);
        return model;
    }

    private static void orientBone(Display.ItemDisplay model, Vec3 dir, float scale) {
        poseItem(
                model,
                new Quaternionf().rotationTo(0, 0, 1, (float) dir.x, (float) dir.y, (float) dir.z),
                scale,
                scale,
                scale * 1.45f);
    }

    static boolean bonestorm(ServerLevel level, ServerPlayer p, double damage) {
        int count = SpellUpgrades.add(Spell.BONESTORM, COUNT, boneCount(CastContext.heldTicks(Spell.BONESTORM)));
        int life = SpellUpgrades.scaleInt(Spell.BONESTORM, REACH, 16);
        boolean lance = SpellUpgrades.perk(p, Spell.BONESTORM, "Marrow Lance");
        for (int i = 0; i < count; i++) {
            Vec3 at = boneAnchor(p, i);
            Vec3 direction = boneDirection(p, at);
            Spells.shoot(p, Spell.BONESTORM, at, direction.scale(1.45), damage, 0, life).pierce = lance ? 1 : 0;
        }
        sound(level, p.getEyePosition(), SoundEvents.SKELETON_SHOOT, 1.2f, .75f);
        return true;
    }

    static void boneHit(ServerPlayer p, LivingEntity target, double damage) {
        Spells.hit(p, target, damage);
        if (SpellUpgrades.perk(p, Spell.BONESTORM, "Bone Dust"))
            target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 0), p);
        if (SpellUpgrades.perk(p, Spell.BONESTORM, "Bone Shrapnel"))
            for (var other : Perks.nearestMonsters(p, target, target.position(), 3, 2))
                Spells.hit(p, other, damage * .25);
        if (SpellUpgrades.perk(p, Spell.BONESTORM, "Marrow Leech")) p.heal(1);
    }

    static void tick(MinecraftServer server) {
        tickBoneCharges();
        tickTethers();
        tickInfections();
        tickLinks();
        tickEnfeebled();
        tickFright();
        tickDoom();
        tickSingularities();
    }

    static void clear() {
        BONE_CHARGES.values().forEach(BoneCharge::clear);
        BONE_CHARGES.clear();
        TETHERS.forEach(Tether::drop);
        TETHERS.clear();
        INFECTED.clear();
        SWARMS.values().forEach(s -> s.forEach(l -> SpellKit.drop(l.d())));
        SWARMS.clear();
        SWARM_FROM.clear();
        LINKS.forEach(Link::drop);
        LINKS.clear();
        ENFEEBLED.clear();
        AFRAID.clear();
        DOOMED.values().forEach(c -> SpellKit.drop(c.skull));
        DOOMED.clear();
        SINGULARITIES.forEach(Singularity::drop);
        SINGULARITIES.clear();
    }

    /** How many of each effect are running, for the self-test. */
    static int live(String what) {
        return switch (what) {
            case "tethers" -> TETHERS.size();
            case "infected" -> INFECTED.size();
            // Chaos's standing shapes: Contagion's locusts and Siphon's ropes and orbs.
            case "locusts" ->
                SWARMS.values().stream().mapToInt(List::size).sum()
                        + TETHERS.stream()
                                .mapToInt(x -> x.rope == null ? 0 : 1 + x.orbs.size())
                                .sum();
            case "links" -> LINKS.size();
            case "enfeebled" -> ENFEEBLED.size();
            case "afraid" -> AFRAID.size();
            case "doomed" -> DOOMED.size();
            default -> -1;
        };
    }

    /**
     * Before armour: an enfeebled monster deals half (none while disarmed, and Sapping gives you mana back); a
     * Brittle one takes more; a frightened monster with Cowering deals half.
     */
    static float weakenIncoming(LivingEntity target, DamageSource source, float amount) {
        var weak = ENFEEBLED.get(target);
        if (weak != null && weak.brittle() && target.level().getGameTime() < weak.until()) amount *= 1.15f;
        if (source.getEntity() instanceof LivingEntity attacker && attacker != target) {
            if (choked(attacker)) amount *= LINK_CHOKE;
            var f = ENFEEBLED.get(attacker);
            long now = attacker.level().getGameTime();
            if (f != null && now < f.until()) {
                if (now < f.disarmedUntil()) return 0;
                amount *= .5f;
                if (f.sapping() && target == f.owner()) Perks.mana(f.owner(), 5);
            }
            if (attacker instanceof Mob m
                    && AFRAID.containsKey(m)
                    && AFRAID.get(m).cowering()
                    && afraid(m)) amount *= .5f;
        }
        return amount;
    }

    /** Before armour: a doomed creature takes 35% more from everything, and deals 30% less under Weakness. */
    static float doomIncoming(LivingEntity target, DamageSource source, float amount) {
        var doomed = DOOMED.get(target);
        if (doomed != null) amount *= (float) DOOM_HARM;
        if (source.getEntity() instanceof LivingEntity attacker && attacker != target) {
            var c = DOOMED.get(attacker);
            if (c != null && c.curses.contains(Curse.WEAKNESS)) amount *= .7f;
        }
        return amount;
    }

    // ---------------------------------------------------------------- Siphon

    static final double SIPHON_RANGE = 12, SIPHON_BREAK = 18;
    static final int SIPHON_TICKS = 80;
    /** Share of the life drained that flows back to the caster. */
    static final double SIPHON_HEAL = 0.5;

    private static final class Tether {
        final CastContext.Cast cast = CastContext.elemental();
        final ServerPlayer owner;
        final ServerLevel level;
        final LivingEntity target;
        final double dmg;
        int age;
        /** The drain made visible (2026-12-11; it was red dust): a spiralling rope of blood and orbs flowing on it. */
        Display.ItemDisplay rope;

        final List<Display.ItemDisplay> orbs = new ArrayList<>();

        void drop() {
            SpellKit.drop(rope);
            orbs.forEach(SpellKit::drop);
            orbs.clear();
        }

        Tether(ServerPlayer owner, ServerLevel level, LivingEntity target, double dmg) {
            this.owner = owner;
            this.level = level;
            this.target = target;
            this.dmg = dmg;
        }
    }

    static final List<Tether> TETHERS = new ArrayList<>();

    /**
     * Blood-red threads latch onto up to three creatures in sight within 12 blocks (upgraded five), the one you look
     * at first. For 4 s each pulse (every half second) drains them, and half of what it takes heals you. A thread
     * snaps beyond 18 blocks or out of sight.
     */
    static boolean siphon(ServerLevel level, ServerPlayer p, double dmg, int count) {
        List<LivingEntity> picks = new ArrayList<>();
        LivingEntity looked = Spells.lookTarget(p, SIPHON_RANGE);
        if (looked != null) picks.add(looked);
        List<LivingEntity> near = level.getEntitiesOfClass(
                LivingEntity.class,
                p.getBoundingBox().inflate(SIPHON_RANGE),
                e -> e != looked
                        && Spells.canHitDirect(p, e)
                        && e.distanceTo(p) <= SIPHON_RANGE
                        && p.hasLineOfSight(e));
        near.sort(Comparator.comparingDouble(e -> (e instanceof Enemy ? 0 : 1000) + e.distanceToSqr(p)));
        for (LivingEntity e : near) {
            if (picks.size() >= count) break;
            picks.add(e);
        }
        if (picks.isEmpty()) {
            p.sendSystemMessage(
                    Component.literal("Nothing to siphon within 12 blocks").withStyle(ChatFormatting.GRAY), true);
            return false;
        }
        for (LivingEntity e : picks) TETHERS.add(new Tether(p, level, e, dmg));
        sound(level, p.position(), SoundEvents.SOUL_ESCAPE.value(), 2.0f, 0.6f);
        sound(level, p.position(), SoundEvents.EVOKER_CAST_SPELL, 0.8f, 0.5f);
        return true;
    }

    /** The rope runs from the victim toward the caster and stops 2.5 blocks short of the eyes; three orbs flow on it. */
    private static void showDrain(Tether t, Vec3 from, Vec3 eye) {
        Vec3 dir = eye.subtract(from);
        double reach = dir.length() - 2.5;
        if (t.rope == null) {
            t.rope = SpellKit.effectItem(t.level, from, Items.REDSTONE, "siphon_rope");
            for (int i = 0; i < 3; i++) t.orbs.add(SpellKit.effectItem(t.level, from, Items.REDSTONE, "siphon_orb"));
        }
        if (reach < .5) {
            SpellKit.poseItem(t.rope, new Quaternionf(), 0, 0, 0);
            t.orbs.forEach(o -> SpellKit.poseItem(o, new Quaternionf(), 0, 0, 0));
            return;
        }
        Vec3 end = from.add(dir.normalize().scale(reach));
        SpellKit.span(t.rope, from, end, .9f, t.age * .35f);
        for (int i = 0; i < t.orbs.size(); i++) {
            var orb = t.orbs.get(i);
            if (orb == null) continue;
            double k = (t.age * .05 + i / 3.0) % 1;
            Vec3 at = from.lerp(end, k);
            orb.setPos(at.x, at.y, at.z);
            float size = (float) (.35 + .25 * Math.sin(k * Math.PI));
            SpellKit.poseItem(orb, new Quaternionf().rotationXYZ(t.age * .3f, t.age * .2f, 0), size, size, size);
        }
    }

    static void tickTethers() {
        for (Iterator<Tether> it = TETHERS.iterator(); it.hasNext(); ) {
            Tether t = it.next();
            t.age++;
            ServerPlayer p = t.owner;
            LivingEntity e = t.target;
            if (!p.isAlive()
                    || p.level() != t.level
                    || !e.isAlive()
                    || e.isRemoved()
                    || e.level() != t.level
                    || e.distanceTo(p) > SIPHON_BREAK
                    || !p.hasLineOfSight(e)
                    || t.age > SIPHON_TICKS) {
                t.drop();
                it.remove();
                continue;
            }
            ServerLevel level = t.level;
            Vec3 from = chest(e), to = chest(p);
            showDrain(t, from, p.getEyePosition());
            if (t.age % 2 == 0) {
                // Beads run from the victim toward the caster: the thread visibly flows to you.
                double len = from.distanceTo(to);
                int n = Math.max(2, (int) (len * 2));
                double phase = (t.age % 8) / 8.0;
                for (int i = 0; i < n; i++) {
                    double k = (i + phase) / n;
                    Vec3 q = from.lerp(to, k);
                    if (q.distanceToSqr(p.getEyePosition()) < 2.0) continue;
                    level.sendParticles(
                            new DustParticleOptions(i % 3 == 0 ? 0xE0303A : 0x8A0F1F, 0.9f),
                            q.x,
                            q.y,
                            q.z,
                            1,
                            0,
                            0,
                            0,
                            0);
                }
            }
            if (t.age % 10 == 0) {
                float before = e.getHealth();
                Spells.hit(p, e, t.dmg, Spell.SIPHON, t.cast);
                float drained = Math.max(0, before - Math.max(0, e.getHealth()));
                if (drained > 0) {
                    float heal = (float) (drained * SIPHON_HEAL), room = p.getMaxHealth() - p.getHealth();
                    p.heal(heal);
                    // Blood Shield: what the heal could not use becomes a shield, up to 8.
                    if (heal > room && SpellUpgrades.perk(p, Spell.SIPHON, "Blood Shield")) {
                        float shield = Math.min(8, p.getAbsorptionAmount() + heal - Math.max(0, room));
                        p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 200, 1, false, false, true));
                        p.setAbsorptionAmount(shield);
                    }
                }
                level.sendParticles(ParticleTypes.DAMAGE_INDICATOR, from.x, from.y, from.z, 2, 0.2, 0.2, 0.2, 0.05);
                sound(level, from, SoundEvents.SOUL_ESCAPE.value(), 0.6f, 1.4f);
            }
        }
    }

    // ---------------------------------------------------------------- Contagion

    static final double CONTAGION_RANGE = 24, CONTAGION_SPLASH = 2.5;
    static final int SPREAD = 5;
    static final int PLAGUE_TICKS = 160;

    private static final class Infection {
        final CastContext.Cast cast;
        final ServerPlayer owner;
        final double dmg, spread;
        int ticks = PLAGUE_TICKS;

        Infection(ServerPlayer owner, double dmg, double spread) {
            this(owner, dmg, spread, CastContext.elemental());
        }

        Infection(ServerPlayer owner, double dmg, double spread, CastContext.Cast cast) {
            this.cast = cast;
            this.owner = owner;
            this.dmg = dmg;
            this.spread = spread;
        }
    }

    static final Map<LivingEntity, Infection> INFECTED = new IdentityHashMap<>();

    /**
     * A sickly green plague on the creature you look at (24 blocks) and every monster within 2.5 blocks of it: it
     * hurts each second for 8 s. When a sick creature dies, the plague leaps to every monster within 5 blocks
     * (upgraded 8) with a fresh 8 s, so a pack can rot away in a chain. It only ever spreads to monsters.
     */
    static boolean contagion(ServerLevel level, ServerPlayer p, double dmg, double spread) {
        LivingEntity target = Spells.lookTarget(p, CONTAGION_RANGE);
        if (target == null) {
            p.sendSystemMessage(
                    Component.literal("Look at a creature within 24 blocks").withStyle(ChatFormatting.GRAY), true);
            return false;
        }
        SWARM_FROM.put(target, p.getEyePosition().add(p.getLookAngle().scale(2.6)));
        infect(target, p, dmg, spread);
        for (LivingEntity e : level.getEntitiesOfClass(
                LivingEntity.class,
                target.getBoundingBox().inflate(CONTAGION_SPLASH),
                e -> e != target && e instanceof Enemy && Spells.canHitArea(p, e))) {
            infect(e, p, dmg, spread);
        }
        Vec3 at = chest(target);
        line(level, chest(p).add(p.getLookAngle().scale(1.5)), at, new DustParticleOptions(0x6FBF2A, 0.8f), 0.5);
        level.sendParticles(ParticleTypes.SNEEZE, at.x, at.y, at.z, 30, 0.6, 0.6, 0.6, 0.05);
        sound(level, at, SoundEvents.PUFFER_FISH_BLOW_UP, 1.2f, 0.6f);
        sound(level, p.position(), SoundEvents.WITCH_THROW, 1.0f, 0.7f);
        return true;
    }

    private static void infect(LivingEntity e, ServerPlayer owner, double dmg, double spread) {
        Infection old = INFECTED.get(e);
        if (old != null) {
            old.ticks = PLAGUE_TICKS;
            return;
        }
        INFECTED.put(e, new Infection(owner, dmg, spread));
        rot(e, owner);
    }

    /** Rot: a sick creature is weakened while the plague lasts. */
    private static void rot(LivingEntity e, ServerPlayer owner) {
        if (SpellUpgrades.perk(owner, Spell.CONTAGION, "Rot"))
            e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, PLAGUE_TICKS, 1), owner);
    }

    static boolean infected(LivingEntity e) {
        return INFECTED.containsKey(e);
    }

    /**
     * Contagion's swarm (2026-12-11, visuals first; it was green dust before): plague locusts buzz round every sick
     * creature, so you see at a glance who carries the plague, and when it leaps on a death the swarm flies to the
     * new hosts. Six a host, each on its own orbit, half of them circling the other way.
     */
    private record Locust(Display.ItemDisplay d, double phase, double height, double radius, Vec3 from, long born) {}

    private static final Map<LivingEntity, List<Locust>> SWARMS = new IdentityHashMap<>();
    /** Where a new host's swarm flies in from: the caster's hand, or the creature it leapt from. */
    private static final Map<LivingEntity, Vec3> SWARM_FROM = new IdentityHashMap<>();

    static final int SWARM_SIZE = 6, SWARM_FLIGHT = 8;

    private static void tickSwarms() {
        for (var it = SWARMS.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            if (INFECTED.containsKey(en.getKey())) continue;
            en.getValue().forEach(l -> SpellKit.drop(l.d()));
            it.remove();
        }
        for (LivingEntity e : INFECTED.keySet()) {
            if (!(e.level() instanceof ServerLevel level) || !e.isAlive()) continue;
            long now = level.getGameTime();
            List<Locust> swarm = SWARMS.get(e);
            if (swarm == null) {
                Vec3 from = SWARM_FROM.remove(e);
                if (from == null) from = chest(e);
                var rng = level.getRandom();
                swarm = new ArrayList<>();
                for (int i = 0; i < SWARM_SIZE; i++)
                    swarm.add(new Locust(
                            SpellKit.effectItem(level, from, Items.ROTTEN_FLESH, "plague_locust"),
                            i * Math.PI * 2 / SWARM_SIZE + rng.nextDouble() * .5,
                            .25 + rng.nextDouble() * .85,
                            .45 + rng.nextDouble() * .55,
                            from,
                            now));
                SWARMS.put(e, swarm);
            }
            double body = e.getBbWidth() * .5;
            for (Locust l : swarm) {
                if (l.d() == null || l.d().isRemoved()) continue;
                double turn = l.radius() > .72 ? 1 : -1, a = l.phase() + now * .38 * turn;
                double bob = Math.sin(now * 1.7 + l.phase() * 5) * .14;
                double r = body + l.radius();
                Vec3 orbit = e.position().add(Math.cos(a) * r, e.getBbHeight() * l.height() + bob, Math.sin(a) * r);
                double k = Math.min(1, (now - l.born()) / (double) SWARM_FLIGHT);
                Vec3 at = l.from().add(orbit.subtract(l.from()).scale(k));
                l.d().setPos(at.x, at.y, at.z);
                // Face along the orbit (an item display draws its model turned half round: hence the minus signs).
                double dx = -Math.sin(a) * turn, dz = Math.cos(a) * turn;
                SpellKit.poseItem(l.d(), new Quaternionf().rotationY((float) Math.atan2(-dx, -dz)), .75f, .75f, .75f);
            }
        }
    }

    static void tickInfections() {
        tickSwarms();
        for (Iterator<Map.Entry<LivingEntity, Infection>> it =
                        INFECTED.entrySet().iterator();
                it.hasNext(); ) {
            var en = it.next();
            LivingEntity e = en.getKey();
            Infection inf = en.getValue();
            if (!e.isAlive()
                    || e.isRemoved()
                    || inf.owner.isRemoved()
                    || --inf.ticks < 0
                    || !(e.level() instanceof ServerLevel level)) {
                it.remove();
                continue;
            }
            if (inf.ticks % 4 == 0) {
                level.sendParticles(
                        new DustParticleOptions(0x7ACC33, 1.0f),
                        e.getX(),
                        e.getY() + e.getBbHeight() * 0.5,
                        e.getZ(),
                        3,
                        e.getBbWidth() * 0.4,
                        e.getBbHeight() * 0.3,
                        e.getBbWidth() * 0.4,
                        0);
                level.sendParticles(
                        ParticleTypes.SNEEZE,
                        e.getX(),
                        e.getY() + e.getBbHeight() * 0.8,
                        e.getZ(),
                        1,
                        0.2,
                        0.1,
                        0.2,
                        0.01);
            }
            if (inf.ticks % 20 == 0) Spells.hit(inf.owner, e, inf.dmg, Spell.CONTAGION, inf.cast);
        }
    }

    /** A sick creature died: the plague jumps to every monster within reach. */
    static void onDeath(LivingEntity dead) {
        Infection inf = INFECTED.remove(dead);
        if (inf == null || !inf.owner.isAlive() || !(dead.level() instanceof ServerLevel level)) return;
        Vec3 at = chest(dead);
        int caught = 0;
        for (LivingEntity e : level.getEntitiesOfClass(
                LivingEntity.class,
                dead.getBoundingBox().inflate(inf.spread),
                e -> e != dead && e instanceof Enemy && Spells.canHitArea(inf.owner, e) && !INFECTED.containsKey(e))) {
            if (e.distanceTo(dead) > inf.spread) continue;
            INFECTED.put(e, new Infection(inf.owner, inf.dmg, inf.spread, inf.cast));
            SWARM_FROM.put(e, at);
            rot(e, inf.owner);
            line(level, at, chest(e), new DustParticleOptions(0x6FBF2A, 0.7f), 0.5);
            caught++;
        }
        // Pestilence Cloud: for 5 seconds, a sickly cloud where it fell catches every monster that walks in.
        if (SpellUpgrades.perk(inf.owner, Spell.CONTAGION, "Pestilence Cloud")) {
            Vec3 spot = dead.position();
            for (int t = 0; t <= 100; t += 10)
                Scheduler.later(t, () -> {
                    if (!inf.owner.isAlive() || inf.owner.level() != level) return;
                    level.sendParticles(
                            new DustParticleOptions(0x7ACC33, 1.6f), spot.x, spot.y + .6, spot.z, 25, 1.2, .4, 1.2, 0);
                    level.sendParticles(ParticleTypes.SNEEZE, spot.x, spot.y + .5, spot.z, 6, 1, .3, 1, .01);
                    for (LivingEntity e : level.getEntitiesOfClass(
                            LivingEntity.class,
                            new net.minecraft.world.phys.AABB(spot, spot).inflate(2.5, 1.5, 2.5),
                            e -> e instanceof Enemy && Spells.canHitArea(inf.owner, e) && !INFECTED.containsKey(e))) {
                        INFECTED.put(e, new Infection(inf.owner, inf.dmg, inf.spread, inf.cast));
                        rot(e, inf.owner);
                    }
                });
        }
        level.sendParticles(ParticleTypes.SNEEZE, at.x, at.y, at.z, 40, 0.5, 0.5, 0.5, 0.1);
        Bosses.ring(level, dead.position().add(0, 0.2, 0), inf.spread, new DustParticleOptions(0x5AA826, 1.2f), (int)
                (inf.spread * 10));
        sound(level, at, SoundEvents.SLIME_SQUISH, 1.2f, 0.5f);
        if (caught > 0) sound(level, at, SoundEvents.PUFFER_FISH_BLOW_UP, 1.0f, 0.8f);
    }

    // ---------------------------------------------------------------- Chain Link

    /*
     * Owner, 2026-11-29: Soul Link became Chain Link. One monster is chained to the 4 nearest it; the chains drag them
     * in toward it and slow them all, for 8 s. No damage. The enum keeps SOUL_LINK so old tomes still work.
     */
    static final double LINK_REACH = 24, LINK_GATHER = 8, LINK_PULL = .12, LINK_CLOSE = 1.6, LINK_SEGMENT = .7;
    static final int LINK_MORE = 4, LINK_TICKS = 160, LINK_SEGMENTS = 14, LINK_SLOW = 1;
    static final float LINK_WIDTH = .6f;
    /** Choking Chains: the chained deal this share of their harm. */
    static final float LINK_CHOKE = .7f;

    static final class Link {
        final ServerPlayer owner;
        final ServerLevel level;
        final LivingEntity centre;
        /** The monsters chained to the centre (never the centre itself). */
        final Set<LivingEntity> bound = new LinkedHashSet<>();
        /** Each chained monster's chain: item displays of iron chain laid end to end from the centre to it. */
        final Map<LivingEntity, List<Display.ItemDisplay>> chains = new IdentityHashMap<>();

        final double pull;
        final boolean anchor, choke;
        int ticks, age;

        Link(ServerPlayer owner, LivingEntity centre, double pull, int ticks, boolean anchor, boolean choke) {
            this.owner = owner;
            this.level = owner.level();
            this.centre = centre;
            this.pull = pull;
            this.ticks = ticks;
            this.anchor = anchor;
            this.choke = choke;
        }

        void unchain(LivingEntity e) {
            var chain = chains.remove(e);
            if (chain != null) chain.forEach(SpellKit::drop);
        }

        void drop() {
            chains.values().forEach(c -> c.forEach(SpellKit::drop));
            chains.clear();
        }
    }

    static final List<Link> LINKS = new ArrayList<>();

    /** Chains bind the looked-at monster to the ones nearest it; they are dragged in toward it and slowed. */
    static boolean soulLink(ServerLevel level, ServerPlayer p) {
        LivingEntity centre = Spells.lookTarget(p, SpellUpgrades.scale(Spell.SOUL_LINK, REACH, LINK_REACH));
        if (centre == null || !monster(p, centre)) {
            say(p, "Look at a monster to chain its pack");
            return false;
        }
        var link = new Link(
                p,
                centre,
                SpellUpgrades.perk(p, Spell.SOUL_LINK, "Short Leash") ? LINK_PULL * 2 : LINK_PULL,
                SpellUpgrades.scaleInt(Spell.SOUL_LINK, DURATION, LINK_TICKS),
                SpellUpgrades.perk(p, Spell.SOUL_LINK, "Anchor"),
                SpellUpgrades.perk(p, Spell.SOUL_LINK, "Choking Chains"));
        link.bound.addAll(Perks.nearestMonsters(
                p,
                centre,
                centre.position(),
                SpellUpgrades.scale(Spell.SOUL_LINK, AREA, LINK_GATHER),
                SpellUpgrades.add(Spell.SOUL_LINK, COUNT, LINK_MORE)));
        // A monster in an older chain of yours moves to this one, and an older chain round this centre ends.
        for (Iterator<Link> it = LINKS.iterator(); it.hasNext(); ) {
            var old = it.next();
            if (old.owner != p) continue;
            if (old.centre == centre || link.bound.contains(old.centre)) {
                old.drop();
                it.remove();
                continue;
            }
            for (var e : List.copyOf(old.bound))
                if (e == centre || link.bound.contains(e)) {
                    old.bound.remove(e);
                    old.unchain(e);
                }
        }
        LINKS.add(link);
        slow(link);
        drawChains(link, 0);
        sound(level, centre.position(), SoundEvents.CHAIN_PLACE, 1.5f, .6f);
        sound(level, centre.position(), SoundEvents.CHAIN_BREAK, .8f, .5f);
        return true;
    }

    static void tickLinks() {
        for (Iterator<Link> it = LINKS.iterator(); it.hasNext(); ) {
            var l = it.next();
            l.age++;
            for (var e : List.copyOf(l.bound))
                if (!e.isAlive() || e.isRemoved() || e.level() != l.level) {
                    l.bound.remove(e);
                    l.unchain(e);
                }
            if (l.owner.isRemoved() || --l.ticks < 0 || !l.centre.isAlive() || l.centre.isRemoved()) {
                l.drop();
                it.remove();
                continue;
            }
            if (l.age % 10 == 0) slow(l);
            pull(l);
            if (l.age % 2 == 0) drawChains(l, 2);
            if (l.age % 20 == 0) sound(l.level, l.centre.position(), SoundEvents.CHAIN_STEP, .6f, .7f);
        }
    }

    /** Slowness II on the centre and every chained monster (Anchor: the centre is held all but still). */
    private static void slow(Link l) {
        l.centre.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 15, l.anchor ? 6 : LINK_SLOW), l.owner);
        for (var e : l.bound) e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 15, LINK_SLOW), l.owner);
    }

    /** Each chained monster is dragged toward the centre until it is close; bosses and giants will not budge. */
    private static void pull(Link l) {
        Vec3 c = l.centre.position();
        for (var e : l.bound) {
            if (e instanceof Mob m && Cage.mighty(m)) continue;
            Vec3 d = new Vec3(c.x - e.getX(), 0, c.z - e.getZ());
            double dist = d.length();
            if (dist <= LINK_CLOSE) continue;
            e.move(net.minecraft.world.entity.MoverType.SELF, d.scale(Math.min(l.pull, dist - LINK_CLOSE) / dist));
        }
    }

    /** Lays each chain from the centre's chest to the chained monster's, as iron chain links end to end. */
    private static void drawChains(Link l, int interpolate) {
        Vec3 a = chest(l.centre);
        for (var e : l.bound) {
            Vec3 b = chest(e);
            double dist = a.distanceTo(b);
            int n = (int) Math.clamp(Math.ceil(dist / LINK_SEGMENT), 1, LINK_SEGMENTS);
            var chain = l.chains.computeIfAbsent(e, k -> new ArrayList<>());
            while (chain.size() > n) SpellKit.drop(chain.removeLast());
            while (chain.size() < n) {
                var d = EntityTypes.ITEM_DISPLAY.create(l.level, EntitySpawnReason.MOB_SUMMONED);
                if (d == null) break;
                d.setItemStack(new ItemStack(Items.IRON_CHAIN));
                d.setItemTransform(ItemDisplayContext.NONE);
                chain.add(SpellKit.track(l.level, d, a));
            }
            Vec3 dir = dist < 1e-4 ? new Vec3(0, 1, 0) : b.subtract(a).scale(1 / dist);
            float length = (float) (dist / n);
            for (int i = 0; i < chain.size(); i++) {
                var d = chain.get(i);
                Vec3 at = a.lerp(b, (i + .5) / n);
                d.setPos(at.x, at.y, at.z);
                // The chain item stands upright: turn its length onto the line, every other link a quarter turn
                // about it, as real chain links lie.
                var rot = new Quaternionf()
                        .rotationTo(new Vector3f(0, 1, 0), new Vector3f((float) dir.x, (float) dir.y, (float) dir.z))
                        .rotateY(i % 2 == 0 ? 0 : (float) Math.PI / 2);
                d.setTransformation(new Transformation(
                        new Vector3f(), rot, new Vector3f(LINK_WIDTH, length, LINK_WIDTH), new Quaternionf()));
                d.setTransformationInterpolationDelay(0);
                d.setTransformationInterpolationDuration(interpolate);
            }
        }
    }

    /** Whether {@code e} is held in a chain, as the centre or chained to it, for the self-test. */
    static boolean linked(LivingEntity e) {
        for (var l : LINKS) if (l.centre == e || l.bound.contains(e)) return true;
        return false;
    }

    /** How many chain links are drawn, for the self-test. */
    static int chainLinks() {
        int n = 0;
        for (var l : LINKS) for (var c : l.chains.values()) n += c.size();
        return n;
    }

    /** Choking Chains: a monster held in such a chain deals less harm. */
    private static boolean choked(LivingEntity e) {
        for (var l : LINKS) if (l.choke && (l.centre == e || l.bound.contains(e))) return true;
        return false;
    }

    // ---------------------------------------------------------------- Weaken

    static final double ENFEEBLE_REACH = 24;
    static final int ENFEEBLE_TICKS = 200, DISARM_TICKS = 60;

    record Feeble(ServerPlayer owner, long until, long disarmedUntil, boolean sapping, boolean brittle) {}

    static final Map<LivingEntity, Feeble> ENFEEBLED = new IdentityHashMap<>();

    /** The monster looked at deals half its harm and moves slower for a while. */
    static boolean enfeeble(ServerLevel level, ServerPlayer p) {
        LivingEntity target = Spells.lookTarget(p, SpellUpgrades.scale(Spell.ENFEEBLE, REACH, ENFEEBLE_REACH));
        if (target == null || !SpellKit.monster(p, target)) {
            say(p, "Look at a monster to weaken it");
            return false;
        }
        int ticks = SpellUpgrades.scaleInt(Spell.ENFEEBLE, DURATION, ENFEEBLE_TICKS);
        long now = level.getGameTime();
        List<LivingEntity> all = new ArrayList<>(List.of(target));
        if (perk(p, Spell.ENFEEBLE, "Spreading Weakness"))
            all.addAll(Perks.nearestMonsters(p, target, target.position(), 4, 16));
        boolean disarm = perk(p, Spell.ENFEEBLE, "Disarm");
        for (var e : all) {
            ENFEEBLED.put(
                    e,
                    new Feeble(
                            p,
                            now + ticks,
                            disarm ? now + DISARM_TICKS : 0,
                            perk(p, Spell.ENFEEBLE, "Sapping"),
                            perk(p, Spell.ENFEEBLE, "Brittle")));
            e.addEffect(new MobEffectInstance(
                    MobEffects.SLOWNESS, ticks, perk(p, Spell.ENFEEBLE, "Heavy Limbs") ? 1 : 0, false, true, true));
            SpellKit.line(
                    level,
                    p.getEyePosition().add(p.getLookAngle().scale(2.5)),
                    chest(e),
                    new DustParticleOptions(0x6B8F3A, 1f),
                    .4);
            level.sendParticles(ParticleTypes.SMOKE, e.getX(), chest(e).y, e.getZ(), 16, .3, .4, .3, .02);
        }
        sound(level, target.position(), SoundEvents.EVOKER_CAST_SPELL, 1f, .6f);
        return true;
    }

    static void tickEnfeebled() {
        for (Iterator<Map.Entry<LivingEntity, Feeble>> it = ENFEEBLED.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            var e = en.getKey();
            long now = e.level().getGameTime();
            if (e.isRemoved() || !e.isAlive() || now >= en.getValue().until()) {
                it.remove();
                continue;
            }
            if ((now + e.getId()) % 8 == 0 && e.level() instanceof ServerLevel l)
                l.sendParticles(
                        new DustParticleOptions(0x6B8F3A, 1f),
                        e.getX(),
                        e.getY() + e.getBbHeight() + .2,
                        e.getZ(),
                        2,
                        .2,
                        .05,
                        .2,
                        0);
        }
    }

    // ---------------------------------------------------------------- Fright

    static final double FRIGHT_RADIUS = 7;
    // owner, 2026-11-23: was 8
    static final int FRIGHT_TICKS = 60, FLEET_TICKS = 100;
    // and 3 s, was 4

    record Fear(ServerPlayer from, long until, boolean cowering, boolean dread) {}

    static final Map<Mob, Fear> AFRAID = new IdentityHashMap<>();

    /** Every monster near runs from you for a while. Bosses stand. */
    static boolean fright(ServerLevel level, ServerPlayer p) {
        double r = SpellUpgrades.scale(Spell.FRIGHT, AREA, FRIGHT_RADIUS);
        int ticks = SpellUpgrades.scaleInt(Spell.FRIGHT, DURATION, FRIGHT_TICKS);
        int scared = 0;
        boolean blow = perk(p, Spell.FRIGHT, "Scattering Blow");
        for (var e : Perks.nearestMonsters(p, null, p.position(), r, 64)) {
            if (blow) {
                Spells.hit(p, e, Perks.flat(p, 3, Spell.FRIGHT, CastContext.current()), Spell.FRIGHT);
                Vec3 away = e.position().subtract(p.position()).multiply(1, 0, 1);
                away = away.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : away.normalize();
                double keep = 1 - SpellKit.knockResist(e);
                e.setDeltaMovement(away.scale(.8 * keep).add(0, .3 * keep, 0));
                e.needsSync = true;
            }
            if (frighten(p, e, ticks, perk(p, Spell.FRIGHT, "Cowering"), perk(p, Spell.FRIGHT, "Dread"))) {
                scared++;
                if (perk(p, Spell.FRIGHT, "Marked Prey"))
                    e.addEffect(new MobEffectInstance(MobEffects.GLOWING, ticks, 0, false, false, false));
            }
        }
        if (perk(p, Spell.FRIGHT, "Fleet Foot"))
            p.addEffect(new MobEffectInstance(MobEffects.SPEED, FLEET_TICKS, 0, false, false, true));
        Spells.ring(level, p.position().add(0, .2, 0), r * .5, new DustParticleOptions(0x3A2A4A, 1.4f));
        level.sendParticles(ParticleTypes.SCULK_SOUL, p.getX(), p.getY() + 1.2, p.getZ(), 12, .6, .4, .6, .05);
        sound(level, p.position(), SoundEvents.WARDEN_ROAR, .4f, 1.6f);
        if (scared == 0) say(p, "No monster near to frighten");
        return true;
    }

    /** Makes {@code e} run from {@code from} for {@code ticks}; false for bosses, which do not scare. */
    static boolean frighten(ServerPlayer from, LivingEntity e, int ticks, boolean cowering, boolean dread) {
        if (!(e instanceof Mob m) || Cage.mighty(m)) return false;
        AFRAID.put(m, new Fear(from, m.level().getGameTime() + ticks, cowering, dread));
        m.setTarget(null);
        return true;
    }

    static void tickFright() {
        for (Iterator<Map.Entry<Mob, Fear>> it = AFRAID.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            Mob m = en.getKey();
            Fear f = en.getValue();
            long now = m.level().getGameTime();
            if (m.isRemoved() || !m.isAlive() || f.from().isRemoved() || now >= f.until()) {
                if (f.dread() && m.isAlive()) {
                    m.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 0, false, true, true));
                    m.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100, 0, false, true, true));
                }
                it.remove();
                continue;
            }
            m.setTarget(null);
            if ((now + m.getId()) % 10 == 0) {
                Vec3 away = m.position().subtract(f.from().position()).multiply(1, 0, 1);
                away = away.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : away.normalize();
                m.getNavigation().moveTo(m.getX() + away.x * 10, m.getY(), m.getZ() + away.z * 10, 1.4);
                if (m.level() instanceof ServerLevel l)
                    l.sendParticles(
                            ParticleTypes.SMOKE,
                            m.getX(),
                            m.getY() + m.getBbHeight() + .2,
                            m.getZ(),
                            2,
                            .2,
                            .05,
                            .2,
                            0);
            }
        }
    }

    static boolean afraid(LivingEntity e) {
        var f = e instanceof Mob m ? AFRAID.get(m) : null;
        return f != null && e.level().getGameTime() < f.until();
    }

    // ---------------------------------------------------------------- Doom

    /**
     * Doom's curses (owner, 2026-11-23): each upgrade node is one the doomed creature always suffers, and one more is
     * drawn at random from the rest, so a tome with three upgrades in use lays four.
     */
    enum Curse {
        SLOWNESS("Slowness", "It always suffers Slowness II."),
        WEAKNESS("Weakness", "It always deals 30% less harm."),
        GLOWING("Glowing", "It always glows, seen through walls."),
        POISON("Poison", "It always suffers Poison (Wither for the undead)."),
        BURNING("Burning", "It always burns."),
        FROSTBITE("Frostbite", "It always freezes: slowed hard and shaking with cold."),
        BLEEDING("Bleeding", "It always bleeds, 1 harm a second."),
        ROOTED("Rooted", "It always stands rooted, unable to walk."),
        TERROR("Terror", "It always runs from you in terror.");
        final String title, text;

        Curse(String title, String text) {
            this.title = title;
            this.text = text;
        }
    }

    static final double DOOM_REACH = 24, DOOM_HARM = 1.35;
    static final int DOOM_TICKS = 300;
    static final float SKULL_SIZE = .85f;

    static final class Doomed {
        final ServerPlayer owner;
        final Set<Curse> curses;
        final Display.ItemDisplay skull;
        final Vec3 seat;
        int left;

        Doomed(ServerPlayer owner, Set<Curse> curses, Display.ItemDisplay skull, Vec3 seat, int left) {
            this.owner = owner;
            this.curses = curses;
            this.skull = skull;
            this.seat = seat;
            this.left = left;
        }
    }

    static final Map<LivingEntity, Doomed> DOOMED = new IdentityHashMap<>();

    /** The curses a cast lays: the ones its upgrades choose, and one more at random from the rest. */
    static Set<Curse> curses(ServerPlayer p, net.minecraft.util.RandomSource random) {
        Set<Curse> chosen = EnumSet.noneOf(Curse.class);
        for (Curse c : Curse.values()) if (perk(p, Spell.DOOM, c.title)) chosen.add(c);
        List<Curse> rest = new ArrayList<>();
        for (Curse c : Curse.values()) if (!chosen.contains(c)) rest.add(c);
        if (!rest.isEmpty()) chosen.add(rest.get(random.nextInt(rest.size())));
        return chosen;
    }

    /**
     * A skull of doom over the creature you look at (monster or animal): for a while it takes 35% more harm from
     * everything and suffers its curses.
     */
    static boolean doom(ServerLevel level, ServerPlayer p) {
        LivingEntity target = Spells.lookTarget(p, SpellUpgrades.scale(Spell.DOOM, REACH, DOOM_REACH));
        if (target == null) {
            say(p, "Look at a creature to doom it");
            return false;
        }
        int ticks = SpellUpgrades.scaleInt(Spell.DOOM, DURATION, DOOM_TICKS);
        var old = DOOMED.remove(target);
        if (old != null) SpellKit.drop(old.skull);
        Set<Curse> curses = curses(p, level.getRandom());
        var skull = skull(level, target);
        DOOMED.put(
                target,
                skull == null
                        ? new Doomed(p, curses, null, Vec3.ZERO, ticks)
                        : new Doomed(p, curses, skull.getKey(), skull.getValue(), ticks));
        for (Curse curse : curses) lay(p, target, curse, ticks);
        SpellKit.line(level, p.getEyePosition().add(p.getLookAngle().scale(2)), chest(target), ParticleTypes.SOUL, .5);
        level.sendParticles(
                ParticleTypes.SCULK_SOUL, target.getX(), chest(target).y, target.getZ(), 14, .3, .5, .3, .04);
        sound(level, target.position(), SoundEvents.BELL_RESONATE, 1f, .6f);
        sound(level, target.position(), SoundEvents.WITHER_SPAWN, .25f, 1.6f);
        StringBuilder names = new StringBuilder();
        for (Curse curse : curses) names.append(names.isEmpty() ? "" : ", ").append(curse.title);
        say(p, "Doomed: " + names);
        return true;
    }

    /** A wither skull riding the creature, floating over its head. Returns it and its seat, or null. */
    private static Map.Entry<Display.ItemDisplay, Vec3> skull(ServerLevel level, LivingEntity target) {
        var d = EntityTypes.ITEM_DISPLAY.create(level, EntitySpawnReason.MOB_SUMMONED);
        if (d == null) return null;
        d.setItemStack(new ItemStack(Items.WITHER_SKELETON_SKULL));
        d.setItemTransform(ItemDisplayContext.NONE);
        SpellKit.track(level, d, target.position());
        // The skull rides its creature, so the client draws both from one position (it never runs ahead of a
        // creature that is knocked about).
        Vec3 seat = Vec3.ZERO;
        if (d.startRiding(target, true, false)) {
            target.positionRider(d);
            seat = d.position().subtract(target.position());
        }
        placeSkull(d, target, seat, 0, 0);
        return Map.entry(d, seat);
    }

    private static void placeSkull(Display d, LivingEntity target, Vec3 seat, float turn, int interpolate) {
        // A skull item draws low in its box: lifted well clear, it floats over the head.
        float y = (float) (target.getBbHeight() + 1.15 - seat.y);
        d.setTransformation(new Transformation(
                new Vector3f((float) -seat.x, y, (float) -seat.z),
                new Quaternionf().rotateY(turn),
                new Vector3f(SKULL_SIZE),
                new Quaternionf()));
        d.setTransformationInterpolationDelay(0);
        d.setTransformationInterpolationDuration(interpolate);
    }

    private static void lay(ServerPlayer p, LivingEntity e, Curse c, int ticks) {
        switch (c) {
            case SLOWNESS -> e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ticks, 1, false, true, true), p);
            case WEAKNESS -> {} // in incoming(): 30% less harm dealt
            case GLOWING -> e.addEffect(new MobEffectInstance(MobEffects.GLOWING, ticks, 0, false, false, true), p);
            case POISON -> {
                boolean undead = e.getType().builtInRegistryHolder().is(EntityTypeTags.UNDEAD);
                e.addEffect(
                        new MobEffectInstance(
                                undead ? MobEffects.WITHER : MobEffects.POISON, ticks, 0, false, true, true),
                        p);
            }
            case BURNING -> e.igniteForTicks(ticks);
            case FROSTBITE -> Frostbite.bite(e, p, ticks);
            case BLEEDING -> FormSpells.bleed(p, e, ticks, Spell.DOOM, CastContext.current());
            case ROOTED -> Perks.root(e, p, ticks);
            case TERROR -> ChaosSpells.frighten(p, e, ticks, false, false);
        }
    }

    static void tickDoom() {
        for (Iterator<Map.Entry<LivingEntity, Doomed>> it = DOOMED.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            LivingEntity e = en.getKey();
            Doomed c = en.getValue();
            if (e.isRemoved() || !e.isAlive() || --c.left <= 0 || !(e.level() instanceof ServerLevel level)) {
                if (e.level() instanceof ServerLevel level && c.skull != null)
                    level.sendParticles(
                            ParticleTypes.SOUL,
                            c.skull.getX(),
                            e.getY() + e.getBbHeight() + .6,
                            c.skull.getZ(),
                            8,
                            .2,
                            .2,
                            .2,
                            .03);
                SpellKit.drop(c.skull);
                it.remove();
                continue;
            }
            if (c.curses.contains(Curse.BURNING) && e.getRemainingFireTicks() < 20) e.igniteForTicks(c.left);
            // The skull turns slowly over its head; a creature that would not carry it is followed by hand.
            if (c.skull != null && c.left % 4 == 0) placeSkull(c.skull, e, c.seat, c.left * .06f, 4);
            if (c.skull != null && !c.skull.isPassenger()) c.skull.setPos(e.getX(), e.getY(), e.getZ());
            if ((c.left + e.getId()) % 6 == 0)
                level.sendParticles(
                        ParticleTypes.SOUL_FIRE_FLAME,
                        e.getX(),
                        e.getY() + e.getBbHeight() + .45,
                        e.getZ(),
                        1,
                        .12,
                        .05,
                        .12,
                        0);
        }
    }

    static Doomed doomed(LivingEntity e) {
        return DOOMED.get(e);
    }

    /** For the client test: whether some doomed creature carries its skull as a rider. */
    public static boolean skullRiding() {
        return DOOMED.values().stream().anyMatch(d -> d.skull != null && d.skull.isPassenger());
    }

    // ---------------------------------------------------------------- Singularity (Mythic, EVENT_HORIZON)

    private static final List<Singularity> SINGULARITIES = new ArrayList<>();
    private static final DustParticleOptions SING_VOID = new DustParticleOptions(0x6B1C9E, 1.8f);
    private static final DustParticleOptions SING_GOLD = new DustParticleOptions(0xFFE082, 1.6f);

    private static final class Singularity {
        final ServerPlayer owner;
        final ServerLevel level;
        final Vec3 center;
        final CastContext.Cast cast;
        final double dmg, radius;
        final int buildTicks;
        final boolean horizon, harvest, twin;
        final Display.ItemDisplay core, ringA, ringB;
        final Display.ItemDisplay[] shards = new Display.ItemDisplay[8];
        Display.ItemDisplay nova;
        int age;
        boolean exploded;

        Singularity(ServerPlayer owner, Vec3 center, double dmg) {
            this.owner = owner;
            this.level = owner.level();
            this.center = center;
            this.cast = CastContext.current();
            this.dmg = dmg;
            this.radius = SpellUpgrades.scale(Spell.EVENT_HORIZON, AREA, 9.0);
            this.buildTicks = Math.max(20, SpellUpgrades.scaleInt(Spell.EVENT_HORIZON, DURATION, 36));
            this.horizon = SpellUpgrades.perk(owner, Spell.EVENT_HORIZON, "Event Horizon");
            this.harvest = SpellUpgrades.perk(owner, Spell.EVENT_HORIZON, "Void Harvest");
            this.twin = SpellUpgrades.perk(owner, Spell.EVENT_HORIZON, "Twin Fracture");
            this.core = SpellKit.effectItem(level, center, Items.OBSIDIAN, "singularity_core");
            this.ringA = SpellKit.effectItem(level, center, Items.CRYING_OBSIDIAN, "singularity_ring");
            this.ringB = SpellKit.effectItem(level, center, Items.AMETHYST_BLOCK, "singularity_ring");
            if (core != null) SpellKit.poseItem(core, new Quaternionf(), 0, 0, 0);
            if (ringA != null) SpellKit.poseItem(ringA, new Quaternionf(), 0, 0, 0);
            if (ringB != null) SpellKit.poseItem(ringB, new Quaternionf(), 0, 0, 0);
            for (int i = 0; i < shards.length; i++) {
                shards[i] = SpellKit.effectItem(level, center, Items.AMETHYST_SHARD, "singularity_shard");
                if (shards[i] != null) SpellKit.poseItem(shards[i], new Quaternionf(), 0, 0, 0);
            }
        }

        void drop() {
            SpellKit.drop(core);
            SpellKit.drop(ringA);
            SpellKit.drop(ringB);
            SpellKit.drop(nova);
            for (var s : shards) SpellKit.drop(s);
        }
    }

    static boolean singularity(ServerLevel level, ServerPlayer p, double dmg) {
        double reach = SpellUpgrades.scale(Spell.EVENT_HORIZON, REACH, 28.0);
        Vec3 hit = SpellKit.groundAim(p, reach);
        if (hit == null) hit = SpellKit.aim(level, p, reach);
        Vec3 floor = SpellKit.floor(level, hit, 12);
        Vec3 corePos = floor.add(0, 2.7, 0);
        if (corePos.distanceToSqr(p.getEyePosition()) < 3.2 * 3.2) {
            corePos = p.getEyePosition()
                    .add(p.getLookAngle().multiply(1, 0, 1).normalize().scale(4.5));
        }
        SINGULARITIES.add(new Singularity(p, corePos, dmg));
        SpellKit.sound(level, corePos, SoundEvents.BEACON_ACTIVATE, 1.8f, .55f);
        SpellKit.sound(level, corePos, SoundEvents.WARDEN_HEARTBEAT, 1.6f, .7f);
        SpellKit.atFeet(p, SING_VOID, ParticleTypes.END_ROD, 10);
        return true;
    }

    static void tickSingularities() {
        for (Iterator<Singularity> it = SINGULARITIES.iterator(); it.hasNext(); ) {
            Singularity s = it.next();
            s.age++;
            if (s.level.players().isEmpty() && !s.owner.isAlive()) {
                s.drop();
                it.remove();
                continue;
            }
            if (!s.exploded) {
                float p = Math.min(1f, s.age / (float) s.buildTicks);
                boolean vacuum = s.age >= s.buildTicks - 4;
                float ringScale = vacuum
                        ? Math.max(.2f, (s.buildTicks - s.age) / 4f * 7.5f)
                        : (float) (Math.min(1f, p * 2.4f) * (7.2 - p * 1.4));
                float coreScale = vacuum ? .35f + (s.buildTicks - s.age) * .12f : 1.0f + p * 1.35f;
                float spin = s.age * (.16f + p * .35f);
                if (s.core != null)
                    SpellKit.poseItem(
                            s.core,
                            new Quaternionf().rotationY(spin * .8f).rotationX(spin * .4f),
                            coreScale,
                            coreScale,
                            coreScale);
                float tilt = vacuum ? (s.buildTicks - s.age) / 4f * .5f : .52f;
                if (s.ringA != null) {
                    var qA = new Quaternionf().rotationXYZ((float) Math.PI / 2 + tilt, spin, .28f);
                    SpellKit.poseItem(s.ringA, qA, ringScale, ringScale, 1f);
                }
                if (s.ringB != null) {
                    var qB = new Quaternionf().rotationXYZ((float) Math.PI / 2 - tilt, -spin * 1.2f, -.32f);
                    SpellKit.poseItem(s.ringB, qB, ringScale * 1.25f, ringScale * 1.25f, 1f);
                }
                for (int i = 0; i < s.shards.length; i++) {
                    var sh = s.shards[i];
                    if (sh == null) continue;
                    double a = i * (Math.PI * 2 / s.shards.length) + spin * 1.1;
                    double r = vacuum ? .7 : (s.radius * .65 * (1 - p * .68));
                    double yOff = Math.sin(a * 2 + s.age * .2) * (vacuum ? .1 : 1.3);
                    sh.setPos(s.center.x + Math.cos(a) * r, s.center.y + yOff, s.center.z + Math.sin(a) * r);
                    SpellKit.poseItem(
                            sh, new Quaternionf().rotationXYZ(spin * .6f + i, (float) -a, .45f), .85f, 1.15f, .85f);
                }
                // Pull & crush nearby monsters toward the suspended black star.
                var box = new AABB(s.center, s.center).inflate(s.radius);
                for (LivingEntity e :
                        s.level.getEntitiesOfClass(LivingEntity.class, box, e -> Spells.canHitArea(s.owner, e))) {
                    double d = e.position().distanceTo(s.center);
                    if (d > s.radius) continue;
                    if (!SpellKit.mighty(e)) {
                        Vec3 in = s.center.subtract(e.position());
                        double keep = 1 - SpellKit.knockResist(e);
                        double pull = (.12 + p * .14) * keep;
                        e.setDeltaMovement(e.getDeltaMovement()
                                .scale(.78)
                                .add(in.normalize().scale(pull)));
                        e.needsSync = true;
                    }
                    if (s.age % 10 == 0) {
                        Spells.hit(s.owner, e, s.dmg * .18, Spell.EVENT_HORIZON, s.cast);
                    }
                }
                if (s.age % 2 == 0) {
                    s.level.sendParticles(
                            ParticleTypes.REVERSE_PORTAL,
                            true,
                            true,
                            s.center.x,
                            s.center.y,
                            s.center.z,
                            10,
                            s.radius * .45,
                            1.2,
                            s.radius * .45,
                            .1);
                    s.level.sendParticles(
                            ParticleTypes.END_ROD,
                            true,
                            true,
                            s.center.x,
                            s.center.y,
                            s.center.z,
                            4,
                            1.2,
                            1.0,
                            1.2,
                            .04);
                    s.level.sendParticles(
                            SING_VOID, s.center.x, s.center.y, s.center.z, 6, s.radius * .35, .8, s.radius * .35, 0);
                }
                if (s.age == s.buildTicks - 4) {
                    SpellKit.sound(s.level, s.center, SoundEvents.BEACON_DEACTIVATE, 1.8f, .4f);
                }
                if (s.age >= s.buildTicks) {
                    detonateSingularity(s, s.dmg, true);
                    s.exploded = true;
                }
            } else {
                int after = s.age - s.buildTicks;
                if (s.nova != null) {
                    float f = Math.min(1f, after / 8f);
                    float scale = 1.2f + f * (float) (s.radius * 1.45);
                    SpellKit.poseItem(
                            s.nova,
                            new Quaternionf().rotationX((float) Math.PI / 2).rotateZ(after * .15f),
                            scale,
                            scale,
                            1f);
                    if (after == 9) {
                        SpellKit.drop(s.nova);
                        s.nova = null;
                    }
                }
                if (s.core != null) {
                    float shrink = Math.max(0f, 1f - after / 10f) * 1.4f;
                    SpellKit.poseItem(s.core, new Quaternionf().rotationY(after * .4f), shrink, shrink, shrink);
                    if (after >= 10) SpellKit.drop(s.core);
                }
                // Fling the 8 shards outward in the aftermath.
                for (int i = 0; i < s.shards.length; i++) {
                    var sh = s.shards[i];
                    if (sh == null) continue;
                    double a = i * (Math.PI * 2 / s.shards.length);
                    double r = 1.2 + after * .58;
                    float sc = Math.max(0f, 1f - after / 18f) * .95f;
                    sh.setPos(
                            s.center.x + Math.cos(a) * r,
                            s.center.y + Math.sin(after * .25) * .6,
                            s.center.z + Math.sin(a) * r);
                    SpellKit.poseItem(
                            sh, new Quaternionf().rotationXYZ(after * .35f, (float) a, after * .2f), sc, sc * 1.3f, sc);
                }
                if (after % 3 == 0 && after <= 18) {
                    s.level.sendParticles(
                            ParticleTypes.SOUL_FIRE_FLAME,
                            true,
                            true,
                            s.center.x,
                            s.center.y,
                            s.center.z,
                            10,
                            .8,
                            2.2,
                            .8,
                            .05);
                    s.level.sendParticles(SING_GOLD, s.center.x, s.center.y, s.center.z, 6, 1.2, 1.5, 1.2, 0);
                }
                if (after == 40 && s.twin) {
                    detonateSingularity(s, s.dmg * .5, false);
                }
                int maxAfter = s.twin ? 52 : 20;
                if (after >= maxAfter) {
                    s.drop();
                    it.remove();
                }
            }
        }
    }

    private static void detonateSingularity(Singularity s, double burstDmg, boolean primary) {
        SpellKit.drop(s.ringA);
        SpellKit.drop(s.ringB);
        SpellKit.drop(s.nova);
        s.nova = SpellKit.effectItem(s.level, s.center, Items.AMETHYST_BLOCK, "singularity_nova");
        if (s.nova != null) SpellKit.poseItem(s.nova, new Quaternionf().rotationX((float) Math.PI / 2), 1.5f, 1.5f, 1f);
        SpellKit.sound(s.level, s.center, SoundEvents.WARDEN_SONIC_BOOM, 2.2f, .72f);
        SpellKit.sound(s.level, s.center, SoundEvents.GENERIC_EXPLODE.value(), 1.8f, .65f);
        SpellKit.sound(s.level, s.center, SoundEvents.LIGHTNING_BOLT_THUNDER, 1.5f, .85f);
        s.level.sendParticles(
                ParticleTypes.EXPLOSION_EMITTER, true, true, s.center.x, s.center.y, s.center.z, 2, .4, .4, .4, 0);
        s.level.sendParticles(
                ParticleTypes.END_ROD,
                true,
                true,
                s.center.x,
                s.center.y,
                s.center.z,
                65,
                s.radius * .35,
                1.2,
                s.radius * .35,
                .22);
        s.level.sendParticles(
                ParticleTypes.REVERSE_PORTAL,
                true,
                true,
                s.center.x,
                s.center.y,
                s.center.z,
                80,
                s.radius * .4,
                1.5,
                s.radius * .4,
                .35);
        int hitCount = 0;
        var box = new AABB(s.center, s.center).inflate(s.radius);
        for (LivingEntity e : s.level.getEntitiesOfClass(LivingEntity.class, box, e -> Spells.canHitArea(s.owner, e))) {
            double d = e.position().distanceTo(s.center);
            if (d > s.radius) continue;
            double mult = (s.horizon && d <= 3.5) ? 1.4 : 1.0;
            Spells.hit(s.owner, e, burstDmg * mult, Spell.EVENT_HORIZON, s.cast);
            e.addEffect(new MobEffectInstance(MobEffects.WITHER, 80, 1, false, true, true), s.owner);
            e.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0, false, true, true), s.owner);
            SpellKit.throwFrom(e, s.center, 1.15, .52);
            hitCount++;
        }
        if (primary && s.harvest && hitCount > 0 && s.owner.isAlive()) {
            Progression.setMana(
                    s.owner, (float) Math.min(Progression.maxMana(s.owner), Progression.mana(s.owner) + hitCount * 4));
            s.owner.heal(hitCount);
        }
    }
}
