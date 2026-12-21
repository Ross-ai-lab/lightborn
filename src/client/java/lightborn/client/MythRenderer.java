package lightborn.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.function.Function;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;

/**
 * Draws any of the mythology bosses (2026-12-22), roaming, world or Cosmic: its atlas, its full-bright glow atlas over
 * it, and its size. What differs between them is in {@link Look}, so none needs a renderer of its own.
 */
public final class MythRenderer<E extends Mob, M extends EntityModel<BossRenderState>> extends BossRenderer<E, M> {
    /**
     * @param name textures {@code <name>_materials} and {@code <name>_glow}, and the model layer
     * @param scale how much larger than its model it is drawn
     * @param strike ticks one swing takes on screen
     * @param lean how far the whole body rears into a swing (0 for a colossus, which moves its parts instead)
     * @param side blocks it reaches past its hitbox to each side, and {@code up} above it, before it may be culled
     */
    public record Look(String name, float scale, float shadow, float strike, float lean, double side, double up) {
        public ModelLayerLocation layer() {
            return layerOf(name);
        }
    }

    static ModelLayerLocation layerOf(String name) {
        return new ModelLayerLocation(Identifier.fromNamespaceAndPath("lightborn", name), "main");
    }

    private final Look look;
    private final Identifier skin;

    public MythRenderer(EntityRendererProvider.Context ctx, Look look, Function<ModelPart, M> model) {
        super(ctx, model.apply(ctx.bakeLayer(look.layer())), look.shadow());
        this.look = look;
        this.skin = MonsterKindRenderers.tex(look.name() + "_materials");
        Identifier glow = MonsterKindRenderers.tex(look.name() + "_glow");
        addLayer(new EyesLayer<BossRenderState, M>(this) {
            @Override
            public RenderType renderType() {
                return RenderTypes.eyes(glow);
            }
        });
    }

    @Override
    public Identifier getTextureLocation(BossRenderState state) {
        return skin;
    }

    @Override
    protected void scale(BossRenderState state, PoseStack pose) {
        super.scale(state, pose);
        if (look.scale() != 1) pose.scale(look.scale(), look.scale(), look.scale());
    }

    @Override
    protected float lean() {
        return look.lean();
    }

    @Override
    protected float strikeTicks() {
        return look.strike();
    }

    @Override
    protected AABB getBoundingBoxForCulling(E boss, float partial) {
        return boss.getBoundingBox().inflate(look.side(), 0, look.side()).expandTowards(0, look.up(), 0);
    }
}
