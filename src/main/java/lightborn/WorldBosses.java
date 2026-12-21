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
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The rare world events that bring world bosses and Cosmic tier bosses (owner, 2026-12-13, 2026-12-14: "ban text from
 * world bosses"). World bosses arrive every 4 to 7 days after 3 boss kinds are beaten; Cosmic bosses arrive every 10 to
 * 16 days after 5 boss kinds are beaten. Only one world or Cosmic boss is ever out at a time. Arrivals play a deep
 * directional horn or call — never chat, hotbar or title text.
 */
final class WorldBosses {
    private WorldBosses() {}

    /** Game time of the next world boss event and next Cosmic boss event, kept on the Overworld. */
    static final AttachmentType<Long> NEXT_EVENT =
            AttachmentRegistry.create(ModItems.id("next_world_boss"), b -> b.persistent(Codec.LONG));

    static final AttachmentType<Long> NEXT_COSMIC_EVENT =
            AttachmentRegistry.create(ModItems.id("next_cosmic_boss"), b -> b.persistent(Codec.LONG));

    static void init() {
        CastleCrab.init();
        StarWhale.init();
        TempleMammoth.init();
        ForgeColossus.init();
        CoralNautilus.init();
        ElderWorldTree.init();
        EclipseLeviathan.init();
        AstralSentinel.init();
        AstralChoir.init();
        Colossus.init();
    }

    static void tick(MinecraftServer server) {
        if (server.getTickCount() % 200 != 0) return;
        ServerLevel level = server.overworld();
        if (level.getDifficulty() == Difficulty.PEACEFUL) return;
        tickTier(level, NEXT_COSMIC_EVENT, true);
        tickTier(level, NEXT_EVENT, false);
    }

    private static void tickTier(ServerLevel level, AttachmentType<Long> timer, boolean cosmic) {
        long now = level.getGameTime();
        Long next = level.getAttached(timer);
        if (next == null) {
            level.setAttached(timer, now + days(level.getRandom(), cosmic));
            return;
        }
        if (now < next) return;
        if (Bosses.worldBossOut()) {
            level.setAttached(timer, now + 24000);
            return;
        }
        int needed = cosmic ? Balance.COSMIC_BOSS_KILLS_NEEDED : Balance.WORLD_BOSS_KILLS_NEEDED;
        var players = new ArrayList<>(
                level.players().stream().filter(p -> eligible(p, needed)).toList());
        java.util.Collections.shuffle(players, new java.util.Random(now));
        for (ServerPlayer p : players) {
            Mob boss = arrive(level, p, cosmic);
            if (boss != null) {
                announce(level, boss);
                level.setAttached(timer, now + days(level.getRandom(), cosmic));
                return;
            }
        }
        level.setAttached(timer, now + 1200);
    }

    static long days(RandomSource random) {
        return days(random, false);
    }

    static long days(RandomSource random, boolean cosmic) {
        int min = cosmic ? Balance.COSMIC_BOSS_MIN_DAYS : Balance.WORLD_BOSS_MIN_DAYS;
        int max = cosmic ? Balance.COSMIC_BOSS_MAX_DAYS : Balance.WORLD_BOSS_MAX_DAYS;
        return (min + random.nextInt(max - min + 1)) * 24000L;
    }

    private static boolean eligible(ServerPlayer p, int killsNeeded) {
        return Hordes.huntable(p)
                && p.onGround()
                && !WardCombat.inside(p)
                && p.getAttachedOrElse(ModData.BOSS_KILLS, List.<BossKind>of()).size() >= killsNeeded;
    }

    /** Brings a randomly picked world boss near {@code near}, or null when no safe spot is in reach. */
    static Mob arrive(ServerLevel level, ServerPlayer near) {
        return arrive(level, near, false);
    }

    static Mob arrive(ServerLevel level, ServerPlayer near, boolean cosmic) {
        var kinds = BossKind.ALL.stream()
                .filter(k -> cosmic ? k.cosmic() : k.world() && !k.cosmic())
                .toList();
        if (kinds.isEmpty()) return null;
        return arrive(level, near, kinds.get(level.getRandom().nextInt(kinds.size())));
    }

    /** Brings {@code kind} near {@code near}: its favoured terrain first, any open ground after; null if none fits. */
    static Mob arrive(ServerLevel level, ServerPlayer near, BossKind kind) {
        var rng = level.getRandom();
        int far = Mth.clamp(level.getServer().getPlayerList().getViewDistance() * 16 - 24, 110, 176);
        int maxWater = kind == BossKind.STAR_WHALE
                        || kind == BossKind.ECLIPSE_LEVIATHAN
                        || kind == BossKind.CORAL_NAUTILUS
                        || kind == BossKind.ASTRAL_CHOIR
                        || kind == BossKind.NAGLFAR
                        || kind == BossKind.WORLD_TURTLE
                ? 12
                : 6;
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
        return switch (kind) {
            case CASTLE_CRAB -> biome.is(BiomeTags.IS_BEACH);
            case STAR_WHALE -> biome.is(BiomeTags.IS_MOUNTAIN) || biome.is(BiomeTags.IS_HILL);
            case TEMPLE_MAMMOTH ->
                biome.is(Biomes.DESERT) || biome.is(BiomeTags.IS_SAVANNA) || biome.is(BiomeTags.IS_BADLANDS);
            case ELDER_WORLD_TREE -> biome.is(BiomeTags.IS_FOREST) || biome.is(Biomes.PLAINS);
            case ECLIPSE_LEVIATHAN -> biome.is(BiomeTags.IS_MOUNTAIN) || biome.is(Biomes.PLAINS);
            case FORGE_COLOSSUS ->
                biome.is(BiomeTags.IS_BADLANDS) || biome.is(BiomeTags.IS_MOUNTAIN) || biome.is(BiomeTags.IS_SAVANNA);
            case CORAL_NAUTILUS ->
                biome.is(BiomeTags.IS_BEACH)
                        || biome.is(BiomeTags.IS_OCEAN)
                        || biome.is(Biomes.SWAMP)
                        || biome.is(Biomes.MANGROVE_SWAMP);
            case ASTRAL_SENTINEL -> biome.is(BiomeTags.IS_MOUNTAIN) || biome.is(Biomes.PLAINS);
            case ASTRAL_CHOIR ->
                biome.is(Biomes.CHERRY_GROVE) || biome.is(Biomes.PLAINS) || biome.is(BiomeTags.IS_MOUNTAIN);
            case NAGLFAR ->
                biome.is(BiomeTags.IS_BEACH)
                        || biome.is(BiomeTags.IS_OCEAN)
                        || biome.is(BiomeTags.IS_RIVER)
                        || biome.is(Biomes.SNOWY_PLAINS);
            case GREAT_MOAI -> biome.is(BiomeTags.IS_BEACH) || biome.is(Biomes.STONY_SHORE) || biome.is(Biomes.PLAINS);
            case LAMASSU -> biome.is(Biomes.DESERT) || biome.is(BiomeTags.IS_SAVANNA) || biome.is(Biomes.PLAINS);
            case WORLD_TURTLE ->
                biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_BEACH) || biome.is(Biomes.MANGROVE_SWAMP);
            case ANANSI -> biome.is(BiomeTags.IS_JUNGLE) || biome.is(BiomeTags.IS_SAVANNA);
            case BALORS_EYE -> biome.is(BiomeTags.IS_HILL) || biome.is(Biomes.MEADOW) || biome.is(Biomes.PLAINS);
            default -> true;
        };
    }

    /**
     * Announces a world or Cosmic boss's arrival to everyone in the Overworld with a deep, far-carrying horn or call
     * from the boss's direction. World and Cosmic bosses never speak (owner, 2026-12-14).
     */
    static void announce(ServerLevel level, Mob boss) {
        SoundEvent primary, echo;
        float primaryPitch, echoPitch;
        if (boss instanceof StarWhale) {
            primary = SoundEvents.WARDEN_ROAR;
            primaryPitch = .45f;
            echo = SoundEvents.BELL_RESONATE;
            echoPitch = .55f;
        } else if (boss instanceof TempleMammoth) {
            primary = SoundEvents.RAVAGER_ROAR;
            primaryPitch = .35f;
            echo = SoundEvents.RAID_HORN.value();
            echoPitch = .5f;
        } else if (boss instanceof ElderWorldTree) {
            primary = SoundEvents.WARDEN_ROAR;
            primaryPitch = .3f;
            echo = SoundEvents.WOOD_BREAK;
            echoPitch = .35f;
        } else if (boss instanceof EclipseLeviathan) {
            primary = SoundEvents.WITHER_SPAWN;
            primaryPitch = .45f;
            echo = SoundEvents.END_PORTAL_SPAWN;
            echoPitch = .6f;
        } else if (boss instanceof ForgeColossus) {
            primary = SoundEvents.ANVIL_LAND;
            primaryPitch = .4f;
            echo = SoundEvents.RAID_HORN.value();
            echoPitch = .45f;
        } else if (boss instanceof CoralNautilus) {
            primary = SoundEvents.ELDER_GUARDIAN_CURSE;
            primaryPitch = .55f;
            echo = SoundEvents.CONDUIT_ACTIVATE;
            echoPitch = .55f;
        } else if (boss instanceof AstralSentinel) {
            primary = SoundEvents.BEACON_ACTIVATE;
            primaryPitch = .38f;
            echo = SoundEvents.WARDEN_ROAR;
            echoPitch = .35f;
        } else if (boss instanceof AstralChoir) {
            primary = SoundEvents.BELL_RESONATE;
            primaryPitch = .6f;
            echo = SoundEvents.END_PORTAL_SPAWN;
            echoPitch = .75f;
        } else if (boss instanceof Naglfar) {
            primary = SoundEvents.RAID_HORN.value();
            primaryPitch = .4f;
            echo = SoundEvents.SOUL_ESCAPE.value();
            echoPitch = .4f;
        } else if (boss instanceof GreatMoai) {
            primary = ColossusKit.horn(6);
            primaryPitch = .5f;
            echo = SoundEvents.DEEPSLATE_BREAK;
            echoPitch = .3f;
        } else if (boss instanceof Lamassu) {
            primary = SoundEvents.BELL_BLOCK;
            primaryPitch = .4f;
            echo = SoundEvents.RAVAGER_ROAR;
            echoPitch = .45f;
        } else if (boss instanceof WorldTurtle) {
            primary = SoundEvents.CONDUIT_ACTIVATE;
            primaryPitch = .35f;
            echo = SoundEvents.GENERIC_SPLASH;
            echoPitch = .35f;
        } else if (boss instanceof Anansi) {
            primary = SoundEvents.NOTE_BLOCK_XYLOPHONE.value();
            primaryPitch = .5f;
            echo = SoundEvents.SPIDER_AMBIENT;
            echoPitch = .3f;
        } else if (boss instanceof BalorsEye) {
            primary = SoundEvents.CHAIN_PLACE;
            primaryPitch = .3f;
            echo = SoundEvents.WARDEN_SONIC_CHARGE;
            echoPitch = .4f;
        } else {
            primary = SoundEvents.RAID_HORN.value();
            primaryPitch = .65f;
            echo = SoundEvents.RAVAGER_ROAR;
            echoPitch = .4f;
        }
        for (ServerPlayer p : level.players()) {
            double dx = boss.getX() - p.getX(), dz = boss.getZ() - p.getZ();
            double d = Math.max(1, Math.sqrt(dx * dx + dz * dz));
            double sx = p.getX() + dx / d * 12, sy = p.getY(), sz = p.getZ() + dz / d * 12;
            level.playSound(null, sx, sy, sz, primary, SoundSource.HOSTILE, 2.5f, primaryPitch);
            level.playSound(null, sx, sy, sz, echo, SoundSource.HOSTILE, 1.8f, echoPitch);
        }
    }

    /**
     * World boss reward: 1 Mythic staff, 1 Mythic gear piece, 1 Mythic tier-5 tome, 64 Sparks, first-kill head, XP.
     * Cosmic boss reward: 1 Mythic staff, 2 Mythic gear pieces, 2 Mythic tier-5 tomes, 128 Sparks, first-kill head, XP.
     * Loot beams mark every Mythic drop; no chat text (owner, 2026-12-14).
     */
    static List<ItemStack> reward(ServerLevel level, LivingEntity dead, BossKind kind, ServerPlayer killer) {
        var random = level.getRandom();
        boolean cosmic = kind.cosmic();
        int sparks = cosmic ? Balance.COSMIC_BOSS_SPARKS : Balance.WORLD_BOSS_SPARKS;
        while (sparks > 0) {
            int stack = Math.min(64, sparks);
            dead.spawnAtLocation(level, new ItemStack(ModItems.SPARK, stack));
            sparks -= stack;
        }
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
        var drops = new ArrayList<ItemStack>();
        drops.add(LootRoller.roll(random, mythic, tier, ModItems.Kind.STAFF));
        int gearCount = cosmic ? 2 : 1, tomeCount = cosmic ? 2 : 1;
        for (int i = 0; i < gearCount; i++)
            drops.add(LootRoller.roll(random, mythic, tier, gear[random.nextInt(gear.length)]));
        for (int i = 0; i < tomeCount; i++) drops.add(TomeItem.mythic(random, killer));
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
        return List.copyOf(drops);
    }
}
