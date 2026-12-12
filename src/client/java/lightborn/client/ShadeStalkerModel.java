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
 * Shade Stalker (2026-12-12): a hunched, gaunt shadow two and a half blocks tall, a hollow face with two pale eyes,
 * crooked horns, arms that hang to its knees and end in bone claws, and a cloak of tatters that flutters as it moves.
 * Atlas: 512 by 128, eight 128 by 64 tiles from tools/make_shade_art.py; the tatters tile has holes.
 */
public final class ShadeStalkerModel extends EntityModel<LivingEntityRenderState> {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(Identifier.fromNamespaceAndPath("lightborn", "shade_stalker"), "main");

    private static final int SHADE = 0, VOID = 1, EYE = 2, VEIL = 3, BONE = 4, SHEEN = 5;
    private static final int STRIPS = 6;
    private final ModelPart body, head, armL, armR, legL, legR;
    private final ModelPart[] strips = new ModelPart[STRIPS];

    public ShadeStalkerModel(ModelPart root) {
        super(root);
        body = root.getChild("body");
        head = body.getChild("head");
        armL = body.getChild("arm_l");
        armR = body.getChild("arm_r");
        legL = root.getChild("leg_l");
        legR = root.getChild("leg_r");
        for (int i = 0; i < STRIPS; i++) strips[i] = body.getChild("strip" + i);
    }

    public static LayerDefinition layer() {
        var mesh = new MeshDefinition();
        var root = mesh.getRoot();
        var body = root.addOrReplaceChild(
                "body", CubeListBuilder.create(), PartPose.offsetAndRotation(0, 2, 0, .3f, 0, 0));
        piece(body, "torso", SHADE, -4, -18, -2.5f, 8, 18, 5);
        piece(body, "ribs", SHEEN, -3.5f, -15, -2.7f, 7, 8, 1);
        piece(body, "shoulders", SHADE, -6, -18, -3, 12, 4, 6);
        var head = body.addOrReplaceChild(
                "head", CubeListBuilder.create(), PartPose.offsetAndRotation(0, -18, -1, -.3f, 0, 0));
        piece(head, "skull", SHADE, -3.5f, -8, -4.5f, 7, 8, 7);
        piece(head, "face", VOID, -2.5f, -6.5f, -4.7f, 5, 5, 1);
        piece(head, "eye_l", EYE, -2, -5.5f, -4.9f, 1.4f, 1.4f, 1);
        piece(head, "eye_r", EYE, .6f, -5.5f, -4.9f, 1.4f, 1.4f, 1);
        for (int side : new int[] {-1, 1}) {
            var horn = head.addOrReplaceChild(
                    "horn" + side,
                    CubeListBuilder.create(),
                    PartPose.offsetAndRotation(side * 2.5f, -8, -1, -.4f, 0, side * .5f));
            piece(horn, "base", BONE, -.75f, -5, -.75f, 1.5f, 5, 1.5f);
            var tip = horn.addOrReplaceChild(
                    "tip", CubeListBuilder.create(), PartPose.offsetAndRotation(0, -5, 0, -.6f, 0, side * -.4f));
            piece(tip, "point", BONE, -.5f, -4, -.5f, 1, 4, 1);
        }
        for (int side : new int[] {-1, 1}) {
            var arm = body.addOrReplaceChild(
                    side < 0 ? "arm_r" : "arm_l",
                    CubeListBuilder.create(),
                    PartPose.offsetAndRotation(side * 6, -17, 0, -.3f, 0, side * -.08f));
            piece(arm, "upper", SHADE, -1, 0, -1, 2, 15, 2);
            var fore = arm.addOrReplaceChild(
                    "fore", CubeListBuilder.create(), PartPose.offsetAndRotation(0, 15, 0, -.25f, 0, 0));
            piece(fore, "lower", SHADE, -1, 0, -1, 2, 13, 2);
            for (int c = 0; c < 3; c++) piece(fore, "claw" + c, BONE, -1.2f + c * .9f, 13, -.4f, .5f, 5, .5f);
        }
        for (int i = 0; i < STRIPS; i++) {
            float x = -5 + i * 2;
            var strip = body.addOrReplaceChild(
                    "strip" + i, CubeListBuilder.create(), PartPose.offset(x, -17, i % 2 == 0 ? 2.6f : -2.6f));
            piece(strip, "veil", VEIL, -1.5f, 0, 0, 3, 28 - (i % 3) * 3, 0);
        }
        for (int side : new int[] {-1, 1}) {
            var leg = root.addOrReplaceChild(
                    side < 0 ? "leg_r" : "leg_l", CubeListBuilder.create(), PartPose.offset(side * 2, 2, 0));
            piece(leg, "shank", SHADE, -1, 0, -1, 2, 22, 2);
        }
        return LayerDefinition.create(mesh, 512, 128);
    }

    private static void piece(
            PartDefinition parent, String name, int tile, float x, float y, float z, float w, float h, float d) {
        parent.addOrReplaceChild(
                name,
                CubeListBuilder.create()
                        .texOffs((tile % 4) * 128, (tile / 4) * 64)
                        .addBox(x, y, z, w, h, d),
                PartPose.ZERO);
    }

    @Override
    public void setupAnim(LivingEntityRenderState state) {
        super.setupAnim(state);
        float t = state.ageInTicks, gait = state.walkAnimationPos, stride = Math.min(1f, state.walkAnimationSpeed);
        body.zRot = (float) Math.sin(t * .05f) * .05f;
        head.yRot = state.yRot * ((float) Math.PI / 180f);
        head.zRot = (float) Math.sin(t * .03f) * .12f;
        armL.xRot += (float) Math.sin(gait * .6f) * stride * .5f + (float) Math.sin(t * .07f) * .05f;
        armR.xRot += (float) -Math.sin(gait * .6f) * stride * .5f + (float) Math.sin(t * .07f + 1) * .05f;
        legL.xRot = (float) Math.sin(gait * .6f) * stride * .6f;
        legR.xRot = (float) -Math.sin(gait * .6f) * stride * .6f;
        for (int i = 0; i < STRIPS; i++)
            strips[i].xRot = (i % 2 == 0 ? 1 : -1) * (.08f + stride * .35f) + (float) Math.sin(t * .2f + i) * .08f;
    }
}
