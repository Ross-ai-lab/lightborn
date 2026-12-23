package lightborn.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.function.Consumer;
import lightborn.client.mixin.SpecialModelRenderersAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.special.NoDataSpecialModelRenderer;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * An item model that is one round picture of pure light, always turned to whoever looks at it (item definition type
 * {@code lightborn:glow}). An ordinary item model on a display is shaded like a lit object, whatever its model says, so
 * a sun held upright came out brown. {@code spin} turns it, in radians a tick; {@code nudge} brings it that many blocks
 * nearer the viewer, so two sheets in one place never flicker through each other. One with a {@code fade} grows faint for
 * a viewer nearer than that and is gone at half of it: from inside, a great light would lie over everything.
 */
record GlowSheet(RenderType light, float spin, float nudge, float fade) implements NoDataSpecialModelRenderer {
    static void register() {
        SpecialModelRenderersAccessor.renderers()
                .put(Identifier.fromNamespaceAndPath("lightborn", "glow"), Unbaked.CODEC);
    }

    @Override
    public void submit(PoseStack pose, SubmitNodeCollector out, int lit, int overlay, boolean foil, int outline) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        var m = pose.last().pose();
        Vector3f size = m.getScale(new Vector3f());
        float wide = size.x / 2, tall = size.y / 2;
        if (wide < .01f || tall < .01f) return;
        Vector3f at = m.transformPosition(new Vector3f(.5f));
        int strength = fade <= 0 ? 255 : (int) (255 * Math.clamp(at.length() / fade * 2 - 1, 0, 1));
        if (strength < 3) return;
        // The camera's own axes; its +z points back at the viewer.
        float turn =
                spin * (mc.level.getGameTime() % 24000 + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
        var camera = mc.gameRenderer.mainCamera().rotation();
        Vector3f x = camera.transform(new Vector3f((float) Math.cos(turn), (float) Math.sin(turn), 0).mul(wide));
        Vector3f y = camera.transform(new Vector3f((float) -Math.sin(turn), (float) Math.cos(turn), 0).mul(tall));
        at.add(camera.transform(new Vector3f(0, 0, nudge)));
        out.submitCustomGeometry(pose, light, (p, v) -> {
            corner(v, at, x, y, -1, -1, strength);
            corner(v, at, x, y, 1, -1, strength);
            corner(v, at, x, y, 1, 1, strength);
            corner(v, at, x, y, -1, 1, strength);
        });
    }

    private static void corner(VertexConsumer out, Vector3f at, Vector3f x, Vector3f y, int a, int b, int strength) {
        out.addVertex(at.x + x.x * a + y.x * b, at.y + x.y * a + y.y * b, at.z + x.z * a + y.z * b)
                .setColor(255, 255, 255, strength)
                .setUv((a + 1) / 2f, (1 - b) / 2f)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(15728880)
                .setNormal(0, 1, 0);
    }

    @Override
    public void getExtents(Consumer<Vector3fc> corners) {
        corners.accept(new Vector3f(0, 0, .5f));
        corners.accept(new Vector3f(1, 1, .5f));
    }

    record Unbaked(Identifier texture, float spin, float nudge, float fade)
            implements NoDataSpecialModelRenderer.Unbaked {
        static final MapCodec<Unbaked> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                        Identifier.CODEC.fieldOf("texture").forGetter(Unbaked::texture),
                        Codec.FLOAT.optionalFieldOf("spin", 0f).forGetter(Unbaked::spin),
                        Codec.FLOAT.optionalFieldOf("nudge", 0f).forGetter(Unbaked::nudge),
                        Codec.FLOAT.optionalFieldOf("fade", 0f).forGetter(Unbaked::fade))
                .apply(i, Unbaked::new));

        @Override
        public MapCodec<Unbaked> type() {
            return CODEC;
        }

        @Override
        public SpecialModelRenderer<Void> bake(SpecialModelRenderer.BakingContext context) {
            return new GlowSheet(RenderTypes.eyes(texture), spin, nudge, fade);
        }
    }
}
