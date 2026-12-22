package lightborn.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.function.Supplier;
import lightborn.SunTeam;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;

/**
 * The Sun Chariot in one piece: the gold car round its rider, two burning horses ahead of it, and the sun over all. It
 * is drawn whole each frame from the team's own place, so nothing on it can trail behind the rider's eyes.
 */
public final class SunTeamRenderer extends EntityRenderer<SunTeam, SunTeamRenderer.State> {
    private static final int BRIGHT = 15728880;
    private static final Supplier<ItemStack> CAR = model("sun_car"),
            WHEEL = model("sun_wheel"),
            HORSE = model("sun_horse"),
            LEGS = model("sun_legs"),
            SUN = model("sun_disc"),
            RAYS = model("sun_rays");

    private final ItemModelResolver items;

    public static final class State extends EntityRenderState {
        final ItemStackRenderState car = new ItemStackRenderState(),
                wheel = new ItemStackRenderState(),
                horse = new ItemStackRenderState(),
                legs = new ItemStackRenderState(),
                sun = new ItemStackRenderState(),
                rays = new ItemStackRenderState();
        float yaw, stride, tilt, size, age;
    }

    public SunTeamRenderer(EntityRendererProvider.Context c) {
        super(c);
        items = c.getItemModelResolver();
        shadowRadius = 0;
    }

    private static Supplier<ItemStack> model(String name) {
        var stack = new ItemStack[1];
        return () -> {
            if (stack[0] == null) {
                stack[0] = new ItemStack(Items.STICK);
                stack[0].set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("lightborn", name));
            }
            return stack[0];
        };
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    protected AABB getBoundingBoxForCulling(SunTeam team, float partial) {
        return super.getBoundingBoxForCulling(team, partial).inflate(6);
    }

    @Override
    public void extractRenderState(SunTeam e, State s, float partial) {
        super.extractRenderState(e, s, partial);
        look(s.car, CAR, e);
        look(s.wheel, WHEEL, e);
        look(s.horse, HORSE, e);
        look(s.legs, LEGS, e);
        look(s.sun, SUN, e);
        look(s.rays, RAYS, e);
        s.yaw = Mth.rotLerp(partial, e.yRotO, e.getYRot());
        s.stride = Mth.lerp(partial, e.strideO, e.stride);
        s.tilt = Mth.lerp(partial, e.tiltO, e.tilt);
        s.age = e.tickCount + partial;
        float up = Mth.clamp(s.age / SunTeam.DAWN, 0, 1), down = e.faded == 0 ? 0 : (e.faded + partial) / SunTeam.FADE;
        s.size = up * up * (3 - 2 * up) * Mth.clamp(1 - down, 0, 1);
    }

    private void look(ItemStackRenderState out, Supplier<ItemStack> model, SunTeam e) {
        items.updateForNonLiving(out, model.get(), ItemDisplayContext.NONE, e);
    }

    @Override
    public void submit(State s, PoseStack pose, SubmitNodeCollector out, CameraRenderState camera) {
        if (s.size > .02f) {
            pose.pushPose();
            pose.rotateDegrees(Axis.YP, -s.yaw);
            pose.rotate(Axis.XP, -s.tilt);
            // A gallop is a rocking stride: one beat about every four blocks.
            float beat = s.stride * 1.55f, bob = Math.abs(Mth.sin(beat)) * .2f;
            for (int i = 0; i < 2; i++) {
                float x = i == 0 ? -.95f : .95f, own = beat + i * .7f, y = 1.62f + bob;
                part(s, s.horse, pose, out, x, y, 3.5f, Mth.sin(own) * .09f, 1.75f);
                for (int k = 0; k < 2; k++)
                    part(
                            s,
                            s.legs,
                            pose,
                            out,
                            x,
                            y - .28f,
                            3.5f + (k == 0 ? .78f : -.86f),
                            Mth.sin(own + k * 1.9f) * .95f,
                            1.75f);
                part(s, s.wheel, pose, out, x * 1.12f, .95f, 0, s.stride / .95f, 1.9f);
            }
            part(s, s.car, pose, out, 0, 1.5f, 0, 0, 1.9f);
            // The sun rides high behind the car, clear of whoever looks over the rider's shoulder.
            float glow = 1 + Mth.sin(s.age * .35f) * .05f;
            part(s, s.rays, pose, out, 0, 5.1f, -1.7f, 0, 4.4f * glow);
            part(s, s.sun, pose, out, 0, 5.1f, -1.6f, 0, 2.5f * glow);
            pose.popPose();
        }
        super.submit(s, pose, out, camera);
    }

    /** One model about its own middle, {@code f} blocks ahead of the car, rocked by {@code turn} and {@code size} big. */
    private static void part(
            State s,
            ItemStackRenderState item,
            PoseStack pose,
            SubmitNodeCollector out,
            float x,
            float y,
            float f,
            float turn,
            float size) {
        pose.pushPose();
        pose.translate(x * s.size, y * s.size, f * s.size);
        pose.rotate(Axis.XP, turn);
        pose.scale(size * s.size, size * s.size, size * s.size);
        pose.rotateDegrees(Axis.YP, 180); // models face north; the team faces along its own +z
        item.submit(pose, out, BRIGHT, OverlayTexture.NO_OVERLAY, s.outlineColor);
        pose.popPose();
    }
}
