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
 * The Foxfire (2026-12-12): a great fox spirit three blocks at the shoulder, russet and cream with black socks and ear
 * tips, red spirit markings on its face, and nine long tails fanned behind it, each ending in a full-bright tuft of
 * pale blue foxfire. It trots with the tails rippling one after another like a wave. Atlas: 1280 by 256, eight 320 by
 * 128 tiles from tools/make_foxfire_art.py.
 */
public final class FoxfireModel extends EntityModel<LivingEntityRenderState> {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(Identifier.fromNamespaceAndPath("lightborn", "foxfire"), "main");

    private static final int FUR = 0, CREAM = 1, SOCK = 2, FLAME = 3, EYE = 4, MARK = 5, NOSE = 6, RUFF = 7;
    private static final int TAILS = 9;
    private final ModelPart body, head;
    private final ModelPart[] legs = new ModelPart[4], tails = new ModelPart[TAILS];

    public FoxfireModel(ModelPart root) {
        super(root);
        var figure = root.getChild("figure");
        body = figure.getChild("body");
        head = body.getChild("head");
        for (int i = 0; i < 4; i++) legs[i] = figure.getChild("leg" + i);
        for (int i = 0; i < TAILS; i++) tails[i] = body.getChild("tail" + i);
    }

    public static LayerDefinition layer() {
        var mesh = new MeshDefinition();
        var figure = pivot(mesh.getRoot(), "figure", 0, 24, 0);
        var body = pivot(figure, "body", 0, -34, 0);
        piece(body, "torso", FUR, -9, -9, -20, 18, 16, 40);
        piece(body, "belly", CREAM, -7, 6, -16, 14, 3, 30);
        piece(body, "ruff", RUFF, -11, -11, -24, 22, 20, 12);
        piece(body, "chest", CREAM, -8, -2, -26, 16, 14, 4);
        var head = body.addOrReplaceChild(
                "head", CubeListBuilder.create(), PartPose.offsetAndRotation(0, -8, -24, .1f, 0, 0));
        piece(head, "skull", FUR, -8, -14, -12, 16, 13, 13);
        piece(head, "cheeks", CREAM, -9, -6, -11, 18, 6, 9);
        piece(head, "snout", CREAM, -4, -7, -21, 8, 6, 10);
        piece(head, "snout_top", FUR, -3.5f, -8.5f, -20, 7, 2, 9);
        piece(head, "nose", NOSE, -1.5f, -8, -22, 3, 2, 2);
        piece(head, "eye_l", EYE, -7, -11, -12.2f, 4, 2, 1);
        piece(head, "eye_r", EYE, 3, -11, -12.2f, 4, 2, 1);
        piece(head, "mark_l", MARK, -6.5f, -14.2f, -10, 2, 1, 6);
        piece(head, "mark_r", MARK, 4.5f, -14.2f, -10, 2, 1, 6);
        for (int side : new int[] {-1, 1}) {
            var ear = head.addOrReplaceChild(
                    "ear" + side,
                    CubeListBuilder.create(),
                    PartPose.offsetAndRotation(side * 5, -13, -4, -.1f, 0, side * .2f));
            piece(ear, "ear", FUR, -3, -10, -1.5f, 6, 10, 3);
            piece(ear, "inner", CREAM, -2, -8, -1.7f, 4, 7, .5f);
            piece(ear, "tip", SOCK, -2, -13, -1.5f, 4, 3, 3);
        }
        // Nine tails fanned from the rump, each three segments, each ending in foxfire.
        for (int i = 0; i < TAILS; i++) {
            float spread = (i - 4) * .4f, lift = 1.05f - Math.abs(i - 4) * .08f;
            var tail = body.addOrReplaceChild(
                    "tail" + i, CubeListBuilder.create(), PartPose.offsetAndRotation(0, -4, 19, lift, spread, 0));
            piece(tail, "base", FUR, -3, -3, 0, 6, 6, 14);
            var mid = tail.addOrReplaceChild(
                    "mid", CubeListBuilder.create(), PartPose.offsetAndRotation(0, 0, 13, .3f, 0, 0));
            piece(mid, "fur", FUR, -3.5f, -3.5f, 0, 7, 7, 13);
            var tip = mid.addOrReplaceChild(
                    "tip", CubeListBuilder.create(), PartPose.offsetAndRotation(0, 0, 12, .35f, 0, 0));
            piece(tip, "fur", CREAM, -3, -3, 0, 6, 6, 8);
            piece(tip, "flame", FLAME, -3.5f, -4.5f, 7, 7, 8, 7);
            piece(tip, "flicker", FLAME, -2, -8, 9, 4, 4, 4);
        }
        for (int i = 0; i < 4; i++) {
            int sx = i % 2 == 0 ? -1 : 1, sz = i < 2 ? -1 : 1;
            var leg = pivot(figure, "leg" + i, sx * 6, -30, sz * 14);
            piece(leg, "thigh", FUR, -3.5f, -2, -4, 7, 16, 8);
            var shin = pivot(leg, "shin", 0, 14, sz > 0 ? 1 : 0);
            piece(shin, "sock", SOCK, -2.5f, 0, -2.5f, 5, 15, 5);
            piece(shin, "paw", SOCK, -3, 13, -4.5f, 6, 3, 7);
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
        float gait = state.walkAnimationPos * .7f, stride = Math.min(1f, state.walkAnimationSpeed);
        body.y += (float) Math.abs(Math.sin(gait)) * stride * 1.5f + (float) Math.sin(time * .08f) * .4f;
        head.yRot = state.yRot * ((float) Math.PI / 180f) * .6f;
        head.xRot = .1f + state.xRot * ((float) Math.PI / 180f) * .5f;
        for (int i = 0; i < 4; i++) {
            float phase = (i == 0 || i == 3) ? 0 : (float) Math.PI;
            legs[i].xRot = (float) Math.sin(gait + phase) * stride * .7f;
            legs[i].getChild("shin").xRot = (float) Math.max(0, -Math.cos(gait + phase)) * stride * .6f;
        }
        // The tails ripple one after another, a wave running across the fan.
        for (int i = 0; i < TAILS; i++) {
            float wave = (float) Math.sin(time * .1f - i * .55f);
            tails[i].xRot += wave * .08f + stride * .1f;
            tails[i].yRot += (float) Math.cos(time * .07f - i * .4f) * .06f;
            tails[i].getChild("mid").xRot += wave * .12f;
            tails[i].getChild("mid").getChild("tip").xRot += wave * .16f;
        }
    }
}
