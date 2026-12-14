package lightborn.client;

import com.mojang.blaze3d.vertex.PoseStack;
import lightborn.StarWhale;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;

/**
 * The Star Whale, Lightborn's second world boss: its model drawn four times over (about 56 blocks long and 48 wide),
 * with its constellation star-veins, sanctuary beacon, golden lanterns and eyes full-bright through the eyes layer, so
 * at night it reads as a drifting celestial temple of light across the sky.
 */
public final class StarWhaleRenderer extends BossRenderer<StarWhale, StarWhaleModel> {
    private static final Identifier SKIN = MonsterKindRenderers.tex("star_whale_materials");
    private static final Identifier GLOW = MonsterKindRenderers.tex("star_whale_glow");

    public StarWhaleRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new StarWhaleModel(ctx.bakeLayer(StarWhaleModel.LAYER)), 11f);
        addLayer(new EyesLayer<BossRenderState, StarWhaleModel>(this) {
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
    protected void scale(BossRenderState state, PoseStack pose) {
        super.scale(state, pose);
        pose.scale(StarWhaleModel.K, StarWhaleModel.K, StarWhaleModel.K);
    }

    @Override
    protected float lean() {
        // Fifty-six blocks of whale don't lunge-tilt; the tail and fins drive its strike instead.
        return 0;
    }

    @Override
    protected float strikeTicks() {
        return 30;
    }

    @Override
    protected AABB getBoundingBoxForCulling(StarWhale whale, float partial) {
        // Its pectoral fins span 26 blocks each side, tail reaches 34 back and spire 48 up.
        return whale.getBoundingBox().inflate(24, 0, 26).expandTowards(0, 18, 0);
    }
}
