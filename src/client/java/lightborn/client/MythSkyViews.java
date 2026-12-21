package lightborn.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import lightborn.Anansi;
import lightborn.BalorsEye;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

/**
 * What hangs in the sky over two of the mythology Cosmic bosses (2026-12-22), seen from far past the horizon. Over
 * Anansi, a web across the heavens: gold sparks run down its spokes to him, dew shines at its knots, and its strands
 * snap one by one as he is hurt. Over Balor's Eye, the eye itself, iron-lidded, dragged open on chains: shut to a slit
 * at first, wide and burning by the end. Each faces the viewer, is drawn once solid (so it shows against a bright sky)
 * and once as added light.
 */
public final class MythSkyViews {
    private MythSkyViews() {}

    private static final Identifier BEAM = Identifier.withDefaultNamespace("textures/entity/beacon/beacon_beam.png");
    private static final Identifier PLAIN = MonsterKindRenderers.tex("myth_sky");

    static void submit(LevelRenderContext ctx) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        var cam = ctx.levelState().cameraRenderState.pos;
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        float time = (mc.player.tickCount + partial) / 20f;
        double reach = mc.options.getEffectiveRenderDistance() * 16 * .74;
        for (var e : mc.level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity boss) || !boss.isAlive()) continue;
            if (!(boss instanceof Anansi) && !(boss instanceof BalorsEye)) continue;
            double x = Mth.lerp(partial, boss.xo, boss.getX()) - cam.x;
            double y = Mth.lerp(partial, boss.yo, boss.getY()) - cam.y;
            double z = Mth.lerp(partial, boss.zo, boss.getZ()) - cam.z;
            float hurt = Mth.clamp(1 - boss.getHealth() / Math.max(1, boss.getMaxHealth()), 0, 1);
            if (boss instanceof Anansi) web(ctx, new Plane(x, y, z, 156, 34, reach), y, time, hurt);
            else eye(ctx, new Plane(x, y, z, 205, 30, reach), y, time, hurt);
        }
    }

    /** A flat picture in the sky, square to the viewer: its middle, its right and its up, scaled to stay in view. */
    private static final class Plane {
        final float cx, cy, cz, rx, rz, ux, uy, uz, fx, fy, fz, scale;
        final double x, z, proj;

        Plane(double x, double y, double z, double height, double behind, double reach) {
            double flat = Math.max(1, Math.sqrt(x * x + z * z));
            double grow = Math.max(1, Math.min(flat, reach) / 150);
            double top = y + height * grow;
            double far = Math.max(1, Math.sqrt(x * x + top * top + z * z));
            double sky = Math.max(42, reach * .92);
            proj = far > sky ? sky / far : 1;
            this.x = x;
            this.z = z;
            fx = (float) (x / far);
            fy = (float) (top / far);
            fz = (float) (z / far);
            scale = (float) (grow * proj);
            float back = (float) behind * scale;
            cx = (float) (x * proj) + fx * back;
            cy = (float) (top * proj) + fy * back;
            cz = (float) (z * proj) + fz * back;
            rx = (float) (-z / flat);
            rz = (float) (x / flat);
            // up = right x forward
            ux = -rz * fy;
            uy = rz * fx - rx * fz;
            uz = rx * fy;
        }

        /** The point {@code a} right and {@code b} up of the middle, {@code near} blocks toward the viewer. */
        void at(
                PoseStack.Pose p,
                VertexConsumer out,
                float a,
                float b,
                float near,
                float u,
                float v,
                int rgb,
                float lit) {
            float k = scale, n = near * k;
            a *= k;
            b *= k;
            out.addVertex(p, cx + rx * a + ux * b - fx * n, cy + uy * b - fy * n, cz + rz * a + uz * b - fz * n)
                    .setColor(
                            (int) ((rgb >> 16 & 255) * lit),
                            (int) ((rgb >> 8 & 255) * lit),
                            (int) ((rgb & 255) * lit),
                            255)
                    .setUv(u, v)
                    .setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(15728880)
                    .setNormal(p, 0, 1, 0);
        }

        /** Four corners, drawn on both sides: whichever way round they come, one face is toward the viewer. */
        void quad(PoseStack.Pose p, VertexConsumer out, float[] q, float near, int c0, int c1, float l0, float l1) {
            for (int side = 0; side < 2; side++)
                for (int i = 0; i < 4; i++) {
                    int k = side == 0 ? i : 3 - i;
                    boolean second = k >= 2;
                    at(
                            p,
                            out,
                            q[k * 2],
                            q[k * 2 + 1],
                            near,
                            k == 0 || k == 3 ? 0 : 1,
                            second ? 1 : 0,
                            second ? c1 : c0,
                            second ? l1 : l0);
                }
        }

        /** A strand from one point to another, {@code w} blocks thick at each end. */
        void strand(
                PoseStack.Pose p,
                VertexConsumer out,
                float ax,
                float ay,
                float bx,
                float by,
                float w0,
                float w1,
                float near,
                int rgb,
                float l0,
                float l1) {
            float dx = bx - ax, dy = by - ay, len = Math.max(.001f, Mth.sqrt(dx * dx + dy * dy));
            float nx = -dy / len, ny = dx / len;
            quad(
                    p,
                    out,
                    new float[] {
                        ax - nx * w0,
                        ay - ny * w0,
                        ax + nx * w0,
                        ay + ny * w0,
                        bx + nx * w1,
                        by + ny * w1,
                        bx - nx * w1,
                        by - ny * w1
                    },
                    near,
                    rgb,
                    rgb,
                    l0,
                    l1);
        }

        void spark(PoseStack.Pose p, VertexConsumer out, float x, float y, float r, float near, int rgb, float lit) {
            quad(p, out, new float[] {x, y + r, x + r, y, x, y - r, x - r, y}, near, rgb, rgb, lit, lit);
        }
    }

    // ---------------------------------------------------------------- Anansi's web

    private static final int SPOKES = 18, RINGS = 10;

    private static float jitter(int i, int k) {
        return Mth.frac(Mth.sin(i * 12.9898f + k * 78.233f) * 43758.547f);
    }

    private static void web(LevelRenderContext ctx, Plane q, double y, float time, float hurt) {
        PoseStack pose = ctx.poseStack();
        ctx.submitNodeCollector()
                .submitCustomGeometry(
                        pose, RenderTypes.entitySolid(PLAIN), (p, out) -> webStrands(p, out, q, time, hurt, false));
        ctx.submitNodeCollector()
                .submitCustomGeometry(pose, WardAuraRenderer.swirl(BEAM, 0, -(time * .1f) % 1), (p, out) -> {
                    webStrands(p, out, q, time, hurt, true);
                    // Threads from the hub to his back: he hangs from the sky by them.
                    float foot = (float) ((y + 64) * q.proj);
                    for (int i = 0; i < 3; i++) {
                        float w = .9f * q.scale, off = (i - 1) * 7 * q.scale;
                        float tx = q.cx + q.rx * off * .3f, tz = q.cz + q.rz * off * .3f;
                        float bx = (float) (q.x * q.proj) + q.rx * off, bz = (float) (q.z * q.proj) + q.rz * off;
                        for (int side = 0; side < 2; side++)
                            for (int k = 0; k < 4; k++) {
                                int c = side == 0 ? k : 3 - k;
                                boolean top = c >= 2;
                                float s = (c == 0 || c == 3 ? -w : w) * (top ? .5f : 1);
                                out.addVertex(
                                                p,
                                                (top ? tx : bx) + q.rx * s,
                                                top ? q.cy : foot,
                                                (top ? tz : bz) + q.rz * s)
                                        .setColor(255, 214, 120, 255)
                                        .setUv(c == 0 || c == 3 ? 0 : 1, top ? 3 : 0)
                                        .setOverlay(OverlayTexture.NO_OVERLAY)
                                        .setLight(15728880)
                                        .setNormal(p, 0, 1, 0);
                            }
                    }
                });
    }

    private static void webStrands(
            PoseStack.Pose p, VertexConsumer out, Plane q, float time, float hurt, boolean glow) {
        float[] ang = new float[SPOKES + 1], len = new float[SPOKES + 1];
        for (int i = 0; i <= SPOKES; i++) {
            int s = i % SPOKES;
            ang[i] = (s + (jitter(s, 1) - .5f) * .5f) * Mth.TWO_PI / SPOKES + (i == SPOKES ? Mth.TWO_PI : 0);
            len[i] = 122 + jitter(s, 2) * 46;
        }
        float breathe = 1 + Mth.sin(time * .6f) * .012f;
        for (int i = 0; i < SPOKES; i++) {
            float c = Mth.cos(ang[i]) * breathe, s = Mth.sin(ang[i]) * breathe;
            boolean snapped = jitter(i, 9) < hurt * .4f;
            float end = snapped ? len[i] * (.35f + jitter(i, 4) * .3f) : len[i];
            if (glow) q.strand(p, out, 0, 0, c * end, s * end, 1.5f, .7f, .4f, 0xFFD27A, .55f, .12f);
            else q.strand(p, out, 0, 0, c * end, s * end, .62f, .34f, 0, 0xF6F1E2, 1, .86f);
            if (!glow) continue;
            // A story runs down the thread to him.
            float at = 1 - Mth.frac(time * (.09f + jitter(i, 5) * .06f) + jitter(i, 6));
            if (at * len[i] < end) q.spark(p, out, c * len[i] * at, s * len[i] * at, 2.6f, 1, 0xFFE9B0, .9f);
        }
        for (int k = 0; k < RINGS; k++)
            for (int i = 0; i < SPOKES; i++) {
                float f = (k + 1.1f) / (RINGS + .6f);
                float ax = Mth.cos(ang[i]) * len[i] * f * breathe, ay = Mth.sin(ang[i]) * len[i] * f * breathe;
                float bx = Mth.cos(ang[i + 1]) * len[i + 1] * f * breathe,
                        by = Mth.sin(ang[i + 1]) * len[i + 1] * f * breathe;
                boolean snapped = jitter(i + 31, k) < hurt * .72f;
                float sway = Mth.sin(time * .8f + i * 1.3f + k) * .012f;
                float px = ax, py = ay;
                int bits = snapped ? 2 : 5;
                for (int b = 1; b <= bits; b++) {
                    float g = b / 5f, sag = 1 - (.15f + sway) * 4 * g * (1 - g);
                    float nx = Mth.lerp(g, ax, bx) * sag, ny = Mth.lerp(g, ay, by) * sag;
                    if (snapped) { // the loose end hangs
                        nx = ax + (nx - ax) * .5f;
                        ny = ay - b * 5;
                    }
                    if (glow) q.strand(p, out, px, py, nx, ny, 1, 1, .4f, 0xFFC864, .26f, .26f);
                    else q.strand(p, out, px, py, nx, ny, .36f, .36f, 0, 0xEFE8D6, .94f, .94f);
                    px = nx;
                    py = ny;
                }
                if (!glow) continue;
                float twinkle = Mth.sin(time * (1.2f + jitter(i, k)) + jitter(k, i) * 6.28f);
                if (twinkle > 0)
                    q.spark(
                            p,
                            out,
                            ax,
                            ay,
                            1.2f + twinkle * 1.5f,
                            1,
                            (i + k) % 3 == 0 ? 0x9FE8FF : 0xFFF2CF,
                            twinkle * .85f);
            }
        if (glow) for (int i = 0; i < 3; i++) q.spark(p, out, 0, 0, 5 + i * 5, 1.4f, 0xFFD88A, .5f - i * .14f);
    }

    // ---------------------------------------------------------------- Balor's great eye

    private static final int COLUMNS = 36;
    private static final float WIDE = 104, TALL = 50;

    private static void eye(LevelRenderContext ctx, Plane q, double y, float time, float hurt) {
        // It opens as Balor is hurt; every nine seconds or so it blinks.
        float blink = Mth.frac(time / 9.3f) * 9.3f;
        float shut = blink < .5f ? Mth.sin(blink / .5f * Mth.PI) : 0;
        float open = (.24f + .72f * (float) Math.pow(hurt, .8) + Mth.sin(time * .5f) * .02f) * (1 - shut * .96f);
        float look = Mth.sin(time * .23f) * 14 + Mth.sin(time * .071f) * 10;
        PoseStack pose = ctx.poseStack();
        ctx.submitNodeCollector().submitCustomGeometry(pose, RenderTypes.entitySolid(PLAIN), (p, out) -> {
            for (int i = 0; i < COLUMNS; i++) {
                float a = -1 + 2f * i / COLUMNS, b = -1 + 2f * (i + 1) / COLUMNS;
                float oa = slit(a) * open, ob = slit(b) * open;
                column(p, out, q, a, b, -oa, -ob, oa, ob, 0, 0xA8321A, 0xC2481F);
                // The lids: riveted iron plates, darker toward the slit, with a rim of old bronze.
                int plate = i / 3 % 2 == 0 ? 0x6B6670 : 0x5C5862;
                column(p, out, q, a, b, oa, ob, outer(a), outer(b), .6f, 0x3A363E, plate);
                column(p, out, q, a, b, -outer(a) * .8f, -outer(b) * .8f, -oa, -ob, .6f, plate, 0x3A363E);
                column(p, out, q, a, b, oa - .6f, ob - .6f, oa + 2.6f, ob + 2.6f, 1.2f, 0x8C6236, 0xB98A4C);
                column(p, out, q, a, b, -oa - 2.6f, -ob - 2.6f, -oa + .6f, -ob + .6f, 1.2f, 0xB98A4C, 0x8C6236);
                if (i % 3 == 1) {
                    q.spark(p, out, a * WIDE, Mth.lerp(.6f, oa, outer(a)), 1.7f, 1.4f, 0xC79A5A, 1);
                    q.spark(p, out, a * WIDE, -Mth.lerp(.6f, oa, outer(a) * .8f), 1.5f, 1.4f, 0xC79A5A, 1);
                    // Iron lashes.
                    q.strand(
                            p,
                            out,
                            a * WIDE,
                            outer(a) - 1,
                            a * WIDE * 1.13f,
                            outer(a) + 15 - Math.abs(a) * 6,
                            1.8f,
                            .1f,
                            .3f,
                            0x4A464E,
                            1,
                            1);
                }
            }
            disc(p, out, q, look, 41, open, .15f, 0x8E1E0C, 0xD2480F);
            disc(p, out, q, look, 31, open, .3f, 0xF07818, 0xF9A32A);
            disc(p, out, q, look, 17, open, .4f, 0xFFD25A, 0xFFE68C);
            // The slit pupil narrows as the eye opens.
            float half = 7.5f - open * 3.5f;
            for (int i = 0; i < 8; i++) {
                float a = -half + 2 * half * i / 8, b = -half + 2 * half * (i + 1) / 8;
                float ha =
                        Math.min(36 * Mth.sqrt(Math.max(0, 1 - a * a / (half * half))), slit((look + a) / WIDE) * open);
                float hb =
                        Math.min(36 * Mth.sqrt(Math.max(0, 1 - b * b / (half * half))), slit((look + b) / WIDE) * open);
                q.quad(
                        p,
                        out,
                        new float[] {look + a, -ha, look + b, -hb, look + b, hb, look + a, ha},
                        .5f,
                        0x120608,
                        0x120608,
                        1,
                        1);
            }
            // Four chains haul the upper lid up out of sight.
            for (int i = 0; i < 4; i++) {
                float a = -.6f + i * .4f, x = a * WIDE, foot = Mth.lerp(.35f, slit(a) * open, outer(a));
                for (int k = 0; k < 16; k++) {
                    float top = foot + k * 9.4f, sway = Mth.sin(time * .5f + k * .3f + i) * .8f;
                    float w = k % 2 == 0 ? 2.1f : .8f;
                    q.strand(
                            p,
                            out,
                            x * (1 + k * .012f) + sway,
                            top,
                            x * (1 + (k + 1) * .012f) + sway,
                            top + 10,
                            w,
                            w,
                            1.6f,
                            k % 2 == 0 ? 0x77727C : 0x55515A,
                            1,
                            1);
                }
                q.strand(p, out, x - 3, foot - 1, x + 4, foot - 6, 1.6f, .5f, 1.8f, 0xB98A4C, 1, 1);
            }
        });
        ctx.submitNodeCollector()
                .submitCustomGeometry(pose, WardAuraRenderer.swirl(BEAM, 0, -(time * .3f) % 1), (p, out) -> {
                    float heat = .35f + hurt * .5f;
                    for (int i = 0; i < 40; i++) { // fire licks out between the lids
                        float a = -.94f + 1.88f * (i + .5f) / 40, w = 3.4f;
                        float edge = slit(a) * open,
                                flick = .5f + .5f * Mth.sin(time * (3 + jitter(i, 3) * 3) + i * 1.9f);
                        float rise = (7 + 20 * flick) * (.4f + hurt) * (1 - shut);
                        q.strand(
                                p,
                                out,
                                a * WIDE,
                                edge - 2,
                                a * WIDE * 1.03f,
                                edge + rise,
                                w,
                                .2f,
                                2,
                                0xFF7A20,
                                heat,
                                0);
                        q.strand(
                                p,
                                out,
                                a * WIDE,
                                2 - edge,
                                a * WIDE * 1.03f,
                                2 - edge - rise * .6f,
                                w,
                                .2f,
                                2,
                                0xFF5A14,
                                heat * .8f,
                                0);
                    }
                    for (int i = 0; i < 24; i++) { // the iris burns outward
                        float an = i * Mth.TWO_PI / 24 + time * .12f, c = Mth.cos(an), s = Mth.sin(an);
                        float r0 = 12, r1 = 30 + 8 * Mth.sin(time * 2 + i * 2.3f);
                        float lid0 = slit((look + c * r0) / WIDE) * open, lid1 = slit((look + c * r1) / WIDE) * open;
                        if (Math.abs(s * r0) > lid0) continue;
                        float y1 = Mth.clamp(s * r1, -lid1, lid1);
                        q.strand(p, out, look + c * r0, s * r0, look + c * r1, y1, 1.2f, 2.6f, 1, 0xFFB040, .7f, 0);
                    }
                    // The light of its look falls on the ring of stones below.
                    float foot = (float) ((y + 84) * q.proj);
                    float[] half = {9 * q.scale, 20 * q.scale};
                    for (int layer = 0; layer < 2; layer++) {
                        float w = half[layer], l = (layer == 0 ? .55f : .28f) * (.35f + hurt * .65f) * (1 - shut);
                        float bx = (float) (q.x * q.proj), bz = (float) (q.z * q.proj);
                        for (int side = 0; side < 2; side++)
                            for (int k = 0; k < 4; k++) {
                                int c = side == 0 ? k : 3 - k;
                                boolean top = c >= 2;
                                float s = (c == 0 || c == 3 ? -w : w) * (top ? .35f : 1);
                                out.addVertex(
                                                p,
                                                (top ? q.cx : bx) + q.rx * s,
                                                top ? q.cy : foot,
                                                (top ? q.cz : bz) + q.rz * s)
                                        .setColor((int) (255 * l), (int) (120 * l), (int) (36 * l), 255)
                                        .setUv(c == 0 || c == 3 ? 0 : 1, top ? 4 : 0)
                                        .setOverlay(OverlayTexture.NO_OVERLAY)
                                        .setLight(15728880)
                                        .setNormal(p, 0, 1, 0);
                            }
                    }
                });
    }

    /** Half the height of the fully open eye at {@code a}, -1 to 1 across it. */
    private static float slit(float a) {
        return Math.abs(a) >= 1 ? 0 : 43 * (float) Math.pow(1 - a * a, .85);
    }

    /** The top of the upper lid. */
    private static float outer(float a) {
        return Math.abs(a) >= 1 ? 0 : TALL * 1.25f * (float) Math.pow(1 - a * a * a * a, .7);
    }

    private static void column(
            PoseStack.Pose p,
            VertexConsumer out,
            Plane q,
            float a,
            float b,
            float lowA,
            float lowB,
            float highA,
            float highB,
            float near,
            int low,
            int high) {
        q.quad(
                p,
                out,
                new float[] {a * WIDE, lowA, b * WIDE, lowB, b * WIDE, highB, a * WIDE, highA},
                near,
                low,
                high,
                1,
                1);
    }

    /** A round of the iris, cut off by the lids. */
    private static void disc(
            PoseStack.Pose p,
            VertexConsumer out,
            Plane q,
            float cx,
            float r,
            float open,
            float near,
            int low,
            int high) {
        for (int i = 0; i < 20; i++) {
            float a = r * (-1 + 2f * i / 20), b = r * (-1 + 2f * (i + 1) / 20);
            float ha = Math.min(Mth.sqrt(Math.max(0, r * r - a * a)), slit((cx + a) / WIDE) * open);
            float hb = Math.min(Mth.sqrt(Math.max(0, r * r - b * b)), slit((cx + b) / WIDE) * open);
            q.quad(p, out, new float[] {cx + a, -ha, cx + b, -hb, cx + b, hb, cx + a, ha}, near, low, high, 1, 1);
        }
    }
}
