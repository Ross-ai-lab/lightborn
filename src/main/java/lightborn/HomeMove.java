package lightborn;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Clearable;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Moving home (owner, 2026-11-15): the Chest of Light can no longer be broken; instead its owner pays a flat price in
 * Sparks and the Light lifts everything inside the ward (house, farm, animals, the people standing in it) and sets it
 * down at completely random coordinates in the Overworld: any land at all, mountain, swamp or odd biome (owner,
 * 2026-11-17: lax). The plug brings its own ground, so where the land falls away it simply hangs over it, and anything
 * standing in the way (trees, a hill, a structure) is erased. The old home's dark nests end and ten new ones rise round
 * the new place.
 * <p>
 * The surface plug carries the build and its ground. Connected underground passages and their walls follow the
 * same offset. Chunk tickets are temporary, and the whole footprint is ready before any block is lifted.
 */
public final class HomeMove {
    private HomeMove() {}

    public record Move(BlockPos chest) implements CustomPacketPayload {
        public static final Type<Move> TYPE = new Type<>(ModItems.id("home_move"));
        static final StreamCodec<RegistryFriendlyByteBuf, Move> CODEC =
                BlockPos.STREAM_CODEC.map(Move::new, Move::chest).cast();

        @Override
        public Type<Move> type() {
            return TYPE;
        }
    }

    /**
     * A paid move: first it looks for ground a few candidates a tick (a search all at once froze the server for
     * seconds, owner 2026-11-16), then it waits for the far chunks to load.
     */
    private static final class Job {
        final ServerLevel level;
        final UUID player;
        final BlockPos from;
        final int radius;
        final long started;
        final Chunks source;
        Chunks landing;
        HomeMine mine;
        List<BlockPos> mineCells;
        Set<BlockPos> mineFootprint;
        int x, z, tries;

        Job(ServerLevel level, UUID player, BlockPos from, int radius, long started) {
            this.level = level;
            this.player = player;
            this.from = from;
            this.radius = radius;
            this.started = started;
            source = new Chunks(level, SOURCE_TICKET);
        }

        ServerLevel level() {
            return level;
        }

        UUID player() {
            return player;
        }

        BlockPos from() {
            return from;
        }

        int radius() {
            return radius;
        }

        long started() {
            return started;
        }
    }

    private static TicketType ticket(String name) {
        return Registry.register(
                BuiltInRegistries.TICKET_TYPE,
                ModItems.id(name),
                new TicketType(0, TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION));
    }

    static final TicketType SOURCE_TICKET = ticket("move_home_source");
    private static final TicketType LANDING_TICKET = ticket("move_home_landing");

    static final class Chunks {
        private final ServerLevel level;
        private final TicketType ticket;
        private final Set<Long> held = new HashSet<>();

        Chunks(ServerLevel level, TicketType ticket) {
            this.level = level;
            this.ticket = ticket;
        }

        boolean ready(BlockPos pos) {
            return ready(pos.getX() >> 4, pos.getZ() >> 4);
        }

        private boolean ready(int x, int z) {
            if (held.add(ChunkPos.pack(x, z)))
                level.getChunkSource().addTicketWithRadius(ticket, new ChunkPos(x, z), 0);
            return level.getChunkSource().getChunkNow(x, z) != null;
        }

        boolean around(int x, int z, int radius) {
            boolean ready = true;
            for (int cx = (x - radius) >> 4; cx <= (x + radius) >> 4; cx++)
                for (int cz = (z - radius) >> 4; cz <= (z + radius) >> 4; cz++) ready &= ready(cx, cz);
            return ready;
        }

        void release() {
            for (long chunk : held) level.getChunkSource().removeTicketWithRadius(ticket, ChunkPos.unpack(chunk), 0);
            held.clear();
        }
    }

    private static final List<Job> JOBS = new ArrayList<>();

    static void init() {
        PayloadTypeRegistry.serverboundPlay().register(Move.TYPE, Move.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Move.TYPE, (m, ctx) -> {
            var p = ctx.player();
            if (LightShop.near(p, m.chest()))
                ChestTravel.reply(p, m.chest(), ChestTabs.travel(p) ? start(p, m.chest()) : ChestTabs.TRAVEL_LOCKED);
        });
    }

    static void clear() {
        for (var job : JOBS) {
            job.source.release();
            if (job.landing != null) job.landing.release();
        }
        JOBS.clear();
    }

    /** Why this player cannot move this chest's home now, or null. */
    static String problem(ServerPlayer p, BlockPos chest) {
        var level = p.level();
        if (level.dimension() != Level.OVERWORLD) return "Only a home in the Overworld can be moved.";
        if (!level.getBlockState(chest).is(ModItems.LIGHT_CHEST)) return "Stand beside your Chest of Light.";
        var owner = level.getAttachedOrElse(ModData.LIGHT_WARD_OWNERS, Map.of()).get(Long.toString(chest.asLong()));
        if (owner == null || !owner.player().equals(p.getUUID())) return "Only the chest's owner can move this home.";
        if (Cleanse.active(p) || LightWards.suspended(level, chest)) return "Not while the Cleanse is under way.";
        if (ChestTravel.channeling(p)) return "Not while the Dragon is carrying you.";
        if (JOBS.stream().anyMatch(j -> j.level() == level)) return "The Light is already lifting a home.";
        return null;
    }

    static String start(ServerPlayer p, BlockPos chest) {
        String why = problem(p, chest);
        if (why != null) return why;
        if (LightShop.sparks(p) < Balance.HOME_MOVE_SPARKS)
            return "Moving home costs " + Balance.HOME_MOVE_SPARKS + " Sparks.";
        var level = p.level();
        int radius = LightWards.radiusAt(level, chest);
        JOBS.add(new Job(level, p.getUUID(), chest.immutable(), radius, level.getGameTime()));
        // Confirm the move immediately. Charge only once the full landing site is ready.
        p.closeContainer();
        level.playSound(null, chest, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 2f, .6f);
        level.playSound(null, chest, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 2f, .5f);
        p.sendSystemMessage(Component.literal("The Light is tracing your home and mine. Stay near your home.")
                .withStyle(ChatFormatting.GOLD));
        var c = Vec3.atCenterOf(chest);
        level.sendParticles(ParticleTypes.END_ROD, c.x, c.y + 1, c.z, 80, radius * .4, 2, radius * .4, .1);
        lifting(level, chest, radius);
        return "The Light is lifting your home.";
    }

    // ---------------------------------------------------------------- where to

    /**
     * Completely random coordinates (within {@link Balance#HOME_MOVE_RANGE} and the world border) on land: any height
     * and any slope, read from the generator's own heights (no chunk is built to ask). Only the sea is refused, a spot
     * whose middle or most of whose footprint lies under water, or an ocean.
     */
    static BlockPos findSite(ServerLevel level, BlockPos from, int radius) {
        for (int tries = 0; tries < Balance.HOME_MOVE_TRIES; tries++) {
            BlockPos site = trySite(level, from, radius);
            if (site != null) return site;
        }
        return null;
    }

    /** One random candidate: its x and z when the ground there passes, else null. */
    static BlockPos trySite(ServerLevel level, BlockPos from, int radius) {
        var border = level.getWorldBorder();
        double reachX = Math.min(Balance.HOME_MOVE_RANGE, (border.getMaxX() - border.getMinX()) / 2 - radius - 48);
        double reachZ = Math.min(Balance.HOME_MOVE_RANGE, (border.getMaxZ() - border.getMinZ()) / 2 - radius - 48);
        if (reachX < radius * 4 || reachZ < radius * 4) return null;
        double away = Math.min(Balance.HOME_MOVE_MIN_DISTANCE, Math.min(reachX, reachZ) / 2);
        var random = level.getRandom();
        int x = (int) (border.getCenterX() + (random.nextDouble() * 2 - 1) * reachX);
        int z = (int) (border.getCenterZ() + (random.nextDouble() * 2 - 1) * reachZ);
        if (Math.hypot(x - from.getX(), z - from.getZ()) < away) return null;
        Integer ground = terrainHeight(level, x, z, radius);
        return ground == null ? null : new BlockPos(x, ground, z);
    }

    /** The held overlay for everyone inside a ward that is being lifted. */
    private static void lifting(ServerLevel level, BlockPos chest, int radius) {
        for (var other : level.players())
            if (inside(chest, radius, other.position()))
                other.sendOverlayMessage(Component.literal("The Light is lifting your home... stay inside the ward")
                        .withStyle(ChatFormatting.GOLD));
    }

    /** Whether the generator lays land (not sea) under a ward of this radius at x, z; its shape does not matter. */
    static boolean level(ServerLevel level, int x, int z, int radius) {
        return terrainHeight(level, x, z, radius) != null;
    }

    private static Integer terrainHeight(ServerLevel level, int x, int z, int radius) {
        var gen = level.getChunkSource().getGenerator();
        var noise = level.getChunkSource().randomState();
        int sea = level.getSeaLevel(), wet = 0, sample = 0;
        int[] heights = new int[17];
        for (int ring = 0; ring <= 2; ring++) {
            int points = ring == 0 ? 1 : 8;
            double d = radius * ring / 2.0;
            for (int i = 0; i < points; i++) {
                double a = Math.PI * 2 * i / points;
                int sx = x + (int) Math.round(Math.cos(a) * d), sz = z + (int) Math.round(Math.sin(a) * d);
                int ground = gen.getBaseHeight(sx, sz, Heightmap.Types.OCEAN_FLOOR_WG, level, noise);
                int surface = gen.getBaseHeight(sx, sz, Heightmap.Types.WORLD_SURFACE_WG, level, noise);
                boolean water = surface > ground || ground < sea;
                if (ring == 0 && water) return null;
                if (water) wet++;
                heights[sample++] = ground;
            }
        }
        if (wet > 8 || level.getBiome(new BlockPos(x, heights[0], z)).is(BiomeTags.IS_OCEAN)) return null;
        Arrays.sort(heights);
        return heights[heights.length / 2];
    }

    static void tick(MinecraftServer server) {
        for (Iterator<Job> it = JOBS.iterator(); it.hasNext(); ) {
            var job = it.next();
            var level = job.level();
            long age = level.getGameTime() - job.started();
            if (age % 4 == 0) {
                var c = Vec3.atCenterOf(job.from());
                level.sendParticles(
                        ParticleTypes.END_ROD, c.x, c.y + .5, c.z, 6, job.radius() * .3, 2, job.radius() * .3, .05);
            }
            if (age % 20 == 0) {
                lifting(level, job.from(), job.radius());
                level.playSound(null, job.from(), SoundEvents.BEACON_AMBIENT, SoundSource.BLOCKS, 2f, .7f);
            }
            var player = server.getPlayerList().getPlayer(job.player());
            boolean chestGone = !level.getBlockState(job.from()).is(ModItems.LIGHT_CHEST);
            boolean lost = job.landing == null && job.tries >= Balance.HOME_MOVE_TRIES;
            boolean tooLarge = job.mine != null && job.mine.tooLarge();
            if (player == null || chestGone || lost || tooLarge || age > Balance.HOME_MOVE_WAIT_TICKS) {
                it.remove();
                job.source.release();
                if (job.landing != null) job.landing.release();
                if (player != null) {
                    String message = tooLarge
                            ? "The connected mine is too large to move in one piece."
                            : lost
                                    ? "The Light found no land deep enough for your home and mine."
                                    : "The Light could not reach the new ground.";
                    player.sendOverlayMessage(Component.literal(message + " Your Sparks are untouched.")
                            .withStyle(ChatFormatting.RED));
                }
                continue;
            }
            if (job.mineCells == null) {
                if (job.mine == null) {
                    if (!job.source.around(job.from().getX(), job.from().getZ(), job.radius())) continue;
                    job.mine = new HomeMine(
                            level,
                            job.from(),
                            job.radius(),
                            floor(level, job.from()),
                            roof(level, job.from(), job.radius()));
                }
                if (!job.mine.advance(job.source)) continue;
                job.mineCells = job.mine.cells();
                job.mineFootprint = Set.copyOf(job.mineCells);
            }
            int bottom = job.mineCells.isEmpty()
                    ? floor(level, job.from())
                    : job.mineCells.getFirst().getY();
            if (job.landing == null) {
                for (int i = 0;
                        i < Balance.HOME_MOVE_TRIES_PER_TICK
                                && job.landing == null
                                && job.tries < Balance.HOME_MOVE_TRIES;
                        i++, job.tries++) {
                    BlockPos site = trySite(level, job.from(), job.radius());
                    if (site == null
                            || !fitsHeight(level, job, site.getY() - job.from().getY(), bottom)
                            || LightWards.nearHome(level, site, job.radius() + 64)) continue;
                    job.x = site.getX();
                    job.z = site.getZ();
                    job.landing = new Chunks(level, LANDING_TICKET);
                }
                continue;
            }
            if (!job.landing.around(job.x, job.z, job.radius() + 16)) continue;
            int ground = groundAt(level, job.x, job.z, job.radius());
            var to = new BlockPos(job.x, ground, job.z);
            int dx = to.getX() - job.from().getX(),
                    dy = ground - job.from().getY(),
                    dz = to.getZ() - job.from().getZ();
            if (!fits(level, job, dx, dy, dz, bottom)) {
                job.landing.release();
                job.landing = null;
                continue;
            }
            boolean ready = true;
            for (var pos : job.mineCells) ready &= job.landing.ready(pos.offset(dx, dy, dz));
            if (!ready) continue;
            it.remove();
            if (!LightShop.pay(player, Balance.HOME_MOVE_SPARKS)) {
                job.source.release();
                job.landing.release();
                player.sendOverlayMessage(
                        Component.literal("Moving home requires " + Balance.HOME_MOVE_SPARKS + " Sparks.")
                                .withStyle(ChatFormatting.RED));
                continue;
            }
            relocate(level, job.from(), to, job.radius(), job.mineCells, job.mine.passage());
            player.sendSystemMessage(
                    Component.literal("-" + Balance.HOME_MOVE_SPARKS + " Sparks. Your home and mine have arrived.")
                            .withStyle(ChatFormatting.GOLD));
            job.source.release();
            job.landing.release();
            // The landing thud, "da-DOOM", once the riders are down at the new place (owner, 2026-11-16).
            Scheduler.later(4, () -> thud(level, to, false));
            Scheduler.later(9, () -> thud(level, to, true));
        }
    }

    private static boolean fitsHeight(ServerLevel level, Job job, int dy, int bottom) {
        return bottom + dy >= level.getMinY() + 5 && roof(level, job.from(), job.radius()) + dy <= level.getMaxY();
    }

    private static boolean fits(ServerLevel level, Job job, int dx, int dy, int dz, int bottom) {
        if (!fitsHeight(level, job, dy, bottom)) return false;
        for (var pos : job.mineCells) {
            var landing = pos.offset(dx, dy, dz);
            if (!level.getWorldBorder().isWithinBounds(landing)
                    || LightWards.covers(level, landing)
                    || HomeMine.inFootprint(job.from(), job.radius(), landing)
                    || job.mineFootprint.contains(landing)) return false;
        }
        for (var pos : job.mineCells)
            if (HomeMine.inFootprint(job.from().offset(dx, 0, dz), job.radius(), pos)) return false;
        return true;
    }

    static int floor(ServerLevel level, BlockPos chest) {
        return Math.max(level.getMinY(), chest.getY() - Balance.HOME_MOVE_DEPTH);
    }

    static int roof(ServerLevel level, BlockPos chest, int radius) {
        return Math.min(level.getMaxY(), chest.getY() + radius + 2);
    }

    // ---------------------------------------------------------------- the move itself

    private static boolean inside(BlockPos chest, int radius, Vec3 at) {
        double dx = at.x - (chest.getX() + .5), dz = at.z - (chest.getZ() + .5);
        return dx * dx + dz * dz <= (radius + .5) * (radius + .5)
                && at.y >= chest.getY() - Balance.HOME_MOVE_DEPTH - 1
                && at.y <= chest.getY() + radius + 4;
    }

    /** The ground height to set the home on: the median surface across the ward's footprint at x, z. */
    static int groundAt(ServerLevel level, int x, int z, int radius) {
        var heights = new ArrayList<Integer>();
        for (int ring = 0; ring <= 2; ring++) {
            int points = ring == 0 ? 1 : 8;
            for (int i = 0; i < points; i++) {
                double a = Math.PI * 2 * i / points, d = radius * ring / 2.0;
                heights.add(level.getHeight(
                        Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        x + (int) Math.round(Math.cos(a) * d),
                        z + (int) Math.round(Math.sin(a) * d)));
            }
        }
        heights.sort(Integer::compare);
        return heights.get(heights.size() / 2);
    }

    /** Snapshot both volumes before lifting either one. Destination chunks are loaded by the move job. */
    static void relocate(
            ServerLevel level,
            BlockPos from,
            BlockPos to,
            int radius,
            List<BlockPos> mineCells,
            Set<BlockPos> passages) {
        int floor = floor(level, from), roof = roof(level, from, radius);
        int dx = to.getX() - from.getX(), dy = to.getY() - from.getY(), dz = to.getZ() - from.getZ();

        // What travels with the chest's identity.
        String key = Long.toString(from.asLong());
        var owner = level.getAttachedOrElse(ModData.LIGHT_WARD_OWNERS, Map.of()).get(key);
        ChestGlow.remove(
                level, from); // its light blocks go back to what they replaced, so the plug carries the real build

        // The plug: every block in the cylinder, bottom to top, and the block entities' saved contents.
        var cells = new ArrayList<BlockPos>();
        var states = new ArrayList<BlockState>();
        var saved = new HashMap<BlockPos, CompoundTag>();
        for (int y = floor; y <= roof; y++)
            for (int ox = -radius; ox <= radius; ox++)
                for (int oz = -radius; oz <= radius; oz++) {
                    var pos = new BlockPos(from.getX() + ox, y, from.getZ() + oz);
                    if (HomeMine.inFootprint(from, radius, pos)) cells.add(pos);
                }
        int plugSize = cells.size();
        cells.addAll(mineCells);
        for (var pos : cells) {
            states.add(level.getBlockState(pos));
            var be = level.getBlockEntity(pos);
            if (be != null) saved.put(pos, be.saveWithFullMetadata(level.registryAccess()));
        }

        // Who travels: everything but the monsters (and the ward's own aura and dragons, which follow the chest).
        var box = new AABB(
                from.getX() - radius - 1,
                floor - 1,
                from.getZ() - radius - 1,
                from.getX() + radius + 2,
                roof + 3,
                from.getZ() + radius + 2);
        var riders = new ArrayList<Entity>();
        var mineBox = box;
        if (!mineCells.isEmpty()) for (var pos : mineCells) mineBox = mineBox.minmax(new AABB(pos));
        for (Entity e : level.getEntities(
                (Entity) null,
                mineBox,
                e -> inside(from, radius, e.position()) || passages.contains(e.blockPosition()))) {
            if (e instanceof WardAura || e instanceof LightDragon || LightWards.blocked(e)) continue;
            if (e.isPassenger() && !(e instanceof ServerPlayer)) continue; // rides along with its mount
            if (e.isPassenger()) e.stopRiding();
            riders.add(e);
        }

        // Lift it out, top down, without drops or neighbour updates (torches and doors must not pop off).
        int lift = Block.UPDATE_CLIENTS
                | Block.UPDATE_KNOWN_SHAPE
                | Block.UPDATE_SUPPRESS_DROPS
                | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS;
        for (int i = cells.size() - 1; i >= 0; i--) {
            if (states.get(i).isAir()) continue;
            var pos = cells.get(i);
            if (level.getBlockEntity(pos) instanceof Clearable box2) box2.clearContent();
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), lift);
        }
        LightWards.remove(level, from);
        LightDragons.remove(level, from);

        // Set it down, bottom up, then pour the saved contents back into the block entities.
        for (int i = 0; i < cells.size(); i++) {
            var state = states.get(i);
            var dst = cells.get(i).offset(dx, dy, dz);
            if (state.isAir() && level.getBlockState(dst).isAir()) continue;
            if (level.getBlockEntity(dst) instanceof Clearable target) target.clearContent();
            level.setBlock(dst, state, lift);
            if (saved.containsKey(cells.get(i)) && level.getBlockEntity(dst) == null)
                level.getChunkAt(dst)
                        .getBlockEntity(dst, net.minecraft.world.level.chunk.LevelChunk.EntityCreationType.IMMEDIATE);
        }
        for (var entry : saved.entrySet()) {
            var dst = entry.getKey().offset(dx, dy, dz);
            var be = level.getBlockEntity(dst);
            if (be == null) continue;
            be.loadWithComponents(
                    TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), entry.getValue()));
            be.setChanged();
            level.sendBlockUpdated(dst, level.getBlockState(dst), level.getBlockState(dst), Block.UPDATE_CLIENTS);
        }

        // The old site: earth where the ground was, grass where that ground met open air, open sky above. Every layer
        // of the plug holds the same columns in the same order, so the cell above is one layer further on.
        int perLayer = plugSize / (roof - floor + 1);
        for (int i = 0; i < plugSize; i++) {
            var pos = cells.get(i);
            if (pos.getY() >= from.getY() || !states.get(i).isSolid()) continue;
            boolean top = pos.getY() == from.getY() - 1
                    || i + perLayer < plugSize && !states.get(i + perLayer).isSolid();
            level.setBlock(pos, (top ? Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState(), Block.UPDATE_CLIENTS);
        }

        for (var pos : mineCells) {
            var fill = pos.getY() < 0 ? Blocks.DEEPSLATE : Blocks.STONE;
            level.setBlock(pos, fill.defaultBlockState(), Block.UPDATE_CLIENTS);
        }

        // Anything left standing over the plug at the new place (a tree's crown, a hill's top) is erased.
        double r2 = (radius + .5) * (radius + .5);
        int clear = Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS;
        for (int ox = -radius; ox <= radius; ox++)
            for (int oz = -radius; oz <= radius; oz++) {
                if (ox * ox + oz * oz > r2) continue;
                int cx = to.getX() + ox, cz = to.getZ() + oz;
                int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, cx, cz);
                for (int y = roof + dy + 1; y < top; y++) {
                    var pos = new BlockPos(cx, y, cz);
                    if (!level.getBlockState(pos).isAir()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), clear);
                }
            }

        // The chest's identity at its new place.
        LightWards.add(level, to);
        if (owner != null) {
            var owners = new HashMap<>(level.getAttachedOrElse(ModData.LIGHT_WARD_OWNERS, Map.of()));
            owners.remove(key);
            owners.put(Long.toString(to.asLong()), owner);
            level.setAttached(ModData.LIGHT_WARD_OWNERS, Map.copyOf(owners));
        }
        ChestGlow.place(level, to);
        Scheduler.later(10, () -> ChestGlow.refresh(level, to));
        LightDragons.reconcile(level, to);
        DarkNests.homeMoved(level, from);

        // The people and creatures, the world spawn and the respawn points inside the ward.
        for (Entity e : riders) {
            e.teleportTo(level, e.getX() + dx, e.getY() + dy, e.getZ() + dz, Set.of(), e.getYRot(), e.getXRot(), true);
            e.resetFallDistance();
            if (e instanceof ServerPlayer p) {
                CollectionLight.release(p);
                p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 60, 0, false, false, true));
            }
        }
        var spawn = level.getRespawnData();
        if (spawn.dimension() == level.dimension() && inside(from, radius, Vec3.atBottomCenterOf(spawn.pos())))
            level.setRespawnData(LevelData.RespawnData.of(
                    level.dimension(), spawn.pos().offset(dx, dy, dz), spawn.yaw(), spawn.pitch()));
        for (ServerPlayer p : level.getServer().getPlayerList().getPlayers()) {
            var config = p.getRespawnConfig();
            if (config != null
                    && config.respawnData().dimension() == level.dimension()
                    && (inside(
                                    from,
                                    radius,
                                    Vec3.atBottomCenterOf(config.respawnData().pos()))
                            || mineCells.contains(config.respawnData().pos()))) {
                var data = config.respawnData();
                p.setRespawnPosition(
                        new net.minecraft.server.level.ServerPlayer.RespawnConfig(
                                LevelData.RespawnData.of(
                                        data.dimension(), data.pos().offset(dx, dy, dz), data.yaw(), data.pitch()),
                                config.forced()),
                        false);
            }
            var journey = p.getAttached(DragonTalk.JOURNEY);
            if (journey != null && from.equals(journey.home()))
                p.setAttached(
                        DragonTalk.JOURNEY,
                        new DragonTalk.Journey(journey.stage(), journey.site(), to, journey.enemies()));
        }
        var c = Vec3.atCenterOf(to);
        level.sendParticles(ParticleTypes.END_ROD, c.x, c.y + 1, c.z, 160, radius * .5, 3, radius * .5, .08);
        Lightborn.LOG.info(
                "Home moved from {} to {} (radius {}, {} mine cells)",
                from.toShortString(),
                to.toShortString(),
                radius,
                mineCells.size());
    }

    /** One beat of the landing: a lighter hit, then the heavy one with dust thrown off the ward's rim. */
    private static void thud(ServerLevel level, BlockPos to, boolean heavy) {
        if (heavy) {
            level.playSound(null, to, SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.BLOCKS, 4f, .5f);
            level.playSound(null, to, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 2.5f, .45f);
            level.playSound(null, to, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 1.5f, .5f);
            var c = Vec3.atBottomCenterOf(to);
            level.sendParticles(ParticleTypes.CLOUD, c.x, c.y + .2, c.z, 120, 6, .2, 6, .15);
        } else {
            level.playSound(null, to, SoundEvents.MACE_SMASH_GROUND, SoundSource.BLOCKS, 3f, .7f);
        }
    }
}
