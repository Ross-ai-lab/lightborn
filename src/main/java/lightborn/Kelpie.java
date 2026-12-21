package lightborn;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;

/**
 * Kelpie (2026-12-22), the water horse of Scottish lochs. It stands by the water at night like a lost black horse, and
 * whinnies. Come within six blocks and it rears, its eyes light and its mane turns to weed: its bite drags you toward
 * the water, where it is quicker and holds your breath down. Far from water it dries out, slow and weak.
 */
public class Kelpie extends Monster {
    static final double LURE = 6;
    static final int WATER_NEAR = 10, REAR = 18;

    /** 0 a lost horse, 1 shown for what it is, 2 rearing as it shows itself: the client poses it by this. */
    private static final EntityDataAccessor<Integer> MOOD =
            SynchedEntityData.defineId(Kelpie.class, EntityDataSerializers.INT);

    private int rearing;
    private BlockPos water;

    public Kelpie(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        setPathfindingMalus(PathType.WATER, 0);
        setPathfindingMalus(PathType.WATER_BORDER, 0);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 30)
                .add(Attributes.MOVEMENT_SPEED, .3)
                .add(Attributes.ATTACK_DAMAGE, 5)
                .add(Attributes.FOLLOW_RANGE, 24)
                .add(Attributes.STEP_HEIGHT, 1.1)
                .add(Attributes.WATER_MOVEMENT_EFFICIENCY, 1);
    }

    /** Dry ground on the open surface with water within six blocks, as dark as any monster needs. */
    public static boolean checkSpawnRules(
            EntityType<? extends Monster> type,
            ServerLevelAccessor level,
            EntitySpawnReason reason,
            BlockPos pos,
            RandomSource random) {
        if (!Monster.checkMonsterSpawnRules(type, level, reason, pos, random)) return false;
        return EntitySpawnReason.isSpawner(reason) || level.canSeeSky(pos) && nearestWater(level, pos, 6) != null;
    }

    /** The nearest open water to {@code from} within {@code r} blocks, a little above or below, or null. */
    static BlockPos nearestWater(net.minecraft.world.level.LevelReader level, BlockPos from, int r) {
        BlockPos best = null;
        for (BlockPos p : BlockPos.betweenClosed(from.offset(-r, -3, -r), from.offset(r, 1, r))) {
            if (best != null && best.distSqr(from) <= p.distSqr(from)) continue;
            if (level.hasChunkAt(p) && level.getFluidState(p).is(FluidTags.WATER)) best = p.immutable();
        }
        return best;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(MOOD, 0);
    }

    public int mood() {
        return entityData.get(MOOD);
    }

    boolean shown() {
        return mood() > 0;
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.2, false));
        goalSelector.addGoal(6, new RandomStrollGoal(this, .5, 160));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (tickCount % 20 == 0) {
            water = nearestWater(level, blockPosition(), WATER_NEAR);
            if (water == null && !isInWaterOrRain()) {
                // Dry: slow, weak, and dust comes off its coat.
                addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 30, 1, false, false));
                addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 30, 0, false, false));
                level.sendParticles(ParticleTypes.WHITE_ASH, getX(), getY() + 1.2, getZ(), 12, .5, .5, .5, .02);
            } else if (isInWater()) addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE, 30, 0, false, false));
        }
        LivingEntity prey = getTarget();
        if (rearing > 0) {
            if (--rearing == 0) entityData.set(MOOD, 1);
            getNavigation().stop();
            if (prey != null) getLookControl().setLookAt(prey, 60, 60);
            return;
        }
        if (shown()) {
            if (prey == null && tickCount % 100 == 0) entityData.set(MOOD, 0); // it is a horse again
            if (prey != null && prey.isInWater() && distanceToSqr(prey) < 9 && tickCount % 4 == 0) {
                // It holds its prey under: breath goes three times as fast.
                prey.setAirSupply(Math.max(-19, prey.getAirSupply() - 10));
                level.sendParticles(ParticleTypes.BUBBLE, prey.getX(), prey.getEyeY(), prey.getZ(), 6, .2, .2, .2, .05);
            }
            return;
        }
        Player near = level.getNearestPlayer(
                getX(), getY(), getZ(), LURE, p -> p instanceof Player q && !q.isCreative() && !q.isSpectator());
        if (prey == null && near != null && hasLineOfSight(near)) setTarget(prey = near);
        if (prey != null) reveal(level);
    }

    void reveal(ServerLevel level) {
        entityData.set(MOOD, 2);
        rearing = REAR;
        playSound(SoundEvents.SKELETON_HORSE_AMBIENT, 1.6f, .6f);
        playSound(SoundEvents.HORSE_ANGRY, 1.4f, .6f);
        level.sendParticles(ParticleTypes.SPLASH, getX(), getY() + 1.4, getZ(), 60, .6, .7, .6, .2);
        level.sendParticles(ParticleTypes.NAUTILUS, getX(), getY() + 1.6, getZ(), 20, .6, .6, .6, .4);
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        boolean hit = super.doHurtTarget(level, target);
        if (!hit || water == null) return hit;
        Vec3 to = Vec3.atCenterOf(water).subtract(target.position());
        Vec3 pull = to.lengthSqr() < 1 ? Vec3.ZERO : to.normalize().scale(.75);
        target.setDeltaMovement(pull.x, .28, pull.z);
        target.needsSync = true;
        if (target instanceof net.minecraft.server.level.ServerPlayer p) SpellKit.pushPlayer(p, p.getDeltaMovement());
        level.sendParticles(ParticleTypes.SPLASH, target.getX(), target.getY() + .8, target.getZ(), 24, .3, .4, .3, .1);
        return true;
    }

    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    @Override
    public void die(DamageSource source) {
        if (level() instanceof ServerLevel l) {
            l.sendParticles(ParticleTypes.SPLASH, getX(), getY() + 1, getZ(), 90, .7, .6, .7, .2);
            l.sendParticles(ParticleTypes.FALLING_WATER, getX(), getY() + 1.4, getZ(), 50, .6, .5, .6, 0);
        }
        super.die(source);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return shown() ? SoundEvents.SKELETON_HORSE_AMBIENT : SoundEvents.HORSE_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.SKELETON_HORSE_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.SKELETON_HORSE_DEATH;
    }

    @Override
    protected void playStepSound(BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        playSound(SoundEvents.HORSE_STEP, .4f, .8f);
        playSound(SoundEvents.WET_GRASS_STEP, .4f, 1);
    }

    @Override
    public float getVoicePitch() {
        return super.getVoicePitch() * .75f;
    }
}
