package lightborn.test;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lightborn.BossPatterns;
import lightborn.Bosses;
import lightborn.CastleCrab;
import lightborn.CastleCrabMoves;
import lightborn.Collection;
import lightborn.DragonStory;
import lightborn.EclipseLeviathan;
import lightborn.EclipseLeviathanMoves;
import lightborn.ElderWorldTree;
import lightborn.ElderWorldTreeMoves;
import lightborn.ExpansionClientTest;
import lightborn.LootBeams;
import lightborn.LootRoller;
import lightborn.MammothFortress;
import lightborn.ModData;
import lightborn.ModEntities;
import lightborn.ModItems;
import lightborn.Progression;
import lightborn.Refugee;
import lightborn.SpawnHut;
import lightborn.Spell;
import lightborn.SpellUpgrades;
import lightborn.Spells;
import lightborn.StarWhale;
import lightborn.StarWhaleMoves;
import lightborn.TempleMammoth;
import lightborn.TempleMammothMoves;
import lightborn.client.CollectionScreen;
import lightborn.client.DragonDialogueScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The screenshot tour, in named scenes (README.md, Testing rules). {@code tools/build.ps1 -Shots 'cage,flight'} runs only
 * those scenes (through {@code LIGHTBORN_SHOTS}), and a world none of the chosen scenes needs is never made. Every field
 * scene starts from the same place, loadout, time and light ({@link #fresh}), so any scene runs alone exactly as it
 * runs in the whole tour. Screenshots land in the run folder's screenshots directory.
 */
public class VisualTest implements FabricClientGameTest {
    /** Scenes in the generated world with the spawn hut, in order. */
    static final List<String> HUT = List.of(
            "hut",
            "chest",
            "chest_gui4",
            "chest_stations",
            "chest_workshop",
            "chest_crafting",
            "chest_hands",
            "hut_outside",
            "loot_beams",
            "showcase",
            "title");

    private static void chestButton(ClientGameTestContext ctx, String label) {
        double[] point = ctx.computeOnClient(mc -> {
            var button = mc.gui.screen().children().stream()
                    .filter(Button.class::isInstance)
                    .map(Button.class::cast)
                    .filter(b -> b.visible && b.getMessage().getString().equals(label))
                    .findFirst()
                    .orElseThrow();
            double scale = mc.getWindow().getGuiScale();
            return new double[] {
                (button.getX() + button.getWidth() / 2.0) * scale, (button.getY() + button.getHeight() / 2.0) * scale
            };
        });
        ctx.getInput().setCursorPos(point[0], point[1]);
        ctx.waitTicks(2);
        ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
    }

    /** Clicks a point given in GUI pixels; a null point (nothing found to click) is a failed check. */
    private static void clickGui(ClientGameTestContext ctx, double[] gui) {
        Soft.require(gui != null, "Nothing to click: the station picker did not list the expected item");
        if (gui == null) return;
        double scale = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
        ctx.getInput().setCursorPos(gui[0] * scale, gui[1] * scale);
        ctx.waitTicks(2);
        ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
    }

    private static void stationPick(
            ClientGameTestContext ctx,
            BlockPos chest,
            lightborn.ChestStations.Station station,
            int slot,
            int source,
            ItemStack stack) {
        ctx.runOnClient(mc -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(
                new lightborn.ChestStationWork.Ask(
                        chest,
                        station.ordinal(),
                        0,
                        slot,
                        lightborn.ChestStationWork.PUT_STACK,
                        0,
                        "",
                        "@" + source,
                        stack)));
        ctx.waitTicks(5);
    }

    /** Scenes in the open field beside the hut, in order. */
    static final List<String> FIELD = List.of(
            "zombies",
            "monster_kinds",
            "lantern_moth",
            "fallen_star",
            "shade_stalker",
            "giants",
            "cage",
            "taunt",
            "flight",
            "refugees",
            "hud",
            "upgrades",
            "light_gear",
            "light_arms",
            "ice_staff",
            "storm_staff",
            "school_staffs",
            "epic_staffs",
            "staff_repairs",
            "tooltips",
            "meteor",
            "ore_sight",
            "water_splash",
            "earthshatter",
            "gravity_well",
            "five_new_tomes",
            "new_spells",
            "spell_audit",
            "timeline",
            "frostbolt_fusillade",
            "poor_mans_rose",
            "guanyin",
            "frost_nova",
            "moon",
            "spirit_wolves",
            "roaming_bosses",
            "ancient_bosses",
            "serpent",
            "boss_moves",
            "castle_crab",
            "star_whale",
            "temple_mammoth",
            "elder_world_tree",
            "eclipse_leviathan",
            "expansion",
            "myth_enemies",
            "myth_bosses",
            "myth_world",
            "myth_cosmic",
            "myth_spells",
            "reworks",
            "boss_eggs",
            "boss",
            "encounter",
            "spellstone",
            "spellstone_totem",
            "ice_crystal",
            "spirit_walk",
            "nest",
            "nether_nest",
            "dark",
            "hollow",
            "hollow_hazards",
            "third_shelf",
            "fourth_shelf",
            "fifth_shelf",
            "sixth_shelf",
            "seventh_shelf",
            "eighth_shelf",
            "frost_butterflies",
            "steed",
            "journal",
            "guide");

    private static final Set<String> WANTED = Arrays.stream(
                    System.getenv().getOrDefault("LIGHTBORN_SHOTS", "").split(","))
            .map(String::trim)
            .filter(s -> !s.isEmpty())
            .collect(Collectors.toSet());

    /** Where every field scene starts, and the loadout it starts with (set once, on the first field scene). */
    static Vec3 field;

    private static ItemStack staff = ItemStack.EMPTY, fireball = ItemStack.EMPTY;

    private static boolean wanted(String scene) {
        return WANTED.isEmpty() || WANTED.contains(scene);
    }

    private static boolean anyOf(List<String> scenes) {
        return scenes.stream().anyMatch(VisualTest::wanted);
    }

    /** True when {@code name} should run now; names it for the heartbeat and the log. */
    private static boolean scene(String name) {
        if (!wanted(name)) return false;
        Soft.step(name);
        return true;
    }

    @Override
    public void runTest(ClientGameTestContext ctx) {
        var known = Stream.concat(HUT.stream(), FIELD.stream()).toList();
        for (String name : WANTED)
            Soft.require(known.contains(name), "no VisualTest scene named " + name + "; the scenes are " + known);
        ctx.getInput().resizeWindow(1600, 900);
        if (anyOf(HUT)) hutWorld(ctx);
        if (scene("title")) {
            ctx.waitTicks(20);
            ctx.takeScreenshot("lightborn_title");
        }
        if (anyOf(FIELD)) fieldWorld(ctx);
    }

    /** A real generated world: the spawn hut, its chest, loot beams, and the title-screen panorama capture. */
    private void hutWorld(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder()
                .setUseConsistentSettings(false)
                .adjustSettings(s -> {
                    s.setWorldType(s.getNormalPresetList().get(0));
                    s.setSeed("lightborn");
                    s.setDifficulty(Difficulty.PEACEFUL);
                })
                .create()) {
            sp.getServer().runCommand("time set 1000");
            sp.getServer().runOnServer(server -> {
                var rules = server.overworld().getGameRules();
                rules.set(GameRules.ADVANCE_TIME, false, server);
                rules.set(GameRules.ADVANCE_WEATHER, false, server);
            });
            sp.getServer().runCommand("weather clear");
            ctx.waitTicks(80);
            sp.getServer().runCommand("title @a clear"); // the new-world welcome title would cover the first scene
            BlockPos chestAt = sp.getServer()
                    .computeOnServer(server -> SpawnHut.lightChestAt(
                            server.overworld().getRespawnData().pos()));

            if (scene("hut")) {
                sp.getServer().runCommand("time set 1000");
                ctx.takeScreenshot("lightborn_hut_inside");
                // The chest's light ends at its 9-block ward (README: nothing outside the ward is lit; the ward glow
                // lights the inside on the client): 12 blocks out the chest gives no block light on any side.
                int outside = sp.getServer().computeOnServer(server -> {
                    ServerLevel level = server.overworld();
                    int best = 0;
                    for (int[] d :
                            new int[][] {{12, 0}, {-12, 0}, {0, 12}, {0, -12}, {9, 9}, {9, -9}, {-9, 9}, {-9, -9}}) {
                        for (int h = 0; h <= 2; h++)
                            best = Math.max(best, level.getBrightness(LightLayer.BLOCK, chestAt.offset(d[0], h, d[1])));
                    }
                    return best;
                });
                Soft.require(
                        outside == 0,
                        "Chest of Light light leaks past its ward: block light 12 blocks out is " + outside);
            }

            if (scene("chest")) {
                // The Chest of Light by the door, then its book with a few gifts given, some kept, and one opened.
                sp.getServer().runCommand("time set 1000");
                sp.getServer().runOnServer(server -> {
                    look(server, -1, 1, -0.5, 2, 1.2, 1);
                });
                ctx.waitTicks(10);
                ctx.getInput().lookAt(chestAt); // aim at the chest itself, wherever the hut put it
                ctx.waitTicks(20);
                ctx.takeScreenshot("lightborn_light_chest");
                sp.getServer().runOnServer(server -> {
                    Collection.ensure(player(server));
                    var sets = Collection.categories();
                    List<String> given =
                            new ArrayList<>(sets.get(sets.size() - 1).items());
                    given.addAll(sets.get(2).items().subList(0, 40));
                    player(server).setAttached(ModData.COLLECTION, given);
                    List<ItemStack> kept = new ArrayList<>();
                    for (int i = 0; i < 12; i += 3)
                        kept.add(new ItemStack(Collection.item(given.get(given.size() - 40 + i)), 1 + i * 5));
                    player(server).setAttached(ModData.STORAGE, kept);
                });
                ctx.waitTicks(5);
                ctx.setScreen(() -> {
                    var screen = new CollectionScreen(chestAt);
                    screen.select(2);
                    return screen;
                });
                ctx.waitTicks(5);
                ctx.takeScreenshot("lightborn_collection");
                // One opened: the panel and how it is made (the recipe comes from the server).
                ctx.runOnClient(mc -> {
                    if (mc.gui.screen() instanceof CollectionScreen screen) screen.pick("minecraft:chest");
                });
                ctx.waitTicks(10);
                ctx.takeScreenshot("lightborn_collection_recipe");
                ctx.runOnClient(mc -> {
                    if (mc.gui.screen() instanceof CollectionScreen screen)
                        screen.pick(Collection.categories().get(2).items().get(0));
                });
                ctx.waitTicks(10);
                ctx.takeScreenshot("lightborn_collection_kept");
                ctx.setScreen(() -> null);
            }

            if (scene("chest_stations")) {
                sp.getServer().runOnServer(server -> {
                    look(server, -1, 1, -.5, 2, 1.2, 1);
                    var player = player(server);
                    player.setGameMode(GameType.SURVIVAL);
                    player.setAttached(lightborn.ChestTabs.NIGHTS_SURVIVED, 1);
                    player.getInventory().setItem(7, new ItemStack(ModItems.SPARK, 64));
                    player.getInventory().setItem(8, new ItemStack(ModItems.SPARK, 32));
                    player.getInventory().setItem(9, new ItemStack(Items.RAW_IRON, 4));
                    player.getInventory().setItem(10, new ItemStack(Items.COAL, 2));
                    player.getInventory().setItem(11, new ItemStack(Items.IRON_INGOT, 2));
                    var sword = new ItemStack(Items.IRON_SWORD);
                    sword.setDamageValue(100);
                    player.getInventory().setItem(12, sword);
                    player.getInventory().setItem(13, new ItemStack(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE));
                    player.getInventory().setItem(14, new ItemStack(Items.DIAMOND_BOOTS));
                    player.getInventory().setItem(15, new ItemStack(Items.NETHERITE_INGOT));
                    player.getInventory()
                            .setItem(
                                    16,
                                    net.minecraft.world.item.alchemy.PotionContents.createItemStack(
                                            Items.POTION, net.minecraft.world.item.alchemy.Potions.WATER));
                    player.getInventory().setItem(17, new ItemStack(Items.NETHER_WART));
                    player.getInventory().setItem(18, new ItemStack(Items.BLAZE_POWDER));
                });
                ctx.waitTicks(12);
                ctx.getInput().resizeWindow(1920, 1080);
                var chest = ctx.computeOnClient(mc -> {
                    mc.options.guiScale().set(4);
                    mc.resizeGui();
                    var screen = new CollectionScreen(chestAt);
                    mc.gui.setScreen(screen);
                    screen.select(-2);
                    return screen;
                });
                ctx.waitTicks(30);
                ctx.runOnClient(mc -> mc.gui.toastManager().clear());
                chestButton(ctx, "Unlock Tabs");
                ctx.waitTicks(5);
                ctx.takeScreenshot("lightborn_chest_stations");
                chestButton(ctx, "Workstation Upgrades");
                ctx.waitTicks(3);
                ctx.takeScreenshot("lightborn_chest_workstation_upgrades");
                Soft.require(
                        ctx.computeOnClient(mc -> chest.outOfFrame().isEmpty()
                                && chest.cutLabels().isEmpty()),
                        "A station shop button crosses the frame or clips its label");
                sp.getServer().runOnServer(server -> {
                    for (var station : List.of(
                            lightborn.ChestStations.Station.FURNACE,
                            lightborn.ChestStations.Station.ANVIL,
                            lightborn.ChestStations.Station.SMITHING,
                            lightborn.ChestStations.Station.BREWING))
                        lightborn.ChestStations.purchase(player(server), chestAt, station.ordinal());
                });
                ctx.waitTicks(10);
                ctx.runOnClient(mc -> chest.select(CollectionScreen.FURNACE));
                ctx.waitTicks(10);
                ctx.runOnClient(mc -> mc.gui.toastManager().clear());
                ctx.getInput().setCursorPos(12, 12);
                ctx.takeScreenshot("lightborn_chest_furnace_ingredients");
                clickGui(
                        ctx,
                        ctx.computeOnClient(
                                mc -> chest.stationChoice(lightborn.ChestStations.Station.FURNACE, Items.RAW_IRON)));
                ctx.waitTicks(10);
                Soft.require(
                        sp.getServer()
                                .computeOnServer(
                                        server -> player(server).getInventory().countItem(Items.RAW_IRON) == 3),
                        "Clicking an ingredient did not load one item from the inventory");
                clickGui(ctx, ctx.computeOnClient(mc -> chest.stationSlot(lightborn.ChestStations.Station.FURNACE, 1)));
                ctx.waitTicks(12);
                ctx.takeScreenshot("lightborn_chest_furnace_fuel");
                clickGui(
                        ctx,
                        ctx.computeOnClient(
                                mc -> chest.stationChoice(lightborn.ChestStations.Station.FURNACE, Items.COAL)));
                ctx.waitTicks(20);
                Soft.require(
                        sp.getServer()
                                .computeOnServer(
                                        server -> player(server).getInventory().countItem(Items.COAL) == 1),
                        "Clicking a fuel choice did not load coal into the Furnace");
                ctx.getInput().setCursorPos(12, 12);
                ctx.takeScreenshot("lightborn_chest_furnace");
                ctx.runOnClient(mc -> chest.select(CollectionScreen.ANVIL));
                ctx.waitTicks(5);
                var sword = new ItemStack(Items.IRON_SWORD);
                sword.setDamageValue(100);
                stationPick(ctx, chestAt, lightborn.ChestStations.Station.ANVIL, 0, 12, sword);
                stationPick(
                        ctx, chestAt, lightborn.ChestStations.Station.ANVIL, 1, 11, new ItemStack(Items.IRON_INGOT));
                ctx.waitTicks(5);
                ctx.takeScreenshot("lightborn_chest_anvil");
                // Double-clicking a loaded slot returns its item to the bag (owner, 2026-11-25).
                double[] material =
                        ctx.computeOnClient(mc -> chest.stationSlot(lightborn.ChestStations.Station.ANVIL, 1));
                clickGui(ctx, material);
                ctx.waitTicks(3);
                clickGui(ctx, material);
                ctx.waitTicks(1);
                clickGui(ctx, material);
                ctx.waitTicks(10);
                Soft.require(
                        sp.getServer()
                                .computeOnServer(
                                        server -> player(server).getInventory().countItem(Items.IRON_INGOT) == 2),
                        "Double-clicking the Anvil's loaded material did not return it to the bag");
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    p.setItemInHand(
                            InteractionHand.MAIN_HAND,
                            lightborn.LootRoller.roll(
                                    p.getRandom(),
                                    lightborn.LootRoller.Rarity.RARE,
                                    ModItems.Tier.IRON,
                                    ModItems.Kind.AXE));
                });
                chestButton(ctx, "Salvage");
                ctx.waitTicks(5);
                ctx.takeScreenshot("lightborn_chest_anvil_salvage");
                chestButton(ctx, "Smithing");
                ctx.waitTicks(5);
                stationPick(
                        ctx,
                        chestAt,
                        lightborn.ChestStations.Station.SMITHING,
                        0,
                        13,
                        new ItemStack(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE));
                stationPick(
                        ctx,
                        chestAt,
                        lightborn.ChestStations.Station.SMITHING,
                        1,
                        14,
                        new ItemStack(Items.DIAMOND_BOOTS));
                stationPick(
                        ctx,
                        chestAt,
                        lightborn.ChestStations.Station.SMITHING,
                        2,
                        15,
                        new ItemStack(Items.NETHERITE_INGOT));
                ctx.takeScreenshot("lightborn_chest_smithing");
                ctx.runOnClient(mc -> chest.select(CollectionScreen.BREWING));
                ctx.waitTicks(5);
                stationPick(
                        ctx,
                        chestAt,
                        lightborn.ChestStations.Station.BREWING,
                        0,
                        16,
                        net.minecraft.world.item.alchemy.PotionContents.createItemStack(
                                Items.POTION, net.minecraft.world.item.alchemy.Potions.WATER));
                stationPick(
                        ctx, chestAt, lightborn.ChestStations.Station.BREWING, 3, 17, new ItemStack(Items.NETHER_WART));
                stationPick(
                        ctx,
                        chestAt,
                        lightborn.ChestStations.Station.BREWING,
                        4,
                        18,
                        new ItemStack(Items.BLAZE_POWDER));
                ctx.waitTicks(20);
                ctx.takeScreenshot("lightborn_chest_brewing");
                Soft.require(
                        ctx.computeOnClient(
                                mc -> mc.gui.screen() == chest && mc.player.containerMenu == mc.player.inventoryMenu),
                        "An embedded station replaced the Chest screen or inventory menu");
                ctx.setScreen(() -> null);
            }

            if (scene("chest_workshop")) {
                var map = sp.getServer().computeOnServer(server -> {
                    look(server, -1, 1, -.5, 2, 1.2, 1);
                    var p = player(server);
                    p.setGameMode(GameType.SURVIVAL);
                    p.getInventory().clearContent();
                    p.getInventory().setItem(8, new ItemStack(ModItems.SPARK, 64));
                    p.getInventory().setItem(9, new ItemStack(ModItems.SPARK, 64));
                    for (var station : List.of(
                            lightborn.ChestStations.Station.CRAFTING,
                            lightborn.ChestStations.Station.CARTOGRAPHY,
                            lightborn.ChestStations.Station.ENCHANTING,
                            lightborn.ChestStations.Station.BOOKSHELVES,
                            lightborn.ChestStations.Station.ANVIL))
                        lightborn.ChestStations.purchase(p, chestAt, station.ordinal());
                    p.setAttached(ModData.STORAGE, List.of(new ItemStack(ModItems.SPARK, 100)));
                    p.getInventory().setItem(0, new ItemStack(Items.OAK_LOG, 4));
                    p.getInventory().setItem(10, new ItemStack(Items.DIAMOND_SWORD));
                    p.getInventory().setItem(11, new ItemStack(Items.LAPIS_LAZULI, 9));
                    var filled = net.minecraft.world.item.MapItem.create(
                            p.level(), p.getBlockX(), p.getBlockZ(), (byte) 0, true, false);
                    p.getInventory().setItem(12, filled);
                    p.getInventory().setItem(13, new ItemStack(Items.PAPER));
                    return filled.copy();
                });
                ctx.getInput().resizeWindow(1920, 1080);
                var chest = ctx.computeOnClient(mc -> {
                    mc.options.guiScale().set(4);
                    mc.resizeGui();
                    var screen = new CollectionScreen(chestAt);
                    mc.gui.setScreen(screen);
                    screen.select(0);
                    return screen;
                });
                ctx.waitTicks(15);
                chestButton(ctx, "Deposit items");
                ctx.waitTicks(3);
                ctx.runOnClient(mc -> mc.gui.toastManager().clear());
                ctx.takeScreenshot("lightborn_chest_deposit");
                final int[] dims = ctx.computeOnClient(mc -> {
                    int w = mc.getWindow().getGuiScaledWidth(),
                            h = mc.getWindow().getGuiScaledHeight();
                    int cell = Math.clamp((w - 30) / 9, 14, 22);
                    return new int[] {(w - (cell * 9 + 24)) / 2, (h - (cell * 4 + 82)) / 2, cell};
                });
                clickGui(ctx, new double[] {dims[0] + 12 + dims[2] / 2, dims[1] + 65 + dims[2] * 3.5});
                clickGui(ctx, new double[] {dims[0] + 60, dims[1] + 36});
                ctx.waitTicks(5);
                Soft.require(
                        sp.getServer()
                                .computeOnServer(server -> Collection.stored(player(server), "minecraft:oak_log")
                                                .getCount()
                                        == 4),
                        "The deposit tray did not move the selected slot into storage");
                ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
                ctx.runOnClient(mc -> chest.pick("minecraft:oak_planks"));
                ctx.waitTicks(10);
                chestButton(ctx, "Craft");
                ctx.waitTicks(5);
                Soft.require(
                        sp.getServer()
                                .computeOnServer(
                                        server -> player(server).getInventory().countItem(Items.OAK_PLANKS) == 4),
                        "The Collection Craft button did not make the displayed planks");
                ctx.runOnClient(mc -> chest.pick("lightborn:spark"));
                ctx.waitTicks(10);
                double[] take = ctx.computeOnClient(mc -> {
                    var button = mc.gui.screen().children().stream()
                            .filter(Button.class::isInstance)
                            .map(Button.class::cast)
                            .filter(b -> b.visible && b.getMessage().getString().equals("Take 1"))
                            .findFirst()
                            .orElseThrow();
                    double scale = mc.getWindow().getGuiScale();
                    return new double[] {
                        (button.getX() + button.getWidth() / 2.0) * scale,
                        (button.getY() + button.getHeight() / 2.0) * scale
                    };
                });
                ctx.getInput().setCursorPos(take[0], take[1]);
                ctx.waitTicks(2);
                ctx.getInput().holdMouse(InputConstants.MOUSE_BUTTON_LEFT);
                ctx.waitTicks(30);
                int midpoint = sp.getServer()
                        .computeOnServer(server -> Collection.stored(player(server), "lightborn:spark")
                                .getCount());
                ctx.waitTicks(30);
                ctx.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_LEFT);
                ctx.waitTicks(3);
                int remaining = sp.getServer()
                        .computeOnServer(server -> Collection.stored(player(server), "lightborn:spark")
                                .getCount());
                Soft.require(
                        midpoint < 99 && midpoint - remaining > 100 - midpoint,
                        "Take 1 did not accelerate while held: " + midpoint + " then " + remaining);
                ctx.waitTicks(8);
                Soft.require(
                        sp.getServer()
                                        .computeOnServer(server -> Collection.stored(player(server), "lightborn:spark")
                                                .getCount())
                                == remaining,
                        "Take 1 kept withdrawing after release");

                ctx.runOnClient(mc -> chest.select(CollectionScreen.CRAFTING));
                ctx.waitTicks(5);
                chestButton(ctx, "Cartography");
                stationPick(ctx, chestAt, lightborn.ChestStations.Station.CARTOGRAPHY, 0, 12, map);
                stationPick(
                        ctx, chestAt, lightborn.ChestStations.Station.CARTOGRAPHY, 1, 13, new ItemStack(Items.PAPER));
                ctx.runOnClient(mc -> mc.gui.toastManager().clear());
                ctx.takeScreenshot("lightborn_chest_cartography");
                clickGui(
                        ctx,
                        ctx.computeOnClient(mc -> chest.stationSlot(lightborn.ChestStations.Station.CARTOGRAPHY, 2)));
                ctx.waitTicks(8);
                Soft.require(
                        sp.getServer()
                                .computeOnServer(
                                        server -> player(server).getInventory().countItem(Items.FILLED_MAP) == 1
                                                && player(server).getInventory().countItem(Items.PAPER) == 0),
                        "The Cartography page did not consume paper and return an expanded map");

                ctx.runOnClient(mc -> chest.select(CollectionScreen.ENCHANTING));
                stationPick(
                        ctx,
                        chestAt,
                        lightborn.ChestStations.Station.ENCHANTING,
                        0,
                        10,
                        new ItemStack(Items.DIAMOND_SWORD));
                stationPick(
                        ctx,
                        chestAt,
                        lightborn.ChestStations.Station.ENCHANTING,
                        1,
                        11,
                        new ItemStack(Items.LAPIS_LAZULI));
                ctx.runOnClient(mc -> mc.gui.toastManager().clear());
                ctx.takeScreenshot("lightborn_chest_enchanting");
                Soft.require(
                        ctx.computeOnClient(mc -> chest.outOfFrame().isEmpty()
                                && chest.cutLabels().isEmpty()),
                        "Enchanting overflowed its frame or clipped a button");
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    var fromChest = lightborn.LootRoller.roll(
                            p.getRandom(), lightborn.LootRoller.Rarity.RARE, ModItems.Tier.IRON, ModItems.Kind.AXE);
                    var fromBag = lightborn.LootRoller.roll(
                            p.getRandom(), lightborn.LootRoller.Rarity.RARE, ModItems.Tier.IRON, ModItems.Kind.SWORD);
                    p.setAttached(ModData.STORAGE, List.of(fromChest));
                    p.getInventory().setItem(17, fromBag);
                });
                ctx.runOnClient(mc -> chest.select(CollectionScreen.ANVIL));
                ctx.waitTicks(6);
                chestButton(ctx, "Salvage");
                ctx.waitTicks(8);
                var first = ctx.computeOnClient(mc -> {
                    var search = mc.gui.screen().children().stream()
                            .filter(net.minecraft.client.gui.components.EditBox.class::isInstance)
                            .map(net.minecraft.client.gui.components.EditBox.class::cast)
                            .filter(net.minecraft.client.gui.components.EditBox::isVisible)
                            .findFirst()
                            .orElseThrow();
                    return new double[] {search.getX() + (search.getWidth() - 88) / 2.0 + 10, search.getY() + 31};
                });
                clickGui(ctx, first);
                ctx.waitTicks(4);
                ctx.runOnClient(mc -> mc.gui.toastManager().clear());
                ctx.getInput().setCursorPos(15, 15);
                ctx.takeScreenshot("lightborn_chest_salvage_picker");
                chestButton(ctx, "Salvage gear");
                chestButton(ctx, "Confirm salvage");
                ctx.waitTicks(8);
                Soft.require(
                        sp.getServer().computeOnServer(server -> {
                            var p = player(server);
                            return Collection.stored(p, "minecraft:iron_axe").isEmpty()
                                    && !p.getInventory().getItem(17).isEmpty()
                                    && lightborn.ChestTabs.lastTab(p) == CollectionScreen.SALVAGE;
                        }),
                        "Salvage did not consume the selected stored gear or remember the tab");
                ctx.setScreen(() -> null);
                ctx.runOnClient(mc -> mc.gui.setScreen(new CollectionScreen(chestAt)));
                ctx.waitTicks(8);
                Soft.require(
                        ctx.computeOnClient(mc -> mc.gui.screen().children().stream()
                                .filter(Button.class::isInstance)
                                .map(Button.class::cast)
                                .anyMatch(b ->
                                        b.visible && b.getMessage().getString().equals("Salvage gear"))),
                        "The Chest of Light did not reopen on Salvage");
                ctx.setScreen(() -> null);
            }

            if (scene("chest_crafting")) {
                sp.getServer().runOnServer(server -> {
                    look(server, -1, 1, -.5, 2, 1.2, 1);
                    var player = player(server);
                    player.setGameMode(GameType.SURVIVAL);
                    player.setAttached(lightborn.ChestTabs.NIGHTS_SURVIVED, 1);
                    player.getInventory().add(new ItemStack(ModItems.SPARK, lightborn.ChestStations.PRICE));
                    lightborn.ChestStations.purchase(
                            player, chestAt, lightborn.ChestStations.Station.CRAFTING.ordinal());
                    player.setAttached(
                            ModData.STORAGE,
                            List.of(
                                    new ItemStack(Items.OAK_PLANKS, 32),
                                    new ItemStack(Items.COBBLESTONE, 32),
                                    new ItemStack(Items.IRON_INGOT, 16),
                                    new ItemStack(Items.STICK, 12),
                                    new ItemStack(Items.BUCKET, 2)));
                    player.getInventory().setItem(16, new ItemStack(Items.BUCKET));
                });
                ctx.getInput().resizeWindow(1920, 1080);
                ctx.runOnClient(mc -> {
                    mc.options.guiScale().set(4);
                    mc.resizeGui();
                    var screen = new CollectionScreen(chestAt);
                    mc.gui.setScreen(screen);
                    screen.select(CollectionScreen.CRAFTING);
                });
                ctx.waitTicks(20);
                ctx.runOnClient(mc -> ((CollectionScreen) mc.gui.screen()).previewCraft("minecraft:bucket"));
                ctx.waitTicks(20);
                ctx.getInput().setCursorPos(15, 15);
                ctx.takeScreenshot("lightborn_chest_crafting");
                ctx.waitTicks(14);
                ctx.takeScreenshot("lightborn_chest_crafting_rotated");
                Soft.require(
                        ctx.computeOnClient(mc -> ((CollectionScreen) mc.gui.screen()).canCraft()),
                        "The Crafting tab could not preview a bucket from stored iron");
                var craft = ctx.computeOnClient(mc -> {
                    var button = mc.gui.screen().children().stream()
                            .filter(Button.class::isInstance)
                            .map(Button.class::cast)
                            .filter(b -> b.visible && b.getMessage().getString().equals("Craft"))
                            .findFirst()
                            .orElseThrow();
                    double scale = mc.getWindow().getGuiScale();
                    return new double[] {
                        (button.getX() + button.getWidth() / 2.0) * scale,
                        (button.getY() + button.getHeight() / 2.0) * scale
                    };
                });
                ctx.getInput().setCursorPos(craft[0], craft[1]);
                ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
                ctx.waitTicks(5);
                ctx.takeScreenshot("lightborn_chest_crafting_sparks");
                Soft.require(
                        sp.getServer()
                                .computeOnServer(
                                        server -> player(server).getInventory().countItem(Items.BUCKET) == 2),
                        "Craft button did not create a bucket");
                ctx.setScreen(() -> null);
            }

            if (scene("chest_gui4")) {
                // The owner's screen (1920 x 1080 at GUI scale 4): no button on any tab may cross the chest's frame.
                sp.getServer().runOnServer(server -> {
                    look(server, -1, 1, -0.5, 2, 1.2, 1);
                    var player = player(server);
                    player.setGameMode(GameType.SURVIVAL); // a spectator gets no shop snapshot
                    player.setAttached(ModData.COLLECTION, List.of("minecraft:sea_pickle"));
                    player.setAttached(ModData.HUNTS_CLEARED, 3L); // three flights open on the Travel board
                    player.setAttached(ModData.STORAGE, List.of(new ItemStack(Items.SEA_PICKLE, 60)));
                    player.getInventory().setItem(9, new ItemStack(Items.SEA_PICKLE, 3));
                    player.getInventory().setItem(10, new ItemStack(Items.ENDER_PEARL, 8));
                    player.getInventory().setItem(11, new ItemStack(Items.ROTTEN_FLESH, 12));
                    player.getInventory().setItem(12, new ItemStack(ModItems.SPARK, 64));
                    player.getInventory().setItem(13, new ItemStack(ModItems.SPARK, 32));
                    player.getInventory()
                            .setItem(
                                    14,
                                    lightborn.LootRoller.roll(
                                            net.minecraft.util.RandomSource.create(12),
                                            lightborn.LootRoller.Rarity.RARE,
                                            ModItems.Tier.IRON,
                                            ModItems.Kind.STAFF));
                });
                ctx.getInput().resizeWindow(1920, 1080);
                ctx.runOnClient(mc -> {
                    mc.options.guiScale().set(4);
                    mc.resizeGui();
                });
                List<String> overflow = new ArrayList<>(), cut = new ArrayList<>();
                for (int tab : new int[] {-5, -7, -3, -2, -4, -6, 2, 3}) {
                    ctx.setScreen(() -> {
                        var screen = new CollectionScreen(chestAt);
                        screen.select(tab);
                        if (tab == -6)
                            screen.pickSpirit(lightborn.Souls.PAGES.getFirst().id());
                        if (tab == 2) screen.pick("minecraft:chest");
                        // An item no hand makes: the panel says where it is found (owner, 2026-11-18).
                        if (tab == 3) screen.pick("minecraft:snowball"); // the owner's long example
                        return screen;
                    });
                    ctx.waitTicks(tab == -2 || tab == -4 ? 30 : 5); // the shop and Travel wait on the server
                    if (tab == -6) ctx.takeScreenshot("lightborn_spirits_gui4");
                    if (tab == -2) ctx.takeScreenshot("lightborn_shop_gui4");
                    if (tab == -4) ctx.takeScreenshot("lightborn_travel_gui4");
                    if (tab == 2) ctx.takeScreenshot("lightborn_collection_item_gui4");
                    if (tab == 3) ctx.takeScreenshot("lightborn_collection_found_gui4");
                    overflow.addAll(
                            ctx.computeOnClient(mc -> ((CollectionScreen) mc.gui.screen()).outOfFrame()).stream()
                                    .map(s -> "tab " + tab + ": " + s)
                                    .toList());
                    cut.addAll(ctx.computeOnClient(mc -> ((CollectionScreen) mc.gui.screen()).cutLabels()).stream()
                            .map(s -> "tab " + tab + ": " + s)
                            .toList());
                    if (tab == 2) {
                        double[] point = ctx.computeOnClient(mc -> {
                            var button = mc.gui.screen().children().stream()
                                    .filter(Button.class::isInstance)
                                    .map(Button.class::cast)
                                    .filter(b -> b.visible
                                            && b.getMessage().getString().equals("Give all non-essential items"))
                                    .findFirst()
                                    .orElseThrow();
                            double scale = mc.getWindow().getGuiScale();
                            return new double[] {
                                (button.getX() + button.getWidth() / 2.0) * scale,
                                (button.getY() + button.getHeight() / 2.0) * scale
                            };
                        });
                        ctx.getInput().setCursorPos(point[0], point[1]);
                        ctx.waitTicks(2);
                        ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
                        ctx.waitTicks(8);
                        ctx.getInput().setCursorPos(15, 15);
                        ctx.takeScreenshot("lightborn_collection_bulk_receipt");
                        Soft.require(
                                sp.getServer().computeOnServer(server -> {
                                    var p = player(server);
                                    return Collection.stored(p, "minecraft:sea_pickle")
                                                            .getCount()
                                                    == 63
                                            && Collection.stored(p, "minecraft:ender_pearl")
                                                            .getCount()
                                                    == 8
                                            && Collection.stored(p, "minecraft:rotten_flesh")
                                                            .getCount()
                                                    == 12;
                                }),
                                "The non-essential donation did not store the repeat sea pickles and the two new drops");
                        ctx.getInput().pressKey(InputConstants.KEY_ESCAPE);
                        ctx.waitTicks(3);
                        int sparksBeforeDeposit =
                                sp.getServer().computeOnServer(server -> lightborn.LightShop.sparks(player(server)));
                        double[] sparkButton = ctx.computeOnClient(mc -> {
                            var button = mc.gui.screen().children().stream()
                                    .filter(Button.class::isInstance)
                                    .map(Button.class::cast)
                                    .filter(b -> b.visible
                                            && b.getMessage().getString().equals("Deposit Sparks"))
                                    .findFirst()
                                    .orElseThrow();
                            double scale = mc.getWindow().getGuiScale();
                            return new double[] {
                                (button.getX() + button.getWidth() / 2.0) * scale,
                                (button.getY() + button.getHeight() / 2.0) * scale
                            };
                        });
                        ctx.getInput().setCursorPos(sparkButton[0], sparkButton[1]);
                        ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
                        ctx.waitTicks(8);
                        Soft.require(
                                sp.getServer()
                                                .computeOnServer(
                                                        server -> Collection.stored(player(server), "lightborn:spark")
                                                                        .getCount()
                                                                == sparksBeforeDeposit)
                                        && sparksBeforeDeposit > 64,
                                "Deposit Sparks failed to store more than a vanilla stack");
                        double[] search = ctx.computeOnClient(mc -> {
                            var button = mc.gui.screen().children().stream()
                                    .filter(Button.class::isInstance)
                                    .map(Button.class::cast)
                                    .filter(b -> b.visible
                                            && b.getMessage().getString().equals("Search"))
                                    .findFirst()
                                    .orElseThrow();
                            double scale = mc.getWindow().getGuiScale();
                            return new double[] {
                                (button.getX() + button.getWidth() / 2.0) * scale,
                                (button.getY() + button.getHeight() / 2.0) * scale
                            };
                        });
                        ctx.getInput().setCursorPos(search[0], search[1]);
                        ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
                        ctx.waitTicks(5);
                        ctx.getInput().typeChars("ender pearl");
                        ctx.waitTicks(5);
                        ctx.getInput().setCursorPos(8, 8);
                        ctx.takeScreenshot("lightborn_collection_search");
                    }
                }
                ctx.setScreen(() -> null);
                ctx.runOnClient(mc -> {
                    mc.options.guiScale().set(0);
                    mc.resizeGui();
                });
                ctx.getInput().resizeWindow(1600, 900);
                ctx.waitTicks(3);
                Soft.require(overflow.isEmpty(), "Chest of Light buttons cross the frame: " + overflow);
                Soft.require(cut.isEmpty(), "Chest of Light button labels run past their edges: " + cut);
            }

            if (scene("chest_hands")) {
                // The real hands on the real chest: Ctrl + right-click with redstone gives one, a plain right-click
                // opens the book.
                sp.getServer().runOnServer(server -> {
                    look(server, -1, 1, 0, 2, 1.4, 1);
                    player(server).setGameMode(GameType.SURVIVAL);
                    player(server).setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.REDSTONE, 5));
                    player(server).setAttached(ModData.STORAGE, List.of());
                });
                ctx.waitTicks(10);
                ctx.getInput().lookAt(chestAt);
                ctx.getInput().holdControl();
                ctx.waitTicks(2);
                ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
                ctx.waitTicks(2);
                ctx.getInput().releaseControl();
                ctx.waitTicks(10);
                String gave = sp.getServer()
                        .computeOnServer(server -> Collection.stored(player(server), "minecraft:redstone")
                                        .getCount()
                                + " stored, " + player(server).getMainHandItem().getCount() + " in hand");
                boolean opened = ctx.computeOnClient(mc -> mc.gui.screen() instanceof CollectionScreen);
                // The owner's own keys: sneak is on Left Ctrl, and vanilla skips a block's click while sneaking
                // with an item.
                ctx.getInput().holdKey(o -> o.keyShift);
                ctx.waitTicks(4);
                ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
                ctx.waitTicks(4);
                ctx.getInput().releaseKey(o -> o.keyShift);
                ctx.waitTicks(10);
                String sneakGave = sp.getServer()
                        .computeOnServer(server -> Collection.stored(player(server), "minecraft:redstone")
                                        .getCount()
                                + " stored, " + player(server).getMainHandItem().getCount() + " in hand");
                ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
                ctx.waitTicks(10);
                boolean book = ctx.computeOnClient(mc -> mc.gui.screen() instanceof CollectionScreen);
                ctx.setScreen(() -> null);
                Soft.require(
                        gave.equals("1 stored, 4 in hand")
                                && sneakGave.equals("2 stored, 3 in hand")
                                && !opened
                                && book,
                        "Chest of Light by hand: ctrl-click gave " + gave + ", sneak-click gave " + sneakGave
                                + ", ctrl-click opened book=" + opened + ", plain click opened book=" + book);
            }

            if (scene("hut_outside")) {
                // Outside, looking back at the door from across the yard.
                sp.getServer().runCommand("time set 1000");
                sp.getServer().runOnServer(server -> look(server, 3, 2.4, 10, 0, 2.5, 0));
                ctx.waitTicks(60);
                ctx.takeScreenshot("lightborn_hut_outside");
            }

            if (scene("loot_beams")) {
                // Loot beams at dusk, one of each rarity, in the yard.
                sp.getServer().runCommand("time set 13200");
                sp.getServer().runOnServer(server -> {
                    ServerLevel level = server.overworld();
                    BlockPos o = level.getRespawnData().pos().below();
                    LootRoller.Rarity[] rs = LootRoller.Rarity.values();
                    for (int i = 0; i < rs.length; i++) {
                        ItemEntity item = new ItemEntity(
                                level,
                                o.getX() - 2 + i * 2 + 0.5,
                                o.getY() + 1.2,
                                o.getZ() + 6.5,
                                LootRoller.roll(level.getRandom(), ModItems.Tier.values()[i % 3], rs[i]));
                        item.setPickUpDelay(32767);
                        item.setDeltaMovement(0, 0, 0);
                        level.addFreshEntity(item);
                        LootBeams.onDrop(item, rs[i]);
                    }
                    look(server, 0, 3.5, 15, 0, 3, 6);
                });
                ctx.waitTicks(40);
                ctx.takeScreenshot("lightborn_loot_beams");
                sp.getServer().runOnServer(server -> {
                    ServerLevel level = server.overworld();
                    for (ItemEntity e : level.getEntitiesOfClass(
                            ItemEntity.class, new AABB(level.getRespawnData().pos()).inflate(30))) e.discard();
                    LootBeams.clear();
                });
            }

            if (scene("showcase")) {
                // Title-screen panorama: a showcase hut in the nearest open, pretty biome at sunset.
                // (The real spawn here is deep forest: every face would be leaves.)
                BlockPos[] showcase = new BlockPos[1];
                sp.getServer().runOnServer(server -> {
                    ServerLevel level = server.overworld();
                    BlockPos from = level.getRespawnData().pos();
                    var found = level.findClosestBiome3d(b -> b.is(Biomes.CHERRY_GROVE), from, 4000, 32, 64);
                    if (found == null) found = level.findClosestBiome3d(b -> b.is(Biomes.MEADOW), from, 4000, 32, 64);
                    if (found == null) found = level.findClosestBiome3d(b -> b.is(Biomes.PLAINS), from, 4000, 32, 64);
                    BlockPos target = found == null ? from.offset(300, 0, 0) : found.getFirst();
                    player(server).setGameMode(GameType.SPECTATOR);
                    player(server).teleportTo(level, target.getX(), 200, target.getZ(), Set.of(), 0f, 0f, false);
                    showcase[0] = target;
                });
                ctx.waitTicks(200); // let the far chunks generate around the player
                sp.getServer().runOnServer(server -> {
                    ServerLevel level = server.overworld();
                    BlockPos site = SpawnHut.findSite(level, showcase[0]);
                    SpawnHut.build(level, site, false);
                    showcase[0] = site;
                    look(server, site, 4, 2.6, 10, 0, 3.0, 0);
                });
                sp.getServer().runCommand("time set 12300");
                ctx.waitTicks(120);
                ctx.takeScreenshot("lightborn_showcase");
                ctx.runOnClient(mc -> {
                    mc.player.setXRot(0f);
                    mc.grabPanoramixScreenshot(mc.gameDirectory);
                });
                ctx.waitTicks(5);
                // For the README: the same hut at midnight, straight in front of its door (south), the whole lit dome
                // in frame.
                sp.getServer().runCommand("time set 18000");
                sp.getServer().runOnServer(server -> {
                    // Stand the camera clear of the ground in front, or a rise there hides the hut.
                    BlockPos s = showcase[0];
                    int ground = server.overworld()
                            .getHeight(
                                    net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                                    s.getX(),
                                    s.getZ() + 15);
                    look(server, s, 0, Math.max(4.5, ground - s.getY() + 3), 15, 0, 2.2, 0);
                });
                ctx.waitTicks(80);
                ctx.takeScreenshot("lightborn_ward_front_night");
            }
        }
    }

    /** Teleports the player to hut-relative (x,y,z) looking at hut-relative (tx,ty,tz), around the spawn hut. */
    private static void look(MinecraftServer server, double x, double y, double z, double tx, double ty, double tz) {
        look(server, server.overworld().getRespawnData().pos().below(), x, y, z, tx, ty, tz);
    }

    static void look(
            MinecraftServer server, BlockPos o, double x, double y, double z, double tx, double ty, double tz) {
        ServerPlayer p = player(server);
        ServerLevel level = server.overworld();
        double px = o.getX() + 0.5 + x, py = o.getY() + y, pz = o.getZ() + 0.5 + z;
        double dx = (o.getX() + 0.5 + tx) - px, dy = (o.getY() + ty) - (py + 1.62), dz = (o.getZ() + 0.5 + tz) - pz;
        float yaw = (float) (Math.toDegrees(Math.atan2(-dx, dz)));
        float pitch = (float) (-Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz))));
        p.setGameMode(GameType.SPECTATOR);
        p.teleportTo(level, px, py, pz, Set.of(), yaw, pitch, false);
    }

    /**
     * Puts the field back as every scene expects it: no line-up left, the player on the field spot facing +X in
     * survival with the staff and the Fireball tome, full-ish mana, on foot, first person, at {@code time}, with or
     * without night vision, and no title over the HUD.
     */
    static void fresh(ClientGameTestContext ctx, TestSingleplayerContext sp, int time, boolean nightVision) {
        sp.getServer().runCommand("kill @e[tag=lightborn_lineup]");
        sp.getServer().runCommand("time set " + time);
        sp.getServer().runCommand("weather clear");
        sp.getServer()
                .runCommand(
                        nightVision ? "effect give @a night_vision infinite 0 true" : "effect clear @a night_vision");
        ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
        ctx.setScreen(() -> null);
        sp.getServer().runOnServer(server -> {
            ServerPlayer p = player(server);
            p.stopRiding();
            p.removeEffect(MobEffects.SLOW_FALLING);
            p.setGameMode(GameType.SURVIVAL);
            p.teleportTo(server.overworld(), field.x, field.y, field.z, Set.of(), -90f, 0f, false);
            p.getInventory().setSelectedSlot(0);
            p.setItemInHand(InteractionHand.MAIN_HAND, staff.copy());
            p.setItemInHand(InteractionHand.OFF_HAND, fireball.copy());
            Progression.setMana(p, (float) (Progression.maxMana(p) * 0.8));
        });
        ctx.waitTicks(5);
        sp.getServer().runCommand("title @a clear");
        ctx.getInput().lookAt(-90f, -6f);
        ctx.waitTicks(2);
    }

    /** The open field beside the spawn hut: monsters, spells, the HUD, the chest's tabs, tooltips and a boss. */
    private void fieldWorld(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder()
                .adjustSettings(s -> s.setDifficulty(Difficulty.NORMAL))
                .create()) {
            sp.getServer().runCommand("effect give @a resistance infinite 255 true");
            sp.getServer().runOnServer(server -> {
                var rules = server.overworld().getGameRules();
                rules.set(GameRules.ADVANCE_TIME, false, server);
                rules.set(GameRules.ADVANCE_WEATHER, false, server);
                setUpPlayer(server);
            });
            ctx.waitTicks(40);

            if (scene("zombies")) {
                // The four kinds of zombie side by side at night (night vision on, so their skins read; the
                // darkness and vampire eyes glow): plain, darkness, vampire, giant. No name banner over any of them.
                fresh(ctx, sp, 18000, true);
                lineUp(
                        sp,
                        List.<EntityType<? extends Mob>>of(
                                EntityTypes.ZOMBIE,
                                ModEntities.DARKNESS_ZOMBIE,
                                ModEntities.VAMPIRE_ZOMBIE,
                                ModEntities.GIANT_ZOMBIE),
                        (i, p) -> new Vec3(p.getX() + 6, p.getY(), p.getZ() - 3.6 + i * 2.4));
                ctx.waitTicks(20);
                ctx.getInput().lookAt(-90f, -6f);
                ctx.waitTicks(5);
                ctx.takeScreenshot("lightborn_zombies");
            }

            if (scene("shade_stalker")) {
                // Shade Stalker (2026-12-12): two shades in the dark ahead, one at a torch's edge.
                fresh(ctx, sp, 18000, true);
                sp.getServer().runOnServer(server -> {
                    ServerPlayer p = player(server);
                    ServerLevel level = p.level();
                    for (int i = 0; i < 2; i++) {
                        var m = ModEntities.SHADE_STALKER.create(level, EntitySpawnReason.COMMAND);
                        m.snapTo(p.getX() + 5 + i * 2, p.getY(), p.getZ() - 1.5 + i * 3, 90f, 0f);
                        m.setYHeadRot(90f);
                        m.setYBodyRot(90f);
                        m.setNoAi(true);
                        m.addTag("lightborn_lineup");
                        level.addFreshEntity(m);
                    }
                });
                ctx.waitTicks(20);
                sp.getServer().runCommand("title @a clear");
                ctx.getInput().lookAt(-90f, -10f);
                ctx.waitTicks(3);
                ctx.takeScreenshot("lightborn_shade_stalker");
            }

            if (scene("fallen_star")) {
                // The Fallen Star (2026-12-12): one streaking down, then the core in its crater with its moths.
                fresh(ctx, sp, 18000, true);
                sp.getServer().runOnServer(server -> {
                    ServerPlayer p = player(server);
                    lightborn.FallenStar.start(p.level(), p.position().add(14, 0, 0), null);
                });
                ctx.getInput().lookAt(-90f, -25f);
                ctx.waitTicks(40);
                ctx.takeScreenshot("lightborn_fallen_star_falling");
                ctx.getInput().lookAt(-90f, -4f);
                ctx.waitTicks(45);
                ctx.takeScreenshot("lightborn_fallen_star_landed");
            }

            if (scene("lantern_moth")) {
                // Lantern Moth (2026-12-12): three moths hanging in the night air ahead, wings beating.
                fresh(ctx, sp, 18000, true);
                sp.getServer().runOnServer(server -> {
                    ServerPlayer p = player(server);
                    ServerLevel level = p.level();
                    for (int i = 0; i < 3; i++) {
                        var m = ModEntities.LANTERN_MOTH.create(level, EntitySpawnReason.COMMAND);
                        m.snapTo(
                                p.getX() + 4.5 + i % 2,
                                p.getY() + 1.4 + (i == 1 ? .8 : 0),
                                p.getZ() - 1.8 + i * 1.8,
                                90f,
                                0f);
                        m.setYHeadRot(90f);
                        m.setYBodyRot(90f);
                        m.setNoAi(true);
                        m.setNoGravity(true);
                        m.addTag("lightborn_lineup");
                        level.addFreshEntity(m);
                    }
                });
                ctx.waitTicks(20);
                sp.getServer().runCommand("title @a clear");
                ctx.getInput().lookAt(-90f, -6f);
                ctx.waitTicks(3);
                ctx.takeScreenshot("lightborn_lantern_moth");
            }

            if (scene("monster_kinds")) {
                // The skeleton and spider kinds the same way: skeleton, ember, deadeye; spider, weaver, hunter.
                fresh(ctx, sp, 18000, true);
                lineUp(
                        sp,
                        List.<EntityType<? extends Mob>>of(
                                EntityTypes.SKELETON,
                                ModEntities.EMBER_SKELETON,
                                ModEntities.DEADEYE_SKELETON,
                                EntityTypes.SPIDER,
                                ModEntities.WEAVER_SPIDER,
                                ModEntities.HUNTER_SPIDER),
                        (i, p) -> new Vec3(p.getX() + (i < 3 ? 6 : 8.5), p.getY(), p.getZ() - 2.6 + (i % 3) * 2.6));
                ctx.waitTicks(20);
                sp.getServer().runCommand("title @a clear"); // nightfall's horde warning would cover the line-up
                ctx.waitTicks(2);
                ctx.takeScreenshot("lightborn_monster_kinds");
            }

            if (scene("giants")) {
                // The giants (owner, 2026-11-17): every vanilla night monster's giant, two rows.
                fresh(ctx, sp, 18000, true);
                sp.getServer().runOnServer(server -> {
                    ServerPlayer p = player(server);
                    ServerLevel level = p.level();
                    var kinds = lightborn.Giants.KINDS;
                    for (int i = 0; i < kinds.size(); i++) {
                        Mob m = kinds.get(i).type().get().create(level, EntitySpawnReason.COMMAND);
                        boolean back = i >= 6;
                        m.snapTo(
                                p.getX() + (back ? 17 : 10),
                                p.getY(),
                                p.getZ() - (back ? 8 : 9) + (back ? i - 6 : i) * 3.6,
                                90f,
                                0f);
                        m.setYHeadRot(90f);
                        m.setYBodyRot(90f);
                        m.setNoAi(true);
                        m.addTag("lightborn_lineup");
                        level.addFreshEntity(m);
                    }
                    // A Dark Phantom hanging over the front row (owner, 2026-11-17).
                    var phantom = lightborn.DarkPhantom.TYPE.create(level, EntitySpawnReason.COMMAND);
                    phantom.snapTo(p.getX() + 6, p.getY() + 2.5, p.getZ() + 1, 90f, 0f);
                    phantom.setPhantomSize(1);
                    phantom.setNoAi(true);
                    phantom.addTag("lightborn_lineup");
                    level.addFreshEntity(phantom);
                });
                ctx.waitTicks(20);
                sp.getServer().runCommand("title @a clear");
                ctx.getInput().lookAt(-90f, -12f);
                ctx.waitTicks(3);
                ctx.takeScreenshot("lightborn_giants");
            }

            if (scene("cage")) {
                // Cage (owner, 2026-11-18): a zombie five blocks ahead, shut in its bars.
                fresh(ctx, sp, 18000, true);
                sp.getServer().runOnServer(server -> {
                    ServerPlayer p = player(server);
                    // A block to stand on at the player's own height: the ground ahead may lie lower, behind a ledge.
                    BlockPos stand = BlockPos.containing(p.getX() + 5, p.getY() - 1, p.getZ());
                    p.level().setBlockAndUpdate(stand, Blocks.STONE.defaultBlockState());
                    var z = EntityTypes.ZOMBIE.create(p.level(), EntitySpawnReason.COMMAND);
                    z.snapTo(stand.getX() + .5, stand.getY() + 1, stand.getZ() + .5, 90f, 0f);
                    z.setYHeadRot(90f);
                    z.addTag("lightborn_lineup");
                    p.level().addFreshEntity(z);
                });
                // A fresh zombie may turn into another kind on its first tick, and it settles on the ground.
                ctx.waitTicks(10);
                // Aim at it wherever it stands.
                float[] aim = sp.getServer().computeOnServer(server -> {
                    ServerPlayer p = player(server);
                    var to =
                            p
                                    .level()
                                    .getEntitiesOfClass(
                                            Mob.class, p.getBoundingBox().inflate(8), Mob::isAlive)
                                    .stream()
                                    .findFirst()
                                    .map(m -> m.position()
                                            .add(0, m.getBbHeight() * .5, 0)
                                            .subtract(p.getEyePosition()))
                                    .orElse(new Vec3(5, -1, 0));
                    return new float[] {
                        (float) Math.toDegrees(Math.atan2(-to.x, to.z)),
                        (float) -Math.toDegrees(Math.atan2(to.y, Math.sqrt(to.x * to.x + to.z * to.z)))
                    };
                });
                ctx.getInput().lookAt(aim[0], aim[1]);
                ctx.waitTicks(4);
                String castNote = sp.getServer().computeOnServer(server -> {
                    ServerPlayer p = player(server);
                    var near = new ArrayList<String>();
                    for (Mob m : p.level()
                            .getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(8), Mob::isAlive)) {
                        lightborn.Monsters.setRank(
                                m, lightborn.MonsterInfo.NORMAL); // never a boss, which no cage holds
                        m.addTag("lightborn_lineup");
                        near.add(BuiltInRegistries.ENTITY_TYPE
                                        .getKey(m.getType())
                                        .getPath() + "@"
                                + Math.round(m.getX() - p.getX()) + "," + Math.round(m.getY() - p.getY()) + ","
                                + Math.round(m.getZ() - p.getZ()) + (m.isNoAi() ? " noAI" : ""));
                    }
                    p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModItems.TOMES.get(Spell.CAGE)));
                    Progression.setMana(p, (float) Progression.maxMana(p));
                    boolean cast = Spells.cast(p, p.getOffhandItem());
                    return "cast=" + cast + " near=" + near + " mode=" + p.gameMode.getGameModeForPlayer();
                });
                ctx.waitTicks(6);
                String cage = sp.getServer().computeOnServer(server -> {
                    ServerPlayer p = player(server);
                    var caged = p.level()
                            .getEntitiesOfClass(
                                    Mob.class,
                                    p.getBoundingBox().inflate(12),
                                    m -> m.entityTags().contains("lightborn_caged"));
                    return caged.isEmpty()
                            ? "nothing caged; looking " + p.getYRot() + "/" + p.getXRot() + ", mana "
                                    + Progression.mana(p) + "; " + castNote
                            : "";
                });
                Soft.require(cage.isEmpty(), "Cage: " + cage);
                ctx.takeScreenshot("lightborn_cage");
            }

            if (scene("taunt")) {
                // Taunt (owner, 2026-11-18): the totem of light ahead, three zombies around it turned on it.
                fresh(ctx, sp, 18000, true);
                sp.getServer().runOnServer(server -> {
                    ServerPlayer p = player(server);
                    for (int i = 0; i < 3; i++) {
                        var z = EntityTypes.ZOMBIE.create(p.level(), EntitySpawnReason.COMMAND);
                        z.snapTo(p.getX() + 7 + (i % 2) * 2, p.getY(), p.getZ() - 3 + i * 3, 90f, 0f);
                        z.addTag("lightborn_lineup");
                        p.level().addFreshEntity(z);
                    }
                    p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModItems.TOMES.get(Spell.TAUNT)));
                    Progression.setMana(p, (float) Progression.maxMana(p));
                    Spells.cast(p, p.getOffhandItem());
                });
                ctx.getInput().lookAt(-90f, 10f);
                ctx.waitTicks(30);
                String taunt = sp.getServer().computeOnServer(server -> {
                    ServerPlayer p = player(server);
                    var totems = p.level()
                            .getEntitiesOfClass(
                                    lightborn.Taunt.Totem.class,
                                    p.getBoundingBox().inflate(10));
                    if (totems.isEmpty()) return "no totem";
                    long on = p.level()
                            .getEntitiesOfClass(
                                    Mob.class,
                                    p.getBoundingBox().inflate(14),
                                    m -> m.entityTags().contains("lightborn_lineup")
                                            && m.getTarget() == totems.getFirst())
                            .size();
                    return on == 0 ? "no monster turned on the totem" : "";
                });
                Soft.require(taunt.isEmpty(), "Taunt: " + taunt);
                ctx.takeScreenshot("lightborn_taunt");
                sp.getServer().runCommand("kill @e[type=lightborn:light_totem]");
            }

            if (scene("flight")) {
                // Flight (owner, 2026-11-18): the player astride the staff, seen from behind (a little above) and
                // from the front.
                fresh(ctx, sp, 18000, true);
                ctx.getInput().lookAt(-90f, 0f);
                ctx.waitTicks(2);
                sp.getServer().runOnServer(server -> {
                    ServerPlayer p = player(server);
                    p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModItems.TOMES.get(Spell.FLIGHT)));
                    Progression.setMana(p, (float) Progression.maxMana(p));
                    Spells.cast(p, p.getOffhandItem());
                });
                ctx.waitTicks(30);
                // A real player rides (the self-test's fake one cannot), and a second aloft costs mana.
                String ride = sp.getServer().computeOnServer(server -> {
                    ServerPlayer p = player(server);
                    return p.getVehicle() instanceof lightborn.StaffFlight.Mount
                            ? (Progression.mana(p) < Progression.maxMana(p) ? "" : "no mana spent")
                            : "not riding: " + p.getVehicle();
                });
                Soft.require(ride.isEmpty(), "Flight: " + ride);
                ctx.takeScreenshot("lightborn_flight_clear_first_person");
                ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
                ctx.getInput().lookAt(-90f, 25f);
                ctx.waitTicks(4);
                ctx.takeScreenshot("lightborn_flight_back");
                ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
                ctx.getInput().lookAt(-90f, 0f);
                ctx.waitTicks(4);
                ctx.takeScreenshot("lightborn_flight_front");
            }

            if (scene("refugees")) {
                // Three dawn refugees in different default skins, named (the name shows when looked at).
                fresh(ctx, sp, 18000, true);
                sp.getServer().runOnServer(server -> {
                    ServerPlayer p = player(server);
                    ServerLevel level = p.level();
                    for (int i = 0; i < 3; i++) {
                        var r = ModEntities.REFUGEE.create(level, EntitySpawnReason.COMMAND);
                        r.snapTo(p.getX() + 5, p.getY(), p.getZ() - 2.4 + i * 2.4, 90f, 0f);
                        r.setYHeadRot(90f);
                        r.setYBodyRot(90f);
                        r.setNoAi(true);
                        r.setSkin(i * 3 + 1);
                        r.setCustomName(net.minecraft.network.chat.Component.literal(lightborn.Refugee.NAMES[i * 5]));
                        r.addTag("lightborn_lineup");
                        level.addFreshEntity(r);
                    }
                });
                ctx.waitTicks(20);
                ctx.takeScreenshot("lightborn_refugees");
                sp.getServer().runCommand("time set 6000");
                ctx.getInput().resizeWindow(1920, 1080);
                ctx.runOnClient(mc -> {
                    mc.options.guiScale().set(4);
                    mc.resizeGui();
                });
                int kitId = sp.getServer().computeOnServer(server -> {
                    var player = player(server);
                    var kit = player.level()
                            .getEntitiesOfClass(
                                    Refugee.class,
                                    player.getBoundingBox().inflate(12),
                                    r -> r.entityTags().contains("lightborn_lineup")
                                            && r.getName().getString().equals("Kit"))
                            .getFirst();
                    return kit.getId();
                });
                var dawnCalls = new AtomicInteger();
                var called = new AtomicBoolean();
                var dawnShout = Identifier.fromNamespaceAndPath("lightborn", "refugee.dawn_shout");
                var guideShout = Identifier.fromNamespaceAndPath("lightborn", "refugee.wait_shout");
                SoundEventListener listener = (sound, event, range) -> {
                    if (sound.getIdentifier().equals(dawnShout)) dawnCalls.incrementAndGet();
                    if (sound.getIdentifier().equals(guideShout)) called.set(true);
                };
                ctx.runOnClient(mc -> mc.getSoundManager().addListener(listener));
                sp.getServer().runOnServer(server -> {
                    var player = player(server);
                    ExpansionClientTest.callAtDawn(
                            player, (Refugee) player.level().getEntity(kitId), 32);
                });
                ctx.waitTicks(12);
                Soft.require(dawnCalls.get() == 1, "The dawn call did not reach the client sound engine");
                sp.getServer().runOnServer(server -> {
                    var player = player(server);
                    ExpansionClientTest.dawnCallBehindWall(
                            player, (Refugee) player.level().getEntity(kitId));
                });
                ctx.waitTicks(12);
                Soft.require(dawnCalls.get() == 2, "A wall between Kit and the player stopped the dawn call");
                sp.getServer().runOnServer(server -> {
                    var player = player(server);
                    var kit = (Refugee) player.level().getEntity(kitId);
                    ExpansionClientTest.callAtDawn(player, kit, 4);
                    ExpansionClientTest.callAtDawn(player, kit, 32);
                });
                ctx.waitTicks(12);
                Soft.require(dawnCalls.get() == 2, "Kit called again after the player approached");
                sp.getServer().runOnServer(server -> {
                    var player = player(server);
                    ExpansionClientTest.showRefugeeOffer(
                            player, (Refugee) player.level().getEntity(kitId));
                });
                ctx.waitTicks(10);
                Soft.require(
                        ctx.computeOnClient(mc -> mc.gui.screen() instanceof DragonDialogueScreen dialogue
                                && dialogue.children().stream()
                                                .filter(Button.class::isInstance)
                                                .count()
                                        == 5),
                        "Kit's dawn dialogue did not show five choices");
                ctx.takeScreenshot("lightborn_refugee_dawn_choices");
                ctx.setScreen(() -> null);
                sp.getServer()
                        .runOnServer(server -> ExpansionClientTest.makeGuideWait(
                                player(server), (Refugee) player(server).level().getEntity(kitId)));
                ctx.waitTicks(12);
                ctx.runOnClient(mc -> mc.getSoundManager().removeListener(listener));
                Soft.require(called.get(), "The guide's shouted line did not reach the client sound engine");
                var ledge = sp.getServer().computeOnServer(server -> {
                    var player = player(server);
                    return ExpansionClientTest.guideClimbFixture(
                            player, (Refugee) player.level().getEntity(kitId));
                });
                ctx.waitTicks(260);
                sp.getServer().runOnServer(server -> {
                    var level = player(server).level();
                    var kit = (Refugee) level.getEntity(kitId);
                    Soft.require(
                            level.getBlockState(ledge).is(Blocks.DIRT)
                                    && kit.getX() > ledge.getX() + 1
                                    && kit.getY() >= ledge.getY() + 2,
                            "Kit did not build and climb the dirt step at " + ledge + ", guide at " + kit.position());
                });
                BlockPos cache = sp.getServer().computeOnServer(server -> {
                    var player = player(server);
                    return ExpansionClientTest.showBuriedCache(
                            player, (Refugee) player.level().getEntity(kitId), ledge);
                });
                ctx.getInput().lookAt(cache);
                ctx.waitTicks(12);
                Soft.require(
                        ctx.computeOnClient(mc -> !mc.level
                                .getEntitiesOfClass(
                                        Display.BlockDisplay.class,
                                        new AABB(cache).inflate(1),
                                        display ->
                                                display.blockPosition().equals(cache) && display.isCurrentlyGlowing())
                                .isEmpty()),
                        "The buried chest did not receive a through-block outline");
                ctx.takeScreenshot("lightborn_refugee_buried_treasure");
                var distance = sp.getServer().computeOnServer(server -> {
                    var p = player(server);
                    var kit = (Refugee) p.level().getEntity(kitId);
                    Soft.require(
                            ExpansionClientTest.recruitAndLendGear(p, kit), "Kit could not join and equip lent armour");
                    p.teleportTo(p.level(), kit.getX() + 8, kit.getY(), kit.getZ(), Set.of(), 90, 0, false);
                    return kit.distanceToSqr(p);
                });
                ctx.waitTicks(90);
                var halted = sp.getServer().computeOnServer(server -> {
                    var p = player(server);
                    var kit = (Refugee) p.level().getEntity(kitId);
                    Soft.require(kit.distanceToSqr(p) < distance - 10, "Kit did not follow his traveling partner");
                    ExpansionClientTest.waitHere(p, kit);
                    p.teleportTo(p.level(), p.getX() + 6, p.getY(), p.getZ(), Set.of(), 90, 0, false);
                    return kit.getX();
                });
                ctx.waitTicks(30);
                sp.getServer().runOnServer(server -> {
                    var kit = (Refugee) player(server).level().getEntity(kitId);
                    Soft.require(Math.abs(kit.getX() - halted) < 1, "Kit kept following after being told to wait");
                });
                ctx.runOnClient(mc -> {
                    mc.options.guiScale().set(0);
                    mc.resizeGui();
                });
                ctx.getInput().resizeWindow(1600, 900);
            }

            if (scene("hud")) {
                // Right-click the staff: casts the off-hand Fireball tome, and the cooldown sweeps its slot.
                fresh(ctx, sp, 6000, false);
                ctx.getInput().lookAt(-90f, 8f); // face +X, slightly down
                ctx.waitTicks(5);
                ctx.getInput().pressKey(o -> o.keyUse);
                ctx.waitTicks(6);
                ctx.takeScreenshot("lightborn_hud");
            }

            if (scene("upgrades")) {
                fresh(ctx, sp, 6000, true);
                BlockPos treeChest = toChest(ctx, sp);
                ctx.getInput().setCursorPos(4, 4); // over the panel: no node tooltip in the plain shot
                ctx.setScreen(() -> upgradeTab(treeChest));
                ctx.waitTicks(5);
                ctx.takeScreenshot("lightborn_upgrades");
                // The owner's large GUI scale: three tiers of three cards must still fit inside the chest's panel.
                ctx.runOnClient(mc -> {
                    mc.options.guiScale().set(4);
                    mc.resizeGui();
                });
                ctx.setScreen(() -> upgradeTab(treeChest));
                ctx.waitTicks(5);
                ctx.takeScreenshot("lightborn_upgrades_gui4");
                ctx.runOnClient(mc -> {
                    mc.options.guiScale().set(0);
                    mc.resizeGui();
                });
                ctx.setScreen(() -> upgradeTab(treeChest));
                ctx.waitTicks(3);
                double guiScale = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
                int[] card = ctx.computeOnClient(mc -> ((CollectionScreen) mc.gui.screen()).upgradeCard(2, 0));
                ctx.getInput().setCursorPos(card[0] * guiScale, card[1] * guiScale);
                ctx.waitTicks(3);
                ctx.takeScreenshot("lightborn_upgrades_tooltip");
            }

            if (scene("light_gear")) {
                // The Upgrade Gear tab: three Light pieces (the staff with tiers I and II bought, old step 3) and
                // plain gear beside them, a bow, a pickaxe and a shield, each with its own tree.
                fresh(ctx, sp, 6000, true);
                BlockPos treeChest = toChest(ctx, sp);
                sp.getServer().runOnServer(server -> {
                    ServerPlayer p = player(server);
                    p.getInventory().setItem(27, lightborn.LightGear.gift(0, 1));
                    p.getInventory().setItem(28, lightborn.LightGear.gift(1, 2));
                    p.getInventory().setItem(29, lightborn.LightGear.gift(5, 3));
                    p.getInventory().setItem(30, new ItemStack(Items.BOW));
                    p.getInventory().setItem(31, new ItemStack(Items.IRON_PICKAXE));
                    p.getInventory().setItem(32, lightborn.LightGear.gift(lightborn.LightGear.SHIELD, 1));
                });
                ctx.setScreen(() -> {
                    var s = new CollectionScreen(treeChest);
                    s.select(-7);
                    return s;
                });
                ctx.waitTicks(25);
                ctx.takeScreenshot("lightborn_light_gear_tab");
                ctx.setScreen(() -> null);
                sp.getServer().runOnServer(server -> {
                    for (int slot = 27; slot <= 32; slot++)
                        player(server).getInventory().setItem(slot, ItemStack.EMPTY);
                });
            }

            if (scene("light_arms")) {
                // The Light Sword and Shield in hand at night, without night vision so the glow reads (owner,
                // 2026-11-17): first person, then from the front.
                fresh(ctx, sp, 18000, false);
                sp.getServer().runOnServer(server -> {
                    ServerPlayer p = player(server);
                    p.setItemInHand(InteractionHand.MAIN_HAND, lightborn.LightGear.gift(1, 1));
                    p.setItemInHand(InteractionHand.OFF_HAND, lightborn.LightGear.gift(lightborn.LightGear.SHIELD, 1));
                });
                ctx.waitTicks(40);
                ctx.takeScreenshot("lightborn_light_arms");
                ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
                ctx.waitTicks(30);
                ctx.takeScreenshot("lightborn_light_arms_front");
            }

            if (scene("tooltips")) {
                fresh(ctx, sp, 6000, true);
                ctx.setScreen(() -> new InventoryScreen(ctx.computeOnClient(mc -> mc.player)));
                ctx.waitTicks(5);
                // Hover the first hotbar slot (rolled staff) for its tooltip. Inventory GUI is 176x166, centred.
                double scale = ctx.computeOnClient(mc -> mc.getWindow().getGuiScale());
                int gw = ctx.computeOnClient(mc -> mc.getWindow().getGuiScaledWidth());
                int gh = ctx.computeOnClient(mc -> mc.getWindow().getGuiScaledHeight());
                double sx = (gw - 176) / 2.0 + 8 + 8, sy = (gh - 166) / 2.0 + 142 + 8;
                ctx.getInput().setCursorPos(sx * scale, sy * scale);
                ctx.waitTicks(3);
                ctx.takeScreenshot("lightborn_tooltip");
                // The Water Splash tome (hotbar slot 7): its long lines wrap. The guide book (first inventory slot):
                // author line.
                ctx.getInput().setCursorPos((sx + 7 * 18) * scale, sy * scale);
                ctx.waitTicks(3);
                ctx.takeScreenshot("lightborn_tome_tooltip");
                ctx.getInput().setCursorPos(sx * scale, ((gh - 166) / 2.0 + 84 + 8) * scale);
                ctx.waitTicks(3);
                ctx.takeScreenshot("lightborn_book_tooltip");
                // The Light Sword names the ore it is as strong as (diamond mined); broken Light boots say so (owner,
                // 2026-11-20). Hotbar slots 2 and 3.
                sp.getServer().runOnServer(server -> {
                    ServerPlayer p = player(server);
                    p.setAttached(lightborn.OreTiers.MINED, 1 | 2);
                    p.getInventory().setItem(1, lightborn.LightGear.gift(1, 1));
                    var boots = lightborn.LightGear.gift(4, 1);
                    boots.setDamageValue(boots.getMaxDamage());
                    p.getInventory().setItem(2, boots);
                });
                ctx.waitTicks(30);
                ctx.getInput().setCursorPos((sx + 18) * scale, sy * scale);
                ctx.waitTicks(3);
                ctx.takeScreenshot("lightborn_light_tooltip");
                ctx.getInput().setCursorPos((sx + 36) * scale, sy * scale);
                ctx.waitTicks(3);
                ctx.takeScreenshot("lightborn_light_broken_tooltip");
                sp.getServer().runOnServer(server -> player(server).removeAttached(lightborn.OreTiers.MINED));
                ctx.setScreen(() -> null);
            }

            if (scene("meteor")) {
                // Meteor at the ground ahead: one shot mid-fall (rock, thick warning ring), one as it lands.
                fresh(ctx, sp, 6000, true);
                ctx.getInput().lookAt(-90f, 12f);
                ctx.waitTicks(4);
                castGreater(sp, Spell.METEOR);
                ctx.waitTicks(12);
                ctx.takeScreenshot("lightborn_meteor_fall");
                ctx.waitTicks(10);
                ctx.takeScreenshot("lightborn_meteor_impact");
                ctx.waitTicks(30);
                // For the README: aimed about 18 blocks off, then the camera tilts up to hold the rock mid-fall
                // over its ring, with no chat line or advancement popup on screen.
                fresh(ctx, sp, 6000, true);
                ctx.getInput().lookAt(-90f, 5f);
                ctx.waitTicks(4);
                castGreater(sp, Spell.METEOR);
                ctx.getInput().lookAt(-90f, -14f);
                ctx.waitTicks(7); // the rock falls in about 20 ticks: this is mid-sky
                ctx.runOnClient(mc -> {
                    mc.gui.hud.getChat().clearMessages(false);
                    mc.gui.toastManager().clear();
                });
                ctx.waitTicks(2);
                ctx.takeScreenshot("lightborn_comet_falling");
                ctx.waitTicks(30);
            }

            if (scene("ore_sight")) {
                // Ore Sight: a few ores buried in the ground ahead glow through it in their own colours.
                fresh(ctx, sp, 6000, true);
                ctx.getInput().lookAt(-90f, 35f);
                sp.getServer().runOnServer(server -> {
                    ServerPlayer p = player(server);
                    var lvl = p.level();
                    BlockPos at = p.blockPosition();
                    var ores = List.of(
                            Blocks.DIAMOND_ORE,
                            Blocks.GOLD_ORE,
                            Blocks.IRON_ORE,
                            Blocks.REDSTONE_ORE,
                            Blocks.EMERALD_ORE,
                            Blocks.COAL_ORE);
                    for (int i = 0; i < ores.size(); i++)
                        lvl.setBlockAndUpdate(
                                at.offset(3 + i, -2 - i % 2, i % 3 - 1),
                                ores.get(i).defaultBlockState());
                });
                castGreater(sp, Spell.ORE_SIGHT);
                ctx.waitTicks(10);
                ctx.takeScreenshot("lightborn_ore_sight");
            }

            // The second shelf: a wave mid-run, the fissure's spikes, and a gravity well dragging zombies in.
            if (scene("water_splash")) {
                fresh(ctx, sp, 6000, true);
                ctx.getInput().lookAt(-90f, 15f);
                ctx.waitTicks(4);
                castGreater(sp, Spell.WATER_SPLASH);
                ctx.waitTicks(4);
                ctx.takeScreenshot("lightborn_water_splash");
            }

            if (scene("earthshatter")) {
                fresh(ctx, sp, 6000, true);
                ctx.getInput().lookAt(-90f, 20f);
                ctx.waitTicks(4);
                castGreater(sp, Spell.EARTHSHATTER);
                ctx.getInput().lookAt(-45f, 20f); // half-turned, so the line of spears runs across the shot
                ctx.waitTicks(16);
                ctx.takeScreenshot("lightborn_earthshatter");
                ctx.waitTicks(30);
            }

            if (scene("moon")) {
                // The chained moon, then the Dragon-friend ending (owner, 2026-11-19): the chains go and the night is
                // lit as in an ordinary game. Midnight, looking straight up at the moon.
                fresh(ctx, sp, 18000, false);
                ctx.getInput().lookAt(-90f, -89.9f);
                ctx.waitTicks(20);
                ctx.takeScreenshot("lightborn_moon_chained");
                int old = sp.getServer().computeOnServer(server -> {
                    var root = server.overworld();
                    int was = root.getAttachedOrElse(lightborn.DragonStory.ENDING, 0);
                    root.setAttached(lightborn.DragonStory.ENDING, 1);
                    return was;
                });
                ctx.waitTicks(20);
                boolean lifted = ctx.computeOnClient(mc -> lightborn.DragonStory.nightLifted(mc.level));
                ctx.takeScreenshot("lightborn_moon_freed");
                ctx.getInput().lookAt(-90f, 10f);
                ctx.waitTicks(10);
                ctx.takeScreenshot("lightborn_moon_freed_night");
                sp.getServer().runOnServer(server -> server.overworld().setAttached(lightborn.DragonStory.ENDING, old));
                ctx.waitTicks(5);
                Soft.require(lifted, "the client sees the Dragon-friend ending");
            }

            if (scene("frost_nova")) {
                // Frost Nova (owner, 2026-11-18): what it hits flies back as a block of ice and, frozen, cannot strike
                // for 3 seconds; then the ice shatters. Three husks start right beside the player.
                fresh(ctx, sp, 6000, true);
                // Every scene's player wears Resistance 255; this one must be hurtable, or "none can strike" proves
                // nothing.
                sp.getServer().runCommand("effect clear @a resistance");
                ctx.getInput().lookAt(-90f, 15f);
                ctx.waitTicks(4);
                float hp = sp.getServer().computeOnServer(server -> {
                    ServerPlayer p = player(server);
                    p.setHealth(p.getMaxHealth());
                    for (int i = 0; i < 3; i++) {
                        Mob h = EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
                        h.snapTo(p.getX() + 2, p.getY(), p.getZ() - 1.5 + i * 1.5, 90f, 0f);
                        h.addTag("lightborn_lineup");
                        h.setTarget(p);
                        p.level().addFreshEntity(h);
                    }
                    ItemStack before = p.getOffhandItem().copy();
                    p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModItems.TOMES.get(Spell.FROST_NOVA)));
                    Progression.setMana(p, (float) Progression.maxMana(p));
                    lightborn.Spells.cast(p, p.getOffhandItem());
                    p.setItemInHand(InteractionHand.OFF_HAND, before);
                    return p.getHealth();
                });
                ctx.waitTicks(10);
                ctx.takeScreenshot("lightborn_frost_nova_ice");
                // Where the game draws them, each ice block sits on its husk: it rides it, so they move as one even
                // while the shove carries the husk (a block that only followed it ran a block and more ahead).
                boolean together = ctx.computeOnClient(mc -> {
                    var husks = new java.util.ArrayList<net.minecraft.world.entity.Entity>();
                    var ice = new java.util.ArrayList<net.minecraft.world.entity.Entity>();
                    for (var e : mc.level.entitiesForRendering())
                        if (e.getType() == EntityTypes.HUSK) husks.add(e);
                        else if (e instanceof net.minecraft.world.entity.Display.BlockDisplay d && d.isPassenger())
                            ice.add(e);
                    return ice.size() == 3
                            && ice.stream()
                                    .allMatch(d -> husks.stream()
                                            .anyMatch(h -> Math.hypot(h.getX() - d.getX(), h.getZ() - d.getZ()) < .3));
                });
                Soft.require(together, "each block of ice is drawn on its husk");
                ctx.waitTicks(35);
                boolean held = sp.getServer().computeOnServer(server -> {
                    ServerPlayer p = player(server);
                    var husks = p.level()
                            .getEntitiesOfClass(
                                    Mob.class,
                                    p.getBoundingBox().inflate(12),
                                    m -> m.entityTags().contains("lightborn_lineup"));
                    return husks.size() == 3
                            && husks.stream().allMatch(lightborn.Freeze::frozen)
                            && p.getHealth() >= hp;
                });
                Soft.require(held, "Ice Nova freezes the husks solid for 3 s and none of them can strike");
                ctx.waitTicks(25);
                boolean thawed = sp.getServer().computeOnServer(server -> {
                    ServerPlayer p = player(server);
                    return p
                            .level()
                            .getEntitiesOfClass(
                                    Mob.class,
                                    p.getBoundingBox().inflate(16),
                                    m -> m.entityTags().contains("lightborn_lineup"))
                            .stream()
                            .noneMatch(lightborn.Freeze::frozen);
                });
                Soft.require(thawed, "the ice shatters after 3 seconds");
                sp.getServer().runCommand("kill @e[tag=lightborn_lineup]");
                sp.getServer().runCommand("effect give @a resistance infinite 255 true");
            }

            if (scene("gravity_well")) {
                fresh(ctx, sp, 18000, true);
                sp.getServer().runOnServer(server -> {
                    ServerPlayer p = player(server);
                    for (int i = 0; i < 4; i++) {
                        Mob z = EntityTypes.ZOMBIE.create(p.level(), EntitySpawnReason.COMMAND);
                        z.snapTo(p.getX() + 6 + (i % 2) * 5, p.getY(), p.getZ() - 4 + (i / 2) * 8, 90f, 0f);
                        z.addTag("lightborn_lineup");
                        p.level().addFreshEntity(z);
                    }
                });
                ctx.getInput().lookAt(-90f, 12f);
                ctx.waitTicks(4);
                castGreater(sp, Spell.GRAVITY_WELL);
                ctx.waitTicks(30);
                ctx.takeScreenshot("lightborn_gravity_well");
                ctx.waitTicks(40);
            }

            // The tenth shelf and the chaos damage spells (owner, 2026-12-11): each new spell's effect, mid-cast.
            if (scene("new_spells")) {
                record Shot(Spell spell, String file, float pitch, int ticks, int mobs, double ahead) {}
                for (var s : List.of(
                        new Shot(Spell.WINTERS_BREATH, "winters_breath", 0f, 3, 3, 5),
                        new Shot(Spell.THUNDERPEAL, "thunderpeal", 20f, 7, 3, 3),
                        new Shot(Spell.STORMCLOUD, "stormcloud", 0f, 22, 1, 12),
                        new Shot(Spell.TIDAL_WAVE, "tidal_wave", 8f, 9, 3, 9),
                        new Shot(Spell.SINKHOLE, "sinkhole", 13f, 20, 3, 7),
                        new Shot(Spell.WORLDROOT, "worldroot", -5f, 7, 3, 9),
                        new Shot(Spell.CINDERSEED, "cinderseed", 0f, 61, 3, 8),
                        new Shot(Spell.RUNIC_ORBIT, "runic_orbit", 25f, 12, 3, 7),
                        new Shot(Spell.RIMEWYRM, "rimewyrm_flight", 0f, 9, 3, 12),
                        new Shot(Spell.RIMEWYRM, "rimewyrm_coil", 0f, 26, 3, 9),
                        new Shot(Spell.ASTRAL_SIGIL, "astral_sigil_gather", 8f, 14, 3, 10),
                        new Shot(Spell.ASTRAL_SIGIL, "astral_sigil_pillar", 0f, 27, 3, 12),
                        new Shot(Spell.BANISH, "banish_blade", -6f, 5, 1, 9),
                        new Shot(Spell.CONTAGION, "contagion_swarm", 4f, 30, 3, 6),
                        new Shot(Spell.STARFALL, "starfall", 2f, 22, 3, 14),
                        new Shot(Spell.THORNFIELD, "thornfield", 14f, 14, 3, 7),
                        new Shot(Spell.BLIZZARD, "blizzard", 12f, 20, 3, 8),
                        new Shot(Spell.HALO_DISC, "halo_disc", 4f, 6, 3, 8),
                        new Shot(Spell.DAWNBREAK, "dawnbreak_gather", 40f, 20, 3, 4),
                        new Shot(Spell.DAWNBREAK, "dawnbreak", 10f, 33, 3, 4),
                        new Shot(Spell.SIPHON, "siphon", 4f, 14, 3, 8),
                        new Shot(Spell.CHAIN_LIGHTNING, "chain_lightning", 4f, 3, 3, 7),
                        new Shot(Spell.LIGHTBRAND, "lightbrand", 4f, 4, 1, 2.8),
                        new Shot(Spell.ARCANE_BOLT, "arcane_bolt_a", 4f, 3, 3, 14),
                        new Shot(Spell.ARCANE_BOLT, "arcane_bolt_b", 4f, 4, 3, 14),
                        new Shot(Spell.ARCANE_BOLT, "arcane_bolt_hit", 4f, 10, 3, 9),
                        new Shot(Spell.SPARK, "spark", 8f, 14, 3, 10),
                        new Shot(Spell.PHOENIX_DIVE, "phoenix_rise", -70f, 12, 3, 14),
                        new Shot(Spell.PHOENIX_DIVE, "phoenix_dive", -30f, 20, 3, 14),
                        new Shot(Spell.PHOENIX_DIVE, "phoenix_burst", 4f, 31, 3, 12),
                        new Shot(Spell.PETAL_TEMPEST, "petal_tempest", 2f, 30, 3, 10),
                        new Shot(Spell.PETAL_TEMPEST, "petal_burst", 2f, 64, 3, 10))) {
                    fresh(ctx, sp, 18000, true);
                    // No natural night spawns: one became a wild boss (the Weaver) mid-scene and webbed later frames.
                    sp.getServer().runOnServer(server -> {
                        lightborn.SpellSchools.clear();
                        var level = server.overworld();
                        level.getGameRules().set(GameRules.SPAWN_MOBS, false, server);
                        var strays = new java.util.ArrayList<net.minecraft.world.entity.Entity>();
                        for (var e : level.getAllEntities())
                            if (e instanceof net.minecraft.world.entity.monster.Enemy && e instanceof Mob)
                                strays.add(e);
                        strays.forEach(net.minecraft.world.entity.Entity::discard);
                    });
                    lineUp(
                            sp,
                            java.util.Collections.<EntityType<? extends Mob>>nCopies(s.mobs(), EntityTypes.HUSK),
                            (i, pl) -> pl.position().add(s.ahead() + (i % 2) * 1.5, 0, (i - (s.mobs() - 1) / 2.0) * 2));
                    ctx.getInput().lookAt(-90f, s.pitch());
                    ctx.waitTicks(4);
                    castGreater(sp, s.spell());
                    if (s.spell() == Spell.LIGHTBRAND)
                        // A branded blow: Lightbrand shows only when a weapon strikes.
                        sp.getServer().runOnServer(server -> {
                            var player = server.getPlayerList().getPlayers().getFirst();
                            player.setItemInHand(
                                    net.minecraft.world.InteractionHand.MAIN_HAND,
                                    new net.minecraft.world.item.ItemStack(
                                            net.minecraft.world.item.Items.DIAMOND_SWORD));
                            var near = player.level()
                                    .getEntitiesOfClass(
                                            Mob.class, player.getBoundingBox().inflate(8));
                            near.sort(java.util.Comparator.comparingDouble(player::distanceToSqr));
                            if (!near.isEmpty()) player.attack(near.getFirst());
                        });
                    ctx.waitTicks(s.ticks());
                    ctx.runOnClient(mc -> {
                        mc.gui.hud.getChat().clearMessages(false);
                        mc.gui.toastManager().clear();
                    });
                    ctx.takeScreenshot("lightborn_new_" + s.file());
                }
            }

            // Spells one early frame cannot judge (2026-12-12): delayed, held and dashing spells at several moments,
            // and the forms from a third-person camera, since a form changes the caster's own body. -Shots timeline.
            if (scene("timeline")) {
                record Moment(Spell spell, String file, float pitch, int ticks, boolean third) {}
                var moments = new java.util.ArrayList<Moment>();
                for (int t : new int[] {24, 120}) moments.add(new Moment(Spell.SUNBEAM, "sunbeam_" + t, 4f, t, false));
                for (int t : new int[] {14, 62, 84})
                    moments.add(new Moment(Spell.FROST_BOMB, "frost_bomb_" + t, 8f, t, false));
                for (int t : new int[] {6, 16, 30})
                    moments.add(new Moment(Spell.EMBER_FUSILLADE, "ember_fusillade_" + t, 4f, t, false));
                for (int t : new int[] {12, 56, 64})
                    moments.add(new Moment(Spell.CINDERSEED, "cinderseed_" + t, 3f, t, false));
                for (int t : new int[] {5, 14, 22})
                    moments.add(new Moment(Spell.BOULDER, "boulder_" + t, 2f, t, false));
                for (int t : new int[] {4, 10})
                    moments.add(new Moment(Spell.COMET_DASH, "comet_dash_" + t, 4f, t, true));
                // Crystal Orbit (2026-12-13, rebuilt to Legendary): the crystals rising, the ring circling, and later
                // strikes
                // as the husks walk in.
                for (int t : new int[] {5, 30, 80})
                    moments.add(new Moment(Spell.RUNIC_ORBIT, "runic_orbit_" + t, 12f, t, true));
                for (Spell form : List.of(
                        Spell.WOLF_FORM, Spell.BEAR_FORM, Spell.SPIDER_FORM, Spell.BLAZE_FORM, Spell.WARDEN_FORM))
                    moments.add(new Moment(form, form.name().toLowerCase(java.util.Locale.ROOT), 10f, 20, true));
                for (var m : moments) {
                    fresh(ctx, sp, 18000, true);
                    sp.getServer().runOnServer(server -> {
                        lightborn.SpellSchools.clear();
                        var level = server.overworld();
                        level.getGameRules().set(GameRules.SPAWN_MOBS, false, server);
                        var strays = new java.util.ArrayList<net.minecraft.world.entity.Entity>();
                        for (var e : level.getAllEntities())
                            if (e instanceof net.minecraft.world.entity.monster.Enemy && e instanceof Mob)
                                strays.add(e);
                        strays.forEach(net.minecraft.world.entity.Entity::discard);
                    });
                    lineUp(
                            sp,
                            java.util.Collections.<EntityType<? extends Mob>>nCopies(3, EntityTypes.HUSK),
                            (i, pl) -> pl.position().add(9 + (i % 2) * 1.5, 0, (i - 1) * 2));
                    ctx.getInput().lookAt(-90f, m.pitch());
                    if (m.third()) ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
                    ctx.waitTicks(4);
                    if (m.spell() == Spell.SUNBEAM)
                        // Held: the tome recasts every fifth of a second, so the stream grows as it pours.
                        for (int k = 0; k < m.ticks(); k += 4) {
                            castGreater(sp, m.spell());
                            ctx.waitTicks(4);
                        }
                    else {
                        castGreater(sp, m.spell());
                        ctx.waitTicks(m.ticks());
                    }
                    ctx.runOnClient(mc -> {
                        mc.gui.hud.getChat().clearMessages(false);
                        mc.gui.toastManager().clear();
                    });
                    ctx.takeScreenshot("lightborn_time_" + m.file());
                    ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
                }
            }

            // Every attack spell mid-cast, one frame each (2026-12-11): the visual audit, so a spell whose whole show
            // is
            // a few pixels on a monster is found by eye. Run alone: -Shots spell_audit.
            if (scene("spell_audit")) {
                for (Spell spell : Spell.values()) {
                    if (spell.kind != Spell.Kind.ATTACK || spell == Spell.GUANYIN) continue;
                    fresh(ctx, sp, 18000, true);
                    sp.getServer().runOnServer(server -> {
                        lightborn.SpellSchools.clear();
                        var level = server.overworld();
                        level.getGameRules().set(GameRules.SPAWN_MOBS, false, server);
                        var strays = new java.util.ArrayList<net.minecraft.world.entity.Entity>();
                        for (var e : level.getAllEntities())
                            if (e instanceof net.minecraft.world.entity.monster.Enemy && e instanceof Mob)
                                strays.add(e);
                        strays.forEach(net.minecraft.world.entity.Entity::discard);
                    });
                    lineUp(
                            sp,
                            java.util.Collections.<EntityType<? extends Mob>>nCopies(3, EntityTypes.HUSK),
                            (i, pl) -> pl.position().add(8 + (i % 2) * 1.5, 0, (i - 1) * 2.0));
                    ctx.getInput().lookAt(-90f, 4f);
                    ctx.waitTicks(4);
                    castGreater(sp, spell);
                    ctx.waitTicks(8);
                    ctx.runOnClient(mc -> {
                        mc.gui.hud.getChat().clearMessages(false);
                        mc.gui.toastManager().clear();
                    });
                    ctx.takeScreenshot("lightborn_audit_" + spell.name().toLowerCase(java.util.Locale.ROOT));
                }
            }

            if (scene("frostbolt_fusillade")) {
                fresh(ctx, sp, 18000, true);
                var wall = BlockPos.containing(field.add(9, 1, 0));
                var original = sp.getServer()
                        .computeOnServer(server -> server.overworld().getBlockState(wall));
                sp.getServer().runOnServer(server -> {
                    lightborn.SpellSchools.clear();
                    server.overworld().setBlockAndUpdate(wall, Blocks.PACKED_ICE.defaultBlockState());
                    player(server)
                            .setItemInHand(
                                    InteractionHand.OFF_HAND, new ItemStack(ModItems.TOMES.get(Spell.FROSTBOLT)));
                });
                lineUp(
                        sp,
                        List.<EntityType<? extends Mob>>of(EntityTypes.HUSK, EntityTypes.HUSK),
                        (i, p) -> p.position().add(5 + i * 2, 0, i == 0 ? .42 : -.42));
                ctx.getInput().lookAt(-90f, 0f);
                ctx.waitTicks(4);
                castGreater(sp, Spell.FROSTBOLT);
                ctx.waitTicks(11);
                Soft.require(
                        ctx.computeOnClient(mc -> spellDisplayCount(mc, "frostbolt_core")) > 0,
                        "Frostbolt did not draw its in-flight core");
                ctx.runOnClient(mc -> {
                    mc.gui.hud.getChat().clearMessages(false);
                    mc.gui.toastManager().clear();
                });
                ctx.takeScreenshot("lightborn_frostbolt_flight");
                ctx.waitTicks(18);
                ctx.takeScreenshot("lightborn_frostbolt_shatter");
                sp.getServer().runOnServer(server -> server.overworld().setBlockAndUpdate(wall, original));

                fresh(ctx, sp, 18000, true);
                lineUp(
                        sp,
                        List.<EntityType<? extends Mob>>of(EntityTypes.HUSK, EntityTypes.HUSK, EntityTypes.HUSK),
                        (i, p) -> p.position().add(7, 0, (i - 1) * 1.2));
                sp.getServer()
                        .runOnServer(server -> player(server)
                                .setItemInHand(
                                        InteractionHand.OFF_HAND,
                                        new ItemStack(ModItems.TOMES.get(Spell.EMBER_FUSILLADE))));
                ctx.getInput().lookAt(-90f, 0f);
                ctx.waitTicks(5);
                castGreater(sp, Spell.EMBER_FUSILLADE);
                ctx.waitTicks(55);
                Soft.require(
                        ctx.computeOnClient(mc -> spellDisplayCount(mc, "fusillade_ember")) == 8,
                        "Ember Fusillade did not gather its overhead embers");
                ctx.runOnClient(mc -> {
                    mc.gui.hud.getChat().clearMessages(false);
                    mc.gui.toastManager().clear();
                });
                ctx.takeScreenshot("lightborn_ember_fusillade_gather");
                ctx.waitTicks(8);
                ctx.takeScreenshot("lightborn_ember_fusillade_volley");
            }

            if (scene("poor_mans_rose")) {
                fresh(ctx, sp, 18000, true);
                ctx.runOnClient(mc -> {
                    mc.gui.hud.getChat().clearMessages(false);
                    mc.gui.toastManager().clear();
                });
                boolean bloomed = sp.getServer().computeOnServer(server -> {
                    ServerPlayer p = player(server);
                    int x = p.getBlockX() + 80, z = p.getBlockZ();
                    int y = p.level()
                            .getHeight(
                                    net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                    var center = new Vec3(x + .5, y, z + .5);
                    p.teleportTo(p.level(), center.x, center.y, center.z, Set.of(), -90f, 0f, false);
                    p.removeEffect(MobEffects.RESISTANCE);
                    p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModItems.TOMES.get(Spell.POOR_MANS_ROSE)));
                    Progression.setMana(p, 100);
                    boolean armed = Spells.cast(p, p.getOffhandItem());
                    p.damageCooldownTime = 0;
                    p.hurtServer(p.level(), p.level().damageSources().generic(), 200);
                    boolean saved = p.getHealth() == 12 && p.getCooldowns().isOnCooldown(p.getOffhandItem());
                    p.teleportTo(p.level(), center.x - 26, center.y + 14, center.z, Set.of(), -90f, 22f, false);
                    return armed && saved;
                });
                Soft.require(bloomed, "The armed Rose saved a player from real damage and started its cooldown");
                ctx.waitTicks(9);
                ctx.takeScreenshot("lightborn_poor_mans_rose_shockwave");
                ctx.waitTicks(13);
                ctx.takeScreenshot("lightborn_poor_mans_rose_bloom");
                fresh(ctx, sp, 18000, true);
            }

            if (scene("guanyin")) {
                fresh(ctx, sp, 18000, true);
                sp.getServer().runOnServer(server -> {
                    ServerPlayer p = player(server);
                    Vec3 mark = p.position().add(0, 7, 0);
                    p.teleportTo(p.level(), mark.x, mark.y, mark.z, Set.of(), -90f, 24f, false);
                    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.STARTER_STAFF));
                    p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModItems.TOMES.get(Spell.GUANYIN)));
                    Progression.setMana(p, 100);
                });
                ctx.waitTicks(3);
                ctx.getInput().lookAt(-90f, 24f);
                ctx.getInput().holdMouse(InputConstants.MOUSE_BUTTON_RIGHT);
                ctx.waitTicks(5);
                Vec3 anchor =
                        sp.getServer().computeOnServer(server -> player(server).position());
                ctx.getInput().holdKey(o -> o.keyUp);
                ctx.getInput().holdKey(o -> o.keyJump);
                ctx.runOnClient(mc -> {
                    mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                    mc.gui.hud.getChat().clearMessages(false);
                    mc.gui.toastManager().clear();
                });
                ctx.waitTicks(7);
                Soft.require(
                        sp.getServer().computeOnServer(server -> {
                            ServerPlayer p = player(server);
                            return lightborn.Guanyin.locked(p)
                                    && !p.onGround()
                                    && p.position().distanceToSqr(anchor) < 1e-4;
                        }),
                        "Guanyin must hold the player in midair even while jumping and walking");
                Soft.require(
                        ctx.computeOnClient(mc -> spellDisplayCount(mc, "guanyin_body") == 1
                                && spellDisplayCount(mc, "guanyin_palm") == 10),
                        "Guanyin's body and all ten palms must be visible to the client");
                ctx.takeScreenshot("lightborn_guanyin_guardian");
                // Cross the yaw seam in both directions while movement is held, then return to the original aim.
                boolean smoothLook = true;
                for (float heading : new float[] {-150, -179, 179, 120, -90}) {
                    ctx.getInput().lookAt(heading, 24f);
                    ctx.waitTicks(3);
                    smoothLook &= ctx.computeOnClient(
                            mc -> Math.abs(net.minecraft.util.Mth.wrapDegrees(mc.player.getYRot() - heading)) < 1);
                }
                Soft.require(
                        smoothLook
                                && sp.getServer().computeOnServer(server -> {
                                    ServerPlayer p = player(server);
                                    return p.position().distanceToSqr(anchor) < 1e-4
                                            && Math.abs(net.minecraft.util.Mth.wrapDegrees(p.getYRot() + 90)) < 1;
                                }),
                        "Turning through the yaw seam while rooted must follow the camera without moving the caster");
                ctx.waitTicks(41);
                ctx.takeScreenshot("lightborn_guanyin_first_strike");
                ctx.waitTicks(18);
                ctx.takeScreenshot("lightborn_guanyin_second_strike");
                ctx.waitTicks(220);
                Soft.require(
                        sp.getServer().computeOnServer(server -> {
                            ServerPlayer p = player(server);
                            return lightborn.Guanyin.locked(p)
                                    && p.position().distanceToSqr(anchor) < 1e-4
                                    && !p.getCooldowns().isOnCooldown(p.getOffhandItem());
                        }),
                        "Guanyin must stay active and suspended through the full barrage");
                ctx.takeScreenshot("lightborn_guanyin_barrage");
                ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
                ctx.getInput().releaseKey(o -> o.keyUp);
                ctx.getInput().releaseKey(o -> o.keyJump);
                ctx.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_RIGHT);
                ctx.waitTicks(7);
                Soft.require(
                        sp.getServer().computeOnServer(server -> {
                            ServerPlayer p = player(server);
                            return !lightborn.Guanyin.locked(p) && p.getY() < anchor.y - .25;
                        }),
                        "Releasing Guanyin must restore normal falling");
                fresh(ctx, sp, 18000, true);
            }

            if (scene("five_new_tomes")) {
                for (var spell : List.of(
                        Spell.FROST_BOMB, Spell.FLAME_WALL, Spell.ORB_OF_STORMS, Spell.EYE_OF_WINTER, Spell.SPARK)) {
                    fresh(ctx, sp, 18000, true);
                    sp.getServer().runOnServer(server -> lightborn.SpellSchools.clear());
                    ctx.waitTicks(34);
                    sp.getServer().runCommand("kill @e[type=minecraft:item,distance=..24]");
                    lineUp(
                            sp,
                            List.<EntityType<? extends Mob>>of(EntityTypes.HUSK, EntityTypes.HUSK, EntityTypes.HUSK),
                            (i, p) -> p.position().add(6, 0, (i - 1) * 1.5));
                    ctx.getInput().lookAt(-90f, spell == Spell.EYE_OF_WINTER || spell == Spell.SPARK ? 0f : 15f);
                    ctx.waitTicks(3);
                    castGreater(sp, spell);
                    if (spell == Spell.ORB_OF_STORMS)
                        ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
                    ctx.waitTicks(
                            switch (spell) {
                                case ORB_OF_STORMS -> 22;
                                case FROST_BOMB -> 22;
                                case SPARK -> 31;
                                default -> 15;
                            });
                    String model = switch (spell) {
                        case ORB_OF_STORMS -> "storm_aura";
                        case FROST_BOMB -> "frost_ripple";
                        case EYE_OF_WINTER -> "winter_eye";
                        default -> "";
                    };
                    if (!model.isEmpty())
                        Soft.require(
                                ctx.computeOnClient(mc -> spellDisplayCount(mc, model)) > 0,
                                spell.label + " did not render " + model);
                    ctx.runOnClient(mc -> mc.gui.toastManager().clear());
                    ctx.takeScreenshot("lightborn_" + spell.name().toLowerCase(java.util.Locale.ROOT));
                }

                fresh(ctx, sp, 18000, true);
                ctx.waitTicks(34);
                sp.getServer().runCommand("kill @e[type=minecraft:item,distance=..24]");
                sp.getServer().runOnServer(server -> {
                    lightborn.SpellSchools.clear();
                    var p = player(server);
                    p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModItems.TOMES.get(Spell.BONESTORM)));
                    Progression.setMana(p, (float) Progression.maxMana(p));
                });
                ctx.waitTicks(5);
                ctx.getInput().holdMouse(InputConstants.MOUSE_BUTTON_RIGHT);
                ctx.waitTicks(89);
                Soft.require(ctx.computeOnClient(mc -> mc.player.isUsingItem()), "Bonestorm did not start charging");
                Soft.require(
                        ctx.computeOnClient(mc -> spellDisplayCount(mc, "bonestorm_spike")) >= 25,
                        "Bonestorm staff charge had no visible group of spikes");
                ctx.takeScreenshot("lightborn_bonestorm_charge");
                ctx.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_RIGHT);
                ctx.waitTicks(4);
                Soft.require(
                        ctx.computeOnClient(mc -> spellDisplayCount(mc, "bonestorm_spike")) >= 2,
                        "Released Bonestorm had no visible flying spikes");
                ctx.takeScreenshot("lightborn_bonestorm_volley");
                Soft.require(
                        sp.getServer().computeOnServer(server -> {
                            var p = player(server);
                            return !p.isUsingItem() && p.getCooldowns().isOnCooldown(p.getOffhandItem());
                        }),
                        "Bonestorm did not release and start its cooldown");
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    var stone = new ItemStack(lightborn.Spellstone.ITEM);
                    lightborn.Spellstone.store(
                            stone,
                            List.of(
                                    new ItemStack(ModItems.TOMES.get(Spell.EYE_OF_WINTER)),
                                    new ItemStack(ModItems.TOMES.get(Spell.ORB_OF_STORMS)),
                                    new ItemStack(ModItems.TOMES.get(Spell.BONESTORM)),
                                    new ItemStack(ModItems.TOMES.get(Spell.FROST_BOMB)),
                                    new ItemStack(ModItems.TOMES.get(Spell.FLAME_WALL))));
                    p.setItemInHand(InteractionHand.MAIN_HAND, stone);
                    p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                    stone.getItem().use(p.level(), p, InteractionHand.MAIN_HAND);
                });
                ctx.waitTicks(8);
                ctx.takeScreenshot("lightborn_five_new_tomes");
                ctx.runOnClient(mc -> mc.player.closeContainer());
                ctx.waitTicks(4);
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    var stone = p.getMainHandItem();
                    var tome = lightborn.Spellstone.tomes(stone).get(2);
                    p.setItemInHand(InteractionHand.MAIN_HAND, staff.copy());
                    p.setItemInHand(InteractionHand.OFF_HAND, stone);
                    p.getCooldowns().removeCooldown(p.getCooldowns().getCooldownGroup(tome));
                    Progression.setMana(p, (float) Progression.maxMana(p));
                });
                ctx.waitTicks(5);
                ctx.getInput().holdKey(o -> o.keyDrop);
                ctx.waitTicks(14);
                Soft.require(
                        ctx.computeOnClient(mc -> spellDisplayCount(mc, "bonestorm_spike")) >= 2,
                        "Bonestorm Spellstone charge had no visible group of spikes");
                ctx.takeScreenshot("lightborn_bonestorm_spellstone_charge");
                ctx.getInput().releaseKey(o -> o.keyDrop);
                ctx.waitTicks(5);
                Soft.require(
                        sp.getServer().computeOnServer(server -> {
                            var p = player(server);
                            return lightborn.Spellstone.is(p.getOffhandItem())
                                    && p.getCooldowns()
                                            .isOnCooldown(lightborn.Spellstone.tomes(p.getOffhandItem())
                                                    .get(2));
                        }),
                        "Bonestorm did not charge and release from the Spellstone key");

                fresh(ctx, sp, 18000, true);
                sp.getServer().runOnServer(server -> {
                    lightborn.SpellSchools.clear();
                    var p = player(server);
                    p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModItems.TOMES.get(Spell.SUNBEAM)));
                    Progression.setMana(p, (float) Progression.maxMana(p));
                });
                ctx.getInput().lookAt(-90f, 2f);
                ctx.waitTicks(6);
                ctx.getInput().holdMouse(InputConstants.MOUSE_BUTTON_RIGHT);
                ctx.waitTicks(8);
                ctx.takeScreenshot("lightborn_incinerate_start");
                ctx.waitTicks(120);
                ctx.takeScreenshot("lightborn_incinerate_charged");
                ctx.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_RIGHT);

                fresh(ctx, sp, 18000, true);
                ctx.waitTicks(28);
                castGreater(sp, Spell.LIGHTBRAND);
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    p.getInventory().setItem(1, new ItemStack(Items.BOW));
                });
                ctx.waitTicks(4);
                ctx.getInput().pressKey(InputConstants.KEY_2);
                ctx.waitTicks(8);
                Soft.require(
                        ctx.computeOnClient(mc -> Boolean.TRUE.equals(mc.player.getAttached(ModData.BRANDED))
                                && mc.player.getMainHandItem().is(Items.BOW)),
                        "Fire Infusion did not reach the player after equipping a bow");
                ctx.takeScreenshot("lightborn_fire_infusion_bow");
            }

            if (scene("spirit_wolves")) {
                // Spirit wolves at night: they glow.
                fresh(ctx, sp, 18000, true);
                Soft.require(
                        ctx.computeOnClient(mc -> List.of(
                                        "summon", "howl", "ambient", "growl", "step", "bite", "shake", "wake", "attune",
                                        "fade")
                                .stream()
                                .allMatch(event -> {
                                    var sounds = mc.getSoundManager()
                                            .getSoundEvent(Identifier.fromNamespaceAndPath(
                                                    "lightborn", "spirit_wolf." + event));
                                    return sounds != null && sounds.getWeight() > 0;
                                })),
                        "The Spirit Wolf sound set did not load");
                sp.getServer()
                        .runOnServer(server -> player(server)
                                .setItemInHand(
                                        InteractionHand.OFF_HAND,
                                        new ItemStack(ModItems.TOMES.get(Spell.SPIRIT_WOLVES))));
                castGreater(sp, Spell.SPIRIT_WOLVES);
                ctx.getInput().lookAt(-60f, 35f);
                ctx.waitTicks(12);
                sp.getServer().runCommand("title @a clear");
                ctx.waitTicks(2);
                Soft.require(
                        ctx.computeOnClient(mc -> mc.level
                                        .getEntitiesOfClass(
                                                lightborn.SpiritWolf.class,
                                                mc.player.getBoundingBox().inflate(18))
                                        .size())
                                == 2,
                        "The equipped tome did not keep its Spirit Wolves");
                ctx.takeScreenshot("lightborn_spirit_wolves");
                sp.getServer()
                        .runOnServer(server -> player(server).setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY));
                ctx.waitTicks(8);
                Soft.require(
                        ctx.computeOnClient(mc -> mc.level
                                .getEntitiesOfClass(
                                        lightborn.SpiritWolf.class,
                                        mc.player.getBoundingBox().inflate(18))
                                .isEmpty()),
                        "The Spirit Wolves remained after unequipping their tome");
            }

            if (scene("epic_staffs") || scene("staff_repairs")) {
                var staffs = new ArrayList<String>();
                if (scene("epic_staffs")) staffs.addAll(List.of("ashbringer", "light_staff"));
                if (scene("staff_repairs")) staffs.addAll(List.of("creative_staff", "summon_staff"));
                for (String id : staffs) {
                    fresh(ctx, sp, 6000, false);
                    sp.getServer().runOnServer(server -> {
                        var item = BuiltInRegistries.ITEM.getValue(Identifier.parse("lightborn:" + id));
                        player(server).setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
                    });
                    ctx.waitTicks(24);
                    ctx.runOnClient(mc -> {
                        mc.gui.hud.getChat().clearMessages(false);
                        mc.gui.toastManager().clear();
                    });
                    ctx.takeScreenshot("lightborn_epic_" + id);
                }
            }

            if (scene("school_staffs")) {
                fresh(ctx, sp, 6000, false);
                var ids = List.of(
                        "diamond_storm_staff",
                        "earth_staff",
                        "nature_staff",
                        "form_staff",
                        "ice_staff",
                        "arcane_staff",
                        "hex_staff",
                        "travel_staff",
                        "ashbringer");
                var previous = sp.getServer().computeOnServer(server -> {
                    var p = player(server);
                    var stacks = new ArrayList<ItemStack>();
                    p.setGameMode(GameType.CREATIVE);
                    for (int slot = 0; slot < ids.size(); slot++) {
                        stacks.add(p.getInventory().getItem(slot).copy());
                        var item = BuiltInRegistries.ITEM.getValue(Identifier.parse("lightborn:" + ids.get(slot)));
                        p.getInventory().setItem(slot, new ItemStack(item));
                    }
                    return stacks;
                });
                ctx.waitTicks(12);
                ctx.getInput().pressKey(InputConstants.KEY_E);
                ctx.waitTicks(12);
                ctx.runOnClient(mc -> {
                    mc.gui.hud.getChat().clearMessages(false);
                    mc.gui.toastManager().clear();
                });
                ctx.takeScreenshot("lightborn_school_staffs");
                ctx.waitTicks(14);
                ctx.takeScreenshot("lightborn_school_staffs_animated");
                ctx.setScreen(() -> null);
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    for (int slot = 0; slot < previous.size(); slot++)
                        p.getInventory().setItem(slot, previous.get(slot));
                    p.setGameMode(GameType.SURVIVAL);
                });
            }

            if (scene("storm_staff")) {
                fresh(ctx, sp, 6000, false);
                sp.getServer()
                        .runOnServer(server -> player(server)
                                .setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.STORM_STAFF)));
                ctx.waitTicks(22);
                ctx.runOnClient(mc -> {
                    mc.gui.hud.getChat().clearMessages(false);
                    mc.gui.toastManager().clear();
                });
                ctx.takeScreenshot("lightborn_storm_staff");
            }

            if (scene("ice_staff")) {
                fresh(ctx, sp, 6000, false);
                sp.getServer()
                        .runOnServer(server -> player(server)
                                .setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.ICE_STAFF)));
                ctx.waitTicks(12);
                ctx.runOnClient(mc -> {
                    mc.gui.hud.getChat().clearMessages(false);
                    mc.gui.toastManager().clear();
                });
                ctx.takeScreenshot("lightborn_ice_staff");
            }

            if (scene("boss_eggs")) {
                fresh(ctx, sp, 6000, false);
                var eggs = List.of(
                        "gorath", "maelis", "brambleback", "asterion", "osskara", "last_scribe", "bound_dragon");
                var previousHotbar = sp.getServer().computeOnServer(server -> {
                    var p = player(server);
                    p.setGameMode(GameType.CREATIVE);
                    var previous = new ArrayList<ItemStack>();
                    for (int slot = 0; slot < eggs.size(); slot++) {
                        previous.add(p.getInventory().getItem(slot).copy());
                        p.getInventory().setItem(slot, new ItemStack(ModEntities.EGGS.get(eggs.get(slot))));
                    }
                    return previous;
                });
                ctx.waitTicks(10);
                ctx.getInput().pressKey(InputConstants.KEY_E);
                ctx.waitTicks(10);
                Soft.require(
                        ctx.computeOnClient(mc -> {
                            if (!(mc.gui.screen() instanceof CreativeModeInventoryScreen)) return false;
                            var tab = BuiltInRegistries.CREATIVE_MODE_TAB.getValue(Identifier.parse("lightborn:items"));
                            var search = CreativeModeTabs.searchTab().getDisplayItems();
                            var retired = List.of("vexmora", "syrith", "ozrik", "nyx", "veyra");
                            return retired.stream()
                                            .noneMatch(id -> search.stream()
                                                    .anyMatch(stack -> BuiltInRegistries.ITEM
                                                            .getKey(stack.getItem())
                                                            .equals(Identifier.parse(
                                                                    "lightborn:" + id + "_spawn_egg"))))
                                    && eggs.stream().allMatch(id -> {
                                        var egg = ModEntities.EGGS.get(id);
                                        return tab.getDisplayItems().stream().anyMatch(stack -> stack.is(egg))
                                                && search.stream().anyMatch(stack -> stack.is(egg));
                                    });
                        }),
                        "A boss egg is missing from the Lightborn tab or Creative search");
                ctx.takeScreenshot("lightborn_boss_eggs");
                ctx.setScreen(() -> null);
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    for (int slot = 0; slot < previousHotbar.size(); slot++) {
                        p.getInventory().setItem(slot, previousHotbar.get(slot));
                    }
                    p.setGameMode(GameType.SURVIVAL);
                });
            }

            if (scene("ancient_bosses")) {
                for (String kind : List.of(
                        "asterion",
                        "osskara",
                        "rimeshell",
                        "bloom_stag",
                        "tidebell",
                        "stormcrest_roc",
                        "lamplighter",
                        "foxfire",
                        "sun_scarab",
                        "moth_queen",
                        "hoarfrost_owl",
                        "harvest_wight",
                        "lightkeeper",
                        "skyray",
                        "terracotta_titan",
                        "canopy_serpent")) {
                    fresh(ctx, sp, 12000, false);
                    boolean spawned = sp.getServer().computeOnServer(server -> {
                        var p = player(server);
                        var boss = Bosses.spawnNamed(p.level(), BlockPos.containing(field.add(13, 0, 1)), kind);
                        if (boss == null) return false;
                        boss.addTag("lightborn_visual_ancient");
                        boss.setNoAi(true);
                        boss.setYRot(110f);
                        boss.setYHeadRot(110f);
                        boss.yBodyRot = 110f;
                        boss.setTarget(p);
                        return true;
                    });
                    Soft.require(spawned, "Could not spawn ancient roaming boss " + kind);
                    ctx.getInput().lookAt(-84f, -7f);
                    ctx.waitTicks(33);
                    ctx.runOnClient(mc -> {
                        mc.gui.hud.getChat().clearMessages(false);
                        mc.gui.toastManager().clear();
                    });
                    Soft.require(
                            ctx.computeOnClient(mc -> mc.level
                                            .getEntitiesOfClass(
                                                    lightborn.AncientBoss.class,
                                                    mc.player.getBoundingBox().inflate(30))
                                            .size())
                                    == 1,
                            "Ancient roaming boss did not reach the client");
                    ctx.takeScreenshot("lightborn_ancient_" + kind);
                    ctx.waitTicks(76);
                    ctx.takeScreenshot("lightborn_ancient_" + kind + "_attack");
                    sp.getServer().runOnServer(server -> {
                        var p = player(server);
                        p.level()
                                .getEntitiesOfClass(
                                        Mob.class,
                                        p.getBoundingBox().inflate(35),
                                        mob -> mob.entityTags().contains("lightborn_visual_ancient"))
                                .forEach(Mob::discard);
                    });
                }
            }

            // The Canopy Serpent rebuilt (2026-12-13: it spun, jittered and slid about in a coil): side-on and
            // still, then slithering round toward the player with its own AI. -Shots serpent.
            // The new boss moves (2026-12-13: five moves each, every attack shown), one of each of the eight shapes,
            // caught mid-attack from above and behind where the player stood. -Shots boss_moves.
            if (scene("boss_moves")) {
                fresh(ctx, sp, 6000, false);
                String[][] moves = {
                    {"harvest_wight", "3", "21", "reaping_arc"},
                    {"rimeshell", "3", "26", "frost_whirl"},
                    {"sun_scarab", "3", "30", "sunfall"},
                    {"lightkeeper", "4", "36", "lighthouse_beams"},
                    {"asterion", "4", "30", "gravity_rings"},
                    {"brambleback", "3", "34", "bramble_run"},
                    {"moth_queen", "3", "24", "dust_motes"},
                    {"terracotta_titan", "4", "22", "earthquake_leap"}
                };
                for (String[] m : moves) {
                    sp.getServer().runOnServer(server -> {
                        var p = player(server);
                        var o = BlockPos.containing(field);
                        var boss = Bosses.spawnNamed(p.level(), o.offset(0, 0, 9), m[0]);
                        if (boss == null) return;
                        boss.addTag("lightborn_visual_moves");
                        boss.setNoAi(true);
                        boss.setYRot(180f);
                        boss.setYHeadRot(180f);
                        boss.yBodyRot = 180f;
                        p.setGameMode(GameType.SPECTATOR);
                        p.teleportTo(p.level(), o.getX() + .5, o.getY(), o.getZ() + 2.5, Set.of(), 0f, 0f, false);
                        BossPatterns.castFor(m[0], Integer.parseInt(m[1]), p.level(), boss, p);
                        look(server, o, 0, 9, -9, 0, 0, 5);
                    });
                    ctx.waitTicks(Integer.parseInt(m[2]));
                    ctx.takeScreenshot("lightborn_move_" + m[3]);
                    ctx.waitTicks(50);
                    sp.getServer().runOnServer(server -> {
                        var p = player(server);
                        p.level()
                                .getEntitiesOfClass(
                                        Mob.class,
                                        p.getBoundingBox().inflate(60),
                                        mob -> mob.entityTags().contains("lightborn_visual_moves"))
                                .forEach(Mob::discard);
                    });
                    ctx.waitTicks(5);
                }
            }

            // The world boss (2026-12-13): the Castle Crab whole from 68 blocks (the rig sees 80), from below, its claw
            // raised over the
            // Claw Slam's lane and landing, then walking through a row of plank huts. -Shots castle_crab.
            if (scene("castle_crab")) {
                fresh(ctx, sp, 6000, false);
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    var o = BlockPos.containing(field);
                    p.getAbilities().invulnerable = true;
                    p.onUpdateAbilities();
                    var crab = Bosses.spawnNamed(p.level(), o.offset(0, 0, 70), "castle_crab");
                    if (crab == null) return;
                    crab.addTag("lightborn_visual_crab");
                    crab.setYRot(180f);
                    crab.setYHeadRot(180f);
                    crab.yBodyRot = 180f;
                    look(server, o, -20, 14, 6, 0, 22, 70);
                });
                ctx.waitTicks(30);
                ctx.takeScreenshot("lightborn_crab_whole");
                sp.getServer().runOnServer(server -> look(server, BlockPos.containing(field), 20, 2, 38, 0, 22, 66));
                ctx.waitTicks(10);
                ctx.takeScreenshot("lightborn_crab_below");
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    var o = BlockPos.containing(field);
                    p.teleportTo(p.level(), o.getX() + .5, o.getY(), o.getZ() + 26.5, Set.of(), 0f, 0f, false);
                    p.level()
                            .getEntitiesOfClass(
                                    CastleCrab.class,
                                    p.getBoundingBox().inflate(120),
                                    c -> c.entityTags().contains("lightborn_visual_crab"))
                            .forEach(c -> CastleCrabMoves.castFor(0, p.level(), c, p));
                    look(server, o, -52, 34, 34, 0, 8, 52);
                });
                ctx.waitTicks(27);
                ctx.takeScreenshot("lightborn_crab_slam_raised");
                ctx.waitTicks(9);
                ctx.takeScreenshot("lightborn_crab_slam_lands");
                ctx.waitTicks(40);
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    var o = BlockPos.containing(field);
                    var level = p.level();
                    for (int x = -18; x <= 18; x += 6)
                        for (int dx = 0; dx < 3; dx++)
                            for (int dz = 0; dz < 3; dz++)
                                for (int dy = 0; dy < 4; dy++)
                                    level.setBlockAndUpdate(
                                            o.offset(x + dx, dy, 44 + dz),
                                            dy == 3
                                                    ? net.minecraft.world.level.block.Blocks.SPRUCE_PLANKS
                                                            .defaultBlockState()
                                                    : net.minecraft.world.level.block.Blocks.OAK_PLANKS
                                                            .defaultBlockState());
                    look(server, o, -50, 26, 20, 0, 6, 50);
                });
                for (int t = 0; t < 180; t += 2) {
                    sp.getServer().runOnServer(server -> {
                        var p = player(server);
                        p.level()
                                .getEntitiesOfClass(
                                        CastleCrab.class,
                                        p.getBoundingBox().inflate(160),
                                        c -> c.entityTags().contains("lightborn_visual_crab"))
                                .forEach(c -> c.setTarget(p));
                    });
                    ctx.waitTicks(2);
                }
                ctx.takeScreenshot("lightborn_crab_walks_through_huts");
                // World bosses are solid (2026-12-13): the camera stands on the keep's roof; if it fell through, the
                // shot is taken from the ground.
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    p.level()
                            .getEntitiesOfClass(
                                    CastleCrab.class,
                                    p.getBoundingBox().inflate(160),
                                    c -> c.entityTags().contains("lightborn_visual_crab"))
                            .forEach(c -> {
                                c.setTarget(null);
                                // The front curtain wall's walk, beside the gatehouse, looking out over its claws.
                                double turn = Math.toRadians(c.getYRot());
                                p.teleportTo(
                                        p.level(),
                                        c.getX() + 6 * Math.cos(turn) - 6 * Math.sin(turn),
                                        c.getY() + 29.2,
                                        c.getZ() + 6 * Math.sin(turn) + 6 * Math.cos(turn),
                                        Set.of(),
                                        c.getYRot(),
                                        22f,
                                        false);
                            });
                });
                ctx.waitTicks(30);
                ctx.takeScreenshot("lightborn_crab_on_castle");
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    p.level()
                            .getEntitiesOfClass(
                                    CastleCrab.class,
                                    p.getBoundingBox().inflate(160),
                                    c -> c.entityTags().contains("lightborn_visual_crab"))
                            .forEach(net.minecraft.world.entity.Entity::discard);
                });
            }

            // The second world boss (2026-12-14): the Star Whale whole in daylight and at night (glowing star-veins,
            // golden lanterns and sanctuary beacon), mid Tail Crash, and standing on its back deck. -Shots star_whale.
            if (scene("star_whale")) {
                fresh(ctx, sp, 6000, false);
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    var o = BlockPos.containing(field);
                    p.getAbilities().invulnerable = true;
                    p.onUpdateAbilities();
                    var whale = Bosses.spawnNamed(p.level(), o.offset(0, 0, 68), "star_whale");
                    if (whale == null) return;
                    whale.addTag("lightborn_visual_whale");
                    whale.setYRot(130f);
                    whale.setYHeadRot(130f);
                    whale.yBodyRot = 130f;
                    look(server, o, -42, 18, 42, 0, 18, 68);
                });
                ctx.waitTicks(30);
                ctx.takeScreenshot("lightborn_whale_whole");
                sp.getServer().runCommand("time set 18000");
                sp.getServer().runOnServer(server -> {
                    var o = BlockPos.containing(field);
                    look(server, o, 36, 18, 30, 0, 18, 68);
                });
                ctx.waitTicks(20);
                ctx.takeScreenshot("lightborn_whale_night");
                sp.getServer().runCommand("time set 6000");
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    var o = BlockPos.containing(field);
                    p.teleportTo(p.level(), o.getX() + .5, o.getY(), o.getZ() + 24.5, Set.of(), 0f, 0f, false);
                    p.level()
                            .getEntitiesOfClass(
                                    StarWhale.class,
                                    p.getBoundingBox().inflate(140),
                                    w -> w.entityTags().contains("lightborn_visual_whale"))
                            .forEach(w -> {
                                w.setYRot(180f);
                                w.setYHeadRot(180f);
                                w.yBodyRot = 180f;
                                StarWhaleMoves.castFor(0, p.level(), w, p);
                            });
                    look(server, o, -44, 28, 30, 0, 8, 48);
                });
                ctx.waitTicks(26);
                ctx.takeScreenshot("lightborn_whale_tail_crash");
                ctx.waitTicks(10);
                ctx.takeScreenshot("lightborn_whale_tail_lands");
                ctx.waitTicks(30);
                // Solid body check in client view: stand on its back deck looking toward the ruined sky-shrine.
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    p.level()
                            .getEntitiesOfClass(
                                    StarWhale.class,
                                    p.getBoundingBox().inflate(160),
                                    w -> w.entityTags().contains("lightborn_visual_whale"))
                            .forEach(w -> {
                                w.setTarget(null);
                                double turn = Math.toRadians(w.getYRot());
                                p.teleportTo(
                                        p.level(),
                                        w.getX() + 3.5 * Math.cos(turn) - (-11) * Math.sin(turn),
                                        w.getY() + 21.4,
                                        w.getZ() + 3.5 * Math.sin(turn) + (-11) * Math.cos(turn),
                                        Set.of(),
                                        w.getYRot() + 195f,
                                        -12f,
                                        false);
                            });
                });
                ctx.waitTicks(30);
                ctx.takeScreenshot("lightborn_whale_on_back");
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    p.level()
                            .getEntitiesOfClass(
                                    StarWhale.class,
                                    p.getBoundingBox().inflate(160),
                                    w -> w.entityTags().contains("lightborn_visual_whale"))
                            .forEach(net.minecraft.world.entity.Entity::discard);
                });
            }

            // Third world boss (2026-12-14): The Temple Mammoth whole by day & night, and mid Tusk Sweep.
            if (scene("temple_mammoth")) {
                fresh(ctx, sp, 6000, false);
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    var o = BlockPos.containing(field);
                    p.getAbilities().invulnerable = true;
                    p.onUpdateAbilities();
                    var m = Bosses.spawnNamed(p.level(), o.offset(0, 0, 68), "temple_mammoth");
                    if (m == null) return;
                    m.addTag("lightborn_visual_mammoth");
                    m.setYRot(140f);
                    m.setYHeadRot(140f);
                    m.yBodyRot = 140f;
                    look(server, o, -36, 18, 22, 0, 22, 68);
                });
                ctx.waitTicks(30);
                ctx.takeScreenshot("lightborn_mammoth_whole");
                sp.getServer().runCommand("time set 18000");
                sp.getServer().runOnServer(server -> look(server, BlockPos.containing(field), 32, 18, 22, 0, 22, 68));
                ctx.waitTicks(20);
                ctx.takeScreenshot("lightborn_mammoth_night");
                sp.getServer().runCommand("time set 6000");
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    var o = BlockPos.containing(field);
                    p.teleportTo(p.level(), o.getX() + .5, o.getY(), o.getZ() + 42.5, Set.of(), 0f, 0f, false);
                    p.level()
                            .getEntitiesOfClass(
                                    TempleMammoth.class,
                                    p.getBoundingBox().inflate(140),
                                    m -> m.entityTags().contains("lightborn_visual_mammoth"))
                            .forEach(m -> {
                                m.setYRot(180f);
                                m.setYHeadRot(180f);
                                m.yBodyRot = 180f;
                                TempleMammothMoves.castFor(0, p.level(), m, p);
                            });
                    look(server, o, -42, 28, 30, 0, 10, 50);
                });
                ctx.waitTicks(26);
                ctx.takeScreenshot("lightborn_mammoth_sweep");
                // Stand directly on the golden temple floor (y 27.8) to visually confirm zero sinking or clipping.
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    p.setGameMode(GameType.SURVIVAL);
                    p.level()
                            .getEntitiesOfClass(
                                    TempleMammoth.class,
                                    p.getBoundingBox().inflate(160),
                                    m -> m.entityTags().contains("lightborn_visual_mammoth"))
                            .forEach(m -> {
                                m.setNoAi(true);
                                m.setYRot(180f);
                                m.setYHeadRot(180f);
                                m.yBodyRot = 180f;
                                p.teleportTo(
                                        p.level(), m.getX(), m.getY() + 28.0, m.getZ() - 5.5, Set.of(), 0f, 14f, false);
                            });
                });
                ctx.waitTicks(25);
                ctx.takeScreenshot("lightborn_mammoth_on_temple");
                // Living Fortress on The Temple Mammoth (owner, 2026-12-14): build a real cozy furnished house on its
                // golden temple floor and photograph it both from outside and standing still inside it.
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    var o = BlockPos.containing(field);
                    p.setGameMode(GameType.CREATIVE);
                    p.level()
                            .getEntitiesOfClass(
                                    TempleMammoth.class,
                                    p.getBoundingBox().inflate(160),
                                    m -> m.entityTags().contains("lightborn_visual_mammoth"))
                            .forEach(m -> {
                                var lvl = p.level();
                                var planks = Blocks.OAK_PLANKS.defaultBlockState();
                                var logs = Blocks.SPRUCE_LOG.defaultBlockState();
                                var glass = Blocks.GLASS.defaultBlockState();
                                var roof = Blocks.SPRUCE_SLAB.defaultBlockState();
                                // Walls around the golden temple floor (x -4..4, z -5..4, y 0..3) with glass windows.
                                for (int x = -4; x <= 4; x++) {
                                    for (int z = -5; z <= 4; z++) {
                                        boolean edgeX = Math.abs(x) == 4;
                                        boolean edgeZ = z == -5 || z == 4;
                                        if (edgeX || edgeZ) {
                                            boolean corner = edgeX && edgeZ;
                                            for (int y = 0; y <= 3; y++) {
                                                if (z == 4 && Math.abs(x) <= 0 && y <= 1) continue; // front doorway
                                                var st = corner
                                                        ? logs
                                                        : (y == 1 || y == 2) && Math.abs(x) <= 2 && edgeZ
                                                                ? glass
                                                                : (y == 1 || y == 2) && z >= -2 && z <= 1 && edgeX
                                                                        ? glass
                                                                        : planks;
                                                MammothFortress.placeBlock(lvl, m, p, x, y, z, st);
                                            }
                                        }
                                        MammothFortress.placeBlock(lvl, m, p, x, 4, z, roof);
                                    }
                                }
                                MammothFortress.placeBlock(lvl, m, p, 0, 0, 4, Blocks.OAK_DOOR.defaultBlockState());
                                MammothFortress.placeBlock(
                                        lvl, m, p, -3, 0, -4, Blocks.CRAFTING_TABLE.defaultBlockState());
                                MammothFortress.placeBlock(lvl, m, p, -2, 0, -4, Blocks.BARREL.defaultBlockState());
                                MammothFortress.placeBlock(
                                        lvl,
                                        m,
                                        p,
                                        3,
                                        0,
                                        -4,
                                        net.minecraft.core.registries.BuiltInRegistries.BLOCK
                                                .getValue(Identifier.withDefaultNamespace("red_bed"))
                                                .defaultBlockState());
                                MammothFortress.placeBlock(lvl, m, p, -3, 2, 0, Blocks.LANTERN.defaultBlockState());
                                MammothFortress.placeBlock(lvl, m, p, 3, 2, 0, Blocks.LANTERN.defaultBlockState());
                                MammothFortress.placeBlock(lvl, m, p, 2, 0, 3, Blocks.BELL.defaultBlockState());
                                look(server, o, -26, 36, 46, 0, 31, 68);
                            });
                });
                ctx.waitTicks(20);
                ctx.takeScreenshot("lightborn_mammoth_fortress_outside");
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    p.setGameMode(GameType.SURVIVAL);
                    p.level()
                            .getEntitiesOfClass(
                                    TempleMammoth.class,
                                    p.getBoundingBox().inflate(160),
                                    m -> m.entityTags().contains("lightborn_visual_mammoth"))
                            .forEach(m -> {
                                Vec3 inside = MammothFortress.localToWorld(
                                        m, 0, MammothFortress.FLOOR_Y + .2, 1 + MammothFortress.Z_CENTER);
                                p.teleportTo(p.level(), inside.x, inside.y, inside.z, Set.of(), 180f, 8f, false);
                            });
                });
                ctx.waitTicks(20);
                ctx.takeScreenshot("lightborn_mammoth_fortress_inside");
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    p.setGameMode(GameType.CREATIVE);
                    p.level()
                            .getEntitiesOfClass(
                                    TempleMammoth.class,
                                    p.getBoundingBox().inflate(160),
                                    m -> m.entityTags().contains("lightborn_visual_mammoth"))
                            .forEach(net.minecraft.world.entity.Entity::discard);
                });
            }

            // Cosmic tier physical titan (2026-12-14): The Elder World-Tree (~128 blocks tall) by day, night & Root
            // Quake.
            if (scene("elder_world_tree")) {
                fresh(ctx, sp, 6000, false);
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    var o = BlockPos.containing(field);
                    p.getAbilities().invulnerable = true;
                    p.onUpdateAbilities();
                    var t = Bosses.spawnNamed(p.level(), o.offset(0, 0, 70), "elder_world_tree");
                    if (t == null) return;
                    t.addTag("lightborn_visual_tree");
                    t.setYRot(180f);
                    t.setYHeadRot(180f);
                    t.yBodyRot = 180f;
                    look(server, o, -28, 22, 6, 0, 52, 70);
                });
                ctx.waitTicks(30);
                ctx.takeScreenshot("lightborn_tree_whole");
                sp.getServer().runCommand("time set 18000");
                sp.getServer().runOnServer(server -> look(server, BlockPos.containing(field), 28, 22, 6, 0, 52, 70));
                ctx.waitTicks(20);
                ctx.takeScreenshot("lightborn_tree_night");
                sp.getServer().runCommand("time set 6000");
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    var o = BlockPos.containing(field);
                    p.teleportTo(p.level(), o.getX() + .5, o.getY(), o.getZ() + 26.5, Set.of(), 0f, 0f, false);
                    p.level()
                            .getEntitiesOfClass(
                                    ElderWorldTree.class,
                                    p.getBoundingBox().inflate(160),
                                    t -> t.entityTags().contains("lightborn_visual_tree"))
                            .forEach(t -> ElderWorldTreeMoves.castFor(0, p.level(), t, p));
                    look(server, o, -46, 34, 24, 0, 26, 54);
                });
                ctx.waitTicks(28);
                ctx.takeScreenshot("lightborn_tree_quake");
                // Stand on the outer edge of the side wood bridge (y 36.0) in survival to verify solid footing.
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    p.setGameMode(GameType.SURVIVAL);
                    p.level()
                            .getEntitiesOfClass(
                                    ElderWorldTree.class,
                                    p.getBoundingBox().inflate(160),
                                    t -> t.entityTags().contains("lightborn_visual_tree"))
                            .forEach(t -> {
                                t.setNoAi(true);
                                t.setYRot(180f);
                                t.setYHeadRot(180f);
                                t.yBodyRot = 180f;
                                p.teleportTo(
                                        p.level(),
                                        t.getX() + 17,
                                        t.getY() + 36.2,
                                        t.getZ() + 7,
                                        Set.of(),
                                        90f,
                                        24f,
                                        false);
                            });
                });
                ctx.waitTicks(25);
                ctx.takeScreenshot("lightborn_tree_on_bridge");
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    p.setGameMode(GameType.CREATIVE);
                    p.level()
                            .getEntitiesOfClass(
                                    ElderWorldTree.class,
                                    p.getBoundingBox().inflate(180),
                                    t -> t.entityTags().contains("lightborn_visual_tree"))
                            .forEach(net.minecraft.world.entity.Entity::discard);
                });
            }

            // Cosmic tier sky-looming titan (2026-12-14): The Eclipse Leviathan (400-block sky serpent & shattered
            // Black Sun).
            if (scene("eclipse_leviathan")) {
                fresh(ctx, sp, 6000, false);
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    var o = BlockPos.containing(field);
                    p.getAbilities().invulnerable = true;
                    p.onUpdateAbilities();
                    var e = Bosses.spawnNamed(p.level(), o.offset(0, 0, 68), "eclipse_leviathan");
                    if (e == null) return;
                    e.addTag("lightborn_visual_eclipse");
                    e.setYRot(180f);
                    e.setYHeadRot(180f);
                    e.yBodyRot = 180f;
                    look(server, o, 0, 14, 10, 0, 66, 68);
                });
                ctx.waitTicks(30);
                ctx.takeScreenshot("lightborn_eclipse_whole");
                sp.getServer().runCommand("time set 18000");
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    var o = BlockPos.containing(field);
                    p.level()
                            .getEntitiesOfClass(
                                    EclipseLeviathan.class,
                                    p.getBoundingBox().inflate(160),
                                    e -> e.entityTags().contains("lightborn_visual_eclipse"))
                            .forEach(e -> e.setHealth(e.getMaxHealth() * .35f));
                    look(server, o, 0, 14, 10, 0, 66, 68);
                });
                ctx.waitTicks(20);
                ctx.takeScreenshot("lightborn_eclipse_night_cracked");
                sp.getServer().runCommand("time set 6000");
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    var o = BlockPos.containing(field);
                    p.teleportTo(p.level(), o.getX() + .5, o.getY(), o.getZ() + 26.5, Set.of(), 0f, 0f, false);
                    p.level()
                            .getEntitiesOfClass(
                                    EclipseLeviathan.class,
                                    p.getBoundingBox().inflate(160),
                                    e -> e.entityTags().contains("lightborn_visual_eclipse"))
                            .forEach(e -> EclipseLeviathanMoves.castFor(0, p.level(), e, p));
                    look(server, o, -42, 26, 26, 0, 18, 52);
                });
                ctx.waitTicks(28);
                ctx.takeScreenshot("lightborn_eclipse_judgement");
                // Side-by-side Cosmic scale check within the 5-chunk test render distance.
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    var o = BlockPos.containing(field);
                    var t = Bosses.spawnNamed(p.level(), o.offset(44, 0, 68), "elder_world_tree");
                    if (t != null) {
                        t.addTag("lightborn_visual_eclipse");
                        t.setNoAi(true);
                        t.setYRot(180f);
                        t.setYHeadRot(180f);
                        t.yBodyRot = 180f;
                    }
                    look(server, o, 22, 16, 10, 22, 72, 68);
                });
                ctx.waitTicks(25);
                ctx.takeScreenshot("lightborn_cosmic_scale");
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    p.level()
                            .getEntitiesOfClass(
                                    net.minecraft.world.entity.Mob.class,
                                    p.getBoundingBox().inflate(220),
                                    e -> e.entityTags().contains("lightborn_visual_eclipse"))
                            .forEach(net.minecraft.world.entity.Entity::discard);
                });
            }

            if (scene("expansion")) {
                fresh(ctx, sp, 12900, true);
                ctx.runOnClient(mc -> mc.gui.toastManager().clear());
                // 1 & 2: Singularity (build + supernova) — cast from CREATIVE (not SPECTATOR, which rejects casts).
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    var o = BlockPos.containing(field);
                    p.setGameMode(GameType.CREATIVE);
                    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.CREATIVE_STAFF));
                    p.teleportTo(p.level(), o.getX() + 0.5, o.getY() + 0.5, o.getZ() + 0.5, Set.of(), 0f, 8f, false);
                    Progression.setMana(p, (float) Progression.maxMana(p));
                    var tome = new ItemStack(ModItems.TOMES.get(Spell.EVENT_HORIZON));
                    p.getCooldowns().removeCooldown(p.getCooldowns().getCooldownGroup(tome));
                    Spells.cast(p, tome);
                });
                ctx.getInput().lookAt(0f, -6f);
                ctx.waitTicks(22);
                ctx.takeScreenshot("lightborn_exp_singularity_build");
                ctx.waitTicks(16);
                ctx.takeScreenshot("lightborn_exp_singularity_nova");
                // 3 & 4: Skybreaker (overhead forge + slam crater)
                sp.getServer().runOnServer(server -> {
                    lightborn.SpellSchools.clear();
                    var p = player(server);
                    var o = BlockPos.containing(field);
                    p.setGameMode(GameType.CREATIVE);
                    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.CREATIVE_STAFF));
                    p.teleportTo(p.level(), o.getX() + 0.5, o.getY() + 0.5, o.getZ() + 0.5, Set.of(), 0f, 8f, false);
                    Progression.setMana(p, (float) Progression.maxMana(p));
                    var tome = new ItemStack(ModItems.TOMES.get(Spell.SKY_ANVIL));
                    p.getCooldowns().removeCooldown(p.getCooldowns().getCooldownGroup(tome));
                    Spells.cast(p, tome);
                });
                ctx.waitTicks(2);
                ctx.getInput().lookAt(0f, -26f);
                ctx.waitTicks(12);
                ctx.takeScreenshot("lightborn_exp_skybreaker_forge");
                ctx.getInput().lookAt(0f, -4f);
                ctx.waitTicks(13);
                ctx.takeScreenshot("lightborn_exp_skybreaker_slam");
                // 5: New Regular Bosses (Cinder Mantis + Stained Seraph) in daylight after spawn clouds fade.
                sp.getServer().runCommand("time set 6000");
                sp.getServer().runCommand("effect clear @a night_vision");
                sp.getServer().runOnServer(server -> {
                    lightborn.SpellSchools.clear();
                    var p = player(server);
                    var o = BlockPos.containing(field);
                    var m = Bosses.spawnNamed(p.level(), o.offset(-5, 0, 16), "cinder_mantis");
                    var s = Bosses.spawnNamed(p.level(), o.offset(5, 0, 16), "stained_seraph");
                    for (var b : List.of(m, s)) {
                        if (b == null) continue;
                        b.addTag("lightborn_visual_exp");
                        b.setNoAi(true);
                        b.setYRot(180f);
                        b.setYHeadRot(180f);
                        b.yBodyRot = 180f;
                    }
                    look(server, o, 0, 3.5, 2, 0, 3.5, 16);
                });
                ctx.waitTicks(42);
                ctx.takeScreenshot("lightborn_exp_roamers");
                // 6: The Forge Colossus in daylight
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    var o = BlockPos.containing(field);
                    p.level()
                            .getEntitiesOfClass(
                                    net.minecraft.world.entity.Mob.class,
                                    p.getBoundingBox().inflate(220),
                                    e -> e.entityTags().contains("lightborn_visual_exp"))
                            .forEach(net.minecraft.world.entity.Entity::discard);
                    var f = Bosses.spawnNamed(p.level(), o.offset(0, 0, 62), "forge_colossus");
                    if (f != null) {
                        f.addTag("lightborn_visual_exp");
                        f.setNoAi(true);
                        f.setYRot(148f);
                        f.setYHeadRot(148f);
                        f.yBodyRot = 148f;
                    }
                    look(server, o, 0, 18, -6, 0, 26, 62);
                });
                ctx.waitTicks(35);
                ctx.takeScreenshot("lightborn_exp_forge_colossus");
                // 7: The Coral Nautilus in daylight
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    var o = BlockPos.containing(field);
                    p.level()
                            .getEntitiesOfClass(
                                    net.minecraft.world.entity.Mob.class,
                                    p.getBoundingBox().inflate(220),
                                    e -> e.entityTags().contains("lightborn_visual_exp"))
                            .forEach(net.minecraft.world.entity.Entity::discard);
                    var n = Bosses.spawnNamed(p.level(), o.offset(0, 0, 60), "coral_nautilus");
                    if (n != null) {
                        n.addTag("lightborn_visual_exp");
                        n.setNoAi(true);
                        n.setYRot(140f);
                        n.setYHeadRot(140f);
                        n.yBodyRot = 140f;
                    }
                    look(server, o, 0, 14, -2, 0, 22, 60);
                });
                ctx.waitTicks(35);
                ctx.takeScreenshot("lightborn_exp_coral_nautilus");
                // 8: The Astral Sentinel (Cosmic, physical ~132 blocks) in daylight
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    var o = BlockPos.containing(field);
                    p.level()
                            .getEntitiesOfClass(
                                    net.minecraft.world.entity.Mob.class,
                                    p.getBoundingBox().inflate(220),
                                    e -> e.entityTags().contains("lightborn_visual_exp"))
                            .forEach(net.minecraft.world.entity.Entity::discard);
                    var a = Bosses.spawnNamed(p.level(), o.offset(0, 0, 72), "astral_sentinel");
                    if (a != null) {
                        a.addTag("lightborn_visual_exp");
                        a.setNoAi(true);
                        a.setYRot(175f);
                        a.setYHeadRot(175f);
                        a.yBodyRot = 175f;
                    }
                    look(server, o, 0, 22, -6, 0, 58, 72);
                });
                ctx.waitTicks(35);
                ctx.takeScreenshot("lightborn_exp_astral_sentinel");
                // 9: The Astral Choir (Cosmic, sky-looming ~420 blocks + Crystal Nave) at starry night with NV
                sp.getServer().runCommand("time set 18000");
                sp.getServer().runCommand("effect give @a night_vision infinite 0 true");
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    var o = BlockPos.containing(field);
                    p.level()
                            .getEntitiesOfClass(
                                    net.minecraft.world.entity.Mob.class,
                                    p.getBoundingBox().inflate(220),
                                    e -> e.entityTags().contains("lightborn_visual_exp"))
                            .forEach(net.minecraft.world.entity.Entity::discard);
                    var c = Bosses.spawnNamed(p.level(), o.offset(0, 0, 68), "astral_choir");
                    if (c != null) {
                        c.addTag("lightborn_visual_exp");
                        c.setNoAi(true);
                        c.setYRot(180f);
                        c.setYHeadRot(180f);
                        c.yBodyRot = 180f;
                    }
                    look(server, o, 0, 16, 10, 0, 72, 68);
                });
                ctx.waitTicks(35);
                ctx.takeScreenshot("lightborn_exp_astral_choir");
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    p.level()
                            .getEntitiesOfClass(
                                    net.minecraft.world.entity.Mob.class,
                                    p.getBoundingBox().inflate(240),
                                    e -> e.entityTags().contains("lightborn_visual_exp"))
                            .forEach(net.minecraft.world.entity.Entity::discard);
                });
            }

            // The mythology update (2026-12-22): MythScenes.
            if (scene("myth_enemies")) MythScenes.enemies(ctx, sp);
            if (scene("myth_bosses")) MythScenes.bosses(ctx, sp);
            if (scene("myth_world")) MythScenes.world(ctx, sp);
            if (scene("myth_cosmic")) MythScenes.cosmic(ctx, sp);
            if (scene("myth_spells")) MythScenes.spells(ctx, sp);
            if (scene("reworks")) MythScenes.reworks(ctx, sp);

            if (scene("serpent")) {
                fresh(ctx, sp, 6000, false);
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    var boss =
                            Bosses.spawnNamed(p.level(), BlockPos.containing(field.add(11, 0, -2)), "canopy_serpent");
                    if (boss == null) return;
                    boss.addTag("lightborn_visual_serpent");
                    boss.setYRot(0f);
                    boss.setYHeadRot(0f);
                    boss.yBodyRot = 0f;
                    boss.getNavigation().stop();
                });
                ctx.getInput().lookAt(-112f, -4f);
                ctx.waitTicks(20);
                ctx.takeScreenshot("lightborn_serpent_still");
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    p.level()
                            .getEntitiesOfClass(
                                    Mob.class,
                                    p.getBoundingBox().inflate(40),
                                    mob -> mob.entityTags().contains("lightborn_visual_serpent"))
                            .forEach(mob -> mob.setTarget(p));
                });
                ctx.waitTicks(25);
                ctx.takeScreenshot("lightborn_serpent_moving_a");
                ctx.waitTicks(20);
                ctx.takeScreenshot("lightborn_serpent_moving_b");
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    p.level()
                            .getEntitiesOfClass(
                                    Mob.class,
                                    p.getBoundingBox().inflate(40),
                                    mob -> mob.entityTags().contains("lightborn_visual_serpent"))
                            .forEach(Mob::discard);
                });
            }

            if (scene("roaming_bosses")) {
                for (String kind : List.of("brambleback", "gorath", "maelis")) {
                    fresh(ctx, sp, 6000, false);
                    boolean spawned = sp.getServer().computeOnServer(server -> {
                        var p = player(server);
                        var boss = Bosses.spawnNamed(p.level(), BlockPos.containing(field.add(12, 0, 0)), kind);
                        if (boss == null) return false;
                        boss.addTag("lightborn_visual_roamer");
                        boss.setNoAi(true);
                        boss.setYRot(90f);
                        boss.setYHeadRot(90f);
                        boss.setTarget(p);
                        return true;
                    });
                    Soft.require(spawned, "Could not spawn roaming boss " + kind);
                    ctx.getInput().lookAt(-90f, kind.equals("gorath") ? -10f : 0f);
                    ctx.waitTicks(25);
                    ctx.runOnClient(mc -> {
                        mc.gui.hud.getChat().clearMessages(false);
                        mc.gui.toastManager().clear();
                    });
                    ctx.takeScreenshot("lightborn_roaming_" + kind);
                    ctx.waitTicks(62);
                    ctx.takeScreenshot("lightborn_roaming_" + kind + "_ability");
                    sp.getServer().runOnServer(server -> {
                        var p = player(server);
                        p.level()
                                .getEntitiesOfClass(
                                        Mob.class,
                                        p.getBoundingBox().inflate(35),
                                        mob -> mob.entityTags().contains("lightborn_visual_roamer"))
                                .forEach(Mob::discard);
                    });
                }
            }

            if (scene("boss")) {
                fresh(ctx, sp, 6000, true);
                sp.getServer().runOnServer(server -> {
                    ServerPlayer p = player(server);
                    Mob boss = Bosses.spawn(
                            p.level(),
                            BlockPos.containing(p.getX() + 9, p.getY(), p.getZ() + 2),
                            p.level().getRandom());
                    boss.setNoAi(true);
                    boss.addTag("lightborn_lineup");
                });
                ctx.waitTicks(30);
                ctx.getInput().lookAt(-78f, 0f);
                ctx.waitTicks(5);
                ctx.takeScreenshot("lightborn_boss");
            }

            if (scene("encounter")) {
                // Out in the wild, a mutant: its first-sight introduction. The mutant is a companion mod's.
                if (!FabricLoader.getInstance().isModLoaded("mutantmonsters")) {
                    Soft.LOG.info("LIGHTBORN CLIENT SHOT encounter skipped: no Mutant Monsters in this run (-Lean)");
                } else {
                    fresh(ctx, sp, 6000, true);
                    sp.getServer().runCommand("kill @e[type=!player]");
                    sp.getServer().runOnServer(server -> {
                        ServerPlayer p = player(server);
                        p.teleportTo(p.level(), p.getX() + 900, p.getY(), p.getZ(), Set.of(), -90f, 0f, false);
                    });
                    ctx.waitTicks(45);
                    sp.getServer().runOnServer(server -> {
                        ServerPlayer p = player(server);
                        Mob mutant = (Mob) BuiltInRegistries.ENTITY_TYPE
                                .getValue(Identifier.parse("mutantmonsters:mutant_zombie"))
                                .create(p.level(), EntitySpawnReason.COMMAND);
                        mutant.snapTo(p.getX() + 11, p.getY(), p.getZ() + 1, 90f, 0f);
                        mutant.setNoAi(true);
                        mutant.addTag("lightborn_lineup");
                        p.level().addFreshEntity(mutant);
                    });
                    ctx.getInput().lookAt(-90f, -8f);
                    ctx.waitTicks(30);
                    ctx.takeScreenshot("lightborn_encounter");
                }
            }

            if (scene("spellstone")) {
                // The Spellstone (owner, 2026-11-18): five tomes in the off hand, cast by right-click, R, Q, C and V.
                fresh(ctx, sp, 6000, false);
                sp.getServer().runOnServer(server -> {
                    ServerPlayer p = player(server);
                    var stone = new ItemStack(lightborn.Spellstone.ITEM);
                    stone.set(
                            DataComponents.CONTAINER,
                            net.minecraft.world.item.component.ItemContainerContents.fromItems(List.of(
                                    new ItemStack(ModItems.TOMES.get(Spell.FIREBALL)),
                                    new ItemStack(ModItems.TOMES.get(Spell.FROST_NOVA)),
                                    new ItemStack(ModItems.TOMES.get(Spell.ARCANE_BOLT)),
                                    new ItemStack(ModItems.TOMES.get(Spell.TAUNT)),
                                    new ItemStack(ModItems.TOMES.get(Spell.OWL_SIGHT)))));
                    p.setItemInHand(InteractionHand.OFF_HAND, stone);
                    p.getCooldowns()
                            .removeCooldown(p.getCooldowns()
                                    .getCooldownGroup(new ItemStack(ModItems.TOMES.get(Spell.ARCANE_BOLT))));
                    Progression.setMana(p, 50);
                });
                ctx.waitTicks(10);
                ctx.takeScreenshot("lightborn_spellstone_hud");
                // Q casts slot three (Arcane Bolt) and the staff stays in hand.
                float manaBeforeBolt = sp.getServer().computeOnServer(server -> Progression.mana(player(server)));
                ctx.getInput().pressKey(options -> options.keyDrop);
                ctx.waitTicks(5);
                boolean cast = sp.getServer().computeOnServer(server -> {
                    ServerPlayer p = player(server);
                    return p.getMainHandItem().getItem() instanceof lightborn.StaffItem
                            && (p.getCooldowns().isOnCooldown(new ItemStack(ModItems.TOMES.get(Spell.ARCANE_BOLT)))
                                    || Progression.mana(p) < manaBeforeBolt - 1);
                });
                Soft.require(cast, "Q with a staff and Spellstone casts slot three and keeps the staff");
                sp.getServer().runOnServer(server -> Progression.setMana(player(server), 100));
                ctx.getInput().pressKey(InputConstants.KEY_C);
                ctx.waitTicks(5);
                Soft.require(
                        sp.getServer()
                                .computeOnServer(server -> player(server)
                                        .getCooldowns()
                                        .isOnCooldown(new ItemStack(ModItems.TOMES.get(Spell.TAUNT)))),
                        "C did not cast Spellstone slot four");
                ctx.getInput().pressKey(InputConstants.KEY_V);
                ctx.waitTicks(5);
                Soft.require(
                        sp.getServer()
                                .computeOnServer(server -> player(server)
                                        .getCooldowns()
                                        .isOnCooldown(new ItemStack(ModItems.TOMES.get(Spell.OWL_SIGHT)))),
                        "V did not cast Spellstone slot five");
                // Used from the main hand, it opens on its slots.
                sp.getServer().runOnServer(server -> {
                    ServerPlayer p = player(server);
                    var stone = p.getOffhandItem().copy();
                    p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                    p.getInventory().setItem(1, stone);
                    p.getInventory().setSelectedSlot(1);
                    stone.getItem().use(p.level(), p, InteractionHand.MAIN_HAND);
                });
                ctx.waitTicks(10);
                ctx.takeScreenshot("lightborn_spellstone_slots");
                // Closed the way Escape closes it, so the server leaves the stone's menu too.
                ctx.runOnClient(mc -> mc.player.closeContainer());
                ctx.waitTicks(5);

                // In the inventory it is a bag: carry a tome over it, scroll to the C slot, click it in, right-click
                // it back out. Every step goes through the real mouse, as a player's would.
                sp.getServer().runOnServer(server -> {
                    ServerPlayer p = player(server);
                    var stone = new ItemStack(lightborn.Spellstone.ITEM);
                    lightborn.Spellstone.store(
                            stone,
                            List.of(
                                    new ItemStack(ModItems.TOMES.get(Spell.FIREBALL)),
                                    new ItemStack(ModItems.TOMES.get(Spell.FROST_NOVA)),
                                    ItemStack.EMPTY,
                                    ItemStack.EMPTY));
                    p.getInventory().setItem(10, stone);
                    p.getInventory().setItem(11, new ItemStack(ModItems.TOMES.get(Spell.ARCANE_BOLT)));
                });
                ctx.getInput().pressKey(InputConstants.KEY_E);
                ctx.waitTicks(10);
                java.util.function.IntFunction<double[]> at = menuSlot -> ctx.computeOnClient(mc -> {
                    var slot = mc.player.inventoryMenu.getSlot(menuSlot);
                    int left = (mc.getWindow().getGuiScaledWidth() - 176) / 2,
                            top = (mc.getWindow().getGuiScaledHeight() - 166) / 2;
                    return new double[] {
                        (left + slot.x + 8) * mc.getWindow().getGuiScale(),
                        (top + slot.y + 8) * mc.getWindow().getGuiScale()
                    };
                });
                double[] tomeAt = at.apply(11), stoneAt = at.apply(10);
                ctx.getInput().setCursorPos(tomeAt[0], tomeAt[1]);
                ctx.waitTicks(3);
                ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
                ctx.waitTicks(3);
                ctx.getInput().setCursorPos(stoneAt[0], stoneAt[1]);
                ctx.waitTicks(3);
                for (int i = 0; i < 6; i++) {
                    if (ctx.computeOnClient(
                                    mc -> lightborn.Spellstone.picked(mc.player, mc.player.inventoryMenu.getSlot(10)))
                            == 3) break;
                    ctx.getInput().scroll(-1);
                    ctx.waitTicks(2);
                }
                ctx.waitTicks(5);
                ctx.takeScreenshot("lightborn_spellstone_bag");
                ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
                ctx.waitTicks(5);
                boolean in = sp.getServer().computeOnServer(server -> {
                    ServerPlayer p = player(server);
                    var slots = lightborn.Spellstone.tomes(p.getInventory().getItem(10));
                    return p.containerMenu.getCarried().isEmpty()
                            && lightborn.TomeItem.spellOf(slots.get(3)) == Spell.ARCANE_BOLT
                            && slots.get(2).isEmpty();
                });
                Soft.require(in, "a tome clicked onto the Spellstone lands in the slot picked by scrolling (C)");
                ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
                ctx.waitTicks(5);
                boolean out = sp.getServer().computeOnServer(server -> {
                    ServerPlayer p = player(server);
                    return lightborn.TomeItem.spellOf(p.containerMenu.getCarried()) == Spell.ARCANE_BOLT
                            && lightborn.Spellstone.tomes(p.getInventory().getItem(10))
                                    .get(3)
                                    .isEmpty();
                });
                Soft.require(out, "right-clicking the Spellstone takes the picked slot's tome out");
                ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
                ctx.waitTicks(5);
                ctx.takeScreenshot("lightborn_spellstone_full");
                ctx.getInput().setCursorPos(1, 1);
                ctx.getInput().pressKey(InputConstants.KEY_E);
                ctx.waitTicks(5);
            }

            if (scene("spellstone_totem")) {
                fresh(ctx, sp, 6000, false);
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    p.setGameMode(GameType.SURVIVAL);
                    var stone = new ItemStack(lightborn.Spellstone.ITEM);
                    var illusion = new ItemStack(
                            BuiltInRegistries.ITEM.getValue(Identifier.parse("friendsandfoes:totem_of_illusion")));
                    lightborn.Spellstone.store(
                            stone,
                            List.of(
                                    new ItemStack(ModItems.TOMES.get(Spell.ARCANE_BOLT)),
                                    ItemStack.EMPTY,
                                    ItemStack.EMPTY,
                                    ItemStack.EMPTY,
                                    illusion));
                    p.setItemInHand(InteractionHand.MAIN_HAND, stone);
                    p.getInventory().setItem(10, new ItemStack(Items.TOTEM_OF_UNDYING));
                    stone.getItem().use(p.level(), p, InteractionHand.MAIN_HAND);
                });
                ctx.waitTicks(10);
                java.util.function.IntFunction<double[]> point = index -> ctx.computeOnClient(mc -> {
                    var slot = mc.player.containerMenu.getSlot(index);
                    int left = (mc.getWindow().getGuiScaledWidth() - 176) / 2;
                    int top = (mc.getWindow().getGuiScaledHeight() - 133) / 2;
                    return new double[] {left + slot.x + 8, top + slot.y + 8};
                });
                clickGui(ctx, point.apply(lightborn.Spellstone.SLOTS + 1));
                ctx.waitTicks(3);
                clickGui(ctx, point.apply(2));
                ctx.waitTicks(6);
                Soft.require(
                        sp.getServer()
                                .computeOnServer(server -> lightborn.Spellstone.tomes(
                                                player(server).getMainHandItem())
                                        .get(2)
                                        .is(Items.TOTEM_OF_UNDYING)),
                        "The Totem of Undying could not be put in the third spell slot");
                ctx.getInput().setCursorPos(1, 1);
                ctx.takeScreenshot("lightborn_spellstone_totem");
                ctx.runOnClient(mc -> mc.player.closeContainer());
                ctx.waitTicks(4);
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    var stone = p.getMainHandItem();
                    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.STARTER_STAFF));
                    p.setItemInHand(InteractionHand.OFF_HAND, stone);
                    p.removeAllEffects();
                    p.setAbsorptionAmount(0);
                    p.damageCooldownTime = 0;
                    p.setHealth(p.getMaxHealth());
                    p.hurtServer(p.level(), p.damageSources().generic(), 80);
                });
                ctx.waitTicks(4);
                Soft.require(
                        sp.getServer().computeOnServer(server -> {
                            var p = player(server);
                            var slots = lightborn.Spellstone.tomes(p.getOffhandItem());
                            return p.isAlive()
                                    && slots.get(2).isEmpty()
                                    && lightborn.TomeItem.spellOf(slots.getFirst()) == Spell.ARCANE_BOLT;
                        }),
                        "A lethal hit did not consume the totem from its spell slot and save the player");
                if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("friendsandfoes")) {
                    sp.getServer().runOnServer(server -> {
                        var p = player(server);
                        p.removeAllEffects();
                        p.setAbsorptionAmount(0);
                        p.damageCooldownTime = 0;
                        p.setHealth(7);
                        var zombie = EntityTypes.ZOMBIE.create(p.level(), EntitySpawnReason.COMMAND);
                        zombie.setPos(p.position().add(2, 0, 0));
                        p.hurtServer(p.level(), p.damageSources().mobAttack(zombie), 1);
                        zombie.discard();
                    });
                    ctx.waitTicks(4);
                    Soft.require(
                            sp.getServer().computeOnServer(server -> {
                                var p = player(server);
                                var slots = lightborn.Spellstone.tomes(p.getOffhandItem());
                                return p.isAlive()
                                        && slots.get(4).isEmpty()
                                        && lightborn.TomeItem.spellOf(slots.getFirst()) == Spell.ARCANE_BOLT;
                            }),
                            "A low-health hit did not trigger the stored Totem of Illusion");
                    Soft.require(
                            sp.getServer().computeOnServer(server -> {
                                var p = player(server);
                                var stone = p.getOffhandItem();
                                var freezing = new ItemStack(BuiltInRegistries.ITEM.getValue(
                                        Identifier.parse("friendsandfoes:totem_of_freezing")));
                                var slots = lightborn.Spellstone.tomes(stone);
                                slots.set(3, freezing);
                                lightborn.Spellstone.store(stone, slots);
                                p.removeAllEffects();
                                p.setAbsorptionAmount(0);
                                p.damageCooldownTime = 0;
                                p.setHealth(7);
                                var zombie = EntityTypes.ZOMBIE.create(p.level(), EntitySpawnReason.COMMAND);
                                zombie.setPos(p.position().add(2, 0, 0));
                                p.level().addFreshEntity(zombie);
                                p.hurtServer(p.level(), p.damageSources().mobAttack(zombie), 1);
                                boolean frosted = zombie.getTicksFrozen() > 0;
                                zombie.discard();
                                return lightborn.Spellstone.isTotem(freezing)
                                        && frosted
                                        && lightborn.Spellstone.tomes(stone)
                                                .get(3)
                                                .isEmpty();
                            }),
                            "A stored Totem of Freezing did not apply its native freeze and consume its spell slot");
                }
            }

            if (scene("ice_crystal")) {
                fresh(ctx, sp, 6000, false);
                ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
                ctx.waitTicks(10);
                float normal =
                        ctx.computeOnClient(mc -> mc.gameRenderer.mainCamera().getFov());
                castGreater(sp, Spell.CRYSTAL_SHELL);
                ctx.waitTicks(16);
                float widened =
                        ctx.computeOnClient(mc -> mc.gameRenderer.mainCamera().getFov());
                Soft.require(widened > normal + 3, "Ice Crystal did not zoom out: " + normal + " -> " + widened);
                ctx.takeScreenshot("lightborn_ice_crystal_wide_view");
            }

            if (scene("spirit_walk")) {
                fresh(ctx, sp, 18000, false);
                castGreater(sp, Spell.SPIRIT_WALK);
                ctx.waitTicks(10);
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    p.teleportTo(p.level(), p.getX(), p.getY() + 3, p.getZ(), Set.of(), -90, 8, false);
                });
                ctx.waitTicks(5);
                float before =
                        ctx.computeOnClient(mc -> mc.gameRenderer.mainCamera().getFov());
                ctx.getInput().holdMouse(InputConstants.MOUSE_BUTTON_RIGHT);
                ctx.waitTicks(6);
                Soft.require(
                        ctx.computeOnClient(mc -> mc.gameRenderer.mainCamera().getFov()) < before * .4f,
                        "Spirit Walk did not change camera magnification");
                Soft.require(
                        ctx.computeOnClient(mc -> mc.player.isSpectator() && mc.player.isScoping()),
                        "Spirit Walk did not scope when held");
                ctx.takeScreenshot("lightborn_spirit_walk_spyglass");
                ctx.getInput().releaseMouse(InputConstants.MOUSE_BUTTON_RIGHT);
                ctx.getInput().pressKey(InputConstants.KEY_Q);
                ctx.waitTicks(8);
                Soft.require(
                        sp.getServer().computeOnServer(server -> !player(server).isSpectator()),
                        "Q did not return the spirit");
            }

            if (scene("nest")) {
                // A full-grown Dark Nest by day (owner, 2026-11-18): its crystal taller than a person, a young one
                // beside it, a pond turned to goo, bare stone blackened, grass withered round them.
                fresh(ctx, sp, 6000, false);
                BlockPos[] cores = sp.getServer().computeOnServer(server -> {
                    ServerPlayer p = player(server);
                    ServerLevel level = p.level();
                    var ground = p.blockPosition();
                    var big = ground.offset(9, 0, -2);
                    var small = ground.offset(9, 0, 5);
                    for (var pos : BlockPos.betweenClosed(big.offset(-3, -1, 3), big.offset(-1, -1, 5)))
                        level.setBlockAndUpdate(pos, Blocks.WATER.defaultBlockState());
                    for (var pos : BlockPos.betweenClosed(big.offset(2, -1, -5), big.offset(5, -1, -2)))
                        level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
                    for (var pos : BlockPos.betweenClosed(ground.offset(3, 0, -8), ground.offset(16, 0, 9)))
                        if (level.getBlockState(pos).isAir()
                                && level.getFluidState(pos.below()).isEmpty()
                                && (pos.getX() + pos.getZ()) % 3 == 0)
                            level.setBlockAndUpdate(
                                    pos, (pos.getX() % 5 == 0 ? Blocks.POPPY : Blocks.SHORT_GRASS).defaultBlockState());
                    level.setBlockAndUpdate(
                            big, lightborn.DarkNests.NEST.defaultBlockState().setValue(lightborn.DarkNests.STAGE, 4));
                    level.setBlockAndUpdate(small, lightborn.DarkNests.NEST.defaultBlockState());
                    lightborn.DarkLand.spread(level, big, 4);
                    lightborn.DarkNests.crystal(level, big, 4);
                    lightborn.DarkNests.crystal(level, small, 1);
                    return new BlockPos[] {big, small};
                });
                ctx.waitTicks(40);
                sp.getServer().runCommand("title @a clear");
                ctx.getInput().lookAt(cores[0].above());
                ctx.waitTicks(5);
                sp.getServer()
                        .runOnServer(server ->
                                player(server).setAttached(lightborn.DarkNests.SMOKE, List.of(cores[0], cores[1])));
                ctx.waitTicks(12);
                ctx.takeScreenshot("lightborn_nest");
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    p.setAttached(lightborn.DarkNests.SMOKE, List.of(cores[0], cores[1]));
                    p.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                            net.minecraft.world.effect.MobEffects.NIGHT_VISION, 1000, 0, false, false));
                });
                ctx.waitTicks(12);
                ctx.takeScreenshot("lightborn_nest_night_vision");
                Soft.require(
                        sp.getServer()
                                        .computeOnServer(
                                                server -> lightborn.DarkNests.crystals(server.overworld(), cores[0])
                                                        .size())
                                == 1,
                        "a nest core stands under exactly one crystal");
            }

            if (scene("nether_nest")) {
                // A grown Dark Fountain in the Nether (owner, 2026-11-20): sculk at its heart and deepslate round it
                // over the Nether's own floor, in a hall cut open so the camera sees it.
                fresh(ctx, sp, 6000, false);
                sp.getServer().runOnServer(server -> {
                    ServerPlayer p = player(server);
                    p.setGameMode(GameType.SPECTATOR);
                    p.teleportTo(
                            server.getLevel(net.minecraft.world.level.Level.NETHER),
                            .5,
                            72,
                            .5,
                            Set.of(),
                            -90f,
                            0f,
                            false);
                });
                ctx.waitTicks(100);
                BlockPos core = sp.getServer().computeOnServer(server -> {
                    ServerLevel level = server.getLevel(net.minecraft.world.level.Level.NETHER);
                    var o = new BlockPos(0, 70, 0);
                    // Flag 2: no neighbour updates, so the lava in the walls stays put.
                    for (var pos : BlockPos.betweenClosed(o.offset(-4, 0, -14), o.offset(30, 12, 14)))
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                    for (var pos : BlockPos.betweenClosed(o.offset(-4, -1, -14), o.offset(30, -1, 14)))
                        level.setBlock(
                                pos, lightborn.DarkLand.awayFloor(level, pos).defaultBlockState(), 2);
                    var big = o.offset(14, 0, -2);
                    var small = o.offset(12, 0, 7);
                    level.setBlockAndUpdate(
                            big, lightborn.DarkNests.NEST.defaultBlockState().setValue(lightborn.DarkNests.STAGE, 4));
                    level.setBlockAndUpdate(small, lightborn.DarkNests.NEST.defaultBlockState());
                    lightborn.DarkLand.spread(level, big, 4);
                    lightborn.DarkNests.crystal(level, big, 4);
                    lightborn.DarkNests.crystal(level, small, 1);
                    player(server)
                            .teleportTo(level, o.getX() + .5, o.getY() + 1, o.getZ() + .5, Set.of(), -90f, 10f, false);
                    return big;
                });
                ctx.waitTicks(60);
                sp.getServer().runCommand("title @a clear");
                ctx.getInput().lookAt(core.above());
                ctx.waitTicks(5);
                ctx.takeScreenshot("lightborn_nether_nest");
            }

            if (scene("dark")) {
                // The Dark (owner, 2026-11-20): a goo sea under the Dark's sky, then the view from inside the goo.
                fresh(ctx, sp, 6000, false);
                sp.getServer().runOnServer(server -> {
                    ServerPlayer p = player(server);
                    p.setGameMode(GameType.SPECTATOR);
                    p.teleportTo(
                            server.getLevel(net.minecraft.world.level.Level.NETHER),
                            .5,
                            60,
                            .5,
                            Set.of(),
                            -90f,
                            0f,
                            false);
                });
                ctx.waitTicks(200);
                int[] sea = sp.getServer().computeOnServer(server -> {
                    ServerLevel level = server.getLevel(net.minecraft.world.level.Level.NETHER);
                    for (int r = 0; r < 120; r += 4)
                        for (int a = 0; a < 16; a++) {
                            int x = (int) Math.round(Math.cos(a * Math.PI / 8) * r),
                                    z = (int) Math.round(Math.sin(a * Math.PI / 8) * r);
                            if (!level.hasChunkAt(new BlockPos(x, 31, z))
                                    || !level.getFluidState(new BlockPos(x, 31, z))
                                            .is(lightborn.DarkGoo.TAG)) continue;
                            boolean open = true;
                            for (int y = 32; y <= 46 && open; y++)
                                for (int dx = -14; dx <= 0 && open; dx += 2)
                                    open = level.getBlockState(new BlockPos(x + dx, y, z))
                                            .isAir();
                            if (open) return new int[] {x, z};
                        }
                    return new int[] {0, 0};
                });
                sp.getServer()
                        .runOnServer(server -> player(server)
                                .teleportTo(
                                        server.getLevel(net.minecraft.world.level.Level.NETHER),
                                        sea[0] - 12.5,
                                        40,
                                        sea[1] + .5,
                                        Set.of(),
                                        -90f,
                                        18f,
                                        false));
                ctx.waitTicks(80);
                sp.getServer().runCommand("title @a clear");
                ctx.takeScreenshot("lightborn_dark_sea");
                sp.getServer()
                        .runOnServer(server -> player(server)
                                .teleportTo(
                                        server.getLevel(net.minecraft.world.level.Level.NETHER),
                                        sea[0] + .5,
                                        28,
                                        sea[1] + .5,
                                        Set.of(),
                                        -90f,
                                        0f,
                                        false));
                ctx.waitTicks(20);
                ctx.takeScreenshot("lightborn_dark_goo_inside");
            }

            if (scene("hollow")) {
                // The Hollow (owner, 2026-11-21): the bleached main island under its starless sky, then its dark kinds.
                fresh(ctx, sp, 6000, false);
                int[] ground = sp.getServer().computeOnServer(server -> {
                    ServerLevel end = server.getLevel(net.minecraft.world.level.Level.END);
                    ServerPlayer p = player(server);
                    p.setGameMode(GameType.SPECTATOR);
                    p.teleportTo(end, 60.5, 90, 0.5, Set.of(), 90f, 20f, false);
                    end.getChunk(1, 1); // between the obsidian pillars, which stand 42 blocks out
                    int y = end.getHeight(
                            net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 20, 22);
                    return new int[] {y};
                });
                ctx.waitTicks(200);
                sp.getServer().runCommand("title @a clear");
                ctx.takeScreenshot("lightborn_hollow_island");
                sp.getServer().runOnServer(server -> {
                    ServerLevel end = server.getLevel(net.minecraft.world.level.Level.END);
                    for (var e : List.of(
                            EntityTypes.ENDERMAN.create(end, EntitySpawnReason.COMMAND),
                            EntityTypes.SHULKER.create(end, EntitySpawnReason.COMMAND),
                            EntityTypes.ENDERMITE.create(end, EntitySpawnReason.COMMAND))) {
                        int i = e.getType() == EntityTypes.ENDERMAN ? 0 : e.getType() == EntityTypes.SHULKER ? 1 : 2;
                        e.setPos(18.5, ground[0], 20.5 + i * 1.6);
                        e.setNoAi(true);
                        e.setYRot(-90f);
                        e.setYHeadRot(-90f);
                        end.addFreshEntity(e);
                    }
                    var dragon = EntityTypes.ENDER_DRAGON.create(end, EntitySpawnReason.COMMAND);
                    dragon.setPos(2.5, ground[0] + 10, 30.5);
                    dragon.setNoAi(true);
                    end.addFreshEntity(dragon);
                    player(server).teleportTo(end, 25.5, ground[0] + 2.2, 22.5, Set.of(), 90f, 8f, false);
                });
                ctx.waitTicks(60);
                ctx.takeScreenshot("lightborn_hollow_kinds");
            }

            if (scene("hollow_hazards")) {
                fresh(ctx, sp, 6000, false);
                var shelf = new BlockPos(92, 175, 92);
                sp.getServer().runOnServer(server -> {
                    var end = server.getLevel(net.minecraft.world.level.Level.END);
                    var p = player(server);
                    p.setGameMode(GameType.SPECTATOR);
                    p.teleportTo(end, 92.5, 176, 92.5, Set.of(), -90f, 0f, false);
                    for (var cell : BlockPos.betweenClosed(shelf.offset(-15, 0, -15), shelf.offset(15, 0, 15)))
                        end.setBlockAndUpdate(cell, Blocks.END_STONE.defaultBlockState());
                });
                ctx.waitTicks(120);
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    p.setGameMode(GameType.SURVIVAL);
                    var darkman = EntityTypes.ENDERMAN.create(p.level(), EntitySpawnReason.COMMAND);
                    darkman.setPos(p.position().add(6, 0, 0));
                    darkman.addTag("visual_ambusher");
                    p.level().addFreshEntity(darkman);
                    darkman.setTarget(p);
                });
                boolean marker = false;
                for (int i = 0; i < 30 && !marker; i++) {
                    ctx.waitTicks(1);
                    marker = ctx.computeOnClient(mc -> spellDisplayCount(mc, "darkman_afterimage")) > 0;
                }
                Soft.require(marker, "The Hollow ambush did not show its afterimage");
                ctx.getInput().lookAt(90f, 0f);
                ctx.waitTicks(3);
                ctx.runOnClient(mc -> {
                    mc.gui.hud.getChat().clearMessages(false);
                    mc.gui.toastManager().clear();
                });
                ctx.takeScreenshot("lightborn_darkman_ambush");
                sp.getServer().runCommand("kill @e[tag=visual_ambusher]");

                ctx.getInput().lookAt(-90f, 0f);
                ctx.waitTicks(3);
                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
                    for (int i = 1; i <= 3; i++) {
                        var ore = shelf.offset(i, 1, 0);
                        p.level().setBlockAndUpdate(ore, lightborn.Hollow.SPARK_ORE.defaultBlockState());
                        p.gameMode.destroyBlock(ore);
                    }
                });
                ctx.waitTicks(82);
                Soft.require(
                        ctx.computeOnClient(mc -> !mc.level
                                .getEntitiesOfClass(
                                        lightborn.KeeperHound.class,
                                        mc.player.getBoundingBox().inflate(22))
                                .isEmpty()),
                        "Mining three sparks did not summon the Keeper's Hound");
                var houndAim = ctx.computeOnClient(mc -> {
                    var hounds = mc.level.getEntitiesOfClass(
                            lightborn.KeeperHound.class,
                            mc.player.getBoundingBox().inflate(22));
                    if (hounds.isEmpty()) return new float[] {90, 12};
                    var direction = hounds.getFirst().getEyePosition().subtract(mc.player.getEyePosition());
                    return new float[] {
                        (float) Math.toDegrees(Math.atan2(direction.z, direction.x)) - 90,
                        (float) -Math.toDegrees(Math.atan2(direction.y, direction.horizontalDistance()))
                    };
                });
                ctx.getInput().lookAt(houndAim[0], houndAim[1]);
                ctx.waitTicks(2);
                ctx.takeScreenshot("lightborn_keepers_hound");

                sp.getServer().runOnServer(server -> {
                    var p = player(server);
                    p.teleportTo(
                            p.level(),
                            shelf.getX() + 14.5,
                            shelf.getY() + 1,
                            shelf.getZ() + .5,
                            Set.of(),
                            -90f,
                            24f,
                            false);
                });
                ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
                ctx.waitTicks(7);
                for (int i = 0; i < 8; i++) {
                    ctx.runOnClient(mc -> {
                        mc.player.setShiftKeyDown(true);
                        lightborn.Hollow.pull(mc.player, 2260);
                    });
                    ctx.waitTicks(1);
                }
                ctx.takeScreenshot("lightborn_ash_tide");
            }

            if (scene("third_shelf")) {
                // The third shelf (owner, 2026-11-21): the ten new tomes on the hotbar, the beam, wisps and halo in
                // flight, falling stars, the wall and dome with Owl Sight's glow through the wall, the bridge over a
                // drop, sown ground, and the steed under its rider.
                fresh(ctx, sp, 6000, true);
                ctx.getInput().lookAt(-90f, 4f);
                ctx.waitTicks(4);
                sp.getServer().runOnServer(server -> {
                    ServerPlayer p = player(server);
                    var shelf = List.of(
                            Spell.SUNBEAM,
                            Spell.WISPS,
                            Spell.HALO_DISC,
                            Spell.STARFALL,
                            Spell.STONE_WALL,
                            Spell.SANCTUARY,
                            Spell.LIGHT_BRIDGE,
                            Spell.OWL_SIGHT);
                    for (int i = 0; i < shelf.size(); i++)
                        p.getInventory().setItem(i, new ItemStack(ModItems.TOMES.get(shelf.get(i))));
                    p.getInventory().setSelectedSlot(0);
                    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.TOMES.get(Spell.SUNBEAM)));
                    for (int i = 0; i < 3; i++) {
                        Mob h = EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
                        h.snapTo(p.getX() + 7 + i * 2, p.getY(), p.getZ() - 1.5 + i * 1.5, 90f, 0f);
                        h.setNoAi(true);
                        h.addTag("lightborn_lineup");
                        p.level().addFreshEntity(h);
                    }
                    p.setItemInHand(InteractionHand.MAIN_HAND, lightborn.LootRoller.starterStaff(p.getRandom()));
                });
                castGreater(sp, Spell.HALO_DISC);
                castGreater(sp, Spell.WISPS);
                ctx.waitTicks(5);
                castGreater(sp, Spell.SUNBEAM);
                ctx.waitTicks(1);
                ctx.takeScreenshot("lightborn_spell_beam_wisps_halo");
                ctx.waitTicks(60);

                // The Sunbeam alone, poured for a second: a solid beam of light from the book, not a smoke trail.
                for (int pulse = 0; pulse < 6; pulse++) {
                    ctx.getInput().lookAt(-90f + pulse * .6f, 3f);
                    castGreater(sp, Spell.SUNBEAM);
                    ctx.waitTicks(4);
                }
                ctx.takeScreenshot("lightborn_spell_sunbeam");
                ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
                for (int pulse = 0; pulse < 3; pulse++) {
                    castGreater(sp, Spell.SUNBEAM);
                    ctx.waitTicks(4);
                }
                ctx.takeScreenshot("lightborn_spell_sunbeam_outside");
                ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
                ctx.waitTicks(20);

                ctx.getInput().lookAt(-90f, 24f);
                ctx.waitTicks(3);
                castGreater(sp, Spell.STARFALL);
                ctx.waitTicks(26);
                ctx.takeScreenshot("lightborn_spell_starfall");
                ctx.waitTicks(60);

                ctx.getInput().lookAt(-90f, 12f);
                ctx.waitTicks(3);
                castGreater(sp, Spell.STONE_WALL);
                ctx.waitTicks(8);
                castGreater(sp, Spell.SANCTUARY);
                castGreater(sp, Spell.OWL_SIGHT);
                ctx.getInput().lookAt(-90f, 4f);
                ctx.waitTicks(16);
                ctx.takeScreenshot("lightborn_spell_wall_dome_owl");
                // The Ward seen from outside: walk 10 blocks back west and look at it.
                var wardAt =
                        sp.getServer().computeOnServer(server -> player(server).position());
                sp.getServer().runOnServer(server -> {
                    ServerPlayer p = player(server);
                    p.teleportTo(p.level(), wardAt.x - 11, wardAt.y, wardAt.z, Set.of(), -90f, 8f, false);
                });
                ctx.getInput().lookAt(-90f, 8f);
                ctx.waitTicks(10);
                ctx.takeScreenshot("lightborn_spell_ward");
                boolean warded = sp.getServer()
                        .computeOnServer(server -> !player(server)
                                .level()
                                .getEntitiesOfClass(
                                        lightborn.WardAura.class,
                                        new AABB(wardAt, wardAt).inflate(2),
                                        lightborn.WardAura::spell)
                                .isEmpty());
                Soft.require(warded, "the Ward spell raised no ward dome");
                sp.getServer().runOnServer(server -> {
                    ServerPlayer p = player(server);
                    p.teleportTo(p.level(), wardAt.x, wardAt.y, wardAt.z, Set.of(), -90f, 4f, false);
                });
                ctx.waitTicks(5);

                // On a pillar 6 blocks up, the bridge runs out over the drop.
                sp.getServer().runOnServer(server -> {
                    ServerPlayer p = player(server);
                    BlockPos top = p.blockPosition().above(6).relative(net.minecraft.core.Direction.WEST, 12);
                    p.level()
                            .setBlockAndUpdate(
                                    top.below(), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
                    p.teleportTo(top.getX() + .5, top.getY(), top.getZ() + .5);
                });
                ctx.getInput().lookAt(-90f, 0f);
                ctx.waitTicks(10);
                castGreater(sp, Spell.LIGHT_BRIDGE);
                ctx.getInput().lookAt(-90f, 32f);
                ctx.waitTicks(16);
                ctx.takeScreenshot("lightborn_spell_light_bridge");

                ctx.getInput().lookAt(-90f, 10f);
                castGreater(sp, Spell.SPIRIT_STEED);
                ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
                ctx.waitTicks(20);
                boolean riding = sp.getServer()
                        .computeOnServer(server -> player(server).getVehicle() instanceof lightborn.SpiritSteed);
                Soft.require(riding, "the caster rides the Light Steed");
                ctx.takeScreenshot("lightborn_spell_spirit_steed");
                ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
                // Get off (the steed fades) and let the Ward's 20 seconds run out, so neither is in the next scene.
                ctx.getInput().holdKey(o -> o.keyShift);
                ctx.waitTicks(10);
                ctx.getInput().releaseKey(o -> o.keyShift);
                ctx.waitTicks(300);
            }

            if (scene("fourth_shelf")) {
                // The fourth shelf (owner, 2026-11-21): thorns under a pack with the orb drifting at them and the
                // blades
                // round you, the tether's line, Wayglow's motes lighting the night, a catch flying out of a pond,
                // Rewind's
                // mark, and Twincast's second disc.
                fresh(ctx, sp, 6000, true);
                ctx.getInput().lookAt(-90f, 4f);
                ctx.waitTicks(4);
                sp.getServer().runOnServer(server -> {
                    ServerPlayer p = player(server);
                    var shelf = List.of(
                            Spell.TETHER,
                            Spell.WAYGLOW,
                            Spell.THORNFIELD,
                            Spell.LIGHTBRAND,
                            Spell.BALL_LIGHTNING,
                            Spell.BLADE_RING,
                            Spell.REWIND);
                    for (int i = 0; i < shelf.size(); i++)
                        p.getInventory().setItem(i, new ItemStack(ModItems.TOMES.get(shelf.get(i))));
                    p.getInventory().setSelectedSlot(0);
                    p.setItemInHand(InteractionHand.MAIN_HAND, staff.copy());
                    for (int i = 0; i < 4; i++) {
                        Mob h = EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
                        h.snapTo(p.getX() + 6 + (i % 2) * 1.5, p.getY(), p.getZ() - 2 + i * 1.3, 90f, 0f);
                        h.setNoAi(true);
                        h.addTag("lightborn_lineup");
                        p.level().addFreshEntity(h);
                    }
                    Mob near = EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
                    near.snapTo(p.getX() + 2, p.getY(), p.getZ() + 1.5, 90f, 0f);
                    near.setNoAi(true);
                    near.addTag("lightborn_lineup");
                    p.level().addFreshEntity(near);
                });
                ctx.getInput().lookAt(-90f, 14f);
                ctx.waitTicks(3);
                castGreater(sp, Spell.THORNFIELD);
                ctx.getInput().lookAt(-90f, 8f);
                ctx.waitTicks(12);
                ctx.takeScreenshot("lightborn_spell_thornfield");
                ctx.getInput().lookAt(-90f, 4f);
                ctx.waitTicks(2);
                castGreater(sp, Spell.BALL_LIGHTNING);
                ctx.waitTicks(16);
                ctx.takeScreenshot("lightborn_spell_ball_lightning");
                castGreater(sp, Spell.LIGHTBRAND);
                castGreater(sp, Spell.BLADE_RING);
                ctx.waitTicks(6);
                ctx.takeScreenshot("lightborn_spell_blade_ring_first_person");
                ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
                ctx.getInput().lookAt(-90f, 30f);
                ctx.waitTicks(5);
                ctx.takeScreenshot("lightborn_spell_blade_ring");
                ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
                ctx.waitTicks(200);

                // The tether's line to the ground ahead, pulling the caster to it (owner, 2026-11-22: creatures are
                // pulled only with the Lasso perk).
                fresh(ctx, sp, 6000, true);
                var tetherFrom =
                        sp.getServer().computeOnServer(server -> player(server).position());
                ctx.getInput().lookAt(-90f, 7f);
                ctx.waitTicks(4);
                castGreater(sp, Spell.TETHER);
                ctx.waitTicks(4);
                ctx.takeScreenshot("lightborn_spell_tether");
                ctx.waitTicks(30);
                double reeled = sp.getServer()
                        .computeOnServer(server -> player(server).position().distanceTo(tetherFrom));
                Soft.require(reeled > 6, "the tether pulled its caster " + reeled + " blocks");

                // Wayglow at night: motes thrown round the field stay and light it.
                fresh(ctx, sp, 18000, false);
                for (int k = 0; k < 5; k++) {
                    ctx.getInput().lookAt(-90f + (k - 2) * 18f, 16f + (k % 2) * 6f);
                    ctx.waitTicks(2);
                    castGreater(sp, Spell.WAYGLOW);
                    ctx.waitTicks(14);
                }
                ctx.getInput().lookAt(-90f, 12f);
                ctx.waitTicks(20);
                int motes = sp.getServer().computeOnServer(server -> {
                    ServerPlayer p = player(server);
                    int n = 0;
                    for (var c : BlockPos.betweenClosed(
                            p.blockPosition().offset(-30, -8, -30),
                            p.blockPosition().offset(30, 8, 30)))
                        if (p.level().getBlockState(c).is(lightborn.GlowMote.MOTE)) n++;
                    return n;
                });
                Soft.require(motes >= 4, "Wayglow left " + motes + " motes of light");
                ctx.takeScreenshot("lightborn_spell_wayglow");
                ctx.getInput().lookAt(-90f, 20f);
                ctx.waitTicks(2);
                castUpgraded(sp, Spell.WAYGLOW, new int[] {-1, -1, 0}); // Bright Motes
                ctx.waitTicks(16);
                boolean big = sp.getServer().computeOnServer(server -> {
                    ServerPlayer p = player(server);
                    for (var c : BlockPos.betweenClosed(
                            p.blockPosition().offset(-30, -8, -30),
                            p.blockPosition().offset(30, 8, 30))) {
                        var st = p.level().getBlockState(c);
                        if (st.is(lightborn.GlowMote.MOTE) && st.getValue(lightborn.GlowMote.LARGE)) return true;
                    }
                    return false;
                });
                Soft.require(big, "a Bright Mote landed twice the size");
                ctx.takeScreenshot("lightborn_spell_wayglow_bright");

                // Lightbrand at night, away from the motes: cast with the staff, then a plain iron sword in hand spills
                // light like the Light Sword and lights the ground (owner, 2026-11-22).
                castGreater(sp, Spell.LIGHTBRAND);
                sp.getServer().runOnServer(server -> {
                    ServerPlayer p = player(server);
                    p.teleportTo(p.level(), p.getX(), p.getY(), p.getZ() + 40, Set.of(), -90f, 20f, false);
                    p.setItemInHand(
                            InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
                });
                ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
                ctx.getInput().lookAt(-90f, 20f);
                ctx.waitTicks(30);
                boolean brandLit = sp.getServer()
                        .computeOnServer(
                                server -> Boolean.TRUE.equals(player(server).getAttached(lightborn.ModData.BRANDED)));
                Soft.require(brandLit, "Lightbrand marks its caster's weapons to shine");
                ctx.takeScreenshot("lightborn_spell_lightbrand_night");
                ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
                sp.getServer()
                        .runOnServer(server -> player(server).setItemInHand(InteractionHand.MAIN_HAND, staff.copy()));

                // Rewind: the mark where you stood, seen from where you ran to; then you are back on it.
                fresh(ctx, sp, 6000, true);
                var mark =
                        sp.getServer().computeOnServer(server -> player(server).position());
                castGreater(sp, Spell.REWIND);
                sp.getServer().runOnServer(server -> {
                    ServerPlayer p = player(server);
                    p.teleportTo(p.level(), mark.x - 6, mark.y, mark.z, Set.of(), -90f, 10f, false);
                });
                ctx.getInput().lookAt(-90f, 10f);
                ctx.waitTicks(20);
                ctx.takeScreenshot("lightborn_spell_rewind");
                ctx.waitTicks(190);
                double off = sp.getServer()
                        .computeOnServer(server -> player(server).position().distanceTo(mark));
                Soft.require(off < 1, "Rewind took the player back to the mark (off by " + off + ")");

                // Twincast: the Halo Disc thrown twice, the echo a moment behind.
                fresh(ctx, sp, 6000, true);
                ctx.getInput().lookAt(-90f, 4f);
                ctx.waitTicks(3);
                castGreater(sp, Spell.TWINCAST);
                castGreater(sp, Spell.HALO_DISC);
                ctx.waitTicks(15);
                ctx.takeScreenshot("lightborn_spell_twincast");
                ctx.waitTicks(30);
            }

            if (scene("fifth_shelf")) {
                // The fifth and last shelf (owner, 2026-11-22): the cyclone in a pack, a rune waiting and bursting,
                // Dawnbreak gathering and breaking, Emberwalk's crust over a lava pool, the Crystal Shell from inside
                // and out, Transpose, Moongate's pair of gates, a wolf befriended, calves grown, and a bored tunnel.
                fresh(ctx, sp, 6000, true);
                lineUp(
                        sp,
                        List.of(EntityTypes.HUSK, EntityTypes.HUSK, EntityTypes.HUSK),
                        (i, p) -> p.position().add(6 + i, 0, -1.2 + i * 1.2));
                ctx.getInput().lookAt(-90f, 6f);
                ctx.waitTicks(3);
                castGreater(sp, Spell.CYCLONE);
                ctx.waitTicks(16);
                ctx.takeScreenshot("lightborn_spell_cyclone");
                ctx.waitTicks(70);

                // Rune Snare: the rune waiting on the grass, then a husk stepping on it.
                fresh(ctx, sp, 6000, true);
                ctx.getInput().lookAt(-90f, 22f);
                ctx.waitTicks(3);
                castGreater(sp, Spell.RUNE_SNARE);
                ctx.waitTicks(14);
                ctx.takeScreenshot("lightborn_spell_rune_snare");
                var rune = sp.getServer().computeOnServer(server -> {
                    ServerPlayer p = player(server);
                    return p.position().add(4, 0, 0);
                });
                lineUp(sp, List.of(EntityTypes.HUSK), (i, p) -> new Vec3(rune.x, p.getY(), rune.z));
                ctx.waitTicks(2);
                ctx.takeScreenshot("lightborn_spell_rune_snare_burst");
                ctx.waitTicks(20);

                // Dawnbreak: the light gathering at your feet, then the sun breaking over a ring of husks.
                fresh(ctx, sp, 13000, true);
                lineUp(
                        sp,
                        List.of(
                                EntityTypes.HUSK,
                                EntityTypes.HUSK,
                                EntityTypes.ZOMBIE,
                                EntityTypes.HUSK,
                                EntityTypes.ZOMBIE),
                        (i, p) -> p.position().add(5 + (i % 2) * 2, 0, -4 + i * 2));
                ctx.getInput().lookAt(-90f, 10f);
                ctx.waitTicks(3);
                castGreater(sp, Spell.DAWNBREAK);
                ctx.waitTicks(18);
                ctx.takeScreenshot("lightborn_spell_dawnbreak_gather");
                ctx.waitTicks(15);
                ctx.takeScreenshot("lightborn_spell_dawnbreak");
                ctx.waitTicks(40);

                // Emberwalk: standing out on a lava pool, the crust under your feet.
                fresh(ctx, sp, 6000, true);
                var pool = sp.getServer().computeOnServer(server -> {
                    ServerPlayer p = player(server);
                    var cells = new ArrayList<BlockPos>();
                    var was = new ArrayList<net.minecraft.world.level.block.state.BlockState>();
                    BlockPos feet = p.blockPosition();
                    for (var c : BlockPos.betweenClosed(feet.offset(2, -1, -4), feet.offset(12, -1, 4))) {
                        cells.add(c.immutable());
                        was.add(p.level().getBlockState(c));
                        p.level().setBlockAndUpdate(c, Blocks.LAVA.defaultBlockState());
                    }
                    return new Object[] {cells, was};
                });
                castGreater(sp, Spell.EMBERWALK);
                sp.getServer().runOnServer(server -> {
                    ServerPlayer p = player(server);
                    p.teleportTo(p.level(), p.getX() + 6, p.getY(), p.getZ(), Set.of(), -90f, 30f, false);
                });
                ctx.getInput().lookAt(-90f, 38f);
                ctx.waitTicks(8);
                boolean crusted = sp.getServer().computeOnServer(server -> {
                    ServerPlayer p = player(server);
                    return p.level().getBlockState(p.blockPosition().below()).is(lightborn.EmberCrust.CRUST);
                });
                Soft.require(crusted, "Emberwalk left no crust under the player on the lava");
                ctx.takeScreenshot("lightborn_spell_emberwalk");
                ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
                ctx.getInput().lookAt(-90f, 30f);
                ctx.waitTicks(5);
                ctx.takeScreenshot("lightborn_spell_emberwalk_outside");
                ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
                sp.getServer().runOnServer(server -> {
                    ServerPlayer p = player(server);
                    @SuppressWarnings("unchecked")
                    var cells = (List<BlockPos>) pool[0];
                    @SuppressWarnings("unchecked")
                    var was = (List<net.minecraft.world.level.block.state.BlockState>) pool[1];
                    for (int i = 0; i < cells.size(); i++) p.level().setBlockAndUpdate(cells.get(i), was.get(i));
                    p.clearFire();
                });

                // Crystal Shell: the walls seen from inside, then from behind, a husk beside it.
                fresh(ctx, sp, 6000, true);
                lineUp(sp, List.of(EntityTypes.HUSK), (i, p) -> p.position().add(2.2, 0, 1));
                ctx.getInput().lookAt(-90f, 4f);
                ctx.waitTicks(3);
                castGreater(sp, Spell.CRYSTAL_SHELL);
                ctx.waitTicks(5);
                ctx.takeScreenshot("lightborn_spell_crystal_shell_inside");
                ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
                ctx.getInput().lookAt(-90f, 25f);
                ctx.waitTicks(5);
                ctx.takeScreenshot("lightborn_spell_crystal_shell");
                ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
                ctx.waitTicks(70);

                // Transpose: you stand where the husk stood, looking back at it where you were.
                fresh(ctx, sp, 6000, true);
                lineUp(sp, List.of(EntityTypes.HUSK), (i, p) -> p.position().add(10, 0, 0));
                ctx.getInput().lookAt(-90f, 4f);
                ctx.waitTicks(3);
                castGreater(sp, Spell.TRANSPOSE);
                ctx.waitTicks(4);
                ctx.takeScreenshot("lightborn_spell_transpose");

                // Moongate: the near gate ahead and the far one by a wall; then you walk through and look back. By day:
                // at dusk the first frame was lost in the night's own haze.
                fresh(ctx, sp, 6000, true);
                var wall = sp.getServer().computeOnServer(server -> {
                    ServerPlayer p = player(server);
                    var cells = new ArrayList<BlockPos>();
                    for (var c : BlockPos.betweenClosed(
                            p.blockPosition().offset(16, 0, -2),
                            p.blockPosition().offset(16, 3, 2))) {
                        cells.add(c.immutable());
                        p.level().setBlockAndUpdate(c, Blocks.STONE_BRICKS.defaultBlockState());
                    }
                    return cells;
                });
                ctx.getInput().lookAt(-90f, 3f);
                ctx.waitTicks(3);
                castGreater(sp, Spell.MOONGATE);
                ctx.waitTicks(12);
                ctx.takeScreenshot("lightborn_spell_moongate");
                var before =
                        sp.getServer().computeOnServer(server -> player(server).position());
                sp.getServer().runOnServer(server -> {
                    ServerPlayer p = player(server);
                    p.teleportTo(p.level(), p.getX() + 2.5, p.getY(), p.getZ(), Set.of(), -90f, 3f, false);
                });
                ctx.waitTicks(6);
                double went =
                        sp.getServer().computeOnServer(server -> player(server).getX() - before.x);
                Soft.require(went > 10, "Moongate carried the player " + went + " blocks");
                ctx.getInput().lookAt(90f, 3f);
                ctx.waitTicks(5);
                ctx.takeScreenshot("lightborn_spell_moongate_through");
                sp.getServer().runOnServer(server -> {
                    lightborn.SpellSchools.clear();
                    for (var c : wall) player(server).level().setBlockAndUpdate(c, Blocks.AIR.defaultBlockState());
                });

                // In open ground the portals are a doorway: walk on into the near one and you walk on out beyond the
                // far one, still going the same way (owner, 2026-11-22); then turn and see the portal behind you.
                fresh(ctx, sp, 6000, true);
                var walkFrom =
                        sp.getServer().computeOnServer(server -> player(server).position());
                ctx.getInput().lookAt(-90f, 6.5f);
                ctx.waitTicks(3);
                castGreater(sp, Spell.MOONGATE);
                ctx.getInput().lookAt(-90f, 2f);
                ctx.waitTicks(12);
                ctx.takeScreenshot("lightborn_spell_moongate_open_ground");
                ctx.getInput().holdKey(o -> o.keyUp);
                ctx.waitTicks(16);
                ctx.getInput().releaseKey(o -> o.keyUp);
                ctx.waitTicks(4);
                double walked =
                        sp.getServer().computeOnServer(server -> player(server).getX() - walkFrom.x);
                Soft.require(
                        walked > 15, "walking through the Moongate carried the player on " + walked + " blocks east");
                ctx.getInput().lookAt(90f, 2f);
                ctx.waitTicks(5);
                ctx.takeScreenshot("lightborn_spell_moongate_doorway");
                sp.getServer().runOnServer(server -> lightborn.SpellSchools.clear());

                // Quickening: calves and lambs, then grown.
                fresh(ctx, sp, 6000, true);
                lineUp(
                        sp,
                        List.of(EntityTypes.COW, EntityTypes.SHEEP, EntityTypes.COW, EntityTypes.SHEEP),
                        (i, p) -> p.position().add(4 + (i % 2) * 1.5, 0, -2.4 + i * 1.6));
                sp.getServer().runOnServer(server -> {
                    for (var m : player(server)
                            .level()
                            .getEntitiesOfClass(
                                    net.minecraft.world.entity.AgeableMob.class,
                                    player(server).getBoundingBox().inflate(10),
                                    m -> m.entityTags().contains("lightborn_lineup"))) m.setBaby(true);
                });
                ctx.getInput().lookAt(-90f, 16f);
                ctx.waitTicks(4);
                ctx.takeScreenshot("lightborn_spell_quickening_before");
                castGreater(sp, Spell.QUICKENING);
                ctx.waitTicks(6);
                ctx.takeScreenshot("lightborn_spell_quickening");

                // Light Bore: a hill of stone ahead, a tunnel bored into it.
                fresh(ctx, sp, 6000, true);
                var hill = sp.getServer().computeOnServer(server -> {
                    ServerPlayer p = player(server);
                    var cells = new ArrayList<BlockPos>();
                    BlockPos feet = p.blockPosition();
                    for (var c : BlockPos.betweenClosed(feet.offset(3, 0, -3), feet.offset(24, 4, 3))) {
                        cells.add(c.immutable());
                        p.level()
                                .setBlockAndUpdate(
                                        c,
                                        (c.getX() * 7 + c.getY() * 3 + c.getZ() * 5) % 23 == 0
                                                ? Blocks.IRON_ORE.defaultBlockState()
                                                : Blocks.STONE.defaultBlockState());
                    }
                    return cells;
                });
                ctx.getInput().lookAt(-90f, 0f);
                ctx.waitTicks(3);
                castGreater(sp, Spell.LIGHT_BORE);
                ctx.waitTicks(4);
                ctx.takeScreenshot("lightborn_spell_light_bore");
                sp.getServer().runOnServer(server -> {
                    for (var c : hill) player(server).level().setBlockAndUpdate(c, Blocks.AIR.defaultBlockState());
                    for (var item : player(server)
                            .level()
                            .getEntitiesOfClass(
                                    ItemEntity.class,
                                    player(server).getBoundingBox().inflate(6),
                                    e -> true)) item.discard();
                });
            }

            if (scene("sixth_shelf")) {
                // The sixth shelf (owner, 2026-11-22: six Legendary, seven Mythic): one look at each spell at work.
                var pack = List.<EntityType<? extends Mob>>of(
                        EntityTypes.HUSK, EntityTypes.ZOMBIE, EntityTypes.HUSK, EntityTypes.ZOMBIE);

                // Sentinel: the crystal standing on the grass, its beam on a husk beyond.
                sp.getServer().runOnServer(server -> lightborn.SpellSchools.clear());
                sp.getServer().runCommand("kill @e[type=iron_golem]");
                fresh(ctx, sp, 6000, true);
                lineUp(sp, pack, (i, p) -> p.position().add(10 + (i % 2), 0, -3 + i * 2));
                ctx.getInput().lookAt(-90f, 20f);
                ctx.waitTicks(3);
                castGreater(sp, Spell.SENTINEL);
                ctx.getInput().lookAt(-90f, 4f);
                ctx.waitTicks(21);
                ctx.takeScreenshot("lightborn_spell_sentinel");

                // Blizzard: the storm over a pack.
                sp.getServer().runOnServer(server -> lightborn.SpellSchools.clear());
                sp.getServer().runCommand("kill @e[type=iron_golem]");
                fresh(ctx, sp, 6000, true);
                lineUp(sp, pack, (i, p) -> p.position().add(8 + (i % 2) * 2, 0, -3 + i * 2));
                ctx.getInput().lookAt(-90f, 11f);
                ctx.waitTicks(3);
                castGreater(sp, Spell.BLIZZARD);
                ctx.getInput().lookAt(-90f, 2f);
                ctx.waitTicks(30);
                ctx.takeScreenshot("lightborn_spell_blizzard");

                // Wellspring: the spring rising round you, seen from behind.
                sp.getServer().runOnServer(server -> lightborn.SpellSchools.clear());
                sp.getServer().runCommand("kill @e[type=iron_golem]");
                fresh(ctx, sp, 6000, true);
                ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
                ctx.getInput().lookAt(-90f, 25f);
                castGreater(sp, Spell.WELLSPRING);
                ctx.waitTicks(6);
                ctx.takeScreenshot("lightborn_spell_wellspring");
                ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));

                // Banish: the pillar of light falling on the husk.
                sp.getServer().runOnServer(server -> lightborn.SpellSchools.clear());
                sp.getServer().runCommand("kill @e[type=iron_golem]");
                fresh(ctx, sp, 6000, true);
                lineUp(sp, List.of(EntityTypes.HUSK), (i, p) -> p.position().add(9, 0, 0));
                ctx.getInput().lookAt(-90f, 0f);
                ctx.waitTicks(3);
                castGreater(sp, Spell.BANISH);
                ctx.getInput().lookAt(-90f, -12f);
                ctx.waitTicks(3);
                ctx.takeScreenshot("lightborn_spell_banish");

                // Chain Link (was Soul Link): iron chains drag a pack in toward one monster.
                sp.getServer().runOnServer(server -> lightborn.SpellSchools.clear());
                sp.getServer().runCommand("kill @e[type=iron_golem]");
                fresh(ctx, sp, 6000, true);
                lineUp(sp, pack, (i, p) -> p.position().add(7 + (i % 2) * 2, 0, -3 + i * 2));
                sp.getServer().runOnServer(server -> {
                    ServerPlayer p = player(server);
                    p.teleportTo(p.level(), p.getX(), p.getY(), p.getZ() + 0.6, Set.of(), -90f, 4f, false);
                });
                ctx.getInput().lookAt(-90f, 4f);
                ctx.waitTicks(3);
                castGreater(sp, Spell.SOUL_LINK);
                ctx.waitTicks(9);
                ctx.takeScreenshot("lightborn_spell_soul_link");

                // Time Stop: the grey wave and the held pack.
                sp.getServer().runOnServer(server -> lightborn.SpellSchools.clear());
                sp.getServer().runCommand("kill @e[type=iron_golem]");
                fresh(ctx, sp, 6000, true);
                lineUp(sp, pack, (i, p) -> p.position().add(6 + (i % 2) * 2, 0, -3 + i * 2));
                ctx.getInput().lookAt(-90f, 8f);
                ctx.waitTicks(3);
                castGreater(sp, Spell.TIME_STOP);
                ctx.waitTicks(3);
                ctx.takeScreenshot("lightborn_spell_time_stop");
                ctx.waitTicks(30);

                // Tempest: lightning on the pack under the storm cloud, at dusk so the bolts show.
                sp.getServer().runOnServer(server -> lightborn.SpellSchools.clear());
                sp.getServer().runCommand("kill @e[type=iron_golem]");
                fresh(ctx, sp, 13000, true);
                lineUp(sp, pack, (i, p) -> p.position().add(9 + (i % 2) * 2, 0, -4 + i * 2.5));
                ctx.getInput().lookAt(-90f, -8f);
                ctx.waitTicks(3);
                castGreater(sp, Spell.TEMPEST);
                ctx.waitTicks(2);
                ctx.takeScreenshot("lightborn_spell_tempest");
                ctx.waitTicks(40);
                sp.getServer().runOnServer(server -> lightborn.SpellSchools.clear());

                // Colossus: the giant golem of light beside you, seen from behind.
                sp.getServer().runOnServer(server -> lightborn.SpellSchools.clear());
                sp.getServer().runCommand("kill @e[type=iron_golem]");
                fresh(ctx, sp, 6000, true);
                lineUp(sp, List.of(EntityTypes.HUSK), (i, p) -> p.position().add(9, 0, 1));
                ctx.getInput().lookAt(-90f, 0f);
                castGreater(sp, Spell.COLOSSUS);
                ctx.waitTicks(3);
                // Step back and to the side to see it whole beside the husk.
                sp.getServer().runOnServer(server -> {
                    ServerPlayer p = player(server);
                    p.teleportTo(p.level(), p.getX() - 4, p.getY(), p.getZ() - 6, Set.of(), -60f, -8f, false);
                });
                ctx.getInput().lookAt(-60f, -8f);
                ctx.waitTicks(20);
                ctx.takeScreenshot("lightborn_spell_colossus");
                ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
                sp.getServer().runCommand("kill @e[type=iron_golem]");

                // Ascension: you standing half again as tall beside a husk, from behind.
                sp.getServer().runOnServer(server -> lightborn.SpellSchools.clear());
                sp.getServer().runCommand("kill @e[type=iron_golem]");
                fresh(ctx, sp, 6000, true);
                lineUp(sp, List.of(EntityTypes.HUSK), (i, p) -> p.position().add(5, 0, 3));
                ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
                ctx.getInput().lookAt(-75f, 15f);
                castGreater(sp, Spell.ASCENSION);
                ctx.waitTicks(10);
                ctx.takeScreenshot("lightborn_spell_ascension");
                ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
                sp.getServer().runOnServer(server -> lightborn.SpellSchools.clear());

                // Renewal: the golden flourish round you, from behind.
                sp.getServer().runOnServer(server -> lightborn.SpellSchools.clear());
                sp.getServer().runCommand("kill @e[type=iron_golem]");
                fresh(ctx, sp, 6000, true);
                ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
                ctx.getInput().lookAt(-90f, 25f);
                castGreater(sp, Spell.RENEWAL);
                ctx.waitTicks(5);
                ctx.takeScreenshot("lightborn_spell_renewal");
                ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));

                // Transmute: the ground round you, 10 blocks every way, turned to ore; the field is put back after.
                sp.getServer().runOnServer(server -> lightborn.SpellSchools.clear());
                sp.getServer().runCommand("kill @e[type=iron_golem]");
                fresh(ctx, sp, 6000, true);
                var bed = sp.getServer().computeOnServer(server -> {
                    ServerPlayer p = player(server);
                    var cells = new ArrayList<BlockPos>();
                    var was = new ArrayList<net.minecraft.world.level.block.state.BlockState>();
                    BlockPos feet = p.blockPosition();
                    for (var c : BlockPos.betweenClosed(feet.offset(-11, -11, -11), feet.offset(11, 11, 11))) {
                        var s = p.level().getBlockState(c);
                        if (s.isAir()) continue;
                        cells.add(c.immutable());
                        was.add(s);
                    }
                    return new Object[] {cells, was};
                });
                ctx.getInput().lookAt(-90f, 30f);
                ctx.waitTicks(3);
                castGreater(sp, Spell.TRANSMUTE);
                ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
                ctx.getInput().lookAt(-90f, 40f);
                ctx.waitTicks(8);
                ctx.takeScreenshot("lightborn_spell_transmute");
                ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
                sp.getServer().runOnServer(server -> {
                    ServerPlayer p = player(server);
                    @SuppressWarnings("unchecked")
                    var cells = (List<BlockPos>) bed[0];
                    @SuppressWarnings("unchecked")
                    var was = (List<net.minecraft.world.level.block.state.BlockState>) bed[1];
                    for (int i = 0; i < cells.size(); i++) p.level().setBlockAndUpdate(cells.get(i), was.get(i));
                });
            }

            if (scene("seventh_shelf")) {
                // The seventh shelf (owner, 2026-11-22: beast forms and Basic spells): each form from behind, so the
                // beast drawn in the player's place shows, then the Basic spells you can see.
                var pack = List.<EntityType<? extends Mob>>of(
                        EntityTypes.HUSK, EntityTypes.ZOMBIE, EntityTypes.HUSK, EntityTypes.ZOMBIE);
                Spell[] forms = {
                    Spell.WOLF_FORM, Spell.BEAR_FORM, Spell.SPIDER_FORM, Spell.BLAZE_FORM, Spell.WARDEN_FORM
                };
                String[] shots = {"wolf_form", "bear_form", "spider_form", "blaze_form", "warden_form"};
                for (int f = 0; f < forms.length; f++) {
                    fresh(ctx, sp, 6000, true);
                    lineUp(sp, List.of(EntityTypes.HUSK), (i, p) -> p.position().add(7, 0, 2));
                    ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
                    ctx.getInput().lookAt(-70f, 18f);
                    castGreater(sp, forms[f]);
                    ctx.waitTicks(4);
                    if (forms[f] == Spell.BLAZE_FORM) {
                        sp.getServer().runOnServer(server -> {
                            ServerPlayer p = player(server);
                            p.teleportTo(p.level(), p.getX(), p.getY() + 1.5, p.getZ(), Set.of(), -70f, 8f, false);
                            lightborn.FormSpells.power(p);
                        });
                        ctx.getInput().lookAt(-70f, 8f);
                        ctx.waitTicks(4);
                    } else if (forms[f] == Spell.WARDEN_FORM) {
                        // Right-click is the form's power (owner, 2026-11-23): a real click, through FormUseMixin.
                        ctx.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
                        ctx.waitTicks(2);
                    } else ctx.waitTicks(6);
                    ctx.takeScreenshot("lightborn_spell_" + shots[f]);
                    ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
                    sp.getServer().runOnServer(server -> lightborn.FormSpells.end(player(server)));
                }

                // Spirit Walk: the body left standing, seen by the spirit that has stepped back from it.
                fresh(ctx, sp, 6000, true);
                castGreater(sp, Spell.SPIRIT_WALK);
                ctx.waitTicks(3);
                sp.getServer().runOnServer(server -> {
                    ServerPlayer p = player(server);
                    p.teleportTo(p.level(), p.getX() - 4, p.getY() + 1, p.getZ() + 1.5, Set.of(), -110f, 12f, false);
                });
                ctx.getInput().lookAt(-110f, 12f);
                ctx.waitTicks(8);
                ctx.takeScreenshot("lightborn_spell_spirit_walk");
                sp.getServer().runOnServer(server -> lightborn.FormSpells.end(player(server)));
                ctx.waitTicks(5);

                // Shrinking: you, six times smaller, beside a husk, from behind.
                fresh(ctx, sp, 6000, true);
                lineUp(sp, List.of(EntityTypes.HUSK), (i, p) -> p.position().add(2.5, 0, 1));
                ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
                ctx.getInput().lookAt(-80f, 20f);
                castGreater(sp, Spell.SHRINKING);
                ctx.waitTicks(10);
                ctx.takeScreenshot("lightborn_spell_shrinking");
                ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
                sp.getServer().runOnServer(server -> lightborn.FormSpells.unshrink(player(server)));

                // Boulder: the stone in the air on its way to a pack.
                fresh(ctx, sp, 6000, true);
                lineUp(sp, pack, (i, p) -> p.position().add(12, 0, -3 + i * 2));
                ctx.getInput().lookAt(-90f, -6f);
                ctx.waitTicks(3);
                castGreater(sp, Spell.BOULDER);
                ctx.waitTicks(6);
                ctx.takeScreenshot("lightborn_spell_boulder");
                ctx.waitTicks(30);
                sp.getServer().runCommand("kill @e[tag=lightborn_lineup]");

                // Workbench with Stonecutter, Loom and Anvil in use: the crafting table with its arrows, a press of
                // the right key steps to the stonecutter, and two more (past the loom) to the anvil.
                fresh(ctx, sp, 6000, true);
                castGreater(sp, Spell.WORKBENCH, new int[] {0, 0, 0});
                ctx.waitTicks(5);
                ctx.takeScreenshot("lightborn_spell_workbench");
                ctx.getInput().pressKey(262);
                ctx.waitTicks(5);
                ctx.takeScreenshot("lightborn_spell_workbench_next");
                for (int i = 0; i < 2; i++) {
                    ctx.getInput().pressKey(262);
                    ctx.waitTicks(3);
                }
                ctx.waitTicks(3);
                ctx.takeScreenshot("lightborn_spell_workbench_anvil");
                String station = sp.getServer()
                        .computeOnServer(server -> player(server).containerMenu instanceof lightborn.Workbench.Bench b
                                ? b.station().name()
                                : "none");
                Soft.require(
                        "ANVIL".equals(station),
                        "with Stonecutter, Loom and Anvil in use, three right presses reached the anvil: " + station);
                ctx.runOnClient(mc -> mc.player.closeContainer());
                ctx.waitTicks(3);
            }

            if (scene("eighth_shelf")) {
                // The eighth shelf (owner, 2026-11-23). Comet Dash mid-streak from behind, and it must really carry
                // the player; Doom's skull riding a husk; the Lifebloom tree inside its glowing ring.
                var pack = List.<EntityType<? extends Mob>>of(
                        EntityTypes.HUSK, EntityTypes.ZOMBIE, EntityTypes.HUSK, EntityTypes.ZOMBIE);
                fresh(ctx, sp, 6000, true);
                lineUp(sp, pack, (i, p) -> p.position().add(8, 0, -1.5 + i));
                ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
                ctx.getInput().lookAt(-90f, 4f);
                ctx.waitTicks(3);
                var dashFrom =
                        sp.getServer().computeOnServer(server -> player(server).position());
                castGreater(sp, Spell.COMET_DASH);
                ctx.waitTicks(5);
                ctx.takeScreenshot("lightborn_spell_comet_dash");
                ctx.waitTicks(10);
                ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
                double dashed = sp.getServer()
                        .computeOnServer(server -> player(server).position().distanceTo(dashFrom));
                Soft.require(dashed > 9, "Comet Dash carried the player " + dashed + " blocks");
                sp.getServer().runCommand("kill @e[tag=lightborn_lineup]");

                fresh(ctx, sp, 6000, true);
                lineUp(sp, List.of(EntityTypes.HUSK), (i, p) -> p.position().add(5, 0, 0));
                ctx.getInput().lookAt(-90f, 10f);
                ctx.waitTicks(3);
                // Glowing, Burning and Bleeding in use, and one more at random.
                castGreater(sp, Spell.DOOM, new int[] {2, 1, 0});
                ctx.waitTicks(12);
                ctx.takeScreenshot("lightborn_spell_doom");
                boolean skull = sp.getServer().computeOnServer(server -> lightborn.ChaosSpells.skullRiding());
                Soft.require(skull, "Doom's skull rides the doomed husk");
                sp.getServer().runOnServer(server -> lightborn.SpellSchools.clear());
                sp.getServer().runCommand("kill @e[tag=lightborn_lineup]");

                // Lifebloom: the tree grown, seen from across its ring.
                fresh(ctx, sp, 6000, true);
                lineUp(sp, List.of(EntityTypes.VILLAGER), (i, p) -> p.position().add(4, 0, 2.5));
                ctx.getInput().lookAt(-90f, 35f);
                ctx.waitTicks(3);
                castGreater(sp, Spell.LIFEBLOOM);
                ctx.waitTicks(25);
                var tree = sp.getServer()
                        .computeOnServer(server -> lightborn.NatureSpells.treeRoot() == null
                                ? player(server).position()
                                : lightborn.NatureSpells.treeRoot());
                sp.getServer().runOnServer(server -> {
                    ServerPlayer p = player(server);
                    p.teleportTo(p.level(), tree.x - 12, tree.y, tree.z, Set.of(), -90f, 8f, false);
                });
                ctx.getInput().lookAt(-90f, 8f);
                ctx.waitTicks(6);
                ctx.takeScreenshot("lightborn_spell_lifebloom");
                sp.getServer().runOnServer(server -> lightborn.SpellSchools.clear());
                sp.getServer().runCommand("kill @e[tag=lightborn_lineup]");
            }

            if (scene("frost_butterflies")) {
                // Frostbite (owner, 2026-11-23): the zombie and skeleton frostbitten, shaking and frost-pale, the husk
                // between them untouched to compare. Then three Light Butterflies, by day and in black night.
                fresh(ctx, sp, 6000, true);
                lineUp(
                        sp,
                        List.<EntityType<? extends Mob>>of(EntityTypes.ZOMBIE, EntityTypes.HUSK, EntityTypes.SKELETON),
                        (i, p) -> p.position().add(4, 0, -1.6 + i * 1.6));
                ctx.getInput().lookAt(-90f, 8f);
                ctx.waitTicks(3);
                sp.getServer().runOnServer(server -> {
                    ServerPlayer p = player(server);
                    for (var m : p.level()
                            .getEntitiesOfClass(
                                    Mob.class,
                                    p.getBoundingBox().inflate(8),
                                    m -> m.entityTags().contains("lightborn_lineup")
                                            && m.getType() != EntityTypes.HUSK)) lightborn.Frostbite.bite(m, p, 400);
                });
                ctx.waitTicks(8);
                ctx.takeScreenshot("lightborn_frostbite");
                boolean frosted = sp.getServer()
                        .computeOnServer(server -> server
                                .overworld()
                                .getEntitiesOfClass(
                                        Mob.class,
                                        player(server).getBoundingBox().inflate(8),
                                        m -> m.getType() == EntityTypes.ZOMBIE)
                                .stream()
                                .allMatch(m -> m.isFullyFrozen()));
                Soft.require(frosted, "the frostbitten zombie is frozen through");
                sp.getServer().runCommand("kill @e[tag=lightborn_lineup]");

                lineUp(
                        sp,
                        List.<EntityType<? extends Mob>>of(
                                lightborn.ModEntities.LIGHT_BUTTERFLY,
                                lightborn.ModEntities.LIGHT_BUTTERFLY,
                                lightborn.ModEntities.LIGHT_BUTTERFLY),
                        (i, p) -> p.position().add(2.6 + i * .9, 1.2 + (i % 2) * .5, -1.1 + i * 1.1));
                // Turned every which way, as they fly: side on, head on and three quarters.
                sp.getServer().runOnServer(server -> {
                    float[] yaws = {0f, 90f, 135f};
                    int k = 0;
                    for (var b : server.overworld()
                            .getEntitiesOfClass(
                                    lightborn.LightButterfly.class,
                                    player(server).getBoundingBox().inflate(8))) {
                        b.setYRot(yaws[k % 3]);
                        b.yRotO = yaws[k++ % 3];
                    }
                });
                ctx.getInput().lookAt(-90f, -4f);
                ctx.waitTicks(7);
                ctx.takeScreenshot("lightborn_butterflies");
                sp.getServer().runCommand("time set 18000");
                sp.getServer().runCommand("effect clear @a night_vision");
                ctx.waitTicks(9);
                ctx.takeScreenshot("lightborn_butterflies_night");
                sp.getServer().runCommand("kill @e[tag=lightborn_lineup]");
            }

            if (scene("steed")) {
                // The Light Steed carries its rider where they steer it (owner, 2026-11-22: mounted, it would not
                // move), and fades once they get off.
                fresh(ctx, sp, 18000, false); // at night, so the light it gives its rider shows
                ctx.getInput().lookAt(-90f, 10f);
                castGreater(sp, Spell.SPIRIT_STEED);
                ctx.waitTicks(10);
                var start =
                        sp.getServer().computeOnServer(server -> player(server).position());
                ctx.getInput().holdKey(o -> o.keyUp);
                ctx.waitTicks(40);
                ctx.getInput().releaseKey(o -> o.keyUp);
                ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
                ctx.waitTicks(4);
                ctx.takeScreenshot("lightborn_spell_light_steed");
                ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
                double moved = sp.getServer()
                        .computeOnServer(server -> player(server).position().distanceTo(start));
                boolean riding = sp.getServer()
                        .computeOnServer(server -> player(server).getVehicle() instanceof lightborn.SpiritSteed);
                Soft.require(
                        riding && moved > 6,
                        "the Light Steed carried its rider " + moved + " blocks (riding=" + riding + ")");
                // A one-tick tap of Shift never reaches the server as a dismount; hold it as a player would.
                ctx.getInput().holdKey(o -> o.keyShift);
                ctx.waitTicks(10);
                ctx.getInput().releaseKey(o -> o.keyShift);
                ctx.waitTicks(20);
                boolean off =
                        sp.getServer().computeOnServer(server -> player(server).getVehicle() == null);
                Soft.require(off, "Shift took the rider off the Light Steed");
                boolean gone = sp.getServer()
                        .computeOnServer(server -> player(server)
                                .level()
                                .getEntitiesOfClass(
                                        lightborn.SpiritSteed.class,
                                        player(server).getBoundingBox().inflate(16),
                                        e -> true)
                                .isEmpty());
                Soft.require(gone, "the Light Steed fades once its rider gets off");

                // The Ward at night lights the ground inside it, as the chest's ward does (owner, 2026-11-22). Last,
                // so its dome is in no other scene's shot.
                var nightWard =
                        sp.getServer().computeOnServer(server -> player(server).position());
                castGreater(sp, Spell.SANCTUARY);
                sp.getServer().runOnServer(server -> {
                    ServerPlayer p = player(server);
                    p.teleportTo(p.level(), nightWard.x - 10, nightWard.y, nightWard.z, Set.of(), -90f, 14f, false);
                });
                ctx.getInput().lookAt(-90f, 14f);
                ctx.waitTicks(30);
                ctx.takeScreenshot("lightborn_spell_ward_night");
                // Inside it the night has no hold (owner, 2026-11-23): no dark drops on the screen.
                sp.getServer().runOnServer(server -> {
                    ServerPlayer p = player(server);
                    p.teleportTo(p.level(), nightWard.x, nightWard.y, nightWard.z, Set.of(), -90f, 10f, false);
                });
                ctx.getInput().lookAt(-90f, 10f);
                ctx.waitTicks(40);
                ctx.takeScreenshot("lightborn_spell_ward_inside_night");
            }

            if (scene("journal")) {
                // Orvane's fixed diary, rather than a random journal page.
                ctx.setScreen(
                        () -> new BookViewScreen(BookViewScreen.BookAccess.fromItem(DragonStory.keeperNote(true))));
                ctx.waitTicks(5);
                ctx.takeScreenshot("lightborn_journal");
                ctx.setScreen(() -> null);
            }

            if (scene("guide")) {
                // The lectern guide, every page (README: three at most, story only), at the owner's GUI scale 4.
                ctx.runOnClient(mc -> {
                    mc.options.guiScale().set(4);
                    mc.resizeGui();
                });
                int pages = SpawnHut.guideBook()
                        .get(DataComponents.WRITTEN_BOOK_CONTENT)
                        .pages()
                        .size();
                Soft.require(pages <= 3, "the guide book has " + pages + " pages; README allows three");
                ctx.setScreen(() -> new BookViewScreen(BookViewScreen.BookAccess.fromItem(SpawnHut.guideBook())));
                ctx.waitTicks(5);
                for (int i = 0; i < pages; i++) {
                    int page = i; // turned once the screen is built: setPage before init has no buttons yet
                    ctx.runOnClient(mc -> ((BookViewScreen) mc.gui.screen()).setPage(page));
                    ctx.waitTicks(5);
                    ctx.takeScreenshot("lightborn_guide_" + (page + 1));
                }
                ctx.setScreen(() -> null);
                ctx.runOnClient(mc -> {
                    mc.options.guiScale().set(0);
                    mc.resizeGui();
                });
            }
        }
    }

    /** Spawns still, tagged monsters facing the player, the i-th at {@code at(i, player)}. */
    static void lineUp(
            TestSingleplayerContext sp,
            List<EntityType<? extends Mob>> kinds,
            java.util.function.BiFunction<Integer, ServerPlayer, Vec3> at) {
        sp.getServer().runOnServer(server -> {
            ServerPlayer p = player(server);
            ServerLevel level = p.level();
            for (int i = 0; i < kinds.size(); i++) {
                Mob m = kinds.get(i).create(level, EntitySpawnReason.COMMAND);
                Vec3 pos = at.apply(i, p);
                m.snapTo(pos.x, pos.y, pos.z, 90f, 0f);
                m.setYHeadRot(90f);
                m.setYBodyRot(90f);
                m.setNoAi(true);
                m.addTag("lightborn_lineup");
                level.addFreshEntity(m);
            }
        });
    }

    /** Stands the player beside the Chest of Light (its screen closes itself beyond 8 blocks); returns the chest. */
    private static BlockPos toChest(ClientGameTestContext ctx, TestSingleplayerContext sp) {
        BlockPos chest = sp.getServer().computeOnServer(server -> {
            BlockPos at =
                    SpawnHut.lightChestAt(server.overworld().getRespawnData().pos());
            player(server)
                    .teleportTo(
                            server.overworld(), at.getX() + .5, at.getY(), at.getZ() + 2.5, Set.of(), 180, 20, false);
            return at;
        });
        ctx.waitTicks(5);
        return chest;
    }

    /** As {@link #castGreater}, from a tome with the given upgrade picks (one per tier, -1 for none). */
    private static void castUpgraded(TestSingleplayerContext sp, Spell spell, int[] picks) {
        sp.getServer().runOnServer(server -> {
            ServerPlayer p = player(server);
            ItemStack before = p.getOffhandItem().copy();
            var tome = new ItemStack(ModItems.TOMES.get(spell));
            SpellUpgrades.write(tome, picks);
            p.setItemInHand(InteractionHand.OFF_HAND, tome);
            Progression.setMana(p, (float) Progression.maxMana(p));
            p.getCooldowns().removeCooldown(p.getCooldowns().getCooldownGroup(tome));
            Spells.cast(p, p.getOffhandItem());
            p.setItemInHand(InteractionHand.OFF_HAND, before);
        });
    }

    /** Casts a tome of {@code spell} from the off hand, with full mana and no cooldown, as a right-click would. */
    static void castGreater(TestSingleplayerContext sp, Spell spell) {
        castGreater(sp, spell, null);
    }

    /** Casts {@code spell} from a tome with these upgrades in use (one choice per tier, -1 for none). */
    private static void castGreater(TestSingleplayerContext sp, Spell spell, int[] upgrades) {
        sp.getServer().runOnServer(server -> {
            ServerPlayer p = player(server);
            ItemStack before = p.getOffhandItem().copy();
            p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModItems.TOMES.get(spell)));
            if (upgrades != null) lightborn.SpellUpgrades.write(p.getOffhandItem(), upgrades);
            Progression.setMana(p, (float) Progression.maxMana(p));
            // No cooldown either: an earlier scene's cast of the same spell may still be cooling (the Light Steed's
            // is 4 minutes).
            p.getCooldowns().removeCooldown(p.getCooldowns().getCooldownGroup(p.getOffhandItem()));
            Spells.cast(p, p.getOffhandItem());
            p.setItemInHand(InteractionHand.OFF_HAND, before);
        });
    }

    private static int spellDisplayCount(net.minecraft.client.Minecraft mc, String model) {
        return mc.level
                .getEntitiesOfClass(
                        net.minecraft.world.entity.Display.ItemDisplay.class,
                        mc.player.getBoundingBox().inflate(30),
                        display -> Identifier.fromNamespaceAndPath("lightborn", model)
                                .equals(display.getItemStack()
                                        .get(net.minecraft.core.component.DataComponents.ITEM_MODEL)))
                .size();
    }

    static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayers().get(0);
    }

    private static CollectionScreen upgradeTab(BlockPos chest) {
        var s = new CollectionScreen(chest);
        s.select(-5);
        return s;
    }

    /** The field spot beside the spawn hut and the loadout every field scene starts with. */
    private static void setUpPlayer(MinecraftServer server) {
        ServerPlayer p = player(server);
        BlockPos home = server.overworld().getRespawnData().pos();
        field = new Vec3(home.getX() + 20.5, home.getY(), home.getZ() + 0.5);
        p.teleportTo(server.overworld(), field.x, field.y, field.z, Set.of(), -90f, 0f, false);
        p.setGameMode(GameType.SURVIVAL);
        staff = LootRoller.roll(
                p.level().getRandom(), LootRoller.Rarity.LEGENDARY, ModItems.Tier.NETHERITE, ModItems.Kind.STAFF);
        fireball = new ItemStack(ModItems.TOMES.get(Spell.FIREBALL));
        SpellUpgrades.write(fireball, new int[] {2, 0, -1}); // Quick Hands, Wider Blast
        p.getInventory().setSelectedSlot(0);
        p.setItemInHand(InteractionHand.MAIN_HAND, staff.copy());
        p.setItemInHand(InteractionHand.OFF_HAND, fireball.copy());
        p.getInventory().setItem(7, new ItemStack(ModItems.TOMES.get(Spell.WATER_SPLASH)));
        p.getInventory().setItem(8, new ItemStack(ModItems.TOMES.get(Spell.FROST_NOVA)));
        for (int i = 1; i < 6; i++)
            p.getInventory().setItem(i, LootRoller.roll(p.level().getRandom(), ModItems.Tier.values()[i % 3], 1.0));
        p.getInventory().setItem(9, SpawnHut.guideBook());
        var chest = ModItems.GEAR.get(ModItems.Tier.NETHERITE).get(ModItems.Kind.CHESTPLATE);
        p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(chest));
        Progression.setMana(p, (float) (Progression.maxMana(p) * 0.8));
    }
}
