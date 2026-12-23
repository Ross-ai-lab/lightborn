package lightborn;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * What a {@link Siege} pays, as in Dungeon Defenders (owner, 2026-12-23): every fallen monster leaves gems of Light to
 * run through, some leave staffs and armour, and chests of Light wait after a wave. What still lies about when the wave
 * is held flies to the player, so nothing is lost by fighting on.
 */
final class SiegeLoot {
    private final Siege siege;
    private final List<Gem> gems = new ArrayList<>();
    private final List<ItemEntity> drops = new ArrayList<>();
    /** Which chests stand unopened, by their place in {@link CastleMap#chests}, and the Light in each. */
    final List<Integer> chests = new ArrayList<>();

    int purse;

    SiegeLoot(Siege siege) {
        this.siege = siege;
    }

    private static final class Gem {
        final Display.ItemDisplay body;
        final int value;
        final float size;
        Vec3 at, v;
        int age;
        boolean called;

        Gem(Display.ItemDisplay body, int value, float size, Vec3 at, Vec3 v) {
            this.body = body;
            this.value = value;
            this.size = size;
            this.at = at;
            this.v = v;
        }
    }

    /** So much Light, burst into so many gems. */
    void gems(Vec3 at, int value, int pieces) {
        var random = siege.level.getRandom();
        for (int i = 0; i < pieces; i++) {
            int worth = value / pieces + (i < value % pieces ? 1 : 0);
            if (worth <= 0) continue;
            String model = worth <= 4 ? "castle_gem" : worth <= 9 ? "castle_gem_blue" : "castle_gem_gold";
            var d = SpellKit.effectItem(siege.level, at, Items.STICK, model);
            if (d == null) {
                siege.earn(worth);
                continue;
            }
            d.setBrightnessOverride(new Brightness(15, 15));
            d.setViewRange(2);
            gems.add(new Gem(
                    d,
                    worth,
                    worth <= 4 ? .5f : worth <= 9 ? .62f : .8f,
                    at,
                    new Vec3(random.nextGaussian() * .1, .28 + random.nextDouble() * .12, random.nextGaussian() * .1)));
        }
    }

    /** What a fallen monster leaves behind. */
    void reward(SiegeFoe foe) {
        Vec3 c = SpellKit.chest(foe.mob);
        // What a Dark Mage raised has been paid for already.
        if (foe.raised) return;
        gems(c, foe.kind.light, foe.kind == SiegeFoe.Kind.BOSS ? 12 : foe.big() ? 4 : 1);
        if (foe.kind == SiegeFoe.Kind.BOSS) for (int i = 0; i < 3; i++) drop(c, 4);
        else if (foe.kind == SiegeFoe.Kind.GIANT) for (int i = 0; i < 2; i++) drop(c, 3);
        else if (foe.kind == SiegeFoe.Kind.OGRE) drop(c, 2);
        else if (siege.level.getRandom().nextFloat() < foe.kind.spoils) drop(c, 1);
    }

    /** A staff or a piece of armour; {@code good} from 1 to 4 makes the rarer kinds likelier. */
    void drop(Vec3 at, int good) {
        var random = siege.level.getRandom();
        int step = (siege.wave >= 3 ? 1 : 0) + siege.round - 1 + (good >= 4 ? 1 : 0) + siege.challenge.loot / 2;
        var tier = ModItems.Tier.values()[Math.min(2, step)];
        var kinds = new ModItems.Kind[] {
            ModItems.Kind.STAFF,
            ModItems.Kind.STAFF,
            ModItems.Kind.STAFF,
            ModItems.Kind.HELMET,
            ModItems.Kind.CHESTPLATE,
            ModItems.Kind.LEGGINGS,
            ModItems.Kind.BOOTS
        };
        var rarity = LootRoller.rollRarity(random, 1.5 + good * 1.5 + siege.challenge.loot * 3);
        int floor = Math.min(3, (good >= 4 ? 2 : 1) + siege.challenge.loot / 2);
        if (rarity.ordinal() < floor) rarity = LootRoller.Rarity.values()[floor];
        var stack = LootRoller.roll(random, rarity, tier, kinds[random.nextInt(kinds.length)]);
        var item = new ItemEntity(siege.level, at.x, at.y, at.z, stack);
        item.setDeltaMovement(random.nextGaussian() * .08, .3, random.nextGaussian() * .08);
        item.setDefaultPickUpDelay();
        item.setUnlimitedLifetime();
        siege.level.addFreshEntity(item);
        LootBeams.onDrop(item, rarity);
        drops.add(item);
    }

    private ServerPlayer near(Vec3 at) {
        ServerPlayer best = null;
        for (var p : siege.players())
            if (p.isAlive()
                    && !p.isSpectator()
                    && (best == null
                            || p.position().distanceToSqr(at) < best.position().distanceToSqr(at))) best = p;
        return best;
    }

    /** Everything lying about comes to whoever is nearest. */
    void call() {
        gems.forEach(g -> g.called = true);
        for (var item : drops) {
            var p = item.isAlive() ? near(item.position()) : null;
            if (p == null) continue;
            item.setPos(p.getX(), p.getY() + .3, p.getZ());
            item.setDeltaMovement(Vec3.ZERO);
            item.setNoPickUpDelay();
        }
        drops.clear();
    }

    void tick() {
        for (var g : List.copyOf(gems)) {
            g.age++;
            var p = near(g.at);
            Vec3 to = p == null ? null : p.position().add(0, .9, 0);
            double far = to == null ? 999 : to.distanceTo(g.at);
            // The castle test's stand-in cannot walk: its gems come after a while, as if picked up on the way.
            if (siege.pilot != null && g.age > 80) g.called = true;
            if (far < 1.1 && g.age > 8) {
                gems.remove(g);
                SpellKit.drop(g.body);
                siege.earn(g.value);
                siege.level.playSound(
                        null,
                        p.blockPosition(),
                        SoundEvents.EXPERIENCE_ORB_PICKUP,
                        SoundSource.PLAYERS,
                        .35f,
                        1.1f + siege.level.getRandom().nextFloat() * .7f);
                continue;
            }
            if (to != null && g.age > 10 && (g.called || far < 5.5)) {
                double pace = Math.min(1.6, .25 + g.age * .004 + (g.called ? .5 : .15));
                g.v = g.v.lerp(to.subtract(g.at).normalize().scale(pace), .4);
                g.at = g.at.add(g.v);
            } else if (g.v.lengthSqr() > 1e-6) {
                g.v = g.v.multiply(.94, 1, .94).add(0, -.035, 0);
                Vec3 next = g.at.add(g.v);
                double floor = SpellKit.floor(siege.level, g.at.add(0, .2, 0), 12).y + .28;
                if (next.y <= floor) {
                    next = new Vec3(next.x, floor, next.z);
                    g.v = Math.abs(g.v.y) > .12 ? new Vec3(g.v.x * .5, -g.v.y * .35, g.v.z * .5) : Vec3.ZERO;
                }
                if (siege.wall(next)) g.v = new Vec3(-g.v.x * .3, g.v.y, -g.v.z * .3);
                else g.at = next;
            }
            g.body.setPos(g.at);
            SpellKit.poseItem(g.body, new Quaternionf().rotationY(g.age * .09f), g.size, g.size, g.size);
        }
        drops.removeIf(i -> !i.isAlive());
        for (int i : chests) {
            var at = Castle.chests().get(i);
            if ((siege.level.getGameTime() + i * 3) % 7 == 0)
                siege.level.sendParticles(
                        ParticleTypes.END_ROD,
                        true,
                        true,
                        at.getX() + .5,
                        at.getY() + 1.1 + siege.level.getRandom().nextDouble() * 2.4,
                        at.getZ() + .5,
                        1,
                        .12,
                        .1,
                        .12,
                        .004);
        }
    }

    int dropped() {
        return drops.size();
    }

    /** Light not yet picked up. */
    int lying() {
        return gems.stream().mapToInt(g -> g.value).sum();
    }

    // ---------------------------------------------------------------- chests

    /** Sets out the chests after a wave: what was left in the last ones comes with them. */
    void fill(int light) {
        int all = light + purse * chests.size(), n = Castle.chests().size();
        clearChests();
        for (int i = 0; i < n; i++) chests.add(i);
        purse = Math.round(all / (float) n);
        set();
    }

    void restore(List<Integer> kept, int light) {
        clearChests();
        for (int i : kept) if (i >= 0 && i < Castle.chests().size()) chests.add(i);
        purse = light;
        set();
    }

    private void set() {
        for (int i : chests) {
            var at = Castle.chests().get(i);
            var to = Castle.crystal().subtract(Vec3.atBottomCenterOf(at));
            siege.level.setBlock(
                    at,
                    Blocks.CHEST
                            .defaultBlockState()
                            .setValue(ChestBlock.FACING, Direction.getApproximateNearest(to.x, 0, to.z)),
                    Block.UPDATE_ALL);
        }
    }

    private void clearChests() {
        for (int i : chests) gone(Castle.chests().get(i));
        chests.clear();
    }

    private void gone(BlockPos at) {
        if (siege.level.getBlockState(at).is(Blocks.CHEST))
            siege.level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
    }

    /** A click on one: the lid springs open and its Light leaps out. */
    boolean open(BlockPos at) {
        int i = Castle.chests().indexOf(at);
        if (!chests.remove((Integer) i)) return false;
        siege.level.blockEvent(at, Blocks.CHEST, 1, 1);
        Vec3 c = Vec3.atCenterOf(at).add(0, .5, 0);
        SpellKit.sound(siege.level, c, SoundEvents.CHEST_OPEN, 1, 1);
        SpellKit.sound(siege.level, c, SoundEvents.AMETHYST_BLOCK_CHIME, 1.4f, 1);
        gems(c, purse, 6);
        siege.level.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 18, .2, .2, .2, .07);
        Scheduler.later(30, () -> {
            if (chests.contains(i)) return;
            siege.level.sendParticles(ParticleTypes.POOF, c.x, c.y - .4, c.z, 14, .3, .3, .3, .02);
            gone(at);
        });
        siege.opened();
        return true;
    }

    /** The stand-in opens them all. */
    void openAll() {
        for (int i : List.copyOf(chests)) open(Castle.chests().get(i));
    }

    void sweep() {
        for (var g : gems) SpellKit.drop(g.body);
        gems.clear();
        drops.clear();
        clearChests();
        purse = 0;
    }
}
