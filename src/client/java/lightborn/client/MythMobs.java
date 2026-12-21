package lightborn.client;

import static net.minecraft.util.Mth.cos;
import static net.minecraft.util.Mth.sin;

import java.util.function.Function;
import java.util.function.ToIntFunction;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Mob;

/**
 * The three mythology monsters' bodies (2026-12-22), in pixels, 16 to a block: the hopping Jiangshi, the Minotaur and
 * the Kelpie. Atlases: 512 by 128, eight 128 by 64 tiles each, from tools/make_myth_art.py.
 */
public final class MythMobs {
    private MythMobs() {}

    private static final float RAD = (float) Math.PI / 180;

    /** A living state plus the one number each kind poses by: a minotaur's mood, whether a kelpie has shown itself. */
    public static final class State extends LivingEntityRenderState {
        public int mood;
        public boolean air;
        public float swing;
    }

    /** Skin, full-bright glow over it, and the mood read off the creature. */
    public static final class Renderer<E extends Mob, M extends EntityModel<State>> extends MobRenderer<E, State, M> {
        private final Identifier skin;
        private final ToIntFunction<E> mood;

        public Renderer(
                EntityRendererProvider.Context ctx,
                String name,
                Function<ModelPart, M> model,
                float shadow,
                ToIntFunction<E> mood) {
            super(ctx, model.apply(ctx.bakeLayer(MythRenderer.layerOf(name))), shadow);
            this.skin = MonsterKindRenderers.tex(name);
            this.mood = mood;
            Identifier glow = MonsterKindRenderers.tex(name + "_glow");
            addLayer(new EyesLayer<State, M>(this) {
                @Override
                public RenderType renderType() {
                    return RenderTypes.eyes(glow);
                }
            });
        }

        @Override
        public State createRenderState() {
            return new State();
        }

        @Override
        public void extractRenderState(E mob, State state, float partial) {
            super.extractRenderState(mob, state, partial);
            state.mood = mood.applyAsInt(mob);
            state.air = !mob.onGround();
            state.swing = mob.getSwingAnimation(partial);
        }

        @Override
        public Identifier getTextureLocation(State state) {
            return skin;
        }
    }

    private static ModelKit kit() {
        return new ModelKit(1, 128, 64, 2);
    }

    // ---------------------------------------------------------------- Jiangshi

    /** A stiff corpse in a court robe: arms straight out, a round tasselled hat, a paper charm over its face. */
    public static final class JiangshiModel extends EntityModel<State> {
        private static final int ROBE = 0, TRIM = 1, RED = 2, SKIN = 3, EYE = 4, HAIR = 5, PAPER = 6, NAIL = 7;
        private final ModelPart figure, body, head, charm, queue, armL, armR;

        public JiangshiModel(ModelPart root) {
            super(root);
            figure = root.getChild("figure");
            body = figure.getChild("body");
            head = body.getChild("head");
            charm = head.getChild("charm");
            queue = head.getChild("queue");
            armL = body.getChild("arm_l");
            armR = body.getChild("arm_r");
        }

        public static LayerDefinition layer() {
            var m = kit();
            var body = m.pivot(m.figure, "body", 0, 0, 0);
            for (int s : new int[] {-1, 1}) m.box(body, "shoe" + s, HAIR, s * 2.4 - 1.7, 0, -4, 3.4, 2.2, 6.5);
            m.box(body, "skirt", ROBE, -5, 1.6, -3, 10, 12.4, 6);
            m.box(body, "hem", TRIM, -5.3, 1.4, -3.3, 10.6, 2, 6.6);
            m.box(body, "waist", RED, -5.2, 13, -3.2, 10.4, 1.6, 6.4);
            m.box(body, "torso", ROBE, -5, 14, -3, 10, 11, 6);
            m.box(body, "badge", TRIM, -3, 16, -3.4, 6, 6, .6);
            m.box(body, "collar", RED, -3.4, 24, -3.3, 6.8, 1.6, 6.6);
            m.box(body, "beads", RED, -1, 14.5, -3.6, 2, 10, .5);
            for (int s : new int[] {-1, 1}) {
                var arm = m.pivot(body, s < 0 ? "arm_r" : "arm_l", s * 6.6, 23, 0);
                m.box(arm, "sleeve", ROBE, -2, -2.4, -11, 4, 4.6, 13);
                m.box(arm, "cuff", TRIM, -2.5, -3.2, -12.5, 5, 6, 2.2);
                m.box(arm, "hand", SKIN, -1.5, -1.2, -16, 3, 2, 4);
                for (int f = 0; f < 3; f++) m.box(arm, "nail" + f, NAIL, -1.4 + f, -1, -19, .7, .7, 3.4);
            }
            var head = m.pivot(body, "head", 0, 25, 0);
            m.box(head, "skull", SKIN, -4, 0, -4, 8, 8, 8);
            for (int s : new int[] {-1, 1}) m.box(head, "eye" + s, EYE, s * 2 - .9, 3.6, -4.3, 1.8, 1.2, .6);
            m.box(head, "mouth", HAIR, -1.6, 1, -4.2, 3.2, .8, .5);
            m.box(head, "brim", HAIR, -5.4, 7, -5.4, 10.8, 1.8, 10.8);
            m.box(head, "crown", HAIR, -3.6, 8.6, -3.6, 7.2, 3, 7.2);
            m.box(head, "fringe", RED, -3.9, 8.5, -3.9, 7.8, 1.2, 7.8);
            m.box(head, "knob", RED, -1, 11.4, -1, 2, 2.2, 2);
            var charm = m.pivot(head, "charm", 0, 8, -5.5);
            m.box(charm, "paper", PAPER, -1.6, -8.4, -.1, 3.2, 8.4, .2);
            var queue = m.pivot(head, "queue", 0, 5, 4);
            m.box(queue, "braid", HAIR, -.9, -16, 0, 1.8, 16, 1.4);
            m.box(queue, "ribbon", RED, -1.1, -16.4, -.2, 2.2, 1.6, 1.8);
            return m.bake();
        }

        @Override
        public void setupAnim(State s) {
            super.setupAnim(s);
            float t = s.ageInTicks;
            // In the air it tips back like a plank and lands upright; standing, it sways from the ankles.
            figure.xRot = s.air ? -.12f : sin(t * .06f) * .02f;
            figure.zRot = s.air ? 0 : sin(t * .045f) * .03f;
            head.yRot = s.yRot * RAD * .5f;
            float lift = s.air ? .14f : 0, bob = sin(t * .08f) * .025f;
            armL.xRot = -lift + bob;
            armR.xRot = -lift - bob;
            charm.xRot = (s.air ? -.75f : 0) + sin(t * .13f) * .08f;
            queue.xRot = (s.air ? .5f : .06f) + sin(t * .1f) * .04f;
        }
    }

    // ---------------------------------------------------------------- Minotaur

    /** A bull-headed giant on hooves, bronze on its arm and nose, with a double axe. */
    public static final class MinotaurModel extends EntityModel<State> {
        private static final int HIDE = 0, FUR = 1, HORN = 2, BRONZE = 3, EYE = 4, LEATHER = 5, HOOF = 6, WOOD = 7;
        private final ModelPart hips, body, head, armL, armR, legL, legR, tail;

        public MinotaurModel(ModelPart root) {
            super(root);
            hips = root.getChild("figure").getChild("hips");
            body = hips.getChild("body");
            head = body.getChild("head");
            armL = body.getChild("arm_l");
            armR = body.getChild("arm_r");
            legL = hips.getChild("leg_l");
            legR = hips.getChild("leg_r");
            tail = hips.getChild("tail");
        }

        public static LayerDefinition layer() {
            var m = kit();
            var hips = m.pivot(m.figure, "hips", 0, 18, 1);
            for (int s : new int[] {-1, 1}) {
                var leg = m.pivot(hips, s < 0 ? "leg_r" : "leg_l", s * 4, 0, 0);
                m.box(leg, "thigh", FUR, -3.2, -9, -3.4, 6.4, 10, 7.4);
                m.box(leg, "shin", FUR, -2.2, -16, .2, 4.4, 8, 4.4);
                m.box(leg, "hoof", HOOF, -2.7, -18, -2, 5.4, 2.6, 6.4);
            }
            m.box(hips, "kilt", LEATHER, -6.6, -6, -4.4, 13.2, 7.4, 8.8);
            m.box(hips, "belt", BRONZE, -6.9, .4, -4.7, 13.8, 2, 9.4);
            m.box(hips, "buckle", BRONZE, -2, -.4, -5.4, 4, 3.6, 1);
            var tail = m.pivot(hips, "tail", 0, 0, 4.4, .35, 0, 0);
            m.box(tail, "cord", HIDE, -.7, -13, -.7, 1.4, 13, 1.4);
            m.box(tail, "tuft", FUR, -1.5, -16.5, -1.5, 3, 4.5, 3);
            var body = m.pivot(hips, "body", 0, 1.5, 0, .12, 0, 0);
            m.box(body, "belly", HIDE, -6.4, 0, -3.8, 12.8, 8, 7.8);
            m.box(body, "chest", HIDE, -9, 7, -5, 18, 10.5, 10.6);
            m.box(body, "mane", FUR, -7.4, 9, 4, 14.8, 11, 4);
            m.box(body, "strap", LEATHER, -1.5, 1, -5.6, 3, 16, 1);
            for (int s : new int[] {-1, 1}) {
                var arm = m.pivot(body, s < 0 ? "arm_r" : "arm_l", s * 11.4, 15, 0);
                m.box(arm, "shoulder", HIDE, -3.6, -8, -3.8, 7.2, 10, 7.6);
                m.box(arm, "fore", HIDE, -2.8, -17, -3.2, 5.6, 10, 6);
                m.box(arm, "bracer", BRONZE, -3.2, -15.5, -3.6, 6.4, 4.4, 6.8);
                m.box(arm, "fist", HIDE, -3, -20, -3.4, 6, 4, 6.4);
                if (s > 0) continue;
                var axe = m.pivot(arm, "axe", 0, -18.4, -1, 1.35, 0, 0);
                m.box(axe, "haft", WOOD, -.9, -10, -.9, 1.8, 36, 1.8);
                for (int b : new int[] {-1, 1}) {
                    m.box(axe, "neck" + b, BRONZE, b < 0 ? -4 : 0, 18, -.8, 4, 4.4, 1.6);
                    m.box(axe, "blade" + b, BRONZE, b < 0 ? -8.4 : 4, 14.6, -.6, 4.4, 11.2, 1.2);
                    m.box(axe, "edge" + b, HORN, b < 0 ? -9.8 : 8.4, 13.6, -.4, 1.4, 13.2, .8);
                }
                m.box(axe, "cap", BRONZE, -1.4, 25, -1.4, 2.8, 2, 2.8);
            }
            var head = m.pivot(body, "head", 0, 16, -4.5);
            m.box(head, "skull", FUR, -4.8, -1, -6.4, 9.6, 9, 9);
            m.box(head, "snout", HIDE, -3.2, -1.8, -11, 6.4, 5.4, 5.4);
            m.box(head, "jaw", HIDE, -2.6, -3.2, -10, 5.2, 1.6, 7);
            m.box(head, "ring", BRONZE, -1.6, -3.6, -11.8, 3.2, 2.8, .8);
            m.box(head, "poll", FUR, -3, 7, -6, 6, 2.4, 6);
            for (int s : new int[] {-1, 1}) {
                m.box(head, "eye" + s, EYE, s * 3.6 - .9, 3.8, -6.8, 1.8, 1.6, .8);
                m.box(head, "ear" + s, HIDE, s < 0 ? -9.2 : 4.8, 3, -2.4, 4.4, 2, 1.6);
                var horn = m.pivot(head, "horn" + s, s * 4.4, 6.6, -2.4, 0, 0, s * -.12);
                m.box(horn, "root", HORN, s < 0 ? -6.4 : 0, -1.4, -1.5, 6.4, 3, 3);
                var tip = m.pivot(horn, "tip", s * 5.8, .4, 0, .35, 0, s * .18);
                m.box(tip, "mid", HORN, -1.1, 0, -1.1, 2.2, 5.6, 2.2);
                m.box(tip, "point", HORN, -.6, 5.4, -.6, 1.2, 4, 1.2);
            }
            return m.bake();
        }

        @Override
        public void setupAnim(State s) {
            super.setupAnim(s);
            float t = s.ageInTicks, gait = s.walkAnimationPos * .5f, stride = Math.min(1, s.walkAnimationSpeed);
            legL.xRot = sin(gait) * stride * .8f;
            legR.xRot = -sin(gait) * stride * .8f;
            armL.xRot = -sin(gait) * stride * .5f;
            armR.xRot = -.35f + sin(gait) * stride * .3f;
            armL.zRot = -.12f - sin(t * .06f) * .03f;
            armR.zRot = .12f + sin(t * .06f) * .03f;
            tail.zRot = sin(t * .12f) * .3f;
            body.xRot += sin(t * .06f) * .02f;
            head.yRot = s.yRot * RAD * .7f;
            head.xRot = s.xRot * RAD * .5f;
            if (s.swing > 0) armR.xRot -= sin(s.swing * (float) Math.PI) * 1.9f;
            switch (s.mood) {
                case 1 -> { // pawing: head down, one hoof scraping
                    body.xRot += .5f;
                    head.xRot = .15f;
                    head.yRot = 0;
                    legR.xRot = -.35f + sin(t * .9f) * .5f;
                }
                case 2 -> { // charging: horns first, arms back
                    body.xRot += .85f;
                    head.xRot = -.1f;
                    head.yRot = 0;
                    armL.xRot = .9f;
                    armR.xRot = .7f;
                }
                case 3 -> { // reeling
                    hips.zRot = sin(t * .28f) * .16f;
                    hips.xRot = -.1f + cos(t * .28f) * .1f;
                    head.zRot = sin(t * .4f) * .3f;
                    armL.zRot = -.7f;
                    armR.zRot = .5f;
                }
                default -> {}
            }
        }
    }

    // ---------------------------------------------------------------- Kelpie

    /** A black water horse; once it shows itself, weed hangs from its mane and back and its jaw drops open. */
    public static final class KelpieModel extends EntityModel<State> {
        private static final int COAT = 0, WET = 1, WEED = 2, HOOF = 3, EYE = 4, TOOTH = 5, MANE = 6, CALM = 7;
        private final ModelPart body, neck, head, jaw, calm, wild, tail;
        private final ModelPart[] legs = new ModelPart[4], weeds = new ModelPart[8];

        public KelpieModel(ModelPart root) {
            super(root);
            body = root.getChild("figure").getChild("body");
            neck = body.getChild("neck");
            head = neck.getChild("head");
            jaw = head.getChild("jaw");
            calm = head.getChild("calm");
            wild = head.getChild("wild");
            tail = body.getChild("tail");
            for (int i = 0; i < 4; i++) legs[i] = body.getChild("leg" + i);
            for (int i = 0; i < 8; i++) weeds[i] = (i < 4 ? neck : body).getChild("weed" + i);
        }

        public static LayerDefinition layer() {
            var m = kit();
            var body = m.pivot(m.figure, "body", 0, 17, 8);
            m.box(body, "barrel", COAT, -5, -1, -18, 10, 10, 20);
            m.box(body, "haunch", COAT, -5.4, 0, -6, 10.8, 9.6, 9);
            m.box(body, "chest", COAT, -4.6, -.4, -20, 9.2, 9.4, 4);
            m.box(body, "sheen", WET, -5.2, 6.4, -17, 10.4, 2.9, 18);
            for (int i = 0; i < 4; i++) {
                double x = i % 2 == 0 ? -3.2 : 3.2, z = i < 2 ? -16.4 : 1;
                var leg = m.pivot(body, "leg" + i, x, 1, z);
                m.box(leg, "upper", COAT, -2, -9, -2.2, 4, 10, 4.6);
                m.box(leg, "lower", WET, -1.4, -16, -1.4, 2.8, 8, 3);
                m.box(leg, "feather", WEED, -2, -17, -2, 4, 4, 4);
                m.box(leg, "hoof", HOOF, -1.8, -18, -2, 3.6, 2.2, 4);
            }
            var tail = m.pivot(body, "tail", 0, 8, 3, .5, 0, 0);
            m.box(tail, "hair", MANE, -1.6, -16, -1, 3.2, 17, 2.6);
            m.box(tail, "weed", WEED, -2.4, -19, .2, 4.8, 19, 0);
            for (int i = 4; i < 8; i++) {
                int s = i % 2 == 0 ? -1 : 1;
                var weed = m.pivot(body, "weed" + i, s * 5.3, 7.6, i < 6 ? -14 : -3);
                m.box(weed, "strip", WEED, 0, -13, -3.5, 0, 13, 7);
            }
            var neck = m.pivot(body, "neck", 0, 6, -18, .55, 0, 0);
            m.box(neck, "column", COAT, -2.4, -1, -3.6, 4.8, 14, 7);
            m.box(neck, "crest", MANE, -1, 0, 3, 2, 15, 2.6);
            for (int i = 0; i < 4; i++) {
                int s = i % 2 == 0 ? -1 : 1;
                var weed = m.pivot(neck, "weed" + i, s * 1.4, 12.5 - i * 1.8, 3.4, 0, 0, s * .1);
                m.box(weed, "strip", WEED, 0, -11, -2.6, 0, 11, 5.2);
            }
            var head = m.pivot(neck, "head", 0, 12, -1, .2, 0, 0);
            m.box(head, "skull", COAT, -2.8, -1.4, -5, 5.6, 6, 7);
            m.box(head, "muzzle", COAT, -2.1, -.8, -11.5, 4.2, 4, 7);
            m.box(head, "nose", WET, -2.2, .4, -12, 4.4, 2.6, 1.4);
            m.box(head, "forelock", MANE, -1.2, 3.6, -5.6, 2.4, 1.6, 5);
            for (int s : new int[] {-1, 1}) m.box(head, "ear" + s, COAT, s * 1.8 - .7, 4.4, .4, 1.4, 3.4, 1);
            var jaw = m.pivot(head, "jaw", 0, -.6, -4);
            m.box(jaw, "bone", WET, -1.8, -1.7, -7, 3.6, 1.8, 7);
            var calm = m.pivot(head, "calm", 0, 0, 0);
            var wild = m.pivot(head, "wild", 0, 0, 0);
            for (int s : new int[] {-1, 1}) {
                m.box(calm, "eye" + s, CALM, s * 2.6 - .5, 1.8, -4.2, 1, 1.3, 1.7);
                m.box(wild, "eye" + s, EYE, s * 2.7 - .6, 1.5, -4.6, 1.2, 1.9, 2.3);
            }
            m.box(wild, "teeth_top", TOOTH, -1.9, -1.9, -11.2, 3.8, 1.4, 6);
            m.box(jaw, "teeth_low", TOOTH, -1.5, -.2, -6.8, 3, 1.1, 5.4);
            return m.bake();
        }

        @Override
        public void setupAnim(State s) {
            super.setupAnim(s);
            boolean shown = s.mood > 0;
            float t = s.ageInTicks, gait = s.walkAnimationPos * .6f, stride = Math.min(1, s.walkAnimationSpeed);
            for (int i = 0; i < 4; i++)
                legs[i].xRot = sin(gait + (i == 0 || i == 3 ? 0 : (float) Math.PI)) * stride * .75f;
            calm.visible = !shown;
            wild.visible = shown;
            for (int i = 0; i < 8; i++) {
                weeds[i].visible = shown;
                weeds[i].xRot = sin(t * .09f + i) * .1f + stride * .25f;
                weeds[i].zRot += (i % 2 == 0 ? -1 : 1) * (.06f + sin(t * .11f + i * .8f) * .05f);
            }
            neck.xRot += shown ? .12f + sin(t * .1f) * .05f : sin(t * .035f) * .06f;
            neck.yRot = s.yRot * RAD * .4f;
            head.yRot = s.yRot * RAD * .3f;
            jaw.xRot = shown ? .42f + sin(t * .25f) * .1f : 0;
            tail.zRot = sin(t * .07f) * .15f;
            if (s.swing > 0) {
                float bite = sin(s.swing * (float) Math.PI);
                neck.xRot += bite * .5f;
                jaw.xRot += bite * .5f;
            }
            if (s.mood == 2) { // rearing, the moment it shows itself
                body.xRot = -.6f;
                legs[0].xRot = -1.1f + sin(t * .7f) * .4f;
                legs[1].xRot = -1.1f - sin(t * .7f) * .4f;
                legs[2].xRot = .6f;
                legs[3].xRot = .6f;
            }
        }
    }
}
