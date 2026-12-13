package lightborn;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The rare world event that brings the world boss (owner, 2026-12-13: "rare roaming event + egg"). Every four to seven
 * game days, once a player out on open ground has beaten three kinds of boss, the Castle Crab comes ashore 110 to 176
 * blocks from them, on a beach when one is in reach, and never near a Light Ward. Everyone in the Overworld hears a
 * war horn and is told where it landed. Only one is ever out; it goes back to the sea once nobody has fought it for a
 * while (CastleCrab).
 */
final class WorldBosses {
    private WorldBosses() {}

    /** Game time of the next world boss event, kept on the Overworld. */
    static final AttachmentType<Long> NEXT_EVENT =
            AttachmentRegistry.create(ModItems.id("next_world_boss"), b -> b.persistent(Codec.LONG));

    static void init() {
        CastleCrab.init();
    }

    static void tick(MinecraftServer server) {
        if (server.getTickCount() % 200 != 0) return;
        ServerLevel level = server.overworld();
        if (level.getDifficulty() == Difficulty.PEACEFUL) return;
        long now = level.getGameTime();
        Long next = level.getAttached(NEXT_EVENT);
        if (next == null) {
            level.setAttached(NEXT_EVENT, now + days(level.getRandom()));
            return;
        }
        if (now < next) return;
        if (Bosses.worldBossOut()) {
            level.setAttached(NEXT_EVENT, now + 24000);
            return;
        }
        var players = new ArrayList<>(
                level.players().stream().filter(WorldBosses::eligible).toList());
        java.util.Collections.shuffle(players, new java.util.Random(now));
        for (ServerPlayer p : players) {
            var crab = arrive(level, p);
            if (crab != null) {
                announce(level, crab);
                level.setAttached(NEXT_EVENT, now + days(level.getRandom()));
                return;
            }
        }
        level.setAttached(NEXT_EVENT, now + 1200); // nobody out in the open, or no shore in reach: try in a minute
    }

    static long days(RandomSource random) {
        return (Balance.WORLD_BOSS_MIN_DAYS
                        + random.nextInt(Balance.WORLD_BOSS_MAX_DAYS - Balance.WORLD_BOSS_MIN_DAYS + 1))
                * 24000L;
    }

    private static boolean eligible(ServerPlayer p) {
        return Hordes.huntable(p)
                && p.onGround()
                && !WardCombat.inside(p)
                && p.getAttachedOrElse(ModData.BOSS_KILLS, java.util.List.<BossKind>of())
                                .size()
                        >= Balance.WORLD_BOSS_KILLS_NEEDED;
    }

    /** Brings the crab ashore near {@code near}: a beach first, any open ground after; null when nowhere will do. */
    static CastleCrab arrive(ServerLevel level, ServerPlayer near) {
        var rng = level.getRandom();
        int far = Mth.clamp(level.getServer().getPlayerList().getViewDistance() * 16 - 24, 110, 176);
        for (int pass = 0; pass < 2; pass++)
            for (int probe = 0; probe < 24; probe++) {
                double a = rng.nextDouble() * Math.PI * 2, r = 110 + rng.nextDouble() * (far - 110);
                int x = Mth.floor(near.getX() + Math.cos(a) * r), z = Mth.floor(near.getZ() + Math.sin(a) * r);
                BlockPos column = new BlockPos(x, near.getBlockY(), z);
                if (!level.hasChunkAt(column)) continue;
                if (pass == 0 && !level.getBiome(column).is(BiomeTags.IS_BEACH)) continue;
                if (CastleCrab.waterDepth(level, x, z) > 6 || LightWards.near(level, column, 96)) continue;
                if (level.players().stream().anyMatch(p -> p.distanceToSqr(x, p.getY(), z) < 100 * 100)) continue;
                int top = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
                var feet = BlockPos.containing(x + .5, CastleCrab.natural(level, x, z, top), z + .5);
                if (Bosses.spawn(level, feet, Bosses.Encounter.normal(BossKind.CASTLE_CRAB)) instanceof CastleCrab crab)
                    return crab;
            }
        return null;
    }

    /** A war horn for everyone in the Overworld and a line saying how far off it landed and which way. */
    static void announce(ServerLevel level, CastleCrab crab) {
        for (ServerPlayer p : level.players()) {
            double dx = crab.getX() - p.getX(), dz = crab.getZ() - p.getZ();
            int distance = (int) Math.round(Math.sqrt(dx * dx + dz * dz));
            p.sendSystemMessage(Component.literal("The ground trembles. The Castle Crab has come ashore " + distance
                            + " blocks to the " + compass(dx, dz) + ".")
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
            double d = Math.max(1, Math.sqrt(dx * dx + dz * dz));
            level.playSound(
                    null,
                    p.getX() + dx / d * 12,
                    p.getY(),
                    p.getZ() + dz / d * 12,
                    SoundEvents.RAID_HORN.value(),
                    SoundSource.HOSTILE,
                    2f,
                    .7f);
        }
    }

    static String compass(double dx, double dz) {
        String[] names = {"south", "south-west", "west", "north-west", "north", "north-east", "east", "south-east"};
        double deg = Math.toDegrees(Math.atan2(-dx, dz));
        return names[Math.floorMod((int) Math.round(deg / 45), 8)];
    }

    /**
     * A world boss's reward (owner, 2026-12-13: "always drops 1 mythic staff and 1 mythic spell and 1 mythic gear -
     * nothing else", then "also head and [XP] and also 64 sparks"): a Mythic staff, a Mythic piece of gear (a weapon
     * or armour) and a Mythic tome (a tier 5 spell, one its slayer lacks if any is left), each under a Mythic beam; 64
     * Sparks; its mounted head on the slayer's first kill of it. Its XP orbs fall as any mob's do. No shard, legendary
     * trophy, boss loot roll or other tome.
     */
    static List<ItemStack> reward(ServerLevel level, LivingEntity dead, BossKind kind, ServerPlayer killer) {
        var random = level.getRandom();
        dead.spawnAtLocation(level, new ItemStack(ModItems.SPARK, Balance.WORLD_BOSS_SPARKS));
        ModItems.Tier tier = killer == null ? null : OreTiers.pick(random, killer, OreTiers.BOSS);
        if (tier == null) tier = ModItems.Tier.values()[0];
        ModItems.Kind[] gear = {
            ModItems.Kind.SWORD,
            ModItems.Kind.AXE,
            ModItems.Kind.HELMET,
            ModItems.Kind.CHESTPLATE,
            ModItems.Kind.LEGGINGS,
            ModItems.Kind.BOOTS
        };
        var mythic = LootRoller.Rarity.MYTHIC;
        List<ItemStack> drops = List.of(
                LootRoller.roll(random, mythic, tier, ModItems.Kind.STAFF),
                LootRoller.roll(random, mythic, tier, gear[random.nextInt(gear.length)]),
                TomeItem.mythic(random, killer));
        for (ItemStack stack : drops) {
            if (stack.isEmpty()) continue;
            LootBeams.onDrop(dead.spawnAtLocation(level, stack), mythic);
            if (killer != null)
                killer.sendSystemMessage(Component.literal("\u2726 " + mythic.label + " drop: ")
                        .withStyle(mythic.color)
                        .append(stack.getOrDefault(
                                net.minecraft.core.component.DataComponents.CUSTOM_NAME, stack.getHoverName())));
        }
        if (killer != null) {
            var history = killer.getAttachedOrElse(ModData.BOSS_KILLS, List.<BossKind>of());
            if (!history.contains(kind)) {
                BossHeads.dropFirstKillHead(dead, kind, level, killer);
                var updated = new java.util.ArrayList<>(history);
                updated.add(kind);
                killer.setAttached(ModData.BOSS_KILLS, List.copyOf(updated));
            }
        }
        return drops;
    }
}
