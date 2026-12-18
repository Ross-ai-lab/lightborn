package lightborn.client;

import lightborn.AncientBoss;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;

/** The Stained Seraph renderer: alabaster marble with full-bright jewel stained-glass wings and glowing face slit. */
public final class StainedSeraphRenderer extends BossRenderer<AncientBoss, StainedSeraphModel> {
    private static final Identifier SKIN = MonsterKindRenderers.tex("stained_seraph_materials");
    private static final Identifier GLOW = MonsterKindRenderers.tex("stained_seraph_glow");

    public StainedSeraphRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new StainedSeraphModel(ctx.bakeLayer(StainedSeraphModel.LAYER)), 2.2f);
        addLayer(new EyesLayer<BossRenderState, StainedSeraphModel>(this) {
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
    protected AABB getBoundingBoxForCulling(AncientBoss boss, float partial) {
        return boss.getBoundingBox().inflate(3.5, 2.0, 3.5);
    }
}
