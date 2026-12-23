package lightborn.client.mixin;

import lightborn.SunTeam;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A Sun Chariot's rider stands in the car with the reins in hand, not seated, and the world widens as it speeds up. */
@Mixin(HumanoidModel.class)
public abstract class SunRiderMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("RETURN"))
    private void lightborn$standAtTheReins(HumanoidRenderState state, CallbackInfo ci) {
        var level = Minecraft.getInstance().level;
        if (!(state instanceof AvatarRenderState s) || level == null) return;
        var rider = level.getEntity(s.id);
        if (rider == null || !(rider.getVehicle() instanceof SunTeam)) return;
        var m = (HumanoidModel<?>) (Object) this;
        m.leftLeg.xRot = -.22f;
        m.rightLeg.xRot = .22f;
        m.leftLeg.yRot = m.rightLeg.yRot = 0;
        m.leftLeg.zRot = -.05f;
        m.rightLeg.zRot = .05f;
        m.leftArm.xRot = m.rightArm.xRot = -1.05f;
        m.leftArm.yRot = .18f;
        m.rightArm.yRot = -.18f;
    }

    @Mixin(AbstractClientPlayer.class)
    abstract static class View {
        @Inject(method = "getFieldOfViewModifier", at = @At("RETURN"), cancellable = true)
        private void lightborn$gallopView(boolean firstPerson, float effects, CallbackInfoReturnable<Float> result) {
            if (((AbstractClientPlayer) (Object) this).getVehicle() instanceof SunTeam team)
                result.setReturnValue(result.getReturnValueF() * (team.spurred ? 1.22f : 1.06f));
            if (((AbstractClientPlayer) (Object) this).getVehicle() instanceof lightborn.Pegasus horse)
                result.setReturnValue(result.getReturnValueF() * (1 + .14f * horse.wings));
        }
    }
}
