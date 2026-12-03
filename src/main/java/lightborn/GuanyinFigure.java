package lightborn;

import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** The luminous statue, with ten articulated arms and palms that follow their own paths to the strike. */
final class GuanyinFigure {
    // Alternate sides and change height on every successive strike, using the full fan once per rotation.
    private static final int[] STRIKE_ORDER = {8, 1, 6, 3, 4, 9, 0, 7, 2, 5};
    static final int ARMS = STRIKE_ORDER.length;
    private static final float HEIGHT = 7.8f;
    private final ServerLevel level;
    private final Vec3 origin;
    private final Display.ItemDisplay body;
    private final List<Arm> arms = new ArrayList<>();
    private final Swing[] swings = new Swing[ARMS];
    private float facing = Float.NaN;

    private record Arm(
            Display.ItemDisplay upper,
            Display.ItemDisplay lower,
            Display.ItemDisplay palm,
            Quaternionf upperTurn,
            Quaternionf lowerTurn) {}

    private record Swing(
            long launch,
            Vec3 elbowStart,
            Vec3 wristStart,
            Vec3 elbowHit,
            Vec3 wristHit,
            Vec3 arc,
            Quaternionf handStart,
            Quaternionf handHit) {}

    static int strikingArm(int index) {
        return STRIKE_ORDER[index];
    }

    GuanyinFigure(ServerLevel level, Vec3 mark) {
        this.level = level;
        origin = mark;
        body = SpellKit.effectItem(level, mark, Items.GOLD_INGOT, "guanyin_body");
        for (int i = 0; i < ARMS; i++)
            arms.add(new Arm(
                    SpellKit.effectItem(level, mark, Items.GOLD_INGOT, "guanyin_arm"),
                    SpellKit.effectItem(level, mark, Items.GOLD_INGOT, "guanyin_arm"),
                    SpellKit.effectItem(level, mark, Items.GOLD_INGOT, "guanyin_palm"),
                    new Quaternionf(),
                    new Quaternionf()));
    }

    void render(Vec3 mark, float yaw, long age, Guanyin.Palm[] palms) {
        if (Float.isNaN(facing)) facing = yaw;
        float turn = Mth.wrapDegrees(yaw - facing);
        facing = Mth.wrapDegrees(facing + (Math.abs(turn) < .1f ? turn : turn * .55f));
        float heading = (float) Math.toRadians(-facing);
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
            if (strike == null) {
                swings[i] = null;
            } else {
                Swing swing = swings[i];
                if (swing == null || swing.launch() != strike.launch()) {
                    Vec3 toward = strike.point().subtract(wrist).normalize();
                    if (toward.lengthSqr() < 1e-6) toward = forward;
                    Vec3 contact = strike.point().subtract(toward.scale(.68));
                    Vec3 bend = shoulder.lerp(contact, .53)
                            .add(right.scale(side * (.58 + row * .15)))
                            .add(0, .45 + tier, 0);
                    Vec3 arc = right.scale(side * (1.05 + row * .18)).add(0, 1.65 * tier, 0);
                    swing = new Swing(strike.launch(), elbow, wrist, bend, contact, arc, hand, turn(toward));
                    swings[i] = swing;
                }
                long strikeAge = age - strike.launch();
                int strikeTicks = Guanyin.STRIKE_TICKS;
                if (strikeAge <= strikeTicks) {
                    float reach = ease(strikeAge / (float) strikeTicks);
                    Vec3 curve = swing.arc().scale(4 * reach * (1 - reach));
                    wrist = swing.wristStart().lerp(swing.wristHit(), reach).add(curve);
                    elbow = swing.elbowStart().lerp(swing.elbowHit(), reach).add(curve.scale(.5));
                    hand = new Quaternionf(swing.handStart()).slerp(swing.handHit(), reach);
                    palmSize += reach * 1.1f;
                } else {
                    float retract = ease((strikeAge - strikeTicks) / (float) Guanyin.RECOVERY_TICKS);
                    wrist = swing.wristHit().lerp(wrist, retract);
                    elbow = swing.elbowHit().lerp(elbow, retract);
                    hand = new Quaternionf(swing.handHit()).slerp(hand, retract);
                    palmSize += (1 - retract) * 1.1f;
                }
                if (strikeAge == 1 || strikeAge == strikeTicks) SpellKit.line(level, elbow, wrist, Guanyin.GOLD, .7);
            }
            Arm arm = arms.get(i);
            segment(arm.upper(), arm.upperTurn(), shoulder, elbow, .69f * rise);
            segment(arm.lower(), arm.lowerTurn(), elbow, wrist, .58f * rise);
            pose(arm.palm(), wrist, hand, palmSize, palmSize, palmSize);
        }
        if (age < 12 && age % 3 == 1)
            level.sendParticles(ParticleTypes.END_ROD, base.x, base.y, base.z, 18, 1.7 * rise, 2.2 * rise, .48, .03);
    }

    private static float ease(float t) {
        return t * t * (3 - 2 * t);
    }

    private static Quaternionf turn(Vec3 direction) {
        return new Quaternionf().rotationTo(0, 1, 0, (float) direction.x, (float) direction.y, (float) direction.z);
    }

    private void segment(Display.ItemDisplay model, Quaternionf previous, Vec3 from, Vec3 to, float width) {
        Vec3 vector = to.subtract(from);
        // Carry the old roll forward. Rebuilding each segment from world up can flip it when it points down.
        if (vector.lengthSqr() > 1e-8) {
            Vector3f lastAxis = previous.transform(new Vector3f(0, 1, 0));
            var rotation =
                    new Quaternionf().rotationTo(lastAxis, vector.normalize().toVector3f());
            previous.premul(rotation).normalize();
        }
        pose(model, from.lerp(to, .5), previous, width, (float) vector.length(), width);
    }

    private void pose(Display.ItemDisplay model, Vec3 at, Quaternionf angle, float x, float y, float z) {
        if (model == null) return;
        // Send translation, turn, and scale together so the client can interpolate the whole pose as one update.
        model.setTransformationInterpolationDuration(2);
        model.setTransformation(new Transformation(
                at.subtract(origin).toVector3f(), new Quaternionf(angle), new Vector3f(x, y, z), new Quaternionf()));
        model.setTransformationInterpolationDelay(0);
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
