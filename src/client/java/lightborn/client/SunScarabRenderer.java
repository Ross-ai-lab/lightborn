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

/** The Sun Scarab's body, with its sun disc, rays, glyphs and eyes drawn full-bright through the eyes layer. */
public final class SunScarabRenderer extends MobRenderer<AncientBoss, LivingEntityRenderState, SunScarabModel> {
    private static final Identifier SKIN = MonsterKindRenderers.tex("sun_scarab_materials");
    private static final Identifier GLOW = MonsterKindRenderers.tex("sun_scarab_glow");

    public SunScarabRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new SunScarabModel(ctx.bakeLayer(SunScarabModel.LAYER)), 2.2f);
        addLayer(new EyesLayer<LivingEntityRenderState, SunScarabModel>(this) {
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
        // The splayed legs and the sun disc reach past the hitbox.
        return boss.getBoundingBox().inflate(2, 1.5, 2);
    }
}
