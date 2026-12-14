package lightborn.client;

import com.mojang.blaze3d.vertex.PoseStack;
import lightborn.ElderWorldTree;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;

/**
 * The Elder World-Tree, Lightborn's physical Cosmic tier boss: scaled 8x (about 128 blocks tall and 108 blocks wide),
 * with its golden hollow heart, sap veins, eyes and glowing World-Blossoms full-bright through the eyes layer.
 */
public final class ElderWorldTreeRenderer extends BossRenderer<ElderWorldTree, ElderWorldTreeModel> {
    private static final Identifier SKIN = MonsterKindRenderers.tex("elder_world_tree_materials");
    private static final Identifier GLOW = MonsterKindRenderers.tex("elder_world_tree_glow");

    public ElderWorldTreeRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new ElderWorldTreeModel(ctx.bakeLayer(ElderWorldTreeModel.LAYER)), 18f);
        addLayer(new EyesLayer<BossRenderState, ElderWorldTreeModel>(this) {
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
    protected void scale(BossRenderState state, PoseStack pose) {
        super.scale(state, pose);
        pose.scale(ElderWorldTreeModel.SCALE, ElderWorldTreeModel.SCALE, ElderWorldTreeModel.SCALE);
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
    protected AABB getBoundingBoxForCulling(ElderWorldTree tree, float partial) {
        // Its canopy spreads 56 blocks each side and rises 128 blocks up.
        return tree.getBoundingBox().inflate(44, 0, 44).expandTowards(0, 80, 0);
    }
}
