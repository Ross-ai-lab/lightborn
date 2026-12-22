package lightborn.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import lightborn.BossTrophies;
import lightborn.DragonForm;
import lightborn.Freeze;
import lightborn.Monsters;
import lightborn.Souls;
import lightborn.Spell;
import lightborn.Spellstone;
import lightborn.SpiritWolf;
import lightborn.StaffItem;
import lightborn.StoryBosses;
import lightborn.TomeItem;
import lightborn.WardCombat;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * One choke point for every hit in the game: levelled monsters hit harder (melee, arrows, explosions),
 * bosses past the health cap take proportionally less, Mana Shield soaks part of what a player takes.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Shadow
    protected int useItemRemaining;

    @Inject(method = "updateUsingItem", at = @At("HEAD"))
    private void lightborn$holdGuanyinWithoutUseTimeout(ItemStack stack, CallbackInfo ci) {
        if (useItemRemaining == 1
                && stack.getItem() instanceof StaffItem
                && (Object) this instanceof Player player
                && TomeItem.spellOf(Spellstone.rightClick(player)) == Spell.GUANYIN) useItemRemaining = 2;
    }

    @com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod(method = "heal")
    private void lightborn$payForHealing(
            float amount, com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original) {
        var living = (net.minecraft.world.entity.LivingEntity) (Object) this;
        float health = living.getHealth();
        original.call(amount);
        if (living instanceof net.minecraft.server.level.ServerPlayer player)
            lightborn.SteadyFood.healed(player, living.getHealth() - health);
    }
    /** A broken Light shield blocks nothing until it is mended (owner, 2026-11-20). */
    @Inject(method = "getItemBlockingWith", at = @At("RETURN"), cancellable = true)
    private void lightborn$brokenShield(CallbackInfoReturnable<net.minecraft.world.item.ItemStack> result) {
        var s = result.getReturnValue();
        if (s != null && lightborn.LightGear.broken(s)) result.setReturnValue(null);
    }

    /** The giants speak low and loud (the Giant Zombie sets its own voice). */
    @Inject(method = "getVoicePitch", at = @At("RETURN"), cancellable = true)
    private void lightborn$giantVoice(CallbackInfoReturnable<Float> result) {
        if (lightborn.Giants.is(this) && !((Object) this instanceof lightborn.GiantZombie))
            result.setReturnValue(result.getReturnValue() * .6f);
    }

    @Inject(method = "getSoundVolume", at = @At("RETURN"), cancellable = true)
    private void lightborn$giantVolume(CallbackInfoReturnable<Float> result) {
        if (lightborn.Giants.is(this) && !((Object) this instanceof lightborn.GiantZombie))
            result.setReturnValue(result.getReturnValue() * 1.5f);
    }

    @Inject(method = "hurtServer", at = @At("HEAD"), cancellable = true)
    private void lightborn$noSanctuaryDamage(
            ServerLevel level, DamageSource source, float amount, CallbackInfoReturnable<Boolean> result) {
        if (WardCombat.prevents((LivingEntity) (Object) this, source)) result.setReturnValue(false);
    }

    @Inject(
            method = "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",
            at = @At("HEAD"),
            cancellable = true)
    private void lightborn$noSanctuaryPoison(
            MobEffectInstance effect, Entity source, CallbackInfoReturnable<Boolean> result) {
        if (effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL
                && (WardCombat.blocksEffect((LivingEntity) (Object) this, source)
                        || lightborn.NatureSpells.warded((LivingEntity) (Object) this))) result.setReturnValue(false);
    }

    /** Frozen solid ({@link Freeze}) or a chicken ({@link lightborn.ChickenHex}): vanilla's immobile path skips the whole AI step but keeps knockback and gravity. */
    @Inject(method = "isImmobile", at = @At("RETURN"), cancellable = true)
    private void lightborn$frozenSolid(CallbackInfoReturnable<Boolean> result) {
        var self = (LivingEntity) (Object) this;
        if (!result.getReturnValueZ() && (Freeze.frozen(self) || lightborn.ChickenHex.hexed(self)))
            result.setReturnValue(true);
    }

    /** Spider Form climbs any wall it walks into (both sides: the client moves its own player). */
    @Inject(method = "onClimbable", at = @At("RETURN"), cancellable = true)
    private void lightborn$spiderClimbs(CallbackInfoReturnable<Boolean> result) {
        if (!result.getReturnValueZ() && lightborn.FormSpells.climbs((LivingEntity) (Object) this))
            result.setReturnValue(true);
    }

    @Inject(method = "dropAllDeathLoot", at = @At("HEAD"), cancellable = true)
    private void lightborn$noSummonFarming(ServerLevel level, DamageSource source, CallbackInfo ci) {
        if (Souls.summoned((LivingEntity) (Object) this)) ci.cancel();
    }

    @Inject(method = "playSecondaryHurtSound", at = @At("HEAD"), cancellable = true)
    private void lightborn$silentSpiritWolfDamage(DamageSource source, CallbackInfo ci) {
        if ((Object) this instanceof SpiritWolf) ci.cancel();
    }

    @WrapOperation(
            method = "breakItem",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/Level;playLocalSound(DDDLnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FFZ)V"))
    private void lightborn$silentSpiritWolfArmorBreak(
            Level level,
            double x,
            double y,
            double z,
            SoundEvent sound,
            SoundSource source,
            float volume,
            float pitch,
            boolean fade,
            Operation<Void> original) {
        if (!((Object) this instanceof SpiritWolf)) original.call(level, x, y, z, sound, source, volume, pitch, fade);
    }

    @Inject(method = "canAttack", at = @At("HEAD"), cancellable = true)
    private void lightborn$eclipseTarget(LivingEntity target, CallbackInfoReturnable<Boolean> result) {
        if (Monsters.isMonster((LivingEntity) (Object) this) && BossTrophies.concealed(target))
            result.setReturnValue(false);
    }

    @ModifyVariable(method = "hurtServer", at = @At("HEAD"), argsOnly = true)
    private float lightborn$scaleDamage(float amount, ServerLevel level, DamageSource source) {
        if (DragonForm.safeFall((LivingEntity) (Object) this, source)) return 0;
        LivingEntity self = (LivingEntity) (Object) this;
        float a = Monsters.modifyIncomingDamage(self, level, source, amount);
        // Sentinel's chill, Freedom, the Workbench's guard, Weaken, Fright, Shrinking, Doom, the spider and the blaze
        a = lightborn.SpellSchools.incoming(self, source, a);
        return StoryBosses.incoming(self, source, a);
    }
}
