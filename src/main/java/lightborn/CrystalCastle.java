package lightborn;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.level.storage.ServerLevelData;

/**
 * The Crystal Castle (owner, 2026-12-22: a Dungeon Defenders style crystal defence, "a new map just for this gamemode"):
 * a world of its own, picked by its world type, flat and walled, where the story and all its nightly systems are off and
 * {@link Siege} runs instead. This class knows whether a world is one, prepares it and hands it the server's ticks.
 */
public final class CrystalCastle {
    private CrystalCastle() {}

    /** The one biome of that world: what tells it apart, on the server and on the client. */
    public static final ResourceKey<Biome> BIOME = ResourceKey.create(Registries.BIOME, ModItems.id("crystal_castle"));

    /** Just past dusk, and it stays so: stars and a rising moon, but a sky that is violet still, not black. */
    static final long HOUR = 13_350;

    private static MinecraftServer known;
    private static boolean castle;

    static void init() {
        SiegeBody.init();
        Siege.init();
        SiegeItem.init();
        CastleLevels.init();
        CastlePackets.init();
    }

    public static boolean on(MinecraftServer server) {
        if (server == null) return false;
        if (server != known) {
            var over = server.overworld();
            if (over == null) return false;
            castle = over.getChunkSource().getGenerator() instanceof FlatLevelSource flat
                    && flat.settings().getBiome().is(BIOME);
            known = server;
        }
        return castle;
    }

    public static boolean on(Level level) {
        return level instanceof ServerLevel s && on(s.getServer());
    }

    /** Whether this ground is the castle's, asked by the light engine on either side: its lamps burn all night. */
    static boolean land(LightChunk chunk, BlockPos at) {
        return chunk instanceof ChunkAccess c
                && c.getNoiseBiome(
                                QuartPos.fromBlock(at.getX()),
                                QuartPos.fromBlock(at.getY()),
                                QuartPos.fromBlock(at.getZ()))
                        .is(CrystalCastle::ours);
    }

    /** Whether a biome is one of the castle's own, whichever map stands. */
    public static boolean ours(ResourceKey<Biome> biome) {
        for (var m : CastleMap.values()) if (m.biome.equals(biome)) return true;
        return false;
    }

    /** Lays a map with its own air over it. */
    static void lay(ServerLevel level, CastleMap map) {
        long began = System.nanoTime();
        Castle.build(level, map);
        var air = level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(map.biome);
        if (!level.getBiome(Castle.BASE).is(map.biome))
            for (int x = -64; x < 64; x += 16)
                for (int z = -64; z < 64; z += 16)
                    for (int y = -64; y < 128; y += 64)
                        FillBiomeCommand.fill(level, new BlockPos(x, y, z), new BlockPos(x + 15, y + 63, z + 15), air);
        Lightborn.LOG.info("{} laid in {} ms", map.label, (System.nanoTime() - began) / 1_000_000);
    }

    static void start(MinecraftServer server) {
        if (!on(server)) return;
        var level = server.overworld();
        rules(server, level);
        for (int x = -4; x <= 3; x++) for (int z = -4; z <= 3; z++) level.setChunkForced(x, z, true);
        // Laid afresh every time the world opens: only blocks that differ are set, so whatever a spell scarred is whole
        // again, and a newer map simply takes the old one's place.
        lay(level, Siege.saved(level).map());
        level.setRespawnData(LevelData.RespawnData.of(Level.OVERWORLD, Castle.BASE, 180f, 0f));
        Siege.open(level);
    }

    private static void rules(MinecraftServer server, ServerLevel level) {
        var rules = level.getGameRules();
        for (var off : java.util.List.of(
                GameRules.ADVANCE_TIME,
                GameRules.ADVANCE_WEATHER,
                GameRules.SPAWN_MOBS,
                GameRules.SPAWN_PATROLS,
                GameRules.SPAWN_PHANTOMS,
                GameRules.SPAWN_WANDERING_TRADERS,
                GameRules.RAIDS,
                GameRules.MOB_DROPS,
                GameRules.MOB_GRIEFING,
                GameRules.FALL_DAMAGE,
                GameRules.PROJECTILES_CAN_BREAK_BLOCKS,
                GameRules.SHOW_ADVANCEMENT_MESSAGES)) rules.set(off, false, server);
        for (var on : java.util.List.of(GameRules.KEEP_INVENTORY, GameRules.IMMEDIATE_RESPAWN))
            rules.set(on, true, server);
        rules.set(GameRules.RESPAWN_RADIUS, 0, server);
        rules.set(GameRules.RANDOM_TICK_SPEED, 0, server);
        rules.set(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0, server);
        level.clockManager().setTotalTicks(level.registryAccess().getOrThrow(WorldClocks.OVERWORLD), HOUR);
        // Creative and commands stay in the player's hands here: it is a playground, not a survival world.
        if (level.getLevelData() instanceof ServerLevelData data) data.setAllowCommands(true);
        // From The Fog's watcher looks for the night; here it is always night and the castle is enough.
        if (FabricLoader.getInstance().isModLoaded("watching"))
            server.getCommands()
                    .performPrefixedCommand(
                            server.createCommandSourceStack().withSuppressedOutput(),
                            "data modify storage lunareclipse.watching:config_options options.sighting_window set value"
                                    + " \"day\"");
    }

    /** The server's tick in this world: the spells and the monsters' own machinery, then the siege. */
    static void tick(MinecraftServer server) {
        Scheduler.tick();
        Frostbite.tick();
        SchoolPerks.tick();
        Spells.tickProjectiles();
        WorkSpells.tickGlows();
        SpellSchools.tick(server);
        Cage.tick(server);
        Freeze.tick(server);
        Taunt.tick(server);
        DamageNumbers.tick();
        Progression.tick(server);
        SteadyFood.tick(server);
        Command.tick(server);
        GameMusic.tick(server);
        Bosses.tick(server);
        LootBeams.tick();
        var siege = Siege.current();
        if (siege != null) siege.tick();
    }

    static void clear() {
        Siege.close();
        known = null;
        castle = false;
    }

    /** What the music should say here, or null in any other world. */
    static String mood(ServerPlayer p) {
        if (!on(p.level())) return null;
        var siege = Siege.current();
        return siege == null ? "night" : siege.mood();
    }
}
