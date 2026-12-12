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

/** The Hoarfrost Owl's body, with its eyes and icicle tufts drawn full-bright through the eyes layer. */
public final class HoarfrostOwlRenderer extends MobRenderer<AncientBoss, LivingEntityRenderState, HoarfrostOwlModel> {
    private static final Identifier SKIN = MonsterKindRenderers.tex("hoarfrost_owl_materials");
    private static final Identifier GLOW = MonsterKindRenderers.tex("hoarfrost_owl_glow");

    public HoarfrostOwlRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new HoarfrostOwlModel(ctx.bakeLayer(HoarfrostOwlModel.LAYER)), 2f);
        addLayer(new EyesLayer<LivingEntityRenderState, HoarfrostOwlModel>(this) {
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
        // The wings and the icicle tufts reach past the hitbox.
        return boss.getBoundingBox().inflate(2, 1.5, 2);
    }
}
