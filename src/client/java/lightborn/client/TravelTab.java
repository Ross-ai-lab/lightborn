package lightborn.client;

import static lightborn.client.ChestStyle.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lightborn.Balance;
import lightborn.ChestTravel;
import lightborn.HomeMove;
import lightborn.ModItems;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * Travel: moving the whole home comes first, as one card (the chest can no longer be picked up), then the Dragon's
 * flights as a board of destination cards, each with its place's emblem, its price or what still locks it (owner,
 * 2026-11-25: the plain button list was redesigned). A card takes two clicks, like Move Home, so a stray click never
 * calls the Dragon.
 */
final class TravelTab extends ChestTab {
    private static final int CARD_BG = 0xFF1B241D,
            CARD_EDGE = 0xFF2F5A37,
            LOCKED_BG = 0xFF161411,
            LOCKED_EDGE = 0xFF3A3020;
    private static final int HOME_H = 46, BOARD = 66;
    private static final Map<String, Item> EMBLEMS = Map.of(
            "village", Items.BELL,
            "witch_hut", Items.CAULDRON,
            "igloo", Items.SNOW_BLOCK,
            "desert_pyramid", Items.CHISELED_SANDSTONE,
            "jungle_temple", Items.MOSSY_COBBLESTONE,
            "pillager_outpost", Items.CROSSBOW,
            "trial_chambers", Items.TRIAL_KEY,
            "woodland_mansion", Items.TOTEM_OF_UNDYING,
            "ancient_city", Items.SCULK_SHRIEKER,
            "fortress", Items.NETHER_BRICKS);

    private ChestTravel.Show travel;
    /** The Move Home button, and whether it has been pressed once (a second press moves the home). */
    private Button moveHome;

    private boolean moveArmed;
    /** The flight card clicked once, waiting for the second click; -1 when none. */
    private int armed = -1;

    TravelTab(CollectionScreen s) {
        super(s);
    }

    void receive(ChestTravel.Show show) {
        if (!s.chest.equals(show.source())) return;
        travel = show;
    }

    @Override
    void init() {
        ClientPlayNetworking.send(new ChestTravel.Ask(s.chest));
        moveHome = s.add(Button.builder(Component.literal("Move Home"), b -> {
                    armed = -1;
                    if (!moveArmed) moveArmed = true;
                    else {
                        ClientPlayNetworking.send(new HomeMove.Move(s.chest));
                        moveArmed = false;
                    }
                })
                .bounds(0, 0, 120, 18)
                .build());
    }

    @Override
    void opened() {
        moveArmed = false;
        armed = -1;
    }

    @Override
    void tick(int ticks) {
        if (ticks % 20 == 0) ClientPlayNetworking.send(new ChestTravel.Ask(s.chest));
    }

    /** Whether the player owns the chest this screen belongs to (only the owner may move its home). */
    private boolean ownsChest() {
        return travel != null && travel.own();
    }

    /** Whether a flight still waits on Cleanses (owner, 2026-11-17: one opens per Cleanse, easiest first). */
    private boolean locked(int index) {
        return travel == null || travel.cleanses() < ChestTravel.cleansesFor(index);
    }

    private boolean affordable(int index) {
        return travel != null && travel.sparks() >= ChestTravel.SITES.get(index).price();
    }

    private int x() {
        return s.gridX() + 4;
    }

    private int y() {
        return s.top() + HEAD + 2;
    }

    private int w() {
        return s.gridW() - 8;
    }

    private int pitch() {
        int rows = (ChestTravel.SITES.size() + 1) / 2;
        return Math.clamp((s.top() + s.h() - 16 - (y() + BOARD)) / rows, 18, 32);
    }

    private int colW() {
        return (w() - 4) / 2;
    }

    /** Card {@code i}: x, y, width, height. */
    private int[] card(int i) {
        int pitch = pitch();
        return new int[] {x() + (i % 2) * (colW() + 4), y() + BOARD + (i / 2) * pitch, colW(), pitch - 3};
    }

    @Override
    void layout(boolean on) {
        moveHome.visible = on;
        moveHome.active = on && ownsChest();
        if (!moveHome.active) moveArmed = false;
        moveHome.setMessage(Component.literal(
                        moveArmed ? "Click again to move" : "Move Home · " + Balance.HOME_MOVE_SPARKS + " Sparks")
                .withStyle(st -> st.withColor((moveArmed ? 0xFFFFC040 : TRAVEL_GREEN) & 0xFFFFFF)));
        moveHome.setWidth(Math.max(120, font().width(moveHome.getMessage()) + 14));
        moveHome.setPosition(x() + w() - moveHome.getWidth() - 6, y() + (HOME_H - 18) / 2);
    }

    @Override
    void draw(GuiGraphicsExtractor g, int mx, int my) {
        drawHome(g);
        int headY = y() + HOME_H + 8;
        var title = Component.literal("Fly by Dragon").withStyle(ChatFormatting.BOLD);
        g.text(font(), title, x(), headY, GOLD, true);
        int subRoom = w() - font().width(title) - 8;
        String sub = "to the nearest one not yet visited · home by Homeward";
        if (font().width(sub) > subRoom) sub = "to the nearest one not yet visited";
        if (font().width(sub) > subRoom) sub = "";
        g.text(font(), sub, x() + w() - font().width(sub), headY, DIM, false);
        for (int i = 0; i < ChestTravel.SITES.size(); i++) drawCard(g, i, mx, my);
        if (travel != null && !travel.message().isEmpty())
            g.text(font(), font().plainSubstrByWidth(travel.message(), w()), x(), s.top() + s.h() - 13, GOLD, false);
    }

    private void drawHome(GuiGraphicsExtractor g) {
        int x = x(), y = y(), w = w();
        g.fill(x, y, x + w, y + HOME_H, CARD_EDGE);
        g.fillGradient(x + 1, y + 1, x + w - 1, y + HOME_H - 1, 0xFF1F2D21, 0xFF141A14);
        // The chest's own emblem in a lit well.
        g.fill(x + 6, y + 9, x + 34, y + 37, 0xFF0D110D);
        g.fill(x + 7, y + 10, x + 33, y + 36, 0xFF2A3A20);
        g.pose().pushMatrix();
        g.pose().translate(x + 9, y + 12).scale(1.375f, 1.375f);
        g.item(ModItems.LIGHT_CHEST_ITEM.getDefaultInstance(), 0, 0);
        g.pose().popMatrix();
        int tx = x + 42, room = moveHome.getX() - tx - 8;
        g.text(
                font(),
                Component.literal("Move Your Home").withStyle(ChatFormatting.BOLD),
                tx,
                y + 6,
                TRAVEL_GREEN,
                true);
        String about = travel != null && !ownsChest()
                ? "Only the chest's owner can move this home."
                : "Moves your ward and connected mine to distant land. New Dark Fountains rise there.";
        int ly = y + 17;
        var lines = font().split(Component.literal(about), Math.max(40, room));
        for (int i = 0; i < Math.min(3, lines.size()); i++, ly += 9) g.text(font(), lines.get(i), tx, ly, DIM, false);
    }

    private void drawCard(GuiGraphicsExtractor g, int i, int mx, int my) {
        int[] c = card(i);
        int x = c[0], y = c[1], w = c[2], h = c[3];
        var site = ChestTravel.SITES.get(i);
        boolean locked = locked(i), afford = affordable(i), open = !locked && afford;
        boolean hover = mx >= x && mx < x + w && my >= y && my < y + h, isArmed = armed == i;
        int edge = isArmed ? GOLD : locked ? LOCKED_EDGE : hover && open ? TRAVEL_GREEN : open ? CARD_EDGE : 0xFF4A3A26;
        g.fill(x, y, x + w, y + h, edge);
        g.fill(
                x + 1,
                y + 1,
                x + w - 1,
                y + h - 1,
                isArmed ? 0xFF3A3218 : locked ? LOCKED_BG : hover && open ? 0xFF243827 : CARD_BG);
        int icon = Math.min(18, h - 4), iy = y + (h - icon) / 2;
        g.fill(x + 3, iy - 1, x + 4 + icon, iy + icon + 1, 0xFF0D110D);
        g.pose().pushMatrix();
        g.pose().translate(x + 4, iy).scale(icon / 18f, icon / 18f);
        g.item(EMBLEMS.getOrDefault(site.id(), Items.MAP).getDefaultInstance(), 1, 1);
        g.pose().popMatrix();
        if (locked) g.fill(x + 3, iy - 1, x + 4 + icon, iy + icon + 1, 0xA0100D0A);

        int tx = x + icon + 9, room = w - (tx - x) - (locked ? 16 : 6);
        int need = ChestTravel.cleansesFor(i);
        String detail = isArmed
                ? "Click again to fly"
                : locked
                        ? "After " + need + (need == 1 ? " Cleanse" : " Cleanses")
                        : afford ? sparks(site.price()) : "Needs " + sparks(site.price());
        int detailColor = isArmed ? GOLD : locked ? DIM : afford ? GOLD_TEXT : RED_TEXT;
        if (h >= 21) {
            g.text(
                    font(),
                    font().plainSubstrByWidth(site.name(), room),
                    tx,
                    y + h / 2 - 9,
                    locked ? DIM : IVORY,
                    false);
            g.text(font(), font().plainSubstrByWidth(detail, room), tx, y + h / 2 + 1, detailColor, false);
        } else {
            String tail = locked ? "" : isArmed ? "again" : site.price() + "✦";
            int tw = font().width(tail);
            g.text(
                    font(),
                    font().plainSubstrByWidth(site.name(), room - tw - 4),
                    tx,
                    y + (h - 8) / 2,
                    locked ? DIM : IVORY,
                    false);
            if (!locked) g.text(font(), tail, x + w - 5 - tw, y + (h - 8) / 2, detailColor, false);
        }
        if (locked) padlock(g, x + w - 13, y + (h - 10) / 2);
        if (hover) {
            // Wrapped to a readable width (owner, 2026-11-25: one line ran across the whole screen).
            var lines = new ArrayList<net.minecraft.util.FormattedCharSequence>();
            for (var line : tooltip(i)) lines.addAll(font().split(line, 190));
            g.setTooltipForNextFrame(font(), lines, mx, my);
        }
    }

    private static final int RED_TEXT = 0xFFFF8A7A;

    private List<Component> tooltip(int i) {
        var site = ChestTravel.SITES.get(i);
        var lines = new ArrayList<Component>();
        lines.add(Component.literal(site.name()).withStyle(ChatFormatting.WHITE));
        int need = ChestTravel.cleansesFor(i);
        if (locked(i))
            lines.add(Component.literal("Opens after " + need + (need == 1 ? " Cleanse" : " Cleanses")
                            + " (you have won " + (travel == null ? 0 : travel.cleanses())
                            + "). One more destination opens with each.")
                    .withStyle(ChatFormatting.GRAY));
        String about = site.nether()
                ? "From chapter 6: the Dragon carries you into the Dark, to the fortress his Scale points at."
                : site.id().equals("ancient_city")
                        ? "It lies underground: the Dragon sets you down on the ground above it. From chapter 8 he"
                                + " flies to the city the Scale points at."
                        : site.underground()
                                ? "It lies underground: the Dragon sets you down on the ground above it."
                                : "";
        if (!about.isEmpty()) lines.add(Component.literal(about).withStyle(ChatFormatting.GRAY));
        lines.add(Component.literal(sparks(site.price()) + ", paid when he picks you up")
                .withStyle(ChatFormatting.GOLD));
        return lines;
    }

    /** A small padlock: the shackle's arch over the body, with its keyhole. */
    private static void padlock(GuiGraphicsExtractor g, int x, int y) {
        int metal = 0xFFC9B27A, dark = 0xFF2A2116;
        g.fill(x + 2, y, x + 7, y + 1, metal);
        g.fill(x + 1, y + 1, x + 2, y + 4, metal);
        g.fill(x + 7, y + 1, x + 8, y + 4, metal);
        g.fill(x, y + 4, x + 9, y + 10, metal);
        g.fill(x + 4, y + 6, x + 5, y + 9, dark);
        g.fill(x + 3, y + 6, x + 6, y + 7, dark);
    }

    @Override
    boolean click(double mx, double my, boolean doubleClick) {
        for (int i = 0; i < ChestTravel.SITES.size(); i++) {
            int[] c = card(i);
            if (mx < c[0] || mx >= c[0] + c[2] || my < c[1] || my >= c[1] + c[3]) continue;
            moveArmed = false;
            if (locked(i) || !affordable(i)) {
                armed = -1;
                return true;
            }
            if (armed == i) {
                armed = -1;
                ClientPlayNetworking.send(new ChestTravel.Go(s.chest, i));
            } else armed = i;
            return true;
        }
        armed = -1;
        return false;
    }
}
