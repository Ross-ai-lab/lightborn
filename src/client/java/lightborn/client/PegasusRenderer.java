package lightborn.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import lightborn.Pegasus;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.AABB;

/** Pegasus in one piece: body, four legs that gallop or tuck up, and two wings that fold on the ground and beat in the air. */
public final class PegasusRenderer extends EntityRenderer<Pegasus, PegasusRenderer.State> {
    private static final float SIZE = 1.15f;
    private static final String[] PARTS = {
        "pegasus_body",
        "pegasus_leg",
        "pegasus_wing_right",
        "pegasus_wing_left",
        "pegasus_tip_right",
        "pegasus_tip_left"
    };

    private static final java.util.List<java.util.function.Supplier<net.minecraft.world.item.ItemStack>> MODELS =
            java.util.Arrays.stream(PARTS).map(SunTeamRenderer::model).toList();

    private final ItemModelResolver items;

    public static final class State extends EntityRenderState {
        final ItemStackRenderState[] parts = new ItemStackRenderState[PARTS.length];
        float yaw, stride, wings, nose, age;

        State() {
            for (int i = 0; i < parts.length; i++) parts[i] = new ItemStackRenderState();
        }
    }

    public PegasusRenderer(EntityRendererProvider.Context c) {
        super(c);
        items = c.getItemModelResolver();
        shadowRadius = .7f;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    protected AABB getBoundingBoxForCulling(Pegasus horse, float partial) {
        return super.getBoundingBoxForCulling(horse, partial).inflate(3);
    }

    @Override
    public void extractRenderState(Pegasus e, State s, float partial) {
        super.extractRenderState(e, s, partial);
        for (int i = 0; i < PARTS.length; i++)
            items.updateForNonLiving(s.parts[i], MODELS.get(i).get(), ItemDisplayContext.NONE, e);
        s.yaw = Mth.rotLerp(partial, e.yRotO, e.getYRot());
        s.stride = Mth.lerp(partial, e.strideO, e.stride);
        s.wings = Mth.lerp(partial, e.wingsO, e.wings);
        s.nose = Mth.lerp(partial, e.noseO, e.nose);
        s.age = e.tickCount + partial;
    }

    @Override
    public void submit(State s, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
        pose.pushPose();
        pose.rotateDegrees(Axis.YP, -s.yaw);
        float beat = s.stride * 1.7f, bob = Math.abs(Mth.sin(beat)) * .12f * (1 - s.wings);
        float flap = Mth.sin(s.age * .32f);
        pose.translate(0, 1.24f + bob + flap * -.08f * s.wings, 0);
        pose.rotate(Axis.XP, -s.nose);
        part(s, 0, pose, out, 0, 0, 0, 0, 0, Mth.sin(beat) * .05f * (1 - s.wings));
        for (int i = 0; i < 4; i++) {
            boolean front = i < 2;
            // Galloping they swing in pairs; in the air the forelegs tuck up and the hind legs trail.
            float run = Mth.sin(beat + (front ? 0 : 2.1f) + (i & 1) * .5f) * .85f;
            float air = (front ? -1.05f : .75f) + Mth.sin(s.age * .16f + i) * .12f;
            part(
                    s,
                    1,
                    pose,
                    out,
                    (i & 1) == 0 ? -.23f : .23f,
                    -.33f,
                    front ? .55f : -.62f,
                    0,
                    0,
                    Mth.lerp(s.wings, run, air));
        }
        for (int side = -1; side <= 1; side += 2) {
            // Open they beat, the tips a little late; folded they lie back along his flanks, the tip drawn in under the
            // arm.
            float late = Mth.sin(s.age * .32f - .9f);
            float lift = Mth.lerp(s.wings, .06f, .16f + flap * .55f),
                    sweep = Mth.lerp(s.wings, 1.42f, .06f - flap * .1f);
            float roll = Mth.lerp(s.wings, -1.25f, flap * .06f);
            pose.pushPose();
            pose.translate(side * .27f, .22f, .3f);
            pose.rotate(Axis.YP, side * sweep);
            pose.rotate(Axis.ZP, side * lift);
            pose.rotate(Axis.XP, roll);
            // The model right of the middle seen from ahead is the one on the horse's own left.
            part(s, side > 0 ? 2 : 3, pose, out, 0, 0, 0, 0, 0, 0);
            pose.translate(side * Mth.lerp(s.wings, .3f, 1.08f), Mth.lerp(s.wings, -.07f, -.01f), 0);
            pose.rotate(Axis.YP, side * Mth.lerp(s.wings, -.05f, .12f));
            pose.rotate(Axis.ZP, side * Mth.lerp(s.wings, 0, .1f + late * .5f));
            part(s, side > 0 ? 4 : 5, pose, out, 0, 0, 0, 0, 0, 0);
            pose.popPose();
        }
        pose.popPose();
        super.submit(s, pose, out, camera);
    }

    /** One model about its own middle: {@code f} blocks ahead, rolled, swept back and rocked. */
    private static void part(
            State s,
            int which,
            PoseStack pose,
            SubmitNodeCollector out,
            float x,
            float y,
            float f,
            float roll,
            float sweep,
            float rock) {
        pose.pushPose();
        pose.translate(x, y, f);
        pose.rotate(Axis.YP, sweep);
        pose.rotate(Axis.ZP, roll);
        pose.rotate(Axis.XP, rock);
        pose.scale(SIZE, SIZE, SIZE);
        pose.rotateDegrees(Axis.YP, 180); // models face north; he faces along his own +z
        s.parts[which].submit(pose, out, s.lightCoords, OverlayTexture.NO_OVERLAY, s.outlineColor);
        pose.popPose();
    }
}
