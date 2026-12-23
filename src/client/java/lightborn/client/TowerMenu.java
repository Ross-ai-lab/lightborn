package lightborn.client;

import java.util.ArrayList;
import java.util.List;
import lightborn.Siege;
import lightborn.SiegeItem;
import lightborn.SiegeTower;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

/**
 * Every tower of the Crystal Castle on one page, a row for each hero of Dungeon Defenders and the castle's own on top.
 * Point at one to read what it does; a click puts it into the hotbar slot marked below and back into your hand.
 */
final class TowerMenu extends Screen {
    private static final int CELL = 19, NAMES = 62;
    private static final int PALE = 0xFFE9D8FF,
            DIM = 0xFF9C8BB8,
            GOLD = 0xFFFFD86B,
            CYAN = 0xFFB9F5FF,
            RED = 0xFFFF6A5A;
    /** Each hero's own colour, down the side of their row. */
    private static final int[] HUE = {
        0xFF9A6BFF,
        0xFFE0A24A,
        0xFF5E8BFF,
        0xFF7CC75A,
        0xFFFF8C4A,
        0xFF5FE3DA,
        0xFFB45CFF,
        0xFFFF6FA8,
        0xFF9BC46A,
        0xFFFF9AC6,
        0xFFFFE08A
    };

    private final List<List<SiegeTower.Kind>> rows = new ArrayList<>();
    private int slot;

    TowerMenu() {
        super(Component.literal("Choose a tower"));
        for (var hero : SiegeTower.Hero.values()) {
            var row = new ArrayList<SiegeTower.Kind>();
            for (var k : SiegeTower.Kind.values()) if (k.hero == hero) row.add(k);
            rows.add(row);
        }
        var player = Minecraft.getInstance().player;
        int held = player == null ? 1 : player.getInventory().getSelectedSlot();
        slot = held >= 1 && held <= 6 ? held : 1;
    }

    private int across() {
        return 8 * CELL;
    }

    private int panel() {
        return Math.min(196, width - NAMES - across() - 30);
    }

    private int left() {
        return (width - NAMES - across() - panel() - 14) / 2;
    }

    private int top() {
        return Math.max(4, (height - 20 - rows.size() * CELL - 28) / 2);
    }

    private int bar() {
        return top() + 20 + rows.size() * CELL + 5;
    }

    private SiegeTower.Kind at(double mx, double my) {
        int row = (int) Math.floor((my - top() - 20) / CELL), col = (int) Math.floor((mx - left() - NAMES) / CELL);
        if (row < 0 || row >= rows.size() || col < 0 || col >= rows.get(row).size()) return null;
        return rows.get(row).get(col);
    }

    private SiegeTower.Kind holds(int i) {
        var player = Minecraft.getInstance().player;
        return player != null && player.getInventory().getItem(i).getItem() instanceof SiegeItem item
                ? item.tower
                : null;
    }

    private void take(SiegeTower.Kind kind) {
        ClientPlayNetworking.send(new SiegeItem.Pick(slot, kind.ordinal()));
        var player = Minecraft.getInstance().player;
        if (player != null) player.getInventory().setSelectedSlot(slot);
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.2f));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        var kind = at(event.x(), event.y());
        if (kind != null) {
            take(kind);
            onClose();
            return true;
        }
        int i = (int) Math.floor((event.x() - left() - NAMES) / 22.0);
        if (event.y() >= bar() && event.y() < bar() + 22 && i >= 0 && i < 6) {
            slot = i + 1;
            return true;
        }
        return super.mouseClicked(event, twice);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (LightbornClient.castleTowers.matches(event)
                || Minecraft.getInstance().options.keyInventory.matches(event)) {
            onClose();
            return true;
        }
        for (int i = 1; i <= 6; i++)
            if (Minecraft.getInstance().options.keyHotbarSlots[i].matches(event)) {
                slot = i;
                return true;
            }
        return super.keyPressed(event);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partial) {
        g.fill(0, 0, width, height, 0xB00A0614);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partial) {
        int x = left(), y = top(), light = Siege.light(Minecraft.getInstance().player);
        var over = at(mx, my);
        int w = NAMES + across() + panel() + 14, h = bar() + 26 - y;
        g.fill(x - 8, y - 4, x + w, y + h, 0xF0170E28);
        g.fill(x - 8, y - 4, x + w, y - 3, 0xFF9A6BFF);
        g.fill(x - 8, y + h - 1, x + w, y + h, 0xFF4A2C8C);
        g.text(font, getTitle().copy().withStyle(ChatFormatting.BOLD), x, y + 4, GOLD, true);
        String has = light + " Light";
        g.text(font, has, x + NAMES + across() - font.width(has) - 3, y + 4, CYAN, true);
        for (int r = 0; r < rows.size(); r++) {
            int ry = y + 20 + r * CELL;
            var hero = SiegeTower.Hero.values()[r];
            if (r % 2 == 0) g.fill(x - 4, ry, x + NAMES + across(), ry + CELL, 0x24FFFFFF);
            g.fill(x - 4, ry + 1, x - 2, ry + CELL - 1, HUE[r]);
            g.text(font, hero.label, x + 2, ry + 6, over != null && over.hero == hero ? 0xFFFFFFFF : PALE, true);
            for (int c = 0; c < rows.get(r).size(); c++) {
                var kind = rows.get(r).get(c);
                int cx = x + NAMES + c * CELL;
                if (kind == over) g.fill(cx, ry, cx + CELL - 1, ry + CELL - 1, 0x809A6BFF);
                g.item(new ItemStack(SiegeItem.of(kind)), cx + 1, ry + 1);
                if (kind.cost > light) g.fill(cx + 1, ry + 1, cx + 17, ry + 17, 0x90170E28);
            }
        }
        // The six slots it can go to.
        int by = bar();
        g.text(font, "Slot", x + 2, by + 7, DIM, true);
        for (int i = 0; i < 6; i++) {
            int sx = x + NAMES + i * 22;
            g.fill(sx, by, sx + 20, by + 20, i + 1 == slot ? GOLD : 0xFF4A2C8C);
            g.fill(sx + 1, by + 1, sx + 19, by + 19, 0xFF20143A);
            if (holds(i + 1) instanceof SiegeTower.Kind k) g.item(new ItemStack(SiegeItem.of(k)), sx + 2, by + 2);
            ModHud.small(g, font, String.valueOf(i + 2), sx + 13, by + 12, i + 1 == slot ? GOLD : DIM);
        }
        detail(g, over != null ? over : holds(slot), x + NAMES + across() + 10, y + 4, light);
        super.extractRenderState(g, mx, my, partial);
    }

    /** The one pointed at, large, with its price and what it does. */
    private void detail(GuiGraphicsExtractor g, SiegeTower.Kind kind, int x, int y, int light) {
        if (kind == null) return;
        int w = panel() - 6;
        g.pose().pushMatrix();
        g.pose().translate(x + w / 2f - 28, y + 2);
        g.pose().scale(3.5f, 3.5f);
        g.item(new ItemStack(SiegeItem.of(kind)), 0, 0);
        g.pose().popMatrix();
        int ty = y + 64;
        g.text(font, Component.literal(kind.label).withStyle(ChatFormatting.BOLD), x, ty, 0xFFFFFFFF, true);
        g.text(font, kind.hero.label + " · " + kind.sort(), x, ty + 12, HUE[kind.hero.ordinal()], true);
        g.text(font, kind.cost + " Light", x, ty + 26, kind.cost > light ? RED : CYAN, true);
        String units = kind.units + " space";
        g.text(font, units, x + 60, ty + 26, PALE, true);
        int ly = ty + 41;
        for (var line : font.split(Component.literal(kind.about), w)) {
            g.text(font, line, x, ly, PALE, true);
            ly += 10;
        }
        String how = switch (kind.shape) {
            case BODY -> kind.arc < 360 ? "Shoots one way: you choose which." : "Works in every direction.";
            case WALL -> "Three blocks wide.";
            case STRIP -> "Monsters walk over it.";
            case TRAP ->
                kind.health > 0 ? "Works " + kind.health + " times, then needs mending." : "Monsters cannot break it.";
            case AURA -> "Wears out while monsters stand in it.";
            case BEAM -> "Up to 8 blocks long. Longer takes more space.";
        };
        ly += 4;
        for (var line : font.split(Component.literal(how), w)) {
            g.text(font, line, x, ly, DIM, true);
            ly += 10;
        }
        ly += 6;
        for (var line : font.split(Component.literal("Click: put it in slot " + (slot + 1)), w)) {
            g.text(font, line, x, Math.min(ly, bar() + 7), GOLD, true);
            ly += 10;
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
