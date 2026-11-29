package lightborn;

import static lightborn.SelfTest.caster;
import static lightborn.SelfTest.check;
import static lightborn.SelfTest.level;
import static lightborn.SpellTestKit.*;

import net.minecraft.core.BlockPos;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The fire school's spells ({@link FireSpells}), each cast for real by the test player on the
 * spell field, facing east.
 */
final class SelfTestFireSpells {
    private SelfTestFireSpells() {}

    static void run() {
        try {
            flameWall();
            emberwalk();
        } finally {
            clean();
            faceFresh();
        }
    }

    private static void flameWall() {
        faceFresh();
        lookDown(6);
        boolean cast = cast(Spell.FLAME_WALL, new int[] {-1, -1, 0});
        var from = caster.getEyePosition();
        var endpoint = from.add(9, 0, 0);
        int heat = FireSpells.passingHeat(caster, from, endpoint);
        int clear = FireSpells.passingHeat(caster, from, from.add(2, 0, 0));
        var foe = tough(8, 0);
        var bolt = Spells.shoot(caster, Spell.ARCANE_BOLT, from, new net.minecraft.world.phys.Vec3(2.2, 0, 0), 2, 0, 6);
        for (int i = 0; i < 5; i++) Spells.tickProjectiles();
        check(
                "flame_wall_kindles_spells_only_after_they_cross",
                cast
                        && heat == 2
                        && clear == 0
                        && bolt.heat == 2
                        && foe.getRemainingFireTicks() > 0
                        && foe.getHealth() < foe.getMaxHealth(),
                heat + "/" + clear);
        Spells.PROJECTILES.remove(bolt);
        clean();
    }

    /** Lava under the walker hardens; once they leave, it melts back to lava. */
    private static void emberwalk() {
        face();
        BlockPos cell = caster.blockPosition().below();
        BlockState was = level.getBlockState(cell);
        level.setBlockAndUpdate(cell, Blocks.LAVA.defaultBlockState());
        boolean cast = cast(Spell.EMBERWALK);
        BlockState crust = level.getBlockState(cell);
        boolean hard = crust.is(EmberCrust.CRUST) && crust.getValue(EmberCrust.SOURCE);
        boolean fireproof = caster.hasEffect(MobEffects.FIRE_RESISTANCE);
        caster.setPos(caster.position().add(6, 0, 0));
        level.getBlockState(cell).tick(level, cell, level.getRandom());
        boolean melted = level.getBlockState(cell).is(Blocks.LAVA);
        level.setBlockAndUpdate(cell, was);
        // A monster that strikes the walker catches fire (owner, 2026-11-22).
        var zombie = mob(EntityTypes.ZOMBIE, 1.5, 0);
        FireSpells.afterDamage(caster, level.damageSources().mobAttack(zombie), 2f, 2f, false);
        boolean kindled = zombie.getRemainingFireTicks() > 0;
        caster.removeEffect(MobEffects.FIRE_RESISTANCE);
        check(
                "spell_emberwalk_hardens_lava",
                cast && hard && fireproof && melted && FireSpells.walking(caster) && kindled,
                "crust=" + crust + " fireproof=" + fireproof + " melted=" + melted + " striker burns=" + kindled);
        clean();
        face();
    }
}
