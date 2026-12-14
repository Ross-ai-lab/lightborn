package lightborn.client.mixin;

import lightborn.FormSpells;
import lightborn.MammothFortress;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Intercepts right-click and left-click when aiming at The Temple Mammoth's Living Fortress ({@link MammothFortress}):
 * right-click places blocks on its golden temple floor/roof, uses functional blocks (Crafting Table, Barrel/Chest,
 * Doors, Bed, Bell) or toggles standing still (Crouch + empty hand); left-click breaks placed fortress blocks without
 * punching the mammoth.
 */
@Mixin(Minecraft.class)
public abstract class MammothFortressInputMixin {
    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void lightborn$fortressUse(CallbackInfo ci) {
        var mc = (Minecraft) (Object) this;
        var p = mc.player;
        if (p == null || mc.level == null || FormSpells.form(p) != FormSpells.Form.NONE) return;
        var hit = MammothFortress.pick(p, 6.0);
        if (hit == null) return;
        InteractionHand useHand = null;
        byte kind = MammothFortress.Action.USE;
        ItemStack main = p.getMainHandItem();
        ItemStack off = p.getOffhandItem();
        if (hit.placed() && MammothFortress.isInteractive(hit.state()) && !p.isShiftKeyDown()) {
            useHand = InteractionHand.MAIN_HAND;
        } else if (main.getItem() instanceof BlockItem) {
            useHand = InteractionHand.MAIN_HAND;
        } else if (off.getItem() instanceof BlockItem && main.isEmpty()) {
            useHand = InteractionHand.OFF_HAND;
        } else if (p.isShiftKeyDown() && main.isEmpty()) {
            useHand = InteractionHand.MAIN_HAND;
            kind = MammothFortress.Action.TOGGLE_ANCHOR;
        }
        if (useHand == null) return;
        ClientPlayNetworking.send(new MammothFortress.Action(
                hit.mammoth().getId(),
                kind,
                hit.lx(),
                hit.ly(),
                hit.lz(),
                (byte) hit.face().get3DDataValue(),
                (byte) (useHand == InteractionHand.OFF_HAND ? 1 : 0),
                hit.placed()));
        p.swing(useHand, SwingAnimation.DEFAULT, false);
        ci.cancel();
    }

    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void lightborn$fortressBreak(CallbackInfoReturnable<Boolean> cir) {
        var mc = (Minecraft) (Object) this;
        var p = mc.player;
        if (p == null || mc.level == null || FormSpells.form(p) != FormSpells.Form.NONE) return;
        var hit = MammothFortress.pick(p, 6.0);
        if (hit == null || !hit.placed()) return;
        ClientPlayNetworking.send(new MammothFortress.Action(
                hit.mammoth().getId(),
                MammothFortress.Action.BREAK,
                hit.lx(),
                hit.ly(),
                hit.lz(),
                (byte) hit.face().get3DDataValue(),
                (byte) 0,
                true));
        p.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
        cir.setReturnValue(true);
    }
}
