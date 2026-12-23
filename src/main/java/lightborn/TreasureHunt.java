package lightborn;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * A parrot brings an old map with a red X on it. The X lies on the ground there; crouch on it to dig. The first chest
 * holds a second map and the second a third, each guarded by more of the men who buried it, and the third holds the hoard.
 * The marks are saved with the world, so a hunt can wait as long as the player likes.
 */
final class TreasureHunt {
    private TreasureHunt() {}

    static final int DIG = 50, NEAR = 48;

    record Mark(BlockPos at, int stage) {
        static final Codec<Mark> CODEC = RecordCodecBuilder.create(i -> i.group(
                        BlockPos.CODEC.fieldOf("at").forGetter(Mark::at),
                        Codec.INT.fieldOf("stage").forGetter(Mark::stage))
                .apply(i, Mark::new));
    }

    private static final AttachmentType<List<Mark>> MARKS =
            AttachmentRegistry.create(ModItems.id("treasure_marks"), b -> b.persistent(Mark.CODEC.listOf()));

    /** A mark somebody stands near: its cross on the ground, and the digging there. */
    private static final class Spot {
        Display.ItemDisplay cross, chest;
        int dug, open = -1;
        boolean guarded;
        final List<Mob> guards = new ArrayList<>();
        ServerPlayer digger;

        void drop() {
            SpellKit.drop(cross);
            SpellKit.drop(chest);
            guards.forEach(Mob::discard);
        }
    }

    private static final Map<BlockPos, Spot> SPOTS = new HashMap<>();

    static void init() {}

    static void clear() {
        SPOTS.values().forEach(Spot::drop);
        SPOTS.clear();
    }

    static List<Mark> marks(ServerLevel level) {
        return level.getAttachedOrElse(MARKS, List.of());
    }

    // ---------------------------------------------------------------- where

    /** Ground nobody has built on: the top of it is what the world itself laid there. */
    static boolean natural(ServerLevel level, BlockPos top) {
        var s = level.getBlockState(top);
        return level.getFluidState(top).isEmpty()
                && level.getFluidState(top.above()).isEmpty()
                && !s.is(Blocks.FARMLAND)
                && !s.is(Blocks.DIRT_PATH)
                && (s.is(net.minecraft.tags.BlockTags.DIRT)
                        || s.is(Blocks.GRASS_BLOCK)
                        || s.is(Blocks.PODZOL)
                        || s.is(Blocks.MYCELIUM)
                        || s.is(net.minecraft.tags.BlockTags.SAND)
                        || s.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD)
                        || s.is(net.minecraft.tags.BlockTags.TERRACOTTA)
                        || s.is(Blocks.GRAVEL)
                        || s.is(Blocks.SNOW_BLOCK)
                        || s.is(Blocks.CALCITE));
    }

    /** The ground's own top block in a column, trees and plants not counted. */
    static BlockPos top(ServerLevel level, int x, int z) {
        var q = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
        while (q.getY() > level.getMinY() && MythPlaces.soft(level.getBlockState(q))) q = q.below();
        return q;
    }

    private static BlockPos hide(ServerLevel level, Vec3 from, int least, int most) {
        for (int i = 0; i < 40; i++) {
            double a = level.getRandom().nextDouble() * Math.PI * 2,
                    r = least + level.getRandom().nextInt(most - least);
            int x = (int) (from.x + Math.cos(a) * r), z = (int) (from.z + Math.sin(a) * r);
            if (!level.hasChunkAt(new BlockPos(x, 64, z))) continue;
            var q = top(level, x, z);
            boolean good = true;
            for (int dx = -2; dx <= 2 && good; dx += 2)
                for (int dz = -2; dz <= 2 && good; dz += 2) {
                    var t = top(level, x + dx, z + dz);
                    good = natural(level, t) && Math.abs(t.getY() - q.getY()) <= 2;
                }
            if (good) return q.above();
        }
        return null;
    }

    /** Marks a new place and draws the map to it; null when there is nowhere to bury anything. */
    static ItemStack map(ServerLevel level, Vec3 from, int stage) {
        var at = hide(level, from, stage == 1 ? 70 : 90, stage == 1 ? 120 : 165);
        if (at == null) return null;
        var all = new ArrayList<>(marks(level));
        all.add(new Mark(at, stage));
        level.setAttached(MARKS, List.copyOf(all));
        var map = MapItem.create(level, at.getX(), at.getZ(), (byte) 1, true, true);
        MapItem.renderBiomePreviewMap(level, map);
        MapItemSavedData.addTargetDecoration(map, at, "+", MapDecorationTypes.RED_X);
        map.set(
                DataComponents.CUSTOM_NAME,
                Component.literal("Treasure Map " + "I".repeat(stage))
                        .withStyle(s -> s.withColor(ChatFormatting.GOLD).withItalic(false)));
        return map;
    }

    static void hand(ServerPlayer p, int stage) {
        var level = p.level();
        var map = map(level, p.position(), stage);
        if (map == null) return;
        var at = marks(level).getLast().at;
        if (!p.getInventory().add(map)) p.spawnAtLocation(level, map);
        Vec3 way = Vec3.atCenterOf(at).subtract(p.position());
        p.sendSystemMessage(Component.literal("Treasure map " + stage + " of 3: the red X lies to the "
                        + MythPlaces.compass(way) + ", about "
                        + Math.round(way.multiply(1, 0, 1).length() / 10) * 10 + " blocks away.")
                .withStyle(ChatFormatting.GOLD));
    }

    // ---------------------------------------------------------------- the parrot

    private static Mob parrot;
    private static ServerPlayer friend;
    private static int flown;
    private static Vec3 from;

    static boolean parrot(ServerLevel level, ServerPlayer p) {
        if (parrot != null || marks(level).size() > 5 || hide(level, p.position(), 70, 120) == null) return false;
        double a = level.getRandom().nextDouble() * Math.PI * 2;
        from = p.position().add(Math.cos(a) * 26, 14, Math.sin(a) * 26);
        parrot = MythPlaces.call(level, EntityTypes.PARROT, from, 0);
        if (parrot == null) return false;
        parrot.setNoAi(true);
        parrot.setPermanentlyInvulnerable(true);
        parrot.setNoGravity(true);
        parrot.setCustomName(Component.literal("Polly"));
        friend = p;
        flown = 0;
        p.sendSystemMessage(Component.literal("A parrot flies toward you with something in its claws...")
                .withStyle(ChatFormatting.GOLD));
        return true;
    }

    private static void fly() {
        if (parrot == null) return;
        if (friend == null
                || !friend.isAlive()
                || friend.hasDisconnected()
                || parrot.isRemoved()
                || friend.level() != parrot.level()) {
            parrot.discard();
            parrot = null;
            return;
        }
        var level = (ServerLevel) parrot.level();
        flown++;
        Vec3 look = friend.getLookAngle().multiply(1, 0, 1).normalize();
        Vec3 perch = friend.position().add(look.scale(2.2)).add(0, 1.5 + Math.sin(flown * .2) * .12, 0);
        Vec3 to = flown < 60
                ? from.lerp(perch, Math.min(1, flown / 55.0))
                : flown < 130 ? perch : perch.lerp(from.add(0, 12, 0), (flown - 130) / 50.0);
        Vec3 gone = to.subtract(parrot.position());
        float yaw = flown >= 58 && flown < 130 ? SunTeam.yawOf(look.scale(-1)) : SunTeam.yawOf(gone);
        parrot.snapTo(to.x, to.y, to.z, yaw, 0);
        parrot.setYBodyRot(yaw);
        parrot.setYHeadRot(yaw);
        if (flown % 7 == 0)
            level.playSound(null, parrot.blockPosition(), SoundEvents.PARROT_FLY, SoundSource.NEUTRAL, 1, 1);
        if (flown == 62) {
            level.playSound(null, parrot.blockPosition(), SoundEvents.PARROT_AMBIENT, SoundSource.NEUTRAL, 1.4f, 1);
            SpellKit.say(friend, "\"Pieces of eight! Pieces of eight!\"");
        }
        if (flown == 90) {
            hand(friend, 1);
            level.playSound(null, parrot.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.NEUTRAL, 1.4f, .8f);
            level.playSound(null, parrot.blockPosition(), SoundEvents.PARROT_AMBIENT, SoundSource.NEUTRAL, 1.4f, 1.2f);
        }
        if (flown > 180) {
            parrot.discard();
            parrot = null;
        }
    }

    // ---------------------------------------------------------------- the X

    static void tick(MinecraftServer server) {
        fly();
        var level = server.overworld();
        for (var m : marks(level)) {
            var near = level.players().stream()
                    .filter(p ->
                            p.isAlive() && !p.isSpectator() && p.blockPosition().closerThan(m.at, NEAR))
                    .toList();
            var spot = SPOTS.get(m.at);
            if (near.isEmpty()) {
                if (spot != null) {
                    spot.drop();
                    SPOTS.remove(m.at);
                }
                continue;
            }
            if (spot == null) SPOTS.put(m.at, spot = new Spot());
            work(level, m, spot, near);
        }
    }

    private static void work(ServerLevel level, Mark m, Spot s, List<ServerPlayer> near) {
        Vec3 c = Vec3.atBottomCenterOf(m.at);
        if (s.cross == null && s.open < 0) {
            // On top of the snow, not under it.
            var on = level.getBlockState(m.at);
            double snow = on.is(Blocks.SNOW) ? on.getShape(level, m.at).max(net.minecraft.core.Direction.Axis.Y) : 0;
            s.cross = SpellKit.effectItem(level, c.add(0, snow + .06, 0), Items.STICK, "treasure_x");
            if (s.cross != null) SpellKit.poseItem(s.cross, new Quaternionf().rotationY(.5f), 3.2f, 1, 3.2f);
        }
        long time = level.getGameTime();
        if (time % 12 == 0) level.sendParticles(ParticleTypes.WAX_ON, c.x, c.y + .4, c.z, 2, .9, .3, .9, 0);
        if (s.open >= 0) {
            open(level, m, s, c);
            return;
        }
        s.guards.removeIf(g -> !g.isAlive() || g.isRemoved());
        if (s.guarded) {
            if (s.guards.isEmpty()) {
                s.open = 0;
                SpellKit.drop(s.cross);
                s.cross = null;
            } else if (time % 20 == 0)
                for (var g : s.guards)
                    if (g.getTarget() == null)
                        near.stream().filter(p -> !p.isCreative()).findFirst().ifPresent(g::setTarget);
            return;
        }
        ServerPlayer on = null;
        for (var p : near) if (p.position().distanceTo(c) < 2.2) on = p;
        if (on == null) {
            s.dug = 0;
            return;
        }
        if (!on.isShiftKeyDown()) {
            if (time % 40 == 0) SpellKit.say(on, "Crouch on the X to dig");
            return;
        }
        s.dug++;
        s.digger = on;
        var earth = level.getBlockState(m.at.below());
        level.sendParticles(
                new BlockParticleOption(ParticleTypes.BLOCK, earth), c.x, c.y + .1, c.z, 7, .5, .1, .5, .12);
        if (s.dug % 9 == 1)
            level.playSound(null, m.at, SoundEvents.ROOTED_DIRT_BREAK, SoundSource.PLAYERS, 1, .7f + s.dug * .006f);
        if (s.dug < DIG) return;
        level.playSound(null, m.at, SoundEvents.CHEST_LOCKED, SoundSource.PLAYERS, 1.6f, .7f);
        s.guarded = true;
        for (int i = 0; i < m.stage * 2 - (m.stage == 1 ? 1 : 0); i++) rise(level, m, s, c, i);
        SpellKit.say(on, m.stage == 1 ? "Somebody still guards it" : "The men who buried it rise");
    }

    /** One of those who buried it, and were buried with it. */
    private static void rise(ServerLevel level, Mark m, Spot s, Vec3 c, int i) {
        int n = m.stage * 2;
        double a = i * Math.PI * 2 / n + .4;
        var top = top(level, (int) Math.floor(c.x + Math.cos(a) * 4), (int) Math.floor(c.z + Math.sin(a) * 4));
        Vec3 at = Vec3.atBottomCenterOf(top.above());
        boolean mate = m.stage == 3 && i == 0;
        net.minecraft.world.entity.EntityType<? extends Mob> type =
                mate ? EntityTypes.WITHER_SKELETON : EntityTypes.SKELETON;
        Mob g = MythPlaces.call(level, type, at, (float) Math.toDegrees(a) + 90);
        if (g == null) return;
        double health = mate ? 90 : 24 + m.stage * 6;
        g.getAttribute(Attributes.MAX_HEALTH).setBaseValue(health);
        g.setHealth((float) health);
        if (mate) g.getAttribute(Attributes.SCALE).setBaseValue(1.35);
        g.setCustomName(Component.literal(mate ? "The First Mate" : "Buried Pirate"));
        g.setItemSlot(EquipmentSlot.HEAD, SkyPirates.hat(mate ? "pirate_hat" : "pirate_bandana"));
        g.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(i % 2 == 0 ? Items.IRON_SWORD : Items.IRON_SHOVEL));
        for (var slot : EquipmentSlot.values()) g.setDropChance(slot, 0);
        if (s.digger != null && !s.digger.isCreative()) g.setTarget(s.digger);
        s.guards.add(g);
        level.sendParticles(
                new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(top)),
                at.x,
                at.y + .3,
                at.z,
                40,
                .4,
                .4,
                .4,
                .1);
        level.playSound(null, top, SoundEvents.ROOTED_DIRT_BREAK, SoundSource.HOSTILE, 1.5f, .5f);
    }

    /** The chest comes up out of the ground, shakes, and gives. */
    private static void open(ServerLevel level, Mark m, Spot s, Vec3 c) {
        s.open++;
        if (s.chest == null) s.chest = SpellKit.effectItem(level, c, Items.STICK, "pirate_chest");
        double up = Math.min(1, s.open / 20.0);
        if (s.chest != null) {
            s.chest.setPos(c.x, c.y - 1 + up * 1.7, c.z);
            SpellKit.poseItem(
                    s.chest,
                    new Quaternionf().rotationY(.5f).rotateZ(s.open > 20 ? (float) Math.sin(s.open * 1.7) * .08f : 0),
                    1.6f,
                    1.6f,
                    1.6f);
        }
        if (s.open < 20)
            level.sendParticles(
                    new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(m.at.below())),
                    c.x,
                    c.y + .2,
                    c.z,
                    8,
                    .6,
                    .1,
                    .6,
                    .1);
        if (s.open < 42) return;
        level.playSound(null, m.at, SoundEvents.CHEST_OPEN, SoundSource.PLAYERS, 1.4f, .9f);
        level.playSound(null, m.at, SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, .8f, 1);
        level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, c.x, c.y + 1, c.z, 40, .5, .5, .5, .3);
        var p = s.digger != null && s.digger.isAlive()
                ? s.digger
                : level.players().getFirst();
        Vec3 out = c.add(0, 1.2, 0);
        if (m.stage == 3) {
            MythPlaces.hoard(level, p, out, 14);
            EventLoot.treasure(p);
            SpellKit.say(p, "The whole hoard is yours");
        } else {
            EventLoot.small(
                    level, p, out, 3 + m.stage * 2, m.stage == 1 ? LootRoller.Rarity.UNCOMMON : LootRoller.Rarity.RARE);
            hand(p, m.stage + 1);
            SpellKit.say(p, "And under the gold, another map");
        }
        // The old map has told all it knew.
        String name = "Treasure Map " + "I".repeat(m.stage);
        var bag = p.getInventory();
        for (int i = 0; i < bag.getContainerSize(); i++) {
            var in = bag.getItem(i);
            if (!in.is(Items.FILLED_MAP) || !in.getHoverName().getString().equals(name)) continue;
            bag.setItem(i, ItemStack.EMPTY);
            break;
        }
        s.drop();
        SPOTS.remove(m.at);
        var left = new ArrayList<>(marks(level));
        left.remove(m);
        level.setAttached(MARKS, List.copyOf(left));
    }

    static List<Mob> guards(BlockPos at) {
        var s = SPOTS.get(at);
        return s == null ? List.of() : s.guards;
    }
}
