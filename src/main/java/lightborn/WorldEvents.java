package lightborn;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * Things that simply happen in the Overworld (owner, 2026-12-23): the {@link SkyPirates} drop anchor over your head, the
 * {@link Circus} puts up its tent, a parrot brings a {@link TreasureHunt}. One at a time, about one in a day and a half,
 * and only to a player who is out and about: never inside a ward, never at night's horde. What an event builds is
 * {@link Borrowed} from the world, and given back when it leaves.
 */
public final class WorldEvents {
    private WorldEvents() {}

    static final int FIRST = 9000, WAIT = 24000, MORE = 14000, AGAIN = 600;

    public enum Kind {
        PIRATES,
        CIRCUS,
        TREASURE
    }

    /** Game time of the next one, for the whole world, and what the last one was. */
    private static final AttachmentType<Long> NEXT =
            AttachmentRegistry.create(ModItems.id("next_world_event"), b -> b.persistent(Codec.LONG));

    private static final AttachmentType<Integer> LAST =
            AttachmentRegistry.create(ModItems.id("last_world_event"), b -> b.persistent(Codec.INT));

    /** An event that is here. Its ground is its own: nobody breaks it, nobody builds on it. */
    abstract static class Event {
        final ServerLevel level;
        final BlockPos at;
        final Borrowed ground;
        int age;

        Event(ServerLevel level, BlockPos at) {
            this.level = level;
            this.at = at;
            this.ground = new Borrowed(level);
        }

        final Vec3 spot(double x, double y, double z) {
            return new Vec3(at.getX() + .5 + x, at.getY() + y, at.getZ() + .5 + z);
        }

        final double flat(ServerPlayer p) {
            return Math.hypot(p.getX() - at.getX() - .5, p.getZ() - at.getZ() - .5);
        }

        final List<ServerPlayer> players(double r) {
            return level.players().stream()
                    .filter(p -> p.isAlive() && !p.isSpectator() && flat(p) < r)
                    .toList();
        }

        final void sound(Vec3 where, SoundEvent sound, float volume, float pitch) {
            level.playSound(null, where.x, where.y, where.z, sound, SoundSource.HOSTILE, volume, pitch);
        }

        final void tell(double r, String words) {
            for (var p : players(r)) SpellKit.say(p, words);
        }

        /** How far from its middle its ground may reach. */
        abstract double reach();

        abstract void tick();

        /** Somebody clicks on one of its people; true when that one answers. */
        boolean talk(net.minecraft.world.entity.Entity who, ServerPlayer p) {
            return false;
        }

        /** Nothing more to do or see: it may be taken down. */
        abstract boolean over();

        /** Creatures, displays and bars gone; the ground is given back after this. */
        abstract void close();
    }

    static Event now;
    private static boolean settled;

    static void init() {
        Borrowed.init();
        TreasureHunt.init();
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, be) -> {
            if (now == null || now.level != level || !now.ground.holds(pos) || player.isCreative()) return true;
            if (player instanceof ServerPlayer p) SpellKit.say(p, "It is only here for a while. Leave it whole");
            return false;
        });
        net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (now == null || now.level != level || !(player instanceof ServerPlayer p)) return InteractionResult.PASS;
            return now.talk(entity, p) ? InteractionResult.SUCCESS : InteractionResult.PASS;
        });
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (now == null
                    || now.level != level
                    || !(player.getItemInHand(hand).getItem() instanceof BlockItem)) return InteractionResult.PASS;
            // What is built on borrowed ground would hang in the air tomorrow.
            var to = hit.getBlockPos().relative(hit.getDirection());
            boolean on = now.ground.holds(hit.getBlockPos()) || now.ground.holds(to);
            return on && !player.isCreative() ? InteractionResult.FAIL : InteractionResult.PASS;
        });
    }

    static void tick(MinecraftServer server) {
        var level = server.overworld();
        if (!settled) {
            settled = true;
            int n = Borrowed.settle(level);
            if (n > 0) Lightborn.LOG.info("Gave back {} blocks an event of the last session had borrowed", n);
        }
        TreasureHunt.tick(server);
        if (now != null) {
            now.age++;
            now.tick();
            if (now.over()) end();
            return;
        }
        if (server.getTickCount() % 40 != 11) return;
        long time = level.getGameTime();
        Long due = level.getAttached(NEXT);
        if (due == null) {
            level.setAttached(NEXT, time + FIRST);
            return;
        }
        if (time < due) return;
        level.setAttached(NEXT, time + AGAIN); // Nobody fit to meet it, or no room: ask again in half a minute.
        for (var p : level.players()) {
            if (!open(level, p)) continue;
            var kinds = new ArrayList<>(List.of(Kind.values()));
            int last = level.getAttachedOrElse(LAST, -1);
            java.util.Collections.shuffle(
                    kinds, new java.util.Random(level.getRandom().nextLong()));
            kinds.sort(java.util.Comparator.comparing(k -> k.ordinal() == last));
            for (var kind : kinds) {
                if (!come(kind, level, p)) continue;
                level.setAttached(LAST, kind.ordinal());
                level.setAttached(NEXT, time + WAIT + level.getRandom().nextInt(MORE));
                return;
            }
        }
    }

    /** Out under the sky, outside every ward, and with no boss at their throat. */
    private static boolean open(ServerLevel level, ServerPlayer p) {
        return Hordes.huntable(p)
                && !WardCombat.inside(p)
                && !level.getBiome(p.blockPosition()).is(CrystalCastle::ours)
                && !Bosses.worldBossOut()
                && level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getBlockX(), p.getBlockZ())
                                - p.getBlockY()
                        <= 3;
    }

    /** Brings one to a player; false when there is no room for it here. */
    static boolean come(Kind kind, ServerLevel level, ServerPlayer p) {
        if (kind == Kind.TREASURE) return TreasureHunt.parrot(level, p);
        if (now != null) return false;
        BlockPos at = kind == Kind.PIRATES ? SkyPirates.find(level, p) : Circus.find(level, p);
        if (at == null) return false;
        begin(kind, level, at);
        Vec3 way = Vec3.atCenterOf(at).subtract(p.position());
        announce(
                p,
                kind == Kind.PIRATES
                        ? "A pirate ship sails out of the clouds"
                        : "A travelling circus has put up its tent",
                way);
        return true;
    }

    static void announce(ServerPlayer p, String what, Vec3 way) {
        String where = what + " to the " + MythPlaces.compass(way);
        SpellKit.say(p, where + "!");
        p.sendSystemMessage(Component.literal(
                        where + ", about " + Math.round(way.multiply(1, 0, 1).length() / 10) * 10 + " blocks away.")
                .withStyle(ChatFormatting.GOLD));
    }

    static Event begin(Kind kind, ServerLevel level, BlockPos at) {
        end();
        now = kind == Kind.PIRATES ? new SkyPirates(level, at) : new Circus(level, at);
        return now;
    }

    static void end() {
        if (now == null) return;
        var gone = now;
        now = null;
        MythPlaces.finish(); // Half a ship is no ship: what still waits to be set is set, then all of it goes.
        gone.close();
        gone.ground.giveBack();
    }

    static void clear() {
        end();
        TreasureHunt.clear();
        settled = false;
    }
}
