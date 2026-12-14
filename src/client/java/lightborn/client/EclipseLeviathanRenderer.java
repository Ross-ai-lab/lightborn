package lightborn.client;

import com.mojang.blaze3d.vertex.PoseStack;
import lightborn.EclipseLeviathan;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;

/**
 * Renders the Eclipse Leviathan's ground Solar Nexus, Solar Anchor pylons and descending crowned serpent head. The
 * colossal ~400-block sky serpent and shattered Black Sun overhead are drawn by {@link EclipseLeviathanSkyView}.
 */
public final class EclipseLeviathanRenderer extends BossRenderer<EclipseLeviathan, EclipseLeviathanModel> {
    private static final Identifier SKIN = MonsterKindRenderers.tex("eclipse_leviathan_materials");
    private static final Identifier GLOW = MonsterKindRenderers.tex("eclipse_leviathan_glow");

    public EclipseLeviathanRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new EclipseLeviathanModel(ctx.bakeLayer(EclipseLeviathanModel.LAYER)), 12f);
        addLayer(new EyesLayer<BossRenderState, EclipseLeviathanModel>(this) {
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
        pose.scale(
                EclipseLeviathanModel.SCALE_RENDER,
                EclipseLeviathanModel.SCALE_RENDER,
                EclipseLeviathanModel.SCALE_RENDER);
    }

    @Override
    protected float lean() {
        return 0;
    }

    @Override
    protected float strikeTicks() {
        return 30;
    }

    @Override
    protected AABB getBoundingBoxForCulling(EclipseLeviathan lev, float partial) {
        return lev.getBoundingBox().inflate(36, 0, 36).expandTowards(0, 36, 0);
    }
}
