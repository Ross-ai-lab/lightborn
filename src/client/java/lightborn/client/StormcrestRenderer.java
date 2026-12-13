package lightborn.client;

import lightborn.AncientBoss;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;

/** The Stormcrest Roc's body, with its lightning streaks and eyes drawn full-bright through the eyes layer. */
public final class StormcrestRenderer extends BossRenderer<AncientBoss, StormcrestModel> {
    private static final Identifier SKIN = MonsterKindRenderers.tex("stormcrest_roc_materials");
    private static final Identifier GLOW = MonsterKindRenderers.tex("stormcrest_roc_glow");

    public StormcrestRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new StormcrestModel(ctx.bakeLayer(StormcrestModel.LAYER)), 2f);
        addLayer(new EyesLayer<BossRenderState, StormcrestModel>(this) {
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
        // The tail fan and the long beak reach past the hitbox.
        return boss.getBoundingBox().inflate(2, 1.5, 2);
    }
}
