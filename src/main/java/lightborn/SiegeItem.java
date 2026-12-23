package lightborn;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/** What the player holds in the {@link Siege}: a plan for each tower, the hammer and the war horn. */
public final class SiegeItem extends Item {
    static final List<SiegeItem> ALL = new ArrayList<>();
    static SiegeItem HAMMER, HORN;

    public final SiegeTower.Kind tower;
    private final String about;

    private SiegeItem(Properties props, SiegeTower.Kind tower, String about) {
        super(props);
        this.tower = tower;
        this.about = about;
    }

    /** The one for a tower. */
    public static SiegeItem of(SiegeTower.Kind kind) {
        return ALL.get(kind.ordinal());
    }

    /** What belongs in a hotbar slot, 1 to 8: six towers, the hammer, the horn. */
    static SiegeItem at(List<SiegeTower.Kind> plans, int slot) {
        return slot == 8 ? HORN : slot == 7 ? HAMMER : of(plans.get(slot - 1));
    }

    /** The build menu's choice: this tower into that hotbar slot. */
    public record Pick(int slot, int kind) implements CustomPacketPayload {
        public static final Type<Pick> TYPE = new Type<>(ModItems.id("castle_pick"));
        static final StreamCodec<RegistryFriendlyByteBuf, Pick> CODEC = StreamCodec.composite(
                        ByteBufCodecs.VAR_INT, Pick::slot, ByteBufCodecs.VAR_INT, Pick::kind, Pick::new)
                .cast();

        @Override
        public Type<Pick> type() {
            return TYPE;
        }
    }

    /** The Light it takes to use, for the hotbar's price tags; 0 for the tools. */
    public int cost() {
        return tower == null ? 0 : tower.cost;
    }

    static void init() {
        var kinds = SiegeTower.Kind.values();
        for (var kind : kinds) register(kind.id(), kind, kind.about);
        HAMMER = register("castle_hammer", null, "Upgrades and mends a tower. Sneak to sell it.");
        HORN = register("castle_horn", null, "Calls the next wave.");
        PayloadTypeRegistry.serverboundPlay().register(Pick.TYPE, Pick.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Pick.TYPE, (packet, ctx) -> {
            var siege = Siege.current();
            if (siege == null || packet.kind() < 0 || packet.kind() >= kinds.length) return;
            siege.plan(ctx.player(), packet.slot(), kinds[packet.kind()]);
        });
    }

    /** Kept out of the mod's item list: they exist only in the castle, so in no collection and no loot. */
    private static SiegeItem register(String name, SiegeTower.Kind tower, String about) {
        var key = ResourceKey.create(Registries.ITEM, ModItems.id(name));
        var item = new SiegeItem(new Item.Properties().stacksTo(1).setId(key), tower, about);
        Registry.register(BuiltInRegistries.ITEM, key, item);
        ALL.add(item);
        return item;
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            TooltipContext context,
            TooltipDisplay display,
            Consumer<Component> out,
            TooltipFlag flag) {
        out.accept(Component.literal(about).withStyle(ChatFormatting.GRAY));
        if (tower != null) {
            out.accept(Component.literal(tower.cost + " Light, " + tower.units + " space")
                    .withStyle(ChatFormatting.AQUA));
            out.accept(
                    Component.literal(tower.hero.label + " · " + tower.sort()).withStyle(ChatFormatting.DARK_GREEN));
        }
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (!(player instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
        var siege = Siege.current();
        if (siege == null || !CrystalCastle.on(level)) {
            SpellKit.say(p, "This only works in the Crystal Castle");
            return InteractionResult.FAIL;
        }
        var stack = p.getItemInHand(hand);
        if (p.getCooldowns().isOnCooldown(stack)) return InteractionResult.FAIL;
        // Held down, it asks again every few ticks: once a click is enough.
        p.getCooldowns().addCooldown(stack, tower != null && tower.aimed() ? 8 : 6);
        boolean done = tower != null
                ? siege.place(p, tower)
                : this == HAMMER ? siege.hammer(p, p.isShiftKeyDown()) : siege.begin(p);
        return done ? InteractionResult.SUCCESS_SERVER : InteractionResult.FAIL;
    }
}
