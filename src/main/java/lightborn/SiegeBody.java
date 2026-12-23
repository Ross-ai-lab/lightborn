package lightborn;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The unseen body of a wall in the Crystal Castle: a block and a half high like a fence, so nobody jumps it and a player
 * shoots straight over it. Tagged a wall, so monsters look for a way round.
 */
final class SiegeBody extends Block {
    static Block BLOCK;
    private static final VoxelShape HIGH = Shapes.box(0, 0, 0, 1, 1.5, 1);

    private SiegeBody(Properties props) {
        super(props);
    }

    static void init() {
        var key = ResourceKey.create(Registries.BLOCK, ModItems.id("castle_body"));
        BLOCK = Registry.register(
                BuiltInRegistries.BLOCK,
                key,
                new SiegeBody(BlockBehaviour.Properties.of()
                        .setId(key)
                        .strength(-1, 3_600_000)
                        .noLootTable()
                        .noOcclusion()));
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState s, BlockGetter level, BlockPos at, CollisionContext ctx) {
        return HIGH;
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos at, CollisionContext ctx) {
        return Shapes.empty();
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState s) {
        return true;
    }

    @Override
    protected float getShadeBrightness(BlockState s, BlockGetter level, BlockPos at) {
        return 1;
    }

    @Override
    protected RenderShape getRenderShape(BlockState s) {
        return RenderShape.INVISIBLE;
    }
}
