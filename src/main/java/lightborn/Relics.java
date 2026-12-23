package lightborn;

import com.mojang.serialization.Codec;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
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
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * The relics of the {@link MythPlaces}, each found in one place only: the Feather of Daedalus (jump again in the air),
 * the Golden Goose (lays Sparks), Excalibur (its light flies on), the Lamp of Wonders ({@link Wishes}) and the Eye of the
 * Sphinx (sight through walls). Feather, Goose and Eye work from anywhere in the inventory. Whoever has found all five is
 * sent the golden bridle of {@link Pegasus}.
 */
public final class Relics {
    private Relics() {}

    public static Item FEATHER, GOOSE, EXCALIBUR, LAMP, EYE, BRIDLE;

    /** Which of the five a player has ever held, a bit each: the fifth brings the {@link #BRIDLE}. */
    private static final AttachmentType<Integer> FOUND = AttachmentRegistry.create(
            ModItems.id("relics_found"), b -> b.persistent(Codec.INT).copyOnDeath());

    private static final int ALL = 31, CROWNED = 32;

    /** Ticks between two golden eggs, and the Sparks in one. */
    static final int LAYING = 6000, EGG = 2;

    static final int LIGHT_WAIT = 50, LIGHT_REACH = 16;
    static final float LIGHT_HARM = 12;

    private static final AttachmentType<Integer> BROOD = AttachmentRegistry.create(
            ModItems.id("goose_brood"), b -> b.persistent(Codec.INT).copyOnDeath());

    /** The client jumped in the air on the feather. */
    public record Flap() implements CustomPacketPayload {
        public static final Type<Flap> TYPE = new Type<>(ModItems.id("feather_flap"));
        public static final StreamCodec<FriendlyByteBuf, Flap> CODEC = StreamCodec.unit(new Flap());

        @Override
        public Type<Flap> type() {
            return TYPE;
        }
    }

    static void register() {
        FEATHER = ModItems.register(
                "daedalus_feather", Item::new, relic("Jump again in the air", "Works from anywhere in your inventory"));
        GOOSE = ModItems.register(
                "golden_goose",
                Item::new,
                relic("Lays " + EGG + " Sparks every 5 minutes", "Works from anywhere in your inventory"));
        EXCALIBUR = ModItems.register(
                "excalibur",
                Blade::new,
                relic("Right-click: a wave of light flies on", "and strikes all in its way")
                        .sword(ToolMaterial.NETHERITE, 4, -2.4f)
                        .component(DataComponents.UNBREAKABLE, net.minecraft.util.Unit.INSTANCE));
        LAMP = ModItems.register(
                "wonder_lamp", Lamp::new, relic("Right-click to rub it: three wishes", "Each comes back after 3 days"));
        EYE = ModItems.register(
                "sphinx_eye",
                Item::new,
                relic("Crouch to see creatures through walls", "Works from anywhere in your inventory"));
        BRIDLE = ModItems.register(
                "golden_bridle",
                Pegasus.Bridle::new,
                relic("Right-click to call Pegasus", "He gallops and flies where you look"));
        EventLoot.register();
        Wishes.register();
        PayloadTypeRegistry.serverboundPlay().register(Flap.TYPE, Flap.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Flap.TYPE, (packet, ctx) -> flap(ctx.player()));
    }

    private static Item.Properties relic(String... words) {
        return new Item.Properties()
                .stacksTo(1)
                .rarity(Rarity.EPIC)
                .fireResistant()
                .component(
                        DataComponents.LORE,
                        new ItemLore(List.of(words).stream()
                                .<Component>map(w -> Component.literal(w)
                                        .withStyle(s ->
                                                s.withColor(ChatFormatting.GRAY).withItalic(false)))
                                .toList()));
    }

    public static boolean carries(Player p, Item relic) {
        if (relic == null) return false;
        var bag = p.getInventory();
        for (int i = 0; i < bag.getContainerSize(); i++) if (bag.getItem(i).is(relic)) return true;
        return false;
    }

    // ---------------------------------------------------------------- the feather

    /** Who has used the second jump since they last stood. */
    private static final Set<UUID> SPENT = new HashSet<>();

    static boolean flap(ServerPlayer p) {
        if (!carries(p, FEATHER) || p.onGround() || p.isSpectator() || !SPENT.add(p.getUUID())) return false;
        p.resetFallDistance();
        var level = p.level();
        level.sendParticles(ParticleTypes.CLOUD, p.getX(), p.getY(), p.getZ(), 14, .3, .05, .3, .04);
        level.sendParticles(ParticleTypes.END_ROD, p.getX(), p.getY() + .3, p.getZ(), 10, .4, .2, .4, .05);
        level.playSound(null, p.blockPosition(), SoundEvents.PARROT_FLY, SoundSource.PLAYERS, 1, .7f);
        level.playSound(null, p.blockPosition(), SoundEvents.BREEZE_JUMP, SoundSource.PLAYERS, .5f, 1.5f);
        return true;
    }

    // ---------------------------------------------------------------- the goose

    static void tick(MinecraftServer server) {
        for (var p : server.getPlayerList().getPlayers()) {
            if (p.onGround()) SPENT.remove(p.getUUID());
            if (server.getTickCount() % 20 == 0 && carries(p, GOOSE)) brood(p, 20);
            if (server.getTickCount() % 20 == 7) gather(p);
            if (server.getTickCount() % 10 == 0 && p.isShiftKeyDown() && carries(p, EYE)) gaze(p);
            Wishes.tick(p);
        }
    }

    /** Counts the relics that have passed through their hands; with the fifth Pegasus sends his bridle. */
    static int gather(ServerPlayer p) {
        int had = p.getAttachedOrElse(FOUND, 0), now = had;
        var five = List.of(FEATHER, GOOSE, EXCALIBUR, LAMP, EYE);
        for (int i = 0; i < 5; i++) if ((now & 1 << i) == 0 && carries(p, five.get(i))) now |= 1 << i;
        if (now == had) return now;
        if ((now & ALL) == ALL && (now & CROWNED) == 0) {
            now |= CROWNED;
            // After the title of the relic itself has gone.
            Scheduler.later(110, () -> {
                MythPlaces.give(p, BRIDLE, "All five relics are yours. Pegasus comes when you call");
                p.level()
                        .sendParticles(
                                ParticleTypes.END_ROD, p.getX(), p.getY() + 1.5, p.getZ(), 80, 1.5, 1.5, 1.5, .1);
            });
        } else if ((now & CROWNED) == 0)
            p.sendSystemMessage(Component.literal("Relics found: " + Integer.bitCount(now & ALL) + " of 5")
                    .withStyle(ChatFormatting.GOLD));
        p.setAttached(FOUND, now);
        return now;
    }

    /** Whether a player has ever held the relic that lies in such a place. */
    static boolean found(ServerPlayer p, MythPlaces.Kind kind) {
        int bit = switch (kind) {
            case LABYRINTH -> 0;
            case BEANSTALK -> 1;
            case SWORD -> 2;
            case CAVE -> 3;
            case SPHINX -> 4;
        };
        return (p.getAttachedOrElse(FOUND, 0) & 1 << bit) != 0;
    }

    static void brood(ServerPlayer p, int ticks) {
        int now = p.getAttachedOrElse(BROOD, 0) + ticks;
        if (now >= LAYING) {
            now -= LAYING;
            var egg = new ItemStack(ModItems.SPARK, EGG);
            if (!p.getInventory().add(egg)) p.spawnAtLocation(p.level(), egg);
            SpellKit.say(p, "Your goose laid a golden egg: " + EGG + " Sparks");
            p.level().playSound(null, p.blockPosition(), SoundEvents.CHICKEN_EGG, SoundSource.PLAYERS, .8f, .8f);
            p.level()
                    .playSound(
                            null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, .8f, 1.4f);
        }
        p.setAttached(BROOD, now);
    }

    // ---------------------------------------------------------------- the eye and the lamp

    static final double SIGHT = 28;

    /** Every creature near shows its outline, stone between or not, for as long as he crouches. */
    static void gaze(ServerPlayer p) {
        for (var e : p.level()
                .getEntitiesOfClass(
                        net.minecraft.world.entity.Mob.class,
                        p.getBoundingBox().inflate(SIGHT),
                        m -> m.isAlive() && m.distanceTo(p) < SIGHT))
            e.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.GLOWING, 15, 0, false, false));
    }

    private static final class Lamp extends Item {
        Lamp(Properties props) {
            super(props);
        }

        @Override
        public InteractionResult use(Level level, Player p, InteractionHand hand) {
            if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
            if (p instanceof ServerPlayer sp) Wishes.rub(sp);
            return InteractionResult.SUCCESS;
        }
    }

    // ---------------------------------------------------------------- the sword

    private static final class Blade extends Item {
        Blade(Properties props) {
            super(props);
        }

        @Override
        public InteractionResult use(Level level, Player p, InteractionHand hand) {
            // A tome in the other hand is cast by the sword hand's click: the light waits its turn.
            if (hand != InteractionHand.MAIN_HAND || p.getCooldowns().isOnCooldown(p.getItemInHand(hand)))
                return InteractionResult.PASS;
            if (p instanceof ServerPlayer sp) {
                shine(sp);
                p.getCooldowns().addCooldown(p.getItemInHand(hand), LIGHT_WAIT);
            }
            return InteractionResult.SUCCESS;
        }
    }

    /** A crescent of light flies from the blade, as wide as three men, through everything it cuts. */
    static void shine(ServerPlayer p) {
        ServerLevel level = p.level();
        Vec3 look = p.getLookAngle(), from = p.getEyePosition().add(0, -.45, 0).add(look.scale(1.2));
        var turn = SpellKit.effectItem(level, from, EXCALIBUR, "excalibur_wave");
        var struck = new HashSet<LivingEntity>();
        float yaw = (float) Math.atan2(-look.x, look.z), pitch = (float) Math.asin(-look.y);
        level.playSound(null, p.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.2f, .7f);
        level.playSound(null, p.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, .7f, 1.7f);
        boolean[] over = {false};
        for (int t = 0; t <= LIGHT_REACH; t++) {
            int tick = t;
            Scheduler.later(t, () -> {
                if (over[0]) return;
                Vec3 at = from.add(look.scale(tick));
                var in = net.minecraft.core.BlockPos.containing(at);
                boolean wall =
                        !level.getBlockState(in).getCollisionShape(level, in).isEmpty();
                if (wall || tick == LIGHT_REACH || !p.isAlive() || p.level() != level) {
                    over[0] = true;
                    SpellKit.drop(turn);
                    level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 24, .8, .3, .8, .08);
                    return;
                }
                if (turn != null) {
                    turn.setPos(at.x, at.y, at.z);
                    float wide = 2.4f + tick * .09f;
                    // Lying flat, its bow ahead.
                    SpellKit.poseItem(turn, new Quaternionf().rotationY(-yaw).rotateX(pitch), wide, wide, wide);
                }
                StoryGlow.projectile(level, at, tick);
                level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 2, .9, .1, .9, .01);
                for (var e : Perks.nearestMonsters(p, null, at, 2.4, 16)) {
                    if (!struck.add(e)) continue;
                    // By the sword's own hand, so what a sword's blow sets off, this does too.
                    e.damageCooldownTime = 0;
                    e.hurtServer(level, level.damageSources().playerAttack(p), LIGHT_HARM);
                    SpellKit.throwFrom(e, p.position(), .5, .2);
                    level.sendParticles(
                            ParticleTypes.ENCHANTED_HIT, e.getX(), e.getY() + 1, e.getZ(), 10, .3, .5, .3, .2);
                }
            });
        }
    }
}
