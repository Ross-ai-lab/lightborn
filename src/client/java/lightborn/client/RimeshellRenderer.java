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

/** Rimeshell's body, with its shrine crystal, frost runes and eyes drawn full-bright through the eyes layer. */
public final class RimeshellRenderer extends MobRenderer<AncientBoss, LivingEntityRenderState, RimeshellModel> {
    private static final Identifier MATERIALS = MonsterKindRenderers.tex("rimeshell_materials");
    private static final Identifier GLOW = MonsterKindRenderers.tex("rimeshell_glow");

    public RimeshellRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new RimeshellModel(ctx.bakeLayer(RimeshellModel.LAYER)), 3.2f);
        addLayer(new EyesLayer<LivingEntityRenderState, RimeshellModel>(this) {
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
        return MATERIALS;
    }

    @Override
    protected AABB getBoundingBoxForCulling(AncientBoss boss, float partial) {
        // The summit crags and shrine stand above the hitbox.
        return boss.getBoundingBox().inflate(1.2, 2.2, 1.2);
    }
}
