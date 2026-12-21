package lightborn.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;

/**
 * The shared renderer of the roaming bosses' own bodies. Every boss now moves when it attacks (owner, 2026-12-13): the
 * whole body rears back through the wind-up and lunges into the blow, and a boss with arms or a weapon swings them too
 * (its model reads {@link BossRenderState#strike}).
 */
public abstract class BossRenderer<E extends Mob, M extends EntityModel<BossRenderState>>
        extends MobRenderer<E, BossRenderState, M> {
    /** Ticks one strike takes on screen: vanilla's swing lasts 6, too quick for a body five blocks tall. */
    static final float STRIKE_TICKS = 16;

    /** When each boss's current strike began, in its own age ticks. */
    private static final Map<Mob, Float> STRIKES = new WeakHashMap<>();

    /** Which hand began it. */
    private static final Map<Mob, Boolean> OFF = new WeakHashMap<>();

    protected BossRenderer(EntityRendererProvider.Context ctx, M model, float shadow) {
        super(ctx, model, shadow);
    }

    @Override
    public BossRenderState createRenderState() {
        return new BossRenderState();
    }

    @Override
    public void extractRenderState(E boss, BossRenderState state, float partial) {
        super.extractRenderState(boss, state, partial);
        float age = boss.tickCount + partial;
        Float began = STRIKES.get(boss);
        if (boss.isSwinging() && (began == null || age - began > strikeTicks())) STRIKES.put(boss, began = age);
        state.strike =
                began == null || age - began > strikeTicks() ? 0 : Math.max(.001f, (age - began) / strikeTicks());
        var swing = boss.getCurrentSwing();
        if (swing != null) OFF.put(boss, swing.hand() == InteractionHand.OFF_HAND);
        state.off = state.strike > 0 && OFF.getOrDefault(boss, false);
    }

    /** Ticks one strike takes on screen; a colossal body swings slower. */
    protected float strikeTicks() {
        return STRIKE_TICKS;
    }

    /** How much the whole body leans into a strike; a boss that strikes with one part (a neck) returns 0. */
    protected float lean() {
        return 1;
    }

    @Override
    protected void setupRotations(BossRenderState state, PoseStack pose, float bodyRot, float scale) {
        super.setupRotations(state, pose, bodyRot, scale);
        if (state.strike <= 0 || lean() <= 0) return;
        // Rear back 8 degrees through the wind-up, then lunge 14 degrees forward and a quarter block ahead.
        float lean = state.arc(8, -14);
        pose.translate(0, 0, -Math.max(0, -lean) / 14f * .25f * state.scale);
        pose.rotateDegrees(Axis.XP, -lean);
    }
}
