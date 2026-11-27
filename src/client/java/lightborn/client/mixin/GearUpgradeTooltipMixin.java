package lightborn.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.function.Consumer;
import lightborn.LightGearTree;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemStack.class)
abstract class GearUpgradeTooltipMixin {
    @WrapOperation(
            method = "lambda$addAttributeTooltips$0",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/item/component/ItemAttributeModifiers$Display;apply(Ljava/util/function/Consumer;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/core/Holder;Lnet/minecraft/world/entity/ai/attributes/AttributeModifier;)V"))
    private static void lightborn$labelUpgrade(
            ItemAttributeModifiers.Display display,
            Consumer<Component> lines,
            Player player,
            Holder<Attribute> attr,
            AttributeModifier modifier,
            Operation<Void> original) {
        Consumer<Component> labeled = LightGearTree.isTreeModifier(modifier)
                ? line -> lines.accept(
                        line.copy().append(Component.literal(" · Upgrade Tree").withStyle(ChatFormatting.GOLD)))
                : lines;
        original.call(display, labeled, player, attr, modifier);
    }
}
