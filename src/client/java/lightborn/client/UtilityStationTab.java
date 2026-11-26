package lightborn.client;

import static lightborn.client.ChestStyle.*;

import java.util.ArrayList;
import java.util.List;
import lightborn.ChestStationWork;
import lightborn.ChestStations;
import lightborn.ChestStations.Station;
import lightborn.Enchanting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Embedded workspaces for mapmaking, grinding and enchanting. */
final class UtilityStationTab extends ChestStationTab {
    private final List<Button> enchants = new ArrayList<>();

    UtilityStationTab(CollectionScreen screen, Station station, int accent) {
        super(screen, station, accent);
    }

    @Override
    void init() {
        super.init();
        enchants.clear();
        if (station != Station.ENCHANTING) return;
        for (int i = 0; i < 3; i++) {
            int option = i;
            enchants.add(s.add(
                    Button.builder(Component.empty(), b -> act(ChestStationWork.ENCHANT, option, "", item(0)))
                            .bounds(0, 0, 65, 15)
                            .build()));
        }
    }

    @Override
    void layout(boolean on) {
        super.layout(on);
        for (int i = 0; i < enchants.size(); i++) {
            var button = enchants.get(i);
            button.visible = on;
            if (!on) continue;
            var clue = view == null || view.options().size() <= i
                    ? Component.empty()
                    : view.options().get(i);
            int price = Enchanting.lapis(i), width = bw() - 24;
            String suffix = " · " + price + " lapis";
            String name = clue.getString().isEmpty() ? "Option " + (i + 1) : clue.getString();
            name = font().plainSubstrByWidth(name, Math.max(0, width - font().width(suffix) - 8));
            button.setMessage(Component.literal(name + suffix));
            button.setWidth(width);
            button.setPosition(bx0() + 12, v(111 + i * 19, 185));
            button.active = busyAt < 0
                    && !clue.getString().isEmpty()
                    && (mc().player.hasInfiniteMaterials() || item(1).getCount() >= price);
        }
    }

    @Override
    int[] box(int i) {
        int size = Math.clamp(bw() / 7, 18, 27), center = (bx0() + bx1()) / 2;
        if (i == 2) return new int[] {center - size / 2, v(126, 180), size};
        int offset = Math.min(42, bw() / 4);
        return new int[] {
            center + (i == 0 ? -offset : offset) - size / 2, v(station == Station.ENCHANTING ? 68 : 55, 185), size
        };
    }

    @Override
    void drawBench(GuiGraphicsExtractor g, int mx, int my) {
        int center = (bx0() + bx1()) / 2;
        rim(
                g,
                switch (station) {
                    case ENCHANTING -> 0xFF221528;
                    case CARTOGRAPHY -> 0xFF34251C;
                    default -> 0xFF292622;
                });
        var display = made(0).isEmpty() ? new ItemStack(station.icon) : made(0);
        int y = v(29, 185);
        int pedestal = v(41, 185);
        g.fillGradient(center - 24, pedestal, center + 24, pedestal + 5, accent, 0xFF302024);
        g.fill(center - 18, pedestal, center + 18, pedestal + 1, 0xFFD4C49D);
        model(g, display, center, y, 26, 45f);
        if (station == Station.ENCHANTING && !item(0).isEmpty()) {
            var age = System.nanoTime() / 100_000_000L;
            for (int i = 0; i < 5; i++) {
                int dx = (int) (Math.sin(age * .13 + i * 1.3) * 30);
                int dy = (int) (Math.cos(age * .18 + i) * 9);
                g.fill(center + dx, y + dy, center + dx + 1, y + dy + 1, accent);
            }
        }
        String title = station == Station.ENCHANTING
                ? ChestStations.owned(mc().player, Station.BOOKSHELVES) ? "15 bookshelves" : "Basic table"
                : made(0).isEmpty() ? station.title : made(0).getHoverName().getString();
        fitCentered(g, title, center, v(49, 185), bw() - 10, accent);
        for (int i = 0; i < labels.size(); i++) {
            int[] box = box(i);
            slot(g, i, accent, i >= inputCount && view != null && view.ready(), mx, my);
            fitCentered(
                    g,
                    labels.get(i),
                    box[0] + box[2] / 2,
                    box[1] + box[2] + 4,
                    i >= inputCount ? bw() - 10 : bw() / 2 - 2,
                    DIM);
        }
        if (station != Station.ENCHANTING)
            arrowDown(g, center, v(98, 185), v(121, 185), view != null && view.ready() ? 1000 : 0, OUTLINE, accent);
        if (view != null) fitCentered(g, view.status(), center, by1() - 10, bw() - 14, IVORY);
    }
}
