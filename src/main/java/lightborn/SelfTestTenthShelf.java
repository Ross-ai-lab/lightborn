package lightborn;

import static lightborn.SelfTest.caster;
import static lightborn.SelfTest.check;
import static lightborn.SpellTestKit.*;

import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

/**
 * The tenth shelf's spells (owner, 2026-12-11: Winter's Breath, Shatter, Thunderpeal, Stormcloud, Tidal Wave,
 * Sinkhole, Worldroot, Cinderseed, Unmake, Overflow), each cast for real by the test player on the spell field, facing
 * east. Crits are off throughout, so hits can be held to their sums.
 */
final class SelfTestTenthShelf {
    private SelfTestTenthShelf() {}

    static void run() {
        // Owner, 2026-12-11: "all schools should have 10 spells", counted by the element a spell's damage belongs to.
        var counts = new java.util.EnumMap<SpellSchools.School, Integer>(SpellSchools.School.class);
        for (Spell s : Spell.values()) counts.merge(SpellSchools.damageElement(s), 1, Integer::sum);
        var off = new java.util.ArrayList<String>();
        for (var school : java.util.List.of(
                SpellSchools.School.FIRE,
                SpellSchools.School.FROST,
                SpellSchools.School.STORM,
                SpellSchools.School.NATURE,
                SpellSchools.School.ARCANE))
            if (counts.getOrDefault(school, 0) != 10) off.add(school + "=" + counts.get(school));
        check("elements_and_arcane_hold_ten_spells_each", off.isEmpty(), off);
        var crit = caster.getAttribute(ModAttributes.SPELL_CRIT);
        var noCrit = ModItems.id("selftest_tenth_shelf_no_crit");
        crit.addOrReplacePermanentModifier(new AttributeModifier(noCrit, -1, AttributeModifier.Operation.ADD_VALUE));
        try {
            wintersBreath();
            shatter();
            thunderpeal();
            stormcloud();
            tidalWave();
            sinkhole();
            worldroot();
            cinderseed();
            unmake();
            overflow();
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

    private static void shatter() {
        faceFresh();
        var plain = tough(6, -2);
        var cold = tough(6, 2);
        Perks.chill(cold, caster, 100, 25);
        boolean cast = cast(Spell.SHATTER);
        check(
                "shatter_doubles_on_the_chilled",
                cast && lost(plain) > 0 && Math.abs(lost(cold) - 2 * lost(plain)) < .01,
                lost(plain) + " plain, " + lost(cold) + " chilled");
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
        boolean cast = cast(Spell.SINKHOLE);
        float first = lost(target);
        boolean held = target.hasEffect(MobEffects.SLOWNESS)
                && target.getEffect(MobEffects.SLOWNESS).getAmplifier() >= 6;
        for (int tick = 0; tick < 60; tick++) NatureSpells.tickSinks();
        check(
                "sinkhole_holds_then_crushes",
                cast && first > 0 && held && lost(target) > first * 4 && NatureSpells.SINKS.isEmpty(),
                first + " as it opened, " + lost(target) + " once closed, held " + held);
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

    private static void unmake() {
        faceFresh();
        var target = tough(8, 0);
        boolean first = cast(Spell.UNMAKE);
        float full = lost(target);
        target.setHealth(target.getMaxHealth() / 2);
        boolean second = cast(Spell.UNMAKE);
        float half = target.getMaxHealth() / 2 - target.getHealth();
        // At half health it strikes 1 + 2 x 0.5 = twice as hard as on a whole one.
        check(
                "unmake_grows_with_missing_health",
                first && second && full > 0 && Math.abs(half - 2 * full) < .05,
                full + " on a whole one, " + half + " at half health");
        clean();
    }

    /** Tier II and III perks with an outcome a test can hold (owner, 2026-12-11). */
    private static void perks() {
        // Cinderseed's Short Fuse (tier II, third): the seed bursts after 2 seconds, not 3.
        faceFresh();
        var seeded = tough(8, 0);
        boolean cast = cast(Spell.CINDERSEED, new int[] {-1, 2, -1});
        for (int tick = 0; tick < 40; tick++) FireSpells.tickCinders();
        check("cinderseed_short_fuse_bursts_at_two_seconds", cast && lost(seeded) > 0, lost(seeded));
        clean();

        // Stormcloud's Downpour (tier III, third): a strike every 0.75 s, so two by 1.55 s where the bare cloud has
        // one.
        faceFresh();
        var soaked = tough(8, 0);
        cast = cast(Spell.STORMCLOUD, new int[] {-1, -1, 2});
        for (int tick = 0; tick < 31; tick++) StormSpells.tickClouds();
        double strike = Spells.damage(caster, Spell.STORMCLOUD);
        check(
                "stormcloud_downpour_strikes_faster",
                cast && Math.abs(lost(soaked) - 2 * strike) < .05,
                lost(soaked) + " (a strike " + strike + ")");
        clean();

        // Unmake's Final Word (tier III, first): 1 + 3 x the share lost, so two and a half times at half health.
        faceFresh();
        var doomed = tough(8, 0);
        cast = cast(Spell.UNMAKE, new int[] {-1, -1, 0});
        float whole = lost(doomed);
        doomed.setHealth(doomed.getMaxHealth() / 2);
        boolean again = cast(Spell.UNMAKE, new int[] {-1, -1, 0});
        float half = doomed.getMaxHealth() / 2 - doomed.getHealth();
        check(
                "unmake_final_word_grows_faster",
                cast && again && whole > 0 && Math.abs(half - 2.5 * whole) < .05,
                whole + " whole, " + half + " at half");
        clean();

        // Unmake's Unthread (tier III, third): the nearest other monster within 4 is unmade too, at half.
        faceFresh();
        var first = tough(8, 0);
        var near = tough(9, 2);
        cast = cast(Spell.UNMAKE, new int[] {-1, -1, 2});
        check(
                "unmake_unthread_takes_a_neighbour_at_half",
                cast && lost(first) > 0 && Math.abs(lost(near) - lost(first) / 2) < .02,
                lost(first) + " target, " + lost(near) + " neighbour");
        clean();

        // Unmake's Exposed (tier II, third): a creature it does not kill glows.
        faceFresh();
        var survivor = tough(8, 0);
        cast = cast(Spell.UNMAKE, new int[] {-1, 2, -1});
        check("unmake_exposed_marks_a_survivor", cast && survivor.hasEffect(MobEffects.GLOWING), survivor.isAlive());
        clean();

        // Shatter's Ice Shards (tier III, first): a chilled creature's burst strikes a monster beside it for half.
        // The neighbour stands beyond Shatter's 16-block reach, so only the burst can touch it.
        faceFresh();
        var chilled = tough(15, 0);
        var beside = tough(17, 0);
        Perks.chill(chilled, caster, 100, 25);
        cast = cast(Spell.SHATTER, new int[] {-1, -1, 0});
        check(
                "shatter_ice_shards_bursts_on_a_neighbour",
                cast && lost(chilled) > 0 && Math.abs(lost(beside) - lost(chilled) / 2) < .02,
                lost(chilled) + " chilled, " + lost(beside) + " beside");
        clean();

        // Overflow's Arcane Wake (tier III, second): struck monsters are slowed.
        faceFresh();
        var woken = tough(4, 0);
        cast = cast(Spell.OVERFLOW, new int[] {-1, -1, 1});
        check(
                "overflow_arcane_wake_slows",
                cast && lost(woken) > 0 && woken.hasEffect(MobEffects.SLOWNESS),
                lost(woken));
        clean();
    }

    private static void overflow() {
        faceFresh();
        var target = tough(6, 0);
        boolean cast = cast(Spell.OVERFLOW);
        double expected =
                Spells.damage(caster, Spell.OVERFLOW) * Progression.maxMana(caster) / ArcaneSpells.OVERFLOW_PER;
        check(
                "overflow_pours_out_all_mana",
                cast && Progression.mana(caster) < 1 && Math.abs(lost(target) - expected) < .05,
                lost(target) + " (expected " + expected + "), mana left " + Progression.mana(caster));
        // A Twincast echo arrives with the bar already empty: no blast, no harm.
        Progression.setMana(caster, 0);
        float before = lost(target);
        boolean refused = !ArcaneSpells.overflow(SelfTest.level, caster, 10);
        check("overflow_refuses_an_empty_bar", refused && lost(target) == before, refused);
        clean();
    }
}
