package lightborn;

import static lightborn.SelfTest.caster;
import static lightborn.SelfTest.check;
import static lightborn.SelfTest.level;
import static lightborn.SpellTestKit.*;

import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

/**
 * The tenth shelf's spells (owner, 2026-12-11: Winter's Breath, Shatter, Thunderpeal, Stormcloud, Tidal Wave,
 * Sinkhole, Worldroot, Cinderseed, Unmake, and Crystal Orbit in Overflow's place), each cast for real by the test player on the spell field, facing
 * east. Crits are off throughout, so hits can be held to their sums.
 */
final class SelfTestTenthShelf {
    private SelfTestTenthShelf() {}

    static void run() {
        // Owner, 2026-12-11: "all schools should have 10 spells", counted by the element a spell's damage belongs to;
        // later the same day schools may grow past ten ("lift freely"), so ten is the floor, not the size.
        var counts = new java.util.EnumMap<SpellSchools.School, Integer>(SpellSchools.School.class);
        for (Spell s : Spell.values()) counts.merge(SpellSchools.damageElement(s), 1, Integer::sum);
        var off = new java.util.ArrayList<String>();
        for (var school : java.util.List.of(
                SpellSchools.School.FIRE,
                SpellSchools.School.FROST,
                SpellSchools.School.STORM,
                SpellSchools.School.NATURE,
                SpellSchools.School.ARCANE))
            if (counts.getOrDefault(school, 0) < 10) off.add(school + "=" + counts.get(school));
        check("elements_and_arcane_hold_at_least_ten_spells_each", off.isEmpty(), off);
        var crit = caster.getAttribute(ModAttributes.SPELL_CRIT);
        var noCrit = ModItems.id("selftest_tenth_shelf_no_crit");
        crit.addOrReplacePermanentModifier(new AttributeModifier(noCrit, -1, AttributeModifier.Operation.ADD_VALUE));
        try {
            wintersBreath();
            thunderpeal();
            stormcloud();
            tidalWave();
            sinkhole();
            worldroot();
            cinderseed();
            crystalOrbit();
            perks();
        } finally {
            crit.removeModifier(noCrit);
            clean();
            faceFresh();
        }
    }

    private static float lost(net.minecraft.world.entity.LivingEntity e) {
        return e.getMaxHealth() - e.getHealth();
    }

    private static void wintersBreath() {
        faceFresh();
        var inCone = tough(5, 0);
        var outside = tough(5, 6);
        boolean cast = cast(Spell.WINTERS_BREATH);
        check(
                "winters_breath_chills_the_cone_only",
                cast && lost(inCone) > 0 && Frostbite.chill(inCone) > 0 && lost(outside) == 0,
                lost(inCone) + " in, " + lost(outside) + " out");
        clean();
    }

    private static void thunderpeal() {
        faceFresh();
        var near = tough(2, 0);
        var far = tough(9, 0);
        boolean cast = cast(Spell.THUNDERPEAL);
        check(
                "thunderpeal_strikes_and_throws_back_what_is_near",
                cast && lost(near) > 0 && near.getDeltaMovement().x > .3 && lost(far) == 0,
                lost(near) + " near, pushed " + near.getDeltaMovement() + ", " + lost(far) + " far");
        clean();
    }

    private static void stormcloud() {
        faceFresh();
        var target = tough(8, 0);
        boolean cast = cast(Spell.STORMCLOUD);
        for (int tick = 0; tick < 41; tick++) StormSpells.tickClouds();
        double strike = Spells.damage(caster, Spell.STORMCLOUD);
        check(
                "stormcloud_strikes_its_target_each_second",
                cast && Math.abs(lost(target) - 2 * strike) < .05 && StormSpells.CLOUDS.size() == 1,
                lost(target) + " after two seconds (a strike " + strike + ")");
        clean();
    }

    private static void tidalWave() {
        faceFresh();
        var target = tough(5, 0);
        var beside = tough(5, 6);
        boolean cast = cast(Spell.TIDAL_WAVE);
        for (int tick = 0; tick < 12; tick++) StormSpells.tickTides();
        check(
                "tidal_wave_strikes_once_and_sweeps_along",
                cast && lost(target) > 0 && target.getDeltaMovement().x > .3 && lost(beside) == 0,
                lost(target) + " struck, moving " + target.getDeltaMovement() + ", " + lost(beside) + " beside");
        clean();
    }

    private static void sinkhole() {
        faceFresh();
        lookDown(6);
        var target = tough(6, 0);
        var walker = tough(14, 0);
        boolean cast = cast(Spell.SINKHOLE);
        float first = lost(target);
        boolean held = target.hasEffect(MobEffects.SLOWNESS)
                && target.getEffect(MobEffects.SLOWNESS).getAmplifier() >= 6;
        boolean walkerSpared = lost(walker) == 0;
        for (int tick = 0; tick < 20; tick++) NatureSpells.tickSinks();
        // Owner, 2026-12-13: a monster that walks in after the pit opens sinks too.
        walker.setPos(target.getX() + .8, target.getY(), target.getZ());
        for (int tick = 0; tick < 6; tick++) NatureSpells.tickSinks();
        boolean walkerHeld = lost(walker) > 0
                && walker.hasEffect(MobEffects.SLOWNESS)
                && walker.getEffect(MobEffects.SLOWNESS).getAmplifier() >= 6;
        for (int tick = 0; tick < 34; tick++) NatureSpells.tickSinks();
        check(
                "sinkhole_holds_then_crushes",
                cast && first > 0 && held && lost(target) > first * 4 && NatureSpells.SINKS.isEmpty(),
                first + " as it opened, " + lost(target) + " once closed, held " + held);
        check(
                "sinkhole_swallows_monsters_that_walk_in",
                cast && walkerSpared && walkerHeld && lost(walker) > first * 4,
                "spared at first " + walkerSpared + ", held after walking in " + walkerHeld + ", lost " + lost(walker));
        clean();
    }

    private static void worldroot() {
        faceFresh();
        var target = tough(8, 0);
        var neighbour = tough(8, 2);
        boolean cast = cast(Spell.WORLDROOT);
        check(
                "worldroot_lifts_the_target_and_its_neighbours",
                cast
                        && lost(target) > 0
                        && lost(neighbour) > 0
                        && target.getDeltaMovement().y > .5
                        && neighbour.getDeltaMovement().y > .5,
                lost(target) + "/" + lost(neighbour) + ", lift " + target.getDeltaMovement().y);
        clean();
    }

    private static void cinderseed() {
        faceFresh();
        var first = tough(8, 0);
        var next = tough(9, 2);
        boolean cast = cast(Spell.CINDERSEED);
        boolean seeded = FireSpells.CINDERS.containsKey(first);
        for (int tick = 0; tick < 60; tick++) FireSpells.tickCinders();
        check(
                "cinderseed_bursts_and_seeds_the_next",
                cast && seeded && lost(first) > 0 && lost(next) > 0 && FireSpells.CINDERS.containsKey(next),
                lost(first) + " first, " + lost(next) + " next, next seeded " + FireSpells.CINDERS.containsKey(next));
        clean();
    }

    /** Tier II and III perks with an outcome a test can hold (owner, 2026-12-11). */
    private static void perks() {
        // Cinderseed's Short Fuse (tier II, third): the seed bursts after 2 seconds, not 3.
        faceFresh();
        var seeded = tough(8, 0);
        boolean cast = castPerk(Spell.CINDERSEED, "Short Fuse");
        for (int tick = 0; tick < 40; tick++) FireSpells.tickCinders();
        check("cinderseed_short_fuse_bursts_at_two_seconds", cast && lost(seeded) > 0, lost(seeded));
        clean();

        // Stormcloud's Downpour (tier III, third): a strike every 0.75 s, so two by 1.55 s where the bare cloud has
        // one.
        faceFresh();
        var soaked = tough(8, 0);
        cast = castPerk(Spell.STORMCLOUD, "Downpour");
        for (int tick = 0; tick < 31; tick++) StormSpells.tickClouds();
        double strike = Spells.damage(caster, Spell.STORMCLOUD);
        check(
                "stormcloud_downpour_strikes_faster",
                cast && Math.abs(lost(soaked) - 2 * strike) < .05,
                lost(soaked) + " (a strike " + strike + ")");
        clean();

        // Crystal Orbit's Overflow (tier III, second): cast with the mana brimming, the volley strikes half as hard
        // again.
        faceFresh();
        var woken = tough(12, 0);
        cast = castPerk(Spell.RUNIC_ORBIT, "Overflow");
        volley();
        check(
                "crystal_orbit_overflow_strikes_harder",
                cast
                        && Math.abs(lost(woken)
                                        - 1.5 * CrystalOrbit.CRYSTALS * Spells.damage(caster, Spell.RUNIC_ORBIT))
                                < .1,
                lost(woken));
        clean();
    }

    /** Lets the crystals rise, hurls them, and follows them until they are gone. */
    private static boolean volley() {
        for (int i = 0; i < CrystalOrbit.READY; i++) SpellShow.tick();
        boolean hurled = CrystalOrbit.press(caster);
        for (int i = 0; i < 60; i++) SpellShow.tick();
        return hurled && SpellShow.running(CrystalOrbit.class).isEmpty();
    }

    /** Every crystal hurled strikes; one that met a shot is spent; and crystals nobody hurls go by themselves. */
    private static void crystalOrbit() {
        faceFresh();
        var target = tough(12, 0);
        boolean cast = cast(Spell.RUNIC_ORBIT);
        double each = Spells.damage(caster, Spell.RUNIC_ORBIT);
        boolean over = volley();
        check(
                "crystal_orbit_hurls_every_crystal",
                cast && over && Math.abs(lost(target) - CrystalOrbit.CRYSTALS * each) < .1,
                lost(target) + " (six crystals " + CrystalOrbit.CRYSTALS * each + "), over " + over);
        clean();

        faceFresh();
        var archer = tough(12, 0);
        cast = cast(Spell.RUNIC_ORBIT);
        for (int i = 0; i < CrystalOrbit.READY; i++) SpellShow.tick();
        var arrow = net.minecraft.world.entity.EntityTypes.ARROW.create(
                level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        arrow.setOwner(archer);
        arrow.setPos(caster.getX() + 3.5, caster.getY() + 1.2, caster.getZ());
        arrow.setDeltaMovement(-1, 0, 0);
        level.addFreshEntity(arrow);
        SpellShow.tick();
        int left = SpellShow.running(CrystalOrbit.class).getFirst().left();
        check(
                "crystal_orbit_blocks_a_shot_with_a_crystal",
                cast && arrow.isRemoved() && left == CrystalOrbit.CRYSTALS - 1,
                "arrow gone " + arrow.isRemoved() + ", crystals left " + left);
        for (int i = 0; i < CrystalOrbit.LIFE + 60; i++) SpellShow.tick();
        check(
                "crystal_orbit_hurls_itself_in_the_end",
                Math.abs(lost(archer) - (CrystalOrbit.CRYSTALS - 1) * each) < .1
                        && SpellShow.running(CrystalOrbit.class).isEmpty(),
                lost(archer));
        clean();
    }
}
