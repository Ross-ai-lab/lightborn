package lightborn.client;

import com.mojang.blaze3d.vertex.PoseStack;
import lightborn.TempleMammoth;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;

/**
 * The Temple Mammoth, Lightborn's third world boss: 50-block sandstone-and-ivory mammoth carrying a lit golden desert
 * temple, with its blazing corner braziers, sun-obelisk runes and eyes full-bright through the eyes layer.
 */
public final class TempleMammothRenderer extends BossRenderer<TempleMammoth, TempleMammothModel> {
    private static final Identifier SKIN = MonsterKindRenderers.tex("temple_mammoth_materials");
    private static final Identifier GLOW = MonsterKindRenderers.tex("temple_mammoth_glow");

    public TempleMammothRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new TempleMammothModel(ctx.bakeLayer(TempleMammothModel.LAYER)), 12f);
        addLayer(new EyesLayer<BossRenderState, TempleMammothModel>(this) {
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
        pose.scale(TempleMammothModel.K, TempleMammothModel.K, TempleMammothModel.K);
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
    protected AABB getBoundingBoxForCulling(TempleMammoth m, float partial) {
        return m.getBoundingBox().inflate(18, 0, 24).expandTowards(0, 18, 0);
    }
}
