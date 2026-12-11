package lightborn;

import static lightborn.SelfTest.caster;
import static lightborn.SelfTest.check;
import static lightborn.SelfTest.level;
import static lightborn.SpellTestKit.*;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The light school's spells ({@link LightSpells}), each cast for real by the test player on the
 * spell field, facing east.
 */
final class SelfTestLightSpells {
    private SelfTestLightSpells() {}

    static void run() {
        try {
            sunbeam();
            guanyin();
            wisps();
            haloDisc();
            starfall();
            lightBridge();
            ward();
            steed();
            lightbrand();
            bladeRing();
            dawnbreak();
            banish();
        } finally {
            clean();
            faceFresh();
        }
    }

    private static void guanyin() {
        faceFresh();
        caster.setPos(caster.position().add(0, 4, 0));
        var mark = caster.position();
        var near = tough(8, 0);
        var far = tough(8, 5);
        var stone = new ItemStack(Spellstone.ITEM);
        var tome = new ItemStack(ModItems.TOMES.get(Spell.GUANYIN));
        var crit = caster.getAttribute(ModAttributes.SPELL_CRIT);
        var noCrit = ModItems.id("selftest_guanyin_no_crit");
        crit.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                noCrit, -1, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
        try {
            Spellstone.store(stone, java.util.List.of(ItemStack.EMPTY, tome));
            caster.setItemInHand(InteractionHand.OFF_HAND, stone);
            caster.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.STARTER_STAFF));
            Progression.setMana(caster, 100);
            Spellstone.cast(caster, 1, Spellstone.BEGIN_GUANYIN);
            boolean started = Guanyin.locked(caster) && Progression.mana(caster) == 100;
            caster.move(MoverType.SELF, new Vec3(2, -2, 0));
            check(
                    "guanyin_prevents_motion_and_gravity",
                    started && caster.position().equals(mark) && caster.getGravity() == 0 && !caster.isNoGravity(),
                    caster.position());
            holdGuanyin(59);
            boolean windup = near.getHealth() == near.getMaxHealth() && Progression.mana(caster) == 85.25;
            holdGuanyin(1);
            check(
                    "guanyin_first_launch_at_three_seconds",
                    windup && Progression.mana(caster) == 83 && near.getHealth() == near.getMaxHealth(),
                    Progression.mana(caster));
            holdGuanyin(4);
            check(
                    "guanyin_palm_strikes_where_aimed_and_pays_mana",
                    // A palm is its base at neutral Spell Power (owner retune 2026-12-11: 3.4; it was 3.5, then 1.3).
                    Math.abs(near.getHealth() - (near.getMaxHealth() - Spell.GUANYIN.baseDamage * Balance.SPELL_DAMAGE))
                                    < .01
                            && far.getHealth() == far.getMaxHealth()
                            && Progression.mana(caster) == 82,
                    near.getHealth() + "/" + far.getHealth() + ", mana " + Progression.mana(caster));
            Progression.setMana(caster, 100);
            holdGuanyin(126);
            float beforeRamp = near.getHealth();
            holdGuanyin(10);
            float rampDamage = beforeRamp - near.getHealth();
            Progression.setMana(caster, 100);
            holdGuanyin(110);
            float beforeFlurry = near.getHealth();
            Progression.setMana(caster, 100);
            holdGuanyin(10);
            check(
                    "guanyin_channels_past_old_limit_and_ramps_to_ten_palms_per_second",
                    Guanyin.locked(caster)
                            && rampDamage < 5 * Spell.GUANYIN.baseDamage * Balance.SPELL_DAMAGE - .01
                            && Math.abs(beforeFlurry
                                            - near.getHealth()
                                            - 5 * Spell.GUANYIN.baseDamage * Balance.SPELL_DAMAGE)
                                    < .01,
                    rampDamage + " ramp, " + (beforeFlurry - near.getHealth()) + " at full speed");
            Spellstone.cast(caster, 1, Spellstone.END_GUANYIN);
            check(
                    "guanyin_release_restores_gravity_and_retires_figure",
                    !Guanyin.locked(caster)
                            && caster.getGravity() > 0
                            && SpellKit.DISPLAYS.stream()
                                    .noneMatch(d -> d instanceof net.minecraft.world.entity.Display.ItemDisplay item
                                            && item.getItemStack()
                                                            .get(net.minecraft.core.component.DataComponents.ITEM_MODEL)
                                                    != null
                                            && item.getItemStack()
                                                    .get(net.minecraft.core.component.DataComponents.ITEM_MODEL)
                                                    .getPath()
                                                    .startsWith("guanyin_")),
                    null);
            Progression.setMana(caster, 100);
            Spellstone.cast(caster, 1, Spellstone.BEGIN_GUANYIN);
            check(
                    "guanyin_can_recast_without_cooldown",
                    Guanyin.locked(caster)
                            && Progression.mana(caster) == 100
                            && !caster.getCooldowns().isOnCooldown(tome),
                    null);
            Progression.setMana(caster, 0);
            holdGuanyin(1);
            check("guanyin_ends_when_mana_runs_out", !Guanyin.locked(caster) && caster.getGravity() > 0, null);
        } finally {
            crit.removeModifier(noCrit);
            clean();
        }
    }

    private static void holdGuanyin(int ticks) {
        for (int i = 0; i < ticks; i++) {
            Spellstone.cast(caster, 1, Spellstone.HOLD_GUANYIN);
            Guanyin.tick();
        }
    }

    /**
     * The beam pierces both, the undead one no harder (owner, 2026-11-29: the double is gone). A fresh pour starts at
     * 1% of its power; a full charge pours all of it; a pulse sooner than the pace is refused.
     */
    private static void sunbeam() {
        face();
        // Crits off, so the undead zombie and the cow can be held to the very same hit.
        var crit = caster.getAttribute(ModAttributes.SPELL_CRIT);
        var noCrit = ModItems.id("selftest_sunbeam_no_crit");
        crit.addOrReplacePermanentModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                noCrit, -1, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
        double dmg = Spells.damage(caster, Spell.SUNBEAM);
        var zombie = tough(5, 0);
        var cow = mob(EntityTypes.COW, 8, 0);
        float z0 = zombie.getHealth(), c0 = cow.getHealth();
        var motion = zombie.getDeltaMovement();
        boolean beamed = cast(Spell.SUNBEAM);
        // A stream of fire burns; it does not shove (owner, 2026-12-10).
        check(
                "spell_incinerate_does_not_knock_back",
                beamed && zombie.getDeltaMovement().equals(motion),
                motion + " -> " + zombie.getDeltaMovement());
        double low = dmg * LightSpells.BEAM_POWER_LOW;
        double zLost = z0 - zombie.getHealth(), cLost = c0 - cow.getHealth();
        boolean soon = cast(Spell.SUNBEAM); // the same tick: refused, free
        // A pour held for its full 6 seconds.
        var pour = LightSpells.POURS.get(caster);
        pour.pulses = LightSpells.BEAM_FULL - 1;
        pour.last = Scheduler.now() - LightSpells.BEAM_PULSE;
        float z1 = zombie.getHealth();
        boolean full = cast(Spell.SUNBEAM);
        double fullLost = z1 - zombie.getHealth();
        check(
                "spell_incinerate_keeps_the_original_damage_ramp",
                beamed
                        && Math.abs(zLost - low) < 1e-3
                        && Math.abs(cLost - low) < 1e-3
                        && !soon
                        && full
                        && Math.abs(fullLost - dmg * LightSpells.BEAM_POWER_HIGH) < 1e-3,
                "zombie -" + zLost + " cow -" + cLost + " soon=" + soon + " full -" + fullLost + " (pulse " + dmg
                        + ")");
        crit.removeModifier(noCrit);
        clean();
    }

    /** Wisps find their prey and leave the cow be. */
    private static void wisps() {
        face();
        var zombie = mob(EntityTypes.ZOMBIE, 5, 0);
        var cow = mob(EntityTypes.COW, 8, 0);
        float z0 = zombie.getHealth(), cowBefore = cow.getHealth();
        double wispDmg = Spells.damage(caster, Spell.WISPS);
        boolean released = cast(Spell.WISPS);
        int out = LightSpells.live("wisps");
        for (int i = 0; i < 100; i++) LightSpells.tickWisps();
        int still = LightSpells.live("wisps");
        float lost = z0 - zombie.getHealth();
        // Five wisps on one zombie (the cow is no monster, so they leave it be); they keep striking, more blows than
        // there are wisps, and are all still out after five seconds.
        check(
                "spell_wisps_seek_monsters",
                released
                        && out == LightSpells.WISP_COUNT
                        && still == LightSpells.WISP_COUNT
                        && lost > LightSpells.WISP_COUNT * wispDmg + 1e-3
                        && cow.getHealth() == cowBefore,
                "out=" + out + " still out=" + still + " zombie lost " + lost + " (" + wispDmg + " a strike)");
        clean();
    }

    /** The disc cuts going and coming. */
    private static void haloDisc() {
        face();
        var zombie = mob(EntityTypes.ZOMBIE, 5, 0);
        mob(EntityTypes.COW, 8, 0);
        float z0 = zombie.getHealth();
        double discDmg = Spells.damage(caster, Spell.HALO_DISC);
        boolean thrown = cast(Spell.HALO_DISC);
        for (int i = 0; i < 120 && LightSpells.live("discs") > 0; i++) LightSpells.tickDiscs();
        double cut = z0 - zombie.getHealth();
        check(
                "spell_halo_disc_cuts_both_ways_and_returns",
                thrown && LightSpells.live("discs") == 0 && cut >= 2 * discDmg - 1e-3,
                "cut " + cut + " of " + discDmg + " each way");
        clean();
    }

    /** Stars fall over the aimed ground and burst where they land. */
    private static void starfall() {
        face();
        var zombie = mob(EntityTypes.ZOMBIE, 6, 0);
        caster.setXRot(30f); // at the ground ahead
        boolean cast = cast(Spell.STARFALL);
        caster.setXRot(0f);
        float before = zombie.getHealth();
        LightSpells.launch(caster, zombie.position(), Spells.damage(caster, Spell.STARFALL), LightSpells.STAR_BURST);
        for (int i = 0; i < LightSpells.STAR_FALL; i++) LightSpells.tickStars();
        check("spell_starfall_rains_stars", cast && zombie.getHealth() < before, zombie.getHealth() + "/" + before);
    }

    /** The bridge runs over a drop and fades by its own tick. */
    private static void lightBridge() {
        face();
        var ground = caster.blockPosition();
        LightSpells.instant = true; // the bridge's steps at once, not over a few ticks
        // On a pillar three blocks up, so the path runs out over open air.
        var pillar = ground.above(2);
        BlockState was = level.getBlockState(pillar);
        level.setBlockAndUpdate(pillar, Blocks.STONE.defaultBlockState());
        caster.setPos(pillar.getX() + .5, pillar.getY() + 1, pillar.getZ() + .5);
        boolean bridged = cast(Spell.LIGHT_BRIDGE);
        var path = conjured(pillar, LightSpells.BRIDGE_LENGTH + 2);
        boolean light = path.stream().allMatch(c -> level.getBlockState(c).is(ConjuredBlock.LIGHT));
        for (var c : path) level.getBlockState(c).tick(level, c, level.getRandom());
        level.setBlockAndUpdate(pillar, was);
        check(
                "spell_light_bridge_spans_the_air",
                bridged
                        && path.size() >= 10
                        && light
                        && conjured(pillar, LightSpells.BRIDGE_LENGTH + 2).isEmpty(),
                "path=" + path.size());
        clean();
        face();
    }

    /** The ward thrusts a monster out and stops a monster's shot. */
    private static void ward() {
        face();
        var zombie = mob(EntityTypes.ZOMBIE, 2, 0);
        var skeleton = mob(EntityTypes.SKELETON, 12, 0);
        boolean domed = cast(Spell.SANCTUARY);
        var arrow = new net.minecraft.world.entity.projectile.arrow.Arrow(
                level, caster.getX() + 2, caster.getY() + 1, caster.getZ(), new ItemStack(Items.ARROW), null);
        arrow.setOwner(skeleton);
        level.addFreshEntity(arrow);
        LightSpells.tickDomes();
        boolean thrust = zombie.position().distanceTo(caster.position()) >= LightSpells.DOME_RADIUS;
        check(
                "spell_sanctuary_keeps_monsters_and_shots_out",
                domed && thrust && arrow.isRemoved(),
                "zombie at " + String.format("%.1f", zombie.position().distanceTo(caster.position())) + " arrow gone="
                        + arrow.isRemoved());
        clean();
    }

    /**
     * The steed comes tame and saddled, as swift as the swiftest horse; a player's blow does nothing to it; left alone,
     * it fades at once and drops nothing (the test's fake player can never ride, so riding is checked in the visual
     * test).
     */
    private static void steed() {
        face();
        boolean called = cast(Spell.SPIRIT_STEED);
        var horse = LightSpells.steedOf(caster);
        boolean ready = horse != null
                && !horse.isRemoved()
                && horse.level().getEntity(horse.getId()) == horse // still in the world after it was added
                && horse.isTamed()
                && horse.isSaddled()
                && horse.getOwner() == caster
                && horse.getItemBySlot(EquipmentSlot.SADDLE).is(Items.SADDLE)
                && Math.abs(horse.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED)
                                - .3375)
                        < 1e-6;
        float hp = horse == null ? 0 : horse.getHealth();
        if (horse != null) horse.hurtServer(level, caster.damageSources().playerAttack(caster), 6);
        boolean unhurt = horse != null && horse.getHealth() == hp;
        for (int i = 0; i <= LightSpells.STEED_IDLE + 1; i++) LightSpells.tickSteeds();
        boolean faded = horse != null && horse.isRemoved() && LightSpells.live("steeds") == 0;
        int saddles = level.getEntitiesOfClass(
                        net.minecraft.world.entity.item.ItemEntity.class,
                        new AABB(caster.blockPosition()).inflate(6),
                        e -> e.getItem().is(Items.SADDLE))
                .size();
        check(
                "spell_light_steed_comes_and_fades",
                called && ready && unhurt && faded && saddles == 0,
                "ready=" + ready + " unhurt=" + unhurt + " faded=" + faded + " saddles=" + saddles);
    }

    /** Fire Infusion covers native ranged hits as well as melee. */
    private static void lightbrand() {
        face();
        double brand = Spells.damage(caster, Spell.LIGHTBRAND);
        var zombie = mob(EntityTypes.ZOMBIE, 2, 0);
        float z0 = zombie.getHealth();
        boolean lit = cast(Spell.LIGHTBRAND);
        var previous = caster.getMainHandItem();
        caster.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        zombie.hurtServer(level, level.damageSources().playerAttack(caster), 1f);
        caster.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, previous);
        float lost = z0 - zombie.getHealth();
        boolean burning = zombie.getRemainingFireTicks() > 0;
        boolean glows = Boolean.TRUE.equals(caster.getAttached(ModData.BRANDED));
        check(
                "spell_lightbrand_burns_your_blows",
                lit
                        && LightSpells.branded(caster)
                        && glows
                        && lost >= brand + .5
                        && burning
                        // 0.35 extra a blow in play (owner retune 2026-12-11; it was 2, then 1.15, then 0.85).
                        && Math.abs(Spell.LIGHTBRAND.baseDamage * Balance.SPELL_DAMAGE - 0.35) < 1e-9
                        && LightSpells.BRAND_TICKS == 3600,
                "lost " + lost + " (brand " + brand + ") burning=" + burning + " glow flag=" + glows);
        // A spell hit leaves no hurt cooldown behind (2026-12-11): the next blow lands whole.
        var fresh = tough(3, 2);
        Spells.hit(caster, fresh, 2.0);
        int left = fresh.damageCooldownTime;
        float h1 = fresh.getHealth();
        fresh.hurtServer(level, level.damageSources().playerAttack(caster), 5f);
        check(
                "spell_hits_leave_no_hurt_cooldown",
                left == 0 && h1 - fresh.getHealth() > 4,
                "cooldown " + left + ", blow after " + (h1 - fresh.getHealth()));
        boolean ranged = true;
        for (var weapon : java.util.List.of(Items.BOW, Items.CROSSBOW, Items.TRIDENT)) {
            var stack = new ItemStack(weapon);
            var arrow = weapon == Items.TRIDENT
                    ? new net.minecraft.world.entity.projectile.arrow.ThrownTrident(level, caster, stack)
                    : new net.minecraft.world.entity.projectile.arrow.Arrow(
                            level, caster, new ItemStack(Items.ARROW), stack);
            arrow.shoot(1, 0, 0, 2, 0);
            var source = weapon == Items.TRIDENT
                    ? level.damageSources().trident(arrow, caster)
                    : level.damageSources().arrow(arrow, caster);
            var target = tough(4, 0);
            target.hurtServer(level, source, 1);
            ranged &= LightSpells.weapon(stack)
                    && target.getMaxHealth() - target.getHealth() >= brand + .5
                    && target.isOnFire();
        }
        var rocket = new net.minecraft.world.entity.projectile.FireworkRocketEntity(
                level, new ItemStack(Items.FIREWORK_ROCKET), caster, caster.getX(), caster.getY(), caster.getZ(), true);
        rocket.shoot(1, 0, 0, 2, 0);
        var rocketTarget = tough(4, 0);
        rocketTarget.hurtServer(level, level.damageSources().fireworks(rocket, caster), 1);
        check(
                "fire_infusion_boosts_bow_crossbow_and_trident",
                ranged && rocketTarget.getMaxHealth() - rocketTarget.getHealth() >= brand + .5,
                "ranged=" + ranged + ", rocket HP=" + rocketTarget.getHealth());

        var types = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE);
        boolean specialMelee = true;
        for (var type : java.util.List.of(
                net.minecraft.world.damagesource.DamageTypes.SPEAR,
                net.minecraft.world.damagesource.DamageTypes.MACE_SMASH)) {
            var stack = new ItemStack(
                    type == net.minecraft.world.damagesource.DamageTypes.SPEAR ? Items.IRON_SPEAR : Items.MACE);
            caster.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack);
            var target = tough(4, 0);
            target.hurtServer(
                    level, new net.minecraft.world.damagesource.DamageSource(types.getOrThrow(type), caster), 1);
            specialMelee &= LightSpells.weapon(stack)
                    && target.getMaxHealth() - target.getHealth() >= brand + .5
                    && target.isOnFire();
        }
        caster.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, previous);
        check("fire_infusion_boosts_spear_and_mace_attacks", specialMelee, "special melee=" + specialMelee);
        clean();
    }

    /** The ring cuts a monster beside you and spares the cow. */
    private static void bladeRing() {
        face();
        double cut = Spells.damage(caster, Spell.BLADE_RING);
        var zombie = mob(EntityTypes.ZOMBIE, 2, 0);
        var cow = mob(EntityTypes.COW, -2, 0);
        float z0 = zombie.getHealth(), c0 = cow.getHealth();
        boolean ring = cast(Spell.BLADE_RING);
        LightSpells.tickRings();
        float lost = z0 - zombie.getHealth();
        check(
                "spell_blade_ring_guards_you",
                ring && lost >= cut - 1e-3 && cow.getHealth() == c0,
                "zombie -" + lost + " (cut " + cut + ") cow -" + (c0 - cow.getHealth()));
        clean();
    }

    /** After the gathering, the sun bursts: the zombie is struck, no harder for being undead, and burns (owner, 2026-11-29). */
    private static void dawnbreak() {
        face();
        double dmg = Spells.damage(caster, Spell.DAWNBREAK);
        var zombie = mob(EntityTypes.ZOMBIE, 6, 0);
        float z0 = zombie.getHealth();
        boolean cast = cast(Spell.DAWNBREAK);
        LightSpells.tickDawns();
        boolean gathering = zombie.getHealth() == z0;
        for (int i = 0; i < LightSpells.DAWN_GATHER; i++) LightSpells.tickDawns();
        float lost = z0 - zombie.getHealth();
        boolean burning = zombie.getRemainingFireTicks() > 0;
        check(
                "spell_dawnbreak_bursts_after_gathering",
                cast && gathering && lost >= Math.min(dmg, z0) - 1e-3 && burning,
                "lost " + lost + " of " + dmg + " burning=" + burning);
        clean();
    }

    /**
     * One huge blow to the one monster looked at, its neighbour untouched. Since 2026-11-29 (owner) the blow is 60 and
     * may kill outright, so a tough target reads it whole.
     */
    private static void banish() {
        faceHealed();
        double dmg = Spells.damage(caster, Spell.BANISH);
        var struck = tough(7, 0);
        var near = mob(EntityTypes.ZOMBIE, 7, 2);
        float r0 = struck.getHealth(), n0 = near.getHealth();
        boolean cast = cast(Spell.BANISH);
        float lost = r0 - struck.getHealth();
        check(
                "spell_smite_strikes_one_hard",
                cast && lost >= dmg - 1e-3 && near.getHealth() == n0,
                "lost " + lost + " of " + dmg + " neighbour lost " + (n0 - near.getHealth()));
        clean();
    }
}
