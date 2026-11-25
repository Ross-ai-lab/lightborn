package lightborn.client;

import static lightborn.client.ChestStyle.*;

import java.util.List;
import lightborn.ChestStationWork;
import lightborn.ChestStations.Station;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** A station lives in the same content pane, with exact inventory and chest items available to pick. */
final class ChestStationTab extends ChestTab {
    private static final int INK = 0xFF18130E, BRASS = 0xFF8A643C, OUTLINE = 0xFF4E3B27;
    private static final int COLS = 6;

    private final Station station;
    private final List<String> labels;
    private final int accent, inputCount;
    private ChestStationWork.Show view;
    private Button previous, next, clear, result;
    private EditBox search, name;
    private int slot, page, delay;
    private int pendingAt = -1;
    private String query = "";
    private ItemStack renamedBase = ItemStack.EMPTY;
    private boolean nameDirty;

    ChestStationTab(CollectionScreen screen, Station station, int accent) {
        super(screen);
        this.station = station;
        this.accent = accent;
        labels = ChestStationWork.labels(station);
        inputCount = ChestStationWork.inputCount(station);
    }

    @Override
    void init() {
        search = s.add(new EditBox(font(), 0, 0, 80, 15, Component.literal("Search station items")));
        search.setMaxLength(72);
        search.setHint(Component.literal("Search items"));
        search.setValue(query);
        search.setResponder(text -> {
            query = text;
            page = 0;
            delay = 4;
        });
        previous = button("<", () -> page(-1));
        next = button(">", () -> page(1));
        clear = button("Return", () -> take(slot));
        result = button("Take result", () -> take(inputCount));
        if (station == Station.ANVIL) {
            name = s.add(new EditBox(font(), 0, 0, 80, 15, Component.literal("Item name")));
            name.setMaxLength(50);
            name.setHint(Component.literal("Name"));
            if (view != null && !item(0).isEmpty())
                name.setValue(item(0).getHoverName().getString());
            name.setResponder(text -> {
                nameDirty = true;
                delay = 5;
            });
        }
    }

    private Button button(String label, Runnable action) {
        return s.add(Button.builder(Component.literal(label), b -> action.run())
                .bounds(0, 0, 20, 15)
                .build());
    }

    @Override
    void opened() {
        pendingAt = -1;
        request(ChestStationWork.BROWSE, slot, "", ItemStack.EMPTY);
    }

    @Override
    void tick(int ticks) {
        if (pendingAt >= 0 && ticks - pendingAt > 40) pendingAt = -1;
        if (delay > 0 && --delay != 0) return;
        if (pendingAt >= 0) return;
        if (nameDirty) {
            nameDirty = false;
            request(ChestStationWork.RENAME, slot, "", item(0));
        } else if (ticks % 10 == 0 || view == null || page != view.page())
            request(ChestStationWork.BROWSE, slot, "", ItemStack.EMPTY);
    }

    private void request(int action, int target, String key, ItemStack expected) {
        pendingAt = s.ticks();
        String text = action == ChestStationWork.RENAME && name != null ? name.getValue() : query;
        ClientPlayNetworking.send(
                new ChestStationWork.Ask(s.chest, station.ordinal(), slot, target, action, page, text, key, expected));
    }

    void receive(ChestStationWork.Show response) {
        if (!s.chest.equals(response.chest()) || response.station() != station.ordinal()) return;
        pendingAt = -1;
        view = response;
        if (response.slot() == slot) page = response.page();
        if (name != null && !ItemStack.isSameItemSameComponents(renamedBase, item(0))) {
            renamedBase = item(0).copy();
            name.setValue(
                    renamedBase.isEmpty() ? "" : renamedBase.getHoverName().getString());
            nameDirty = false;
        }
    }

    private ItemStack item(int index) {
        return view == null || index >= view.slots().size()
                ? ItemStack.EMPTY
                : view.slots().get(index);
    }

    private void take(int index) {
        if (pendingAt < 0 && !item(index).isEmpty()) request(ChestStationWork.TAKE, index, "", item(index));
    }

    private void page(int by) {
        if (pendingAt >= 0 || view == null) return;
        int target = Math.clamp(page + by, 0, view.pages() - 1);
        if (target != page) {
            page = target;
            request(ChestStationWork.BROWSE, slot, "", ItemStack.EMPTY);
        }
    }

    private int x() {
        return s.gridX();
    }

    private int y() {
        return s.top() + HEAD;
    }

    private int bottom() {
        return s.top() + s.h() - 12;
    }

    private int split() {
        return x() + s.gridW() / 2;
    }

    private int right() {
        return x() + s.gridW();
    }

    private int tile() {
        int across = (split() - x() - 13) / COLS;
        int down = (bottom() - tileY() - 25) / 4;
        return Math.clamp(Math.min(across, down), 10, 25);
    }

    private int tileX() {
        return x() + (split() - x() - COLS * tile()) / 2;
    }

    private int tileY() {
        return y() + 44;
    }

    private int slotColumns() {
        return labels.size() == 5 ? 3 : labels.size();
    }

    private int slotWidth() {
        return Math.max(20, (right() - split() - 10) / slotColumns());
    }

    private int slotCenter(int index) {
        return split() + 6 + (index % slotColumns()) * slotWidth() + slotWidth() / 2;
    }

    private int slotTop(int index) {
        int offset = name == null ? 7 : 27;
        return y() + offset + index / slotColumns() * 35;
    }

    @Override
    void layout(boolean on) {
        search.visible = previous.visible = next.visible = clear.visible = on;
        result.visible = on && inputCount < labels.size();
        if (name != null) {
            name.visible = on;
            name.active = !item(0).isEmpty();
            name.setWidth(right() - split() - 14);
            name.setPosition(split() + 7, y() + 5);
        }
        if (!on) return;
        search.setWidth(split() - x() - 14);
        search.setPosition(x() + 7, y() + 21);
        previous.setPosition(x() + 7, bottom() - 19);
        next.setPosition(split() - 27, bottom() - 19);
        previous.active = page > 0 && pendingAt < 0;
        next.active = view != null && page + 1 < view.pages() && pendingAt < 0;
        int buttonW = (right() - split() - 18) / (result.visible ? 2 : 1);
        clear.setWidth(buttonW);
        clear.setPosition(split() + 7, bottom() - 19);
        clear.active = pendingAt < 0 && !item(slot).isEmpty();
        result.setWidth(buttonW);
        result.setPosition(right() - buttonW - 7, bottom() - 19);
        result.active = pendingAt < 0 && view != null && view.ready();
    }

    @Override
    void draw(GuiGraphicsExtractor g, int mx, int my) {
        panel(g, x(), y(), split() - 3, bottom());
        panel(g, split() + 1, y(), right(), bottom());
        g.text(font(), labels.get(slot), x() + 8, y() + 7, accent, true);
        for (int i = 0; i < labels.size(); i++) {
            int cx = slotCenter(i), top = slotTop(i);
            frame(g, cx - 10, top + 11, 20, 20, i == slot || i == inputCount && view != null && view.ready());
            var stack = item(i);
            if (!stack.isEmpty()) drawItem(g, stack, cx - 8, top + 13);
            fitCentered(g, labels.get(i), cx, top, slotWidth() - 3, i == slot ? accent : DIM);
            if (!stack.isEmpty() && mx >= cx - 10 && mx < cx + 10 && my >= top + 11 && my < top + 31)
                g.setTooltipForNextFrame(font(), stack, mx, my);
        }
        drawChoices(g, mx, my);
        drawPreview(g);
    }

    private void drawChoices(GuiGraphicsExtractor g, int mx, int my) {
        int tile = tile();
        var choices = view == null || view.slot() != slot ? List.<ChestStationWork.Choice>of() : view.choices();
        String hint = "Click one · Shift-click stack";
        for (int i = 0; i < choices.size(); i++) {
            var choice = choices.get(i);
            int bx = tileX() + i % COLS * tile, by = tileY() + i / COLS * tile;
            boolean hover = mx >= bx && mx < bx + tile - 1 && my >= by && my < by + tile - 1;
            boolean loadable = loadable(choice);
            frame(g, bx, by, tile - 2, tile - 2, hover && loadable);
            if (tile >= 18) {
                int center = (tile - 18) / 2;
                drawItem(g, choice.item(), bx + center, by + center);
            } else {
                g.pose().pushMatrix();
                g.pose().translate(bx + 1, by + 1).scale((tile - 4) / 16f, (tile - 4) / 16f);
                drawItem(g, choice.item(), 0, 0);
                g.pose().popMatrix();
            }
            if (choice.count() <= 0) g.fill(bx + 1, by + 1, bx + tile - 3, by + tile - 3, 0x8D130E09);
            else if (choice.count() > 1 && tile >= 18) {
                String count = Integer.toString(choice.count());
                g.text(font(), count, bx + tile - 3 - font().width(count), by + tile - 10, IVORY, true);
            }
            if (hover) {
                hint = choice.count() <= 0
                        ? "None in inventory or storage"
                        : !loadable
                                ? "Return the loaded item to switch"
                                : choice.key().startsWith("@") ? "From your inventory" : "From Chest storage";
                g.setTooltipForNextFrame(font(), choice.item(), mx, my);
            }
        }
        if (view == null || view.slot() != slot) g.text(font(), "Loading…", x() + 8, tileY() + 6, DIM, false);
        else if (choices.isEmpty()) g.text(font(), "No matching items", x() + 8, tileY() + 6, DIM, false);
        int mid = (x() + split()) / 2;
        int last = view == null ? 1 : view.pages();
        centered(g, (page + 1) + " / " + last, mid, bottom() - 15, DIM);
        if (tileY() + 4 * tile + 10 < bottom() - 25) fitCentered(g, hint, mid, bottom() - 33, split() - x() - 14, DIM);
    }

    private void drawPreview(GuiGraphicsExtractor g) {
        int cx = (split() + right()) / 2;
        int top = slotTop(labels.size() - 1) + 36, floor = bottom() - 45;
        if (floor - top >= 34) {
            float time = (System.nanoTime() % 1_000_000_000_000L) / 1_000_000_000f;
            boolean active = view != null && (view.ready() || view.progress() > 0);
            int ry = floor - Math.min(33, (floor - top) / 2), rgb = accent & 0xFFFFFF;
            int radius = Math.min(26, (floor - top) / 2);
            for (int dy = -radius; dy <= radius; dy++) {
                double strength = 1.0 - (double) (dy * dy) / (radius * radius);
                int w = (int) ((radius + 9) * Math.sqrt(strength));
                if (w > 0)
                    g.fill(cx - w, ry + dy, cx + w, ry + dy + 1, (int) ((active ? 80 : 38) * strength) << 24 | rgb);
            }
            for (int i = 0; i < 7; i++)
                g.fill(cx - 20 - i, floor - 8 + i, cx + 20 + i, floor - 7 + i, 0xFF3B2918 + 0x00070503 * i);
            g.fill(cx - 24, floor - 1, cx + 24, floor, accent);
            ItemStack art =
                    view == null || view.preview().isEmpty() ? station.icon.getDefaultInstance() : view.preview();
            model(g, art, cx, ry, Math.min(100, (floor - top) * 1.5f), time * 13);
            for (int i = 0; i < (active ? 18 : 7); i++) {
                float age = (time * (active ? .92f : .49f) + i * .173f) % 1;
                int px = cx + (int) (Math.sin(i * 2.399963 + age) * (12 + 18 * age));
                int py = floor - 5 - (int) (age * (floor - top - 5));
                int color =
                        (int) ((active ? 235 : 112) * Math.sin(Math.PI * age)) << 24 | (i % 3 == 0 ? 0xFFF1C1 : rgb);
                g.fill(px, py, px + 1, py + 1, color);
                if (active && i % 3 == 0) {
                    g.fill(px - 1, py, px + 2, py + 1, color);
                    g.fill(px, py - 1, px + 1, py + 2, color);
                }
            }
        }
        String status = view == null ? "Loading…" : view.status();
        if (view != null && view.ready() && view.price() >= 0)
            status += view.price() == 0 ? " · Free" : " · " + view.price() + " lapis";
        fitCentered(g, status, cx, bottom() - 32, right() - split() - 12, IVORY);
        if (view != null && (station == Station.FURNACE || station == Station.BREWING)) {
            int left = split() + 7, width = right() - left - 7;
            meter(g, left, bottom() - 42, width, view.progress(), accent);
            meter(g, left, bottom() - 37, width, view.heat(), GOLD);
        }
    }

    private void model(GuiGraphicsExtractor g, ItemStack stack, int x, int y, float scale, float age) {
        var state = new ItemEntityRenderState();
        state.entityType = EntityTypes.ITEM;
        state.count = 1;
        state.ageInTicks = age;
        state.lightCoords = 0xF000F0;
        mc().getItemModelResolver().updateForTopItem(state.item, stack, ItemDisplayContext.GROUND, mc().level, null, 0);
        g.entity(
                state,
                scale,
                new Vector3f(0, .22f, 0),
                new Quaternionf().rotationZ((float) Math.PI).rotateX(-.22f),
                null,
                x - 33,
                y - 32,
                x + 33,
                y + 32);
    }

    static void meter(GuiGraphicsExtractor g, int x, int y, int w, int fraction, int color) {
        g.fill(x, y, x + w, y + 3, SLOT);
        if (fraction > 0) g.fill(x, y, x + Math.max(1, w * fraction / 1000), y + 3, color);
    }

    private void centered(GuiGraphicsExtractor g, String label, int center, int y, int color) {
        g.text(font(), label, center - font().width(label) / 2, y, color, false);
    }

    private void fitCentered(GuiGraphicsExtractor g, String label, int center, int y, int max, int color) {
        int width = font().width(label);
        float scale = Math.min(1f, max / (float) Math.max(1, width));
        g.pose().pushMatrix();
        g.pose().translate(center - width * scale / 2, y).scale(scale, scale);
        g.text(font(), label, 0, 0, color, false);
        g.pose().popMatrix();
    }

    private void drawItem(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {
        g.item(stack, x, y);
        g.itemDecorations(font(), stack, x, y);
    }

    private static void panel(GuiGraphicsExtractor g, int x, int y, int x2, int y2) {
        g.fill(x, y, x2, y2, BRASS);
        g.fillGradient(x + 1, y + 1, x2 - 1, y2 - 1, 0xFF302216, INK);
        g.fill(x + 2, y + 2, x2 - 2, y + 3, 0xFF725233);
    }

    private void frame(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean active) {
        g.fill(x, y, x + w, y + h, active ? accent : OUTLINE);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, INK);
    }

    @Override
    boolean click(double mx, double my, boolean doubleClick) {
        for (int i = 0; i < labels.size(); i++) {
            int cx = slotCenter(i), top = slotTop(i);
            if (mx >= cx - slotWidth() / 2 && mx < cx + slotWidth() / 2 && my >= top && my < top + 31) {
                if (i == inputCount) take(i);
                else if (slot != i) {
                    slot = i;
                    search.setValue("");
                    page = 0;
                    request(ChestStationWork.BROWSE, slot, "", ItemStack.EMPTY);
                }
                return true;
            }
        }
        if (pendingAt >= 0 || view == null || view.slot() != slot) return false;
        int gx = (int) (mx - tileX()), gy = (int) (my - tileY()), tile = tile();
        if (mx < tileX() || my < tileY() || gx >= COLS * tile || gy >= 4 * tile) return false;
        int pick = gx / tile + gy / tile * COLS;
        if (pick < view.choices().size()) {
            var choice = view.choices().get(pick);
            if (loadable(choice))
                request(
                        mc().hasShiftDown() ? ChestStationWork.PUT_STACK : ChestStationWork.PUT,
                        slot,
                        choice.key(),
                        choice.item());
        }
        return true;
    }

    private boolean loadable(ChestStationWork.Choice choice) {
        var current = item(slot);
        return choice.count() > 0 && (current.isEmpty() || ItemStack.isSameItemSameComponents(current, choice.item()));
    }

    @Override
    boolean scroll(double dy) {
        if (dy != 0) page(dy < 0 ? 1 : -1);
        return dy != 0;
    }
}
