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
        // Crits off: a chance of 5% to strike half as hard again is no way to hold a hit to its sum.
        var crit = caster.getAttribute(ModAttributes.SPELL_CRIT);
        var noCrit = ModItems.id("selftest_storm_spells_no_crit");
        crit.addOrReplacePermanentModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                noCrit, -1, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
        try {
            stormRods();
            spark();
            ballLightning();
            cyclone();
            tempest();
        } finally {
            crit.removeModifier(noCrit);
            clean();
            faceFresh();
        }
    }

    /** Two rods join into a fence that shocks what stands in it; a third takes down the first, but for Third Rod. */
    private static void stormRods() {
        faceFresh();
        double shock = Spells.damage(caster, Spell.ORB_OF_STORMS);
        boolean raised = rod(7, -3.5);
        var lone = tough(7, -5.5);
        for (int i = 0; i < 20; i++) SpellShow.tick();
        float zapped = 500 - lone.getHealth();
        lone.discard();
        raised &= rod(7, 3.5);
        // Midway along the fence as it really stands: a block on the field can stop a rod short of its aim.
        var posts = SpellShow.running(StormRod.class);
        var middle = posts.getFirst().where().lerp(posts.getLast().where(), .5).subtract(caster.position());
        var crossing = tough(middle.x, middle.z);
        var clear = tough(14, 0);
        for (int i = 0; i < 8; i++) SpellShow.tick();
        float fenced = 500 - crossing.getHealth(), spared = 500 - clear.getHealth();
        check(
                "storm_rods_zap_alone_and_fence_together",
                raised
                        && Math.abs(zapped - shock * StormRod.ZAP_SHARE) < .05
                        && Math.abs(fenced - shock) < .05
                        && spared == 0,
                "zap " + zapped + ", fence " + fenced + " of " + shock + ", clear of it " + spared + ", rods at "
                        + SpellShow.running(StormRod.class).stream()
                                .map(p -> p.where().subtract(caster.position()).toString())
                                .toList());
        boolean more = rod(11, 3.5);
        for (int i = 0; i < 2; i++) SpellShow.tick();
        int stand = SpellShow.running(StormRod.class).size();
        caster.setYRot((float) Math.toDegrees(Math.atan2(-11, -3.5)));
        caster.setYHeadRot(caster.getYRot());
        more &= castWith(Spell.ORB_OF_STORMS, new int[] {0, 1, 0});
        for (int i = 0; i < 2; i++) SpellShow.tick();
        int third = SpellShow.running(StormRod.class).size();
        for (int i = 0; i < 560; i++) SpellShow.tick();
        int late = SpellShow.running(StormRod.class).size();
        for (int i = 0; i < 60; i++) SpellShow.tick();
        check(
                "storm_rods_stand_two_at_most_for_30_seconds",
                more
                        && stand == 2
                        && third == 3
                        && late > 0
                        && SpellShow.running(StormRod.class).isEmpty(),
                stand + " stand, " + third + " with Third Rod, " + late + " after 28 s");
        clean();
        faceFresh();
    }

    private static boolean rod(double dx, double dz) {
        caster.setYRot((float) Math.toDegrees(Math.atan2(-dx, dz)));
        caster.setYHeadRot(caster.getYRot());
        lookDown(Math.hypot(dx, dz));
        return cast(Spell.ORB_OF_STORMS);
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
