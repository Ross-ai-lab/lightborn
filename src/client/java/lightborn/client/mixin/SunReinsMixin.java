package lightborn.client.mixin;

import lightborn.client.SunReins;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** While riding the Sun Chariot both mouse buttons are its reins ({@link SunReins}): nothing is cast, hit or dug. */
@Mixin(Minecraft.class)
public abstract class SunReinsMixin {
    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void lightborn$spur(CallbackInfo ci) {
        if (SunReins.riding((Minecraft) (Object) this)) ci.cancel();
    }

    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void lightborn$explode(CallbackInfoReturnable<Boolean> cir) {
        if (!SunReins.riding((Minecraft) (Object) this)) return;
        SunReins.explode();
        cir.setReturnValue(true);
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void lightborn$digNothing(boolean held, CallbackInfo ci) {
        if (held && SunReins.riding((Minecraft) (Object) this)) ci.cancel();
    }
}
