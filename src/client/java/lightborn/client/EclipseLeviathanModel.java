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
 * The Eclipse Leviathan's battlefield manifestation (42 blocks tall, scaled 4x from {@link #K} = 4): three obsidian
 * and gold Solar Anchor pylons driven into the earth around an elevated Solar Ring deck, a spinning eclipsed core,
 * and the Leviathan's descending crowned serpent head and jaws. Its ~400-block sky serpent and shattered Black Sun
 * loom overhead through {@link EclipseLeviathanSkyView}.
 */
public final class EclipseLeviathanModel extends EntityModel<BossRenderState> {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(Identifier.fromNamespaceAndPath("lightborn", "eclipse_leviathan"), "main");

    static final float K = 4, SCALE_RENDER = 7;
    static final int TILE_W = 512, TILE_H = 256;
    private static final int OBSIDIAN = 0, DARK_GOLD = 1, GOLD = 2, SCALE = 3, SOLAR = 4, CRIMSON = 5;
    private static final int BLACK_CORE = 6, MARBLE = 7, EYE = 8, RUNE = 9, HALO = 10, FLAME = 11;
    private final ModelPart core, halo, head, jaw;
    private final ModelPart[] anchors = new ModelPart[3];

    public EclipseLeviathanModel(ModelPart root) {
        super(root);
        var body = root.getChild("figure").getChild("body");
        core = body.getChild("core");
        halo = body.getChild("halo");
        head = body.getChild("head");
        jaw = head.getChild("jaw");
        for (int i = 0; i < 3; i++) anchors[i] = body.getChild("anchor_" + i);
    }

    public static LayerDefinition layer() {
        var mesh = new MeshDefinition();
        var figure = pivot(mesh.getRoot(), "figure", 0, 6, 0);
        var body = pivot(figure, "body", 0, 0, 0);
        // Three colossal obsidian-and-gold Solar Anchor pylons driven into the earth (y 0..28).
        float[][] pylonPos = {{0, -14.5f}, {-12.6f, 7.5f}, {12.6f, 7.5f}};
        for (int i = 0; i < 3; i++) {
            var a = pivot(body, "anchor_" + i, pylonPos[i][0], 0, pylonPos[i][1]);
            box(a, "plinth", OBSIDIAN, -2.6f, -4, -2.6f, 5.2f, 4, 5.2f);
            box(a, "shaft", OBSIDIAN, -2.0f, -24, -2.0f, 4.0f, 20, 4.0f);
            box(a, "rune", RUNE, -2.15f, -20, -2.15f, 4.3f, 12, 4.3f);
            box(a, "collar", GOLD, -2.5f, -25.5f, -2.5f, 5.0f, 1.8f, 5.0f);
            box(a, "cap", SOLAR, -1.6f, -28.5f, -1.6f, 3.2f, 3.2f, 3.2f);
        }
        // Elevated Solar Ring deck linking the anchors (y 18..23, leaving y 0..8 open underneath!).
        box(body, "ring_l", DARK_GOLD, -12, -23, -8, 7, 4.5f, 12);
        box(body, "ring_r", DARK_GOLD, 5, -23, -8, 7, 4.5f, 12);
        box(body, "ring_b", DARK_GOLD, -7, -23, 4.5f, 14, 4.5f, 7);
        box(body, "altar_floor", OBSIDIAN, -6, -24, -6, 12, 3, 12);
        box(body, "altar_gold", GOLD, -6.3f, -24.5f, -6.3f, 12.6f, .7f, 12.6f);

        // Spinning eclipsed Black-Sun Core hovering at the heart of the nexus (y 10..20).
        var core = pivot(body, "core", 0, -15, 0);
        box(core, "dark", BLACK_CORE, -3.5f, -3.5f, -3.5f, 7, 7, 7);
        var turned = core.addOrReplaceChild(
                "turned",
                CubeListBuilder.create(),
                PartPose.offsetAndRotation(0, 0, 0, (float) Math.PI / 4, (float) Math.PI / 4, 0));
        box(turned, "corona", SOLAR, -3.8f, -3.8f, -3.8f, 7.6f, 7.6f, 7.6f);

        // Turning Solar Astrolabe Halo behind the manifested serpent crown (y 34).
        var halo = pivot(body, "halo", 0, -34, 4);
        for (int i = 0; i < 8; i++) {
            float ang = (float) (i * Math.PI / 4.0);
            float hx = (float) Math.cos(ang) * 9.5f, hy = (float) Math.sin(ang) * 9.5f;
            box(halo, "ray_" + i, i % 2 == 0 ? HALO : CRIMSON, hx - 1.3f, hy - 1.3f, -.7f, 2.6f, 2.6f, 1.4f);
        }

        // Manifested Crowned Serpent Head & Jaws rising above the altar (y 24..42, extending forward to z -14).
        var head = pivot(body, "head", 0, -30, -1);
        box(head, "neck", SCALE, -4.5f, -3, -2, 9, 10, 9);
        box(head, "skull", SCALE, -5.2f, -6, -12.5f, 10.4f, 7.5f, 11.5f);
        box(head, "snout", OBSIDIAN, -4.0f, -4.5f, -16.5f, 8.0f, 5.2f, 4.5f);
        box(head, "crown_l", GOLD, -6.2f, -11.5f, -8, 2.2f, 6.5f, 5.5f);
        box(head, "crown_r", GOLD, 4.0f, -11.5f, -8, 2.2f, 6.5f, 5.5f);
        box(head, "crown_mid", SOLAR, -1.6f, -13.5f, -9, 3.2f, 8.0f, 3.2f);
        box(head, "eye_l", EYE, -5.45f, -4.2f, -11.5f, .5f, 2.4f, 3.6f);
        box(head, "eye_r", EYE, 4.95f, -4.2f, -11.5f, .5f, 2.4f, 3.6f);
        box(head, "fang_l", MARBLE, -3.2f, .8f, -15.5f, 1.4f, 3.2f, 1.4f);
        box(head, "fang_r", MARBLE, 1.8f, .8f, -15.5f, 1.4f, 3.2f, 1.4f);
        var jaw = pivot(head, "jaw", 0, 1.5f, -4);
        box(jaw, "lower", OBSIDIAN, -3.8f, 0, -11.5f, 7.6f, 2.6f, 11.5f);
        box(jaw, "maw_fire", FLAME, -2.6f, -.4f, -10.0f, 5.2f, 1.2f, 8.5f);
        return LayerDefinition.create(mesh, TILE_W * 4, TILE_H * 3);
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
        core.yRot = time * .06f;
        core.xRot = time * .035f;
        halo.zRot = time * .025f;
        head.y += (float) Math.sin(time * .06f) * .5f;
        jaw.xRot = .14f + (float) Math.max(0, Math.sin(time * .05f)) * .16f;
        for (int i = 0; i < 3; i++) anchors[i].y = (float) Math.sin(time * .04f + i * 2.1f) * .2f;
        if (state.strike > 0) {
            head.xRot += state.arc(-.35f, .38f);
            jaw.xRot += state.arc(.55f, .2f);
            halo.zRot += state.strike * .4f;
        }
    }
}
