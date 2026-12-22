package lightborn;

import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

/**
 * The Crystal Castle as the player meets it: the world type in the menu, the arrival, a tower planned and built with the
 * hand, a wave fought and a spell chosen. Its pictures are the visual check of the map and the towers.
 */
public final class CastleClientTest implements FabricClientGameTest {
    private static void require(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    private static ServerPlayer player(net.minecraft.server.MinecraftServer s) {
        return s.getPlayerList().getPlayers().getFirst();
    }

    /** Stands (or floats) somewhere, looking somewhere. */
    private static void stand(
            TestSingleplayerContext sp,
            ClientGameTestContext ctx,
            GameType mode,
            double x,
            double y,
            double z,
            float yaw,
            float pitch) {
        sp.getServer().runOnServer(s -> {
            var p = player(s);
            p.setGameMode(mode);
            p.teleportTo(s.overworld(), x, y, z, Set.of(), yaw, pitch, false);
        });
        ctx.waitTicks(3);
        ctx.getInput().lookAt(yaw, pitch);
        ctx.waitTicks(8);
    }

    /** Waits, then looks down at the foremost monsters from beside their lane. */
    private static void watch(
            TestSingleplayerContext sp, ClientGameTestContext ctx, GameType mode, int wait, String name) {
        ctx.waitTicks(wait);
        double[] at = sp.getServer().computeOnServer(s -> {
            var foes = Siege.current().foes.stream()
                    .filter(f -> f.mob.isAlive() && Castle.inside(f.mob.getX(), f.mob.getZ()))
                    .sorted(java.util.Comparator.comparingDouble(SiegeFoe::toGo))
                    .toList();
            if (foes.isEmpty()) return new double[] {0, 0};
            var m = foes.get(foes.size() / 2).mob;
            return new double[] {m.getX(), m.getZ()};
        });
        double x = at[0] + 6, z = at[1] + 7, y = Castle.TOP + (mode == GameType.SPECTATOR ? 1.5 : 0);
        for (int i = 0; i < 30 && Castle.floor((int) Math.floor(x), (int) Math.floor(z)) != Castle.TOP; i++) x += .5;
        float yaw = (float) Math.toDegrees(Math.atan2(-(at[0] - x), at[1] - z));
        stand(sp, ctx, mode, x, y, z, yaw, 30);
        ctx.takeScreenshot(name);
    }

    private static void slot(ClientGameTestContext ctx, int slot) {
        ctx.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(slot));
        ctx.waitTicks(4);
    }

    private static void build(SiegeTower.Kind kind, int x, int z, int rank) {
        var g = Siege.current();
        g.earn(1000);
        var spot = g.spot(kind, new BlockPos(x, kind.lane ? 0 : Castle.TOP, z));
        if (!g.raise(kind, spot, null)) throw new AssertionError("could not build " + kind);
        for (int i = 1; i < rank; i++) g.towers.getLast().raise();
        g.earn(-1000 + kind.cost);
    }

    @Override
    public void runTest(ClientGameTestContext ctx) {
        // The owner's window: 1536 by 735 at 125%.
        ctx.getInput().resizeWindow(1920, 919);
        TestWorldSave save;
        try (TestSingleplayerContext sp = ctx.worldBuilder()
                .setUseConsistentSettings(false)
                .adjustSettings(s -> s.setWorldType(s.getNormalPresetList().stream()
                        .filter(p -> p.preset()
                                .unwrapKey()
                                .map(k -> k.identifier().getPath().equals("crystal_castle"))
                                .orElse(false))
                        .findFirst()
                        .orElseThrow(() -> new AssertionError("The Crystal Castle is not in the world type list"))))
                .create()) {
            save = sp.getWorldSave();
            ctx.waitTicks(100);
            ctx.waitTicks(60);
            ctx.takeScreenshot("castle_arrival");
            require(
                    sp.getServer().computeOnServer(s -> player(s).gameMode() == GameType.ADVENTURE),
                    "The player is not in adventure mode");
            require(
                    sp.getServer()
                            .computeOnServer(
                                    s -> player(s).getInventory().getItem(8).is(SiegeItem.HORN)),
                    "No war horn in the last slot");
            ctx.waitTicks(80);
            sp.getServer().runCommand("title @a clear");
            ctx.getInput().lookAt(180f, 4f);
            ctx.waitTicks(10);
            ctx.takeScreenshot("castle_base_north");
            ctx.getInput().lookAt(0f, -16f);
            ctx.waitTicks(10);
            ctx.takeScreenshot("castle_keep");

            stand(sp, ctx, GameType.SPECTATOR, 0, 44, 60, 180, 42);
            ctx.waitTicks(100);
            ctx.waitTicks(20);
            ctx.takeScreenshot("castle_above_south");
            stand(sp, ctx, GameType.SPECTATOR, -44, 34, -44, -45, 32);
            ctx.waitTicks(20);
            ctx.takeScreenshot("castle_above_northwest");
            stand(sp, ctx, GameType.SPECTATOR, 0, 7, -10, 180, 2);
            ctx.waitTicks(20);
            ctx.takeScreenshot("castle_north_gate");
            stand(sp, ctx, GameType.SPECTATOR, -16, 2, -24, -10, 4);
            ctx.waitTicks(10);
            ctx.takeScreenshot("castle_in_the_lane");
            stand(sp, ctx, GameType.SPECTATOR, 6, 4.5, 11, 28, 2);
            ctx.waitTicks(10);
            ctx.takeScreenshot("castle_crystal");

            // A ballista planned and built by hand.
            stand(sp, ctx, GameType.ADVENTURE, 10.5, 6, -10.5, 135, 38);
            slot(ctx, 1);
            ctx.waitTicks(10);
            ctx.takeScreenshot("castle_plan");
            int before = sp.getServer().computeOnServer(s -> Siege.current().light);
            ctx.getInput().pressKey(o -> o.keyUse);
            ctx.waitTicks(10);
            require(
                    sp.getServer().computeOnServer(s -> Siege.current().towers.size()) == 1,
                    "Right-click did not build the ballista");
            require(
                    sp.getServer().computeOnServer(s -> Siege.current().light)
                            == before - SiegeTower.Kind.BALLISTA.cost,
                    "The ballista was not paid for");
            require(
                    ctx.computeOnClient(mc -> mc.player.getAttached(Siege.LIGHT))
                            == before - SiegeTower.Kind.BALLISTA.cost,
                    "The screen shows another amount of Light");
            slot(ctx, 7);
            ctx.waitTicks(8);
            ctx.takeScreenshot("castle_hammer");

            // One of each, side by side and in the lane.
            sp.getServer().runOnServer(s -> {
                for (var t : java.util.List.copyOf(Siege.current().towers)) {
                    t.remove();
                    Siege.current().towers.remove(t);
                }
                build(SiegeTower.Kind.BALLISTA, -9, 4, 1);
                build(SiegeTower.Kind.CANNON, -9, 0, 1);
                build(SiegeTower.Kind.FROST, -9, -4, 1);
                build(SiegeTower.Kind.STORM, 8, 6, 3);
                build(SiegeTower.Kind.BALLISTA, 8, -5, 2);
                build(SiegeTower.Kind.WALL, -3, -2, 1);
                build(SiegeTower.Kind.WALL, 0, -2, 2);
                build(SiegeTower.Kind.FIRE, 0, 5, 1);
            });
            stand(sp, ctx, GameType.SPECTATOR, 3, 9.5, 1, 90, 24);
            ctx.waitTicks(10);
            ctx.takeScreenshot("castle_towers_row");
            stand(sp, ctx, GameType.SPECTATOR, 1, 3, 9, 175, 8);
            ctx.waitTicks(10);
            ctx.takeScreenshot("castle_lane_pieces");
            stand(sp, ctx, GameType.SPECTATOR, 2.5, 8.6, 1, -110, 8);
            ctx.waitTicks(10);
            ctx.takeScreenshot("castle_towers_levels");

            // The second wave comes, north and west.
            sp.getServer().runOnServer(s -> {
                Siege.current().wave = 3;
                Siege.current().begin(null);
            });
            slot(ctx, 0);
            // From the rampart over the pack that is furthest on, north lane first.
            watch(sp, ctx, GameType.ADVENTURE, 260, "castle_fight_a");
            watch(sp, ctx, GameType.SPECTATOR, 90, "castle_fight_b");
            watch(sp, ctx, GameType.SPECTATOR, 90, "castle_fight_c");
            // Cut short: every monster falls, and the books come.
            for (int i = 0;
                    i < 60 && sp.getServer().computeOnServer(s -> Siege.current().phase == Siege.Phase.FIGHT);
                    i++) {
                sp.getServer().runOnServer(s -> {
                    var g = Siege.current();
                    g.rush();
                    for (var f : java.util.List.copyOf(g.foes)) Siege.strike(g.level, f.mob, 500);
                });
                ctx.waitTicks(2);
            }
            require(
                    sp.getServer().computeOnServer(s -> Siege.current().phase == Siege.Phase.PICK),
                    "No spells to choose after the wave");
            stand(sp, ctx, GameType.ADVENTURE, .5, 6, 40.5, 92, 2);
            ctx.waitTicks(80);
            ctx.takeScreenshot("castle_books");
            int had =
                    sp.getServer().computeOnServer(s -> Siege.spells(player(s)).size());
            stand(sp, ctx, GameType.ADVENTURE, -3.6, 6, 40.5, 90, 8);
            ctx.getInput().pressKey(o -> o.keyUse);
            ctx.waitTicks(10);
            require(
                    sp.getServer().computeOnServer(s -> Siege.spells(player(s)).size()) == had + 1,
                    "Right-click on a book gave no spell");
            require(
                    sp.getServer().computeOnServer(s -> Siege.current().phase == Siege.Phase.BUILD),
                    "The choice did not lead back to building");

            // The boss, on its way down the north lane.
            sp.getServer().runOnServer(s -> {
                var g = Siege.current();
                g.wave = 5;
                g.begin(null);
                g.only(SiegeFoe.Kind.BOSS);
            });
            watch(sp, ctx, GameType.SPECTATOR, 230, "castle_boss");
            watch(sp, ctx, GameType.ADVENTURE, 100, "castle_boss_near");
        }

        // Left in the middle of the boss wave: it comes back as it stood before that wave.
        try (TestSingleplayerContext sp = save.open()) {
            ctx.waitTicks(40);
            String now =
                    sp.getServer().computeOnServer(s -> Siege.current().state().toString());
            require(
                    sp.getServer().computeOnServer(s -> {
                        var g = Siege.current();
                        return g.phase == Siege.Phase.BUILD && g.wave == 5 && g.towers.size() == 8 && g.foes.isEmpty();
                    }),
                    "The game did not come back as it was before the wave: " + now);
            require(
                    sp.getServer().computeOnServer(s -> Siege.spells(player(s)).size()) == 3,
                    "The spells did not come back with the world");
            ctx.takeScreenshot("castle_back_again");
        }
    }
}
