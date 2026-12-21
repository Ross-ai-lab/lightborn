package lightborn.client;

import static net.minecraft.util.Mth.cos;
import static net.minecraft.util.Mth.sin;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * The three mythology Cosmic bosses' bodies (2026-12-22), in blocks, on the same numbers as their solid shapes on the
 * server: the World Turtle, Anansi and Balor's Eye. Atlases: 2048 by 768, twelve 512 by 256 tiles each, two pixels to
 * a block, from tools/make_myth_art.py.
 */
public final class MythCosmics {
    private MythCosmics() {}

    private static final float RAD = (float) Math.PI / 180, PI = (float) Math.PI, K = 2;

    static final MythRenderer.Look TURTLE = new MythRenderer.Look("world_turtle", 8, 24, 34, 0, 48, 80);
    static final MythRenderer.Look ANANSI = new MythRenderer.Look("anansi", 8, 24, 34, 0, 48, 24);
    static final MythRenderer.Look BALOR = new MythRenderer.Look("balors_eye", 8, 22, 34, 0, 40, 50);

    private static ModelKit kit() {
        return new ModelKit(K, 512, 256, 3);
    }

    // ---------------------------------------------------------------- The World Turtle

    /** The turtle that carries the world: a shell, four elephants, a disc of sea and land, and the mountain in its midst. */
    public static final class TurtleModel extends EntityModel<BossRenderState> {
        private static final int SHELL = 0,
                SKIN = 1,
                ELEPHANT = 2,
                CLOTH = 3,
                GOLD = 4,
                ROCK = 5,
                SEA = 6,
                LAND = 7,
                SNOW = 8,
                FALL = 9,
                IVORY = 10,
                LIGHT = 11;
        private final ModelPart body, neck, head, jaw, tail, sky, sun, moon;
        private final ModelPart[] legs, elephants, trunks = new ModelPart[4], tips = new ModelPart[4], falls;
        private final ModelPart[][] ears = new ModelPart[4][];

        public TurtleModel(ModelPart root) {
            super(root);
            var fig = root.getChild("figure");
            body = fig.getChild("body");
            neck = fig.getChild("neck");
            head = neck.getChild("head");
            jaw = head.getChild("jaw");
            tail = fig.getChild("tail");
            sky = body.getChild("sky");
            sun = sky.getChild("sun");
            moon = sky.getChild("moon");
            legs = ModelKit.many(fig, "leg", 4);
            elephants = ModelKit.many(body, "elephant", 4);
            falls = ModelKit.many(body, "fall", 16);
            for (int i = 0; i < 4; i++) {
                var eh = elephants[i].getChild("eh");
                trunks[i] = eh.getChild("trunk0");
                tips[i] = trunks[i].getChild("trunk1");
                ears[i] = ModelKit.many(eh, "ear", 2);
            }
        }

        public static LayerDefinition layer() {
            var m = kit();
            for (int i = 0; i < 4; i++) {
                int sx = i % 2 == 0 ? -1 : 1, sz = i < 2 ? -1 : 1;
                var leg = m.pivot(m.figure, "leg" + i, sx * 28, 25, sz * 26, 0, -sx * sz * .5, 0);
                m.box(leg, "thigh", SKIN, -8, -13, -8, 16, 15, 16);
                m.box(leg, "shin", SKIN, -6.6, -25, -6.6, 13.2, 13, 13.2);
                m.box(leg, "scute", SHELL, -8.6, -9, -8.6, 17.2, 4, 17.2);
                for (int c = 0; c < 4; c++) m.box(leg, "nail" + c, IVORY, -6.4 + c * 3.4, -25, -9, 2.6, 4, 3.4);
            }
            var body = m.pivot(m.figure, "body", 0, 22, 0);
            // The shell: a rim, a dome in two steps, and great plates standing off it.
            m.disc(body, "plastron", IVORY, 35, -2.6, 3, 8);
            m.disc(body, "rim", SHELL, 41, 0, 5, 8);
            m.disc(body, "shell", SHELL, 40, 4.6, 7.1, 8);
            m.disc(body, "dome", SHELL, 31, 11.6, 8.1, 8);
            for (int i = 0; i < 16; i++) {
                var plate = m.pivot(body, "plate" + i, 0, 0, 0, 0, (i + .5) * PI / 8, 0);
                m.box(plate, "skirt", SHELL, -6, 1.4, -43, 12, 4.4, 5);
                if (i % 2 == 0) m.box(plate, "scute", SHELL, -9, 9, -37.4, 18, 4, 9);
            }
            // Four elephants stand on it, one to each quarter, with the world on their backs.
            for (int i = 0; i < 4; i++) elephant(m, body, i);
            m.disc(body, "under", ROCK, 40, 36.4, 3.2, 8);
            m.disc(body, "under2", ROCK, 26, 33, 4, 6);
            m.disc(body, "disc", ROCK, 45.4, 39, 5, 8);
            m.disc(body, "sea", SEA, 46, 43.6, 1.2, 8);
            m.disc(body, "shore", GOLD, 35.4, 44.4, 1.4, 8);
            m.disc(body, "land", LAND, 34, 44.8, 2.1, 8);
            // Hills, woods and a few white towns.
            for (int i = 0; i < 18; i++) {
                double a = i * 2.399, r = 17.5 + i % 5 * 3.2;
                var hill = m.pivot(body, "hill" + i, Math.cos(a) * r, 46.9, Math.sin(a) * r, 0, a, 0);
                double w = 3.4 + i % 3 * 1.6;
                m.box(hill, "a", LAND, -w, 0, -w * .8, w * 2, 1.8 + i % 3, w * 1.6);
                if (i % 3 == 0) {
                    m.box(hill, "town", SNOW, -1.4, 2, -1.4, 2.8, 2.4, 2.8);
                    m.box(hill, "roof", GOLD, -1.7, 4.2, -1.7, 3.4, .9, 3.4);
                    m.box(hill, "spire", GOLD, -.4, 5, -.4, .8, 2.2, .8);
                } else
                    for (int k = 0; k < 3; k++)
                        m.box(
                                hill,
                                "wood" + k,
                                LAND,
                                -w + k * 2.2,
                                1.8 + i % 3,
                                -1 + k % 2 * 1.6,
                                1.9,
                                2.6 + k % 2,
                                1.9);
            }
            // The mountain at the middle of the world: terraces of rock, snow, and a golden city on its peak.
            m.disc(body, "mount1", ROCK, 14.6, 46.6, 10.6, 4);
            m.disc(body, "mount2", ROCK, 10.4, 57, 11.2, 4);
            m.disc(body, "mount3", ROCK, 6.9, 68, 11.2, 4);
            m.disc(body, "snow3", SNOW, 7.3, 75.8, 3.5, 4);
            m.disc(body, "mount4", SNOW, 4.2, 79, 11.2, 4);
            for (int i = 0; i < 8; i++) {
                var spur = m.pivot(body, "spur" + i, 0, 46.8, 0, 0, i * PI / 4 + .3, 0);
                m.box(spur, "a", ROCK, -2.4, 0, -17.4 - i % 2 * 2, 4.8, 6 + i % 3 * 2, 6);
                m.box(spur, "b", ROCK, -1.8, 10, -12.6, 3.6, 7 + i % 3, 4);
                m.box(spur, "cap", SNOW, -1.9, 17 + i % 3, -12.8, 3.8, .9, 4.2);
            }
            m.box(body, "city", GOLD, -3, 90, -3, 6, 3, 6);
            for (int cx : new int[] {-1, 1})
                for (int cz : new int[] {-1, 1})
                    m.box(body, "tower" + cx + cz, GOLD, cx * 2.6 - .7, 92, cz * 2.6 - .7, 1.4, 4, 1.4);
            m.box(body, "palace", GOLD, -1.7, 93, -1.7, 3.4, 4, 3.4);
            m.box(body, "beacon", LIGHT, -.9, 97, -.9, 1.8, 4.4, 1.8);
            // The sea pours off the rim and is mist before it reaches the shell.
            for (int i = 0; i < 16; i++) {
                double len = 15 + i * 7 % 5 * 3;
                var fall = m.pivot(body, "fall" + i, 0, 44.4, 0, 0, (i + .5) * PI / 8, 0);
                var sheet = m.pivot(fall, "sheet", 0, 0, -45.6);
                m.box(sheet, "water", FALL, -5.6 + i % 3, -len, -.7, 9.6 - i % 3 * 1.4, len, .8);
                m.box(sheet, "foam", SNOW, -5.4 + i % 3, -.6, -.9, 9.2 - i % 3 * 1.4, 1.2, 1.6);
            }
            var sky = m.pivot(body, "sky", 0, 76, 0, .22, 0, 0);
            var sun = m.pivot(sky, "sun", 0, 0, -56);
            m.box(sun, "a", LIGHT, -4, -4, -4, 8, 8, 8);
            m.box(sun, "b", LIGHT, -5, -2.6, -2.6, 10, 5.2, 5.2);
            m.box(sun, "c", LIGHT, -2.6, -5, -2.6, 5.2, 10, 5.2);
            m.box(sun, "d", LIGHT, -2.6, -2.6, -5, 5.2, 5.2, 10);
            var moon = m.pivot(sky, "moon", 0, 0, 56);
            m.box(moon, "a", SNOW, -3, -3, -3, 6, 6, 6);
            m.box(moon, "b", SNOW, -3.7, -2, -2, 7.4, 4, 4);
            m.box(moon, "c", SNOW, -2, -3.7, -2, 4, 7.4, 4);

            var neck = m.pivot(m.figure, "neck", 0, 31, -34);
            m.box(neck, "root", SKIN, -10, -9, -8, 20, 16, 12);
            m.box(neck, "stalk", SKIN, -7.4, -7.6, -16, 14.8, 13.6, 14);
            for (int i = 0; i < 3; i++)
                m.box(neck, "fold" + i, SKIN, -8.2 + i * .3, -8.2, -13.6 + i * 4, 16.4 - i * .6, 14.8, 1.6);
            var head = m.pivot(neck, "head", 0, 1, -14.5);
            m.box(head, "skull", SKIN, -8.6, -4, -13, 17.2, 13, 14);
            m.box(head, "crown", SHELL, -7, 8.6, -11.4, 14, 2.6, 11.4);
            m.box(head, "cheek", SKIN, -9.4, -2.4, -9, 18.8, 6.4, 9);
            m.box(head, "beak", IVORY, -6.4, -3.4, -18, 12.8, 9, 6);
            m.box(head, "hook", IVORY, -3, -6, -19.2, 6, 7, 3);
            for (int s : new int[] {-1, 1}) {
                m.box(head, "eye" + s, LIGHT, s < 0 ? -9.2 : 6.6, 3.6, -11.4, 2.6, 2.6, 3.4);
                m.box(head, "lid" + s, SKIN, s < 0 ? -9.8 : 6.4, 6, -12, 3.4, 1.8, 4.8);
                m.box(head, "nostril" + s, SKIN, s * 2.4 - .6, 3.8, -18.3, 1.2, .8, .6);
                for (int i = 0; i < 4; i++) // an old one's whiskers of weed
                m.box(head, "weed" + s + i, LAND, s * (3 + i * 1.8), -13 + i, -10 + i * 2.4, .4, 10 - i, 2);
            }
            var jaw = m.pivot(head, "jaw", 0, -3.6, -3);
            m.box(jaw, "bone", SKIN, -6.8, -3.4, -11, 13.6, 3.4, 12);
            m.box(jaw, "beak", IVORY, -5.2, -3, -14.4, 10.4, 2.8, 4);
            var tail = m.pivot(m.figure, "tail", 0, 26, 38, -.35, 0, 0);
            m.box(tail, "a", SKIN, -4, -4, 0, 8, 7, 11);
            m.box(tail, "b", SKIN, -2.4, -3, 10, 4.8, 4.6, 9);
            m.box(tail, "c", IVORY, -1, -2, 18, 2, 2.4, 5);
            return m.bake();
        }

        private static void elephant(ModelKit m, PartDefinition body, int i) {
            double a = i * Math.PI / 2;
            var e = m.pivot(body, "elephant" + i, -Math.sin(a) * 22, 19.6, -Math.cos(a) * 22, 0, a, 0);
            for (int sx : new int[] {-1, 1})
                for (int sz : new int[] {-1, 1}) {
                    m.box(e, "leg" + sx + sz, ELEPHANT, sx * 3.6 - 1.9, 0, sz * 5 - 1.9, 3.8, 9, 3.8);
                    m.box(e, "anklet" + sx + sz, GOLD, sx * 3.6 - 2.1, 1.6, sz * 5 - 2.1, 4.2, .9, 4.2);
                }
            m.box(e, "barrel", ELEPHANT, -6, 7.4, -8, 12, 9.4, 16);
            m.box(e, "cloth", CLOTH, -6.3, 9, -5.4, 12.6, 8.1, 10.8);
            m.box(e, "fringe", GOLD, -6.5, 8.4, -5.6, 13, .9, 11.2);
            m.box(e, "howdah", GOLD, -5, 16.6, -5, 10, .9, 10);
            m.box(e, "tail", ELEPHANT, -.4, 6, 8, .8, 7, .8);
            var eh = m.pivot(e, "eh", 0, 14, -8);
            m.box(eh, "skull", ELEPHANT, -4, -4, -5.6, 8, 8, 7);
            m.box(eh, "cap", CLOTH, -4.2, 2.4, -5.8, 8.4, 2, 6);
            m.box(eh, "jewel", LIGHT, -.8, 1.4, -6.1, 1.6, 1.6, .5);
            for (int s : new int[] {-1, 1}) {
                m.box(eh, "eye" + s, LIGHT, s < 0 ? -4.2 : 3.6, -.2, -4.8, .6, .9, 1);
                var ear = m.pivot(eh, "ear" + (s < 0 ? 0 : 1), s * 3.8, 1.6, -1.4);
                m.box(ear, "flap", ELEPHANT, s < 0 ? -6.2 : 0, -6, -.4, 6.2, 8, .7);
                var tusk = m.pivot(eh, "tusk" + s, s * 2.4, -3, -5.2, .8, 0, 0);
                m.box(tusk, "a", IVORY, -.55, -.55, -4.4, 1.1, 1.1, 5);
                var point = m.pivot(tusk, "point", 0, 0, -4.2, -.8, 0, 0);
                m.box(point, "b", IVORY, -.4, -.4, -3.4, .8, .8, 3.6);
            }
            PartDefinition at = eh;
            for (int k = 0; k < 4; k++) {
                at = m.pivot(at, "trunk" + k, 0, k == 0 ? -1.4 : -3.6, k == 0 ? -5 : 0, k == 0 ? -.5 : -.12, 0, 0);
                double w = 2.8 - k * .45;
                m.box(at, "t", ELEPHANT, -w / 2, -3.9, -w / 2, w, 4.2, w);
            }
        }

        @Override
        public void setupAnim(BossRenderState s) {
            super.setupAnim(s);
            float t = s.ageInTicks, gait = s.walkAnimationPos * .1f, stride = Math.min(1, s.walkAnimationSpeed);
            for (int i = 0; i < 4; i++) {
                float a = gait + (i == 0 || i == 3 ? 0 : PI);
                legs[i].xRot = sin(a) * stride * .3f;
                legs[i].y -= Math.max(0, cos(a)) * stride * 3 * K;
            }
            float ram = s.off ? s.arc(9, -15) : 0, slam = s.off ? 0 : s.arc(-.3f, .3f);
            neck.z += (ram + sin(t * .02f)) * K;
            neck.xRot = sin(t * .022f) * .05f + slam;
            head.xRot = sin(t * .022f + 1) * .05f - slam * .6f;
            neck.yRot = s.yRot * RAD * .2f;
            head.yRot = s.yRot * RAD * .2f;
            jaw.xRot = .04f + Math.max(0, sin(t * .02f)) * .08f + s.strike * (1 - s.strike) * 1.4f;
            if (!s.off && s.strike > 0) {
                float rise = Math.max(0, s.arc(1, 0));
                legs[0].y -= rise * 8 * K;
                legs[1].y -= rise * 8 * K;
                legs[0].xRot -= rise * .4f;
                legs[1].xRot -= rise * .4f;
            }
            tail.yRot = sin(t * .04f) * .2f;
            sky.yRot = t * .006f;
            sun.yRot = -t * .02f;
            moon.yRot = t * .02f;
            for (int i = 0; i < 4; i++) {
                float p = t * .05f + i * 1.6f;
                trunks[i].xRot += sin(p) * .14f;
                trunks[i].zRot = sin(p * .7f) * .16f;
                tips[i].xRot += sin(p + 1) * .16f;
                float flap = .35f + Math.max(0, sin(p * .8f)) * .35f;
                ears[i][0].yRot = -flap;
                ears[i][1].yRot = flap;
            }
            for (int i = 0; i < 16; i++) falls[i].getChild("sheet").yScale = 1 + sin(t * .16f + i * 2.1f) * .07f;
        }
    }

    // ---------------------------------------------------------------- Anansi

    /** The spider who owns every story: woven gold from head to foot, a mask for a face, and the box on his back. */
    public static final class AnansiModel extends EntityModel<BossRenderState> {
        private static final int KENTE = 0,
                BLACK = 1,
                GOLD = 2,
                EYE = 3,
                CLOTH = 4,
                WOOD = 5,
                MASK = 6,
                SILK = 7,
                STORY = 8,
                TALON = 9,
                BEAD = 10,
                FUR = 11;
        private static final float[] SPLAY = {.85f, .3f, -.25f, -.8f};
        private final ModelPart body, belly, head, lid, stories, spinner;
        private final ModelPart[] hips,
                femurs = new ModelPart[8],
                tibias = new ModelPart[8],
                fangs,
                palps,
                sheets,
                beads;

        public AnansiModel(ModelPart root) {
            super(root);
            var fig = root.getChild("figure");
            body = fig.getChild("body");
            belly = body.getChild("belly");
            head = body.getChild("head");
            lid = belly.getChild("box").getChild("lid");
            stories = belly.getChild("box").getChild("stories");
            spinner = belly.getChild("spinner");
            hips = ModelKit.many(fig, "hip", 8);
            for (int i = 0; i < 8; i++) {
                femurs[i] = hips[i].getChild("femur");
                tibias[i] = femurs[i].getChild("tibia");
            }
            fangs = ModelKit.many(head, "fang", 2);
            palps = ModelKit.many(head, "palp", 2);
            sheets = ModelKit.many(stories, "sheet", 6);
            beads = ModelKit.many(belly, "tassel", 10);
        }

        public static LayerDefinition layer() {
            var m = kit();
            for (int i = 0; i < 8; i++) {
                int s = i < 4 ? -1 : 1, n = i % 4;
                var hip = m.pivot(m.figure, "hip" + i, s * 10, 40, -16 + 6 * n, 0, s * SPLAY[n], 0);
                m.box(hip, "coxa", FUR, -3, -3, -3, 6, 6, 6);
                var femur = m.pivot(hip, "femur", 0, 0, 0, 0, 0, s * .75);
                m.box(femur, "a", BLACK, -2.4, 0, -2.4, 4.8, 25, 4.8);
                for (int b = 0; b < 4; b++)
                    m.box(femur, "band" + b, b % 2 == 0 ? KENTE : GOLD, -2.8, 4 + b * 5.4, -2.8, 5.6, 2.4, 5.6);
                m.box(femur, "knee", GOLD, -3.1, 23.4, -3.1, 6.2, 5, 6.2);
                m.box(femur, "spike", TALON, -.7, 28, -.7, 1.4, 4, 1.4);
                var tibia = m.pivot(femur, "tibia", 0, 26, 0, 0, 0, s * 2.076);
                m.box(tibia, "a", BLACK, -1.9, 0, -1.9, 3.8, 34, 3.8);
                m.box(tibia, "b", BLACK, -1.4, 33, -1.4, 2.8, 25, 2.8);
                for (int b = 0; b < 5; b++)
                    m.box(tibia, "band" + b, b % 2 == 0 ? KENTE : GOLD, -2.3, 5 + b * 6, -2.3, 4.6, 2.2, 4.6);
                m.box(tibia, "cuff", GOLD, -2, 43, -2, 4, 3, 4);
                m.box(tibia, "claw", TALON, -.8, 57, -.8, 1.6, 5.4, 1.6);
                for (int h = 0; h < 4; h++)
                    m.box(tibia, "hair" + h, FUR, s < 0 ? 1.6 : -3.6, 10 + h * 9, -.3, 2, 3.4, .6);
            }
            var body = m.pivot(m.figure, "body", 0, 40, -10);
            m.box(body, "thorax", FUR, -11, -7.4, -9.6, 22, 13, 19.4);
            m.box(body, "thorax_top", KENTE, -9, 5.2, -8, 18, 2.8, 16);
            m.box(body, "thorax_side", GOLD, -11.5, -2, -6, 23, 3, 12);
            m.box(body, "thorax_low", BLACK, -8, -8.6, -7.6, 16, 2, 15);
            m.box(body, "waist", BLACK, -4, -4, 9, 8, 7, 7);
            var belly = m.pivot(body, "belly", 0, 0, 13);
            m.box(belly, "core", FUR, -16, -7.6, 3.6, 32, 20, 29);
            m.box(belly, "front", FUR, -12.6, -5.6, .4, 25.2, 17, 5);
            m.box(belly, "back", FUR, -12, -5, 31.6, 24, 16, 5);
            m.box(belly, "low", BLACK, -11, -9.8, 7, 22, 3, 22);
            // The kente: strips of woven gold, green and red laid over his back.
            m.box(belly, "cloth", KENTE, -16.4, 12, 1.6, 32.8, 4.2, 33);
            m.box(belly, "cloth_top", KENTE, -12, 16, 5, 24, 5, 26);
            for (int s : new int[] {-1, 1}) {
                m.box(belly, "drape" + s, KENTE, s < 0 ? -16.7 : 16, -2.4, 5, .7, 15.6, 26);
                m.box(belly, "hem" + s, GOLD, s < 0 ? -17 : 15.9, -3.6, 4.6, 1.1, 1.6, 26.8);
            }
            for (int i = 0; i < 10; i++) {
                int s = i < 5 ? -1 : 1;
                var tassel = m.pivot(belly, "tassel" + i, s * 16.6, -3.6, 7 + i % 5 * 5.6);
                m.box(tassel, "cord", GOLD, -.25, -3, -.25, .5, 3, .5);
                m.box(tassel, "bead", BEAD, -.9, -4.8, -.9, 1.8, 2, 1.8);
                m.box(tassel, "fringe", CLOTH, -.7, -8, -.7, 1.4, 3.4, 1.4);
            }
            var spinner = m.pivot(belly, "spinner", 0, -2, 35.6);
            m.box(spinner, "a", GOLD, -3, -2, 0, 6, 5, 3);
            for (int s : new int[] {-1, 1}) m.box(spinner, "b" + s, BLACK, s * 1.7 - .8, -1.4, 2.6, 1.6, 2.6, 3.4);
            // The box of stories, won from the sky: its lid opens when he tells one.
            var box = m.pivot(belly, "box", 0, 21, 17);
            m.box(box, "chest", WOOD, -5.4, 0, -4.6, 10.8, 5.6, 9.2);
            m.box(box, "foot", GOLD, -5.8, -.3, -5, 11.6, 1.2, 10);
            m.box(box, "band", GOLD, -5.7, 4.4, -4.9, 11.4, 1, 9.8);
            for (int s : new int[] {-1, 1}) m.box(box, "strap" + s, GOLD, s * 3.4 - .6, 0, -4.9, 1.2, 5.4, 9.8);
            m.box(box, "glow", STORY, -4.8, 5, -4, 9.6, .7, 8);
            m.box(box, "lock", GOLD, -1, 2.6, -5.5, 2, 2.4, 1);
            var lid = m.pivot(box, "lid", 0, 5.4, 4.6);
            m.box(lid, "top", WOOD, -5.6, 0, -9.4, 11.2, 2.2, 9.6);
            m.box(lid, "crest", WOOD, -4.6, 2, -8.2, 9.2, .9, 7.2);
            for (int s : new int[] {-1, 1}) m.box(lid, "strap" + s, GOLD, s * 3.4 - .7, .1, -9.7, 1.4, 2.4, 10);
            var stories = m.pivot(box, "stories", 0, 6, 0);
            for (int i = 0; i < 6; i++) {
                var sheet = m.pivot(stories, "sheet" + i, 0, 0, 0, 0, i * PI / 3, 0);
                m.box(sheet, "page", STORY, -1.4, 0, -5.4, 2.8, 3.6, .2);
            }
            // The face: a carved gold mask with eight eyes, a beaded crest, fangs under it.
            var head = m.pivot(body, "head", 0, -2, -10);
            m.box(head, "skull", FUR, -7.6, -6, -8, 15.2, 13, 9);
            m.box(head, "mask", MASK, -6.6, -7, -10.4, 13.2, 14.4, 2.8);
            m.box(head, "mask_brow", GOLD, -7.4, 2.4, -11, 14.8, 1.5, 3.2);
            m.box(head, "mask_nose", MASK, -1, -4, -11.8, 2, 6.6, 1.8);
            m.box(head, "mask_mouth", GOLD, -2.6, -5.8, -11.2, 5.2, 1.6, 1.2);
            m.box(head, "crest", KENTE, -5.4, 7.2, -10, 10.8, 3, 6);
            for (int i = 0; i < 7; i++)
                m.box(
                        head,
                        "comb" + i,
                        i % 2 == 0 ? GOLD : BEAD,
                        -4.9 + i * 1.5,
                        10,
                        -9.4,
                        .9,
                        3.4 - Math.abs(i - 3) * .5,
                        1.6);
            double[][] eyes = {{3, -.4, 2.6}, {5.4, .4, 1.7}, {2.3, 4.6, 1.9}, {5, 4.8, 1.5}};
            for (int s : new int[] {-1, 1}) {
                for (int i = 0; i < 4; i++) {
                    double w = eyes[i][2];
                    m.box(
                            head,
                            "rim" + s + i,
                            GOLD,
                            s * eyes[i][0] - w / 2 - .3,
                            eyes[i][1] - .3,
                            -11.2,
                            w + .6,
                            w + .6,
                            1);
                    m.box(head, "eye" + s + i, EYE, s * eyes[i][0] - w / 2, eyes[i][1], -11.6, w, w, 1);
                }
                m.box(head, "earring" + s, BEAD, s < 0 ? -8.8 : 7.4, -4.6, -8.4, 1.4, 5, 1.4);
                var fang = m.pivot(head, "fang" + (s < 0 ? 0 : 1), s * 3, -6, -7);
                m.box(fang, "root", FUR, -1.7, -4, -2, 3.4, 5, 4);
                m.box(fang, "tip", TALON, -.8, -8.6, -1.4, 1.6, 5, 1.8);
                var palp = m.pivot(head, "palp" + (s < 0 ? 0 : 1), s * 6.8, -4, -7, -.9, 0, 0);
                m.box(palp, "a", BLACK, -1, -9, -1, 2, 10, 2);
                m.box(palp, "band", GOLD, -1.3, -6, -1.3, 2.6, 1.6, 2.6);
                m.box(palp, "hand", KENTE, -1.4, -11.4, -1.4, 2.8, 3, 2.8);
            }
            return m.bake();
        }

        @Override
        public void setupAnim(BossRenderState s) {
            super.setupAnim(s);
            float t = s.ageInTicks, gait = s.walkAnimationPos * .13f, stride = Math.min(1, s.walkAnimationSpeed);
            float rear = s.off ? 0 : s.arc(-.16f, .1f);
            for (int i = 0; i < 8; i++) {
                int side = i < 4 ? -1 : 1, n = i % 4;
                // Two sets of four, stepping in turn, as spiders do.
                float a = gait + ((n + (side < 0 ? 0 : 1)) % 2 == 0 ? 0 : PI);
                float lift = Math.max(0, cos(a)) * stride;
                hips[i].yRot += side * sin(a) * stride * .16f;
                femurs[i].zRot -= side * lift * .16f;
                tibias[i].zRot += side * lift * .1f;
                if (n == 0 && !s.off && s.strike > 0) {
                    // The front pair rises high and stabs down.
                    float up = Math.max(0, s.arc(1, 0));
                    femurs[i].zRot -= side * up * .5f;
                    tibias[i].zRot -= side * up * .7f;
                    hips[i].yRot += side * up * .4f;
                }
                femurs[i].zRot += side * sin(t * .03f + i) * .008f;
            }
            body.y += sin(t * .035f) * .5f * K;
            body.xRot = rear * .4f;
            belly.xRot = sin(t * .035f) * .012f - rear * .3f;
            head.yRot = s.yRot * RAD * .3f;
            head.xRot = s.xRot * RAD * .2f + rear;
            for (int i = 0; i < 2; i++) {
                int side = i == 0 ? -1 : 1;
                fangs[i].zRot = side * (.08f + Math.max(0, sin(t * .08f)) * .16f);
                palps[i].xRot += sin(t * .09f + i * PI) * .2f;
            }
            for (int i = 0; i < 10; i++) {
                beads[i].zRot = sin(t * .06f + i) * .16f;
                beads[i].xRot = sin(t * .05f + i * 1.4f) * .14f + stride * .1f;
            }
            float open = s.off ? Math.min(1, 6 * s.strike * (1 - s.strike)) : Math.max(0, sin(t * .02f) - .8f) * .6f;
            lid.xRot = -open * 1.9f;
            stories.visible = open > .1f;
            stories.yRot = t * .06f;
            stories.y -= open * 6 * K;
            for (int i = 0; i < 6; i++) {
                sheets[i].xRot = sin(t * .12f + i) * .3f;
                sheets[i].y -= sin(t * .09f + i * 1.9f) * 1.6f * K;
            }
            spinner.xRot = sin(t * .05f) * .2f;
        }
    }

    // ---------------------------------------------------------------- Balor's Eye

    /** An eye that burns what it looks at, hung in a ring of standing stones, its iron lids hauled up on hooks. */
    public static final class BalorModel extends EntityModel<BossRenderState> {
        private static final int STONE = 0,
                MOSS = 1,
                WHITE = 2,
                IRIS = 3,
                PUPIL = 4,
                IRON = 5,
                CHAIN = 6,
                FIRE = 7,
                SPIRAL = 8,
                BRONZE = 9,
                TURF = 10,
                VEIN = 11;
        private final ModelPart ball, upper, lower, crown;
        private final ModelPart[] stones, caps, hooks, embers;

        public BalorModel(ModelPart root) {
            super(root);
            var fig = root.getChild("figure");
            ball = fig.getChild("ball");
            upper = fig.getChild("upper");
            lower = fig.getChild("lower");
            crown = fig.getChild("crown");
            stones = ModelKit.many(fig, "stone", 8);
            caps = ModelKit.many(fig, "cap", 8);
            hooks = ModelKit.many(crown, "hook", 4);
            embers = ModelKit.many(fig, "ember", 12);
        }

        public static LayerDefinition layer() {
            var m = kit();
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4;
                // Each stone faces the middle; no two are cut alike.
                var stone =
                        m.pivot(m.figure, "stone" + i, Math.cos(a) * 27, 0, Math.sin(a) * 27, 0, -a + Math.PI / 2, 0);
                double w = 7.4 + i % 3 * .6;
                m.box(stone, "foot", TURF, -w / 2 - 1, 0, -4.6, w + 2, 2, 9.2);
                m.box(stone, "low", STONE, -w / 2, 1, -3.7, w, 14, 7.4);
                m.box(stone, "mid", STONE, -w / 2 + .4, 14.6, -3.4, w - .8, 13, 6.8);
                m.box(stone, "top", STONE, -w / 2 + .8, 27.4, -3.1, w - 1.6, 9, 6.2);
                m.box(stone, "chip", STONE, i % 2 == 0 ? -w / 2 - .8 : w / 2 - 1, 7, -2.4, 1.8, 9 + i % 3 * 2, 4.8);
                m.box(stone, "moss", MOSS, -w / 2 - .15, 1.6, -3.9, w + .3, 5 + i % 3 * 2, 7.8);
                // Carved spirals, lit from inside, on the faces in and out.
                for (int s : new int[] {-1, 1})
                    m.box(stone, "spiral" + s, SPIRAL, -2.6, 17 + i % 2 * 3, s < 0 ? -3.65 : 3.35, 5.2, 5.2, .3);
                double mid = a + Math.PI / 8;
                var cap = m.pivot(
                        m.figure, "cap" + i, Math.cos(mid) * 25, 36, Math.sin(mid) * 25, 0, -mid + Math.PI / 2, 0);
                m.box(cap, "lintel", STONE, -10.6, 0, -4.4, 21.2, 4.6 + i % 2 * .1, 8.8);
                m.box(cap, "edge", STONE, -10.9, 1, -4.8, 21.8, 2.6, 9.6);
                m.box(cap, "turf", TURF, -10.4, 4.5, -4.2, 20.8, .55 + i % 2 * .06, 8.4);
                for (int k = 0; k < 4; k++)
                    m.box(
                            cap,
                            "hang" + k,
                            MOSS,
                            -8.6 + k * 4.6,
                            -3.4 - k % 2 * 2,
                            k % 2 == 0 ? -4.95 : 4.85,
                            2.2,
                            5 + k % 2 * 2,
                            .1);
            }
            // The eye itself.
            var ball = m.pivot(m.figure, "ball", 0, 59, 0);
            ball(m, ball, "white", WHITE, 10.4);
            for (int i = 0; i < 9; i++) {
                double a = i * .698;
                var vein = m.pivot(ball, "vein" + i, 0, 0, 0, 0, 0, a);
                m.box(vein, "a", VEIN, -.35, 5.6, -8.9, .7, 3.6, 1.6);
                m.box(vein, "b", VEIN, -.25, 8, -7.4, .5, 2.6, 3.4);
            }
            m.box(ball, "iris_a", IRIS, -5.8, -3.4, -11, 11.6, 6.8, 1.6);
            m.box(ball, "iris_b", IRIS, -3.4, -5.8, -11.04, 6.8, 11.6, 1.6);
            m.box(ball, "iris_c", IRIS, -4.8, -4.8, -11.08, 9.6, 9.6, 1.6);
            m.box(ball, "ring", FIRE, -3.3, -3.9, -11.3, 6.6, 7.8, 1);
            m.box(ball, "pupil", PUPIL, -1.1, -5, -11.6, 2.2, 10, 1);
            m.box(ball, "pupil_b", PUPIL, -1.8, -3, -11.55, 3.6, 6, 1);
            m.box(ball, "root", VEIN, -2.6, -2.6, 9, 5.2, 5.2, 5);
            for (int i = 0; i < 5; i++) {
                var nerve = m.pivot(ball, "nerve" + i, 0, 0, 13, .3 + i % 2 * .3, 0, i * 1.257);
                m.box(nerve, "a", VEIN, -.6, -.6, 0, 1.2, 1.2, 9);
            }
            // Two iron lids, plate over plate, turning about the eye's middle.
            for (int u : new int[] {1, -1}) {
                var lid = m.pivot(m.figure, u > 0 ? "upper" : "lower", 0, 59, 0);
                for (int i = 0; i < 4; i++) {
                    var plate = m.pivot(lid, "plate" + i, 0, 0, 0, -u * (.2 + i * .4), 0, 0);
                    double w = 9.6 - i * .5, r = 12 + i * .22;
                    m.box(plate, "iron", IRON, -w, -2.7, -r, w * 2, 5.4, .8);
                    m.box(plate, "rib", BRONZE, -w - .2, -u * 2.7 - .5, -r - .3, w * 2 + .4, 1, 1.2);
                    for (int s : new int[] {-1, 1}) {
                        var side = m.pivot(plate, "side" + s, s * (w - .2), 0, -r + .2, 0, -s * .82, 0);
                        m.box(side, "wing", IRON, s < 0 ? -5.6 : 0, -2.6, 0, 5.6, 5.2, .8);
                    }
                    for (int k = 0; k < 4; k++)
                        m.box(plate, "rivet" + k, BRONZE, -7.4 + k * 4.6, -.4, -r - .4, .9, .9, .6);
                }
                for (int k = 0; k < 9; k++) {
                    var lash = m.pivot(lid, "lash" + k, -7.6 + k * 1.9, u * .4, -12.2, u * .5, 0, 0);
                    m.box(lash, "spike", IRON, -.25, -.25, -2.6 + Math.abs(k - 4) * .25, .5, .5, 2.8);
                }
            }
            // A great iron ring over it, and four hooks on chains to hold the upper lid open.
            var crown = m.pivot(m.figure, "crown", 0, 88, 0);
            for (int i = 0; i < 12; i++) {
                var arc = m.pivot(crown, "arc" + i, 0, 0, 0, 0, i * Math.PI / 6, 0);
                m.box(arc, "bar", IRON, -3.8, -1, -14.4, 7.6, 2, 2);
                if (i % 3 == 0) m.box(arc, "knot", BRONZE, -1.4, -1.6, -15, 2.8, 3.2, 3.2);
            }
            for (int i = 0; i < 4; i++) {
                double a = Math.PI / 4 + i * Math.PI / 2;
                var hook = m.pivot(
                        crown,
                        "hook" + i,
                        Math.cos(a) * 13.4,
                        -1,
                        Math.sin(a) * 13.4,
                        Math.sin(a) * .26,
                        0,
                        -Math.cos(a) * -.26);
                for (int k = 0; k < 7; k++) {
                    m.box(hook, "link_a" + k, CHAIN, -.7, -2.6 - k * 2.5, -.25, 1.4, 1.9, .5);
                    m.box(hook, "link_b" + k, CHAIN, -.25, -3.8 - k * 2.5, -.7, .5, 1.9, 1.4);
                }
                m.box(hook, "shank", BRONZE, -.5, -22, -.5, 1, 4, 1);
                m.box(hook, "bend", BRONZE, -.5, -22.6, -2.4, 1, 1, 2.8);
                m.box(hook, "barb", BRONZE, -.4, -22, -2.6, .8, 2, .8);
                for (int k = 0; k < 6; k++) {
                    m.box(hook, "up_a" + k, CHAIN, -.7, .8 + k * 2.5, -.25, 1.4, 1.9, .5);
                    m.box(hook, "up_b" + k, CHAIN, -.25, 2 + k * 2.5, -.7, .5, 1.9, 1.4);
                }
            }
            for (int i = 0; i < 12; i++) {
                var ember = m.pivot(m.figure, "ember" + i, 0, 59, 0);
                double w = 1 + i % 3 * .5;
                m.box(ember, "coal", FIRE, -w / 2, -w / 2, -17 - i % 4 * 1.6, w, w, w);
            }
            return m.bake();
        }

        /** A ball out of boxes: the more they cross, the rounder. */
        private static void ball(ModelKit m, PartDefinition p, String name, int tile, double r) {
            double[][] parts = {
                {.96, .5, .5},
                {.5, .96, .5},
                {.5, .5, .96},
                {.8, .8, .46},
                {.8, .46, .8},
                {.46, .8, .8},
                {.68, .68, .68}
            };
            for (int i = 0; i < parts.length; i++) {
                double x = parts[i][0] * r, y = parts[i][1] * r, z = parts[i][2] * r;
                m.box(p, name + i, tile, -x, -y, -z, 2 * x, 2 * y, 2 * z);
            }
        }

        @Override
        public void setupAnim(BossRenderState s) {
            super.setupAnim(s);
            float t = s.ageInTicks, gait = s.walkAnimationPos * .12f, stride = Math.min(1, s.walkAnimationSpeed);
            for (int i = 0; i < 8; i++) {
                // The stones walk: each lifts out of the ground in its turn and thuds down.
                float a = gait * 2 - i * PI / 4;
                stones[i].y -= Math.max(0, sin(a)) * stride * 2.2f * K;
                stones[i].xRot = sin(a + 1) * stride * .05f;
                caps[i].y -= Math.max(0, sin(a - PI / 8)) * stride * .8f * K;
            }
            float bob = sin(t * .03f) * .6f * K;
            ball.y += bob;
            upper.y += bob;
            lower.y += bob;
            ball.yRot = s.yRot * RAD * .5f + sin(t * .021f) * .1f;
            ball.xRot = s.xRot * RAD * .4f + .12f + sin(t * .017f) * .06f;
            // At rest the lid hangs half shut; a gaze hauls it wide; the lids' own blow claps them together.
            float open = .62f + sin(t * .025f) * .08f;
            if (s.off) open += s.arc(.35f, -.8f);
            else if (s.strike > 0) open += Math.min(1, 5 * s.strike * (1 - s.strike)) * .62f;
            upper.xRot = -Math.max(-.15f, open);
            lower.xRot = Math.max(-.15f, open * .8f);
            crown.yRot = sin(t * .008f) * .3f;
            crown.y += sin(t * .03f + .5f) * .4f * K - (open - .62f) * 4 * K;
            for (int i = 0; i < 4; i++) {
                hooks[i].xRot += sin(t * .04f + i * 1.6f) * .03f;
                hooks[i].zRot += sin(t * .035f + i) * .03f;
            }
            for (int i = 0; i < 12; i++) {
                embers[i].y += bob;
                embers[i].yRot = t * (.02f + i % 3 * .006f) + i * 2.1f;
                embers[i].xRot = sin(t * .013f + i * 1.7f) * .8f;
            }
        }
    }
}
