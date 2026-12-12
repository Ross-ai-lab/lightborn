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

/** The Moth Queen's body, with her wing eye-spots and eyes drawn full-bright through the eyes layer. */
public final class MothQueenRenderer extends MobRenderer<AncientBoss, LivingEntityRenderState, MothQueenModel> {
    private static final Identifier SKIN = MonsterKindRenderers.tex("moth_queen_materials");
    private static final Identifier GLOW = MonsterKindRenderers.tex("moth_queen_glow");

    public MothQueenRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new MothQueenModel(ctx.bakeLayer(MothQueenModel.LAYER)), 2f);
        addLayer(new EyesLayer<LivingEntityRenderState, MothQueenModel>(this) {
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
        return SKIN;
    }

    @Override
    protected AABB getBoundingBoxForCulling(AncientBoss boss, float partial) {
        // Her raised wings spread well past the hitbox.
        return boss.getBoundingBox().inflate(3, 2, 3);
    }
}
