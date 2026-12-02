package lightborn;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/** Gear tiers, mage staffs, spell tomes and the Lightborn materials. */
public final class ModItems {
    private ModItems() {}

    /** Six gear tiers. The first three reuse vanilla items. */
    /** Gear materials; which one a monster drops is {@link OreTiers}' call (ore mined, monster strength). */
    public enum Tier {
        IRON("Iron"),
        DIAMOND("Diamond"),
        NETHERITE("Netherite");

        public final String label;

        Tier(String label) {
            this.label = label;
        }
    }

    public enum Kind {
        SWORD,
        AXE,
        STAFF,
        HELMET,
        CHESTPLATE,
        LEGGINGS,
        BOOTS
    }

    /** tier -> kind -> item. */
    public static final Map<Tier, Map<Kind, Item>> GEAR = new EnumMap<>(Tier.class);

    public static final List<Item> MOD_ITEMS = new ArrayList<>();
    public static Item DARK_SHARD;
    /** The Light's own currency: the Chest of Light's shop takes nothing else. */
    public static Item SPARK;

    public static Item STARTER_STAFF, CREATIVE_STAFF;
    /** The Chest of Light (the Light's collection) and its item. */
    public static Block LIGHT_CHEST;

    public static Item LIGHT_CHEST_ITEM;
    /** spell -> its tome. */
    public static final Map<Spell, Item> TOMES = new EnumMap<>(Spell.class);

    // Staff implicit stats per tier: melee damage bonus, spell power, max mana.
    // Found Apprentice staffs have a spell-power implicit; the separate Simple Staff starter has no attributes.
    private static final String[] STAFF_NAMES = {"apprentice_staff", "adept_staff", "archmage_staff"};
    private static final double[] STAFF_POWER = {0.075, 0.125, 0.20};
    private static final double[] STAFF_MANA = {0, 10, 15};
    private static final Set<Item> STAFFS = new HashSet<>();
    public static Item ICE_STAFF, BONECALLERS_STAFF, FIRE_STAFF, STORM_STAFF;
    static final double SCHOOL_STAFF_BONUS = .25;
    private static final String STAFF_MATERIAL = "lightborn_staff_material";
    static final Map<SpellSchools.School, Item> SCHOOL_STAFFS = new EnumMap<>(SpellSchools.School.class);
    private static final Map<Item, SpellSchools.School> STAFF_SCHOOLS = new HashMap<>();

    static SpellSchools.School staffSchool(Item item) {
        return STAFF_SCHOOLS.get(item);
    }

    /**
     * Specialist staffs (owner, 2026-11-09): a little stronger than their
     * tier's plain staff and carrying a signature stat or spell effect.
     */
    public record Specialist(
            String name,
            Tier tier,
            double power,
            double mana,
            Holder<Attribute> stat,
            double value,
            AttributeModifier.Operation op,
            String text,
            SpellSchools.School school) {
        Specialist(
                String name,
                Tier tier,
                double power,
                double mana,
                Holder<Attribute> stat,
                double value,
                AttributeModifier.Operation op,
                String text) {
            this(name, tier, power, mana, stat, value, op, text, null);
        }
    }

    private static Specialist schoolStaff(String name, SpellSchools.School school) {
        return new Specialist(name, Tier.IRON, .10, 0, null, 0, AttributeModifier.Operation.ADD_VALUE, "", school);
    }

    public static final List<Specialist> SPECIALISTS = List.of(
            new Specialist(
                    "thornwood_staff",
                    Tier.IRON,
                    0.10,
                    5,
                    ModAttributes.SPELL_CRIT,
                    0.05,
                    AttributeModifier.Operation.ADD_VALUE,
                    "+5% Spell Crit Chance"),
            new Specialist(
                    "bone_staff",
                    Tier.DIAMOND,
                    0.15,
                    10,
                    ModAttributes.LIFE_LEECH,
                    0.04,
                    AttributeModifier.Operation.ADD_VALUE,
                    "+4% Life Leech"),
            new Specialist(
                    "ice_staff",
                    Tier.DIAMOND,
                    .15,
                    10,
                    null,
                    0,
                    AttributeModifier.Operation.ADD_VALUE,
                    "",
                    SpellSchools.School.FROST),
            new Specialist(
                    "bonecallers_staff", Tier.DIAMOND, .175, 0, null, 0, AttributeModifier.Operation.ADD_VALUE, ""),
            new Specialist(
                    "ashbringer",
                    Tier.DIAMOND,
                    .30,
                    0,
                    null,
                    0,
                    AttributeModifier.Operation.ADD_VALUE,
                    "",
                    SpellSchools.School.FIRE),
            new Specialist(
                    "diamond_storm_staff",
                    Tier.DIAMOND,
                    .15,
                    10,
                    null,
                    0,
                    AttributeModifier.Operation.ADD_VALUE,
                    "",
                    SpellSchools.School.STORM),
            schoolStaff("arcane_staff", SpellSchools.School.ARCANE),
            schoolStaff("earth_staff", SpellSchools.School.EARTH),
            schoolStaff("nature_staff", SpellSchools.School.NATURE),
            schoolStaff("radiant_staff", SpellSchools.School.LIGHT),
            schoolStaff("hex_staff", SpellSchools.School.HEX),
            schoolStaff("travel_staff", SpellSchools.School.TRAVEL),
            schoolStaff("form_staff", SpellSchools.School.FORM),
            schoolStaff("summon_staff", SpellSchools.School.SUMMON),
            schoolStaff("work_staff", SpellSchools.School.WORK));
    /** specialist staff item -> its tier. */
    public static final Map<Item, Tier> SPECIALIST_TIER = new HashMap<>();
    /** tier -> its original specialist staff. */
    public static final Map<Tier, Item> SPECIALIST_OF = new EnumMap<>(Tier.class);

    static final Map<Tier, List<Item>> SPECIALIST_POOL = new EnumMap<>(Tier.class);

    /** Spells can only be cast with one of these in the main hand. */
    public static boolean isStaff(ItemStack stack) {
        return !stack.isEmpty() && STAFFS.contains(stack.getItem());
    }

    public static void init() {
        // Vanilla tiers
        GEAR.put(
                Tier.IRON,
                kinds(
                        Items.IRON_SWORD,
                        Items.IRON_AXE,
                        Items.IRON_HELMET,
                        Items.IRON_CHESTPLATE,
                        Items.IRON_LEGGINGS,
                        Items.IRON_BOOTS));
        GEAR.put(
                Tier.DIAMOND,
                kinds(
                        Items.DIAMOND_SWORD,
                        Items.DIAMOND_AXE,
                        Items.DIAMOND_HELMET,
                        Items.DIAMOND_CHESTPLATE,
                        Items.DIAMOND_LEGGINGS,
                        Items.DIAMOND_BOOTS));
        GEAR.put(
                Tier.NETHERITE,
                kinds(
                        Items.NETHERITE_SWORD,
                        Items.NETHERITE_AXE,
                        Items.NETHERITE_HELMET,
                        Items.NETHERITE_CHESTPLATE,
                        Items.NETHERITE_LEGGINGS,
                        Items.NETHERITE_BOOTS));

        Tier[] tiers = Tier.values();
        for (int i = 0; i < tiers.length; i++) {
            var mods = ItemAttributeModifiers.builder()
                    .add(
                            Attributes.ATTACK_DAMAGE,
                            new AttributeModifier(
                                    Item.BASE_ATTACK_DAMAGE_ID, 2 + i, AttributeModifier.Operation.ADD_VALUE),
                            EquipmentSlotGroup.MAINHAND)
                    .add(
                            Attributes.ATTACK_SPEED,
                            new AttributeModifier(
                                    Item.BASE_ATTACK_SPEED_ID, -2.8, AttributeModifier.Operation.ADD_VALUE),
                            EquipmentSlotGroup.MAINHAND)
                    .add(
                            ModAttributes.SPELL_POWER,
                            new AttributeModifier(
                                    id("staff_spell_power"),
                                    STAFF_POWER[i],
                                    AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
                            EquipmentSlotGroup.MAINHAND)
                    .add(
                            ModAttributes.MAX_MANA,
                            new AttributeModifier(
                                    id("staff_max_mana"), STAFF_MANA[i], AttributeModifier.Operation.ADD_VALUE),
                            EquipmentSlotGroup.MAINHAND)
                    .build();
            Item.Properties props = new Item.Properties()
                    .stacksTo(1)
                    .attributes(mods)
                    .rarity(i >= 3 ? (i == 5 ? Rarity.EPIC : Rarity.RARE) : Rarity.UNCOMMON);
            if (i >= 2) props.fireResistant();
            Item staff = register(STAFF_NAMES[i], StaffItem::new, props);
            GEAR.get(tiers[i]).put(Kind.STAFF, staff);
            STAFFS.add(staff);
        }
        for (Specialist sp : SPECIALISTS) {
            int i = sp.tier().ordinal();
            boolean formerTrophy =
                    sp.name().equals("bonecallers_staff") || sp.name().equals("ashbringer");
            var mods = ItemAttributeModifiers.builder()
                    .add(
                            Attributes.ATTACK_DAMAGE,
                            new AttributeModifier(
                                    Item.BASE_ATTACK_DAMAGE_ID,
                                    formerTrophy ? 6 : 2 + i,
                                    AttributeModifier.Operation.ADD_VALUE),
                            EquipmentSlotGroup.MAINHAND)
                    .add(
                            Attributes.ATTACK_SPEED,
                            new AttributeModifier(
                                    Item.BASE_ATTACK_SPEED_ID, -2.8, AttributeModifier.Operation.ADD_VALUE),
                            EquipmentSlotGroup.MAINHAND)
                    .add(
                            ModAttributes.SPELL_POWER,
                            new AttributeModifier(
                                    id("staff_spell_power"),
                                    sp.power(),
                                    AttributeModifier.Operation.ADD_MULTIPLIED_BASE),
                            EquipmentSlotGroup.MAINHAND)
                    .add(
                            ModAttributes.MAX_MANA,
                            new AttributeModifier(
                                    id("staff_max_mana"), sp.mana(), AttributeModifier.Operation.ADD_VALUE),
                            EquipmentSlotGroup.MAINHAND);
            if (sp.stat() != null)
                mods.add(
                        sp.stat(),
                        new AttributeModifier(id("staff_signature"), sp.value(), sp.op()),
                        EquipmentSlotGroup.MAINHAND,
                        ItemAttributeModifiers.Display.override(
                                Component.literal(sp.text()).withStyle(ChatFormatting.DARK_GREEN)));
            Item.Properties props = new Item.Properties()
                    .stacksTo(1)
                    .attributes(mods.build())
                    .rarity(formerTrophy ? Rarity.EPIC : i >= 3 ? Rarity.RARE : Rarity.UNCOMMON);
            if (formerTrophy || i >= 2) props.fireResistant();
            Item staff = register(sp.name(), StaffItem::new, props);
            STAFFS.add(staff);
            SPECIALIST_TIER.put(staff, sp.tier());
            if (sp.school() == null) {
                SPECIALIST_OF.putIfAbsent(sp.tier(), staff);
                SPECIALIST_POOL
                        .computeIfAbsent(sp.tier(), ignored -> new ArrayList<>())
                        .add(staff);
            } else {
                SCHOOL_STAFFS.put(sp.school(), staff);
                STAFF_SCHOOLS.put(staff, sp.school());
            }
            switch (sp.name()) {
                case "ice_staff" -> ICE_STAFF = staff;
                case "bonecallers_staff" -> BONECALLERS_STAFF = staff;
                // Keep the item ID so a saved Ashbringer still decodes as Fire Staff.
                case "ashbringer" -> FIRE_STAFF = staff;
                case "diamond_storm_staff" -> STORM_STAFF = staff;
                default -> {}
            }
        }

        // One tome per spell. Tomes never wear out (owner, 2026-11-16): no durability, no repair.
        // Not enchantable, so no Mending loop.
        for (Spell s : Spell.values()) {
            TOMES.put(s, register(s.tomeId(), props -> new TomeItem(s, props), new Item.Properties().stacksTo(1)));
        }
        // Spectral Blades became Water Splash (owner, 2026-11-10). Its old item id stays registered, so a tome already
        // in
        // a world does not vanish: the moment it sits in an inventory it turns into a Water Splash tome, wear and all.
        // Kept out of MOD_ITEMS, so it is in no creative tab and no collection.
        ResourceKey<Item> oldBlades = ResourceKey.create(Registries.ITEM, id("tome_spectral_blades"));
        Registry.register(
                BuiltInRegistries.ITEM,
                oldBlades,
                new Item(new Item.Properties().stacksTo(1).setId(oldBlades)) {
                    @Override
                    public void inventoryTick(ItemStack stack, ServerLevel level, Entity holder, EquipmentSlot slot) {
                        if (!(holder instanceof Player p)) return;
                        ItemStack fresh = stack.transmuteCopy(TOMES.get(Spell.WATER_SPLASH));
                        var inv = p.getInventory();
                        for (int i = 0; i < inv.getContainerSize(); i++) {
                            if (inv.getItem(i) == stack) {
                                inv.setItem(i, fresh);
                                return;
                            }
                        }
                    }
                });

        DARK_SHARD = register("dark_shard", Item::new, new Item.Properties().rarity(Rarity.RARE));
        SPARK = register("spark", Item::new, new Item.Properties().rarity(Rarity.UNCOMMON));
        Spellstone.init();
        STARTER_STAFF = registerTrophyStaff("simple_staff", new Item.Properties().stacksTo(1));
        var cheatKey = ResourceKey.create(Registries.ITEM, id("creative_staff"));
        CREATIVE_STAFF = Registry.register(
                BuiltInRegistries.ITEM,
                cheatKey,
                new StaffItem(new Item.Properties().stacksTo(1).setId(cheatKey)));
        STAFFS.add(CREATIVE_STAFF);
        BossHeads.init();
        DarkNests.init();
        DarkGoo.init();
        DarkRealm.init();
        Hollow.init();
        ConjuredBlock.init();
        GlowMote.init();
        EmberCrust.init();
        LightGear.init();
        DragonStory.init();
        Furniture.init();
        ResourceKey<Block> chestKey = ResourceKey.create(Registries.BLOCK, id("light_chest"));
        LIGHT_CHEST = Registry.register(
                BuiltInRegistries.BLOCK,
                chestKey,
                new LightChestBlock(BlockBehaviour.Properties.of()
                        .setId(chestKey)
                        .mapColor(MapColor.GOLD)
                        .strength(-1f, 3_600_000f)
                        .pushReaction(PushReaction.IMMOVEABLE)
                        .sound(SoundType.AMETHYST)
                        // Its own light dies at the smallest ward's wall (owner, 2026-11-16: nothing outside the
                        // ward is lit); the client's ward glow lights the inside.
                        .lightLevel(s -> Balance.LIGHT_WARD_RADIUS + 1)
                        .noOcclusion()));
        LIGHT_CHEST_ITEM = register(
                "light_chest",
                props -> new BlockItem(LIGHT_CHEST, props),
                new Item.Properties().useBlockDescriptionPrefix().rarity(Rarity.RARE));

        Registry.register(
                BuiltInRegistries.CREATIVE_MODE_TAB,
                id("items"),
                FabricCreativeModeTab.builder()
                        .title(Component.literal("Lightborn"))
                        .icon(() -> new ItemStack(GEAR.get(Tier.NETHERITE).get(Kind.STAFF)))
                        .displayItems((params, output) -> {
                            for (Item item : MOD_ITEMS) output.accept(item);
                            output.accept(CREATIVE_STAFF);
                        })
                        .build());
    }

    private static Map<Kind, Item> kinds(Item sword, Item axe, Item helmet, Item chest, Item legs, Item boots) {
        Map<Kind, Item> map = new EnumMap<>(Kind.class);
        map.put(Kind.SWORD, sword);
        map.put(Kind.AXE, axe);
        map.put(Kind.HELMET, helmet);
        map.put(Kind.CHESTPLATE, chest);
        map.put(Kind.LEGGINGS, legs);
        map.put(Kind.BOOTS, boots);
        return map;
    }

    static Item register(String name, Function<Item.Properties, Item> factory, Item.Properties props) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id(name));
        Item item = factory.apply(props.setId(key));
        Registry.register(BuiltInRegistries.ITEM, key, item);
        MOD_ITEMS.add(item);
        return item;
    }

    static Item registerTrophyStaff(String name, Item.Properties properties) {
        Item staff = register(name, StaffItem::new, properties);
        STAFFS.add(staff);
        return staff;
    }

    static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Lightborn.MOD_ID, path);
    }

    public static Tier tierOf(Item item) {
        for (var e : GEAR.entrySet()) if (e.getValue().containsValue(item)) return e.getKey();
        return SPECIALIST_TIER.get(item);
    }

    public static Tier tierOf(ItemStack stack) {
        if (staffSchool(stack.getItem()) != null) {
            String material = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                    .copyTag()
                    .getStringOr(STAFF_MATERIAL, "");
            for (Tier tier : Tier.values()) if (tier.name().equals(material)) return tier;
        }
        return tierOf(stack.getItem());
    }

    static ItemStack schoolStaff(Tier tier, SpellSchools.School school) {
        Item item = SCHOOL_STAFFS.get(school);
        var stack = new ItemStack(item);
        Tier defaultTier = tierOf(item);
        if (tier == defaultTier) return stack;

        int from = defaultTier.ordinal(), to = tier.ordinal();
        var modifiers = ItemAttributeModifiers.builder();
        for (var entry : stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY)
                .modifiers()) {
            var modifier = entry.modifier();
            double amount = modifier.amount();
            if (entry.attribute().equals(Attributes.ATTACK_DAMAGE)) amount += to - from;
            if (entry.attribute().equals(ModAttributes.SPELL_POWER)) amount += STAFF_POWER[to] - STAFF_POWER[from];
            if (entry.attribute().equals(ModAttributes.MAX_MANA))
                amount = Math.max(0, amount + STAFF_MANA[to] - STAFF_MANA[from]);
            modifiers.add(
                    entry.attribute(),
                    new AttributeModifier(modifier.id(), amount, modifier.operation()),
                    entry.slot());
        }
        stack.set(DataComponents.ATTRIBUTE_MODIFIERS, modifiers.build());
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putString(STAFF_MATERIAL, tier.name()));
        if (tier == Tier.NETHERITE) {
            var resistance = new ItemStack(GEAR.get(tier).get(Kind.STAFF)).get(DataComponents.DAMAGE_RESISTANT);
            if (resistance != null) stack.set(DataComponents.DAMAGE_RESISTANT, resistance);
        }
        return stack;
    }
}
