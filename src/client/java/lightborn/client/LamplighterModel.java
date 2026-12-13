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
 * The Lamplighter (2026-12-12): a hunched spirit six blocks tall in a tattered moss-grey robe, with no face under its
 * deep hood but two full-bright eyes. Its long bone-thin left arm holds a crook from which swings a great iron lantern
 * with a full-bright soul flame; small lanterns hang on chains from its belt and a lit candle-crown rings the hood. It
 * glides, the robe hem swaying, and the lantern swings on its hook. Atlas: 1280 by 256, eight 320 by 128 tiles from
 * tools/make_lamplighter_art.py.
 */
public final class LamplighterModel extends EntityModel<BossRenderState> {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(Identifier.fromNamespaceAndPath("lightborn", "lamplighter"), "main");

    private static final int ROBE = 0, HEM = 1, IRON = 2, FLAME = 3, BONE = 4, HOOD = 5, EYE = 6, WAX = 7;
    private final ModelPart robe, hem, hood, armL, armR, lantern;
    private final ModelPart[] charms = new ModelPart[3];

    public LamplighterModel(ModelPart root) {
        super(root);
        var figure = root.getChild("figure");
        robe = figure.getChild("robe");
        hem = robe.getChild("hem");
        hood = robe.getChild("hood");
        armL = robe.getChild("arm_l");
        armR = robe.getChild("arm_r");
        lantern = armL.getChild("crook").getChild("lantern");
        for (int i = 0; i < 3; i++) charms[i] = robe.getChild("charm" + i);
    }

    public static LayerDefinition layer() {
        var mesh = new MeshDefinition();
        var figure = pivot(mesh.getRoot(), "figure", 0, 24, 0);
        var robe = figure.addOrReplaceChild(
                "robe", CubeListBuilder.create(), PartPose.offsetAndRotation(0, -40, 0, .12f, 0, 0));
        // A long tapering robe, wider at the hem, stooped forward.
        piece(robe, "chest", ROBE, -10, -40, -7, 20, 22, 14);
        piece(robe, "waist", ROBE, -11, -18, -8, 22, 18, 16);
        piece(robe, "shoulders", HOOD, -13, -42, -8, 26, 6, 16);
        piece(robe, "belt", IRON, -11.5f, -20, -8.5f, 23, 3, 17);
        var hem = pivot(robe, "hem", 0, 0, 0);
        piece(hem, "skirt", HEM, -13, 0, -10, 26, 34, 20);
        piece(hem, "tatter_a", HEM, -13, 34, -10, 6, 5, 20);
        piece(hem, "tatter_b", HEM, -4, 34, -10, 5, 3, 20);
        piece(hem, "tatter_c", HEM, 6, 34, -10, 7, 6, 20);
        // Three small lanterns on chains from the belt.
        for (int i = 0; i < 3; i++) {
            float x = -8 + i * 8;
            var charm = robe.addOrReplaceChild("charm" + i, CubeListBuilder.create(), PartPose.offset(x, -18, -9));
            piece(charm, "chain", IRON, -.5f, 0, -.5f, 1, 7, 1);
            piece(charm, "cage", IRON, -2, 7, -2, 4, 5, 4);
            piece(charm, "light", FLAME, -1.5f, 7.5f, -1.5f, 3, 4, 3);
        }
        // The hood: a deep cowl with darkness inside and two eyes, ringed by a crown of lit candles.
        var hood = robe.addOrReplaceChild(
                "hood", CubeListBuilder.create(), PartPose.offsetAndRotation(0, -42, -2, -.1f, 0, 0));
        piece(hood, "cowl", HOOD, -8, -17, -8, 16, 17, 16);
        piece(hood, "peak", HOOD, -5, -22, -3, 10, 6, 10);
        piece(hood, "brim", HOOD, -8.5f, -16, -10, 17, 3, 3);
        piece(hood, "void", IRON, -6, -13, -8.2f, 12, 12, 1);
        piece(hood, "eye_l", EYE, -4.5f, -9, -8.6f, 3, 2, 1);
        piece(hood, "eye_r", EYE, 1.5f, -9, -8.6f, 3, 2, 1);
        for (int k = 0; k < 5; k++) {
            double a = Math.PI * (.15 + k * .175);
            float x = (float) -Math.cos(a) * 8.5f, z = (float) Math.sin(a) * 6 - 2;
            piece(hood, "candle" + k, WAX, x - 1, -20 - (k % 2) * 2, z - 1, 2, 4 + (k % 2) * 2, 2);
            piece(hood, "wick" + k, FLAME, x - .75f, -23 - (k % 2) * 4, z - .75f, 1.5f, 2.5f, 1.5f);
        }
        // Long thin arms; the left holds the crook out in front, the right reaches down with long fingers.
        var armL = robe.addOrReplaceChild(
                "arm_l", CubeListBuilder.create(), PartPose.offsetAndRotation(12, -38, 0, -.35f, 0, -.55f));
        piece(armL, "sleeve", ROBE, -3.5f, -2, -3.5f, 7, 16, 7);
        piece(armL, "forearm", BONE, -1.5f, 14, -1.5f, 3, 14, 3);
        piece(armL, "hand", BONE, -2.5f, 27, -2.5f, 5, 4, 5);
        var crook = armL.addOrReplaceChild(
                "crook", CubeListBuilder.create(), PartPose.offsetAndRotation(0, 29, 0, .23f, 0, .55f));
        piece(crook, "staff", IRON, -1, -40, -1, 2, 64, 2);
        piece(crook, "hook_arm", IRON, -1, -42, -1, 13, 2, 2);
        piece(crook, "hook_drop", IRON, 11, -42, -1, 2, 6, 2);
        var lantern = pivot(crook, "lantern", 12, -36, 0);
        piece(lantern, "ring", IRON, -1.5f, 0, -1.5f, 3, 3, 3);
        piece(lantern, "roof", IRON, -6, 3, -6, 12, 3, 12);
        piece(lantern, "cap", IRON, -3.5f, 2, -3.5f, 7, 2, 7);
        piece(lantern, "flame", FLAME, -4.5f, 6, -4.5f, 9, 11, 9);
        for (int k = 0; k < 4; k++) {
            float x = k % 2 == 0 ? -6 : 4.5f, z = k < 2 ? -6 : 4.5f;
            piece(lantern, "bar" + k, IRON, x, 6, z, 1.5f, 11, 1.5f);
        }
        piece(lantern, "base", IRON, -6, 17, -6, 12, 2, 12);
        var armR = robe.addOrReplaceChild(
                "arm_r", CubeListBuilder.create(), PartPose.offsetAndRotation(-12, -38, 0, -.2f, 0, .2f));
        piece(armR, "sleeve", ROBE, -3.5f, -2, -3.5f, 7, 16, 7);
        piece(armR, "forearm", BONE, -1.5f, 14, -1.5f, 3, 16, 3);
        for (int f = 0; f < 3; f++) piece(armR, "finger" + f, BONE, -1.5f + f * 1.2f - .6f, 30, -1, 1, 7, 1);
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
        // It glides rather than walks: a slow hover, the hem trailing behind as it moves.
        robe.y += (float) Math.sin(time * .06f) * 1.2f;
        hem.xRot = stride * .18f + (float) Math.sin(time * .08f) * .04f;
        hem.zRot = (float) Math.sin(gait) * stride * .05f;
        hood.yRot = state.yRot * ((float) Math.PI / 180f) * .7f;
        hood.xRot = -.1f + state.xRot * ((float) Math.PI / 180f) * .4f;
        armL.xRot += (float) Math.sin(time * .05f) * .05f;
        armR.xRot += (float) Math.sin(gait) * stride * .2f + (float) Math.sin(time * .07f) * .05f;
        // The lantern hangs plumb from its hook and swings.
        lantern.xRot = (float) Math.sin(time * .09f + gait) * .18f;
        lantern.zRot = (float) Math.cos(time * .07f) * .12f;
        for (int i = 0; i < 3; i++) charms[i].xRot = -.12f + (float) Math.sin(time * .1f + i * 1.4f) * .2f;
        // A strike: the crook is raised high, then brought down and forward so the lantern swings through the blow;
        // the hood bows into it and the empty hand reaches out.
        if (state.strike > 0) {
            armR.xRot += state.arc(-2.3f, .5f);
            armR.zRot += state.arc(.2f, -.3f);
            lantern.xRot += state.arc(.9f, -1.1f);
            armL.xRot += state.arc(-.6f, -1.2f);
            hood.xRot += state.arc(-.2f, .35f);
        }
    }
}
