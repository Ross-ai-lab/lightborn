package lightborn.client;

import static lightborn.client.ChestStyle.*;

import java.util.ArrayList;
import java.util.List;
import lightborn.ChestStationWork;
import lightborn.ChestStations.Station;
import lightborn.Enchanting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;

/**
 * The Anvil as an anvil: the name field over it, gear and material laid on its face with the result at the end, and
 * under it, in words, what the result changes (repair, new enchantments, the new name) and what it costs.
 */
final class AnvilTab extends ChestStationTab {
    private static final int D = 168;
    private static final int FACE = 0xFF464951, FACE_LIT = 0xFF6E727C, FACE_DARK = 0xFF2C2E34, BODY = 0xFF393C43;

    private EditBox name;
    private ItemStack renamedBase = ItemStack.EMPTY;
    private boolean nameDirty;
    private int nameDelay;

    private record Line(String text, int color) {}

    AnvilTab(CollectionScreen screen, int accent) {
        super(screen, Station.ANVIL, accent);
    }

    @Override
    void init() {
        super.init();
        name = s.add(new EditBox(font(), 0, 0, 80, 14, Component.literal("Item name")));
        name.setMaxLength(50);
        name.setHint(Component.literal("Type a new name"));
        if (!item(0).isEmpty()) name.setValue(item(0).getHoverName().getString());
        name.setResponder(text -> {
            nameDirty = true;
            nameDelay = 5;
        });
    }

    @Override
    String sentText(int action) {
        return action == ChestStationWork.RENAME ? name.getValue() : super.sentText(action);
    }

    @Override
    void tick(int ticks) {
        super.tick(ticks);
        if (nameDelay > 0 && --nameDelay == 0 && nameDirty) {
            if (busyAt >= 0) nameDelay = 2;
            else {
                nameDirty = false;
                act(ChestStationWork.RENAME, slot, "", item(0));
            }
        }
    }

    @Override
    void receive(ChestStationWork.Show response) {
        super.receive(response);
        if (name != null && !ItemStack.isSameItemSameComponents(renamedBase, item(0))) {
            renamedBase = item(0).copy();
            name.setValue(
                    renamedBase.isEmpty() ? "" : renamedBase.getHoverName().getString());
            nameDirty = false;
        }
    }

    @Override
    void layout(boolean on) {
        super.layout(on);
        name.visible = on;
        if (!on) {
            if (name.isFocused()) name.setFocused(false);
            return;
        }
        name.active = !item(0).isEmpty();
        int left = bx0() + 8 + font().width("Name") + 6;
        name.setPosition(left, v(5, D));
        name.setWidth(bx1() - 8 - left);
    }

    // ---------------------------------------------------------------- the anvil

    private int faceX0() {
        return bx0() + 20;
    }

    private int faceX1() {
        return bx1() - 10;
    }

    private int at(float share) {
        return faceX0() + Math.round((faceX1() - faceX0()) * share);
    }

    @Override
    int[] box(int i) {
        return switch (i) {
            case 0 -> new int[] {at(.15f) - 10, v(33, D), 20};
            case 1 -> new int[] {at(.43f) - 10, v(33, D), 20};
            default -> new int[] {at(.78f) - 12, v(31, D), 24};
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

    @Override
    void drawBench(GuiGraphicsExtractor g, int mx, int my) {
        rim(g, 0xFF1A1B20);
        g.fillGradient(bx0() + 1, by0() + 1, bx1() - 1, bottom() - 1, 0xFF23252B, 0xFF121317);
        g.text(font(), "Name", bx0() + 8, v(8, D), item(0).isEmpty() ? DIM : IVORY, false);
        anvil(g);
        boolean ready = view != null && view.ready();
        slot(g, 0, FACE_DARK, false, mx, my);
        slot(g, 1, FACE_DARK, false, mx, my);
        slot(g, 2, FACE_DARK, ready, mx, my);
        int mid = v(43, D);
        plus(g, (at(.15f) + 10 + at(.43f) - 10) / 2, mid);
        arrowRight(g, at(.43f) + 13, at(.78f) - 16, mid, ready ? 1000 : 0, FACE_DARK, accent);
        int labelY = v(60, D);
        fitCentered(g, "Gear", at(.15f), labelY, 40, slot == 0 ? accent : 0xFFC9CED8);
        fitCentered(g, "Material", at(.43f), labelY, 46, slot == 1 ? accent : 0xFFC9CED8);
        fitCentered(g, "Result", at(.78f), labelY, 46, ready ? accent : 0xFFC9CED8);
        if (ready) strikeSparks(g, at(.78f), v(31, D) + 24);

        int x = bx0() + 8, width = bw() - 16, y = v(101, D);
        g.text(font(), "What it does", x, y, accent, false);
        y += 12;
        for (var line : lines()) {
            if (y > v(146, D)) break;
            y = wrap(g, line.text, x, y, width, line.color, 2);
        }
        cost(g, x, v(155, D));
    }

    private List<Line> lines() {
        var gear = item(0);
        var material = item(1);
        var result = item(2);
        var out = new ArrayList<Line>();
        if (gear.isEmpty()) {
            out.add(new Line("Put gear on the anvil, then:", IVORY));
            out.add(new Line("· repair it with its material or a twin", DIM));
            out.add(new Line("· add an enchanted book to combine", DIM));
            out.add(new Line("· or type a new name", DIM));
            return out;
        }
        if (result.isEmpty()) {
            if (material.isEmpty()) out.add(new Line("Add a material, or type a new name", IVORY));
            else {
                out.add(new Line(
                        material.getHoverName().getString() + " does nothing to "
                                + gear.getHoverName().getString(),
                        RED));
                out.add(new Line("Use its repair material, a twin, or an enchanted book", DIM));
            }
            return out;
        }
        if (gear.isDamageableItem() && result.getDamageValue() < gear.getDamageValue()) {
            int max = Math.max(1, gear.getMaxDamage());
            int before = 100 * (max - gear.getDamageValue()) / max, after = 100 * (max - result.getDamageValue()) / max;
            out.add(new Line("Repairs it: " + before + "% → " + after + "%", GREEN));
        }
        var had = EnchantmentHelper.getEnchantmentsForCrafting(gear);
        var gets = EnchantmentHelper.getEnchantmentsForCrafting(result);
        for (var entry : gets.entrySet()) {
            int level = entry.getIntValue(), old = had.getLevel(entry.getKey());
            if (level <= old) continue;
            String full = Enchantment.getFullname(entry.getKey(), level).getString();
            out.add(new Line((old == 0 ? "Adds " : "Raises to ") + full, GREEN));
        }
        String newName = result.getHoverName().getString();
        if (!newName.equals(gear.getHoverName().getString()))
            out.add(new Line("Renames it \"" + newName + "\"", IVORY));
        if (out.isEmpty()) out.add(new Line("Ready to take", IVORY));
        return out;
    }

    private void cost(GuiGraphicsExtractor g, int x, int y) {
        if (view == null || item(2).isEmpty() || view.price() < 0) return;
        int price = view.price();
        var player = mc().player;
        boolean free = player != null && player.hasInfiniteMaterials();
        int have = player == null ? 0 : Enchanting.count(player, Items.LAPIS_LAZULI);
        stack(g, Items.LAPIS_LAZULI.getDefaultInstance(), x, y - 1, 10, false);
        String text = price == 0 ? "Free" : "Costs " + price + " lapis · you have " + (free ? "plenty" : have);
        g.text(
                font(),
                font().plainSubstrByWidth(text, bw() - 30),
                x + 13,
                y,
                price == 0 || free || have >= price ? GOLD : RED,
                false);
    }

    /** The anvil itself: horned face, waist and foot, in dark iron. */
    private void anvil(GuiGraphicsExtractor g) {
        int x0 = faceX0(), x1 = faceX1(), top = v(26, D), face = v(71, D), waist = v(82, D), foot = v(93, D);
        for (int i = 0; i < 12; i++) g.fill(x0 - 12 + i, top + i, x0, top + i + 1, i < 2 ? FACE_LIT : FACE);
        g.fill(x0, top, x1, face, FACE);
        g.fill(x0 - 12, top, x1, top + 2, FACE_LIT);
        g.fill(x0, face - 2, x1, face, FACE_DARK);
        int w = (x1 - x0) * 21 / 100, c = (x0 + x1) / 2;
        g.fill(c - w, face, c + w, waist, BODY);
        int fw = (x1 - x0) * 36 / 100;
        g.fill(c - fw + 4, waist, c + fw - 4, waist + 3, FACE);
        g.fill(c - fw, waist + 3, c + fw, foot, BODY);
        g.fill(c - fw, waist + 3, c + fw, waist + 4, FACE_LIT);
    }

    private void plus(GuiGraphicsExtractor g, int x, int y) {
        g.fill(x - 3, y - 1, x + 4, y + 1, 0xFFC9CED8);
        g.fill(x - 1, y - 3, x + 1, y + 4, 0xFFC9CED8);
    }

    /** A hammer's sparks off the result, once every second and a half, while it is ready. */
    private void strikeSparks(GuiGraphicsExtractor g, int x, int y) {
        float phase = seconds() % 1.5f / .6f;
        if (phase >= 1) return;
        int alpha = (int) (255 * (1 - phase));
        for (int i = 0; i < 8; i++) {
            double angle = Math.PI + i * Math.PI / 7;
            int px = x + (int) (Math.cos(angle) * 16 * phase);
            int py = y + (int) (Math.sin(angle) * 12 * phase + 14 * phase * phase);
            g.fill(px, py, px + 1, py + 1, alpha << 24 | (i % 2 == 0 ? 0xFFF1C1 : 0xFFB34D));
        }
    }
}
