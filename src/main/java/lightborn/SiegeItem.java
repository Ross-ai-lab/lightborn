package lightborn;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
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

    final SiegeTower.Kind tower;
    /** Its place in the hotbar. */
    final int slot;

    private final String about;

    private SiegeItem(Properties props, SiegeTower.Kind tower, int slot, String about) {
        super(props);
        this.tower = tower;
        this.slot = slot;
        this.about = about;
    }

    /** The Light it takes to use, for the hotbar's price tags; 0 for the tools. */
    public int cost() {
        return tower == null ? 0 : tower.cost;
    }

    static void init() {
        var kinds = SiegeTower.Kind.values();
        for (int i = 0; i < kinds.length; i++) register(kinds[i].id(), kinds[i], i + 1, kinds[i].about);
        HAMMER = register("castle_hammer", null, 7, "Upgrades and mends a tower. Sneak to sell it.");
        HORN = register("castle_horn", null, 8, "Calls the next wave.");
    }

    /** Kept out of the mod's item list: they exist only in the castle, so in no collection and no loot. */
    private static SiegeItem register(String name, SiegeTower.Kind tower, int slot, String about) {
        var key = ResourceKey.create(Registries.ITEM, ModItems.id(name));
        var item = new SiegeItem(new Item.Properties().stacksTo(1).setId(key), tower, slot, about);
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
            out.accept(Component.literal(tower.cost + " Light").withStyle(ChatFormatting.AQUA));
            out.accept(Component.literal(tower.lane ? "Goes in a lane" : "Goes up on the ramparts")
                    .withStyle(ChatFormatting.DARK_GREEN));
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
        p.getCooldowns().addCooldown(stack, 6);
        boolean done = tower != null
                ? siege.place(p, tower)
                : this == HAMMER ? siege.hammer(p, p.isShiftKeyDown()) : siege.begin(p);
        return done ? InteractionResult.SUCCESS_SERVER : InteractionResult.FAIL;
    }
}
