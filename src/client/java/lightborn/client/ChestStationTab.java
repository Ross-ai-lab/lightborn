package lightborn.client;

import static lightborn.client.ChestStyle.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import lightborn.ChestStationWork;
import lightborn.ChestStations.Station;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The shared half of the Furnace, Anvil, Smithing and Brewing tabs: the item picker on the left (exact stacks from the
 * bag and the Chest's storage), the talk with the server, and the slot clicks. Each station draws its own workbench on
 * the right ({@link FurnaceTab}, {@link AnvilTab}, {@link SmithingTab}, {@link BrewingTab}; owner, 2026-11-25: one
 * template for all four was unreadable).
 */
abstract class ChestStationTab extends ChestTab {
    static final int INK = 0xFF18130E, BRASS = 0xFF8A643C, OUTLINE = 0xFF4E3B27, WELL = 0xFF0E0B08;
    static final int GREEN = 0xFF9BE58A, RED = 0xFFFF8A7A;
    private static final int COLS = 4, ROWS = 6;

    final Station station;
    final List<String> labels;
    final int accent, inputCount;
    ChestStationWork.Show view;
    private Button previous, next;
    private EditBox search;
    int slot;
    private int page, delay;
    private int lastInput = -1, lastInputTick;
    /** The tick a player's own action (load, take, rename) was sent; -1 when none waits. Polls never set it. */
    int busyAt = -1;

    private String query = "";
    private long burstAt = Long.MIN_VALUE;
    private int burstX, burstY;

    static ChestStationTab create(CollectionScreen screen, Station station, int accent) {
        return switch (station) {
            case FURNACE -> new FurnaceTab(screen, accent);
            case ANVIL -> new AnvilTab(screen, accent);
            case SMITHING -> new SmithingTab(screen, accent);
            case BREWING -> new BrewingTab(screen, accent);
            case GRINDSTONE, CARTOGRAPHY, ENCHANTING -> new UtilityStationTab(screen, station, accent);
            default -> throw new IllegalArgumentException(station.name());
        };
    }

    ChestStationTab(CollectionScreen screen, Station station, int accent) {
        super(screen);
        this.station = station;
        this.accent = accent;
        labels = ChestStationWork.labels(station);
        inputCount = ChestStationWork.inputCount(station);
    }

    // ---------------------------------------------------------------- what each station decides

    /** Slot {@code i}'s square on the workbench: x, y and size. */
    abstract int[] box(int i);

    /**
     * Draws the station's workbench (backdrop, slots, result and words) right of the picker. There are no Return or
     * Take buttons (owner, 2026-11-25): a double-click returns an input, a click takes a result.
     */
    abstract void drawBench(GuiGraphicsExtractor g, int mx, int my);

    // ---------------------------------------------------------------- server

    @Override
    void init() {
        search = s.add(new EditBox(font(), 0, 0, 80, 14, Component.literal("Search station items")));
        search.setMaxLength(72);
        search.setHint(Component.literal("Search"));
        search.setValue(query);
        search.setResponder(text -> {
            query = text;
            page = 0;
            delay = 4;
        });
        previous = button("<", () -> page(-1));
        next = button(">", () -> page(1));
    }

    private Button button(String label, Runnable action) {
        return s.add(Button.builder(Component.literal(label), b -> action.run())
                .bounds(0, 0, 20, 15)
                .build());
    }

    @Override
    void opened() {
        busyAt = -1;
        lastInput = -1;
        browse();
    }

    @Override
    void tick(int ticks) {
        if (busyAt >= 0 && ticks - busyAt > 40) busyAt = -1;
        if (delay > 0 && --delay == 0) browse();
        // A quiet refresh twice a second follows the furnace's and brewing stand's progress. It never touches the
        // buttons (owner, 2026-11-25: they flashed because every refresh greyed them out until its answer came).
        else if (ticks % 10 == 0 && busyAt < 0) browse();
    }

    void browse() {
        send(ChestStationWork.BROWSE, slot, "", ItemStack.EMPTY);
    }

    /** A player's own action: it waits for its answer before another is sent. */
    void act(int action, int target, String key, ItemStack expected) {
        if (busyAt >= 0) return;
        busyAt = s.ticks();
        send(action, target, key, expected);
    }

    /** The text an action carries: the picker's search, or the Anvil's new name for a rename. */
    String sentText(int action) {
        return query;
    }

    private void send(int action, int target, String key, ItemStack expected) {
        ClientPlayNetworking.send(new ChestStationWork.Ask(
                s.chest, station.ordinal(), slot, target, action, page, sentText(action), key, expected));
    }

    void receive(ChestStationWork.Show response) {
        if (!s.chest.equals(response.chest()) || response.station() != station.ordinal()) return;
        busyAt = -1;
        view = response;
        // Only a page the server had to clamp moves the pager; a late refresh never pulls it back a page.
        if (response.slot() == slot && page >= response.pages()) page = response.page();
    }

    ItemStack item(int index) {
        return view == null || index >= view.slots().size()
                ? ItemStack.EMPTY
                : view.slots().get(index);
    }

    /** What the station will make from slot {@code index}'s side (see {@code ChestStationWork.Work.previews}). */
    ItemStack made(int index) {
        return view == null || index >= view.previews().size()
                ? ItemStack.EMPTY
                : view.previews().get(index);
    }

    void take(int index) {
        if (item(index).isEmpty()) return;
        if (index >= inputCount) burst(index);
        act(ChestStationWork.TAKE, index, "", item(index));
    }

    void burst(int index) {
        int[] b = box(index);
        burstAt = System.nanoTime();
        burstX = b[0] + b[2] / 2;
        burstY = b[1] + b[2] / 2;
    }

    private void page(int by) {
        if (view == null) return;
        int target = Math.clamp(page + by, 0, view.pages() - 1);
        if (target != page) {
            page = target;
            browse();
        }
    }

    private void select(int index) {
        slot = index;
        search.setValue("");
        page = 0;
        browse();
    }

    // ---------------------------------------------------------------- geometry

    int x() {
        return s.gridX();
    }

    int y() {
        int code = switch (station) {
            case ANVIL -> CollectionScreen.ANVIL;
            case SMITHING -> CollectionScreen.SMITHING;
            case GRINDSTONE -> CollectionScreen.GRINDSTONE;
            case CARTOGRAPHY -> CollectionScreen.CARTOGRAPHY;
            default -> 0;
        };
        return s.top() + HEAD + s.pageHeader(code);
    }

    int bottom() {
        return s.top() + s.h() - 12;
    }

    int right() {
        return x() + s.gridW();
    }

    private int tile() {
        return Math.clamp((bottom() - tileY() - 24) / ROWS, 12, 24);
    }

    private int tileX() {
        return x() + 7;
    }

    private int tileY() {
        return y() + 36;
    }

    int pickerRight() {
        return tileX() + COLS * tile() + 6;
    }

    /** The workbench: everything right of the picker, above the buttons. */
    int bx0() {
        return pickerRight() + 4;
    }

    int bx1() {
        return right();
    }

    int by0() {
        return y();
    }

    int by1() {
        return bottom() - 4;
    }

    int bw() {
        return bx1() - bx0();
    }

    /** A design-height position on the bench: squeezed on a short window, centred with room to spare. */
    int v(int design, int height) {
        int room = by1() - by0();
        if (room >= height) return by0() + (room - height) / 3 + design;
        return by0() + design * room / height;
    }

    // ---------------------------------------------------------------- frame

    @Override
    void layout(boolean on) {
        search.visible = previous.visible = next.visible = on;
        if (!on) {
            if (search.isFocused()) search.setFocused(false);
            return;
        }
        search.setWidth(pickerRight() - x() - 12);
        search.setPosition(x() + 6, y() + 18);
        previous.setWidth(18);
        next.setWidth(18);
        previous.setPosition(x() + 5, bottom() - 18);
        next.setPosition(pickerRight() - 23, bottom() - 18);
        previous.active = view != null && page > 0;
        next.active = view != null && page + 1 < view.pages();
    }

    @Override
    void draw(GuiGraphicsExtractor g, int mx, int my) {
        drawPicker(g, mx, my);
        drawBench(g, mx, my);
        drawBurst(g);
    }

    private void drawPicker(GuiGraphicsExtractor g, int mx, int my) {
        int x = x(), r = pickerRight(), b = bottom();
        g.fill(x, y(), r, b, BRASS);
        g.fillGradient(x + 1, y() + 1, r - 1, b - 1, 0xFF2B2016, INK);
        g.text(
                font(),
                font().plainSubstrByWidth("Pick " + labels.get(slot).toLowerCase(java.util.Locale.ROOT), r - x - 12),
                x + 6,
                y() + 6,
                accent,
                true);
        int tile = tile();
        var choices = view == null || view.slot() != slot ? List.<ChestStationWork.Choice>of() : view.choices();
        for (int i = 0; i < COLS * ROWS; i++) {
            int bx = tileX() + i % COLS * tile, by = tileY() + i / COLS * tile;
            var choice = i < choices.size() ? choices.get(i) : null;
            boolean hover = mx >= bx && mx < bx + tile - 1 && my >= by && my < by + tile - 1;
            boolean loadable = choice != null && loadable(choice);
            g.fill(bx, by, bx + tile - 2, by + tile - 2, hover && loadable ? accent : OUTLINE);
            g.fill(bx + 1, by + 1, bx + tile - 3, by + tile - 3, choice == null ? 0xFF15110C : WELL);
            if (choice == null) continue;
            stack(g, choice.item(), bx + 1, by + 1, tile - 4, tile >= 18);
            if (choice.count() <= 0) g.fill(bx + 1, by + 1, bx + tile - 3, by + tile - 3, 0xA0130E09);
            else if (choice.count() > 1 && tile >= 18) {
                String count = Integer.toString(choice.count());
                g.text(font(), count, bx + tile - 3 - font().width(count), by + tile - 11, IVORY, true);
            }
            // A gold corner: kept in the Chest of Light rather than carried.
            if (inChest(choice)) g.fill(bx + 2, by + 2, bx + 4, by + 4, GOLD);
            if (hover) {
                var lines = new ArrayList<>(Screen.getTooltipFromItem(mc(), choice.item()));
                String where = choice.count() <= 0
                        ? "You have none"
                        : !loadable
                                ? "Return the loaded item first"
                                : (choice.key().equals(ChestStationWork.FROM_BAG)
                                                ? "In your bag"
                                                : choice.key().equals(ChestStationWork.FROM_CHEST)
                                                        ? "In the Chest of Light"
                                                        : "In the Chest of Light and your bag")
                                        + " · click adds 1, shift-click a stack";
                lines.add(Component.literal(where).withStyle(ChatFormatting.GRAY));
                g.setTooltipForNextFrame(font(), lines, Optional.empty(), mx, my);
            }
        }
        String empty = view == null || view.slot() != slot ? "Loading…" : choices.isEmpty() ? "Nothing fits" : "";
        if (!empty.isEmpty()) centered(g, empty, (x + r) / 2, tileY() + tile / 2 - 4, DIM);
        int pages = view == null ? 1 : view.pages();
        centered(g, (page + 1) + " / " + pages, (x + r) / 2, b - 14, DIM);
    }

    private static boolean inChest(ChestStationWork.Choice choice) {
        return choice.count() > 0
                && (choice.key().equals(ChestStationWork.FROM_CHEST)
                        || choice.key().equals(ChestStationWork.FROM_BOTH));
    }

    private boolean loadable(ChestStationWork.Choice choice) {
        var current = item(slot);
        return choice.count() > 0 && (current.isEmpty() || ItemStack.isSameItemSameComponents(current, choice.item()));
    }

    // ---------------------------------------------------------------- drawing kit

    /** A slot square with its item, lit when it is the one being picked for or {@code lit}; hover shows its tooltip. */
    void slot(GuiGraphicsExtractor g, int i, int edge, boolean lit, int mx, int my) {
        int[] b = box(i);
        int x = b[0], y = b[1], size = b[2];
        boolean picking = i == slot && i < inputCount;
        boolean hover = mx >= x - 1 && mx < x + size + 1 && my >= y - 1 && my < y + size + 1;
        g.fill(x - 1, y - 1, x + size + 1, y + size + 1, picking || lit ? accent : hover ? 0xFF8C7A5C : edge);
        g.fill(x, y, x + size, y + size, WELL);
        g.fill(x, y, x + size, y + 1, 0xFF050403);
        g.fill(x + 1, y + size - 1, x + size - 1, y + size, 0x30FFFFFF);
        if (picking) {
            // A small notch under the slot: the picker is choosing for this one.
            g.fill(x + size / 2 - 2, y + size + 2, x + size / 2 + 3, y + size + 3, accent);
            g.fill(x + size / 2 - 1, y + size + 3, x + size / 2 + 2, y + size + 4, accent);
        }
        var stack = item(i);
        if (!stack.isEmpty()) stack(g, stack, x + 2, y + 2, size - 4, true);
        if (hover && !stack.isEmpty()) {
            var lines = new ArrayList<>(Screen.getTooltipFromItem(mc(), stack));
            lines.add(Component.literal(i < inputCount ? "Double-click to put it back" : "Click to take it")
                    .withStyle(ChatFormatting.GRAY));
            g.setTooltipForNextFrame(font(), lines, Optional.empty(), mx, my);
        }
    }

    /** An item fitted to a square of {@code size}, with its count and durability bar. */
    void stack(GuiGraphicsExtractor g, ItemStack stack, int x, int y, int size, boolean decorations) {
        if (size == 16) {
            g.item(stack, x, y);
            if (decorations) g.itemDecorations(font(), stack, x, y);
            return;
        }
        g.pose().pushMatrix();
        g.pose().translate(x, y).scale(size / 16f, size / 16f);
        g.item(stack, 0, 0);
        if (decorations) g.itemDecorations(font(), stack, 0, 0);
        g.pose().popMatrix();
    }

    /** A faded item: what a slot expects, or what will come out. */
    void ghost(GuiGraphicsExtractor g, ItemStack stack, int x, int y, int size, int veil) {
        stack(g, stack, x, y, size, false);
        g.fill(x, y, x + size, y + size, veil);
    }

    /** A turning 3D item, as an item lying in the world, lit full bright, inside the given box. */
    void model(GuiGraphicsExtractor g, ItemStack stack, int cx, int cy, int half, float scale) {
        float age = (System.nanoTime() % 1_000_000_000_000L) / 1_000_000_000f * 13;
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
                cx - half,
                cy - half,
                cx + half,
                cy + half);
    }

    /** A pixel arrow pointing right, filled from the left by {@code fraction} of 1000. */
    void arrowRight(GuiGraphicsExtractor g, int x0, int x1, int y, int fraction, int empty, int full) {
        int head = 5, shaft = x1 - head;
        g.fill(x0, y - 1, shaft, y + 2, empty);
        for (int i = 0; i < head; i++) g.fill(shaft + i, y - head + 1 + i, shaft + i + 1, y + head - i, empty);
        int fill = x0 + (x1 - x0) * Math.clamp(fraction, 0, 1000) / 1000;
        g.fill(x0, y - 1, Math.min(fill, shaft), y + 2, full);
        for (int i = 0; i < head && shaft + i < fill; i++)
            g.fill(shaft + i, y - head + 1 + i, shaft + i + 1, y + head - i, full);
    }

    /** A pixel arrow pointing down, filled from the top by {@code fraction} of 1000. */
    void arrowDown(GuiGraphicsExtractor g, int x, int y0, int y1, int fraction, int empty, int full) {
        int head = 4, shaft = y1 - head;
        int fill = y0 + (y1 - y0) * Math.clamp(fraction, 0, 1000) / 1000;
        g.fill(x - 1, y0, x + 2, shaft, empty);
        if (fill > y0) g.fill(x - 1, y0, x + 2, Math.min(fill, shaft), full);
        for (int i = 0; i < head; i++)
            g.fill(x - head + 1 + i, shaft + i, x + head - i, shaft + i + 1, shaft + i < fill ? full : empty);
    }

    void centered(GuiGraphicsExtractor g, String label, int center, int y, int color) {
        g.text(font(), label, center - font().width(label) / 2, y, color, false);
    }

    /** Centred text, shrunk to fit {@code max} when it is wider. */
    void fitCentered(GuiGraphicsExtractor g, String label, int center, int y, int max, int color) {
        int width = font().width(label);
        float scale = Math.min(1f, max / (float) Math.max(1, width));
        g.pose().pushMatrix();
        g.pose().translate(center - width * scale / 2, y).scale(scale, scale);
        g.text(font(), label, 0, 0, color, false);
        g.pose().popMatrix();
    }

    /** Wrapped left-aligned text; returns the y under it. */
    int wrap(GuiGraphicsExtractor g, String text, int x, int y, int width, int color, int maxLines) {
        var lines = font().split(Component.literal(text), width);
        for (int i = 0; i < Math.min(maxLines, lines.size()); i++) {
            g.text(font(), lines.get(i), x, y, color, false);
            y += 10;
        }
        return y;
    }

    /** The bench's border in the station's colour. */
    void rim(GuiGraphicsExtractor g, int dark) {
        g.fill(bx0(), by0(), bx1(), bottom(), dark);
        g.fill(bx0(), by0(), bx1(), by0() + 1, accent);
        g.fill(bx0(), by0(), bx0() + 1, bottom(), accent);
        g.fill(bx1() - 1, by0(), bx1(), bottom(), accent);
        g.fill(bx0(), bottom() - 1, bx1(), bottom(), accent);
    }

    static float seconds() {
        return (System.nanoTime() % 1_000_000_000_000L) / 1_000_000_000f;
    }

    private void drawBurst(GuiGraphicsExtractor g) {
        if (burstAt == Long.MIN_VALUE) return;
        float time = (System.nanoTime() - burstAt) / 720_000_000f;
        if (time >= 1) return;
        int alpha = Math.round(255 * (1 - time));
        for (int i = 0; i < 18; i++) {
            double angle = i * 2.399963;
            double spread = 8 + (i % 7) * 4;
            int px = burstX + (int) (Math.cos(angle) * spread * time);
            int py = burstY + (int) (Math.sin(angle) * spread * time - 15 * time + 12 * time * time);
            int color = alpha << 24 | (i % 3 == 0 ? 0xFFF4C5 : accent & 0xFFFFFF);
            g.fill(px - 1, py, px + 2, py + 1, color);
            g.fill(px, py - 1, px + 1, py + 2, color);
        }
    }

    // ---------------------------------------------------------------- input

    @Override
    boolean click(double mx, double my, boolean doubleClick) {
        for (int i = 0; i < labels.size(); i++) {
            int[] b = box(i);
            if (mx < b[0] - 1 || mx >= b[0] + b[2] + 1 || my < b[1] - 1 || my >= b[1] + b[2] + 1) continue;
            if (i >= inputCount) {
                lastInput = -1;
                take(i);
            } else {
                // Custom slots have no widget focus. Track a second click on the same slot even if a slow frame
                // prevented the screen from marking it as a double-click.
                boolean repeat = lastInput == i && (doubleClick || s.ticks() - lastInputTick <= 7);
                lastInput = repeat ? -1 : i;
                lastInputTick = s.ticks();
                if (repeat && !item(i).isEmpty()) take(i);
                else if (slot != i) select(i);
            }
            return true;
        }
        lastInput = -1;
        if (view == null || view.slot() != slot) return false;
        int tile = tile(), gx = (int) (mx - tileX()), gy = (int) (my - tileY());
        if (mx < tileX() || my < tileY() || gx >= COLS * tile || gy >= ROWS * tile) return false;
        int pick = gx / tile + gy / tile * COLS;
        if (pick < view.choices().size()) {
            var choice = view.choices().get(pick);
            if (loadable(choice))
                act(
                        mc().hasShiftDown() ? ChestStationWork.PUT_STACK : ChestStationWork.PUT,
                        slot,
                        choice.key(),
                        choice.item());
        }
        return true;
    }

    @Override
    boolean scroll(double dy) {
        if (dy != 0) page(dy < 0 ? 1 : -1);
        return dy != 0;
    }

    // ---------------------------------------------------------------- for the visual test

    /** The centre of slot {@code i}, in GUI pixels. */
    double[] slotPoint(int i) {
        int[] b = box(i);
        return new double[] {b[0] + b[2] / 2.0, b[1] + b[2] / 2.0};
    }

    /** The centre of the first picker choice of this item, or null when it is not on the page. */
    double[] choicePoint(net.minecraft.world.item.Item item) {
        if (view == null) return null;
        for (int i = 0; i < view.choices().size(); i++)
            if (view.choices().get(i).count() > 0
                    && view.choices().get(i).item().is(item)) {
                int tile = tile();
                return new double[] {
                    tileX() + i % COLS * tile + tile / 2.0 - 1, tileY() + i / COLS * tile + tile / 2.0 - 1
                };
            }
        return null;
    }
}
