package lightborn;

import java.util.Set;
import lightborn.test.Soft;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/** The real Travel packet has to load a distant site, move the entire branching mine, and charge once. */
public final class HomeMineClientTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        try (var game = context.worldBuilder()
                .adjustSettings(settings -> settings.setWorldType(settings.getNormalPresetList().stream()
                        .filter(preset -> preset.preset().is(WorldPresets.NORMAL))
                        .findFirst()
                        .orElseThrow()))
                .create()) {
            context.waitTicks(70);
            var from = game.getServer().computeOnServer(server -> {
                var level = server.overworld();
                level.getGameRules().set(GameRules.SPAWN_MOBS, false, server);
                var spawn = level.getRespawnData().pos();
                var home = new BlockPos(spawn.getX() + 80, 160, spawn.getZ());
                for (var pos : BlockPos.betweenClosed(home.offset(-2, -15, -2), home.offset(40, -1, 2)))
                    level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
                for (int y = -14; y < 0; y++)
                    level.setBlockAndUpdate(
                            home.offset(0, y, 0),
                            Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.SOUTH));
                for (var pos : BlockPos.betweenClosed(home.offset(1, -14, 0), home.offset(39, -13, 0)))
                    level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
                level.setBlockAndUpdate(home.offset(39, -14, 0), Blocks.BARREL.defaultBlockState());
                if (level.getBlockEntity(home.offset(39, -14, 0)) instanceof BarrelBlockEntity barrel)
                    barrel.setItem(0, new ItemStack(Items.RAW_GOLD, 6));
                level.setBlockAndUpdate(home, ModItems.LIGHT_CHEST.defaultBlockState());
                LightWards.add(level, home);
                var player = server.getPlayerList().getPlayers().getFirst();
                LightWards.claim(level, home, player);
                player.setGameMode(GameType.CREATIVE);
                player.getInventory().clearContent();
                player.getInventory().setItem(0, new ItemStack(ModItems.SPARK, 28));
                player.teleportTo(level, home.getX() + .5, home.getY(), home.getZ() + 2.5, Set.of(), 0, 0, false);
                return home;
            });
            context.waitTicks(8);
            context.runOnClient(mc -> ClientPlayNetworking.send(new HomeMove.Move(from)));
            BlockPos to = null;
            for (int i = 0; i < 60 && to == null; i++) {
                context.waitTicks(20);
                to = game.getServer()
                        .computeOnServer(
                                server -> server
                                        .overworld()
                                        .getAttachedOrElse(ModData.LIGHT_WARDS, java.util.List.<BlockPos>of())
                                        .stream()
                                        .filter(pos -> pos.distSqr(from) >= 2000 * 2000)
                                        .findFirst()
                                        .orElse(null));
            }
            Soft.require(to != null, "The Travel request never completed its whole-home move");
            if (to == null) return;
            var landing = to;
            game.getServer().runOnServer(server -> {
                var level = server.overworld();
                var player = server.getPlayerList().getPlayers().getFirst();
                var cache = landing.offset(39, -14, 0);
                Soft.require(LightShop.sparks(player) == 3, "The successful move did not charge exactly 25 Sparks");
                var ladder = level.getBlockState(landing.below(10));
                var tunnel = level.getBlockState(cache.west());
                boolean cargo = level.getBlockEntity(cache) instanceof BarrelBlockEntity barrel
                        && barrel.getItem(0).is(Items.RAW_GOLD)
                        && barrel.getItem(0).getCount() == 6;
                Soft.require(
                        ladder.is(Blocks.LADDER) && tunnel.isAir() && cargo,
                        "Travel lost part of the mine: ladder=" + ladder + ", tunnel=" + tunnel + ", cargo=" + cargo);
                Soft.require(
                        level.getBlockState(from.offset(39, -14, 0)).is(Blocks.STONE),
                        "The original mine still contains the moved barrel");
            });
        }
    }
}
