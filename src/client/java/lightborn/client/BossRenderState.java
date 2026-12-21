package lightborn.client;

import java.util.List;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

/**
 * A roaming boss's render state: the living state plus {@link #strike}, how far through an attack it is. The server
 * swings the boss when a move lands or a melee blow falls (owner, 2026-12-13: bosses holding a weapon never used it and
 * looked static), and {@link BossRenderer} stretches vanilla's six-tick swing into a slower strike that suits a big body.
 */
public final class BossRenderState extends LivingEntityRenderState {
    /** 0 at rest; from just above 0 to 1 through a strike: wind-up, blow, recovery. */
    public float strike;

    /** This strike is the off hand's: a boss with a second way of striking (a wing beat, an opening door) shows that. */
    public boolean off;

    /** Placed living-fortress blocks carried by The Temple Mammoth (empty on every other boss). */
    public List<TempleMammothRenderer.FortressBlock> fortress = List.of();

    /**
     * An arm's or weapon's angle through a strike: it draws back to {@code raised} over the first 40%, whips through to
     * {@code follow} by 60%, and settles back to 0. Angles in radians, added to the part's own pose.
     */
    public float arc(float raised, float follow) {
        float s = strike;
        if (s <= 0) return 0;
        if (s < .4f) {
            float k = s / .4f;
            return raised * (1 - (1 - k) * (1 - k));
        }
        if (s < .6f) return raised + (follow - raised) * ((s - .4f) / .2f);
        return follow * (1 - (s - .6f) / .4f);
    }
}
