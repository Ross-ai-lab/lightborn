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
 * The Terracotta Titan (2026-12-12): a statue of the badlands six blocks tall, built in the canyon's own strata. Legs
 * and torso stack in bands of red, orange, yellow, white and brown clay; full-bright gold veins crack across the chest,
 * shoulders and fists; a glazed mask of blue and white tile sits under a stepped crown, with lit gold eyes. Its pillar
 * arms end in heavy fists, and loose slabs orbit its shoulders. It walks with a grinding, deliberate stomp. Atlas: 1280
 * by 256, eight 320 by 128 tiles from tools/make_terracotta_titan_art.py.
 */
public final class TerracottaTitanModel extends EntityModel<BossRenderState> {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(Identifier.fromNamespaceAndPath("lightborn", "terracotta_titan"), "main");

    private static final int RED = 0, ORANGE = 1, YELLOW = 2, GOLD = 3, GLAZE = 4, EYE = 5, BROWN = 6, WHITE = 7;
    private final ModelPart body, head, armL, armR, legL, legR, slabs;

    public TerracottaTitanModel(ModelPart root) {
        super(root);
        var figure = root.getChild("figure");
        body = figure.getChild("body");
        head = body.getChild("head");
        armL = body.getChild("arm_l");
        armR = body.getChild("arm_r");
        legL = figure.getChild("leg_l");
        legR = figure.getChild("leg_r");
        slabs = body.getChild("slabs");
    }

    public static LayerDefinition layer() {
        var mesh = new MeshDefinition();
        var figure = pivot(mesh.getRoot(), "figure", 0, 24, 0);
        var body = pivot(figure, "body", 0, -30, 0);
        // The torso in strata, widening to the shoulders.
        piece(body, "hips", BROWN, -12, -6, -8, 24, 8, 16);
        piece(body, "band_white", WHITE, -13, -12, -8.5f, 26, 6, 17);
        piece(body, "band_yellow", YELLOW, -14, -20, -9, 28, 8, 18);
        piece(body, "band_orange", ORANGE, -15, -28, -9.5f, 30, 8, 19);
        piece(body, "band_red", RED, -17, -38, -10, 34, 10, 20);
        piece(body, "shoulders", BROWN, -19, -42, -10, 38, 5, 20);
        // Gold veins across the chest.
        piece(body, "vein_a", GOLD, -10, -36, -10.4f, 9, 1.2f, 1);
        piece(body, "vein_b", GOLD, -2, -34, -10.4f, 1.2f, 10, 1);
        piece(body, "vein_c", GOLD, -1, -25, -9.9f, 8, 1.2f, 1);
        piece(body, "vein_d", GOLD, 6, -25, -9.9f, 1.2f, 7, 1);
        piece(body, "vein_e", GOLD, -9, -17, -9.4f, 6, 1.2f, 1);
        piece(body, "vein_f", GOLD, -11, -40, -10.4f, 1.2f, 5, 1);
        var head = pivot(body, "head", 0, -42, -1);
        piece(head, "skull", ORANGE, -8, -16, -7, 16, 16, 14);
        piece(head, "mask", GLAZE, -7, -14, -7.6f, 14, 12, 1);
        piece(head, "eye_l", EYE, -5.5f, -10, -8, 4, 2, 1);
        piece(head, "eye_r", EYE, 1.5f, -10, -8, 4, 2, 1);
        piece(head, "jaw", RED, -7, -2, -8, 14, 3, 3);
        piece(head, "crown_a", YELLOW, -9, -19, -8, 18, 3, 16);
        piece(head, "crown_b", WHITE, -6, -23, -5, 12, 4, 10);
        piece(head, "crown_c", GOLD, -3, -26, -2, 6, 3, 4);
        for (int side : new int[] {-1, 1}) {
            var arm = body.addOrReplaceChild(
                    side < 0 ? "arm_r" : "arm_l",
                    CubeListBuilder.create(),
                    PartPose.offsetAndRotation(side * 19, -38, 0, 0, 0, side * -.08f));
            float x = side < 0 ? -9 : 0;
            piece(arm, "pauldron", RED, x - 1, -4, -6, 11, 8, 12);
            piece(arm, "upper", YELLOW, x + 1, 4, -4, 8, 12, 8);
            piece(arm, "elbow", WHITE, x + .5f, 16, -4.5f, 9, 4, 9);
            piece(arm, "fore", ORANGE, x + 1, 20, -4, 8, 10, 8);
            piece(arm, "fist", BROWN, x - 1, 30, -6, 12, 10, 12);
            piece(arm, "knuckle", GOLD, x - 1.4f, 32, -6.4f, 12.8f, 1.5f, 1);
            piece(arm, "vein", GOLD, x + (side < 0 ? 9.4f : -.4f), 6, -1, 1, 8, 1.2f);
        }
        // Loose slabs that orbit the shoulders.
        var slabs = pivot(body, "slabs", 0, -48, 0);
        piece(slabs, "slab_a", RED, 22, -2, -3, 6, 3, 6);
        piece(slabs, "slab_b", YELLOW, -28, 2, -2, 6, 3, 5);
        piece(slabs, "slab_c", WHITE, -3, -4, 20, 5, 3, 6);
        piece(slabs, "slab_d", ORANGE, -2, 0, -26, 5, 3, 5);
        for (int side : new int[] {-1, 1}) {
            var leg = pivot(figure, side < 0 ? "leg_r" : "leg_l", side * 7, -30, 0);
            piece(leg, "thigh", RED, -5.5f, 0, -5.5f, 11, 12, 11);
            piece(leg, "knee", WHITE, -6, 12, -6, 12, 4, 12);
            piece(leg, "shin", ORANGE, -5, 16, -5, 10, 10, 10);
            piece(leg, "foot", BROWN, -6.5f, 26, -8, 13, 4, 15);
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
    public void setupAnim(BossRenderState state) {
        super.setupAnim(state);
        float time = state.ageInTicks;
        float gait = state.walkAnimationPos * .4f, stride = Math.min(1f, state.walkAnimationSpeed);
        float step = (float) Math.sin(gait);
        legL.xRot = step * stride * .5f;
        legR.xRot = -step * stride * .5f;
        armL.xRot = -step * stride * .35f;
        armR.xRot = step * stride * .35f;
        body.yRot = step * stride * .06f;
        body.y += (float) Math.abs(Math.cos(gait)) * stride * 1.2f;
        head.yRot = state.yRot * ((float) Math.PI / 180f) * .5f;
        head.xRot = state.xRot * ((float) Math.PI / 180f) * .5f;
        slabs.yRot = time * .05f;
        slabs.y += (float) Math.sin(time * .1f) * 1.5f;
        // A strike: the right fist draws back past the hip as the body winds, then drives a straight punch forward
        // with the whole torso turning behind it, the left fist pulled back to guard.
        if (state.strike > 0) {
            armR.xRot += state.arc(.6f, -1.8f);
            armL.xRot += state.arc(-.5f, .5f);
            body.yRot += state.arc(.45f, -.4f);
            head.yRot += state.arc(-.2f, .2f);
        }
    }
}
