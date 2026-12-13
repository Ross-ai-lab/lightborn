package lightborn.client;

import com.mojang.blaze3d.vertex.PoseStack;
import lightborn.CastleCrab;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;

/**
 * The Castle Crab, the world boss: its model drawn four times over (about 55 blocks tall), with the castle's windows
 * and its eyes full-bright through the eyes layer, so at night it shows as a lit castle walking on a darkness.
 */
public final class CastleCrabRenderer extends BossRenderer<CastleCrab, CastleCrabModel> {
    private static final Identifier SKIN = MonsterKindRenderers.tex("castle_crab_materials");
    private static final Identifier GLOW = MonsterKindRenderers.tex("castle_crab_glow");

    public CastleCrabRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new CastleCrabModel(ctx.bakeLayer(CastleCrabModel.LAYER)), 12f);
        addLayer(new EyesLayer<BossRenderState, CastleCrabModel>(this) {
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
        pose.scale(CastleCrabModel.K, CastleCrabModel.K, CastleCrabModel.K);
    }

    @Override
    protected float lean() {
        // Fifty blocks of body don't tilt; the great claw strikes instead.
        return 0;
    }

    @Override
    protected float strikeTicks() {
        return 30;
    }

    @Override
    protected AABB getBoundingBoxForCulling(CastleCrab crab, float partial) {
        // Its legs reach 30 blocks out from its middle and its flag 56 blocks up (its hitbox stops at 40).
        return crab.getBoundingBox().inflate(14, 0, 14).expandTowards(0, 16, 0);
    }
}
