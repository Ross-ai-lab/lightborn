package lightborn.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import lightborn.AstralChoir;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/**
 * The Astral Choir's ~420-block sky apparition: six sweeping iridescent aurora-feathered prism wings spanning the
 * horizon, flanking a radiant starlight prism-eye framed by two counter-rotating seraphic rings, tethered by four
 * cyan-and-rose aurora beams down into the ground Crystal Nave towers. Zero runes — pure geometric light.
 */
public final class AstralChoirSkyView {
    private AstralChoirSkyView() {}

    private static final Identifier BEAM = Identifier.withDefaultNamespace("textures/entity/beacon/beacon_beam.png");
    private static final Identifier ATLAS = MonsterKindRenderers.tex("astral_choir_materials");

    static void submit(LevelRenderContext ctx) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        var cam = ctx.levelState().cameraRenderState.pos;
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        float time = (mc.player.tickCount + partial) / 20f;
        double reach = mc.options.getEffectiveRenderDistance() * 16 * .74;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof AstralChoir choir) || !choir.isAlive()) continue;
            drawChoirSky(ctx, choir, cam.x, cam.y, cam.z, time, reach);
        }
    }

    private static void drawChoirSky(
            LevelRenderContext ctx,
            AstralChoir choir,
            double camX,
            double camY,
            double camZ,
            float time,
            double reach) {
        double dx = choir.getX() - camX, dz = choir.getZ() - camZ;
        double dist = Math.max(1, Math.sqrt(dx * dx + dz * dz));
        float ux = (float) (dx / dist), uz = (float) (dz / dist);
        float rx = -uz, rz = ux;
        double trueScale = Math.max(1.0, Math.min(dist, reach) / 135.0);
        double baseY = choir.getY() - camY;
        double trueY = baseY + 148.0 * trueScale;
        double d3 = Math.max(1.0, Math.sqrt(dx * dx + trueY * trueY + dz * dz));
        double maxSky = Math.max(42.0, reach * .92);
        double proj = d3 > maxSky ? maxSky / d3 : 1.0;

        float cx = (float) (dx * proj);
        float cy = (float) (trueY * proj);
        float cz = (float) (dz * proj);
        float r = (float) (40.0 * trueScale * proj);
        float scale = (float) (trueScale * proj);
        float botX = (float) (dx * proj), botY = (float) ((baseY + 52.0) * proj), botZ = (float) (dz * proj);
        float damage = Mth.clamp(1f - choir.getHealth() / Math.max(1f, choir.getMaxHealth()), 0f, 1f);
        float scroll = (time * .08f) % 1f;
        PoseStack pose = ctx.poseStack();

        // 1. Solid pearl prism-eye diamond + 6 opaque wing spines for crisp sky silhouette even by day.
        ctx.submitNodeCollector().submitCustomGeometry(pose, RenderTypes.entitySolid(ATLAS), (p, out) -> {
            diamond(p, out, cx + ux * .8f, cy, cz + uz * .8f, rx, rz, r * .62f, r * .92f, 232, 224, 255);
            wings(p, out, cx, cy, cz, rx, rz, ux, uz, r, time, damage, false);
        });

        // 2. Blazing iridescent aurora rings, prism core, 6 glowing feathered wings, and 4 tether beams.
        ctx.submitNodeCollector().submitCustomGeometry(pose, WardAuraRenderer.swirl(BEAM, 0, -scroll), (p, out) -> {
            ring(p, out, cx, cy, cz, rx, rz, r * .92f, r * 1.32f, 108, 238, 255, time * .25f, .92f);
            ring(p, out, cx, cy, cz, rx, rz, r * 1.38f, r * 1.88f, 255, 162, 208, -time * .18f, .78f);
            diamond(p, out, cx, cy, cz, rx, rz, r * .38f, r * .62f, 255, 250, 222);
            wings(p, out, cx, cy, cz, rx, rz, ux, uz, r, time, damage, true);
            for (int i = 0; i < 4; i++) {
                float sx = (i % 2 == 0 ? -1 : 1) * 19f * scale;
                float offZ = (i < 2 ? -1 : 1) * 10f * scale;
                tether(
                        p,
                        out,
                        cx + rx * sx * 1.3f,
                        cy - r * .7f,
                        cz + rz * sx * 1.3f,
                        botX + rx * sx + ux * offZ,
                        botY,
                        botZ + rz * sx + uz * offZ,
                        rx,
                        rz,
                        5.2f * scale,
                        i % 2 == 0);
            }
        });
    }

    private static void diamond(
            PoseStack.Pose p,
            VertexConsumer out,
            float cx,
            float cy,
            float cz,
            float rx,
            float rz,
            float w,
            float h,
            int cr,
            int cg,
            int cb) {
        v(p, out, cx, cy + h, cz, .05f, .05f, cr, cg, cb, 255);
        v(p, out, cx + rx * w, cy, cz + rz * w, .2f, .05f, cr, cg, cb, 255);
        v(p, out, cx, cy - h, cz, .2f, .25f, cr, cg, cb, 255);
        v(p, out, cx - rx * w, cy, cz - rz * w, .05f, .25f, cr, cg, cb, 255);
    }

    private static void ring(
            PoseStack.Pose p,
            VertexConsumer out,
            float cx,
            float cy,
            float cz,
            float rx,
            float rz,
            float rIn,
            float rOut,
            int cr,
            int cg,
            int cb,
            float rot,
            float str) {
        int segs = 32;
        int rr = Math.round(cr * str), gg = Math.round(cg * str), bb = Math.round(cb * str);
        for (int i = 0; i < segs; i++) {
            float a0 = rot + (float) (i * Math.PI * 2 / segs);
            float a1 = rot + (float) ((i + 1) * Math.PI * 2 / segs);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            v(p, out, cx + rx * c0 * rIn, cy + s0 * rIn, cz + rz * c0 * rIn, 0, 0, rr, gg, bb, 255);
            v(p, out, cx + rx * c1 * rIn, cy + s1 * rIn, cz + rz * c1 * rIn, 1, 0, rr, gg, bb, 255);
            v(p, out, cx + rx * c1 * rOut, cy + s1 * rOut, cz + rz * c1 * rOut, 1, 1, 0, 0, 0, 255);
            v(p, out, cx + rx * c0 * rOut, cy + s0 * rOut, cz + rz * c0 * rOut, 0, 1, 0, 0, 0, 255);
        }
    }

    /** Six massive sweeping aurora-feathered prism wings breathing across the entire sky! */
    private static void wings(
            PoseStack.Pose p,
            VertexConsumer out,
            float cx,
            float cy,
            float cz,
            float rx,
            float rz,
            float ux,
            float uz,
            float sunR,
            float time,
            float damage,
            boolean glowPass) {
        float[] baseTilt = {.52f, .05f, -.42f};
        float[] span = {5.2f, 4.6f, 3.6f};
        int[][] cols = {
            {116, 240, 255}, // upper aurora cyan
            {210, 128, 255}, // middle amethyst
            {255, 168, 206}, // lower rose-gold
        };
        for (int row = 0; row < 3; row++) {
            float beat = Mth.sin(time * .65f - row * .75f) * (.16f + damage * .10f);
            float elev = baseTilt[row] + beat;
            float wLen = sunR * span[row];
            float thick = sunR * (glowPass ? .42f : .22f);
            int[] c = glowPass ? cols[row] : new int[] {236, 232, 248};
            for (int side : new int[] {-1, 1}) {
                // 3 feather blades per wing for grand seraphic silhouette!
                for (int f = 0; f < 3; f++) {
                    float fLen = wLen * (1f - f * .2f);
                    float fAng = elev - f * .16f;
                    float bx = cx + rx * side * sunR * 1.1f;
                    float by = cy + sunR * (.25f - row * .28f);
                    float bz = cz + rz * side * sunR * 1.1f;
                    float tx = bx + rx * side * Mth.cos(fAng) * fLen + ux * (-f * sunR * .22f);
                    float ty = by + Mth.sin(fAng) * fLen;
                    float tz = bz + rz * side * Mth.cos(fAng) * fLen + uz * (-f * sunR * .22f);
                    // Reverse winding on the left side (side < 0) so both wings face the camera and survive solid
                    // culling.
                    if (side > 0) {
                        v(p, out, bx, by + thick, bz, 0, 0, c[0], c[1], c[2], 255);
                        v(p, out, bx, by - thick, bz, 0, 1, c[0], c[1], c[2], 255);
                        v(
                                p,
                                out,
                                tx,
                                ty - thick * .15f,
                                tz,
                                1,
                                1,
                                glowPass ? 0 : c[0],
                                glowPass ? 0 : c[1],
                                glowPass ? 0 : c[2],
                                255);
                        v(
                                p,
                                out,
                                tx,
                                ty + thick * .15f,
                                tz,
                                1,
                                0,
                                glowPass ? 0 : c[0],
                                glowPass ? 0 : c[1],
                                glowPass ? 0 : c[2],
                                255);
                    } else {
                        v(
                                p,
                                out,
                                tx,
                                ty + thick * .15f,
                                tz,
                                1,
                                0,
                                glowPass ? 0 : c[0],
                                glowPass ? 0 : c[1],
                                glowPass ? 0 : c[2],
                                255);
                        v(
                                p,
                                out,
                                tx,
                                ty - thick * .15f,
                                tz,
                                1,
                                1,
                                glowPass ? 0 : c[0],
                                glowPass ? 0 : c[1],
                                glowPass ? 0 : c[2],
                                255);
                        v(p, out, bx, by - thick, bz, 0, 1, c[0], c[1], c[2], 255);
                        v(p, out, bx, by + thick, bz, 0, 0, c[0], c[1], c[2], 255);
                    }
                }
            }
        }
    }

    private static void tether(
            PoseStack.Pose p,
            VertexConsumer out,
            float tx,
            float ty,
            float tz,
            float bx,
            float by,
            float bz,
            float rx,
            float rz,
            float half,
            boolean cyan) {
        float sx = rx * half, sz = rz * half;
        int r1 = cyan ? 116 : 255, g1 = cyan ? 236 : 162, b1 = cyan ? 255 : 210;
        v(p, out, bx - sx * .45f, by, bz - sz * .45f, 0, 0, r1, g1, b1, 255);
        v(p, out, bx + sx * .45f, by, bz + sz * .45f, 1, 0, r1, g1, b1, 255);
        v(p, out, tx + sx, ty, tz + sz, 1, 4, 180, 118, 255, 255);
        v(p, out, tx - sx, ty, tz - sz, 0, 4, 180, 118, 255, 255);
    }

    private static void v(
            PoseStack.Pose p,
            VertexConsumer out,
            float x,
            float y,
            float z,
            float u,
            float v,
            int r,
            int g,
            int b,
            int a) {
        out.addVertex(p, x, y, z)
                .setColor(r, g, b, a)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(15728880)
                .setNormal(p, 0, 1, 0);
    }
}
