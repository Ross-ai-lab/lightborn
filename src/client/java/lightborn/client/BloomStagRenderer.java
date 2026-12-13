package lightborn.client;

import lightborn.AncientBoss;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;

/** The Bloom Stag's body, with its blossom hearts and eyes drawn full-bright through the eyes layer. */
public final class BloomStagRenderer extends BossRenderer<AncientBoss, BloomStagModel> {
    private static final Identifier SKIN = MonsterKindRenderers.tex("bloom_stag_materials");
    private static final Identifier GLOW = MonsterKindRenderers.tex("bloom_stag_glow");

    public BloomStagRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new BloomStagModel(ctx.bakeLayer(BloomStagModel.LAYER)), 2.2f);
        addLayer(new EyesLayer<BossRenderState, BloomStagModel>(this) {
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
        // The blossoming antlers spread well above and beside the hitbox.
        return boss.getBoundingBox().inflate(2.5, 3, 2.5);
    }
}
