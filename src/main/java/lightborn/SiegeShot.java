package lightborn;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * Anything a tower of the {@link Siege} throws: it flies, falls, follows a monster, passes through or bounces, and tells
 * its tower what it hit. The players' own towers never stop it.
 */
final class SiegeShot {
    final Siege siege;
    final SiegeTower by;
    private final Display.ItemDisplay body;
    private final float size;

    Vec3 at, v;
    /** The monster it follows, how sharply it turns, and a place to go once there is none. */
    SiegeFoe seek;

    double turn;
    Vec3 home;
    double gravity, reach = .45;
    /** How many monsters it still passes through, and how many walls it still bounces off. */
    int pierce, bounces, life = 90;
    /** It passes through walls; it tumbles as it flies; it stays on the ground. */
    boolean ghostly, tumbles, rolls;

    ParticleOptions trail;
    BiConsumer<SiegeShot, SiegeFoe> hit = (s, f) -> {};
    Consumer<SiegeShot> last = s -> {};
    final List<SiegeFoe> struck = new ArrayList<>();
    private int age;
    private boolean over;

    SiegeShot(SiegeTower by, String model, double size, Vec3 at, Vec3 v) {
        this.siege = by.siege;
        this.by = by;
        this.size = (float) size;
        this.at = at;
        this.v = v;
        body = SpellKit.effectItem(siege.level, at, Items.STICK, model);
        if (body != null) {
            body.setBrightnessOverride(new Brightness(15, 15));
            body.setViewRange(2);
            SpellKit.poseItem(body, facing(), this.size, this.size, this.size);
        }
        siege.shots.add(this);
    }

    private Quaternionf facing() {
        var q = v.lengthSqr() < 1e-6 ? new Quaternionf() : SiegeTower.along(v.normalize());
        return tumbles || rolls ? q.rotateX(age * .55f) : q;
    }

    /** Takes it out of the air without a last act. */
    void drop() {
        over = true;
        SpellKit.drop(body);
    }

    private void end() {
        if (over) return;
        last.accept(this);
        drop();
    }

    /** One tick; false once it is gone. */
    boolean tick() {
        if (over) return false;
        if (++age > life) {
            end();
            return false;
        }
        double speed = v.length();
        if (seek != null && !seek.target()) {
            seek = null;
            // Its monster fell: the next one near it will do.
            if (home == null)
                for (var f : siege.near(at, 9)) if (seek == null && f.target() && !struck.contains(f)) seek = f;
        }
        Vec3 goal = seek != null ? SpellKit.chest(seek.mob) : home;
        if (goal != null && turn > 0) {
            Vec3 to = goal.subtract(at);
            if (seek == null && to.length() < 1) {
                end();
                return false;
            }
            Vec3 way = v.normalize().lerp(to.normalize(), Math.min(1, turn + age * .012));
            v = (way.lengthSqr() < 1e-5 ? to.normalize() : way.normalize()).scale(speed);
        }
        v = v.add(0, -gravity, 0);
        int steps = Math.max(1, (int) Math.ceil(v.length() / .45));
        Vec3 step = v.scale(1.0 / steps);
        for (int i = 0; i < steps && !over; i++) {
            Vec3 next = at.add(step);
            if (!ghostly && siege.wall(next)) {
                if (rolls && siege.wall(new Vec3(at.x, next.y, at.z)) && !siege.wall(new Vec3(next.x, at.y, next.z))) {
                    // Along the ground.
                    v = v.multiply(1, 0, 1);
                    step = step.multiply(1, 0, 1);
                    next = at.add(step);
                } else if (bounces-- > 0) {
                    boolean x = siege.wall(new Vec3(next.x, at.y, at.z)), z = siege.wall(new Vec3(at.x, at.y, next.z));
                    boolean y = siege.wall(new Vec3(at.x, next.y, at.z));
                    if (!x && !z && !y) x = z = true;
                    v = new Vec3(x ? -v.x : v.x, y ? -v.y * .4 : v.y, z ? -v.z : v.z);
                    struck.clear();
                    break;
                } else {
                    end();
                    return false;
                }
            }
            at = next;
            touch();
        }
        if (over) return false;
        if (body != null) {
            body.setPos(at);
            SpellKit.poseItem(body, facing(), size, size, size);
        }
        if (trail != null) siege.level.sendParticles(trail, at.x, at.y, at.z, 1, .05, .05, .05, 0);
        return true;
    }

    private void touch() {
        for (var f : List.copyOf(siege.foes)) {
            if (over) return;
            if (!f.target() || struck.contains(f)) continue;
            double wide = reach + f.mob.getBbWidth() * .5, high = f.mob.getBbHeight();
            double dy = at.y - f.mob.getY();
            if (Siege.flat(at, f.mob.position()) > wide || dy < -.6 || dy > high + reach) continue;
            struck.add(f);
            hit.accept(this, f);
            if (pierce-- <= 0) end();
        }
    }

    /** The throw that carries something from one place to another in so many ticks, falling by {@code gravity}. */
    static Vec3 lob(Vec3 from, Vec3 to, int ticks, double gravity) {
        Vec3 d = to.subtract(from).scale(1.0 / ticks);
        return d.add(0, gravity * (ticks + 1) / 2.0, 0);
    }
}
