package lightborn.client;

import lightborn.AncientBoss;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;

/** The Foxfire's body, with its tail flames, markings and eyes drawn full-bright through the eyes layer. */
public final class FoxfireRenderer extends BossRenderer<AncientBoss, FoxfireModel> {
    private static final Identifier SKIN = MonsterKindRenderers.tex("foxfire_materials");
    private static final Identifier GLOW = MonsterKindRenderers.tex("foxfire_glow");

    public FoxfireRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new FoxfireModel(ctx.bakeLayer(FoxfireModel.LAYER)), 1.8f);
        addLayer(new EyesLayer<BossRenderState, FoxfireModel>(this) {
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
        // The fanned tails reach well past the hitbox.
        return boss.getBoundingBox().inflate(2.5, 2, 2.5);
    }
}
