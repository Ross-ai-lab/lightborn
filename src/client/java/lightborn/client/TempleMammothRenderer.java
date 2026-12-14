package lightborn.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import lightborn.MammothFortress;
import lightborn.TempleMammoth;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The Temple Mammoth, Lightborn's third world boss: 50-block sandstone-and-ivory mammoth carrying a lit golden desert
 * temple, full-bright corner braziers and sun-obelisk runes, plus any player-built Living Fortress blocks
 * ({@link MammothFortress}) rendered in smooth lockstep with its stride and turn.
 */
public final class TempleMammothRenderer extends BossRenderer<TempleMammoth, TempleMammothModel> {
    private static final Identifier SKIN = MonsterKindRenderers.tex("temple_mammoth_materials");
    private static final Identifier GLOW = MonsterKindRenderers.tex("temple_mammoth_glow");

    public record FortressBlock(
            int lx, int ly, int lz, MovingBlockRenderState primary, MovingBlockRenderState extra, float scale) {}

    public TempleMammothRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new TempleMammothModel(ctx.bakeLayer(TempleMammothModel.LAYER)), 12f);
        addLayer(new EyesLayer<BossRenderState, TempleMammothModel>(this) {
            @Override
            public RenderType renderType() {
                return RenderTypes.eyes(GLOW);
            }
        });
    }

    @Override
    public BossRenderState createRenderState() {
        return new BossRenderState();
    }

    @Override
    public Identifier getTextureLocation(BossRenderState state) {
        return SKIN;
    }

    @Override
    public void extractRenderState(TempleMammoth boss, BossRenderState state, float partial) {
        super.extractRenderState(boss, state, partial);
        var placed = MammothFortress.blocksOf(boss);
        if (placed.isEmpty() || !(boss.level() instanceof ClientLevel cl)) {
            state.fortress = List.of();
            return;
        }
        var out = new ArrayList<FortressBlock>(placed.size());
        for (MammothFortress.Placed p : placed) {
            Vec3 w = MammothFortress.localToWorld(
                    boss, p.x(), MammothFortress.FLOOR_Y + p.y() + .5, p.z() + MammothFortress.Z_CENTER);
            BlockPos worldPos = BlockPos.containing(w);
            BlockState bs = p.state();
            if (bs.getRenderShape() == RenderShape.MODEL) {
                out.add(new FortressBlock(p.x(), p.y(), p.z(), movingState(cl, worldPos, bs), null, 1f));
            } else if (bs.getBlock() instanceof BedBlock bed) {
                boolean head = bs.hasProperty(BlockStateProperties.BED_PART)
                        && bs.getValue(BlockStateProperties.BED_PART) == BedPart.HEAD;
                BlockState top = woolFor(head ? DyeColor.WHITE : bed.getColor());
                out.add(new FortressBlock(
                        p.x(),
                        p.y(),
                        p.z(),
                        movingState(cl, worldPos, Blocks.OAK_SLAB.defaultBlockState()),
                        movingState(cl, worldPos, top),
                        1f));
            } else if (bs.getBlock() instanceof ChestBlock) {
                out.add(new FortressBlock(
                        p.x(),
                        p.y(),
                        p.z(),
                        movingState(cl, worldPos, Blocks.BARREL.defaultBlockState()),
                        null,
                        .875f));
            } else if (bs.getBlock() instanceof EnderChestBlock) {
                out.add(new FortressBlock(
                        p.x(),
                        p.y(),
                        p.z(),
                        movingState(cl, worldPos, Blocks.CRYING_OBSIDIAN.defaultBlockState()),
                        null,
                        .875f));
            }
        }
        state.fortress = out;
    }

    private static MovingBlockRenderState movingState(ClientLevel level, BlockPos pos, BlockState blockState) {
        var m = new MovingBlockRenderState();
        m.randomSeedPos = pos;
        m.blockPos = pos;
        m.blockState = blockState;
        m.biome = level.getBiome(pos);
        m.cardinalLighting = level.cardinalLighting();
        m.lightEngine = level.getLightEngine();
        return m;
    }

    private static BlockState woolFor(DyeColor color) {
        var b = BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(color.getName() + "_wool"));
        return b == Blocks.AIR ? Blocks.OAK_PLANKS.defaultBlockState() : b.defaultBlockState();
    }

    @Override
    public void submit(BossRenderState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState cam) {
        super.submit(state, pose, collector, cam);
        if (state.fortress.isEmpty()) return;
        pose.pushPose();
        pose.rotateDegrees(Axis.YP, -state.bodyRot);
        for (FortressBlock b : state.fortress) {
            pose.pushPose();
            double bx = b.lx() - .5;
            double by = MammothFortress.FLOOR_Y + b.ly();
            double bz = -(b.lz() + MammothFortress.Z_CENTER) - .5;
            pose.translate(bx, by, bz);
            if (b.scale() < 1f) {
                float off = (1f - b.scale()) * .5f;
                pose.translate(off, 0, off);
                pose.scale(b.scale(), b.scale(), b.scale());
            }
            collector.submitMovingBlock(pose, b.primary(), state.outlineColor);
            if (b.extra() != null) {
                pose.translate(0, .44, 0);
                pose.scale(1f, .16f, 1f);
                collector.submitMovingBlock(pose, b.extra(), state.outlineColor);
            }
            pose.popPose();
        }
        pose.popPose();
    }

    @Override
    protected void scale(BossRenderState state, PoseStack pose) {
        super.scale(state, pose);
        pose.scale(TempleMammothModel.K, TempleMammothModel.K, TempleMammothModel.K);
    }

    @Override
    protected float lean() {
        return 0;
    }

    @Override
    protected float strikeTicks() {
        return 30;
    }

    @Override
    protected AABB getBoundingBoxForCulling(TempleMammoth m, float partial) {
        return m.getBoundingBox().inflate(24, 0, 28).expandTowards(0, 34, 0);
    }
}
