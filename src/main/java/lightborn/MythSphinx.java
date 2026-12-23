package lightborn;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * The Sphinx: she lies in the sand and asks three riddles. Each answer hangs over a stone of its own colour; stand on one
 * to give it. Three right ones win the {@link Relics#EYE}, a wrong one wakes three of her guardians, and then she asks
 * another.
 */
final class MythSphinx extends MythPlaces.Scene {
    /** A riddle; the first answer is the right one. */
    record Riddle(String asks, String right, String wrong, String other) {}

    static final List<Riddle> RIDDLES = List.of(
            new Riddle("What has hands but cannot clap?", "A clock", "A zombie", "A tree"),
            new Riddle("The more you take, the more you leave behind.", "Footsteps", "Gold", "Arrows"),
            new Riddle("Four legs at dawn, two at noon, three at dusk.", "A man", "A spider", "A wolf"),
            new Riddle("What gets wetter the more it dries?", "A towel", "A river", "Sand"),
            new Riddle("What fills a room but takes no space?", "Light", "Water", "Gold"),
            new Riddle("What has a bed but never sleeps?", "A river", "A giant", "A ghost"),
            new Riddle("Feed it and it lives. Give it water and it dies.", "Fire", "A fish", "A flower"),
            new Riddle("What has teeth but cannot bite?", "A comb", "A wolf", "A snake"),
            new Riddle("What has one eye but cannot see?", "A needle", "A cyclops", "A bat"),
            new Riddle("It is yours, but others use it more.", "Your name", "Your bed", "Your sword"),
            new Riddle("What falls but never gets hurt?", "Night", "An egg", "A knight"),
            new Riddle("I speak without a mouth and answer every call.", "An echo", "A bell", "A parrot"));

    static final int STONES_AT = 17, APART = 6, HOLD = 30, WINS = 3;
    private static final DyeColor[] HUES = {DyeColor.RED, DyeColor.BLUE, DyeColor.LIME};
    private static final ChatFormatting[] INKS = {ChatFormatting.RED, ChatFormatting.AQUA, ChatFormatting.GREEN};

    private final List<Display.TextDisplay> signs = new ArrayList<>();
    private final Set<Riddle> told = new HashSet<>();
    private final List<Mob> guards = new ArrayList<>();
    private Riddle riddle;
    /** Which of the three stones is the right one, how many riddles are solved. */
    private int right, solved;

    private int stood, on = -1, rest;

    MythSphinx(ServerLevel level, MythPlaces.Site site) {
        super(level, site);
    }

    // ---------------------------------------------------------------- the statue

    static void build(ServerLevel level, BlockPos at) {
        for (int x = -13; x <= 13; x++) {
            int bx = x;
            MythPlaces.later(() -> {
                for (int z = -19; z <= 23; z++) {
                    BlockPos floor = at.offset(bx, -1, z);
                    MythPlaces.level(level, floor, 18, Blocks.SANDSTONE);
                    boolean court = Math.abs(bx) <= 10 && z >= 4;
                    boolean rim = Math.abs(bx) == 10 || z == 22 || z == 23;
                    MythPlaces.set(
                            level,
                            floor,
                            court
                                    ? rim
                                            ? Blocks.CHISELED_SANDSTONE
                                            : (bx + z & 1) == 0 ? Blocks.SMOOTH_SANDSTONE : Blocks.CUT_SANDSTONE
                                    : MythPlaces.pick(floor, 1, Blocks.SAND, Blocks.SAND, Blocks.SANDSTONE));
                    for (int y = 0; y <= 17; y++) {
                        Block b = body(bx, y, z, floor.above(y + 1));
                        if (b != null) MythPlaces.set(level, floor.above(y + 1), b);
                    }
                }
            });
        }
        MythPlaces.later(() -> court(level, at));
    }

    private static boolean egg(double x, double y, double z, double rx, double ry, double rz) {
        return x * x / (rx * rx) + y * y / (ry * ry) + z * z / (rz * rz) <= 1;
    }

    /** The block of the statue here, null where there is none. */
    private static Block body(int x, int y, int z, BlockPos q) {
        int ax = Math.abs(x);
        Block stone = MythPlaces.pick(q, 2, Blocks.SMOOTH_SANDSTONE, Blocks.SMOOTH_SANDSTONE, Blocks.SANDSTONE);
        // The headcloth: gold and blue in stripes, wide at the shoulders.
        boolean face = ax <= 3 && y >= 9 && y <= 15 && z >= 0 && z <= 5;
        if (!face && y >= 8 && y <= 17 && z >= -2 && z <= 3) {
            double wide = y >= 16 ? 4 - (y - 16) : 4 + (16 - y) * .32;
            if (ax <= wide) return y % 2 == 0 ? Blocks.GOLD_BLOCK : Blocks.LAPIS_BLOCK;
        }
        if (face) {
            if (z == 5) {
                if (y == 13 && (ax == 1 || ax == 2)) return ax == 2 ? Blocks.SMOOTH_QUARTZ : Blocks.LAPIS_BLOCK;
                if (y == 14 && ax >= 1 && ax <= 3) return Blocks.DYED_TERRACOTTA.pick(DyeColor.BROWN);
                if (y == 10 && ax <= 1) return Blocks.DYED_TERRACOTTA.pick(DyeColor.RED);
                if (ax == 3 && (y == 15 || y == 9)) return null;
            }
            return Blocks.SMOOTH_SANDSTONE;
        }
        if (z == 6 && x == 0 && (y == 11 || y == 12)) return Blocks.SMOOTH_SANDSTONE; // Her nose is still on.
        if (z == 4 && x == 0 && (y == 16 || y == 17)) return Blocks.GOLD_BLOCK;
        if (z == 5 && x == 0 && y >= 6 && y <= 8) return y == 7 ? Blocks.LAPIS_BLOCK : Blocks.GOLD_BLOCK;
        // The chest, the back, the haunches, the paws.
        if (egg(x, y - 3, z - 1, 4.8, 6.2, 3.6)) return y == 7 && z >= 3 ? Blocks.GOLD_BLOCK : stone;
        if (egg(x, y - 2, z + 8, 4.6, 5.2, 11)) return stone;
        if (egg(ax - 4.5, y - 2, z + 13, 2.6, 5, 4.4)) return stone;
        if (ax >= 3 && ax <= 5 && y <= 2 && z >= 1 && z <= 13 && !(y == 2 && z == 13))
            return z == 13 && ax != 4 ? Blocks.GOLD_BLOCK : stone;
        if (ax >= 4 && ax <= 6 && y <= 1 && z >= -15 && z <= -6) return stone;
        // The tail curls round the left side.
        if (x == -7 && y <= 1 && z >= -16 && z <= -6 || y <= 1 && z == -17 && x >= -7 && x <= 0)
            return y == 1 && z == -6 ? Blocks.GOLD_BLOCK : stone;
        return null;
    }

    private static void court(ServerLevel level, BlockPos at) {
        for (int s = -1; s <= 1; s += 2) {
            for (int y = 0; y < 9; y++)
                MythPlaces.set(
                        level,
                        at.offset(s * 12, y, 21),
                        y == 8 ? Blocks.GOLD_BLOCK : y == 4 ? Blocks.CHISELED_SANDSTONE : Blocks.CUT_SANDSTONE);
            for (int z = 8; z <= 20; z += 6) {
                MythPlaces.set(level, at.offset(s * 10, 0, z), Blocks.CUT_SANDSTONE);
                MythPlaces.set(level, at.offset(s * 10, 1, z), Blocks.LANTERN);
            }
        }
        for (int i = 0; i < 3; i++)
            for (int x = -1; x <= 1; x++)
                for (int z = -1; z <= 1; z++)
                    MythPlaces.set(
                            level,
                            at.offset((i - 1) * APART + x, -1, STONES_AT + z),
                            x == 0 && z == 0 ? Blocks.OCHRE_FROGLIGHT : Blocks.GLAZED_TERRACOTTA.pick(HUES[i]));
    }

    // ---------------------------------------------------------------- what goes on there

    private Vec3 stone(int i) {
        return spot((i - 1) * APART, 0, STONES_AT);
    }

    @Override
    void tick() {
        if (state() == 2) return;
        guards.removeIf(g -> !g.isAlive());
        var near = players(26);
        var court = near.stream()
                .filter(p -> Math.abs(p.getX() - at.getX()) < 12
                        && p.getZ() > at.getZ() + 3
                        && p.getZ() < at.getZ() + 25
                        && Math.abs(p.getY() - at.getY()) < 5)
                .toList();
        if (!guards.isEmpty()) {
            if (near.isEmpty()) {
                guards.forEach(Mob::discard);
                guards.clear();
            }
            if (age % 20 == 0)
                for (var g : guards)
                    if (g.getTarget() == null)
                        near.stream().filter(p -> !p.isCreative()).findFirst().ifPresent(g::setTarget);
            return;
        }
        if (rest > 0) {
            rest--;
            return;
        }
        if (riddle == null) {
            if (!court.isEmpty()) ask(court);
            return;
        }
        if (near.isEmpty()) {
            hush();
            return;
        }
        answer(court);
    }

    private void ask(List<ServerPlayer> court) {
        var left = RIDDLES.stream().filter(r -> !told.contains(r)).toList();
        if (left.isEmpty()) {
            told.clear();
            left = RIDDLES;
        }
        riddle = left.get(level.getRandom().nextInt(left.size()));
        told.add(riddle);
        right = level.getRandom().nextInt(3);
        Vec3 c = spot(0, 4.4, 12);
        if (solved == 0) for (var p : court) SpellKit.say(p, "Three riddles. Stand on the stone of your answer");
        signs.add(MythPlaces.words(
                level,
                c.add(0, 1.5, 0),
                Component.literal((solved + 1) + " of " + WINS).withStyle(ChatFormatting.GOLD),
                1.1f));
        signs.add(MythPlaces.words(
                level, c, Component.literal(riddle.asks).withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD), 2.4f));
        for (int i = 0; i < 3; i++) {
            String says = i == right ? riddle.right : (i + 3 - right) % 3 == 1 ? riddle.wrong : riddle.other;
            signs.add(MythPlaces.words(
                    level,
                    stone(i).add(0, 2.5, 0),
                    Component.literal(says).withStyle(INKS[i], ChatFormatting.BOLD),
                    1.5f));
        }
        sound(c, SoundEvents.SAND_BREAK, 1.5f, .5f);
        sound(c, SoundEvents.EVOKER_PREPARE_SUMMON, 1.2f, .6f);
        stood = 0;
        on = -1;
    }

    private void answer(List<ServerPlayer> court) {
        int now = -1;
        ServerPlayer who = null;
        for (var p : court)
            for (int i = 0; i < 3; i++)
                if (p.position().subtract(stone(i)).multiply(1, 0, 1).length() < 1.6) {
                    now = i;
                    who = p;
                }
        if (now != on) {
            on = now;
            stood = 0;
            return;
        }
        if (on < 0) return;
        stood++;
        Vec3 c = stone(on);
        double a = stood * Math.PI * 2 / HOLD;
        level.sendParticles(
                ParticleTypes.END_ROD, c.x + Math.cos(a) * 1.7, c.y + .2, c.z + Math.sin(a) * 1.7, 1, 0, 0, 0, 0);
        if (stood % 10 == 0) sound(c, SoundEvents.NOTE_BLOCK_BELL.value(), 1, .6f + stood * .02f);
        if (stood < HOLD) return;
        boolean yes = on == right;
        String was = riddle.right;
        hush();
        rest = 50;
        if (!yes) {
            wrong(who, c, was);
            return;
        }
        solved++;
        level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, c.x, c.y + 1, c.z, 60, .8, .8, .8, .3);
        sound(c, SoundEvents.PLAYER_LEVELUP, 1.5f, 1);
        if (solved < WINS) {
            SpellKit.say(who, "\"" + was + ". Yes\"");
            return;
        }
        become(2);
        MythPlaces.give(who, Relics.EYE, "Crouch to see creatures through walls");
        MythPlaces.hoard(level, who, spot(0, 1, 9), 8);
        for (int s = -1; s <= 1; s += 2) {
            Vec3 e = spot(s * 1.5, 13.5, 6);
            level.sendParticles(ParticleTypes.END_ROD, e.x, e.y, e.z, 60, .3, .3, .3, .2);
        }
    }

    private void wrong(ServerPlayer who, Vec3 c, String was) {
        SpellKit.say(who, "\"No. " + was + ". Face my guardians\"");
        var bolt = EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.TRIGGERED);
        if (bolt != null) {
            bolt.snapTo(c.x, c.y, c.z);
            bolt.setVisualOnly(true);
            level.addFreshEntity(bolt);
        }
        for (int i = 0; i < 3; i++) {
            Vec3 by = spot((i - 1) * 4, 0, 9);
            var g = MythPlaces.call(level, EntityTypes.HUSK, by, 0);
            if (g == null) continue;
            g.setBaby(false);
            g.getAttribute(Attributes.MAX_HEALTH).setBaseValue(40);
            g.setHealth(40);
            g.getAttribute(Attributes.SCALE).setBaseValue(1.25);
            g.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(40);
            g.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.GOLDEN_HELMET));
            g.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.GOLDEN_SPEAR));
            for (var slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.MAINHAND)) g.setDropChance(slot, 0);
            if (!who.isCreative()) g.setTarget(who);
            guards.add(g);
            level.sendParticles(ParticleTypes.CLOUD, by.x, by.y + .5, by.z, 30, .5, .8, .5, .05);
        }
    }

    private void hush() {
        for (var s : signs) SpellKit.drop(s);
        signs.clear();
        riddle = null;
        stood = 0;
        on = -1;
    }

    int right() {
        return riddle == null ? -1 : right;
    }

    int solved() {
        return solved;
    }

    List<Mob> guards() {
        return guards;
    }

    @Override
    void close() {
        hush();
        guards.forEach(Mob::discard);
        guards.clear();
    }
}
