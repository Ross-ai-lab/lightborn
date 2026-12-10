package lightborn.mixin;

import lightborn.GiantGolems;
import net.minecraft.world.entity.animal.golem.IronGolem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * A Giant Golem's blow deals exactly its attack (owner, 2026-12-10). A vanilla golem strikes for half its attack plus
 * a random whole number below it, so its harm jumped at every whole attack value (the bench read 0.86 at 1.9 a blow
 * and 1.39 at 2.2) and could not be tuned into the balance band.
 */
@Mixin(IronGolem.class)
abstract class GiantGolemBlowMixin {
    @ModifyArg(
            method = "doHurtTarget",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/entity/Entity;hurtServer(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)Z"),
            index = 2)
    private float lightborn$exactGiantBlow(float damage) {
        var self = (IronGolem) (Object) this;
        return GiantGolems.isBound(self)
                ? (float) self.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE)
                : damage;
    }
}
