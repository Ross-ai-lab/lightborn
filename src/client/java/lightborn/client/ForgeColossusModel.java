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
 * The Forge Colossus: a 58-block volcanic basalt-and-brass walking furnace titan. Built in world blocks × K (4)
 * and scaled 4× by ForgeColossusRenderer so every coordinate in box()/pivot() is 1 world block.
 */
public final class ForgeColossusModel extends EntityModel<BossRenderState> {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(Identifier.fromNamespaceAndPath("lightborn", "forge_colossus"), "main");

    static final float K = 4;
    static final int TILE_W = 512, TILE_H = 256;
    private static final int BASALT = 0, IRON = 1, BRASS = 2, FIREBRICK = 3, SLAG = 4, CRUCIBLE = 5;
    private static final int GRATE = 6, VENT = 7, COPPER = 8, ANVIL = 9, EYE = 10, STACK = 11;
    private final ModelPart body, legL, legR, armR, armL, head;

    public ForgeColossusModel(ModelPart root) {
        super(root);
        var fig = root.getChild("figure");
        legL = fig.getChild("leg_l");
        legR = fig.getChild("leg_r");
        body = fig.getChild("body");
        armR = body.getChild("arm_r");
        armL = body.getChild("arm_l");
        head = body.getChild("head");
    }

    public static LayerDefinition layer() {
        var mesh = new MeshDefinition();
        var fig = pivot(mesh.getRoot(), "figure", 0, 6, 0);
        // Pillar legs (open 10-block vault between x=-5..5, y=0..14).
        for (int s : new int[] {-1, 1}) {
            var leg = pivot(fig, s < 0 ? "leg_r" : "leg_l", s * 8.5f, -14, 0);
            box(leg, "thigh", BASALT, -3.5f, 0, -4.5f, 7, 10, 9);
            box(leg, "knee", BRASS, -3.8f, 7, -4.8f, 7.6f, 2.2f, 9.6f);
            box(leg, "boot", IRON, -4.2f, 10, -5.8f, 8.4f, 4, 11.2f);
            box(leg, "vent", VENT, -2, 2, -4.7f, 4, 4, 1);
        }
        // Main furnace torso & broad Foundry Shoulder Deck (exact top y = 34.5).
        var body = pivot(fig, "body", 0, -14, 0);
        box(body, "core", IRON, -13, -19, -7, 26, 19, 14);
        box(body, "belt", BRASS, -13.6f, -3, -7.6f, 27.2f, 3, 15.2f);
        box(body, "hearth_frame", FIREBRICK, -8, -17, -7.6f, 16, 13, 2);
        box(body, "grate", GRATE, -6.5f, -15.5f, -8.2f, 13, 10, 1.5f);
        box(body, "back_boiler", FIREBRICK, -10, -18, 6.5f, 20, 16, 4);
        box(body, "pipe_l", COPPER, -11, -16, 9.5f, 2.5f, 15, 2.5f);
        box(body, "pipe_r", COPPER, 8.5f, -16, 9.5f, 2.5f, 15, 2.5f);
        // Walkable Foundry Shoulder Deck (world y 33.0..34.5 -> local -19..-20.5).
        box(body, "deck", BASALT, -19, -20.5f, -9, 38, 1.5f, 18);
        box(body, "rail_f", BRASS, -19, -22, -9.2f, 38, 1.5f, 1);
        box(body, "rail_b", BRASS, -19, -22, 8.2f, 38, 1.5f, 1);
        // Twin foundry smokestacks (world y 34.5..56.5 -> local -20.5..-42.5).
        for (int s : new int[] {-1, 1}) {
            box(body, s < 0 ? "stack_r" : "stack_l", FIREBRICK, s * 14 - 2.5f, -42.5f, 3.5f, 5, 22, 5);
            box(body, s < 0 ? "lip_r" : "lip_l", STACK, s * 14 - 3.2f, -44.2f, 2.8f, 6.4f, 2.5f, 6.4f);
            box(body, s < 0 ? "ring_r" : "ring_l", BRASS, s * 14 - 2.8f, -33, 3.2f, 5.6f, 1.8f, 5.6f);
        }
        // Upper smokestack catwalk bridge (world y 45.2..46.5 -> local -31.2..-32.5).
        box(body, "bridge", IRON, -12, -32.5f, 4.0f, 24, 1.3f, 4.0f);
        // Armored foundry head (world y 34.5..45.5 -> local -20.5..-31.5).
        var head = pivot(body, "head", 0, -20.5f, 0);
        box(head, "helm", BASALT, -5.5f, -11, -6.5f, 11, 11, 11);
        box(head, "visor", IRON, -6, -9, -7.2f, 12, 3, 2);
        box(head, "eye_l", EYE, -4.5f, -8, -7.6f, 3, 1.5f, 1);
        box(head, "eye_r", EYE, 1.5f, -8, -7.6f, 3, 1.5f, 1);
        box(head, "jaw", GRATE, -4, -4, -7.2f, 8, 3.2f, 1.5f);
        box(head, "horn_l", BRASS, -5.5f, -14.5f, -3, 2, 4, 2);
        box(head, "horn_r", BRASS, 3.5f, -14.5f, -3, 2, 4, 2);
        // Right arm: great molten sledgehammer!
        var armR = pivot(body, "arm_r", -16.5f, -16, 0);
        box(armR, "pauldron_r", IRON, -4.5f, -3, -5, 9, 8, 10);
        box(armR, "forearm_r", BASALT, -3.5f, 4, -4, 7, 15, 8);
        box(armR, "shaft", BRASS, -1.2f, 16, -24, 2.4f, 2.4f, 30);
        box(armR, "hammer_head", ANVIL, -5.5f, 12, -31, 11, 10, 8);
        box(armR, "hammer_core", SLAG, -6, 15, -28.5f, 12, 4, 3);
        box(armR, "hammer_face", SLAG, -5.8f, 15, -31.5f, 11.6f, 4, 1.5f);
        // Left arm: pouring molten crucible tank!
        var armL = pivot(body, "arm_l", 16.5f, -16, 0);
        box(armL, "pauldron_l", IRON, -4.5f, -3, -5, 9, 8, 10);
        box(armL, "tank", COPPER, -4, 4, -5.5f, 8, 14, 11);
        box(armL, "molten_pour", CRUCIBLE, -2.5f, 13, -6.2f, 5, 11, 2);
        box(armL, "anvil_fist", ANVIL, -4.5f, 17, -4.5f, 9, 6, 9);
        return LayerDefinition.create(mesh, TILE_W * 4, TILE_H * 3);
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
        float gait = state.walkAnimationPos * .28f, stride = Math.min(1f, state.walkAnimationSpeed);
        legL.xRot = (float) Math.sin(gait) * stride * .22f;
        legR.xRot = -(float) Math.sin(gait) * stride * .22f;
        body.zRot = (float) Math.sin(gait) * stride * .025f;
        head.yRot = state.yRot * ((float) Math.PI / 180f) * .25f;
        armR.xRot = -.10f + (float) Math.sin(t * .04f) * .04f - (float) Math.sin(gait) * stride * .12f;
        armR.yRot = .55f;
        armR.zRot = .25f;
        armL.xRot = -(float) Math.sin(t * .04f) * .04f + (float) Math.sin(gait) * stride * .12f;
        if (state.strike > 0) {
            armR.xRot += state.arc(-1.65f, .95f);
            armL.xRot += state.arc(-.35f, .25f);
        }
    }
}
