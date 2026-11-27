package lightborn.client;

import static lightborn.client.ChestStyle.*;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import lightborn.ChestSalvage;
import lightborn.Collection;
import lightborn.ModItems;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** A single picker for both stores, with an exact variant preview before accepting an exchange. */
final class SalvageTab extends ChestTab {
    private static final int COLS = 4, CELL = 22;
    private Button exchange, keep, previous, next;
    private EditBox search;
    private ItemStack selected = ItemStack.EMPTY, confirmed = ItemStack.EMPTY;
    private List<ItemStack> choices = List.of();
    private int page;

    SalvageTab(CollectionScreen screen) {
        super(screen);
    }

    @Override
    void init() {
        exchange = button("Salvage gear", this::exchange, 110);
        keep = button("Keep gear", () -> confirmed = ItemStack.EMPTY, 76);
        previous = button("<", () -> page = Math.max(0, page - 1), 18);
        next = button(">", () -> page = Math.min(pages() - 1, page + 1), 18);
        search = s.add(new EditBox(font(), 0, 0, 80, 16, Component.literal("Search gear")));
        search.setHint(Component.literal("Search gear"));
        search.setMaxLength(60);
        search.setResponder(query -> {
            page = 0;
            refresh();
        });
    }

    private Button button(String label, Runnable action, int width) {
        return s.add(Button.builder(Component.literal(label), b -> action.run())
                .bounds(0, 0, width, 16)
                .build());
    }

    @Override
    void opened() {
        confirmed = ItemStack.EMPTY;
        if (search != null) refresh();
    }

    @Override
    void tick(int ticks) {
        refresh();
    }

    private void refresh() {
        if (mc().player == null) return;
        String query = search.getValue().strip().toLowerCase(Locale.ROOT);
        var merged = new ArrayList<ItemStack>();
        var player = mc().player;
        for (var stack : Collection.storage(player)) add(merged, stack);
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++)
            add(merged, player.getInventory().getItem(slot));
        if (!selected.isEmpty()
                && merged.stream().noneMatch(stack -> ItemStack.isSameItemSameComponents(stack, selected))) {
            selected = ItemStack.EMPTY;
            confirmed = ItemStack.EMPTY;
        }
        merged.removeIf(stack ->
                !stack.getHoverName().getString().toLowerCase(Locale.ROOT).contains(query)
                        && !Collection.idOf(stack.getItem()).contains(query));
        merged.sort(
                Comparator.comparing(stack -> stack.getHoverName().getString().toLowerCase(Locale.ROOT)));
        choices = merged;
        page = Math.min(page, pages() - 1);
    }

    private static void add(List<ItemStack> choices, ItemStack item) {
        if (ChestSalvage.value(item) == 0) return;
        for (var stack : choices) {
            if (!ItemStack.isSameItemSameComponents(stack, item)) continue;
            stack.grow(item.getCount());
            return;
        }
        choices.add(item.copy());
    }

    private void exchange() {
        refresh();
        if (selected.isEmpty()) return;
        if (ItemStack.matches(confirmed, selected)) {
            ClientPlayNetworking.send(new ChestSalvage.Give(s.chest, confirmed));
            selected = ItemStack.EMPTY;
            confirmed = ItemStack.EMPTY;
        } else confirmed = selected.copy();
    }

    private int top() {
        return s.top() + HEAD + 19;
    }

    private int bottom() {
        return s.top() + s.h() - 10;
    }

    private int divider() {
        return s.gridX() + Math.max(COLS * CELL + 12, Math.min(126, s.gridW() / 3));
    }

    private int gridX() {
        return (s.gridX() + divider() - COLS * CELL) / 2;
    }

    private int gridY() {
        return top() + 27;
    }

    private int pageSize() {
        return COLS * Math.max(1, (bottom() - 25 - gridY()) / CELL);
    }

    private int pages() {
        return Math.max(1, (choices.size() + pageSize() - 1) / pageSize());
    }

    @Override
    void layout(boolean on) {
        exchange.visible = previous.visible = next.visible = on;
        search.setVisible(on);
        search.active = on;
        keep.visible = on && !confirmed.isEmpty();
        if (!on) {
            if (search.isFocused()) search.setFocused(false);
            return;
        }
        int x = s.gridX(), right = x + s.gridW(), center = (divider() + right) / 2;
        int buttonY = bottom() - 21;
        search.setPosition(x + 5, top() + 5);
        search.setWidth(divider() - x - 10);
        previous.setPosition(x + 5, buttonY);
        next.setPosition(divider() - 23, buttonY);
        previous.active = page > 0;
        next.active = page + 1 < pages();
        exchange.active = !selected.isEmpty();
        exchange.setMessage(Component.literal(keep.visible ? "Confirm salvage" : "Salvage gear"));
        int area = right - divider() - 12, actionWidth = Math.min(110, keep.visible ? (area - 4) * 3 / 5 : area);
        exchange.setWidth(actionWidth);
        exchange.setPosition(keep.visible ? center + area / 2 - actionWidth : center - actionWidth / 2, buttonY);
        if (keep.visible) {
            keep.setWidth(Math.min(76, area - actionWidth - 4));
            keep.setPosition(center - area / 2, buttonY);
        }
    }

    private void centered(GuiGraphicsExtractor g, String label, int x, int y, int color) {
        g.text(font(), label, x - font().width(label) / 2, y, color, false);
    }

    @Override
    void draw(GuiGraphicsExtractor g, int mx, int my) {
        int x = s.gridX(), right = x + s.gridW(), d = divider(), center = (d + right) / 2;
        int mid = (top() + bottom() - 20) / 2;
        g.fill(x, top(), right, bottom(), 0xFF76634D);
        g.fillGradient(x + 1, top() + 1, right - 1, bottom() - 1, 0xFF352D28, 0xFF19130E);
        g.fill(x + 1, top() + 1, d, bottom() - 1, 0xFF1A1510);
        g.fill(d, top(), d + 1, bottom(), 0xFF76634D);
        centered(g, (page + 1) + " / " + pages(), (x + d) / 2, bottom() - 17, DIM);
        if (choices.isEmpty()) centered(g, "No eligible gear", (x + d) / 2, gridY() + 7, DIM);
        ItemStack hover = ItemStack.EMPTY;
        for (int i = 0; i < pageSize() && page * pageSize() + i < choices.size(); i++) {
            var item = choices.get(page * pageSize() + i);
            int gx = gridX() + i % COLS * CELL, gy = gridY() + i / COLS * CELL;
            boolean active = ItemStack.isSameItemSameComponents(item, selected);
            g.fill(gx, gy, gx + CELL - 2, gy + CELL - 2, active ? GOLD : 0xFF695135);
            g.fill(gx + 1, gy + 1, gx + CELL - 3, gy + CELL - 3, 0xFF21180F);
            g.item(item, gx + 2, gy + 2);
            g.itemDecorations(font(), item, gx + 2, gy + 2);
            if (mx >= gx && mx < gx + CELL - 2 && my >= gy && my < gy + CELL - 2) hover = item;
        }
        int pays = ChestSalvage.value(selected), gap = Math.min(57, (right - d) / 4);
        for (int pedestal : new int[] {center - gap, center + gap}) {
            g.fillGradient(pedestal - 22, mid + 18, pedestal + 22, mid + 27, 0xFFAD8754, 0xFF412D1C);
            g.fill(pedestal - 19, mid + 18, pedestal + 19, mid + 19, GOLD);
        }
        String name = selected.isEmpty()
                ? "Pick gear to salvage"
                : selected.getHoverName().getString();
        centered(g, font().plainSubstrByWidth(name, right - d - 14), center, top() + 14, IVORY);
        if (pays > 0) {
            icon(g, selected, center - gap, mid);
            icon(g, new ItemStack(ModItems.SPARK), center + gap, mid);
            centered(g, "→", center, mid - 3, GOLD);
            centered(g, "+" + pays + (pays == 1 ? " Spark" : " Sparks"), center + gap, mid + 32, GOLD);
        }
        String note = !confirmed.isEmpty() ? "This piece will be gone for good" : "Inventory + Chest of Light";
        centered(g, font().plainSubstrByWidth(note, right - d - 12), center, bottom() - 34, DIM);
        if (!hover.isEmpty()) g.setTooltipForNextFrame(font(), hover, mx, my);
    }

    @Override
    boolean click(double mx, double my, boolean doubleClick) {
        if (mx < gridX() || mx >= gridX() + COLS * CELL || my < gridY() || my >= gridY() + pageSize() / COLS * CELL)
            return false;
        int index = page * pageSize() + (int) (my - gridY()) / CELL * COLS + (int) (mx - gridX()) / CELL;
        if (index >= choices.size()) return false;
        selected = choices.get(index).copyWithCount(1);
        confirmed = ItemStack.EMPTY;
        return true;
    }

    private void icon(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {
        g.pose().pushMatrix();
        g.pose().translate(x - 16, y - 16);
        g.pose().scale(2);
        g.item(stack, 0, 0);
        g.pose().popMatrix();
    }
}
