package lightborn.mixin;

import lightborn.DarkNests;
import lightborn.StormSkeleton;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Dark Nest guards and the roaming storm archer can fight in daylight. */
@Mixin(Mob.class)
abstract class NestGuardSunMixin {
    @Inject(method = "isSunBurnTick", at = @At("HEAD"), cancellable = true)
    private void lightborn$guardsSunproof(CallbackInfoReturnable<Boolean> cir) {
        var mob = (Mob) (Object) this;
        if (mob instanceof StormSkeleton || mob.entityTags().contains(DarkNests.GUARD_TAG)) cir.setReturnValue(false);
    }
}
