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

/** The Harvest Wight's body, with its lit pumpkin face, scythe edge and crows' eyes drawn full-bright through the eyes layer. */
public final class HarvestWightRenderer extends MobRenderer<AncientBoss, LivingEntityRenderState, HarvestWightModel> {
    private static final Identifier SKIN = MonsterKindRenderers.tex("harvest_wight_materials");
    private static final Identifier GLOW = MonsterKindRenderers.tex("harvest_wight_glow");

    public HarvestWightRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new HarvestWightModel(ctx.bakeLayer(HarvestWightModel.LAYER)), 2f);
        addLayer(new EyesLayer<LivingEntityRenderState, HarvestWightModel>(this) {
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
        // The hat brim, the outstretched arm and the scythe reach past the hitbox.
        return boss.getBoundingBox().inflate(2.5, 1, 2.5);
    }
}
