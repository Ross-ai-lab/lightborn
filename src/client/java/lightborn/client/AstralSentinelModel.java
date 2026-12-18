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
 * The Astral Sentinel: a 132-block alabaster-marble and sapphire star-temple giant built at K = 2 and scaled 8× by
 * AstralSentinelRenderer (1 unit = 1 world block). Hollow chest cradles a blazing star-core inside three
 * counter-spinning golden gyroscope rings beneath an 88-block wide Shoulder Colonnade Bridge (y 78.5).
 */
public final class AstralSentinelModel extends EntityModel<BossRenderState> {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(Identifier.fromNamespaceAndPath("lightborn", "astral_sentinel"), "main");

    static final float K = 2;
    static final int TILE_W = 512, TILE_H = 256;
    private static final int MARBLE = 0, SAPPHIRE = 1, BRONZE = 2, GOLD = 3, STAR_CORE = 4, AURORA = 5;
    private static final int NEBULA = 6, PRISM = 7, HALO = 8, EYE = 9, VOID = 10, WINDOW = 11;
    private final ModelPart legL, legR, body, armL, armR, gyroA, gyroB, gyroC, core, halo;

    public AstralSentinelModel(ModelPart root) {
        super(root);
        var fig = root.getChild("figure");
        legL = fig.getChild("leg_l");
        legR = fig.getChild("leg_r");
        body = fig.getChild("body");
        armL = body.getChild("arm_l");
        armR = body.getChild("arm_r");
        var chest = body.getChild("chest_core");
        gyroA = chest.getChild("gyro_a");
        gyroB = chest.getChild("gyro_b");
        gyroC = chest.getChild("gyro_c");
        core = chest.getChild("star_core");
        halo = body.getChild("crown_halo");
    }

    public static LayerDefinition layer() {
        var mesh = new MeshDefinition();
        var fig = pivot(mesh.getRoot(), "figure", 0, 12, 0);
        // Sculpted pillar legs (open 20-block vault beneath x=-10..10, y=0..50.5).
        for (int s : new int[] {-1, 1}) {
            var leg = pivot(fig, s < 0 ? "leg_r" : "leg_l", s * 16, -50.5f, 0);
            box(leg, "thigh", MARBLE, -6, 0, -8, 12, 34, 16);
            box(leg, "greave", SAPPHIRE, -6.5f, 18, -8.5f, 13, 24, 17);
            box(leg, "band", GOLD, -7, 16, -9.4f, 14, 3, 18.8f);
            box(leg, "foot", MARBLE, -7, 42, -10, 14, 8.5f, 20);
            box(leg, "vein", AURORA, -1.5f, 4, -9, 3, 36, 1.5f);
        }
        // Main upper body pivoted at waist terrace (y = 50.5).
        var body = pivot(fig, "body", 0, -50.5f, 0);
        // Waist Star-Ring Terrace (exact top y = 52.0 -> local -1.5).
        box(body, "waist", MARBLE, -24, -1.5f, -12, 48, 4.0f, 24);
        box(body, "waist_trim", GOLD, -24.5f, -1.8f, -12.5f, 49, 1.2f, 25);
        // Hollow side ribs framing the blazing gyroscope star-core!
        box(body, "rib_l", SAPPHIRE, -26, -25.5f, -10, 13, 24, 20);
        box(body, "rib_r", SAPPHIRE, 13, -25.5f, -10, 13, 24, 20);
        box(body, "back_wall", VOID, -13, -25.5f, 4, 26, 24, 7);
        box(body, "win_l", WINDOW, -23, -20, -10.5f, 7, 14, 1);
        box(body, "win_r", WINDOW, 16, -20, -10.5f, 7, 14, 1);
        // Spinning Chest Star-Core + Three Counter-Rotating Golden Gyroscope Rings!
        var chest = pivot(body, "chest_core", 0, -13.5f, -1);
        box(chest, "star_core", STAR_CORE, -5.5f, -5.5f, -5.5f, 11, 11, 11);
        ring(chest, "gyro_a", GOLD, 10.5f, 1.4f);
        ring(chest, "gyro_b", HALO, 13.5f, 1.2f);
        ring(chest, "gyro_c", NEBULA, 16.0f, 1.0f);
        // Grand 88-block wide Shoulder Colonnade Bridge (exact top y = 78.5 -> local -28.0).
        box(body, "bridge", MARBLE, -44, -28.0f, -12, 88, 2.5f, 24);
        box(body, "bridge_gold", GOLD, -44.5f, -28.4f, -12.5f, 89, 1.0f, 25);
        // Twin Shoulder Bastion Towers (world y 78.5..96 -> local -28..-45.5).
        for (int s : new int[] {-1, 1}) {
            float bx = s * 35;
            box(body, s < 0 ? "bastion_r" : "bastion_l", SAPPHIRE, bx - 7, -45.5f, -9, 14, 17.5f, 18);
            box(body, s < 0 ? "cap_r" : "cap_l", GOLD, bx - 8, -47.5f, -10, 16, 2.5f, 20);
            box(body, s < 0 ? "bwin_r" : "bwin_l", WINDOW, bx - 3.5f, -42, -9.5f, 7, 10, 1);
            box(body, s < 0 ? "spire_r" : "spire_l", PRISM, bx - 2.5f, -58, -2.5f, 5, 11, 5);
        }
        // Sculpted Celestial Head (world y 78.5..106 -> local -28..-55.5).
        box(body, "neck", BRONZE, -6, -32, -6, 12, 4, 12);
        box(body, "head", MARBLE, -10, -55.5f, -10, 20, 24, 20);
        box(body, "visor", SAPPHIRE, -10.6f, -50, -10.8f, 21.2f, 9, 3);
        box(body, "eye_bar", EYE, -8, -46.5f, -11.4f, 16, 3.2f, 1.4f);
        box(body, "crown_base", GOLD, -11, -58, -11, 22, 3, 22);
        // Floating tilted Golden Halo Cathedral Crown rising to y = 132!
        var halo = pivot(body, "crown_halo", 0, -68, 2);
        ring(halo, "halo_outer", HALO, 17.0f, 2.0f);
        box(halo, "zenith_gem", PRISM, -3.5f, -13.5f, -3.5f, 7, 13, 7);
        // Titanic floating Marble & Prism Arms with star-gauntlets!
        for (int s : new int[] {-1, 1}) {
            var arm = pivot(body, s < 0 ? "arm_r" : "arm_l", s * 44, -22, 0);
            box(arm, "upper", MARBLE, -5.5f, 0, -6, 11, 24, 12);
            box(arm, "elbow", GOLD, -6.5f, 22, -7, 13, 4, 14);
            box(arm, "gauntlet", SAPPHIRE, -7, 26, -8, 14, 22, 16);
            box(arm, "fist_glow", AURORA, -7.5f, 38, -8.5f, 15, 8, 17);
        }
        return LayerDefinition.create(mesh, TILE_W * 4, TILE_H * 3);
    }

    private static void ring(PartDefinition parent, String name, int tile, float r, float thick) {
        var part = pivot(parent, name, 0, 0, 0);
        box(part, "t", tile, -r, -r, -thick / 2, r * 2, thick, thick);
        box(part, "b", tile, -r, r - thick, -thick / 2, r * 2, thick, thick);
        box(part, "l", tile, -r, -r, -thick / 2, thick, r * 2, thick);
        box(part, "r", tile, r - thick, -r, -thick / 2, thick, r * 2, thick);
    }

    private static PartDefinition pivot(PartDefinition p, String name, float x, float y, float z) {
        return p.addOrReplaceChild(name, CubeListBuilder.create(), PartPose.offset(x * K, y * K, z * K));
    }

    private static void box(
            PartDefinition p, String name, int tile, float x, float y, float z, float w, float h, float d) {
        p.addOrReplaceChild(
                name,
                CubeListBuilder.create()
                        .texOffs((tile % 4) * TILE_W, (tile / 4) * TILE_H)
                        .addBox(x * K, y * K, z * K, w * K, h * K, d * K),
                PartPose.ZERO);
    }

    @Override
    public void setupAnim(BossRenderState state) {
        super.setupAnim(state);
        float t = state.ageInTicks;
        float gait = state.walkAnimationPos * .18f, stride = Math.min(1f, state.walkAnimationSpeed);
        legL.xRot = (float) Math.sin(gait) * stride * .16f;
        legR.xRot = -(float) Math.sin(gait) * stride * .16f;
        // Three counter-rotating gyroscope rings around the blazing chest star-core!
        gyroA.xRot = t * .045f;
        gyroA.yRot = t * .025f;
        gyroB.yRot = -t * .055f;
        gyroB.zRot = t * .03f;
        gyroC.zRot = -t * .04f;
        gyroC.xRot = t * .02f;
        core.yRot = t * .08f;
        halo.yRot = t * .018f;
        halo.zRot = (float) Math.sin(t * .03f) * .06f;
        armL.xRot = (float) Math.sin(t * .03f) * .05f;
        armR.xRot = -(float) Math.sin(t * .03f) * .05f;
        if (state.strike > 0) {
            armR.xRot += state.arc(-1.55f, .9f);
            armL.xRot += state.arc(-1.35f, .8f);
        }
    }
}
