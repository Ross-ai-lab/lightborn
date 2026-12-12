package lightborn;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;

/**
 * Lantern Moth (2026-12-12): a night moth as wide as a door, drab dusk-brown with two glowing amber eye-spots on its
 * forewings. It is drawn to light: it finds a player from 24 blocks when they stand in torchlight or hold a light, 14
 * otherwise. It circles its prey, then dives; each bite eats mana, the light a mage carries. When it dies it bursts
 * into glowing dust, and at dawn under open sky it fades away.
 */
public class LanternMoth extends Bat implements Enemy {
    static final int ORBIT_TICKS = 50, DIVE_TICKS = 30, RECOIL = 20;
    static final float MANA_BITE = 8;

    private int phase, phaseTicks;
    private Player prey;

    public LanternMoth(EntityType<? extends Bat> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Bat.createAttributes()
                .add(Attributes.MAX_HEALTH, 14)
                .add(Attributes.ATTACK_DAMAGE, 3)
                .add(Attributes.FOLLOW_RANGE, 24);
    }

    /** Open night sky above the surface, as dark as any monster needs. */
    public static boolean checkSpawnRules(
            EntityType<LanternMoth> type,
            ServerLevelAccessor level,
            EntitySpawnReason reason,
            BlockPos pos,
            RandomSource random) {
        return level.getDifficulty() != Difficulty.PEACEFUL
                && (EntitySpawnReason.isSpawner(reason)
                        || pos.getY() >= 50 && level.canSeeSky(pos) && Monster.isDarkEnoughToSpawn(level, pos, random));
    }

    private static boolean lit(ServerLevel level, Player p) {
        return level.getBrightness(LightLayer.BLOCK, p.blockPosition()) >= 7;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        if (prey == null || !prey.isAlive() || prey.isSpectator() || prey.isCreative() || distanceToSqr(prey) > 900) {
            prey = null;
            for (Player p : level.players()) {
                if (p.isCreative() || p.isSpectator()) continue;
                double range = lit(level, p) ? 24 : 14;
                if (distanceToSqr(p) < range * range && (prey == null || distanceToSqr(p) < distanceToSqr(prey)))
                    prey = p;
            }
            phase = 0;
            phaseTicks = 0;
        }
        if (prey == null) {
            super.customServerAiStep(level);
            return;
        }
        if (isResting()) setResting(false);
        phaseTicks++;
        Vec3 goal;
        double pull, cap;
        if (phase == 0) {
            // Circling: a ring 4.5 blocks round the prey's head, 2.5 above it, fluttering.
            double a = tickCount * .09 + getId();
            goal = prey.getEyePosition().add(Math.cos(a) * 4.5, 2.5 + Math.sin(tickCount * .2) * .5, Math.sin(a) * 4.5);
            pull = .07;
            cap = .45;
            if (phaseTicks > ORBIT_TICKS) next(1);
        } else if (phase == 1) {
            goal = prey.getEyePosition().subtract(0, .3, 0);
            pull = .14;
            cap = .7;
            if (phaseTicks > DIVE_TICKS) next(2);
            else if (distanceToSqr(goal) < 1.8 && !LightWards.shields(level, blockPosition())) bite(level);
        } else {
            goal = position()
                    .add(position()
                            .subtract(prey.position())
                            .multiply(1, 0, 1)
                            .normalize()
                            .scale(3))
                    .add(0, 2, 0);
            pull = .08;
            cap = .45;
            if (phaseTicks > RECOIL) next(0);
        }
        Vec3 to = goal.subtract(position());
        Vec3 dir = to.lengthSqr() < 1e-4 ? Vec3.ZERO : to.normalize();
        float t = tickCount * .5f;
        Vec3 flutter = new Vec3(Math.sin(t) * .04, Math.cos(t * 1.4) * .07, Math.cos(t) * .04);
        Vec3 v = getDeltaMovement().add(dir.scale(pull)).add(flutter);
        if (v.length() > cap) v = v.normalize().scale(cap);
        setDeltaMovement(v);
        setYRot(-(float) Math.toDegrees(Math.atan2(v.x, v.z)));
        yBodyRot = getYRot();
        if (tickCount % 3 == 0)
            level.sendParticles(ParticleTypes.WAX_ON, getX(), getY() + .3, getZ(), 1, .3, .1, .3, 0);
    }

    private void next(int to) {
        phase = to;
        phaseTicks = 0;
    }

    private void bite(ServerLevel level) {
        if (doHurtTarget(level, prey) && prey instanceof ServerPlayer sp) {
            float mana = Progression.mana(sp);
            Progression.setMana(sp, Math.max(0, mana - MANA_BITE));
            level.sendParticles(
                    ParticleTypes.END_ROD, prey.getX(), prey.getY() + 1.2, prey.getZ(), 10, .3, .4, .3, .04);
            level.playSound(
                    null, getX(), getY(), getZ(), SoundEvents.AMETHYST_BLOCK_HIT, SoundSource.HOSTILE, .6f, 1.6f);
        }
        next(2);
    }

    @Override
    public void tick() {
        super.tick();
        if (level() instanceof ServerLevel l
                && isAlive()
                && l.isBrightOutside()
                && l.canSeeSky(blockPosition())
                && random.nextInt(60) == 0) {
            // Dawn: it fades into motes rather than burning.
            dust(l, 18);
            discard();
        }
    }

    private void dust(ServerLevel level, int count) {
        level.sendParticles(ParticleTypes.END_ROD, getX(), getY() + .4, getZ(), count, .5, .35, .5, .03);
        level.sendParticles(ParticleTypes.WAX_ON, getX(), getY() + .4, getZ(), count, .6, .4, .6, .1);
    }

    @Override
    public void die(DamageSource source) {
        if (level() instanceof ServerLevel l) dust(l, 30);
        super.die(source);
    }

    @Override
    public SoundEvent getAmbientSound() {
        return SoundEvents.BAT_AMBIENT;
    }

    @Override
    public float getVoicePitch() {
        return super.getVoicePitch() * .6f;
    }
}
