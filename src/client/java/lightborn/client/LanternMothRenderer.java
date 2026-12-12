package lightborn.client;

import com.mojang.blaze3d.vertex.PoseStack;
import lightborn.LanternMoth;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

/** The moth's body, with its eye-spots, wing dust and eyes drawn full-bright through the eyes layer. */
public final class LanternMothRenderer extends MobRenderer<LanternMoth, LivingEntityRenderState, LanternMothModel> {
    static final float SCALE = 1.25f;
    private static final Identifier SKIN = MonsterKindRenderers.tex("lantern_moth");
    private static final Identifier GLOW = MonsterKindRenderers.tex("lantern_moth_glow");

    public LanternMothRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new LanternMothModel(ctx.bakeLayer(LanternMothModel.LAYER)), .5f);
        addLayer(new EyesLayer<LivingEntityRenderState, LanternMothModel>(this) {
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
    protected void scale(LivingEntityRenderState state, PoseStack pose) {
        pose.scale(SCALE, SCALE, SCALE);
    }

    @Override
    public Identifier getTextureLocation(LivingEntityRenderState state) {
        return SKIN;
    }
}
