package lightborn;

import static lightborn.SelfTest.caster;
import static lightborn.SelfTest.check;
import static lightborn.SelfTest.level;
import static lightborn.SpellTestKit.*;

import net.minecraft.core.BlockPos;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.Blocks;

/**
 * The frost school's spells ({@link FrostSpells}), each cast for real by the test player on the
 * spell field, facing east.
 */
final class SelfTestFrostSpells {
    private SelfTestFrostSpells() {}

    static void run() {
        try {
            winterSpells();
            frostbolt();
            sentinel();
            blizzard();
            frostwalk();
            frostbite();
        } finally {
            clean();
            faceFresh();
        }
    }

    private static void winterSpells() {
        faceFresh();
        var target = tough(5, 0);
        tough(3, 3);
        boolean eye = cast(Spell.EYE_OF_WINTER);
        for (int tick = 0; tick < 28; tick++) {
            FrostSpells.tickWinterEyes();
            Spells.tickProjectiles();
        }
        boolean straight = SpellKit.DISPLAYS.stream()
                .filter(d -> d.entityTags().contains("lightborn_winter_vortex"))
                .anyMatch(d ->
                        Math.abs(d.getX() - caster.getX() - 3.354) < .01 && Math.abs(d.getZ() - caster.getZ()) < .01);
        check(
                "eye_of_winter_flies_straight_and_shards_slow",
                eye && straight && target.getHealth() < target.getMaxHealth() && target.hasEffect(MobEffects.SLOWNESS),
                straight + ", target HP " + target.getHealth());
        for (int tick = 28; tick < 120; tick++) {
            FrostSpells.tickWinterEyes();
            Spells.tickProjectiles();
        }
        boolean atEnd = SpellKit.DISPLAYS.stream()
                .filter(d -> d.entityTags().contains("lightborn_winter_vortex"))
                .anyMatch(d -> Math.abs(d.getX() - caster.getX() - 11.91) < .01);
        FrostSpells.tickWinterEyes();
        check(
                "eye_of_winter_lasts_six_seconds",
                atEnd
                        && SpellKit.DISPLAYS.stream()
                                .noneMatch(d -> d.entityTags().contains("lightborn_winter_vortex")),
                atEnd);
        Spells.PROJECTILES.removeIf(pr -> pr.owner == caster && pr.spell == Spell.EYE_OF_WINTER);
        clean();

        faceFresh();
        lookDown(6);
        var aim = SpellKit.groundAim(caster, 20);
        var foundation = aim != null
                ? BlockPos.containing(aim).below()
                : caster.blockPosition().below();
        var before = level.getBlockState(foundation);
        boolean bomb = cast(Spell.FROST_BOMB);
        var foe = tough(6, 1);
        boolean timed = true;
        for (int tick = 1; tick <= 80; tick++) {
            float health = foe.getHealth();
            FrostSpells.tickFrostBombs();
            timed &= (foe.getHealth() < health) == (tick % 20 == 0);
        }
        check(
                "frost_bomb_rises_then_bursts_without_breaking_terrain",
                aim != null && bomb && timed && level.getBlockState(foundation) == before,
                "timed=" + timed + ", after burst HP=" + foe.getHealth());
        clean();
    }

    private static void frostbolt() {
        faceFresh();
        var wall = caster.blockPosition().offset(8, 1, 0);
        var prior = level.getBlockState(wall);
        try {
            level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
            var a = tough(3.5, 0);
            var b = tough(5.5, 0);
            var splash = tough(7, 1.4);
            boolean cast = cast(Spell.FROSTBOLT);
            for (int i = 0; i < 22; i++) Spells.tickProjectiles();
            boolean pierced = a.getHealth() < a.getMaxHealth()
                    && b.getHealth() < b.getMaxHealth()
                    && a.hasEffect(MobEffects.SLOWNESS)
                    && b.hasEffect(MobEffects.SLOWNESS)
                    && splash.getHealth() == splash.getMaxHealth();
            for (int i = 0; i < 12; i++) Spells.tickProjectiles();
            check(
                    "frostbolt_pierces_then_shatters_at_terrain",
                    cast
                            && pierced
                            && splash.getHealth() < splash.getMaxHealth()
                            && Spells.PROJECTILES.stream().noneMatch(shot -> shot.spell == Spell.FROSTBOLT),
                    a.getHealth() + " / " + b.getHealth() + " / " + splash.getHealth());
        } finally {
            level.setBlockAndUpdate(wall, prior);
            clean();
        }
    }

    /** An ice crystal rises where you look; each second it shoots the monster it sees, which is then chilled. */
    private static void sentinel() {
        faceHealed();
        double dmg = Spells.damage(caster, Spell.SENTINEL);
        var zombie = mob(EntityTypes.ZOMBIE, 7, 0);
        float z0 = zombie.getHealth();
        lookDown(4);
        boolean cast = cast(Spell.SENTINEL);
        for (int i = 0; i < FrostSpells.SENTRY_PERIOD; i++) FrostSpells.tickSentries();
        float lost = z0 - zombie.getHealth();
        boolean chilled = FrostSpells.sentryChilled(zombie) && zombie.hasEffect(MobEffects.SLOWNESS);
        // A chilled monster takes 30% more from everything else.
        float more = SpellSchools.incoming(zombie, caster.damageSources().playerAttack(caster), 10);
        for (int i = 0; i < FrostSpells.SENTRY_TICKS; i++) FrostSpells.tickSentries();
        boolean ends = FrostSpells.live("sentries") == 0;
        check(
                "spell_sentinel_shoots_and_chills",
                cast && lost >= dmg - 1e-3 && chilled && Math.abs(more - 13) < 1e-3 && ends,
                "lost " + lost + " of " + dmg + " chilled=" + chilled + " 10 became " + more + " gone=" + ends);
        clean();
    }

    /** The storm slows, freezes and bites what stands in it. */
    private static void blizzard() {
        faceHealed();
        double dmg = Spells.damage(caster, Spell.BLIZZARD);
        var zombie = mob(EntityTypes.ZOMBIE, 5, 0);
        var cow = mob(EntityTypes.COW, 5, 2);
        float z0 = zombie.getHealth(), c0 = cow.getHealth();
        lookDown(5);
        boolean cast = cast(Spell.BLIZZARD);
        for (int i = 0; i < 10; i++) FrostSpells.tickBlizzards();
        float lost = z0 - zombie.getHealth();
        boolean frozen =
                zombie.getTicksFrozen() >= zombie.getTicksRequiredToFreeze() && zombie.hasEffect(MobEffects.SLOWNESS);
        check(
                "spell_blizzard_freezes_and_bites",
                cast && lost >= dmg - 1e-3 && frozen && cow.getHealth() == c0,
                "lost " + lost + " of " + dmg + " frozen=" + frozen);
        clean();
    }

    /** Water under your feet freezes, 5 blocks round. */
    private static void frostwalk() {
        faceFresh();
        BlockPos below = caster.blockPosition().below();
        var was = level.getBlockState(below);
        level.setBlockAndUpdate(below, Blocks.WATER.defaultBlockState());
        level.setBlockAndUpdate(below.above(), Blocks.AIR.defaultBlockState());
        boolean cast = cast(Spell.FROSTWALK);
        FrostSpells.tickFrost();
        boolean ice = level.getBlockState(below).is(Blocks.FROSTED_ICE);
        level.setBlockAndUpdate(below, was);
        ice &= FrostSpells.FROST_RADIUS == 5;
        check("spell_frostwalk_freezes_water", cast && ice, "ice=" + ice);
        clean();
    }

    /**
     * Frostbite (owner, 2026-11-23): three Sentinel-strength blows bite where two do not, one Frost Nova blow bites at
     * once, the bitten shake (frozen through) and are slowed, a shatter spends it, and a stray, which the cold cannot
     * touch, is spared.
     */
    private static void frostbite() {
        faceFresh();
        var zombie = tough(4, 0);
        Frostbite.add(zombie, caster, 34);
        Frostbite.add(zombie, caster, 34);
        boolean notYet = !Frostbite.bitten(zombie);
        Frostbite.add(zombie, caster, 34);
        boolean bitten = Frostbite.bitten(zombie) && zombie.isFullyFrozen() && zombie.hasEffect(MobEffects.SLOWNESS);
        Frostbite.clear(zombie);
        boolean spent = !Frostbite.bitten(zombie);
        var nova = tough(4, 2);
        Frostbite.add(nova, caster, Frostbite.FULL);
        boolean oneBlow = Frostbite.bitten(nova);
        var stray = mob(EntityTypes.STRAY, 4, -2);
        Frostbite.add(stray, caster, Frostbite.FULL);
        boolean spared = !Frostbite.bitten(stray);
        check(
                "frostbite_builds_and_bites",
                notYet && bitten && spent && oneBlow && spared,
                "two=" + !notYet + " three=" + bitten + " spent=" + spent + " nova=" + oneBlow + " stray=" + !spared);
        Frostbite.clearAll();
        clean();
    }
}
