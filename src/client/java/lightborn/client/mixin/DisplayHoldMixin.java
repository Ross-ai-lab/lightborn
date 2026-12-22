package lightborn.client.mixin;

import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A display piece that holds still is drawn still (owner, 2026-12-22: Fenrir's jaws, the Kraken's arms and the rainbow
 * "twitch like crazy"). A spell poses its pieces every tick and says "start gliding there now" each time. The game sends
 * the word even when the pose is the one the piece already has, and then plays its last move again from the start,
 * twenty times a second. So the word counts only when something about the piece really changed. This covers every spell,
 * old and new, whichever way it poses its pieces.
 */
@Mixin(Display.class)
public abstract class DisplayHoldMixin {
    @Shadow
    private boolean updateStartTick;

    @Shadow
    protected boolean updateRenderState;

    @Inject(method = "tick", at = @At("HEAD"))
    private void lightborn$holdStill(CallbackInfo ci) {
        if (updateStartTick && !updateRenderState) updateStartTick = false;
    }
}
