package lightborn.client;

import lightborn.CastleLevels;
import lightborn.CastleLevels.Skill;
import lightborn.CastlePackets;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** The castle level and its ten skills: a click puts a point in. */
final class CastleSkillMenu extends CastlePage {
    private static final int W = 384, H = 210, CARD_W = 184, CARD_H = 29;

    CastleSkillMenu() {
        super("Skills", 1);
    }

    private int left() {
        return (width - W) / 2;
    }

    private int top() {
        return Math.max(20, (height - H) / 2 + 8);
    }

    private int cardX(int i) {
        return left() + i / 5 * (CARD_W + 8) + 4;
    }

    private int cardY(int i) {
        return top() + 34 + i % 5 * (CARD_H + 3);
    }

    private Skill at(double mx, double my) {
        for (var s : Skill.values()) {
            int x = cardX(s.ordinal()), y = cardY(s.ordinal());
            if (mx >= x && mx < x + CARD_W && my >= y && my < y + CARD_H) return s;
        }
        return null;
    }

    private boolean back(double mx, double my) {
        return mx >= left() + W - 116 && mx < left() + W - 4 && my >= top() + H - 14 && my < top() + H - 2;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        if (tab(event.x(), event.y())) return true;
        var player = Minecraft.getInstance().player;
        if (player == null) return false;
        if (back(event.x(), event.y())) {
            ClientPlayNetworking.send(new CastlePackets.Learn(-1));
            click(.8f);
            return true;
        }
        var skill = at(event.x(), event.y());
        if (skill == null) return super.mouseClicked(event, twice);
        if (CastleLevels.points(player) > 0 && CastleLevels.rank(player, skill) < CastleLevels.MOST)
            ClientPlayNetworking.send(new CastlePackets.Learn(skill.ordinal()));
        else click(.6f);
        return true;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        int x = left(), y = top();
        panel(g, x - 4, y - 4, x + W, y + H, mx, my);
        int xp = CastleLevels.xp(player), level = CastleLevels.level(xp), points = CastleLevels.points(player);
        g.text(
                font,
                Component.literal("Castle level " + level).withStyle(ChatFormatting.BOLD),
                x + 4,
                y + 3,
                GOLD,
                true);
        int into = CastleLevels.into(xp), step = CastleLevels.step(level), wide = W - 12;
        g.fill(x + 4, y + 16, x + 4 + wide, y + 22, 0xFF20143A);
        g.fill(x + 4, y + 16, x + 4 + Math.round(wide * into / (float) step), y + 22, 0xFFFFD86B);
        String to = into + " / " + step;
        g.text(font, to, x + W - 8 - font.width(to), y + 3, DIM, true);
        String have = points == 0
                ? "Every level gives a point"
                : points == 1 ? "1 point: click a skill" : points + " points: click a skill";
        g.text(font, have, x + 4, y + 24, points > 0 ? CYAN : DIM, true);
        var over = at(mx, my);
        for (var s : Skill.values()) {
            int cx = cardX(s.ordinal()), cy = cardY(s.ordinal()), rank = CastleLevels.rank(player, s);
            boolean can = points > 0 && rank < CastleLevels.MOST;
            g.fill(cx, cy, cx + CARD_W, cy + CARD_H, s == over && can ? 0xFF3D2A6B : 0xFF20143A);
            g.fill(cx, cy, cx + 2, cy + CARD_H, s.ordinal() < 6 ? 0xFFE0A24A : 0xFF5E8BFF);
            g.item(ModHud.icon("minecraft:" + s.icon), cx + 5, cy + 6);
            g.text(font, s.label, cx + 26, cy + 3, rank > 0 ? 0xFFFFFFFF : PALE, true);
            ModHud.small(g, font, s.each, cx + 26, cy + 13, DIM);
            for (int i = 0; i < CastleLevels.MOST; i++)
                g.fill(cx + 26 + i * 12, cy + 22, cx + 36 + i * 12, cy + 25, i < rank ? 0xFFFFD86B : 0xFF3A2A58);
            if (can) g.text(font, "+", cx + CARD_W - 13, cy + 10, s == over ? 0xFFFFFFFF : GOLD, true);
            else if (rank == CastleLevels.MOST) ModHud.small(g, font, "full", cx + CARD_W - 20, cy + 12, GOLD);
        }
        boolean hot = back(mx, my);
        ModHud.small(g, font, "Take all points back (free)", x + W - 108, y + H - 11, hot ? 0xFFFFFFFF : DIM);
        ModHud.small(g, font, "Orange helps your towers. Blue helps you.", x + 4, y + H - 11, DIM);
        super.extractRenderState(g, mx, my, partial);
    }
}
