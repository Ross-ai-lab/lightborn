package lightborn.client;

import com.mojang.blaze3d.vertex.PoseStack;
import lightborn.CoralNautilus;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;

/** The Coral Nautilus renderer: scaled 4× (~54 blocks) with glowing corals, bio-veins, pearl core and eyes. */
public final class CoralNautilusRenderer extends BossRenderer<CoralNautilus, CoralNautilusModel> {
    private static final Identifier SKIN = MonsterKindRenderers.tex("coral_nautilus_materials");
    private static final Identifier GLOW = MonsterKindRenderers.tex("coral_nautilus_glow");

    public CoralNautilusRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new CoralNautilusModel(ctx.bakeLayer(CoralNautilusModel.LAYER)), 11f);
        addLayer(new EyesLayer<BossRenderState, CoralNautilusModel>(this) {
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
        pose.scale(CoralNautilusModel.K, CoralNautilusModel.K, CoralNautilusModel.K);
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
    protected AABB getBoundingBoxForCulling(CoralNautilus boss, float partial) {
        return boss.getBoundingBox().inflate(24, 0, 28).expandTowards(0, 22, 0);
    }
}
