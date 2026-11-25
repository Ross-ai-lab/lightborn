package lightborn.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import lightborn.ChestStationWork;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BrewingStandBlockEntity.class)
abstract class ChestBrewingMixin {
    @WrapOperation(
            method = "serverTick",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/server/level/ServerLevel;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"))
    private static boolean lightborn$keepWorldBlock(
            ServerLevel level,
            BlockPos pos,
            BlockState state,
            int flags,
            Operation<Boolean> original,
            ServerLevel tickLevel,
            BlockPos tickPos,
            BlockState tickState,
            BrewingStandBlockEntity stand) {
        return stand instanceof ChestStationWork.Brewing || original.call(level, pos, state, flags);
    }

    @WrapOperation(
            method = "serverTick",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/block/entity/BrewingStandBlockEntity;setChanged(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)V"))
    private static void lightborn$saveStation(
            Level level,
            BlockPos pos,
            BlockState state,
            Operation<Void> original,
            ServerLevel tickLevel,
            BlockPos tickPos,
            BlockState tickState,
            BrewingStandBlockEntity stand) {
        if (stand instanceof ChestStationWork.Brewing) stand.setChanged();
        else original.call(level, pos, state);
    }
}
