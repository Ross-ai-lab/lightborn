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

/** Two original articulated silhouettes on a shared materials atlas. */
public final class AncientBossModel extends EntityModel<LivingEntityRenderState> {
    public static final ModelLayerLocation ORRERY =
            new ModelLayerLocation(Identifier.fromNamespaceAndPath("lightborn", "fallen_orrery"), "main");
    public static final ModelLayerLocation MAUSOLEUM =
            new ModelLayerLocation(Identifier.fromNamespaceAndPath("lightborn", "walking_mausoleum"), "main");

    private static final int STONE = 0, TRIM = 1, BRASS = 2, GOLD = 3, SOUL = 4, SUN = 5, IRON = 6, IVORY = 7;
    private static final int RINGS = 3, LEGS = 6;
    private static final float TURN = (float) (Math.PI * 2);
    private final boolean orrery;
    private final ModelPart figure, body, heart;
    private final ModelPart[] moving;

    public AncientBossModel(ModelPart root, boolean orrery) {
        super(root);
        this.orrery = orrery;
        figure = root.getChild("figure");
        body = figure.getChild("body");
        heart = body.getChild("heart");
        moving = new ModelPart[orrery ? RINGS : LEGS];
        for (int i = 0; i < moving.length; i++)
            moving[i] = orrery ? body.getChild("ring" + i) : figure.getChild("leg" + i);
    }

    public static LayerDefinition orreryLayer() {
        var mesh = new MeshDefinition();
        var figure = pivot(mesh.getRoot(), "figure", 0, 24, 0);
        var body = pivot(figure, "body", 0, -49, 0);
        var heart = body.addOrReplaceChild(
                "heart", CubeListBuilder.create(), PartPose.offsetAndRotation(0, 0, 0, .39f, .68f, .18f));
        piece(heart, "sun", SUN, -8, -8, -8, 16, 16, 16);
        piece(heart, "longitude", GOLD, -12, -4, -4, 24, 8, 8);
        piece(heart, "meridian", GOLD, -4, -12, -4, 8, 24, 8);
        piece(heart, "depth", GOLD, -4, -4, -12, 8, 8, 24);
        piece(heart, "star_x", SUN, -14, -1.5f, -1.5f, 28, 3, 3);
        piece(heart, "star_y", SUN, -1.5f, -14, -1.5f, 3, 28, 3);
        piece(heart, "star_z", SUN, -1.5f, -1.5f, -14, 3, 3, 28);
        for (int ring = 0; ring < RINGS; ring++) {
            var hoop = pivot(body, "ring" + ring, 0, 0, 0);
            float radius = 32 + ring * 3.5f;
            float length = (float) (2 * radius * Math.tan(Math.PI / 12)) + 1;
            for (int spoke = 0; spoke < 12; spoke++) {
                float angle = spoke * TURN / 12;
                var bar = hoop.addOrReplaceChild(
                        "bar" + spoke,
                        CubeListBuilder.create(),
                        PartPose.offsetAndRotation(
                                (float) Math.sin(angle) * radius, (float) Math.cos(angle) * radius, 0, 0, 0, -angle));
                piece(bar, "metal", ring == 1 ? IRON : BRASS, -length / 2, -2.2f, -2.25f, length, 4.4f, 4.5f);
                piece(bar, "rim", GOLD, -length / 2, 1.4f, -1, length, 1.4f, 2);
                if (spoke % 3 == 0) {
                    piece(bar, "socket", GOLD, -4, -4, -4, 8, 8, 8);
                    piece(bar, "lens", ring == 1 ? SOUL : SUN, -2.5f, -2.5f, -5, 5, 5, 10);
                    piece(bar, "fin", BRASS, -1.2f, 4, -1.2f, 2.4f, 6, 2.4f);
                }
            }
        }
        return LayerDefinition.create(mesh, 1280, 256);
    }

    public static LayerDefinition mausoleumLayer() {
        var mesh = new MeshDefinition();
        var figure = pivot(mesh.getRoot(), "figure", 0, 24, 0);
        var body = pivot(figure, "body", 0, -41, 0);
        piece(body, "basement", STONE, -39, -3, -33, 78, 13, 66);
        piece(body, "skirting", TRIM, -41, 4, -35, 82, 3, 70);
        piece(body, "foundation", IRON, -34, 9, -27, 68, 4, 54);
        piece(body, "rear_wall", STONE, -31, -33, 21, 62, 32, 7);
        for (int side : new int[] {-1, 1}) {
            float column = side < 0 ? -36 : 28;
            var wing = pivot(body, "wing" + side, 0, 0, 0);
            piece(wing, "wall", STONE, column, -32, -27, 8, 32, 54);
            piece(wing, "panel", TRIM, column + 2, -26, -15, 7, 21, 31);
            piece(wing, "pilaster", IVORY, side * 24 - 4, -35, -31, 8, 33, 8);
            piece(wing, "capital", BRASS, side * 24 - 6, -36, -33, 12, 5, 12);
            piece(wing, "grave_lamp", SOUL, side * 24 - 2, -22, -33, 4, 11, 2);
            var fin = wing.addOrReplaceChild(
                    "buttress",
                    CubeListBuilder.create(),
                    PartPose.offsetAndRotation(side * 36, -18, 13, 0, 0, side * .30f));
            piece(fin, "brace", STONE, -3, -15, -6, 6, 32, 12);
            piece(wing, "spire", TRIM, side * 27 - 5, -51, 20, 10, 17, 10);
            piece(wing, "spire_tip", SOUL, side * 27 - 1.5f, -55, 23, 3, 5, 3);
        }
        piece(body, "lintel", IVORY, -29, -38, -32, 58, 8, 8);
        for (int step = 0; step < 4; step++) {
            float width = 80 - step * 13;
            piece(body, "course" + step, step == 0 ? TRIM : STONE, -width / 2, -39 - step * 4, -35, width, 4, 70);
        }
        piece(body, "ridge", BRASS, -8, -55, -34, 16, 4, 68);
        piece(body, "door_shadow", IRON, -18, -29, -23, 36, 28, 3);
        piece(body, "door_lintel", SOUL, -16, -27, -24, 32, 3, 1);
        piece(body, "door_left", SOUL, -17, -24, -24, 3, 21, 1);
        piece(body, "door_right", SOUL, 14, -24, -24, 3, 21, 1);
        piece(body, "door_rift", SOUL, -5, -19, -25, 10, 16, 2);
        var bell = pivot(body, "heart", 0, -35, -35);
        piece(bell, "hook", IRON, -2, -1, -2, 4, 8, 4);
        piece(bell, "crown", GOLD, -5, 5, -5, 10, 4, 10);
        piece(bell, "bowl", BRASS, -8, 8, -8, 16, 11, 16);
        piece(bell, "rim", GOLD, -10, 17, -10, 20, 4, 20);
        piece(bell, "clapper", SOUL, -2, 19, -2, 4, 6, 4);
        for (int i = 0; i < LEGS; i++) {
            int side = i % 2 == 0 ? -1 : 1;
            var leg = pivot(figure, "leg" + i, side * 32, -34, (i / 2 - 1) * 22);
            piece(leg, "hip", TRIM, -7, -5, -7, 14, 10, 14);
            piece(leg, "thigh", STONE, -5, 0, -5, 10, 19, 10);
            var shin = pivot(leg, "shin", side * 3, 18, 0);
            piece(shin, "joint", BRASS, -6, -3, -6, 12, 8, 12);
            piece(shin, "pillar", STONE, -5, 3, -5, 10, 12, 10);
            piece(shin, "foot", TRIM, -7, 12, -9, 14, 4, 16);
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
        if (orrery) {
            body.y += (float) Math.sin(time * .1f) * 1.9f;
            heart.yRot += time * .036f;
            heart.zRot += time * .022f;
            moving[0].yRot = time * .021f;
            moving[0].zRot = time * .055f;
            moving[1].xRot = 1.14f + time * .016f;
            moving[1].zRot = -time * .036f;
            moving[2].yRot = 1.18f - time * .028f;
            moving[2].zRot = time * .028f;
        } else {
            float gait = state.walkAnimationPos * .72f, stride = Math.min(.88f, state.walkAnimationSpeed);
            body.y += (float) Math.sin(time * .09f) * .32f + (float) Math.cos(gait * 2) * stride * 1.2f;
            heart.xRot += (float) Math.sin(time * .17f) * (.105f + stride * .22f);
            for (int i = 0; i < LEGS; i++) {
                float swing = gait + (i % 2 == 0 ? 0 : (float) Math.PI) + i / 2 * 1.05f;
                moving[i].xRot = (float) Math.sin(swing) * stride * .48f;
                moving[i].getChild("shin").xRot = (float) Math.max(0, Math.cos(swing)) * stride * .49f;
            }
        }
    }
}
