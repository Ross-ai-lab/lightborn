package lightborn.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The last blow a creature took inside its hurt cooldown, which spell hits leave as they found it (Spells.hit). */
@Mixin(LivingEntity.class)
public interface HurtMemoryAccessor {
    @Accessor("lastHurt")
    float lightborn$lastHurt();

    @Accessor("lastHurt")
    void lightborn$setLastHurt(float lastHurt);
}
