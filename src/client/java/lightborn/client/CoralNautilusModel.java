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
 * The Coral Nautilus: a 54-block hovering pearlescent spiral-shell nautilus carrying bioluminescent coral gardens,
 * sea-glass Pearl Observatory dome, and 10 undulating sweeping tentacles. Built in world blocks × K (4).
 */
public final class CoralNautilusModel extends EntityModel<BossRenderState> {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(Identifier.fromNamespaceAndPath("lightborn", "coral_nautilus"), "main");

    static final float K = 4;
    static final int TILE_W = 512, TILE_H = 256;
    private static final int SHELL = 0, STRIPE = 1, PRISMARINE = 2, GLASS = 3, PINK_CORAL = 4, FIRE_CORAL = 5;
    private static final int BIO_VEIN = 6, KELP = 7, BRASS = 8, MANTLE = 9, EYE = 10, PEARL = 11;
    private final ModelPart body, pearl;
    private final ModelPart[] tentacles = new ModelPart[10];

    public CoralNautilusModel(ModelPart root) {
        super(root);
        body = root.getChild("figure").getChild("body");
        pearl = body.getChild("observatory").getChild("pearl");
        var head = body.getChild("head");
        for (int i = 0; i < 10; i++) tentacles[i] = head.getChild("tent_" + i);
    }

    public static LayerDefinition layer() {
        var mesh = new MeshDefinition();
        var fig = pivot(mesh.getRoot(), "figure", 0, 6, 0);
        var body = pivot(fig, "body", 0, -7, 0);
        // Main hovering spiral shell (world y 7..24 -> local 0..-17).
        box(body, "shell_base", SHELL, -11, -17, -10, 22, 17, 22);
        box(body, "stripe_1", STRIPE, -11.4f, -15, -7, 22.8f, 13, 3.5f);
        box(body, "stripe_2", STRIPE, -11.4f, -15, 2, 22.8f, 13, 3.5f);
        box(body, "vein_l", BIO_VEIN, -11.6f, -11, -4, .8f, 2, 14);
        box(body, "vein_r", BIO_VEIN, 10.8f, -11, -4, .8f, 2, 14);
        // Stepped Fibonacci rear whorl (world y 14..29 -> local -7..-22).
        box(body, "whorl_1", SHELL, -9, -22, 10, 18, 15, 8);
        box(body, "whorl_stripe", STRIPE, -9.4f, -20, 13, 18.8f, 11, 3);
        box(body, "whorl_top", PRISMARINE, -6.5f, -26, 8, 13, 5, 7);
        // Walkable Living Reef Terrace (world y 24.0..25.2 -> local -17..-18.2).
        box(body, "terrace", PRISMARINE, -12, -18.2f, -8, 24, 1.2f, 20);
        box(body, "trim", BRASS, -12.3f, -18.6f, -8.3f, 24.6f, .8f, 20.6f);
        // Bioluminescent coral garden clusters along terrace corners (open central walkway!)
        box(body, "coral_fl", PINK_CORAL, -11.5f, -22.5f, -7.5f, 3.5f, 4.3f, 3.5f);
        box(body, "coral_fr", FIRE_CORAL, 8.0f, -23.5f, -7.5f, 3.5f, 5.3f, 3.5f);
        box(body, "coral_bl", FIRE_CORAL, -11.5f, -22.0f, 8.0f, 3.5f, 3.8f, 3.5f);
        box(body, "coral_br", PINK_CORAL, 8.0f, -24.0f, 8.0f, 3.5f, 5.8f, 3.5f);
        box(body, "kelp_l", KELP, -11.2f, -25.0f, 0, 1.5f, 6.8f, 1.5f);
        box(body, "kelp_r", KELP, 9.7f, -26.0f, 1, 1.5f, 7.8f, 1.5f);
        // Pearl Observatory Dome & spiral spire (world y 25.2..49.0 -> local -18.2..-42).
        var obs = pivot(body, "observatory", 0, -18.2f, 1);
        box(obs, "dome_base", GLASS, -7, -10.3f, -6, 14, 10.3f, 12);
        box(obs, "arch_x", BRASS, -7.4f, -10.6f, -.8f, 14.8f, 10.8f, 1.6f);
        box(obs, "arch_z", BRASS, -.8f, -10.6f, -6.4f, 1.6f, 10.8f, 12.8f);
        box(obs, "dome_cap", PRISMARINE, -4.5f, -13.3f, -3.5f, 9, 3, 7);
        box(obs, "spire", BRASS, -1.5f, -23.8f, -1.5f, 3, 10.5f, 3);
        box(obs, "spire_tip", BIO_VEIN, -1.8f, -24.8f, -1.8f, 3.6f, 2, 3.6f);
        box(obs, "pearl", PEARL, -2.5f, -8.5f, -2.5f, 5, 5, 5);
        // Hooded mantle head & huge glowing eyes (world y 12..21.5 -> local -5..-14.5).
        var head = pivot(body, "head", 0, -8, -10);
        box(head, "hood", MANTLE, -8, -6.5f, -9, 16, 9.5f, 9);
        box(head, "crest", STRIPE, -7.5f, -7.5f, -8.5f, 15, 2, 8);
        box(head, "eye_l", EYE, -8.8f, -4.5f, -6, 1.5f, 4, 4);
        box(head, "eye_r", EYE, 7.3f, -4.5f, -6, 1.5f, 4, 4);
        // 10 undulating sweeping glowing-tipped tentacles radiating forward!
        for (int i = 0; i < 10; i++) {
            float tx = -6.8f + (i % 5) * 3.4f;
            float ty = i < 5 ? -1.5f : 1.5f;
            var tent = pivot(head, "tent_" + i, tx, ty, -8.5f);
            box(tent, "seg_a", MANTLE, -1, -1, -9, 2, 2, 9);
            box(tent, "seg_b", i % 2 == 0 ? PINK_CORAL : BIO_VEIN, -.8f, -.8f, -17, 1.6f, 1.6f, 8);
        }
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
        body.y = (-7f + (float) Math.sin(t * .05f) * .45f) * K;
        pearl.yRot = t * .04f;
        pearl.y = (-8.5f + (float) Math.sin(t * .08f) * 1.1f) * K;
        for (int i = 0; i < 10; i++) {
            float wave = (float) Math.sin(t * .09f + i * .75f);
            tentacles[i].xRot = wave * .22f;
            tentacles[i].yRot = (float) Math.cos(t * .07f + i * .6f) * .14f;
            if (state.strike > 0) {
                tentacles[i].xRot += state.arc(-.55f, .65f);
            }
        }
    }
}
