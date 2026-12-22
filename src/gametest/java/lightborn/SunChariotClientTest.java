package lightborn;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.client.CameraType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

/**
 * The Sun Chariot with a real rider at the reins (owner, 2026-12-22): W gallops where you look, right-click held goes
 * faster for more mana, left-click explodes it and springs you clear, Shift steps off, and an empty mana bar ends it.
 */
public final class SunChariotClientTest implements FabricClientGameTest {
    /** Where the rider was, and what mana was left, at one moment. */
    private record Mark(double x, float mana) {}

    @Override
    public void runTest(ClientGameTestContext ctx) {
        ctx.getInput().resizeWindow(1600, 900);
        TestWorldSave save;
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            save = sp.getWorldSave();
            ctx.waitTicks(40);
            HeldPoseClientTest.openField(ctx, sp);
            sp.getServer().runCommand("time set day");
            sp.getServer().runCommand("title @a clear");
            sp.getServer().runOnServer(s -> {
                var p = rider(s.getPlayerList().getPlayers());
                p.setGameMode(GameType.SURVIVAL);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.STARTER_STAFF));
                p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModItems.TOMES.get(Spell.SUN_CHARIOT)));
                for (int i = 0; i < 4; i++) {
                    Mob m = EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
                    m.setNoAi(true);
                    m.setPos(p.getX() + 34 + i * 2, p.getY(), p.getZ() + (i % 2 * 2 - 1) * 1.4);
                    p.level().addFreshEntity(m);
                }
            });
            ctx.getInput().lookAt(-90f, 6f);
            ctx.waitTicks(5);

            // The click that casts it is still held as it comes up: that must not count as "faster".
            ctx.getInput().holdKey(o -> o.keyUse);
            ctx.waitTicks(4);
            require(riding(ctx), "Right-click with the tome did not put the player in the chariot");
            require(!spurred(ctx), "The click that cast it already spurs it on");
            ctx.getInput().releaseKey(o -> o.keyUse);
            ctx.getInput().holdKey(o -> o.keyUp);
            ctx.waitTicks(14);
            ctx.takeScreenshot("chariot_first_person");
            Mark a = mark(sp);
            var steps = new ArrayList<Double>();
            double x = ctx.computeOnClient(mc -> mc.player.getX());
            for (int i = 0; i < 20; i++) {
                ctx.waitTick();
                double now = ctx.computeOnClient(mc -> mc.player.getX());
                steps.add(now - x);
                x = now;
            }
            Mark b = mark(sp);
            double least = steps.stream().mapToDouble(d -> d).min().orElse(0);
            double most = steps.stream().mapToDouble(d -> d).max().orElse(0);
            require(least > .5 && most - least < .35, "The ride is not smooth: " + steps);

            ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
            ctx.getInput().holdKey(o -> o.keyUse);
            ctx.waitTicks(3);
            require(spurred(ctx), "Holding right-click does not spur it on");
            Mark c = mark(sp);
            ctx.waitTicks(10);
            ctx.takeScreenshot("chariot_fast_behind");
            ctx.waitTicks(10);
            Mark d = mark(sp);
            double calm = b.x - a.x, fast = d.x - c.x;
            float cost = a.mana - b.mana, more = c.mana - d.mana;
            require(fast > calm * 1.35, "Right-click is no faster: " + calm + " then " + fast + " blocks a second");
            require(cost > 2 && more > cost * 1.8, "Mana a second: " + cost + " at a gallop, " + more + " when fast");
            boolean burned = sp.getServer()
                    .computeOnServer(s -> husks(s.getPlayerList().getPlayers())
                            .anyMatch(m -> m.isOnFire() || m.getHealth() < m.getMaxHealth()));
            require(burned, "It ran past the husks without hurting one");
            ctx.getInput().releaseKey(o -> o.keyUse);

            // Seen from the front, then exploded.
            ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
            ctx.waitTicks(6);
            ctx.takeScreenshot("chariot_from_ahead");
            ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
            float health = sp.getServer()
                    .computeOnServer(s -> rider(s.getPlayerList().getPlayers()).getHealth());
            ctx.getInput().pressKey(o -> o.keyAttack);
            ctx.waitTicks(3);
            require(!riding(ctx), "Left-click did not throw the rider clear");
            ctx.getInput().releaseKey(o -> o.keyUp);
            ctx.waitTicks(7);
            ctx.takeScreenshot("chariot_explodes");
            ctx.waitTicks(4);
            ctx.takeScreenshot("chariot_explodes_late");
            ctx.waitTicks(50);
            sp.getServer().runOnServer(s -> {
                var p = rider(s.getPlayerList().getPlayers());
                require(p.onGround() && p.getHealth() >= health, "The explosion or the landing hurt the rider");
                require(p.getCooldowns().isOnCooldown(p.getOffhandItem()), "No cooldown after the ride");
                require(p.level().getEntities(SunTeam.TYPE, t -> true).isEmpty(), "The team was left behind");
            });

            // Stepping off: no explosion, the team runs on and fades.
            cast(sp, 100);
            ctx.waitTicks(12);
            require(riding(ctx), "The second cast did not mount");
            ctx.getInput().holdKey(o -> o.keyShift);
            ctx.waitTicks(4);
            ctx.getInput().releaseKey(o -> o.keyShift);
            require(!riding(ctx), "Shift does not step off");
            ctx.waitTicks(30);
            require(
                    sp.getServer()
                            .computeOnServer(s -> rider(s.getPlayerList().getPlayers())
                                    .level()
                                    .getEntities(SunTeam.TYPE, t -> true)
                                    .isEmpty()),
                    "The empty chariot never faded");

            // Running dry ends it.
            cast(sp, 24);
            ctx.waitTicks(4);
            require(riding(ctx), "The third cast did not mount");
            ctx.waitTicks(40);
            require(!riding(ctx), "It went on with no mana");

            // A mount that came back out of the rider's own file, as after a crash, has no spell behind it.
            for (boolean staff : new boolean[] {false, true}) {
                sp.getServer().runOnServer(s -> {
                    var p = rider(s.getPlayerList().getPlayers());
                    var mount = staff
                            ? new StaffFlight.Mount(StaffFlight.TYPE, p.level())
                            : new SunTeam(SunTeam.TYPE, p.level());
                    mount.snapTo(p.getX(), p.getY(), p.getZ(), -90, 0);
                    p.level().addFreshEntity(mount);
                    require(p.startRiding(mount, true, true), "Could not sit on a bare mount");
                });
                ctx.waitTicks(6);
                require(!mounted(ctx), "A mount with no spell behind it still carries its rider");
            }

            // Leaving the game in mid-ride.
            cast(sp, 100);
            ctx.waitTicks(8);
            require(riding(ctx), "The fourth cast did not mount");
        }
        try (TestSingleplayerContext sp = save.open()) {
            ctx.waitTicks(10);
            require(!mounted(ctx), "The chariot was saved with its rider");
        }
    }

    private static void cast(TestSingleplayerContext sp, float mana) {
        sp.getServer().runOnServer(s -> {
            var p = rider(s.getPlayerList().getPlayers());
            Progression.setMana(p, mana);
            p.getCooldowns().removeCooldown(p.getCooldowns().getCooldownGroup(p.getOffhandItem()));
            require(Spells.cast(p, p.getOffhandItem()), "The cast failed");
        });
    }

    private static Mark mark(TestSingleplayerContext sp) {
        return sp.getServer().computeOnServer(s -> {
            var p = rider(s.getPlayerList().getPlayers());
            return new Mark(p.getX(), Progression.mana(p));
        });
    }

    private static java.util.stream.Stream<Mob> husks(List<ServerPlayer> players) {
        var p = players.getFirst();
        return p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(120)).stream()
                .filter(m -> m.getType() == EntityTypes.HUSK);
    }

    private static ServerPlayer rider(List<ServerPlayer> players) {
        return players.getFirst();
    }

    private static boolean riding(ClientGameTestContext ctx) {
        return ctx.computeOnClient(mc -> mc.player.getVehicle() instanceof SunTeam);
    }

    private static boolean mounted(ClientGameTestContext ctx) {
        return ctx.computeOnClient(mc -> mc.player.isPassenger());
    }

    private static boolean spurred(ClientGameTestContext ctx) {
        return ctx.computeOnClient(mc -> mc.player.getVehicle() instanceof SunTeam t && t.spurred);
    }

    private static void require(boolean ok, String wrong) {
        if (!ok) throw new AssertionError(wrong);
    }
}
