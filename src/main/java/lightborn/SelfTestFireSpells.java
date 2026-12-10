package lightborn;

import static lightborn.SelfTest.caster;
import static lightborn.SelfTest.check;
import static lightborn.SelfTest.level;
import static lightborn.SpellTestKit.*;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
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
            fireballGiantEnderman();
            flameWall();
            fusillade();
            emberwalk();
            poorMansRose();
        } finally {
            clean();
            faceFresh();
        }
    }

    private static void fireballGiantEnderman() {
        faceFresh();
        var giant = mob(Giants.ENDERMAN, 7, 0);
        var head = new net.minecraft.world.phys.Vec3(giant.getX(), giant.getBoundingBox().maxY - .1, giant.getZ());
        var blast = new Spells.Projectile(caster, Spell.FIREBALL, head, net.minecraft.world.phys.Vec3.ZERO, 8, 2, 1);
        float before = giant.getHealth();
        Spells.impact(level, blast, head, giant);
        check(
                "fireball_blast_at_giant_enderman_head_deals_damage",
                head.distanceToSqr(giant.position()) > 4 && giant.getHealth() < before,
                before + " -> " + giant.getHealth());
        clean();
    }

    private static void poorMansRose() {
        faceFresh();
        caster.setPos(caster.position().add(0, 60, 0));
        var rose = new ItemStack(ModItems.TOMES.get(Spell.POOR_MANS_ROSE));
        var stone = new ItemStack(Spellstone.ITEM);
        var slots = net.minecraft.core.NonNullList.withSize(Spellstone.SLOTS, ItemStack.EMPTY);
        slots.set(4, rose);
        Spellstone.store(stone, slots);
        var friend = mob(EntityTypes.PIG, 3, 0);
        var near = tough(2, 0);
        var wide = tough(36, 0);
        var far = tough(41, 0);
        var source = level.damageSources().generic();
        var hand = caster.getMainHandItem();
        var dirt = caster.blockPosition().east();
        level.setBlockAndUpdate(dirt, Blocks.DIRT.defaultBlockState());
        try {
            caster.setItemInHand(InteractionHand.OFF_HAND, stone);
            Progression.setMana(caster, 99);
            check("rose_requires_full_mana_to_arm", !Spells.cast(caster, rose), Progression.mana(caster));

            Progression.setMana(caster, 100);
            check("held_rose_does_not_save_without_casting", PoorMansRose.allowDeath(caster, source, 100), null);
            check(
                    "rose_spends_100_to_arm",
                    Spells.cast(caster, rose) && Progression.mana(caster) == 0,
                    Progression.mana(caster));
            caster.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            check("unequipped_rose_cannot_save", PoorMansRose.allowDeath(caster, source, 100), null);
            caster.setItemInHand(InteractionHand.OFF_HAND, stone);
            check("reequipped_rose_needs_new_cast", PoorMansRose.allowDeath(caster, source, 100), null);
            Progression.setMana(caster, 100);
            boolean armed = Spells.cast(caster, rose);
            caster.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            Progression.setMana(caster, 13);
            caster.setHealth(0);
            boolean saved = !PoorMansRose.allowDeath(caster, source, 200);
            check(
                    "rose_lethal_hit_hook_saves_from_spellstone_without_mana_or_staff",
                    armed && saved && caster.getHealth() == 12 && Progression.mana(caster) == 13,
                    caster.getHealth() + " health, " + Progression.mana(caster) + " mana");
            check("rose_blast_breaks_terrain", level.getBlockState(dirt).isAir(), level.getBlockState(dirt));
            check(
                    "rose_hits_only_nearby_monsters",
                    near.getHealth() < near.getMaxHealth()
                            && wide.getHealth() < wide.getMaxHealth()
                            && far.getHealth() == far.getMaxHealth()
                            && friend.getHealth() == friend.getMaxHealth(),
                    near.getHealth() + "/" + wide.getHealth() + "/" + far.getHealth() + "/" + friend.getHealth());
            check("rose_base_damage_is_100", Spell.POOR_MANS_ROSE.baseDamage * Balance.SPELL_DAMAGE == 100, null);

            Progression.setMana(caster, 100);
            caster.setItemInHand(InteractionHand.MAIN_HAND, hand);
            caster.setItemInHand(InteractionHand.OFF_HAND, rose.copy());
            long now = level.getServer().overworld().getGameTime();
            check(
                    "rose_eight_minute_cooldown_survives_tome_swap",
                    caster.getAttachedOrElse(PoorMansRose.READY_AT, 0L) - now == 9600
                            && caster.getCooldowns().isOnCooldown(rose)
                            && !Spells.cast(caster, rose)
                            && Progression.mana(caster) == 100,
                    caster.getAttachedOrElse(PoorMansRose.READY_AT, 0L) - now);

            caster.setAttached(PoorMansRose.READY_AT, now);
            var upgraded = rose.copy();
            SpellUpgrades.write(upgraded, new int[] {2, -1, -1});
            caster.setItemInHand(InteractionHand.OFF_HAND, upgraded);
            check(
                    "rose_second_breath_saves_with_eight_hearts",
                    Spells.cast(caster, upgraded)
                            && !PoorMansRose.allowDeath(caster, source, 100)
                            && caster.getHealth() == 16
                            && Progression.mana(caster) == 0,
                    caster.getHealth() + " health, " + Progression.mana(caster) + " mana");
        } finally {
            level.setBlockAndUpdate(dirt, Blocks.AIR.defaultBlockState());
            caster.removeAttached(PoorMansRose.ARMED);
            caster.removeAttached(PoorMansRose.READY_AT);
            caster.getCooldowns().removeCooldown(caster.getCooldowns().getCooldownGroup(rose));
            caster.setItemInHand(InteractionHand.MAIN_HAND, hand);
            clean();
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
        // A real wall of fire (owner, 2026-12-10): a monster that stepped across it between two ticks burns at once.
        var walker = tough(9, 1.5);
        walker.xo = walker.getX() - 6;
        walker.yo = walker.getY();
        walker.zo = walker.getZ();
        float w0 = walker.getHealth();
        FireSpells.tickFlameWalls();
        check("flame_wall_burns_what_steps_across_it", walker.getHealth() < w0, w0 + " -> " + walker.getHealth());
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
