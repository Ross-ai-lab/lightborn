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
 * The Castle Crab: a coral hermit crab wearing a ruined castle, about 55 blocks from its leg tips to its flag. Built in
 * blocks (each box here is in world blocks, times {@link #K} model pixels) and drawn four times over by
 * CastleCrabRenderer, so its painted materials come out at four texels a block. Eight jointed legs stand it 12 blocks off
 * the ground; the right claw is a great crusher, the left a smaller cutter; on its back stand a curtain wall with a
 * gatehouse, four corner towers and a keep whose spire carries its flag. Tiles, in CastleCrabRenderer's atlas order:
 * shell, underside, claw tips, barnacles, castle stone, mossy stone, slate roof, wood, lit windows, banner, eyes, kelp.
 */
public final class CastleCrabModel extends EntityModel<BossRenderState> {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(Identifier.fromNamespaceAndPath("lightborn", "castle_crab"), "main");

    /** Model pixels per block of the finished crab (the renderer scales the model by four). */
    static final float K = 4;

    static final int TILE_W = 512, TILE_H = 256;
    private static final int SHELL = 0, UNDER = 1, CLAW = 2, BARNACLE = 3, STONE = 4, MOSSY = 5, ROOF = 6, WOOD = 7;
    private static final int WINDOW = 8, BANNER = 9, EYE = 10, KELP = 11;
    /** Where the four legs on each side meet the shell, front to back, and how far each fans fore or aft. */
    private static final float[] LEG_Z = {-6, -1.5f, 3, 7.5f}, LEG_FAN = {.45f, .15f, -.15f, -.45f};

    private final ModelPart body, flag, clawL, clawR, wristR, fingerL, fingerR, stalkL, stalkR;
    private final ModelPart[] thighs = new ModelPart[8], knees = new ModelPart[8];

    public CastleCrabModel(ModelPart root) {
        super(root);
        body = root.getChild("figure").getChild("body");
        flag = body.getChild("castle").getChild("keep").getChild("spire_tower").getChild("flag");
        clawL = body.getChild("claw_l");
        clawR = body.getChild("claw_r");
        wristR = clawR.getChild("wrist");
        fingerL = clawL.getChild("wrist").getChild("hand").getChild("finger");
        fingerR = wristR.getChild("hand").getChild("finger");
        stalkL = body.getChild("stalk_l");
        stalkR = body.getChild("stalk_r");
        for (int i = 0; i < 8; i++) {
            thighs[i] = body.getChild("leg_" + i);
            knees[i] = thighs[i].getChild("knee");
        }
    }

    public static LayerDefinition layer() {
        var mesh = new MeshDefinition();
        var figure = pivot(mesh.getRoot(), "figure", 0, 6, 0);
        var body = pivot(figure, "body", 0, -12, 0);
        shell(body);
        castle(pivot(body, "castle", 0, -9, 1));
        for (int side : new int[] {-1, 1}) claw(body, side);
        for (int i = 0; i < 8; i++) leg(body, i);
        for (int side : new int[] {-1, 1}) {
            var stalk = pivot(body, side < 0 ? "stalk_l" : "stalk_r", side * 4, -5, -11);
            box(stalk, "stem", UNDER, -.6f, -6, -.6f, 1.2f, 6, 1.2f);
            box(stalk, "eye", EYE, -1.2f, -8.4f, -1.2f, 2.4f, 2.4f, 2.4f);
            box(stalk, "brow", SHELL, -1.4f, -8.9f, -1.4f, 2.8f, .7f, 2.8f);
        }
        return LayerDefinition.create(mesh, TILE_W * 4, TILE_H * 3);
    }

    private static void shell(PartDefinition body) {
        box(body, "shell", SHELL, -15, -6, -12, 30, 6, 24);
        box(body, "dome", SHELL, -12, -9, -9.5f, 24, 3, 20);
        box(body, "brow", SHELL, -10, -7.5f, -12.6f, 20, 2, 1);
        box(body, "belly", UNDER, -12, 0, -10, 24, 3, 20);
        box(body, "face", UNDER, -8, -5, -13, 16, 5, 1);
        box(body, "maw", UNDER, -3.5f, -2, -14, 7, 3, 2);
        box(body, "mandible_l", CLAW, -3, .5f, -14.6f, 2.5f, 2, 2);
        box(body, "mandible_r", CLAW, .5f, .5f, -14.6f, 2.5f, 2, 2);
        float[] spikes = {-13, -8, 6, 11};
        for (int i = 0; i < spikes.length; i++) box(body, "spike_" + i, CLAW, spikes[i], -6.6f, -13.2f, 2, 2, 1.2f);
        float[] flank = {-8, 0, 8};
        for (int i = 0; i < flank.length; i++) {
            box(body, "flank_l" + i, CLAW, -16, -5, flank[i] - 1, 1.2f, 2, 2);
            box(body, "flank_r" + i, CLAW, 14.8f, -5, flank[i] - 1, 1.2f, 2, 2);
        }
        float[][] barnacles = {
            {-15.6f, -4.5f, -5, 1.2f, 2, 3}, {14.4f, -4, 3, 1.2f, 2.5f, 3}, {-11, -9.8f, 7, 3, 1, 2.5f},
            {8, -9.6f, -8, 2.5f, .8f, 2}, {-6, -9.6f, 9, 2, .8f, 2}, {12, -6.8f, 10, 2.5f, 1, 2},
            {-13.5f, -6.8f, -10, 2, 1, 2}, {3, -9.6f, 9.6f, 3, .8f, 1.5f}, {-15.6f, -3, 6, 1.2f, 1.5f, 2}
        };
        for (int i = 0; i < barnacles.length; i++) {
            float[] b = barnacles[i];
            box(body, "barnacle_" + i, BARNACLE, b[0], b[1], b[2], b[3], b[4], b[5]);
        }
        float[][] kelp = {
            {-15.3f, -3, -9, .4f, 7, 2}, {-15.3f, -2, 4, .4f, 6, 1.5f}, {14.9f, -3, -4, .4f, 8, 2},
            {14.9f, -2, 7, .4f, 5, 1.5f}, {-7, -2, 12.1f, 2, 6, .4f}, {5, -3, 12.1f, 1.5f, 7, .4f}
        };
        for (int i = 0; i < kelp.length; i++) {
            float[] k = kelp[i];
            box(body, "kelp_" + i, KELP, k[0], k[1], k[2], k[3], k[4], k[5]);
        }
    }

    private static void castle(PartDefinition castle) {
        // The curtain wall, a gatehouse at the front, moss creeping up the stones.
        box(castle, "wall_f", STONE, -11, -8, -9, 22, 8, 2);
        box(castle, "wall_b", STONE, -11, -8, 7, 22, 8, 2);
        box(castle, "wall_l", STONE, -11, -8, -7, 2, 8, 14);
        box(castle, "wall_r", STONE, 9, -8, -7, 2, 8, 14);
        box(castle, "gatehouse", STONE, -4, -11, -10.5f, 8, 11, 3);
        box(castle, "gate", WOOD, -2.2f, -5, -10.8f, 4.4f, 5, .4f);
        box(castle, "gate_arch", MOSSY, -2.8f, -5.8f, -10.7f, 5.6f, .8f, .3f);
        box(castle, "moss_f", MOSSY, -9, -4, -9.15f, 4.5f, 4, .2f);
        box(castle, "moss_f2", MOSSY, 5, -7, -9.15f, 3.5f, 3, .2f);
        box(castle, "moss_l", MOSSY, -11.15f, -6, -3, .2f, 5, 6);
        box(castle, "moss_r", MOSSY, 10.95f, -5, 2, .2f, 4, 4);
        box(castle, "moss_b", MOSSY, -6, -6, 8.95f, 6, 4, .2f);
        int m = 0;
        for (float x = -10.5f; x <= 9.6f; x += 3) {
            if (Math.abs(x + .75f) > 4.5f) box(castle, "merlon_" + m++, STONE, x, -9.5f, -9, 1.5f, 1.5f, 2);
            box(castle, "merlon_" + m++, STONE, x, -9.5f, 7, 1.5f, 1.5f, 2);
        }
        for (float z = -5.5f; z <= 5; z += 3) {
            box(castle, "merlon_" + m++, STONE, -11, -9.5f, z, 2, 1.5f, 1.5f);
            box(castle, "merlon_" + m++, STONE, 9, -9.5f, z, 2, 1.5f, 1.5f);
        }
        for (float x = -3.5f; x <= 3; x += 2.5f)
            box(castle, "merlon_" + m++, STONE, x, -12.5f, -10.5f, 1.5f, 1.5f, 1.5f);
        // Four corner towers under slate cones.
        float[][] towers = {{-10, -8}, {10, -8}, {-10, 8}, {10, 8}};
        for (int i = 0; i < towers.length; i++) {
            float tx = towers[i][0], tz = towers[i][1];
            var tower = pivot(castle, "tower_" + i, tx, 0, tz);
            round(tower, "base", STONE, 6, -14, 14);
            box(tower, "slit_x", WINDOW, tx > 0 ? 2.95f : -3.25f, -10, -.4f, .3f, 2, .8f);
            box(tower, "slit_z", WINDOW, -.4f, -10, tz > 0 ? 2.95f : -3.25f, .8f, 2, .3f);
            if (i % 2 == 0) box(tower, "ivy", MOSSY, tx > 0 ? 2.9f : -3.1f, -8, -1.5f, .2f, 7, 3);
            cone(tower, -14, 7.2f, 0);
        }
        // The keep, its banners and lit windows, and the spire that carries the flag.
        var keep = pivot(castle, "keep", 0, 0, .5f);
        box(keep, "hall", STONE, -6, -16, -5.5f, 12, 16, 11);
        box(keep, "moss_a", MOSSY, -6.15f, -9, -2, .2f, 6, 5);
        box(keep, "moss_b", MOSSY, 2, -14, -5.65f, 3, 4, .2f);
        box(keep, "banner_l", BANNER, -4.8f, -15, -5.8f, 2.4f, 6, .2f);
        box(keep, "banner_r", BANNER, 2.4f, -15, -5.8f, 2.4f, 6, .2f);
        float[][] windows = {
            {-.7f, -8, -5.75f, 1.4f, 2.4f, .3f}, {-.7f, -12, -5.75f, 1.4f, 2.4f, .3f},
            {5.95f, -12, -1, .3f, 2.4f, 1.4f}, {5.95f, -6, 1.5f, .3f, 2.4f, 1.4f},
            {-6.25f, -12, 1, .3f, 2.4f, 1.4f}, {-6.25f, -6, -2.5f, .3f, 2.4f, 1.4f},
            {-.7f, -12, 5.45f, 1.4f, 2.4f, .3f}, {-3.5f, -6, 5.45f, 1.4f, 2.4f, .3f}
        };
        for (int i = 0; i < windows.length; i++) {
            float[] w = windows[i];
            box(keep, "window_" + i, WINDOW, w[0], w[1], w[2], w[3], w[4], w[5]);
        }
        int km = 0;
        for (float x = -5.5f; x <= 4.6f; x += 2.5f) {
            box(keep, "crenel_" + km++, STONE, x, -17.5f, -5.5f, 1.5f, 1.5f, 1.5f);
            box(keep, "crenel_" + km++, STONE, x, -17.5f, 4, 1.5f, 1.5f, 1.5f);
        }
        for (float z = -3; z <= 2.6f; z += 2.5f) {
            box(keep, "crenel_" + km++, STONE, -6, -17.5f, z, 1.5f, 1.5f, 1.5f);
            box(keep, "crenel_" + km++, STONE, 4.5f, -17.5f, z, 1.5f, 1.5f, 1.5f);
        }
        var spire = pivot(keep, "spire_tower", 0, -16, 0);
        round(spire, "shaft", STONE, 6, -8, 8);
        box(spire, "window", WINDOW, -.7f, -6, -3.25f, 1.4f, 2, .3f);
        box(spire, "window_b", WINDOW, -.7f, -6, 2.95f, 1.4f, 2, .3f);
        cone(spire, -8, 7.6f, 2);
        box(spire, "pole", WOOD, -.15f, -19.5f, -.15f, .3f, 3.2f, .3f);
        var flag = pivot(spire, "flag", 0, -19.3f, 0);
        box(flag, "cloth", BANNER, 0, 0, -.06f, 4, 2, .12f);
    }

    /** A slate cone from {@code y} up: six shrinking tiers and a wooden finial, {@code extra} blocks taller. */
    private static void cone(PartDefinition parent, float y, float width, float extra) {
        float[] steps = {1, 1.5f, 1.5f, 1.5f, 1.5f, 1.5f};
        float w = width, top = y;
        for (int i = 0; i < steps.length; i++) {
            float h = steps[i] + (i > 0 ? extra / 5 : 0);
            box(parent, "roof_" + i, ROOF, -w / 2, top - h, -w / 2, w, h, w);
            top -= h;
            w = Math.max(.8f, w * (i == 0 ? .82f : .7f));
        }
        box(parent, "finial", WOOD, -.2f, top - 2, -.2f, .4f, 2, .4f);
    }

    /** A claw on the {@code side} (-1 left, +1 right): arm, wrist, palm, the fixed finger and the one that opens. */
    private static void claw(PartDefinition body, int side) {
        var arm = body.addOrReplaceChild(
                side < 0 ? "claw_l" : "claw_r",
                CubeListBuilder.create(),
                PartPose.offsetAndRotation(side * 9 * K, -1 * K, -12 * K, .45f, -side * .2f, 0));
        box(arm, "merus", SHELL, -1.6f, -1.6f, -10, 3.2f, 3.2f, 10);
        box(arm, "spike", CLAW, -.5f, -2.4f, -7, 1, 1, 1.5f);
        box(arm, "barnacle", BARNACLE, side * 1.2f - .6f, -1.9f, -4, 1.2f, .6f, 1.5f);
        var wrist = arm.addOrReplaceChild(
                "wrist", CubeListBuilder.create(), PartPose.offsetAndRotation(0, 0, -10 * K, -.7f, 0, 0));
        box(wrist, "carpus", SHELL, -2.2f, -2.2f, -4.5f, 4.4f, 4.4f, 4.5f);
        var hand = wrist.addOrReplaceChild(
                "hand", CubeListBuilder.create(), PartPose.offsetAndRotation(0, 0, -4.5f * K, .35f, 0, 0));
        box(hand, "palm", SHELL, -3.2f, -3.2f, -8, 6.4f, 6.8f, 8);
        box(hand, "ridge", CLAW, -1, -3.8f, -7, 2, .8f, 6);
        box(hand, "pollex", CLAW, -2, .2f, -14, 4, 3.2f, 6.2f);
        box(hand, "tooth_a", BARNACLE, -1.5f, -.5f, -13, 1, .8f, 1);
        box(hand, "tooth_b", BARNACLE, .5f, -.5f, -11, 1, .8f, 1);
        var finger = pivot(hand, "finger", 0, -3.2f, -7.5f);
        box(finger, "dactyl", CLAW, -1.8f, 0, -7, 3.6f, 3, 7);
    }

    /** Leg {@code i}: 0 to 3 down the left side, 4 to 7 down the right. A thigh rising 30 degrees, then a shin down. */
    private static void leg(PartDefinition body, int i) {
        int side = i < 4 ? -1 : 1, k = i % 4;
        var thigh = body.addOrReplaceChild(
                "leg_" + i,
                CubeListBuilder.create(),
                PartPose.offsetAndRotation(side * 14.5f * K, -2 * K, LEG_Z[k] * K, 0, side * LEG_FAN[k], -side * .52f));
        box(thigh, "femur", SHELL, side > 0 ? 0 : -11, -1.3f, -1.3f, 11, 2.6f, 2.6f);
        box(thigh, "spine", CLAW, side > 0 ? 4 : -6, -1.9f, -.4f, 2, .7f, .8f);
        box(thigh, "knob", UNDER, side > 0 ? 10 : -12, -1.6f, -1.6f, 2, 3.2f, 3.2f);
        var knee = thigh.addOrReplaceChild(
                "knee", CubeListBuilder.create(), PartPose.offsetAndRotation(side * 11 * K, 0, 0, 0, 0, side * .26f));
        box(knee, "tibia", SHELL, -1.1f, 0, -1.1f, 2.2f, 12, 2.2f);
        box(knee, "band", UNDER, -1.25f, 5, -1.25f, 2.5f, .8f, 2.5f);
        var lower = pivot(knee, "lower", 0, 12, 0);
        box(lower, "dactyl", UNDER, -.8f, 0, -.8f, 1.6f, 6.2f, 1.6f);
        box(lower, "tip", CLAW, -.5f, 6.2f, -.5f, 1, 2, 1);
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

    /** A square shaft and a narrower one turned 45 degrees inside it, so a tower reads round from every side. */
    private static void round(PartDefinition parent, String name, int tile, float size, float y, float h) {
        box(parent, name, tile, -size / 2, y, -size / 2, size, h, size);
        var turned = parent.addOrReplaceChild(
                name + "_turned",
                CubeListBuilder.create(),
                PartPose.offsetAndRotation(0, 0, 0, 0, (float) Math.PI / 4, 0));
        float s = size * .86f;
        box(turned, "c", tile, -s / 2, y, -s / 2, s, h, s);
    }

    @Override
    public void setupAnim(BossRenderState state) {
        super.setupAnim(state);
        float time = state.ageInTicks;
        float stride = Math.min(1f, state.walkAnimationSpeed);
        float phase = state.walkAnimationPos * .35f;
        // Two sets of four legs step in turn, each lifting, swinging forward and folding at the knee; at rest they
        // still shift their weight a little.
        for (int i = 0; i < 8; i++) {
            float side = i < 4 ? -1 : 1;
            float cycle = phase + ((i % 4 + (i < 4 ? 0 : 1)) % 2) * (float) Math.PI;
            float lift = (float) Math.max(0, Math.sin(cycle)) * stride;
            thighs[i].zRot += -side * (lift * .22f + (float) Math.sin(time * .03f + i) * .015f);
            thighs[i].yRot += side * (float) Math.cos(cycle) * .16f * stride;
            knees[i].zRot += side * lift * .12f;
        }
        body.y -= (float) Math.abs(Math.sin(phase)) * stride * 1.6f;
        body.zRot += (float) Math.sin(phase) * stride * .02f;
        // The eyes look about on their stalks; the claws idle open and shut; the flag streams.
        stalkL.xRot = .1f + (float) Math.sin(time * .05f) * .08f;
        stalkL.zRot = -.12f + (float) Math.sin(time * .04f + 1) * .06f;
        stalkR.xRot = .1f + (float) Math.sin(time * .045f + 2) * .08f;
        stalkR.zRot = .12f + (float) Math.sin(time * .035f) * .06f;
        fingerL.xRot = -.1f - (float) Math.max(0, Math.sin(time * .04f)) * .3f;
        fingerR.xRot = -.1f - (float) Math.max(0, Math.sin(time * .033f + 1.5f)) * .25f;
        flag.yRot = (float) Math.sin(time * .12f) * .35f;
        clawR.xScale = clawR.yScale = clawR.zScale = 1.3f;
        // A strike: the great claw heaves up, gapes, and slams down past level; the small claw braces; the body
        // rocks into the blow.
        if (state.strike > 0) {
            clawR.xRot += state.arc(-1.4f, .35f);
            wristR.xRot += state.arc(.5f, -.3f);
            fingerR.xRot += state.arc(-.7f, .1f);
            clawL.xRot += state.arc(-.3f, .2f);
            body.xRot += state.arc(.04f, -.06f);
        }
    }
}
