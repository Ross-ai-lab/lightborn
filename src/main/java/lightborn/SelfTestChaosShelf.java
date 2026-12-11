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
    }
}
