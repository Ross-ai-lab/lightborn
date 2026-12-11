package lightborn;

import static lightborn.SelfTest.caster;
import static lightborn.SelfTest.check;
import static lightborn.SelfTest.level;
import static lightborn.SpellTestKit.*;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;

/**
 * The stone spells of the Nature school ({@link NatureSpells}), each cast for real by the test player on the
 * spell field, facing east.
 */
final class SelfTestStoneSpells {
    private SelfTestStoneSpells() {}

    static void run() {
        try {
            stoneWall();
            crystalShell();
            iceStaffShards();
            boulder();
        } finally {
            clean();
            faceFresh();
        }
    }

    /** The wall rises 8 by 3 and is taken away by its own tick. */
    private static void stoneWall() {
        face();
        var ground = caster.blockPosition();
        LightSpells.instant = true; // the wall's rows at once, not over a few ticks
        boolean raised = cast(Spell.STONE_WALL);
        var wall = conjured(ground, 8);
        boolean ticking = !wall.isEmpty()
                && wall.stream().allMatch(c -> level.getBlockTicks().hasScheduledTick(c, ConjuredBlock.STONE));
        int count = wall.size();
        for (var c : wall) level.getBlockState(c).tick(level, c, level.getRandom());
        check(
                "spell_stone_wall_rises_and_crumbles",
                raised
                        && count == NatureSpells.WALL_WIDTH * NatureSpells.WALL_HEIGHT
                        && ticking
                        && conjured(ground, 8).isEmpty(),
                "placed=" + count + " ticking=" + ticking + " left="
                        + conjured(ground, 8).size());
        clean();
    }

    /** Sealed in crystal the caster cannot be hurt or move; when it shatters a monster beside them is thrown. */
    private static void crystalShell() {
        face();
        var zombie = mob(EntityTypes.ZOMBIE, 7, 0);
        caster.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.POISON, 400, 0));
        boolean cast = cast(Spell.CRYSTAL_SHELL);
        boolean pure = !caster.hasEffect(MobEffects.POISON);
        boolean safe = !NatureSpells.allowDamage(caster, level.damageSources().generic(), 5f);
        boolean still = caster.getAttributeValue(Attributes.MOVEMENT_SPEED) < 1e-6
                && Boolean.TRUE.equals(caster.getAttached(ModData.ICE_CRYSTAL));
        for (int i = 0; i <= NatureSpells.SHELL_TICKS; i++) NatureSpells.tickShells();
        boolean free = caster.getAttributeValue(Attributes.MOVEMENT_SPEED) > 0
                && !NatureSpells.shelled(caster)
                && caster.getAttached(ModData.ICE_CRYSTAL) == null;
        boolean hurtable =
                NatureSpells.allowDamage(caster, level.damageSources().generic(), 5f);
        double thrown = zombie.getDeltaMovement().x;
        check(
                "spell_crystal_shell_shields_then_shatters",
                cast && pure && safe && still && free && hurtable && thrown > .3 && Freeze.frozen(zombie),
                "pure=" + pure + " safe=" + safe + " still=" + still + " free=" + free + " zombie vx="
                        + String.format("%.2f", thrown));
        clean();
    }

    private static void boulder() {
        faceFresh();
        double dmg = Spells.damage(caster, Spell.BOULDER);
        var zombie = mob(EntityTypes.ZOMBIE, 6, 0);
        float z0 = zombie.getHealth();
        caster.setXRot(0f);
        boolean cast = cast(Spell.BOULDER);
        for (int i = 0; i < 60 && NatureSpells.live("boulders") > 0; i++) NatureSpells.tickBoulders();
        float lost = z0 - zombie.getHealth();
        check(
                "spell_boulder_smashes",
                cast && lost >= dmg - 1e-3 && NatureSpells.live("boulders") == 0,
                "lost " + lost + " of " + dmg);
        clean();
    }

    private static void iceStaffShards() {
        faceFresh();
        var target = mob(EntityTypes.ZOMBIE, 5, 0);
        target.getAttribute(Attributes.ARMOR).setBaseValue(0);
        var crit = caster.getAttribute(ModAttributes.SPELL_CRIT);
        double previousCrit = crit.getBaseValue();
        crit.setBaseValue(0);
        try {
            caster.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.ICE_STAFF));
            boolean cast = castWith(Spell.CRYSTAL_SHELL, new int[] {1, 0, 1});
            // Swapping staves during the shell must preserve the elemental bonus of the original cast.
            caster.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.STARTER_STAFF));
            double expected = Perks.flat(caster, 8) * 1.25;
            float before = target.getHealth();
            for (int i = 0; i <= NatureSpells.SHELL_TICKS; i++) NatureSpells.tickShells();
            check(
                    "ice_staff_boosts_ice_crystal_shards_after_staff_swap",
                    cast && Math.abs(before - target.getHealth() - expected) < .001,
                    before - target.getHealth());
        } finally {
            crit.setBaseValue(previousCrit);
            clean();
        }
    }
}
