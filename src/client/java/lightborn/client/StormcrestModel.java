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
 * The Stormcrest Roc (2026-12-12): a flightless storm bird five blocks tall. Slate plumage, a pale breast, a hooked
 * gold beak, and a crest of five swept-back thundercloud plumes tipped with full-bright lightning; lightning streaks
 * also run down its folded primaries and its tail fan. It strides on scaled legs with the head bobbing like a heron's.
 * Atlas: 1280 by 256, eight 320 by 128 tiles from tools/make_stormcrest_art.py.
 */
public final class StormcrestModel extends EntityModel<LivingEntityRenderState> {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(Identifier.fromNamespaceAndPath("lightborn", "stormcrest_roc"), "main");

    private static final int PLUMAGE = 0, BREAST = 1, STORM = 2, BOLT = 3, BEAK = 4, TALON = 5, EYE = 6, QUILL = 7;
    private final ModelPart body, neck, head, crest, tail, wingL, wingR, legL, legR;

    public StormcrestModel(ModelPart root) {
        super(root);
        var figure = root.getChild("figure");
        body = figure.getChild("body");
        neck = body.getChild("neck");
        head = neck.getChild("head");
        crest = head.getChild("crest");
        tail = body.getChild("tail");
        wingL = body.getChild("wing_l");
        wingR = body.getChild("wing_r");
        legL = figure.getChild("leg_l");
        legR = figure.getChild("leg_r");
    }

    public static LayerDefinition layer() {
        var mesh = new MeshDefinition();
        var figure = pivot(mesh.getRoot(), "figure", 0, 24, 0);
        var body = pivot(figure, "body", 0, -46, 0);
        piece(body, "torso", PLUMAGE, -12, -13, -17, 24, 23, 34);
        piece(body, "breast", BREAST, -10, -9, -22, 20, 20, 8);
        piece(body, "breast_low", BREAST, -8, 2, -20, 16, 10, 6);
        piece(body, "back", STORM, -9, -15, -10, 18, 3, 22);
        for (int side : new int[] {-1, 1}) {
            var wing = body.addOrReplaceChild(
                    side < 0 ? "wing_r" : "wing_l",
                    CubeListBuilder.create(),
                    PartPose.offsetAndRotation(side * 11, -11, -10, .15f, side * -.25f, side * -.6f));
            float x = side < 0 ? -3 : 0;
            piece(wing, "covert", PLUMAGE, x, -2, 0, 3, 18, 30);
            piece(wing, "arm", STORM, x, -3, -1, 3, 4, 32);
            piece(wing, "primaries", QUILL, x + (side < 0 ? .5f : 0), 10, 14, 2.5f, 14, 26);
            piece(wing, "streak", BOLT, x + (side < 0 ? -.2f : 2.6f), 13, 16, .6f, 2, 22);
            piece(wing, "streak2", BOLT, x + (side < 0 ? -.2f : 2.6f), 18, 20, .6f, 1.5f, 16);
        }
        var tail = body.addOrReplaceChild(
                "tail", CubeListBuilder.create(), PartPose.offsetAndRotation(0, -8, 16, .45f, 0, 0));
        piece(tail, "fan", QUILL, -11, -2, 0, 22, 3, 24);
        piece(tail, "streak_l", BOLT, -7, -2.4f, 6, 2, .5f, 16);
        piece(tail, "streak_r", BOLT, 5, -2.4f, 6, 2, .5f, 16);
        var neck = body.addOrReplaceChild(
                "neck", CubeListBuilder.create(), PartPose.offsetAndRotation(0, -10, -17, .32f, 0, 0));
        piece(neck, "neck", PLUMAGE, -4.5f, -28, -4.5f, 9, 30, 9);
        piece(neck, "ruff", STORM, -6, -6, -6, 12, 8, 12);
        var head = neck.addOrReplaceChild(
                "head", CubeListBuilder.create(), PartPose.offsetAndRotation(0, -28, 0, -.32f, 0, 0));
        piece(head, "skull", PLUMAGE, -6, -9, -10, 12, 11, 15);
        piece(head, "beak", BEAK, -3, -6, -21, 6, 6, 11);
        piece(head, "hook", BEAK, -2.5f, -1, -21, 5, 3, 3);
        piece(head, "eye_l", EYE, -6.5f, -6, -7, 1, 2, 3);
        piece(head, "eye_r", EYE, 5.5f, -6, -7, 1, 2, 3);
        var crest = pivot(head, "crest", 0, -8, 1);
        float[][] plumes = {{0, -.3f, 26}, {-.4f, -.45f, 22}, {.4f, -.45f, 22}, {-.75f, -.7f, 18}, {.75f, -.7f, 18}};
        for (int k = 0; k < plumes.length; k++) {
            var p = plumes[k];
            var plume = crest.addOrReplaceChild(
                    "plume" + k, CubeListBuilder.create(), PartPose.offsetAndRotation(0, 0, 0, p[1], p[0], 0));
            piece(plume, "cloud", STORM, -3.5f, -p[2], -3.5f, 7, p[2], 7);
            piece(plume, "puff", STORM, -4.5f, -p[2] * .6f, -4.5f, 9, 6, 9);
            piece(plume, "puff_top", STORM, -3.5f, -p[2] - 1, -3.5f, 7, 5, 7);
            piece(plume, "bolt", BOLT, -1, -p[2] - 6, -1, 2, 6, 2);
            piece(plume, "fork", BOLT, -.5f, -p[2] * .6f - 3, -5, 1, 4, 1);
        }
        for (int side : new int[] {-1, 1}) {
            var leg = pivot(figure, side < 0 ? "leg_r" : "leg_l", side * 7, -40, 2);
            piece(leg, "thigh", PLUMAGE, -4.5f, -3, -5, 9, 18, 10);
            var shin = leg.addOrReplaceChild(
                    "shin", CubeListBuilder.create(), PartPose.offsetAndRotation(0, 15, 2, -.2f, 0, 0));
            piece(shin, "shank", TALON, -2, 0, -2, 4, 23, 4);
            var foot = shin.addOrReplaceChild(
                    "foot", CubeListBuilder.create(), PartPose.offsetAndRotation(0, 23, 0, .2f, 0, 0));
            piece(foot, "toes", TALON, -4.5f, 0, -9, 9, 2, 11);
            piece(foot, "claw_l", BEAK, -4.5f, 0, -11, 2, 2, 2);
            piece(foot, "claw_m", BEAK, -1, 0, -12, 2, 2, 3);
            piece(foot, "claw_r", BEAK, 2.5f, 0, -11, 2, 2, 2);
            piece(foot, "spur", BEAK, -1, -1, 1, 2, 2, 3);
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
        float gait = state.walkAnimationPos * .55f, stride = Math.min(1f, state.walkAnimationSpeed);
        float step = (float) Math.sin(gait);
        legL.xRot = step * stride * .6f;
        legR.xRot = -step * stride * .6f;
        legL.getChild("shin").xRot += (float) Math.max(0, Math.cos(gait)) * stride * .6f;
        legR.getChild("shin").xRot += (float) Math.max(0, -Math.cos(gait)) * stride * .6f;
        body.y += (float) Math.abs(Math.cos(gait)) * stride * 1.6f + (float) Math.sin(time * .07f) * .5f;
        body.zRot = step * stride * .04f;
        // The head thrusts forward on each step, a heron's walk, and looks where the roc looks.
        head.z += (float) Math.sin(gait * 2) * stride * 2.2f;
        neck.yRot = state.yRot * ((float) Math.PI / 180f) * .6f;
        neck.xRot = .32f + state.xRot * ((float) Math.PI / 180f) * .3f;
        // The crest stirs like a cloud in wind, and the wings ruffle.
        crest.xRot = (float) Math.sin(time * .09f) * .06f;
        crest.yRot = (float) Math.cos(time * .05f) * .05f;
        wingL.zRot -= (float) Math.max(0, Math.sin(time * .04f)) * .07f;
        wingR.zRot += (float) Math.max(0, Math.sin(time * .04f)) * .07f;
        tail.xRot = .45f + (float) Math.sin(time * .06f) * .04f + step * stride * .05f;
    }
}
