package lightborn.client;

import lightborn.Relics;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.phys.Vec3;

/**
 * The Feather of Daedalus: a second press of the jump key in the air jumps again, once until the feet touch ground. The
 * client moves its own player, so it jumps here at once and only tells the server, which shows it and forgives the fall.
 */
public final class FeatherJump {
    private FeatherJump() {}

    private static boolean held, spent;
    private static int aloft;

    public static void tick(Minecraft mc) {
        var p = mc.player;
        if (p == null) return;
        boolean down = p.input.keyPresses.jump(), fresh = down && !held;
        held = down;
        if (p.onGround() || p.isInWater() || p.onClimbable() || p.isPassenger()) {
            spent = false;
            aloft = 0;
            return;
        }
        // Not the press that left the ground.
        if (++aloft < 3 || !fresh || spent || p.getAbilities().flying || p.isFallFlying() || p.isSpectator()) return;
        if (p.getItemBySlot(EquipmentSlot.CHEST).has(DataComponents.GLIDER)) return; // Wings open on that key.
        if (!Relics.carries(p, Relics.FEATHER)) return;
        spent = true;
        Vec3 v = p.getDeltaMovement(), look = p.getLookAngle().multiply(1, 0, 1);
        look = look.lengthSqr() < 1e-4 ? Vec3.ZERO : look.normalize();
        double push = p.input.keyPresses.forward() ? .14 : 0;
        p.setDeltaMovement(v.x * 1.1 + look.x * push, .56, v.z * 1.1 + look.z * push);
        p.resetFallDistance();
        ClientPlayNetworking.send(new Relics.Flap());
    }
}
