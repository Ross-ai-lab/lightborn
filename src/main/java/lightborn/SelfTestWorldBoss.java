package lightborn;

import static lightborn.SelfTest.check;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Self-test for the world boss (owner, 2026-12-13): on a stone causeway in the sky, the same on every seed, the Castle
 * Crab arrives whatever stands round it, walks at its quarry, climbs a stone ridge instead of cutting it, crushes a
 * plank wall and a tree trunk in its way while leaving the stone under it, breaks into a roofed hut where its quarry
 * hides, and plays all eight of its moves without a crash; and the world boss rules (owner, 2026-12-13): it
 * picks no fight until struck, walks and turns slowly, can be stood on and walked under, pays three Mythics,
 * 64 Sparks and its head, and its head and egg glow.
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
        float[] lastYaw = new float[1], fastest = new float[1];
        // Peaceful until struck: no quarry of its own after a second; struck once, it turns on whoever did it.
        SelfTest.at(20, () -> {
            check(
                    "world_boss_is_peaceful_until_struck",
                    crab.getTarget() == null && !crab.picksFights(),
                    String.valueOf(crab.getTarget()));
            crab.hurtServer(level, level.damageSources().playerAttack(quarry), 1f);
        });
        SelfTest.at(30, () -> {
            check(
                    "world_boss_strikes_back_at_whoever_struck_it",
                    crab.getTarget() == quarry,
                    String.valueOf(crab.getTarget()));
            lastYaw[0] = crab.getYRot();
        });
        // It must swing a quarter turn round to face its quarry: never faster than TURN a tick.
        for (int t = 31; t <= 240; t++)
            SelfTest.at(t, () -> {
                fastest[0] = Math.max(fastest[0], Math.abs(Mth.wrapDegrees(crab.getYRot() - lastYaw[0])));
                lastYaw[0] = crab.getYRot();
            });
        ItemEntity[] dropped = new ItemEntity[1];
        AABB[] keep = new AABB[1];
        SelfTest.at(240, () -> {
            double walked = crab.getX() - startX;
            check(
                    "world_boss_walks_slowly_at_its_quarry",
                    walked > 12 && walked < 230 * crab.getAttributeValue(Attributes.MOVEMENT_SPEED) + 1,
                    String.format("%.1f blocks in 210 ticks", walked));
            check("world_boss_turns_slowly", fastest[0] <= CastleCrab.TURN + .01, fastest[0] + " degrees a tick");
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
            // Its body is solid: a stone dropped over its keep comes to rest on the keep's roof, a player there
            // stands on it, and the ground under its belly is open to walk through.
            keep[0] = crab.bodyBoxes().stream()
                    .filter(b -> b.getXsize() > 11 && b.getXsize() < 12)
                    .findFirst()
                    .orElse(null);
            if (keep[0] == null) return;
            Vec3 roof = new Vec3(keep[0].getCenter().x, keep[0].maxY, keep[0].getCenter().z);
            dropped[0] = new ItemEntity(level, roof.x, roof.y + 3, roof.z, new ItemStack(Items.COBBLESTONE));
            dropped[0].setDeltaMovement(Vec3.ZERO);
            dropped[0].setNeverPickUp();
            level.addFreshEntity(dropped[0]);
            var rider = player(level, "8b7a5d4c-8fbe-4a99-be95-6c4cbfd0ae55", "CrabRider", BlockPos.containing(roof));
            rider.setPos(roof);
            check(
                    "world_boss_can_be_stood_on_and_walked_under",
                    WorldBossBodies.under(rider) == crab
                            && WorldBossBodies.clear(
                                    level,
                                    new AABB(
                                            crab.getX() - 1,
                                            crab.getY() + 1,
                                            crab.getZ() - 1,
                                            crab.getX() + 1,
                                            crab.getY() + 3,
                                            crab.getZ() + 1)),
                    keep[0]);
        });
        SelfTest.at(270, () -> {
            check(
                    "world_boss_body_holds_up_what_lands_on_it",
                    dropped[0] != null && dropped[0].getY() > crab.getY() + 30 && dropped[0].getY() < crab.getY() + 40,
                    dropped[0] == null
                            ? "no keep"
                            : String.format("rests %.1f above its feet", dropped[0].getY() - crab.getY()));
            if (dropped[0] != null) dropped[0].discard();
            quarry.setGameMode(GameType.CREATIVE);
            CastleCrabMoves.siege(level, crab, hider);
        });
        int[] before = new int[1];
        SelfTest.at(320, () -> {
            check(
                    "world_boss_breaks_in_where_you_hide",
                    level.getBlockState(hut.above(3)).isAir()
                            && level.getBlockState(hut.below()).is(Blocks.STONE),
                    level.getBlockState(hut.above(3)));
            // Its reward: three Mythics (a staff, gear, a tier 5 tome), 64 Sparks, its head on a first kill.
            var drops = WorldBosses.reward(level, crab, BossKind.CASTLE_CRAB, quarry);
            int staffs = 0, gear = 0, tomes = 0;
            for (ItemStack s : drops) {
                var spell = TomeItem.spellOf(s);
                if (spell != null && spell.tier == 5) tomes++;
                else if (ModItems.isStaff(s) && LootRoller.rarity(s) == LootRoller.Rarity.MYTHIC) staffs++;
                else if (LootRoller.rarity(s) == LootRoller.Rarity.MYTHIC) gear++;
            }
            var lying = level.getEntitiesOfClass(
                    ItemEntity.class, crab.getBoundingBox().inflate(8));
            int sparks = lying.stream()
                    .filter(e -> e.getItem().is(ModItems.SPARK))
                    .mapToInt(e -> e.getItem().getCount())
                    .sum();
            boolean head = lying.stream()
                    .anyMatch(e -> e.getItem()
                            .is(BossHeads.BLOCKS.get(BossKind.CASTLE_CRAB).asItem()));
            check(
                    "world_boss_drops_three_mythics_sparks_and_its_head",
                    drops.size() == 3 && staffs == 1 && gear == 1 && tomes == 1 && sparks == 64 && head,
                    staffs + " staff, " + gear + " gear, " + tomes + " tome, " + sparks + " sparks, head " + head);
            lying.forEach(net.minecraft.world.entity.Entity::discard);
            quarry.removeAttached(ModData.BOSS_KILLS);
            var headBlock = BossHeads.BLOCKS.get(BossKind.CASTLE_CRAB);
            check(
                    "world_boss_head_and_egg_glow",
                    headBlock.defaultBlockState().getLightEmission() > 0
                            && BossHeads.BLOCKS
                                            .get(BossKind.GORATH)
                                            .defaultBlockState()
                                            .getLightEmission()
                                    == 0
                            && headBlock.asItem().getDefaultInstance().hasFoil()
                            && ModEntities.EGGS
                                    .get("castle_crab")
                                    .getDefaultInstance()
                                    .hasFoil(),
                    null);
            before[0] = Scheduler.failures;
            for (int move = 0; move <= 7; move++) CastleCrabMoves.castFor(move, level, crab, hider);
        });
        SelfTest.at(420, () -> {
            check(
                    "world_boss_moves_play_out_without_a_crash",
                    Scheduler.failures == before[0],
                    (Scheduler.failures - before[0]) + " crashed");
            level.getEntitiesOfClass(ItemEntity.class, crab.getBoundingBox().inflate(40))
                    .forEach(net.minecraft.world.entity.Entity::discard);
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
