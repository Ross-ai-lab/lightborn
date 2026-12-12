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
 * The Skyray (2026-12-12): a manta of the high winds, eight blocks from wingtip to wingtip, gliding three blocks above
 * the ground. A sky-blue back fading to a pale belly, full-bright cloud-white spots in rows along its wings, two curled
 * head fins, and a long whip tail of segments ending in a full-bright barb. Its wings beat in a slow wave from root to
 * tip and the tail ripples behind it. Atlas: 1280 by 256, eight 320 by 128 tiles from tools/make_skyray_art.py.
 */
public final class SkyrayModel extends EntityModel<LivingEntityRenderState> {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(Identifier.fromNamespaceAndPath("lightborn", "skyray"), "main");

    private static final int BACK = 0, BELLY = 1, EDGE = 2, SPOT = 3, FIN = 4, EYE = 5, TAIL = 6, BARB = 7;
    private static final int SEGMENTS = 6;
    private final ModelPart body, wingL, wingR, tipL, tipR;
    private final ModelPart[] tail = new ModelPart[SEGMENTS];

    public SkyrayModel(ModelPart root) {
        super(root);
        var figure = root.getChild("figure");
        body = figure.getChild("body");
        wingL = body.getChild("wing_l");
        wingR = body.getChild("wing_r");
        tipL = wingL.getChild("tip");
        tipR = wingR.getChild("tip");
        ModelPart seg = body.getChild("tail0");
        tail[0] = seg;
        for (int i = 1; i < SEGMENTS; i++) {
            seg = seg.getChild("tail" + i);
            tail[i] = seg;
        }
    }

    public static LayerDefinition layer() {
        var mesh = new MeshDefinition();
        var figure = pivot(mesh.getRoot(), "figure", 0, 24, 0);
        var body = pivot(figure, "body", 0, -42, 0);
        piece(body, "disc", BACK, -14, -6, -18, 28, 8, 34);
        piece(body, "belly", BELLY, -12, 2, -16, 24, 2, 30);
        piece(body, "ridge", EDGE, -3, -8, -12, 6, 2, 24);
        for (int k = 0; k < 4; k++) piece(body, "gill" + k, SPOT, -8 + k * 4.5f, 4, -10, 2.5f, .5f, 1.5f);
        piece(body, "eye_l", EYE, -14.4f, -3, -15, 1, 2, 3);
        piece(body, "eye_r", EYE, 13.4f, -3, -15, 1, 2, 3);
        for (int side : new int[] {-1, 1}) {
            var fin = body.addOrReplaceChild(
                    "headfin" + side,
                    CubeListBuilder.create(),
                    PartPose.offsetAndRotation(side * 9, 0, -18, -.32f, side * .25f, 0));
            piece(fin, "fin", FIN, -2, -1, -10, 4, 3, 10);
            piece(fin, "curl", FIN, -2, 1, -12, 4, 4, 3);
        }
        for (int side : new int[] {-1, 1}) {
            var wing = body.addOrReplaceChild(
                    side < 0 ? "wing_r" : "wing_l", CubeListBuilder.create(), PartPose.offset(side * 14, -2, 0));
            float x = side < 0 ? -26 : 0;
            piece(wing, "inner", BACK, x, -2, -14, 26, 4, 28);
            piece(wing, "inner_belly", BELLY, x, 2, -12, 26, 1, 24);
            for (int k = 0; k < 3; k++) {
                piece(wing, "spot" + k, SPOT, x + 4 + k * 7, -2.4f, -6 + (k % 2) * 6, 3, .5f, 3);
                piece(wing, "under" + k, SPOT, x + 6 + k * 7, 2.6f, -3 + (k % 2) * 6, 3, .5f, 3);
            }
            var tip = wing.addOrReplaceChild("tip", CubeListBuilder.create(), PartPose.offset(side * 26, 0, 0));
            float tx = side < 0 ? -24 : 0;
            piece(tip, "outer", BACK, tx, -1.5f, -10, 24, 3, 18);
            piece(tip, "edge", EDGE, tx, -1.6f, 7, 24, 3.2f, 2);
            piece(tip, "point", EDGE, side < 0 ? tx - 6 : tx + 24, -1, -6, 6, 2, 8);
            for (int k = 0; k < 3; k++)
                piece(tip, "spot" + k, SPOT, tx + 3 + k * 7, -1.9f, -4 + (k % 2) * 5, 2.5f, .5f, 2.5f);
        }
        PartDefinition prev = body;
        for (int i = 0; i < SEGMENTS; i++) {
            var seg = prev.addOrReplaceChild(
                    "tail" + i, CubeListBuilder.create(), PartPose.offset(0, i == 0 ? -1 : 0, i == 0 ? 16 : 10));
            float w = 4 - i * .5f;
            piece(seg, "segment", TAIL, -w / 2, -w / 2, 0, w, w, 10);
            if (i == SEGMENTS - 1) {
                piece(seg, "barb", BARB, -2.5f, -1, 9, 5, 2, 5);
                piece(seg, "barb_tip", BARB, -1, -.5f, 13, 2, 1, 4);
            }
            prev = seg;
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
        float stride = Math.min(1f, state.walkAnimationSpeed);
        // A slow wave from wing root to tip, faster when it moves; the body rises on each downstroke.
        float beat = (float) Math.sin(time * (.08f + stride * .06f));
        float lag = (float) Math.sin(time * (.08f + stride * .06f) - .9f);
        wingL.zRot = beat * .28f;
        wingR.zRot = -beat * .28f;
        tipL.zRot = lag * .35f;
        tipR.zRot = -lag * .35f;
        body.y += -beat * 2f + (float) Math.sin(time * .03f) * 1.5f;
        body.xRot = .32f + state.xRot * ((float) Math.PI / 180f) * .2f + stride * .08f;
        for (int i = 0; i < SEGMENTS; i++) {
            tail[i].yRot = (float) Math.sin(time * .1f - i * .7f) * .22f;
            tail[i].xRot = (float) Math.cos(time * .08f - i * .6f) * .08f;
        }
    }
}
