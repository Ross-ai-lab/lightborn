package lightborn.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;

/**
 * The Canopy Serpent (2026-12-12): a feathered serpent of the jungle, reared five blocks up out of its own coils. Three
 * stacked coils of emerald scales with a gold belly, a neck of six segments rising in an S, and a broad head with a
 * full-bright venom-green eye stripe, fangs, and a fanned crest of scarlet, gold and blue feathers that rattle open.
 * Feather ruffs ring the neck. The neck sways like a cobra's and the crest flares. Atlas: 1280 by 256, eight 320 by
 * 128 tiles from tools/make_canopy_serpent_art.py.
 */
public final class CanopySerpentModel extends EntityModel<LivingEntityRenderState> {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(Identifier.fromNamespaceAndPath("lightborn", "canopy_serpent"), "main");

    private static final int SCALE = 0, BELLY = 1, SCARLET = 2, VENOM = 3, GOLD = 4, BLUE = 5, FANG = 6, DARK = 7;
    private static final int NECK = 6;
    private final ModelPart coils, head, crest;
    private final ModelPart[] neck = new ModelPart[NECK];

    public CanopySerpentModel(ModelPart root) {
        super(root);
        var figure = root.getChild("figure");
        coils = figure.getChild("coils");
        ModelPart seg = coils.getChild("neck0");
        neck[0] = seg;
        for (int i = 1; i < NECK; i++) {
            seg = seg.getChild("neck" + i);
            neck[i] = seg;
        }
        head = seg.getChild("head");
        crest = head.getChild("crest");
    }

    public static LayerDefinition layer() {
        var mesh = new MeshDefinition();
        var figure = pivot(mesh.getRoot(), "figure", 0, 24, 0);
        var coils = pivot(figure, "coils", 0, 0, 0);
        // Three stacked coils, each a square ring of four logs, smaller as they rise.
        for (int c = 0; c < 3; c++) {
            float r = 18 - c * 4, w = 8 - c, y = -w - c * (w - 1);
            String n = "coil" + c;
            piece(coils, n + "n", SCALE, -r, y, -r, r * 2, w, w);
            piece(coils, n + "s", SCALE, -r, y, r - w, r * 2, w, w);
            piece(coils, n + "w", SCALE, -r, y, -r + w, w, w, r * 2 - w * 2);
            piece(coils, n + "e", SCALE, r - w, y, -r + w, w, w, r * 2 - w * 2);
            piece(coils, n + "belly", BELLY, -r + 1, y + w - 1.5f, -r - .4f, r * 2 - 2, 1.5f, .5f);
        }
        piece(coils, "tail", SCALE, 16, -4, -22, 4, 4, 10);
        piece(coils, "tail_tip", GOLD, 17, -3, -28, 2, 2, 6);
        // The neck rises from the top coil in an S.
        PartDefinition prev = coils;
        for (int i = 0; i < NECK; i++) {
            float w = 12 - i * .6f;
            var seg = prev.addOrReplaceChild(
                    "neck" + i,
                    CubeListBuilder.create(),
                    PartPose.offsetAndRotation(0, i == 0 ? -18 : -10, i == 0 ? 6 : 0, i < 3 ? -.12f : .14f, 0, 0));
            piece(seg, "segment", SCALE, -w / 2, -11, -w / 2, w, 11, w);
            piece(seg, "belly", BELLY, -w / 2 + 1, -11, -w / 2 - .5f, w - 2, 11, .6f);
            if (i % 2 == 1) {
                piece(seg, "ruff_l", i == 3 ? BLUE : SCARLET, -w / 2 - 4, -9, -1, 4, 6, 2);
                piece(seg, "ruff_r", i == 3 ? BLUE : SCARLET, w / 2, -9, -1, 4, 6, 2);
            }
            prev = seg;
        }
        var head = prev.addOrReplaceChild(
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

    @Override
    public void setupAnim(LivingEntityRenderState state) {
        super.setupAnim(state);
        float time = state.ageInTicks;
        float stride = Math.min(1f, state.walkAnimationSpeed);
        // A cobra's sway: a slow wave runs up the neck, faster when it slithers.
        float speed = .07f + stride * .1f;
        for (int i = 0; i < NECK; i++) {
            neck[i].zRot = (float) Math.sin(time * speed - i * .55f) * (.05f + stride * .04f);
            neck[i].yRot = (float) Math.cos(time * speed * .7f - i * .4f) * .04f;
        }
        coils.yRot = (float) Math.sin(state.walkAnimationPos * .3f) * stride * .1f;
        head.yRot = state.yRot * ((float) Math.PI / 180f) * .4f;
        head.xScale = head.yScale = head.zScale = 1.35f;
        // The crest rattles open and half-closes.
        crest.xRot = -.5f + (float) Math.sin(time * .09f) * .12f;
    }
}
