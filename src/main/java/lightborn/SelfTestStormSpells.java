package lightborn;

import static lightborn.SelfTest.caster;
import static lightborn.SelfTest.check;
import static lightborn.SelfTest.level;
import static lightborn.SpellTestKit.*;

import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.phys.AABB;

/**
 * The storm school's spells ({@link StormSpells}), each cast for real by the test player on the
 * spell field, facing east.
 */
final class SelfTestStormSpells {
    private SelfTestStormSpells() {}

    static void run() {
        try {
            orbOfStorms();
            spark();
            ballLightning();
            cyclone();
            tempest();
        } finally {
            clean();
            faceFresh();
        }
    }

    private static void orbOfStorms() {
        faceFresh();
        lookDown(5);
        boolean cast = cast(Spell.ORB_OF_STORMS);
        boolean aura = SpellKit.DISPLAYS.stream().anyMatch(d -> d.entityTags().contains("lightborn_storm_aura"));
        var target = tough(5, 1);
        var second = tough(7, -2);
        var outside = tough(5, 7);
        StormSpells.feedStormOrb(caster, Spell.CHAIN_LIGHTNING);
        float bonus = target.getHealth(), secondBonus = second.getHealth();
        StormSpells.feedStormOrb(caster, Spell.CHAIN_LIGHTNING);
        boolean limited = target.getHealth() == bonus;
        for (int i = 0; i < 20; i++) StormSpells.tickStormOrbs();
        check(
                "storm_orb_has_its_own_pulse_and_limits_bonus_strikes",
                cast
                        && aura
                        && bonus < target.getMaxHealth()
                        && secondBonus < second.getMaxHealth()
                        && limited
                        && target.getHealth() < bonus
                        && second.getHealth() < secondBonus
                        && outside.getHealth() == outside.getMaxHealth(),
                bonus + " then " + target.getHealth());
        clean();
    }

    private static void spark() {
        faceFresh();
        var bank = caster.blockPosition().offset(3, 0, 0);
        var corners = net.minecraft.core.BlockPos.betweenClosedStream(bank.offset(0, 0, -2), bank.offset(0, 1, 2))
                .map(net.minecraft.core.BlockPos::immutable)
                .toList();
        var states = corners.stream().map(level::getBlockState).toList();
        try {
            var stone = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
            for (var pos : corners) if (pos.getY() == bank.getY()) level.setBlockAndUpdate(pos, stone);
            var inFront = tough(1, 0);
            var aboveCover = tough(4, 0);
            boolean flew = cast(Spell.SPARK);
            for (int i = 0; i < 20; i++) StormSpells.tickSparks();
            check(
                    "spark_pierces_monsters_and_flies_over_one_block_cover",
                    flew
                            && inFront.getHealth() < inFront.getMaxHealth()
                            && aboveCover.getHealth() < aboveCover.getMaxHealth()
                            && StormSpells.live("sparks") == 7,
                    inFront.getHealth() + " front / " + aboveCover.getHealth() + " past cover");
            clean();

            for (var pos : corners) level.setBlockAndUpdate(pos, stone);
            // Behind the caster. A forward shot can only reach it after reflecting.
            var reflected = tough(-1, 0);
            var crossedTwice = tough(1, 0);
            var screened = tough(4, 0);
            boolean cast = cast(Spell.SPARK);
            boolean seven = StormSpells.live("sparks") == 7;
            for (int i = 0; i < 8; i++) StormSpells.tickSparks();
            float onFirstPass = crossedTwice.getHealth();
            for (int i = 8; i < 100; i++) StormSpells.tickSparks();
            boolean oncePerSpark = onFirstPass < crossedTwice.getMaxHealth() && crossedTwice.getHealth() == onFirstPass;
            boolean lasted = StormSpells.live("sparks") > 0;
            StormSpells.tickSparks();
            check(
                    "spark_ricochets_and_does_not_pass_through_wall",
                    cast
                            && seven
                            && reflected.getHealth() < reflected.getMaxHealth()
                            && screened.getHealth() == screened.getMaxHealth()
                            && oncePerSpark
                            && lasted
                            && StormSpells.live("sparks") == 0,
                    reflected.getHealth() + " reflected / " + screened.getHealth() + " screened, lasted=" + lasted
                            + ", once per spark=" + oncePerSpark);
        } finally {
            for (int i = 0; i < corners.size(); i++) level.setBlockAndUpdate(corners.get(i), states.get(i));
            clean();
        }
    }

    /** The orb zaps a monster near it and spares the cow. */
    private static void ballLightning() {
        face();
        double zap = Spells.damage(caster, Spell.BALL_LIGHTNING);
        var zombie = mob(EntityTypes.ZOMBIE, 3, 0);
        var cow = mob(EntityTypes.COW, 3, 2.5);
        float z0 = zombie.getHealth(), c0 = cow.getHealth();
        var wall = caster.blockPosition().offset(3, 1, 0);
        var previous = level.getBlockState(wall);
        level.setBlockAndUpdate(wall, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        boolean orb = cast(Spell.BALL_LIGHTNING);
        for (int i = 0; i < 20; i++) StormSpells.tickOrbs();
        boolean crossed = !StormSpells.ORBS.isEmpty() && StormSpells.ORBS.getLast().pos.x > wall.getX() + 1;
        boolean lit = StormSpells.ORBS.isEmpty()
                ? false
                : net.minecraft.core.BlockPos.betweenClosedStream(wall.offset(-1, -1, -1), wall.offset(3, 2, 1))
                        .anyMatch(pos -> level.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.LIGHT));
        level.setBlockAndUpdate(wall, previous);
        check("ball_lightning_crosses_solids_and_emits_light", crossed && lit, crossed + "/" + lit);
        float lost = z0 - zombie.getHealth();
        check(
                "spell_ball_lightning_zaps_monsters",
                orb && lost >= zap - 1e-3 && cow.getHealth() == c0,
                "zombie -" + lost + " (zap " + zap + ") cow -" + (c0 - cow.getHealth()));
        clean();
    }

    /** The whirlwind catches the monster ahead, cutting it and lifting it, and leaves the cow beside you alone. */
    private static void cyclone() {
        face();
        double dmg = Spells.damage(caster, Spell.CYCLONE);
        var zombie = mob(EntityTypes.ZOMBIE, 3.5, 0);
        var cow = mob(EntityTypes.COW, -3, 0);
        float z0 = zombie.getHealth(), c0 = cow.getHealth();
        boolean cast = cast(Spell.CYCLONE);
        StormSpells.tickGales();
        float lost = z0 - zombie.getHealth();
        double lift = zombie.getDeltaMovement().y;
        check(
                "spell_cyclone_catches_and_lifts",
                cast && StormSpells.live("gales") == 1 && lost >= dmg - 1e-3 && lift > .05 && cow.getHealth() == c0,
                "lost " + lost + " of " + dmg + " lift=" + String.format("%.2f", lift));
        clean();
    }

    /** Each second lightning strikes the monsters nearest you. */
    private static void tempest() {
        faceHealed();
        double dmg = Spells.damage(caster, Spell.TEMPEST);
        var zombie = mob(EntityTypes.ZOMBIE, 6, 0);
        float z0 = zombie.getHealth();
        boolean cast = cast(Spell.TEMPEST);
        StormSpells.tickTempests();
        float lost = z0 - zombie.getHealth();
        check(
                "spell_tempest_strikes_and_burns",
                cast && lost >= dmg - 1e-3 && zombie.isOnFire() && StormSpells.live("tempests") == 1,
                "lost " + lost + " of " + dmg + " burning=" + zombie.isOnFire());
        level.getEntitiesOfClass(
                        net.minecraft.world.entity.LightningBolt.class, new AABB(caster.blockPosition()).inflate(32))
                .forEach(net.minecraft.world.entity.Entity::discard);
        clean();
    }
}
