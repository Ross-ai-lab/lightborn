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
 * The Harvest Wight (2026-12-12): a scarecrow six blocks tall that walked off its pole. A carved pumpkin head lit from
 * inside (full-bright eyes and grin), a wide-brimmed straw hat, a patched coat stuffed with straw that bursts out at
 * the cuffs and collar, a rope belt, long stick legs, and a great scythe in its right hand. Two crows perch on its
 * outstretched left arm and the hat brim. It lurches, and the scythe sways. Atlas: 1280 by 256, eight 320 by 128 tiles
 * from tools/make_harvest_wight_art.py.
 */
public final class HarvestWightModel extends EntityModel<BossRenderState> {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(Identifier.fromNamespaceAndPath("lightborn", "harvest_wight"), "main");

    private static final int COAT = 0, STRAW = 1, PUMPKIN = 2, GLOW = 3, WOOD = 4, IRON = 5, CROW = 6, PATCH = 7;
    private final ModelPart body, head, armL, armR, legL, legR, crowA, crowB;

    public HarvestWightModel(ModelPart root) {
        super(root);
        var figure = root.getChild("figure");
        body = figure.getChild("body");
        head = body.getChild("head");
        armL = body.getChild("arm_l");
        armR = body.getChild("arm_r");
        legL = figure.getChild("leg_l");
        legR = figure.getChild("leg_r");
        crowA = armL.getChild("crow_a");
        crowB = head.getChild("crow_b");
    }

    public static LayerDefinition layer() {
        var mesh = new MeshDefinition();
        var figure = pivot(mesh.getRoot(), "figure", 0, 24, 0);
        var body = pivot(figure, "body", 0, -40, 0);
        piece(body, "coat", COAT, -11, -34, -6, 22, 34, 12);
        piece(body, "skirt", COAT, -12, -4, -7, 24, 10, 14);
        piece(body, "patch_a", PATCH, -8, -26, -6.4f, 7, 7, 1);
        piece(body, "patch_b", PATCH, 3, -12, -6.4f, 6, 5, 1);
        piece(body, "belt", WOOD, -11.5f, -8, -6.5f, 23, 2, 13);
        piece(body, "collar", STRAW, -9, -37, -5, 18, 4, 10);
        piece(body, "tuft_waist", STRAW, -3, -7, -7.5f, 6, 5, 2);
        var head = body.addOrReplaceChild(
                "head", CubeListBuilder.create(), PartPose.offsetAndRotation(0, -36, 0, 0, 0, .12f));
        piece(head, "pumpkin", PUMPKIN, -9, -17, -9, 18, 16, 18);
        piece(head, "eye_l", GLOW, -7, -13, -9.4f, 5, 4, 1);
        piece(head, "eye_r", GLOW, 2, -13, -9.4f, 5, 4, 1);
        piece(head, "grin", GLOW, -6, -7, -9.4f, 12, 3, 1);
        piece(head, "tooth_a", PUMPKIN, -3, -7, -9.6f, 2, 1.5f, 1);
        piece(head, "tooth_b", PUMPKIN, 1, -5.5f, -9.6f, 2, 1.5f, 1);
        piece(head, "stem", WOOD, -1.5f, -21, -1.5f, 3, 4, 3);
        piece(head, "brim", STRAW, -16, -18, -16, 32, 2, 32);
        piece(head, "crown", STRAW, -8, -26, -8, 16, 8, 16);
        piece(head, "band", PATCH, -8.5f, -20, -8.5f, 17, 2, 17);
        var crowB = head.addOrReplaceChild(
                "crow_b", CubeListBuilder.create(), PartPose.offsetAndRotation(12, -18, 4, 0, -.8f, 0));
        crow(crowB);
        // Left arm held straight out, as it hung on its pole; right arm down with the scythe.
        var armL = body.addOrReplaceChild(
                "arm_l", CubeListBuilder.create(), PartPose.offsetAndRotation(11, -31, 0, 0, 0, -1.45f));
        piece(armL, "sleeve", COAT, -3, -1, -3, 6, 22, 6);
        piece(armL, "cuff", STRAW, -3.5f, 20, -3.5f, 7, 6, 7);
        piece(armL, "pole", WOOD, -1, 24, -1, 2, 6, 2);
        var crowA = armL.addOrReplaceChild(
                "crow_a", CubeListBuilder.create(), PartPose.offsetAndRotation(-3, 12, 0, 0, 0, 1.45f));
        crow(crowA);
        var armR = body.addOrReplaceChild(
                "arm_r", CubeListBuilder.create(), PartPose.offsetAndRotation(-11, -31, 0, -.35f, 0, .15f));
        piece(armR, "sleeve", COAT, -3, -1, -3, 6, 22, 6);
        piece(armR, "cuff", STRAW, -3.5f, 20, -3.5f, 7, 6, 7);
        var scythe = armR.addOrReplaceChild(
                "scythe", CubeListBuilder.create(), PartPose.offsetAndRotation(0, 24, 0, .35f, 0, -.15f));
        piece(scythe, "snath", WOOD, -1.25f, -40, -1.25f, 2.5f, 60, 2.5f);
        piece(scythe, "grip", WOOD, -1, -12, -5, 2, 2, 5);
        piece(scythe, "blade", IRON, -.75f, -42, -30, 1.5f, 5, 30);
        piece(scythe, "tip", IRON, -.75f, -38, -32, 1.5f, 4, 4);
        piece(scythe, "edge", GLOW, -.8f, -38, -28, 1.6f, 1, 26);
        for (int side : new int[] {-1, 1}) {
            var leg = pivot(figure, side < 0 ? "leg_r" : "leg_l", side * 5, -40, 0);
            piece(leg, "stick", WOOD, -1.5f, 6, -1.5f, 3, 34, 3);
            piece(leg, "trouser", PATCH, -3.5f, 0, -3.5f, 7, 14, 7);
            piece(leg, "straw", STRAW, -3, 14, -3, 6, 3, 6);
            piece(leg, "boot", COAT, -3, 37, -5, 6, 3, 8);
        }
        return LayerDefinition.create(mesh, 1280, 256);
    }

    /** A crow: a black body, a tail, a beak and a full-bright eye. */
    private static void crow(PartDefinition crow) {
        piece(crow, "body", CROW, -2, -5, -3, 4, 5, 7);
        piece(crow, "head", CROW, -1.5f, -8, -5, 3, 3, 3);
        piece(crow, "beak", WOOD, -.5f, -7, -7, 1, 1, 2);
        piece(crow, "tail", CROW, -1.5f, -4, 4, 3, 1, 4);
        piece(crow, "eye", GLOW, -1.6f, -7.5f, -4.5f, 3.2f, 1, 1);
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
    public void setupAnim(BossRenderState state) {
        super.setupAnim(state);
        float time = state.ageInTicks;
        float gait = state.walkAnimationPos * .5f, stride = Math.min(1f, state.walkAnimationSpeed);
        float step = (float) Math.sin(gait);
        // A lurching, stiff-legged walk: the body sways far to the side over each step.
        legL.xRot = step * stride * .45f;
        legR.xRot = -step * stride * .45f;
        body.zRot = step * stride * .1f + (float) Math.sin(time * .04f) * .03f;
        body.y += (float) Math.abs(Math.cos(gait)) * stride * 1.4f;
        head.yRot = state.yRot * ((float) Math.PI / 180f) * .6f;
        head.zRot = .12f + (float) Math.sin(time * .05f) * .06f;
        armL.zRot += (float) Math.sin(time * .06f) * .04f;
        armR.xRot += (float) Math.sin(gait) * stride * .2f + (float) Math.sin(time * .05f) * .05f;
        // The crows shuffle and peck.
        crowA.xRot = (float) Math.max(0, Math.sin(time * .2f)) * .4f;
        crowB.xRot = (float) Math.max(0, Math.sin(time * .17f + 1.3f)) * .4f;
        // A strike: the scythe arm draws up and back over the shoulder, then reaps down and across in front of it,
        // the body twisting into the cut and the free arm thrown out for balance.
        if (state.strike > 0) {
            armR.xRot += state.arc(-2.5f, .7f);
            armR.yRot += state.arc(.5f, -.9f);
            armL.zRot += state.arc(-.4f, .5f);
            body.yRot += state.arc(.35f, -.45f);
            head.xRot += state.arc(-.15f, .2f);
        }
    }
}
