package lightborn;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Mounted boss heads: every first kill of a named boss also drops its head on a plaque. Heads are collectible
 * (Lightborn set).
 */
public final class BossHeads {
    private BossHeads() {}

    public static final Map<BossKind, Block> BLOCKS = new EnumMap<>(BossKind.class);

    static String id(BossKind kind) {
        return kind.id + "_head";
    }

    static void init() {
        for (BossKind kind : BossKind.ALL) {
            var block = registerHead(id(kind), kind.world());
            BLOCKS.put(kind, block);
            String lore = "Trophy of " + kind.title + ".";
            ModItems.register(
                    id(kind),
                    p -> new BlockItem(block, p),
                    glint(
                                    new Item.Properties()
                                            .useBlockDescriptionPrefix()
                                            .rarity(Rarity.EPIC)
                                            .fireResistant(),
                                    kind.world())
                            .component(
                                    DataComponents.LORE,
                                    new ItemLore(List.of(Component.literal(lore)
                                            .withStyle(s ->
                                                    s.withItalic(false).withColor(ChatFormatting.LIGHT_PURPLE))))));
        }
    }

    /**
     * World bosses' heads and eggs shine (owner, 2026-12-13: they "should glow and have visual animations" like the
     * staffs and the Spellstone): the item glints, the texture shimmers (tools/make_heads.py, make_textures.py) and a
     * mounted head lights the room, glows full-bright in the dark and sheds motes of light.
     */
    static Item.Properties glint(Item.Properties props, boolean world) {
        return world ? props.component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true) : props;
    }

    private static Block registerHead(String id, boolean world) {
        var key = ResourceKey.create(Registries.BLOCK, ModItems.id(id));
        var props = BlockBehaviour.Properties.of()
                .setId(key)
                .strength(1.2f)
                .sound(SoundType.WOOD)
                .lightLevel(s -> world ? 12 : 0)
                .noOcclusion();
        return Registry.register(BuiltInRegistries.BLOCK, key, new Head(props));
    }

    public static boolean isHead(BlockState state) {
        return state.getBlock() instanceof Head;
    }

    /** First kill only: the head drops beside the trophy, with the same fallback into the inventory. */
    static void dropFirstKillHead(LivingEntity boss, BossKind kind, ServerLevel level, ServerPlayer fallback) {
        var head = new ItemStack(BLOCKS.get(kind).asItem());
        var drop = boss.spawnAtLocation(level, head);
        LootBeams.onDrop(drop, LootRoller.Rarity.LEGENDARY);
        if (drop == null && fallback != null && !fallback.getInventory().add(head))
            fallback.spawnAtLocation(level, head);
    }

    /** A plaque mounted on the wall behind it; the head faces whoever placed it. */
    public static final class Head extends HorizontalDirectionalBlock {
        private static final Map<Direction, VoxelShape> SHAPES = Map.of(
                Direction.NORTH, Shapes.or(Block.box(2, 2, 14, 14, 14, 16), Block.box(4, 4, 6, 12, 12, 14)),
                Direction.SOUTH, Shapes.or(Block.box(2, 2, 0, 14, 14, 2), Block.box(4, 4, 2, 12, 12, 10)),
                Direction.WEST, Shapes.or(Block.box(14, 2, 2, 16, 14, 14), Block.box(6, 4, 4, 14, 12, 12)),
                Direction.EAST, Shapes.or(Block.box(0, 2, 2, 2, 14, 14), Block.box(2, 4, 4, 10, 12, 12)));

        Head(Properties props) {
            super(props);
            registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
            b.add(FACING);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext ctx) {
            // Clicking a wall mounts it there; otherwise it turns to face the player.
            Direction face = ctx.getClickedFace();
            Direction facing = face.getAxis().isHorizontal()
                    ? face
                    : ctx.getHorizontalDirection().getOpposite();
            return defaultBlockState().setValue(FACING, facing);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter l, BlockPos p, CollisionContext c) {
            return SHAPES.get(state.getValue(FACING));
        }

        /** A world boss's head sheds motes of light and now and then a glint (it is the only head that shines). */
        @Override
        public void animateTick(
                BlockState state,
                net.minecraft.world.level.Level level,
                BlockPos pos,
                net.minecraft.util.RandomSource random) {
            if (state.getLightEmission() == 0) return;
            Direction out = state.getValue(FACING);
            double x = pos.getX() + .5 + out.getStepX() * -.1,
                    y = pos.getY() + .5,
                    z = pos.getZ() + .5 + out.getStepZ() * -.1;
            for (int i = 0; i < 2; i++)
                level.addParticle(
                        net.minecraft.core.particles.ParticleTypes.END_ROD,
                        x + (random.nextDouble() - .5) * .7,
                        y + (random.nextDouble() - .5) * .7,
                        z + (random.nextDouble() - .5) * .7,
                        (random.nextDouble() - .5) * .01,
                        .012 + random.nextDouble() * .01,
                        (random.nextDouble() - .5) * .01);
            if (random.nextInt(5) == 0)
                level.addParticle(
                        net.minecraft.core.particles.ParticleTypes.GLOW,
                        x + (random.nextDouble() - .5) * .5,
                        y + (random.nextDouble() - .5) * .5,
                        z + (random.nextDouble() - .5) * .5,
                        0,
                        .02,
                        0);
        }
    }
}
