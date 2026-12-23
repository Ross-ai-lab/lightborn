package lightborn;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

/**
 * What a player keeps from every {@link Siege}, won or lost, as in Dungeon Defenders (owner, 2026-12-23: "Keep
 * everything, level up"): experience from every monster and wave, and a point for each level to put into a skill.
 */
public final class CastleLevels {
    private CastleLevels() {}

    /** Where a point can go. The first five help every tower of the castle, the others the player who chose them. */
    public enum Skill {
        POWER("Strong Towers", "Towers hit 4% harder", "blaze_powder"),
        HASTE("Fast Towers", "Towers strike 3% faster", "sugar"),
        SIGHT("Far Sight", "Towers reach 2% further", "spyglass"),
        STURDY("Thick Walls", "Towers take 4% less damage", "bricks"),
        ROOM("More Room", "3 more space for towers", "scaffolding"),
        PURSE("Full Purse", "Start a game with 20 more Light", "amethyst_shard"),
        MAGIC("Strong Spells", "Your spells hit 6% harder", "enchanted_book"),
        MANA("Deep Mana", "15 more mana", "lapis_lazuli"),
        LIFE("Big Heart", "1 more heart", "golden_apple"),
        SPEED("Quick Feet", "You run 3% faster", "feather");
        public final String label, each, icon;

        Skill(String label, String each, String icon) {
            this.label = label;
            this.each = each;
            this.icon = icon;
        }
    }

    /** The most points one skill takes. */
    public static final int MOST = 10;

    private static final AttachmentType<Integer> XP = AttachmentRegistry.<Integer>create(
            ModItems.id("siege_xp"),
            b -> b.persistent(Codec.INT)
                    .copyOnDeath()
                    .syncWith(ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.targetOnly()));
    private static final AttachmentType<List<Integer>> RANKS = AttachmentRegistry.<List<Integer>>create(
            ModItems.id("siege_skills"),
            b -> b.persistent(Codec.INT.listOf())
                    .copyOnDeath()
                    .syncWith(ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), AttachmentSyncPredicate.targetOnly()));

    static void init() {}

    public static int xp(Player p) {
        Integer xp = p.getAttached(XP);
        return xp == null ? 0 : xp;
    }

    /** What the step from this level to the next one asks. */
    public static int step(int level) {
        return 120 + 60 * (level - 1);
    }

    public static int level(int xp) {
        int level = 1;
        while (xp >= step(level)) xp -= step(level++);
        return level;
    }

    /** What is gathered of the present step. */
    public static int into(int xp) {
        int level = 1;
        while (xp >= step(level)) xp -= step(level++);
        return xp;
    }

    public static int rank(Player p, Skill skill) {
        var ranks = p.getAttached(RANKS);
        return ranks == null || skill.ordinal() >= ranks.size() ? 0 : ranks.get(skill.ordinal());
    }

    /** Points not spent yet. */
    public static int points(Player p) {
        int spent = 0;
        for (var s : Skill.values()) spent += rank(p, s);
        return Math.min(level(xp(p)) - 1, MOST * Skill.values().length) - spent;
    }

    /** Puts a point into a skill; false when there is none or it is full. */
    static boolean learn(ServerPlayer p, Skill skill) {
        if (points(p) < 1 || rank(p, skill) >= MOST) return false;
        set(p, s -> rank(p, s) + (s == skill ? 1 : 0));
        p.level().playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, .5f, 1.6f);
        return true;
    }

    /** Takes every point back, free of charge. */
    static void forget(ServerPlayer p) {
        set(p, s -> 0);
        p.level().playSound(null, p.blockPosition(), SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, .6f, 1.2f);
    }

    private static void set(ServerPlayer p, ToIntFunction<Skill> rank) {
        var ranks = new ArrayList<Integer>();
        for (var s : Skill.values()) ranks.add(rank.applyAsInt(s));
        p.setAttached(RANKS, List.copyOf(ranks));
        apply(p);
    }

    /** Experience for a monster or a wave; a new level is told at once. */
    static void gain(ServerPlayer p, double amount) {
        // The part of a point left over is given by chance, so nothing small is lost.
        int whole = Mth.floor(amount + p.getRandom().nextDouble());
        if (whole <= 0) return;
        int before = level(xp(p));
        p.setAttached(XP, xp(p) + whole);
        int now = level(xp(p));
        if (now == before) return;
        p.sendSystemMessage(Component.literal("Castle level " + now + ". ")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                .append(Component.literal("Press B to choose a skill.")
                        .withStyle(s -> s.withColor(ChatFormatting.WHITE).withBold(false))));
        p.level().playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1, .9f);
        p.level().sendParticles(ParticleTypes.TOTEM_OF_UNDYING, p.getX(), p.getY() + 1, p.getZ(), 40, .4, .8, .4, .25);
    }

    /** What the player's own skills do to the player. */
    static void apply(ServerPlayer p) {
        lend(p, ModAttributes.SPELL_POWER, .06 * rank(p, Skill.MAGIC), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        lend(p, ModAttributes.MAX_MANA, 15 * rank(p, Skill.MANA), AttributeModifier.Operation.ADD_VALUE);
        lend(p, Attributes.MAX_HEALTH, 2 * rank(p, Skill.LIFE), AttributeModifier.Operation.ADD_VALUE);
        lend(p, Attributes.MOVEMENT_SPEED, .03 * rank(p, Skill.SPEED), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
    }

    private static void lend(ServerPlayer p, Holder<Attribute> what, double amount, AttributeModifier.Operation how) {
        var a = p.getAttribute(what);
        if (a == null) return;
        var id = ModItems.id("castle_skill");
        var had = a.getModifier(id);
        if (had != null && had.amount() == amount) return;
        a.removeModifier(id);
        if (amount != 0) a.addTransientModifier(new AttributeModifier(id, amount, how));
    }
}
