package lightborn;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The rare world event that brings a world boss (owner, 2026-12-13: "rare roaming event + egg"; 2026-12-14: "ban text
 * from world bosses"). Every four to seven game days, once a player out on open ground has beaten three kinds of boss,
 * one world boss arrives 110 to 176 blocks from them, never near a Light Ward, and never with another world boss
 * already out. Players hear a deep far-carrying horn or call from its direction — never chat, hotbar or title text.
 */
final class WorldBosses {
    private WorldBosses() {}

    /** Game time of the next world boss event, kept on the Overworld. */
    static final AttachmentType<Long> NEXT_EVENT =
            AttachmentRegistry.create(ModItems.id("next_world_boss"), b -> b.persistent(Codec.LONG));

    static void init() {
        CastleCrab.init();
        StarWhale.init();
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
            Mob boss = arrive(level, p);
            if (boss != null) {
                announce(level, boss);
                level.setAttached(NEXT_EVENT, now + days(level.getRandom()));
                return;
            }
        }
        level.setAttached(NEXT_EVENT, now + 1200); // nobody out in the open, or no landing spot in reach: retry soon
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
                && p.getAttachedOrElse(ModData.BOSS_KILLS, List.<BossKind>of()).size()
                        >= Balance.WORLD_BOSS_KILLS_NEEDED;
    }

    /** Brings a randomly picked world boss near {@code near}, or null when no safe spot is in reach. */
    static Mob arrive(ServerLevel level, ServerPlayer near) {
        var kinds = BossKind.ALL.stream().filter(BossKind::world).toList();
        if (kinds.isEmpty()) return null;
        return arrive(level, near, kinds.get(level.getRandom().nextInt(kinds.size())));
    }

    /** Brings {@code kind} near {@code near}: its favoured terrain first, any open ground after; null if none fits. */
    static Mob arrive(ServerLevel level, ServerPlayer near, BossKind kind) {
        var rng = level.getRandom();
        int far = Mth.clamp(level.getServer().getPlayerList().getViewDistance() * 16 - 24, 110, 176);
        int maxWater = kind == BossKind.STAR_WHALE ? 12 : 6;
        for (int pass = 0; pass < 2; pass++)
            for (int probe = 0; probe < 24; probe++) {
                double a = rng.nextDouble() * Math.PI * 2, r = 110 + rng.nextDouble() * (far - 110);
                int x = Mth.floor(near.getX() + Math.cos(a) * r), z = Mth.floor(near.getZ() + Math.sin(a) * r);
                BlockPos column = new BlockPos(x, near.getBlockY(), z);
                if (!level.hasChunkAt(column)) continue;
                if (pass == 0 && !preferredBiome(level, column, kind)) continue;
                if (CastleCrab.waterDepth(level, x, z) > maxWater || LightWards.near(level, column, 96)) continue;
                if (level.players().stream().anyMatch(p -> p.distanceToSqr(x, p.getY(), z) < 100 * 100)) continue;
                int top = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
                var feet = BlockPos.containing(x + .5, CastleCrab.natural(level, x, z, top), z + .5);
                Mob boss = Bosses.spawn(level, feet, Bosses.Encounter.normal(kind));
                if (boss != null) return boss;
            }
        return null;
    }

    private static boolean preferredBiome(ServerLevel level, BlockPos column, BossKind kind) {
        var biome = level.getBiome(column);
        if (kind == BossKind.CASTLE_CRAB) return biome.is(BiomeTags.IS_BEACH);
        if (kind == BossKind.STAR_WHALE) return biome.is(BiomeTags.IS_MOUNTAIN) || biome.is(BiomeTags.IS_HILL);
        return true;
    }

    /**
     * Announces a world boss's arrival to everyone in the Overworld with a deep, far-carrying horn or call from the
     * boss's direction. World bosses never speak (owner, 2026-12-14: "ban text from world bosses").
     */
    static void announce(ServerLevel level, Mob boss) {
        boolean whale = boss instanceof StarWhale;
        SoundEvent primary = whale ? SoundEvents.WARDEN_ROAR : SoundEvents.RAID_HORN.value();
        float primaryPitch = whale ? .45f : .65f;
        SoundEvent echo = whale ? SoundEvents.BELL_RESONATE : SoundEvents.RAVAGER_ROAR;
        float echoPitch = whale ? .55f : .4f;
        for (ServerPlayer p : level.players()) {
            double dx = boss.getX() - p.getX(), dz = boss.getZ() - p.getZ();
            double d = Math.max(1, Math.sqrt(dx * dx + dz * dz));
            double sx = p.getX() + dx / d * 12, sy = p.getY(), sz = p.getZ() + dz / d * 12;
            level.playSound(null, sx, sy, sz, primary, SoundSource.HOSTILE, 2.5f, primaryPitch);
            level.playSound(null, sx, sy, sz, echo, SoundSource.HOSTILE, 1.6f, echoPitch);
        }
    }

    /**
     * A world boss's reward (owner, 2026-12-13: "always drops 1 mythic staff and 1 mythic spell and 1 mythic gear -
     * nothing else", then "also head and [XP] and also 64 sparks"): a Mythic staff, a Mythic piece of gear (a weapon
     * or armour) and a Mythic tome (a tier 5 spell, one its slayer lacks if any is left), each under a Mythic beam; 64
     * Sparks; its mounted head on the slayer's first kill of it. Its XP orbs fall as any mob's do. No shard, legendary
     * trophy, boss loot roll, other tome or chat text (owner, 2026-12-14).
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
        }
        if (killer != null) {
            var history = killer.getAttachedOrElse(ModData.BOSS_KILLS, List.<BossKind>of());
            if (!history.contains(kind)) {
                BossHeads.dropFirstKillHead(dead, kind, level, killer);
                var updated = new ArrayList<>(history);
                updated.add(kind);
                killer.setAttached(ModData.BOSS_KILLS, List.copyOf(updated));
            }
        }
        return drops;
    }
}
