package lightborn;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Boss rewards and their powers. Trophy collection and first-kill history are independent. */
public final class BossTrophies {
    private BossTrophies() {}

    static boolean awardKill(ServerPlayer player, LivingEntity boss, Bosses.Encounter encounter, ServerLevel level) {
        var history = player.getAttachedOrElse(ModData.BOSS_KILLS, List.of());
        boolean first = !history.contains(encounter.kind());
        boolean owed =
                first || encounter.revenge().isPresent() || level.getRandom().nextDouble() < Balance.BOSS_TROPHY_REPEAT;
        boolean awarded = owed && dropTrophy(boss, level, player);
        if (first) BossHeads.dropFirstKillHead(boss, encounter.kind(), level, player);
        if (first && awarded) {
            var updated = new ArrayList<>(history);
            updated.add(encounter.kind());
            player.setAttached(ModData.BOSS_KILLS, List.copyOf(updated));
        }
        return awarded;
    }

    static boolean dropTrophy(LivingEntity boss, ServerLevel level, ServerPlayer fallback) {
        ItemStack trophy;
        var rarity = LootRoller.Rarity.LEGENDARY;
        var tier = fallback == null ? null : OreTiers.pick(level.getRandom(), fallback, OreTiers.BOSS);
        if (tier == null) trophy = new ItemStack(Items.DIAMOND, 3);
        else {
            rarity = LootRoller.combatRarity(level.getRandom(), rarity);
            trophy = LootRoller.roll(level.getRandom(), tier, rarity);
        }
        var drop = boss.spawnAtLocation(level, trophy);
        LootBeams.onDrop(drop, rarity);
        return drop != null || (fallback != null && fallback.getInventory().add(trophy));
    }

    /** Boots with Web Walker in use (Upgrade Gear, boots tier II) pass through cobwebs at full speed. */
    public static boolean webWalker(Entity entity) {
        return entity instanceof LivingEntity living && LightGearPerks.webWalker(living);
    }

    public static boolean concealed(Entity entity) {
        return entity instanceof ServerPlayer player
                && player.level().getGameTime() < player.getAttachedOrElse(ModData.ECLIPSE_UNTIL, 0L);
    }

    /** Ends Eclipse: striking anything does (owner, 2026-11-22); building, mining and the rest do not. */
    static void reveal(ServerPlayer player) {
        player.setAttached(ModData.ECLIPSE_UNTIL, 0L);
        player.removeEffect(MobEffects.INVISIBILITY);
        if (player.level() instanceof ServerLevel level)
            level.sendParticles(
                    ParticleTypes.SOUL, player.getX(), player.getY() + 1, player.getZ(), 20, .3, .6, .3, .05);
    }

    static void eclipse(ServerLevel level, ServerPlayer player) {
        int duration = SpellUpgrades.scaleInt(Spell.ECLIPSE, SpellUpgrades.Stat.DURATION, Balance.ECLIPSE_TICKS);
        player.setAttached(ModData.ECLIPSE_UNTIL, level.getGameTime() + duration);
        player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, duration, 0, false, false, true));
        if (SpellUpgrades.perk(player, Spell.ECLIPSE, "Night Runner"))
            player.addEffect(new MobEffectInstance(MobEffects.SPEED, duration, 1, false, false, true));
        if (SpellUpgrades.perk(player, Spell.ECLIPSE, "Dark Mend"))
            player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, duration, 0, false, false, true));
        for (Mob m : level.getEntitiesOfClass(
                Mob.class,
                player.getBoundingBox().inflate(Balance.HUNTER_FOLLOW_RANGE),
                m -> Monsters.isMonster(m) && m.getTarget() == player)) {
            m.setTarget(null);
            m.getNavigation().stop();
        }
        Bosses.ring(level, player.position(), 1.8, ParticleTypes.SOUL, 28);
        level.playSound(null, player.blockPosition(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 1, 0.8f);
    }
}
