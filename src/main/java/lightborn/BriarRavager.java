package lightborn;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.monster.Ravager;
import net.minecraft.world.level.Level;

/** Brambleback's broad, thorn-covered body, with smooth turning and long forward strides. */
public final class BriarRavager extends Ravager {
    public BriarRavager(EntityType<? extends Ravager> type, Level level) {
        super(type, level);
        moveControl = new MoveControl(this) {
            @Override
            protected float rotlerp(float from, float to, float max) {
                return super.rotlerp(from, to, Math.min(max, 12f));
            }
        };
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(5, new AncientBoss.LongStrideGoal(this, .65));
    }

    public static AttributeSupplier.Builder attributes() {
        return Ravager.createAttributes()
                .add(Attributes.MAX_HEALTH, 62)
                .add(Attributes.ATTACK_DAMAGE, 7.5)
                .add(Attributes.MOVEMENT_SPEED, .28);
    }
}
