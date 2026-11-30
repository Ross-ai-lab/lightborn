package lightborn;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A wolf raised by the Spirit Wolves tome (owner, 2026-11-10): a tame wolf in every way (health, sitting, following,
 * teleporting to you), drawn in glowing spectral blue, that cannot breed and gives up its place in its master's pack
 * when it dies. How many a player may have, and the hunting, live in {@link SummonSpells}.
 */
public class SpiritWolf extends Wolf {
    private static final Fallsounds SILENT_FALL = new Fallsounds(SoundEvents.EMPTY, SoundEvents.EMPTY);

    public SpiritWolf(EntityType<? extends Wolf> type, Level level) {
        super(type, level);
    }

    boolean blocksPunch(Player player) {
        var owner = getOwnerReference();
        return owner != null
                && owner.getUUID().equals(player.getUUID())
                && player.getMainHandItem().isEmpty();
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        if (source.getDirectEntity() instanceof Player player
                && source.is(DamageTypes.PLAYER_ATTACK)
                && blocksPunch(player)) return false;
        return super.hurtServer(level, source, damage);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return isAngry() || getTarget() != null ? SpiritWolfSounds.GROWL : SpiritWolfSounds.AMBIENT;
    }

    @Override
    public int getAmbientSoundInterval() {
        return 300;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return null;
    }

    @Override
    protected boolean shouldPlayLavaHurtSound() {
        return false;
    }

    @Override
    public Fallsounds getFallSounds() {
        return SILENT_FALL;
    }

    @Override
    protected void playBlockFallSound() {}

    @Override
    protected SoundEvent getDeathSound() {
        return SpiritWolfSounds.FADE;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(SpiritWolfSounds.STEP, .17f, 1);
    }

    @Override
    protected SoundEvent getSwimSound() {
        return SpiritWolfSounds.WAKE;
    }

    @Override
    protected SoundEvent getSwimSplashSound() {
        return SpiritWolfSounds.WAKE;
    }

    @Override
    protected SoundEvent getSwimHighSpeedSplashSound() {
        return SpiritWolfSounds.WAKE;
    }

    @Override
    protected void playEntityOnFireExtinguishedSound() {
        playSound(SpiritWolfSounds.WAKE, .28f, .82f);
    }

    @Override
    protected Holder<SoundEvent> getEquipSound(EquipmentSlot slot, ItemStack stack, Equippable equippable) {
        return BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SpiritWolfSounds.ATTUNE);
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        boolean landed = super.doHurtTarget(level, target);
        if (landed) playSound(SpiritWolfSounds.BITE, .48f, getVoicePitch());
        return landed;
    }

    @Override
    public void playSound(SoundEvent event, float volume, float pitch) {
        if (event == SoundEvents.WOLF_ARMOR_DAMAGE
                || event == SoundEvents.WOLF_ARMOR_CRACK
                || event == SoundEvents.WOLF_ARMOR_BREAK.value()
                || event == SoundEvents.ITEM_BREAK.value()) return;
        if (event == SoundEvents.WOLF_SHAKE) event = SpiritWolfSounds.SHAKE;
        if (event == SoundEvents.WOLF_ARMOR_REPAIR || event == SoundEvents.GENERIC_EAT.value())
            event = SpiritWolfSounds.ATTUNE;
        super.playSound(event, volume, pitch);
    }

    @Override
    public boolean canMate(Animal other) {
        return false;
    }

    @Override
    public Wolf getBreedOffspring(ServerLevel level, AgeableMob partner) {
        return null;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        // A wisp of soul fire now and then, on every client that sees it.
        if (level().isClientSide() && random.nextInt(4) == 0) {
            level().addParticle(
                            ParticleTypes.SOUL_FIRE_FLAME, getRandomX(0.6), getRandomY(), getRandomZ(0.6), 0, 0.02, 0);
        }
    }

    @Override
    public void die(DamageSource source) {
        if (level() instanceof ServerLevel level) {
            if (getOwner() instanceof ServerPlayer owner) SummonSpells.unbindWolf(owner, getUUID());
            level.sendParticles(ParticleTypes.SOUL, getX(), getY() + 0.4, getZ(), 16, 0.3, 0.3, 0.3, 0.05);
        }
        super.die(source);
    }
}
