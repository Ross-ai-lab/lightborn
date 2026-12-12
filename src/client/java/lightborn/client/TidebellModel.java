package lightborn.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;

/**
 * The Tidebell (2026-12-12): a colossal jellyfish that walks the shore on eight jointed tentacles. Its stepped bell,
 * crusted with coral and barnacles, rides five blocks up with a ring of glowing eye-spots round the rim; under it hangs
 * a full-bright pink heart, four ruffled oral arms and eight fine trailing threads. The bell pulses as it breathes
 * and the legs step in two alternating sets of four. Atlas: 1280 by 256, eight 320 by 128 tiles from
 * tools/make_tidebell_art.py.
 */
public final class TidebellModel extends EntityModel<LivingEntityRenderState> {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(Identifier.fromNamespaceAndPath("lightborn", "tidebell"), "main");

    private static final int BELL = 0, RIM = 1, CORE = 2, TENTACLE = 3, FRILL = 4, SPOT = 5, CORAL = 6, SHELL = 7;
    private static final int LEGS = 8;
    private static final float TILT = .38f, RIM_RADIUS = 20;
    private final ModelPart bell, heart;
    private final ModelPart[] legs = new ModelPart[LEGS], threads = new ModelPart[LEGS], arms = new ModelPart[4];

    public TidebellModel(ModelPart root) {
        super(root);
        var figure = root.getChild("figure");
        bell = figure.getChild("bell");
        heart = bell.getChild("heart");
        for (int i = 0; i < LEGS; i++) {
            legs[i] = bell.getChild("leg" + i);
            threads[i] = bell.getChild("thread" + i);
        }
        for (int i = 0; i < 4; i++) arms[i] = heart.getChild("arm" + i);
    }

    private static float angle(int i, float offset) {
        return (float) ((i + offset) * Math.PI * 2 / LEGS);
    }

    public static LayerDefinition layer() {
        var mesh = new MeshDefinition();
        var figure = pivot(mesh.getRoot(), "figure", 0, 24, 0);
        var bell = pivot(figure, "bell", 0, -80, 0);
        // The bell: four stepped tiers narrowing to a cap, with a frilled violet skirt.
        piece(bell, "skirt", RIM, -24, -5, -24, 48, 7, 48);
        piece(bell, "tier_low", BELL, -22, -17, -22, 44, 12, 44);
        piece(bell, "tier_mid", BELL, -19, -27, -19, 38, 10, 38);
        piece(bell, "tier_top", BELL, -14, -34, -14, 28, 7, 28);
        piece(bell, "cap", BELL, -8, -38, -8, 16, 4, 16);
        // A reef grown on the crown, and barnacles on the flanks: it has walked out of the sea.
        piece(bell, "coral_a", CORAL, -7, -45, -3, 4, 7, 4);
        piece(bell, "coral_a_tip", CORAL, -9, -48, -2, 3, 4, 3);
        piece(bell, "coral_b", CORAL, 3, -43, 2, 3, 5, 3);
        piece(bell, "coral_c", CORAL, 9, -31, -10, 3, 4, 3);
        piece(bell, "shell_crown", SHELL, -1, -40, -9, 7, 3, 5);
        piece(bell, "barnacle_a", SHELL, 18, -21, -7, 5, 6, 7);
        piece(bell, "barnacle_b", SHELL, -23, -24, 5, 5, 5, 6);
        piece(bell, "barnacle_c", SHELL, -6, -29, 17, 8, 4, 4);
        // Eight glowing eye-spots on the skirt, one over each leg, and a lit band of spots on the middle tier.
        for (int i = 0; i < LEGS; i++) {
            double a = angle(i, 0);
            float x = (float) Math.cos(a) * 23.6f, z = (float) Math.sin(a) * 23.6f;
            piece(bell, "eye" + i, SPOT, x - 1.5f, -4, z - 1.5f, 3, 3, 3);
            double b = angle(i, .5f);
            float bx = (float) Math.cos(b) * 17.7f, bz = (float) Math.sin(b) * 17.7f;
            piece(bell, "glim" + i, SPOT, bx - 1.5f, -25, bz - 1.5f, 3, 2, 3);
        }
        // The heart hangs under the bell, the brightest thing on the shore at night.
        var heart = pivot(bell, "heart", 0, 1, 0);
        piece(heart, "heart", CORE, -8, 0, -8, 16, 10, 16);
        piece(heart, "heart_low", CORE, -5, 10, -5, 10, 4, 10);
        for (int i = 0; i < 4; i++) {
            float sx = i % 2 == 0 ? -4 : 4, sz = i < 2 ? -4 : 4;
            var arm = heart.addOrReplaceChild(
                    "arm" + i,
                    CubeListBuilder.create(),
                    PartPose.offsetAndRotation(sx, 12, sz, sz * .02f, 0, -sx * .02f));
            piece(arm, "ruffle", FRILL, -2.5f, 0, -1, 5, 26, 2);
            var tail = pivot(arm, "tail", 0, 26, 0);
            piece(tail, "ruffle", FRILL, -2, 0, -.75f, 4, 18, 1.5f);
        }
        // Eight walking legs from the rim, each with a knee, splaying out to a shell-capped foot on the sand.
        for (int i = 0; i < LEGS; i++) {
            double a = angle(i, 0);
            float cx = (float) Math.cos(a), cz = (float) Math.sin(a);
            var leg = bell.addOrReplaceChild(
                    "leg" + i,
                    CubeListBuilder.create(),
                    PartPose.offsetAndRotation(cx * RIM_RADIUS, 0, cz * RIM_RADIUS, cz * TILT, 0, -cx * TILT));
            piece(leg, "upper", TENTACLE, -2.5f, 0, -2.5f, 5, 43, 5);
            var shin = leg.addOrReplaceChild(
                    "shin", CubeListBuilder.create(), PartPose.offsetAndRotation(0, 42, 0, -cz * .33f, 0, cx * .33f));
            piece(shin, "lower", TENTACLE, -1.75f, 0, -1.75f, 3.5f, 42, 3.5f);
            piece(shin, "foot", SHELL, -3, 39, -3, 6, 3, 6);
            // Fine glowing threads between the legs, too short to reach the ground.
            double b = angle(i, .5f);
            var thread = bell.addOrReplaceChild(
                    "thread" + i,
                    CubeListBuilder.create(),
                    PartPose.offset((float) Math.cos(b) * 18, 1, (float) Math.sin(b) * 18));
            piece(thread, "thread", FRILL, -.5f, 0, -.5f, 1, 34, 1);
            piece(thread, "bead", SPOT, -1, 30, -1, 2, 2, 2);
        }
        return LayerDefinition.create(mesh, 1280, 256);
    }

    private static PartDefinition pivot(PartDefinition parent, String name, float x, float y, float z) {
        return parent.addOrReplaceChild(name, CubeListBuilder.create(), PartPose.offset(x, y, z));
    }

    private static void piece(
            PartDefinition parent, String name, int tile, float x, float y, float z, float w, float h, float d) {
        parent.addOrReplaceChild(
                name,
                CubeListBuilder.create()
                        .texOffs((tile % 4) * 320, (tile / 4) * 128)
                        .addBox(x, y, z, w, h, d),
                PartPose.ZERO);
    }

    @Override
    public void setupAnim(LivingEntityRenderState state) {
        super.setupAnim(state);
        float time = state.ageInTicks;
        float gait = state.walkAnimationPos * .5f, stride = Math.min(1f, state.walkAnimationSpeed);
        // Breathing: the bell swells wide and flat, then narrows and rises, as a jellyfish swims.
        float beat = (float) Math.sin(time * .14f);
        bell.y += beat * 1.4f + (float) Math.abs(Math.sin(gait)) * stride * 1.5f;
        bell.xScale = bell.zScale = 1 + beat * .05f;
        bell.yScale = 1 - beat * .04f;
        bell.yRot = (float) Math.sin(time * .02f) * .08f;
        heart.yRot = time * .01f;
        for (int i = 0; i < LEGS; i++) {
            double a = angle(i, 0);
            float cx = (float) Math.cos(a), cz = (float) Math.sin(a);
            // Two sets of four legs: one set lifts outward while the other bears the weight.
            float phase = i % 2 == 0 ? 0 : (float) Math.PI;
            float lift = (float) Math.max(0, Math.sin(gait + phase)) * stride * .3f;
            float swing = (float) Math.cos(gait + phase) * stride * .22f;
            legs[i].xRot += cz * lift + swing;
            legs[i].zRot -= cx * lift;
            legs[i].getChild("shin").xRot -= cz * lift * 1.4f;
            legs[i].getChild("shin").zRot += cx * lift * 1.4f;
            threads[i].xRot = (float) Math.sin(time * .07f + i) * .12f;
            threads[i].zRot = (float) Math.cos(time * .06f + i * 1.7f) * .12f;
        }
        for (int i = 0; i < 4; i++) {
            arms[i].xRot += (float) Math.sin(time * .05f + i * 1.3f) * .1f;
            arms[i].zRot += (float) Math.cos(time * .045f + i) * .1f;
            arms[i].getChild("tail").xRot = (float) Math.sin(time * .05f + i * 1.3f - .8f) * .18f;
        }
    }
}
