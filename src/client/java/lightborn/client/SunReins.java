package lightborn.client;

import lightborn.SunChariot.Reins;
import lightborn.SunTeam;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

/** The Sun Chariot's mouse (owner, 2026-12-22): right-click held spurs the horses on, left-click explodes the car. */
public final class SunReins {
    private SunReins() {}

    private static SunTeam team;
    /** The click that cast the chariot is let go before right-click means "faster". */
    private static boolean let;

    static void tick(Minecraft mc) {
        if (mc.player == null || !(mc.player.getVehicle() instanceof SunTeam now)) {
            team = null;
            return;
        }
        if (team != now) let = false;
        team = now;
        boolean down = mc.options.keyUse.isDown() && mc.gui.screen() == null;
        if (!down) let = true;
        boolean spur = down && let;
        if (spur == now.spurred) return;
        now.spurred = spur;
        ClientPlayNetworking.send(new Reins(spur ? Reins.SPUR : Reins.EASE));
    }

    public static boolean riding(Minecraft mc) {
        return mc.player != null && mc.player.getVehicle() instanceof SunTeam;
    }

    public static void explode() {
        ClientPlayNetworking.send(new Reins(Reins.EXPLODE));
    }
}
