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
 * The Temple Mammoth: a 50-block ancient stone-and-ivory mammoth carrying a ruined golden sandstone temple and blazing
 * braziers across its back. Built in blocks times {@link #K} and scaled 4x by TempleMammothRenderer. Tiles: wool stone,
 * dark hide, ivory, sandstone, carved sandstone, gold trim, cloth rug, terracotta, brazier fire, eye, dark stone, rune.
 */
public final class TempleMammothModel extends EntityModel<BossRenderState> {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(Identifier.fromNamespaceAndPath("lightborn", "temple_mammoth"), "main");

    static final float K = 4;
    static final int TILE_W = 512, TILE_H = 256;
    private static final int WOOL = 0, HIDE = 1, IVORY = 2, SANDSTONE = 3, CARVED = 4, GOLD = 5;
    private static final int RUG = 6, TERRA = 7, FIRE = 8, EYE = 9, DARK = 10, RUNE = 11;
    private final ModelPart body, head, trunk1, trunk2, trunk3, earL, earR, tail;
    private final ModelPart[] legs = new ModelPart[4];

    public TempleMammothModel(ModelPart root) {
        super(root);
        body = root.getChild("figure").getChild("body");
        head = body.getChild("head");
        trunk1 = head.getChild("trunk_1");
        trunk2 = trunk1.getChild("trunk_2");
        trunk3 = trunk2.getChild("trunk_3");
        earL = head.getChild("ear_l");
        earR = head.getChild("ear_r");
        tail = body.getChild("tail");
        for (int i = 0; i < 4; i++) legs[i] = body.getChild("leg_" + i);
    }

    public static LayerDefinition layer() {
        var mesh = new MeshDefinition();
        var figure = pivot(mesh.getRoot(), "figure", 0, 6, 0);
        var body = pivot(figure, "body", 0, -14, 0);
        torso(body);
        head(body);
        for (int i = 0; i < 4; i++) leg(body, i);
        temple(pivot(body, "temple", 0, -10, -1));
        return LayerDefinition.create(mesh, TILE_W * 4, TILE_H * 3);
    }

    private static void torso(PartDefinition body) {
        box(body, "chest", WOOL, -9, -10, -14, 18, 15, 16);
        box(body, "rump", WOOL, -8.2f, -9, 2, 16.4f, 13.5f, 12);
        box(body, "belly", HIDE, -7.2f, 4, -12, 14.4f, 2, 24);
        box(body, "shoulder_hump", WOOL, -7.5f, -11.5f, -13, 15, 2.5f, 11);
        // Crimson and gold ceremonial blanket draped over both flanks.
        box(body, "rug_top", RUG, -9.3f, -10.3f, -11, 18.6f, 1.2f, 20);
        box(body, "rug_l", RUG, -9.5f, -9.2f, -10, .6f, 10, 18);
        box(body, "rug_r", RUG, 8.9f, -9.2f, -10, .6f, 10, 18);
        box(body, "rug_trim_l", GOLD, -9.6f, .4f, -10, .7f, 1.1f, 18);
        box(body, "rug_trim_r", GOLD, 8.9f, .4f, -10, .7f, 1.1f, 18);
        // Bushy stone-wool tail.
        var tail = pivot(body, "tail", 0, -4, 14);
        box(tail, "shaft", HIDE, -.9f, 0, -.9f, 1.8f, 9, 1.8f);
        box(tail, "tuft", WOOL, -1.6f, 8.5f, -1.6f, 3.2f, 4, 3.2f);
    }

    private static void head(PartDefinition body) {
        var head = pivot(body, "head", 0, -7, -14);
        box(head, "skull", WOOL, -6.5f, -6, -10, 13, 13, 10.5f);
        box(head, "crown", WOOL, -5.2f, -8.5f, -9, 10.4f, 3, 8.5f);
        box(head, "diadem", GOLD, -5.6f, -6.8f, -10.3f, 11.2f, 1.8f, 1.2f);
        box(head, "brow_gem", FIRE, -1.1f, -6.6f, -10.6f, 2.2f, 1.6f, .6f);
        for (int side : new int[] {-1, 1}) {
            String tag = side < 0 ? "l" : "r";
            box(head, "eye_" + tag, EYE, side < 0 ? -6.75f : 6.35f, -2.5f, -7.8f, .4f, 2.0f, 2.4f);
            // Wide sculpted ears with gold ear-rings.
            var ear = head.addOrReplaceChild(
                    "ear_" + tag,
                    CubeListBuilder.create(),
                    PartPose.offsetAndRotation(side * 6.4f * K, -3 * K, -3.5f * K, 0, -side * .35f, 0));
            box(ear, "flap", HIDE, side > 0 ? 0 : -7.5f, -3.5f, -.8f, 7.5f, 10, 1.6f);
            box(ear, "rim", GOLD, side > 0 ? 6.5f : -7.8f, -2.5f, -1.0f, 1.3f, 8, 2.0f);
            // Colossal sweeping curved ivory tusks (3 angled segments extending 18 blocks ahead!).
            var t1 = head.addOrReplaceChild(
                    "tusk_" + tag,
                    CubeListBuilder.create(),
                    PartPose.offsetAndRotation(side * 4.5f * K, 3.2f * K, -8.5f * K, .35f, side * .26f, 0));
            box(t1, "base", IVORY, -1.5f, -1.5f, -8, 3.0f, 3.0f, 8);
            box(t1, "band1", GOLD, -1.75f, -1.75f, -6.5f, 3.5f, 3.5f, 1.4f);
            var t2 = t1.addOrReplaceChild(
                    "mid",
                    CubeListBuilder.create(),
                    PartPose.offsetAndRotation(0, 0, -7.8f * K, -.48f, -side * .12f, 0));
            box(t2, "seg", IVORY, -1.25f, -1.25f, -7.5f, 2.5f, 2.5f, 7.5f);
            box(t2, "band2", GOLD, -1.45f, -1.45f, -5.5f, 2.9f, 2.9f, 1.2f);
            var t3 = t2.addOrReplaceChild(
                    "tip",
                    CubeListBuilder.create(),
                    PartPose.offsetAndRotation(0, 0, -7.2f * K, -.52f, -side * .1f, 0));
            box(t3, "point", IVORY, -.85f, -.85f, -6.5f, 1.7f, 1.7f, 6.5f);
        }
        // Articulated 3-segment mammoth trunk.
        var tr1 = pivot(head, "trunk_1", 0, 2.2f, -10.2f);
        box(tr1, "seg1", WOOL, -2.3f, 0, -2.2f, 4.6f, 7.5f, 4.4f);
        var tr2 = pivot(tr1, "trunk_2", 0, 7.2f, 0);
        box(tr2, "seg2", HIDE, -1.8f, 0, -1.8f, 3.6f, 6.5f, 3.6f);
        box(tr2, "ring", GOLD, -2.0f, 3.0f, -2.0f, 4.0f, 1.1f, 4.0f);
        var tr3 = pivot(tr2, "trunk_3", 0, 6.2f, 0);
        box(tr3, "seg3", HIDE, -1.3f, 0, -1.4f, 2.6f, 5.2f, 2.8f);
    }

    private static void leg(PartDefinition body, int i) {
        float sx = (i % 2 == 0 ? -1 : 1) * 7.8f;
        float sz = i < 2 ? -9.5f : 9.5f;
        var leg = pivot(body, "leg_" + i, sx, 2, sz);
        box(leg, "thigh", WOOL, -2.8f, 0, -2.8f, 5.6f, 7, 5.6f);
        box(leg, "shin", HIDE, -2.5f, 6.5f, -2.5f, 5.0f, 5.5f, 5.0f);
        box(leg, "anklet", GOLD, -2.8f, 9.2f, -2.8f, 5.6f, 1.4f, 5.6f);
        box(leg, "foot", DARK, -2.7f, 11.2f, -2.9f, 5.4f, .8f, 5.8f);
        for (float tx : new float[] {-1.6f, 0, 1.6f})
            box(leg, "toe_" + (int) (tx + 2), IVORY, tx - .5f, 10.6f, -3.2f, 1.0f, 1.4f, .6f);
    }

    /** Ruined golden sandstone desert temple with blazing corner braziers and a central sun-obelisk. */
    private static void temple(PartDefinition temple) {
        box(temple, "plinth_1", SANDSTONE, -7.2f, -2, -10, 14.4f, 2.2f, 20);
        box(temple, "plinth_2", CARVED, -6.2f, -3.5f, -9, 12.4f, 1.7f, 18);
        box(temple, "plinth_gold", GOLD, -6.4f, -3.8f, -9.2f, 12.8f, .5f, 18.4f);
        // Eight sandstone temple pillars (one rear corner crumbled for ancient character).
        float[][] cols = {
            {-5.2f, -7.5f, 9.5f}, {5.2f, -7.5f, 9.5f},
            {-5.2f, -2.5f, 9.5f}, {5.2f, -2.5f, 9.5f},
            {-5.2f, 2.5f, 9.5f}, {5.2f, 2.5f, 9.5f},
            {-5.2f, 7.5f, 5.0f}, {5.2f, 7.5f, 9.5f}
        };
        for (int i = 0; i < cols.length; i++) {
            float cx = cols[i][0], cz = cols[i][1], ch = cols[i][2];
            box(temple, "col_" + i, SANDSTONE, cx - .85f, -3.5f - ch, cz - .85f, 1.7f, ch, 1.7f);
            if (ch > 8) box(temple, "cap_" + i, GOLD, cx - 1.1f, -3.5f - ch - .8f, cz - 1.1f, 2.2f, .9f, 2.2f);
        }
        // Temple cornice, terracotta frieze and stepped roof.
        box(temple, "frieze_f", CARVED, -6.2f, -15.2f, -8.5f, 12.4f, 1.8f, 2.0f);
        box(temple, "frieze_b", CARVED, -2.2f, -15.2f, 6.5f, 8.4f, 1.8f, 2.0f);
        box(temple, "frieze_l", CARVED, -6.2f, -15.2f, -6.5f, 2.0f, 1.8f, 11.0f);
        box(temple, "frieze_r", CARVED, 4.2f, -15.2f, -6.5f, 2.0f, 1.8f, 13.0f);
        box(temple, "roof_1", TERRA, -5.6f, -16.8f, -7.6f, 11.2f, 1.7f, 15.2f);
        box(temple, "roof_2", SANDSTONE, -4.4f, -18.2f, -6.0f, 8.8f, 1.5f, 12.0f);
        // Central Golden Sun-Obelisk rising to 50+ blocks.
        box(temple, "ob_base", CARVED, -2.8f, -21.2f, -2.8f, 5.6f, 3.2f, 5.6f);
        box(temple, "ob_mid", SANDSTONE, -2.0f, -25.4f, -2.0f, 4.0f, 4.4f, 4.0f);
        box(temple, "ob_rune", RUNE, -2.15f, -24.5f, -2.15f, 4.3f, 2.6f, 4.3f);
        box(temple, "ob_cap", GOLD, -1.4f, -27.6f, -1.4f, 2.8f, 2.4f, 2.8f);
        box(temple, "ob_sun", FIRE, -1.1f, -30.2f, -1.1f, 2.2f, 2.2f, 2.2f);
        // Four blazing fire-braziers at the corners of the temple deck.
        float[][] braziers = {{-6.2f, -8.8f}, {6.2f, -8.8f}, {-6.2f, 8.8f}, {6.2f, 8.8f}};
        for (int i = 0; i < braziers.length; i++) {
            float bx = braziers[i][0], bz = braziers[i][1];
            box(temple, "bowl_" + i, DARK, bx - 1.2f, -5.4f, bz - 1.2f, 2.4f, 2.0f, 2.4f);
            box(temple, "flame_" + i, FIRE, bx - .9f, -7.8f, bz - .9f, 1.8f, 2.6f, 1.8f);
        }
    }

    private static PartDefinition pivot(PartDefinition parent, String name, float x, float y, float z) {
        return parent.addOrReplaceChild(name, CubeListBuilder.create(), PartPose.offset(x * K, y * K, z * K));
    }

    private static void box(
            PartDefinition parent, String name, int tile, float x, float y, float z, float w, float h, float d) {
        parent.addOrReplaceChild(
                name,
                CubeListBuilder.create()
                        .texOffs((tile % 4) * TILE_W, (tile / 4) * TILE_H)
                        .addBox(x * K, y * K, z * K, w * K, h * K, d * K),
                PartPose.ZERO);
    }

    @Override
    public void setupAnim(BossRenderState state) {
        super.setupAnim(state);
        float time = state.ageInTicks;
        float stride = Math.min(1f, state.walkAnimationSpeed);
        float phase = state.walkAnimationPos * .28f;
        // Heavy four-legged mammoth lumber: diagonal pairs step together.
        for (int i = 0; i < 4; i++) {
            float offset = (i == 0 || i == 3) ? 0f : (float) Math.PI;
            legs[i].xRot = (float) Math.sin(phase + offset) * .28f * stride;
        }
        // Keep the back and temple perfectly level so a built living fortress never tilts.
        body.zRot = 0f;
        // Swaying trunk, gentle ear flaps, swishing tail.
        trunk1.xRot = -.15f + (float) Math.sin(time * .05f) * .12f;
        trunk2.xRot = -.18f + (float) Math.sin(time * .05f - .8f) * .14f;
        trunk3.xRot = -.22f + (float) Math.sin(time * .05f - 1.5f) * .16f;
        earL.yRot += (float) Math.sin(time * .04f) * .12f;
        earR.yRot -= (float) Math.sin(time * .04f) * .12f;
        tail.zRot = (float) Math.sin(time * .08f) * .15f;
        // Strike animation: head lowers then sweeps tusks violently upward & sideways while trunk raises to trumpet!
        if (state.strike > 0) {
            head.xRot += state.arc(.28f, -.32f);
            head.yRot += state.arc(-.35f, .42f);
            trunk1.xRot += state.arc(-.6f, -.25f);
            trunk2.xRot += state.arc(-.5f, -.2f);
        }
    }
}
