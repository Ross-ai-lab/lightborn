package lightborn.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import lightborn.WorldBossBodies;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A world boss's body blocks movers like a wall and holds up what stands on it (WorldBossBodies). */
@Mixin(Entity.class)
public abstract class WorldBossCollisionMixin {
    @WrapOperation(
            method = "collide",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/Level;getEntityCollisions(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
    private List<VoxelShape> lightborn$worldBossBodies(
            Level level, Entity mover, AABB box, Operation<List<VoxelShape>> original) {
        return WorldBossBodies.collisions(level, mover, box, original.call(level, mover, box));
    }
}
