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
 * Lantern Moth (2026-12-12): a furred body, feathered antennae, and four broad wings, the forewings each carrying a
 * glowing amber eye-spot. The wings beat fast and the antennae sway. Atlas: 512 by 128, eight 128 by 64 tiles painted
 * by tools/make_moth_art.py.
 */
public final class LanternMothModel extends EntityModel<LivingEntityRenderState> {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(Identifier.fromNamespaceAndPath("lightborn", "lantern_moth"), "main");

    private static final int FUR = 0, WING = 1, SPOT = 2, FEATHER = 3, BELLY = 4, DUST = 5, LEG = 6, EYE = 7;
    private final ModelPart body, wingL, wingR, antennaL, antennaR;

    public LanternMothModel(ModelPart root) {
        super(root);
        body = root.getChild("body");
        wingL = body.getChild("wing_l");
        wingR = body.getChild("wing_r");
        var head = body.getChild("head");
        antennaL = head.getChild("antenna_l");
        antennaR = head.getChild("antenna_r");
    }

    public static LayerDefinition layer() {
        var mesh = new MeshDefinition();
        var body = pivot(mesh.getRoot(), "body", 0, 15, 0);
        piece(body, "thorax", FUR, -3, -3, -4, 6, 6, 7);
        piece(body, "collar", DUST, -3.5f, -3.5f, -4.5f, 7, 2, 2);
        piece(body, "abdomen", BELLY, -2.5f, -2.5f, 3, 5, 5, 9);
        for (int k = 0; k < 3; k++) piece(body, "band" + k, FUR, -2.7f, -2.7f, 4.5f + k * 2.6f, 5.4f, 5.4f, 1);
        var head = pivot(body, "head", 0, -1, -4);
        piece(head, "skull", FUR, -2.5f, -2.5f, -4, 5, 5, 4);
        piece(head, "eye_l", EYE, -3, -1.5f, -3.5f, 1, 2, 2);
        piece(head, "eye_r", EYE, 2, -1.5f, -3.5f, 1, 2, 2);
        for (int side : new int[] {-1, 1}) {
            var antenna = head.addOrReplaceChild(
                    side < 0 ? "antenna_l" : "antenna_r",
                    CubeListBuilder.create(),
                    PartPose.offsetAndRotation(side * 1.2f, -2.5f, -3, -.6f, 0, side * .45f));
            piece(antenna, "stem", FEATHER, -.25f, -8, -.25f, .5f, 8, .5f);
            piece(antenna, "plume", FEATHER, -1.6f, -8, 0, 3.2f, 7, 0);
        }
        for (int side : new int[] {-1, 1}) {
            var wing = pivot(body, side < 0 ? "wing_r" : "wing_l", side * 3, -2.5f, -1);
            float x0 = side < 0 ? -18 : 0, h0 = side < 0 ? -13 : 0;
            piece(wing, "fore", WING, x0, 0, -7, 18, .5f, 10);
            piece(wing, "hind", WING, h0, .1f, 2, 13, .5f, 8);
            piece(wing, "fore_edge", DUST, x0, -.05f, -7.3f, 18, .6f, 1);
            piece(wing, "spot", SPOT, side < 0 ? -14 : 9, -.15f, -4, 5, .8f, 5);
            piece(wing, "spot_hind", SPOT, side < 0 ? -9 : 6, -.05f, 4, 3, .7f, 3);
        }
        for (int side : new int[] {-1, 1})
            for (int k = 0; k < 3; k++)
                piece(body, "leg" + side + k, LEG, side * 2.5f - .25f, 3, -2.5f + k * 2.2f, .5f, 4, .5f);
        return LayerDefinition.create(mesh, 512, 128);
    }

    private static PartDefinition pivot(PartDefinition parent, String name, float x, float y, float z) {
        return parent.addOrReplaceChild(name, CubeListBuilder.create(), PartPose.offset(x, y, z));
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
        float t = state.ageInTicks;
        float beat = (float) Math.sin(t * 1.3f) * .85f;
        wingL.zRot = -beat;
        wingR.zRot = beat;
        body.y += (float) Math.sin(t * 1.3f + 1) * .8f;
        body.xRot = .15f;
        antennaL.xRot = -.6f + (float) Math.sin(t * .15f) * .15f;
        antennaR.xRot = -.6f + (float) Math.sin(t * .15f + 1.3f) * .15f;
    }
}
