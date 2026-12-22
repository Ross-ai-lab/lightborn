package lightborn;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.function.ToDoubleFunction;
import net.fabricmc.fabric.api.loot.v3.FabricLootTableBuilder;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

/**
 * A spell tome. Held in the off hand, it is the spell a staff casts on right-click. Tomes last forever (owner,
 * 2026-11-16): no wear, no repair.
 */
public class TomeItem extends Item {
    public final Spell spell;
    /**
     * Damage the viewing player would deal (level, Spell Power, masteries), set by the client; null on a server,
     * where the tooltip falls back to the level-1 base.
     */
    public static ToDoubleFunction<Spell> viewerDamage;

    public static Supplier<Player> viewerPlayer;

    public TomeItem(Spell spell, Properties props) {
        super(props);
        this.spell = spell;
    }

    public static Spell spellOf(ItemStack stack) {
        return stack.getItem() instanceof TomeItem tome ? tome.spell : null;
    }

    /** Right-clicking the tome itself only explains how it is used. */
    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer sp) {
            String hint = hand == InteractionHand.MAIN_HAND
                    ? "Hold the tome in your off hand, and a staff in your main hand"
                    : "Hold a staff in your main hand to cast";
            sp.sendSystemMessage(Component.literal(hint).withStyle(ChatFormatting.LIGHT_PURPLE), true);
        }
        return InteractionResult.PASS;
    }

    /** A tome's name takes its spell's rarity colour, as rolled gear's does. */
    @Override
    public Component getName(ItemStack stack) {
        return super.getName(stack).copy().withStyle(spell.rarity().color);
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            TooltipContext context,
            TooltipDisplay display,
            Consumer<Component> out,
            TooltipFlag flag) {
        // The school rides on the rarity line (owner, 2026-12-13: "mark which school of spell it is").
        String school = SpellSchools.school(spell).name();
        school = school.charAt(0) + school.substring(1).toLowerCase(java.util.Locale.ROOT);
        out.accept(Component.literal(spell.rarity().label + " " + school + " spell")
                .withStyle(spell.rarity().color));
        for (String line : wrap(spell.description))
            out.accept(Component.literal(line).withStyle(ChatFormatting.DARK_AQUA));
        if (spell.baseDamage > 0) {
            // Shield and heal scale exactly like damage (level, Spell Power), so one number covers all three.
            double powerValue =
                    viewerDamage != null ? viewerDamage.applyAsDouble(spell) : spell.baseDamage * Balance.SPELL_DAMAGE;
            powerValue *=
                    Math.max(.1, 1 + SpellUpgrades.total(spell, SpellUpgrades.chosen(stack), SpellUpgrades.Stat.POWER));
            String power = oneDecimal(powerValue);
            Component powerLine = switch (spell) {
                case STONESKIN ->
                    Component.literal("Shield of " + power + " health").withStyle(ChatFormatting.GOLD);
                case MENDING_LIGHT ->
                    Component.literal("Heals " + power + " health").withStyle(ChatFormatting.GREEN);
                case MIRROR_WARD ->
                    Component.literal("Throws back 150% of each hit, plus " + power)
                            .withStyle(ChatFormatting.GOLD);
                default ->
                    Component.literal(power + " damage"
                                    + switch (spell) {
                                        case FIREBALL -> " in the blast";
                                        case CHAIN_LIGHTNING -> " to each target";
                                        case METEOR -> " in the impact circle";
                                        case GRAVITY_WELL ->
                                            " as it collapses, and 30% of that each half second inside";
                                        case WATER_SPLASH ->
                                            " to each in the wave, double to fire and water-shy creatures";
                                        case EARTHSHATTER -> " to all on the line";
                                        case SIPHON -> " a pulse to each, half healed back";
                                        case CONTAGION -> " a second for 8 s";
                                        case SPIRIT_WOLVES -> " a bite";
                                        case LIGHTBRAND -> " extra per weapon hit";
                                        case EYE_OF_WINTER -> " per shard";
                                        case ORB_OF_STORMS -> " per strike";
                                        case BONESTORM -> " per spike";
                                        case SPARK -> " per spark";
                                        case FROSTBOLT -> " per pierce, 75% in the terrain burst";
                                        case EMBER_FUSILLADE -> " per ember";
                                        case FROST_BOMB -> " in the burst, 25% each pulse";
                                        case FLAME_WALL -> " each second inside the wall";
                                        case POOR_MANS_ROSE -> " at the center of the blast";
                                        case GUANYIN -> " per palm";
                                        case RUNIC_ORBIT -> " per orb";
                                        case SUN_CHARIOT ->
                                            " to each it runs down, half as much again when fast, and double when it explodes";
                                        default -> "";
                                    })
                            .withStyle(ChatFormatting.RED);
            };
            // Long lines wrap, keeping the line's colour on every piece.
            for (String line : wrap(powerLine.getString()))
                out.accept(Component.literal(line).withStyle(powerLine.getStyle()));
        }
        int[] chosen = SpellUpgrades.chosen(stack);
        double mana = spell.mana * Math.max(.1, 1 + SpellUpgrades.total(spell, chosen, SpellUpgrades.Stat.COST));
        double cooldown = spell.cooldownTicks
                * Math.max(.1, 1 + SpellUpgrades.total(spell, chosen, SpellUpgrades.Stat.COOLDOWN))
                / 20.0;
        String manaText = trim(Math.round(mana * 10) / 10.0) + " mana";
        String costLine = switch (spell) {
            case GUANYIN -> "No upfront mana cost  ·  No cooldown";
            case POOR_MANS_ROSE -> manaText + "  ·  8 min cooldown";
            default -> manaText + "  ·  " + trim(Math.round(cooldown * 100) / 100.0) + " s base cooldown";
        };
        out.accept(Component.literal(costLine).withStyle(ChatFormatting.BLUE));
        if (spell == Spell.GUANYIN)
            out.accept(Component.literal(
                            Guanyin.UPKEEP_PER_SECOND + " mana/s  ·  " + Guanyin.PALM_MANA + " mana per palm (base)")
                    .withStyle(ChatFormatting.BLUE));
        if (spell == Spell.SUN_CHARIOT)
            out.accept(
                    Component.literal(SunChariot.MANA + " mana/s riding  ·  " + SunChariot.FAST_MANA + " mana/s fast")
                            .withStyle(ChatFormatting.BLUE));
        TomeAwakening.tooltip(stack, out);
        SpellUpgrades.tooltip(stack, out);
        out.accept(Component.literal(
                        switch (spell) {
                            case BONESTORM -> "Off hand + staff: hold and release";
                            case POOR_MANS_ROSE -> "Cast with a staff and keep it equipped";
                            case GUANYIN -> "Hold cast to channel";
                            default -> "Off hand + staff: right-click to cast";
                        })
                .withStyle(ChatFormatting.DARK_GRAY));
        Player viewer = viewerPlayer == null ? null : viewerPlayer.get();
        if (spell == Spell.SOULS && viewer != null)
            for (Component line : Souls.tooltip(viewer, stack)) out.accept(line);
    }

    /** Tooltip lines wider than this many characters wrap: vanilla never wraps them, and at large GUI scales they run off screen. */
    static final int WRAP = 40;

    /** {@code text} split at spaces into lines of at most {@link #WRAP} characters (a longer single word stays whole). */
    static List<String> wrap(String text) {
        List<String> lines = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String word : text.split(" ")) {
            if (cur.length() > 0 && cur.length() + 1 + word.length() > WRAP) {
                lines.add(cur.toString());
                cur.setLength(0);
            }
            if (cur.length() > 0) cur.append(' ');
            cur.append(word);
        }
        if (cur.length() > 0) lines.add(cur.toString());
        return lines;
    }

    private static String oneDecimal(double v) {
        return String.format(Locale.ROOT, "%.1f", v).replace(".0", "");
    }

    private static String trim(double v) {
        return v == Math.floor(v)
                ? String.valueOf((long) v)
                : String.format(Locale.ROOT, "%.2f", v).replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    // ---------------------------------------------------------------- loot

    /** Any droppable tome, every tier open (tests, and sources with no tier of their own). */
    public static ItemStack roll(RandomSource random) {
        return roll(random, 5);
    }

    /**
     * A tome from a source of power tier {@code maxTier} (owner, 2026-11-18): only spells of that tier or below, each
     * weighted by its own tier ({@link Spell#dropWeight}), so a tier-1 zombie never drops a tier-2 spell and the
     * strongest spells stay rare even where they can drop.
     */
    public static ItemStack roll(RandomSource random, int maxTier) {
        return rollUnowned(random, maxTier, false, Set.of());
    }

    static ItemStack rollTier(RandomSource random, int tier) {
        return rollUnowned(random, tier, true, Set.of());
    }

    /** A boss tries its own tier first, then lower tiers if the player owns every eligible tome at that tier. */
    static ItemStack rollUnowned(RandomSource random, int maxTier, boolean highest, ServerPlayer player) {
        return rollUnowned(random, maxTier, highest, ownedSpells(player));
    }

    static Set<Spell> ownedSpells(ServerPlayer player) {
        var owned = EnumSet.noneOf(Spell.class);
        if (player != null)
            for (var item : LightShop.ownedGearAndTomes(player)) {
                var spell = spellOf(item);
                if (spell != null) owned.add(spell);
            }
        return owned;
    }

    static ItemStack rollUnowned(RandomSource random, int maxTier, boolean highest, Set<Spell> owned) {
        int minTier = 1;
        if (highest)
            for (var spell : Spell.values())
                if (spell.tier <= maxTier && spell.dropWeight > 0 && !owned.contains(spell))
                    minTier = Math.max(minTier, spell.tier);
        int total = 0;
        for (Spell spell : Spell.values())
            if (spell.tier >= minTier && spell.tier <= maxTier && !owned.contains(spell)) total += spell.dropWeight;
        if (total == 0) return ItemStack.EMPTY;
        int pick = random.nextInt(total);
        for (Spell spell : Spell.values()) {
            if (spell.tier < minTier || spell.tier > maxTier || owned.contains(spell)) continue;
            pick -= spell.dropWeight;
            if (pick < 0) return new ItemStack(ModItems.TOMES.get(spell));
        }
        return ItemStack.EMPTY;
    }

    /** A tier 5 (Mythic) tome: one {@code player} lacks if any is left, else any (a world boss's reward). */
    static ItemStack mythic(RandomSource random, ServerPlayer player) {
        var fresh = rollUnowned(random, 5, true, ownedSpells(player));
        var spell = fresh.isEmpty() ? null : spellOf(fresh);
        return spell != null && spell.tier == 5 ? fresh : rollTier(random, 5);
    }

    /** Restrict the weighted chest roll to tomes the opener does not own. */
    record Unowned(Spell spell) implements LootItemCondition {
        static final MapCodec<Unowned> CODEC =
                Codec.STRING.xmap(Spell::valueOf, Spell::name).fieldOf("spell").xmap(Unowned::new, Unowned::spell);
        private static final ThreadLocal<WeakHashMap<LootContext, Set<Spell>>> OWNED =
                ThreadLocal.withInitial(WeakHashMap::new);

        @Override
        public MapCodec<? extends LootItemCondition> codec() {
            return CODEC;
        }

        @Override
        public boolean test(LootContext context) {
            return !(context.getOptional(LootContextParams.THIS_ENTITY) instanceof ServerPlayer player)
                    || !OWNED.get()
                            .computeIfAbsent(context, ignored -> ownedSpells(player))
                            .contains(spell);
        }
    }

    /** Every chest loot table gets one roll at TOME_CHEST_CHANCE, weighted like monster drops. */
    static void initLoot() {
        Registry.register(BuiltInRegistries.LOOT_CONDITION_TYPE, ModItems.id("unowned_tome"), Unowned.CODEC);
        LootTableEvents.MODIFY.register((key, builder, source, registries) -> {
            if (!key.identifier().getPath().startsWith("chests/")) return;
            ((FabricLootTableBuilder) builder).pool(chestPool(registries));
            ((FabricLootTableBuilder) builder).pool(shardPool(registries));
        });
    }

    /** Dark shards for the Cleanse: one roll per chest at SHARD_CHEST_CHANCE, one to SHARD_CHEST_MAX shards. */
    static LootPool shardPool(HolderLookup.Provider registries) {
        RegistryOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, registries);
        JsonObject count = new JsonObject();
        count.addProperty("type", "minecraft:uniform");
        count.addProperty("min", 1);
        count.addProperty("max", Balance.SHARD_CHEST_MAX);
        JsonObject setCount = new JsonObject();
        setCount.addProperty("function", "minecraft:set_count");
        setCount.add("count", count);
        JsonArray functions = new JsonArray();
        functions.add(setCount);
        JsonObject entry = new JsonObject();
        entry.addProperty("type", "minecraft:item");
        entry.addProperty("name", Lightborn.MOD_ID + ":dark_shard");
        entry.add("functions", functions);
        JsonArray entries = new JsonArray();
        entries.add(entry);
        JsonObject pool = new JsonObject();
        pool.addProperty("rolls", 1);
        pool.add("condition", ChestLootRoll.json("dark_shard", Balance.SHARD_CHEST_CHANCE));
        pool.add("entries", entries);
        return LootPool.CODEC.parse(ops, pool).getOrThrow();
    }

    static LootPool chestPool(HolderLookup.Provider registries) {
        RegistryOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, registries);
        JsonArray entries = new JsonArray();
        for (Spell s : Spell.values()) {
            if (s.dropWeight == 0) continue;
            JsonObject entry = new JsonObject();
            entry.addProperty("type", "minecraft:item");
            entry.addProperty("name", Lightborn.MOD_ID + ":" + s.tomeId());
            entry.addProperty("weight", s.dropWeight);
            JsonObject unowned = new JsonObject();
            unowned.addProperty("type", "lightborn:unowned_tome");
            unowned.addProperty("spell", s.name());
            entry.add("condition", unowned);
            entries.add(entry);
        }
        JsonObject chance = ChestLootRoll.json("tome", Balance.TOME_CHEST_CHANCE);
        JsonObject pool = new JsonObject();
        pool.addProperty("rolls", 1);
        pool.add("condition", chance);
        pool.add("entries", entries);
        return LootPool.CODEC.parse(ops, pool).getOrThrow();
    }
}
