package lightborn;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Prediction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** One daily Light Fountain per Overworld, including existing saves. */
final class LightFountains {
    private LightFountains() {}

    private static final AttachmentType<Boolean> SURVEYED =
            AttachmentRegistry.create(ModData.id("light_fountain_surveyed"), builder -> builder.persistent(Codec.BOOL));
    private static final AttachmentType<Daily> DAILY =
            AttachmentRegistry.create(ModData.id("daily_light_fountain"), builder -> builder.persistent(Daily.CODEC));

    private record Daily(long day, BlockPos core) {
        static final Codec<Daily> CODEC = RecordCodecBuilder.create(i -> i.group(
                        Codec.LONG.fieldOf("day").forGetter(Daily::day),
                        BlockPos.CODEC.fieldOf("core").forGetter(Daily::core))
                .apply(i, Daily::new));
    }

    static final BooleanProperty SPENT = BooleanProperty.create("spent");
    static Block CORE;

    static void init() {
        var key = ResourceKey.create(Registries.BLOCK, ModItems.id("light_fountain"));
        CORE = Registry.register(
                BuiltInRegistries.BLOCK,
                key,
                new Core(BlockBehaviour.Properties.of()
                        .setId(key)
                        .noOcclusion()
                        .strength(-1, 3600000)
                        .pushReaction(net.minecraft.world.level.material.PushReaction.IMMOVEABLE)
                        .lightLevel(state -> state.getValue(SPENT) ? 10 : 15)));
        ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> {
            if (level.dimension() != Level.OVERWORLD || !chunk.hasAttached(SURVEYED)) return;
            Scheduler.later(5, () -> {
                if (level.hasChunk(chunk.getPos().x(), chunk.getPos().z())) reconcile(level, chunk);
            });
        });
    }

    private static void reconcile(ServerLevel level, LevelChunk chunk) {
        var sections = chunk.getSections();
        for (int i = 0; i < sections.length; i++) {
            var section = sections[i];
            if (!section.maybeHas(s -> s.is(CORE) && !s.getValue(SPENT))) continue;
            int base = (chunk.getMinSectionY() + i) << 4;
            for (int x = 0; x < 16; x++)
                for (int z = 0; z < 16; z++)
                    for (int y = 0; y < 16; y++) {
                        var state = section.getBlockState(x, y, z);
                        if (!state.is(CORE) || state.getValue(SPENT)) continue;
                        var core = new BlockPos(
                                chunk.getPos().getMinBlockX() + x,
                                base + y,
                                chunk.getPos().getMinBlockZ() + z);
                        Daily active = level.getAttached(DAILY);
                        // The first old shrine on an upgraded save can count as today's fountain.
                        if (active == null) level.setAttached(DAILY, new Daily(LightShop.day(level), core));
                        else if (!active.core().equals(core)) retire(level, core);
                    }
        }
    }

    static void tick(MinecraftServer server) {
        if (server.getTickCount() % 100 != 0) return;
        var level = server.overworld();
        long day = LightShop.day(level);
        Daily active = level.getAttached(DAILY);
        if (active != null && active.day() >= day) return;
        for (var player : level.players()) {
            if (!player.isAlive() || player.isSpectator()) continue;
            BlockPos core = findSite(level, player.blockPosition(), active);
            if (core == null) continue;
            level.getChunkAt(core).setAttached(SURVEYED, true);
            level.setAttached(DAILY, new Daily(day, core));
            if (active != null) retire(level, active.core());
            player.sendOverlayMessage(
                    Component.literal("A Light Fountain has risen nearby.").withStyle(ChatFormatting.GOLD));
            return;
        }
    }

    private static BlockPos findSite(ServerLevel level, BlockPos center, Daily previous) {
        BlockPos fallback = null;
        double start = level.getRandom().nextDouble() * Math.TAU;
        for (int radius : new int[] {48, 72, 96, 120, 144, 32}) {
            for (int step = 0; step < 20; step++) {
                double angle = start + step * Math.TAU / 20;
                int x = center.getX() + (int) Math.round(Math.cos(angle) * radius);
                int z = center.getZ() + (int) Math.round(Math.sin(angle) * radius);
                if (!level.hasChunk(x >> 4, z >> 4)) continue;
                var pos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
                if (!level.getWorldBorder().isWithinBounds(pos)
                        || pos.getY() >= level.getMaxY() - 2
                        || LightWards.covers(level, pos)
                        || previous != null && previous.core().distSqr(pos) < 12 * 12
                        || DarkNests.nests(level).stream()
                                .anyMatch(n -> n.core().distSqr(pos) < 24 * 24)) continue;
                if (naturalGround(level, pos)
                        && level.hasChunkAt(pos.offset(-2, 0, -2))
                        && level.hasChunkAt(pos.offset(2, 0, 2))
                        && place(level, pos)) return pos.above();
                if (fallback == null
                        && level.getBlockState(pos).isAir()
                        && level.getBlockState(pos.above()).isAir()
                        && (naturalGround(level, pos)
                                || !level.getFluidState(pos.below()).isEmpty())) fallback = pos;
            }
        }
        if (fallback == null) return null;
        // Uneven land and open water still get a compact shrine. Only the two clear cells are touched.
        level.setBlockAndUpdate(fallback, Blocks.CHISELED_QUARTZ_BLOCK.defaultBlockState());
        return level.setBlockAndUpdate(fallback.above(), CORE.defaultBlockState()) ? fallback.above() : null;
    }

    private static void retire(ServerLevel level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) return;
        BlockState state = level.getBlockState(pos);
        if (state.is(CORE) && !state.getValue(SPENT)) level.setBlockAndUpdate(pos, state.setValue(SPENT, true));
    }

    static boolean place(ServerLevel level, BlockPos pos) {
        for (var feet : BlockPos.betweenClosed(pos.offset(-2, 0, -2), pos.offset(2, 0, 2))) {
            if (!naturalGround(level, feet)
                    || !level.getBlockState(feet.above()).isAir()
                    || !level.getBlockState(feet.above(2)).isAir()) return false;
        }
        for (var direction : Direction.Plane.HORIZONTAL) {
            level.setBlockAndUpdate(pos.relative(direction), Blocks.PRISMARINE_BRICKS.defaultBlockState());
            level.setBlockAndUpdate(pos.relative(direction, 2), Blocks.SEA_LANTERN.defaultBlockState());
        }
        for (int dx : new int[] {-1, 1})
            for (int dz : new int[] {-1, 1})
                level.setBlockAndUpdate(pos.offset(dx, 0, dz), Blocks.CHISELED_QUARTZ_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(pos, Blocks.CHISELED_QUARTZ_BLOCK.defaultBlockState());
        return level.setBlockAndUpdate(pos.above(), CORE.defaultBlockState());
    }

    private static boolean naturalGround(ServerLevel level, BlockPos feet) {
        if (!DarkNests.dryGround(level, feet)) return false;
        var base = level.getBlockState(feet.below());
        return base.is(BlockTags.DIRT)
                || base.is(Blocks.GRASS_BLOCK)
                || base.is(Blocks.PODZOL)
                || base.is(Blocks.MYCELIUM)
                || base.is(BlockTags.SAND)
                || base.is(BlockTags.BASE_STONE_OVERWORLD)
                || base.is(Blocks.GRAVEL)
                || base.is(Blocks.SNOW_BLOCK);
    }

    static boolean claim(ServerPlayer player, BlockPos pos) {
        var level = player.level();
        var state = level.getBlockState(pos);
        if (!state.is(CORE) || state.getValue(SPENT)) return false;
        Daily active = level.getAttached(DAILY);
        if (active != null && !active.core().equals(pos)) {
            retire(level, pos);
            return false;
        }
        level.setBlockAndUpdate(pos, state.setValue(SPENT, true));
        int surprise = level.getRandom().nextInt(3);
        int sparks = 8 + level.getRandom().nextInt(9);
        String message = switch (surprise) {
            case 0 -> {
                give(player, new ItemStack(Items.GOLD_INGOT, 3));
                give(player, new ItemStack(Items.AMETHYST_SHARD, 6));
                sparks += 8;
                yield "The fountain opens a cache of gold and amethyst.";
            }
            case 1 -> {
                var trader = EntityTypes.WANDERING_TRADER.create(level, EntitySpawnReason.MOB_SUMMONED);
                if (trader != null) {
                    trader.setDespawnDelay(12000);
                    trader.setCustomName(Component.literal("Pilgrim of the Light"));
                    trader.setPos(pos.getX() + 1.5, pos.getY() + 1, pos.getZ() + .5);
                }
                if (trader != null && level.addFreshEntity(trader))
                    yield "A pilgrim steps out of the light. They have wares to trade.";
                give(player, new ItemStack(Items.GOLD_INGOT, 3));
                yield "The fountain leaves you a pilgrim’s offering.";
            }
            default -> {
                var allay = EntityTypes.ALLAY.create(level, EntitySpawnReason.MOB_SUMMONED);
                if (allay != null) {
                    allay.setCustomName(Component.literal("Fountain Wisp"));
                    allay.setPos(pos.getX() + .5, pos.getY() + 1.5, pos.getZ() + .5);
                    level.addFreshEntity(allay);
                }
                player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 400, 1));
                player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 2400, 1));
                yield "A wisp rises from the fountain and leaves a healing blessing.";
            }
        };
        give(player, new ItemStack(ModItems.SPARK, sparks));
        player.sendSystemMessage(
                Component.literal(message + "  +" + sparks + " Sparks.").withStyle(ChatFormatting.GOLD));
        level.sendParticles(
                ParticleTypes.END_ROD, pos.getX() + .5, pos.getY() + 1.1, pos.getZ() + .5, 45, .65, .5, .65, .14);
        level.sendParticles(
                ParticleTypes.WAX_ON, pos.getX() + .5, pos.getY() + 1.1, pos.getZ() + .5, 28, .9, .5, .9, .09);
        level.playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 1, 1.35f);
        return true;
    }

    private static void give(ServerPlayer player, ItemStack stack) {
        player.getInventory().placeItemBackInInventory(stack, Prediction.SERVER_ONLY);
    }

    private static final class Core extends Block {
        private static final VoxelShape SHAPE = box(1, 0, 1, 15, 15, 15);

        private Core(Properties properties) {
            super(properties);
            registerDefaultState(stateDefinition.any().setValue(SPENT, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(SPENT);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }

        @Override
        protected InteractionResult useWithoutItem(
                BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (player instanceof ServerPlayer server && !claim(server, pos))
                server.sendOverlayMessage(Component.literal("The Light Fountain has given its blessing."));
            return InteractionResult.SUCCESS;
        }

        @Override
        public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
            double angle = random.nextDouble() * Math.PI * 2;
            double x = pos.getX() + .5 + Math.cos(angle) * .33;
            double z = pos.getZ() + .5 + Math.sin(angle) * .33;
            if (!state.getValue(SPENT)) level.addParticle(ParticleTypes.END_ROD, x, pos.getY() + 1, z, 0, .12, 0);
            if (random.nextInt(3) == 0) level.addParticle(ParticleTypes.WAX_ON, x, pos.getY() + .88, z, 0, .04, 0);
        }
    }
}
