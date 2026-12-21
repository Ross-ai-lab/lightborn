package lightborn.client;

import static net.minecraft.util.Mth.cos;
import static net.minecraft.util.Mth.sin;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;

/**
 * The three mythology world bosses' bodies (2026-12-22), in blocks, on the same numbers as their solid shapes on the
 * server: Naglfar, the Great Moai and the Lamassu. Atlases: 2048 by 768, twelve 512 by 256 tiles each, four pixels to
 * a block, from tools/make_myth_art.py.
 */
public final class MythGiants {
    private MythGiants() {}

    private static final float RAD = (float) Math.PI / 180, PI = (float) Math.PI, K = 4;

    static final MythRenderer.Look NAGLFAR = new MythRenderer.Look("naglfar", 4, 14, 30, 0, 24, 12);
    static final MythRenderer.Look MOAI = new MythRenderer.Look("great_moai", 4, 12, 44, 0, 62, 12);
    static final MythRenderer.Look LAMASSU = new MythRenderer.Look("lamassu", 4, 12, 30, 0, 34, 14);

    private static ModelKit kit() {
        return new ModelKit(K, 512, 256, 3);
    }

    // ---------------------------------------------------------------- Naglfar

    /** The ship built of dead men's nails: it walks ashore on its oars, a dragon at its prow and ghosts at the benches. */
    public static final class NaglfarModel extends EntityModel<BossRenderState> {
        private static final int HULL = 0,
                DECK = 1,
                WOOD = 2,
                SAIL = 3,
                SHIELD = 4,
                BONE = 5,
                FIRE = 6,
                ROPE = 7,
                WEED = 8,
                IRON = 9,
                DRAGON = 10,
                GHOST = 11;
        private final ModelPart ship, neck, neck2, head, jaw, tail, mast;
        private final ModelPart[] oars, rowers, lamps;
        private final ModelPart[][] sail = new ModelPart[3][];

        public NaglfarModel(ModelPart root) {
            super(root);
            ship = root.getChild("figure").getChild("ship");
            neck = ship.getChild("neck");
            neck2 = neck.getChild("neck2");
            head = neck2.getChild("head");
            jaw = head.getChild("jaw");
            tail = ship.getChild("tail");
            mast = ship.getChild("mast");
            oars = ModelKit.many(ship, "oar", 10);
            rowers = ModelKit.many(ship, "rower", 10);
            lamps = ModelKit.many(mast, "lamp", 2);
            for (int c = 0; c < 3; c++) {
                sail[c] = new ModelPart[3];
                ModelPart at = mast;
                for (int r = 0; r < 3; r++) sail[c][r] = at = at.getChild("sail" + (r == 0 ? c + "_" : "") + r);
            }
        }

        public static LayerDefinition layer() {
            var m = kit();
            var ship = m.pivot(m.figure, "ship", 0, 0, 0);
            // The hull steps in and up toward both ends, each course of planks lapping the one below.
            m.box(ship, "keel", WOOD, -.9, 4.6, -22, 1.8, 3.6, 44);
            m.box(ship, "bilge", WEED, -4.6, 6.6, -17, 9.2, 2.6, 34);
            m.box(ship, "low", HULL, -6.2, 8.6, -13.6, 12.4, 3.2, 27.2);
            m.box(ship, "mid", HULL, -7, 11.4, -14, 14, 5.7, 28);
            m.box(ship, "deck", DECK, -6.7, 16.9, -13.8, 13.4, .3, 27.6);
            for (int e : new int[] {-1, 1}) {
                m.box(ship, "end_low" + e, HULL, -4.6, 9.8, e < 0 ? -22.4 : 13.8, 9.2, 3.4, 8.6);
                m.box(ship, "end" + e, HULL, -5.5, 12.8, e < 0 ? -23 : 13.8, 11, 5.2, 9.2);
                m.box(ship, "end_deck" + e, DECK, -5.2, 17.9, e < 0 ? -22.8 : 13.7, 10.4, .3, 9.1);
                m.box(ship, "tip_low" + e, HULL, -2.2, 12, e < 0 ? -28.6 : 22.8, 4.4, 4, 5.8);
                m.box(ship, "tip" + e, HULL, -3, 15.6, e < 0 ? -30 : 22.8, 6, 4.4, 7.2);
                m.box(ship, "tip_deck" + e, DECK, -2.7, 19.9, e < 0 ? -29.8 : 22.8, 5.4, .3, 7);
                for (int s : new int[] {-1, 1}) {
                    m.box(ship, "end_rail" + e + s, WOOD, s < 0 ? -5.9 : 5.1, 17.6, e < 0 ? -23 : 13.8, .8, 1.5, 9.2);
                    m.box(ship, "tip_rail" + e + s, WOOD, s < 0 ? -3.3 : 2.6, 19.6, e < 0 ? -30 : 22.8, .7, 1.4, 7.2);
                }
            }
            for (int s : new int[] {-1, 1}) {
                m.box(ship, "rail" + s, WOOD, s < 0 ? -7.4 : 6.6, 16.6, -14, .8, 1.7, 28);
                m.box(ship, "wale" + s, WOOD, s < 0 ? -7.4 : 6.8, 13.4, -14.2, .6, .7, 28.4);
                for (int i = 0; i < 6; i++) {
                    double z = -11.6 + i * 4.7;
                    double x = s < 0 ? -7.9 : 7.3;
                    m.box(ship, "shield_a" + s + i, SHIELD, x, 14.2, z - 1.2, .6, 4, 2.4);
                    m.box(ship, "shield_b" + s + i, SHIELD, x - .02, 15, z - 2, .64, 2.4, 4);
                    m.box(ship, "boss" + s + i, IRON, s < 0 ? -8.3 : 7.8, 15.7, z - .5, .5, 1, 1);
                }
                // Loose nails and barnacles stand off the planks.
                for (int i = 0; i < 14; i++) {
                    double z = -13 + i * 1.95, y = 9 + (i * 7 % 5) * .85;
                    m.box(ship, "nail" + s + i, i % 3 == 0 ? BONE : IRON, s < 0 ? -7.3 : 6.7, y, z, .6, .7, 1.1);
                }
                for (int i = 0; i < 5; i++) {
                    double z = -10 + i * 5;
                    int n = (s < 0 ? 0 : 5) + i;
                    var oar = m.pivot(ship, "oar" + n, s * 6.9, 12.2, z, 0, 0, -s * .72);
                    m.box(oar, "loom", WOOD, -.35, -10.6, -.35, .7, 15, .7);
                    m.box(oar, "blade", WOOD, -.28, -16.4, -1.2, .56, 6.4, 2.4);
                    m.box(oar, "shoe", IRON, -.4, -16.8, -1.3, .8, 1.2, 2.6);
                    m.box(oar, "weed", WEED, -.1, -14.4, 1.2, 0, 4.4, 2);
                    // A dead man on every bench, hooded, bent to his oar.
                    var rower = m.pivot(ship, "rower" + n, s * 4.6, 17.2, z);
                    m.box(rower, "lap", GHOST, -.8, 0, -1, 1.6, .9, 1.9);
                    m.box(rower, "back", GHOST, -.75, .8, -.1, 1.5, 1.9, .9);
                    m.box(rower, "arms", BONE, -.7, 1.5, -1.6, 1.4, .3, 1.7);
                    m.box(rower, "skull", BONE, -.5, 2.7, -.4, 1, 1, 1);
                    m.box(rower, "hood", GHOST, -.62, 2.6, .1, 1.24, 1.3, .85);
                    m.box(rower, "eyes", FIRE, -.36, 3.1, -.48, .72, .24, .14);
                }
            }
            var mast = m.pivot(ship, "mast", 0, 17, 0);
            m.box(mast, "pole", WOOD, -.8, 0, -.8, 1.6, 39, 1.6);
            m.box(mast, "partner", IRON, -1.5, 0, -1.5, 3, 1.4, 3);
            m.box(mast, "yard", WOOD, -12.5, 32.6, -1.9, 25, 1.1, 1.1);
            m.box(mast, "nest", WOOD, -3, 27, -3, 6, 1, 6);
            for (int s : new int[] {-1, 1}) {
                m.box(mast, "nest_x" + s, WOOD, s < 0 ? -3.2 : 2.8, 28, -3.2, .4, 1.6, 6.4);
                m.box(mast, "nest_z" + s, WOOD, -3.2, 28, s < 0 ? -3.2 : 2.8, 6.4, 1.6, .4);
                // Stays from the masthead to the ends of the ship.
                var stay = m.pivot(mast, "stay" + s, 0, 38, 0, s * .575, 0, 0);
                m.box(stay, "rope", ROPE, -.12, -44, -.12, .24, 44, .24);
                var shroud = m.pivot(mast, "shroud" + s, 0, 36, .6, 0, 0, s * -.185);
                m.box(shroud, "rope", ROPE, -.12, -36, -.12, .24, 36, .24);
                var lamp = m.pivot(mast, "lamp" + (s < 0 ? 0 : 1), s * 12, 32.6, -1.3);
                m.box(lamp, "cord", ROPE, -.08, -2, -.08, .16, 2, .16);
                m.box(lamp, "cage", IRON, -.7, -3.8, -.7, 1.4, .3, 1.4);
                m.box(lamp, "flame", FIRE, -.5, -3.5, -.5, 1, 1.3, 1);
                m.box(lamp, "cap", IRON, -.7, -2.2, -.7, 1.4, .3, 1.4);
            }
            m.box(mast, "pennant", SAIL, -.05, 36.4, .8, .1, 2.6, 7);
            for (int c = 0; c < 3; c++) {
                var at = mast;
                for (int r = 0; r < 3; r++) {
                    at = m.pivot(
                            at,
                            "sail" + (r == 0 ? c + "_" : "") + r,
                            r == 0 ? (c - 1) * 7.7 : 0,
                            r == 0 ? 32.8 : -7.6,
                            r == 0 ? -2.1 : 0);
                    m.box(at, "cloth", SAIL, -3.85, -7.7, -.12, 7.7, 7.7 - (r == 2 ? .8 * (c % 2) : 0), .24);
                }
            }
            // The dragon: a carved neck off the stem, jaws open, a cold fire in its throat.
            var neck = m.pivot(ship, "neck", 0, 17.6, -28, .5, 0, 0);
            m.box(neck, "a", DRAGON, -1.7, 0, -1.7, 3.4, 8, 3.6);
            m.box(neck, "crest", IRON, -.3, 1, 1.8, .6, 7, 1.2);
            var neck2 = m.pivot(neck, "neck2", 0, 7.2, 0, -.5, 0, 0);
            m.box(neck2, "b", DRAGON, -1.5, 0, -1.6, 3, 7.4, 3.2);
            m.box(neck2, "crest", IRON, -.3, .4, 1.5, .6, 7, 1.4);
            var head = m.pivot(neck2, "head", 0, 7, 0, .1, 0, 0);
            m.box(head, "skull", DRAGON, -2, -.6, -3, 4, 3.8, 5);
            m.box(head, "snout", DRAGON, -1.4, .3, -8, 2.8, 2, 5.4);
            m.box(head, "nose", DRAGON, -1.5, 1.9, -8.2, 3, .9, 1.6);
            m.box(head, "brow", IRON, -2.2, 2.4, -3.6, 4.4, .8, 2.2);
            m.box(head, "throat", FIRE, -.9, -.4, -4.6, 1.8, .8, 2.4);
            for (int s : new int[] {-1, 1}) {
                m.box(head, "eye" + s, FIRE, s < 0 ? -2.12 : 1.42, 1.5, -2.8, .7, .8, 1.2);
                var horn = m.pivot(head, "horn" + s, s * 1.4, 2.8, 1, -.9, 0, s * .35);
                m.box(horn, "a", BONE, -.45, 0, -.45, .9, 3, .9);
                m.box(horn, "b", BONE, -.28, 2.8, -.28, .56, 2.2, .56);
                for (int i = 0; i < 3; i++)
                    m.box(head, "fang" + s + i, BONE, s < 0 ? -1.4 : 1.05, -.5, -7.6 + i * 1.5, .35, .9, .4);
            }
            var jaw = m.pivot(head, "jaw", 0, -.4, -2.4, .42, 0, 0);
            m.box(jaw, "bone", DRAGON, -1.2, -1, -5.2, 2.4, .9, 5.4);
            for (int s : new int[] {-1, 1})
                for (int i = 0; i < 2; i++)
                    m.box(jaw, "fang" + s + i, BONE, s < 0 ? -1.2 : .85, -.2, -4.8 + i * 1.6, .35, .8, .4);
            var tail = m.pivot(ship, "tail", 0, 17.6, 28, -.5, 0, 0);
            m.box(tail, "a", DRAGON, -1.4, 0, -1.4, 2.8, 7.4, 2.8);
            var tail2 = m.pivot(tail, "tail2", 0, 7, 0, .55, 0, 0);
            m.box(tail2, "b", DRAGON, -1.1, 0, -1.1, 2.2, 5.6, 2.2);
            var tail3 = m.pivot(tail2, "tail3", 0, 5.2, 0, 1.1, 0, 0);
            m.box(tail3, "c", DRAGON, -.8, 0, -.8, 1.6, 4, 1.6);
            var tail4 = m.pivot(tail3, "tail4", 0, 3.7, 0, 1.2, 0, 0);
            m.box(tail4, "d", DRAGON, -.6, 0, -.6, 1.2, 2.6, 1.2);
            m.box(tail4, "lamp", FIRE, -.55, 2.4, -.55, 1.1, 1.1, 1.1);
            // Weed hangs from the hull, still dripping.
            for (int i = 0; i < 12; i++) {
                int s = i % 2 == 0 ? -1 : 1;
                m.box(ship, "weed" + i, WEED, s * (4.4 + i % 3 * .7), 3.4 + i % 4 * .6, -15 + i * 2.6, 0, 5.4, 2.4);
            }
            return m.bake();
        }

        @Override
        public void setupAnim(BossRenderState s) {
            super.setupAnim(s);
            float t = s.ageInTicks, gait = s.walkAnimationPos * .16f, stride = Math.min(1, s.walkAnimationSpeed);
            boolean sweep = s.off;
            float bite = sweep ? 0 : s.arc(-.35f, .6f), row = sweep ? s.arc(-.8f, 1f) : 0;
            ship.zRot = sin(t * .03f) * .012f + (sweep ? s.arc(.06f, -.1f) : 0);
            ship.xRot = sin(t * .024f) * .01f + bite * .06f;
            for (int i = 0; i < 10; i++) {
                int side = i < 5 ? -1 : 1;
                float a = gait + (i % 5) * 1.25f + (side < 0 ? 0 : PI);
                float lift = Math.max(0, cos(a)) * stride;
                oars[i].xRot = -sin(a) * stride * .5f + row;
                oars[i].zRot -= side * (lift * .32f + Math.abs(row) * .28f);
                rowers[i].xRot = .12f + sin(a) * stride * .3f + sin(t * .05f + i % 5 * .4f) * .06f + row * .35f;
            }
            neck.xRot += sin(t * .035f) * .04f + bite * .5f;
            neck2.xRot += sin(t * .035f + 1) * .05f + bite * .4f;
            head.yRot = s.yRot * RAD * .3f;
            head.xRot += sin(t * .035f + 2) * .05f - bite * .3f;
            jaw.xRot += sin(t * .05f) * .06f + Math.abs(bite) * .7f;
            tail.xRot += sin(t * .03f) * .03f;
            for (int c = 0; c < 3; c++)
                for (int r = 0; r < 3; r++)
                    sail[c][r].xRot = (r == 0 ? -.34f : .3f) + sin(t * .07f - r * .8f + c * .6f) * .07f;
            for (int i = 0; i < 2; i++) {
                lamps[i].xRot = sin(t * .06f + i * 2) * .18f;
                lamps[i].zRot = sin(t * .045f + i) * .14f;
            }
        }
    }

    // ---------------------------------------------------------------- The Great Moai

    /** A stone head and its long-buried body, walking the way the old stories say they did: rocked from foot to foot. */
    public static final class MoaiModel extends EntityModel<BossRenderState> {
        private static final int TUFF = 0,
                CARVED = 1,
                SCORIA = 2,
                CORAL = 3,
                PUPIL = 4,
                MOSS = 5,
                EARTH = 6,
                PALM = 7,
                BARK = 8,
                DARK = 9,
                GRASS = 10,
                LICHEN = 11;
        private final ModelPart figure, body, head, eyes, armL, armR;
        private final ModelPart[] feet, palms;

        public MoaiModel(ModelPart root) {
            super(root);
            figure = root.getChild("figure");
            body = figure.getChild("body");
            head = body.getChild("head");
            eyes = head.getChild("eyes");
            armL = body.getChild("arm_l");
            armR = body.getChild("arm_r");
            feet = ModelKit.many(figure, "foot", 2);
            palms = ModelKit.many(body, "palm", 4);
        }

        public static LayerDefinition layer() {
            var m = kit();
            for (int i = 0; i < 2; i++) {
                int s = i == 0 ? -1 : 1;
                var foot = m.pivot(m.figure, "foot" + i, s * 8.5, 12, 0);
                m.box(foot, "block", TUFF, -4.5, -12, -6.4, 9, 12, 13.2);
                m.box(foot, "toe", CARVED, -4.8, -12, -8.4, 9.6, 4, 3);
                m.box(foot, "earth", EARTH, -4.9, -12.05, -6.9, 9.8, 2, 14.2);
                for (int k = 0; k < 4; k++)
                    m.box(foot, "digit" + k, CARVED, -4.6 + k * 2.4, -11.8, -9.3, 1.9, 2.8, 1.2);
            }
            var body = m.pivot(m.figure, "body", 0, 12, 0);
            m.box(body, "slab", EARTH, -14, 0, -9, 28, 2.9, 18);
            m.box(body, "sod", GRASS, -14.2, 2.7, -9.2, 28.4, .4, 18.4);
            m.box(body, "loin", CARVED, -12.4, 3, -7.4, 24.8, 3, 14.8);
            m.box(body, "torso", TUFF, -12, 5.8, -7, 24, 10, 14);
            m.box(body, "chest", TUFF, -12.2, 15.4, -7.6, 24.4, 6.6, 14.8);
            m.box(body, "navel", DARK, -.8, 9, -7.3, 1.6, 1.6, .5);
            for (int s : new int[] {-1, 1}) {
                m.box(body, "breast" + s, CARVED, s < 0 ? -9 : 2, 15.6, -8.4, 7, 4, 1.4);
                m.box(body, "clavicle" + s, CARVED, s < 0 ? -10 : 1, 20.2, -8.1, 9, .9, 1);
                // Arms held close down the sides, long fingers meeting under the belly.
                var arm = m.pivot(body, s < 0 ? "arm_r" : "arm_l", s * 12.6, 20.6, 0);
                m.box(arm, "upper", TUFF, s < 0 ? -2.6 : -.6, -13, -4, 3.2, 14, 7.4);
                m.box(arm, "fore", TUFF, s < 0 ? -2.4 : -.6, -15.6, -8.6, 3, 4, 10);
                m.box(arm, "hand", CARVED, s < 0 ? -1 : -7, -15.4, -9.4, 8, 2.8, 2.2);
                for (int k = 0; k < 4; k++)
                    m.box(arm, "finger" + k, CARVED, s < 0 ? 6.4 : -9.6, -15.3 + k * .72, -9.2, 3.2, .5, 1.6);
                m.box(body, "moss" + s, MOSS, s < 0 ? -13.4 : 4.4, 21.6, -5.4, 9, .9, 12);
            }
            // What grew on its shoulders while it slept.
            double[][] palms = {{-11.4, 4.4, 5.6}, {11, 4.8, 7}, {-10.6, -3.6, 4.4}, {10.8, -4.4, 4.8}};
            for (int i = 0; i < 4; i++) {
                double[] q = palms[i];
                var palm = m.pivot(body, "palm" + i, q[0], 22, q[1], .06 * (i - 1), i, q[0] < 0 ? -.12 : .12);
                m.box(palm, "trunk", BARK, -.45, 0, -.45, .9, q[2], .9);
                for (int f = 0; f < 6; f++) {
                    var frond = m.pivot(palm, "frond" + f, 0, q[2], 0, .32, f * Math.PI / 3, 0);
                    m.box(frond, "a", PALM, -.9, -.1, -3.6, 1.8, .14, 3.8);
                    var drop = m.pivot(frond, "drop", 0, 0, -3.5, .6, 0, 0);
                    m.box(drop, "b", PALM, -.8, -.1, -2.4, 1.6, .14, 2.5);
                }
                m.box(palm, "nuts", BARK, -.8, q[2] - .9, -.8, 1.6, .9, 1.6);
            }
            var head = m.pivot(body, "head", 0, 22, 0);
            m.box(head, "neck", TUFF, -7.6, -.4, -6.4, 15.2, 4, 13);
            m.box(head, "jaw", TUFF, -8.2, 2.6, -8, 16.4, 7, 14.6);
            m.box(head, "chin", CARVED, -5.4, 1.6, -10, 10.8, 4.6, 3.4);
            m.box(head, "face", TUFF, -7.8, 9, -7.2, 15.6, 9.6, 13.6);
            m.box(head, "skull", TUFF, -8.2, 18, -7.4, 16.4, 7, 14);
            m.box(head, "brow", CARVED, -8.7, 18.4, -10.2, 17.4, 3.4, 4.2);
            m.box(head, "brow_top", TUFF, -8, 21.4, -8.6, 16, 2, 2);
            // The long nose, flaring at the nostrils.
            m.box(head, "bridge", CARVED, -1.7, 11.2, -10.6, 3.4, 8, 4);
            m.box(head, "nose", CARVED, -2.4, 9.2, -12, 4.8, 4.4, 5);
            for (int s : new int[] {-1, 1}) {
                m.box(head, "nostril" + s, CARVED, s < 0 ? -3.2 : 1.6, 8.9, -11.2, 1.6, 2, 3.6);
                m.box(head, "cheek" + s, CARVED, s < 0 ? -7 : 3, 9.6, -8.3, 4, 5, 1.6);
                m.box(head, "socket" + s, DARK, s < 0 ? -7 : 1.9, 14.6, -7.6, 5.1, 3.9, .7);
                m.box(head, "ear" + s, CARVED, s < 0 ? -9.8 : 7.8, 7, -2.6, 2, 13, 4.4);
                m.box(head, "lobe" + s, CARVED, s < 0 ? -10 : 8.4, 4.6, -2, 1.6, 3.4, 3);
            }
            m.box(head, "lip_top", CARVED, -4.4, 7.4, -10, 8.8, 1.3, 3);
            m.box(head, "mouth", DARK, -4.1, 6.9, -9, 8.2, .7, 1.6);
            m.box(head, "lip_low", CARVED, -4, 5.7, -9.9, 8, 1.3, 3);
            var eyes = m.pivot(head, "eyes", 0, 16.4, 0);
            for (int s : new int[] {-1, 1}) {
                m.box(eyes, "white" + s, CORAL, s < 0 ? -6.4 : 2.4, -1.4, -8.1, 4, 2.8, 1);
                m.box(eyes, "pupil" + s, PUPIL, s * 4.4 - .9, -.9, -8.5, 1.8, 1.8, .7);
            }
            m.box(head, "lichen1", LICHEN, 3.2, 21, -7.8, 5.4, 4.2, 6);
            m.box(head, "lichen2", LICHEN, -8.5, 10, .4, .6, 9, 5);
            m.box(head, "moss", MOSS, -8.6, 24.6, -6, 6, .8, 12);
            // The topknot: red scoria, wider than the head is deep.
            m.box(head, "hat", SCORIA, -7.6, 25, -7.2, 15.2, 4, 14.4);
            m.box(head, "hat2", SCORIA, -7.1, 29, -6.7, 14.2, 4, 13.4);
            m.box(head, "hat_x", SCORIA, -8.4, 25.6, -5, 16.8, 6, 10);
            m.box(head, "hat_z", SCORIA, -5, 25.6, -8, 10, 6, 16);
            m.box(head, "knob", SCORIA, -3.4, 32.8, -3.4, 6.8, 2.7, 6.8);
            for (int i = 0; i < 10; i++) {
                double x = -8.4 + (i * 5 % 9) * 1.9;
                m.box(
                        body,
                        "vine" + i,
                        MOSS,
                        x * 1.35,
                        21 - 4 - i % 4 * 2,
                        i % 2 == 0 ? 7.15 : -7.75,
                        1,
                        5 + i % 4 * 2,
                        .1);
            }
            return m.bake();
        }

        @Override
        public void setupAnim(BossRenderState s) {
            super.setupAnim(s);
            float t = s.ageInTicks, gait = s.walkAnimationPos * .16f, stride = Math.min(1, s.walkAnimationSpeed);
            // It walks as a tall crate is walked: tipped on to one foot, the other swung round and set down.
            float rock = sin(gait) * stride;
            body.zRot = rock * .07f + sin(t * .018f) * .004f;
            body.yRot = cos(gait) * stride * .12f;
            feet[0].y -= Math.max(0, rock) * 3.4f * K;
            feet[1].y -= Math.max(0, -rock) * 3.4f * K;
            feet[0].z -= cos(gait) * stride * 2.4f * K;
            feet[1].z += cos(gait) * stride * 2.4f * K;
            for (int i = 0; i < 4; i++) palms[i].zRot += sin(t * .05f + i * 1.7f) * .05f + rock * .1f;
            head.yRot = s.yRot * RAD * .35f;
            eyes.x = sin(t * .03f) * .5f * K * .5f;
            if (s.off) {
                // Timber: it falls flat on its face, turning on the front edge of its feet, and hauls itself back up.
                float fall = s.arc(-.1f, 1.38f);
                figure.xRot = fall;
                if (fall > 0) {
                    figure.y -= 8.5f * K * sin(fall);
                    figure.z -= 8.5f * K * (1 - cos(fall));
                }
            } else {
                float blow = s.arc(-.09f, .2f);
                body.xRot = blow;
                head.xRot = blow * 1.1f;
                armL.xRot = armR.xRot = s.arc(-.4f, -1.1f);
            }
        }
    }

    // ---------------------------------------------------------------- The Lamassu

    /** A gate guardian: a bull's body on five legs, a bearded king's head, wings, and a terraced garden on its back. */
    public static final class LamassuModel extends EntityModel<BossRenderState> {
        private static final int STONE = 0,
                CURL = 1,
                FEATHER = 2,
                GOLD = 3,
                EYE = 4,
                LAPIS = 5,
                BRICK = 6,
                LEAF = 7,
                BLOOM = 8,
                HOOF = 9,
                FACE = 10,
                WATER = 11;
        private final ModelPart body, head, tail, wingL, wingR;
        private final ModelPart[] legs, trees;

        public LamassuModel(ModelPart root) {
            super(root);
            body = root.getChild("figure").getChild("body");
            head = body.getChild("head");
            tail = body.getChild("tail");
            wingL = body.getChild("wing_l");
            wingR = body.getChild("wing_r");
            legs = ModelKit.many(root.getChild("figure"), "leg", 5);
            trees = ModelKit.many(body, "tree", 6);
        }

        public static LayerDefinition layer() {
            var m = kit();
            // Five legs, as they were carved: two seen from the front, four from the side.
            double[][] legs = {{-6, -12}, {6, -12}, {-6, 13}, {6, 13}, {0, -13.6}};
            for (int i = 0; i < 5; i++) {
                var leg = m.pivot(m.figure, "leg" + i, legs[i][0], 17, legs[i][1]);
                double w = i == 4 ? 4 : 5.4;
                m.box(leg, "thigh", STONE, -w / 2 - .3, -7, -3.1, w + .6, 8, 6.2);
                m.box(leg, "feather", CURL, -w / 2 - .5, -7.4, -3.3, w + 1, 2.4, 6.6);
                m.box(leg, "shank", STONE, -w / 2 + .3, -14.4, -2.4, w - .6, 8, 5);
                m.box(leg, "tendon", CURL, -.6, -14, -2.9, 1.2, 8, .7);
                m.box(leg, "hoof", HOOF, -w / 2, -17, -3.2, w, 3, 6.2);
                m.box(leg, "cuff", GOLD, -w / 2 - .1, -14.3, -2.9, w + .2, .9, 5.9);
            }
            var body = m.pivot(m.figure, "body", 0, 16, 0);
            m.box(body, "barrel", STONE, -8.4, .4, -14.6, 16.8, 14.4, 31.2);
            m.box(body, "belly", CURL, -7.4, -1, -13, 14.8, 2, 28);
            m.box(body, "flank", CURL, -9, 6, 8, 18, 8.6, 8.8);
            m.box(body, "chest", STONE, -8.8, 1, -16.4, 17.6, 13.6, 5);
            m.box(body, "chestlow", STONE, -6, -.6, -17.4, 12, 11, 3);
            m.box(body, "mantle", CURL, -7, 7.4, -18, 14, 7.4, 3.4);
            for (int s : new int[] {-1, 1}) { // tasselled harness across the chest
                m.box(body, "breastband" + s, GOLD, s < 0 ? -9 : 5.8, 5.4, -16.8, 3.2, 1.2, 5.4);
                for (int i = 0; i < 3; i++)
                    m.box(body, "drop" + s + i, LAPIS, s * (6.2 + i * 1.1) - .4, 3.2, -17, .8, 2.3, .6);
            }
            m.box(body, "breastline", GOLD, -6.4, 5.4, -17.9, 12.8, 1.2, 1);
            m.box(body, "girth", GOLD, -8.9, 0, -4, 17.8, 14.9, 1.4);
            m.box(body, "girth2", LAPIS, -8.8, 0, -2.5, 17.6, 14.9, 1);
            m.box(body, "back", BRICK, -9, 14.6, -5, 18, .45, 22);
            // The garden: three glazed terraces, planted, a spring running down them.
            m.box(body, "terrace1", BRICK, -8.5, 15, -4, 17, 3, 19);
            m.box(body, "band1", LAPIS, -8.7, 16.8, -4.2, 17.4, .9, 19.4);
            m.box(body, "terrace2", BRICK, -6, 18, 1, 12, 3, 12);
            m.box(body, "band2", LAPIS, -6.2, 19.8, .8, 12.4, .9, 12.4);
            m.box(body, "terrace3", BRICK, -3.5, 21, 4, 7, 3, 7);
            m.box(body, "band3", GOLD, -3.7, 22.9, 3.8, 7.4, .8, 7.4);
            m.box(body, "pool", WATER, -2.6, 23.7, 4.9, 5.2, .5, 5.2);
            for (int s : new int[] {-1, 1}) {
                m.box(body, "spill_a" + s, WATER, s < 0 ? -4.1 : 3.6, 18, 6.6, .5, 6, 1.8);
                m.box(body, "spill_b" + s, WATER, s < 0 ? -6.6 : 6.1, 15, 6.4, .5, 6, 2.2);
                m.box(body, "spill_c" + s, WATER, s < 0 ? -9.2 : 8.7, 3, 6.2, .5, 15, 2.6);
                m.box(body, "hedge_a" + s, LEAF, s < 0 ? -8.2 : 6.4, 18, -3, 1.8, 1.6, 17);
                m.box(body, "hedge_b" + s, LEAF, s < 0 ? -5.7 : 4.1, 21, 1.6, 1.6, 1.4, 10.8);
                m.box(body, "flowers_a" + s, BLOOM, s < 0 ? -8 : 6.6, 19.4, -1.6 + s, 1.4, .7, 13);
                m.box(body, "flowers_b" + s, BLOOM, s < 0 ? -5.5 : 4.3, 22.3, 2.6, 1.2, .6, 8);
                for (int i = 0; i < 4; i++) // trailing over the edge
                m.box(
                            body,
                            "trail" + s + i,
                            LEAF,
                            s < 0 ? -9.3 : 8.9,
                            10 - i % 2 * 2.6,
                            -3 + i * 4.6,
                            .4,
                            7 + i % 2 * 2.6,
                            2.6);
                // The gate on its shoulders, between two crenellated towers.
                m.box(body, "tower" + s, BRICK, s * 6.5 - 2, 14.8, -9, 4, 10.4, 4);
                m.box(body, "tower_band" + s, LAPIS, s * 6.5 - 2.15, 20, -9.15, 4.3, 1.4, 4.3);
                m.box(body, "tower_top" + s, BRICK, s * 6.5 - 2.4, 24.8, -9.4, 4.8, 1, 4.8);
                for (int cx : new int[] {-1, 1})
                    for (int cz : new int[] {-1, 1})
                        m.box(
                                body,
                                "merlon" + s + cx + cz,
                                BRICK,
                                s * 6.5 + cx * 1.7 - .6,
                                25.7,
                                -7 + cz * 1.7 - .6,
                                1.2,
                                1.3,
                                1.2);
                m.box(body, "lamp" + s, EYE, s * 6.5 - .5, 22, -9.4, 1, 1.4, .6);
            }
            m.box(body, "lintel", LAPIS, -4.6, 22, -8.6, 9.2, 2.9, 3.2);
            m.box(body, "lintel_sun", GOLD, -1.4, 22.2, -9, 2.8, 2.6, .8);
            double[][] trees = {
                {-7, -2.4, 18, 4},
                {7, -2.4, 18, 4},
                {-7, 13, 18, 5},
                {7, 13, 18, 5},
                {-4.9, 11.8, 21, 4},
                {4.9, 11.8, 21, 4}
            };
            for (int i = 0; i < 6; i++) {
                double[] q = trees[i];
                var tree = m.pivot(body, "tree" + i, q[0], q[2], q[1]);
                m.box(tree, "trunk", HOOF, -.3, 0, -.3, .6, q[3], .6);
                m.box(tree, "crown", LEAF, -1.6, q[3] - 1.2, -1.6, 3.2, 2.4, 3.2);
                m.box(tree, "top", LEAF, -1, q[3] + 1, -1, 2, 1.4, 2);
                m.box(tree, "fruit", BLOOM, -1.7, q[3] - .6, -1.1, 3.4, .7, 2.2);
            }
            var tail = m.pivot(body, "tail", 0, 13, 16.6, -.18, 0, 0);
            m.box(tail, "rope", STONE, -1, -13, 0, 2, 13, 2);
            m.box(tail, "tuft", CURL, -1.6, -18, -.5, 3.2, 6, 3);
            m.box(tail, "ring", GOLD, -1.3, -12.4, -.3, 2.6, 1, 2.6);
            // Wings: a carved shoulder, then three rows of feathers, each longer than the one above.
            for (int s : new int[] {-1, 1}) {
                var wing = m.pivot(body, s < 0 ? "wing_r" : "wing_l", s * 8.6, 12, -9, 0, 0, 0);
                m.box(wing, "shoulder", CURL, s < 0 ? -1.4 : 0, -4, -2.6, 1.4, 7, 6);
                m.box(wing, "arm", GOLD, s < 0 ? -1.6 : .2, 1.6, -2.4, 1.4, 1.5, 7);
                for (int r = 0; r < 3; r++)
                    for (int i = 0; i < 6; i++) {
                        double len = 12 + r * 8 + i * 2.4;
                        var f = m.pivot(
                                wing,
                                "f" + r + "_" + i,
                                s * (.4 + r * .5),
                                2 - r * .9,
                                2.2 + r * .4,
                                -.42 - i * .2 + r * .05,
                                0,
                                -s * .05 * r);
                        m.box(f, "quill", r == 1 ? LAPIS : FEATHER, -.2 - .01 * i, 0, -1.5, .4 + .02 * i, len, 3);
                        m.box(f, "tip", GOLD, -.24, len - .4, -1.2, .48, 1.2, 2.4);
                    }
            }
            // The king: high horned crown, square plaited beard to his chest, calm lit eyes.
            var head = m.pivot(body, "head", 0, 11, -17);
            m.box(head, "neck", FACE, -4, -2.6, -4, 8, 8, 6);
            m.box(head, "face", FACE, -4, 4, -8, 8, 10.6, 8);
            m.box(head, "hair", CURL, -5.4, 0, -4.8, 10.8, 13, 6.4);
            for (int s : new int[] {-1, 1}) {
                m.box(head, "lock" + s, CURL, s < 0 ? -6 : 3.6, -2.6, -6.4, 2.4, 9, 5.6);
                m.box(head, "eye" + s, EYE, s * 2 - .9, 9.4, -8.3, 1.8, 1, .5);
                m.box(head, "lid" + s, LAPIS, s * 2 - 1.2, 10.3, -8.5, 2.4, .5, .7);
                m.box(head, "brow" + s, CURL, s * 2.1 - 1.7, 11.2, -8.7, 3.4, .8, 1);
                m.box(head, "ear" + s, FACE, s < 0 ? -6 : 4.8, 8, -6.4, 1.2, 2.6, 2);
                m.box(head, "ring" + s, GOLD, s < 0 ? -6 : 5, 5.8, -6, 1, 2, 1.2);
                // Horns sweep round the crown in three pairs.
                for (int i = 0; i < 3; i++) {
                    m.box(
                            head,
                            "horn" + s + i,
                            GOLD,
                            s < 0 ? -5.4 + i * .3 : .5,
                            15.8 + i * 2.2,
                            -8.9 + i * .3,
                            4.9 - i * .3,
                            1,
                            1.2);
                    m.box(head, "horn_up" + s + i, GOLD, s < 0 ? -1.4 : .4, 16.6 + i * 2.2, -9 + i * .3, 1, 1.4, 1.2);
                }
            }
            m.box(head, "nose", FACE, -.8, 7, -9.4, 1.6, 3.6, 1.8);
            m.box(head, "moustache", CURL, -2.8, 5.8, -8.9, 5.6, 1.2, 1.6);
            m.box(head, "lips", GOLD, -1.3, 5.2, -8.6, 2.6, .6, .8);
            for (int i = 0; i < 5; i++)
                m.box(
                        head,
                        "beard" + i,
                        CURL,
                        -3.7 + i * 1.5,
                        -8 + Math.abs(i - 2) * .5,
                        -9.2 + Math.abs(i - 2) * .2,
                        1.4,
                        13 - Math.abs(i - 2) * .5,
                        2.8);
            for (int i = 0; i < 3; i++) m.box(head, "beard_band" + i, GOLD, -3.9, -6 + i * 3.6, -9.4, 7.8, .5, 2.6);
            m.box(head, "crown1", LAPIS, -4.8, 14.2, -8.4, 9.6, 5, 9);
            m.box(head, "crown2", LAPIS, -4.4, 19, -8, 8.8, 4, 8.2);
            m.box(head, "crown_band", GOLD, -5, 14, -8.7, 10, 1.2, 9.4);
            m.box(head, "crown_rim", GOLD, -4.7, 22.8, -8.3, 9.4, .9, 8.8);
            for (int i = 0; i < 6; i++) m.box(head, "plume" + i, FEATHER, -4.4 + i * 1.5, 23.6, -8, 1.3, 2.2, 8);
            return m.bake();
        }

        @Override
        public void setupAnim(BossRenderState s) {
            super.setupAnim(s);
            float t = s.ageInTicks, gait = s.walkAnimationPos * .16f, stride = Math.min(1, s.walkAnimationSpeed);
            for (int i = 0; i < 5; i++) {
                float a = gait + (i == 4 ? PI / 2 : i == 0 || i == 3 ? 0 : PI);
                legs[i].xRot = sin(a) * stride * .42f;
                legs[i].y -= Math.max(0, cos(a)) * stride * 1.6f * K;
            }
            float stamp = s.off ? 0 : s.arc(-.12f, .1f);
            body.xRot = stamp * .5f;
            if (!s.off && s.strike > 0) {
                // The blow is a stamp: both forelegs rise and come down together.
                float rise = Math.max(0, s.arc(1, -.05f));
                legs[0].xRot -= rise * .8f;
                legs[1].xRot -= rise * .8f;
                legs[0].y -= rise * 4 * K;
                legs[1].y -= rise * 4 * K;
            }
            head.yRot = s.yRot * RAD * .35f;
            head.xRot = s.xRot * RAD * .25f + sin(t * .03f) * .02f + stamp;
            tail.zRot = sin(t * .05f) * .22f;
            float open = .1f + sin(t * .035f) * .05f + stride * .06f;
            if (s.off) open += Math.max(-.1f, s.arc(1.35f, .15f));
            wingL.zRot = open;
            wingR.zRot = -open;
            wingL.yRot = open * .5f;
            wingR.yRot = -open * .5f;
            for (int i = 0; i < 6; i++) trees[i].zRot = sin(t * .05f + i * 1.3f) * .05f;
        }
    }
}
