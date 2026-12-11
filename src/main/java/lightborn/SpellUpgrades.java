package lightborn;

import static lightborn.SpellUpgrades.Stat.SPECIAL;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * Spell upgrades (owner, 2026-11-15; they replaced the passive skill tree). A tome set in the Chest of Light's red
 * Upgrade Spells tab is offered three tiers of upgrades, three nodes each; a node costs its tier's Sparks (10, 20, 40)
 * and a tier opens once a node of the tier above is bought. Any number of a tier's nodes can be bought, but one per
 * tier is in use at a time, and clicking a bought node switches to it for free (owner, 2026-11-17: this replaced the
 * Clear tome button). Upgrades belong to the spell, never to the character, and are written on that tome, so they
 * travel with it.
 * <p>
 * Every upgrade raises one {@link Stat} of its spell. The cast reads them through {@link CastContext}: the generic
 * stats (power, mana, cooldown, wear) in {@link Spells#cast}, the spell's own numbers (its radius, reach, count or
 * duration) where each spell computes them, and {@link Stat#SPECIAL} where the spell has a signature trick (the old
 * attunement perks: Felling drops the leaves, Skies calls a storm, and so on).
 */
public final class SpellUpgrades {
    private SpellUpgrades() {}

    /**
     * What an upgrade changes. Fractions scale the spell's base number (+0.25 = a quarter more, -0.3 = 30% less);
     * COUNT adds whole things (targets, projectiles, pierces); SPECIAL turns on the spell's signature trick; PERK is a
     * named new thing the spell does, read by {@link #perk}.
     */
    public enum Stat {
        POWER,
        COST,
        COOLDOWN,
        AREA,
        REACH,
        COUNT,
        DURATION,
        SPECIAL,
        PERK
    }

    public record Upgrade(String name, String text, Stat stat, double amount) {}

    public static final int TIERS = 3, CHOICES = 3;
    /** Sparks each tier costs. */
    public static final int[] TIER_COST = {10, 20, 40}; // owner, 2026-11-20

    /** On the tome: the node in use per tier, and a bit mask per tier of the nodes bought. */
    static final String KEY = "lightborn_upgrades", OWNED = "lightborn_upgrades_owned";
    /** Left on tomes by the retired Clear button's refund rule; removed when a tome is next written. */
    private static final String OLD_BY = "lightborn_upgraded_by";

    private static final Map<Spell, List<List<Upgrade>>> TABLE = UpgradeTables.build();

    /** The three tiers of three choices for a spell. */
    public static List<List<Upgrade>> tiers(Spell spell) {
        return TABLE.get(spell);
    }

    // ---------------------------------------------------------------- on the tome

    /** The choice kept in each tier of this tome ({@code -1} where none is). */
    public static int[] chosen(ItemStack tome) {
        int[] saved = tome.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                .copyTag()
                .getIntArray(KEY)
                .orElse(new int[0]);
        int[] out = {-1, -1, -1};
        for (int t = 0; t < TIERS && t < saved.length; t++)
            out[t] = saved[t] >= 0 && saved[t] < CHOICES ? saved[t] : -1;
        return out;
    }

    /**
     * The nodes bought on this tome, one bit mask per tier. The node in use always counts as bought, so a tome
     * upgraded before nodes could be switched reads right.
     */
    public static int[] owned(ItemStack tome) {
        int[] saved = tome.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                .copyTag()
                .getIntArray(OWNED)
                .orElse(new int[0]);
        int[] chosen = chosen(tome), out = new int[TIERS];
        for (int t = 0; t < TIERS; t++) {
            out[t] = (t < saved.length ? saved[t] : 0) & ((1 << CHOICES) - 1);
            if (chosen[t] >= 0) out[t] |= 1 << chosen[t];
        }
        return out;
    }

    public static boolean owns(int[] owned, int tier, int choice) {
        return (owned[tier] & 1 << choice) != 0;
    }

    /** Whether any node is in use on this tome. */
    public static boolean upgraded(ItemStack tome) {
        for (int c : chosen(tome)) if (c >= 0) return true;
        return false;
    }

    /** The upgrades kept on this tome, tier by tier. */
    public static List<Upgrade> kept(ItemStack tome) {
        Spell spell = TomeItem.spellOf(tome);
        if (spell == null) return List.of();
        int[] chosen = chosen(tome);
        var out = new ArrayList<Upgrade>();
        for (int t = 0; t < TIERS; t++)
            if (chosen[t] >= 0) out.add(tiers(spell).get(t).get(chosen[t]));
        return out;
    }

    /** The summed amount of one stat over the given choices. */
    static double total(Spell spell, int[] chosen, Stat stat) {
        if (spell == null || chosen == null) return 0;
        double sum = 0;
        for (int t = 0; t < TIERS; t++) {
            if (chosen[t] < 0) continue;
            var up = tiers(spell).get(t).get(chosen[t]);
            if (up.stat() == stat) sum += up.amount();
        }
        return sum;
    }

    /** Writes the nodes in use and the nodes bought on the tome. */
    public static void write(ItemStack tome, int[] chosen, int[] owned) {
        CustomData.update(DataComponents.CUSTOM_DATA, tome, (CompoundTag tag) -> {
            tag.putIntArray(KEY, chosen.clone());
            tag.putIntArray(OWNED, owned.clone());
            tag.remove(OLD_BY);
        });
    }

    /** Writes these nodes in use, each counted as bought (the tests' shortcut). */
    public static void write(ItemStack tome, int[] chosen) {
        int[] owned = new int[TIERS];
        for (int t = 0; t < TIERS; t++) if (chosen[t] >= 0) owned[t] = 1 << chosen[t];
        write(tome, chosen, owned);
    }

    // ---------------------------------------------------------------- during a cast

    /** The current cast's total for one stat of {@code spell}; 0 outside a cast of it. */
    static double sum(Spell spell, Stat stat) {
        var cast = CastContext.current();
        return cast == null || cast.spell() != spell ? 0 : total(spell, cast.upgrades(), stat);
    }

    /** {@code base} raised by the cast's upgrades of that stat (fractions), never below a tenth of it. */
    static double scale(Spell spell, Stat stat, double base) {
        return base * Math.max(.1, 1 + sum(spell, stat));
    }

    static int scaleInt(Spell spell, Stat stat, int base) {
        return (int) Math.round(scale(spell, stat, base));
    }

    /** {@code base} plus the cast's whole-number upgrades of that stat. */
    static int add(Spell spell, Stat stat, int base) {
        return base + (int) Math.round(sum(spell, stat));
    }

    /** Whether the cast's tome has the spell's signature upgrade. */
    static boolean special(Spell spell) {
        return sum(spell, SPECIAL) > 0;
    }

    /**
     * The nodes in use on each player's tome of each spell at their latest cast of it. Delayed effects (a meteor
     * landing, a thread pulsing, a wolf biting) read their perks here, long after the cast itself returned.
     */
    private static final Map<java.util.UUID, EnumMap<Spell, int[]>> ARMED =
            new java.util.concurrent.ConcurrentHashMap<>();

    static void armed(ServerPlayer p, Spell spell, int[] chosen) {
        ARMED.computeIfAbsent(p.getUUID(), k -> new EnumMap<>(Spell.class)).put(spell, chosen.clone());
    }

    /**
     * Whether {@code p}'s latest cast of {@code spell} had the perk called {@code name} in use. A name the spell does
     * not have is a coding slip, so it throws, and the self-test's casts catch it.
     */
    static boolean perk(ServerPlayer p, Spell spell, String name) {
        if (p == null) return false;
        var tiers = tiers(spell);
        for (int t = 0; t < TIERS; t++)
            for (int c = 0; c < CHOICES; c++)
                if (tiers.get(t).get(c).name().equals(name)) {
                    var cast = CastContext.current();
                    int[] chosen = cast != null && cast.player() == p && cast.spell() == spell
                            ? cast.upgrades()
                            : ARMED.getOrDefault(p.getUUID(), new EnumMap<>(Spell.class))
                                    .get(spell);
                    return chosen != null && chosen[t] == c;
                }
        throw new IllegalArgumentException(spell + " has no upgrade called " + name);
    }

    // ---------------------------------------------------------------- the chest tab

    /**
     * Why clicking this node does nothing, or null. A bought node switches in for free; a new one needs a node of the
     * tier above bought and its tier's Sparks.
     */
    public static String blockReason(int[] chosen, int[] owned, int tier, int choice, int sparks) {
        if (tier < 0 || tier >= TIERS || choice < 0 || choice >= CHOICES) return "No such upgrade";
        if (chosen[tier] == choice) return "Already in use";
        if (owns(owned, tier, choice)) return null;
        if (tier > 0 && owned[tier - 1] == 0) return "Buy a tier " + roman(tier - 1) + " upgrade first";
        if (sparks < TIER_COST[tier]) return "Needs " + TIER_COST[tier] + " Sparks";
        return null;
    }

    public static String roman(int tier) {
        return switch (tier) {
            case 0 -> "I";
            case 1 -> "II";
            default -> "III";
        };
    }

    public record Choose(BlockPos chest, int slot, int tier, int choice) implements CustomPacketPayload {
        public static final Type<Choose> TYPE = new Type<>(ModItems.id("upgrade_choose"));
        static final StreamCodec<RegistryFriendlyByteBuf, Choose> CODEC = StreamCodec.composite(
                        BlockPos.STREAM_CODEC,
                        Choose::chest,
                        ByteBufCodecs.VAR_INT,
                        Choose::slot,
                        ByteBufCodecs.VAR_INT,
                        Choose::tier,
                        ByteBufCodecs.VAR_INT,
                        Choose::choice,
                        Choose::new)
                .cast();

        @Override
        public Type<Choose> type() {
            return TYPE;
        }
    }

    static void init() {
        PayloadTypeRegistry.serverboundPlay().register(Choose.TYPE, Choose.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Choose.TYPE, (p, ctx) -> {
            if (LightShop.near(ctx.player(), p.chest())
                    && ChestStations.owned(ctx.player(), ChestStations.Station.SPELLS))
                choose(ctx.player(), p.slot(), p.tier(), p.choice());
        });
    }

    /** The tome at a {@link Spellstone#tomeAt} address: an inventory slot, or a slot in a carried Spellstone. */
    private static ItemStack tomeIn(ServerPlayer p, int slot) {
        var stack = Spellstone.tomeAt(p, slot);
        return TomeItem.spellOf(stack) == null ? ItemStack.EMPTY : stack;
    }

    /**
     * Clicks one node of the tome in that inventory slot: a bought node goes into use for free, a new one is bought for
     * its tier's Sparks and goes into use. Null when done.
     */
    static String choose(ServerPlayer p, int slot, int tier, int choice) {
        var tome = tomeIn(p, slot);
        if (tome.isEmpty()) return refuse(p, "Set a tome in the slot first.");
        int[] chosen = chosen(tome), owned = owned(tome);
        String reason = blockReason(chosen, owned, tier, choice, LightShop.sparks(p));
        if (reason != null) return refuse(p, reason);
        boolean switching = owns(owned, tier, choice);
        if (!switching && !LightShop.pay(p, TIER_COST[tier])) return refuse(p, "Needs " + TIER_COST[tier] + " Sparks");
        chosen[tier] = choice;
        owned[tier] |= 1 << choice;
        write(tome, chosen, owned);
        Spellstone.putTomeAt(p, slot, tome);
        p.level()
                .playSound(
                        null,
                        p.getX(),
                        p.getY(),
                        p.getZ(),
                        SoundEvents.ENCHANTMENT_TABLE_USE,
                        SoundSource.PLAYERS,
                        1f,
                        .8f + .2f * tier);
        var up = tiers(TomeItem.spellOf(tome)).get(tier).get(choice);
        p.sendOverlayMessage(
                Component.literal(up.name() + (switching ? " is in use again." : " is written on the tome."))
                        .withStyle(ChatFormatting.RED));
        return null;
    }

    private static String refuse(ServerPlayer p, String why) {
        p.sendOverlayMessage(Component.literal(why).withStyle(ChatFormatting.RED));
        return why;
    }

    /** Tooltip lines for a tome's kept upgrades. */
    static void tooltip(ItemStack tome, Consumer<Component> out) {
        var kept = kept(tome);
        if (kept.isEmpty()) return;
        int[] chosen = chosen(tome);
        int line = 0;
        for (int t = 0; t < TIERS; t++) {
            if (chosen[t] < 0) continue;
            var up = kept.get(line++);
            out.accept(Component.literal("✦ " + up.name() + ": ")
                    .withStyle(ChatFormatting.RED)
                    .append(Component.literal(up.text()).withStyle(ChatFormatting.GRAY)));
        }
    }
}
