package lightborn;

import static lightborn.SelfTest.caster;
import static lightborn.SelfTest.check;
import static lightborn.SelfTest.level;
import static lightborn.SpellTestKit.*;

import java.util.EnumSet;
import java.util.List;
import net.minecraft.world.entity.EntityTypes;

/**
 * The chaos school's spells ({@link ChaosSpells}), each cast for real by the test player on the
 * spell field, facing east.
 */
final class SelfTestChaosSpells {
    private SelfTestChaosSpells() {}

    static void run() {
        try {
            bonestorm();
            soulLink();
            enfeeble();
            fright();
            doom();
        } finally {
            clean();
            faceFresh();
        }
    }

    private static void bonestorm() {
        faceFresh();
        var tome = new net.minecraft.world.item.ItemStack(ModItems.TOMES.get(Spell.BONESTORM));
        caster.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, tome);
        Spells.forget(caster);
        Progression.setMana(caster, (float) Progression.maxMana(caster));
        boolean tap = Spells.cast(caster, tome, 0);
        long tapped = Spells.PROJECTILES.stream()
                .filter(pr -> pr.owner == caster && pr.spell == Spell.BONESTORM)
                .count();
        Spells.PROJECTILES.stream()
                .filter(pr -> pr.owner == caster && pr.spell == Spell.BONESTORM)
                .forEach(pr -> SpellKit.drop(pr.model));
        Spells.PROJECTILES.removeIf(pr -> pr.owner == caster && pr.spell == Spell.BONESTORM);
        boolean cooldown = !Spells.cast(caster, tome, ChaosSpells.BONE_CHARGE_TICKS);
        boolean full = cast(Spell.BONESTORM);
        long charged = Spells.PROJECTILES.stream()
                .filter(pr -> pr.owner == caster && pr.spell == Spell.BONESTORM)
                .count();
        check(
                "bonestorm_charge_controls_volley",
                tap && tapped == 1 && cooldown && full && charged == 35 && ChaosSpells.BONE_CHARGE_TICKS == 100,
                tapped + " tapped, " + charged + " charged");
        Spells.PROJECTILES.removeIf(pr -> pr.owner == caster && pr.spell == Spell.BONESTORM);
        clean();
    }

    /**
     * Chain Link (owner, 2026-11-29): the looked-at monster is chained to those near it, which are dragged in toward
     * it and slowed, chains drawn between them, and nobody is harmed.
     */
    private static void soulLink() {
        faceHealed();
        var first = mob(EntityTypes.ZOMBIE, 6, 0);
        var second = mob(EntityTypes.ZOMBIE, 6, 5);
        var third = mob(EntityTypes.ZOMBIE, 6, -5);
        float h0 = first.getHealth() + second.getHealth() + third.getHealth();
        double d0 = second.distanceTo(first) + third.distanceTo(first);
        boolean cast = cast(Spell.SOUL_LINK);
        boolean bound = ChaosSpells.linked(first) && ChaosSpells.linked(second) && ChaosSpells.linked(third);
        int drawn = ChaosSpells.chainLinks();
        for (int i = 0; i < 20; i++) ChaosSpells.tickLinks();
        double pulled = d0 - (second.distanceTo(first) + third.distanceTo(first));
        boolean slowed = second.hasEffect(net.minecraft.world.effect.MobEffects.SLOWNESS)
                && first.hasEffect(net.minecraft.world.effect.MobEffects.SLOWNESS);
        float harmed = h0 - (first.getHealth() + second.getHealth() + third.getHealth());
        check(
                "spell_chain_link_drags_and_slows",
                cast && bound && drawn >= 2 && pulled > 2 && slowed && harmed == 0,
                "bound=" + bound + " links drawn=" + drawn + " pulled " + String.format("%.2f", pulled) + " slowed="
                        + slowed + " harmed " + harmed);
        clean();
    }

    /** A hexed monster is a chicken that harms nobody and keeps its health; a boss is only weakened. */
    private static void enfeeble() {
        faceFresh();
        var zombie = mob(EntityTypes.ZOMBIE, 6, 0);
        boolean cast = cast(Spell.ENFEEBLE);
        boolean chicken = ChickenHex.hexed(zombie) && zombie.hasAttached(ModData.CHICKEN);
        float harm = SpellSchools.incoming(caster, caster.damageSources().mobAttack(zombie), 10);
        boolean whole = zombie.getHealth() == zombie.getMaxHealth();
        clean();
        check(
                "spell_chicken_hex_makes_a_harmless_chicken",
                cast && chicken && harm == 0 && whole && !zombie.hasAttached(ModData.CHICKEN),
                "chicken=" + chicken + ", 10 became " + harm);
        faceFresh();
        var warden = mob(EntityTypes.WARDEN, 6, 0);
        cast = cast(Spell.ENFEEBLE);
        harm = SpellSchools.incoming(caster, caster.damageSources().mobAttack(warden), 10);
        check(
                "spell_chicken_hex_only_weakens_the_mighty",
                cast && !ChickenHex.hexed(warden) && Math.abs(harm - 5) < 1e-3,
                "10 became " + harm);
        clean();
        faceFresh();
        var duck = tough(6, 0);
        cast = castPerk(Spell.ENFEEBLE, "Sitting Duck");
        float first = SpellSchools.incoming(duck, caster.damageSources().playerAttack(caster), 10),
                second = SpellSchools.incoming(duck, caster.damageSources().playerAttack(caster), 10);
        check("spell_chicken_hex_sitting_duck", cast && first == 20 && second == 10, first + " then " + second);
        clean();
        faceFresh();
        var one = mob(EntityTypes.ZOMBIE, 6, 0);
        var two = mob(EntityTypes.ZOMBIE, 6, 2);
        var far = mob(EntityTypes.ZOMBIE, 6, 9);
        cast = castPerk(Spell.ENFEEBLE, "Whole Flock");
        check(
                "spell_chicken_hex_whole_flock",
                cast && ChickenHex.hexed(one) && ChickenHex.hexed(two) && !ChickenHex.hexed(far),
                ChickenHex.count() + " chickens");
        clean();
    }

    /** The face scares what is close at once and what it passes as it goes, and nothing behind the caster. */
    private static void fright() {
        faceFresh();
        var near = mob(EntityTypes.ZOMBIE, 2.5, 0);
        var ahead = mob(EntityTypes.ZOMBIE, 14, 1);
        var behind = mob(EntityTypes.ZOMBIE, -8, 0);
        near.setTarget(caster);
        ahead.setTarget(caster);
        boolean cast = cast(Spell.FRIGHT);
        boolean atOnce = ChaosSpells.afraid(near) && !ChaosSpells.afraid(ahead);
        for (int i = 0; i < GhostFace.LIFE + 1; i++) SpellShow.tick();
        boolean passed = ChaosSpells.afraid(ahead) && ahead.getTarget() == null && !ChaosSpells.afraid(behind);
        check(
                "spell_fright_rushes_ahead",
                cast && atOnce && passed && SpellKit.live("displays") == 0,
                "at once=" + atOnce + " passed=" + passed);
        clean();
        // Everything with a mind runs: a cow, a villager, a slime. A pet stays, and a boss only falters.
        faceFresh();
        var herd = List.of(mob(EntityTypes.COW, 6, 1), mob(EntityTypes.VILLAGER, 9, -1), mob(EntityTypes.SLIME, 12, 1));
        var pet = mob(EntityTypes.WOLF, 8, 0);
        pet.tame(caster);
        var warden = mob(EntityTypes.WARDEN, 13, 0);
        cast = cast(Spell.FRIGHT);
        for (int i = 0; i < GhostFace.LIFE + 1; i++) SpellShow.tick();
        boolean all = herd.stream().allMatch(ChaosSpells::afraid);
        boolean falters = !ChaosSpells.afraid(warden) && ChaosSpells.ENFEEBLED.containsKey(warden);
        check(
                "spell_fright_scares_animals_and_villagers",
                cast && all && !ChaosSpells.afraid(pet) && falters,
                "herd " + herd.stream().map(ChaosSpells::afraid).toList() + ", pet " + ChaosSpells.afraid(pet)
                        + ", boss falters " + falters);
        clean();
    }

    /**
     * Doom on an animal: a skull over it, one random curse, 35% more harm from everything. With Weakness, Burning and
     * Terror in use a zombie suffers those three and one more, deals 30% less, and the skull goes when it ends.
     */
    private static void doom() {
        faceFresh();
        var cow = mob(EntityTypes.COW, 6, 0);
        boolean cast = cast(Spell.DOOM);
        var d = ChaosSpells.doomed(cow);
        boolean one = d != null && d.curses.size() == 1 && d.skull != null && !d.skull.isRemoved();
        float harm = SpellSchools.incoming(cow, level.damageSources().generic(), 10);
        clean();
        faceFresh();
        var zombie = mob(EntityTypes.ZOMBIE, 6, 0);
        boolean cast2 = castWith(Spell.DOOM, new int[] {1, 1, 2});
        var z = ChaosSpells.doomed(zombie);
        boolean chosen = z != null
                && z.curses.size() == 4
                && z.curses.containsAll(
                        EnumSet.of(ChaosSpells.Curse.WEAKNESS, ChaosSpells.Curse.BURNING, ChaosSpells.Curse.TERROR))
                && zombie.getRemainingFireTicks() > 0
                && ChaosSpells.afraid(zombie);
        float dealt = SpellSchools.incoming(caster, caster.damageSources().mobAttack(zombie), 10);
        for (int i = 0; i < 400 && ChaosSpells.doomed(zombie) != null; i++) ChaosSpells.tickDoom();
        boolean ends = ChaosSpells.doomed(zombie) == null && (z == null || z.skull == null || z.skull.isRemoved());
        check(
                "spell_doom_curses",
                cast && one && Math.abs(harm - 13.5) < 1e-3 && cast2 && chosen && Math.abs(dealt - 7) < 1e-3 && ends,
                "cow " + (d == null ? "not doomed" : d.curses + " skull=" + (d.skull != null)) + " took " + harm
                        + "; zombie " + (z == null ? "not doomed" : z.curses) + " fire "
                        + zombie.getRemainingFireTicks()
                        + " afraid " + ChaosSpells.afraid(zombie) + " dealt " + dealt + " ends=" + ends);
        clean();
    }
}
