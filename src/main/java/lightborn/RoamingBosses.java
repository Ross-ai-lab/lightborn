package lightborn;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.List;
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
                if (spawn(level, feet, p) != null) {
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
        var options = candidates(level.getBiome(feet));
        return options.get(level.getRandom().nextInt(options.size()));
    }

    /**
     * Every roaming boss that walks this biome. Most lands send two or three, and a wild encounter picks one at random
     * (owner, 2026-12-12: "not just 1 per biome"). Each boss keeps a home it fits: the Tidebell the shores and wetlands,
     * Rimeshell the snow, the Bloom Stag the flowering lands, the Orrery open high and dry ground under the stars.
     */
    static List<BossKind> candidates(Holder<Biome> biome) {
        boolean snowy = biome.is(Biomes.SNOWY_PLAINS)
                || biome.is(Biomes.ICE_SPIKES)
                || biome.is(Biomes.SNOWY_BEACH)
                || biome.is(Biomes.FROZEN_RIVER)
                || biome.is(Biomes.SNOWY_TAIGA)
                || biome.is(Biomes.SNOWY_SLOPES)
                || biome.is(Biomes.GROVE)
                || biome.is(Biomes.FROZEN_PEAKS)
                || biome.is(Biomes.JAGGED_PEAKS);
        boolean shore = biome.is(BiomeTags.IS_BEACH)
                || biome.is(Biomes.STONY_SHORE)
                || biome.is(BiomeTags.IS_RIVER)
                || biome.is(BiomeTags.IS_OCEAN)
                || biome.is(Biomes.MUSHROOM_FIELDS);
        boolean blooming = biome.is(Biomes.CHERRY_GROVE)
                || biome.is(Biomes.MEADOW)
                || biome.is(Biomes.FLOWER_FOREST)
                || biome.is(Biomes.SUNFLOWER_PLAINS)
                || biome.is(Biomes.PLAINS)
                || biome.is(BiomeTags.IS_SAVANNA);
        boolean dry = biome.is(Biomes.DESERT) || biome.is(BiomeTags.IS_BADLANDS);
        boolean high = biome.is(BiomeTags.IS_MOUNTAIN)
                || biome.is(Biomes.WINDSWEPT_HILLS)
                || biome.is(Biomes.WINDSWEPT_GRAVELLY_HILLS)
                || biome.is(Biomes.WINDSWEPT_FOREST);
        boolean gloom = biome.is(Biomes.DARK_FOREST)
                || biome.is(Biomes.PALE_GARDEN)
                || biome.is(Biomes.SWAMP)
                || biome.is(Biomes.MANGROVE_SWAMP);
        boolean wood = biome.is(BiomeTags.IS_FOREST) || biome.is(BiomeTags.IS_TAIGA) || biome.is(BiomeTags.IS_JUNGLE);
        boolean plain = biome.is(Biomes.PLAINS) || biome.is(Biomes.SUNFLOWER_PLAINS) || biome.is(BiomeTags.IS_SAVANNA);
        var out = new ArrayList<BossKind>();
        if (!snowy && !dry && !shore && (plain || wood || high || gloom)) out.add(BossKind.GORATH);
        if (gloom || biome.is(BiomeTags.IS_JUNGLE)) out.add(BossKind.MAELIS);
        if (wood && !snowy && !gloom) out.add(BossKind.BRAMBLEBACK);
        if (high || dry || biome.is(Biomes.SNOWY_PLAINS) || biome.is(Biomes.ICE_SPIKES)) out.add(BossKind.ASTERION);
        if (dry) out.add(BossKind.OSSKARA);
        if (snowy) out.add(BossKind.RIMESHELL);
        if (blooming) out.add(BossKind.BLOOM_STAG);
        if (shore || biome.is(Biomes.SWAMP) || biome.is(Biomes.MANGROVE_SWAMP)) out.add(BossKind.TIDEBELL);
        if (high
                || biome.is(BiomeTags.IS_BEACH) && !biome.is(Biomes.SNOWY_BEACH)
                || biome.is(Biomes.STONY_SHORE)
                || biome.is(BiomeTags.IS_SAVANNA)) out.add(BossKind.STORMCREST);
        if (gloom || biome.is(BiomeTags.IS_TAIGA)) out.add(BossKind.LAMPLIGHTER);
        if (biome.is(BiomeTags.IS_TAIGA)
                || biome.is(Biomes.GROVE)
                || biome.is(Biomes.CHERRY_GROVE)
                || biome.is(Biomes.BIRCH_FOREST)
                || biome.is(Biomes.OLD_GROWTH_BIRCH_FOREST)
                || biome.is(BiomeTags.IS_RIVER)) out.add(BossKind.FOXFIRE);
        if (dry || biome.is(BiomeTags.IS_SAVANNA)) out.add(BossKind.SUN_SCARAB);
        if (biome.is(BiomeTags.IS_JUNGLE)
                || biome.is(Biomes.MUSHROOM_FIELDS)
                || biome.is(Biomes.FLOWER_FOREST)
                || biome.is(Biomes.DARK_FOREST)
                || biome.is(Biomes.PALE_GARDEN)) out.add(BossKind.MOTH_QUEEN);
        if (snowy || biome.is(Biomes.OLD_GROWTH_PINE_TAIGA) || biome.is(Biomes.OLD_GROWTH_SPRUCE_TAIGA))
            out.add(BossKind.HOARFROST_OWL);
        if (biome.is(Biomes.PLAINS)
                || biome.is(Biomes.SUNFLOWER_PLAINS)
                || biome.is(Biomes.FOREST)
                || biome.is(Biomes.BIRCH_FOREST)
                || biome.is(Biomes.OLD_GROWTH_BIRCH_FOREST)) out.add(BossKind.HARVEST_WIGHT);
        if (biome.is(BiomeTags.IS_BEACH) && !biome.is(Biomes.SNOWY_BEACH)
                || biome.is(Biomes.STONY_SHORE)
                || biome.is(BiomeTags.IS_OCEAN)
                || biome.is(Biomes.MUSHROOM_FIELDS)) out.add(BossKind.LIGHTKEEPER);
        if (high
                || biome.is(Biomes.WINDSWEPT_HILLS)
                || biome.is(Biomes.WINDSWEPT_GRAVELLY_HILLS)
                || biome.is(Biomes.WINDSWEPT_FOREST)
                || biome.is(Biomes.STONY_PEAKS)) out.add(BossKind.SKYRAY);
        if (biome.is(BiomeTags.IS_BADLANDS) || biome.is(Biomes.SAVANNA_PLATEAU) || biome.is(Biomes.WINDSWEPT_SAVANNA))
            out.add(BossKind.TERRACOTTA_TITAN);
        if (biome.is(Biomes.JUNGLE)
                || biome.is(Biomes.SPARSE_JUNGLE)
                || biome.is(Biomes.BAMBOO_JUNGLE)
                || biome.is(Biomes.MANGROVE_SWAMP)) out.add(BossKind.CANOPY_SERPENT);
        if (dry || biome.is(BiomeTags.IS_SAVANNA) || high || biome.is(Biomes.DARK_FOREST))
            out.add(BossKind.CINDER_MANTIS);
        if (high
                || blooming
                || biome.is(Biomes.DARK_FOREST)
                || biome.is(Biomes.PALE_GARDEN)
                || biome.is(BiomeTags.IS_TAIGA)
                || snowy) out.add(BossKind.STAINED_SERAPH);
        if (dry || biome.is(BiomeTags.IS_SAVANNA)) out.add(BossKind.JACKAL_JUDGE);
        if (high || biome.is(Biomes.CHERRY_GROVE) || biome.is(Biomes.BAMBOO_JUNGLE) || biome.is(Biomes.STONY_SHORE))
            out.add(BossKind.THUNDER_DRUMMER);
        if (gloom || biome.is(BiomeTags.IS_TAIGA) || biome.is(Biomes.SNOWY_PLAINS) || biome.is(Biomes.BIRCH_FOREST))
            out.add(BossKind.WITCH_HUT);
        if (out.isEmpty()) out.add(BossKind.GORATH);
        return List.copyOf(out);
    }

    static Mob spawn(ServerLevel level, BlockPos feet) {
        return Bosses.spawn(level, feet, Bosses.Encounter.normal(profile(level, feet)));
    }

    /**
     * An encounter found near {@code finder}: the boss the Dragon sent them to hunt, when this land is one it roams,
     * so going where it lives is how it is found (owner, 2026-12-13: errands are "finding and defeating" bosses).
     */
    static Mob spawn(ServerLevel level, BlockPos feet, net.minecraft.server.level.ServerPlayer finder) {
        return Bosses.spawn(level, feet, Bosses.Encounter.normal(profileFor(level, feet, finder)));
    }

    static BossKind profileFor(ServerLevel level, BlockPos feet, net.minecraft.server.level.ServerPlayer finder) {
        BossKind wanted = finder == null ? null : DragonFavours.hunted(finder);
        return wanted != null && candidates(level.getBiome(feet)).contains(wanted) ? wanted : profile(level, feet);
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
