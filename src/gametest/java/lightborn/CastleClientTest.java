package lightborn;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/**
 * The Crystal Castle as the player meets it: the world type in the menu, the arrival, towers put on the floor and turned
 * by hand, the build menu, every tower at rest and at work, a wave fought, the chests opened and a spell chosen. Its
 * pictures are the visual check of all of it.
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

    private static SiegeTower build(SiegeTower.Kind kind, int x, int z, float yaw, int rank) {
        BlockPos at = new BlockPos(x, 0, z), end = kind.shape == SiegeTower.Shape.BEAM ? at.east(5) : null;
        var t = Siege.current().stand(kind, at, yaw, end);
        for (int i = 1; i < rank; i++) t.raise();
        return t;
    }

    private static void clear() {
        var g = Siege.current();
        for (var t : List.copyOf(g.towers)) t.remove();
        g.towers.clear();
    }

    /** One hero's towers side by side in the lane before the bridge, row behind row. */
    private static void show(SiegeTower.Hero hero, float yaw) {
        clear();
        var wide = new ArrayList<SiegeTower.Kind>();
        var slim = new ArrayList<SiegeTower.Kind>();
        for (var k : SiegeTower.Kind.values())
            if (k.hero == hero)
                (k.shape == SiegeTower.Shape.BODY
                                        || k.shape == SiegeTower.Shape.TRAP
                                        || k.shape == SiegeTower.Shape.AURA
                                ? slim
                                : wide)
                        .add(k);
        int z = -2;
        for (int i = 0; i < slim.size(); i += 3, z -= 3)
            for (int j = i; j < Math.min(i + 3, slim.size()); j++) build(slim.get(j), (j - i) * 3 - 3, z, yaw, 1);
        for (var k : wide) {
            build(k, k.shape == SiegeTower.Shape.BEAM ? -2 : 0, z, yaw, 1);
            z -= 2;
        }
    }

    private static int towers(TestSingleplayerContext sp) {
        return sp.getServer().computeOnServer(s -> Siege.current().towers.size());
    }

    private static void use(ClientGameTestContext ctx) {
        ctx.getInput().pressKey(o -> o.keyUse);
        ctx.waitTicks(12);
    }

    /** A place of the build menu on the screen, asked of the menu itself. */
    private static int menu(ClientGameTestContext ctx, String what) {
        return ctx.computeOnClient(mc -> {
            try {
                var m = mc.gui.screen().getClass().getDeclaredMethod(what);
                m.setAccessible(true);
                return (Integer) m.invoke(mc.gui.screen());
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
    }

    private static void point(ClientGameTestContext ctx, SiegeTower.Kind kind) {
        int col = 0;
        for (var k : SiegeTower.Kind.values()) {
            if (k == kind) break;
            if (k.hero == kind.hero) col++;
        }
        double x = menu(ctx, "left") + 62 + col * 19 + 9, y = menu(ctx, "top") + 20 + kind.hero.ordinal() * 19 + 9;
        double scale = ctx.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
        ctx.getInput().setCursorPos(x * scale, y * scale);
        ctx.waitTicks(3);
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
            // The first visit opens the choice of map and difficulty; Escape keeps the castle, on Medium.
            require(ctx.computeOnClient(mc -> mc.gui.screen() != null), "The first visit does not ask for a map");
            ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
            ctx.waitTicks(10);
            require(ctx.computeOnClient(mc -> mc.gui.screen() == null), "Escape does not close the choice of map");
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

            // A tower put on the floor right by the crystal, and turned: two clicks (owner, 2026-12-23).
            stand(sp, ctx, GameType.ADVENTURE, 3.5, 0, 12.5, 125, 42);
            slot(ctx, 2);
            ctx.waitTicks(10);
            ctx.takeScreenshot("castle_plan_place");
            int before = sp.getServer().computeOnServer(s -> Siege.current().light);
            use(ctx);
            require(towers(sp) == 0, "The first click built the tower before it was turned");
            ctx.getInput().lookAt(150f, 14f);
            ctx.waitTicks(12);
            ctx.takeScreenshot("castle_plan_turn");
            // Sneak and click starts over.
            ctx.getInput().holdKey(o -> o.keyShift);
            ctx.waitTicks(4);
            use(ctx);
            ctx.getInput().releaseKey(o -> o.keyShift);
            ctx.waitTicks(4);
            ctx.getInput().lookAt(125f, 42f);
            ctx.waitTicks(8);
            require(towers(sp) == 0, "Sneak and right-click built something");
            use(ctx);
            ctx.getInput().lookAt(150f, 14f);
            ctx.waitTicks(6);
            use(ctx);
            require(towers(sp) == 1, "Two right-clicks did not build a tower on the floor");
            float yaw =
                    sp.getServer().computeOnServer(s -> Siege.current().towers.getFirst().yaw);
            require(Math.abs(net.minecraft.util.Mth.wrapDegrees(yaw - 150)) < 40, "It looks the wrong way: " + yaw);
            require(
                    ctx.computeOnClient(mc -> mc.player.getAttached(Siege.LIGHT))
                            == before - SiegeTower.Kind.MISSILE.cost,
                    "It was not paid for, or the screen shows another amount of Light");
            ctx.takeScreenshot("castle_plan_built");
            slot(ctx, 7);
            ctx.getInput().lookAt(125f, 24f);
            ctx.waitTicks(10);
            ctx.takeScreenshot("castle_hammer");

            // The build menu, in his window and in full screen, and a beam out of it strung by hand.
            ctx.getInput().pressKey(InputConstants.KEY_B);
            ctx.waitTicks(6);
            require(ctx.computeOnClient(mc -> mc.gui.screen() != null), "B did not open the build menu");
            point(ctx, SiegeTower.Kind.OGRE);
            ctx.takeScreenshot("castle_menu");
            ctx.getInput().resizeWindow(1920, 1080);
            ctx.waitTicks(10);
            point(ctx, SiegeTower.Kind.MINE);
            ctx.takeScreenshot("castle_menu_full");
            ctx.getInput().resizeWindow(1920, 919);
            ctx.waitTicks(10);
            point(ctx, SiegeTower.Kind.PROTON);
            ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
            ctx.waitTicks(10);
            require(ctx.computeOnClient(mc -> mc.gui.screen() == null), "The menu stayed open after a choice");
            require(
                    ctx.computeOnClient(mc -> mc.player.getMainHandItem().is(SiegeItem.of(SiegeTower.Kind.PROTON))),
                    "The chosen tower is not in the hand");
            stand(sp, ctx, GameType.ADVENTURE, -3.5, 0, 14.5, 180, 40);
            use(ctx);
            ctx.getInput().lookAt(242f, 24f);
            ctx.waitTicks(8);
            ctx.takeScreenshot("castle_plan_beam");
            use(ctx);
            require(towers(sp) == 2, "Two right-clicks did not string a beam");
            ctx.waitTicks(10);
            ctx.takeScreenshot("castle_beam_built");

            // Every tower: at rest, then with monsters on it.
            slot(ctx, 0);
            for (var hero : SiegeTower.Hero.values()) {
                String name = "castle_show_" + hero.name().toLowerCase(java.util.Locale.ROOT);
                sp.getServer().runOnServer(s -> {
                    Siege.current().drill();
                    show(hero, 0);
                });
                stand(sp, ctx, GameType.SPECTATOR, .5, 3.2, 2.6, 180, 30);
                ctx.waitTicks(12);
                ctx.takeScreenshot(name);
                sp.getServer().runOnServer(s -> {
                    show(hero, 180);
                    for (int i = 0; i < 12; i++) {
                        var foe = SiegeFoe.arrive(
                                Siege.current(),
                                i % 4 == 3 ? SiegeFoe.Kind.ARCHER : SiegeFoe.Kind.DARK,
                                new Vec3(-i * .6, .1, -12));
                        foe.mob
                                .getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH)
                                .setBaseValue(90);
                        foe.mob.setHealth(90);
                    }
                });
                // From behind the towers, then from behind the monsters.
                stand(sp, ctx, GameType.SPECTATOR, 3.4, 4.4, 3, 165, 27);
                ctx.waitTicks(22);
                ctx.takeScreenshot(name + "_fight");
                stand(sp, ctx, GameType.SPECTATOR, 3.2, 4.4, -15, 25, 27);
                ctx.waitTicks(16);
                ctx.takeScreenshot(name + "_fight_b");
            }

            // Five of them kept, to be found again after leaving the world.
            sp.getServer().runOnServer(s -> {
                var g = Siege.current();
                g.restore(Siege.Save.fresh(1));
                build(SiegeTower.Kind.SPIKES, 0, -6, 180, 2);
                build(SiegeTower.Kind.HARPOON, -2, -2, 180, 3);
                build(SiegeTower.Kind.PROTON, -2, -9, 0, 1);
                build(SiegeTower.Kind.ENSNARE, 2, -3, 0, 1);
                build(SiegeTower.Kind.BALLISTA, -18, 20, 90, 1);
            });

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
            // The chests of Light: one opened by hand, its gems running to the player.
            stand(sp, ctx, GameType.ADVENTURE, 4.5, 0, 14.5, -60, 22);
            ctx.waitTicks(20);
            ctx.takeScreenshot("castle_chest");
            int shut = sp.getServer()
                    .computeOnServer(s -> Siege.current().loot.chests.size());
            int light = sp.getServer().computeOnServer(s -> Siege.current().light);
            require(shut == Castle.chests().size(), "Not every chest is there: " + shut);
            ctx.getInput().pressKey(o -> o.keyUse);
            ctx.waitTicks(9);
            ctx.takeScreenshot("castle_chest_open");
            ctx.waitTicks(60);
            require(
                    sp.getServer()
                                    .computeOnServer(
                                            s -> Siege.current().loot.chests.size())
                            == shut - 1,
                    "Right-click did not open the chest");
            require(
                    sp.getServer().computeOnServer(s -> Siege.current().light) > light,
                    "The chest's Light did not reach the player");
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
                        return g.phase == Siege.Phase.BUILD && g.wave == 5 && g.towers.size() == 5 && g.foes.isEmpty();
                    }),
                    "The game did not come back as it was before the wave: " + now);
            require(
                    sp.getServer()
                            .computeOnServer(s -> Siege.current().towers.stream()
                                    .anyMatch(
                                            t -> t.kind == SiegeTower.Kind.PROTON && t.end.getX() - t.at.getX() == 5)),
                    "The beam did not come back as it was strung");
            require(
                    sp.getServer().computeOnServer(s -> Siege.spells(player(s)).size()) == 3,
                    "The spells did not come back with the world");
            ctx.takeScreenshot("castle_back_again");
        }
    }
}
