package lightborn;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The shared body of the mythology world and Cosmic bosses (2026-12-22): every rule a colossus must pass (README,
 * World bosses) lives here once, and each boss adds only its solid shape, its moves, its sounds and its size. It moves
 * itself without physics, keeps to the natural ground, crushes what is built in its way, marches in long straight
 * lines, turns slowly, is peaceful until struck, is solid to stand on, bucks off riders once angered, breaks in to a
 * quarry that hides, and never speaks.
 */
public abstract class Colossus extends Monster implements WorldBossBodies.Body {
    static final int RIDDEN_TICKS = 40, SHAKE_REST = 160, HIDDEN_TICKS = 40, SIEGE_REST = 220;
    static final int RETURN_AFTER_IDLE = 6000;
    static final long RETURN_AFTER_AGE = 48000;

    static final AttachmentType<Vec3> HOME =
            AttachmentRegistry.create(ModItems.id("colossus_home"), b -> b.persistent(Vec3.CODEC));
    static final AttachmentType<Long> ARRIVED =
            AttachmentRegistry.create(ModItems.id("colossus_arrived"), b -> b.persistent(Codec.LONG));

    /**
     * What sets one colossus's march apart: degrees it may turn a tick, how near it walks to its quarry, how wide and
     * high it crushes, and the ticks between its footfalls.
     */
    record Gait(float turn, double reach, int crushRadius, int crushHeight, int stride) {}

    private final boolean cosmic;
    private final Gait gait;
    private double heading = Double.NaN;
    private int idle, hidden, siegeRest, steps, brace, rushTicks, ridden, shakeRest, bodyTick;
    private List<AABB> body = List.of();
    private Vec3 lastCrush, rush = Vec3.ZERO;

    protected Colossus(EntityType<? extends Monster> type, Level level, boolean cosmic, Gait gait) {
        super(type, level);
        this.cosmic = cosmic;
        this.gait = gait;
        noPhysics = true;
        setNoGravity(true);
        xpReward = cosmic ? 1500 : 500;
        setPersistenceRequired();
    }

    /** Loads the shared attachment types before any world does. */
    static void init() {}

    static AttributeSupplier.Builder attributes(boolean cosmic, double speed) {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, cosmic ? Balance.COSMIC_BOSS_HEALTH : Balance.WORLD_BOSS_HEALTH)
                .add(Attributes.MOVEMENT_SPEED, speed)
                .add(Attributes.ATTACK_DAMAGE, cosmic ? 10.5 : 8.4)
                .add(Attributes.FOLLOW_RANGE, cosmic ? 128 : 96)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1)
                .add(Attributes.ARMOR, cosmic ? 12 : 10);
    }

    // ---------------------------------------------------------------- what each boss brings

    /** Its solid shape in model blocks, front toward -z: {@code {centre x, centre z, bottom, top, size}} entries. */
    protected abstract float[][] shape();

    /** One of its eight moves: 0 to 4 at range, 5 when its quarry is underneath, 6 the siege, 7 the shake-off. */
    protected abstract void move(int move, ServerLevel level, ServerPlayer target);

    /** One footfall, oar stroke or beat of its march. */
    protected abstract void stepSound(ServerLevel level, Vec3 at);

    /** Its leaving, after two days out and five idle minutes. */
    protected abstract void farewell(ServerLevel level);

    /** Client particles that hang about it as it goes. */
    protected void ambient() {}

    /** How near its quarry must be, flat, for the close slam (move 5). */
    protected double slamRange() {
        return cosmic ? 16 : 12;
    }

    // ---------------------------------------------------------------- moves

    /** The boss engine's cast: a rider is shaken off, one underneath slammed, anyone else gets the next move. */
    final void cast(int move, ServerLevel level, ServerPlayer target) {
        if (WorldBossBodies.under(target) == this) {
            if (shakeRest == 0) {
                move(7, level, target);
                shakeRest = SHAKE_REST;
            }
            return;
        }
        move(horizontal(target.position()) < slamRange() ? 5 : Math.floorMod(move, 5), level, target);
    }

    /** Holds it still through a move. */
    final void brace(int ticks) {
        brace = Math.max(brace, ticks);
    }

    /** Sends it {@code step} a tick for {@code ticks}, crushing all the way. */
    final void rush(Vec3 step, int ticks) {
        rush = step;
        rushTicks = ticks;
    }

    final boolean picksFights() {
        return targetSelector.getAvailableGoals().stream()
                .anyMatch(g -> g.getGoal() instanceof NearestAttackableTargetGoal<?>);
    }

    @Override
    protected final void registerGoals() {
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
    }

    @Override
    protected final BodyRotationControl createBodyControl() {
        return new BodyRotationControl(this) {
            @Override
            public void clientTick() {
                yBodyRot = getYRot();
                yHeadRot = getYRot();
            }
        };
    }

    // ---------------------------------------------------------------- the solid body

    private List<AABB> layout() {
        double a = Math.toRadians(getYRot()), cos = Math.cos(a), sin = Math.sin(a);
        float[][] shape = shape();
        var boxes = new ArrayList<AABB>(shape.length);
        for (float[] p : shape) {
            double lx = p[0], lz = -p[1];
            double cx = getX() + lx * cos - lz * sin, cz = getZ() + lx * sin + lz * cos, h = p[4] / 2;
            boxes.add(new AABB(cx - h, getY() + p[2], cz - h, cx + h, getY() + p[3], cz + h));
        }
        return List.copyOf(boxes);
    }

    /** A point given in model blocks (front toward -z) as a world point. */
    final Vec3 at(double x, double y, double z) {
        double a = Math.toRadians(getYRot()), cos = Math.cos(a), sin = Math.sin(a);
        return new Vec3(getX() + x * cos + z * sin, getY() + y, getZ() + x * sin - z * cos);
    }

    @Override
    public final List<AABB> bodyBoxes() {
        return body;
    }

    @Override
    public double bodyRadius() {
        return cosmic ? 96 : 64;
    }

    @Override
    public final Vec3 carried(Vec3 point) {
        double d = Math.toRadians(Mth.wrapDegrees(yBodyRot - yBodyRotO)), cos = Math.cos(d), sin = Math.sin(d);
        double rx = point.x - xo, rz = point.z - zo;
        return new Vec3(getX() + rx * cos - rz * sin, point.y + getY() - yo, getZ() + rx * sin + rz * cos);
    }

    @Override
    public final int bodyTick() {
        return bodyTick;
    }

    @Override
    public final Entity self() {
        return this;
    }

    @Override
    public final void tick() {
        super.tick();
        if (isRemoved()) return;
        body = isAlive() ? layout() : List.of();
        bodyTick = tickCount;
        WorldBossBodies.tracked(this);
        if (level().isClientSide()) ambient();
    }

    final List<ServerPlayer> riders(ServerLevel level) {
        var on = new ArrayList<ServerPlayer>();
        for (ServerPlayer p : level.players())
            if (p.distanceToSqr(this) < 110 * 110 && WorldBossBodies.under(p) == this) on.add(p);
        return on;
    }

    // ---------------------------------------------------------------- the march

    @Override
    protected final void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (getAttached(HOME) == null) setAttached(HOME, position());
        if (getAttached(ARRIVED) == null) setAttached(ARRIVED, level.getGameTime());
        march(level);
        if (isRemoved()) return;
        if (siegeRest > 0) siegeRest--;
        if (shakeRest > 0) shakeRest--;
        if (getTarget() != null && brace == 0 && !riders(level).isEmpty()) {
            if (++ridden >= RIDDEN_TICKS && shakeRest == 0) {
                move(7, level, null);
                shakeRest = SHAKE_REST;
                ridden = 0;
            }
        } else ridden = 0;
        double hunt = cosmic ? 92 : 72;
        if (getTarget() instanceof ServerPlayer quarry && quarry.isAlive() && distanceTo(quarry) < hunt) {
            hidden = hiding(level, quarry) ? hidden + 1 : 0;
            if (hidden >= HIDDEN_TICKS && siegeRest == 0) {
                move(6, level, quarry);
                siegeRest = SIEGE_REST;
                hidden = 0;
            }
        } else hidden = 0;
    }

    private boolean hiding(ServerLevel level, ServerPlayer quarry) {
        if (!Hordes.huntable(quarry) || WorldBossBodies.under(quarry) == this) return false;
        int roof = level.getHeight(Heightmap.Types.MOTION_BLOCKING, quarry.getBlockX(), quarry.getBlockZ());
        return roof > quarry.getEyeY() + 1 || !hasLineOfSight(quarry);
    }

    private void march(ServerLevel level) {
        LivingEntity quarry = getTarget();
        Vec3 home = getAttachedOrElse(HOME, position());
        Vec3 goal;
        double speed = getAttributeValue(Attributes.MOVEMENT_SPEED);
        double sight = cosmic ? 128 : 96;
        if (quarry != null && quarry.isAlive() && quarry.level() == level && distanceTo(quarry) < sight) {
            idle = 0;
            goal = quarry.position();
            if (horizontal(goal) < gait.reach()) speed = 0;
        } else {
            quarry = null;
            idle++;
            if (idle > RETURN_AFTER_IDLE
                    && level.getGameTime() - getAttachedOrElse(ARRIVED, level.getGameTime()) > RETURN_AFTER_AGE) {
                farewell(level);
                Bosses.untrack(this);
                discard();
                return;
            }
            if (idle % 620 == 1 || Double.isNaN(heading)) heading = wander(level, home);
            speed = idle % 760 < 80 ? 0 : speed * .58;
            goal = position().add(Math.cos(heading) * 32, 0, Math.sin(heading) * 32);
        }
        double dx = goal.x - getX(), dz = goal.z - getZ();
        if (brace > 0) {
            brace--;
            speed = 0;
        }
        if (rushTicks > 0) {
            rushTicks--;
            double rx = getX() + rush.x, rz = getZ() + rush.z;
            setPos(rx, getY() + Mth.clamp(CastleCrab.ground(level, rx, rz, getY()) - getY(), -.5, .5), rz);
            lastCrush = position();
            crush(level);
            return;
        }
        boolean away = dx * dx + dz * dz > .25;
        if (away) {
            float most = quarry != null ? gait.turn() : gait.turn() * .45f;
            float yaw = Mth.approachDegrees(getYRot(), (float) Math.toDegrees(Math.atan2(-dx, dz)), most);
            setYRot(yaw);
            setYBodyRot(yaw);
            setYHeadRot(yaw);
        }
        Vec3 step = speed > 0 && away ? new Vec3(dx, 0, dz).normalize().scale(speed) : Vec3.ZERO;
        double nx = getX() + step.x, nz = getZ() + step.z;
        double ground = CastleCrab.ground(level, nx, nz, getY());
        double diff = ground - getY();
        setPos(nx, Math.abs(diff) <= .02 ? ground : getY() + Mth.clamp(diff, -.35, .30), nz);
        if (step.lengthSqr() == 0) return;
        if (++steps % gait.stride() == 0) stepSound(level, position());
        if (lastCrush == null || lastCrush.distanceToSqr(position()) > 1) {
            lastCrush = position();
            crush(level);
        }
    }

    final double horizontal(Vec3 at) {
        return Math.sqrt((at.x - getX()) * (at.x - getX()) + (at.z - getZ()) * (at.z - getZ()));
    }

    /** A new heading: four times in five a gentle drift from the last, else a wider curve; home past its leash. */
    private double wander(ServerLevel level, Vec3 home) {
        var rng = level.getRandom();
        Vec3 back = home.subtract(position());
        for (int tries = 0; tries < 8; tries++) {
            double h;
            if (back.horizontalDistance() > (cosmic ? 160 : 140))
                h = Math.atan2(back.z, back.x) + (rng.nextDouble() - .5) * .5;
            else if (Double.isNaN(heading) || tries >= 4) h = rng.nextDouble() * Math.PI * 2;
            else if (rng.nextDouble() < .80) h = heading + (rng.nextDouble() - .5) * .7;
            else h = heading + (rng.nextBoolean() ? 1 : -1) * (.75 + rng.nextDouble() * .95);
            BlockPos ahead = BlockPos.containing(getX() + Math.cos(h) * 34, getY(), getZ() + Math.sin(h) * 34);
            if (level.hasChunkAt(ahead) && !LightWards.near(level, ahead, 10)) return h;
        }
        return Double.isNaN(heading) ? Math.atan2(back.z, back.x) : heading;
    }

    private void crush(ServerLevel level) {
        if (!level.getGameRules().get(GameRules.MOB_GRIEFING)) return;
        int cx = getBlockX(), cy = Mth.floor(getY()), cz = getBlockZ(), crushed = 0;
        int r = gait.crushRadius(), most = cosmic ? 450 : 400;
        var pos = new BlockPos.MutableBlockPos();
        for (int dy = 0; dy <= gait.crushHeight() && crushed < most; dy++)
            for (int dx = -r; dx <= r && crushed < most; dx++)
                for (int dz = -r; dz <= r && crushed < most; dz++) {
                    if (dx * dx + dz * dz > r * r) continue;
                    pos.set(cx + dx, cy + dy, cz + dz);
                    if (CastleCrab.smash(level, pos, false, crushed % 4 == 0)) crushed++;
                }
    }

    // ---------------------------------------------------------------- a body beyond vanilla's rules

    @Override
    public final void travel(Vec3 input) {}

    @Override
    public final boolean isPushable() {
        return false;
    }

    @Override
    protected final void pushEntities() {}

    @Override
    public final boolean isInWall() {
        return false;
    }

    @Override
    public final boolean canBreatheUnderwater() {
        return true;
    }

    @Override
    public final boolean causeFallDamage(double distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public final boolean canUsePortal(boolean allowPassengers) {
        return false;
    }

    @Override
    public final boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public final int getMaxHeadYRot() {
        return 20;
    }

    @Override
    public final boolean canBeCollidedWith(Entity other) {
        return false;
    }
}
