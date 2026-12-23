package lightborn;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * Places out of the old stories, standing in the Overworld (2026-12-23): the {@link MythLabyrinth}, the
 * {@link MythBeanstalk} and the {@link MythSword} in its stone. Each holds one relic that is found nowhere else, and each
 * asks for something other than a fight. One stands in every square of {@link #REGION} blocks, its kind and spot drawn
 * from the world's seed. It is built when a player first comes near, and only on ground nobody has lived on and no
 * structure stands on, so nothing a player made is ever touched; that is also how it reaches worlds already begun.
 */
public final class MythPlaces {
    private MythPlaces() {}

    static final int REGION = 640, NEAR = 144, AWAKE = 72;
    /** A chunk where players have spent longer than this is somebody's, and is left alone. */
    static final long LIVED = 1200;
    /** What a place calls up carries this tag, and is gone when its place is not awake to mind it. */
    static final String TAG = "lightborn_myth";

    enum Kind {
        LABYRINTH(24, 9, "The Labyrinth", "A maze of old stone stands"),
        BEANSTALK(9, 9, "The Beanstalk", "A beanstalk climbs into the clouds"),
        SWORD(13, 6, "The Sword in the Stone", "A ring of standing stones waits"),
        CAVE(9, 7, "The Cave of Wonders", "A tiger's head of sand yawns"),
        SPHINX(20, 6, "The Sphinx", "A sphinx lies in the sand");

        /** How far it reaches from its middle, and how uneven the ground there may be. */
        final int reach, rough;

        final String title, rumour;

        Kind(int reach, int rough, String title, String rumour) {
            this.reach = reach;
            this.rough = rough;
            this.title = title;
            this.rumour = rumour;
        }
    }

    /** A place that stands. {@code state}: 0 untouched, 1 its keeper is beaten, 2 its relic is taken. */
    record Site(Kind kind, BlockPos at, int state) {
        static final Codec<Site> CODEC = RecordCodecBuilder.create(i -> i.group(
                        Codec.STRING
                                .xmap(Kind::valueOf, Kind::name)
                                .fieldOf("kind")
                                .forGetter(Site::kind),
                        BlockPos.CODEC.fieldOf("at").forGetter(Site::at),
                        Codec.INT.fieldOf("state").forGetter(Site::state))
                .apply(i, Site::new));
    }

    private static final AttachmentType<List<Site>> SITES =
            AttachmentRegistry.create(ModItems.id("myth_places"), b -> b.persistent(Site.CODEC.listOf()));
    private static final AttachmentType<List<Long>> SETTLED =
            AttachmentRegistry.create(ModItems.id("myth_regions"), b -> b.persistent(Codec.LONG.listOf()));

    /** What goes on at a place while somebody is there. */
    abstract static class Scene {
        final ServerLevel level;
        final BlockPos at;
        int age;
        private int state;

        Scene(ServerLevel level, Site site) {
            this.level = level;
            this.at = site.at;
            this.state = site.state;
        }

        final int state() {
            return state;
        }

        final void become(int now) {
            state = now;
            var all = new ArrayList<>(sites(level));
            all.replaceAll(s -> s.at.equals(at) ? new Site(s.kind, s.at, now) : s);
            level.setAttached(SITES, List.copyOf(all));
        }

        final Vec3 spot(double x, double y, double z) {
            return new Vec3(at.getX() + .5 + x, at.getY() + y, at.getZ() + .5 + z);
        }

        final List<ServerPlayer> players(double r) {
            return level.players().stream()
                    .filter(p -> p.isAlive()
                            && !p.isSpectator()
                            && Math.hypot(p.getX() - at.getX() - .5, p.getZ() - at.getZ() - .5) < r)
                    .toList();
        }

        /** Anybody near enough to see it, spectators too. */
        final boolean watched() {
            return level.players().stream()
                    .anyMatch(p -> Math.hypot(p.getX() - at.getX(), p.getZ() - at.getZ()) < AWAKE);
        }

        final void sound(Vec3 where, net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {
            level.playSound(null, where.x, where.y, where.z, sound, SoundSource.HOSTILE, volume, pitch);
        }

        abstract void tick();

        abstract void close();
    }

    private static final List<Scene> SCENES = new ArrayList<>();
    /** Blocks still to be set, a few hundred a tick, so a place never costs a visible stutter. */
    private static final ArrayDeque<Runnable> WORK = new ArrayDeque<>();

    /** Also makes the attachments known before a world loads. */
    static void init() {
        net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, be) -> {
            if (!(player instanceof ServerPlayer p)) return;
            for (var s : List.copyOf(SCENES)) if (s.level == level && s instanceof MythCave cave) cave.touched(p, pos);
        });
    }

    static List<Site> sites(ServerLevel level) {
        return level.getAttachedOrElse(SITES, List.of());
    }

    static void tick(MinecraftServer server) {
        var level = server.overworld();
        long end = System.nanoTime() + 4_000_000;
        while (!WORK.isEmpty() && System.nanoTime() < end) WORK.poll().run();
        for (var s : List.copyOf(SCENES)) {
            s.age++;
            if (s.level.getServer() != server || !s.watched()) {
                s.close();
                SCENES.remove(s);
            } else s.tick();
        }
        if (server.getTickCount() % 20 != 0 || !WORK.isEmpty()) return;
        for (var p : level.players()) {
            wake(level, p);
            if (p.isSpectator()) continue;
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++)
                    settle(
                            level,
                            p,
                            Math.floorDiv(p.getBlockX(), REGION) + dx,
                            Math.floorDiv(p.getBlockZ(), REGION) + dz);
        }
    }

    private static void wake(ServerLevel level, ServerPlayer p) {
        for (var site : sites(level)) {
            if (Math.hypot(p.getX() - site.at.getX(), p.getZ() - site.at.getZ()) > AWAKE - 8) continue;
            if (SCENES.stream().anyMatch(s -> s.level == level && s.at.equals(site.at))) continue;
            if (level.hasChunkAt(site.at)) SCENES.add(scene(level, site));
        }
    }

    private static Scene scene(ServerLevel level, Site site) {
        return switch (site.kind) {
            case LABYRINTH -> new MythLabyrinth(level, site);
            case BEANSTALK -> new MythBeanstalk(level, site);
            case SWORD -> new MythSword(level, site);
            case CAVE -> new MythCave(level, site);
            case SPHINX -> new MythSphinx(level, site);
        };
    }

    static Scene awake(BlockPos at) {
        return SCENES.stream().filter(s -> s.at.equals(at)).findFirst().orElse(null);
    }

    // ---------------------------------------------------------------- where they stand

    /** The kinds take turns, so no two neighbouring squares hold the same. */
    static Kind kind(int rx, int rz) {
        return Kind.values()[Math.floorMod(rx + 2 * rz, Kind.values().length)];
    }

    static BlockPos spot(ServerLevel level, int rx, int rz) {
        var rng = RandomSource.create(level.getSeed() ^ (rx * 341873128712L + rz * 132897987541L + 90210));
        int in = 90;
        return new BlockPos(
                rx * REGION + in + rng.nextInt(REGION - 2 * in), 0, rz * REGION + in + rng.nextInt(REGION - 2 * in));
    }

    private static void settle(ServerLevel level, ServerPlayer p, int rx, int rz) {
        BlockPos spot = spot(level, rx, rz);
        if (Math.hypot(p.getX() - spot.getX(), p.getZ() - spot.getZ()) > NEAR) return;
        long key = ((long) rx << 32) ^ (rz & 0xffffffffL);
        var settled = level.getAttachedOrElse(SETTLED, List.<Long>of());
        if (settled.contains(key)) return;
        Kind kind = kind(rx, rz);
        BlockPos found = null;
        // Outward from the spot; where the ground is too wild for a maze, a ring of stones may still find room.
        for (Kind k : kind == Kind.SWORD ? List.of(kind) : List.of(kind, Kind.SWORD)) {
            for (int i = 0; i < 49 && found == null; i++) {
                double a = i * 2.4, r = Math.sqrt(i) * 11;
                BlockPos at = spot.offset((int) (Math.cos(a) * r), 0, (int) (Math.sin(a) * r));
                Integer y = ground(level, at, k);
                if (y == null) continue;
                if (y == Integer.MIN_VALUE) return; // Not all loaded yet: ask again in a second.
                found = at.atY(y);
                kind = k;
            }
        }
        var now = new ArrayList<>(settled);
        now.add(key);
        level.setAttached(SETTLED, List.copyOf(now));
        if (found == null) return;
        raise(level, kind, found);
        Vec3 way = Vec3.atCenterOf(found).subtract(p.position());
        SpellKit.say(p, kind.rumour + " to the " + compass(way) + "...");
        // In the chat too: a line over the hotbar is gone in three seconds, and this one is worth walking for.
        p.sendSystemMessage(net.minecraft.network.chat.Component.literal(kind.rumour + " to the " + compass(way)
                        + ", about " + Math.round(way.multiply(1, 0, 1).length() / 10) * 10 + " blocks away.")
                .withStyle(net.minecraft.ChatFormatting.GOLD));
        level.playSound(null, p.blockPosition(), SoundEvents.BELL_RESONATE, SoundSource.AMBIENT, .6f, .5f);
    }

    /** The nearest place of a kind that is wanted: one that stands and still has its relic, or one still to be built. */
    static Site nearest(ServerLevel level, Vec3 from, java.util.function.Predicate<Kind> wanted) {
        Site best = null;
        double least = Double.MAX_VALUE;
        var standing = sites(level);
        for (var s : standing) {
            double d = Math.hypot(s.at.getX() - from.x, s.at.getZ() - from.z);
            if (s.state == 2 || !wanted.test(s.kind) || d >= least) continue;
            least = d;
            best = s;
        }
        var settled = level.getAttachedOrElse(SETTLED, List.<Long>of());
        int cx = Math.floorDiv((int) from.x, REGION), cz = Math.floorDiv((int) from.z, REGION);
        for (int rx = cx - 4; rx <= cx + 4; rx++)
            for (int rz = cz - 4; rz <= cz + 4; rz++) {
                if (settled.contains(((long) rx << 32) ^ (rz & 0xffffffffL)) || !wanted.test(kind(rx, rz))) continue;
                BlockPos at = spot(level, rx, rz);
                double d = Math.hypot(at.getX() - from.x, at.getZ() - from.z);
                if (d >= least) continue;
                least = d;
                best = new Site(kind(rx, rz), at, 0);
            }
        return best;
    }

    static String compass(Vec3 way) {
        String[] names = {"south", "south-west", "west", "north-west", "north", "north-east", "east", "south-east"};
        double a = Math.toDegrees(Math.atan2(-way.x, way.z));
        return names[Math.floorMod((int) Math.round(a / 45), 8)];
    }

    /** The height a place would stand at; null where it may not, MIN_VALUE where not everything is loaded. */
    private static Integer ground(ServerLevel level, BlockPos at, Kind kind) {
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE, sum = 0, n = 0;
        for (int i = -2; i <= 2; i++)
            for (int j = -2; j <= 2; j++) {
                BlockPos q = at.offset(i * kind.reach / 2, 0, j * kind.reach / 2);
                if (!level.hasChunkAt(q)) return Integer.MIN_VALUE;
                if (level.getChunkAt(q).getInhabitedTime() > LIVED) return null;
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, q.getX(), q.getZ());
                // A tree in the way is no hill.
                while (y > level.getMinY() && soft(level.getBlockState(q.atY(y - 1)))) y--;
                // A frozen sea is still a sea.
                if (level.getBlockState(q.atY(y - 1)).is(net.minecraft.tags.BlockTags.ICE)) return null;
                if (!level.getFluidState(q.atY(y - 1)).isEmpty()
                        || !level.getFluidState(q.atY(y)).isEmpty()) return null;
                if (level.structureManager()
                        .getStructureWithPieceAt(q.atY(y), s -> true)
                        .isValid()) return null;
                low = Math.min(low, y);
                high = Math.max(high, y);
                sum += y;
                n++;
            }
        if (high - low > kind.rough || high > 180) return null;
        if (kind == Kind.CAVE) {
            // Its hall lies under the ground to the north, and nothing else may lie there.
            if (low - MythCave.DEEP - 4 < level.getMinY()) return null;
            for (int z = 0; z >= MythCave.MIDDLE - MythCave.ROOM; z -= 12) {
                BlockPos q = at.offset(0, 0, z);
                if (!level.hasChunkAt(q)) return Integer.MIN_VALUE;
                if (level.getHeight(Heightmap.Types.OCEAN_FLOOR, q.getX(), q.getZ()) < low - 6) return null;
                for (int y = low - MythCave.DEEP; y < low; y += 9)
                    if (level.structureManager()
                            .getStructureWithPieceAt(q.atY(y), s -> true)
                            .isValid()) return null;
            }
        }
        return Math.round(sum / (float) n);
    }

    /** Air, plants and trees: what stands on the ground and is not the ground. */
    static boolean soft(BlockState s) {
        return s.isAir()
                || s.canBeReplaced()
                || s.is(net.minecraft.tags.BlockTags.LOGS)
                || s.is(net.minecraft.tags.BlockTags.LEAVES)
                || s.is(net.minecraft.tags.BlockTags.FLOWERS)
                || s.is(net.minecraft.tags.BlockTags.SAPLINGS)
                || s.is(net.minecraft.world.level.block.Blocks.CACTUS)
                || s.is(net.minecraft.world.level.block.Blocks.BAMBOO)
                || s.is(net.minecraft.world.level.block.Blocks.SUGAR_CANE)
                || s.is(net.minecraft.world.level.block.Blocks.RED_MUSHROOM_BLOCK)
                || s.is(net.minecraft.world.level.block.Blocks.BROWN_MUSHROOM_BLOCK)
                || s.is(net.minecraft.world.level.block.Blocks.MUSHROOM_STEM);
    }

    // ---------------------------------------------------------------- building

    /** Builds a place and remembers it. The blocks follow over the next ticks. */
    static void raise(ServerLevel level, Kind kind, BlockPos at) {
        var all = new ArrayList<>(sites(level));
        all.add(new Site(kind, at.immutable(), 0));
        level.setAttached(SITES, List.copyOf(all));
        switch (kind) {
            case LABYRINTH -> MythLabyrinth.build(level, at);
            case BEANSTALK -> MythBeanstalk.build(level, at);
            case SWORD -> MythSword.build(level, at);
            case CAVE -> MythCave.build(level, at);
            case SPHINX -> MythSphinx.build(level, at);
        }
    }

    static void later(Runnable work) {
        WORK.add(work);
    }

    /** Everything still waiting to be set, at once (tests). */
    static void finish() {
        while (!WORK.isEmpty()) WORK.poll().run();
    }

    static void set(ServerLevel level, BlockPos at, BlockState s) {
        if (level.getBlockState(at) != s)
            level.setBlock(at, s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SKIP_ON_PLACE);
    }

    static void set(ServerLevel level, BlockPos at, Block b) {
        set(level, at, b.defaultBlockState());
    }

    /** Nought to one, the same for the same block every time. */
    static double chance(BlockPos p, int salt) {
        long h = p.asLong() * 0x9E3779B97F4A7C15L + salt * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 32;
        h *= 0xD6E8FEB86659FD93L;
        h ^= h >>> 32;
        return (h & 0xFFFFFF) / (double) 0x1000000;
    }

    static Block pick(BlockPos p, int salt, Block... of) {
        return of[(int) (chance(p, salt) * of.length)];
    }

    /** Clears a column above the floor of a place and fills what is missing below it. */
    static void level(ServerLevel level, BlockPos floor, int up, Block fill) {
        for (int y = floor.getY() + up; y > floor.getY(); y--) {
            BlockPos q = floor.atY(y);
            if (!level.getBlockState(q).isAir()) set(level, q, net.minecraft.world.level.block.Blocks.AIR);
        }
        for (int d = 1; d <= 12; d++) {
            BlockPos q = floor.below(d);
            if (!soft(level.getBlockState(q)) && level.getFluidState(q).isEmpty()) break;
            set(level, q, fill);
        }
    }

    // ---------------------------------------------------------------- what places call up

    /** A creature that belongs to a scene: never saved past it, never wandering off by itself. */
    static <T extends net.minecraft.world.entity.Mob> T call(
            ServerLevel level, net.minecraft.world.entity.EntityType<T> type, Vec3 at, float yaw) {
        T m = type.create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
        if (m == null) return null;
        m.addTag(TAG);
        CALLED.add(m.getUUID());
        m.snapTo(at.x, at.y, at.z, yaw, 0);
        m.setPersistenceRequired();
        level.addFreshEntity(m);
        return m;
    }

    private static final java.util.Set<java.util.UUID> CALLED = new java.util.HashSet<>();

    /** One saved with the world while its place was awake: true when it must go. */
    static boolean leftover(Entity e) {
        return e.entityTags().contains(TAG) && !CALLED.contains(e.getUUID());
    }

    /** The treasure that lies with every relic: Sparks and two good pieces of gear. */
    /** Words that hang in the air and turn to whoever reads them. */
    static net.minecraft.world.entity.Display.TextDisplay words(
            ServerLevel level, Vec3 at, net.minecraft.network.chat.Component says, float size) {
        var d = net.minecraft.world.entity.EntityTypes.TEXT_DISPLAY.create(
                level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        if (d == null) return null;
        d.setText(says);
        d.setBackgroundColor(0xB0141020);
        d.setFlags(net.minecraft.world.entity.Display.TextDisplay.FLAG_SHADOW);
        d.setBillboardConstraints(net.minecraft.world.entity.Display.BillboardConstraints.CENTER);
        d.setBrightnessOverride(new net.minecraft.util.Brightness(15, 15));
        d.setTransformation(new com.mojang.math.Transformation(
                new org.joml.Vector3f(),
                new org.joml.Quaternionf(),
                new org.joml.Vector3f(size),
                new org.joml.Quaternionf()));
        return SpellKit.track(level, d, at);
    }

    static void hoard(ServerLevel level, ServerPlayer p, Vec3 at, int sparks) {
        drop(level, at, new net.minecraft.world.item.ItemStack(ModItems.SPARK, sparks));
        for (var rarity : List.of(LootRoller.Rarity.LEGENDARY, LootRoller.Rarity.RARE)) {
            var tier = OreTiers.pick(level.getRandom(), p, 3);
            if (tier != null)
                LootBeams.onDrop(drop(level, at, LootRoller.roll(level.getRandom(), tier, rarity)), rarity);
        }
    }

    static net.minecraft.world.entity.item.ItemEntity drop(
            ServerLevel level, Vec3 at, net.minecraft.world.item.ItemStack stack) {
        var item = new net.minecraft.world.entity.item.ItemEntity(level, at.x, at.y, at.z, stack);
        item.setDefaultPickUpDelay();
        level.addFreshEntity(item);
        return item;
    }

    static void give(ServerPlayer p, net.minecraft.world.item.Item relic, String words) {
        var stack = new net.minecraft.world.item.ItemStack(relic);
        if (!p.getInventory().add(stack)) p.spawnAtLocation(p.level(), stack);
        p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket(8, 70, 20));
        p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket(
                net.minecraft.network.chat.Component.literal(words).withStyle(net.minecraft.ChatFormatting.GRAY)));
        p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(
                new net.minecraft.world.item.ItemStack(relic)
                        .getHoverName()
                        .copy()
                        .withStyle(net.minecraft.ChatFormatting.GOLD)));
        p.level()
                .playSound(null, p.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1, 1);
    }

    static void clear() {
        finish(); // Before the world is saved: nothing may stay half built.
        SCENES.forEach(Scene::close);
        finish(); // A place may still have something to shut.
        SCENES.clear();
        WORK.clear();
        CALLED.clear();
    }

    /** The direction from one cell of a wall to the open side of it, for vines and lamps. */
    static final List<Direction> SIDES = List.of(Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST);
}
