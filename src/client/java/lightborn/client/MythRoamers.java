package lightborn.client;

import static net.minecraft.util.Mth.cos;
import static net.minecraft.util.Mth.sin;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;

/**
 * The three mythology roaming bosses' bodies (2026-12-22), in blocks: the Jackal Judge, the Thunder Drummer and the
 * Witch's Hut. Atlases: 1280 by 256, eight 320 by 128 tiles each, from tools/make_myth_art.py.
 */
public final class MythRoamers {
    private MythRoamers() {}

    private static final float RAD = (float) Math.PI / 180, PI = (float) Math.PI;

    static final MythRenderer.Look JUDGE = new MythRenderer.Look("jackal_judge", 1, 1.6f, 16, 1, 3, 2);
    static final MythRenderer.Look DRUMMER = new MythRenderer.Look("thunder_drummer", 1, 2, 16, .7f, 3, 2);
    static final MythRenderer.Look HUT = new MythRenderer.Look("witch_hut", 1, 2.2f, 16, .5f, 3, 4);

    private static ModelKit kit() {
        return new ModelKit(16, 320, 128, 2);
    }

    // ---------------------------------------------------------------- The Jackal Judge

    /** Black and gold, six and a half blocks to its ears: a crook sword in one hand, a pair of scales in the other. */
    public static final class JudgeModel extends EntityModel<BossRenderState> {
        private static final int ONYX = 0, GOLD = 1, LAPIS = 2, LINEN = 3, EYE = 4, HEART = 5, FEATHER = 6, WRAP = 7;
        private final ModelPart body, head, armL, armR, legL, legR, beam, panL, panR, cape;
        private final ModelPart[] wraps = new ModelPart[4];

        public JudgeModel(ModelPart root) {
            super(root);
            var fig = root.getChild("figure");
            legL = fig.getChild("leg_l");
            legR = fig.getChild("leg_r");
            body = fig.getChild("body");
            head = body.getChild("head");
            armL = body.getChild("arm_l");
            armR = body.getChild("arm_r");
            cape = body.getChild("cape");
            beam = armL.getChild("beam");
            panL = beam.getChild("pan_l");
            panR = beam.getChild("pan_r");
            for (int i = 0; i < 4; i++) wraps[i] = body.getChild("wrap" + i);
        }

        public static LayerDefinition layer() {
            var m = kit();
            for (int s : new int[] {-1, 1}) {
                var leg = m.pivot(m.figure, s < 0 ? "leg_r" : "leg_l", s * .42, 2.5, 0);
                m.box(leg, "thigh", ONYX, -.3, -1.2, -.32, .6, 1.3, .64);
                m.box(leg, "shin", ONYX, -.22, -2.4, -.2, .44, 1.3, .44);
                m.box(leg, "greave", GOLD, -.27, -2.2, -.3, .54, .7, .56);
                m.box(leg, "foot", ONYX, -.28, -2.5, -.7, .56, .24, 1.1);
            }
            var body = m.pivot(m.figure, "body", 0, 2.4, 0);
            m.box(body, "kilt", LINEN, -.86, -.95, -.52, 1.72, 1.15, 1.04);
            m.box(body, "apron", GOLD, -.3, -1.25, -.62, .6, 1.4, .12);
            m.box(body, "apron_in", LAPIS, -.18, -1.1, -.67, .36, 1.1, .08);
            m.box(body, "belt", GOLD, -.9, .12, -.56, 1.8, .2, 1.12);
            m.box(body, "waist", ONYX, -.62, .3, -.36, 1.24, .7, .72);
            m.box(body, "chest", ONYX, -.95, .95, -.46, 1.9, 1.05, .92);
            // The broad collar: three bands, gold, blue, gold.
            m.box(body, "collar1", GOLD, -1.05, 1.62, -.56, 2.1, .16, 1.12);
            m.box(body, "collar2", LAPIS, -.98, 1.42, -.54, 1.96, .2, 1.08);
            m.box(body, "collar3", GOLD, -.88, 1.28, -.52, 1.76, .14, 1.04);
            var cape = m.pivot(body, "cape", 0, 1.9, .5, .1, 0, 0);
            m.box(cape, "cloth", LINEN, -.85, -3.1, 0, 1.7, 3.1, .08);
            m.box(cape, "hem", GOLD, -.87, -3.2, -.02, 1.74, .22, .12);
            for (int i = 0; i < 4; i++) {
                var wrap = m.pivot(body, "wrap" + i, -.75 + i * .5, i % 2 == 0 ? 1.1 : .5, i % 2 == 0 ? .46 : -.42);
                m.box(wrap, "strip", WRAP, -.12, -2.2 + i % 3 * .3, 0, .24, 2.2 - i % 3 * .3, 0);
            }
            var armR = m.pivot(body, "arm_r", -1.15, 1.75, 0, -.25, 0, .1);
            m.box(armR, "upper", ONYX, -.24, -1.1, -.26, .48, 1.3, .52);
            m.box(armR, "band", GOLD, -.28, -.62, -.3, .56, .22, .6);
            m.box(armR, "fore", ONYX, -.2, -2.1, -.22, .4, 1.1, .44);
            m.box(armR, "wrist", GOLD, -.25, -1.95, -.27, .5, .36, .54);
            // Khopesh: a straight grip, a step, and a deep crescent blade.
            var blade = m.pivot(armR, "blade", 0, -2.05, -.1, 1.35, 0, 0);
            m.box(blade, "grip", LAPIS, -.08, -.4, -.08, .16, 1, .16);
            m.box(blade, "guard", GOLD, -.2, .56, -.14, .4, .12, .28);
            m.box(blade, "ricasso", GOLD, -.07, .66, -.1, .14, .8, .22);
            m.box(blade, "curve1", ONYX, -.06, 1.4, -.42, .12, .8, .5);
            m.box(blade, "curve2", ONYX, -.06, 2.1, -.62, .12, .8, .5);
            m.box(blade, "curve3", ONYX, -.06, 2.8, -.5, .12, .5, .42);
            m.box(blade, "edge1", FEATHER, -.04, 1.45, -.52, .08, .75, .12);
            m.box(blade, "edge2", FEATHER, -.04, 2.15, -.72, .08, .75, .12);
            var armL = m.pivot(body, "arm_l", 1.15, 1.75, 0, -1.25, 0, -.12);
            m.box(armL, "upper", ONYX, -.24, -1.1, -.26, .48, 1.3, .52);
            m.box(armL, "band", GOLD, -.28, -.62, -.3, .56, .22, .6);
            m.box(armL, "fore", ONYX, -.2, -2.1, -.22, .4, 1.1, .44);
            m.box(armL, "wrist", GOLD, -.25, -1.95, -.27, .5, .36, .54);
            // The scales hang level from its hand, whatever the arm does.
            var beam = m.pivot(armL, "beam", 0, -2.15, 0, 1.25, 0, .12);
            m.box(beam, "post", GOLD, -.06, -.5, -.06, .12, .6, .12);
            m.box(beam, "bar", GOLD, -1, -.52, -.07, 2, .14, .14);
            for (int s : new int[] {-1, 1}) {
                var pan = m.pivot(beam, s < 0 ? "pan_r" : "pan_l", s * .94, -.5, 0);
                for (int c : new int[] {-1, 1}) m.box(pan, "chain" + c, GOLD, c * .3 - .02, -1, -.02, .04, 1, .04);
                m.box(pan, "dish", GOLD, -.42, -1.12, -.42, .84, .12, .84);
                if (s < 0) {
                    m.box(pan, "heart", HEART, -.2, -1, -.16, .4, .36, .32);
                    m.box(pan, "lobe", HEART, -.24, -.76, -.14, .2, .16, .28);
                    m.box(pan, "lobe2", HEART, .04, -.76, -.14, .2, .16, .28);
                } else m.box(pan, "feather", FEATHER, -.08, -1, -.03, .16, .9, .06);
            }
            var head = m.pivot(body, "head", 0, 2.05, -.05);
            m.box(head, "neck", ONYX, -.28, -.15, -.26, .56, .5, .52);
            m.box(head, "skull", ONYX, -.42, .3, -.46, .84, .78, .92);
            m.box(head, "snout", ONYX, -.22, .34, -1.5, .44, .34, 1.1);
            m.box(head, "nose", GOLD, -.12, .56, -1.56, .24, .14, .14);
            m.box(head, "jaw", ONYX, -.18, .2, -1.35, .36, .16, 1);
            m.box(head, "brow", GOLD, -.46, 1, -.5, .92, .14, 1);
            for (int s : new int[] {-1, 1}) {
                m.box(head, "eye" + s, EYE, s * .33 - .1, .68, -.52, .2, .14, .1);
                m.box(head, "liner" + s, GOLD, s * .4 - .06, .6, -.5, .12, .08, .5);
                // A striped headcloth falls either side of the face to the chest.
                m.box(head, "nemes" + s, LAPIS, s < 0 ? -.72 : .4, -.7, -.3, .32, 1.7, .66);
                m.box(head, "nemes_end" + s, GOLD, s < 0 ? -.75 : .37, -.8, -.33, .38, .16, .72);
                var ear = m.pivot(head, "ear" + s, s * .26, 1.05, .05, 0, 0, s * .16);
                m.box(ear, "outer", ONYX, -.24, 0, -.12, .48, .55, .24);
                m.box(ear, "mid", ONYX, -.17, .5, -.1, .34, .38, .2);
                m.box(ear, "tip", ONYX, -.09, .84, -.08, .18, .28, .16);
                m.box(ear, "inner", GOLD, -.13, .08, -.15, .26, .56, .06);
            }
            m.box(head, "nemes_back", LAPIS, -.6, -.5, .3, 1.2, 1.6, .36);
            return m.bake();
        }

        @Override
        public void setupAnim(BossRenderState s) {
            super.setupAnim(s);
            float t = s.ageInTicks, gait = s.walkAnimationPos * .3f, stride = Math.min(1, s.walkAnimationSpeed);
            legL.xRot = sin(gait) * stride * .5f;
            legR.xRot = -sin(gait) * stride * .5f;
            head.yRot = s.yRot * RAD * .6f;
            head.xRot = s.xRot * RAD * .4f;
            cape.xRot += stride * .25f + sin(t * .06f) * .04f;
            for (int i = 0; i < 4; i++) {
                wraps[i].xRot = (i % 2 == 0 ? .3f : -.15f) + stride * .3f + sin(t * .09f + i * 1.7f) * .16f;
                wraps[i].zRot = sin(t * .07f + i) * .12f;
            }
            armR.xRot += -sin(gait) * stride * .3f + s.arc(-2.2f, .9f);
            armR.yRot = s.arc(-.5f, .6f);
            float lift = s.arc(-.4f, .3f), sway = sin(t * .05f) * .04f;
            armL.xRot += lift + sway;
            beam.xRot -= lift + sway;
            // The scales never quite settle: whichever way they tip, the other pan rises.
            float tip = sin(t * .055f) * .16f + s.arc(.5f, -.5f);
            beam.zRot += tip;
            panL.zRot = panR.zRot = -tip - .12f;
        }
    }

    // ---------------------------------------------------------------- The Thunder Drummer

    /** A red storm spirit crouched on a thundercloud, wild white hair, eight drums on a hoop at its back. */
    public static final class DrummerModel extends EntityModel<BossRenderState> {
        private static final int SKIN = 0, CLOUD = 1, TIGER = 2, GOLD = 3, DRUM = 4, HAIR = 5, HORN = 6, EYE = 7;
        private final ModelPart rider, body, head, armL, armR, hoop, scarf;
        private final ModelPart[] puffs = new ModelPart[7], drums = new ModelPart[8];

        public DrummerModel(ModelPart root) {
            super(root);
            var fig = root.getChild("figure");
            for (int i = 0; i < 7; i++) puffs[i] = fig.getChild("puff" + i);
            rider = fig.getChild("rider");
            body = rider.getChild("body");
            head = body.getChild("head");
            armL = body.getChild("arm_l");
            armR = body.getChild("arm_r");
            hoop = body.getChild("hoop");
            scarf = body.getChild("scarf");
            for (int i = 0; i < 8; i++) drums[i] = hoop.getChild("drum" + i);
        }

        public static LayerDefinition layer() {
            var m = kit();
            double[][] puffs = {
                {0, .75, 0, 2.6},
                {-1.2, .6, -.5, 1.7},
                {1.25, .65, -.3, 1.8},
                {-.7, .55, 1, 1.6},
                {.8, .6, 1.1, 1.5},
                {0, .5, -1.2, 1.5},
                {0, .35, 1.9, 1.1}
            };
            for (int i = 0; i < puffs.length; i++) {
                double[] c = puffs[i];
                var puff = m.pivot(m.figure, "puff" + i, c[0], c[1], c[2], 0, i * .5, 0);
                double w = c[3];
                m.box(puff, "a", CLOUD, -w / 2, -.36, -w * .36, w, .78, w * .72);
                m.box(puff, "b", CLOUD, -w * .36, -.34, -w / 2, w * .72, .74, w);
                m.box(puff, "c", CLOUD, -w * .37, -.52, -w * .37, w * .74, 1.12, w * .74);
                // Curls of cloud roll off its edges.
                for (int k = 0; k < 5; k++) {
                    double a = k * 1.257 + i, r = w * .46, s = .34 + (k + i) % 3 * .12;
                    m.box(
                            puff,
                            "curl" + k,
                            CLOUD,
                            Math.cos(a) * r - s,
                            -.3 + k % 2 * .22 - s * .5,
                            Math.sin(a) * r - s,
                            s * 2,
                            s * 1.5,
                            s * 2);
                }
            }
            var rider = m.pivot(m.figure, "rider", 0, 1.35, 0);
            for (int s : new int[] {-1, 1}) {
                // One knee up, one tucked under.
                m.box(rider, "thigh" + s, SKIN, s < 0 ? -1.2 : .35, .1, -1.1, .85, .7, 1.4);
                m.box(rider, "shin" + s, SKIN, s < 0 ? -1.1 : .45, -.35, -1.35, .65, 1, .6);
                m.box(rider, "anklet" + s, GOLD, s < 0 ? -1.15 : .4, -.25, -1.4, .75, .2, .7);
                m.box(rider, "foot" + s, SKIN, s < 0 ? -1.1 : .45, -.45, -1.8, .65, .28, .9);
            }
            var body = m.pivot(rider, "body", 0, .4, .1, .1, 0, 0);
            m.box(body, "loin", TIGER, -.95, -.3, -.65, 1.9, .75, 1.3);
            m.box(body, "flap", TIGER, -.4, -.85, -.78, .8, 1, .14);
            m.box(body, "belly", SKIN, -.85, .4, -.55, 1.7, .8, 1.1);
            m.box(body, "chest", SKIN, -1.15, 1.1, -.62, 2.3, 1.1, 1.24);
            m.box(body, "sash", GOLD, -1, .32, -.7, 2, .18, 1.4);
            var scarf = m.pivot(body, "scarf", 0, 2.1, .5);
            m.box(scarf, "l", HAIR, .5, -.1, 0, .22, .3, 2.6);
            m.box(scarf, "r", HAIR, -.72, -.1, 0, .22, .3, 2.6);
            for (int s : new int[] {-1, 1}) {
                var arm = m.pivot(body, s < 0 ? "arm_r" : "arm_l", s * 1.35, 1.9, 0, -2.3, 0, s * .55);
                m.box(arm, "upper", SKIN, -.36, -1.05, -.36, .72, 1.3, .72);
                m.box(arm, "cuff", GOLD, -.34, -1.75, -.34, .68, .28, .68);
                m.box(arm, "fore", SKIN, -.28, -2, -.28, .56, 1.05, .56);
                m.box(arm, "fist", SKIN, -.32, -2.4, -.34, .64, .5, .68);
                var stick = m.pivot(arm, "stick", 0, -2.2, 0, 1.2, 0, 0);
                m.box(stick, "rod", HORN, -.09, -.4, -.09, .18, 1.9, .18);
                m.box(stick, "bulb", GOLD, -.18, 1.4, -.18, .36, .4, .36);
            }
            var head = m.pivot(body, "head", 0, 2.15, -.2);
            m.box(head, "skull", SKIN, -.6, -.05, -.62, 1.2, 1.1, 1.15);
            m.box(head, "brow", SKIN, -.66, .66, -.78, 1.32, .24, .3);
            m.box(head, "nose", SKIN, -.16, .3, -.86, .32, .34, .28);
            m.box(head, "maw", TIGER, -.4, .02, -.7, .8, .24, .14);
            for (int s : new int[] {-1, 1}) {
                m.box(head, "eye" + s, EYE, s * .3 - .13, .48, -.72, .26, .18, .14);
                m.box(head, "tusk" + s, HORN, s * .32 - .06, .06, -.8, .12, .32, .12);
                var horn = m.pivot(head, "horn" + s, s * .4, 1, -.35, .25, 0, s * .3);
                m.box(horn, "a", HORN, -.12, 0, -.12, .24, .4, .24);
                m.box(horn, "b", HORN, -.07, .38, -.07, .14, .3, .14);
            }
            // Hair blown straight back and up in locks.
            for (int i = 0; i < 7; i++) {
                double x = -.6 + i * .2;
                var lock = m.pivot(head, "lock" + i, x, .85, .1, -.5 - (i % 3) * .25, 0, x * .9);
                m.box(lock, "hair", HAIR, -.16, 0, -.1, .32, 1.1 + (i % 2) * .35, .34);
            }
            m.box(head, "mane", HAIR, -.7, -.5, .3, 1.4, 1.5, .5);
            var hoop = m.pivot(body, "hoop", 0, 1.9, 1.15);
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4;
                var arc = m.pivot(
                        hoop,
                        "arc" + i,
                        Math.sin(a + Math.PI / 8) * 2.25,
                        Math.cos(a + Math.PI / 8) * 2.25,
                        0,
                        0,
                        0,
                        a + Math.PI / 8);
                m.box(arc, "bar", GOLD, -.95, -.07, -.07, 1.9, .14, .14);
                var drum = m.pivot(hoop, "drum" + i, Math.sin(a) * 2.4, Math.cos(a) * 2.4, 0, 0, 0, a);
                m.box(drum, "shell", TIGER, -.5, -.5, -.28, 1, 1, .56);
                m.box(drum, "skin", DRUM, -.44, -.44, -.36, .88, .88, .72);
                m.box(drum, "rim", GOLD, -.54, -.54, -.12, 1.08, 1.08, .24);
            }
            return m.bake();
        }

        @Override
        public void setupAnim(BossRenderState s) {
            super.setupAnim(s);
            float t = s.ageInTicks;
            for (int i = 0; i < 7; i++) {
                puffs[i].y += sin(t * .07f + i * 1.3f) * 1.3f;
                puffs[i].xScale = puffs[i].zScale = 1 + sin(t * .05f + i * 2) * .06f;
                puffs[i].yRot += sin(t * .02f + i) * .2f;
            }
            rider.y += sin(t * .07f) * 1.1f;
            head.yRot = s.yRot * RAD * .6f;
            hoop.zRot = t * .012f;
            for (int i = 0; i < 8; i++) {
                // Each drum gives a small jump in turn, a slow roll round the ring.
                float beat = Math.max(0, sin(t * .15f - i * PI / 4));
                drums[i].xScale = drums[i].yScale = 1 + beat * beat * .12f + s.arc(.06f, .2f);
            }
            scarf.xRot = -.55f + sin(t * .1f) * .16f;
            // Idle, the hands beat time in turn; a strike brings both down together.
            float idle = s.strike > 0 ? 0 : 1;
            armL.xRot += idle * sin(t * .15f) * .22f + s.arc(-.55f, 1.35f);
            armR.xRot += idle * sin(t * .15f + PI) * .22f + s.arc(-.55f, 1.35f);
            body.xRot += s.arc(-.15f, .35f);
        }
    }

    // ---------------------------------------------------------------- The Witch's Hut

    /** A crooked log hut on two hen's legs, thatch to its ears, a firelit door that opens like a mouth. */
    public static final class HutModel extends EntityModel<BossRenderState> {
        private static final int LOG = 0, THATCH = 1, SCALE = 2, BONE = 3, GLOW = 4, DOOR = 5, STONE = 6, MOSS = 7;
        private final ModelPart hut, door, lanternL, lanternR, chimney;
        private final ModelPart[] thighs = new ModelPart[2], shins = new ModelPart[2], feet = new ModelPart[2];

        public HutModel(ModelPart root) {
            super(root);
            var fig = root.getChild("figure");
            hut = fig.getChild("hut");
            door = hut.getChild("door");
            lanternL = hut.getChild("lantern_l");
            lanternR = hut.getChild("lantern_r");
            chimney = hut.getChild("chimney");
            for (int i = 0; i < 2; i++) {
                thighs[i] = fig.getChild("thigh" + i);
                shins[i] = thighs[i].getChild("shin");
                feet[i] = shins[i].getChild("foot");
            }
        }

        public static LayerDefinition layer() {
            var m = kit();
            for (int i = 0; i < 2; i++) {
                int s = i == 0 ? -1 : 1;
                // A bird's leg: a feathered drum sloping back, a long scaled shank coming forward, a splayed foot.
                var thigh = m.pivot(m.figure, "thigh" + i, s * .95, 3.1, 0, .45, 0, 0);
                m.box(thigh, "drum", THATCH, -.46, -1.15, -.5, .92, 1.5, 1);
                m.box(thigh, "knee", SCALE, -.24, -1.5, -.24, .48, .5, .48);
                var shin = m.pivot(thigh, "shin", 0, -1.4, 0, -.8, 0, 0);
                m.box(shin, "shank", SCALE, -.17, -1.75, -.17, .34, 1.9, .34);
                var foot = m.pivot(shin, "foot", 0, -1.72, 0, .35, 0, 0);
                m.box(foot, "pad", SCALE, -.26, -.24, -.3, .52, .3, .6);
                for (int toe = -1; toe <= 1; toe++) {
                    var t = m.pivot(foot, "toe" + toe, toe * .16, -.1, -.2, 0, toe * -.5, 0);
                    m.box(t, "bone", SCALE, -.12, -.12, -1.1, .24, .24, 1.1);
                    m.box(t, "claw", BONE, -.08, -.14, -1.5, .16, .2, .44);
                }
                var spur = m.pivot(foot, "spur", 0, -.1, .2);
                m.box(spur, "bone", SCALE, -.1, -.12, 0, .2, .22, .6);
                m.box(spur, "claw", BONE, -.06, -.13, .56, .12, .16, .3);
            }
            var hut = m.pivot(m.figure, "hut", 0, 2.9, 0, 0, 0, .05);
            m.box(hut, "floor", LOG, -1.75, 0, -1.6, 3.5, .35, 3.2);
            m.box(hut, "walls", LOG, -1.55, .3, -1.4, 3.1, 2.1, 2.8);
            for (int cx : new int[] {-1, 1})
                for (int cz : new int[] {-1, 1})
                    m.box(hut, "post" + cx + cz, LOG, cx * 1.6 - .17, .1, cz * 1.45 - .17, .34, 2.45, .34);
            // The roof: thatch in four shaggy steps under a crooked ridge.
            m.box(hut, "eave", THATCH, -2.1, 2.2, -2, 4.2, .5, 4);
            m.box(hut, "roof1", THATCH, -1.75, 2.65, -1.85, 3.5, .55, 3.7);
            m.box(hut, "roof2", THATCH, -1.3, 3.15, -1.75, 2.6, .55, 3.5);
            m.box(hut, "roof3", THATCH, -.8, 3.65, -1.65, 1.6, .5, 3.3);
            m.box(hut, "ridge", LOG, -.22, 4.1, -2, .44, .3, 4);
            for (int z : new int[] {-1, 1})
                for (int s : new int[] {-1, 1}) {
                    var beak = m.pivot(hut, "beam" + z + s, 0, 4.2, z * 1.95, 0, 0, s * .7);
                    m.box(beak, "horn", LOG, -.1, 0, -.1, .2, .95, .2);
                }
            m.box(hut, "moss1", MOSS, -2.15, 2.6, -.8, 1.1, .2, 1.6);
            m.box(hut, "moss2", MOSS, .7, 3.1, .3, .9, .2, 1.2);
            var chimney = m.pivot(hut, "chimney", 1, 3, .8, 0, 0, -.14);
            m.box(chimney, "stack", STONE, -.32, -.2, -.32, .64, 1.8, .64);
            m.box(chimney, "cap", STONE, -.42, 1.5, -.42, .84, .24, .84);
            m.box(chimney, "ember", GLOW, -.2, 1.62, -.2, .4, .16, .4);
            // The face: two lit windows and the door between them, toothed all round.
            m.box(hut, "dark", STONE, -.62, .36, -1.44, 1.24, 1.55, .1);
            m.box(hut, "hearth", GLOW, -.5, .4, -1.48, 1, 1.35, .06);
            for (int i = 0; i < 4; i++) {
                m.box(hut, "tooth_t" + i, BONE, -.52 + i * .28, 1.55, -1.62, .18, .34, .14);
                m.box(hut, "tooth_b" + i, BONE, -.46 + i * .26, .36, -1.62, .16, .28, .14);
            }
            var door = m.pivot(hut, "door", -.62, .36, -1.6);
            m.box(door, "leaf", DOOR, 0, 0, -.08, 1.24, 1.55, .14);
            m.box(door, "knob", BONE, .98, .66, -.2, .16, .2, .14);
            for (int s : new int[] {-1, 1}) {
                m.box(hut, "window" + s, GLOW, s * 1.08 - .26, 1.25, -1.46, .52, .52, .08);
                m.box(hut, "brow" + s, THATCH, s * 1.08 - .36, 1.74, -1.62, .72, .2, .3);
                m.box(hut, "bar" + s, LOG, s * 1.08 - .04, 1.25, -1.5, .08, .52, .08);
                m.box(hut, "side" + s, GLOW, s < 0 ? -1.6 : 1.52, 1.1, -.3, .08, .6, .6);
                var lantern = m.pivot(hut, s < 0 ? "lantern_r" : "lantern_l", s * 1.85, 2.25, -1.75);
                m.box(lantern, "cord", LOG, -.03, -.5, -.03, .06, .5, .06);
                m.box(lantern, "skull", BONE, -.24, -1, -.24, .48, .5, .48);
                m.box(lantern, "fire", GLOW, -.17, -.86, -.27, .34, .16, .1);
            }
            for (int i = 0; i < 5; i++) m.box(hut, "fence" + i, BONE, -1.6 + i * .8 - .05, -.35, -1.72, .1, .5, .1);
            return m.bake();
        }

        @Override
        public void setupAnim(BossRenderState s) {
            super.setupAnim(s);
            float t = s.ageInTicks, gait = s.walkAnimationPos * .38f, stride = Math.min(1, s.walkAnimationSpeed);
            for (int i = 0; i < 2; i++) {
                float a = gait + i * PI, swing = sin(a) * stride, lift = Math.max(0, cos(a)) * stride;
                thighs[i].xRot += swing * .5f - lift * .35f;
                shins[i].xRot -= lift * .5f;
                feet[i].xRot += -swing * .5f + lift * .8f;
            }
            // It never stands quite still: it broods, tilting as a hen does.
            hut.y += sin(t * .06f) * .8f + Math.abs(sin(gait)) * stride * 2;
            hut.zRot += sin(t * .035f) * .035f + sin(gait) * stride * .07f;
            hut.xRot = sin(gait * 2) * stride * .05f + s.arc(-.12f, .3f);
            hut.yRot = s.yRot * RAD * .15f;
            chimney.zRot += sin(t * .05f) * .04f;
            lanternL.xRot = sin(t * .08f) * .12f + stride * .15f;
            lanternR.xRot = -sin(t * .08f) * .12f + stride * .15f;
            lanternL.zRot = lanternR.zRot = -hut.zRot;
            // The off hand opens the door wide; any other blow only rattles it.
            float open = s.off ? s.arc(1.2f, 1.9f) : s.arc(.15f, .5f);
            door.yRot = -Math.max(.04f + Math.max(0, sin(t * .04f)) * .1f, open);
        }
    }
}
