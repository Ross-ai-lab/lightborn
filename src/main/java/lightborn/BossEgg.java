package lightborn;

import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;

/** An egg for a named encounter. Vanilla entity data alone would only spawn its mob body. */
final class BossEgg extends SpawnEggItem {
    @FunctionalInterface
    private interface EncounterSpawner {
        boolean spawn(ServerLevel level, BlockPos feet, Player player);
    }

    private final String title;
    private final Supplier<EntityType<?>> body;
    private final EncounterSpawner spawner;

    BossEgg(Properties properties, BossKind boss) {
        this(
                properties,
                boss.title,
                boss::body,
                (level, feet, player) -> Bosses.spawn(level, feet, Bosses.Encounter.normal(boss)) != null);
    }

    BossEgg(Properties properties, StoryBosses.Kind boss) {
        this(
                properties,
                boss.title,
                boss::body,
                (level, feet, player) ->
                        player instanceof ServerPlayer serverPlayer && StoryBosses.spawnTest(serverPlayer, feet, boss));
    }

    private BossEgg(Properties properties, String title, Supplier<EntityType<?>> body, EncounterSpawner spawner) {
        super(properties);
        this.title = title;
        this.body = body;
        this.spawner = spawner;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (!body.get().canSpawn(context.getLevel())) return InteractionResult.FAIL;
        if (!(context.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;

        BlockPos clicked = context.getClickedPos();
        BlockPos feet =
                level.getBlockState(clicked).getCollisionShape(level, clicked).isEmpty()
                        ? clicked
                        : clicked.relative(context.getClickedFace());
        if (!spawner.spawn(level, feet, context.getPlayer())) {
            if (context.getPlayer() instanceof ServerPlayer player) {
                player.sendOverlayMessage(Component.translatable("message.lightborn.boss_egg_needs_space", title));
            }
            return InteractionResult.FAIL;
        }

        context.getItemInHand().consume(1, context.getPlayer());
        level.gameEvent(context.getPlayer(), GameEvent.ENTITY_PLACE, feet);
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        return InteractionResult.PASS;
    }
}
