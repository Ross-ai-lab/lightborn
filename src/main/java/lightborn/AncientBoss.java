package lightborn;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** The original large roaming bodies share ground navigation. Each has its own model and ability kit. */
public final class AncientBoss extends Monster {
    /** The most a serpent's heading turns in a tick, in degrees. */
    static final float SERPENT_TURN = 7;

    public AncientBoss(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        // The Canopy Serpent turns slowly (owner, 2026-12-13: it "spins and jitters"): vanilla turns a walking mob up
        // to
        // 90 degrees a tick toward each path node, which whipped its long body round on the spot.
        if (type == ModEntities.CANOPY_SERPENT)
            moveControl = new MoveControl(this) {
                @Override
                protected float rotlerp(float from, float to, float max) {
                    return super.rotlerp(from, to, Math.min(max, SERPENT_TURN));
                }
            };
    }

    @Override
    public int getMaxHeadYRot() {
        // Its head rides a five-block neck, so it looks round less far than an ordinary mob before the body follows.
        return getType() == ModEntities.CANOPY_SERPENT ? 45 : super.getMaxHeadYRot();
    }

    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 96)
                .add(Attributes.MOVEMENT_SPEED, .21)
                .add(Attributes.ATTACK_DAMAGE, 9)
                .add(Attributes.FOLLOW_RANGE, 28)
                .add(Attributes.STEP_HEIGHT, 1.1);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, .95, false));
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 18));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }
}
