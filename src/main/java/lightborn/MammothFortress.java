package lightborn;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.CartographyTableMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.inventory.LoomMenu;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.inventory.StonecutterMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CartographyTableBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CraftingTableBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.GrindstoneBlock;
import net.minecraft.world.level.block.LoomBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SmithingTableBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.StonecutterBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Living Fortress on The Temple Mammoth (owner, 2026-12-14): lets players build, furnish and live inside a real
 * block-by-block house on top of The Temple Mammoth's golden sandstone temple floor and roof. Blocks persist on the
 * mammoth itself, render in smooth lockstep as it strides and turns, provide solid walls/floors/stairs/doors via
 * {@link WorldBossBodies}, support working Crafting Tables, Barrels/Chests (27-slot persistent storage), Ender Chests,
 * Anvils, Beds, Doors/Trapdoors and Bells, and let the owner toggle between walking and standing still (anchored).
 */
public final class MammothFortress {
    private MammothFortress() {}

    /** Local grid bounds anchored to the Mammoth's golden temple floor (y 27.8, temple center z -1). */
    public static final int MIN_X = -8, MAX_X = 8, MIN_Y = 0, MAX_Y = 18, MIN_Z = -11, MAX_Z = 10;

    public static final double FLOOR_Y = 27.8;
    public static final double Z_CENTER = -1.0;
    public static final int MAX_BLOCKS = 2000;

    /** Golden temple floor and sandstone roof surfaces in Mammoth-local coordinates. */
    private static final AABB TEMPLE_FLOOR = new AABB(-6.5, 25.8, -10.5, 6.5, FLOOR_Y, 8.5);

    private static final AABB TEMPLE_ROOF = new AABB(-5.6, 39.0, -8.6, 5.6, 42.2, 6.6);

    // ---------------------------------------------------------------- persisted data

    public record Placed(int x, int y, int z, BlockState state) {
        static final Codec<Placed> CODEC = RecordCodecBuilder.create(i -> i.group(
                        Codec.INT.fieldOf("x").forGetter(Placed::x),
                        Codec.INT.fieldOf("y").forGetter(Placed::y),
                        Codec.INT.fieldOf("z").forGetter(Placed::z),
                        BlockState.CODEC.fieldOf("state").forGetter(Placed::state))
                .apply(i, Placed::new));

        BlockPos key() {
            return new BlockPos(x, y, z);
        }
    }

    public record ChestData(int x, int y, int z, List<ItemStack> items) {
        static final Codec<ChestData> CODEC = RecordCodecBuilder.create(i -> i.group(
                        Codec.INT.fieldOf("x").forGetter(ChestData::x),
                        Codec.INT.fieldOf("y").forGetter(ChestData::y),
                        Codec.INT.fieldOf("z").forGetter(ChestData::z),
                        ItemStack.OPTIONAL_CODEC.listOf().fieldOf("items").forGetter(ChestData::items))
                .apply(i, ChestData::new));

        BlockPos key() {
            return new BlockPos(x, y, z);
        }
    }

    public record Data(boolean anchored, Optional<UUID> owner, List<Placed> blocks, List<ChestData> chests) {
        static final Data EMPTY = new Data(false, Optional.empty(), List.of(), List.of());

        static final Codec<Data> CODEC = RecordCodecBuilder.create(i -> i.group(
                        Codec.BOOL.optionalFieldOf("anchored", false).forGetter(Data::anchored),
                        UUIDUtil.CODEC.optionalFieldOf("owner").forGetter(Data::owner),
                        Placed.CODEC
                                .listOf()
                                .optionalFieldOf("blocks", List.of())
                                .forGetter(Data::blocks),
                        ChestData.CODEC
                                .listOf()
                                .optionalFieldOf("chests", List.of())
                                .forGetter(Data::chests))
                .apply(i, Data::new));
    }

    static final AttachmentType<Data> FORTRESS =
            AttachmentRegistry.create(ModItems.id("mammoth_fortress"), b -> b.persistent(Data.CODEC));

    // ---------------------------------------------------------------- networking

    /** S2C sync of a Temple Mammoth's placed fortress blocks and anchor state. */
    public record Sync(int entityId, boolean anchored, List<Placed> blocks) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = new Type<>(ModItems.id("mammoth_fortress_sync"));
        static final StreamCodec<RegistryFriendlyByteBuf, Sync> CODEC = StreamCodec.of(
                (buf, s) -> {
                    buf.writeVarInt(s.entityId);
                    buf.writeBoolean(s.anchored);
                    buf.writeVarInt(s.blocks.size());
                    for (Placed p : s.blocks) {
                        buf.writeByte(p.x);
                        buf.writeByte(p.y);
                        buf.writeByte(p.z);
                        buf.writeVarInt(Block.getId(p.state));
                    }
                },
                buf -> {
                    int id = buf.readVarInt();
                    boolean anchored = buf.readBoolean();
                    int n = buf.readVarInt();
                    var list = new ArrayList<Placed>(n);
                    for (int i = 0; i < n; i++) {
                        int x = buf.readByte(), y = buf.readByte(), z = buf.readByte();
                        BlockState st = Block.stateById(buf.readVarInt());
                        if (!st.isAir()) list.add(new Placed(x, y, z, st));
                    }
                    return new Sync(id, anchored, List.copyOf(list));
                });

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** C2S fortress interaction: kind 0 = place/use, 1 = break, 2 = toggle anchor. */
    public record Action(int entityId, byte kind, int lx, int ly, int lz, byte face, byte hand, boolean placed)
            implements CustomPacketPayload {
        public static final byte USE = 0, BREAK = 1, TOGGLE_ANCHOR = 2;
        public static final Type<Action> TYPE = new Type<>(ModItems.id("mammoth_fortress_action"));
        static final StreamCodec<RegistryFriendlyByteBuf, Action> CODEC = StreamCodec.of(
                (buf, a) -> {
                    buf.writeVarInt(a.entityId);
                    buf.writeByte(a.kind);
                    buf.writeByte(a.lx);
                    buf.writeByte(a.ly);
                    buf.writeByte(a.lz);
                    buf.writeByte(a.face);
                    buf.writeByte(a.hand);
                    buf.writeBoolean(a.placed);
                },
                buf -> new Action(
                        buf.readVarInt(),
                        buf.readByte(),
                        buf.readByte(),
                        buf.readByte(),
                        buf.readByte(),
                        buf.readByte(),
                        buf.readByte(),
                        buf.readBoolean()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client-side mirror of synced fortresses, keyed by TempleMammoth entity ID. */
    public record ClientState(boolean anchored, List<Placed> blocks, Map<BlockPos, BlockState> byPos) {}

    private static final Map<Integer, ClientState> CLIENT = new HashMap<>();
    private static final Map<TempleMammoth, Integer> REVISIONS = new WeakHashMap<>();
    private static final Map<TempleMammoth, Map<UUID, Integer>> SENT = new WeakHashMap<>();

    public static void init() {
        PayloadTypeRegistry.clientboundPlay().register(Sync.TYPE, Sync.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Action.TYPE, Action.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(
                Action.TYPE, (payload, ctx) -> ctx.server().execute(() -> handleAction(ctx.player(), payload)));
    }

    public static void receiveClientSync(Sync sync) {
        if (sync.blocks.isEmpty() && !sync.anchored) {
            CLIENT.remove(sync.entityId);
            return;
        }
        var map = new HashMap<BlockPos, BlockState>(sync.blocks.size() * 2);
        for (Placed p : sync.blocks) map.put(p.key(), p.state);
        CLIENT.put(sync.entityId, new ClientState(sync.anchored, sync.blocks, Map.copyOf(map)));
    }

    public static void clearClient() {
        CLIENT.clear();
    }

    public static ClientState clientState(TempleMammoth mammoth) {
        return CLIENT.get(mammoth.getId());
    }

    public static List<Placed> blocksOf(TempleMammoth mammoth) {
        if (mammoth.level().isClientSide()) {
            var st = CLIENT.get(mammoth.getId());
            return st == null ? List.of() : st.blocks;
        }
        Data d = mammoth.getAttached(FORTRESS);
        return d == null ? List.of() : d.blocks;
    }

    public static boolean hasFortress(TempleMammoth mammoth) {
        if (mammoth.level().isClientSide()) {
            var st = CLIENT.get(mammoth.getId());
            return st != null && (!st.blocks.isEmpty() || st.anchored);
        }
        Data d = mammoth.getAttached(FORTRESS);
        return d != null && (!d.blocks.isEmpty() || d.anchored || d.owner.isPresent());
    }

    public static boolean anchored(TempleMammoth mammoth) {
        if (mammoth.level().isClientSide()) {
            var st = CLIENT.get(mammoth.getId());
            return st != null && st.anchored;
        }
        Data d = mammoth.getAttached(FORTRESS);
        return d != null && d.anchored;
    }

    public static boolean isOwner(TempleMammoth mammoth, Player player) {
        Data d = mammoth.getAttached(FORTRESS);
        return d != null && d.owner.isPresent() && d.owner.get().equals(player.getUUID());
    }

    // ---------------------------------------------------------------- local <-> world math

    public static Vec3 localToWorld(TempleMammoth m, double mx, double my, double mz) {
        double a = Math.toRadians(m.getYRot()), cos = Math.cos(a), sin = Math.sin(a);
        double rx = mx, rz = -mz;
        return new Vec3(m.getX() + rx * cos - rz * sin, m.getY() + my, m.getZ() + rx * sin + rz * cos);
    }

    public static Vec3 worldToLocal(TempleMammoth m, Vec3 world) {
        double a = Math.toRadians(m.getYRot()), cos = Math.cos(a), sin = Math.sin(a);
        double dx = world.x - m.getX(), dz = world.z - m.getZ();
        double mx = dx * cos + dz * sin;
        double mz = dx * sin - dz * cos;
        return new Vec3(mx, world.y - m.getY(), mz);
    }

    public static AABB cellBoxLocal(int lx, int ly, int lz, BlockState state) {
        double minY = FLOOR_Y + ly;
        double maxY = minY + 1.0;
        if (state != null
                && state.getBlock() instanceof SlabBlock
                && state.hasProperty(BlockStateProperties.SLAB_TYPE)) {
            SlabType t = state.getValue(BlockStateProperties.SLAB_TYPE);
            if (t == SlabType.BOTTOM) maxY = minY + .5;
            else if (t == SlabType.TOP) minY += .5;
        } else if (state != null && state.getBlock() instanceof BedBlock) {
            maxY = minY + .5625;
        }
        double cz = lz + Z_CENTER;
        return new AABB(lx - .5, minY, cz - .5, lx + .5, maxY, cz + .5);
    }

    public static boolean inBounds(int lx, int ly, int lz) {
        return lx >= MIN_X && lx <= MAX_X && ly >= MIN_Y && ly <= MAX_Y && lz >= MIN_Z && lz <= MAX_Z;
    }

    // ---------------------------------------------------------------- ray picking

    public record Hit(
            TempleMammoth mammoth,
            int lx,
            int ly,
            int lz,
            Direction face,
            double dist,
            boolean placed,
            BlockState state) {
        public int placeX() {
            return lx + face.getStepX();
        }

        public int placeY() {
            return ly + face.getStepY();
        }

        public int placeZ() {
            return lz - face.getStepZ();
        }
    }

    /**
     * Ray-picks the nearest placed fortress block, golden temple floor, or sandstone roof on any live Temple Mammoth
     * within {@code reach} blocks of {@code viewer}'s eyes.
     */
    public static Hit pick(Entity viewer, double reach) {
        Vec3 eye = viewer.getEyePosition();
        Vec3 end = eye.add(viewer.getLookAngle().scale(reach));
        Hit best = null;
        for (WorldBossBodies.Body body : WorldBossBodies.live(viewer.level())) {
            if (!(body instanceof TempleMammoth m)) continue;
            if (m.distanceToSqr(viewer) > 64 * 64) continue;
            Vec3 lEye = worldToLocal(m, eye), lEnd = worldToLocal(m, end);
            for (Placed p : blocksOf(m)) {
                AABB box = cellBoxLocal(p.x, p.y, p.z, p.state);
                var clip = clipWithFace(box, lEye, lEnd);
                if (clip != null && (best == null || clip.dist < best.dist)) {
                    best = new Hit(m, p.x, p.y, p.z, clip.face, clip.dist, true, p.state);
                }
            }
            var floorHit = clipWithFace(TEMPLE_FLOOR, lEye, lEnd);
            if (floorHit != null && floorHit.face == Direction.UP && (best == null || floorHit.dist < best.dist)) {
                int lx = Mth.floor(floorHit.pos.x + .5);
                int lz = Mth.floor(floorHit.pos.z - Z_CENTER + .5);
                if (inBounds(lx, 0, lz))
                    best = new Hit(
                            m, lx, -1, lz, Direction.UP, floorHit.dist, false, Blocks.GOLD_BLOCK.defaultBlockState());
            }
            var roofHit = clipWithFace(TEMPLE_ROOF, lEye, lEnd);
            if (roofHit != null && roofHit.face == Direction.UP && (best == null || roofHit.dist < best.dist)) {
                int lx = Mth.floor(roofHit.pos.x + .5);
                int lz = Mth.floor(roofHit.pos.z - Z_CENTER + .5);
                if (inBounds(lx, 14, lz))
                    best = new Hit(
                            m, lx, 13, lz, Direction.UP, roofHit.dist, false, Blocks.SANDSTONE.defaultBlockState());
            }
        }
        return best;
    }

    private record Clip(Vec3 pos, Direction face, double dist) {}

    private static Clip clipWithFace(AABB box, Vec3 start, Vec3 end) {
        if (box.contains(start)) return null;
        var hit = box.clip(start, end);
        if (hit.isEmpty()) return null;
        Vec3 pt = hit.get();
        double eps = 1e-4;
        Direction face;
        if (Math.abs(pt.y - box.maxY) < eps) face = Direction.UP;
        else if (Math.abs(pt.y - box.minY) < eps) face = Direction.DOWN;
        else if (Math.abs(pt.x - box.maxX) < eps) face = Direction.EAST;
        else if (Math.abs(pt.x - box.minX) < eps) face = Direction.WEST;
        else if (Math.abs(pt.z - box.minZ) < eps) face = Direction.SOUTH; // local -Z maps to world +Z (SOUTH)
        else face = Direction.NORTH; // local +Z maps to world -Z (NORTH)
        return new Clip(pt, face, pt.distanceTo(start));
    }

    public static boolean isInteractive(BlockState state) {
        if (state == null || state.isAir()) return false;
        Block b = state.getBlock();
        return b instanceof CraftingTableBlock
                || b instanceof BarrelBlock
                || b instanceof ChestBlock
                || b instanceof EnderChestBlock
                || b instanceof AnvilBlock
                || b instanceof StonecutterBlock
                || b instanceof GrindstoneBlock
                || b instanceof LoomBlock
                || b instanceof CartographyTableBlock
                || b instanceof SmithingTableBlock
                || b instanceof DoorBlock
                || b instanceof TrapDoorBlock
                || b instanceof FenceGateBlock
                || b instanceof BedBlock
                || b instanceof BellBlock;
    }

    // ---------------------------------------------------------------- solid collision boxes

    /** Appends solid world AABBs for every solid placed block in {@code m}'s fortress. */
    static void appendCollisions(TempleMammoth m, List<AABB> out) {
        List<Placed> blocks = blocksOf(m);
        if (blocks.isEmpty()) return;
        double a = Math.toRadians(m.getYRot()), cos = Math.cos(a), sin = Math.sin(a);
        double mx0 = m.getX(), my0 = m.getY(), mz0 = m.getZ();
        for (Placed p : blocks) {
            if (!isSolidCollision(p.state)) continue;
            double minY = my0 + FLOOR_Y + p.y;
            double maxY = minY + 1.0;
            if (p.state.getBlock() instanceof SlabBlock && p.state.hasProperty(BlockStateProperties.SLAB_TYPE)) {
                SlabType t = p.state.getValue(BlockStateProperties.SLAB_TYPE);
                if (t == SlabType.BOTTOM) maxY = minY + .5;
                else if (t == SlabType.TOP) minY += .5;
            } else if (p.state.getBlock() instanceof BedBlock) {
                maxY = minY + .5625;
            }
            double lx = p.x, lz = -(p.z + Z_CENTER);
            double cx = mx0 + lx * cos - lz * sin;
            double cz = mz0 + lx * sin + lz * cos;
            out.add(new AABB(cx - .5, minY, cz - .5, cx + .5, maxY, cz + .5));
        }
    }

    private static boolean isSolidCollision(BlockState state) {
        if (state.isAir()) return false;
        Block b = state.getBlock();
        if (b instanceof DoorBlock || b instanceof TrapDoorBlock || b instanceof FenceGateBlock) {
            return !state.getValue(BlockStateProperties.OPEN);
        }
        return !state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)
                .isEmpty();
    }

    // ---------------------------------------------------------------- server actions & sync

    static void tickServer(ServerLevel level, TempleMammoth m) {
        Data d = m.getAttached(FORTRESS);
        if (d == null || (d.blocks.isEmpty() && !d.anchored)) return;
        int rev = REVISIONS.getOrDefault(m, 1);
        var sentMap = SENT.computeIfAbsent(m, k -> new HashMap<>());
        if (m.tickCount % 20 == 0) {
            for (ServerPlayer p : level.players()) {
                if (p.distanceToSqr(m) > 160 * 160) continue;
                if (sentMap.getOrDefault(p.getUUID(), -1) != rev) {
                    ServerPlayNetworking.send(p, new Sync(m.getId(), d.anchored, d.blocks));
                    sentMap.put(p.getUUID(), rev);
                }
            }
        }
    }

    static void tickClient(TempleMammoth m) {
        if (m.tickCount % 6 != 0) return;
        var st = CLIENT.get(m.getId());
        if (st == null || st.blocks.isEmpty()) return;
        var rng = m.getRandom();
        for (Placed p : st.blocks) {
            if (p.state.getLightEmission() < 8 || rng.nextInt(4) != 0) continue;
            Vec3 w = localToWorld(m, p.x, FLOOR_Y + p.y + .7, p.z + Z_CENTER);
            m.level().addParticle(ParticleTypes.FLAME, w.x, w.y, w.z, 0, .01, 0);
        }
        if (st.anchored && m.tickCount % 24 == 0) {
            double ang = rng.nextDouble() * Math.PI * 2;
            m.level()
                    .addParticle(
                            ParticleTypes.END_ROD,
                            m.getX() + Math.cos(ang) * 11,
                            m.getY() + .6,
                            m.getZ() + Math.sin(ang) * 11,
                            0,
                            .03,
                            0);
        }
    }

    private static void broadcast(ServerLevel level, TempleMammoth m, Data d) {
        int rev = REVISIONS.getOrDefault(m, 0) + 1;
        REVISIONS.put(m, rev);
        var sentMap = SENT.computeIfAbsent(m, k -> new HashMap<>());
        var pkt = new Sync(m.getId(), d.anchored, d.blocks);
        for (ServerPlayer p : level.players()) {
            if (p.distanceToSqr(m) <= 160 * 160) {
                ServerPlayNetworking.send(p, pkt);
                sentMap.put(p.getUUID(), rev);
            }
        }
    }

    private static void handleAction(ServerPlayer player, Action action) {
        ServerLevel level = player.level();
        Entity e = level.getEntity(action.entityId);
        if (!(e instanceof TempleMammoth m) || !m.isAlive()) return;
        if (player.distanceToSqr(m) > 72 * 72) return;
        Direction face = Direction.from3DDataValue(Math.clamp(action.face, 0, 5));
        InteractionHand hand = action.hand == 1 ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        if (action.kind == Action.TOGGLE_ANCHOR) {
            toggleAnchor(level, m, player);
        } else if (action.kind == Action.BREAK) {
            breakBlock(level, m, player, action.lx, action.ly, action.lz);
        } else if (action.kind == Action.USE) {
            useOrPlace(level, m, player, action.lx, action.ly, action.lz, face, hand, action.placed);
        }
    }

    /** Public server helper (also used by SelfTestWorldBoss) to place a block directly on the Mammoth's fortress. */
    public static boolean placeBlock(
            ServerLevel level, TempleMammoth m, ServerPlayer player, int lx, int ly, int lz, BlockState state) {
        if (!inBounds(lx, ly, lz) || state == null || state.isAir()) return false;
        Data old = m.getAttachedOrElse(FORTRESS, Data.EMPTY);
        if (old.blocks.size() >= MAX_BLOCKS) return false;
        var map = new HashMap<BlockPos, BlockState>();
        for (Placed p : old.blocks) map.put(p.key(), p.state);
        BlockPos key = new BlockPos(lx, ly, lz);
        if (map.containsKey(key)) return false;
        // Double-height doors occupy (lx, ly, lz) and (lx, ly + 1, lz).
        if (state.getBlock() instanceof DoorBlock) {
            BlockPos top = key.above();
            if (!inBounds(lx, ly + 1, lz) || map.containsKey(top)) return false;
            map.put(key, state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER));
            map.put(top, state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
        } else if (state.getBlock() instanceof BedBlock) {
            Direction facing = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
            int hx = lx + facing.getStepX(), hz = lz - facing.getStepZ();
            BlockPos headKey = new BlockPos(hx, ly, hz);
            if (!inBounds(hx, ly, hz) || map.containsKey(headKey)) return false;
            map.put(key, state.setValue(BlockStateProperties.BED_PART, BedPart.FOOT));
            map.put(headKey, state.setValue(BlockStateProperties.BED_PART, BedPart.HEAD));
        } else {
            map.put(key, state);
        }
        Data next = new Data(
                old.anchored,
                old.owner.isPresent() ? old.owner : Optional.ofNullable(player == null ? null : player.getUUID()),
                toList(map),
                old.chests);
        m.setAttached(FORTRESS, next);
        broadcast(level, m, next);
        Vec3 w = localToWorld(m, lx, FLOOR_Y + ly + .5, lz + Z_CENTER);
        var snd = state.getSoundType();
        level.playSound(null, w.x, w.y, w.z, snd.getPlaceSound(), SoundSource.BLOCKS, 1f, snd.getPitch() * .8f);
        return true;
    }

    /** Public server helper (also used by SelfTestWorldBoss) to break a block on the Mammoth's fortress. */
    public static boolean breakBlock(ServerLevel level, TempleMammoth m, ServerPlayer player, int lx, int ly, int lz) {
        Data old = m.getAttached(FORTRESS);
        if (old == null || old.blocks.isEmpty()) return false;
        var map = new HashMap<BlockPos, BlockState>();
        for (Placed p : old.blocks) map.put(p.key(), p.state);
        BlockPos key = new BlockPos(lx, ly, lz);
        BlockState removed = map.remove(key);
        if (removed == null) return false;
        // Remove paired half of doors and beds cleanly.
        if (removed.getBlock() instanceof DoorBlock && removed.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
            BlockPos other = removed.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER
                    ? key.above()
                    : key.below();
            map.remove(other);
        } else if (removed.getBlock() instanceof BedBlock && removed.hasProperty(BlockStateProperties.BED_PART)) {
            Direction f = removed.getValue(BlockStateProperties.HORIZONTAL_FACING);
            int sign = removed.getValue(BlockStateProperties.BED_PART) == BedPart.FOOT ? 1 : -1;
            map.remove(new BlockPos(lx + f.getStepX() * sign, ly, lz - f.getStepZ() * sign));
        }
        // Drop any stored chest contents if breaking a Barrel or Chest.
        var chests = new ArrayList<ChestData>(old.chests.size());
        Vec3 w = localToWorld(m, lx, FLOOR_Y + ly + .5, lz + Z_CENTER);
        for (ChestData c : old.chests) {
            if (c.key().equals(key)) {
                for (ItemStack s : c.items) if (!s.isEmpty()) dropAt(level, w, s.copy());
            } else chests.add(c);
        }
        Data next = new Data(old.anchored, old.owner, toList(map), List.copyOf(chests));
        m.setAttached(FORTRESS, next);
        broadcast(level, m, next);
        var snd = removed.getSoundType();
        level.playSound(null, w.x, w.y, w.z, snd.getBreakSound(), SoundSource.BLOCKS, 1f, snd.getPitch() * .8f);
        level.sendParticles(
                new BlockParticleOption(ParticleTypes.BLOCK, removed), true, true, w.x, w.y, w.z, 18, .3, .3, .3, .1);
        if (player == null || !player.isCreative()) {
            ItemStack drop = new ItemStack(removed.getBlock().asItem());
            if (removed.getBlock() instanceof SlabBlock
                    && removed.hasProperty(BlockStateProperties.SLAB_TYPE)
                    && removed.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.DOUBLE) {
                drop.setCount(2);
            }
            if (!drop.isEmpty()) dropAt(level, w, drop);
        }
        return true;
    }

    /** Public server helper (also used by SelfTestWorldBoss) to toggle standing still (anchored) vs walking. */
    public static boolean toggleAnchor(ServerLevel level, TempleMammoth m, ServerPlayer player) {
        Data old = m.getAttachedOrElse(FORTRESS, Data.EMPTY);
        boolean nowAnchored = !old.anchored;
        Data next = new Data(
                nowAnchored,
                old.owner.isPresent() ? old.owner : Optional.ofNullable(player == null ? null : player.getUUID()),
                old.blocks,
                old.chests);
        m.setAttached(FORTRESS, next);
        broadcast(level, m, next);
        level.playSound(
                null,
                m.getX(),
                m.getY() + 26,
                m.getZ(),
                nowAnchored ? SoundEvents.ANVIL_LAND : SoundEvents.RAVAGER_ROAR,
                SoundSource.NEUTRAL,
                2.0f,
                nowAnchored ? .65f : .45f);
        for (int i = 0; i < 32; i++) {
            double ang = i * Math.PI * 2 / 32.0;
            level.sendParticles(
                    ParticleTypes.END_ROD,
                    true,
                    true,
                    m.getX() + Math.cos(ang) * 12,
                    m.getY() + 1.0,
                    m.getZ() + Math.sin(ang) * 12,
                    1,
                    .1,
                    .3,
                    .1,
                    .02);
        }
        return nowAnchored;
    }

    private static void useOrPlace(
            ServerLevel level,
            TempleMammoth m,
            ServerPlayer player,
            int lx,
            int ly,
            int lz,
            Direction face,
            InteractionHand hand,
            boolean placed) {
        Data old = m.getAttachedOrElse(FORTRESS, Data.EMPTY);
        BlockPos hitKey = new BlockPos(lx, ly, lz);
        BlockState hitState = null;
        for (Placed p : old.blocks) if (p.key().equals(hitKey)) hitState = p.state;

        // 1. Interact with an existing functional block unless crouching with a block in hand to build onto it.
        if (placed && hitState != null && isInteractive(hitState) && !player.isShiftKeyDown()) {
            interact(level, m, player, hitKey, hitState, old);
            return;
        }
        // 2. Crouch + empty hand toggles Stand Still (Anchored) vs Walking!
        ItemStack stack = player.getItemInHand(hand);
        if (stack.isEmpty()) {
            if (player.isShiftKeyDown()) toggleAnchor(level, m, player);
            return;
        }
        // 3. Place any BlockItem onto the clicked face of the temple floor, roof, or fortress block.
        if (!(stack.getItem() instanceof BlockItem blockItem)) return;
        Block block = blockItem.getBlock();
        // Merging a second slab onto an existing single slab makes a double slab!
        if (placed
                && hitState != null
                && hitState.getBlock() == block
                && block instanceof SlabBlock
                && hitState.hasProperty(BlockStateProperties.SLAB_TYPE)) {
            SlabType cur = hitState.getValue(BlockStateProperties.SLAB_TYPE);
            if ((cur == SlabType.BOTTOM && face == Direction.UP) || (cur == SlabType.TOP && face == Direction.DOWN)) {
                var map = new HashMap<BlockPos, BlockState>();
                for (Placed p : old.blocks) map.put(p.key(), p.state);
                map.put(hitKey, hitState.setValue(BlockStateProperties.SLAB_TYPE, SlabType.DOUBLE));
                Data next = new Data(
                        old.anchored,
                        old.owner.isPresent() ? old.owner : Optional.of(player.getUUID()),
                        toList(map),
                        old.chests);
                m.setAttached(FORTRESS, next);
                broadcast(level, m, next);
                if (!player.isCreative()) stack.shrink(1);
                Vec3 w = localToWorld(m, lx, FLOOR_Y + ly + .5, lz + Z_CENTER);
                var snd = hitState.getSoundType();
                level.playSound(null, w.x, w.y, w.z, snd.getPlaceSound(), SoundSource.BLOCKS, 1f, snd.getPitch() * .8f);
                return;
            }
        }
        int px = lx + face.getStepX();
        int py = ly + face.getStepY();
        int pz = lz - face.getStepZ();
        BlockState toPlace = orientedState(block, player, m, face);
        // Prevent placing a solid block directly inside the player's own body.
        if (isSolidCollision(toPlace)) {
            Vec3 w = localToWorld(m, px, FLOOR_Y + py + .5, pz + Z_CENTER);
            AABB cellWorld = new AABB(w.x - .45, w.y - .45, w.z - .45, w.x + .45, w.y + .45, w.z + .45);
            if (cellWorld.intersects(player.getBoundingBox())) return;
        }
        if (placeBlock(level, m, player, px, py, pz, toPlace) && !player.isCreative()) {
            stack.shrink(1);
        }
    }

    private static BlockState orientedState(Block block, ServerPlayer player, TempleMammoth m, Direction face) {
        BlockState state = block.defaultBlockState();
        float relYaw = Mth.wrapDegrees(player.getYRot() - m.getYRot());
        Direction dir = Direction.fromYRot(relYaw);
        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            boolean facePlayer = !(block instanceof StairBlock
                    || block instanceof DoorBlock
                    || block instanceof TrapDoorBlock
                    || block instanceof FenceGateBlock
                    || block instanceof BedBlock);
            state = state.setValue(BlockStateProperties.HORIZONTAL_FACING, facePlayer ? dir.getOpposite() : dir);
        } else if (state.hasProperty(BlockStateProperties.FACING)) {
            Direction d =
                    player.getXRot() > 60 ? Direction.UP : player.getXRot() < -60 ? Direction.DOWN : dir.getOpposite();
            state = state.setValue(BlockStateProperties.FACING, d);
        }
        if (state.hasProperty(BlockStateProperties.AXIS)) {
            state = state.setValue(BlockStateProperties.AXIS, face.getAxis());
        }
        if (state.hasProperty(BlockStateProperties.HALF) && face == Direction.DOWN) {
            state = state.setValue(BlockStateProperties.HALF, Half.TOP);
        }
        if (state.hasProperty(BlockStateProperties.SLAB_TYPE) && face == Direction.DOWN) {
            state = state.setValue(BlockStateProperties.SLAB_TYPE, SlabType.TOP);
        }
        if (state.hasProperty(BlockStateProperties.HANGING) && face == Direction.DOWN) {
            state = state.setValue(BlockStateProperties.HANGING, true);
        }
        return state;
    }

    private static void interact(
            ServerLevel level, TempleMammoth m, ServerPlayer player, BlockPos key, BlockState state, Data old) {
        Block b = state.getBlock();
        Vec3 w = localToWorld(m, key.getX(), FLOOR_Y + key.getY() + .5, key.getZ() + Z_CENTER);
        ContainerLevelAccess access = ContainerLevelAccess.create(level, BlockPos.containing(w));
        if (b instanceof CraftingTableBlock) {
            player.openMenu(new SimpleMenuProvider(
                    (id, inv, p) -> new CraftingMenu(id, inv, access) {
                        @Override
                        public boolean stillValid(Player pl) {
                            return m.isAlive() && pl.distanceToSqr(m) < 64 * 64;
                        }
                    },
                    Component.translatable("container.crafting")));
        } else if (b instanceof BarrelBlock || b instanceof ChestBlock) {
            openChest(level, m, player, key, b instanceof BarrelBlock ? "container.barrel" : "container.chest");
        } else if (b instanceof EnderChestBlock) {
            player.openMenu(new SimpleMenuProvider(
                    (id, inv, p) -> ChestMenu.threeRows(id, inv, p.getEnderChestInventory()),
                    Component.translatable("container.enderchest")));
        } else if (b instanceof AnvilBlock) {
            player.openMenu(new SimpleMenuProvider(
                    (id, inv, p) -> new AnvilMenu(id, inv, access) {
                        @Override
                        public boolean stillValid(Player pl) {
                            return m.isAlive() && pl.distanceToSqr(m) < 64 * 64;
                        }
                    },
                    Component.translatable("container.repair")));
        } else if (b instanceof StonecutterBlock) {
            player.openMenu(new SimpleMenuProvider(
                    (id, inv, p) -> new StonecutterMenu(id, inv, access) {
                        @Override
                        public boolean stillValid(Player pl) {
                            return m.isAlive() && pl.distanceToSqr(m) < 64 * 64;
                        }
                    },
                    Component.translatable("container.stonecutter")));
        } else if (b instanceof GrindstoneBlock) {
            player.openMenu(new SimpleMenuProvider(
                    (id, inv, p) -> new GrindstoneMenu(id, inv, access) {
                        @Override
                        public boolean stillValid(Player pl) {
                            return m.isAlive() && pl.distanceToSqr(m) < 64 * 64;
                        }
                    },
                    Component.translatable("container.grindstone_title")));
        } else if (b instanceof LoomBlock) {
            player.openMenu(new SimpleMenuProvider(
                    (id, inv, p) -> new LoomMenu(id, inv, access) {
                        @Override
                        public boolean stillValid(Player pl) {
                            return m.isAlive() && pl.distanceToSqr(m) < 64 * 64;
                        }
                    },
                    Component.translatable("container.loom")));
        } else if (b instanceof CartographyTableBlock) {
            player.openMenu(new SimpleMenuProvider(
                    (id, inv, p) -> new CartographyTableMenu(id, inv, access) {
                        @Override
                        public boolean stillValid(Player pl) {
                            return m.isAlive() && pl.distanceToSqr(m) < 64 * 64;
                        }
                    },
                    Component.translatable("container.cartography_table")));
        } else if (b instanceof SmithingTableBlock) {
            player.openMenu(new SimpleMenuProvider(
                    (id, inv, p) -> new SmithingMenu(id, inv, access) {
                        @Override
                        public boolean stillValid(Player pl) {
                            return m.isAlive() && pl.distanceToSqr(m) < 64 * 64;
                        }
                    },
                    Component.translatable("container.upgrade")));
        } else if (b instanceof DoorBlock || b instanceof TrapDoorBlock || b instanceof FenceGateBlock) {
            boolean open = !state.getValue(BlockStateProperties.OPEN);
            var map = new HashMap<BlockPos, BlockState>();
            for (Placed p : old.blocks) map.put(p.key(), p.state);
            map.put(key, state.setValue(BlockStateProperties.OPEN, open));
            if (b instanceof DoorBlock && state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
                BlockPos other = state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER
                        ? key.above()
                        : key.below();
                BlockState otherState = map.get(other);
                if (otherState != null && otherState.getBlock() == b) {
                    map.put(other, otherState.setValue(BlockStateProperties.OPEN, open));
                }
            }
            Data next = new Data(old.anchored, old.owner, toList(map), old.chests);
            m.setAttached(FORTRESS, next);
            broadcast(level, m, next);
            level.playSound(
                    null,
                    w.x,
                    w.y,
                    w.z,
                    open ? SoundEvents.WOODEN_DOOR_OPEN : SoundEvents.WOODEN_DOOR_CLOSE,
                    SoundSource.BLOCKS,
                    1f,
                    1f);
        } else if (b instanceof BellBlock) {
            level.playSound(null, w.x, w.y, w.z, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 2f, 1f);
            toggleAnchor(level, m, player);
        } else if (b instanceof BedBlock) {
            player.setHealth(player.getMaxHealth());
            player.getFoodData().eat(6, 1f);
            level.playSound(null, w.x, w.y, w.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1f, 1.1f);
            level.sendParticles(ParticleTypes.HEART, true, true, w.x, w.y + 1, w.z, 6, .4, .4, .4, .02);
            if (LightDragons.night(level) && level.getServer() != null) {
                level.getServer()
                        .getCommands()
                        .performPrefixedCommand(
                                level.getServer().createCommandSourceStack().withSuppressedOutput(), "time set 1000");
            }
        }
    }

    private static void openChest(
            ServerLevel level, TempleMammoth m, ServerPlayer player, BlockPos key, String titleKey) {
        SimpleContainer box = new SimpleContainer(27) {
            @Override
            public void setChanged() {
                super.setChanged();
                Data cur = m.getAttachedOrElse(FORTRESS, Data.EMPTY);
                var items = new ArrayList<ItemStack>(27);
                for (int i = 0; i < 27; i++) items.add(getItem(i).copy());
                var chests = new ArrayList<ChestData>();
                for (ChestData c : cur.chests) if (!c.key().equals(key)) chests.add(c);
                chests.add(new ChestData(key.getX(), key.getY(), key.getZ(), List.copyOf(items)));
                m.setAttached(FORTRESS, new Data(cur.anchored, cur.owner, cur.blocks, List.copyOf(chests)));
            }

            @Override
            public boolean stillValid(Player p) {
                return m.isAlive() && p.distanceToSqr(m) < 64 * 64;
            }
        };
        Data cur = m.getAttached(FORTRESS);
        if (cur != null) {
            for (ChestData c : cur.chests) {
                if (c.key().equals(key)) {
                    for (int i = 0; i < Math.min(27, c.items.size()); i++)
                        box.setItem(i, c.items.get(i).copy());
                    break;
                }
            }
        }
        player.openMenu(new SimpleMenuProvider(
                (id, inv, p) -> ChestMenu.threeRows(id, inv, box), Component.translatable(titleKey)));
    }

    /** Drops every built fortress block and stored chest item safely if the Mammoth is slain. */
    static void dropAll(ServerLevel level, TempleMammoth m) {
        Data d = m.getAttached(FORTRESS);
        if (d == null) return;
        for (Placed p : d.blocks) {
            if (p.state.getBlock() instanceof DoorBlock
                    && p.state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                    && p.state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) continue;
            if (p.state.getBlock() instanceof BedBlock
                    && p.state.hasProperty(BlockStateProperties.BED_PART)
                    && p.state.getValue(BlockStateProperties.BED_PART) == BedPart.HEAD) continue;
            Vec3 w = localToWorld(m, p.x, FLOOR_Y + p.y + .5, p.z + Z_CENTER);
            ItemStack drop = new ItemStack(p.state.getBlock().asItem());
            if (!drop.isEmpty()) dropAt(level, w, drop);
        }
        for (ChestData c : d.chests) {
            Vec3 w = localToWorld(m, c.x, FLOOR_Y + c.y + .5, c.z + Z_CENTER);
            for (ItemStack s : c.items) if (!s.isEmpty()) dropAt(level, w, s.copy());
        }
        m.removeAttached(FORTRESS);
    }

    private static void dropAt(ServerLevel level, Vec3 at, ItemStack stack) {
        var item = new ItemEntity(level, at.x, at.y, at.z, stack);
        item.setDeltaMovement(0, .15, 0);
        level.addFreshEntity(item);
    }

    private static List<Placed> toList(Map<BlockPos, BlockState> map) {
        var out = new ArrayList<Placed>(map.size());
        for (var e : map.entrySet()) {
            BlockPos k = e.getKey();
            out.add(new Placed(k.getX(), k.getY(), k.getZ(), e.getValue()));
        }
        return List.copyOf(out);
    }
}
