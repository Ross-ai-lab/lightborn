package lightborn.mixin;

import lightborn.FireSpells;
import lightborn.LightSpells;
import lightborn.LightWards;
import lightborn.WardCombat;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Projectile.class)
abstract class WardProjectileMixin {
    @Inject(method = "setOwner(Lnet/minecraft/world/entity/Entity;)V", at = @At("TAIL"))
    private void lightborn$rememberSanctuary(Entity owner, CallbackInfo ci) {
        var projectile = (Projectile) (Object) this;
        if (!projectile.level().isClientSide()) WardCombat.mark(projectile, owner);
    }

    @Inject(method = "shoot", at = @At("TAIL"))
    private void lightborn$infuseWeaponShot(double x, double y, double z, float speed, float spread, CallbackInfo ci) {
        var shot = (Projectile) (Object) this;
        if (!shot.level().isClientSide()) LightSpells.infuseShot(shot);
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void lightborn$stopAtWard(CallbackInfo ci) {
        var p = (Projectile) (Object) this;
        if (p.level().isClientSide()) return;
        var next = p.position().add(p.getDeltaMovement());
        if (!LightWards.intercept(p, next) && p instanceof AbstractArrow arrow)
            FireSpells.kindleArrow(arrow, p.position(), next);
    }

    @Inject(method = "hitTargetOrDeflectSelf", at = @At("HEAD"), cancellable = true)
    private void lightborn$wardBeforeImpact(HitResult hit, CallbackInfoReturnable<ProjectileDeflection> result) {
        var projectile = (Projectile) (Object) this;
        if (LightWards.intercept(projectile, hit.getLocation())) {
            result.setReturnValue(ProjectileDeflection.NONE);
        } else if (!projectile.level().isClientSide() && projectile instanceof AbstractArrow arrow) {
            FireSpells.kindleArrow(arrow, arrow.position(), hit.getLocation());
        }
    }
}
