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
 * The Lightkeeper (2026-12-12): a lighthouse that walked out of the sea, seven blocks tall. A tapering tower of white
 * stone banded red, crusted with barnacles and weed at the base, a brass gallery with an iron rail, and a lantern room
 * whose full-bright lens turns inside pale glowing panes under a brass dome. Two stone arms hang from the gallery and
 * two stumpy pillar legs carry it. The lens turns all the time. Atlas: 1280 by 256, eight 320 by 128 tiles from
 * tools/make_lightkeeper_art.py.
 */
public final class LightkeeperModel extends EntityModel<BossRenderState> {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(Identifier.fromNamespaceAndPath("lightborn", "lightkeeper"), "main");

    private static final int STONE = 0, STRIPE = 1, BRASS = 2, LENS = 3, PANE = 4, BARNACLE = 5, IRON = 6, WEED = 7;
    private final ModelPart tower, lens, armL, armR, legL, legR;

    public LightkeeperModel(ModelPart root) {
        super(root);
        var figure = root.getChild("figure");
        tower = figure.getChild("tower");
        lens = tower.getChild("lantern").getChild("lens");
        armL = tower.getChild("arm_l");
        armR = tower.getChild("arm_r");
        legL = figure.getChild("leg_l");
        legR = figure.getChild("leg_r");
    }

    public static LayerDefinition layer() {
        var mesh = new MeshDefinition();
        var figure = pivot(mesh.getRoot(), "figure", 0, 24, 0);
        var tower = pivot(figure, "tower", 0, -18, 0);
        // A tapering tower in white stone and red bands, weed and barnacles at its foot.
        piece(tower, "base", STONE, -13, -16, -13, 26, 16, 26);
        piece(tower, "weed", WEED, -13.5f, -6, -13.5f, 27, 6, 27);
        piece(tower, "band_a", STRIPE, -12, -30, -12, 24, 14, 24);
        piece(tower, "mid", STONE, -11, -44, -11, 22, 14, 22);
        piece(tower, "band_b", STRIPE, -10, -58, -10, 20, 14, 20);
        piece(tower, "top", STONE, -9, -70, -9, 18, 12, 18);
        piece(tower, "door", BRASS, -3, -12, -13.5f, 6, 10, 1);
        piece(tower, "window_a", PANE, -2, -40, -11.5f, 4, 5, 1);
        piece(tower, "window_b", PANE, -2, -64, -9.5f, 4, 5, 1);
        piece(tower, "barnacle_a", BARNACLE, 9, -14, -14, 5, 5, 4);
        piece(tower, "barnacle_b", BARNACLE, -14, -22, 3, 4, 6, 6);
        piece(tower, "barnacle_c", BARNACLE, -6, -10, 12, 7, 4, 3);
        // The gallery: a brass deck with an iron rail all round.
        piece(tower, "gallery", BRASS, -14, -73, -14, 28, 3, 28);
        for (int k = 0; k < 4; k++) {
            float x = k % 2 == 0 ? -14 : 13, z = k < 2 ? -14 : 13;
            piece(tower, "post" + k, IRON, x, -80, z, 1, 7, 1);
        }
        piece(tower, "rail_n", IRON, -14, -80, -14, 28, 1, 1);
        piece(tower, "rail_s", IRON, -14, -80, 13, 28, 1, 1);
        piece(tower, "rail_w", IRON, -14, -80, -14, 1, 1, 28);
        piece(tower, "rail_e", IRON, 13, -80, -14, 1, 1, 28);
        var lantern = pivot(tower, "lantern", 0, -73, 0);
        for (int k = 0; k < 4; k++) {
            float x = k % 2 == 0 ? -8 : 7, z = k < 2 ? -8 : 7;
            piece(lantern, "mullion" + k, BRASS, x, -16, z, 1, 16, 1);
        }
        piece(lantern, "glass", PANE, -7.5f, -16, -7.5f, 15, 16, 15);
        piece(lantern, "dome", BRASS, -9, -20, -9, 18, 4, 18);
        piece(lantern, "cap", BRASS, -5, -24, -5, 10, 4, 10);
        piece(lantern, "vane", IRON, -.5f, -30, -.5f, 1, 6, 1);
        var lens = pivot(lantern, "lens", 0, -8, 0);
        piece(lens, "core", LENS, -5, -5, -5, 10, 10, 10);
        piece(lens, "beam_a", LENS, -2, -2, -12, 4, 4, 7);
        piece(lens, "beam_b", LENS, -2, -2, 5, 4, 4, 7);
        // Stone arms from beneath the gallery.
        for (int side : new int[] {-1, 1}) {
            var arm = tower.addOrReplaceChild(
                    side < 0 ? "arm_r" : "arm_l",
                    CubeListBuilder.create(),
                    PartPose.offsetAndRotation(side * 12, -66, 0, 0, 0, side * -.2f));
            float x = side < 0 ? -6 : 0;
            piece(arm, "upper", STONE, x, 0, -3.5f, 6, 24, 7);
            piece(arm, "band", STRIPE, x - .3f, 10, -3.8f, 6.6f, 5, 7.6f);
            piece(arm, "fist", BARNACLE, x - 1, 24, -4.5f, 8, 9, 9);
        }
        for (int side : new int[] {-1, 1}) {
            var leg = pivot(figure, side < 0 ? "leg_r" : "leg_l", side * 7, -18, 0);
            piece(leg, "pillar", STONE, -5, 0, -5, 10, 18, 10);
            piece(leg, "foot", WEED, -6, 15, -7, 12, 3, 13);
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
        float gait = state.walkAnimationPos * .45f, stride = Math.min(1f, state.walkAnimationSpeed);
        float step = (float) Math.sin(gait);
        // A heavy rocking stomp: each pillar lifts and the whole tower leans over it.
        legL.xRot = step * stride * .4f;
        legR.xRot = -step * stride * .4f;
        tower.zRot = step * stride * .05f;
        tower.y += (float) Math.abs(Math.cos(gait)) * stride * 1.5f;
        armL.xRot = -step * stride * .3f;
        armR.xRot = step * stride * .3f;
        // The lens turns, sweeping its twin beams round.
        lens.yRot = time * .08f;
        // A strike: both stone arms heave up over the gallery and hammer down together in front of the tower.
        if (state.strike > 0) {
            armL.xRot += state.arc(-2.6f, -.2f);
            armR.xRot += state.arc(-2.6f, -.2f);
            armL.zRot += state.arc(.25f, -.1f);
            armR.zRot += state.arc(-.25f, .1f);
            tower.xRot += state.arc(-.08f, .14f);
        }
    }
}
