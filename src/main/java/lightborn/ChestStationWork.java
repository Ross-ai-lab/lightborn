package lightborn;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiFunction;
import lightborn.mixin.EnchantmentMenuInvoker;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.CartographyTableMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.crafting.BrewingInput;
import net.minecraft.world.item.crafting.RecipePropertySet;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.storage.TagValueInput;

/** The Chest screen chooses inputs and collects outputs. Minecraft still runs each station's recipe and slot logic. */
public final class ChestStationWork {
    private ChestStationWork() {}

    public static final int PAGE_SIZE = 24, BROWSE = 0, PUT = 1, PUT_STACK = 2, TAKE = 3, RENAME = 4, ENCHANT = 5;
    /** Where a picker entry's copies are. */
    public static final String FROM_CHEST = "chest", FROM_BAG = "bag", FROM_BOTH = "both";

    public static List<String> labels(ChestStations.Station station) {
        return switch (station) {
            case FURNACE -> List.of("Ingredient", "Fuel", "Output");
            case ANVIL -> List.of("Gear", "Material", "Result");
            case GRINDSTONE -> List.of("Gear", "Second item", "Result");
            case CARTOGRAPHY -> List.of("Map", "Paper, map or glass pane", "Result");
            case ENCHANTING -> List.of("Item", "Lapis");
            case SMITHING -> List.of("Template", "Gear", "Addition", "Result");
            case BREWING -> List.of("Bottle 1", "Bottle 2", "Bottle 3", "Reagent", "Fuel");
            default -> List.of();
        };
    }

    public static int inputCount(ChestStations.Station station) {
        return switch (station) {
            case FURNACE, ANVIL, CARTOGRAPHY, GRINDSTONE, ENCHANTING -> 2;
            case SMITHING -> 3;
            case BREWING -> 5;
            default -> 0;
        };
    }

    public record Choice(String key, ItemStack item, int count) {
        private static final StreamCodec<RegistryFriendlyByteBuf, Choice> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(192),
                Choice::key,
                ItemStack.STREAM_CODEC,
                Choice::item,
                ByteBufCodecs.VAR_INT,
                Choice::count,
                Choice::new);
    }

    public record Ask(
            BlockPos chest,
            int station,
            int slot,
            int target,
            int action,
            int page,
            String text,
            String source,
            ItemStack expected)
            implements CustomPacketPayload {
        public static final Type<Ask> TYPE = new Type<>(ModItems.id("chest_station_ask"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Ask> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC,
                Ask::chest,
                ByteBufCodecs.VAR_INT,
                Ask::station,
                ByteBufCodecs.VAR_INT,
                Ask::slot,
                ByteBufCodecs.VAR_INT,
                Ask::target,
                ByteBufCodecs.VAR_INT,
                Ask::action,
                ByteBufCodecs.VAR_INT,
                Ask::page,
                ByteBufCodecs.stringUtf8(80),
                Ask::text,
                ByteBufCodecs.stringUtf8(192),
                Ask::source,
                ItemStack.OPTIONAL_UNTRUSTED_STREAM_CODEC,
                Ask::expected,
                Ask::new);

        @Override
        public Type<Ask> type() {
            return TYPE;
        }
    }

    public record Show(
            BlockPos chest,
            int station,
            int slot,
            int page,
            int pages,
            List<Choice> choices,
            List<ItemStack> slots,
            List<ItemStack> previews,
            int progress,
            int heat,
            int price,
            boolean ready,
            List<Component> options,
            String status)
            implements CustomPacketPayload {
        public static final Type<Show> TYPE = new Type<>(ModItems.id("chest_station_show"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Show> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC,
                Show::chest,
                ByteBufCodecs.VAR_INT,
                Show::station,
                ByteBufCodecs.VAR_INT,
                Show::slot,
                ByteBufCodecs.VAR_INT,
                Show::page,
                ByteBufCodecs.VAR_INT,
                Show::pages,
                Choice.CODEC.apply(ByteBufCodecs.list(PAGE_SIZE)),
                Show::choices,
                ItemStack.OPTIONAL_STREAM_CODEC.apply(ByteBufCodecs.list(5)),
                Show::slots,
                ItemStack.OPTIONAL_STREAM_CODEC.apply(ByteBufCodecs.list(3)),
                Show::previews,
                ByteBufCodecs.VAR_INT,
                Show::progress,
                ByteBufCodecs.VAR_INT,
                Show::heat,
                ByteBufCodecs.VAR_INT,
                Show::price,
                ByteBufCodecs.BOOL,
                Show::ready,
                ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list(3)),
                Show::options,
                ByteBufCodecs.stringUtf8(160),
                Show::status,
                Show::new);

        @Override
        public Type<Show> type() {
            return TYPE;
        }

        /** The first thing the station will make (or holds ready), or empty. */
        public ItemStack preview() {
            for (var stack : previews) if (!stack.isEmpty()) return stack;
            return ItemStack.EMPTY;
        }
    }

    private static final AttachmentType<Map<String, List<ItemStack>>> BENCH_INPUTS = AttachmentRegistry.create(
            ModItems.id("chest_station_inputs"),
            b -> b.persistent(Codec.unboundedMap(Codec.STRING, ItemStack.OPTIONAL_CODEC.listOf()))
                    .copyOnDeath());
    private static final AttachmentType<CompoundTag> BREWING_DATA = AttachmentRegistry.create(
            ModItems.id("chest_brewing"), b -> b.persistent(CompoundTag.CODEC).copyOnDeath());
    private static final Map<ServerPlayer, EnumMap<ChestStations.Station, Bench>> BENCHES = new HashMap<>();
    private static final Map<ServerPlayer, Brewing> BREWERS = new HashMap<>();
    /** Whether each loaded input came from the Chest's store (true) or the bag, so Return puts it back there. */
    private static final Map<ServerPlayer, Map<String, Boolean>> ORIGINS = new HashMap<>();

    static void init() {
        PayloadTypeRegistry.serverboundPlay().register(Ask.TYPE, Ask.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Show.TYPE, Show.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Ask.TYPE, (ask, ctx) -> {
            var show = handle(ctx.player(), ask);
            if (show != null) ctx.responseSender().sendPacket(show);
        });
    }

    static void tick(MinecraftServer server) {
        var online = server.getPlayerList().getPlayers();
        BENCHES.keySet().retainAll(online);
        BREWERS.keySet().retainAll(online);
        ORIGINS.keySet().retainAll(online);
        for (var p : online)
            if (p.hasAttached(BREWING_DATA) || BREWERS.containsKey(p))
                BREWERS.computeIfAbsent(p, Brewing::new).tick();
    }

    static Brewing brewer(ServerPlayer player) {
        return BREWERS.computeIfAbsent(player, Brewing::new);
    }

    private static final class Access implements ContainerLevelAccess {
        final ServerPlayer player;
        BlockPos pos;

        Access(ServerPlayer player, BlockPos pos) {
            this.player = player;
            this.pos = pos;
        }

        @Override
        public <T> Optional<T> evaluate(BiFunction<Level, BlockPos, T> action) {
            return Optional.ofNullable(action.apply(player.level(), pos));
        }
    }

    private record Bench(AbstractContainerMenu menu, Access access) {}

    private static final class Table extends EnchantmentMenu implements Enchanting.TablePower {
        private final ServerPlayer player;
        private int power;

        Table(ServerPlayer player, Access access) {
            super(0, player.getInventory(), access);
            this.player = player;
            refresh();
        }

        void refresh() {
            int updated = ChestStations.owned(player, ChestStations.Station.BOOKSHELVES) ? 15 : 0;
            if (updated == power) return;
            power = updated;
            slotsChanged(getSlot(0).container);
        }

        @Override
        public void slotsChanged(Container container) {
            if (player == null || container != getSlot(0).container) return;
            var item = container.getItem(0);
            java.util.Arrays.fill(costs, 0);
            java.util.Arrays.fill(enchantClue, -1);
            java.util.Arrays.fill(levelClue, -1);
            if (item.isEmpty() || !item.isEnchantable()) return;

            // Use the vanilla seed, cost formula and enchantment selector with the purchased virtual shelves.
            var nativeMenu = (EnchantmentMenuInvoker) (Object) this;
            var random = nativeMenu.lightborn$enchantmentRandom();
            random.setSeed(getEnchantmentSeed());
            for (int i = 0; i < costs.length; i++) {
                int cost = EnchantmentHelper.getEnchantmentCost(random, i, power, item);
                costs[i] = cost >= i + 1 ? cost : 0;
            }

            var registries = player.level().registryAccess();
            var ids = registries.lookupOrThrow(Registries.ENCHANTMENT).asHolderIdMap();
            for (int i = 0; i < costs.length; i++) {
                if (costs[i] == 0) continue;
                var rolled = nativeMenu.lightborn$enchantmentList(registries, item, i, costs[i]);
                if (rolled.isEmpty()) continue;
                var clue = rolled.get(random.nextInt(rolled.size()));
                enchantClue[i] = ids.getId(clue.enchantment());
                levelClue[i] = clue.level();
            }
            broadcastChanges();
        }

        @Override
        public int lightborn$bookshelves() {
            return power;
        }
    }

    static AbstractContainerMenu bench(ServerPlayer p, ChestStations.Station station, BlockPos chest) {
        var menus = BENCHES.computeIfAbsent(p, player -> new EnumMap<>(ChestStations.Station.class));
        var bench = menus.computeIfAbsent(station, key -> {
            var access = new Access(p, chest);
            var inv = p.getInventory();
            AbstractContainerMenu menu = switch (station) {
                case ANVIL -> new AnvilMenu(0, inv, ContainerLevelAccess.NULL);
                case SMITHING -> new SmithingMenu(0, inv, ContainerLevelAccess.NULL);
                case CARTOGRAPHY -> new CartographyTableMenu(0, inv, access);
                case GRINDSTONE -> new GrindstoneMenu(0, inv, access);
                case ENCHANTING -> new Table(p, access);
                default -> throw new IllegalArgumentException(station.name());
            };
            var saved = p.getAttachedOrElse(BENCH_INPUTS, Map.of()).getOrDefault(key.name(), List.of());
            for (int i = 0; i < Math.min(saved.size(), inputCount(key)); i++)
                menu.getSlot(i).set(saved.get(i).copy());
            return new Bench(menu, access);
        });
        bench.access.pos = chest;
        if (bench.menu instanceof Table table) table.refresh();
        return bench.menu;
    }

    public static final class Brewing extends BrewingStandBlockEntity {
        private final ServerPlayer owner;

        Brewing(ServerPlayer owner) {
            super(BlockPos.ZERO, Blocks.BREWING_STAND.defaultBlockState());
            this.owner = owner;
            setLevel(owner.level());
            var saved = owner.getAttached(BREWING_DATA);
            if (saved != null)
                loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, owner.registryAccess(), saved));
        }

        void tick() {
            if (getLevel() != owner.level()) setLevel(owner.level());
            int time = dataAccess.get(DATA_BREW_TIME);
            int fuel = dataAccess.get(DATA_FUEL_USES);
            BrewingStandBlockEntity.serverTick(owner.level(), owner.blockPosition(), getBlockState(), this);
            if (time != dataAccess.get(DATA_BREW_TIME) || fuel != dataAccess.get(DATA_FUEL_USES)) setChanged();
        }

        int progress() {
            int time = dataAccess.get(DATA_BREW_TIME);
            return time > 0 ? 1000 - fraction(time, dataAccess.get(DATA_TOTAL_BREW_TIME)) : 0;
        }

        boolean brewing() {
            return dataAccess.get(DATA_BREW_TIME) > 0;
        }

        int heat() {
            return fraction(dataAccess.get(DATA_FUEL_USES), dataAccess.get(DATA_TOTAL_FUEL_USES));
        }

        @Override
        public void setChanged() {
            owner.setAttached(BREWING_DATA, saveWithoutMetadata(owner.registryAccess()));
        }
    }

    private static int fraction(int n, int d) {
        return d <= 0 ? 0 : Math.clamp(Math.round(1000f * n / d), 0, 1000);
    }

    /** Access to the exact stacks, so worn gear, potion types, names and enchantments survive a pick or return. */
    private record Work(
            ServerPlayer player,
            ChestStations.Station station,
            ChestStations.Furnace furnace,
            Brewing brewer,
            AbstractContainerMenu bench) {
        ItemStack get(int slot) {
            if (furnace != null) return furnace.getItem(slot);
            if (brewer != null) return brewer.getItem(slot);
            return bench.getSlot(slot).getItem();
        }

        void set(int slot, ItemStack item) {
            if (furnace != null) {
                furnace.setItem(slot, item);
                furnace.setChanged();
            } else if (brewer != null) {
                brewer.setItem(slot, item);
                brewer.setChanged();
            } else {
                if (slot == 0 && bench instanceof AnvilMenu anvil && !ItemStack.isSameItemSameComponents(get(0), item))
                    anvil.setItemName(
                            get(0).isEmpty() ? "" : get(0).getHoverName().getString());
                bench.getSlot(slot).set(item);
                if (slot == 0 && bench instanceof AnvilMenu anvil && !item.isEmpty())
                    anvil.setItemName(item.getHoverName().getString());
                saveBench();
            }
        }

        void saveBench() {
            var stored = new HashMap<>(player.getAttachedOrElse(BENCH_INPUTS, Map.of()));
            var inputs = new ArrayList<ItemStack>();
            for (int i = 0; i < inputCount(station); i++) inputs.add(get(i).copy());
            if (inputs.stream().allMatch(ItemStack::isEmpty)) stored.remove(station.name());
            else stored.put(station.name(), List.copyOf(inputs));
            player.setAttached(BENCH_INPUTS, Map.copyOf(stored));
        }

        boolean accepts(int slot, ItemStack candidate) {
            if (candidate.isEmpty()
                    || !candidate.getItem().isEnabled(player.level().enabledFeatures())) return false;
            var recipes = player.level().recipeAccess();
            if (furnace != null)
                return slot == 0
                        ? recipes.propertySet(RecipePropertySet.FURNACE_INPUT).test(candidate)
                        : candidate.has(DataComponents.COOKING_FUEL);
            if (brewer != null)
                return slot < 3
                        ? net.minecraft.world.item.crafting.PotionIngredient.isPotionInput(candidate, recipes)
                        : brewer.canPlaceItem(slot, candidate);
            if (bench instanceof Table && slot == 0) return candidate.isEnchantable();
            if (!(bench instanceof AnvilMenu)) return bench.getSlot(slot).mayPlace(candidate);
            if (slot == 0) return true; // Vanilla can rename any item.
            var base = get(0);
            return !base.isEmpty()
                    && (base.isValidRepairItem(candidate)
                            || candidate.is(base.getItem()) && base.isDamageableItem()
                            || !EnchantmentHelper.getEnchantmentsForCrafting(candidate)
                                    .isEmpty());
        }

        int capacity(int slot, ItemStack item) {
            if (brewer != null && slot < 3
                    || bench instanceof SmithingMenu
                    || bench instanceof GrindstoneMenu
                    || bench != null && slot == 0) return 1;
            return item.getMaxStackSize();
        }

        boolean ready() {
            if (brewer != null || bench instanceof Table) return false;
            var output = get(inputCount(station));
            return !output.isEmpty()
                    && (bench == null || bench.getSlot(inputCount(station)).mayPickup(player));
        }

        /**
         * What the station will make, so the screen can show the end result before it exists: the furnace's smelted
         * ingredient, each brewing bottle's potion-to-be (one entry per bottle, empty where the reagent does nothing),
         * the anvil's or smithing table's result.
         */
        List<ItemStack> previews() {
            var level = player.level();
            var manager = level.getServer().getRecipeManager();
            if (furnace != null) {
                if (get(0).isEmpty()) return List.of(get(2).copy());
                var input = new SingleRecipeInput(get(0));
                return List.of(manager.getRecipeFor(RecipeType.SMELTING, input, level)
                        .map(recipe -> recipe.value().assemble(input))
                        .orElse(ItemStack.EMPTY));
            }
            if (brewer != null) {
                var out = new ArrayList<ItemStack>();
                for (int i = 0; i < 3; i++) {
                    var bottle = get(i);
                    ItemStack made = ItemStack.EMPTY;
                    if (!bottle.isEmpty() && !get(3).isEmpty()) {
                        var input = new BrewingInput(bottle, get(3));
                        made = manager.getRecipeFor(RecipeType.BREWING, input, level)
                                .map(recipe -> recipe.value().assemble(input))
                                .orElse(ItemStack.EMPTY);
                    }
                    out.add(made);
                }
                return out;
            }
            return bench instanceof Table
                    ? List.of()
                    : List.of(get(inputCount(station)).copy());
        }

        boolean brewable() {
            for (var stack : previews()) if (!stack.isEmpty()) return true;
            return false;
        }

        String status() {
            if (furnace != null) {
                if (furnace.cookTime() > 0) return furnace.speed(get(0)) == 2 ? "Cooking at double speed" : "Cooking";
                if (!get(2).isEmpty()) return "Output ready";
                if (get(0).isEmpty()) return "Choose an ingredient";
                if (furnace.fuelTime() == 0 && get(1).isEmpty()) return "Choose fuel";
                return "Ready to smelt";
            }
            if (brewer != null) {
                if (brewer.brewing()) return "Brewing";
                if (get(0).isEmpty() && get(1).isEmpty() && get(2).isEmpty()) return "Choose a bottle";
                if (get(3).isEmpty()) return "Add a reagent to brew";
                if (!brewable()) return "This reagent does nothing to these bottles";
                if (brewer.heat() == 0 && get(4).isEmpty()) return "Add blaze powder as fuel";
                return "Starting to brew";
            }
            if (bench instanceof Table table) {
                if (get(0).isEmpty()) return "Choose an enchantable item";
                if (table.costs[0] == 0) return "This item cannot be enchanted here";
                return "Choose an enchantment";
            }
            if (ready()) return "Result ready";
            if (!get(inputCount(station)).isEmpty()) return "More lapis needed";
            return switch (station) {
                case ANVIL -> "Choose gear to repair, combine or rename";
                case GRINDSTONE -> "Add enchanted gear, or two matching items";
                case CARTOGRAPHY -> "Add a filled map and a matching material";
                default -> "Choose a matching smithing recipe";
            };
        }
    }

    static Show handle(ServerPlayer p, Ask ask) {
        int index = ask.station;
        if (index < 0 || index >= ChestStations.Station.values().length) return null;
        var station = ChestStations.Station.values()[index];
        int inputs = inputCount(station);
        if (inputs == 0 || !LightShop.near(p, ask.chest) || !ChestStations.owned(p, station) || !station.available(p))
            return null;
        var work = switch (station) {
            case FURNACE -> new Work(p, station, ChestStations.furnace(p), null, null);
            case BREWING -> new Work(p, station, null, brewer(p), null);
            default -> new Work(p, station, null, null, bench(p, station, ask.chest));
        };
        int slot = Math.clamp(ask.slot, 0, inputs - 1);
        if ((ask.action == PUT || ask.action == PUT_STACK) && ask.target >= 0 && ask.target < inputs)
            put(work, ask.target, ask);
        else if (ask.action == TAKE
                && ask.target >= 0
                && ask.target < labels(station).size()) take(work, ask);
        else if (ask.action == RENAME
                && work.bench instanceof AnvilMenu anvil
                && !work.get(0).isEmpty()
                && ItemStack.isSameItemSameComponents(work.get(0), ask.expected)) {
            String name = net.minecraft.util.StringUtil.filterText(ask.text);
            anvil.setItemName(name.substring(0, Math.min(50, name.length())));
        }
        if (ask.action == ENCHANT
                && work.bench instanceof Table table
                && ask.target >= 0
                && ask.target < 3
                && ItemStack.matches(work.get(0), ask.expected)
                && table.clickMenuButton(p, ask.target)) {
            work.saveBench();
            changed(p);
        }
        var choices = choices(work, slot, ask.action == RENAME ? "" : ask.text);
        int pages = Math.max(1, (choices.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        int page = Math.clamp(ask.page, 0, pages - 1);
        var slots = new ArrayList<ItemStack>();
        for (int i = 0; i < labels(station).size(); i++) slots.add(work.get(i).copy());
        int progress = work.furnace != null
                ? fraction(work.furnace.cookTime(), work.furnace.totalCookTime())
                : work.brewer != null ? work.brewer.progress() : 0;
        int heat = work.furnace != null
                ? fraction(work.furnace.fuelTime(), work.furnace.totalFuelTime())
                : work.brewer != null ? work.brewer.heat() : 0;
        int price = work.bench instanceof AnvilMenu anvil ? ((Enchanting.AnvilPrice) anvil).lightborn$lapis() : -1;
        return new Show(
                ask.chest,
                index,
                slot,
                page,
                pages,
                choices.subList(page * PAGE_SIZE, Math.min(choices.size(), (page + 1) * PAGE_SIZE)),
                slots,
                work.previews(),
                progress,
                heat,
                price,
                work.ready(),
                options(work),
                work.status());
    }

    private static List<Component> options(Work work) {
        if (!(work.bench instanceof Table table)) return List.of();
        var registry = work.player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        var choices = new ArrayList<Component>(3);
        for (int i = 0; i < 3; i++) {
            int level = table.levelClue[i];
            choices.add(
                    table.costs[i] <= 0
                            ? Component.empty()
                            : registry.get(table.enchantClue[i])
                                    .map(enchantment -> Enchantment.getFullname(enchantment, level))
                                    .orElse(Component.literal("Mystery enchantment")));
        }
        return choices;
    }

    /**
     * One entry per item variant, the Chest's copies and the bag's counted together (owner, 2026-11-25: the same iron
     * ingots showed twice). The key says where they are: {@link #FROM_CHEST}, {@link #FROM_BAG} or {@link #FROM_BOTH}.
     */
    private static List<Choice> choices(Work work, int slot, String search) {
        var p = work.player;
        var stacks = new ArrayList<ItemStack>();
        var chest = new ArrayList<Boolean>();
        var bag = new ArrayList<Boolean>();
        for (var stack : Collection.storage(p)) if (work.accepts(slot, stack)) merge(stacks, chest, bag, stack, true);
        for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
            var stack = p.getInventory().getItem(i);
            if (work.accepts(slot, stack)) merge(stacks, chest, bag, stack, false);
        }
        var choices = new ArrayList<Choice>();
        var owned = new java.util.HashSet<net.minecraft.world.item.Item>();
        for (int i = 0; i < stacks.size(); i++) {
            var stack = stacks.get(i);
            String key = chest.get(i) && bag.get(i) ? FROM_BOTH : chest.get(i) ? FROM_CHEST : FROM_BAG;
            choices.add(new Choice(key, stack.copyWithCount(1), stack.getCount()));
            owned.add(stack.getItem());
        }
        choices.sort(Comparator.<Choice>comparingInt(choice -> rank(work, slot, choice.item))
                .thenComparing(choice -> choice.item.getHoverName().getString().toLowerCase(Locale.ROOT)));
        // The catalogue helps explain empty pickers. Owned stacks always come first.
        if (!(work.bench instanceof AnvilMenu && slot == 0)) {
            if (work.brewer != null && slot < 3) {
                var water = PotionContents.createItemStack(Items.POTION, Potions.WATER);
                if (!owned.contains(Items.POTION)) choices.add(new Choice("", water, 0));
            } else {
                for (var item : BuiltInRegistries.ITEM) {
                    if (owned.contains(item)) continue;
                    var stack = item.getDefaultInstance();
                    if (work.accepts(slot, stack)) choices.add(new Choice("", stack, 0));
                }
            }
        } else
            for (var item : List.of(Items.IRON_SWORD, Items.IRON_CHESTPLATE, Items.DIAMOND_PICKAXE, Items.BOW))
                if (!owned.contains(item)) choices.add(new Choice("", item.getDefaultInstance(), 0));
        String query = search.strip().toLowerCase(Locale.ROOT);
        if (!query.isEmpty())
            choices.removeIf(choice -> !choice.item
                            .getHoverName()
                            .getString()
                            .toLowerCase(Locale.ROOT)
                            .contains(query)
                    && !Collection.idOf(choice.item.getItem()).contains(query));
        return choices;
    }

    private static void merge(
            List<ItemStack> stacks, List<Boolean> chest, List<Boolean> bag, ItemStack stack, boolean inChest) {
        for (int i = 0; i < stacks.size(); i++)
            if (ItemStack.isSameItemSameComponents(stacks.get(i), stack)) {
                stacks.set(i, stacks.get(i).copyWithCount(stacks.get(i).getCount() + stack.getCount()));
                if (inChest) chest.set(i, true);
                else bag.set(i, true);
                return;
            }
        stacks.add(stack.copy());
        chest.add(inChest);
        bag.add(!inChest);
    }

    /**
     * What a slot most likely wants comes first: the Anvil's gear slot lists gear, then name tags, before the
     * everything-else it can also rename (owner, 2026-11-25: saplings led the list); the Furnace's fuel slot lists
     * coal and the other long burners before planks and saplings.
     */
    private static int rank(Work work, int slot, ItemStack item) {
        if (work.bench instanceof AnvilMenu && slot == 0) {
            if (item.isDamageableItem() || item.isEnchanted() || item.has(DataComponents.ENCHANTABLE)) return 0;
            return item.is(Items.NAME_TAG) ? 1 : 2;
        }
        if (work.furnace != null && slot == 1)
            return item.is(Items.COAL)
                            || item.is(Items.CHARCOAL)
                            || item.is(Items.COAL_BLOCK)
                            || item.is(Items.LAVA_BUCKET)
                            || item.is(Items.BLAZE_ROD)
                            || item.is(Items.DRIED_KELP_BLOCK)
                    ? 0
                    : 1;
        return 0;
    }

    /**
     * Loads one, or up to a stack, of the asked variant: from the Chest's store first (as the Crafting tab spends it),
     * then from the bag.
     */
    private static void put(Work work, int slot, Ask ask) {
        var want = ask.expected;
        if (want.isEmpty()) return;
        var p = work.player;
        var current = work.get(slot);
        if (!work.accepts(slot, want) || !current.isEmpty() && !ItemStack.isSameItemSameComponents(current, want))
            return;
        int room = work.capacity(slot, want) - current.getCount();
        int count = Math.min(room, ask.action == PUT_STACK ? want.getMaxStackSize() : 1);
        if (count <= 0) return;
        String id = Collection.idOf(want.getItem());
        int taken = 0;
        if (ItemStack.isSameItemSameComponents(Collection.stored(p, id), want))
            taken = Collection.spendStored(p, id, count);
        boolean fromChest = taken > 0;
        var inventory = p.getInventory();
        for (int i = 0; i < Inventory.INVENTORY_SIZE && taken < count; i++) {
            var stack = inventory.getItem(i);
            if (!ItemStack.isSameItemSameComponents(stack, want)) continue;
            int n = Math.min(count - taken, stack.getCount());
            inventory.removeItem(i, n);
            taken += n;
        }
        if (taken == 0) return;
        work.set(slot, want.copyWithCount(current.getCount() + taken));
        if (current.isEmpty())
            ORIGINS.computeIfAbsent(p, key -> new HashMap<>()).put(originKey(work, slot), fromChest);
        changed(p);
    }

    private static String originKey(Work work, int slot) {
        return work.station.name() + slot;
    }

    private static void take(Work work, Ask ask) {
        var current = work.get(ask.target);
        if (current.isEmpty() || !ItemStack.isSameItemSameComponents(current, ask.expected)) return;
        boolean output = ask.target >= inputCount(work.station);
        if (output && !work.ready()) return;
        var p = work.player;
        if (output && work.bench != null) {
            current = work.bench.getSlot(ask.target).safeTake(current.getCount(), current.getCount(), p);
            work.saveBench();
        } else {
            current = current.copy();
            work.set(ask.target, ItemStack.EMPTY);
            if (output && work.furnace != null) work.furnace.awardUsedRecipesAndPopExperience(p);
        }
        // A returned input goes back where it came from (owner, 2026-11-25: a returned apple fell on the floor); an
        // unknown origin (the server restarted since) counts as the Chest. A made thing goes to the bag.
        var origins = ORIGINS.get(p);
        Boolean fromChest = origins == null ? null : origins.remove(originKey(work, ask.target));
        if (!current.isEmpty()) giveBack(p, current, !output && (fromChest == null || fromChest));
        changed(p);
    }

    /** Into the Chest's store or the bag, whichever comes first, then the other; only what fits in neither drops. */
    private static void giveBack(ServerPlayer p, ItemStack stack, boolean chestFirst) {
        if (chestFirst) Collection.keep(p, stack);
        if (!stack.isEmpty()) p.getInventory().add(stack);
        if (!stack.isEmpty() && !chestFirst) Collection.keep(p, stack);
        if (!stack.isEmpty()) p.getInventory().placeItemBackInInventory(stack, Prediction.SERVER_ONLY);
    }

    private static void changed(ServerPlayer p) {
        p.getInventory().setChanged();
        p.containerMenu.broadcastChanges();
    }
}
