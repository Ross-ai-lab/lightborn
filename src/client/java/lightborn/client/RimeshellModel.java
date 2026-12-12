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
 * Rimeshell (2026-12-12): a glacier tortoise as broad as a house, carrying a snowbound mountain on its shell with a
 * small frozen shrine at the summit whose crystal heart turns and glows. Four pillar legs walk in diagonal pairs; the
 * long neck sways and the head dips as it walks. Units are model pixels (16 a block); the atlas is 1280 by 256 in
 * eight 320 by 128 tiles painted by tools/make_rimeshell_art.py.
 */
public final class RimeshellModel extends EntityModel<LivingEntityRenderState> {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(Identifier.fromNamespaceAndPath("lightborn", "rimeshell"), "main");

    private static final int SHELL = 0, PLATE = 1, SKIN = 2, SNOW = 3, ICE = 4, CRYSTAL = 5, RUNE = 6, BONE = 7;
    private final ModelPart body, neck, head, heart;
    private final ModelPart[] legs = new ModelPart[4];

    public RimeshellModel(ModelPart root) {
        super(root);
        var figure = root.getChild("figure");
        body = figure.getChild("body");
        neck = body.getChild("neck");
        head = neck.getChild("head");
        heart = body.getChild("shrine").getChild("heart");
        for (int i = 0; i < 4; i++) legs[i] = figure.getChild("leg" + i);
    }

    public static LayerDefinition layer() {
        var mesh = new MeshDefinition();
        var figure = pivot(mesh.getRoot(), "figure", 0, 24, 0);
        var body = pivot(figure, "body", 0, -27, 0);
        // Belly plate and the shell's stepped dome, widest at the rim.
        piece(body, "plastron", BONE, -34, 2, -40, 68, 8, 80);
        piece(body, "rim", SHELL, -42, -8, -48, 84, 11, 96);
        piece(body, "rim_scutes", PLATE, -44, -4, -50, 88, 4, 100);
        piece(body, "dome0", SHELL, -36, -20, -41, 72, 13, 82);
        piece(body, "dome1", PLATE, -29, -30, -33, 58, 11, 66);
        piece(body, "dome2", SHELL, -21, -37, -24, 42, 8, 48);
        for (int side : new int[] {-1, 1}) {
            for (int k = 0; k < 3; k++) {
                // Raised scutes down each flank.
                piece(body, "scute" + side + k, PLATE, side < 0 ? -40 : 31, -17, -30 + k * 22, 9, 8, 16);
            }
        }
        // The snowbound mountain: a snow cap, then ice crags leaning outward at every corner.
        piece(body, "snowcap", SNOW, -24, -42, -27, 48, 6, 54);
        piece(body, "drift", SNOW, -30, -24, -36, 60, 5, 18);
        // A snow mantle slumping down the dome on every side, so the shell reads white from afar.
        piece(body, "mantle", SNOW, -31, -31, -35, 62, 4, 70);
        piece(body, "mantle_l", SNOW, -38, -21, -30, 4, 9, 60);
        piece(body, "mantle_r", SNOW, 34, -21, -30, 4, 9, 60);
        piece(body, "mantle_back", SNOW, -30, -21, 39, 60, 9, 4);
        float[][] crags = {
            {-16, -18, .35f, -.3f, 30},
            {15, -14, .3f, .35f, 34},
            {-14, 16, -.3f, -.35f, 26},
            {17, 15, -.35f, .3f, 30},
            {0, -22, .45f, 0, 22},
            {-22, 0, 0, -.45f, 24},
            {22, 2, 0, .45f, 20}
        };
        for (int i = 0; i < crags.length; i++) {
            var c = crags[i];
            var crag = body.addOrReplaceChild(
                    "crag" + i, CubeListBuilder.create(), PartPose.offsetAndRotation(c[0], -40, c[1], c[2], 0, c[3]));
            float h = c[4];
            piece(crag, "ice", ICE, -5, -h, -5, 10, h, 10);
            piece(crag, "tip", ICE, -2.5f, -h - 7, -2.5f, 5, 8, 5);
            piece(crag, "frost", SNOW, -6, -6, -6, 12, 4, 12);
        }
        // The shrine at the summit: four bone pillars, a snow roof, and a crystal heart that turns inside.
        var shrine = pivot(body, "shrine", 0, -42, 0);
        for (int px : new int[] {-8, 6})
            for (int pz : new int[] {-8, 6}) piece(shrine, "pillar" + px + pz, BONE, px, -20, pz, 2, 20, 2);
        piece(shrine, "floor", BONE, -11, -2, -11, 22, 2, 22);
        piece(shrine, "roof", SNOW, -13, -24, -13, 26, 4, 26);
        piece(shrine, "roof2", ICE, -9, -28, -9, 18, 4, 18);
        piece(shrine, "finial", RUNE, -1.5f, -36, -1.5f, 3, 8, 3);
        var heart = pivot(shrine, "heart", 0, -11, 0);
        piece(heart, "core", CRYSTAL, -5, -8, -5, 10, 16, 10);
        piece(heart, "spike_x", CRYSTAL, -8, -1.5f, -1.5f, 16, 3, 3);
        piece(heart, "spike_z", CRYSTAL, -1.5f, -1.5f, -8, 3, 3, 16);
        // Frost runes glowing round the shell's rim.
        for (int k = 0; k < 6; k++) piece(body, "rune" + k, RUNE, -35 + k * 13, -6, -49, 6, 3, 1);
        // Neck and head, reaching forward from under the shell's front lip.
        var neck = body.addOrReplaceChild(
                "neck", CubeListBuilder.create(), PartPose.offsetAndRotation(0, -4, -44, -.25f, 0, 0));
        piece(neck, "throat", SKIN, -8, -8, -22, 16, 15, 24);
        piece(neck, "neck_frost", SNOW, -8.5f, -9, -18, 17, 3, 14);
        var head = pivot(neck, "head", 0, -2, -22);
        piece(head, "skull", SKIN, -11, -10, -22, 22, 17, 22);
        piece(head, "brow", PLATE, -12, -12, -20, 24, 4, 16);
        piece(head, "beak", BONE, -7, -4, -30, 14, 10, 9);
        piece(head, "beak_tip", BONE, -4, 2, -32, 8, 5, 4);
        piece(head, "eye_l", RUNE, -12, -6, -17, 2, 4, 5);
        piece(head, "eye_r", RUNE, 10, -6, -17, 2, 4, 5);
        for (int k = 0; k < 4; k++) piece(head, "icicle" + k, ICE, -6 + k * 3.5f, 7, -24, 2, 7 + (k % 2) * 4, 2);
        // A stub of a tail.
        piece(body, "tail", SKIN, -5, -2, 46, 10, 7, 12);
        // Four pillar legs with bone claws, set under the rim's corners.
        for (int i = 0; i < 4; i++) {
            int sx = i % 2 == 0 ? -1 : 1, sz = i < 2 ? -1 : 1;
            // Splayed outward, as a tortoise stands.
            var leg = figure.addOrReplaceChild(
                    "leg" + i,
                    CubeListBuilder.create(),
                    PartPose.offsetAndRotation(sx * 31, -26, sz * 28, 0, 0, sx * -.2f));
            piece(leg, "thigh", SKIN, -10, -2, -10, 20, 14, 20);
            piece(leg, "knee_plate", PLATE, -10.5f, 3, -10.5f, 21, 5, 21);
            piece(leg, "shin", SKIN, -9, 10, -9, 18, 13, 18);
            piece(leg, "foot", SKIN, -11, 22, -11, 22, 4, 22);
            for (int c = 0; c < 3; c++) piece(leg, "claw" + c, BONE, -8 + c * 6, 23, -14, 4, 3, 4);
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
        float gait = state.walkAnimationPos * .55f, stride = Math.min(.9f, state.walkAnimationSpeed);
        // The heavy body rolls a little from side to side with each step and breathes when still.
        body.y += (float) Math.sin(time * .07f) * .6f + (float) Math.abs(Math.sin(gait)) * stride * 1.4f;
        body.zRot = (float) Math.sin(gait) * stride * .035f;
        heart.yRot = time * .05f;
        heart.y += (float) Math.sin(time * .12f) * 1.2f;
        neck.yRot = (float) Math.sin(time * .03f) * .22f + state.yRot * ((float) Math.PI / 180f) * .5f;
        neck.xRot = -.25f + (float) Math.sin(gait * 2) * stride * .08f;
        head.xRot = state.xRot * ((float) Math.PI / 180f) * .5f;
        for (int i = 0; i < 4; i++) {
            // Diagonal pairs move together, as a tortoise walks.
            float phase = (i == 0 || i == 3) ? 0 : (float) Math.PI;
            legs[i].xRot = (float) Math.sin(gait + phase) * stride * .42f;
        }
    }
}
