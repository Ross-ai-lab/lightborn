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

/** The Canopy Serpent's body, with its venom-green eyes and stripes drawn full-bright through the eyes layer. */
public final class CanopySerpentRenderer extends MobRenderer<AncientBoss, LivingEntityRenderState, CanopySerpentModel> {
    private static final Identifier SKIN = MonsterKindRenderers.tex("canopy_serpent_materials");
    private static final Identifier GLOW = MonsterKindRenderers.tex("canopy_serpent_glow");

    public CanopySerpentRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new CanopySerpentModel(ctx.bakeLayer(CanopySerpentModel.LAYER)), 2f);
        addLayer(new EyesLayer<LivingEntityRenderState, CanopySerpentModel>(this) {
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
        // The body trails about six blocks behind the hitbox, and the crest sways past its top.
        return boss.getBoundingBox().inflate(6.5, 1.5, 6.5);
    }
}
