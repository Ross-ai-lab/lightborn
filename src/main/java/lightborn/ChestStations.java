package lightborn;

import com.mojang.serialization.Codec;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.storage.TagValueInput;

/** Each Chest of Light station is bought once per player. The furnace keeps its own vanilla contents and burn time. */
public final class ChestStations {
    private ChestStations() {}

    public static final int PRICE = 20, OFFER_START = 10;

    public enum Station {
        CRAFTING("Crafting", Items.CRAFTING_TABLE, "Craft from storage or your bag."),
        FURNACE("Furnace", Items.FURNACE, "Smelt or cook with ordinary fuel."),
        TRAVEL("Travel", Items.COMPASS, "Fly by Dragon or move your home."),
        ANVIL("Anvil", Items.ANVIL, "Combine, rename and repair gear."),
        SMITHING("Smithing", Items.SMITHING_TABLE, "Upgrade gear or trim armour."),
        BREWING("Brewing", Items.BREWING_STAND, "Brew with reagents and fuel."),
        SPELLS("Upgrade Spells", Items.ENCHANTED_BOOK, "Buy and change tome upgrades."),
        GEAR("Upgrade Gear", Items.IRON_SWORD, "Add equipment upgrades."),
        CLEANSE("Cleanse", Items.ECHO_SHARD, "Burn Dark Shards for the Cleanse."),
        ENCHANTING("Enchanting", Items.ENCHANTING_TABLE, "Enchant equipment for lapis."),
        BLAST_FURNACE("Blast Furnace", Items.BLAST_FURNACE, "Furnace · non-food cooks twice as fast."),
        SMOKER("Smoker", Items.SMOKER, "Furnace · food cooks twice as fast."),
        BOOKSHELVES("Bookshelves", Items.BOOKSHELF, "Enchanting · power of 15 bookshelves."),
        CARTOGRAPHY("Cartography", Items.CARTOGRAPHY_TABLE, "Crafting · copy, expand and lock maps."),
        GRINDSTONE("Grindstone", Items.GRINDSTONE, "Anvil · remove enchantments or repair gear.");
        public final String title, description;
        public final Item icon;

        Station(String title, Item icon, String description) {
            this.title = title;
            this.icon = icon;
            this.description = description;
        }

        public Station prerequisite() {
            return switch (this) {
                case SMITHING, GRINDSTONE -> ANVIL;
                case BLAST_FURNACE, SMOKER -> FURNACE;
                case BOOKSHELVES -> ENCHANTING;
                case CARTOGRAPHY -> CRAFTING;
                default -> null;
            };
        }

        public boolean available(Player player) {
            var parent = prerequisite();
            return (parent == null || owned(player, parent) || this == SMITHING && owned(player, this))
                    && (this != TRAVEL || ChestTabs.travelReady(player));
        }
    }

    private static final AttachmentType<Integer> UNLOCKS = AttachmentRegistry.create(
            ModItems.id("chest_stations"),
            b -> b.persistent(Codec.INT)
                    .copyOnDeath()
                    .syncWith(ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.targetOnly()));
    private static final AttachmentType<CompoundTag> FURNACE = AttachmentRegistry.create(
            ModItems.id("chest_furnace"), b -> b.persistent(CompoundTag.CODEC).copyOnDeath());

    private static final Map<ServerPlayer, Furnace> FURNACES = new HashMap<>();

    public static boolean owned(Player p, Station station) {
        return p.isCreative() || (p.getAttachedOrElse(UNLOCKS, 0) & (1 << station.ordinal())) != 0;
    }

    public static String purchase(ServerPlayer p, BlockPos chest, int index) {
        if (!LightShop.near(p, chest)) return "Return to the Chest of Light shop.";
        if (index < 0 || index >= Station.values().length) return "Choose a station.";
        Station station = Station.values()[index];
        if (owned(p, station)) return station.title + " is already available.";
        if (!station.available(p))
            return station == Station.TRAVEL
                    ? "Travel opens after seven Minecraft days of play."
                    : "Unlock " + station.prerequisite().title + " first.";
        if (!LightShop.pay(p, PRICE)) return "You need " + PRICE + " Sparks.";
        p.setAttached(UNLOCKS, p.getAttachedOrElse(UNLOCKS, 0) | (1 << index));
        return "Opened " + station.title + ".";
    }

    static void init() {
        ChestStationWork.init();
        ChestSalvage.init();
    }

    static Furnace furnace(ServerPlayer player) {
        return FURNACES.computeIfAbsent(player, Furnace::new);
    }

    static void tick(MinecraftServer server) {
        FURNACES.keySet().retainAll(server.getPlayerList().getPlayers());
        ChestStationWork.tick(server);
        for (var player : server.getPlayerList().getPlayers()) {
            if (!player.hasAttached(FURNACE) && !FURNACES.containsKey(player)) continue;
            FURNACES.computeIfAbsent(player, Furnace::new).tick();
        }
    }

    /** The vanilla recipe, fuel and slot logic runs without placing a furnace block in the world. */
    public static final class Furnace extends FurnaceBlockEntity {
        private final ServerPlayer owner;
        private int thermalUpgrades = -1;

        Furnace(ServerPlayer owner) {
            super(BlockPos.ZERO, Blocks.FURNACE.defaultBlockState());
            this.owner = owner;
            setLevel(owner.level());
            CompoundTag saved = owner.getAttached(FURNACE);
            if (saved != null)
                loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, owner.registryAccess(), saved));
        }

        int speed(ItemStack ingredient) {
            if (ingredient.isEmpty()) return 1;
            var upgrade = food(ingredient) ? Station.SMOKER : Station.BLAST_FURNACE;
            return owned(owner, upgrade) ? 2 : 1;
        }

        private boolean food(ItemStack ingredient) {
            if (ingredient.has(net.minecraft.core.component.DataComponents.FOOD)) return true;
            var input = new net.minecraft.world.item.crafting.SingleRecipeInput(ingredient);
            var level = owner.level();
            var manager = level.getServer().getRecipeManager();
            return manager.getRecipeFor(net.minecraft.world.item.crafting.RecipeType.SMELTING, input, level)
                    .map(recipe -> recipe.value().assemble(input).has(net.minecraft.core.component.DataComponents.FOOD))
                    .orElse(false);
        }

        public int cookedIn(int ticks) {
            int multiplier = speed(getItem(0));
            return Math.max(1, ticks / multiplier + ticks % multiplier);
        }

        private void refreshCookTime() {
            int upgrades = (owned(owner, Station.BLAST_FURNACE) ? 1 : 0) | (owned(owner, Station.SMOKER) ? 2 : 0);
            if (thermalUpgrades == upgrades) return;
            thermalUpgrades = upgrades;
            if (getItem(0).isEmpty()) return;
            var level = owner.level();
            var input = new net.minecraft.world.item.crafting.SingleRecipeInput(getItem(0));
            var recipe = level.getServer()
                    .getRecipeManager()
                    .getRecipeFor(net.minecraft.world.item.crafting.RecipeType.SMELTING, input, level)
                    .orElse(null);
            if (recipe == null) return;
            int total = lightborn.mixin.ChestFurnaceTimeInvoker.lightborn$cookTime(recipe, this);
            if (total != totalCookTime()) {
                int progressed = cookTime() * total / Math.max(1, totalCookTime());
                dataAccess.set(2, Math.min(progressed, total - 1));
                dataAccess.set(3, total);
            }
        }

        int cookTime() {
            return dataAccess.get(2);
        }

        int totalCookTime() {
            return dataAccess.get(3);
        }

        int fuelTime() {
            return dataAccess.get(0);
        }

        int totalFuelTime() {
            return dataAccess.get(1);
        }

        void tick() {
            if (getLevel() != owner.level()) setLevel(owner.level());
            refreshCookTime();
            int fuel = dataAccess.get(0), cooking = dataAccess.get(2);
            AbstractFurnaceBlockEntity.serverTick(owner.level(), getBlockPos(), getBlockState(), this);
            if (fuel != dataAccess.get(0) || cooking != dataAccess.get(2)) setChanged();
        }

        @Override
        public void setChanged() {
            owner.setAttached(FURNACE, saveWithoutMetadata(owner.registryAccess()));
        }
    }
}
