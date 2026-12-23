package lightborn;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** What the castle's menu asks of the server, and the server's word to open it. */
public final class CastlePackets {
    private CastlePackets() {}

    /** A new game: this map, this hard. */
    public record Begin(int map, int challenge) implements CustomPacketPayload {
        public static final Type<Begin> TYPE = new Type<>(ModItems.id("castle_begin"));
        static final StreamCodec<RegistryFriendlyByteBuf, Begin> CODEC = StreamCodec.composite(
                        ByteBufCodecs.VAR_INT, Begin::map, ByteBufCodecs.VAR_INT, Begin::challenge, Begin::new)
                .cast();

        @Override
        public Type<Begin> type() {
            return TYPE;
        }
    }

    /** A point into this skill, or every point back with a skill of less than nothing. */
    public record Learn(int skill) implements CustomPacketPayload {
        public static final Type<Learn> TYPE = new Type<>(ModItems.id("castle_learn"));
        static final StreamCodec<RegistryFriendlyByteBuf, Learn> CODEC = StreamCodec.composite(
                        ByteBufCodecs.INT, Learn::skill, Learn::new)
                .cast();

        @Override
        public Type<Learn> type() {
            return TYPE;
        }
    }

    /** To the client: show the page where a game is chosen. */
    public record Choose() implements CustomPacketPayload {
        public static final Type<Choose> TYPE = new Type<>(ModItems.id("castle_choose"));
        static final StreamCodec<RegistryFriendlyByteBuf, Choose> CODEC = StreamCodec.unit(new Choose());

        @Override
        public Type<Choose> type() {
            return TYPE;
        }
    }

    static void init() {
        PayloadTypeRegistry.serverboundPlay().register(Begin.TYPE, Begin.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Learn.TYPE, Learn.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Choose.TYPE, Choose.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Begin.TYPE, (packet, ctx) -> {
            var siege = Siege.current();
            var maps = CastleMap.values();
            var hard = Siege.Challenge.values();
            if (siege == null || packet.map() < 0 || packet.map() >= maps.length) return;
            if (packet.challenge() < 0 || packet.challenge() >= hard.length) return;
            siege.anew(maps[packet.map()], hard[packet.challenge()]);
        });
        ServerPlayNetworking.registerGlobalReceiver(Learn.TYPE, (packet, ctx) -> {
            var skills = CastleLevels.Skill.values();
            if (Siege.current() == null || packet.skill() >= skills.length) return;
            if (packet.skill() < 0) CastleLevels.forget(ctx.player());
            else CastleLevels.learn(ctx.player(), skills[packet.skill()]);
        });
    }
}
