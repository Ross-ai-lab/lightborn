package lightborn;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/**
 * A mage staff: right-click casts the spell of the tome in the off hand, or of the first slot of a {@link Spellstone} held
 * there. Updraft and Bonestorm gather their charge while held and cast on release or at full charge.
 * Holding the button repeats ordinary spells.
 */
public class StaffItem extends Item {
    /** A full Updraft charge: 1.5 s. Held that long, it throws at once. */
    public static final int UPDRAFT_CHARGE_TICKS = 30;

    public static int chargeTicks(Spell spell) {
        if (spell == Spell.UPDRAFT) return UPDRAFT_CHARGE_TICKS;
        if (spell == Spell.BONESTORM) return HexSpells.BONE_CHARGE_TICKS;
        return 0;
    }

    private static final int USE_FOREVER = 72_000;

    public StaffItem(Properties props) {
        super(props);
    }

    static boolean skipsCooldown(Player player) {
        return player.getMainHandItem().is(ModItems.CREATIVE_STAFF);
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            TooltipContext context,
            TooltipDisplay display,
            Consumer<Component> out,
            TooltipFlag flag) {
        if (stack.is(ModItems.CREATIVE_STAFF))
            out.accept(Component.literal("No spell cooldown").withStyle(ChatFormatting.LIGHT_PURPLE));
        var school = ModItems.staffSchool(stack.getItem());
        if (school != null)
            out.accept(Component.translatable(
                            "tooltip.lightborn.staff." + school.name().toLowerCase(java.util.Locale.ROOT),
                            Math.round(100 * ModItems.SCHOOL_STAFF_BONUS))
                    .withStyle(ChatFormatting.DARK_GREEN));
        if (stack.is(ModItems.BONECALLERS_STAFF))
            out.accept(Component.literal("15% of kills summon a skeleton for 30 s when Command has room")
                    .withStyle(ChatFormatting.DARK_GREEN));
        if (BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(ModItems.id("bone_staff")))
            out.accept(Component.literal("While carried: +2 Command").withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        ItemStack off = player.getOffhandItem();
        boolean stone = Spellstone.is(off);
        ItemStack tome = Spellstone.rightClick(player);
        if (TomeItem.spellOf(tome) == null) {
            // Off hand busy with something else (shield, torch): let that item act. Empty: say what is missing.
            if ((off.isEmpty() || stone) && player instanceof ServerPlayer sp) {
                sp.sendSystemMessage(
                        Component.literal(
                                        stone
                                                ? "Put a spell tome in the Spellstone's first slot"
                                                : "Hold a spell tome in your off hand to cast")
                                .withStyle(ChatFormatting.LIGHT_PURPLE),
                        true);
            }
            return stone ? InteractionResult.FAIL : InteractionResult.PASS;
        }
        if (chargeTicks(TomeItem.spellOf(tome)) > 0) {
            if (player.getCooldowns().isOnCooldown(tome) && !skipsCooldown(player)) return InteractionResult.FAIL;
            player.startUsingItem(hand);
            return InteractionResult.CONSUME;
        }
        if (player instanceof ServerPlayer sp) {
            if (!Spells.cast(sp, tome)) return InteractionResult.FAIL;
            if (stone) Spellstone.writeBack(sp, 0, tome);
            return InteractionResult.SUCCESS_SERVER;
        }
        return InteractionResult.SUCCESS;
    }

    private static Spell chargedSpell(LivingEntity e) {
        return e instanceof Player p ? TomeItem.spellOf(Spellstone.rightClick(p)) : null;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return chargeTicks(chargedSpell(entity)) > 0 ? USE_FOREVER : 0;
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack stack) {
        return ItemUseAnimation.NONE;
    }

    /** Animate the current charge and release it as soon as it fills. */
    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int left) {
        Spell spell = chargedSpell(entity);
        int duration = chargeTicks(spell);
        if (duration == 0) {
            entity.stopUsingItem();
            return;
        }
        int held = USE_FOREVER - left;
        if (level instanceof ServerLevel sl && entity instanceof ServerPlayer p) {
            if (spell == Spell.BONESTORM) HexSpells.previewBoneStaff(p, Spellstone.rightClick(p), held);
            else if (held % 3 == 0 && held <= duration) {
                float charge = Math.min(1f, held / (float) duration);
                Bosses.ring(
                        sl,
                        entity.position().add(0, .15, 0),
                        2.2 - 1.4 * charge,
                        ParticleTypes.SMALL_GUST,
                        6 + (int) (8 * charge));
                sl.playSound(
                        null,
                        entity.getX(),
                        entity.getY(),
                        entity.getZ(),
                        SoundEvents.BREEZE_INHALE,
                        SoundSource.PLAYERS,
                        .5f + .4f * charge,
                        .7f + .8f * charge);
            }
        }
        if (held >= duration) entity.releaseUsingItem();
    }

    @Override
    public boolean releaseUsing(ItemStack stack, Level level, LivingEntity entity, int left) {
        if (!(entity instanceof ServerPlayer p) || chargeTicks(chargedSpell(p)) == 0) return false;
        var tome = Spellstone.rightClick(p);
        HexSpells.cancelBoneCharge(p, 0);
        boolean cast = Spells.cast(p, tome, USE_FOREVER - left);
        if (cast) Spellstone.writeBack(p, 0, tome);
        return cast;
    }
}
