package lightborn.mixin;

import lightborn.DarkNests;
import lightborn.DayAmbush;
import lightborn.Giants;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Fountain guards, daylight ambushers, and giant variants ignore natural sunlight damage. */
@Mixin(Mob.class)
abstract class NestGuardSunMixin {
    @Inject(method = "isSunBurnTick", at = @At("HEAD"), cancellable = true)
    private void lightborn$guardsSunproof(CallbackInfoReturnable<Boolean> cir) {
        var mob = (Mob) (Object) this;
        if (Giants.is(mob) || mob.entityTags().contains(DarkNests.GUARD_TAG) || DayAmbush.member(mob))
            cir.setReturnValue(false);
    }
}
