package lightborn;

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
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;

/**
 * Shade Stalker (2026-12-12): a tall, gaunt shadow in a tattered cloak, long clawed arms, two pale eyes. It belongs to
 * the dark: out of the light it runs fast and its claws lay Darkness on you. In block light 8 or more it burns, slows,
 * and backs away from its prey, so torches, lanterns and light spells are the way to fight it.
 */
public class ShadeStalker extends Monster {
    static final int LIGHT_FEAR = 8;
    private int litTicks;

    public ShadeStalker(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 26)
                .add(Attributes.MOVEMENT_SPEED, .3)
                .add(Attributes.ATTACK_DAMAGE, 5)
                .add(Attributes.FOLLOW_RANGE, 32)
                .add(Attributes.STEP_HEIGHT, 1.0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.15, false));
        goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, .8));
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 16));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    /** Whether light at its feet is strong enough to hurt it. */
    boolean lit() {
        return level().getBrightness(LightLayer.BLOCK, blockPosition()) >= LIGHT_FEAR;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (lit()) {
            litTicks++;
            addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 15, 2, false, false));
            if (litTicks % 10 == 0) hurtServer(level, damageSources().magic(), 2);
            level.sendParticles(ParticleTypes.SMOKE, getX(), getY() + 1.4, getZ(), 4, .3, .6, .3, .02);
            level.sendParticles(ParticleTypes.WHITE_ASH, getX(), getY() + 1.4, getZ(), 3, .3, .6, .3, .02);
            LivingEntity prey = getTarget();
            if (prey != null && distanceToSqr(prey) < 64) {
                // Back away from the prey, out of the light it carries.
                Vec3 away =
                        position().subtract(prey.position()).multiply(1, 0, 1).normalize();
                getNavigation().moveTo(getX() + away.x * 6, getY(), getZ() + away.z * 6, 1.1);
            }
        } else {
            litTicks = 0;
            addEffect(new MobEffectInstance(MobEffects.SPEED, 15, 0, false, false));
            if (tickCount % 4 == 0)
                level.sendParticles(ParticleTypes.SQUID_INK, getX(), getY() + .2, getZ(), 1, .25, .05, .25, .005);
        }
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        boolean hit = super.doHurtTarget(level, target);
        if (hit && target instanceof LivingEntity victim && !lit())
            victim.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 80, 0), this);
        return hit;
    }

    @Override
    public void die(DamageSource source) {
        if (level() instanceof ServerLevel l) {
            l.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 1.2, getZ(), 30, .4, .8, .4, .03);
            l.sendParticles(ParticleTypes.SQUID_INK, getX(), getY() + 1.2, getZ(), 20, .4, .8, .4, .05);
        }
        super.die(source);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.WARDEN_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.PHANTOM_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.SOUL_ESCAPE.value();
    }

    @Override
    public float getVoicePitch() {
        return super.getVoicePitch() * 1.3f;
    }
}
