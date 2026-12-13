package lightborn.client;

import lightborn.AncientBoss;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;

/** The Tidebell's body, with its heart, eye-spots, ruffles and bell veins drawn full-bright through the eyes layer. */
public final class TidebellRenderer extends BossRenderer<AncientBoss, TidebellModel> {
    private static final Identifier SKIN = MonsterKindRenderers.tex("tidebell_materials");
    private static final Identifier GLOW = MonsterKindRenderers.tex("tidebell_glow");

    public TidebellRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new TidebellModel(ctx.bakeLayer(TidebellModel.LAYER)), 2.6f);
        addLayer(new EyesLayer<BossRenderState, TidebellModel>(this) {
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
        // The splayed legs and the wide bell reach past the hitbox.
        return boss.getBoundingBox().inflate(1.5, 1, 1.5);
    }
}
