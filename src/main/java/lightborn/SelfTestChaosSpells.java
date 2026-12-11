package lightborn;

import static lightborn.SelfTest.caster;
import static lightborn.SelfTest.check;
import static lightborn.SelfTest.level;
import static lightborn.SpellTestKit.*;

import java.util.EnumSet;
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

    /** The weakened monster deals half its harm. */
    private static void enfeeble() {
        faceFresh();
        var zombie = mob(EntityTypes.ZOMBIE, 6, 0);
        boolean cast = cast(Spell.ENFEEBLE);
        float harm = SpellSchools.incoming(caster, caster.damageSources().mobAttack(zombie), 10);
        check(
                "spell_enfeeble_halves_harm",
                cast && ChaosSpells.live("enfeebled") == 1 && Math.abs(harm - 5) < 1e-3,
                "10 became " + harm);
        clean();
    }

    /** The monster near runs from you and forgets you. */
    private static void fright() {
        faceFresh();
        var zombie = mob(EntityTypes.ZOMBIE, 4, 0);
        zombie.setNoAi(false);
        zombie.setTarget(caster);
        boolean cast = cast(Spell.FRIGHT);
        boolean afraid = ChaosSpells.afraid(zombie) && zombie.getTarget() == null;
        check("spell_fright_scatters", cast && afraid, "afraid=" + afraid);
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
