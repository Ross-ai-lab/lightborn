package lightborn;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Minotaur (2026-12-22), the bull of the Greek labyrinth, in the caves below y 40. It paws the ground, a line shows
 * where it will run, and it charges dead straight, unable to turn. Make it miss and it hits the rock: it reels for
 * three seconds and takes half as much damage again.
 */
public class Minotaur extends Monster {
    static final int PAW = 22, RUN = 26, REEL = 60, REST = 90;
    static final double CHARGE = .78;
    static final float GORE = 11, REELING_DAMAGE = 1.5f;

    /** 0 calm, 1 pawing, 2 charging, 3 reeling: the client poses it by this. */
    private static final EntityDataAccessor<Integer> MOOD =
            SynchedEntityData.defineId(Minotaur.class, EntityDataSerializers.INT);

    private int rest = 30, reel;

    public Minotaur(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        xpReward = 12;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 52)
                .add(Attributes.MOVEMENT_SPEED, .25)
                .add(Attributes.ATTACK_DAMAGE, 8)
                .add(Attributes.FOLLOW_RANGE, 24)
                .add(Attributes.KNOCKBACK_RESISTANCE, .6)
                .add(Attributes.STEP_HEIGHT, 1.1);
    }

    /** The dark below y 40, never under open sky. */
    public static boolean checkSpawnRules(
            EntityType<? extends Monster> type,
            ServerLevelAccessor level,
            EntitySpawnReason reason,
            BlockPos pos,
            RandomSource random) {
        return Monster.checkMonsterSpawnRules(type, level, reason, pos, random)
                && (EntitySpawnReason.isSpawner(reason) || pos.getY() < 40 && !level.canSeeSky(pos));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(MOOD, 0);
    }

    public int mood() {
        return entityData.get(MOOD);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new Charge());
        goalSelector.addGoal(3, new MeleeAttackGoal(this, 1.1, false));
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, .8));
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 12));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    /** Paw, run, and either gore the prey, run out of ground, or hit the wall. Reeling is part of the goal too. */
    private final class Charge extends Goal {
        private int ticks;
        private Vec3 way = Vec3.ZERO, last = Vec3.ZERO;
        private boolean gored;

        Charge() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            if (reel > 0) return true;
            if (rest > 0) {
                rest--;
                return false;
            }
            LivingEntity prey = getTarget();
            if (prey == null || !onGround() || !hasLineOfSight(prey)) return false;
            double d = distanceTo(prey);
            return d > 4.5 && d < 15 && Math.abs(prey.getY() - getY()) < 2.5;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            ticks = 0;
            gored = false;
            getNavigation().stop();
            entityData.set(MOOD, reel > 0 ? 3 : 1);
            if (reel == 0) playSound(SoundEvents.RAVAGER_ROAR, 1.2f, 1.2f);
        }

        @Override
        public boolean canContinueToUse() {
            return reel > 0 || mood() == 1 || mood() == 2;
        }

        @Override
        public void stop() {
            entityData.set(MOOD, 0);
            rest = REST;
        }

        @Override
        public void tick() {
            if (!(level() instanceof ServerLevel level)) return;
            if (reel > 0) {
                reel--;
                setDeltaMovement(getDeltaMovement().multiply(.4, 1, .4));
                if (reel % 6 == 0)
                    for (int i = 0; i < 4; i++) {
                        double a = reel * .2 + i * Math.PI / 2;
                        level.sendParticles(
                                ParticleTypes.CRIT,
                                getX() + Math.cos(a) * .6,
                                getY() + 3,
                                getZ() + Math.sin(a) * .6,
                                1,
                                0,
                                0,
                                0,
                                0);
                    }
                if (reel == 0) entityData.set(MOOD, 0);
                return;
            }
            ticks++;
            if (mood() == 1) paw(level);
            else run(level);
        }

        private void paw(ServerLevel level) {
            LivingEntity prey = getTarget();
            if (prey != null && ticks < PAW - 6)
                way = prey.position().subtract(position()).multiply(1, 0, 1).normalize();
            face();
            if (ticks % 7 == 1) {
                playSound(SoundEvents.RAVAGER_STEP, 1, .8f);
                level.sendParticles(dirt(level), getX(), getY() + .1, getZ(), 14, .3, .1, .3, .1);
            }
            // The line it will run: once it stops following you, that is where it goes.
            var warn = new DustParticleOptions(ticks < PAW - 6 ? 0xFFB347 : 0xFF4A2E, 1.3f);
            if (ticks % 3 == 0)
                for (double d = 1.5; d < RUN * CHARGE * .8; d += .8)
                    level.sendParticles(warn, getX() + way.x * d, getY() + .15, getZ() + way.z * d, 1, 0, 0, 0, 0);
            if (ticks < PAW) return;
            ticks = 0;
            last = position();
            entityData.set(MOOD, 2);
            playSound(SoundEvents.RAVAGER_ATTACK, 1.4f, .8f);
        }

        private void run(ServerLevel level) {
            face();
            boolean wall = ticks > 3 && (horizontalCollision || position().distanceTo(last) < .2);
            last = position();
            setDeltaMovement(way.x * CHARGE, Math.min(getDeltaMovement().y, 0), way.z * CHARGE);
            needsSync = true;
            level.sendParticles(dirt(level), getX(), getY() + .1, getZ(), 8, .3, .1, .3, .1);
            if (!gored)
                for (var e : level.getEntitiesOfClass(
                        LivingEntity.class, getBoundingBox().inflate(.5))) {
                    if (e != getTarget() && !(e instanceof Player) || e == Minotaur.this) continue;
                    if (!canAttack(e) || !e.hurtServer(level, damageSources().mobAttack(Minotaur.this), GORE)) continue;
                    gored = true;
                    e.knockback(1.6, -way.x, -way.z, damageSources().mobAttack(Minotaur.this), GORE);
                    e.setDeltaMovement(e.getDeltaMovement().add(0, .35, 0));
                    e.needsSync = true;
                    playSound(SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.4f, .6f);
                }
            if (wall && !gored) {
                reel = REEL;
                entityData.set(MOOD, 3);
                setDeltaMovement(way.x * -.35, .25, way.z * -.35);
                playSound(SoundEvents.ANVIL_LAND, .9f, .6f);
                playSound(SoundEvents.RAVAGER_STUNNED, 1.3f, 1);
                Vec3 brow = position().add(way).add(0, 2.2, 0);
                level.sendParticles(dirt(level), brow.x, brow.y, brow.z, 40, .4, .5, .4, .2);
            } else if (wall || ticks >= RUN) entityData.set(MOOD, 0);
        }

        private void face() {
            if (way.lengthSqr() < .01) return;
            setYRot((float) Math.toDegrees(Math.atan2(-way.x, way.z)));
            setYBodyRot(getYRot());
            setYHeadRot(getYRot());
        }

        private BlockParticleOption dirt(ServerLevel level) {
            var under = level.getBlockState(blockPosition().below());
            return new BlockParticleOption(
                    ParticleTypes.BLOCK, under.isAir() ? Blocks.STONE.defaultBlockState() : under);
        }
    }

    /** Sets it reeling at once (the self-test's shortcut to a missed charge). */
    void stun() {
        reel = REEL;
        entityData.set(MOOD, 3);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return super.hurtServer(level, source, mood() == 3 ? amount * REELING_DAMAGE : amount);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.RAVAGER_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.RAVAGER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.RAVAGER_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return super.getVoicePitch() * 1.25f;
    }
}
