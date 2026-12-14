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
 * The Elder World-Tree, Lightborn's physical Cosmic tier boss (~128 blocks tall, ~108 blocks wide across its canopy):
 * built at {@link #K} = 2 model pixels per world block and scaled 8x in ElderWorldTreeRenderer (2 / 16 * 8 = 1.0 block).
 * Six colossal gnarled root-legs carry a massive fluted oak trunk with a glowing golden hollow heart, mossy stone and
 * wood canopy bridges, two titanic bough-arms, and five towering layered leaf crowns lit by golden World-Blossoms and
 * hanging amber lantern-pods.
 */
public final class ElderWorldTreeModel extends EntityModel<BossRenderState> {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(Identifier.fromNamespaceAndPath("lightborn", "elder_world_tree"), "main");

    /** Model pixels per block (rendered at scale 8x -> 128 blocks tall). */
    static final float K = 2, SCALE = 8;

    static final int TILE_W = 512, TILE_H = 256;
    private static final int BARK = 0, DARK_BARK = 1, MOSS = 2, LEAF_DEEP = 3, LEAF_BRIGHT = 4, LEAF_GOLD = 5;
    private static final int BRIDGE = 6, STONE = 7, HEART = 8, SAP = 9, EYE = 10, BLOSSOM = 11;
    private final ModelPart body, armL, armR, canopy;
    private final ModelPart[] roots = new ModelPart[6];

    public ElderWorldTreeModel(ModelPart root) {
        super(root);
        body = root.getChild("figure").getChild("body");
        armL = body.getChild("arm_l");
        armR = body.getChild("arm_r");
        canopy = body.getChild("canopy");
        for (int i = 0; i < 6; i++) roots[i] = body.getChild("root_" + i);
    }

    public static LayerDefinition layer() {
        var mesh = new MeshDefinition();
        // Feet at y_px = 24 (= 12 * K).
        var figure = pivot(mesh.getRoot(), "figure", 0, 12, 0);
        // Body pivot at y = 20 blocks up from feet.
        var body = pivot(figure, "body", 0, -20, 0);
        trunk(body);
        for (int i = 0; i < 6; i++) rootLeg(body, i);
        for (int side : new int[] {-1, 1}) boughArm(body, side);
        bridges(body);
        canopy(pivot(body, "canopy", 0, -60, 0));
        return LayerDefinition.create(mesh, TILE_W * 4, TILE_H * 3);
    }

    /** Massive ancient oak trunk (y_world 14..82), glowing golden hollow heart, sap veins and carved face. */
    private static void trunk(PartDefinition body) {
        // Core fluted trunk (body y = 20, so local y +6..-62 = world y 14..82).
        box(body, "core_low", BARK, -12, -26, -12, 24, 32, 24);
        box(body, "core_mid", BARK, -10.5f, -52, -10.5f, 21, 28, 21);
        box(body, "core_top", DARK_BARK, -12, -64, -12, 24, 14, 24);
        // Heavy corner buttresses so the trunk reads organic and round.
        for (int sx : new int[] {-1, 1})
            for (int sz : new int[] {-1, 1}) {
                String tag = (sx < 0 ? "l" : "r") + (sz < 0 ? "f" : "b");
                box(body, "butt_" + tag, DARK_BARK, sx * 10 - 3.5f, -38, sz * 10 - 3.5f, 7, 42, 7);
                box(body, "moss_" + tag, MOSS, sx * 12.2f - 1.5f, -32, sz * 11 - 2, 3, 18, 4);
            }
        // Glowing golden hollow heart carved open in the front of the trunk (world y 24..44).
        box(body, "heart_cavity", DARK_BARK, -6.5f, -24, -13.2f, 13, 18, 2.5f);
        box(body, "heart_core", HEART, -5.0f, -22, -13.6f, 10, 14, 1.6f);
        // Ancient wooden rib bars framing the glowing heart.
        for (float ry : new float[] {-20, -15, -10})
            box(body, "rib_" + (int) -ry, DARK_BARK, -6.2f, ry, -14.2f, 12.4f, 1.4f, 1.2f);
        // Glowing golden sap-veins snaking up all four sides of the trunk.
        box(body, "sap_f1", SAP, -8.5f, -44, -12.3f, 1.2f, 34, .6f);
        box(body, "sap_f2", SAP, 7.3f, -48, -12.3f, 1.2f, 38, .6f);
        box(body, "sap_l", SAP, -12.3f, -50, -2, .6f, 44, 1.4f);
        box(body, "sap_r", SAP, 11.7f, -50, 1, .6f, 44, 1.4f);
        box(body, "sap_b", SAP, -1, -52, 11.7f, 1.6f, 44, .6f);
        // Colossal ancient bark face (world y 66..78, clear above the high overlook bridge!) with glowing amber eyes.
        box(body, "brow_l", MOSS, -8.5f, -57, -13.6f, 6.5f, 3.0f, 3.0f);
        box(body, "brow_r", MOSS, 2.0f, -57, -13.6f, 6.5f, 3.0f, 3.0f);
        box(body, "eye_l", EYE, -7.2f, -54, -12.8f, 4.2f, 3.6f, 1.4f);
        box(body, "eye_r", EYE, 3.0f, -54, -12.8f, 4.2f, 3.6f, 1.4f);
        box(body, "nose", DARK_BARK, -2.2f, -53, -14.2f, 4.4f, 8.0f, 3.4f);
        box(body, "beard_l", MOSS, -7.5f, -45, -13.2f, 4.5f, 6.5f, 2.0f);
        box(body, "beard_r", MOSS, 3.0f, -45, -13.2f, 4.5f, 6.5f, 2.0f);
    }

    /** Six colossal gnarled root-legs striding in two alternating tripods, leaving a 14-block vaulted arch beneath. */
    private static void rootLeg(PartDefinition body, int i) {
        float angle = (float) (i * Math.PI / 3.0 + Math.PI / 6.0);
        var root = body.addOrReplaceChild(
                "root_" + i,
                CubeListBuilder.create(),
                PartPose.offsetAndRotation(
                        (float) Math.cos(angle) * 11 * K, 2 * K, (float) Math.sin(angle) * 11 * K, 0, -angle, 0));
        box(root, "upper", BARK, 0, -4, -3.5f, 15, 8, 7);
        box(root, "moss_top", MOSS, 3, -5, -3.0f, 10, 1.5f, 6);
        box(root, "knee", DARK_BARK, 13, -2, -3.2f, 6, 14, 6.4f);
        box(root, "foot", DARK_BARK, 14, 11, -3.6f, 8, 7, 7.2f);
        box(root, "claw", BARK, 20, 14, -2.5f, 5, 4, 5);
    }

    /** Titanic sweeping bough-arms (42 blocks long) with leafy wrists and glowing amber blossoms. */
    private static void boughArm(PartDefinition body, int side) {
        var arm = body.addOrReplaceChild(
                side < 0 ? "arm_l" : "arm_r",
                CubeListBuilder.create(),
                PartPose.offsetAndRotation(side * 12 * K, -42 * K, -2 * K, .12f, 0, side * .25f));
        float sx = side > 0 ? 0 : -22;
        box(arm, "upper", BARK, sx, -4, -4.5f, 22, 8.5f, 9);
        box(arm, "moss", MOSS, sx + 2, -5.2f, -3.5f, 18, 2, 7);
        float fx = side > 0 ? 20 : -40;
        box(arm, "fore", DARK_BARK, fx, -3.5f, -4, 20, 7.5f, 8);
        box(arm, "fist", BARK, side > 0 ? 36 : -44, -5, -6, 8, 11, 12);
        box(arm, "leaf_cuff", LEAF_BRIGHT, side > 0 ? 28 : -38, -8, -7, 10, 8, 14);
        box(arm, "blossom", BLOSSOM, side > 0 ? 38 : -42, -6, -2, 4, 4, 4);
    }

    /** Ruined wooden & mossy-stone treehouse bridges and hanging amber lanterns wrapped round the trunk. */
    private static void bridges(PartDefinition body) {
        // Lower bridge ring wrapping all four sides of the trunk (world y 31.8..36.0 -> body local y -11.8..-16.0).
        box(body, "br_f", BRIDGE, -10, -14, -22, 20, 2.2f, 10);
        box(body, "br_b", BRIDGE, -10, -14, 12, 20, 2.2f, 10);
        box(body, "br_l", BRIDGE, -22, -16, -10, 10, 2.2f, 20);
        box(body, "br_r", BRIDGE, 12, -16, -10, 10, 2.2f, 20);
        // Four corner landings linking the lower bridges into one continuous walk-around treehouse deck.
        for (int sx : new int[] {-1, 1})
            for (int sz : new int[] {-1, 1}) {
                String tag = (sx < 0 ? "l" : "r") + (sz < 0 ? "f" : "b");
                box(body, "br_c_" + tag, BRIDGE, sx < 0 ? -20 : 12, -15, sz < 0 ? -20 : 12, 8, 2.2f, 8);
            }
        box(body, "pillar_fl", STONE, -9, -22, -21, 2.2f, 8, 2.2f);
        box(body, "pillar_fr", STONE, 6.8f, -22, -21, 2.2f, 8, 2.2f);
        box(body, "lan_fl", BLOSSOM, -8.8f, -24.5f, -20.8f, 1.8f, 2.4f, 1.8f);
        box(body, "lan_fr", BLOSSOM, 7.0f, -24.5f, -20.8f, 1.8f, 2.4f, 1.8f);
        // High overlook bridge deck (world y 60..63 -> body local y -40..-43).
        box(body, "hi_f", BRIDGE, -12, -43, -24, 24, 2.6f, 12);
        box(body, "hi_b", BRIDGE, -10, -43, 12, 20, 2.6f, 12);
        box(body, "hi_post_l", STONE, -11, -50, -23, 2.2f, 7, 2.2f);
        box(body, "hi_post_r", STONE, 8.8f, -50, -23, 2.2f, 7, 2.2f);
        box(body, "hi_lan_l", HEART, -10.8f, -52.5f, -22.8f, 2.0f, 2.6f, 2.0f);
        box(body, "hi_lan_r", HEART, 9.0f, -52.5f, -22.8f, 2.0f, 2.6f, 2.0f);
    }

    /** Colossal 108-block-wide multi-tiered canopy rising from y 80 to y 128, dotted with glowing World-Blossoms. */
    private static void canopy(PartDefinition canopy) {
        // Great spreading primary branches supporting the canopy.
        box(canopy, "bough_x", DARK_BARK, -42, -8, -5, 84, 9, 10);
        box(canopy, "bough_z", DARK_BARK, -5, -8, -42, 10, 9, 84);
        // Outer sweeping emerald leaf clouds (spanning ~104 blocks across!).
        box(canopy, "crown_w", LEAF_DEEP, -54, -22, -26, 36, 20, 52);
        box(canopy, "crown_e", LEAF_DEEP, 18, -22, -26, 36, 20, 52);
        box(canopy, "crown_n", LEAF_DEEP, -28, -22, -52, 56, 20, 34);
        box(canopy, "crown_s", LEAF_DEEP, -28, -22, 18, 56, 20, 34);
        // Middle bright-green & golden-lit foliage tiers (world y 96..116).
        box(canopy, "mid_main", LEAF_BRIGHT, -34, -36, -34, 68, 22, 68);
        box(canopy, "mid_gold_l", LEAF_GOLD, -40, -32, -16, 24, 16, 32);
        box(canopy, "mid_gold_r", LEAF_GOLD, 16, -32, -16, 24, 16, 32);
        // Towering upper crown peak reaching world y 128!
        box(canopy, "top_tier", LEAF_BRIGHT, -22, -46, -22, 44, 14, 44);
        box(canopy, "crest", LEAF_GOLD, -12, -50, -12, 24, 8, 24);
        // Hanging glowing golden World-Blossoms & lantern-pods all round the canopy rim.
        float[][] blossoms = {
            {-44, -4, -18}, {44, -4, -18}, {-44, -4, 18}, {44, -4, 18},
            {-18, -4, -44}, {18, -4, -44}, {-18, -4, 44}, {18, -4, 44},
            {-24, -38, -24}, {24, -38, -24}, {-24, -38, 24}, {24, -38, 24},
            {0, -52, 0}
        };
        for (int i = 0; i < blossoms.length; i++) {
            float[] b = blossoms[i];
            box(canopy, "blossom_" + i, BLOSSOM, b[0] - 2.2f, b[1] - 2.2f, b[2] - 2.2f, 4.4f, 4.8f, 4.4f);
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
        float phase = state.walkAnimationPos * .22f;
        // Six colossal root-legs step in two alternating tripods.
        for (int i = 0; i < 6; i++) {
            float cycle = phase + (i % 2) * (float) Math.PI;
            float lift = (float) Math.max(0, Math.sin(cycle)) * stride;
            roots[i].zRot = lift * .16f + (float) Math.sin(time * .025f + i) * .015f;
        }
        // Monumental slow sway in the towering canopy and arms.
        canopy.zRot = (float) Math.sin(time * .02f) * .022f;
        armL.xRot = .12f + (float) Math.sin(time * .03f) * .06f;
        armR.xRot = .12f - (float) Math.sin(time * .03f) * .06f;
        if (state.strike > 0) {
            armL.xRot += state.arc(-1.1f, .45f);
            armR.xRot += state.arc(-1.1f, .45f);
            body.xRot += state.arc(-.04f, .06f);
        }
    }
}
