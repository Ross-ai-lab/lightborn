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
 * The Sun Scarab (2026-12-12): a beetle four blocks long with an iridescent gold-green shell scored with glowing
 * turquoise glyphs, a serrated head-rake and six jointed black legs. Above its back, held up by two curved horns, turns
 * a full-bright sun disc ringed with flame rays. It walks in two alternating tripods, as insects do, and the sun turns
 * slowly. Atlas: 1280 by 256, eight 320 by 128 tiles from tools/make_sun_scarab_art.py.
 */
public final class SunScarabModel extends EntityModel<LivingEntityRenderState> {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(Identifier.fromNamespaceAndPath("lightborn", "sun_scarab"), "main");

    private static final int SHELL = 0, PLATE = 1, LEG = 2, SUN = 3, RAY = 4, EYE = 5, GLYPH = 6, HORN = 7;
    private final ModelPart body, head, sun;
    private final ModelPart[] legs = new ModelPart[6];

    public SunScarabModel(ModelPart root) {
        super(root);
        var figure = root.getChild("figure");
        body = figure.getChild("body");
        head = body.getChild("head");
        sun = body.getChild("sun");
        for (int i = 0; i < 6; i++) legs[i] = body.getChild("leg" + i);
    }

    public static LayerDefinition layer() {
        var mesh = new MeshDefinition();
        var figure = pivot(mesh.getRoot(), "figure", 0, 24, 0);
        var body = pivot(figure, "body", 0, -24, 0);
        // A domed shell in three tiers, split down the middle, with glowing glyph bands.
        piece(body, "under", PLATE, -16, -4, -22, 32, 8, 42);
        for (int side : new int[] {-1, 1}) {
            float x = side < 0 ? -17 : .5f;
            piece(body, "elytron_low" + side, SHELL, x, -12, -14, 16.5f, 9, 36);
            piece(body, "elytron_mid" + side, SHELL, x + (side < 0 ? 3 : 0), -18, -11, 13.5f, 6, 30);
            piece(body, "elytron_top" + side, SHELL, x + (side < 0 ? 7 : 0), -21, -7, 9.5f, 3, 22);
            piece(body, "glyph" + side, GLYPH, x + (side < 0 ? 4 : 2), -18.3f, -5, 10.5f, .5f, 2);
            piece(body, "glyph_b" + side, GLYPH, x + (side < 0 ? 4 : 2), -18.3f, 6, 10.5f, .5f, 2);
        }
        piece(body, "seam", PLATE, -.5f, -21.5f, -14, 1, 19, 36);
        piece(body, "pronotum", SHELL, -13, -14, -26, 26, 12, 12);
        var head = body.addOrReplaceChild(
                "head", CubeListBuilder.create(), PartPose.offsetAndRotation(0, -6, -26, .1f, 0, 0));
        piece(head, "head", PLATE, -9, -5, -8, 18, 8, 9);
        // The clypeus: a broad serrated rake in front of the face.
        piece(head, "rake", HORN, -11, -1, -13, 22, 3, 6);
        for (int k = 0; k < 6; k++) piece(head, "tooth" + k, HORN, -10.5f + k * 4, -1, -16, 2, 2, 3);
        piece(head, "eye_l", EYE, -10, -5, -6, 2, 3, 3);
        piece(head, "eye_r", EYE, 8, -5, -6, 2, 3, 3);
        // Two curved horns from the pronotum hold the sun disc above the shell.
        for (int side : new int[] {-1, 1}) {
            var horn = body.addOrReplaceChild(
                    "horn" + side,
                    CubeListBuilder.create(),
                    PartPose.offsetAndRotation(side * 7, -14, -20, .35f, 0, side * -.15f));
            piece(horn, "base", HORN, -2, -16, -2, 4, 16, 4);
            var tip = horn.addOrReplaceChild(
                    "tip", CubeListBuilder.create(), PartPose.offsetAndRotation(0, -16, 0, -.6f, 0, side * .4f));
            piece(tip, "tip", HORN, -1.5f, -12, -1.5f, 3, 12, 3);
        }
        var sun = pivot(body, "sun", 0, -50, -6);
        piece(sun, "disc", SUN, -11, -11, -2, 22, 22, 4);
        piece(sun, "core", RAY, -7, -7, -3, 14, 14, 6);
        for (int k = 0; k < 8; k++) {
            var ray = sun.addOrReplaceChild(
                    "ray" + k, CubeListBuilder.create(), PartPose.offsetAndRotation(0, 0, 0, 0, 0, k * .785f));
            piece(ray, "ray", RAY, -1.5f, -19, -1, 3, 8, 2);
        }
        // Six legs in two tripods: front-left, middle-right, back-left; and the mirror.
        float[] zs = {-16, 0, 14};
        for (int i = 0; i < 6; i++) {
            int side = i % 2 == 0 ? -1 : 1;
            float z = zs[i / 2];
            var leg = body.addOrReplaceChild(
                    "leg" + i,
                    CubeListBuilder.create(),
                    PartPose.offsetAndRotation(side * 15, 0, z, 0, side * (i / 2 - 1) * -.35f, side * -.9f));
            piece(leg, "femur", LEG, -2, -1.5f, -2, 4, 16, 4);
            var tibia = leg.addOrReplaceChild(
                    "tibia", CubeListBuilder.create(), PartPose.offsetAndRotation(0, 15, 0, 0, 0, side * .6f));
            piece(tibia, "tibia", LEG, -1.5f, 0, -1.5f, 3, 18, 3);
            piece(tibia, "spur", HORN, -1, 17, -1, 2, 3, 2);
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
        float gait = state.walkAnimationPos * .8f, stride = Math.min(1f, state.walkAnimationSpeed);
        body.y += (float) Math.sin(time * .06f) * .3f;
        head.yRot = state.yRot * ((float) Math.PI / 180f) * .3f;
        // The sun disc turns slowly and bobs on its horns.
        sun.zRot = time * .02f;
        sun.y += (float) Math.sin(time * .08f) * 1.2f;
        for (int i = 0; i < 6; i++) {
            // Tripod gait: legs 0, 3, 4 move together, then 1, 2, 5.
            float phase = (i == 0 || i == 3 || i == 4) ? 0 : (float) Math.PI;
            int side = i % 2 == 0 ? -1 : 1;
            legs[i].yRot += (float) Math.sin(gait + phase) * stride * .35f;
            legs[i].zRot += side * (float) Math.max(0, Math.cos(gait + phase)) * stride * .25f;
        }
    }
}
