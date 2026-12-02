package lightborn;

import static lightborn.SelfTest.caster;
import static lightborn.SelfTest.check;
import static lightborn.SelfTest.level;
import static lightborn.SpellTestKit.*;

import net.minecraft.core.BlockPos;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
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
            fireballDragon();
            flameWall();
            fusillade();
            emberwalk();
        } finally {
            clean();
            faceFresh();
        }
    }

    private static void fireballDragon() {
        faceFresh();
        var dragon = EntityTypes.ENDER_DRAGON.create(level, EntitySpawnReason.COMMAND);
        dragon.setNoAi(true);
        dragon.setPos(caster.position().add(20, 0, 0));
        // Put only the head in the flight path so a parent-box collision cannot pass this check.
        dragon.head.setPos(caster.getEyePosition().add(6, -.6, 0));
        level.addFreshEntity(dragon);
        try {
            float before = dragon.getHealth();
            boolean cast = cast(Spell.FIREBALL);
            for (int i = 0; i < 8; i++) Spells.tickProjectiles();
            check(
                    "fireball_hits_dark_dragon_head_outside_parent_box",
                    cast
                            && dragon.getHealth() < before
                            && Spells.PROJECTILES.stream()
                                    .noneMatch(ball -> ball.owner == caster && ball.spell == Spell.FIREBALL),
                    before + " -> " + dragon.getHealth());
            var wing = dragon.getSubEntities()[6];
            var blast = caster.getEyePosition().add(8, 0, 3);
            wing.setPos(blast.add(1, -.6, 0));
            before = dragon.getHealth();
            var ball =
                    new Spells.Projectile(caster, Spell.FIREBALL, blast, net.minecraft.world.phys.Vec3.ZERO, 6, 2, 1);
            Spells.impact(level, ball, blast, null);
            check(
                    "fireball_splash_hurts_dark_dragon_parts",
                    dragon.getHealth() < before,
                    before + " -> " + dragon.getHealth());
        } finally {
            dragon.discard();
            clean();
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

    private static void fusillade() {
        faceFresh();
        var target = tough(6, 0);
        var near = tough(6, 1.05);
        boolean cast = cast(Spell.EMBER_FUSILLADE);
        for (int i = 0; i < 59; i++) FireSpells.tickFusillades();
        long gathered = SpellKit.DISPLAYS.stream()
                .filter(d -> d instanceof net.minecraft.world.entity.Display.ItemDisplay display
                        && ModItems.id("fusillade_ember")
                                .equals(display.getItemStack()
                                        .get(net.minecraft.core.component.DataComponents.ITEM_MODEL)))
                .count();
        boolean wait = Spells.PROJECTILES.stream().noneMatch(shot -> shot.spell == Spell.EMBER_FUSILLADE);
        FireSpells.tickFusillades();
        long volley = Spells.PROJECTILES.stream()
                .filter(shot -> shot.spell == Spell.EMBER_FUSILLADE)
                .count();
        for (int i = 0; i < 20; i++) Spells.tickProjectiles();
        check(
                "ember_fusillade_gathers_then_releases_a_splashing_volley",
                cast
                        && wait
                        && gathered == 8
                        && volley == 8
                        && target.getHealth() < target.getMaxHealth()
                        && near.getHealth() < near.getMaxHealth(),
                gathered + " gathered / " + volley + " fired / HP " + target.getHealth() + ", " + near.getHealth());
        clean();

        boolean upgraded = cast(Spell.EMBER_FUSILLADE, new int[] {-1, 1, -1});
        for (int i = 0; i < 60; i++) FireSpells.tickFusillades();
        long extra = Spells.PROJECTILES.stream()
                .filter(shot -> shot.spell == Spell.EMBER_FUSILLADE)
                .count();
        check("ember_fusillade_extra_embers_upgrade_raises_cap_to_ten", upgraded && extra == 10, extra);
        clean();
        Spells.PROJECTILES.removeIf(shot -> shot.owner == caster && shot.spell == Spell.EMBER_FUSILLADE);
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
