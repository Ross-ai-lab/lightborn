package lightborn.mixin;

import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(EnchantmentMenu.class)
public interface EnchantmentMenuInvoker {
    @Accessor("random")
    RandomSource lightborn$enchantmentRandom();

    @Invoker("getEnchantmentList")
    List<EnchantmentInstance> lightborn$enchantmentList(RegistryAccess registry, ItemStack item, int option, int power);
}
