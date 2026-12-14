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
 * The Star Whale: a 55-block sky whale of starlit indigo stone carrying ruined moonstone sky-shrines and glowing golden
 * lanterns along its back. Built in world blocks times {@link #K} and drawn four times over by StarWhaleRenderer, so
 * its painted materials come out at four texels a block. Tiles, in StarWhaleRenderer's atlas order: hide, belly, fin,
 * star veins, shrine stone, dark stone, gold trim, roof, lantern, banner, eye, beacon.
 */
public final class StarWhaleModel extends EntityModel<BossRenderState> {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(Identifier.fromNamespaceAndPath("lightborn", "star_whale"), "main");

    /** Model pixels per block of the finished whale (the renderer scales the model by four). */
    static final float K = 4;

    static final int TILE_W = 512, TILE_H = 256;
    private static final int HIDE = 0, BELLY = 1, FIN = 2, STAR_VEIN = 3, SHRINE = 4, DARK = 5;
    private static final int GOLD = 6, ROOF = 7, LANTERN = 8, BANNER = 9, EYE = 10, BEACON = 11;
    private final ModelPart body, jaw, finL, finR, tipL, tipR, tail1, tail2, fluke, beacon;
    private final ModelPart[] banners = new ModelPart[4];

    public StarWhaleModel(ModelPart root) {
        super(root);
        body = root.getChild("figure").getChild("body");
        jaw = body.getChild("jaw");
        finL = body.getChild("fin_l");
        finR = body.getChild("fin_r");
        tipL = finL.getChild("tip");
        tipR = finR.getChild("tip");
        tail1 = body.getChild("tail_1");
        tail2 = tail1.getChild("tail_2");
        fluke = tail2.getChild("fluke");
        var shrines = body.getChild("shrines");
        var sanctuary = shrines.getChild("sanctuary");
        beacon = sanctuary.getChild("beacon");
        for (int i = 0; i < 4; i++) banners[i] = sanctuary.getChild("banner_" + i);
    }

    public static LayerDefinition layer() {
        var mesh = new MeshDefinition();
        var figure = pivot(mesh.getRoot(), "figure", 0, 6, 0);
        // Body centre hovers 14 blocks off the ground, leaving 7 blocks of open clearance under its belly.
        var body = pivot(figure, "body", 0, -14, 0);
        hull(body);
        jaw(body);
        for (int side : new int[] {-1, 1}) fin(body, side);
        tail(body);
        shrines(pivot(body, "shrines", 0, -7, 0));
        return LayerDefinition.create(mesh, TILE_W * 4, TILE_H * 3);
    }

    /** Sculpted whale torso: blunt starlit brow, broad beveled mid-body, grooved silver belly, eyes and star-veins. */
    private static void hull(PartDefinition body) {
        // Central broad hull (y_world 7..21, z -14..6).
        box(body, "core", HIDE, -8.5f, -6.5f, -14, 17, 11.5f, 20);
        box(body, "back_deck", HIDE, -7.2f, -7.2f, -13, 14.4f, 1.2f, 20);
        box(body, "belly_mid", BELLY, -7, 4.5f, -14, 14, 2.5f, 19);
        box(body, "belly_keel", BELLY, -4.5f, 6.2f, -12, 9, 1.2f, 16);
        // Sculpted side flanks so the silhouette reads rounded rather than boxy.
        for (int side : new int[] {-1, 1}) {
            String tag = side < 0 ? "l" : "r";
            box(body, "flank_" + tag, HIDE, side < 0 ? -9.8f : 8.2f, -4.5f, -12, 1.6f, 8, 16);
            // Glowing constellation vein strips inlaid down each flank and cheek.
            box(body, "vein_a_" + tag, STAR_VEIN, side < 0 ? -10.05f : 9.75f, -2.2f, -11, .3f, .9f, 14);
            box(body, "vein_b_" + tag, STAR_VEIN, side < 0 ? -10.05f : 9.75f, .6f, -9, .3f, .7f, 11);
            box(body, "vein_c_" + tag, STAR_VEIN, side < 0 ? -7.45f : 7.15f, -3.2f, -21, .3f, .8f, 7);
            // Recessed stone brow ridge and luminous golden-cyan whale eye.
            box(body, "brow_ridge_" + tag, DARK, side < 0 ? -7.8f : 6.4f, -3.2f, -21.5f, 1.4f, 1.2f, 4.4f);
            box(body, "eye_" + tag, EYE, side < 0 ? -7.65f : 7.25f, -2.0f, -20.6f, .4f, 2.0f, 2.6f);
        }
        // Massive blunt whale forehead / melon (z -24..-14).
        box(body, "head_main", HIDE, -7.2f, -5.5f, -23.5f, 14.4f, 8.8f, 9.5f);
        box(body, "head_crown", HIDE, -5.8f, -6.7f, -22, 11.6f, 1.5f, 8.5f);
        box(body, "snout_tip", HIDE, -6.0f, -4.2f, -26.2f, 12, 6.2f, 3.0f);
        box(body, "snout_lip", DARK, -5.6f, 1.8f, -25.8f, 11.2f, 1.1f, 9.8f);
        // Glowing brow crest & blowhole ring.
        box(body, "brow_star", STAR_VEIN, -3.2f, -6.9f, -21, 6.4f, .35f, 1.2f);
        box(body, "blowhole", DARK, -1.6f, -7.3f, -15.5f, 3.2f, .8f, 2.2f);
        box(body, "blowhole_glow", STAR_VEIN, -1.0f, -7.45f, -15.0f, 2.0f, .3f, 1.2f);
        // Tapered aft torso (z 6..16).
        box(body, "aft_body", HIDE, -6.4f, -5.5f, 6, 12.8f, 10, 10);
        box(body, "aft_belly", BELLY, -4.8f, 4.0f, 5, 9.6f, 2.0f, 10);
        box(body, "aft_ridge", DARK, -1.2f, -6.8f, 12, 2.4f, 1.6f, 4);
    }

    /** Articulated massive lower jaw with pleated silver-white throat grooves. */
    private static void jaw(PartDefinition body) {
        var jaw = pivot(body, "jaw", 0, 3.0f, -14.5f);
        box(jaw, "mandible", BELLY, -5.6f, 0, -10.5f, 11.2f, 2.8f, 10.5f);
        box(jaw, "chin", HIDE, -4.6f, 2.4f, -9.8f, 9.2f, 1.1f, 9.2f);
        box(jaw, "throat_glow", STAR_VEIN, -2.5f, 3.45f, -8.5f, 5.0f, .25f, 7.0f);
    }

    /** Sweeping two-segment pectoral fin on {@code side} (-1 left, +1 right), spanning 18 blocks out each side. */
    private static void fin(PartDefinition body, int side) {
        var fin = body.addOrReplaceChild(
                side < 0 ? "fin_l" : "fin_r",
                CubeListBuilder.create(),
                PartPose.offsetAndRotation(side * 8.5f * K, 2.8f * K, -8 * K, .08f, -side * .28f, side * .22f));
        float sx = side > 0 ? 0 : -10;
        box(fin, "blade", FIN, sx, -1.0f, -4.2f, 10, 2.0f, 8.4f);
        box(fin, "edge", STAR_VEIN, sx, -.7f, -4.45f, 10, .8f, .45f);
        box(fin, "under", BELLY, sx + (side > 0 ? 1 : 0), .8f, -3.2f, 9, .6f, 6.4f);
        var tip = fin.addOrReplaceChild(
                "tip",
                CubeListBuilder.create(),
                PartPose.offsetAndRotation(side * 9.8f * K, 0, .5f * K, 0, -side * .18f, side * .08f));
        float tx = side > 0 ? 0 : -8.5f;
        box(tip, "outer", FIN, tx, -.7f, -3.2f, 8.5f, 1.4f, 6.0f);
        box(tip, "point", FIN, side > 0 ? 8.0f : -11.5f, -.5f, -1.8f, 3.5f, 1.0f, 3.4f);
        box(tip, "tip_vein", STAR_VEIN, tx, -.45f, -3.4f, 8.5f, .55f, .35f);
    }

    /** Three-segment undulating whale tail ending in broad 28-block forked horizontal flukes. */
    private static void tail(PartDefinition body) {
        var t1 = pivot(body, "tail_1", 0, -.5f, 15.5f);
        box(t1, "seg1", HIDE, -4.5f, -3.8f, 0, 9, 7.6f, 8.5f);
        box(t1, "belly1", BELLY, -3.2f, 3.4f, 0, 6.4f, 1.2f, 8);
        box(t1, "vein1_l", STAR_VEIN, -4.7f, -.4f, 1, .3f, .8f, 6.5f);
        box(t1, "vein1_r", STAR_VEIN, 4.4f, -.4f, 1, .3f, .8f, 6.5f);

        var t2 = pivot(t1, "tail_2", 0, 0, 8.0f);
        box(t2, "seg2", HIDE, -3.0f, -2.6f, 0, 6, 5.2f, 7.5f);
        box(t2, "ridge2", DARK, -.7f, -3.4f, 1, 1.4f, 1.0f, 5.5f);

        var fluke = pivot(t2, "fluke", 0, 0, 7.0f);
        box(fluke, "hub", FIN, -3.2f, -1.2f, 0, 6.4f, 2.4f, 4.2f);
        for (int side : new int[] {-1, 1}) {
            String tag = side < 0 ? "l" : "r";
            var wing = fluke.addOrReplaceChild(
                    "wing_" + tag,
                    CubeListBuilder.create(),
                    PartPose.offsetAndRotation(side * 2.5f * K, 0, 1.2f * K, 0, -side * .34f, 0));
            float wx = side > 0 ? 0 : -11.5f;
            box(wing, "inner", FIN, wx, -.85f, -1.2f, 11.5f, 1.7f, 6.2f);
            box(wing, "tip", FIN, side > 0 ? 10.5f : -14.5f, -.65f, 0.2f, 4.0f, 1.3f, 4.2f);
            box(wing, "trim", STAR_VEIN, wx, -.45f, -1.45f, 11.5f, .6f, .4f);
        }
    }

    /** Three ruined moonstone sky-shrines and hanging golden lanterns built across the whale's broad back. */
    private static void shrines(PartDefinition shrines) {
        // Central Star-Sanctuary (z -7..5, y 0..-26 in shrine space = world y 21..47).
        var san = pivot(shrines, "sanctuary", 0, 0, -1);
        // Stepped moonstone terrace plinth with gold edging.
        box(san, "plinth_base", DARK, -6.2f, -1.5f, -6.2f, 12.4f, 1.8f, 12.4f);
        box(san, "plinth_top", SHRINE, -5.6f, -2.5f, -5.6f, 11.2f, 1.2f, 11.2f);
        box(san, "plinth_gold", GOLD, -5.8f, -2.7f, -5.8f, 11.6f, .4f, 11.6f);
        // Eight colonnade pillars round the sanctuary (one back-left pillar broken half-way for ruined character).
        float[][] cols = {
            {-4.6f, -4.6f, 9.5f},
            {0, -4.6f, 9.5f},
            {4.6f, -4.6f, 9.5f},
            {-4.6f, 0, 9.5f},
            {4.6f, 0, 9.5f},
            {-4.6f, 4.6f, 5.2f},
            {0, 4.6f, 9.5f},
            {4.6f, 4.6f, 9.5f}
        };
        for (int i = 0; i < cols.length; i++) {
            float cx = cols[i][0], cz = cols[i][1], ch = cols[i][2];
            box(san, "col_" + i, SHRINE, cx - .7f, -2.5f - ch, cz - .7f, 1.4f, ch, 1.4f);
            box(san, "col_base_" + i, DARK, cx - .95f, -3.3f, cz - .95f, 1.9f, .9f, 1.9f);
            if (ch > 8) box(san, "col_cap_" + i, GOLD, cx - .95f, -2.5f - ch - .6f, cz - .95f, 1.9f, .7f, 1.9f);
        }
        // Fallen broken pillar drum resting on the terrace beside the snapped column.
        box(san, "rubble_a", SHRINE, -4.4f, -3.7f, 2.2f, 1.5f, 1.2f, 2.2f);
        box(san, "rubble_b", DARK, -2.6f, -3.3f, 3.6f, 1.2f, .8f, 1.2f);

        // Entablature & tiered celestial-blue sanctuary roof.
        box(san, "eave_f", SHRINE, -5.5f, -13.6f, -5.5f, 11.0f, 1.4f, 1.6f);
        box(san, "eave_b", SHRINE, -2.5f, -13.6f, 3.9f, 8.0f, 1.4f, 1.6f);
        box(san, "eave_l", SHRINE, -5.5f, -13.6f, -3.9f, 1.6f, 1.4f, 6.2f);
        box(san, "eave_r", SHRINE, 3.9f, -13.6f, -3.9f, 1.6f, 1.4f, 7.8f);
        box(san, "gold_ring", GOLD, -5.9f, -14.1f, -5.9f, 11.8f, .6f, 11.8f);
        // Stepped pagoda roof rising to y -18, then open astrolabe spire to y -26.
        box(san, "roof_1", ROOF, -6.2f, -15.6f, -6.2f, 12.4f, 1.6f, 12.4f);
        box(san, "roof_2", ROOF, -4.8f, -17.2f, -4.8f, 9.6f, 1.6f, 9.6f);
        box(san, "roof_3", ROOF, -3.2f, -18.6f, -3.2f, 6.4f, 1.4f, 6.4f);
        box(san, "spire_ring", GOLD, -2.6f, -19.2f, -2.6f, 5.2f, .7f, 5.2f);
        box(san, "spire_shaft", SHRINE, -1.6f, -22.6f, -1.6f, 3.2f, 3.4f, 3.2f);
        box(san, "spire_cap", ROOF, -2.1f, -24.2f, -2.1f, 4.2f, 1.6f, 4.2f);
        box(san, "spire_finial", GOLD, -.45f, -26.8f, -.45f, .9f, 2.8f, .9f);
        box(san, "spire_orb", BEACON, -.95f, -27.8f, -.95f, 1.9f, 1.9f, 1.9f);

        // Rotating luminous Star-Beacon floating inside the sanctuary colonnade.
        var beacon = pivot(san, "beacon", 0, -7.5f, 0);
        box(beacon, "core", BEACON, -1.7f, -2.6f, -1.7f, 3.4f, 5.2f, 3.4f);
        var turned = beacon.addOrReplaceChild(
                "core_turned",
                CubeListBuilder.create(),
                PartPose.offsetAndRotation(0, 0, 0, 0, (float) Math.PI / 4, 0));
        box(turned, "c", BEACON, -1.6f, -2.2f, -1.6f, 3.2f, 4.4f, 3.2f);
        box(beacon, "halo_a", GOLD, -2.8f, -.3f, -2.8f, 5.6f, .6f, .5f);
        box(beacon, "halo_b", GOLD, -2.8f, -.3f, 2.3f, 5.6f, .6f, .5f);

        // Four glowing golden star-lanterns suspended from the sanctuary roof corners.
        float[][] lanterns = {{-5.6f, -5.6f}, {5.6f, -5.6f}, {-5.6f, 5.6f}, {5.6f, 5.6f}};
        for (int i = 0; i < lanterns.length; i++) {
            float lx = lanterns[i][0], lz = lanterns[i][1];
            box(san, "chain_" + i, GOLD, lx - .2f, -14.0f, lz - .2f, .4f, 2.4f, .4f);
            box(san, "lantern_" + i, LANTERN, lx - .9f, -11.6f, lz - .9f, 1.8f, 2.6f, 1.8f);
            box(san, "lantern_cap_" + i, GOLD, lx - 1.1f, -12.0f, lz - 1.1f, 2.2f, .5f, 2.2f);
        }

        // Four fluttering indigo-and-gold temple banners hanging from the sides.
        float[][] banPos = {{-5.9f, -2.4f}, {-5.9f, 2.4f}, {5.9f, -2.4f}, {5.9f, 2.4f}};
        for (int i = 0; i < banPos.length; i++) {
            var b = pivot(san, "banner_" + i, banPos[i][0], -13.4f, banPos[i][1]);
            box(b, "cloth", BANNER, -.12f, 0, -1.1f, .24f, 6.2f, 2.2f);
        }

        // Fore Ruined Archway Pavilion (z -14, behind the whale's brow) with a hanging golden lantern.
        var fore = pivot(shrines, "fore_shrine", 0, 1.2f, -14);
        box(fore, "base", DARK, -3.4f, -1.2f, -2.4f, 6.8f, 1.4f, 4.8f);
        box(fore, "pillar_l", SHRINE, -3.0f, -8.2f, -.7f, 1.4f, 7.0f, 1.4f);
        box(fore, "pillar_r", SHRINE, 1.6f, -8.2f, -.7f, 1.4f, 7.0f, 1.4f);
        box(fore, "lintel", SHRINE, -3.6f, -9.4f, -1.0f, 7.2f, 1.3f, 2.0f);
        box(fore, "crest", GOLD, -4.0f, -9.9f, -1.2f, 8.0f, .6f, 2.4f);
        box(fore, "chain", GOLD, -.2f, -8.1f, -.2f, .4f, 1.8f, .4f);
        box(fore, "lantern", LANTERN, -1.0f, -6.3f, -1.0f, 2.0f, 2.6f, 2.0f);

        // Aft Lantern Pavilion (z +10, ahead of the tail) with a blue tiled dome and glowing lantern.
        var aft = pivot(shrines, "aft_shrine", 0, 1.2f, 10);
        box(aft, "base", DARK, -3.2f, -1.2f, -3.0f, 6.4f, 1.4f, 6.0f);
        for (float sx : new float[] {-2.3f, 2.3f})
            for (float sz : new float[] {-2.1f, 2.1f})
                box(
                        aft,
                        "p_" + (sx > 0 ? "r" : "l") + (sz > 0 ? "b" : "f"),
                        SHRINE,
                        sx - .5f,
                        -6.4f,
                        sz - .5f,
                        1,
                        5.2f,
                        1);
        box(aft, "roof", ROOF, -3.4f, -7.8f, -3.2f, 6.8f, 1.5f, 6.4f);
        box(aft, "cap", ROOF, -2.2f, -9.1f, -2.0f, 4.4f, 1.3f, 4.0f);
        box(aft, "finial", GOLD, -.35f, -10.8f, -.35f, .7f, 1.7f, .7f);
        box(aft, "lantern", LANTERN, -1.0f, -5.8f, -1.0f, 2.0f, 2.6f, 2.0f);

        // Low ruined stone balustrades connecting the pavilions along the whale's spine.
        for (int side : new int[] {-1, 1}) {
            String tag = side < 0 ? "l" : "r";
            box(shrines, "rail_f_" + tag, SHRINE, side * 3.8f - .45f, -2.2f, -11.5f, .9f, 2.2f, 4.2f);
            box(shrines, "rail_a_" + tag, SHRINE, side * 3.4f - .45f, -2.0f, 5.4f, .9f, 2.0f, 2.4f);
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
        float glide = Math.min(1f, state.walkAnimationSpeed);
        float swim = time * .055f + state.walkAnimationPos * .18f;
        // Subtle buoyant hover and gentle roll so riders standing on its shrines never bob through the deck.
        body.y += (float) Math.sin(time * .05f) * .6f;
        body.zRot += (float) Math.sin(time * .035f) * (.012f + glide * .01f);
        // Sweeping pectoral fins beat slowly, outer tips trailing with fluid lag.
        float finBeat = (float) Math.sin(swim) * (.14f + glide * .08f);
        float tipBeat = (float) Math.sin(swim - .7f) * (.16f + glide * .1f);
        finL.zRot += finBeat;
        finR.zRot -= finBeat;
        tipL.zRot += tipBeat;
        tipR.zRot -= tipBeat;
        // Three-segment whale tail undulates vertically in a smooth wave.
        tail1.xRot = (float) Math.sin(swim) * (.12f + glide * .08f);
        tail2.xRot = (float) Math.sin(swim - .75f) * (.16f + glide * .1f);
        fluke.xRot = (float) Math.sin(swim - 1.5f) * (.22f + glide * .12f);
        // Subtle jaw breathing, spinning sanctuary beacon and streaming banners.
        jaw.xRot = .05f + (float) Math.max(0, Math.sin(time * .04f)) * .07f;
        beacon.yRot = time * .045f;
        beacon.y += (float) Math.sin(time * .09f) * 1.4f;
        for (int i = 0; i < banners.length; i++) {
            float side = i < 2 ? -1 : 1;
            banners[i].zRot = side * (.08f + (float) Math.sin(time * .11f + i * 1.4f) * .18f);
        }
        // Strike animation: tail rears high and slams down powerfully while the jaw gapes and fins brace.
        if (state.strike > 0) {
            tail1.xRot += state.arc(.45f, -.38f);
            tail2.xRot += state.arc(.55f, -.45f);
            fluke.xRot += state.arc(.6f, -.5f);
            jaw.xRot += state.arc(.35f, .1f);
            body.xRot += state.arc(-.05f, .07f);
            finL.zRot += state.arc(-.22f, .25f);
            finR.zRot -= state.arc(-.22f, .25f);
        }
    }
}
