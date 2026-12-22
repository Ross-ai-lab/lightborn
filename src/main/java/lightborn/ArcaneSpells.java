package lightborn;

import static lightborn.SpellKit.*;
import static lightborn.SpellKit.aimPoint;
import static lightborn.SpellKit.centred;
import static lightborn.SpellKit.chest;
import static lightborn.SpellKit.drop;
import static lightborn.SpellKit.knockResist;
import static lightborn.SpellKit.line;
import static lightborn.SpellKit.sound;
import static lightborn.SpellKit.track;
import static lightborn.SpellUpgrades.Stat.*;
import static lightborn.SpellUpgrades.Stat.AREA;
import static lightborn.SpellUpgrades.Stat.COUNT;
import static lightborn.SpellUpgrades.Stat.DURATION;
import static lightborn.SpellUpgrades.Stat.REACH;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Arcane spells: pure spellcraft that bends force, time and casting itself. Arcane Bolt, Gravity Well, Trap,
 * Mirror Ward, Rewind, Twincast, Freedom, Time Stop, Astral Sigil and Runic Orbit.
 */
public final class ArcaneSpells {
    private ArcaneSpells() {}

    static boolean perform(ServerLevel level, ServerPlayer p, Spell spell, double dmg) {
        return switch (spell) {
            case ARCANE_BOLT -> arcaneBolt(level, p, spell, dmg);
            case GRAVITY_WELL -> gravityWell(level, p, dmg, SpellUpgrades.scaleInt(spell, DURATION, WELL_TICKS));
            case RUNE_SNARE -> runeSnare(level, p, dmg);
            case MIRROR_WARD -> {
                int ticks = SpellUpgrades.scaleInt(spell, DURATION, WARD_TICKS);
                yield mirrorWard(level, p, dmg, ticks) && mirrorWardBranches(p, spell, ticks);
            }
            case REWIND -> rewind(level, p);
            case TWINCAST -> twincast(level, p);
            case WELLSPRING -> freedom(level, p);
            case TIME_STOP -> timeStop(level, p);
            case RUNIC_ORBIT -> runicOrbit(level, p, dmg);
            case ASTRAL_SIGIL -> astralSigil(level, p, dmg);
            default -> throw new IllegalArgumentException(spell + " is not an arcane spell");
        };
    }

    static void tick(MinecraftServer server) {
        ArcaneSpells.server = server;
        tickWards();
        tickWells();
        tickRunes();
        tickMarks();
        tickTwins();
        tickFreedom();
        tickHeld();
        tickSigils();
        tickOrbits();
    }

    static void clear() {
        WARDS.clear();
        WELLS.clear();
        RUNES.clear();
        MARKS.clear();
        TWINS.clear();
        ECHOES.clear();
        FREEDOMS.clear();
        new ArrayList<>(HELD.keySet()).forEach(ArcaneSpells::release);
        HELD.clear();
        SIGILS.forEach(Sigil::drop);
        SIGILS.clear();
        ORBITS.forEach(Orbit::drop);
        ORBITS.clear();
    }

    /** How many of each effect are running, for the self-test. */
    static int live(String what) {
        return switch (what) {
            case "wards" -> WARDS.size();
            case "wells" -> WELLS.size();
            case "runes" -> RUNES.size();
            case "marks" -> MARKS.size();
            case "twins" -> TWINS.size();
            case "freedoms" -> FREEDOMS.size();
            case "held" -> HELD.size();
            case "orbits" -> ORBITS.size();
            default -> -1;
        };
    }

    // ---------------------------------------------------------------- Arcane Bolt

    static boolean arcaneBolt(ServerLevel level, ServerPlayer p, Spell spell, double dmg) {
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        Spells.sound(level, p, SoundEvents.AMETHYST_BLOCK_CHIME, 1.2f, 1.6f);
        Spells.sound(level, p, SoundEvents.ILLUSIONER_CAST_SPELL, 0.5f, 1.8f);
        int reach = SpellUpgrades.scaleInt(spell, REACH, 20);
        int pierce = SpellUpgrades.add(spell, COUNT, TomeAwakening.awake(p, spell) ? 3 : 0);
        fireArcaneBolt(p, spell, dmg, eye, look, reach, pierce);
        if (SpellUpgrades.perk(p, spell, "Arcane Echo") && sixthArcaneCast()) {
            float spread = 4 * net.minecraft.util.Mth.DEG_TO_RAD;
            fireArcaneBolt(p, spell, dmg, eye, look.yRot(-spread), reach, pierce);
            fireArcaneBolt(p, spell, dmg, eye, look.yRot(spread), reach, pierce);
            Spells.sound(level, p, SoundEvents.AMETHYST_BLOCK_CHIME, .9f, 1.9f);
        }
        return true;
    }

    // Arcane Bolt is a basic spell, so its look stays small (owner, 2026-12-13: the crystal dart and the rune circle
    // were too big a show for its damage): the violet trail in flight and a small sparkle where it strikes.

    private static boolean sixthArcaneCast() {
        var cast = CastContext.current();
        if (cast == null || cast.replay() || cast.tome().isEmpty()) return false;
        var tome = cast.tome();
        var data =
                tome.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        int next = (Math.floorMod(data.getIntOr("arcane_echo_casts", 0), 6) + 1) % 6;
        CustomData.update(DataComponents.CUSTOM_DATA, tome, tag -> tag.putInt("arcane_echo_casts", next));
        return next == 0;
    }

    private static void fireArcaneBolt(
            ServerPlayer player, Spell spell, double damage, Vec3 eye, Vec3 look, int reach, int pierce) {
        var bolt = new Spells.Projectile(player, spell, eye.add(look.scale(.5)), look.scale(2.2), damage, 0, reach);
        bolt.pierce = pierce;
        Spells.PROJECTILES.add(bolt);
    }

    /** Mirror Ward's tier II branches, acting once as it is cast (owner, 2026-11-23: one aspect per upgrade tree). */
    private static boolean mirrorWardBranches(ServerPlayer p, Spell spell, int ticks) {
        if (SpellUpgrades.perk(p, spell, "Glass Skin"))
            p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, ticks, 0, false, false, true));
        if (SpellUpgrades.perk(p, spell, "Mirror Mend")) p.heal(4);
        return true;
    }

    /** Time Stop's Stored Blows: what a held monster takes is counted, to land again when time runs on. */
    static void storeBlow(LivingEntity entity, float taken) {
        var h = HELD.get(entity);
        if (h != null && h.stored && !releasing) h.harm += taken;
    }

    /** A creature saved while Time Stop held it wakes when it loads again. */
    static void wakeHeld(Entity e) {
        if (e.entityTags().contains(HELD_TAG) && !HELD.containsKey(e)) {
            e.removeTag(HELD_TAG);
            e.setNoGravity(false);
            if (e instanceof Mob m) m.setNoAi(false);
        }
    }

    /** Before armour: Fierce Tempest raises your spells; Free Fall spares you falls. */
    static float freedomIncoming(LivingEntity target, DamageSource source, float amount) {
        if (source.getEntity() instanceof ServerPlayer by && source.getEntity() != target) {
            var w = freedomOf(by);
            if (w != null && w.fierce && source.is(DamageTypes.INDIRECT_MAGIC)) amount *= 1.25f;
        }
        if (target instanceof ServerPlayer p && source.is(DamageTypes.FALL)) {
            var w = freedomOf(p);
            if (w != null && w.softFall) return 0;
        }
        return amount;
    }

    // ---------------------------------------------------------------- Mirror Ward

    static final int WARD_TICKS = 160;
    /** Share of a creature's hit the ward stops, and how much of the hit (before the ward) flies back. */
    static final double WARD_SOAK = 0.5, WARD_REFLECT = 1.5;

    private static final class Ward {
        final CastContext.Cast cast = CastContext.elemental();
        int ticks;
        final double power;

        Ward(int ticks, double power) {
            this.ticks = ticks;
            this.power = power;
        }
    }

    /** Keyed by the player object itself: a respawn or logout makes a new one, and the old ward lapses with it. */
    static final Map<ServerPlayer, Ward> WARDS = new IdentityHashMap<>();

    /**
     * A shell of living glass for 8 s (upgraded 12): hits from creatures (blows, arrows, blasts) do half damage, and
     * the one who struck takes one and a half times the full hit back, plus the spell's power, as spell damage.
     */
    static boolean mirrorWard(ServerLevel level, ServerPlayer p, double power, int ticks) {
        WARDS.put(p, new Ward(ticks, power));
        if (SpellUpgrades.perk(p, Spell.MIRROR_WARD, "Glass Haste"))
            p.addEffect(new MobEffectInstance(MobEffects.SPEED, ticks, 0, false, false, true));
        Vec3 c = chest(p);
        level.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 40, 0.6, 0.8, 0.6, 0.08);
        Bosses.ring(level, p.position().add(0, 0.1, 0), 1.2, new DustParticleOptions(0xDDF6FF, 1.2f), 24);
        sound(level, c, SoundEvents.BEACON_ACTIVATE, 1.0f, 1.8f);
        sound(level, c, SoundEvents.AMETHYST_BLOCK_CHIME, 1.5f, 1.2f);
        return true;
    }

    static boolean warded(Player p) {
        return p instanceof ServerPlayer sp && WARDS.containsKey(sp);
    }

    /** Called for every hit before armour: a warded player takes half from a creature's hit. */
    static float wardSoak(LivingEntity target, DamageSource source, float amount) {
        if (!(target instanceof ServerPlayer p)
                || !(source.getEntity() instanceof LivingEntity)
                || source.getEntity() == p) return amount;
        return WARDS.containsKey(p) ? (float) (amount * (1 - WARD_SOAK)) : amount;
    }

    /**
     * After a hit landed on a warded player: it flies back at whoever struck. Judged on the hit itself (after the
     * ward's half), not on what got through armour and absorption, so a hit a Stoneskin shield soaks still reflects.
     */
    static void afterDamage(LivingEntity target, DamageSource source, float hit, boolean blocked) {
        if (hit <= 0 || blocked || !(target instanceof ServerPlayer p)) return;
        Ward w = WARDS.get(p);
        if (w == null || !(source.getEntity() instanceof LivingEntity attacker) || attacker == p || !attacker.isAlive())
            return;
        if (!Spells.canHitDirect(p, attacker)) return;
        double full = hit / (1 - WARD_SOAK);
        double reflected = full * WARD_REFLECT * CastContext.staffDamage(w.cast, Spell.MIRROR_WARD);
        Spells.hit(p, attacker, reflected + w.power, Spell.MIRROR_WARD, w.cast);
        ServerLevel level = p.level();
        line(level, chest(p), chest(attacker), ParticleTypes.END_ROD, 0.6);
        Vec3 at = chest(attacker);
        level.sendParticles(ParticleTypes.ENCHANTED_HIT, at.x, at.y, at.z, 16, 0.3, 0.3, 0.3, 0.3);
        sound(level, chest(p), SoundEvents.SHIELD_BLOCK.value(), 1.0f, 1.4f);
        sound(level, at, SoundEvents.AMETHYST_CLUSTER_BREAK, 1.0f, 1.6f);
    }

    static void tickWards() {
        for (Iterator<Map.Entry<ServerPlayer, Ward>> it = WARDS.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            ServerPlayer p = en.getKey();
            Ward w = en.getValue();
            if (p.isRemoved() || !p.isAlive() || --w.ticks <= 0) {
                // Shard Burst: the glass flies outward as the ward ends.
                if (!p.isRemoved() && p.isAlive() && SpellUpgrades.perk(p, Spell.MIRROR_WARD, "Shard Burst"))
                    Spells.withSpell(
                            Spell.MIRROR_WARD, () -> Perks.burst(p, chest(p), 5, w.power * 2, ParticleTypes.END_ROD));
                if (!p.isRemoved() && p.isAlive())
                    p.level()
                            .playSound(
                                    null,
                                    p.getX(),
                                    p.getY(),
                                    p.getZ(),
                                    SoundEvents.GLASS_BREAK,
                                    SoundSource.PLAYERS,
                                    0.6f,
                                    1.6f);
                it.remove();
                continue;
            }
            // A slow shimmer of motes on a shell around the body; it flickers in the last two seconds.
            if (w.ticks % 3 == 0 && (w.ticks > 40 || (w.ticks / 4) % 2 == 0)) {
                ServerLevel level = p.level();
                var r = level.getRandom();
                for (int i = 0; i < 2; i++) {
                    double a = r.nextDouble() * Math.PI * 2, y = r.nextDouble() * 2 - 1;
                    double rr = Math.sqrt(1 - y * y);
                    level.sendParticles(
                            ParticleTypes.END_ROD,
                            p.getX() + Math.cos(a) * rr * 0.9,
                            p.getY() + 1 + y * 1.1,
                            p.getZ() + Math.sin(a) * rr * 0.9,
                            1,
                            0,
                            0,
                            0,
                            0);
                }
            }
        }
    }

    // ---------------------------------------------------------------- Gravity Well

    static final int WELL_TICKS = 60;
    static final double WELL_RANGE = 40, WELL_PULL = 8.75, WELL_BURST = 5;
    /** Each half second inside the well costs this share of the spell's damage; the collapse costs the whole. */
    static final double WELL_TICK_SHARE = 0.3;

    private static final class Well {
        final CastContext.Cast cast = CastContext.elemental();
        final ServerPlayer owner;
        final ServerLevel level;
        Vec3 c;
        final double dmg;
        final int life;
        final boolean nova, drift;
        int age;
        Display.BlockDisplay core;

        Well(ServerPlayer owner, ServerLevel level, Vec3 c, double dmg, int life) {
            this.owner = owner;
            this.level = level;
            this.c = c;
            this.dmg = dmg;
            this.life = life;
            this.nova = SpellUpgrades.perk(owner, Spell.GRAVITY_WELL, "Supernova");
            this.drift = SpellUpgrades.perk(owner, Spell.GRAVITY_WELL, "Drifting Well");
        }
    }

    static final List<Well> WELLS = new ArrayList<>();

    /**
     * A collapsing star at the aimed point (40 blocks): for 3 s (upgraded 5) it drags creatures within 8.75 blocks
     * into its heart, biting each half second, then implodes, hurling them skyward. Heavy monsters resist the pull.
     */
    static boolean gravityWell(ServerLevel level, ServerPlayer p, double dmg, int life) {
        Vec3 aim = aimPoint(p, WELL_RANGE);
        if (aim == null) {
            p.sendSystemMessage(
                    Component.literal("Too far: aim at the ground within 40 blocks")
                            .withStyle(ChatFormatting.GRAY),
                    true);
            return false;
        }
        Vec3 c = aim.add(0, 1.2, 0);
        Well w = new Well(p, level, c, dmg, life);
        Display.BlockDisplay core = EntityTypes.BLOCK_DISPLAY.create(level, EntitySpawnReason.COMMAND);
        if (core != null) {
            core.setBlockState(Blocks.CRYING_OBSIDIAN.defaultBlockState());
            core.setViewRange(4f);
            w.core = track(level, core, c);
            centred(core, 0.3f, new Quaternionf(), 0);
        }
        WELLS.add(w);
        StoryGlow.near(level, c, 15, 6);
        sound(level, c, SoundEvents.WARDEN_SONIC_CHARGE, 2.0f, 1.3f);
        sound(level, p.position(), SoundEvents.EVOKER_CAST_SPELL, 1.0f, 0.6f);
        return true;
    }

    static void tickWells() {
        for (Iterator<Well> it = WELLS.iterator(); it.hasNext(); ) {
            Well w = it.next();
            w.age++;
            ServerLevel level = w.level;
            if (w.owner.isRemoved() || w.owner.level() != level) {
                drop(w.core);
                it.remove();
                continue;
            }
            // Drifting Well: it creeps toward the nearest monster within 10 blocks.
            if (w.drift) {
                var near = Perks.nearestMonsters(w.owner, null, w.c, 10, 1);
                if (!near.isEmpty()) {
                    Vec3 to = chest(near.getFirst()).subtract(w.c);
                    if (to.lengthSqr() > 1) w.c = w.c.add(to.normalize().scale(.08));
                    if (w.core != null && !w.core.isRemoved()) w.core.setPos(w.c.x, w.c.y, w.c.z);
                }
            }
            Vec3 c = w.c;
            if (w.age % 3 == 0 && w.age < w.life) StoryGlow.near(level, c, 15, 6);
            // The core swells and tumbles while the well lives.
            if (w.core != null && !w.core.isRemoved()) {
                float t = Math.min(1f, w.age / (float) w.life);
                Quaternionf rot = new Quaternionf().rotateAxis(w.age * 0.4f, new Vector3f(0.3f, 1f, 0.5f).normalize());
                centred(w.core, 0.4f + 0.6f * t, rot, 1);
            }
            // A spiral of reversed portal motes falling inward, and ink at the heart.
            for (int k = 0; k < 4; k++) {
                double a = w.age * 0.45 + k * Math.PI / 2;
                double r = WELL_PULL * (1 - ((w.age * 0.06 + k * 0.25) % 1.0));
                level.sendParticles(
                        ParticleTypes.REVERSE_PORTAL,
                        true,
                        true,
                        c.x + Math.cos(a) * r,
                        c.y - 0.6 + (k % 2) * 0.5,
                        c.z + Math.sin(a) * r,
                        2,
                        0.1,
                        0.1,
                        0.1,
                        0);
            }
            level.sendParticles(ParticleTypes.PORTAL, c.x, c.y, c.z, 6, 0.3, 0.3, 0.3, 1.2);
            if (w.age % 3 == 0) level.sendParticles(ParticleTypes.SQUID_INK, c.x, c.y, c.z, 2, 0.15, 0.15, 0.15, 0.01);
            if (w.age % 20 == 0) sound(level, c, SoundEvents.PORTAL_AMBIENT, 0.8f, 1.8f);
            boolean bite = w.age % 10 == 0;
            for (LivingEntity e : level.getEntitiesOfClass(
                    LivingEntity.class, new AABB(c, c).inflate(WELL_PULL), e -> Spells.canHitArea(w.owner, e))) {
                Vec3 to = c.subtract(chest(e));
                double d = to.length();
                if (d > WELL_PULL) continue;
                if (d > 0.7) {
                    double pull = 0.2 * (1 - knockResist(e));
                    e.setDeltaMovement(
                            e.getDeltaMovement().scale(0.5).add(to.normalize().scale(pull)));
                    e.resetFallDistance();
                }
                if (bite) Spells.hit(w.owner, e, w.dmg * WELL_TICK_SHARE, Spell.GRAVITY_WELL, w.cast);
            }
            if (w.age >= w.life) {
                drop(w.core);
                it.remove();
                collapse(w);
            }
        }
    }

    private static void collapse(Well w) {
        ServerLevel level = w.level;
        Vec3 c = w.c;
        level.sendParticles(ParticleTypes.SONIC_BOOM, true, true, c.x, c.y, c.z, 1, 0, 0, 0, 0);
        level.sendParticles(ParticleTypes.EXPLOSION, c.x, c.y, c.z, 4, 1.0, 0.6, 1.0, 0);
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, true, true, c.x, c.y, c.z, 120, 0.4, 0.4, 0.4, 0.6);
        double burst = w.nova ? WELL_BURST * 2 : WELL_BURST;
        Bosses.ring(level, c.subtract(0, 1.1, 0), burst, new DustParticleOptions(0x5B1E8C, 1.4f), 48);
        if (w.nova) {
            Bosses.ring(level, c.subtract(0, 1.1, 0), burst, ParticleTypes.FLAME, 64);
            level.sendParticles(ParticleTypes.FLAME, true, true, c.x, c.y, c.z, 80, burst / 3, .5, burst / 3, .1);
        }
        sound(level, c, SoundEvents.WARDEN_SONIC_BOOM, 2.0f, 1.2f);
        Spells.withSpell(
                Spell.GRAVITY_WELL,
                () -> Spells.areaHit(w.owner, c, burst, w.dmg, e -> {
                    e.setDeltaMovement(
                            e.getDeltaMovement().multiply(0.2, 0, 0.2).add(0, 0.95 * (1 - knockResist(e)), 0));
                    if (w.nova) e.igniteForSeconds(5);
                }));
    }

    // ---------------------------------------------------------------- Rewind

    static final int REWIND_TICKS = 200;
    // ten seconds (owner, 2026-11-22)

    static final class Mark {
        final CastContext.Cast cast = CastContext.elemental();
        final ServerLevel level;
        final Vec3 pos;
        final float yRot, xRot, health, mana;
        int ticks;

        Mark(ServerPlayer p, int ticks) {
            this.level = p.level();
            this.pos = p.position();
            this.yRot = p.getYRot();
            this.xRot = p.getXRot();
            this.health = p.getHealth();
            this.mana = Progression.mana(p);
            this.ticks = ticks;
        }
    }

    static final Map<ServerPlayer, Mark> MARKS = new IdentityHashMap<>();

    /** Marks the moment: a few seconds later you are pulled back to it, with the health you had, if it was more. */
    static boolean rewind(ServerLevel level, ServerPlayer p) {
        MARKS.put(p, new Mark(p, SpellUpgrades.scaleInt(Spell.REWIND, DURATION, REWIND_TICKS)));
        atFeet(p, new DustParticleOptions(0xC9B0FF, 1f), ParticleTypes.REVERSE_PORTAL, 30);
        sound(level, p.position(), SoundEvents.AMETHYST_BLOCK_RESONATE, 1f, .7f);
        sound(level, p.position(), SoundEvents.BEACON_POWER_SELECT, .6f, .8f);
        return true;
    }

    static void tickMarks() {
        for (var it = MARKS.entrySet().iterator(); it.hasNext(); ) {
            var entry = it.next();
            var p = entry.getKey();
            var m = entry.getValue();
            if (p.isRemoved() || !p.isAlive()) {
                it.remove();
                continue;
            }
            if (p.level() != m.level) {
                p.sendSystemMessage(
                        Component.literal("Your Rewind lost its moment").withStyle(ChatFormatting.GRAY), true);
                it.remove();
                continue;
            }
            if (--m.ticks >= 0) {
                if (m.ticks % 2 == 0) {
                    for (int k = 0; k < 7; k++)
                        m.level.sendParticles(
                                new DustParticleOptions(0xC9B0FF, 1f),
                                m.pos.x,
                                m.pos.y + k * .3,
                                m.pos.z,
                                1,
                                .08,
                                0,
                                .08,
                                0);
                    Spells.ring(m.level, m.pos.add(0, .1, 0), .5, new DustParticleOptions(0xE6D8FF, .8f));
                }
                if (m.ticks % 20 == 0) {
                    sound(m.level, m.pos, SoundEvents.NOTE_BLOCK_HAT.value(), .7f, 1.6f);
                    // A small countdown above the hotbar, as Homeward's (owner, 2026-11-22): 10, 9, 8...
                    p.sendSystemMessage(
                            Component.literal("Rewind · " + (m.ticks / 20 + 1)).withStyle(ChatFormatting.LIGHT_PURPLE),
                            true);
                }
                continue;
            }
            it.remove();
            back(p, m);
        }
    }

    /**
     * A death while a Rewind waits is undone: the caster is taken back to the mark at once, with the health they had
     * there (owner, 2026-11-22). Registered before the gear's Second Dawn, so the rewind is spent first. Not /kill.
     */
    static boolean allowDeath(LivingEntity dying, DamageSource source, float amount) {
        if (!(dying instanceof ServerPlayer p) || source.is(DamageTypes.GENERIC_KILL)) return true;
        var m = MARKS.get(p);
        if (m == null || p.level() != m.level) return true;
        MARKS.remove(p);
        p.setHealth(Math.max(1, Math.min(m.health, p.getMaxHealth())));
        p.clearFire();
        back(p, m);
        p.sendSystemMessage(
                Component.literal("Rewind pulled you back from death").withStyle(ChatFormatting.LIGHT_PURPLE), true);
        return false;
    }

    private static void back(ServerPlayer p, Mark m) {
        var level = m.level;
        Vec3 left = p.position();
        if (SpellUpgrades.perk(p, Spell.REWIND, "Parting Shock")) {
            for (var e : Perks.nearestMonsters(p, null, left, 4, 64)) {
                Spells.hit(p, e, Perks.flat(p, 6, Spell.REWIND, m.cast), Spell.REWIND, m.cast);
                Vec3 away = e.position().subtract(left).multiply(1, 0, 1);
                away = away.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : away.normalize();
                e.setDeltaMovement(away.scale(1.1).add(0, .45, 0));
                e.needsSync = true;
            }
            level.sendParticles(ParticleTypes.SONIC_BOOM, left.x, left.y + 1, left.z, 1, 0, 0, 0, 0);
        }
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, left.x, left.y + 1, left.z, 40, .4, .8, .4, .1);
        p.teleportTo(level, m.pos.x, m.pos.y, m.pos.z, Set.of(), m.yRot, m.xRot, false);
        pushPlayer(p, Vec3.ZERO);
        p.resetFallDistance();
        if (m.health > p.getHealth()) p.setHealth(Math.min(m.health, p.getMaxHealth()));
        if (SpellUpgrades.perk(p, Spell.REWIND, "Mana Rewind") && m.mana > Progression.mana(p))
            Progression.setMana(p, m.mana);
        if (SpellUpgrades.perk(p, Spell.REWIND, "Cleansing Return")) {
            for (var effect : new ArrayList<>(p.getActiveEffects()))
                if (effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL)
                    p.removeEffect(effect.getEffect());
            p.clearFire();
        }
        if (SpellUpgrades.perk(p, Spell.REWIND, "Safe Return"))
            p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 60, 1, false, false, true));
        if (SpellUpgrades.perk(p, Spell.REWIND, "Swift Return"))
            p.addEffect(new MobEffectInstance(MobEffects.SPEED, 80, 1, false, false, true));
        if (SpellUpgrades.perk(p, Spell.REWIND, "Shadow Return")) {
            p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 60, 0, false, false, true));
            for (var mob :
                    level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(32)))
                if (mob.getTarget() == p) mob.setTarget(null);
        }
        atFeet(p, new DustParticleOptions(0xC9B0FF, 1f), ParticleTypes.REVERSE_PORTAL, 40);
        forOthers(p, ParticleTypes.END_ROD, m.pos.add(0, 1, 0), 16, .4, .05);
        sound(level, m.pos, SoundEvents.CHORUS_FRUIT_TELEPORT, 1f, 1.3f);
        sound(level, m.pos, SoundEvents.AMETHYST_BLOCK_RESONATE, 1f, 1.4f);
    }

    // ---------------------------------------------------------------- Twincast

    static final int TWIN_TICKS = 100, TWIN_DELAY = 12, TWIN_QUICK = 6;
    // 5 s (owner, 2026-11-22)
    /** Spells a second cast of would waste: they last, refresh, summon one thing, or are a single pulse. */
    static final Set<Spell> NO_ECHO = EnumSet.of(
            Spell.TWINCAST,
            Spell.REWIND,
            Spell.HOMEWARD,
            Spell.FLIGHT,
            Spell.SUN_CHARIOT, // one rider, one team
            Spell.PANDORA_BOX, // its long wait is its price: an echo would double what falls out of nothing
            Spell.SPIRIT_STEED,
            Spell.SPIRIT_WOLVES,
            Spell.UPDRAFT,
            Spell.SOULS,
            Spell.SKIES,
            Spell.ECLIPSE,
            Spell.SUNBEAM,
            Spell.GUANYIN,
            Spell.LIGHTBRAND,
            Spell.OWL_SIGHT,
            Spell.ORE_SIGHT,
            Spell.MIRROR_WARD,
            Spell.TREASURE_THREAD,
            // The fifth shelf: a second of these would undo the first, refresh it, or find nothing left to do.
            Spell.TRANSPOSE,
            Spell.MOONGATE,
            Spell.EMBERWALK,
            Spell.CRYSTAL_SHELL,
            Spell.QUICKENING,
            Spell.LIGHT_BORE,
            // The sixth shelf: these hold, refresh or refill something a second cast would only repeat.
            Spell.SENTINEL,
            Spell.WELLSPRING,
            Spell.TIME_STOP,
            Spell.TEMPEST,
            Spell.COLOSSUS,
            Spell.ASCENSION,
            Spell.RENEWAL,
            Spell.TRANSMUTE,
            // The seventh shelf: a shape, a size or a menu, which a second cast would only take again.
            Spell.WOLF_FORM,
            Spell.BEAR_FORM,
            Spell.SPIDER_FORM,
            Spell.BLAZE_FORM,
            Spell.SPIRIT_WALK,
            Spell.SHRINKING,
            Spell.GILLS,
            Spell.PURIFY,
            Spell.ENDER_POCKET,
            Spell.WORKBENCH,
            Spell.FROSTWALK,
            Spell.WARDEN_FORM,
            // The eighth shelf: a second dash, curse or tree would only replace the first.
            Spell.COMET_DASH,
            Spell.DOOM,
            Spell.LIFEBLOOM);

    static final class Twin {
        int ticks, charges;
        final int delay;
        final CastContext.Cast cast = CastContext.elemental();

        Twin(int ticks, int charges, int delay) {
            this.ticks = ticks;
            this.charges = charges;
            this.delay = delay;
        }
    }

    static final Map<ServerPlayer, Twin> TWINS = new IdentityHashMap<>();

    /** Your next spell (within 20 seconds) is cast a second time a moment later, free. */
    static boolean twincast(ServerLevel level, ServerPlayer p) {
        int charges = SpellUpgrades.add(Spell.TWINCAST, COUNT, 1);
        int delay = SpellUpgrades.special(Spell.TWINCAST) ? TWIN_QUICK : TWIN_DELAY;
        TWINS.put(p, new Twin(SpellUpgrades.scaleInt(Spell.TWINCAST, DURATION, TWIN_TICKS), charges, delay));
        boolean triple = SpellUpgrades.perk(p, Spell.TWINCAST, "Triple Cast");
        p.sendSystemMessage(
                Component.literal((charges > 1 ? "Your next two spells" : "Your next spell") + " will be cast "
                                + (triple ? "three times" : "twice"))
                        .withStyle(ChatFormatting.LIGHT_PURPLE),
                true);
        atFeet(p, new DustParticleOptions(0xD59BFF, 1f), ParticleTypes.WITCH, 14);
        sound(level, p.position(), SoundEvents.AMETHYST_BLOCK_RESONATE, 1f, 1.8f);
        sound(level, p.position(), SoundEvents.ILLUSIONER_PREPARE_MIRROR, .7f, 1.4f);
        return true;
    }

    static boolean twinned(ServerPlayer p) {
        return TWINS.containsKey(p);
    }

    /** After a cast: a waiting twin echoes it, once more (or twice, with Triple Cast). */
    static void afterCast(ServerPlayer p, Spell spell, ItemStack tome, double power, int heldTicks) {
        var twin = TWINS.get(p);
        if (twin == null || NO_ECHO.contains(spell)) return;
        if (--twin.charges <= 0) TWINS.remove(p);
        ItemStack copy = tome.copy();
        double echo = power * (SpellUpgrades.perk(p, Spell.TWINCAST, "Empowered Echo") ? 1.25 : 1);
        int times = SpellUpgrades.perk(p, Spell.TWINCAST, "Triple Cast") ? 2 : 1;
        for (int k = 1; k <= times; k++)
            ECHOES.add(new Echo(
                    p,
                    spell,
                    copy,
                    echo,
                    heldTicks,
                    new int[] {twin.delay * k},
                    twin.cast,
                    Spells.staffDamageMultiplier(p, spell)));
    }

    record Echo(
            ServerPlayer p,
            Spell spell,
            ItemStack tome,
            double power,
            int heldTicks,
            int[] left,
            CastContext.Cast staffCast,
            double spellStaffMultiplier) {}

    static final List<Echo> ECHOES = new ArrayList<>();

    static void tickTwins() {
        var due = new ArrayList<Echo>();
        for (Iterator<Echo> it = ECHOES.iterator(); it.hasNext(); ) {
            var e = it.next();
            if (--e.left()[0] > 0) continue;
            it.remove();
            due.add(e);
        }
        for (var e : due) {
            var p = e.p();
            if (p.isRemoved() || !p.isAlive()) continue;
            atFeet(p, new DustParticleOptions(0xD59BFF, 1f), ParticleTypes.WITCH, 8);
            sound(p.level(), p.position(), SoundEvents.AMETHYST_BLOCK_RESONATE, .8f, 2f);
            Spells.recast(p, e.spell(), e.tome(), e.power(), e.heldTicks(), e.spellStaffMultiplier());
            if (SpellUpgrades.perk(p, Spell.TWINCAST, "Mana Echo")) Perks.mana(p, 5);
            if (SpellUpgrades.perk(p, Spell.TWINCAST, "Echo Ward"))
                p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 200, 0, false, false, true));
            if (SpellUpgrades.perk(p, Spell.TWINCAST, "Echo Sparks"))
                for (var near : Perks.nearestMonsters(p, null, p.position(), 8, 2)) {
                    Spells.hit(p, near, Perks.flat(p, 3, Spell.TWINCAST, e.staffCast()), Spell.TWINCAST, e.staffCast());
                    p.level()
                            .sendParticles(
                                    ParticleTypes.WITCH, near.getX(), chest(near).y, near.getZ(), 8, .2, .3, .2, .1);
                }
        }
        for (var it = TWINS.entrySet().iterator(); it.hasNext(); ) {
            var entry = it.next();
            var p = entry.getKey();
            var t = entry.getValue();
            if (p.isRemoved() || !p.isAlive() || --t.ticks < 0) {
                it.remove();
                continue;
            }
            if (t.ticks % 3 != 0) continue;
            double a = t.ticks * .25;
            for (int k = 0; k < 2; k++) {
                double b = a + Math.PI * k;
                p.level()
                        .sendParticles(
                                new DustParticleOptions(0xD59BFF, 1f),
                                p.getX() + Math.cos(b) * .8,
                                p.getY() + .3,
                                p.getZ() + Math.sin(b) * .8,
                                1,
                                0,
                                0,
                                0,
                                0);
            }
        }
    }

    // ---------------------------------------------------------------- Trap

    static final double RUNE_REACH = 24, RUNE_BURST = 3;
    static final int RUNE_MAX = 3, RUNE_ARM = 80; // owner, 2026-11-29: 4 s (was half a second)
    // traps wait until set off (owner, 2026-11-22: no time limit)

    static final class Rune {
        final CastContext.Cast cast = CastContext.elemental();
        final ServerPlayer owner;
        final ServerLevel level;
        final Vec3 pos;
        final double dmg, radius;
        int age, bursts;

        Rune(ServerPlayer owner, Vec3 pos, double dmg, double radius, int bursts) {
            this.owner = owner;
            this.level = owner.level();
            this.pos = pos;
            this.dmg = dmg;
            this.radius = radius;
            this.bursts = bursts;
        }
    }

    static final List<Rune> RUNES = new ArrayList<>();

    /** Sets a rune trap on the ground in your aim; a monster that steps on it sets it off. */
    static boolean runeSnare(ServerLevel level, ServerPlayer p, double dmg) {
        Vec3 eye = p.getEyePosition();
        double reach = RUNE_REACH;
        BlockHitResult hit = level.clip(new ClipContext(
                eye, eye.add(p.getLookAngle().scale(reach)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        if (hit.getType() == HitResult.Type.MISS) {
            say(p, "Look at the ground to set a trap");
            return false;
        }
        Vec3 at = SpellKit.floor(level, hit.getLocation().add(0, .05, 0), 6);
        BlockPos under = BlockPos.containing(at).below();
        if (level.getBlockState(under).getCollisionShape(level, under).isEmpty()) {
            say(p, "Look at the ground to set a trap");
            return false;
        }
        int max = SpellUpgrades.add(Spell.RUNE_SNARE, COUNT, RUNE_MAX);
        var mine = RUNES.stream().filter(r -> r.owner == p).toList();
        for (int i = 0; i <= mine.size() - max; i++) RUNES.remove(mine.get(i)); // the oldest fade first
        RUNES.add(new Rune(
                p,
                at,
                dmg,
                SpellUpgrades.scale(Spell.RUNE_SNARE, AREA, RUNE_BURST),
                SpellUpgrades.perk(p, Spell.RUNE_SNARE, "Echo Rune") ? 2 : 1));
        level.sendParticles(ParticleTypes.END_ROD, at.x, at.y + .1, at.z, 10, .4, .02, .4, .02);
        sound(level, at, SoundEvents.ENCHANTMENT_TABLE_USE, 1f, 1.3f);
        sound(level, at, SoundEvents.AMETHYST_BLOCK_CHIME, .8f, .9f);
        return true;
    }

    static void tickRunes() {
        for (Iterator<Rune> it = RUNES.iterator(); it.hasNext(); ) {
            var r = it.next();
            if (r.owner.isRemoved() || r.owner.level() != r.level) {
                it.remove();
                continue;
            }
            r.age++;
            if (r.age % 4 == 0) drawRune(r);
            if (r.age < RUNE_ARM) continue;
            boolean stepped = !r.level
                    .getEntitiesOfClass(
                            LivingEntity.class,
                            new AABB(r.pos, r.pos).inflate(.9, 0, .9).expandTowards(0, 1.2, 0),
                            e -> monster(r.owner, e) && e.getY() < r.pos.y + 1)
                    .isEmpty();
            if (!stepped) continue;
            burst(r);
            if (--r.bursts <= 0) it.remove();
            else r.age = 0; // re-arms
        }
    }

    private static void burst(Rune r) {
        var p = r.owner;
        boolean bind = SpellUpgrades.perk(p, Spell.RUNE_SNARE, "Binding Rune");
        boolean sear = SpellUpgrades.perk(p, Spell.RUNE_SNARE, "Searing Rune");
        for (var e : r.level.getEntitiesOfClass(
                LivingEntity.class, new AABB(r.pos, r.pos).inflate(r.radius, 2, r.radius), e -> monster(p, e))) {
            if (e.distanceToSqr(r.pos) > (r.radius + .5) * (r.radius + .5)) continue;
            Spells.hit(p, e, r.dmg, Spell.RUNE_SNARE, r.cast);
            throwFrom(e, r.pos, .25, .75);
            if (bind) Perks.root(e, p, 60);
            if (sear) e.igniteForSeconds(4);
            if (SpellUpgrades.perk(p, Spell.RUNE_SNARE, "Frost Rune")) Perks.chill(e, p, 60, Frostbite.FULL);
            daze(e, p, DAZE_TICKS);
        }
        r.level.sendParticles(
                net.minecraft.core.particles.ColorParticleOption.create(ParticleTypes.FLASH, 0xFFFFF4C0),
                r.pos.x,
                r.pos.y + .5,
                r.pos.z,
                1,
                0,
                0,
                0,
                0);
        r.level.sendParticles(ParticleTypes.END_ROD, r.pos.x, r.pos.y + .3, r.pos.z, 30, .3, .1, .3, .25);
        r.level.sendParticles(
                new DustParticleOptions(0xE7B8FF, 1.4f), r.pos.x, r.pos.y + .8, r.pos.z, 30, .5, .8, .5, 0);
        Spells.ring(r.level, r.pos.add(0, .2, 0), r.radius, new DustParticleOptions(0xE7B8FF, 1.2f));
        sound(r.level, r.pos, SoundEvents.EVOKER_CAST_SPELL, 1f, 1.5f);
        sound(r.level, r.pos, SoundEvents.AMETHYST_CLUSTER_BREAK, 1.2f, .8f);
    }

    /** The rune: a ring with a turning triangle in it and a bright heart, flat on the ground. */
    private static void drawRune(Rune r) {
        var ring = new DustParticleOptions(r.age >= RUNE_ARM ? 0xD9A8FF : 0x8A6AAA, .9f);
        Vec3 c = r.pos.add(0, .08, 0);
        Spells.ring(r.level, c, .85, ring);
        double turn = r.age * .05;
        for (int side = 0; side < 3; side++) {
            double a = turn + side * Math.PI * 2 / 3, b = a + Math.PI * 2 / 3;
            Vec3 from = c.add(Math.cos(a) * .7, 0, Math.sin(a) * .7), to = c.add(Math.cos(b) * .7, 0, Math.sin(b) * .7);
            SpellKit.line(r.level, from, to, new DustParticleOptions(0xFFE8A0, .7f), .22);
            if (r.age >= RUNE_ARM && r.age % 8 == 0)
                r.level.sendParticles(ParticleTypes.END_ROD, from.x, from.y + .02, from.z, 1, 0, 0, 0, 0);
        }
        if (r.age % 12 == 0) r.level.sendParticles(ParticleTypes.END_ROD, c.x, c.y + .05, c.z, 1, 0, .02, 0, 0);
    }

    // ---------------------------------------------------------------- Freedom

    private static MinecraftServer server;

    static final int FREEDOM_TICKS = 300;

    static final class Freedom {
        long until;
        final boolean rush, fierce, softFall;

        Freedom(long until, boolean rush, boolean fierce, boolean softFall) {
            this.until = until;
            this.rush = rush;
            this.fierce = fierce;
            this.softFall = softFall;
        }
    }

    static final Map<UUID, Freedom> FREEDOMS = new HashMap<>();

    /** For a while every spell costs no mana. */
    static boolean freedom(ServerLevel level, ServerPlayer p) {
        int ticks = SpellUpgrades.scaleInt(Spell.WELLSPRING, DURATION, FREEDOM_TICKS);
        FREEDOMS.put(
                p.getUUID(),
                new Freedom(
                        level.getGameTime() + ticks,
                        SpellUpgrades.perk(p, Spell.WELLSPRING, "Swift Hands"),
                        SpellUpgrades.perk(p, Spell.WELLSPRING, "Fierce Tempest"),
                        SpellUpgrades.perk(p, Spell.WELLSPRING, "Free Fall")));
        if (SpellUpgrades.perk(p, Spell.WELLSPRING, "Soothing Waters"))
            p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, ticks, 0, false, true, true));
        if (SpellUpgrades.perk(p, Spell.WELLSPRING, "Light Feet"))
            p.addEffect(new MobEffectInstance(MobEffects.SPEED, ticks, 0, false, true, true));
        if (SpellUpgrades.perk(p, Spell.WELLSPRING, "Spell Ward"))
            p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, ticks, 0, false, true, true));
        if (SpellUpgrades.perk(p, Spell.WELLSPRING, "Mana Surge"))
            Scheduler.later(ticks, () -> {
                if (!p.isRemoved() && p.isAlive()) Progression.setMana(p, (float) Progression.maxMana(p));
            });
        atFeet(p, new DustParticleOptions(0xBFF3FF, 1.3f), ParticleTypes.CLOUD, 20);
        forOthers(p, ParticleTypes.END_ROD, p.position().add(0, 1, 0), 30, .5, .05);
        sound(level, p.position(), SoundEvents.BEACON_POWER_SELECT, 1f, 1.6f);
        sound(level, p.position(), SoundEvents.PHANTOM_FLAP, 1f, 1.3f);
        return true;
    }

    private static Freedom freedomOf(ServerPlayer p) {
        var w = FREEDOMS.get(p.getUUID());
        return w != null && p.level().getGameTime() < w.until ? w : null;
    }

    /** Whether {@code p}'s spells cost nothing just now (Freedom). */
    static boolean flowing(ServerPlayer p) {
        return freedomOf(p) != null;
    }

    /** A cooldown, halved while Swift Hands lasts. */
    static int cooldown(ServerPlayer p, Spell spell, int ticks) {
        var w = freedomOf(p);
        return w != null && w.rush && spell != Spell.WELLSPRING ? ticks / 2 : ticks;
    }

    static void tickFreedom() {
        for (Iterator<Map.Entry<UUID, Freedom>> it = FREEDOMS.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            var w = en.getValue();
            ServerPlayer p = player(en.getKey());
            if (p == null) {
                it.remove();
                continue;
            }
            long now = p.level().getGameTime();
            long left = w.until - now;
            if (left <= 0) {
                p.sendSystemMessage(Component.literal("Mana Tempest ends").withStyle(ChatFormatting.AQUA), true);
                it.remove();
                continue;
            }
            if (left % 20 == 0)
                p.sendSystemMessage(
                        Component.literal("Mana Tempest · " + left / 20 + " s, spells cost no mana")
                                .withStyle(ChatFormatting.AQUA),
                        true);
            if (now % 6 == 0)
                p.level()
                        .sendParticles(
                                new DustParticleOptions(0xBFF3FF, 1f),
                                p.getX(),
                                p.getY() + .2,
                                p.getZ(),
                                3,
                                .4,
                                .05,
                                .4,
                                0);
        }
    }

    private static ServerPlayer player(UUID id) {
        return server == null ? null : server.getPlayerList().getPlayer(id);
    }

    // ---------------------------------------------------------------- Time Stop

    static final double STOP_RADIUS = 24;
    static final int STOP_TICKS = 200;
    static final String HELD_TAG = "lightborn_time_stopped";

    static final class Held {
        final CastContext.Cast cast = CastContext.elemental();
        final ServerPlayer owner;
        final Vec3 pos, motion;
        final boolean noAi, noGravity, stored;
        int ticks;
        double harm;

        Held(ServerPlayer owner, Entity e, int ticks, boolean stored) {
            this.owner = owner;
            this.pos = e.position();
            this.motion = e.getDeltaMovement();
            this.noAi = e instanceof Mob m && m.isNoAi();
            this.noGravity = e.isNoGravity();
            this.ticks = ticks;
            this.stored = stored;
        }
    }

    static final Map<Entity, Held> HELD = new IdentityHashMap<>();
    private static boolean releasing;

    /** Every monster and every shot in the air round you hangs still for a while. Bosses are slowed instead. */
    static boolean timeStop(ServerLevel level, ServerPlayer p) {
        double r = SpellUpgrades.scale(Spell.TIME_STOP, AREA, STOP_RADIUS);
        int ticks = SpellUpgrades.scaleInt(Spell.TIME_STOP, DURATION, STOP_TICKS);
        boolean stored = SpellUpgrades.perk(p, Spell.TIME_STOP, "Stored Blows");
        boolean bosses = SpellUpgrades.perk(p, Spell.TIME_STOP, "Frozen Bosses");
        boolean shatter = SpellUpgrades.perk(p, Spell.TIME_STOP, "Shattered Hour");
        if (SpellUpgrades.perk(p, Spell.TIME_STOP, "Time Runner"))
            p.addEffect(new MobEffectInstance(MobEffects.SPEED, ticks, 1, false, false, true));
        if (SpellUpgrades.perk(p, Spell.TIME_STOP, "Timeless Rest"))
            p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, ticks, 0, false, false, true));
        int held = 0;
        for (var e : level.getEntities((Entity) null, p.getBoundingBox().inflate(r), e -> e.distanceTo(p) <= r)) {
            if (HELD.containsKey(e)) continue;
            if (e instanceof net.minecraft.world.entity.projectile.Projectile shot) {
                if (shot.getOwner() instanceof Player || e.getDeltaMovement().lengthSqr() < 1e-4) continue;
                hold(e, new Held(p, e, ticks, false));
                held++;
                continue;
            }
            if (!(e instanceof LivingEntity living) || !monster(p, living)) continue;
            if (mighty(living)) {
                if (!bosses) {
                    living.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ticks, 3), p);
                    continue;
                }
                hold(e, new Held(p, e, ticks / 2, stored));
            } else hold(e, new Held(p, e, ticks, stored));
            held++;
        }
        if (shatter) SHATTER.put(p, Perks.flat(p, 10));
        // The hour stops: a grey wave runs out to the edge, a bell tolls low.
        for (double ring = 1; ring <= r; ring += 2.5)
            Spells.ring(level, p.position().add(0, .3, 0), ring, new DustParticleOptions(0xC9D6F0, 1.4f));
        forOthers(p, ParticleTypes.REVERSE_PORTAL, p.position().add(0, 1, 0), 40, .5, .2);
        atFeet(p, new DustParticleOptions(0xC9D6F0, 1.3f), ParticleTypes.END_ROD, 12);
        sound(level, p.position(), SoundEvents.BELL_RESONATE, 1.6f, .5f);
        sound(level, p.position(), SoundEvents.BEACON_DEACTIVATE, 1.2f, .6f);
        if (held == 0) say(p, "Time stops, but nothing here was moving against you");
        return true;
    }

    /** What Shattered Hour strikes each monster for when time runs on, by caster. */
    private static final Map<ServerPlayer, Double> SHATTER = new IdentityHashMap<>();

    private static void hold(Entity e, Held h) {
        HELD.put(e, h);
        e.addTag(HELD_TAG);
        e.setNoGravity(true);
        e.setDeltaMovement(Vec3.ZERO);
        e.needsSync = true;
        if (e instanceof Mob m) {
            m.setNoAi(true);
            m.getNavigation().stop();
            if (m instanceof Creeper c) c.setSwellDir(-1);
        }
    }

    static boolean held(Entity e) {
        return HELD.containsKey(e);
    }

    static void tickHeld() {
        if (HELD.isEmpty()) {
            SHATTER.clear();
            return;
        }
        for (var e : new ArrayList<>(HELD.keySet())) {
            var h = HELD.get(e);
            if (e.isRemoved() || --h.ticks < 0) {
                release(e);
                continue;
            }
            // Pinned where time caught it, knocked or not.
            if (e.position().distanceToSqr(h.pos) > 1e-4) e.setPos(h.pos.x, h.pos.y, h.pos.z);
            e.setDeltaMovement(Vec3.ZERO);
            // A pale ring stands still round each held thing, the mark that time has it.
            if ((h.ticks + e.getId()) % 4 == 0 && e.level() instanceof ServerLevel level) {
                Spells.ring(
                        level,
                        e.position().add(0, e.getBbHeight() * .55, 0),
                        Math.max(.35, e.getBbWidth() * .85),
                        new DustParticleOptions(0xC9D6F0, .9f));
                level.sendParticles(
                        ParticleTypes.END_ROD, e.getX(), e.getY() + e.getBbHeight() + .25, e.getZ(), 1, .05, 0, .05, 0);
            }
        }
        if (HELD.isEmpty()) SHATTER.clear();
    }

    private static void release(Entity e) {
        var h = HELD.remove(e);
        e.removeTag(HELD_TAG);
        if (h == null) return;
        e.setNoGravity(h.noGravity);
        if (e instanceof Mob m) m.setNoAi(h.noAi);
        if (e instanceof net.minecraft.world.entity.projectile.Projectile) push(e, h.motion);
        if (!(e instanceof LivingEntity living) || !living.isAlive() || h.owner.isRemoved()) return;
        double blow = ((h.stored ? h.harm * .5 : 0) + SHATTER.getOrDefault(h.owner, 0.0))
                * CastContext.staffDamage(h.cast, Spell.TIME_STOP);
        if (blow > 0) {
            releasing = true;
            try {
                Spells.hit(h.owner, living, blow, Spell.TIME_STOP, h.cast);
            } finally {
                releasing = false;
            }
            if (e.level() instanceof ServerLevel level)
                level.sendParticles(ParticleTypes.CRIT, e.getX(), chest(e).y, e.getZ(), 14, .3, .4, .3, .3);
        }
    }

    // ---------------------------------------------------------------- Astral Sigil (2026-12-11)

    static final List<Sigil> SIGILS = new ArrayList<>();
    /** The sigil gathers this long, then the pillar strikes every PULSE ticks, PULSES times. */
    static final int SIGIL_GATHER = 22, SIGIL_PULSE = 4, SIGIL_PULSES = 5;

    static final double SIGIL_HEIGHT = 7.5;

    /**
     * A magic circle in the old anime sense: a runic ring on the ground and a smaller one in the sky turn against each
     * other while the ground ring binds what stands in it; then a pillar of starlight crashes from sky to ground and
     * pulses, and the circles fold away.
     */
    static final class Sigil {
        final ServerPlayer owner;
        final ServerLevel level;
        final CastContext.Cast cast = CastContext.current();
        final Vec3 at;
        final double r, dmg;
        final boolean bind, tithe, collapse;
        Display.ItemDisplay ground, sky, pillar;
        int age;

        Sigil(ServerPlayer owner, Vec3 at, double dmg) {
            this.owner = owner;
            this.level = owner.level();
            this.at = at;
            this.dmg = dmg;
            r = SpellUpgrades.scale(Spell.ASTRAL_SIGIL, AREA, 4);
            bind = SpellUpgrades.perk(owner, Spell.ASTRAL_SIGIL, "Binding Runes");
            tithe = SpellUpgrades.perk(owner, Spell.ASTRAL_SIGIL, "Starlight Tithe");
            collapse = SpellUpgrades.perk(owner, Spell.ASTRAL_SIGIL, "Collapsing Sigil");
        }

        void drop() {
            SpellKit.drop(ground);
            SpellKit.drop(sky);
            SpellKit.drop(pillar);
        }
    }

    static boolean astralSigil(ServerLevel level, ServerPlayer p, double dmg) {
        double reach = SpellUpgrades.scale(Spell.ASTRAL_SIGIL, REACH, 28);
        LivingEntity t = Spells.lookTarget(p, reach);
        Vec3 at = t != null ? t.position() : SpellKit.groundAim(p, reach);
        if (at == null) {
            SpellKit.say(p, "Look at a monster or the ground for the sigil");
            return false;
        }
        var s = new Sigil(p, at, dmg);
        var rune = net.minecraft.world.item.Items.AMETHYST_SHARD;
        s.ground = SpellKit.effectItem(level, at.add(0, .07, 0), rune, "astral_sigil_ground");
        s.sky = SpellKit.effectItem(level, at.add(0, SIGIL_HEIGHT, 0), rune, "astral_sigil_sky");
        poseSigil(s);
        SIGILS.add(s);
        if (t != null && SpellUpgrades.perk(p, Spell.ASTRAL_SIGIL, "Twin Pillars")) {
            LivingEntity other = Perks.nearestMonsters(p, t, t.position(), 16, 1).stream()
                    .findFirst()
                    .orElse(null);
            if (other != null) {
                var twin = new Sigil(p, other.position(), dmg * .5);
                twin.ground = SpellKit.effectItem(level, twin.at.add(0, .07, 0), rune, "astral_sigil_ground");
                twin.sky = SpellKit.effectItem(level, twin.at.add(0, SIGIL_HEIGHT, 0), rune, "astral_sigil_sky");
                poseSigil(twin);
                SIGILS.add(twin);
            }
        }
        sound(level, at, SoundEvents.BEACON_ACTIVATE, 1.2f, 1.4f);
        sound(level, at, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.5f, .6f);
        return true;
    }

    private static void poseSigil(Sigil s) {
        int end = SIGIL_GATHER + SIGIL_PULSE * SIGIL_PULSES;
        // Unfold over the first 8 ticks, fold away over the last 6.
        float open = Math.min(1, s.age / 8f) * Math.min(1, Math.max(0, (end + 6 - s.age) / 6f));
        float wide = (float) (s.r * 2.3) * open, small = (float) (s.r * 1.5) * open;
        if (s.ground != null)
            SpellKit.poseItem(
                    s.ground,
                    new Quaternionf().rotationY(s.age * .05f).rotateX((float) (-Math.PI / 2)),
                    wide,
                    wide,
                    .02f);
        if (s.sky != null)
            SpellKit.poseItem(
                    s.sky,
                    new Quaternionf().rotationY(-s.age * .08f).rotateX((float) (Math.PI / 2)),
                    small,
                    small,
                    .02f);
    }

    static void tickSigils() {
        for (Iterator<Sigil> it = SIGILS.iterator(); it.hasNext(); ) {
            Sigil s = it.next();
            s.age++;
            if (!s.owner.isAlive()) {
                s.drop();
                it.remove();
                continue;
            }
            poseSigil(s);
            int end = SIGIL_GATHER + SIGIL_PULSE * SIGIL_PULSES;
            if (s.age < SIGIL_GATHER) {
                // The runes bind: monsters in the ground circle are slowed (held, with Binding Runes).
                if (s.age % 5 == 0)
                    for (LivingEntity e : Perks.nearestMonsters(s.owner, null, s.at, s.r, 32))
                        if (s.bind) Perks.root(e, s.owner, 8);
                        else e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 8, 2), s.owner);
                if (s.age % 2 == 0)
                    s.level.sendParticles(
                            ParticleTypes.REVERSE_PORTAL, s.at.x, s.at.y + .3, s.at.z, 10, s.r * .5, .1, s.r * .5, .04);
            } else if (s.age == SIGIL_GATHER) {
                s.pillar = SpellKit.effectItem(
                        s.level,
                        s.at.add(0, SIGIL_HEIGHT, 0),
                        net.minecraft.world.item.Items.AMETHYST_SHARD,
                        "astral_pillar");
                // The pillar crashes down from the sky circle: it grows downward from there in two ticks.
                SpellKit.poseFromBase(s.pillar, new Quaternionf().rotationX((float) Math.PI), .4f, 1f, 1);
                Display.ItemDisplay pillar = s.pillar;
                float w = (float) (s.r * 1.1);
                Scheduler.later(
                        1,
                        () -> SpellKit.poseFromBase(
                                pillar, new Quaternionf().rotationX((float) Math.PI), w, (float) SIGIL_HEIGHT, 2));
                sound(s.level, s.at, SoundEvents.GENERIC_EXPLODE.value(), 1f, 1.5f);
                sound(s.level, s.at, SoundEvents.BEACON_POWER_SELECT, 1.5f, .7f);
            }
            if (s.age > SIGIL_GATHER && s.age <= end && (s.age - SIGIL_GATHER) % SIGIL_PULSE == 0) {
                int hits = 0;
                for (LivingEntity e : Perks.nearestMonsters(s.owner, null, s.at, s.r, 32)) {
                    Spells.hit(s.owner, e, s.dmg, Spell.ASTRAL_SIGIL, s.cast);
                    hits++;
                }
                if (s.tithe) Perks.mana(s.owner, hits);
                // Each pulse the pillar swells and settles.
                float w = (float) (s.r * 1.1);
                if (s.pillar != null) {
                    var pillar = s.pillar;
                    SpellKit.poseFromBase(
                            pillar, new Quaternionf().rotationX((float) Math.PI), w * 1.25f, (float) SIGIL_HEIGHT, 1);
                    Scheduler.later(
                            2,
                            () -> SpellKit.poseFromBase(
                                    pillar, new Quaternionf().rotationX((float) Math.PI), w, (float) SIGIL_HEIGHT, 2));
                }
                s.level.sendParticles(
                        ParticleTypes.END_ROD, s.at.x, s.at.y + .4, s.at.z, 30, s.r * .45, .2, s.r * .45, .12);
                sound(s.level, s.at, SoundEvents.AMETHYST_BLOCK_CHIME, 1.5f, .8f + .1f * (s.age - SIGIL_GATHER) / 4);
            }
            if (s.age == end + 1) {
                if (s.collapse)
                    for (LivingEntity e : Perks.nearestMonsters(s.owner, null, s.at, s.r + 2, 32))
                        if (!SpellKit.mighty(e))
                            SpellKit.push(
                                    e,
                                    s.at.subtract(e.position())
                                            .multiply(.35, 0, .35)
                                            .add(0, .25, 0));
                if (s.pillar != null) {
                    SpellKit.poseFromBase(
                            s.pillar, new Quaternionf().rotationX((float) Math.PI), .1f, (float) SIGIL_HEIGHT, 3);
                    SpellKit.dropLater(s.pillar, 4);
                    s.pillar = null;
                }
            }
            if (s.age > end + 6) {
                s.drop();
                it.remove();
            }
        }
    }

    // ---------------------------------------------------------------- Runic Orbit (owner, 2026-12-13)

    /**
     * Runic Orbit took Overflow's place (owner, 2026-12-13: Overflow deleted, Arcane kept at ten spells). It is
     * Legendary, so it looks Legendary (owner, same day: its first look was "horribly simple"; Smite is the bar). Epic
     * by craft, not by size: nothing in it is wider than 5 blocks. It has a build, a living loop, a payoff and an end:
     * a rune sigil snaps open under the caster and the crystals spiral up out of its rim; each faceted crystal turns
     * inside a counter-spinning rune halo, shedding glyphs and a violet wake as the ring weaves like a gyroscope; a
     * strike lunges, shatters the crystal into tumbling shards and blooms a rune flash; crystals left at the end
     * flare and fold away.
     */
    static final int ORBIT_TICKS = 200, ORBIT_ORBS = 3, ORBIT_RISE = 8;

    static final double ORBIT_RADIUS = 2.4, ORBIT_TOUCH = 1.3, ORBIT_SEEK = 6;
    static final float ORBIT_CRYSTAL = .75f, ORBIT_HALO = 1.15f;
    private static final DustParticleOptions ORBIT_TRAIL = new DustParticleOptions(0xA070FF, .7f);

    private static final class Orbit {
        final ServerPlayer owner;
        final ServerLevel level;
        final CastContext.Cast cast = CastContext.current();
        final double dmg;
        final int life;
        final boolean seek, burst, wake, siphon;
        /** One crystal and one halo per orb (null once spent or if it failed to spawn); spent marks the orbs used. */
        final List<Display.ItemDisplay> orbs = new ArrayList<>(), halos = new ArrayList<>();

        final boolean[] spent;
        int age;
        /** Where the caster faces, eased: the ring dips in front of the eyes and rises behind (see orbAt). */
        double faceX, faceZ;

        Orbit(ServerPlayer owner, double dmg, int count) {
            this.owner = owner;
            this.level = owner.level();
            this.dmg = dmg;
            Spell s = Spell.RUNIC_ORBIT;
            life = SpellUpgrades.scaleInt(s, DURATION, ORBIT_TICKS);
            seek = SpellUpgrades.perk(owner, s, "Seeking Orbs");
            burst = SpellUpgrades.perk(owner, s, "Orb Burst");
            wake = SpellUpgrades.perk(owner, s, "Arcane Wake");
            siphon = SpellUpgrades.perk(owner, s, "Siphoning Orbs");
            spent = new boolean[count];
            Vec3 look = owner.getLookAngle();
            faceX = look.x;
            faceZ = look.z;
        }

        int left() {
            int n = 0;
            for (boolean b : spent) if (!b) n++;
            return n;
        }

        void drop() {
            orbs.forEach(SpellKit::drop);
            halos.forEach(SpellKit::drop);
            orbs.clear();
            halos.clear();
        }
    }

    static final List<Orbit> ORBITS = new ArrayList<>();

    static boolean runicOrbit(ServerLevel level, ServerPlayer p, double dmg) {
        int count = SpellUpgrades.add(Spell.RUNIC_ORBIT, COUNT, ORBIT_ORBS);
        var o = new Orbit(p, dmg, count);
        for (int i = 0; i < count; i++) {
            o.orbs.add(hidden(level, p.position(), "runic_orb"));
            o.halos.add(hidden(level, p.position(), "runic_halo"));
        }
        ORBITS.add(o);
        runeSigil(level, p.position());
        sound(level, p.position(), SoundEvents.AMETHYST_BLOCK_RESONATE, 1.2f, .8f);
        sound(level, p.position(), SoundEvents.BEACON_ACTIVATE, .6f, 1.8f);
        sound(level, p.position(), SoundEvents.AMETHYST_BLOCK_CHIME, 1f, 1.2f);
        return true;
    }

    /** A spell display that starts at zero size: an unposed model draws full size for its first tick. */
    private static Display.ItemDisplay hidden(ServerLevel level, Vec3 at, String model) {
        var d = SpellKit.effectItem(level, at, net.minecraft.world.item.Items.AMETHYST_SHARD, model);
        if (d != null) SpellKit.poseItem(d, new Quaternionf(), 0, 0, 0);
        return d;
    }

    /**
     * The summoning: a 5-block rune sigil (`runic_sigil`) snaps open flat under the caster in six ticks, turning,
     * light streams up from its rim where the crystals rise, and it folds away by the time they are circling.
     */
    private static void runeSigil(ServerLevel level, Vec3 feet) {
        var sigil = SpellKit.effectItem(
                level, feet.add(0, .06, 0), net.minecraft.world.item.Items.AMETHYST_SHARD, "runic_sigil");
        if (sigil == null) return;
        SpellKit.poseItem(sigil, new Quaternionf().rotationX((float) (-Math.PI / 2)), 0, 0, .02f);
        for (int t = 1; t <= 22; t++) {
            int tick = t;
            float open = tick <= 6 ? 1 - (1 - tick / 6f) * (1 - tick / 6f) : tick <= 14 ? 1 : 1 - (tick - 14) / 8f;
            float size = 5f * open;
            Scheduler.later(tick, () -> {
                if (sigil.isRemoved()) return;
                var turn = new Quaternionf().rotationY(tick * .09f).rotateX((float) (-Math.PI / 2));
                SpellKit.poseItem(sigil, turn, size, size, .02f);
                if (tick <= ORBIT_RISE && tick % 2 == 0)
                    for (int k = 0; k < 10; k++) {
                        double a = k * Math.PI * 2 / 10 + tick * .2;
                        level.sendParticles(
                                ParticleTypes.REVERSE_PORTAL,
                                feet.x + Math.cos(a) * ORBIT_RADIUS,
                                feet.y + .2,
                                feet.z + Math.sin(a) * ORBIT_RADIUS,
                                0,
                                0,
                                1,
                                0,
                                .07);
                    }
            });
        }
        SpellKit.dropLater(sigil, 23);
        level.sendParticles(ParticleTypes.ENCHANT, feet.x, feet.y + .4, feet.z, 40, 1.6, .1, 1.6, .12);
    }

    /**
     * Where orb {@code i} is now. The crystals spiral up and out of the sigil's rim over eight ticks, then circle on a
     * tilted ring: low at the knees in front of the caster and high at the head behind, so a crystal never crosses
     * the caster's own sight (its first ring, level at the waist, swung a crystal and halo through the middle of the
     * first-person view).
     */
    static Vec3 orbAt(Orbit o, int i) {
        double a = o.age * .14 + i * Math.PI * 2 / o.spent.length;
        double rise = Math.min(1, o.age / (double) ORBIT_RISE);
        double ease = 1 - (1 - rise) * (1 - rise);
        double tilt = -front(o, a) * .65;
        double y = .1 + (1.0 + tilt + Math.sin(o.age * .1 + i) * .08) * ease;
        double r = ORBIT_RADIUS * (.6 + .4 * ease);
        return o.owner.position().add(Math.cos(a) * r, y, Math.sin(a) * r);
    }

    /** How far round in front of the caster angle {@code a} on the ring is: 1 straight ahead, -1 straight behind. */
    private static double front(Orbit o, double a) {
        double len = Math.hypot(o.faceX, o.faceZ);
        return len < 1e-4 ? 0 : (Math.cos(a) * o.faceX + Math.sin(a) * o.faceZ) / len;
    }

    private static void tickOrbits() {
        for (Iterator<Orbit> it = ORBITS.iterator(); it.hasNext(); ) {
            Orbit o = it.next();
            o.age++;
            if (!o.owner.isAlive() || o.owner.level() != o.level || o.left() == 0) {
                o.drop();
                it.remove();
                continue;
            }
            if (o.age > o.life) {
                foldAway(o);
                it.remove();
                continue;
            }
            float grow = (float) Math.min(1, o.age / (double) ORBIT_RISE);
            Vec3 look = o.owner.getLookAngle();
            o.faceX += (look.x - o.faceX) * .2;
            o.faceZ += (look.z - o.faceZ) * .2;
            for (int i = 0; i < o.spent.length; i++) {
                if (o.spent[i]) continue;
                Vec3 at = orbAt(o, i);
                var d = o.orbs.get(i);
                var h = o.halos.get(i);
                // A little smaller as it dips past the front, larger again behind.
                double ahead = Math.max(0, front(o, o.age * .14 + i * Math.PI * 2 / o.spent.length));
                float pulse = (1 + .07f * (float) Math.sin(o.age * .4 + i * 2)) * (float) (1 - .2 * ahead * ahead);
                if (d != null) {
                    d.setPos(at.x, at.y, at.z);
                    float s = ORBIT_CRYSTAL * grow * pulse;
                    SpellKit.poseItem(
                            d, new Quaternionf().rotationY(o.age * .3f + i).rotateX(.25f), s, s, s);
                }
                if (h != null) {
                    h.setPos(at.x, at.y, at.z);
                    float s = ORBIT_HALO * grow * pulse;
                    var turn = new Quaternionf()
                            .rotationY(-o.age * .22f + i)
                            .rotateX(1.15f)
                            .rotateZ(-o.age * .45f);
                    SpellKit.poseItem(h, turn, s, s, s);
                }
                if (o.age % 2 == 0) o.level.sendParticles(ORBIT_TRAIL, at.x, at.y, at.z, 1, .04, .04, .04, 0);
                if (o.age % 4 == i % 4)
                    o.level.sendParticles(ParticleTypes.ENCHANT, at.x, at.y, at.z, 2, .25, .25, .25, .3);
                LivingEntity target = null;
                for (LivingEntity e : Perks.nearestMonsters(o.owner, null, at, o.seek ? ORBIT_SEEK : ORBIT_TOUCH, 1))
                    target = e;
                if (target == null) continue;
                o.spent[i] = true;
                o.orbs.set(i, null);
                o.halos.set(i, null);
                if (target.position().add(0, target.getBbHeight() * .5, 0).distanceTo(at) <= ORBIT_TOUCH + .5)
                    orbStrike(o, target, d, h);
                else seekOrb(o, target, d, h, at);
            }
            if (o.age % 40 == 0) sound(o.level, o.owner.position(), SoundEvents.AMETHYST_BLOCK_RESONATE, .35f, 1.5f);
        }
    }

    /** Seeking Orbs: the orb flies at a monster within 6 blocks over a quarter second, then strikes. */
    private static void seekOrb(Orbit o, LivingEntity target, Display.ItemDisplay d, Display.ItemDisplay h, Vec3 from) {
        for (int t = 1; t <= 5; t++) {
            int tick = t;
            Scheduler.later(tick, () -> {
                Vec3 to = target.position().add(0, target.getBbHeight() * .5, 0);
                Vec3 at = from.lerp(to, tick / 5.0);
                for (var x : new Display.ItemDisplay[] {d, h})
                    if (x != null && !x.isRemoved()) x.setPos(at.x, at.y, at.z);
                o.level.sendParticles(ORBIT_TRAIL, at.x, at.y, at.z, 3, .05, .05, .05, 0);
                if (tick == 5) {
                    if (target.isAlive() && o.owner.isAlive()) orbStrike(o, target, d, h);
                    else {
                        SpellKit.drop(d);
                        SpellKit.drop(h);
                    }
                }
            });
        }
    }

    /** The hit lands at once; the crystal lunges into the monster over one tick, then shatters there. */
    private static void orbStrike(Orbit o, LivingEntity target, Display.ItemDisplay d, Display.ItemDisplay h) {
        Vec3 at = target.position().add(0, target.getBbHeight() * .5, 0);
        Spells.hit(o.owner, target, o.dmg, Spell.RUNIC_ORBIT, o.cast);
        if (o.wake && target.isAlive()) target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 1), o.owner);
        int struck = 1;
        if (o.burst)
            for (LivingEntity e : Perks.nearestMonsters(o.owner, target, target.position(), 2, 32)) {
                Spells.hit(o.owner, e, o.dmg * .5, Spell.RUNIC_ORBIT, o.cast);
                struck++;
            }
        if (o.siphon) Perks.mana(o.owner, 3 * struck);
        for (var x : new Display.ItemDisplay[] {d, h}) if (x != null && !x.isRemoved()) x.setPos(at.x, at.y, at.z);
        Vec3 caster = o.owner.position();
        Scheduler.later(1, () -> {
            SpellKit.drop(d);
            SpellKit.drop(h);
            shatter(o.level, at, caster, o.burst);
        });
    }

    /**
     * A crystal's shatter: a rune flash (`runic_flash`, 2.4 blocks; 4 with Orb Burst, to show its wider reach) blooms
     * facing the caster and spins out, six crystal shards (`runic_shard`) burst outward tumbling and shrink away, and
     * light and glyphs spray from the heart.
     */
    private static void shatter(ServerLevel level, Vec3 at, Vec3 caster, boolean burst) {
        Vec3 toward = caster.subtract(at);
        float face = (float) Math.atan2(toward.x, toward.z);
        float width = burst ? 4f : 2.4f;
        var flash = hidden(level, at, "runic_flash");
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
            var shard = hidden(level, at, "runic_shard");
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
        level.sendParticles(ParticleTypes.ENCHANT, at.x, at.y, at.z, 16, .5, .5, .5, .25);
        sound(level, at, SoundEvents.AMETHYST_CLUSTER_BREAK, 1f, 1.3f);
        sound(level, at, SoundEvents.AMETHYST_BLOCK_CHIME, 1f, 1.7f);
    }

    /** The orbit's time is up: every crystal still circling flares and folds to nothing where it is. */
    private static void foldAway(Orbit o) {
        for (int i = 0; i < o.spent.length; i++) {
            if (o.spent[i]) continue;
            var d = o.orbs.get(i);
            var h = o.halos.get(i);
            Vec3 at = orbAt(o, i);
            o.level.sendParticles(ParticleTypes.REVERSE_PORTAL, at.x, at.y, at.z, 8, .08, .08, .08, .06);
            for (int t = 1; t <= 5; t++) {
                int tick = t;
                float s = 1 - tick / 5f;
                Scheduler.later(tick, () -> {
                    if (d != null && !d.isRemoved())
                        SpellKit.poseItem(
                                d,
                                new Quaternionf().rotationY(tick * .7f),
                                ORBIT_CRYSTAL * s,
                                ORBIT_CRYSTAL * (1 + tick * .3f) * s,
                                ORBIT_CRYSTAL * s);
                    if (h != null && !h.isRemoved()) {
                        float hs = ORBIT_HALO * (1 + tick * .25f) * s;
                        SpellKit.poseItem(h, new Quaternionf().rotateX(1.15f).rotateZ(tick * .8f), hs, hs, hs);
                    }
                });
            }
            SpellKit.dropLater(d, 6);
            SpellKit.dropLater(h, 6);
        }
        o.orbs.clear();
        o.halos.clear();
        sound(o.level, o.owner.position(), SoundEvents.AMETHYST_BLOCK_CHIME, .8f, .9f);
    }
}
