package lightborn;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.EnderDragonPart;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Casting, cooldowns, and what each spell does. Server side only; a cast starts from StaffItem.use (right-click). */
public final class Spells {
    private Spells() {}

    /** Arcane Bolts and Fireballs in flight ({@link ArcaneSpells}, {@link FireSpells}). */
    static final List<Projectile> PROJECTILES = new ArrayList<>();
    /** Set while a spell hit is being applied, so damage numbers can show crits. */
    static boolean critHit;

    // ---- Casting ----

    /**
     * Casts the spell of {@code tome} (the off-hand stack). Needs a staff in the main hand, the tome off cooldown
     * and enough mana. The cooldown lives on the tome item (vanilla item cooldowns, drawn over the slot); tomes never
     * wear. The tome's {@link SpellUpgrades} set
     * its mana cost, cooldown and power here; each spell reads its own upgraded numbers in {@link #performNow}.
     */
    public static boolean cast(ServerPlayer player, ItemStack tome) {
        return cast(player, tome, StaffItem.chargeTicks(TomeItem.spellOf(tome)));
    }

    static boolean cast(ServerPlayer player, ItemStack tome, int heldTicks) {
        Spell spell = TomeItem.spellOf(tome);
        if (spell == null || !player.isAlive() || player.isSpectator() || Guanyin.locked(player)) return false;
        if (!ModItems.isStaff(player.getMainHandItem()) || LightGear.broken(player.getMainHandItem())) {
            player.sendSystemMessage(
                    Component.literal(
                                    LightGear.broken(player.getMainHandItem())
                                            ? "Your staff is broken: mend it with glowstone dust at an anvil"
                                            : "Hold a staff to cast spells")
                            .withStyle(ChatFormatting.LIGHT_PURPLE),
                    true);
            player.level()
                    .playSound(
                            null,
                            player.getX(),
                            player.getY(),
                            player.getZ(),
                            SoundEvents.UI_BUTTON_CLICK,
                            SoundSource.PLAYERS,
                            0.4f,
                            0.6f);
            return false;
        }
        if (spell == Spell.POOR_MANS_ROSE) return PoorMansRose.arm(player, tome);
        if (spell == Spell.RUNIC_ORBIT && CrystalOrbit.wheeling(player)) return CrystalOrbit.press(player);
        // Echo Step and Return Trip can bypass the cooldown once within their window.
        var mainHand = player.getMainHandItem();
        boolean echo = Perks.free(player, spell);
        if (player.getCooldowns().isOnCooldown(tome) && !echo && !StaffItem.skipsCooldown(player)) return false;
        if (spell.kind == Spell.Kind.ATTACK && spell.baseDamage > 0 && WardCombat.inside(player)) {
            WardCombat.warn(player);
            return false;
        }
        float mana = Progression.mana(player);
        int[] chosen = SpellUpgrades.chosen(tome);
        double cost = echo && spell == Spell.BLINK
                ? 40
                : echo || ArcaneSpells.flowing(player)
                        ? 0
                        : spell.mana
                                * Math.max(.1, 1 + SpellUpgrades.total(spell, chosen, SpellUpgrades.Stat.COST))
                                * workStaffManaMultiplier(player, spell)
                                * LightGearPerks.staffManaMultiplier(mainHand);
        if (mana < cost) {
            player.sendSystemMessage(
                    Component.literal(
                                    "Not enough mana (" + spell.label + " needs " + Math.round(cost * 10) / 10.0 + ")")
                            .withStyle(ChatFormatting.AQUA),
                    true);
            player.level()
                    .playSound(
                            null,
                            player.getX(),
                            player.getY(),
                            player.getZ(),
                            SoundEvents.UI_BUTTON_CLICK,
                            SoundSource.PLAYERS,
                            0.4f,
                            0.6f);
            return false;
        }
        var staff = player.getMainHandItem();
        var charge = LightGearPerks.spellCharge(staff, spell);
        double basePower = damage(player, spell)
                * Math.max(.1, 1 + SpellUpgrades.total(spell, chosen, SpellUpgrades.Stat.POWER))
                * (charge == null ? 1 : charge.power());
        if (!CastContext.perform(player, spell, tome, basePower, false, heldTicks, () -> perform(player, spell)))
            return false;
        if (charge != null) charge.commit(staff);
        // From the mana left after the cast, so mana a spell gave back as it landed (Mana Leech) is kept.
        Progression.setMana(player, (float) Math.max(0, Progression.mana(player) - cost));
        ArcaneSpells.afterCast(player, spell, tome, basePower, heldTicks); // Twincast
        StormRod.feed(player, spell);
        LightGearPerks.afterCast(player);
        if (echo) {
            Perks.spendFree(player, spell);
            return true;
        }
        if (spell == Spell.BLINK && SpellUpgrades.perk(player, spell, "Echo Step"))
            Perks.grantFree(player, spell, Perks.ECHO_TICKS);
        int cooldown = ArcaneSpells.cooldown(player, spell, cooldownTicks(player, spell, tome)); // Rushing Waters
        if (cooldown > 0) player.getCooldowns().addCooldown(tome, cooldown);
        return true;
    }

    /** Twincast's echo: the spell again, from a copy of the tome, at the given power, with no mana or cooldown. */
    static void recast(
            ServerPlayer player, Spell spell, ItemStack tome, double power, int heldTicks, double staffMultiplier) {
        CastContext.perform(player, spell, tome, power, true, heldTicks, staffMultiplier, () -> perform(player, spell));
    }

    /** The tome's cooldown: the spell's own, shortened by its cooldown upgrades and the player's Cooldown Speed. */
    public static int cooldownTicks(ServerPlayer player, Spell spell, ItemStack tome) {
        if (StaffItem.skipsCooldown(player)) return 0;
        double base = spell.cooldownTicks
                * Math.max(.1, 1 + SpellUpgrades.total(spell, SpellUpgrades.chosen(tome), SpellUpgrades.Stat.COOLDOWN));
        if (base <= 0) return 0;
        if (SpellSchools.school(spell) == SpellSchools.School.TRAVEL
                && ModItems.staffSchool(player.getMainHandItem().getItem()) == SpellSchools.School.TRAVEL)
            base *= 1 - ModItems.SCHOOL_STAFF_BONUS;
        return (int) Math.max(4, Math.round(base / player.getAttributeValue(ModAttributes.COOLDOWN_SPEED)));
    }

    static double workStaffManaMultiplier(Player player, Spell spell) {
        return SpellSchools.school(spell) == SpellSchools.School.WORK
                        && ModItems.staffSchool(player.getMainHandItem().getItem()) == SpellSchools.School.WORK
                ? 1 - ModItems.SCHOOL_STAFF_BONUS
                : 1;
    }

    /** Damage before crit and upgrades, including the equipped staff's school bonus. */
    public static double damage(Player player, Spell spell) {
        return spell.baseDamage
                * Balance.SPELL_DAMAGE
                * player.getAttributeValue(ModAttributes.SPELL_POWER)
                * staffDamageMultiplier(player, spell);
    }

    static double staffDamageMultiplier(Player player, Spell spell) {
        var school = ModItems.staffSchool(player.getMainHandItem().getItem());
        if (school == null || school == SpellSchools.School.WORK || school == SpellSchools.School.TRAVEL) return 1;
        return school == SpellSchools.school(spell) || school == SpellSchools.damageElement(spell)
                ? 1 + ModItems.SCHOOL_STAFF_BONUS
                : 1;
    }

    static void withSpell(Spell spell, Runnable action) {
        var old = CONTEXT.get();
        CONTEXT.set(spell);
        try {
            action.run();
        } finally {
            CONTEXT.set(old);
        }
    }

    static final ThreadLocal<Spell> CONTEXT = new ThreadLocal<>();

    private static boolean perform(ServerPlayer p, Spell spell) {
        var old = CONTEXT.get();
        CONTEXT.set(spell);
        try {
            boolean done = performNow(p, spell);
            if (done) CastPerks.after(p, spell);
            if (done && spell != Spell.STORMCLOUD && SpellSchools.school(spell) == SpellSchools.School.STORM)
                StormSpells.feedClouds(p);
            return done;
        } finally {
            CONTEXT.set(old);
        }
    }

    /** Casts through the spell's school ({@link SpellSchools}); true when it took effect. */
    private static boolean performNow(ServerPlayer p, Spell spell) {
        double dmg = CastContext.power(p, spell, damage(p, spell));
        return SpellSchools.perform(p.level(), p, spell, dmg);
    }

    static void sound(ServerLevel level, Entity at, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, at.getX(), at.getY(), at.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
    }

    // ---- Targets and hits ----

    /** Direct hits may hit any creature except players, pets, villagers, armour stands and the caster's thralls. */
    static boolean canHitDirect(ServerPlayer caster, Entity e) {
        if (!(e instanceof LivingEntity living) || !living.isAlive() || e == caster) return false;
        if (e instanceof Player || e instanceof ArmorStand || e instanceof AbstractVillager) return false;
        if (e instanceof LightDragon d && d.role() != 1 || Monsters.isAtmosphericProp(e)) return false;
        if (e instanceof Taunt.Totem) return false; // a Taunt totem is on the players' side
        if (SummonSpells.thrallOwner(e) == caster) return false; // Your own thrall or Giant Golem.
        return !(e instanceof OwnableEntity own && own.getOwner() != null);
    }

    /** Area hits (nova, blast, meteor, chain jumps) hit the same creatures as direct ones, animals included. */
    static boolean canHitArea(ServerPlayer caster, Entity e) {
        return canHitDirect(caster, e);
    }

    /** Applies spell damage with crit roll. Spell damage ignores invulnerability frames and armour. */
    static void hit(ServerPlayer caster, LivingEntity target, double amount) {
        hit(caster, target, amount, (EnderDragonPart) null);
    }

    private static void hit(ServerPlayer caster, LivingEntity target, double amount, EnderDragonPart part) {
        ServerLevel level = caster.level();
        var source = level.damageSources().indirectMagic(caster, caster);
        if (WardCombat.prevents(target, source)) return;
        amount = Perks.beforeHit(caster, target, CONTEXT.get(), amount);
        StoryBosses.hit(caster, target, CONTEXT.get(), amount);
        if (LightDragons.night(level) && caster.getMainHandItem().is(LightGear.ITEMS.get(5)))
            StoryGlow.place(level, target.blockPosition());
        boolean crit = level.getRandom().nextDouble() < caster.getAttributeValue(ModAttributes.SPELL_CRIT);
        if (crit) amount *= caster.getAttributeValue(ModAttributes.CRIT_DAMAGE);
        // 26.3 keeps the hurt cooldown in LivingEntity.damageCooldownTime (Entity.invulnerableTime no longer gates
        // hits): inside it a new hit only deals what it exceeds the last one by. A spell hit neither waits for it nor
        // leaves one behind (2026-12-11): it left its own half second, so the next burn tick or sword blow dealt only
        // what it exceeded the spell hit by (Fire Infusion's bonus vanished into its own fire; a blow after a bolt
        // was cut short).
        int cooldown = target.damageCooldownTime;
        var memory = (lightborn.mixin.HurtMemoryAccessor) target;
        float lastHurt = memory.lightborn$lastHurt();
        target.damageCooldownTime = 0;
        critHit = crit;
        boolean alive = target.isAlive();
        try {
            if (part == null) target.hurtServer(level, source, (float) amount);
            else part.hurtServer(level, source, (float) amount);
        } finally {
            critHit = false;
            target.damageCooldownTime = cooldown;
            memory.lightborn$setLastHurt(lastHurt);
        }
        boolean killed = alive && target.isDeadOrDying();
        if (killed) TomeAwakening.killed(caster, target, CONTEXT.get());
        Perks.afterHit(caster, target, CONTEXT.get(), amount, killed);
        if (crit)
            level.sendParticles(
                    ParticleTypes.ENCHANTED_HIT,
                    target.getX(),
                    target.getY() + target.getBbHeight() * 0.6,
                    target.getZ(),
                    12,
                    0.3,
                    0.3,
                    0.3,
                    0.3);
    }

    static void hit(ServerPlayer caster, LivingEntity target, double amount, Spell school) {
        withSpell(school, () -> hit(caster, target, amount));
    }

    static void hit(ServerPlayer caster, LivingEntity target, double amount, Spell school, CastContext.Cast cast) {
        if (cast == null) hit(caster, target, amount, school);
        else CastContext.resume(cast, () -> hit(caster, target, amount, school));
    }

    static void areaHit(ServerPlayer caster, Vec3 center, double radius, double amount, Consumer<LivingEntity> extra) {
        areaHit(caster, center, radius, amount, extra, entity -> true);
    }

    private static void areaHit(
            ServerPlayer caster,
            Vec3 center,
            double radius,
            double amount,
            Consumer<LivingEntity> extra,
            Predicate<LivingEntity> eligible) {
        areaHit(caster, center, radius, amount, extra, eligible, false);
    }

    private static void areaHit(
            ServerPlayer caster,
            Vec3 center,
            double radius,
            double amount,
            Consumer<LivingEntity> extra,
            Predicate<LivingEntity> eligible,
            boolean byHitbox) {
        ServerLevel level = caster.level();
        for (LivingEntity e : level.getEntitiesOfClass(
                LivingEntity.class,
                new AABB(center, center).inflate(radius),
                e -> eligible.test(e) && canHitArea(caster, e))) {
            double distance = byHitbox ? e.getBoundingBox().distanceToSqr(center) : e.distanceToSqr(center);
            if (distance > radius * radius) continue;
            hit(caster, e, amount);
            if (extra != null) extra.accept(e);
        }
    }

    /** A flat ring of particles, one roughly every block of its edge, so a spell's reach shows on the ground. */
    static void ring(ServerLevel level, Vec3 c, double radius, ParticleOptions particle) {
        int n = Math.max(16, (int) (radius * 2 * Math.PI));
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n;
            level.sendParticles(
                    particle, c.x + Math.cos(a) * radius, c.y, c.z + Math.sin(a) * radius, 1, 0, 0.05, 0, 0.01);
        }
    }

    // ---- Farming ----

    /** Positions in a flat cylinder round the caster's feet: radius {@code r}, two blocks down and up. */
    static Iterable<BlockPos> around(ServerPlayer p, int r) {
        BlockPos c = p.blockPosition();
        List<BlockPos> out = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(c.offset(-r, -2, -r), c.offset(r, 2, r))) {
            int dx = pos.getX() - c.getX(), dz = pos.getZ() - c.getZ();
            if (dx * dx + dz * dz <= r * r + r) out.add(pos.immutable());
        }
        return out;
    }

    /** The creature the player is looking at (generous aim cone), up to {@code range} blocks, not behind walls. */
    public static LivingEntity lookTarget(ServerPlayer p, double range) {
        return lookTarget(p, range, e -> true);
    }

    static LivingEntity lookTarget(ServerPlayer p, double range, java.util.function.Predicate<LivingEntity> eligible) {
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        ServerLevel level = p.level();
        BlockHitResult wall = level.clip(new ClipContext(
                eye, eye.add(look.scale(range)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        double max = wall.getType() == HitResult.Type.MISS
                ? range
                : wall.getLocation().distanceTo(eye) + 0.5;
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        Vec3 end = eye.add(look.scale(max));
        AABB area = p.getBoundingBox().expandTowards(look.scale(max)).inflate(2);
        for (LivingEntity e :
                level.getEntitiesOfClass(LivingEntity.class, area, e -> canHitDirect(p, e) && eligible.test(e))) {
            Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
            double along = to.dot(look);
            double score = Double.POSITIVE_INFINITY;
            if (along > 0 && along <= max) {
                double off = to.subtract(look.scale(along)).length();
                double allowed = 1.2 + e.getBbWidth() / 2 + along * 0.03;
                if (off <= allowed) score = off + along * 0.05;
            }
            // Giant bosses (world/Cosmic/roamers): a look ray hitting their surface within range always counts, even
            // when their centre sits deeper inside than {@code max} (owner, 2026-12-14: Smite missed Cosmic bosses).
            if (e.getBbWidth() >= 4 || e.getBbHeight() >= 4) {
                AABB box = e.getBoundingBox().inflate(1.2);
                double hitDist = box.contains(eye)
                        ? 0
                        : box.clip(eye, end).map(h -> h.distanceTo(eye)).orElse(Double.POSITIVE_INFINITY);
                if (hitDist <= max) score = Math.min(score, hitDist * 0.05);
            }
            if (score < bestScore) {
                bestScore = score;
                best = e;
            }
        }
        // Also ray-clip against live world and Cosmic bosses' solid body parts (roots, canopy, pylons, shrines) so
        // aiming at any visible part of a colossus within range locks on cleanly.
        for (WorldBossBodies.Body body : WorldBossBodies.live(level)) {
            if (!(body.self() instanceof LivingEntity e) || !canHitDirect(p, e) || !eligible.test(e)) continue;
            double hitDist = WorldBossBodies.clipBody(body, eye, end);
            if (hitDist <= max) {
                double score = hitDist * 0.05;
                if (score < bestScore) {
                    bestScore = score;
                    best = e;
                }
            }
        }
        return best;
    }

    // ---- Projectiles (simulated server side, drawn with particles) ----

    static final class Projectile {
        final ServerPlayer owner;
        final Spell spell;
        final ServerLevel level;
        final Display.ItemDisplay model;
        Vec3 pos;
        final Vec3 vel;
        final CastContext.Cast cast;
        final double damage;
        final double radius;
        int life, age;
        int pierce, heat, burnSeconds = 4;
        java.util.Set<LivingEntity> freezeAttempts;
        final java.util.Set<LivingEntity> pierced = new java.util.HashSet<>();

        Projectile(ServerPlayer owner, Spell spell, Vec3 pos, Vec3 vel, double damage, double radius, int life) {
            this.owner = owner;
            this.spell = spell;
            this.level = owner.level();
            this.model = switch (spell) {
                case BONESTORM -> ChaosSpells.boneDisplay(level, pos, vel.normalize());
                case FROSTBOLT -> FrostSpells.frostboltDisplay(level, pos);
                case EMBER_FUSILLADE -> FireSpells.emberDisplay(level, pos, .42f);
                default -> null;
            };
            this.cast = switch (spell) {
                case BONESTORM, EYE_OF_WINTER, FROSTBOLT, EMBER_FUSILLADE -> CastContext.current();
                default -> CastContext.elemental();
            };
            this.pos = pos;
            this.vel = vel;
            this.damage = damage;
            this.radius = radius;
            this.life = life;
        }
    }

    static void tickProjectiles() {
        for (Iterator<Projectile> it = PROJECTILES.iterator(); it.hasNext(); ) {
            Projectile pr = it.next();
            if (pr.owner.isRemoved() || pr.owner.level() != pr.level || --pr.life < 0) {
                SpellKit.drop(pr.model);
                it.remove();
                continue;
            }
            ServerLevel level = pr.level;
            Vec3 next = pr.pos.add(pr.vel);
            BlockHitResult block = level.clip(
                    new ClipContext(pr.pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, pr.owner));
            Vec3 end = block.getType() == HitResult.Type.MISS ? next : block.getLocation();
            if (pr.spell == Spell.FROSTBOLT) {
                pr.heat = Math.max(pr.heat, FireSpells.passingHeat(pr.owner, pr.pos, end));
                trail(level, pr, pr.pos, end);
                FrostSpells.pierceFrostbolt(pr, end);
                if (block.getType() == HitResult.Type.MISS) {
                    pr.pos = end;
                    if (pr.model != null) pr.model.setPos(end.x, end.y, end.z);
                } else {
                    impact(level, pr, end, null);
                    SpellKit.drop(pr.model);
                    it.remove();
                }
                continue;
            }
            LivingEntity struck = null;
            EnderDragonPart dragonPart = null;
            boolean fireball = pr.spell == Spell.FIREBALL;
            double bestDist = Double.MAX_VALUE;
            AABB sweep = new AABB(pr.pos, end).inflate(0.6);
            for (LivingEntity e : level.getEntitiesOfClass(
                    LivingEntity.class,
                    sweep,
                    e -> (!fireball || !(e instanceof EnderDragon))
                            && canHitDirect(pr.owner, e)
                            && !pr.pierced.contains(e))) {
                var clip = e.getBoundingBox().inflate(0.35).clip(pr.pos, end);
                if (clip.isPresent()) {
                    double d = clip.get().distanceToSqr(pr.pos);
                    if (d < bestDist) {
                        bestDist = d;
                        struck = e;
                    }
                }
            }
            if (fireball) {
                for (var dragon : nearbyDragons(pr.owner, sweep)) {
                    for (var part : dragon.getSubEntities()) {
                        var bounds = part.getBoundingBox().inflate(.35);
                        Vec3 impactAt = bounds.contains(pr.pos)
                                ? pr.pos
                                : bounds.clip(pr.pos, end).orElse(null);
                        if (impactAt == null) continue;
                        double distance = impactAt.distanceToSqr(pr.pos);
                        if (distance >= bestDist) continue;
                        bestDist = distance;
                        struck = dragon;
                        dragonPart = part;
                    }
                }
            }
            Vec3 heatEnd = struck == null || pr.pierce > 0
                    ? end
                    : pr.pos.add(end.subtract(pr.pos).normalize().scale(Math.sqrt(bestDist)));
            pr.heat = Math.max(pr.heat, FireSpells.passingHeat(pr.owner, pr.pos, heatEnd));
            trail(level, pr, pr.pos, end);
            if (struck != null) {
                Vec3 at = dragonPart == null ? struck.position().add(0, struck.getBbHeight() * 0.5, 0) : heatEnd;
                impact(level, pr, at, struck, dragonPart);
                if (pr.pierce > 0 && block.getType() == HitResult.Type.MISS) {
                    // Arcane Lance: flies on through, never striking the same creature twice.
                    pr.pierce--;
                    pr.pierced.add(struck);
                    pr.pos = next;
                } else {
                    SpellKit.drop(pr.model);
                    it.remove();
                    continue;
                }
            } else if (block.getType() != HitResult.Type.MISS) {
                impact(level, pr, end, null);
                SpellKit.drop(pr.model);
                it.remove();
                continue;
            } else {
                pr.pos = next;
            }
            if (pr.model != null) pr.model.setPos(pr.pos.x, pr.pos.y, pr.pos.z);
        }
    }

    private static void trail(ServerLevel level, Projectile pr, Vec3 a, Vec3 b) {
        StoryGlow.projectile(level, b, ++pr.age);
        if (pr.spell == Spell.FROSTBOLT) {
            FrostSpells.frostboltTrail(pr, b);
            return;
        }
        if (pr.spell == Spell.EMBER_FUSILLADE) {
            FireSpells.emberTrail(pr, b);
            return;
        }
        int steps = pr.spell == Spell.EYE_OF_WINTER ? 2 : 4;
        Vec3 eye = pr.owner.getEyePosition();
        for (int i = 0; i < steps; i++) {
            Vec3 p = a.lerp(b, (double) i / steps);
            // Nothing right at the caster's eyes: up close, trail particles fill the screen.
            if (p.distanceToSqr(eye) < 2.5 * 2.5) continue;
            if (pr.heat > 0 && i % 2 == 0)
                level.sendParticles(ParticleTypes.FLAME, p.x, p.y, p.z, 1, .05, .05, .05, .015);
            if (pr.spell == Spell.EYE_OF_WINTER) {
                level.sendParticles(new DustParticleOptions(0xCAEFFF, .45f), p.x, p.y, p.z, 1, .01, .012, .01, 0);
            } else if (pr.spell == Spell.BONESTORM) {
                level.sendParticles(new DustParticleOptions(0x91D7AB, .8f), p.x, p.y, p.z, 1, .02, .02, .02, 0);
            } else if (pr.spell == Spell.ARCANE_BOLT) {
                level.sendParticles(new DustParticleOptions(0xB98CFF, 1.3f), p.x, p.y, p.z, 1, 0.02, 0.02, 0.02, 0);
                if (i == 0) level.sendParticles(ParticleTypes.END_ROD, p.x, p.y, p.z, 1, 0.03, 0.03, 0.03, 0.005);
            } else {
                level.sendParticles(ParticleTypes.FLAME, p.x, p.y, p.z, 2, 0.08, 0.08, 0.08, 0.01);
                if (i % 2 == 0) level.sendParticles(ParticleTypes.SMOKE, p.x, p.y, p.z, 1, 0.05, 0.05, 0.05, 0.005);
            }
        }
    }

    static void impact(ServerLevel level, Projectile pr, Vec3 at, LivingEntity struck) {
        impact(level, pr, at, struck, null);
    }

    private static void impact(
            ServerLevel level, Projectile pr, Vec3 at, LivingEntity struck, EnderDragonPart dragonPart) {
        var old = CONTEXT.get();
        CONTEXT.set(pr.spell);
        try {
            if (pr.cast == null) impactNow(level, pr, at, struck, dragonPart);
            else CastContext.resume(pr.cast, () -> impactNow(level, pr, at, struck, dragonPart));
        } finally {
            CONTEXT.set(old);
        }
    }

    private static void impactNow(
            ServerLevel level, Projectile pr, Vec3 at, LivingEntity struck, EnderDragonPart dragonPart) {
        if (pr.spell == Spell.FROSTBOLT) {
            FrostSpells.frostboltImpact(pr, at, struck);
            return;
        }
        if (pr.spell == Spell.EMBER_FUSILLADE) {
            FireSpells.emberImpact(pr, at, struck);
            return;
        }
        if (pr.spell == Spell.EYE_OF_WINTER || pr.spell == Spell.BONESTORM) {
            boolean frost = pr.spell == Spell.EYE_OF_WINTER;
            StoryGlow.near(level, at, 13, 8);
            level.sendParticles(
                    frost ? new DustParticleOptions(0xC9EDFF, .5f) : ParticleTypes.CRIT,
                    at.x,
                    at.y,
                    at.z,
                    frost ? 4 : 7,
                    .16,
                    .17,
                    .16,
                    .027);
            if (struck == null) return;
            if (pr.heat > 0) struck.igniteForSeconds(3);
            double damage = pr.damage * (pr.heat == 2 ? 1.25 : 1);
            if (frost) FrostSpells.winterShardHit(pr.owner, struck, damage, pr.freezeAttempts);
            else ChaosSpells.boneHit(pr.owner, struck, damage);
            return;
        }
        StoryGlow.near(level, at, 15, 60);
        int burn = Math.max(pr.burnSeconds, pr.heat > 0 ? 3 : 0);
        double damage = pr.damage * (pr.heat == 2 ? 1.25 : 1);
        if (struck != null && pr.heat > 0) struck.igniteForSeconds(3);
        if (pr.spell == Spell.BLAZE_FORM) {
            level.sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 16, 0.25, 0.25, 0.25, 0.04);
            level.sendParticles(ParticleTypes.LAVA, at.x, at.y, at.z, 2, 0.2, 0.2, 0.2, 0);
            level.playSound(null, at.x, at.y, at.z, SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.8f, 1.3f);
            if (pr.radius > 0) {
                // The ball bursts and burns everything round where it lands (wider with Bursting Flame).
                level.sendParticles(
                        ParticleTypes.FLAME, at.x, at.y, at.z, 30, pr.radius / 2.5, 0.3, pr.radius / 2.5, 0.03);
                areaHit(pr.owner, at, pr.radius, damage, e -> e.igniteForSeconds(burn));
            }
            if (struck != null && (pr.radius <= 0 || !canHitArea(pr.owner, struck))) {
                hit(pr.owner, struck, damage);
                struck.igniteForSeconds(burn);
            }
        } else if (pr.spell == Spell.ARCANE_BOLT) {
            ParticleOptions burst = new DustParticleOptions(0xD4B8FF, 1.5f);
            level.sendParticles(burst, at.x, at.y, at.z, 14, 0.25, 0.25, 0.25, 0.05);
            level.sendParticles(ParticleTypes.WITCH, at.x, at.y, at.z, 6, 0.2, 0.2, 0.2, 0.05);
            level.playSound(
                    null, at.x, at.y, at.z, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 0.8f, 1.5f);
            if (struck != null) hit(pr.owner, struck, damage);
        } else {
            level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z, 3, 0.6, 0.6, 0.6, 0);
            // Flames stay inside the blast radius so the visual matches the area that takes damage.
            level.sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 60, pr.radius / 2.5, 0.4, pr.radius / 2.5, 0.03);
            Bosses.ring(
                    level, new Vec3(at.x, at.y - 0.4, at.z), pr.radius, new DustParticleOptions(0xFF7A1A, 1.0f), 28);
            level.sendParticles(ParticleTypes.LAVA, at.x, at.y, at.z, 8, 0.5, 0.3, 0.5, 0);
            level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 1.2f, 1.3f);
            areaHit(
                    pr.owner,
                    at,
                    pr.radius,
                    damage,
                    e -> e.igniteForSeconds(burn),
                    e -> pr.spell != Spell.FIREBALL || !(e instanceof EnderDragon),
                    pr.spell == Spell.FIREBALL);
            if (pr.spell == Spell.FIREBALL) fireballDragonBlast(pr.owner, at, pr.radius, damage, dragonPart);
            if (pr.spell == Spell.FIREBALL && SpellUpgrades.perk(pr.owner, Spell.FIREBALL, "Lingering Flames"))
                Perks.firePatch(pr.owner, Spell.FIREBALL, at, pr.radius, 80, pr.damage * .2);
            // The direct target is hit even if it is a non-hostile creature the player aimed at.
            if (struck != null && !canHitArea(pr.owner, struck)) hit(pr.owner, struck, damage);
        }
    }

    /** A dragon's head, wings and tail can be outside the explosion even when its parent entity is nearby. */
    private static void fireballDragonBlast(
            ServerPlayer caster, Vec3 at, double radius, double damage, EnderDragonPart direct) {
        for (var dragon : nearbyDragons(caster, new AABB(at, at).inflate(radius))) {
            if (direct != null && direct.parentMob == dragon) {
                hit(caster, dragon, damage, direct);
                continue;
            }
            EnderDragonPart closest = null;
            double distance = radius * radius;
            for (var part : dragon.getSubEntities()) {
                double candidate = part.getBoundingBox().distanceToSqr(at);
                if (candidate > distance) continue;
                distance = candidate;
                closest = part;
            }
            if (closest != null) hit(caster, dragon, damage, closest);
        }
    }

    private static List<EnderDragon> nearbyDragons(ServerPlayer caster, AABB area) {
        // The parent is indexed by its own box, even when only a far wing or tail intersects the spell.
        return caster.level().getEntitiesOfClass(EnderDragon.class, area.inflate(24), e -> canHitDirect(caster, e));
    }

    /**
     * A spell projectile of {@code spell}'s look (Arcane Bolt's light, Blaze Form's fire) from {@code from}, flying
     * {@code vel} a tick for {@code life} ticks; returned so the caller can set its pierce.
     */
    static Projectile shoot(ServerPlayer p, Spell spell, Vec3 from, Vec3 vel, double dmg, double radius, int life) {
        var pr = new Projectile(p, spell, from, vel, dmg, radius, life);
        PROJECTILES.add(pr);
        return pr;
    }

    /** Clears a player's spell cooldowns (between self-test casts). */
    static void forget(ServerPlayer player) {
        for (var tome : ModItems.TOMES.values())
            player.getCooldowns().removeCooldown(player.getCooldowns().getCooldownGroup(new ItemStack(tome)));
    }

    static int liveProjectiles() {
        return PROJECTILES.size();
    }
}
