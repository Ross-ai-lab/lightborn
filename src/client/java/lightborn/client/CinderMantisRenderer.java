package lightborn.client;

import lightborn.AncientBoss;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;

/** The Cinder Mantis renderer with full-bright magma seams, amber scythe edges and compound eyes. */
public final class CinderMantisRenderer extends BossRenderer<AncientBoss, CinderMantisModel> {
    private static final Identifier SKIN = MonsterKindRenderers.tex("cinder_mantis_materials");
    private static final Identifier GLOW = MonsterKindRenderers.tex("cinder_mantis_glow");

    public CinderMantisRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new CinderMantisModel(ctx.bakeLayer(CinderMantisModel.LAYER)), 2.0f);
        addLayer(new EyesLayer<BossRenderState, CinderMantisModel>(this) {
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
        return boss.getBoundingBox().inflate(3.0, 1.5, 3.0);
    }
}
