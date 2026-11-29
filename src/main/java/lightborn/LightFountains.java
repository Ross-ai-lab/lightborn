package lightborn;

import com.mojang.serialization.Codec;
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
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Rare surface shrines, seeded per region and eligible to appear in existing worlds. */
final class LightFountains {
    private LightFountains() {}

    private static final int REGION = 48;
    private static final long REGION_SALT = 0x6cf12a9bc85e99a3L;
    private static final AttachmentType<Boolean> SURVEYED =
            AttachmentRegistry.create(ModData.id("light_fountain_surveyed"), builder -> builder.persistent(Codec.BOOL));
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
            if (level.dimension() != Level.OVERWORLD || chunk.hasAttached(SURVEYED)) return;
            var pos = chunk.getPos();
            int x = pos.getMinBlockX(), z = pos.getMinBlockZ();
            if (!candidate(level.getSeed(), x >> 4, z >> 4)) return;
            // Neighbouring blocks and ward records are ready once the chunk enters the normal level tick.
            Scheduler.later(5, () -> {
                if (!level.hasChunkAt(new BlockPos(x, level.getMinY(), z)) || chunk.hasAttached(SURVEYED)) return;
                survey(level, x, z);
                chunk.setAttached(SURVEYED, true);
            });
        });
    }

    static boolean candidate(long seed, int x, int z) {
        int rx = Math.floorDiv(x, REGION), rz = Math.floorDiv(z, REGION);
        var random = RandomSource.create(seed ^ REGION_SALT ^ (341873128712L * rx) ^ (132897987541L * rz));
        return random.nextInt(3) != 0
                && Math.floorMod(x, REGION) == random.nextInt(REGION)
                && Math.floorMod(z, REGION) == random.nextInt(REGION);
    }

    private static void survey(ServerLevel level, int x, int z) {
        var dark = DarkNests.nests(level);
        for (int dx = 4; dx <= 11; dx++) {
            for (int dz = 4; dz <= 11; dz++) {
                var pos = level.getHeightmapPos(
                        Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x + dx, 0, z + dz));
                if (LightWards.covers(level, pos)
                        || dark.stream().anyMatch(nest -> nest.core().distSqr(pos) < 64 * 64)) continue;
                if (place(level, pos)) return;
            }
        }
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
