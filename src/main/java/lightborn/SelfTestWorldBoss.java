package lightborn;

import static lightborn.SelfTest.check;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Self-test for the world boss (owner, 2026-12-13): on a stone causeway in the sky, the same on every seed, the Castle
 * Crab arrives whatever stands round it, walks at its quarry, climbs a stone ridge instead of cutting it, crushes a
 * plank wall and a tree trunk in its way while leaving the stone under it, breaks into a roofed hut where its quarry
 * hides, and plays all seven of its moves without a crash.
 */
final class SelfTestWorldBoss {
    private SelfTestWorldBoss() {}

    static void run(ServerLevel level, BlockPos center, Runnable release) {
        var placed = new ArrayList<BlockPos>();
        BlockPos base = new BlockPos(center.getX(), 230, center.getZ());
        for (int x = -45; x <= 75; x++)
            for (int z = -15; z <= 15; z++) put(level, placed, base.offset(x, 0, z), Blocks.STONE.defaultBlockState());
        // A plank wall and an oak trunk across its path, and a stone ridge it must climb.
        for (int z = -3; z <= 3; z++)
            for (int y = 1; y <= 6; y++)
                put(level, placed, base.offset(0, y, z), Blocks.OAK_PLANKS.defaultBlockState());
        for (int y = 1; y <= 8; y++) put(level, placed, base.offset(2, y, 6), Blocks.OAK_LOG.defaultBlockState());
        for (int x = 2; x <= 14; x++)
            for (int z = -15; z <= 15; z++)
                for (int y = 1; y <= 3; y++) put(level, placed, base.offset(x, y, z), Blocks.STONE.defaultBlockState());
        // A roofed plank hut at the far end, for the break-in.
        BlockPos hut = base.offset(-40, 1, 12);
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++)
                for (int dy = 0; dy <= 3; dy++)
                    if (dy == 3 || Math.abs(dx) == 2 || Math.abs(dz) == 2)
                        put(level, placed, hut.offset(dx, dy, dz), Blocks.SPRUCE_PLANKS.defaultBlockState());

        var quarry = player(level, "6f5e3b2a-6d9c-4e77-9c73-4a2a9dbe8c33", "CrabQuarry", base.offset(72, 1, 0));
        // Minecraft 26.3 mobs drop creative and spectator players as targets, so the quarry plays in survival.
        quarry.setGameMode(GameType.SURVIVAL);
        var hider = player(level, "7a6f4c3b-7ead-4f88-ad84-5b3baecf9d44", "CrabHider", hut);
        var mob = Bosses.spawn(level, base.offset(-20, 1, 0), Bosses.Encounter.normal(BossKind.CASTLE_CRAB));
        check(
                "world_boss_arrives_whatever_stands_round_it",
                mob instanceof CastleCrab && mob.getBbWidth() >= 30,
                mob == null ? "none" : mob.getBbWidth() + " wide");
        if (!(mob instanceof CastleCrab crab)) {
            clear(level, placed);
            release.run();
            return;
        }
        double startX = crab.getX();
        for (int t = 1; t <= 100; t++) SelfTest.at(t, () -> crab.setTarget(quarry));
        SelfTest.at(100, () -> {
            check(
                    "world_boss_walks_at_its_quarry",
                    crab.getX() - startX > 12,
                    String.format("%.1f blocks", crab.getX() - startX));
            check(
                    "world_boss_climbs_natural_ground",
                    crab.getY() > base.getY() + 1.8
                            && level.getBlockState(base.offset(4, 2, 0)).is(Blocks.STONE),
                    String.format("feet at %.1f over a causeway top at %d", crab.getY(), base.getY() + 1));
            check(
                    "world_boss_crushes_what_is_built_in_its_way",
                    level.getBlockState(base.offset(0, 3, 0)).isAir()
                            && level.getBlockState(base.offset(2, 4, 6)).isAir()
                            && level.getBlockState(base.offset(0, 0, 0)).is(Blocks.STONE),
                    level.getBlockState(base.offset(0, 3, 0)) + ", " + level.getBlockState(base.offset(2, 4, 6)));
            quarry.setGameMode(GameType.CREATIVE);
            CastleCrabMoves.siege(level, crab, hider);
        });
        int[] before = new int[1];
        SelfTest.at(150, () -> {
            check(
                    "world_boss_breaks_in_where_you_hide",
                    level.getBlockState(hut.above(3)).isAir()
                            && level.getBlockState(hut.below()).is(Blocks.STONE),
                    level.getBlockState(hut.above(3)));
            before[0] = Scheduler.failures;
            for (int move = 0; move <= 6; move++) CastleCrabMoves.castFor(move, level, crab, hider);
        });
        SelfTest.at(240, () -> {
            check(
                    "world_boss_moves_play_out_without_a_crash",
                    Scheduler.failures == before[0],
                    (Scheduler.failures - before[0]) + " crashed");
            Bosses.untrack(crab);
            crab.discard();
            clear(level, placed);
            release.run();
        });
    }

    private static FakePlayer player(ServerLevel level, String uuid, String name, BlockPos at) {
        var p = FakePlayer.get(level, new GameProfile(UUID.fromString(uuid), name));
        p.setGameMode(GameType.CREATIVE);
        p.setPos(Vec3.atBottomCenterOf(at));
        return p;
    }

    private static void put(ServerLevel level, ArrayList<BlockPos> placed, BlockPos pos, BlockState state) {
        level.setBlockAndUpdate(pos, state);
        placed.add(pos);
    }

    private static void clear(ServerLevel level, ArrayList<BlockPos> placed) {
        for (BlockPos pos : placed) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
    }
}
