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

/** The Lamplighter's body, with its lantern flames, candles and eyes drawn full-bright through the eyes layer. */
public final class LamplighterRenderer extends MobRenderer<AncientBoss, LivingEntityRenderState, LamplighterModel> {
    private static final Identifier SKIN = MonsterKindRenderers.tex("lamplighter_materials");
    private static final Identifier GLOW = MonsterKindRenderers.tex("lamplighter_glow");

    public LamplighterRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new LamplighterModel(ctx.bakeLayer(LamplighterModel.LAYER)), 1.6f);
        addLayer(new EyesLayer<LivingEntityRenderState, LamplighterModel>(this) {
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
        // The crook and its lantern reach well past the hitbox.
        return boss.getBoundingBox().inflate(2.5, 1, 2.5);
    }
}
