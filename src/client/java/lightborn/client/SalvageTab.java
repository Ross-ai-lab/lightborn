package lightborn.client;

import static lightborn.client.ChestStyle.*;

import lightborn.ChestSalvage;
import lightborn.ModItems;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** The Anvil's salvage page previews a single held piece before confirming the exchange. */
final class SalvageTab extends ChestTab {
    private Button exchange, keep;
    private ItemStack confirmed = ItemStack.EMPTY;

    SalvageTab(CollectionScreen screen) {
        super(screen);
    }

    @Override
    void init() {
        exchange = s.add(Button.builder(Component.literal("Salvage gear"), b -> exchange())
                .bounds(0, 0, 110, 18)
                .build());
        keep = s.add(Button.builder(Component.literal("Keep gear"), b -> confirmed = ItemStack.EMPTY)
                .bounds(0, 0, 76, 18)
                .build());
    }

    @Override
    void opened() {
        confirmed = ItemStack.EMPTY;
    }

    private ItemStack held() {
        return mc().player.getMainHandItem();
    }

    private void exchange() {
        var item = held();
        if (ChestSalvage.value(item) == 0) return;
        if (!confirmed.isEmpty() && ItemStack.matches(confirmed, item)) {
            ClientPlayNetworking.send(new ChestSalvage.Give(s.chest, confirmed));
            confirmed = ItemStack.EMPTY;
        } else {
            confirmed = item.copy();
        }
    }

    @Override
    void layout(boolean on) {
        if (!on) {
            exchange.visible = keep.visible = false;
            return;
        }
        if (!ItemStack.matches(confirmed, held())) confirmed = ItemStack.EMPTY;
        boolean checking = !confirmed.isEmpty();
        int center = s.gridX() + s.gridW() / 2, bottom = s.top() + s.h() - 31;
        exchange.visible = true;
        exchange.active = ChestSalvage.value(held()) > 0;
        exchange.setMessage(Component.literal(checking ? "Confirm salvage" : "Salvage gear"));
        exchange.setPosition(center + (checking ? -16 : -55), bottom);
        keep.visible = checking;
        keep.setPosition(center - 98, bottom);
    }

    private void centered(GuiGraphicsExtractor g, String label, int x, int y, int color) {
        g.text(font(), label, x - font().width(label) / 2, y, color, false);
    }

    @Override
    void draw(GuiGraphicsExtractor g, int mx, int my) {
        int x = s.gridX(), right = x + s.gridW(), center = (x + right) / 2;
        int top = s.top() + HEAD + 19, bottom = s.top() + s.h() - 10;
        int mid = (top + bottom - 20) / 2;
        g.fill(x, top, right, bottom, 0xFF76634D);
        g.fillGradient(x + 1, top + 1, right - 1, bottom - 1, 0xFF352D28, 0xFF19130E);
        var held = held();
        int pays = ChestSalvage.value(held);
        int leftPedestal = center - 57, rightPedestal = center + 57;
        for (int pedestal : new int[] {leftPedestal, rightPedestal}) {
            g.fillGradient(pedestal - 27, mid + 18, pedestal + 27, mid + 27, 0xFFAD8754, 0xFF412D1C);
            g.fill(pedestal - 24, mid + 18, pedestal + 24, mid + 19, GOLD);
        }
        String name =
                held.isEmpty() ? "Hold gear to salvage" : held.getHoverName().getString();
        centered(g, font().plainSubstrByWidth(name, s.gridW() - 24), center, top + 14, IVORY);
        if (!held.isEmpty()) icon(g, held, leftPedestal, mid);
        if (pays > 0) {
            icon(g, new ItemStack(ModItems.SPARK), rightPedestal, mid);
            centered(g, "→", center, mid - 3, GOLD);
            centered(g, "+" + pays + (pays == 1 ? " Spark" : " Sparks"), rightPedestal, mid + 34, GOLD);
        }
        String note = !confirmed.isEmpty()
                ? "Confirm to give up this piece permanently"
                : pays == 0
                        ? "Hold a rolled or upgraded piece in your main hand"
                        : "Rarity, material, and purchased upgrades set the payout";
        centered(g, font().plainSubstrByWidth(note, s.gridW() - 18), center, bottom - 36, DIM);
    }

    private void icon(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {
        g.pose().pushMatrix();
        g.pose().translate(x - 16, y - 16);
        g.pose().scale(2);
        g.item(stack, 0, 0);
        g.pose().popMatrix();
    }
}
