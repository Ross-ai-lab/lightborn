package lightborn.client;

import lightborn.AncientBoss;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;

public final class AncientBossRenderer extends MobRenderer<AncientBoss, LivingEntityRenderState, AncientBossModel> {
    private static final Identifier MATERIALS = MonsterKindRenderers.tex("ancient_boss_materials");
    private static final Identifier GLOW = MonsterKindRenderers.tex("ancient_boss_glow");

    public AncientBossRenderer(EntityRendererProvider.Context ctx, boolean orrery) {
        super(
                ctx,
                new AncientBossModel(
                        ctx.bakeLayer(orrery ? AncientBossModel.ORRERY : AncientBossModel.MAUSOLEUM), orrery),
                orrery ? 2.25f : 2.7f);
        addLayer(new EyesLayer<LivingEntityRenderState, AncientBossModel>(this) {
            @Override
            public RenderType renderType() {
                return RenderTypes.eyes(GLOW);
            }
        });
    }

    @Override
    public LivingEntityRenderState createRenderState() {
        return new LivingEntityRenderState();
    }

    @Override
    public Identifier getTextureLocation(LivingEntityRenderState state) {
        return MATERIALS;
    }

    @Override
    protected AABB getBoundingBoxForCulling(AncientBoss boss, float partial) {
        return boss.getBoundingBox().inflate(1.1, .7, 1.1);
    }
}
