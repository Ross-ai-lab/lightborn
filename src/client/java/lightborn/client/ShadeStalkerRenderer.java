package lightborn.client;

import lightborn.ShadeStalker;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

/** The shade's body, cut out through its tatters, with its eyes drawn full-bright through the eyes layer. */
public final class ShadeStalkerRenderer extends MobRenderer<ShadeStalker, LivingEntityRenderState, ShadeStalkerModel> {
    private static final Identifier SKIN = MonsterKindRenderers.tex("shade_stalker");
    private static final Identifier GLOW = MonsterKindRenderers.tex("shade_stalker_glow");

    public ShadeStalkerRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new ShadeStalkerModel(ctx.bakeLayer(ShadeStalkerModel.LAYER)), .45f);
        addLayer(new EyesLayer<LivingEntityRenderState, ShadeStalkerModel>(this) {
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
}
