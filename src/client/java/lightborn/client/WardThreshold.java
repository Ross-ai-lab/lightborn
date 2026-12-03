package lightborn.client;

import java.util.Comparator;
import lightborn.SurfaceLights;
import lightborn.WardAura;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The membrane holds outbound players on ordinary ground for about five seconds, with a faster sprint-through.
 * Stairs and climbable blocks let players pass freely. Coming home, the ward pulls you in after the exit grace period.
 * Beyond the ward at night, you hear a slow heartbeat. Coming home at night ends in a soft chime.
 *
 * <p>All of it runs on the client: the local player's movement is the client's to shape, and the ward itself (the
 * synced {@link WardAura}) is already there. Other dimensions, spectators, creative flight and riding are left alone.
 */
final class WardThreshold {
    private WardThreshold() {}

    private static final Identifier MEMBRANE =
            Identifier.fromNamespaceAndPath("lightborn", "textures/gui/ward_membrane.png");
    /** Ticks of pressing through before the ward lets go: five seconds, either way. */
    private static final float HOLD_TICKS = 100;

    private static final int REENTRY_DELAY = 15 * 20;
    /**
     * The membrane is a band SKIN either side of the ward's radius: you are held from the side you came from, and sink
     * at most SINK into it (just past the radius) before it tears.
     */
    private static final double SKIN = .6, SINK = .7;

    /** 0..1: how far into the membrane's grip you are. */
    private static float pressure, lastPressure;
    /** Counts down the white-gold flash when the membrane tears. */
    private static int flash;
    /** Which side of the membrane you were last clear of: 1 inside, -1 outside, 0 not yet known. */
    private static int side;

    private static int reentryDelay;

    private static int heartbeat, sinceFree = 1000;
    private static boolean wasOutside;

    private static void ease() {
        pressure = Math.max(0, pressure - .1f);
    }

    static void tick(Minecraft mc) {
        lastPressure = pressure;
        if (flash > 0) flash--;
        var p = mc.player;
        if (p == null
                || mc.level == null
                || !p.isAlive()
                || p.isSpectator()
                || p.getAbilities().flying
                || p.isPassenger()
                || p.isSleeping()
                || mc.level.dimension() != Level.OVERWORLD) {
            side = 0;
            reentryDelay = 0;
            ease();
            return;
        }
        if (reentryDelay > 0) reentryDelay--;
        boolean night = SurfaceLights.night(mc.level);
        Vec3 body = p.position().add(0, p.getBbHeight() / 2, 0);
        WardAura ward =
                mc.level.getEntitiesOfClass(WardAura.class, p.getBoundingBox().inflate(64), w -> !w.spell()).stream()
                        .min(Comparator.comparingDouble(a -> a.position().distanceTo(body) - a.radius()))
                        .orElse(null);
        if (ward != null && ward.suspended()) {
            // A Cleanse lifts this ward's shield: no membrane to hold you, and the night is already at the door.
            side = 0;
            ease();
            wasOutside = false;
            return;
        }
        double r = ward == null ? 0 : ward.radius(),
                d = ward == null ? 1e9 : ward.position().distanceTo(body);
        boolean inside = d <= r - SKIN, beyond = d >= r + SKIN;
        if (inside) side = 1;
        else if (beyond) {
            if (side > 0 && ward != null) reentryDelay = REENTRY_DELAY;
            side = -1;
        }

        // Coming home, the ward pulls you in (owner, 2026-11-23): from a mine shaft below, its wall held you off the
        // stairs. Each tick in the membrane draws you toward its centre, with the tear's flash on first touch.
        boolean stairs = ward != null && !inside && !beyond && onStairs(mc);
        if (stairs) {
            pressure = 0;
            lastPressure = 0;
            if (side > 0 && d >= r) {
                reentryDelay = REENTRY_DELAY;
                side = -1;
            }
        } else if (ward != null && side < 0 && reentryDelay == 0 && !inside && !beyond) {
            Vec3 in = ward.position().subtract(body).normalize();
            if (pressure == 0) {
                flash = 8;
                play(mc, SoundEvents.HONEY_BLOCK_BREAK, .5f, 1f);
                play(mc, SoundEvents.AMETHYST_BLOCK_BREAK, .55f, .8f);
            }
            pressure = .01f; // marks the pull as begun; too faint to draw
            Vec3 v = p.getDeltaMovement();
            p.setDeltaMovement(v.x * .5 + in.x * .3, Math.max(v.y, in.y * .3), v.z * .5 + in.z * .3);
        } else if (ward != null && side > 0 && !inside && !beyond) {
            // Leaving, the membrane holds you: the body cannot pass deeper than the grip lets it; pressing on deepens
            // it until it tears.
            Vec3 out = body.subtract(ward.position()).normalize(), through = out.scale(side);
            double depth = side > 0 ? d - (r - SKIN) : (r + SKIN) - d;
            boolean pressing = p.getDeltaMovement().dot(through) > .01 || depth > SINK * pressure + .05;
            // Sprinting tears through twice as fast (owner, 2026-11-16); the sprint key counts, since the grip can
            // drop the sprint state itself.
            boolean sprint = p.isSprinting() || mc.options.keySprint.isDown();
            pressure = Mth.clamp(pressure + (pressing ? (sprint ? 2 : 1) / HOLD_TICKS : -1 / 10f), 0, 1);
            if (pressure >= 1) {
                breakThrough(mc, through, night);
            } else {
                double limit = side > 0 ? r - SKIN + SINK * pressure : r + SKIN - SINK * pressure;
                if (side > 0 ? d > limit : d < limit) {
                    Vec3 to = ward.position().add(out.scale(limit)).subtract(0, p.getBbHeight() / 2, 0);
                    p.setPos(to.x, Math.max(to.y, p.getY()), to.z);
                }
                Vec3 v = p.getDeltaMovement();
                double along = v.dot(through);
                if (along > 0)
                    p.setDeltaMovement(v.subtract(through.scale(along)).scale(.5));
                if (pressing && mc.level.getGameTime() % 5 == 0)
                    play(mc, SoundEvents.HONEY_BLOCK_SLIDE, .45f + .35f * pressure, .9f);
            }
        } else pressure = Math.max(0, pressure - .1f);

        boolean outside = ward == null || d > r + .3;
        // A Ward spell's dome shelters from the night as a home ward does: the heartbeat falls silent
        // (owner, 2026-11-23). Its membrane does not grip, so only the inside counts.
        boolean sheltered = !mc.level
                .getEntitiesOfClass(
                        WardAura.class,
                        p.getBoundingBox().inflate(16),
                        w -> w.spell() && w.position().distanceTo(body) < w.radius())
                .isEmpty();
        boolean exposed = night && outside && side <= 0 && !sheltered;
        if (exposed) {
            sinceFree++;
            // A heart pounding at first, slowing and fading as you settle into the dark.
            if (--heartbeat <= 0) {
                float fade = Mth.clamp(1 - sinceFree / 240f, .25f, 1);
                play(mc, SoundEvents.WARDEN_HEARTBEAT, .7f, .8f * fade);
                heartbeat = sinceFree < 120 ? 22 : 36;
            }
        } else {
            if (wasOutside && inside && night) {
                play(mc, SoundEvents.AMETHYST_BLOCK_CHIME, 1.3f, 1f);
                play(mc, SoundEvents.BEACON_POWER_SELECT, 1.6f, .35f);
            }
            heartbeat = 0;
        }
        wasOutside = exposed;
    }

    private static boolean onStairs(Minecraft mc) {
        var player = mc.player;
        if (player.onClimbable()) return true;
        var feet = player.getBoundingBox().deflate(.001);
        var low = BlockPos.containing(feet.minX, feet.minY - .65, feet.minZ);
        var high = BlockPos.containing(feet.maxX, feet.minY + .15, feet.maxZ);
        for (var pos : BlockPos.betweenClosed(low, high)) {
            if (mc.level.getBlockState(pos).is(BlockTags.STAIRS)) return true;
        }
        return false;
    }

    private static void breakThrough(Minecraft mc, Vec3 through, boolean night) {
        var p = mc.player;
        boolean leaving = side > 0;
        if (leaving) reentryDelay = REENTRY_DELAY;
        side = -side;
        pressure = 0;
        lastPressure = 0;
        flash = 8;
        p.setDeltaMovement(p.getDeltaMovement().add(through.x * .45, .12, through.z * .45));
        play(mc, SoundEvents.HONEY_BLOCK_BREAK, .5f, 1f);
        play(mc, SoundEvents.AMETHYST_BLOCK_BREAK, .55f, .8f);
        if (leaving && night) {
            sinceFree = 0;
            heartbeat = 6;
            play(mc, SoundEvents.SCULK_CLICKING_STOP, .5f, .7f);
        }
    }

    private static void play(Minecraft mc, SoundEvent sound, float pitch, float volume) {
        mc.getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    /** Drawn under the hotbar: the gold grip and the tear's flash. */
    static void extract(GuiGraphicsExtractor g, DeltaTracker delta) {
        float t = delta.getGameTimeDeltaPartialTick(false);
        float press = Mth.lerp(t, lastPressure, pressure);
        int w = g.guiWidth(), h = g.guiHeight();
        long now = ClientState.tick;
        // Nothing drawn for the night itself (owner, 2026-11-23): no darkened screen, no red pulse; the heartbeat is
        // sound.
        if (press > 0) {
            g.fill(0, 0, w, h, ((int) (press * 50) << 24) | 0x3A2400);
            float wobble = (float) Math.sin(now * .45) * .015f;
            vignette(g, MEMBRANE, w, h, 1.55f - .55f * press + wobble, Math.min(1, press * 1.1f), 0xFFFFFF);
        }
        if (flash > 0) {
            float f = (flash - t) / 8f;
            g.fill(0, 0, w, h, ((int) (Math.max(0, f) * 170) << 24) | 0xFFF0C8);
        }
    }

    /** One overlay texture stretched over the screen, scaled about its centre (above 1 pushes it off the edges). */
    private static void vignette(
            GuiGraphicsExtractor g, Identifier tex, int w, int h, float scale, float alpha, int rgb) {
        if (alpha <= 0) return;
        scale = Math.max(1, scale); // never smaller than the screen, so no edge is ever left uncovered
        int dw = Math.round(w * scale), dh = Math.round(h * scale);
        int x = (w - dw) / 2, y = (h - dh) / 2;
        int color = ((int) (Mth.clamp(alpha, 0, 1) * 255) << 24) | rgb;
        g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, 0, 0, dw, dh, 512, 512, 512, 512, color);
    }
}
