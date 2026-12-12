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
 * The Moth Queen (2026-12-12): mother of the Lantern Moths, a moth five blocks tall that walks on six thin legs with
 * her four great wings raised in a V over her back. Each forewing carries a full-bright eye-spot ringed in gold, and
 * the hindwings a smaller one; a white fur collar, feathery gold antennae and violet glowing eyes. The wings open and
 * close slowly as she breathes. Atlas: 1280 by 256, eight 320 by 128 tiles from tools/make_moth_queen_art.py.
 */
public final class MothQueenModel extends EntityModel<LivingEntityRenderState> {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(Identifier.fromNamespaceAndPath("lightborn", "moth_queen"), "main");

    private static final int FUR = 0, BODY = 1, WING = 2, SPOT = 3, EDGE = 4, ANTENNA = 5, EYE = 6, LEG = 7;
    private final ModelPart body, foreL, foreR, hindL, hindR, head;
    private final ModelPart[] legs = new ModelPart[6];

    public MothQueenModel(ModelPart root) {
        super(root);
        var figure = root.getChild("figure");
        body = figure.getChild("body");
        head = body.getChild("head");
        foreL = body.getChild("fore_l");
        foreR = body.getChild("fore_r");
        hindL = body.getChild("hind_l");
        hindR = body.getChild("hind_r");
        for (int i = 0; i < 6; i++) legs[i] = body.getChild("leg" + i);
    }

    public static LayerDefinition layer() {
        var mesh = new MeshDefinition();
        var figure = pivot(mesh.getRoot(), "figure", 0, 24, 0);
        var body = pivot(figure, "body", 0, -24, 0);
        piece(body, "thorax", BODY, -9, -10, -9, 18, 17, 18);
        piece(body, "collar", FUR, -11, -12, -12, 22, 15, 8);
        piece(body, "abdomen", BODY, -7, -6, 8, 14, 13, 24);
        for (int k = 0; k < 4; k++) piece(body, "band" + k, FUR, -6, -5.5f, 10 + k * 5, 12, 11, 1.5f);
        var head = body.addOrReplaceChild(
                "head", CubeListBuilder.create(), PartPose.offsetAndRotation(0, -4, -11, .15f, 0, 0));
        piece(head, "head", FUR, -5, -5, -6, 10, 9, 7);
        piece(head, "eye_l", EYE, -6, -4, -5, 2, 4, 4);
        piece(head, "eye_r", EYE, 4, -4, -5, 2, 4, 4);
        for (int side : new int[] {-1, 1}) {
            var ant = head.addOrReplaceChild(
                    "antenna" + side,
                    CubeListBuilder.create(),
                    PartPose.offsetAndRotation(side * 2.5f, -5, -4, -.5f, 0, side * .45f));
            piece(ant, "stalk", ANTENNA, -.5f, -16, -.5f, 1, 16, 1);
            for (int f = 0; f < 5; f++) piece(ant, "plume" + f, ANTENNA, -3, -15 + f * 3, -.25f, 6, 1.5f, .5f);
        }
        // Four great wings raised in a V over the back.
        wing(body, "fore_l", 1, -6, 2, 40, 34, -.35f, -.25f);
        wing(body, "fore_r", -1, -6, 2, 40, 34, -.35f, -.25f);
        wing(body, "hind_l", 1, 2, 6, 22, 28, .25f, -.45f);
        wing(body, "hind_r", -1, 2, 6, 22, 28, .25f, -.45f);
        for (int i = 0; i < 6; i++) {
            int side = i % 2 == 0 ? -1 : 1;
            float z = -5 + (i / 2) * 5;
            var leg = body.addOrReplaceChild(
                    "leg" + i,
                    CubeListBuilder.create(),
                    PartPose.offsetAndRotation(side * 6, 4, z, 0, side * (i / 2 - 1) * -.4f, side * -.75f));
            piece(leg, "femur", LEG, -1, 0, -1, 2, 16, 2);
            var tibia = leg.addOrReplaceChild(
                    "tibia", CubeListBuilder.create(), PartPose.offsetAndRotation(0, 15, 0, 0, 0, side * .5f));
            piece(tibia, "tibia", LEG, -.75f, 0, -.75f, 1.5f, 16, 1.5f);
        }
        return LayerDefinition.create(mesh, 1280, 256);
    }

    /**
     * One wing, spread open toward the front like a resting butterfly's so its eye-spot faces whoever she stares at:
     * a thin plate reaching out and up, a pale edge, and a full-bright eye-spot on both faces.
     */
    private static void wing(
            PartDefinition body, String name, int side, float y, float z, float h, float w, float tilt, float sweep) {
        var wing = body.addOrReplaceChild(
                name, CubeListBuilder.create(), PartPose.offsetAndRotation(side * 4, y, z, sweep, 0, side * tilt));
        float x0 = side > 0 ? 0 : -w;
        piece(wing, "membrane", WING, x0, -h, -.5f, w, h, 1);
        piece(wing, "edge", EDGE, x0, -h - 1.5f, -.6f, w, 2, 1.2f);
        piece(wing, "rim", EDGE, side > 0 ? w - 2 : -w, -h, -.6f, 2, h, 1.2f);
        float s = Math.min(w, h) * .42f, cx = side * w * .55f, cy = -h * .6f;
        for (int face : new int[] {-1, 1}) {
            float z0 = face < 0 ? -.9f : .5f;
            piece(wing, "ring" + face, EDGE, cx - s / 2 - 1.5f, cy - s / 2 - 1.5f, z0, s + 3, s + 3, .4f);
            piece(wing, "spot" + face, SPOT, cx - s / 2, cy - s / 2, z0 + (face < 0 ? -.1f : .1f), s, s, .4f);
        }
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
        float gait = state.walkAnimationPos * .8f, stride = Math.min(1f, state.walkAnimationSpeed);
        // The wings open and close slowly, as a resting moth's do.
        float open = (float) (Math.sin(time * .05f) * .5 + .5) * .35f;
        foreL.zRot += open;
        foreR.zRot -= open;
        hindL.zRot += open * .6f;
        hindR.zRot -= open * .6f;
        body.y += (float) Math.sin(time * .07f) * .4f;
        head.yRot = state.yRot * ((float) Math.PI / 180f) * .5f;
        for (int i = 0; i < 6; i++) {
            float phase = (i == 0 || i == 3 || i == 4) ? 0 : (float) Math.PI;
            legs[i].yRot += (float) Math.sin(gait + phase) * stride * .4f;
        }
    }
}
