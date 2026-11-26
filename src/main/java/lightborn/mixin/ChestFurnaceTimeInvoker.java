package lightborn.mixin;

import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AbstractFurnaceBlockEntity.class)
public interface ChestFurnaceTimeInvoker {
    @Invoker("getTotalCookTime")
    static int lightborn$cookTime(
            RecipeHolder<? extends AbstractCookingRecipe> recipe, AbstractFurnaceBlockEntity furnace) {
        throw new AssertionError();
    }
}
