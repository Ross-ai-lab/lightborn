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
 * The Canopy Serpent: a feathered serpent of the jungle, reared five blocks up over its own body. Rebuilt 2026-12-13
 * (owner: it "spins and jitters", the model "looks bad", and it slid about in a sitting coil): its first body was
 * three square coil rings that turned on the spot and glided across the ground. Now a thick curve rises from the ground
 * into a neck of six segments in an S, up to a broad head with a full-bright venom-green eye stripe, fangs and a fanned
 * crest of scarlet, gold and blue feathers; behind it a body of nine tapering segments lies along the ground to a gold
 * feather tip, with a scarlet and blue feather fin on every other segment. Every segment carries a second, narrower box
 * turned 45 degrees, so it reads round rather than square. Moving, a wave runs down the body with the ground it covers,
 * so it slithers rather than slides; at rest the wave slows to breathing. The neck sways like a cobra's and the crest
 * flares. Atlas: 1280 by 256, eight 320 by 128 tiles from tools/make_canopy_serpent_art.py.
 */
public final class CanopySerpentModel extends EntityModel<BossRenderState> {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(Identifier.fromNamespaceAndPath("lightborn", "canopy_serpent"), "main");

    private static final int SCALE = 0, BELLY = 1, SCARLET = 2, VENOM = 3, GOLD = 4, BLUE = 5, FANG = 6, DARK = 7;
    private static final int NECK = 6, BODY = 9;
    private static final float[] NECK_CURVE = {-.22f, -.14f, 0, .18f, .26f, .2f};
    private static final float BODY_LENGTH = 12;
    private final ModelPart rise, head, crest;
    private final ModelPart[] neck = new ModelPart[NECK], body = new ModelPart[BODY];

    public CanopySerpentModel(ModelPart root) {
        super(root);
        var figure = root.getChild("figure");
        rise = figure.getChild("rise");
        ModelPart seg = rise.getChild("neck0");
        neck[0] = seg;
        for (int i = 1; i < NECK; i++) {
            seg = seg.getChild("neck" + i);
            neck[i] = seg;
        }
        head = seg.getChild("head");
        crest = head.getChild("crest");
        ModelPart b = figure.getChild("body0");
        body[0] = b;
        for (int i = 1; i < BODY; i++) {
            b = b.getChild("body" + i);
            body[i] = b;
        }
    }

    public static LayerDefinition layer() {
        var mesh = new MeshDefinition();
        var figure = pivot(mesh.getRoot(), "figure", 0, 24, 0);
        // The rise: where the body lifts off the ground into the neck.
        var rise = pivot(figure, "rise", 0, 0, 0);
        round(rise, "bulk", SCALE, false, -10, -14, -10, 20, 14, 20);
        piece(rise, "belly", BELLY, -8, -13, -10.5f, 16, 12, .6f);
        // The body lies along the ground behind it, tapering to a feathered tip.
        PartDefinition prev = figure;
        for (int i = 0; i < BODY; i++) {
            float w = 17.5f - i * 1.5f, h = w * .72f;
            var seg = prev.addOrReplaceChild(
                    "body" + i, CubeListBuilder.create(), PartPose.offset(0, 0, i == 0 ? 7 : BODY_LENGTH - .5f));
            round(seg, "segment", SCALE, true, -w / 2, -h, 0, w, h, BODY_LENGTH);
            if (i % 2 == 0 && i < BODY - 1)
                piece(seg, "fin", i % 4 == 0 ? SCARLET : BLUE, -1, -h - 3.5f, 2, 2, 3.5f, 6);
            prev = seg;
        }
        piece(prev, "tip", GOLD, -1.5f, -2.5f, BODY_LENGTH - 1, 3, 2.5f, 5);
        piece(prev, "tip_l", SCARLET, -3.5f, -2, BODY_LENGTH + 1, 2, 1, 5);
        piece(prev, "tip_r", BLUE, 1.5f, -2, BODY_LENGTH + 1, 2, 1, 5);
        // The neck rises from the rise in an S.
        PartDefinition up = rise;
        for (int i = 0; i < NECK; i++) {
            // Thick at the root, narrowing to the head, curved back then forward like a cobra's before it strikes.
            float w = 16 - i;
            var seg = up.addOrReplaceChild(
                    "neck" + i,
                    CubeListBuilder.create(),
                    PartPose.offsetAndRotation(0, i == 0 ? -13 : -10, 0, NECK_CURVE[i], 0, 0));
            round(seg, "segment", SCALE, false, -w / 2, -11, -w / 2, w, 11, w);
            piece(seg, "belly", BELLY, -w / 2 + 1, -11, -w / 2 - .5f, w - 2, 11, .6f);
            if (i == 1 || i == 3) {
                piece(seg, "ruff_l", i == 3 ? BLUE : SCARLET, -w / 2 - 4, -9, -1, 4, 6, 2);
                piece(seg, "ruff_r", i == 3 ? BLUE : SCARLET, w / 2, -9, -1, 4, 6, 2);
            }
            up = seg;
        }
        // A hood of feathers fans out either side of the top of the neck, blue under gold under scarlet.
        for (int side = -1; side <= 1; side += 2) {
            var hood = up.addOrReplaceChild(
                    side < 0 ? "hood_l" : "hood_r",
                    CubeListBuilder.create(),
                    PartPose.offsetAndRotation(side * 5, -6, 1, 0, side * -.25f, side * -.35f));
            int[] layers = {BLUE, GOLD, SCARLET};
            for (int k = 0; k < 3; k++)
                piece(
                        hood,
                        "fan" + k,
                        layers[k],
                        side < 0 ? -9 + k * 1.5f : 0,
                        -9 + k * 1.5f,
                        -k * .4f,
                        9 - k * 1.5f,
                        12 - k * 2.5f,
                        1);
        }
        var head = up.addOrReplaceChild(
                "head", CubeListBuilder.create(), PartPose.offsetAndRotation(0, -10, 0, .35f, 0, 0));
        piece(head, "skull", SCALE, -7, -6, -14, 14, 8, 16);
        piece(head, "snout", SCALE, -5, -4, -20, 10, 6, 6);
        piece(head, "jaw", BELLY, -5.5f, 2, -19, 11, 2, 14);
        piece(head, "stripe_l", VENOM, -7.4f, -4, -16, 1, 2, 9);
        piece(head, "stripe_r", VENOM, 6.4f, -4, -16, 1, 2, 9);
        piece(head, "eye_l", VENOM, -7.6f, -5, -12, 1.2f, 3, 3);
        piece(head, "eye_r", VENOM, 6.4f, -5, -12, 1.2f, 3, 3);
        piece(head, "fang_l", FANG, -4, 2, -19, 1.5f, 4, 1.5f);
        piece(head, "fang_r", FANG, 2.5f, 2, -19, 1.5f, 4, 1.5f);
        piece(head, "brow", DARK, -7.5f, -7, -14, 15, 1.5f, 6);
        var crest = head.addOrReplaceChild(
                "crest", CubeListBuilder.create(), PartPose.offsetAndRotation(0, -6, -2, -.5f, 0, 0));
        int[] colours = {SCARLET, GOLD, BLUE, GOLD, SCARLET};
        for (int k = 0; k < 5; k++) {
            float yaw = (k - 2) * .38f;
            var feather = crest.addOrReplaceChild(
                    "feather" + k, CubeListBuilder.create(), PartPose.offsetAndRotation(0, 0, 0, 0, 0, yaw));
            float len = 16 - Math.abs(k - 2) * 2.5f;
            piece(feather, "vane", colours[k], -1.5f, -len, -.5f, 3, len, 1);
            piece(feather, "tip", k == 2 ? VENOM : BLUE, -1, -len - 2, -.6f, 2, 2, 1.2f);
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

    /**
     * A box plus a narrower copy turned 45 degrees about its long axis through its centre, so the segment reads as
     * round: the long axis is z for a segment lying along the ground, y for an upright one.
     */
    private static void round(
            PartDefinition parent,
            String name,
            int tile,
            boolean lying,
            float x,
            float y,
            float z,
            float w,
            float h,
            float d) {
        piece(parent, name, tile, x, y, z, w, h, d);
        float a = w * .72f, b = (lying ? h : d) * .72f;
        var box = lying
                ? CubeListBuilder.create()
                        .texOffs((tile % 4) * 320, (tile / 4) * 128)
                        .addBox(-a / 2, -b / 2, -d / 2, a, b, d)
                : CubeListBuilder.create()
                        .texOffs((tile % 4) * 320, (tile / 4) * 128)
                        .addBox(-a / 2, -h / 2, -b / 2, a, h, b);
        float turn = (float) (Math.PI / 4);
        parent.addOrReplaceChild(
                name + "_round",
                box,
                PartPose.offsetAndRotation(x + w / 2, y + h / 2, z + d / 2, 0, lying ? 0 : turn, lying ? turn : 0));
    }

    @Override
    public void setupAnim(BossRenderState state) {
        super.setupAnim(state);
        float time = state.ageInTicks;
        float stride = Math.min(1f, state.walkAnimationSpeed);
        // Slither: a wave runs from the neck down the body to the tail, carried along by the ground it covers, so the
        // body swings side to side as it travels; at rest it slows to a breathing sway.
        float phase = state.walkAnimationPos * .9f + time * .035f;
        float amp = .14f + stride * .2f;
        for (int i = 0; i < BODY; i++) body[i].yRot = (float) Math.sin(phase - i * .75f) * amp * (i == 0 ? .5f : 1f);
        rise.yRot = (float) Math.sin(phase + .75f) * amp * .35f;
        // A cobra's sway: a slow wave runs up the neck, faster when it slithers. The look turns the neck and head.
        float look = state.yRot * ((float) Math.PI / 180f);
        float speed = .07f + stride * .1f;
        for (int i = 0; i < NECK; i++) {
            neck[i].zRot = (float) Math.sin(time * speed - i * .55f) * (.05f + stride * .04f);
            neck[i].yRot = (float) Math.cos(time * speed * .7f - i * .4f) * .04f + look * .06f;
        }
        head.yRot = look * .3f;
        head.xScale = head.yScale = head.zScale = 1.6f;
        // The crest rattles open and half-closes.
        crest.xRot = -.5f + (float) Math.sin(time * .09f) * .12f;
        // A strike: the neck coils back into an S, then whips forward and down, the head snapping in at the end.
        if (state.strike > 0) {
            for (int i = 0; i < NECK; i++)
                neck[i].xRot += state.arc(i < NECK / 2 ? -.12f : .16f, i < NECK / 2 ? .2f : .12f);
            head.xRot += state.arc(-.35f, .5f);
            crest.xRot += state.arc(-.4f, 0);
        }
    }
}
