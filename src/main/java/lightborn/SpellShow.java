package lightborn;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * One running cast of a spell that plays out over time (2026-12-22, the ten mythology spells): it steps once a tick
 * until it says it is over, and every display it put up goes with it, whatever ended it. A spell of this kind is one
 * class with a {@code cast}, a {@code step} and its numbers read at the cast.
 */
abstract class SpellShow {
    private static final List<SpellShow> RUNNING = new ArrayList<>();

    final Spell spell;
    final ServerPlayer owner;
    final ServerLevel level;
    final CastContext.Cast cast = CastContext.current();
    final double dmg;
    int age;
    private final List<Display> pieces = new ArrayList<>();

    SpellShow(Spell spell, ServerPlayer owner, double dmg) {
        this.spell = spell;
        this.owner = owner;
        this.level = owner.level();
        this.dmg = dmg;
        RUNNING.add(this);
    }

    /** One tick, {@link #age} counting from 1; false once it is over. */
    abstract boolean step();

    /** Anything besides its displays to put right when it ends, early or not. */
    void end() {}

    static void tick() {
        for (var show : List.copyOf(RUNNING)) {
            show.age++;
            boolean gone = show.owner.isRemoved() || show.owner.level() != show.level;
            if (gone || !show.step()) show.stop();
        }
    }

    static void clear() {
        for (var show : List.copyOf(RUNNING)) show.stop();
    }

    final void stop() {
        if (!RUNNING.remove(this)) return;
        end();
        pieces.forEach(SpellKit::drop);
    }

    /** The running casts of one kind, for a spell that asks about its own (a shield's hits) and for tests. */
    static <T extends SpellShow> List<T> running(Class<T> kind) {
        var out = new ArrayList<T>();
        for (var show : RUNNING) if (kind.isInstance(show)) out.add(kind.cast(show));
        return out;
    }

    // ---------------------------------------------------------------- pieces

    /** A model put up at {@code at}, nothing wide until it is first posed. */
    final Display.ItemDisplay piece(String model, Vec3 at) {
        var d = SpellKit.effectItem(level, at, Items.STICK, model);
        if (d == null) return null;
        SpellKit.poseItem(d, new Quaternionf(), 0, 0, 0);
        pieces.add(d);
        return d;
    }

    final void drop(Display d) {
        pieces.remove(d);
        SpellKit.drop(d);
    }

    /** Puts a piece at {@code at}, turned and sized, gliding there over one tick. */
    static void put(Display.ItemDisplay d, Vec3 at, Quaternionf turn, double x, double y, double z) {
        if (d == null) return;
        d.setPos(at.x, at.y, at.z);
        SpellKit.poseItem(d, turn, (float) x, (float) y, (float) z);
    }

    static void put(Display.ItemDisplay d, Vec3 at, Quaternionf turn, double size) {
        put(d, at, turn, size, size, size);
    }

    /** Turns a model whose front is its north side to face along {@code dir}. */
    static Quaternionf facing(Vec3 dir) {
        double flat = Math.sqrt(dir.x * dir.x + dir.z * dir.z);
        return new Quaternionf().rotationY((float) Math.atan2(dir.x, dir.z)).rotateX((float) -Math.atan2(dir.y, flat));
    }

    /** The turn that sets a model's front along {@code front} and its top along {@code top} (at right angles). */
    static Quaternionf set(Vec3 front, Vec3 top) {
        Vector3f z = front.normalize().toVector3f(), y = top.normalize().toVector3f();
        Vector3f x = new Vector3f(y).cross(z);
        return new Quaternionf().setFromNormalized(new Matrix3f(x, y, z));
    }

    // ---------------------------------------------------------------- sums

    /** Eases 0 to 1 with a little overshoot, for things that spring up. */
    static double spring(double k) {
        k = Math.clamp(k, 0, 1) - 1;
        return 1 + 2.2 * k * k * k + 1.2 * k * k;
    }

    static double smooth(double k) {
        k = Math.clamp(k, 0, 1);
        return k * k * (3 - 2 * k);
    }

    static Vec3 round(double angle) {
        return new Vec3(Math.cos(angle), 0, Math.sin(angle));
    }

    /** The caster's look, flat. */
    static Vec3 ahead(ServerPlayer p) {
        Vec3 flat = p.getLookAngle().multiply(1, 0, 1);
        if (flat.lengthSqr() > 1e-4) return flat.normalize();
        double yaw = Math.toRadians(p.getYRot());
        return new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
    }

    /** To the right of a flat direction. */
    static Vec3 right(Vec3 dir) {
        return new Vec3(-dir.z, 0, dir.x);
    }

    // ---------------------------------------------------------------- the world

    final void hit(LivingEntity e, double amount) {
        Spells.hit(owner, e, amount, spell, cast);
    }

    final boolean perk(String name) {
        boolean[] has = {false};
        CastContext.resume(cast, () -> has[0] = SpellUpgrades.perk(owner, spell, name));
        return has[0];
    }

    /** Where the caster means to strike: the chest of the creature looked at, else the point under the crosshair. */
    final Vec3 mark(double range) {
        var seen = Spells.lookTarget(owner, range);
        return seen != null ? SpellKit.chest(seen) : SpellKit.aim(level, owner, range);
    }

    /** What the spell may strike within {@code r} of {@code at}, nearest first. */
    final List<LivingEntity> near(Vec3 at, double r) {
        return near(at, r, e -> true);
    }

    final List<LivingEntity> near(Vec3 at, double r, Predicate<LivingEntity> also) {
        var all = new ArrayList<>(level.getEntitiesOfClass(
                LivingEntity.class,
                new AABB(at, at).inflate(r),
                e -> Spells.canHitArea(owner, e)
                        && also.test(e)
                        && e.getBoundingBox().distanceToSqr(at) <= r * r));
        all.sort(Comparator.comparingDouble(e -> e.distanceToSqr(at)));
        return all;
    }

    /** As {@link #near}, monsters only: what a spell goes looking for by itself. */
    final List<LivingEntity> monsters(Vec3 at, double r) {
        return near(at, r, e -> SpellKit.monster(owner, e));
    }

    final void sound(Vec3 at, SoundEvent s, float volume, float pitch) {
        SpellKit.sound(level, at, s, volume, pitch);
    }

    final void puff(ParticleOptions p, Vec3 at, int n, double sx, double sy, double sz, double speed) {
        level.sendParticles(p, true, true, at.x, at.y, at.z, n, sx, sy, sz, speed);
    }

    static DustParticleOptions dust(int colour, double size) {
        return new DustParticleOptions(colour, (float) size);
    }

    final double random(double span) {
        return (level.getRandom().nextDouble() - .5) * span;
    }
}
