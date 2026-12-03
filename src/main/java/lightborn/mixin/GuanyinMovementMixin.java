package lightborn.mixin;

import lightborn.Guanyin;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
abstract class GuanyinMovementMixin {
    @ModifyVariable(method = "move", at = @At("HEAD"), argsOnly = true)
    private Vec3 lightborn$holdChannelPosition(Vec3 move) {
        return Guanyin.locked((Entity) (Object) this) ? Vec3.ZERO : move;
    }

    @Inject(method = "getGravity", at = @At("HEAD"), cancellable = true)
    private void lightborn$holdInAir(CallbackInfoReturnable<Double> result) {
        // Only change the physics. Entity serialization reads isNoGravity() to persist its flag.
        if (Guanyin.locked((Entity) (Object) this)) result.setReturnValue(0d);
    }

    @Mixin(ServerGamePacketListenerImpl.class)
    abstract static class Floating {
        @Shadow
        public ServerPlayer player;

        @Shadow
        private boolean clientIsFloating;

        @Inject(method = "handleMovePlayer", at = @At("RETURN"))
        private void lightborn$allowChannelHover(CallbackInfo ci) {
            if (Guanyin.locked(player)) clientIsFloating = false;
        }
    }
}
