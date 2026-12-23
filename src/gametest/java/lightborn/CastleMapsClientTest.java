package lightborn;

import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/**
 * Every place the castle game can be played in, chosen through its own menu: how each looks from above, from the base
 * and in its roads, the monsters side by side, and the pages for skills and for a new game.
 */
public final class CastleMapsClientTest implements FabricClientGameTest {
    private static void require(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    private static ServerPlayer player(net.minecraft.server.MinecraftServer s) {
        return s.getPlayerList().getPlayers().getFirst();
    }

    private static void look(
            TestSingleplayerContext sp,
            ClientGameTestContext ctx,
            double x,
            double y,
            double z,
            float yaw,
            float pitch,
            String name) {
        sp.getServer().runOnServer(s -> {
            var p = player(s);
            p.setGameMode(GameType.SPECTATOR);
            p.teleportTo(s.overworld(), x, y, z, Set.of(), yaw, pitch, false);
        });
        ctx.waitTicks(3);
        ctx.getInput().lookAt(yaw, pitch);
        ctx.waitTicks(22);
        ctx.takeScreenshot(name);
    }

    /** The last stretch of the road from its north end and from over the crystal: a picture and the smoothness of each. */
    private static void crowd(TestSingleplayerContext sp, ClientGameTestContext ctx, String what) {
        look(sp, ctx, .5, 7, -14, 0, 24, "maps_crowd_" + what);
        smooth(sp, ctx, what);
        look(sp, ctx, .5, 9, 24, 180, 20, "maps_crowd_" + what + "_crystal");
        smooth(sp, ctx, what + ", from over the crystal");
    }

    /** Logs the frames a second and what a tick costs the server, five times over three seconds. */
    private static void smooth(TestSingleplayerContext sp, ClientGameTestContext ctx, String what) {
        var frames = new java.util.ArrayList<Integer>();
        for (int i = 0; i < 5; i++) {
            ctx.waitTicks(22);
            frames.add(ctx.computeOnClient(mc -> mc.getFps()));
        }
        Lightborn.LOG.info(
                "SMOOTH {}: at {} in {} with {}, frames a second {}, a tick costs the server {} ms, monsters {}",
                what,
                ctx.computeOnClient(mc -> mc.player.blockPosition().toShortString()),
                ctx.computeOnClient(mc -> mc.level
                        .getBlockState(net.minecraft.core.BlockPos.containing(mc.player.getEyePosition()))
                        .toString()),
                ctx.computeOnClient(mc -> mc.player.getActiveEffects().toString()),
                frames,
                sp.getServer().computeOnServer(s -> s.getAverageTickTimeNanos() / 100_000) / 10.0,
                sp.getServer().computeOnServer(s -> Siege.current().foes.size()));
    }

    /** A click at a place of the menu's own, in its own measure. */
    private static void click(ClientGameTestContext ctx, double x, double y) {
        double scale = ctx.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
        ctx.getInput().setCursorPos(x * scale, y * scale);
        ctx.waitTicks(2);
        ctx.getInput().pressMouse(0);
        ctx.waitTicks(3);
    }

    private static int ask(ClientGameTestContext ctx, String what, Object... with) {
        return ctx.computeOnClient(mc -> {
            try {
                for (var m : mc.gui.screen().getClass().getDeclaredMethods())
                    if (m.getName().equals(what) && m.getParameterCount() == with.length) {
                        m.setAccessible(true);
                        return (Integer) m.invoke(mc.gui.screen(), with);
                    }
                throw new AssertionError("no " + what);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
    }

    @Override
    public void runTest(ClientGameTestContext ctx) {
        ctx.getInput().resizeWindow(1920, 919);
        try (TestSingleplayerContext sp = ctx.worldBuilder()
                .setUseConsistentSettings(false)
                .adjustSettings(s -> s.setWorldType(s.getNormalPresetList().stream()
                        .filter(p -> p.preset()
                                .unwrapKey()
                                .map(k -> k.identifier().getPath().equals("crystal_castle"))
                                .orElse(false))
                        .findFirst()
                        .orElseThrow()))
                .create()) {
            ctx.waitTicks(120);
            require(
                    ctx.computeOnClient(mc -> mc.gui.screen() != null
                            && mc.gui.screen().getClass().getSimpleName().equals("CastleGameMenu")),
                    "A new world does not ask which map to play");
            ctx.takeScreenshot("maps_menu");
            // LIGHTBORN_MAPS=smooth goes straight to the crowd at the end.
            boolean all = !"smooth".equals(System.getenv("LIGHTBORN_MAPS"));
            if (!all) ctx.setScreen(() -> null);
            for (var map : all ? List.of(CastleMap.CAVE, CastleMap.SKY, CastleMap.SEA) : List.<CastleMap>of()) {
                String name = "maps_" + map.name().toLowerCase(java.util.Locale.ROOT);
                if (ctx.computeOnClient(mc -> mc.gui.screen() == null)) {
                    ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_B);
                    ctx.waitTicks(4);
                    click(ctx, ask(ctx, "left") + 200, ask(ctx, "top") - 10);
                }
                click(ctx, ask(ctx, "cardX", map.ordinal()) + 40, ask(ctx, "cardY") + 40);
                click(ctx, ask(ctx, "cardX", 2) + 40, ask(ctx, "hardY") + 8);
                click(ctx, ask(ctx, "goX") + 40, ask(ctx, "goY") + 8);
                ctx.waitTicks(80);
                require(
                        sp.getServer()
                                .computeOnServer(s -> Castle.map == map
                                        && Siege.current().map == map
                                        && Siege.current().challenge == Siege.Challenge.HARD
                                        && s.overworld().getBiome(Castle.BASE).is(map.biome)),
                        "The menu did not begin a game on " + map.label);
                ctx.takeScreenshot(name + "_arrival");
                ctx.waitTicks(60);
                sp.getServer().runCommand("title @a clear");
                ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_F1);
                look(sp, ctx, 0, 9, 26, 0, -14, name + "_behind");
                look(sp, ctx, 0, 9, 40, 180, 6, name + "_base");
                boolean cave = map == CastleMap.CAVE;
                look(sp, ctx, 0, cave ? 21 : 33, cave ? 36 : 40, 180, cave ? 24 : 38, name + "_above");
                Vec3 c = map.crystal;
                look(sp, ctx, c.x + 5, 4, c.z - 12, 22, 0, name + "_crystal");
                var lane = map.lanes.getFirst();
                Vec3 gate = lane.corner(0), in = lane.in().getUnitVec3();
                Vec3 at = gate.add(in.scale(20));
                look(sp, ctx, at.x, 3, at.z, SiegeTower.yaw(in.scale(-1)), 0, name + "_gate");
                look(sp, ctx, at.x, 3, at.z, SiegeTower.yaw(in), 4, name + "_road");
                look(sp, ctx, -30, 13, 12, -110, 22, name + "_side");
                ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_F1);
                sp.getServer().runOnServer(s -> Siege.current().home(player(s)));
                ctx.waitTicks(5);
            }
            // The monsters that are new, side by side before the crystal of the castle.
            sp.getServer().runOnServer(s -> {
                var g = Siege.current();
                g.anew(CastleMap.CASTLE, Siege.Challenge.MEDIUM);
                g.drill();
            });
            ctx.waitTicks(60);
            var kinds = List.of(
                    SiegeFoe.Kind.KNIGHT,
                    SiegeFoe.Kind.MAGE,
                    SiegeFoe.Kind.RAM,
                    SiegeFoe.Kind.GIANT,
                    SiegeFoe.Kind.SPIDER,
                    SiegeFoe.Kind.DJINN,
                    SiegeFoe.Kind.PHANTOM);
            sp.getServer().runOnServer(s -> {
                var g = Siege.current();
                double[] x = {-3.4, -1.6, .6, 3.2, -2.6, 0, 2.6};
                for (int i = 0; i < kinds.size(); i++) {
                    var foe = SiegeFoe.arrive(g, kinds.get(i), new Vec3(.5, 0, -2));
                    foe.mob.setNoAi(true);
                    foe.mob.snapTo(
                            .5 + x[i], i < 4 ? 0 : i == 4 ? 0 : i == 5 ? 3 : 4.4, i < 4 ? -3 : i == 4 ? -.5 : -4, 0, 0);
                    foe.mob.setYBodyRot(0);
                    foe.mob.setYHeadRot(0);
                }
                g.foes.clear();
            });
            look(sp, ctx, .5, 1.2, 5.2, 180, -6, "maps_monsters");
            sp.getServer().runOnServer(s -> {
                Siege.current().anew(CastleMap.CASTLE, Siege.Challenge.EASY);
                var p = player(s);
                CastleLevels.gain(p, 1700);
                for (int i = 0; i < 3; i++) CastleLevels.learn(p, CastleLevels.Skill.POWER);
                CastleLevels.learn(p, CastleLevels.Skill.LIFE);
            });
            ctx.waitTicks(100);
            ctx.takeScreenshot("maps_level_hud");
            ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_B);
            ctx.waitTicks(4);
            click(ctx, ask(ctx, "left") + 110, ask(ctx, "top") - 10);
            require(
                    ctx.computeOnClient(
                            mc -> mc.gui.screen().getClass().getSimpleName().equals("CastleSkillMenu")),
                    "The Skills tab does not open the skills");
            click(ctx, ask(ctx, "cardX", 1) + 60, ask(ctx, "cardY", 1) + 14);
            ctx.waitTicks(4);
            ctx.takeScreenshot("maps_skills");
            require(
                    sp.getServer()
                            .computeOnServer(s -> CastleLevels.rank(player(s), CastleLevels.Skill.HASTE) == 1
                                    && player(s).getMaxHealth() == 22),
                    "A click on a skill does not teach it");
            ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE);
            // Does it stay smooth? The court empty, then with a whole last wave walking in it at once.
            ctx.runOnClient(mc -> {
                mc.options.framerateLimit().set(260);
                mc.options.enableVsync().set(false);
            });
            sp.getServer().runOnServer(s -> {
                Siege.current().anew(CastleMap.CASTLE, Siege.Challenge.NIGHTMARE);
                Siege.current().drill();
            });
            crowd(sp, ctx, "empty");
            // Right at the crystal, inside its light: the castle must still be seen.
            look(sp, ctx, .5, 0, 27, 180, -4, "maps_glow_floor");
            look(sp, ctx, 4.6, 0, 22.5, 180, -4, "maps_glow_side");
            look(sp, ctx, 6, 4.5, 11, 28, 2, "maps_glow_far");
            sp.getServer().runOnServer(s -> {
                var g = Siege.current();
                var kind = java.util.Arrays.stream(SiegeFoe.Kind.values())
                        .filter(k -> k != SiegeFoe.Kind.BOSS)
                        .toList();
                // Down the last stretch of the north road, three abreast.
                for (int i = 0; i < 81; i++)
                    SiegeFoe.arrive(g, kind.get(i % kind.size()), new Vec3(-2 + i % 3 * 2, 0, -11 + i / 3 * .9));
            });
            crowd(sp, ctx, "full");
        }
    }
}
