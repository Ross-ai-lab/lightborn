package lightborn.client;

import lightborn.AncientBoss;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;

/** The Skyray's body, with its cloud spots, eyes and tail barb drawn full-bright through the eyes layer. */
public final class SkyrayRenderer extends MobRenderer<AncientBoss, LivingEntityRenderState, SkyrayModel> {
    private static final Identifier SKIN = MonsterKindRenderers.tex("skyray_materials");
    private static final Identifier GLOW = MonsterKindRenderers.tex("skyray_glow");

    public SkyrayRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new SkyrayModel(ctx.bakeLayer(SkyrayModel.LAYER)), 3f);
        addLayer(new EyesLayer<LivingEntityRenderState, SkyrayModel>(this) {
            @Override
            public RenderType renderType() {
                return RenderTypes.eyes(GLOW);
            }
        });
    }

    @Override
    public LivingEntityRenderState createRenderState() {
        return new LivingEntityRenderState();
    }

    @Override
    public Identifier getTextureLocation(LivingEntityRenderState state) {
        return SKIN;
    }

    @Override
    protected AABB getBoundingBoxForCulling(AncientBoss boss, float partial) {
        // The wings and the whip tail reach far past the hitbox.
        return boss.getBoundingBox().inflate(5, 1.5, 5);
    }
}
