package lightborn.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import lightborn.EclipseLeviathan;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/**
 * The Eclipse Leviathan's ~400-block Cosmic sky apparition (owner, 2026-12-14): whenever an Eclipse Leviathan is
 * alive in the world, draws a shattered Black Sun ringed by a blazing golden-crimson corona, a 36-segment colossal 3D
 * celestial serpent coiling through the heavens around it, and golden solar tether beams pouring down into its ground
 * Solar Nexus. Projected inside 74% of the effective render distance (like {@link LighthouseView}) so it fills the sky
 * cleanly without ever being clipped by fog or causing entity chunk-section lag.
 */
public final class EclipseLeviathanSkyView {
    private EclipseLeviathanSkyView() {}

    private static final Identifier BEAM = Identifier.withDefaultNamespace("textures/entity/beacon/beacon_beam.png");
    private static final Identifier ATLAS = MonsterKindRenderers.tex("eclipse_leviathan_materials");

    static void submit(LevelRenderContext ctx) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        var cam = ctx.levelState().cameraRenderState.pos;
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        float time = (mc.player.tickCount + partial) / 20f;
        double reach = mc.options.getEffectiveRenderDistance() * 16 * .74;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof EclipseLeviathan lev) || !lev.isAlive()) continue;
            drawLeviathanSky(ctx, lev, cam.x, cam.y, cam.z, time, reach);
        }
    }

    private static void drawLeviathanSky(
            LevelRenderContext ctx,
            EclipseLeviathan lev,
            double camX,
            double camY,
            double camZ,
            float time,
            double reach) {
        double dx = lev.getX() - camX, dz = lev.getZ() - camZ;
        double dist = Math.max(1, Math.sqrt(dx * dx + dz * dz));
        // Keep the colossal Black Sun and sky serpent inside render distance with monumental angular presence.
        double shown = Math.min(dist, reach);
        float ux = (float) (dx / dist), uz = (float) (dz / dist);
        // Horizontal camera-right basis vector perpendicular to the line of sight.
        float rx = -uz, rz = ux;
        // Monumental Cosmic scale: never shrinks small up close, so even standing beside the 128-block Elder
        // World-Tree the shattered Black Sun hovers ~138 blocks high (~108 blocks wide) with a ~300-440 block serpent
        // coiling above it. If its 3D distance exceeds the fog sphere (e.g. low render distance), project position and
        // size uniformly along the camera ray so its apparent sky size stays identical and fog never hides it.
        double trueScale = Math.max(1.0, Math.min(dist, reach) / 135.0);
        double nexusY = lev.getY() - camY;
        double trueSunX = dx, trueSunZ = dz;
        double trueSunY = nexusY + 138.0 * trueScale;
        double trueSunR = 54.0 * trueScale;
        double d3 = Math.max(1.0, Math.sqrt(trueSunX * trueSunX + trueSunY * trueSunY + trueSunZ * trueSunZ));
        double maxSky = Math.max(40.0, reach * .92);
        double proj = d3 > maxSky ? maxSky / d3 : 1.0;
        float sunX = (float) (trueSunX * proj);
        float sunY = (float) (trueSunY * proj);
        float sunZ = (float) (trueSunZ * proj);
        float sunR = (float) (trueSunR * proj);
        float scale = (float) (trueScale * proj);
        float tetherBotX = (float) (dx * proj);
        float tetherBotY = (float) ((nexusY + 52.0) * proj);
        float tetherBotZ = (float) (dz * proj);
        float damage = Mth.clamp(1f - lev.getHealth() / Math.max(1f, lev.getMaxHealth()), 0f, 1f);
        float scroll = (time * .09f) % 1f;
        PoseStack pose = ctx.poseStack();

        // 1. Solid pitch-black Eclipsed Black Sun disc + 3D Cosmic Obsidian Serpent body (opaque, crisp silhouette).
        ctx.submitNodeCollector().submitCustomGeometry(pose, RenderTypes.entitySolid(ATLAS), (p, out) -> {
            disc(p, out, sunX, sunY, sunZ, rx, rz, ux, uz, sunR, 90, 64, 120);
            serpentCoils(p, out, sunX, sunY, sunZ, rx, rz, ux, uz, sunR, scale, time, damage, false);
        });

        // 2. Blazing additive Solar Corona, fracture cracks, glowing golden serpent spine/eyes, and tether beams.
        ctx.submitNodeCollector().submitCustomGeometry(pose, WardAuraRenderer.swirl(BEAM, 0, -scroll), (p, out) -> {
            coronaRing(p, out, sunX, sunY, sunZ, rx, rz, ux, uz, sunR * .96f, sunR * 1.38f, 255, 194, 58, 1f);
            coronaRing(p, out, sunX, sunY, sunZ, rx, rz, ux, uz, sunR * 1.18f, sunR * 1.82f, 255, 76, 30, .62f);
            solarRays(p, out, sunX, sunY, sunZ, rx, rz, ux, uz, sunR, time, damage);
            if (damage > .05f) cracks(p, out, sunX, sunY, sunZ, rx, rz, ux, uz, sunR, damage);
            serpentCoils(p, out, sunX, sunY, sunZ, rx, rz, ux, uz, sunR, scale, time, damage, true);
            tether(p, out, sunX, sunY - sunR * .85f, sunZ, tetherBotX, tetherBotY, tetherBotZ, rx, rz, 9f * scale);
        });
    }

    /** 24-sided dark eclipsed sun disc facing the viewer. */
    private static void disc(
            PoseStack.Pose p,
            VertexConsumer out,
            float cx,
            float cy,
            float cz,
            float rx,
            float rz,
            float ux,
            float uz,
            float r,
            int cr,
            int cg,
            int cb) {
        int segs = 24;
        // Slight offset away from camera so additive corona/cracks sit cleanly in front.
        float ox = cx + ux * .6f, oz = cz + uz * .6f;
        for (int i = 0; i < segs; i++) {
            float a0 = (float) (i * Math.PI * 2 / segs);
            float a1 = (float) ((i + 1) * Math.PI * 2 / segs);
            float x0 = ox + rx * Mth.cos(a0) * r, y0 = cy + Mth.sin(a0) * r, z0 = oz + rz * Mth.cos(a0) * r;
            float x1 = ox + rx * Mth.cos(a1) * r, y1 = cy + Mth.sin(a1) * r, z1 = oz + rz * Mth.cos(a1) * r;
            quad(p, out, ox, cy, oz, x0, y0, z0, x1, y1, z1, ox, cy, oz, cr, cg, cb, 255);
        }
    }

    /** Blazing concentric corona ring round the Black Sun. */
    private static void coronaRing(
            PoseStack.Pose p,
            VertexConsumer out,
            float cx,
            float cy,
            float cz,
            float rx,
            float rz,
            float ux,
            float uz,
            float rIn,
            float rOut,
            int cr,
            int cg,
            int cb,
            float strength) {
        int segs = 32;
        int r1 = Math.round(cr * strength), g1 = Math.round(cg * strength), b1 = Math.round(cb * strength);
        for (int i = 0; i < segs; i++) {
            float a0 = (float) (i * Math.PI * 2 / segs), a1 = (float) ((i + 1) * Math.PI * 2 / segs);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            float ix0 = cx + rx * c0 * rIn, iy0 = cy + s0 * rIn, iz0 = cz + rz * c0 * rIn;
            float ix1 = cx + rx * c1 * rIn, iy1 = cy + s1 * rIn, iz1 = cz + rz * c1 * rIn;
            float ox0 = cx + rx * c0 * rOut, oy0 = cy + s0 * rOut, oz0 = cz + rz * c0 * rOut;
            float ox1 = cx + rx * c1 * rOut, oy1 = cy + s1 * rOut, oz1 = cz + rz * c1 * rOut;
            v(p, out, ix0, iy0, iz0, 0, 0, r1, g1, b1, 255);
            v(p, out, ix1, iy1, iz1, 1, 0, r1, g1, b1, 255);
            v(p, out, ox1, oy1, oz1, 1, 1, 0, 0, 0, 255);
            v(p, out, ox0, oy0, oz0, 0, 1, 0, 0, 0, 255);
        }
    }

    /** Twelve rotating solar flare spikes radiating from the eclipsed sun. */
    private static void solarRays(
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
            float damage) {
        int count = 12;
        float speed = .14f + damage * .25f;
        for (int i = 0; i < count; i++) {
            float a = (float) (i * Math.PI * 2 / count) + time * speed;
            float len = sunR * (1.85f + (i % 2 == 0 ? .55f : .15f) + .25f * Mth.sin(time * 1.4f + i));
            float spread = .11f;
            float bx0 = cx + rx * Mth.cos(a - spread) * sunR * .95f;
            float by0 = cy + Mth.sin(a - spread) * sunR * .95f;
            float bz0 = cz + rz * Mth.cos(a - spread) * sunR * .95f;
            float bx1 = cx + rx * Mth.cos(a + spread) * sunR * .95f;
            float by1 = cy + Mth.sin(a + spread) * sunR * .95f;
            float bz1 = cz + rz * Mth.cos(a + spread) * sunR * .95f;
            float tx = cx + rx * Mth.cos(a) * len;
            float ty = cy + Mth.sin(a) * len;
            float tz = cz + rz * Mth.cos(a) * len;
            int cr = i % 2 == 0 ? 255 : 230, cg = i % 2 == 0 ? 186 : 82, cb = i % 2 == 0 ? 52 : 28;
            v(p, out, bx0, by0, bz0, 0, 0, cr, cg, cb, 255);
            v(p, out, bx1, by1, bz1, 1, 0, cr, cg, cb, 255);
            v(p, out, tx, ty, tz, .5f, 1, 0, 0, 0, 255);
            v(p, out, tx, ty, tz, .5f, 1, 0, 0, 0, 255);
        }
    }

    /** Incandescent cracks spidering across the Black Sun as the Leviathan's health falls. */
    private static void cracks(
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
            float damage) {
        int lines = Math.max(2, (int) (damage * 8));
        float w = sunR * (.04f + damage * .06f);
        for (int i = 0; i < lines; i++) {
            float a = i * 1.13f + .3f;
            float len = sunR * (.35f + damage * .62f);
            float tx = cx + rx * Mth.cos(a) * len, ty = cy + Mth.sin(a) * len, tz = cz + rz * Mth.cos(a) * len;
            float px = -rx * Mth.sin(a) * w, py = Mth.cos(a) * w, pz = -rz * Mth.sin(a) * w;
            quad(
                    p,
                    out,
                    cx - px,
                    cy - py,
                    cz - pz,
                    cx + px,
                    cy + py,
                    cz + pz,
                    tx + px * .2f,
                    ty + py * .2f,
                    tz + pz * .2f,
                    tx - px * .2f,
                    ty - py * .2f,
                    tz - pz * .2f,
                    255,
                    224,
                    110,
                    255);
        }
    }

    /**
     * 36-segment colossal 3D celestial serpent coiling round the shattered Black Sun in a figure-8 halo, ending in a
     * massive horned sky-serpent head with blazing golden eyes.
     */
    private static void serpentCoils(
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
            float scale,
            float time,
            float damage,
            boolean glowPass) {
        int segs = 36;
        float speed = .35f + damage * .45f;
        float[] px = new float[segs + 1], py = new float[segs + 1], pz = new float[segs + 1], rad = new float[segs + 1];
        for (int i = 0; i <= segs; i++) {
            float f = i / (float) segs; // 0 = tail tip, 1 = cosmic serpent head
            float theta = f * (float) (Math.PI * 3.1) - time * speed;
            float orbit = sunR * (1.42f + .38f * Mth.sin(f * (float) Math.PI * 2 + time * .5f));
            float lateral = Mth.cos(theta) * orbit * 1.25f;
            float vertical = Mth.sin(theta) * orbit * .82f - sunR * .1f;
            // Weave in front of and behind the Black Sun for genuine 3D sky parallax!
            float depth = Mth.sin(theta * 1.5f) * sunR * .65f;
            px[i] = cx + rx * lateral + ux * depth;
            py[i] = cy + vertical;
            pz[i] = cz + rz * lateral + uz * depth;
            // Thickest through the chest/neck, tapering to the tail, flaring at the horned head.
            float bodyProfile = f < .85f ? Mth.sin(f / .85f * (float) Math.PI * .78f + .18f) : 1.15f;
            rad[i] = (17f * scale) * bodyProfile;
        }
        for (int i = 0; i < segs; i++) {
            float half0 = glowPass ? rad[i] * .45f : rad[i];
            float half1 = glowPass ? rad[i + 1] * .45f : rad[i + 1];
            float yOff = glowPass ? rad[i] * .75f : 0f;
            float yOff1 = glowPass ? rad[i + 1] * .75f : 0f;
            int cr = glowPass ? 255 : 24, cg = glowPass ? (i % 2 == 0 ? 198 : 96) : 14, cb = glowPass ? 56 : 38;
            // Ribbon facing camera + perpendicular spine fin so coils read solid from any angle.
            float dx0 = rx * half0, dz0 = rz * half0;
            float dx1 = rx * half1, dz1 = rz * half1;
            quad(
                    p,
                    out,
                    px[i] - dx0,
                    py[i] + yOff - half0 * .6f,
                    pz[i] - dz0,
                    px[i] + dx0,
                    py[i] + yOff + half0 * .6f,
                    pz[i] + dz0,
                    px[i + 1] + dx1,
                    py[i + 1] + yOff1 + half1 * .6f,
                    pz[i + 1] + dz1,
                    px[i + 1] - dx1,
                    py[i + 1] + yOff1 - half1 * .6f,
                    pz[i + 1] - dz1,
                    cr,
                    cg,
                    cb,
                    255);
            quad(
                    p,
                    out,
                    px[i],
                    py[i] + yOff - half0,
                    pz[i],
                    px[i],
                    py[i] + yOff + half0,
                    pz[i],
                    px[i + 1],
                    py[i + 1] + yOff1 + half1,
                    pz[i + 1],
                    px[i + 1],
                    py[i + 1] + yOff1 - half1,
                    pz[i + 1],
                    cr,
                    cg,
                    cb,
                    255);
        }
        // Massive blazing eyes and twin golden horns on the Sky-Serpent's head!
        if (glowPass) {
            float hx = px[segs], hy = py[segs], hz = pz[segs], hr = rad[segs];
            for (int side : new int[] {-1, 1}) {
                float ex = hx + rx * side * hr * .55f, ey = hy + hr * .18f, ez = hz + rz * side * hr * .55f;
                float es = hr * .28f;
                quad(
                        p,
                        out,
                        ex - rx * es,
                        ey - es,
                        ez - rz * es,
                        ex + rx * es,
                        ey - es,
                        ez + rz * es,
                        ex + rx * es,
                        ey + es,
                        ez + rz * es,
                        ex - rx * es,
                        ey + es,
                        ez - rz * es,
                        255,
                        246,
                        170,
                        255);
                // Sweeping golden crown horns rising off the sky serpent's brow.
                float bx = hx + rx * side * hr * .6f, by = hy + hr * .65f, bz = hz + rz * side * hr * .6f;
                float tx = hx + rx * side * hr * 1.9f, ty = hy + hr * 2.2f, tz = hz + rz * side * hr * 1.9f;
                quad(
                        p,
                        out,
                        bx,
                        by,
                        bz,
                        bx + rx * hr * .3f,
                        by,
                        bz + rz * hr * .3f,
                        tx,
                        ty,
                        tz,
                        tx,
                        ty,
                        tz,
                        255,
                        186,
                        48,
                        255);
            }
        }
    }

    /** Golden energy tether column linking the sky apparition down into the ground Solar Nexus. */
    private static void tether(
            PoseStack.Pose p,
            VertexConsumer out,
            float topX,
            float topY,
            float topZ,
            float botX,
            float botY,
            float botZ,
            float rx,
            float rz,
            float half) {
        float sx = rx * half, sz = rz * half;
        v(p, out, botX - sx * .55f, botY, botZ - sz * .55f, 0, 0, 255, 198, 72, 255);
        v(p, out, botX + sx * .55f, botY, botZ + sz * .55f, 1, 0, 255, 198, 72, 255);
        v(p, out, topX + sx, topY, topZ + sz, 1, 4, 180, 56, 22, 255);
        v(p, out, topX - sx, topY, topZ - sz, 0, 4, 180, 56, 22, 255);
    }

    private static void quad(
            PoseStack.Pose p,
            VertexConsumer out,
            float x0,
            float y0,
            float z0,
            float x1,
            float y1,
            float z1,
            float x2,
            float y2,
            float z2,
            float x3,
            float y3,
            float z3,
            int r,
            int g,
            int b,
            int a) {
        // Sample inside tile 0 (OBSIDIAN) / tile 6 (BLACK_CORE) so solid passes use smooth cosmic obsidian.
        v(p, out, x0, y0, z0, .02f, .02f, r, g, b, a);
        v(p, out, x1, y1, z1, .22f, .02f, r, g, b, a);
        v(p, out, x2, y2, z2, .22f, .28f, r, g, b, a);
        v(p, out, x3, y3, z3, .02f, .28f, r, g, b, a);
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
