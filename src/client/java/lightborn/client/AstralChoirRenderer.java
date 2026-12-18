package lightborn.client;

import com.mojang.blaze3d.vertex.PoseStack;
import lightborn.AstralChoir;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;

/** The Astral Choir ground manifestation renderer: scaled 7× (~78 blocks tall) with full-bright prism crystal glow. */
public final class AstralChoirRenderer extends BossRenderer<AstralChoir, AstralChoirModel> {
    private static final Identifier SKIN = MonsterKindRenderers.tex("astral_choir_materials");
    private static final Identifier GLOW = MonsterKindRenderers.tex("astral_choir_glow");

    public AstralChoirRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new AstralChoirModel(ctx.bakeLayer(AstralChoirModel.LAYER)), 16f);
        addLayer(new EyesLayer<BossRenderState, AstralChoirModel>(this) {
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
        pose.scale(7f, 7f, 7f);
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
    protected AABB getBoundingBoxForCulling(AstralChoir boss, float partial) {
        return boss.getBoundingBox().inflate(36, 0, 36).expandTowards(0, 44, 0);
    }
}
