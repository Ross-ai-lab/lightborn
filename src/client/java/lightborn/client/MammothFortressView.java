package lightborn.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import lightborn.MammothFortress;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.phys.shapes.Shapes;

/**
 * Draws a crisp rotated block selection wireframe when aiming at The Temple Mammoth's golden temple floor, roof or any
 * placed Living Fortress block ({@link MammothFortress}), so building on its back feels like vanilla block placement.
 */
public final class MammothFortressView {
    private MammothFortressView() {}

    static void submit(LevelRenderContext ctx) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        var hit = MammothFortress.pick(mc.player, 6.0);
        if (hit == null) return;
        boolean holdingBlock = mc.player.getMainHandItem().getItem() instanceof BlockItem
                || (mc.player.getMainHandItem().isEmpty()
                        && mc.player.getOffhandItem().getItem() instanceof BlockItem);
        if (!hit.placed() && !holdingBlock) return;

        var m = hit.mammoth();
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        double mx = Mth.lerp(partial, m.xo, m.getX());
        double my = Mth.lerp(partial, m.yo, m.getY());
        double mz = Mth.lerp(partial, m.zo, m.getZ());
        float yaw = Mth.rotLerp(partial, m.yBodyRotO, m.yBodyRot);
        var cam = ctx.levelState().cameraRenderState.pos;

        int gx = hit.placed() ? hit.lx() : hit.placeX();
        int gy = hit.placed() ? hit.ly() : hit.placeY();
        int gz = hit.placed() ? hit.lz() : hit.placeZ();
        int color = hit.placed() ? 0x99000000 : 0xCCFFD85A;

        PoseStack pose = ctx.poseStack();
        pose.pushPose();
        pose.translate(mx - cam.x, my - cam.y, mz - cam.z);
        pose.rotateDegrees(Axis.YP, -yaw);
        pose.translate(gx - .5, MammothFortress.FLOOR_Y + gy, -(gz + MammothFortress.Z_CENTER) - .5);
        ctx.submitNodeCollector().submitShapeOutline(pose, Shapes.block(), RenderTypes.lines(), color, 2.0f, false);
        pose.popPose();
    }
}
