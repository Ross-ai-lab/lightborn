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

/** The Lightkeeper's body, with its lens and lit panes drawn full-bright through the eyes layer. */
public final class LightkeeperRenderer extends MobRenderer<AncientBoss, LivingEntityRenderState, LightkeeperModel> {
    private static final Identifier SKIN = MonsterKindRenderers.tex("lightkeeper_materials");
    private static final Identifier GLOW = MonsterKindRenderers.tex("lightkeeper_glow");

    public LightkeeperRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new LightkeeperModel(ctx.bakeLayer(LightkeeperModel.LAYER)), 2.4f);
        addLayer(new EyesLayer<LivingEntityRenderState, LightkeeperModel>(this) {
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
        // The gallery and the hanging arms reach past the hitbox.
        return boss.getBoundingBox().inflate(2, 1.5, 2);
    }
}
