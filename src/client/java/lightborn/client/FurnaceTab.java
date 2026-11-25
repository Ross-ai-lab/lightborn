package lightborn.client;

import static lightborn.client.ChestStyle.*;

import lightborn.ChestStations.Station;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The Furnace as a stone furnace front: the ingredient over the fire and the fuel under it on the left, the cooking
 * arrow, and the furnace mouth on the right where the thing being made turns in the embers above the output slot.
 */
final class FurnaceTab extends ChestStationTab {
    private static final int D = 168;
    private static final int STONE = 0xFF3A3632, MORTAR = 0xFF24211E, LIP = 0xFF5D5750;

    FurnaceTab(CollectionScreen screen, int accent) {
        super(screen, Station.FURNACE, accent);
    }

    private int lx() {
        return bx0() + 30;
    }

    private int mouthW() {
        return Math.clamp(bw() - 84, 56, 104);
    }

    private int cx() {
        return (bx0() + 64 + bx1()) / 2;
    }

    @Override
    int[] box(int i) {
        return switch (i) {
            case 0 -> new int[] {lx() - 11, v(19, D), 22};
            case 1 -> new int[] {lx() - 11, v(77, D), 22};
            default -> new int[] {cx() - 12, v(102, D), 24};
        };
    }

    @Override
    String takeLabel() {
        int n = item(2).getCount();
        return n > 0 ? "Take output ×" + n : "Take output";
    }

    @Override
    boolean canTake() {
        return view != null && view.ready();
    }

    @Override
    void drawBench(GuiGraphicsExtractor g, int mx, int my) {
        bricks(g);
        int heat = view == null ? 0 : view.heat(), progress = view == null ? 0 : view.progress();
        int lx = lx(), cx = cx();
        centered(g, "Ingredient", lx, v(8, D), slot == 0 ? accent : IVORY);
        slot(g, 0, 0xFF6B625A, false, mx, my);
        flame(g, lx, v(48, D), v(70, D), heat);
        slot(g, 1, 0xFF6B625A, false, mx, my);
        centered(g, "Fuel", lx, v(103, D), slot == 1 ? accent : IVORY);

        int mw = mouthW(), top = v(8, D), bottomY = v(94, D);
        arrowRight(g, lx + 15, cx - mw / 2 - 6, v(59, D), progress, 0xFF221E1B, accent);
        mouth(g, cx, mw, top, bottomY, heat);

        var making = made(0);
        var output = item(2);
        var shown = !making.isEmpty() ? making : output;
        if (!shown.isEmpty())
            model(g, shown, cx, top + (bottomY - top) * 11 / 20, mw / 2 - 2, Math.min(72f, (bottomY - top) * .95f));
        else centered(g, "Cold", cx, (top + bottomY) / 2 - 4, 0xFF6E5E50);
        slot(g, 2, LIP, view != null && view.ready(), mx, my);

        int width = bw() - 12;
        String name, detail;
        int ingredients = item(0).getCount(), ready = output.getCount();
        if (!making.isEmpty()) {
            name = "Makes " + making.getHoverName().getString();
            detail = ingredients + " to smelt" + (ready > 0 ? " · " + ready + " ready" : "");
        } else if (!output.isEmpty()) {
            name = output.getHoverName().getString();
            detail = ready + " ready to take";
        } else {
            name = "Put something in to smelt";
            detail = "Ore, raw food, sand, logs…";
        }
        fitCentered(g, name, (bx0() + bx1()) / 2, v(132, D), width, IVORY);
        fitCentered(g, detail, (bx0() + bx1()) / 2, v(143, D), width, DIM);
        String status = view == null ? "Loading…" : view.status();
        fitCentered(
                g, status, (bx0() + bx1()) / 2, v(156, D), width, view != null && view.progress() > 0 ? GOLD : IVORY);
    }

    /** Stone bricks in staggered courses, framed in copper. */
    private void bricks(GuiGraphicsExtractor g) {
        rim(g, STONE);
        int x0 = bx0() + 1, x1 = bx1() - 1, y0 = by0() + 1, y1 = bottom() - 1;
        for (int row = 0; y0 + row * 9 < y1; row++) {
            int y = y0 + row * 9;
            g.fill(x0, y, x1, y + 1, MORTAR);
            for (int bx = x0 - (row % 2) * 11; bx < x1; bx += 22) {
                int seam = Math.max(x0, bx);
                if (bx >= x0) g.fill(seam, y, seam + 1, Math.min(y + 9, y1), MORTAR);
                int shade = ((bx * 31 + row * 17) & 3) * 0x00030303;
                g.fill(Math.max(x0, bx + 1), y + 1, Math.min(x1, bx + 22), Math.min(y + 2, y1), 0xFF433E39 + shade);
            }
        }
    }

    /** The furnace mouth: a stone-lipped arch, black inside, lit from the bottom by the fire. */
    private void mouth(GuiGraphicsExtractor g, int cx, int mw, int top, int bottomY, int heat) {
        int r = mw / 2, h = bottomY - top;
        for (int pass = 0; pass < 2; pass++) {
            int grow = pass == 0 ? 3 : 0;
            for (int dy = -grow; dy < h; dy++) {
                int rr = r + grow;
                int half =
                        dy + grow < rr ? (int) Math.sqrt(rr * rr - (double) (rr - dy - grow) * (rr - dy - grow)) : rr;
                int color;
                if (pass == 0) color = LIP;
                else {
                    float glow =
                            Math.max(0, (dy - h * .35f) / (h * .65f)) * (heat > 0 ? .4f + .6f * heat / 1000f : .12f);
                    int red = 0x12 + (int) (0xB0 * glow),
                            green = 0x0B + (int) (0x48 * glow),
                            blue = 0x07 + (int) (0x10 * glow);
                    color = 0xFF000000 | red << 16 | green << 8 | blue;
                }
                g.fill(cx - half, top + dy, cx + half, top + dy + 1, color);
            }
        }
        g.fill(cx - r - 3, bottomY, cx + r + 3, bottomY + 2, 0xFF2A2623);
        if (heat <= 0) return;
        float t = seconds();
        for (int i = 0; i < 12; i++) {
            float age = (t * .7f + i * .137f) % 1;
            int px = cx + (int) (Math.sin(i * 2.4 + age * 3) * (r - 6));
            int py = bottomY - 3 - (int) (age * (h - 10));
            int a = (int) (220 * Math.sin(Math.PI * age));
            g.fill(px, py, px + 1, py + 1, a << 24 | (i % 3 == 0 ? 0xFFE7A0 : 0xFF8A3C));
        }
    }

    /** The fire between ingredient and fuel: its height is the fuel left burning. */
    private void flame(GuiGraphicsExtractor g, int cx, int top, int bottomY, int heat) {
        int h = bottomY - top;
        g.fill(cx - 9, top - 1, cx + 9, bottomY + 1, MORTAR);
        g.fill(cx - 8, top, cx + 8, bottomY, 0xFF140D09);
        int lit = h * heat / 1000;
        float t = seconds();
        for (int dy = 0; dy < h; dy++) {
            float k = dy / (float) h; // 0 at the bottom
            int half = (int) ((1 - k) * 7 * (.8f + .2f * (float) Math.sin(t * 9 + dy * .7f)));
            if (half <= 0) continue;
            int y = bottomY - 1 - dy;
            if (dy >= lit) {
                g.fill(cx - half, y, cx - half + 1, y + 1, 0xFF3A322A);
                g.fill(cx + half - 1, y, cx + half, y + 1, 0xFF3A322A);
                continue;
            }
            g.fill(cx - half, y, cx + half, y + 1, 0xFFE0571E);
            if (half > 2) g.fill(cx - half + 2, y, cx + half - 2, y + 1, 0xFFFFB13A);
            if (half > 4) g.fill(cx - half + 4, y, cx + half - 4, y + 1, 0xFFFFF0B0);
        }
    }
}
