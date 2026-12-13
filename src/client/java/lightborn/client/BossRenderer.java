package lightborn.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.Map;
import java.util.WeakHashMap;
import lightborn.AncientBoss;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;

/**
 * The shared renderer of the roaming bosses' own bodies. Every boss now moves when it attacks (owner, 2026-12-13): the
 * whole body rears back through the wind-up and lunges into the blow, and a boss with arms or a weapon swings them too
 * (its model reads {@link BossRenderState#strike}).
 */
public abstract class BossRenderer<M extends EntityModel<BossRenderState>>
        extends MobRenderer<AncientBoss, BossRenderState, M> {
    /** Ticks one strike takes on screen: vanilla's swing lasts 6, too quick for a body five blocks tall. */
    static final float STRIKE_TICKS = 16;

    /** When each boss's current strike began, in its own age ticks. */
    private static final Map<AncientBoss, Float> STRIKES = new WeakHashMap<>();

    protected BossRenderer(EntityRendererProvider.Context ctx, M model, float shadow) {
        super(ctx, model, shadow);
    }

    @Override
    public BossRenderState createRenderState() {
        return new BossRenderState();
    }

    @Override
    public void extractRenderState(AncientBoss boss, BossRenderState state, float partial) {
        super.extractRenderState(boss, state, partial);
        float age = boss.tickCount + partial;
        Float began = STRIKES.get(boss);
        if (boss.isSwinging() && (began == null || age - began > STRIKE_TICKS)) STRIKES.put(boss, began = age);
        state.strike = began == null || age - began > STRIKE_TICKS ? 0 : Math.max(.001f, (age - began) / STRIKE_TICKS);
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
