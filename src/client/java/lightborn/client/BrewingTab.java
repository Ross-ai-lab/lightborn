package lightborn.client;

import static lightborn.client.ChestStyle.*;

import java.util.LinkedHashMap;
import lightborn.ChestStationWork;
import lightborn.ChestStations.Station;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;

/**
 * The Brewing tab as a brewing stand: fuel at the top left with its gauge, the reagent at the top dripping down the
 * stand into three bottles, and under every bottle the potion it will become.
 */
final class BrewingTab extends ChestStationTab {
    private static final int D = 168;
    private static final int GLASS = 0xFF4F6A40, ROD = 0xFF9C7A3A, BLAZE = 0xFFF0A637;

    BrewingTab(CollectionScreen screen, int accent) {
        super(screen, Station.BREWING, accent);
    }

    private int cx() {
        return (bx0() + bx1()) / 2 + 6;
    }

    private int spread() {
        return Math.clamp(bw() / 5, 30, 46);
    }

    @Override
    int[] box(int i) {
        int cx = cx(), sp = spread();
        return switch (i) {
            case 0 -> new int[] {cx - sp - 10, v(78, D), 20};
            case 1 -> new int[] {cx - 10, v(86, D), 20};
            case 2 -> new int[] {cx + sp - 10, v(78, D), 20};
            case 3 -> new int[] {cx - 11, v(18, D), 22};
            default -> new int[] {bx0() + 12, v(18, D), 20};
        };
    }

    @Override
    String takeLabel() {
        return "Take bottles";
    }

    @Override
    boolean canTake() {
        return !item(0).isEmpty() || !item(1).isEmpty() || !item(2).isEmpty();
    }

    @Override
    void takeResult() {
        if (!canTake()) return;
        burst(1);
        act(ChestStationWork.TAKE_ALL, 0, "", ItemStack.EMPTY);
    }

    private boolean brewing() {
        return view != null && view.progress() > 0;
    }

    @Override
    void drawBench(GuiGraphicsExtractor g, int mx, int my) {
        rim(g, 0xFF141A11);
        g.fillGradient(bx0() + 1, by0() + 1, bx1() - 1, bottom() - 1, 0xFF1C2517, 0xFF0E120B);
        if (brewing()) bubbles(g);
        int cx = cx(), sp = spread();
        int heat = view == null ? 0 : view.heat(), progress = view == null ? 0 : view.progress();

        // Fuel and its gauge.
        int[] fuel = box(4);
        centered(g, "Fuel", fuel[0] + 10, v(7, D), slot == 4 ? accent : IVORY);
        slot(g, 4, 0xFF3D4A33, false, mx, my);
        g.fill(fuel[0] - 1, v(43, D), fuel[0] + 21, v(47, D), 0xFF0B0D09);
        if (heat > 0) g.fill(fuel[0], v(44, D), fuel[0] + Math.max(1, 20 * heat / 1000), v(46, D), BLAZE);

        // The reagent, its drip tube and the stand's brass arms.
        centered(g, "Reagent", cx, v(7, D), slot == 3 ? accent : IVORY);
        slot(g, 3, 0xFF3D4A33, false, mx, my);
        int tubeTop = v(43, D), tubeBottom = v(64, D);
        g.fill(cx - 3, tubeTop, cx + 4, tubeBottom, 0xFF2F3A28);
        g.fill(cx - 2, tubeTop, cx + 3, tubeBottom, 0xFF0B0D09);
        if (progress > 0) {
            int fill = tubeTop + (tubeBottom - tubeTop) * progress / 1000;
            g.fill(cx - 2, tubeTop, cx + 3, fill, accent);
            float t = seconds();
            for (int i = 0; i < 3; i++) {
                int by = fill - 2 - (int) ((t * 14 + i * 5) % Math.max(1, fill - tubeTop));
                if (by > tubeTop) g.fill(cx - 1 + i % 2, by, cx + i % 2, by + 1, 0xFFE9FFD8);
            }
        }
        int bar = v(68, D);
        g.fill(cx - 2, tubeBottom, cx + 3, bar + 2, ROD);
        g.fill(cx - sp, bar, cx + sp + 1, bar + 2, ROD);
        g.fill(cx - sp - 1, bar, cx - sp + 2, v(77, D), ROD);
        g.fill(cx + sp - 1, bar, cx + sp + 2, v(77, D), ROD);
        g.fill(cx - 1, bar, cx + 2, v(85, D), ROD);
        g.fill(cx - 5, bar - 2, cx + 6, bar + 4, 0xFFC9A25A);

        // Three bottles, and under each the potion it becomes.
        for (int i = 0; i < 3; i++) {
            slot(g, i, GLASS, false, mx, my);
            int[] b = box(i);
            if (item(i).isEmpty()) {
                g.fill(b[0] + 7, b[1] + 4, b[0] + 13, b[1] + 6, 0xFF2E3A27); // an empty bottle's neck
                g.fill(b[0] + 5, b[1] + 6, b[0] + 15, b[1] + 16, 0xFF243020);
            }
            var becomes = made(i);
            if (becomes.isEmpty() || ItemStack.isSameItemSameComponents(becomes, item(i))) continue;
            int ux = b[0] + 2, uy = b[1] + 26;
            chevron(g, b[0] + 10, b[1] + 22);
            g.fill(ux - 1, uy - 1, ux + 17, uy + 17, 0xFF3D4A33);
            g.fill(ux, uy, ux + 16, uy + 16, 0xFF0F140C);
            stack(g, becomes, ux, uy, 16, false);
            if (mx >= ux && mx < ux + 16 && my >= uy && my < uy + 16) g.setTooltipForNextFrame(font(), becomes, mx, my);
        }

        int width = bw() - 12, mid = (bx0() + bx1()) / 2;
        String head = headline();
        fitCentered(g, head, mid, v(140, D), width, brewing() ? GOLD : IVORY);
        String status = view == null ? "Loading…" : brewing() ? "Brewing · " + progress / 10 + "%" : view.status();
        fitCentered(g, status, mid, v(152, D), width, DIM);
    }

    /** "Makes 3 × Awkward Potion", grouping like results. */
    private String headline() {
        var counts = new LinkedHashMap<String, Integer>();
        for (int i = 0; i < 3; i++) {
            var becomes = made(i);
            if (!becomes.isEmpty() && !ItemStack.isSameItemSameComponents(becomes, item(i)))
                counts.merge(becomes.getHoverName().getString(), 1, Integer::sum);
        }
        if (counts.isEmpty())
            return item(0).isEmpty() && item(1).isEmpty() && item(2).isEmpty()
                    ? "Add water bottles or potions below"
                    : item(3).isEmpty() ? "Add a reagent at the top" : "Nothing to brew with this reagent";
        var parts = new StringBuilder("Makes ");
        counts.forEach((name, n) -> {
            if (parts.length() > 6) parts.append(", ");
            parts.append(n).append(" × ").append(name);
        });
        return parts.toString();
    }

    private void chevron(GuiGraphicsExtractor g, int x, int y) {
        for (int i = 0; i < 3; i++) g.fill(x - 2 + i, y + i, x + 3 - i, y + i + 1, accent);
    }

    /** Slow bubbles rising behind the stand while it brews. */
    private void bubbles(GuiGraphicsExtractor g) {
        float t = seconds();
        int h = bottom() - by0() - 4;
        for (int i = 0; i < 14; i++) {
            float age = (t * .18f + i * .071f) % 1;
            int px = bx0() + 6 + (int) ((i * 0.6180339 % 1) * (bw() - 12)) + (int) (Math.sin(age * 9 + i) * 2);
            int py = bottom() - 3 - (int) (age * h);
            int a = (int) (70 * Math.sin(Math.PI * age));
            g.fill(px, py, px + 2, py + 2, a << 24 | (accent & 0xFFFFFF));
        }
    }
}
