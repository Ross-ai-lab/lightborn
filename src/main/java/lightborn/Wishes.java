package lightborn;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.portal.TeleportTransition;

/**
 * What the Lamp of Wonders grants: three wishes, and each one spent comes back after three days. The genie does nothing
 * that a player could not reach without him, only at once.
 */
public final class Wishes {
    private Wishes() {}

    public enum Wish {
        RICHES("Riches", "12 Sparks and a Legendary piece of gear", 0xFFFFD86B),
        POWER("Power", "Spells cost no mana for a minute", 0xFFB98BFF),
        LIFE("Life", "Full health and 10 golden hearts", 0xFFFF7A8A),
        PEACE("Peace", "Monsters near you turn to sand", 0xFF9CF0B4),
        HOME("Home", "Straight back to your bed", 0xFF8FD8FF);
        public final String label, words;
        public final int hue;

        Wish(String label, String words, int hue) {
            this.label = label;
            this.words = words;
            this.hue = hue;
        }
    }

    public static final int MANY = 3;
    /** Ticks until a spent wish comes back: three days. */
    static final int REST = 72000;

    static final int POWER_FOR = 1200;

    private static final AttachmentType<List<Long>> SPENT = AttachmentRegistry.create(
            ModItems.id("wishes_spent"), b -> b.persistent(Codec.LONG.listOf()).copyOnDeath());
    private static final java.util.Map<java.util.UUID, Long> POWERED = new java.util.HashMap<>();

    /** To the client: show the wishes. {@code minutes} until the next one comes back. */
    public record Open(int left, int minutes) implements CustomPacketPayload {
        public static final Type<Open> TYPE = new Type<>(ModItems.id("wishes_open"));
        static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.composite(
                        ByteBufCodecs.VAR_INT, Open::left, ByteBufCodecs.VAR_INT, Open::minutes, Open::new)
                .cast();

        @Override
        public Type<Open> type() {
            return TYPE;
        }
    }

    public record Make(int wish) implements CustomPacketPayload {
        public static final Type<Make> TYPE = new Type<>(ModItems.id("wish_make"));
        static final StreamCodec<RegistryFriendlyByteBuf, Make> CODEC = StreamCodec.composite(
                        ByteBufCodecs.VAR_INT, Make::wish, Make::new)
                .cast();

        @Override
        public Type<Make> type() {
            return TYPE;
        }
    }

    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(Open.TYPE, Open.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Make.TYPE, Make.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Make.TYPE, (packet, ctx) -> {
            var all = Wish.values();
            if (packet.wish() >= 0 && packet.wish() < all.length) grant(ctx.player(), all[packet.wish()]);
        });
    }

    private static List<Long> spent(ServerPlayer p) {
        long now = p.level().getGameTime();
        var out = new ArrayList<>(p.getAttachedOrElse(SPENT, List.of()));
        out.removeIf(t -> now - t >= REST || t > now);
        return out;
    }

    static int left(ServerPlayer p) {
        return MANY - spent(p).size();
    }

    static void rub(ServerPlayer p) {
        var spent = spent(p);
        long next = spent.stream()
                .mapToLong(t -> t + REST - p.level().getGameTime())
                .min()
                .orElse(0);
        smoke(p, ParticleTypes.SOUL_FIRE_FLAME);
        p.level()
                .playSound(null, p.blockPosition(), SoundEvents.ILLUSIONER_PREPARE_MIRROR, SoundSource.PLAYERS, 1, .8f);
        ServerPlayNetworking.send(p, new Open(MANY - spent.size(), (int) Math.ceil(next / 1200.0)));
    }

    /** A twist of blue smoke that climbs out of the lamp. */
    private static void smoke(ServerPlayer p, ParticleOptions of) {
        var look = p.getLookAngle().multiply(1, 0, 1).normalize().scale(1.6);
        for (int i = 0; i < 40; i++) {
            double a = i * .55, r = .1 + i * .018;
            p.level()
                    .sendParticles(
                            of,
                            p.getX() + look.x + Math.cos(a) * r,
                            p.getY() + .5 + i * .06,
                            p.getZ() + look.z + Math.sin(a) * r,
                            1,
                            .02,
                            .02,
                            .02,
                            .002);
        }
    }

    static boolean grant(ServerPlayer p, Wish wish) {
        if (!Relics.carries(p, Relics.LAMP) || !p.isAlive()) return false;
        var spent = spent(p);
        if (spent.size() >= MANY) {
            SpellKit.say(p, "The genie sleeps. Let him rest");
            return false;
        }
        var level = p.level();
        switch (wish) {
            case RICHES -> {
                give(p, new ItemStack(ModItems.SPARK, 12));
                var tier = OreTiers.pick(level.getRandom(), p, 3);
                if (tier != null) give(p, LootRoller.roll(level.getRandom(), tier, LootRoller.Rarity.LEGENDARY));
            }
            case POWER -> POWERED.put(p.getUUID(), level.getGameTime() + POWER_FOR);
            case LIFE -> {
                p.setHealth(p.getMaxHealth());
                for (var e : List.copyOf(p.getActiveEffects()))
                    if (!e.getEffect().value().isBeneficial()) p.removeEffect(e.getEffect());
                p.clearFire();
                p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 6000, 4));
            }
            case PEACE -> {
                for (var m :
                        level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(32), m -> m instanceof Enemy)) {
                    if (Lightborn.isBoss(m) || m.getMaxHealth() > 100 || m.hasCustomName()) continue;
                    level.sendParticles(
                            new net.minecraft.core.particles.BlockParticleOption(
                                    ParticleTypes.BLOCK,
                                    net.minecraft.world.level.block.Blocks.SAND.defaultBlockState()),
                            m.getX(),
                            m.getY() + m.getBbHeight() / 2,
                            m.getZ(),
                            50,
                            m.getBbWidth() / 3,
                            m.getBbHeight() / 3,
                            m.getBbWidth() / 3,
                            .02);
                    m.discard();
                }
            }
            case HOME -> {
                p.stopRiding();
                p.teleport(p.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING));
                p.resetFallDistance();
            }
        }
        spent.add(level.getGameTime());
        p.setAttached(SPENT, List.copyOf(spent));
        smoke(p, ParticleTypes.END_ROD);
        int more = MANY - spent.size();
        SpellKit.say(
                p,
                wish.label + ", as you wish. "
                        + (more == 0 ? "He sleeps now" : more == 1 ? "One wish left" : more + " wishes left"));
        p.level().playSound(null, p.blockPosition(), SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.PLAYERS, 1.2f, .7f);
        p.level().playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, .7f, .7f);
        return true;
    }

    private static void give(ServerPlayer p, ItemStack stack) {
        if (!p.getInventory().add(stack)) p.spawnAtLocation(p.level(), stack);
    }

    static void tick(ServerPlayer p) {
        Long until = POWERED.get(p.getUUID());
        if (until == null) return;
        if (p.level().getGameTime() > until) {
            POWERED.remove(p.getUUID());
            SpellKit.say(p, "The genie's power fades");
            return;
        }
        Progression.setMana(p, (float) Progression.maxMana(p));
        if (p.tickCount % 4 == 0)
            p.level().sendParticles(ParticleTypes.WITCH, p.getX(), p.getY() + .2, p.getZ(), 1, .4, .1, .4, 0);
    }

    static void clear() {
        POWERED.clear();
    }
}
