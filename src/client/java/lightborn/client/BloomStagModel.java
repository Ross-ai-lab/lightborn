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
 * The Bloom Stag (2026-12-12): a great fawn stag whose antlers have grown into a flowering cherry tree, blossom
 * clouds on every tine and full-bright petals at their hearts. Long two-jointed legs walk in diagonal pairs; the head
 * nods with the stride and the blossoms sway. Atlas: 1280 by 256, eight 320 by 128 tiles from
 * tools/make_bloom_stag_art.py.
 */
public final class BloomStagModel extends EntityModel<LivingEntityRenderState> {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(Identifier.fromNamespaceAndPath("lightborn", "bloom_stag"), "main");

    private static final int HIDE = 0, BELLY = 1, BARK = 2, BLOSSOM = 3, PETAL = 4, HOOF = 5, EYE = 6, MOSS = 7;
    private final ModelPart body, neck, head, antlerL, antlerR;
    private final ModelPart[] legs = new ModelPart[4];

    public BloomStagModel(ModelPart root) {
        super(root);
        var figure = root.getChild("figure");
        body = figure.getChild("body");
        neck = body.getChild("neck");
        head = neck.getChild("head");
        antlerL = head.getChild("antler_l");
        antlerR = head.getChild("antler_r");
        for (int i = 0; i < 4; i++) legs[i] = figure.getChild("leg" + i);
    }

    public static LayerDefinition layer() {
        var mesh = new MeshDefinition();
        var figure = pivot(mesh.getRoot(), "figure", 0, 24, 0);
        var body = pivot(figure, "body", 0, -46, 0);
        piece(body, "torso", HIDE, -11, -10, -26, 22, 19, 50);
        piece(body, "chest", HIDE, -12, -11, -27, 24, 15, 14);
        piece(body, "belly", BELLY, -10, 8, -22, 20, 3, 42);
        piece(body, "mane", BELLY, -9, -13, -27, 18, 6, 18);
        piece(body, "moss_back", MOSS, -7, -12, -10, 14, 2, 30);
        piece(body, "rump", HIDE, -10.5f, -9, 20, 21, 16, 6);
        piece(body, "tail", BELLY, -3, -9, 25, 6, 8, 4);
        var neck = body.addOrReplaceChild(
                "neck", CubeListBuilder.create(), PartPose.offsetAndRotation(0, -6, -24, .55f, 0, 0));
        piece(neck, "throat", HIDE, -6, -26, -7, 12, 28, 13);
        piece(neck, "ruff", BELLY, -6.5f, -14, -8, 13, 12, 6);
        var head = neck.addOrReplaceChild(
                "head", CubeListBuilder.create(), PartPose.offsetAndRotation(0, -26, -1, -.55f, 0, 0));
        piece(head, "skull", HIDE, -7, -8, -14, 14, 13, 17);
        piece(head, "muzzle", BELLY, -5, -3, -23, 10, 8, 10);
        piece(head, "nose", HOOF, -3, -2, -24, 6, 3, 2);
        piece(head, "eye_l", EYE, -7.5f, -4, -11, 1, 2, 3);
        piece(head, "eye_r", EYE, 6.5f, -4, -11, 1, 2, 3);
        for (int side : new int[] {-1, 1}) {
            var ear = head.addOrReplaceChild(
                    "ear" + side,
                    CubeListBuilder.create(),
                    PartPose.offsetAndRotation(side * 7, -7, -2, 0, 0, side * .9f));
            piece(ear, "ear", HIDE, -2, -8, -1, 4, 8, 2);
        }
        for (int side : new int[] {-1, 1}) antler(head, side);
        for (int i = 0; i < 4; i++) {
            int sx = i % 2 == 0 ? -1 : 1, sz = i < 2 ? -1 : 1;
            var leg = pivot(figure, "leg" + i, sx * 7.5f, -44, sz * 19);
            piece(leg, "thigh", HIDE, -4.5f, -4, -5, 9, 22, 10);
            var shin = pivot(leg, "shin", 0, 18, sz > 0 ? 1 : 0);
            piece(shin, "shank", BELLY, -2.5f, 0, -2.5f, 5, 22, 5);
            piece(shin, "hoof", HOOF, -3, 22, -3.5f, 6, 4, 7);
        }
        return LayerDefinition.create(mesh, 1280, 256);
    }

    /** One antler: a bark beam with three tines, each ending in a blossom cloud with a full-bright heart. */
    private static void antler(PartDefinition head, int side) {
        var beam = head.addOrReplaceChild(
                side < 0 ? "antler_r" : "antler_l",
                CubeListBuilder.create(),
                PartPose.offsetAndRotation(side * 4, -7, -4, -.25f, 0, side * .55f));
        piece(beam, "beam", BARK, -1.75f, -34, -1.75f, 3.5f, 34, 3.5f);
        float[][] tines = {{-12, .9f, .2f, 16}, {-22, -.7f, -.3f, 18}, {-30, .6f, -.1f, 14}};
        for (int k = 0; k < tines.length; k++) {
            var t = tines[k];
            var tine = beam.addOrReplaceChild(
                    "tine" + k, CubeListBuilder.create(), PartPose.offsetAndRotation(0, t[0], 0, t[2], 0, side * t[1]));
            piece(tine, "branch", BARK, -1.25f, -t[3], -1.25f, 2.5f, t[3], 2.5f);
            var cloud = pivot(tine, "cloud", 0, -t[3], 0);
            piece(cloud, "bloom", BLOSSOM, -6, -6, -6, 12, 10, 12);
            piece(cloud, "bloom_top", BLOSSOM, -4, -9, -4, 8, 4, 8);
            piece(cloud, "heart", PETAL, -2.5f, -8.5f, -2.5f, 5, 4, 5);
            piece(cloud, "drip", PETAL, 3, -1, -1, 2, 3, 2);
        }
        var crown = pivot(beam, "crown", 0, -34, 0);
        piece(crown, "bloom", BLOSSOM, -8, -9, -8, 16, 11, 16);
        piece(crown, "heart", PETAL, -3, -11, -3, 6, 4, 6);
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
        body.y += (float) Math.sin(time * .08f) * .5f + (float) Math.abs(Math.cos(gait)) * stride * 1.2f;
        neck.xRot = .55f + (float) Math.sin(gait * 2) * stride * .08f + state.xRot * ((float) Math.PI / 180f) * .3f;
        neck.yRot = state.yRot * ((float) Math.PI / 180f) * .5f;
        antlerL.zRot += (float) Math.sin(time * .05f) * .04f;
        antlerR.zRot -= (float) Math.sin(time * .05f + .8f) * .04f;
        for (int i = 0; i < 4; i++) {
            float phase = (i == 0 || i == 3) ? 0 : (float) Math.PI;
            float s = (float) Math.sin(gait + phase);
            legs[i].xRot = s * stride * .55f;
            legs[i].getChild("shin").xRot = (float) Math.max(0, -Math.cos(gait + phase)) * stride * .7f;
        }
    }
}
