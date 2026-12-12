package lightborn;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Rare encounters on already loaded Overworld ground, independent of night spawns. */
final class RoamingBosses {
    private RoamingBosses() {}

    private static final int SEARCH_INTERVAL = 45 * 20, FOUND_COOLDOWN = 12 * 60 * 20;
    private static final AttachmentType<Long> NEXT_SEARCH = AttachmentRegistry.create(
            ModItems.id("next_roaming_boss_search"),
            b -> b.persistent(Codec.LONG).copyOnDeath());

    static void init() {} // Register the cooldown before player saves load.

    static void tick(MinecraftServer server) {
        if (server.getTickCount() % 20 != 0) return;
        var level = server.overworld();
        if (level.getDifficulty() == Difficulty.PEACEFUL) return;
        long now = level.getGameTime();
        for (var p : level.players()) {
            if (!Hordes.huntable(p)
                    || !p.onGround()
                    || WardCombat.inside(p)
                    || level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getBlockX(), p.getBlockZ())
                                    - p.getBlockY()
                            > 3) continue;
            long due = p.getAttachedOrElse(NEXT_SEARCH, 0L);
            if (due > now) continue;
            p.setAttached(NEXT_SEARCH, now + SEARCH_INTERVAL);
            if (due == 0 || level.getRandom().nextInt(3) != 0) continue;
            for (int probe = 0; probe < 10; probe++) {
                double angle = level.getRandom().nextDouble() * 2 * Math.PI;
                double radius = 56 + level.getRandom().nextInt(25);
                BlockPos column =
                        BlockPos.containing(p.position().add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius));
                if (!level.hasChunkAt(column)) continue;
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ());
                BlockPos feet = column.atY(y);
                if (Math.abs(y - p.getY()) > 22 || !validSite(level, feet)) continue;
                if (spawn(level, feet) != null) {
                    p.setAttached(NEXT_SEARCH, now + FOUND_COOLDOWN);
                    break;
                }
            }
        }
    }

    static boolean validSite(ServerLevel level, BlockPos feet) {
        if (level.dimension() != Level.OVERWORLD
                || !level.hasChunkAt(feet)
                || !Bosses.canSpawnWild(level, feet)
                || !level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), Direction.UP)) return false;
        return level.getFluidState(feet).isEmpty()
                && level.getFluidState(feet.below()).isEmpty()
                && level.getWorldBorder().isWithinBounds(feet);
    }

    static BossKind profile(ServerLevel level, BlockPos feet) {
        return profile(level.getBiome(feet));
    }

    static BossKind profile(Holder<Biome> biome) {
        if (biome.is(Biomes.DESERT) || biome.is(BiomeTags.IS_BADLANDS)) return BossKind.OSSKARA;
        // The Bloom Stag (2026-12-12) walks the flowering and grassy lands; meadows and cherry groves are also tagged
        // as mountains, so this comes first.
        if (biome.is(Biomes.CHERRY_GROVE)
                || biome.is(Biomes.MEADOW)
                || biome.is(Biomes.FLOWER_FOREST)
                || biome.is(Biomes.SUNFLOWER_PLAINS)
                || biome.is(BiomeTags.IS_SAVANNA)) return BossKind.BLOOM_STAG;
        // Rimeshell (2026-12-12) walks the open snow lands, which had sent every roamer to Zomboid before.
        if (biome.is(Biomes.SNOWY_PLAINS)
                || biome.is(Biomes.ICE_SPIKES)
                || biome.is(Biomes.SNOWY_BEACH)
                || biome.is(Biomes.FROZEN_RIVER)
                || biome.is(Biomes.SNOWY_TAIGA)) return BossKind.RIMESHELL;
        if (biome.is(BiomeTags.IS_MOUNTAIN)
                || biome.is(Biomes.WINDSWEPT_HILLS)
                || biome.is(Biomes.WINDSWEPT_GRAVELLY_HILLS)) return BossKind.ASTERION;
        if (biome.is(Biomes.DARK_FOREST) || biome.is(Biomes.SWAMP) || biome.is(Biomes.MANGROVE_SWAMP))
            return BossKind.MAELIS;
        if (biome.is(BiomeTags.IS_FOREST) || biome.is(BiomeTags.IS_TAIGA) || biome.is(BiomeTags.IS_JUNGLE))
            return BossKind.BRAMBLEBACK;
        return BossKind.GORATH;
    }

    static Mob spawn(ServerLevel level, BlockPos feet) {
        return Bosses.spawn(level, feet, Bosses.Encounter.normal(profile(level, feet)));
    }

    /** Prefer walkable ground around the boss while its combat AI is idle. */
    static void patrol(ServerLevel level, Mob mob) {
        for (int probe = 0; probe < 4; probe++) {
            double angle = level.getRandom().nextDouble() * 2 * Math.PI;
            Vec3 point = mob.position().add(Math.cos(angle) * 11, 0, Math.sin(angle) * 11);
            if (!level.hasChunkAt(BlockPos.containing(point))) continue;
            BlockPos feet = SpellKit.standing(level, point);
            if (feet != null
                    && !LightWards.covers(level, feet)
                    && mob.getNavigation().moveTo(feet.getX() + .5, feet.getY(), feet.getZ() + .5, .8)) return;
        }
    }
}
