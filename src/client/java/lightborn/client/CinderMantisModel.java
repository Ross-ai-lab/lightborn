package lightborn.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.Identifier;

/**
 * The Cinder Mantis: a 6-block volcanic obsidian praying mantis with 4 splayed legs, arched molten furnace abdomen,
 * glowing compound eyes, sweeping ember antennae, and twin colossal serrated magma-edged scythe forelegs.
 * Atlas: 1280 by 256, eight 320 by 128 tiles from tools/make_cinder_mantis_art.py.
 */
public final class CinderMantisModel extends EntityModel<BossRenderState> {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(Identifier.fromNamespaceAndPath("lightborn", "cinder_mantis"), "main");

    private static final int CHITIN = 0, PLATE = 1, BRONZE = 2, SLAG = 3, MAGMA = 4, EDGE = 5, EYE = 6, WING = 7;
    private final ModelPart body, abdomen, thorax, head, scytheL, scytheR;
    private final ModelPart[] legs = new ModelPart[4];

    public CinderMantisModel(ModelPart root) {
        super(root);
        var fig = root.getChild("fig");
        body = fig.getChild("body");
        abdomen = body.getChild("abdomen");
        thorax = body.getChild("thorax");
        head = thorax.getChild("head");
        scytheL = thorax.getChild("scythe_l");
        scytheR = thorax.getChild("scythe_r");
        legs[0] = fig.getChild("leg_fl");
        legs[1] = fig.getChild("leg_fr");
        legs[2] = fig.getChild("leg_bl");
        legs[3] = fig.getChild("leg_br");
    }

    public static LayerDefinition layer() {
        var mesh = new MeshDefinition();
        var fig = pivot(mesh.getRoot(), "fig", 0, 24, 0);
        var body = pivot(fig, "body", 0, -28, 0);
        // Waist carapace & wing-cases
        piece(body, "waist", CHITIN, -9, -6, -8, 18, 10, 20);
        piece(body, "core_seam", MAGMA, -4, -3, -8.5f, 8, 5, 19);
        // Arched molten furnace abdomen curving high behind it
        var abdomen = body.addOrReplaceChild(
                "abdomen", CubeListBuilder.create(), PartPose.offsetAndRotation(0, -2, 12, .52f, 0, 0));
        piece(abdomen, "abd_1", PLATE, -11, -8, 0, 22, 14, 18);
        piece(abdomen, "abd_glow_1", MAGMA, -8, -5, 16, 16, 10, 6);
        piece(abdomen, "abd_2", CHITIN, -9, -10, 18, 18, 16, 16);
        piece(abdomen, "abd_tail", SLAG, -6, -12, 32, 12, 12, 12);
        piece(abdomen, "wing_l", WING, -14, -9, 2, 4, 9, 28);
        piece(abdomen, "wing_r", WING, 10, -9, 2, 4, 9, 28);
        // Upright slender mantis thorax
        var thorax = body.addOrReplaceChild(
                "thorax", CubeListBuilder.create(), PartPose.offsetAndRotation(0, -4, -4, .22f, 0, 0));
        piece(thorax, "chest", CHITIN, -7, -38, -6, 14, 36, 12);
        piece(thorax, "chest_plate", PLATE, -8.5f, -34, -7.2f, 17, 16, 6);
        piece(thorax, "chest_magma", MAGMA, -3, -32, -7.8f, 6, 26, 2);
        piece(thorax, "collar", BRONZE, -10, -39, -7, 20, 4, 14);
        // Triangular mantis head with huge blazing compound eyes and ember antennae
        var head = thorax.addOrReplaceChild("head", CubeListBuilder.create(), PartPose.offset(0, -42, -4));
        piece(head, "skull", CHITIN, -9, -12, -8, 18, 13, 14);
        piece(head, "mand_l", BRONZE, -6, 1, -8, 4, 6, 4);
        piece(head, "mand_r", BRONZE, 2, 1, -8, 4, 6, 4);
        piece(head, "eye_l", EYE, -12.5f, -11, -7.5f, 6, 8, 8);
        piece(head, "eye_r", EYE, 6.5f, -11, -7.5f, 6, 8, 8);
        piece(head, "ant_l", EDGE, -7, -26, -6, 1.8f, 15, 1.8f);
        piece(head, "ant_r", EDGE, 5.2f, -26, -6, 1.8f, 15, 1.8f);
        // Twin colossal serrated magma-edged scythe forelegs
        for (int s : new int[] {-1, 1}) {
            var arm = thorax.addOrReplaceChild(
                    s < 0 ? "scythe_l" : "scythe_r",
                    CubeListBuilder.create(),
                    PartPose.offsetAndRotation(s * 10, -33, -2, -.25f, s * .18f, s * .15f));
            piece(arm, "upper", CHITIN, -3, 0, -3, 6, 22, 6);
            piece(arm, "joint", BRONZE, -4, 20, -4, 8, 6, 8);
            piece(arm, "blade", PLATE, -2.5f, 22, -32, 5, 8, 32);
            piece(arm, "edge", EDGE, -1.6f, 29.5f, -36, 3.2f, 2.5f, 35);
            piece(arm, "tooth_1", EDGE, -1.4f, 27, -14, 2.8f, 4, 3);
            piece(arm, "tooth_2", EDGE, -1.4f, 27, -24, 2.8f, 4, 3);
            piece(arm, "tip", MAGMA, -2, 23, -40, 4, 6, 8);
        }
        // Four splayed articulated walking legs
        float[][] cfg = {
            {-9, -2, -.45f, .55f}, // fl
            {9, -2, -.45f, -.55f}, // fr
            {-9, 10, .4f, .62f}, // bl
            {9, 10, .4f, -.62f}, // br
        };
        String[] names = {"leg_fl", "leg_fr", "leg_bl", "leg_br"};
        for (int i = 0; i < 4; i++) {
            float sx = cfg[i][0], sz = cfg[i][1], rx = cfg[i][2], rz = cfg[i][3];
            var leg = fig.addOrReplaceChild(
                    names[i], CubeListBuilder.create(), PartPose.offsetAndRotation(sx, -24, sz, rx, 0, rz));
            piece(leg, "femur", CHITIN, -2.5f, -1, -2.5f, 5, 18, 5);
            piece(leg, "knee", BRONZE, -3, 16, -3, 6, 4, 6);
            piece(leg, "tibia", PLATE, -2, 18, -2, 4, 18, 4);
            piece(leg, "foot", SLAG, -3, 34, -4, 6, 3, 7);
        }
        return LayerDefinition.create(mesh, 1280, 256);
    }

    private static PartDefinition pivot(PartDefinition p, String name, float x, float y, float z) {
        return p.addOrReplaceChild(name, CubeListBuilder.create(), PartPose.offset(x, y, z));
    }

    private static void piece(
            PartDefinition p, String name, int tile, float x, float y, float z, float w, float h, float d) {
        p.addOrReplaceChild(
                name,
                CubeListBuilder.create()
                        .texOffs((tile % 4) * 320, (tile / 4) * 128)
                        .addBox(x, y, z, w, h, d),
                PartPose.ZERO);
    }

    @Override
    public void setupAnim(BossRenderState state) {
        super.setupAnim(state);
        float t = state.ageInTicks;
        float gait = state.walkAnimationPos * .65f, stride = Math.min(1f, state.walkAnimationSpeed);
        float sway = (float) Math.sin(t * .09f) * .06f;
        body.zRot = sway;
        thorax.xRot = .22f + (float) Math.sin(t * .07f) * .04f;
        abdomen.xRot = .52f + (float) Math.sin(t * .12f) * .07f;
        head.yRot = state.yRot * ((float) Math.PI / 180f) * .7f;
        head.xRot = state.xRot * ((float) Math.PI / 180f) * .45f;
        for (int i = 0; i < 4; i++) {
            float sign = (i == 0 || i == 3) ? 1f : -1f;
            legs[i].xRot = (i < 2 ? -.45f : .4f) + (float) Math.sin(gait) * stride * .38f * sign;
        }
        // Scythes sway menacingly when hunting, then fling wide and cross-slash viciously on strike.
        float idleSwing = (float) Math.sin(t * .11f) * .06f;
        scytheL.xRot = -.25f + idleSwing;
        scytheR.xRot = -.25f - idleSwing;
        scytheL.yRot = -.18f;
        scytheR.yRot = .18f;
        if (state.strike > 0) {
            scytheL.xRot += state.arc(-1.85f, .95f);
            scytheR.xRot += state.arc(-1.85f, .95f);
            scytheL.yRot += state.arc(-.55f, .65f);
            scytheR.yRot += state.arc(.55f, -.65f);
            thorax.xRot += state.arc(-.22f, .34f);
        }
    }
}
