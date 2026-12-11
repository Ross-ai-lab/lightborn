package lightborn;

import static lightborn.SelfTest.caster;
import static lightborn.SelfTest.check;
import static lightborn.SpellTestKit.*;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

/**
 * The chaos damage spells (owner, 2026-12-11: Blood Price, Torment, Agony Mark), cast for real by the test player on
 * the spell field, facing east, with crits off so hits can be held to their sums.
 */
final class SelfTestChaosShelf {
    private SelfTestChaosShelf() {}

    static void run() {
        var crit = caster.getAttribute(ModAttributes.SPELL_CRIT);
        var noCrit = ModItems.id("selftest_chaos_shelf_no_crit");
        crit.addOrReplacePermanentModifier(new AttributeModifier(noCrit, -1, AttributeModifier.Operation.ADD_VALUE));
        float health = caster.getHealth();
        try {
            bloodPrice();
            torment();
            agonyMark();
            perks();
        } finally {
            crit.removeModifier(noCrit);
            caster.setHealth(health);
            clean();
            faceFresh();
        }
    }

    private static float lost(LivingEntity e) {
        return e.getMaxHealth() - e.getHealth();
    }

    private static void bloodPrice() {
        faceFresh();
        var target = tough(8, 0);
        caster.setHealth(caster.getMaxHealth());
        float mana = Progression.mana(caster);
        boolean paid = cast(Spell.BLOOD_PRICE);
        float price = caster.getMaxHealth() - caster.getHealth();
        caster.setHealth(5);
        boolean refused = !cast(Spell.BLOOD_PRICE);
        check(
                "blood_price_takes_health_not_mana",
                paid
                        && Math.abs(price - ChaosSpells.BLOOD_COST) < .01
                        && Progression.mana(caster) >= mana - .01
                        && lost(target) > 0
                        && refused
                        && caster.getHealth() == 5,
                "paid " + price + ", hit " + lost(target) + ", refused at 5 health " + refused);
        caster.setHealth(caster.getMaxHealth());
        clean();
    }

    private static void torment() {
        faceFresh();
        var target = tough(8, 0);
        boolean cast = cast(Spell.TORMENT);
        for (int tick = 0; tick < 10; tick++) ChaosSpells.tickTorment();
        float still = lost(target);
        for (int tick = 0; tick < 3; tick++) {
            target.teleportTo(target.getX() - 1, target.getY(), target.getZ());
            ChaosSpells.tickTorment();
        }
        double step = Spells.damage(caster, Spell.TORMENT);
        check(
                "torment_hurts_for_each_block_walked",
                cast && still == 0 && Math.abs(lost(target) - 3 * step) < .05,
                still + " standing, " + lost(target) + " after 3 blocks (a step " + step + ")");
        clean();
    }

    /** Tier III perks with an outcome a test can hold (owner, 2026-12-11). */
    private static void perks() {
        // Agony Mark's Twin Marks (first): the nearest other monster within 8 blocks is marked too.
        faceFresh();
        tough(8, 0);
        tough(9, 3);
        boolean cast = castPerk(Spell.AGONY_MARK, "Twin Marks");
        check("agony_mark_twin_marks_marks_two", cast && ChaosSpells.MARKED.size() == 2, ChaosSpells.MARKED.size());
        ChaosSpells.MARKED.clear();
        clean();

        // Blood Price's Sanguine Return (first): a kill gives back the health paid.
        faceFresh();
        var frail = mob(net.minecraft.world.entity.EntityTypes.ZOMBIE, 8, 0);
        frail.setHealth(1);
        caster.setHealth(caster.getMaxHealth());
        cast = castPerk(Spell.BLOOD_PRICE, "Sanguine Return");
        check(
                "blood_price_sanguine_return_refunds_a_kill",
                cast && !frail.isAlive() && caster.getHealth() >= caster.getMaxHealth() - .01,
                "killed " + !frail.isAlive() + ", health " + caster.getHealth());
        caster.setHealth(caster.getMaxHealth());
        clean();

        // Blood Price's Crimson Pierce (tier III, second): the lance runs on through the creature behind.
        faceFresh();
        var front = tough(6, 0);
        var behind = tough(10, 0);
        caster.setHealth(caster.getMaxHealth());
        cast = castPerk(Spell.BLOOD_PRICE, "Crimson Pierce");
        check(
                "blood_price_crimson_pierce_runs_through",
                cast && lost(front) > 0 && Math.abs(lost(behind) - lost(front)) < .02,
                lost(front) + " front, " + lost(behind) + " behind");
        caster.setHealth(caster.getMaxHealth());
        clean();

        // Torment's Twin Torment (tier III, second): the nearest other monster within 8 is cursed too.
        faceFresh();
        tough(8, 0);
        tough(9, 3);
        cast = castPerk(Spell.TORMENT, "Twin Torment");
        check(
                "torment_twin_torment_curses_two",
                cast && ChaosSpells.TORMENTED.size() == 2,
                ChaosSpells.TORMENTED.size());
        ChaosSpells.TORMENTED.clear();
        clean();

        // Torment's Panic: the cursed is held in Fright's fear for the curse's length, unless it is mighty (a Warden).
        faceFresh();
        var coward = mob(net.minecraft.world.entity.EntityTypes.ZOMBIE, 8, 0);
        boolean fled = castPerk(Spell.TORMENT, "Panic") && ChaosSpells.AFRAID.containsKey(coward);
        ChaosSpells.TORMENTED.clear();
        ChaosSpells.AFRAID.clear();
        clean();
        faceFresh();
        var warden = mob(net.minecraft.world.entity.EntityTypes.WARDEN, 8, 0);
        boolean stood = castPerk(Spell.TORMENT, "Panic") && !ChaosSpells.AFRAID.containsKey(warden);
        check("torment_panic_spares_the_mighty", fled && stood, "zombie afraid " + fled + ", warden stood " + stood);
        ChaosSpells.TORMENTED.clear();
        ChaosSpells.AFRAID.clear();
        clean();
    }

    private static void agonyMark() {
        faceFresh();
        var marked = tough(8, 0);
        var pack = tough(9, 2);
        var far = tough(8, 12);
        boolean cast = cast(Spell.AGONY_MARK);
        Spells.hit(caster, marked, 10);
        check(
                "agony_mark_echoes_half_onto_the_pack",
                cast && Math.abs(lost(pack) - 5) < .05 && lost(far) == 0 && lost(marked) >= 10,
                lost(marked) + " marked, " + lost(pack) + " pack, " + lost(far) + " far");
        clean();

        // The killing blow echoes once: the death hook and the after-damage hook must not both pass it on.
        faceFresh();
        var doomed = tough(8, 0);
        var mourner = tough(9, 2);
        cast = cast(Spell.AGONY_MARK);
        doomed.setHealth(4);
        float before = lost(mourner);
        Spells.hit(caster, doomed, 10);
        check(
                "agony_mark_killing_blow_echoes_once",
                cast && !doomed.isAlive() && Math.abs(lost(mourner) - before - 5) < .05,
                "killed " + !doomed.isAlive() + ", echo " + (lost(mourner) - before));
        ChaosSpells.MARKED.clear();
        clean();
    }
}
