package lightborn.client;

import static lightborn.client.ChestStyle.*;

import lightborn.Collection;
import lightborn.Net;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.item.ItemStack;

/** A deposit tray over the Collection with the player's real backpack and hotbar underneath it. */
final class DepositWindow extends ChestTab {
    private boolean open, dragging;
    private int selected = -1;

    DepositWindow(CollectionScreen screen) {
        super(screen);
    }

    boolean isOpen() {
        return open;
    }

    void open() {
        open = true;
        selected = -1;
    }

    void close() {
        open = dragging = false;
        selected = -1;
    }

    private int cell() {
        return Math.clamp((s.screenWidth() - 30) / 9, 14, 22);
    }

    private int width() {
        return cell() * 9 + 24;
    }

    private int height() {
        return cell() * 4 + 82;
    }

    private int left() {
        return (s.screenWidth() - width()) / 2;
    }

    private int top() {
        return (s.screenHeight() - height()) / 2;
    }

    private int x(int slot) {
        return left() + 12 + slot % 9 * cell();
    }

    private int y(int slot) {
        return top() + 60 + (slot < 9 ? 3 * cell() + 5 : (slot - 9) / 9 * cell());
    }

    private boolean contains(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private boolean tray(double mx, double my) {
        return contains(mx, my, left() + 12, top() + 23, width() - 24, 28);
    }

    private ItemStack item(int slot) {
        return slot < 0 ? ItemStack.EMPTY : mc().player.getInventory().getItem(slot);
    }

    private void send(int slot, boolean single) {
        var stack = item(slot);
        if (Collection.depositRoom(mc().player, stack) > 0)
            ClientPlayNetworking.send(new Net.DepositSlot(s.chest, slot, single, stack.copy()));
    }

    boolean click(MouseButtonEvent event) {
        double mx = event.x(), my = event.y();
        if (contains(mx, my, left() + width() - 24, top() + 5, 18, 14)) {
            close();
        } else if (tray(mx, my) && selected >= 0) {
            send(selected, event.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT);
            if (event.button() != com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT) selected = -1;
        } else {
            for (int slot = 0; slot < 36; slot++) {
                if (!contains(mx, my, x(slot), y(slot), cell(), cell())) continue;
                if (mc().hasShiftDown()) {
                    send(slot, false);
                    selected = -1;
                } else {
                    selected = selected == slot || item(slot).isEmpty() ? -1 : slot;
                }
                break;
            }
        }
        return true;
    }

    boolean drag() {
        dragging = selected >= 0;
        return true;
    }

    boolean release(MouseButtonEvent event) {
        if (dragging && tray(event.x(), event.y())) {
            send(selected, event.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT);
            selected = -1;
        }
        dragging = false;
        return true;
    }

    @Override
    void draw(GuiGraphicsExtractor g, int mx, int my) {
        if (item(selected).isEmpty()) selected = -1;
        int x = left(), y = top(), right = x + width(), bottom = y + height();
        g.fill(0, 0, s.screenWidth(), s.screenHeight(), 0x99000000);
        g.fill(x - 2, y - 2, right + 2, bottom + 2, GOLD);
        g.fillGradient(x, y, right, bottom, 0xFF3A2918, 0xFF191209);
        g.text(font(), "Deposit items", x + 12, y + 9, GOLD, true);
        boolean closeHover = contains(mx, my, right - 24, y + 5, 18, 14);
        g.fill(right - 24, y + 5, right - 6, y + 19, closeHover ? 0xFF8D6041 : 0xFF4F3927);
        g.text(font(), "×", right - 18, y + 8, IVORY, false);
        var picked = item(selected);
        int room = Collection.depositRoom(mc().player, picked);
        int rim = tray(mx, my) && room > 0 ? GOLD : 0xFF795635;
        g.fill(x + 12, y + 23, right - 12, y + 51, rim);
        g.fill(x + 13, y + 24, right - 13, y + 50, 0xFF19110B);
        g.item(new ItemStack(lightborn.ModItems.LIGHT_CHEST), x + 17, y + 29);
        String target = picked.isEmpty()
                ? "Drop items here"
                : room == 0
                        ? "This stack cannot be stored"
                        : "Store " + Math.min(room, picked.getCount()) + " × "
                                + picked.getHoverName().getString();
        g.text(
                font(),
                font().plainSubstrByWidth(target, width() - 60),
                x + 39,
                y + 33,
                !picked.isEmpty() && room == 0 ? 0xFFFF9B80 : IVORY,
                false);
        for (int slot = 0; slot < 36; slot++) {
            int sx = x(slot), sy = y(slot);
            boolean hover = contains(mx, my, sx, sy, cell(), cell());
            g.fill(sx, sy, sx + cell() - 1, sy + cell() - 1, slot == selected ? GOLD : hover ? 0xFFAA8051 : 0xFF624624);
            g.fill(sx + 1, sy + 1, sx + cell() - 2, sy + cell() - 2, 0xFF20160F);
            var stack = item(slot);
            if (stack.isEmpty()) continue;
            g.item(stack, sx + (cell() - 16) / 2, sy + (cell() - 16) / 2);
            g.itemDecorations(font(), stack, sx + (cell() - 16) / 2, sy + (cell() - 16) / 2);
            if (hover && picked.isEmpty()) g.setTooltipForNextFrame(font(), stack, mx, my);
        }
        g.text(
                font(),
                font().plainSubstrByWidth("Shift-click stack · Right-click one", width() - 24),
                x + 12,
                bottom - 12,
                DIM,
                false);
        if (!picked.isEmpty()) g.item(picked, mx + 6, my + 6);
    }
}
