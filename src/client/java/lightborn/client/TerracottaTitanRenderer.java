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

/** The Terracotta Titan's body, with its gold veins and eyes drawn full-bright through the eyes layer. */
public final class TerracottaTitanRenderer
        extends MobRenderer<AncientBoss, LivingEntityRenderState, TerracottaTitanModel> {
    private static final Identifier SKIN = MonsterKindRenderers.tex("terracotta_titan_materials");
    private static final Identifier GLOW = MonsterKindRenderers.tex("terracotta_titan_glow");

    public TerracottaTitanRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new TerracottaTitanModel(ctx.bakeLayer(TerracottaTitanModel.LAYER)), 2.2f);
        addLayer(new EyesLayer<LivingEntityRenderState, TerracottaTitanModel>(this) {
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
        // The shoulders and the orbiting slabs reach past the hitbox.
        return boss.getBoundingBox().inflate(2.5, 1.5, 2.5);
    }
}
