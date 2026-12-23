package lightborn;

import static lightborn.SelfTest.caster;
import static lightborn.SelfTest.check;
import static lightborn.SpellTestKit.*;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.phys.Vec3;

/**
 * What each school's upgrades play with (2026-12-23, {@link SchoolPerks}): Storm's charges, Frost's shards, Fire that
 * spreads, Nature's flowers, Chaos's price and the brimming mana of Arcane. Crits are off, so hits can be held to
 * their sums. What needs real seconds to pass (Wildfire, Panic, Sleeping Root, Ebb Tide) is in {@link SelfTestSpells}.
 */
final class SelfTestSchoolPerks {
    private SelfTestSchoolPerks() {}

    static void run() {
        var crit = caster.getAttribute(ModAttributes.SPELL_CRIT);
        var noCrit = ModItems.id("selftest_school_perks_no_crit");
        crit.addOrReplacePermanentModifier(new AttributeModifier(noCrit, -1, AttributeModifier.Operation.ADD_VALUE));
        try {
            storm();
            frost();
            fire();
            nature();
            chaos();
            lightAndArcane();
        } finally {
            crit.removeModifier(noCrit);
            clean();
            faceFresh();
        }
    }

    private static float lost(LivingEntity e) {
        return e.getMaxHealth() - e.getHealth();
    }

    private static void storm() {
        // Charges of two different spells add up: a peal gives two, a bolt the third, and it all goes off.
        faceFresh();
        var near = tough(3, 0);
        var other = tough(3, 3);
        boolean cast = castPerk(Spell.THUNDERPEAL, "Static Charge");
        int two = SchoolPerks.charges(near);
        double before = lost(other);
        SchoolPerks.charge(caster, near, 1, 10, Spell.CHAIN_LIGHTNING, null);
        check(
                "storm_charges_add_up_and_discharge",
                cast && two == 2 && SchoolPerks.charges(near) == 0 && Math.abs(lost(other) - before - 5) < .05,
                two + " after the peal, then the other lost " + (lost(other) - before));
        clean();

        faceFresh();
        var alone = tough(3, 0);
        castPerk(Spell.THUNDERPEAL, "Gathering Thunder");
        double one = lost(alone);
        clean();
        faceFresh();
        var first = tough(3, 0);
        tough(3, 2);
        tough(3, -2);
        castPerk(Spell.THUNDERPEAL, "Gathering Thunder");
        check(
                "thunderpeal_gathering_thunder_grows_with_the_crowd",
                one > 0 && Math.abs(lost(first) / one - 1.36 / 1.12) < .01,
                one + " alone, " + lost(first) + " with two more");
        clean();

        faceFresh();
        var under = tough(8, 0);
        cast = castPerk(Spell.STORMCLOUD, "Fed by Thunder");
        StormSpells.feedClouds(caster);
        for (int i = 0; i < 9; i++) StormSpells.tickClouds();
        double strike = Spells.damage(caster, Spell.STORMCLOUD);
        check(
                "stormcloud_fed_by_thunder_strikes_twice_at_once",
                cast && Math.abs(lost(under) - 2 * strike) < .05,
                lost(under) + " (a strike " + strike + ")");
        clean();
    }

    private static void frost() {
        // One blow sets off the first block of ice, and its shards strike the next.
        faceFresh();
        var hit = tough(3, 0);
        var beside = tough(3, 2);
        boolean cast = castPerk(Spell.FROST_NOVA, "Breaking Point");
        boolean frozen = Freeze.frozen(hit) && Freeze.frozen(beside);
        Spells.hit(caster, hit, 10, Spell.ARCANE_BOLT);
        check(
                "frost_nova_breaking_point_bursts_the_ice",
                cast && frozen && !Freeze.frozen(hit) && Math.abs(lost(beside) - 6) < .05,
                "frozen " + frozen + ", the one beside lost " + lost(beside));
        clean();

        faceFresh();
        var brittle = tough(4, 0);
        SchoolPerks.glass(brittle, 80, .4f);
        Spells.hit(caster, brittle, 10, Spell.FROSTBOLT);
        double glass = lost(brittle);
        Spells.hit(caster, brittle, 10, Spell.FROSTBOLT);
        check(
                "frostbolt_glass_cold_strikes_once_harder",
                Math.abs(glass - 14) < .05 && Math.abs(lost(brittle) - 24) < .05,
                glass + ", then " + lost(brittle));
        clean();

        double[] burst = new double[2];
        for (int k = 0; k < 2; k++) {
            faceFresh();
            lookDown(6);
            var a = tough(6, 0);
            tough(6, 1.5);
            if (k == 0) cast(Spell.FROST_BOMB);
            else castPerk(Spell.FROST_BOMB, "Icebreaker");
            for (int i = 0; i <= FrostSpells.FROST_BOMB_TICKS; i++) FrostSpells.tickFrostBombs();
            burst[k] = lost(a);
            clean();
        }
        check(
                "frost_bomb_icebreaker_sends_shards",
                burst[0] > 0 && burst[1] > burst[0] * 1.15,
                burst[0] + " bare, " + burst[1] + " with it");
    }

    private static void fire() {
        faceFresh();
        var struck = tough(6, 0);
        var beside = tough(6, 2);
        for (int i = 0; i < 3; i++) SchoolPerks.kindle(caster, struck, 10);
        double early = lost(beside);
        SchoolPerks.kindle(caster, struck, 10);
        check("ember_kindling_blasts_on_the_fourth", early == 0 && lost(beside) > 0, early + ", then " + lost(beside));
        clean();

        // It kills the one it dived at, so it rises and dives at the next, well outside the first burst.
        faceFresh();
        var weak = tough(8, 0);
        weak.setHealth(1);
        var next = tough(17, 0);
        boolean cast = castPerk(Spell.PHOENIX_DIVE, "Born Again");
        for (int i = 0; i < 70; i++) FireSpells.tickPhoenixes();
        check(
                "phoenix_born_again_dives_at_the_next",
                cast && !weak.isAlive() && lost(next) > 0 && FireSpells.PHOENIXES.isEmpty(),
                "first alive " + weak.isAlive() + ", the next lost " + lost(next));
        clean();

        faceFresh();
        lookDown(5);
        cast = castPerk(Spell.FLAME_WALL, "Walking Wall");
        Vec3 here = caster.position().add(5, .5, 0), on = here.add(5, 0, 0);
        boolean stood = FireSpells.passingHeat(caster, here, here) > 0;
        for (int i = 0; i < 56; i++) FireSpells.tickFlameWalls();
        check(
                "flame_wall_walks_on",
                cast
                        && stood
                        && FireSpells.passingHeat(caster, here, here) == 0
                        && FireSpells.passingHeat(caster, on, on) > 0,
                "stood where it was cast " + stood);
        clean();
    }

    private static void nature() {
        faceFresh();
        lookDown(6);
        var weak = tough(6, 0);
        weak.setHealth(2);
        boolean cast = castPerk(Spell.SINKHOLE, "Blossoming Grave");
        weak.setHealth(Math.max(1, weak.getHealth()));
        for (int i = 0; i < 70; i++) NatureSpells.tickSinks();
        check(
                "sinkhole_blossoming_grave_grows_a_flower",
                cast && (!weak.isAlive()) && SchoolPerks.blossoms() <= 1,
                "alive " + weak.isAlive() + ", flowers " + SchoolPerks.blossoms());
        clean();

        faceFresh();
        lookDown(6);
        var spent = tough(6, 0);
        var whole = tough(6, 1);
        spent.setHealth(100);
        cast = castPerk(Spell.SINKHOLE, "Swallowed Whole");
        for (int i = 0; i < 70; i++) NatureSpells.tickSinks();
        check(
                "sinkhole_swallows_the_nearly_dead_whole",
                cast && !spent.isAlive() && whole.isAlive(),
                "the spent alive " + spent.isAlive() + ", the sound " + whole.isAlive());
        clean();

        double[] by = new double[2];
        for (int k = 0; k < 2; k++) {
            faceFresh();
            var at = tough(k == 0 ? 3 : 7, 0);
            castPerk(Spell.BOULDER, "Gathering Speed");
            for (int i = 0; i < 80; i++) NatureSpells.tickBoulders();
            by[k] = lost(at);
            clean();
        }
        check("boulder_gathers_speed", by[0] > 0 && by[1] > by[0] * 1.08, by[0] + " near, " + by[1] + " far");
    }

    private static void chaos() {
        faceFresh();
        caster.setHealth(caster.getMaxHealth());
        float whole = caster.getHealth();
        boolean paid = SchoolPerks.pay(caster, 2);
        float left = caster.getHealth();
        caster.setHealth(4);
        boolean spared = caster.isCreative() || !SchoolPerks.pay(caster, 2) && caster.getHealth() == 4;
        caster.setHealth(caster.getMaxHealth());
        check(
                "blood_price_takes_hearts_but_never_the_last",
                paid && spared && (caster.isCreative() || Math.abs(whole - left - 4) < .01),
                whole + " to " + left + ", spared " + spared);

        faceFresh();
        var centre = tough(6, 0);
        var bound = tough(6, 2);
        boolean cast = castPerk(Spell.SOUL_LINK, "Shared Pain");
        Spells.hit(caster, centre, 10, Spell.ARCANE_BOLT);
        check(
                "chain_link_shares_the_pain",
                cast && Math.abs(lost(centre) - 10) < .05 && Math.abs(lost(bound) - 3) < .05,
                lost(centre) + " and " + lost(bound));
        clean();

        faceFresh();
        var sick = tough(6, 0);
        cast = castPerk(Spell.CONTAGION, "Blood Feast");
        caster.setHealth(10);
        Spells.hit(caster, sick, 10, Spell.ARCANE_BOLT);
        check(
                "contagion_blood_feast_heals",
                cast && ChaosSpells.infected(sick) && Math.abs(caster.getHealth() - 11) < .05,
                "sick " + ChaosSpells.infected(sick) + ", health " + caster.getHealth());
        caster.setHealth(caster.getMaxHealth());
        clean();
    }

    private static void lightAndArcane() {
        faceFresh();
        caster.setHealth(caster.getMaxHealth());
        caster.setAbsorptionAmount(0);
        for (int i = 0; i < 3; i++) SchoolPerks.radiance(caster, 1);
        float gold = caster.getAbsorptionAmount();
        for (int i = 0; i < 20; i++) SchoolPerks.radiance(caster, 1);
        float full = caster.getAbsorptionAmount();
        caster.setAbsorptionAmount(0);
        caster.removeAllEffects();
        check("radiance_turns_to_golden_hearts", gold == 3 && full == SchoolPerks.RADIANCE, gold + ", then " + full);

        double[] pillar = new double[2];
        for (int k = 0; k < 2; k++) {
            faceFresh();
            var at = tough(8, 0);
            if (k == 0) cast(Spell.ASTRAL_SIGIL);
            else castPerk(Spell.ASTRAL_SIGIL, "Overflow");
            for (int i = 0; i < 90; i++) ArcaneSpells.tickSigils();
            pillar[k] = lost(at);
            clean();
        }
        check(
                "astral_sigil_overflow_strikes_harder",
                pillar[0] > 0 && Math.abs(pillar[1] / pillar[0] - 1.5) < .02,
                pillar[0] + " bare, " + pillar[1] + " brimming");
    }
}
