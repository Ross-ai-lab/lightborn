package lightborn.client;

import lightborn.Wishes;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** The genie's offer: five wishes, one click each. */
public final class WishScreen extends Screen {
    private static final int W = 250, ROW = 26, TOP = 40;
    private final int left, minutes;

    public WishScreen(Wishes.Open open) {
        super(Component.literal("Lamp of Wonders"));
        left = open.left();
        minutes = open.minutes();
    }

    private int x() {
        return (width - W) / 2;
    }

    private int y() {
        return (height - TOP - ROW * Wishes.Wish.values().length - 6) / 2;
    }

    private int over(double mx, double my) {
        if (left <= 0 || mx < x() + 6 || mx >= x() + W - 6) return -1;
        int i = (int) Math.floor((my - y() - TOP) / ROW);
        return i >= 0 && i < Wishes.Wish.values().length && (my - y() - TOP) % ROW < ROW - 3 ? i : -1;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        int x = x(), y = y(), h = TOP + ROW * Wishes.Wish.values().length + 6;
        g.fill(x, y, x + W, y + h, 0xF00E1A30);
        g.fill(x, y, x + W, y + 1, 0xFFFFD86B);
        g.fill(x, y + h - 1, x + W, y + h, 0xFF9A7420);
        var title = Component.literal("What do you wish?").withStyle(ChatFormatting.BOLD);
        g.text(font, title, x + (W - font.width(title)) / 2, y + 8, 0xFFFFD86B, true);
        String say = left > 0
                ? left == 1 ? "One wish left" : left + " wishes left"
                : "The genie sleeps. Next wish in " + minutes + (minutes == 1 ? " minute" : " minutes");
        g.text(font, say, x + (W - font.width(say)) / 2, y + 23, 0xFFB9E4FF, true);
        int on = over(mx, my);
        for (var w : Wishes.Wish.values()) {
            int i = w.ordinal(), ry = y + TOP + i * ROW;
            boolean here = i == on;
            g.fill(x + 6, ry, x + W - 6, ry + ROW - 3, here ? w.hue : 0xFF2C4468);
            g.fill(x + 7, ry + 1, x + W - 7, ry + ROW - 4, here ? 0xFF24406C : 0xFF16263F);
            g.fill(x + 7, ry + 1, x + 10, ry + ROW - 4, w.hue);
            g.text(font, w.label, x + 15, ry + 3, left > 0 ? w.hue : 0xFF7888A0, true);
            g.text(font, w.words, x + 15, ry + 13, left > 0 ? 0xFFE6EEF8 : 0xFF66758C, false);
        }
        super.extractRenderState(g, mx, my, partial);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        int i = over(event.x(), event.y());
        if (i < 0) return super.mouseClicked(event, twice);
        CastlePage.click(1.2f);
        ClientPlayNetworking.send(new Wishes.Make(i));
        onClose();
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (Minecraft.getInstance().options.keyInventory.matches(event)) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partial) {
        g.fill(0, 0, width, height, 0x90060A14);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
