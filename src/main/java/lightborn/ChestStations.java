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
        CRAFTING("Crafting", Items.CRAFTING_TABLE, "Craft using your chest storage and inventory."),
        FURNACE("Furnace", Items.FURNACE, "Smelt or cook with ordinary fuel."),
        TRAVEL("Travel", Items.COMPASS, "Fly by Dragon or move your home."),
        ANVIL("Anvil", Items.ANVIL, "Combine, rename and repair gear."),
        SMITHING("Smithing", Items.SMITHING_TABLE, "Upgrade gear or apply armour trims."),
        BREWING("Brewing", Items.BREWING_STAND, "Brew potions using bottles and reagents.");
        public final String title, description;
        public final Item icon;

        Station(String title, Item icon, String description) {
            this.title = title;
            this.icon = icon;
            this.description = description;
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
        if (!LightShop.near(p, chest) || !ChestTabs.shop(p)) return "Return to the Chest of Light shop.";
        if (index < 0 || index >= Station.values().length) return "Choose a station.";
        Station station = Station.values()[index];
        if (owned(p, station)) return station.title + " is already available.";
        if (station == Station.TRAVEL && !ChestTabs.travelReady(p))
            return "Travel opens after seven Minecraft days of play.";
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

        Furnace(ServerPlayer owner) {
            super(BlockPos.ZERO, Blocks.FURNACE.defaultBlockState());
            this.owner = owner;
            setLevel(owner.level());
            CompoundTag saved = owner.getAttached(FURNACE);
            if (saved != null)
                loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, owner.registryAccess(), saved));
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
