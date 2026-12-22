package lightborn;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Brightness;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * One thing the player built in the {@link Siege}. Four stand on the ramparts and shoot down into the lanes; the barricade
 * and the flame trap lie in a lane. It is drawn with item displays and blocks the way with invisible barriers.
 */
final class SiegeTower {
    enum Kind {
        BALLISTA("Ballista", 40, 100, false, 24, 24, 8, "Shoots one monster at a time, from far away."),
        FROST("Frost Spire", 50, 100, false, 10, 30, 1.5, "Slows every monster near it and nips at them."),
        CANNON("Ember Cannon", 70, 100, false, 18, 56, 8, "Lobs a fire bomb into the thick of them."),
        STORM("Storm Rod", 80, 100, false, 15, 40, 6, "Lightning leaps from monster to monster, up to four."),
        FIRE("Flame Trap", 45, 0, true, 0, 10, 2.5, "A strip of fire across the lane. Nothing puts it out."),
        WALL("Barricade", 20, 180, true, 0, 0, 0, "Blocks a third of a lane. Monsters stop to chop at it.");
        final String label, about;
        final int cost, health, every;
        final boolean lane;
        final double range, power;

        Kind(String label, int cost, int health, boolean lane, double range, int every, double power, String about) {
            this.label = label;
            this.cost = cost;
            this.health = health;
            this.lane = lane;
            this.range = range;
            this.every = every;
            this.power = power;
            this.about = about;
        }

        String id() {
            return "castle_" + name().toLowerCase(Locale.ROOT);
        }

        /** What the next level costs once it stands at {@code level}, or 0 at the top. */
        int upgrade(int level) {
            return level == 1 ? cost : level == 2 ? cost * 2 : 0;
        }

        /** All the Light in one of this level. */
        int worth(int level) {
            return cost + (level > 1 ? upgrade(1) : 0) + (level > 2 ? upgrade(2) : 0);
        }

        double range(int level) {
            return range * (1 + .12 * (level - 1));
        }

        double power(int level) {
            return power * (level == 1 ? 1 : level == 2 ? 1.7 : 2.7);
        }

        float health(int level) {
            return health * (level == 1 ? 1f : level == 2 ? 1.7f : 2.7f);
        }
    }

    static final int TOP_LEVEL = 3;
    /** How near two on the ramparts may stand, middle to middle. */
    static final double SPACE = 2.9;

    private static final DustParticleOptions EMBER = new DustParticleOptions(0xFF8A2A, 1.2f);
    private static final DustParticleOptions RIME = new DustParticleOptions(0xBFF0FF, 1.1f);

    final Siege siege;
    final Kind kind;
    final BlockPos at;
    /** Lane pieces: the way monsters walk there. */
    final Direction way;

    final Vec3 foot;
    int rank;
    float health;
    boolean gone;

    private final List<Display.ItemDisplay> body = new ArrayList<>();
    private Display.ItemDisplay head;
    private final List<Display.ItemDisplay> gems = new ArrayList<>();
    private Vec3 aim = new Vec3(0, 0, 1);
    private int age, kick, wait;

    SiegeTower(Siege siege, Kind kind, BlockPos at, Direction way, int rank) {
        this.siege = siege;
        this.kind = kind;
        this.at = at;
        this.way = way;
        this.rank = rank;
        this.health = kind.health(rank);
        foot = Vec3.atBottomCenterOf(at);
        // Look out over the nearest lane until something comes.
        Vec3 best = null;
        for (var lane : Castle.Lane.values()) {
            Vec3 near = Castle.nearest(lane, foot);
            if (best == null || near.distanceToSqr(foot) < best.distanceToSqr(foot)) best = near;
        }
        Vec3 out = best.subtract(foot).multiply(1, 0, 1);
        if (out.lengthSqr() > .01) aim = out.normalize();
        draw();
        for (var b : blocks()) siege.level.setBlock(b, Blocks.BARRIER.defaultBlockState(), Block.UPDATE_ALL);
    }

    /** The invisible blocks that give it a body. */
    List<BlockPos> blocks() {
        return blocks(kind, at, way);
    }

    static List<BlockPos> blocks(Kind kind, BlockPos at, Direction way) {
        var out = new ArrayList<BlockPos>();
        if (kind == Kind.WALL) {
            var side = way.getClockWise();
            for (int o = -1; o <= 1; o++)
                for (int y = 0; y < 2; y++) out.add(at.relative(side, o).above(y));
        } else if (kind != Kind.FIRE) for (int y = 0; y < 3; y++) out.add(at.above(y));
        return out;
    }

    /** The turn that lays a lane piece's length (its x) across the lane. */
    static Quaternionf across(Direction way) {
        return new Quaternionf().rotationY(way.getStepX() != 0 ? (float) (Math.PI / 2) : 0);
    }

    // ---------------------------------------------------------------- looks

    private Display.ItemDisplay piece(String model, Vec3 where) {
        var d = SpellKit.effectItem(siege.level, where, net.minecraft.world.item.Items.STICK, model);
        if (d == null) return null;
        d.setBrightnessOverride(new Brightness(11, 11));
        d.setViewRange(2);
        return d;
    }

    private float size() {
        return kind.lane ? 1 : 1.5f + .18f * (rank - 1);
    }

    private void draw() {
        undraw();
        float s = size();
        if (kind == Kind.WALL) {
            var d = piece(kind.id(), foot);
            SpellKit.poseFromBase(d, across(way), 1, 1 + .15f * (rank - 1), 0);
            body.add(d);
        } else if (kind == Kind.FIRE) {
            var side = Vec3.atLowerCornerOf(way.getClockWise().getUnitVec3i());
            for (int o = -1; o <= 1; o++) {
                var d = piece(kind.id(), foot.add(side.scale(o * 3)));
                SpellKit.poseFromBase(d, across(way), 1, 1, 0);
                body.add(d);
            }
        } else {
            var d = piece(kind.id() + "_base", foot);
            SpellKit.poseFromBase(d, new Quaternionf(), s, s, 0);
            body.add(d);
            if (kind == Kind.BALLISTA || kind == Kind.CANNON) head = piece(kind.id() + "_head", neck());
            if (kind == Kind.FROST) {
                head = piece("castle_frost_ring", foot.add(0, 1.55 * s, 0));
                if (head != null) head.setBrightnessOverride(new Brightness(15, 15));
            }
            if (kind == Kind.STORM) {
                head = piece("storm_orb", foot.add(0, 1.62 * s, 0));
                if (head != null) {
                    head.setBrightnessOverride(new Brightness(15, 15));
                    head.setBillboardConstraints(Display.BillboardConstraints.CENTER);
                }
            }
        }
        for (int i = 1; i < rank; i++) {
            var gem = piece("orbit_crystal", foot);
            if (gem != null) gem.setBrightnessOverride(new Brightness(15, 15));
            gems.add(gem);
        }
        pose();
    }

    /** Where a turning head sits. */
    private Vec3 neck() {
        return foot.add(0, (kind == Kind.CANNON ? 11.4 : 14) / 16 * size(), 0);
    }

    Vec3 muzzle() {
        return neck().add(aim.scale(.8 * size()));
    }

    private void pose() {
        float s = size();
        if (head != null)
            switch (kind) {
                case BALLISTA, CANNON -> {
                    head.setPos(neck().subtract(aim.scale(kick * .06)));
                    SpellKit.poseItem(head, SpellShow.facing(aim), s, s, s);
                }
                case FROST -> SpellKit.poseItem(head, new Quaternionf().rotationY(age * .05f), s, s, s);
                case STORM -> {
                    float throb = s * (.62f + .1f * (float) Math.sin(age * .3) + kick * .05f);
                    SpellKit.poseItem(head, new Quaternionf(), throb, throb, throb);
                }
                default -> {}
            }
        for (int i = 0; i < gems.size(); i++) {
            var gem = gems.get(i);
            if (gem == null) continue;
            double a = age * .045 + Math.PI * 2 * i / Math.max(1, gems.size());
            Vec3 to = kind.lane
                    ? foot.add(Vec3.atLowerCornerOf(way.getClockWise().getUnitVec3i())
                                    .scale(i * 1.4 - .7 * (gems.size() - 1)))
                            .add(0, kind == Kind.WALL ? 2.5 : 1.1, 0)
                    : foot.add(Math.cos(a) * .95, 2.1 * s + .1 * Math.sin(age * .08 + i), Math.sin(a) * .95);
            gem.setPos(to);
            SpellKit.poseItem(gem, new Quaternionf().rotationY(age * .06f), .34f, .34f, .34f);
        }
    }

    private void undraw() {
        body.forEach(SpellKit::drop);
        gems.forEach(SpellKit::drop);
        SpellKit.drop(head);
        body.clear();
        gems.clear();
        head = null;
    }

    // ---------------------------------------------------------------- life

    void raise() {
        rank++;
        health = kind.health(rank);
        draw();
        SpellKit.sound(siege.level, foot, SoundEvents.SMITHING_TABLE_USE, 1, 1.2f);
        siege.level.sendParticles(ParticleTypes.END_ROD, foot.x, foot.y + 1.4, foot.z, 24, .5, .8, .5, .06);
    }

    void mend() {
        health = kind.health(rank);
    }

    boolean hurt(float amount) {
        if (gone || kind == Kind.FIRE) return false;
        health -= amount;
        var level = siege.level;
        level.sendParticles(ParticleTypes.CRIT, foot.x, foot.y + 1.1, foot.z, 6, .5, .5, .5, .1);
        SpellKit.sound(level, foot, kind == Kind.WALL ? SoundEvents.WOOD_HIT : SoundEvents.STONE_HIT, 1, .8f);
        if (health > 0) return false;
        siege.tell(kind.label + " destroyed", net.minecraft.ChatFormatting.RED);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, foot.x, foot.y + 1, foot.z, 30, .6, .8, .6, .03);
        level.sendParticles(ParticleTypes.EXPLOSION, foot.x, foot.y + 1, foot.z, 2, .4, .4, .4, 0);
        SpellKit.sound(level, foot, SoundEvents.GENERIC_EXPLODE.value(), .8f, 1.2f);
        remove();
        siege.towers.remove(this);
        return true;
    }

    void remove() {
        if (gone) return;
        gone = true;
        undraw();
        for (var b : blocks())
            if (siege.level.getBlockState(b).is(Blocks.BARRIER))
                siege.level.setBlock(b, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
    }

    void tick() {
        age++;
        if (kick > 0) kick--;
        var level = siege.level;
        if (health < kind.health(rank) * .5f && age % 8 == 0)
            level.sendParticles(ParticleTypes.SMOKE, foot.x, foot.y + 1.8, foot.z, 2, .3, .3, .3, .01);
        switch (kind) {
            case BALLISTA -> ballista();
            case CANNON -> cannon();
            case FROST -> frost();
            case STORM -> storm();
            case FIRE -> fire();
            case WALL -> {}
        }
        if (head != null || !gems.isEmpty()) pose();
    }

    /** Turns the head toward a point; true once it is on it. */
    private boolean turn(Vec3 to) {
        Vec3 want = to.subtract(neck()).normalize();
        Vec3 next = aim.lerp(want, .35);
        aim = next.lengthSqr() < 1e-4 ? want : next.normalize();
        return aim.dot(want) > .985;
    }

    private void ballista() {
        var foe = siege.first(foot.add(0, 2.6, 0), kind.range(rank), true);
        if (wait > 0) wait--;
        if (foe == null) return;
        Vec3 to = SpellKit.chest(foe.mob);
        if (!turn(to) || wait > 0) return;
        wait = kind.every;
        kick = 6;
        var level = siege.level;
        Vec3 from = muzzle();
        int flight = Math.max(2, (int) (from.distanceTo(to) / 4));
        var bolt = piece("castle_bolt", from);
        Vec3 dir = to.subtract(from).normalize();
        if (bolt != null) {
            bolt.setPosRotInterpolationDuration(flight);
            SpellKit.poseItem(bolt, SpellShow.facing(dir), 1.1f, 1.1f, 1.1f);
            Scheduler.later(1, () -> bolt.setPos(to));
            SpellKit.dropLater(bolt, flight + 2);
        }
        SpellKit.sound(level, from, SoundEvents.CROSSBOW_SHOOT, .9f, .7f);
        Scheduler.later(flight, () -> {
            if (!foe.mob.isAlive()) return;
            Siege.strike(level, foe.mob, kind.power(rank));
            Vec3 c = SpellKit.chest(foe.mob);
            level.sendParticles(ParticleTypes.CRIT, c.x, c.y, c.z, 8, .2, .2, .2, .25);
            SpellKit.sound(level, c, SoundEvents.CROSSBOW_HIT, .7f, 1);
        });
    }

    private void cannon() {
        var foe = siege.first(foot, kind.range(rank), false);
        if (wait > 0) wait--;
        if (foe == null) return;
        // Leads its mark a little: the bomb takes three quarters of a second.
        Vec3 to = foe.mob.position().add(foe.mob.getDeltaMovement().multiply(8, 0, 8));
        Vec3 high = to.add(0, 4 + foot.distanceTo(to) * .35, 0);
        if (!turn(high) || wait > 0) return;
        wait = kind.every;
        kick = 10;
        var level = siege.level;
        Vec3 from = muzzle();
        SpellKit.sound(level, from, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1, .7f);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, from.x, from.y, from.z, 8, .15, .15, .15, .04);
        var ball = piece("castle_bomb", from);
        if (ball != null) ball.setBrightnessOverride(new Brightness(15, 15));
        int flight = 15;
        double arch = 3 + from.distanceTo(to) * .16;
        for (int i = 1; i <= flight; i++) {
            double k = i / (double) flight;
            Vec3 p = from.lerp(to, k).add(0, Math.sin(k * Math.PI) * arch, 0);
            int step = i;
            Scheduler.later(i, () -> {
                if (ball != null) {
                    ball.setPos(p);
                    SpellKit.poseItem(ball, new Quaternionf().rotationXYZ(step * .5f, step * .3f, 0), .8f, .8f, .8f);
                }
                level.sendParticles(EMBER, p.x, p.y, p.z, 3, .1, .1, .1, 0);
                if (step < flight) return;
                SpellKit.drop(ball);
                level.sendParticles(ParticleTypes.EXPLOSION, p.x, p.y + .5, p.z, 2, .5, .2, .5, 0);
                level.sendParticles(ParticleTypes.FLAME, p.x, p.y + .4, p.z, 34, 1, .3, 1, .09);
                level.sendParticles(ParticleTypes.LAVA, p.x, p.y + .4, p.z, 6, .6, .2, .6, 0);
                SpellKit.sound(level, p, SoundEvents.GENERIC_EXPLODE.value(), .7f, 1.3f);
                for (var hit : siege.near(p, 3.2)) {
                    Siege.strike(level, hit.mob, kind.power(rank));
                    if (hit.mob.isAlive()) hit.mob.igniteForSeconds(2);
                }
            });
        }
    }

    private void frost() {
        if (age % kind.every != 0) return;
        var caught = siege.near(foot, kind.range(rank));
        if (caught.isEmpty()) return;
        kick = 6;
        var level = siege.level;
        for (int i = 0; i < 26; i++) {
            double a = Math.PI * 2 * i / 26;
            // Snow thrown outward from the spire, falling into the lane.
            level.sendParticles(
                    ParticleTypes.SNOWFLAKE, foot.x, foot.y + 2.4, foot.z, 0, Math.cos(a), -.12, Math.sin(a), .55);
        }
        SpellKit.sound(level, foot, SoundEvents.POWDER_SNOW_STEP, 1, .7f);
        for (var foe : caught) {
            Siege.strike(level, foe.mob, kind.power(rank));
            foe.mob.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 45, rank, false, false, false));
            Vec3 c = SpellKit.chest(foe.mob);
            level.sendParticles(RIME, c.x, c.y, c.z, 5, .3, .4, .3, 0);
        }
    }

    private void storm() {
        if (wait > 0) wait--;
        if (wait > 0) return;
        var foe = siege.first(foot, kind.range(rank), false);
        if (foe == null) return;
        wait = kind.every;
        kick = 8;
        var level = siege.level;
        Vec3 from = foot.add(0, 1.6 * size(), 0);
        var hit = new ArrayList<SiegeFoe>();
        for (int i = 0; i < 4 && foe != null; i++) {
            Vec3 to = SpellKit.chest(foe.mob);
            StormSpells.bolt(level, from, to);
            Siege.strike(level, foe.mob, kind.power(rank) * Math.pow(.8, i));
            hit.add(foe);
            from = to;
            foe = siege.near(to, 6).stream()
                    .filter(f -> !hit.contains(f) && f.mob.isAlive())
                    .min(java.util.Comparator.comparingDouble(f -> f.mob.distanceToSqr(to)))
                    .orElse(null);
        }
        SpellKit.sound(level, foot, SoundEvents.TRIDENT_THUNDER.value(), .35f, 1.8f);
    }

    private void fire() {
        var level = siege.level;
        Vec3 side = Vec3.atLowerCornerOf(way.getClockWise().getUnitVec3i());
        if (age % 3 == 0) {
            Vec3 p = foot.add(side.scale(level.getRandom().nextDouble() * 9 - 4.5));
            level.sendParticles(ParticleTypes.FLAME, p.x, p.y + .25, p.z, 2, .3, .05, .3, .01);
        }
        if (age % kind.every != 0) return;
        var half = side.scale(4.5).add(Vec3.atLowerCornerOf(way.getUnitVec3i()).scale(1));
        var strip = new AABB(foot.subtract(half), foot.add(half).add(0, 1.6, 0));
        boolean any = false;
        for (var foe : List.copyOf(siege.foes)) {
            if (!foe.mob.isAlive() || !foe.mob.getBoundingBox().intersects(strip)) continue;
            any = true;
            Siege.strike(level, foe.mob, kind.power(rank));
            if (foe.mob.isAlive()) foe.mob.igniteForSeconds(3);
        }
        if (!any) return;
        for (int i = 0; i < 9; i++) {
            Vec3 p = foot.add(side.scale(i - 4));
            level.sendParticles(ParticleTypes.FLAME, p.x, p.y + .6, p.z, 4, .3, .5, .3, .03);
        }
        if (age % 20 == 0) SpellKit.sound(level, foot, SoundEvents.BLAZE_SHOOT, .5f, .8f);
    }
}
