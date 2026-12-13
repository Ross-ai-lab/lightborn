package lightborn;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.GameType;

/**
 * The creative inventory's search (owner, 2026-11-16: it crashed). Search builds every item's tooltip, so first every
 * Lightborn item's tooltip is built in a world, then "light" is typed into the open creative inventory and the results
 * are photographed.
 */
public final class CreativeSearchClientTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        ctx.getInput().resizeWindow(1600, 900);
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            ctx.waitTicks(60);
            sp.getServer()
                    .runOnServer(s -> s.getPlayerList().getPlayers().getFirst().setGameMode(GameType.CREATIVE));
            sp.getServer().runCommand("title @a clear");
            ctx.waitTicks(10);
            String broken = ctx.computeOnClient(mc -> {
                var context = Item.TooltipContext.of(mc.level);
                int built = 0;
                for (Item item : BuiltInRegistries.ITEM) {
                    if (!BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(Lightborn.MOD_ID)) continue;
                    try {
                        new ItemStack(item).getTooltipLines(context, mc.player, TooltipFlag.Default.NORMAL);
                        built++;
                    } catch (RuntimeException e) {
                        return BuiltInRegistries.ITEM.getKey(item) + ": " + e;
                    }
                }
                return built == 0 ? "no Lightborn items" : null;
            });
            if (broken != null) throw new AssertionError("A tooltip throws, so creative search would crash: " + broken);
            // Lightborn's catalogue builds the creative tabs before the creative screen ever opens (owner, 2026-12-13:
            // every search came back empty). Do exactly that here, so the screen finds nothing left to rebuild.
            ctx.runOnClient(mc -> net.minecraft.world.item.CreativeModeTabs.tryRebuildTabContents(
                    mc.level.enabledFeatures(), false, mc.getConnection().registryAccess()));

            ctx.getInput().pressKey(InputConstants.KEY_E);
            ctx.waitTicks(10);
            // The search tab is the compass at the top right of the creative window (1600 x 900 window, GUI scale
            // auto): click it, then type.
            ctx.getInput().setCursorPos(1052, 212);
            ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
            ctx.waitTicks(5);
            ctx.getInput().typeChars("light");
            ctx.waitTicks(40);
            // Every result must match the search, and Lightborn's Light gear must be among them.
            String result = ctx.computeOnClient(mc -> {
                if (!(mc.gui.screen() instanceof CreativeModeInventoryScreen screen)) return "no creative screen";
                // The whole result list, not just the visible page. Before the fix, "New for the Light" on every
                // tooltip made planks and stone match "light".
                var results = screen.getMenu().items;
                int lightborn = 0;
                boolean planks = false;
                for (ItemStack stack : results) {
                    var key = BuiltInRegistries.ITEM.getKey(stack.getItem());
                    if (key.getNamespace().equals(Lightborn.MOD_ID)
                            && key.getPath().contains("light")) lightborn++;
                    if (key.getPath().equals("oak_planks")) planks = true;
                }
                return lightborn > 0 && !planks
                        ? null
                        : "results=" + results.size() + " lightborn light items=" + lightborn + " oak planks=" + planks;
            });
            ctx.takeScreenshot("creative_search_light");
            if (result != null) throw new AssertionError("Creative search for \"light\" failed: " + result);
            // A spell by its shown name: the tome must be found (owner, 2026-12-13: searches found nothing).
            for (int i = 0; i < 5; i++) ctx.getInput().pressKey(InputConstants.KEY_BACKSPACE);
            ctx.getInput().typeChars("essence drain");
            ctx.waitTicks(40);
            String tome = ctx.computeOnClient(mc -> {
                if (!(mc.gui.screen() instanceof CreativeModeInventoryScreen screen)) return "no creative screen";
                for (ItemStack stack : screen.getMenu().items)
                    if (BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().equals("tome_siphon")) return null;
                return "results=" + screen.getMenu().items.size() + ", no Tome of Essence Drain";
            });
            ctx.takeScreenshot("creative_search_essence_drain");
            if (tome != null) throw new AssertionError("Creative search for \"essence drain\" failed: " + tome);
            // "boss" and "bosses" list every boss egg, Lightborn's and vanilla's (owner, 2026-12-13).
            for (String word : new String[] {"boss", "bosses"}) {
                for (int i = 0; i < 20; i++) ctx.getInput().pressKey(InputConstants.KEY_BACKSPACE);
                ctx.getInput().typeChars(word);
                ctx.waitTicks(40);
                String bosses = ctx.computeOnClient(mc -> {
                    if (!(mc.gui.screen() instanceof CreativeModeInventoryScreen screen)) return "no creative screen";
                    var found = new java.util.HashSet<String>();
                    for (ItemStack stack : screen.getMenu().items)
                        found.add(BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath());
                    var missing = new java.util.ArrayList<String>();
                    for (String egg : new String[] {
                        "tidebell_spawn_egg",
                        "canopy_serpent_spawn_egg",
                        "gorath_spawn_egg",
                        "warden_spawn_egg",
                        "ender_dragon_spawn_egg",
                        "wither_spawn_egg"
                    }) if (!found.contains(egg)) missing.add(egg);
                    return missing.isEmpty() ? null : "found " + found.size() + ", missing " + missing;
                });
                ctx.takeScreenshot("creative_search_" + word);
                if (bosses != null) throw new AssertionError("Creative search for \"" + word + "\" failed: " + bosses);
            }
            System.out.println("LIGHTBORN CREATIVE SEARCH PASS");
        }
    }
}
