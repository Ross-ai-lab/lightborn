package lightborn;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Ravager;
import net.minecraft.world.level.Level;

/** Brambleback's broad, thorn-covered body. */
public final class BriarRavager extends Ravager {
    public BriarRavager(EntityType<? extends Ravager> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder attributes() {
        return Ravager.createAttributes()
                .add(Attributes.MAX_HEALTH, 62)
                .add(Attributes.ATTACK_DAMAGE, 7.5)
                .add(Attributes.MOVEMENT_SPEED, .28);
    }
}
