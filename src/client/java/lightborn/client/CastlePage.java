package lightborn.client;

import lightborn.CastleLevels;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/** One page of the castle's menu, with the tabs to the others on top: towers, skills, and the game itself. */
abstract class CastlePage extends Screen {
    static final int PALE = 0xFFE9D8FF, DIM = 0xFF9C8BB8, GOLD = 0xFFFFD86B, CYAN = 0xFFB9F5FF, RED = 0xFFFF6A5A;
    private static final String[] TABS = {"Towers", "Skills", "New game"};
    private static final int TAB = 78;

    private final int page;
    private int tabX, tabY;

    CastlePage(String title, int page) {
        super(Component.literal(title));
        this.page = page;
    }

    static void click(float pitch) {
        Minecraft.getInstance()
                .getSoundManager()
                .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), pitch));
    }

    /** The page's own ground and the tabs over it. */
    void panel(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int mx, int my) {
        g.fill(x0, y0, x1, y1, 0xF0170E28);
        g.fill(x0, y0, x1, y0 + 1, 0xFF9A6BFF);
        g.fill(x0, y1 - 1, x1, y1, 0xFF4A2C8C);
        tabX = x0;
        tabY = y0 - 15;
        var player = Minecraft.getInstance().player;
        int points = player == null ? 0 : CastleLevels.points(player);
        for (int i = 0; i < TABS.length; i++) {
            int x = tabX + i * (TAB + 2);
            boolean here = i == page, over = over(mx, my) == i;
            g.fill(x, tabY, x + TAB, tabY + 15, here ? 0xF0170E28 : over ? 0xE03A2660 : 0xC0221538);
            g.fill(x, tabY, x + TAB, tabY + 1, here ? 0xFF9A6BFF : 0xFF4A2C8C);
            String name = i == 1 && points > 0 ? TABS[i] + " (" + points + ")" : TABS[i];
            g.text(
                    font,
                    name,
                    x + (TAB - font.width(name)) / 2,
                    tabY + 4,
                    here ? 0xFFFFFFFF : i == 1 && points > 0 ? GOLD : DIM,
                    true);
        }
    }

    private int over(double mx, double my) {
        if (my < tabY || my >= tabY + 15 || mx < tabX) return -1;
        int i = (int) ((mx - tabX) / (TAB + 2));
        return i < TABS.length ? i : -1;
    }

    /** A click on another page's tab goes there. */
    boolean tab(double mx, double my) {
        int i = over(mx, my);
        if (i < 0 || i == page) return i >= 0;
        click(1.1f);
        Minecraft.getInstance()
                .gui
                .setScreen(i == 0 ? new TowerMenu() : i == 1 ? new CastleSkillMenu() : new CastleGameMenu());
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (LightbornClient.castleTowers.matches(event)
                || Minecraft.getInstance().options.keyInventory.matches(event)) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partial) {
        g.fill(0, 0, width, height, 0xB00A0614);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
