package lightborn.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import lightborn.Spellstone;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerPlayer.class)
abstract class SpellstoneTotemMixin {
    @WrapMethod(method = "hurtServer")
    private boolean lightborn$heldTotems(
            ServerLevel level, DamageSource source, float amount, Operation<Boolean> original) {
        return Spellstone.withHeldTotems((ServerPlayer) (Object) this, () -> original.call(level, source, amount));
    }

    @Mixin(LivingEntity.class)
    abstract static class Hands {
        @ModifyReturnValue(method = "getItemInHand", at = @At("RETURN"))
        private ItemStack lightborn$companionTotem(ItemStack actual, InteractionHand hand) {
            return Spellstone.damageHand((LivingEntity) (Object) this, hand, actual, false);
        }

        @WrapOperation(
                method = "checkTotemDeathProtection",
                at =
                        @At(
                                value = "INVOKE",
                                target =
                                        "Lnet/minecraft/world/entity/LivingEntity;getItemInHand(Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/item/ItemStack;"))
        private ItemStack lightborn$undyingTotem(
                LivingEntity entity, InteractionHand hand, Operation<ItemStack> original) {
            return Spellstone.damageHand(entity, hand, original.call(entity, hand), true);
        }
    }
}
