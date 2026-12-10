package lightborn;

import static lightborn.SelfTest.caster;
import static lightborn.SelfTest.check;
import static lightborn.SelfTest.level;
import static lightborn.SpellTestKit.*;

import java.util.List;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

/**
 * The summon school's spells ({@link SummonSpells}), each cast for real by the test player on the
 * spell field, facing east.
 */
final class SelfTestSummonSpells {
    private SelfTestSummonSpells() {}

    static void run() {
        try {
            colossus();
        } finally {
            clean();
            faceFresh();
        }
    }

    /** A giant golem of light rises at your side, bound to you. */
    private static void colossus() {
        faceHealed();
        int command = Command.used(caster);
        boolean cast = cast(Spell.COLOSSUS);
        var area = new AABB(caster.blockPosition()).inflate(8);
        var golems = level.getEntitiesOfClass(IronGolem.class, area);
        boolean giant = golems.size() == 1
                && Math.abs(golems.getFirst().getAttributeValue(Attributes.SCALE) - GiantGolems.SCALE) < 1e-6
                && GiantGolems.owner(golems.getFirst()) == caster
                && golems.getFirst().getAttached(ModData.RAISED_UNTIL) == null
                && Command.used(caster) == command;
        check("spell_giant_golem_rises", cast && giant, "golems=" + golems.size());
        if (giant) {
            var golem = golems.getFirst();
            golem.tickCount += 600;
            GiantGolems.tick(level.getServer());
            golem.setHealth(100);
            boolean recalled = cast(Spell.COLOSSUS)
                    && golem.getHealth() == 200
                    && golem.isAlive()
                    && level.getEntitiesOfClass(IronGolem.class, area).equals(List.of(golem));
            check("giant_golem_stays_and_recast_recalls_only_one", recalled, golem.getHealth());
            // Each blow is exactly its attack (GiantGolemBlowMixin, owner 2026-12-10), never vanilla's random spread;
            // on a monster it then takes a summon's usual multiplier, like every thrall's hit.
            double attack = golem.getAttributeValue(Attributes.ATTACK_DAMAGE);
            double want = attack * Monsters.damageMultiplier(golem) * SummonSpells.THRALL_POWER;
            float[] lost = new float[2];
            for (int i = 0; i < 2; i++) {
                var foe = mob(net.minecraft.world.entity.EntityTypes.VINDICATOR, 3, 0);
                float before = foe.getHealth();
                golem.doHurtTarget(level, foe);
                lost[i] = before - foe.getHealth();
                foe.discard();
            }
            check(
                    "giant_golem_blow_is_exactly_its_power",
                    Math.abs(lost[0] - want) < .01
                            && Math.abs(lost[1] - want) < .01
                            && Math.abs(attack - Spells.damage(caster, Spell.COLOSSUS)) < .01,
                    "lost " + lost[0] + " and " + lost[1] + ", want " + want + ", attack " + attack);
            var stone = new ItemStack(Spellstone.ITEM);
            Spellstone.store(
                    stone,
                    List.of(
                            ItemStack.EMPTY,
                            caster.getOffhandItem(),
                            ItemStack.EMPTY,
                            ItemStack.EMPTY,
                            ItemStack.EMPTY));
            caster.setItemInHand(InteractionHand.OFF_HAND, stone);
            GiantGolems.dismissUnequipped(caster);
            boolean staysInStone = golem.isAlive();
            caster.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            GiantGolems.dismissUnequipped(caster);
            check(
                    "giant_golem_stays_in_spellstone_and_dismisses_on_removal",
                    staysInStone && golem.isRemoved() && caster.getAttached(ModData.BOUND_GOLEM) == null,
                    null);
        }
        golems.forEach(IronGolem::discard);
        clean();
    }
}
