package lightborn.client;

import com.mojang.blaze3d.vertex.PoseStack;
import lightborn.ForgeColossus;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;

/** The Forge Colossus renderer: scaled 4× (~58 blocks tall) with glowing furnace grate, crucible, eyes and stacks. */
public final class ForgeColossusRenderer extends BossRenderer<ForgeColossus, ForgeColossusModel> {
    private static final Identifier SKIN = MonsterKindRenderers.tex("forge_colossus_materials");
    private static final Identifier GLOW = MonsterKindRenderers.tex("forge_colossus_glow");

    public ForgeColossusRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new ForgeColossusModel(ctx.bakeLayer(ForgeColossusModel.LAYER)), 11f);
        addLayer(new EyesLayer<BossRenderState, ForgeColossusModel>(this) {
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
        pose.scale(ForgeColossusModel.K, ForgeColossusModel.K, ForgeColossusModel.K);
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
    protected AABB getBoundingBoxForCulling(ForgeColossus boss, float partial) {
        return boss.getBoundingBox().inflate(24, 0, 26).expandTowards(0, 24, 0);
    }
}
