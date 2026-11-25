package lightborn.client;

import static lightborn.client.ChestStyle.*;

import java.util.List;
import lightborn.ChestStations.Station;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The Smithing table as a workbench top: template, gear and addition in a row (each empty one showing a faint example of
 * what goes there), and below them a lit display stand where the finished piece turns before it is taken.
 */
final class SmithingTab extends ChestStationTab {
    private static final int D = 168;
    private static final int PLANK = 0xFF33241B, PLANK_DARK = 0xFF2A1D16, GRAIN = 0xFF3D2B20, IRON = 0xFF6F5C63;
    private static final List<Item> UPGRADE_GEAR =
            List.of(Items.DIAMOND_CHESTPLATE, Items.DIAMOND_SWORD, Items.DIAMOND_PICKAXE);
    private static final List<Item> TRIM_GEAR =
            List.of(Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS);
    private static final List<Item> TRIM_MATERIALS = List.of(
            Items.GOLD_INGOT, Items.AMETHYST_SHARD, Items.COPPER_INGOT, Items.EMERALD, Items.REDSTONE, Items.QUARTZ);
    private static final List<Item> TEMPLATES =
            List.of(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE, Items.SENTRY_ARMOR_TRIM_SMITHING_TEMPLATE);

    SmithingTab(CollectionScreen screen, int accent) {
        super(screen, Station.SMITHING, accent);
    }

    private int at(float share) {
        return bx0() + Math.round(bw() * share);
    }

    @Override
    int[] box(int i) {
        return switch (i) {
            case 0 -> new int[] {at(.2f) - 10, v(22, D), 20};
            case 1 -> new int[] {at(.5f) - 10, v(22, D), 20};
            case 2 -> new int[] {at(.8f) - 10, v(22, D), 20};
            default -> new int[] {bx1() - 36, v(88, D), 24};
        };
    }

    @Override
    String takeLabel() {
        return "Take result";
    }

    @Override
    boolean canTake() {
        return view != null && view.ready();
    }

    private boolean upgrade() {
        return item(0).is(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE);
    }

    @Override
    void drawBench(GuiGraphicsExtractor g, int mx, int my) {
        tabletop(g);
        String[] names = {"Template", "Gear", "Addition"};
        for (int i = 0; i < 3; i++) {
            fitCentered(g, names[i], box(i)[0] + 10, v(10, D), bw() / 3 - 6, slot == i ? accent : IVORY);
            slot(g, i, IRON, false, mx, my);
            if (item(i).isEmpty()) ghost(g, example(i), box(i)[0] + 2, box(i)[1] + 2, 16, 0xB0140E0B);
        }
        plus(g, (at(.2f) + at(.5f)) / 2, v(32, D));
        plus(g, (at(.5f) + at(.8f)) / 2, v(32, D));

        var result = item(3);
        boolean ready = view != null && view.ready();
        int cx = at(.5f), standTop = v(58, D), standBase = v(126, D);
        arrowDown(g, at(.5f), v(47, D), standTop, ready ? 1000 : 0, 0xFF4A3A33, accent);
        stand(g, cx, standTop, standBase, ready);
        if (!result.isEmpty()) model(g, result, cx, (standTop + standBase) / 2 - 2, 34, 64f);
        else centered(g, "?", cx, (standTop + standBase) / 2 - 6, 0xFF6E5A60);
        fitCentered(g, "Result", box(3)[0] + 12, box(3)[1] - 11, 44, ready ? accent : IVORY);
        slot(g, 3, IRON, ready, mx, my);

        String[] words = words();
        int width = bw() - 12, mid = (bx0() + bx1()) / 2;
        boolean refused = words[0].startsWith("!");
        fitCentered(g, refused ? words[0].substring(1) : words[0], mid, v(134, D), width, refused ? RED : IVORY);
        fitCentered(g, words[1], mid, v(146, D), width, DIM);
    }

    /** The headline (a leading ! marks a refusal) and the line under it. */
    private String[] words() {
        var template = item(0);
        var gear = item(1);
        var addition = item(2);
        var result = item(3);
        if (template.isEmpty())
            return new String[] {"Start with a smithing template", "A netherite upgrade or an armour trim"};
        if (!result.isEmpty())
            return new String[] {
                result.getHoverName().getString(),
                upgrade()
                        ? "Upgraded to netherite · keeps its enchantments"
                        : "Trimmed · the armour keeps everything else"
            };
        if (gear.isEmpty())
            return new String[] {
                template.getHoverName().getString(),
                upgrade() ? "Add diamond gear to upgrade" : "Add a piece of armour to trim"
            };
        if (addition.isEmpty())
            return new String[] {
                gear.getHoverName().getString(),
                upgrade() ? "Add a netherite ingot" : "Add a trim material: gold, amethyst, copper…"
            };
        return new String[] {"!This gear can't take that", "Check the template, gear and addition belong together"};
    }

    /** What an empty slot takes, cycling through a few examples. */
    private ItemStack example(int i) {
        int tick = (int) (seconds() / 1.2f);
        List<Item> pool = switch (i) {
            case 0 -> TEMPLATES;
            case 1 -> item(0).isEmpty() || upgrade() ? UPGRADE_GEAR : TRIM_GEAR;
            default -> item(0).isEmpty() || upgrade() ? List.of(Items.NETHERITE_INGOT) : TRIM_MATERIALS;
        };
        return new ItemStack(pool.get(Math.floorMod(tick + i, pool.size())));
    }

    /** Dark planks in long boards, with iron brackets at the corners. */
    private void tabletop(GuiGraphicsExtractor g) {
        rim(g, PLANK);
        int x0 = bx0() + 1, x1 = bx1() - 1, y0 = by0() + 1, y1 = bottom() - 1;
        for (int row = 0; y0 + row * 12 < y1; row++) {
            int y = y0 + row * 12;
            g.fill(x0, y, x1, Math.min(y + 12, y1), row % 2 == 0 ? PLANK : PLANK_DARK);
            g.fill(x0, y, x1, y + 1, 0xFF1C130E);
            for (int k = 0; k < 5; k++) {
                int gx = x0 + Math.floorMod(row * 53 + k * 47, Math.max(1, x1 - x0 - 30));
                if (y + 5 + k % 3 * 2 <= y1) g.fill(gx, y + 4 + k % 3 * 2, gx + 18 + k * 3, y + 5 + k % 3 * 2, GRAIN);
            }
        }
        for (int[] c : new int[][] {{x0, y0, 1, 1}, {x1, y0, -1, 1}, {x0, y1, 1, -1}, {x1, y1, -1, -1}}) {
            int x = c[0], y = c[1], dx = c[2], dy = c[3];
            g.fill(
                    Math.min(x, x + dx * 9),
                    Math.min(y, y + dy * 3),
                    Math.max(x, x + dx * 9),
                    Math.max(y, y + dy * 3),
                    IRON);
            g.fill(
                    Math.min(x, x + dx * 3),
                    Math.min(y, y + dy * 9),
                    Math.max(x, x + dx * 3),
                    Math.max(y, y + dy * 9),
                    IRON);
        }
    }

    /** A round display stand under a rose light, brighter when the result is ready. */
    private void stand(GuiGraphicsExtractor g, int cx, int top, int base, boolean ready) {
        int rgb = accent & 0xFFFFFF, h = base - top, radius = Math.min(36, h / 2);
        int cy = top + h / 2 - 4;
        for (int dy = -radius; dy <= radius; dy++) {
            double k = 1.0 - (double) (dy * dy) / (radius * radius);
            int w = (int) ((radius + 6) * Math.sqrt(k));
            if (w > 0) g.fill(cx - w, cy + dy, cx + w, cy + dy + 1, (int) ((ready ? 70 : 30) * k) << 24 | rgb);
        }
        for (int i = 0; i < 6; i++)
            g.fill(cx - 16 - i * 2, base - 7 + i, cx + 16 + i * 2, base - 6 + i, 0xFF4A3830 + i * 0x00040303);
        g.fill(cx - 27, base - 1, cx + 27, base, ready ? accent : IRON);
    }

    private void plus(GuiGraphicsExtractor g, int x, int y) {
        g.fill(x - 3, y - 1, x + 4, y + 1, 0xFFD8C3C9);
        g.fill(x - 1, y - 3, x + 1, y + 4, 0xFFD8C3C9);
    }
}
