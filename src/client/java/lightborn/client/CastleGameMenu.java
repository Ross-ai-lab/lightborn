package lightborn.client;

import lightborn.CastleMap;
import lightborn.CastlePackets;
import lightborn.Siege;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Where a game is chosen: one of the maps, drawn from its own roads, and one of four difficulties. */
final class CastleGameMenu extends CastlePage {
    private static final int W = 404, H = 218, CARD_W = 96, CARD_H = 118;

    private CastleMap map;
    private Siege.Challenge hard;

    CastleGameMenu() {
        super("New game", 2);
        var player = Minecraft.getInstance().player;
        Integer now = player == null ? null : player.getAttached(Siege.GAME);
        map = CastleMap.values()[now == null ? 0 : now / 10];
        hard = Siege.Challenge.values()[now == null ? 1 : now % 10];
    }

    private int left() {
        return (width - W) / 2;
    }

    private int top() {
        return Math.max(20, (height - H) / 2 + 8);
    }

    private int cardX(int i) {
        return left() + 2 + i * (CARD_W + 5);
    }

    private int cardY() {
        return top() + 16;
    }

    private int hardY() {
        return cardY() + CARD_H + 18;
    }

    private int goX() {
        return left() + W - 122;
    }

    private int goY() {
        return top() + H - 26;
    }

    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        double mx = event.x(), my = event.y();
        if (tab(mx, my)) return true;
        for (var m : CastleMap.values())
            if (in(mx, my, cardX(m.ordinal()), cardY(), CARD_W, CARD_H)) {
                map = m;
                click(1.2f);
                return true;
            }
        for (var c : Siege.Challenge.values())
            if (in(mx, my, cardX(c.ordinal()), hardY(), CARD_W, 18)) {
                hard = c;
                click(1.2f);
                return true;
            }
        if (in(mx, my, goX(), goY(), 118, 20)) {
            ClientPlayNetworking.send(new CastlePackets.Begin(map.ordinal(), hard.ordinal()));
            click(1);
            onClose();
            return true;
        }
        return super.mouseClicked(event, twice);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        int x = left(), y = top();
        panel(g, x - 4, y - 4, x + W + 4, y + H, mx, my);
        g.text(font, Component.literal("Where?").withStyle(ChatFormatting.BOLD), x + 3, y + 3, GOLD, true);
        for (var m : CastleMap.values()) card(g, m, cardX(m.ordinal()), cardY(), mx, my);
        g.text(font, Component.literal("How hard?").withStyle(ChatFormatting.BOLD), x + 3, hardY() - 12, GOLD, true);
        for (var c : Siege.Challenge.values()) {
            int cx = cardX(c.ordinal()), cy = hardY();
            boolean on = c == hard, over = in(mx, my, cx, cy, CARD_W, 18);
            g.fill(cx, cy, cx + CARD_W, cy + 18, on ? c.hue : over ? 0xFF6A4FA0 : 0xFF3A2A58);
            g.fill(cx + 1, cy + 1, cx + CARD_W - 1, cy + 17, on ? 0xFF33234F : 0xFF20143A);
            g.text(font, c.label, cx + (CARD_W - font.width(c.label)) / 2, cy + 5, on ? c.hue : PALE, true);
        }
        int ly = hardY() + 22;
        g.text(font, hard.words, x + 3, ly, PALE, true);
        ModHud.small(
                g,
                font,
                "Experience x" + (hard.learning == Math.rint(hard.learning) ? "" + (int) hard.learning : hard.learning),
                x + 3,
                ly + 11,
                DIM);
        ModHud.small(g, font, "A new game takes your towers. Spells, loot and levels stay.", x + 3, goY() + 12, DIM);
        boolean over = in(mx, my, goX(), goY(), 118, 20);
        g.fill(goX(), goY(), goX() + 118, goY() + 20, over ? 0xFFFFD86B : 0xFF9A6BFF);
        g.fill(goX() + 1, goY() + 1, goX() + 117, goY() + 19, over ? 0xFF5A3FA0 : 0xFF3D2A6B);
        String go = "Start";
        g.text(font, go, goX() + (118 - font.width(go)) / 2, goY() + 6, 0xFFFFFFFF, true);
        super.extractRenderState(g, mx, my, partial);
    }

    private void card(GuiGraphicsExtractor g, CastleMap m, int x, int y, int mx, int my) {
        boolean on = m == map, over = in(mx, my, x, y, CARD_W, CARD_H);
        g.fill(x, y, x + CARD_W, y + CARD_H, on ? m.hue : over ? 0xFF6A4FA0 : 0xFF3A2A58);
        g.fill(x + 1, y + 1, x + CARD_W - 1, y + CARD_H - 1, on ? 0xFF33234F : 0xFF20143A);
        // The map itself: a square of ground, its roads, the gates and the crystal.
        int size = 50, ox = x + (CARD_W - size) / 2, oy = y + 5;
        double k = size / 98.0;
        g.fill(ox, oy, ox + size, oy + size, 0xFF000000 | mix(m.hue, .22));
        int road = 0xFF000000 | mix(m.hue, .75);
        for (var lane : m.lanes)
            for (int i = 0; i + 1 < lane.corners(); i++) {
                int x0 = Math.min(lane.x(i), lane.x(i + 1)) - 3, x1 = Math.max(lane.x(i), lane.x(i + 1)) + 3;
                int z0 = Math.min(lane.z(i), lane.z(i + 1)) - 3, z1 = Math.max(lane.z(i), lane.z(i + 1)) + 3;
                g.fill(px(ox, x0, k), px(oy, z0, k), px(ox, x1, k), px(oy, z1, k), road);
            }
        for (var lane : m.lanes) {
            int gx = px(ox, Math.clamp(lane.x(0), -46, 46), k), gz = px(oy, Math.clamp(lane.z(0), -46, 46), k);
            g.fill(gx - 2, gz - 2, gx + 3, gz + 3, 0xFFFF4A4A);
        }
        int cx = px(ox, m.crystalX(), k), cz = px(oy, m.crystalZ(), k);
        g.fill(cx - 3, cz - 3, cx + 4, cz + 4, 0xFFFFFFFF);
        g.fill(cx - 2, cz - 2, cx + 3, cz + 3, 0xFFE58AFF);
        g.text(font, m.label, x + (CARD_W - font.width(m.label)) / 2, y + 59, on ? 0xFFFFFFFF : PALE, true);
        int ly = y + 71;
        for (var line : font.split(Component.literal(m.words), (int) ((CARD_W - 8) / .75))) {
            g.pose().pushMatrix();
            g.pose().translate(x + 5, ly);
            g.pose().scale(.75f, .75f);
            g.text(font, line, 0, 0, DIM, true);
            g.pose().popMatrix();
            ly += 8;
        }
        ly += 1;
        for (var line : font.split(Component.literal(m.tip), (int) ((CARD_W - 8) / .75))) {
            g.pose().pushMatrix();
            g.pose().translate(x + 5, ly);
            g.pose().scale(.75f, .75f);
            g.text(font, line, 0, 0, 0xFFC9B8E8, true);
            g.pose().popMatrix();
            ly += 8;
        }
    }

    private static int px(int from, int at, double k) {
        return from + (int) Math.round((Math.clamp(at, -49, 49) + 49) * k);
    }

    private static int mix(int hue, double share) {
        int out = 0;
        for (int shift = 0; shift <= 16; shift += 8)
            out |= (int) ((hue >> shift & 255) * share + (0x14 * (1 - share))) << shift;
        return out;
    }
}
