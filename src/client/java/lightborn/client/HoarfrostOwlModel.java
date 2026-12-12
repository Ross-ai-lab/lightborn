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
 * The Hoarfrost Owl (2026-12-12): a snowy owl five blocks tall, white with grey bars, a pale facial disc, two huge
 * full-bright ice-blue eyes, a black hooked beak and ear-tufts of full-bright icicles. Folded wings with long barred
 * primaries, a short fanned tail and feathered legs with dark talons. It waddles, and its head turns on its own now and
 * then, as owls' do. Atlas: 1280 by 256, eight 320 by 128 tiles from tools/make_hoarfrost_owl_art.py.
 */
public final class HoarfrostOwlModel extends EntityModel<LivingEntityRenderState> {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(Identifier.fromNamespaceAndPath("lightborn", "hoarfrost_owl"), "main");

    private static final int PLUME = 0, DOWN = 1, FACE = 2, EYE = 3, BEAK = 4, TALON = 5, ICE = 6, QUILL = 7;
    private final ModelPart body, head, wingL, wingR, legL, legR;

    public HoarfrostOwlModel(ModelPart root) {
        super(root);
        var figure = root.getChild("figure");
        body = figure.getChild("body");
        head = body.getChild("head");
        wingL = body.getChild("wing_l");
        wingR = body.getChild("wing_r");
        legL = figure.getChild("leg_l");
        legR = figure.getChild("leg_r");
    }

    public static LayerDefinition layer() {
        var mesh = new MeshDefinition();
        var figure = pivot(mesh.getRoot(), "figure", 0, 24, 0);
        var body = figure.addOrReplaceChild(
                "body", CubeListBuilder.create(), PartPose.offsetAndRotation(0, -14, 0, -.12f, 0, 0));
        // A round, egg-shaped body in three tiers.
        piece(body, "belly", DOWN, -14, -20, -13, 28, 20, 24);
        piece(body, "chest", DOWN, -12, -34, -12, 24, 14, 22);
        piece(body, "back", PLUME, -11, -34, -2, 22, 30, 14);
        piece(body, "shoulders", PLUME, -13, -40, -10, 26, 7, 20);
        piece(body, "tail", QUILL, -9, -6, 9, 18, 4, 10);
        for (int side : new int[] {-1, 1}) {
            var wing = body.addOrReplaceChild(
                    side < 0 ? "wing_r" : "wing_l",
                    CubeListBuilder.create(),
                    PartPose.offsetAndRotation(side * 14, -36, -4, 0, 0, side * -.08f));
            float x = side < 0 ? -4 : 0;
            piece(wing, "covert", PLUME, x, 0, -6, 4, 26, 20);
            piece(wing, "primaries", QUILL, x + (side < 0 ? .5f : 0), 18, 2, 3.5f, 16, 16);
        }
        var head = pivot(body, "head", 0, -40, -2);
        piece(head, "skull", PLUME, -12, -20, -11, 24, 20, 20);
        piece(head, "disc", FACE, -11, -18, -12, 22, 16, 2);
        piece(head, "brow", PLUME, -11, -19, -12.5f, 22, 3, 2);
        piece(head, "eye_l", EYE, -9, -15, -13, 7, 7, 1);
        piece(head, "eye_r", EYE, 2, -15, -13, 7, 7, 1);
        piece(head, "pupil_l", BEAK, -6.5f, -12.5f, -13.4f, 2, 2, .5f);
        piece(head, "pupil_r", BEAK, 4.5f, -12.5f, -13.4f, 2, 2, .5f);
        piece(head, "beak", BEAK, -2, -9, -15, 4, 5, 4);
        piece(head, "hook", BEAK, -1.5f, -5, -15, 3, 2, 2);
        for (int side : new int[] {-1, 1}) {
            var tuft = head.addOrReplaceChild(
                    "tuft" + side,
                    CubeListBuilder.create(),
                    PartPose.offsetAndRotation(side * 8, -20, -4, -.3f, 0, side * .45f));
            piece(tuft, "ice", ICE, -2, -10, -2, 4, 10, 4);
            piece(tuft, "spike", ICE, -1, -15, -1, 2, 6, 2);
        }
        for (int side : new int[] {-1, 1}) {
            var leg = pivot(figure, side < 0 ? "leg_r" : "leg_l", side * 7, -14, -2);
            piece(leg, "feathered", DOWN, -4, -2, -4, 8, 10, 8);
            piece(leg, "shank", TALON, -2, 8, -2, 4, 5, 4);
            for (int toe = -1; toe <= 1; toe++) piece(leg, "toe" + toe, TALON, toe * 3 - 1, 12, -6, 2, 2, 6);
            piece(leg, "back_toe", TALON, -1, 12, 2, 2, 2, 3);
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
        float gait = state.walkAnimationPos * .6f, stride = Math.min(1f, state.walkAnimationSpeed);
        float step = (float) Math.sin(gait);
        // A waddle: the body rocks side to side over short legs.
        legL.xRot = step * stride * .5f;
        legR.xRot = -step * stride * .5f;
        body.zRot = step * stride * .12f;
        body.y += (float) Math.abs(Math.cos(gait)) * stride * 1.2f + (float) Math.sin(time * .05f) * .4f;
        // Its head follows its gaze, and now and then turns far round on its own.
        float idle = (float) Math.sin(time * .021f);
        float swivel = Math.abs(idle) > .85f ? Math.signum(idle) * (Math.abs(idle) - .85f) * 9f : 0;
        head.yRot = state.yRot * ((float) Math.PI / 180f) + swivel;
        head.xRot = state.xRot * ((float) Math.PI / 180f) * .5f;
        head.zRot = (float) Math.sin(time * .04f) * .06f;
        wingL.zRot -= (float) Math.max(0, Math.sin(time * .03f)) * .1f;
        wingR.zRot += (float) Math.max(0, Math.sin(time * .03f)) * .1f;
    }
}
