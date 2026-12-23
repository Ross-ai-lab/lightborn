package lightborn;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * The Sword in the Stone: eight standing stones round a rock with {@link Relics#EXCALIBUR} in it. Crouch before it to pull:
 * the knights who tried before you step out of the stones, four, then four more with their captain. Beat them and the
 * sword comes free. Run or fall, and it waits for the next.
 */
final class MythSword extends MythPlaces.Scene {
    static final int RING = 9, STONES = 8;

    private Display.ItemDisplay sword;
    private final List<Mob> knights = new ArrayList<>();
    /** 0 nobody has pulled yet, 1 and 2 the two companies, 3 it rises. */
    private int trial;

    private int pull, empty, rising;
    private ServerPlayer hero;

    MythSword(ServerLevel level, MythPlaces.Site site) {
        super(level, site);
    }

    static void build(ServerLevel level, BlockPos at) {
        for (int x = -12; x <= 12; x++) {
            int bx = x;
            MythPlaces.later(() -> {
                for (int z = -12; z <= 12; z++) {
                    double d = Math.hypot(bx, z);
                    if (d > 12.4) continue;
                    BlockPos floor = at.offset(bx, -1, z);
                    MythPlaces.level(level, floor, 12, Blocks.DIRT);
                    boolean path = Math.abs(d - 5.5) < .8 || Math.abs(bx) <= 1 && z > 0;
                    MythPlaces.set(
                            level,
                            floor,
                            path
                                    ? MythPlaces.pick(
                                            floor, 1, Blocks.MOSSY_COBBLESTONE, Blocks.COBBLESTONE, Blocks.MOSS_BLOCK)
                                    : MythPlaces.chance(floor, 1) < .3 ? Blocks.MOSS_BLOCK : Blocks.GRASS_BLOCK);
                    if (!path && d > 2.5 && MythPlaces.chance(floor, 2) < .32)
                        MythPlaces.set(
                                level,
                                floor.above(),
                                MythPlaces.pick(
                                        floor,
                                        3,
                                        Blocks.SHORT_GRASS,
                                        Blocks.SHORT_GRASS,
                                        Blocks.FERN,
                                        Blocks.WHITE_TULIP,
                                        Blocks.OXEYE_DAISY,
                                        Blocks.LILY_OF_THE_VALLEY,
                                        Blocks.AZURE_BLUET));
                }
            });
        }
        MythPlaces.later(() -> {
            for (int i = 0; i < STONES; i++) stone(level, at, i);
            // The rock, and a step before it.
            for (int x = -2; x <= 2; x++)
                for (int z = -2; z <= 2; z++) {
                    double d = Math.hypot(x, z);
                    BlockPos q = at.offset(x, 0, z);
                    if (d < 2.3)
                        MythPlaces.set(
                                level,
                                q,
                                MythPlaces.pick(q, 6, Blocks.STONE, Blocks.ANDESITE, Blocks.MOSSY_COBBLESTONE));
                    if (d < 1.3) MythPlaces.set(level, q.above(), MythPlaces.pick(q, 7, Blocks.STONE, Blocks.ANDESITE));
                }
            MythPlaces.set(level, at.above(2), Blocks.STONE);
        });
    }

    static Vec3 post(int i) {
        double a = (i + .5) * Math.PI * 2 / STONES;
        return new Vec3(Math.cos(a) * RING, 0, Math.sin(a) * RING);
    }

    private static void stone(ServerLevel level, BlockPos at, int i) {
        Vec3 c = post(i);
        int tall = 4 + (int) (MythPlaces.chance(at.offset(i, 0, 0), 9) * 3);
        for (int y = 0; y < tall; y++)
            for (int x = 0; x <= 1; x++)
                for (int z = 0; z <= 1; z++) {
                    if (y == tall - 1 && (x + z + i) % 3 == 0) continue; // Weather has had the corners.
                    BlockPos q = at.offset((int) Math.floor(c.x) + x, y, (int) Math.floor(c.z) + z);
                    Block b = y == 2 && x == i % 2
                            ? Blocks.CHISELED_STONE_BRICKS
                            : MythPlaces.pick(
                                    q, 8, Blocks.STONE, Blocks.STONE, Blocks.ANDESITE, Blocks.MOSSY_COBBLESTONE);
                    MythPlaces.set(level, q, b);
                }
        if (i % 2 == 0)
            MythPlaces.set(level, at.offset((int) Math.floor(c.x), tall, (int) Math.floor(c.z)), Blocks.LANTERN);
    }

    @Override
    void tick() {
        if (state() == 2) return;
        show();
        var near = players(26);
        knights.removeIf(k -> !k.isAlive());
        if (trial == 0) {
            wait(near);
            return;
        }
        if (trial < 3) {
            // Nobody left to fight, or its hero fell: the stones take their knights back.
            empty = near.stream().anyMatch(p -> !p.isCreative() || p == hero) ? 0 : empty + 1;
            if (empty > 100 || hero != null && !hero.isAlive() && near.isEmpty()) {
                rest();
                return;
            }
            if (age % 20 == 0)
                for (var k : knights)
                    if (k.getTarget() == null)
                        near.stream().filter(p -> !p.isCreative()).findFirst().ifPresent(k::setTarget);
            if (!knights.isEmpty()) return;
            if (trial == 1) company(2);
            else {
                trial = 3;
                rising = 0;
                sound(spot(0, 2, 0), SoundEvents.BEACON_ACTIVATE, 2, .8f);
            }
            return;
        }
        rise(near);
    }

    private void wait(List<ServerPlayer> near) {
        ServerPlayer at = null;
        for (var p : near) if (p.position().distanceTo(spot(0, 0, 0)) < 3.8) at = p;
        if (at == null) {
            pull = 0;
            return;
        }
        if (!at.isShiftKeyDown()) {
            pull = 0;
            if (age % 40 == 0) SpellKit.say(at, "Crouch to pull the sword");
            return;
        }
        pull++;
        Vec3 c = spot(0, 3, 0);
        level.sendParticles(ParticleTypes.CRIT, c.x, c.y, c.z, 3, .2, .1, .2, .1);
        if (pull % 8 == 1) sound(c, SoundEvents.GRINDSTONE_USE, .8f, .6f + pull * .01f);
        if (pull < 40) return;
        pull = 0;
        hero = at;
        SpellKit.say(at, "The stones wake. Prove yourself");
        sound(c, SoundEvents.BELL_RESONATE, 2, .6f);
        company(1);
    }

    private void company(int which) {
        trial = which;
        for (int i = 0; i < STONES; i += 2) step(post(i + which - 1), false);
        if (which == 2) {
            step(new Vec3(0, 0, -RING + 2), true);
            for (var p : players(26)) SpellKit.say(p, "Their captain comes himself");
        }
        sound(spot(0, 1, 0), SoundEvents.WITHER_SKELETON_AMBIENT, 2, .6f);
    }

    private void step(Vec3 from, boolean captain) {
        Vec3 in = from.scale(.72), at = spot(in.x, 0, in.z);
        var k = MythPlaces.call(
                level, EntityTypes.WITHER_SKELETON, at, (float) Math.toDegrees(Math.atan2(in.x, -in.z)));
        if (k == null) return;
        double health = captain ? 90 : 34;
        k.getAttribute(Attributes.MAX_HEALTH).setBaseValue(health);
        k.setHealth((float) health);
        k.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(40);
        if (captain) {
            k.getAttribute(Attributes.SCALE).setBaseValue(1.45);
            k.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(7);
            k.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(.7);
        }
        Item[] suit = captain
                ? new Item[] {
                    Items.GOLDEN_HELMET,
                    Items.NETHERITE_CHESTPLATE,
                    Items.NETHERITE_LEGGINGS,
                    Items.NETHERITE_BOOTS,
                    Items.NETHERITE_SWORD
                }
                : new Item[] {
                    Items.IRON_HELMET,
                    Items.CHAINMAIL_CHESTPLATE,
                    Items.IRON_LEGGINGS,
                    Items.IRON_BOOTS,
                    Items.IRON_SWORD
                };
        var slots = new EquipmentSlot[] {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND
        };
        for (int i = 0; i < slots.length; i++) {
            k.setItemSlot(slots[i], new ItemStack(suit[i]));
            k.setDropChance(slots[i], 0);
        }
        if (hero != null && hero.isAlive() && !hero.isCreative()) k.setTarget(hero);
        knights.add(k);
        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, at.x, at.y + 1, at.z, 40, .4, .9, .4, .04);
        level.sendParticles(ParticleTypes.SOUL, at.x, at.y + 1, at.z, 14, .4, .8, .4, .03);
    }

    private void rest() {
        knights.forEach(Mob::discard);
        knights.clear();
        trial = 0;
        empty = 0;
        hero = null;
    }

    private void show() {
        Vec3 c = spot(0, 3.55 + (trial == 3 ? Math.min(1.6, rising * .04) : 0), 0);
        if (sword == null) sword = SpellKit.effectItem(level, c, Relics.EXCALIBUR, "excalibur");
        if (sword != null) {
            sword.setPos(c.x, c.y, c.z);
            double shake = pull > 0 ? Math.sin(age * 1.9) * .05 : 0;
            SpellKit.poseItem(
                    sword,
                    new Quaternionf()
                            .rotationY(trial == 3 ? rising * .16f : .6f)
                            .rotateX((float) (Math.PI + shake)),
                    1.7f,
                    1.7f,
                    1.7f);
        }
        if (age % 4 == 0) level.sendParticles(ParticleTypes.END_ROD, c.x, c.y + .3, c.z, 1, .25, .5, .25, .01);
        // A thread of light stands over it, so it is seen over the trees.
        if (age % 6 == 0)
            for (int y = 2; y < 40; y += 2)
                level.sendParticles(
                        new DustParticleOptions(0xFFF0B0, 1.6f), true, true, c.x, c.y + y, c.z, 1, .05, .6, .05, 0);
        if (age % 30 == 0) StoryGlow.near(level, c, 13, 34);
    }

    private void rise(List<ServerPlayer> near) {
        rising++;
        Vec3 c = spot(0, 4, 0);
        Bosses.ring(level, c.add(0, rising * .02, 0), .6 + rising * .05, ParticleTypes.END_ROD, 10);
        if (rising % 10 == 0) sound(c, SoundEvents.AMETHYST_BLOCK_CHIME, 2, .7f + rising * .01f);
        if (rising < 60) return;
        ServerPlayer to = hero != null && near.contains(hero) ? hero : near.isEmpty() ? null : near.getFirst();
        if (to == null) return;
        SpellKit.drop(sword);
        sword = null;
        become(2);
        MythPlaces.give(to, Relics.EXCALIBUR, "Right-click sends out its light");
        MythPlaces.hoard(level, to, c, 8);
        level.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 140, .4, 1.4, .4, .25);
        sound(c, SoundEvents.TOTEM_USE, 1, 1.2f);
    }

    List<Mob> knights() {
        return knights;
    }

    int trial() {
        return trial;
    }

    @Override
    void close() {
        SpellKit.drop(sword);
        sword = null;
        rest();
    }
}
