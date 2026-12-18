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
 * The Stained Seraph: a 6.5-block levitating gothic alabaster statue-seraph with six broad jewel stained-glass fan
 * wings (ruby, sapphire, emerald, amber), a gilded halo behind a hooded cowl with a blinding white-gold slit face,
 * and a cathedral spear held across her outstretched arms. Pure geometric tracery — zero runes.
 * Atlas: 1280 by 256, eight 320 by 128 tiles from tools/make_stained_seraph_art.py.
 */
public final class StainedSeraphModel extends EntityModel<BossRenderState> {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(Identifier.fromNamespaceAndPath("lightborn", "stained_seraph"), "main");

    private static final int MARBLE = 0, LEAD = 1, GOLD = 2, RUBY = 3, SAPPHIRE = 4, EMERALD = 5, AMBER = 6, SLIT = 7;
    private final ModelPart fig, body, head, halo, armL, armR;
    private final ModelPart[] wings = new ModelPart[6];

    public StainedSeraphModel(ModelPart root) {
        super(root);
        fig = root.getChild("fig");
        body = fig.getChild("body");
        head = body.getChild("head");
        halo = body.getChild("halo");
        armL = body.getChild("arm_l");
        armR = body.getChild("arm_r");
        for (int i = 0; i < 6; i++) wings[i] = body.getChild("wing_" + i);
    }

    public static LayerDefinition layer() {
        var mesh = new MeshDefinition();
        var fig = pivot(mesh.getRoot(), "fig", 0, 24, 0);
        var body = pivot(fig, "body", 0, -48, 0);
        // Hovering tapered alabaster marble robe (no legs)
        piece(body, "hem_low", MARBLE, -5, 22, -4, 10, 14, 8);
        piece(body, "skirt", MARBLE, -9, 0, -6, 18, 22, 12);
        piece(body, "sash", GOLD, -3, 0, -6.6f, 6, 32, 1.5f);
        piece(body, "torso", MARBLE, -10, -34, -6, 20, 34, 12);
        piece(body, "chest_ruby", RUBY, -4, -26, -6.8f, 8, 8, 1.5f);
        piece(body, "chest_frame", LEAD, -5.5f, -27.5f, -6.5f, 11, 11, 1);
        piece(body, "mantle", LEAD, -12, -36, -7, 24, 5, 14);
        // Hooded marble cowl with blinding vertical white-gold face slit
        var head = pivot(body, "head", 0, -37, 0);
        piece(head, "cowl", MARBLE, -8, -18, -8, 16, 18, 16);
        piece(head, "face_dark", LEAD, -5.5f, -15, -8.3f, 11, 13, 1);
        piece(head, "slit", SLIT, -1.2f, -14, -8.8f, 2.4f, 11, 1);
        piece(head, "crown", GOLD, -9, -20, -9, 18, 3, 18);
        // Rotating gilded gothic halo behind the head (pure concentric bars, zero runes)
        var halo = pivot(body, "halo", 0, -45, 7);
        piece(halo, "h_top", GOLD, -14, -16, -1, 28, 3, 2);
        piece(halo, "h_bot", GOLD, -14, 13, -1, 28, 3, 2);
        piece(halo, "h_l", GOLD, -16, -14, -1, 3, 28, 2);
        piece(halo, "h_r", GOLD, 13, -14, -1, 3, 28, 2);
        piece(halo, "h_in", AMBER, -10, -10, -.5f, 20, 20, 1);
        // Six broad stained-glass cathedral fan wings (left/right × upper/mid/lower)
        int[] glass = {RUBY, RUBY, SAPPHIRE, SAPPHIRE, EMERALD, EMERALD};
        float[] ys = {-32, -32, -20, -20, -8, -8};
        float[] tilts = {-.48f, -.48f, -.08f, -.08f, .34f, .34f};
        float[] lengths = {40, 40, 34, 34, 28, 28};
        for (int i = 0; i < 6; i++) {
            int s = i % 2 == 0 ? -1 : 1;
            var w = body.addOrReplaceChild(
                    "wing_" + i,
                    CubeListBuilder.create(),
                    PartPose.offsetAndRotation(s * 9, ys[i], 6 + (i / 2) * 1.5f, 0, s * -.22f, s * tilts[i]));
            float len = lengths[i];
            float x0 = s < 0 ? -len : 0;
            piece(w, "frame_top", LEAD, x0, -7, -1, len, 2, 2);
            piece(w, "frame_bot", LEAD, x0, 7, -1, len, 2, 2);
            piece(w, "pane", glass[i], x0 + (s < 0 ? 2 : 0), -5, -.5f, len - 2, 12, 1);
            piece(w, "tip", AMBER, s < 0 ? -len - 4 : len, -4, -.8f, 4, 8, 1.6f);
        }
        // Outstretched arms + cathedral halberd/spear in right hand
        var armL = body.addOrReplaceChild(
                "arm_l", CubeListBuilder.create(), PartPose.offsetAndRotation(11, -30, 0, -.25f, 0, -.25f));
        piece(armL, "sleeve_l", MARBLE, -3, 0, -3, 6, 24, 6);
        piece(armL, "cuff_l", GOLD, -3.5f, 20, -3.5f, 7, 4, 7);
        var armR = body.addOrReplaceChild(
                "arm_r", CubeListBuilder.create(), PartPose.offsetAndRotation(-11, -30, 0, -.55f, 0, .2f));
        piece(armR, "sleeve_r", MARBLE, -3, 0, -3, 6, 24, 6);
        piece(armR, "cuff_r", GOLD, -3.5f, 20, -3.5f, 7, 4, 7);
        var spear = armR.addOrReplaceChild(
                "spear", CubeListBuilder.create(), PartPose.offsetAndRotation(0, 22, -2, 1.35f, 0, 0));
        piece(spear, "shaft", GOLD, -1.2f, -44, -1.2f, 2.4f, 68, 2.4f);
        piece(spear, "guard", LEAD, -5, -36, -1.5f, 10, 3, 3);
        piece(spear, "head", SAPPHIRE, -3.5f, -58, -1, 7, 22, 2);
        piece(spear, "edge", SLIT, -1.5f, -64, -.8f, 3, 8, 1.6f);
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
        // Graceful hover bob
        body.y = -48f + (float) Math.sin(t * .08f) * 3.5f;
        head.yRot = state.yRot * ((float) Math.PI / 180f) * .6f;
        halo.zRot = t * .025f;
        // Staggered angelic breathing wave across all 6 stained-glass wings
        for (int i = 0; i < 6; i++) {
            int s = i % 2 == 0 ? -1 : 1;
            int row = i / 2;
            wings[i].yRot = s * (-.22f + (float) Math.sin(t * .09f - row * .7f) * .18f);
        }
        armL.xRot = -.25f + (float) Math.sin(t * .07f) * .08f;
        armR.xRot = -.55f + (float) Math.cos(t * .07f) * .08f;
        if (state.strike > 0) {
            armR.xRot += state.arc(-1.8f, .95f);
            armL.xRot += state.arc(-.7f, .2f);
            for (int i = 0; i < 6; i++) {
                int s = i % 2 == 0 ? -1 : 1;
                wings[i].yRot += s * state.arc(.38f, -.35f);
            }
        }
    }
}
