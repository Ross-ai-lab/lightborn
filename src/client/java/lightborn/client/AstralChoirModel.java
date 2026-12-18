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
 * The Astral Choir ground manifestation (~78 blocks tall when scaled 7× over K = 4 -> 1.75 world blocks per unit):
 * four corner ivory-and-amethyst Choir Towers (open center y 0..22), elevated Crystal Nave Walkways (y 38.5),
 * central hovering Prism Sanctuary Altar (y 43.75), and a spinning Choir Crown rising to y 78.
 */
public final class AstralChoirModel extends EntityModel<BossRenderState> {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(Identifier.fromNamespaceAndPath("lightborn", "astral_choir"), "main");

    static final float K = 4;
    static final int TILE_W = 512, TILE_H = 256;
    private static final int PEARL = 0, INDIGO = 1, ROSE_GOLD = 2, SILVER = 3, CYAN = 4, AMETHYST = 5;
    private static final int ROSE_GLOW = 6, PRISM = 7, CORE = 8, GLASS = 9, BELL = 10, HALO = 11;
    private final ModelPart crown, prismCore;

    public AstralChoirModel(ModelPart root) {
        super(root);
        var fig = root.getChild("figure");
        crown = fig.getChild("choir_crown");
        prismCore = fig.getChild("prism_core");
    }

    public static LayerDefinition layer() {
        var mesh = new MeshDefinition();
        var fig = pivot(mesh.getRoot(), "figure", 0, 6, 0);
        // Four corner Choir Towers driven into the earth (y 0..30 model units -> 0..52.5 world blocks).
        float[][] towers = {{-12.5f, -12.5f}, {12.5f, -12.5f}, {-12.5f, 12.5f}, {12.5f, 12.5f}};
        for (int i = 0; i < 4; i++) {
            float tx = towers[i][0], tz = towers[i][1];
            box(fig, "tw_base_" + i, INDIGO, tx - 2.2f, -25, tz - 2.2f, 4.4f, 25, 4.4f);
            box(fig, "tw_band_" + i, ROSE_GOLD, tx - 2.5f, -20.5f, tz - 2.5f, 5.0f, 1.5f, 5.0f);
            box(fig, "tw_top_" + i, PEARL, tx - 1.6f, -30, tz - 1.6f, 3.2f, 5, 3.2f);
            box(fig, "tw_bell_" + i, BELL, tx - 1.0f, -28, tz - 1.0f, 2.0f, 2.5f, 2.0f);
            box(fig, "tw_gem_" + i, i % 2 == 0 ? CYAN : ROSE_GLOW, tx - 1.1f, -32.2f, tz - 1.1f, 2.2f, 2.2f, 2.2f);
        }
        // Elevated Crystal Nave Walkways linking the four towers (top = -22 model -> 38.5 world).
        box(fig, "walk_n", PEARL, -12, -22, -14, 24, 2, 4);
        box(fig, "walk_s", PEARL, -12, -22, 10, 24, 2, 4);
        box(fig, "walk_w", PEARL, -14, -22, -10, 4, 2, 20);
        box(fig, "walk_e", PEARL, 10, -22, -10, 4, 2, 20);
        box(fig, "trim_n", SILVER, -12, -22.2f, -14.2f, 24, .6f, 4.4f);
        box(fig, "trim_s", SILVER, -12, -22.2f, 9.8f, 24, .6f, 4.4f);
        // Hovering Prism Sanctuary Altar (top = -25 model -> 43.75 world; clear y 0..22 below).
        box(fig, "altar_base", INDIGO, -7.2f, -24.0f, -7.2f, 14.4f, 2.5f, 14.4f);
        box(fig, "altar_top", PEARL, -7.2f, -25.0f, -7.2f, 14.4f, 1.0f, 14.4f);
        box(fig, "altar_edge", ROSE_GOLD, -7.4f, -25.2f, -7.4f, 14.8f, .6f, 14.8f);
        // Hovering lower crystal heart (y 12.6..21.5 model).
        var prism = pivot(fig, "prism_core", 0, -17.0f, 0);
        box(prism, "heart", CORE, -3.1f, -4.4f, -3.1f, 6.2f, 8.8f, 6.2f);
        box(prism, "shell", GLASS, -3.6f, -3.2f, -3.6f, 7.2f, 6.4f, 7.2f);
        // Spinning floating Choir Crown above the altar (to ~44.5 model -> ~78 world blocks!).
        var crown = pivot(fig, "choir_crown", 0, -35.5f, 0);
        box(crown, "c_n", HALO, -8, -1.5f, -8, 16, 2.2f, 1.8f);
        box(crown, "c_s", HALO, -8, -1.5f, 6.2f, 16, 2.2f, 1.8f);
        box(crown, "c_w", HALO, -8, -1.5f, -6.2f, 1.8f, 2.2f, 12.4f);
        box(crown, "c_e", HALO, 6.2f, -1.5f, -6.2f, 1.8f, 2.2f, 12.4f);
        box(crown, "gem_c", PRISM, -2.2f, -9.0f, -2.2f, 4.4f, 9.0f, 4.4f);
        box(crown, "spire_c", AMETHYST, -1.0f, -13.0f, -1.0f, 2.0f, 4.0f, 2.0f);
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
        crown.yRot = t * .035f;
        crown.y = (-35.5f + (float) Math.sin(t * .06f) * 1.2f) * K;
        prismCore.yRot = -t * .05f;
        prismCore.y = (-17.0f + (float) Math.sin(t * .08f) * .8f) * K;
    }
}
