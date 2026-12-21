package lightborn;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Jiangshi (2026-12-22), the stiff hopping corpse of Chinese folklore: a court robe, arms held straight out, a paper
 * charm hanging from its hat over its face. It never walks, it hops, and it hunts by breath: crouch and keep still and
 * after a second it loses you. Its touch leaves you weak. By day it crumbles to dust.
 */
public class Jiangshi extends Monster {
    /** Ticks a crouching, unmoving player must hold their breath before it loses them. */
    static final int BREATH = 20;

    static final int HOP_EVERY = 13;
    private int held;

    public Jiangshi(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        moveControl = new Hop(this);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 24)
                .add(Attributes.MOVEMENT_SPEED, .3)
                .add(Attributes.ATTACK_DAMAGE, 5)
                .add(Attributes.FOLLOW_RANGE, 26)
                .add(Attributes.SAFE_FALL_DISTANCE, 8);
    }

    /** Moves only in hops: still on the ground, turned to where it wants to go, then one stiff leap. */
    private static final class Hop extends MoveControl {
        private int rest;

        Hop(Jiangshi mob) {
            super(mob);
        }

        @Override
        public void tick() {
            mob.setZza(0);
            mob.setSpeed(0);
            if (rest > 0) rest--;
            if (operation != Operation.MOVE_TO) return;
            operation = Operation.WAIT;
            double dx = wantedX - mob.getX(), dz = wantedZ - mob.getZ();
            if (dx * dx + dz * dz < .05) return;
            mob.setYRot(rotlerp(mob.getYRot(), (float) Math.toDegrees(Math.atan2(-dx, dz)), 40));
            mob.setYBodyRot(mob.getYRot());
            if (!mob.onGround() || rest > 0) return;
            rest = HOP_EVERY;
            double far = Math.min(1, Math.sqrt(dx * dx + dz * dz) / 2);
            Vec3 way = new Vec3(dx, 0, dz).normalize().scale(.46 * speedModifier * (.45 + .55 * far));
            mob.setDeltaMovement(way.x, .4, way.z);
            mob.needsSync = true;
            mob.playSound(SoundEvents.WOOL_STEP, .9f, .6f);
            mob.playSound(SoundEvents.NOTE_BLOCK_HAT.value(), .5f, .7f);
        }
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1, false));
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, .8));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(
                2,
                new NearestAttackableTargetGoal<>(
                        this, Player.class, 10, true, false, (e, level) -> !holdingBreath(e)));
    }

    /** Whether {@code e} crouches without moving. */
    static boolean holdingBreath(LivingEntity e) {
        return e.isCrouching() && e.getKnownMovement().horizontalDistanceSqr() < 1e-4;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        LivingEntity prey = getTarget();
        held = prey != null && holdingBreath(prey) ? held + 1 : 0;
        if (held >= BREATH) {
            // It stops, sniffs, and forgets.
            setTarget(null);
            setLastHurtByMob(null);
            getNavigation().stop();
            held = 0;
            playSound(SoundEvents.SNIFFER_SNIFFING, 1, .7f);
            level.sendParticles(ParticleTypes.POOF, getX(), getEyeY(), getZ(), 6, .2, .1, .2, .01);
        }
        if (level.isBrightOutside() && level.canSeeSky(blockPosition()) && !isInWater() && tickCount % 20 == 0) {
            crumble(level, 14);
            hurtServer(level, damageSources().onFire(), 4);
        }
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        boolean hit = super.doHurtTarget(level, target);
        if (hit && target instanceof LivingEntity victim) {
            victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 0), this);
            // The breath it takes: a pale wisp from its victim's mouth.
            Vec3 from = victim.getEyePosition();
            for (int i = 0; i <= 8; i++) {
                Vec3 q = from.lerp(getEyePosition(), i / 8.0);
                level.sendParticles(new DustParticleOptions(0xD9F4E4, .9f), q.x, q.y - .2, q.z, 1, .03, .03, .03, 0);
            }
        }
        return hit;
    }

    private void crumble(ServerLevel level, int n) {
        level.sendParticles(ParticleTypes.ASH, getX(), getY() + 1.1, getZ(), n * 2, .3, .7, .3, .02);
        level.sendParticles(ParticleTypes.POOF, getX(), getY() + 1.1, getZ(), n, .3, .7, .3, .01);
    }

    @Override
    public void die(DamageSource source) {
        if (level() instanceof ServerLevel l) crumble(l, 24);
        super.die(source);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.ZOMBIE_VILLAGER_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.HUSK_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.HUSK_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return super.getVoicePitch() * .65f;
    }
}
