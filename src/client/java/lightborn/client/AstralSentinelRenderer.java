package lightborn.client;

import com.mojang.blaze3d.vertex.PoseStack;
import lightborn.AstralSentinel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;

/** The Astral Sentinel renderer: scaled 8× (~132 blocks tall) with full-bright gyro core, aurora veins and crown. */
public final class AstralSentinelRenderer extends BossRenderer<AstralSentinel, AstralSentinelModel> {
    private static final Identifier SKIN = MonsterKindRenderers.tex("astral_sentinel_materials");
    private static final Identifier GLOW = MonsterKindRenderers.tex("astral_sentinel_glow");

    public AstralSentinelRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new AstralSentinelModel(ctx.bakeLayer(AstralSentinelModel.LAYER)), 18f);
        addLayer(new EyesLayer<BossRenderState, AstralSentinelModel>(this) {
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
        pose.scale(8f, 8f, 8f);
    }

    @Override
    protected float lean() {
        return 0;
    }

    @Override
    protected float strikeTicks() {
        return 34;
    }

    @Override
    protected AABB getBoundingBoxForCulling(AstralSentinel boss, float partial) {
        return boss.getBoundingBox().inflate(54, 0, 48).expandTowards(0, 78, 0);
    }
}
