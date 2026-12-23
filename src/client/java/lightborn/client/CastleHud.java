package lightborn.client;

import lightborn.CastleLevels;
import lightborn.Siege;
import lightborn.SiegeItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** The crystal defence's own display: the Light to spend beside the hotbar, and a price over every tower in it. */
final class CastleHud {
    private CastleHud() {}

    private static final int PALE = 0xFFE9D8FF, GOOD = 0xFFB9F5FF, SHORT = 0xFFFF6A5A;
    /** The amount last drawn and when it changed, for the flash as it goes up. */
    private static int last = -1;

    private static long changed;
    private static boolean gained;

    static void draw(GuiGraphicsExtractor g) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.gui.hud.isHidden()) return;
        Integer light = mc.player.getAttached(Siege.LIGHT);
        if (light == null) return;
        long now = System.currentTimeMillis();
        if (light != last) {
            gained = light > last && last >= 0;
            last = light;
            changed = now;
        }
        int right = g.guiWidth() / 2 + 91, floor = g.guiHeight();
        var icon = ModHud.icon("minecraft:amethyst_shard");
        String text = String.valueOf(light);
        int w = 26 + (int) (mc.font.width(text) * 1.5f), x = right + 8, y = floor - 21;
        g.fill(x, y, x + w, y + 19, 0xB0140A24);
        g.fill(x, y, x + w, y + 1, 0xFF9A6BFF);
        g.fill(x, y + 18, x + w, y + 19, 0xFF4A2C8C);
        g.item(icon, x + 2, y + 1);
        boolean flash = now - changed < 350;
        g.pose().pushMatrix();
        g.pose().translate(x + 20, y + 4);
        g.pose().scale(1.5f, 1.5f);
        g.text(mc.font, text, 0, 0, flash ? (gained ? 0xFFFFFFFF : SHORT) : PALE, true);
        g.pose().popMatrix();
        // The Defense Units: how many are in use, and the room there is; red when it is full.
        Integer units = mc.player.getAttached(Siege.UNITS);
        if (units != null) {
            int used = units / 1000, room = units % 1000;
            String du = "Space " + used + "/" + room;
            int dw = mc.font.width(du) + 8;
            g.fill(x, y - 15, x + dw, y - 2, 0xB0140A24);
            g.fill(x, y - 15, x + dw, y - 14, 0xFF4A2C8C);
            g.fill(x, y - 3, x + Math.round(dw * Math.min(1f, used / (float) Math.max(1, room))), y - 2, 0xFF9A6BFF);
            g.text(mc.font, du, x + 4, y - 12, used >= room ? SHORT : PALE, true);
        }
        String hint = LightbornClient.castleTowers.getTranslatedKeyMessage().getString() + ": all towers";
        ModHud.small(g, mc.font, hint, x, floor - 45, 0xFFB9A7D9);
        // The castle level: a thin bar that fills toward the next one, and a word when a point waits.
        int xp = CastleLevels.xp(mc.player), level = CastleLevels.level(xp), points = CastleLevels.points(mc.player);
        int ly = floor - 61;
        g.fill(x, ly, x + 62, ly + 12, 0xB0140A24);
        g.fill(x, ly + 11, x + 62, ly + 12, 0xFF4A2C8C);
        g.fill(
                x,
                ly + 11,
                x + Math.round(62 * CastleLevels.into(xp) / (float) CastleLevels.step(level)),
                ly + 12,
                0xFFFFD86B);
        g.text(mc.font, "Level " + level, x + 4, ly + 2, PALE, true);
        if (points > 0 && now / 600 % 2 == 0)
            ModHud.small(g, mc.font, points + (points == 1 ? " skill point" : " skill points"), x, ly - 9, 0xFFFFD86B);
        for (int i = 0; i < 9; i++) {
            if (!(mc.player.getInventory().getItem(i).getItem() instanceof SiegeItem item) || item.cost() == 0)
                continue;
            String price = String.valueOf(item.cost());
            int cx = g.guiWidth() / 2 - 90 + i * 20 + 10;
            int tw = Math.round(mc.font.width(price) * .75f);
            ModHud.small(g, mc.font, price, cx + 8 - tw, floor - 10, light >= item.cost() ? GOOD : SHORT);
        }
    }
}
