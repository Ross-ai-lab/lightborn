package lightborn;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The large roaming/mega boss bodies share ground navigation and smooth long-stride roaming (owner, 2026-12-14:
 * decreased turning so bosses walk forward in longer straight lines before curving instead of spinning in place).
 */
public final class AncientBoss extends Monster {
    /** Maximum heading turn per tick (degrees): smooth turning across all roaming/mega bosses, slowest on serpent. */
    static final float SERPENT_TURN = 6, BOSS_TURN = 11;

    public AncientBoss(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        float cap = type == ModEntities.CANOPY_SERPENT ? SERPENT_TURN : BOSS_TURN;
        moveControl = new MoveControl(this) {
            @Override
            protected float rotlerp(float from, float to, float max) {
                return super.rotlerp(from, to, Math.min(max, cap));
            }
        };
    }

    @Override
    public int getMaxHeadYRot() {
        return getType() == ModEntities.CANOPY_SERPENT ? 45 : 55;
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
        goalSelector.addGoal(5, new LongStrideGoal(this, .72));
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 18, .01f));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    /**
     * Forward-biased long-stride wandering goal shared by roaming/mega bosses: marches 22 to 36 blocks straight ahead
     * along its current heading (80% gentle +-25 deg drift, 20% occasional wider curve) rather than turning constantly.
     */
    static final class LongStrideGoal extends Goal {
        private final Monster mob;
        private final double speed;
        private double heading = Double.NaN;
        private double tx, ty, tz;
        private int rest;

        LongStrideGoal(Monster mob, double speed) {
            this.mob = mob;
            this.speed = speed;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (mob.getTarget() != null || mob.isVehicle()) return false;
            if (rest > 0) {
                rest--;
                return false;
            }
            return pickTarget();
        }

        @Override
        public boolean canContinueToUse() {
            return mob.getTarget() == null && !mob.getNavigation().isDone();
        }

        @Override
        public void start() {
            mob.getNavigation().moveTo(tx, ty, tz, speed);
        }

        @Override
        public void stop() {
            mob.getNavigation().stop();
            rest = 40 + mob.getRandom().nextInt(60);
        }

        private boolean pickTarget() {
            var rng = mob.getRandom();
            if (Double.isNaN(heading)) heading = Math.toRadians(mob.getYRot() + 90);
            for (int tries = 0; tries < 6; tries++) {
                double h;
                if (tries >= 3) h = rng.nextDouble() * Math.PI * 2;
                else if (rng.nextDouble() < .80) h = heading + (rng.nextDouble() - .5) * .85;
                else h = heading + (rng.nextBoolean() ? 1 : -1) * (.8 + rng.nextDouble() * 1.0);
                double dist = 22 + rng.nextDouble() * 14;
                int x = (int) Math.floor(mob.getX() + Math.cos(h) * dist);
                int z = (int) Math.floor(mob.getZ() + Math.sin(h) * dist);
                BlockPos probe = new BlockPos(x, mob.getBlockY(), z);
                if (!mob.level().hasChunkAt(probe)) continue;
                int y = mob.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                if (Math.abs(y - mob.getY()) > 10) continue;
                BlockPos feet = new BlockPos(x, y, z);
                if (!mob.level().getFluidState(feet.below()).isEmpty()) continue;
                if (mob.level() instanceof net.minecraft.server.level.ServerLevel sl && LightWards.near(sl, feet, 8))
                    continue;
                heading = h;
                tx = x + .5;
                ty = y;
                tz = z + .5;
                return true;
            }
            return false;
        }
    }
}
