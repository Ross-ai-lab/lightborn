package lightborn;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** The luminous statue, with ten articulated arms and palms that follow their own paths to the strike. */
final class GuanyinFigure {
    // Alternate sides and change height on every successive strike, using the full fan once per rotation.
    private static final int[] STRIKE_ORDER = {8, 1, 6, 3, 4, 9, 0, 7, 2, 5};
    static final int ARMS = STRIKE_ORDER.length;
    private static final float HEIGHT = 7.8f;
    private final ServerLevel level;
    private final Display.ItemDisplay body;
    private final List<Arm> arms = new ArrayList<>();

    private record Arm(Display.ItemDisplay upper, Display.ItemDisplay lower, Display.ItemDisplay palm) {}

    static int strikingArm(int index) {
        return STRIKE_ORDER[index];
    }

    GuanyinFigure(ServerLevel level, Vec3 mark) {
        this.level = level;
        body = SpellKit.effectItem(level, mark, Items.GOLD_INGOT, "guanyin_body");
        for (int i = 0; i < ARMS; i++)
            arms.add(new Arm(
                    SpellKit.effectItem(level, mark, Items.GOLD_INGOT, "guanyin_arm"),
                    SpellKit.effectItem(level, mark, Items.GOLD_INGOT, "guanyin_arm"),
                    SpellKit.effectItem(level, mark, Items.GOLD_INGOT, "guanyin_palm")));
    }

    void render(Vec3 mark, float yaw, long age, Guanyin.Palm[] palms) {
        float heading = (float) Math.toRadians(-yaw);
        Vec3 forward = new Vec3(Math.sin(heading), 0, Math.cos(heading));
        Vec3 right = new Vec3(forward.z, 0, -forward.x);
        float rise = (float) Math.min(1, .25 + age / 9.0);
        Vec3 base = mark.subtract(forward.scale(3.1)).add(0, 4.35 * rise, 0);
        // Item displays face their model's -Z side forward in the NONE item context.
        pose(
                body,
                base,
                new Quaternionf().rotationY(heading + (float) Math.PI),
                HEIGHT * rise,
                HEIGHT * rise,
                HEIGHT * rise);
        for (int i = 0; i < arms.size(); i++) {
            int side = i % 2 == 0 ? 1 : -1;
            int row = i / 2;
            double angle = Math.toRadians(-21 + row * 23);
            Vec3 outward = right.scale(side * Math.cos(angle)).add(0, Math.sin(angle), 0);
            double tier = (row - 2) * .25;
            Vec3 shoulder = base.add(right.scale(side * (1.05 + Math.abs(tier) * .24) * rise))
                    .add(0, (.7 + tier) * rise, 0)
                    .subtract(forward.scale((.17 + .1 * row) * rise));
            Vec3 elbow = shoulder.add(outward.scale(1.75 * rise)).subtract(forward.scale(.37));
            Vec3 wrist = elbow.add(outward.scale((1.56 + row * .085) * rise)).add(forward.scale(.54 * rise));
            float palmSize = rise * 1.35f;
            Quaternionf hand = new Quaternionf().rotationY(heading).rotateZ((float) (side * (-.86 + row * .21)));
            Guanyin.Palm strike = palms[i];
            if (strike != null) {
                long strikeAge = age - strike.launch();
                int strikeTicks = Guanyin.STRIKE_TICKS;
                double extend = strikeAge <= strikeTicks
                        ? 1 - Math.pow(1 - strikeAge / (double) strikeTicks, 2)
                        : 1 - (strikeAge - strikeTicks) / (double) Guanyin.RECOVERY_TICKS;
                Vec3 impact = strike.point();
                Vec3 thrust = impact.subtract(wrist).normalize();
                // Upper hands sweep down and lower hands rise. The arc vanishes at contact with the same aim point.
                double arc = 4 * extend * (1 - extend);
                Vec3 swing = right.scale(side * (1.05 + row * .18)).add(0, 1.65 * tier, 0);
                wrist = wrist.lerp(impact.subtract(thrust.scale(.68)), extend).add(swing.scale(arc));
                Vec3 bend = shoulder.lerp(wrist, .53)
                        .add(right.scale(side * (.58 + row * .15)))
                        .add(0, .45 + tier, 0);
                elbow = elbow.lerp(bend, extend);
                palmSize += (float) (extend * 1.1);
                hand.slerp(turn(thrust), (float) extend);
                if (strikeAge == 1 || strikeAge == strikeTicks) SpellKit.line(level, elbow, wrist, Guanyin.GOLD, .7);
            }
            Arm arm = arms.get(i);
            segment(arm.upper(), shoulder, elbow, .69f * rise);
            segment(arm.lower(), elbow, wrist, .58f * rise);
            pose(arm.palm(), wrist, hand, palmSize, palmSize, palmSize);
        }
        if (age < 12 && age % 3 == 1)
            level.sendParticles(ParticleTypes.END_ROD, base.x, base.y, base.z, 18, 1.7 * rise, 2.2 * rise, .48, .03);
    }

    private static Quaternionf turn(Vec3 direction) {
        return new Quaternionf().rotationTo(0, 1, 0, (float) direction.x, (float) direction.y, (float) direction.z);
    }

    private static void segment(Display.ItemDisplay model, Vec3 from, Vec3 to, float width) {
        Vec3 vector = to.subtract(from);
        pose(model, from.lerp(to, .5), turn(vector.normalize()), width, (float) vector.length(), width);
    }

    private static void pose(Display.ItemDisplay model, Vec3 at, Quaternionf angle, float x, float y, float z) {
        if (model == null) return;
        model.setPos(at);
        SpellKit.poseItem(model, angle, x, y, z);
    }

    void close() {
        SpellKit.drop(body);
        for (Arm arm : arms) {
            SpellKit.drop(arm.upper());
            SpellKit.drop(arm.lower());
            SpellKit.drop(arm.palm());
        }
    }
}
