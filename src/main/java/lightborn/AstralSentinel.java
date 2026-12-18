package lightborn;

import com.mojang.serialization.Codec;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The Astral Sentinel, physical Cosmic tier boss (1,600 effective HP): a 132-block alabaster-marble and sapphire
 * star-temple giant whose hollow chest cradles a blazing star-core inside three counter-spinning golden gyroscope
 * rings, topped by an 88-block wide walkable Shoulder Colonnade Bridge (y 78.5) and a floating halo cathedral crown.
 * Peaceful until struck, slow to stride and turn, solid and smooth to ride, crushes builds, and never speaks.
 */
public final class AstralSentinel extends Monster implements WorldBossBodies.Body {
    static final float WIDTH = 44, HEIGHT = 60;
    static final float TURN = .65f;
    static final double SPEED = .08;
    static final int RIDDEN_TICKS = 40, SHAKE_REST = 160;
    static final int CRUSH_RADIUS = 22, CRUSH_HEIGHT = 28, CRUSH_PER_PASS = 450;
    static final double REACH = 16, LEASH = 160;
    static final int RETURN_AFTER_IDLE = 6000;
    static final long RETURN_AFTER_AGE = 48000;
    static final int HIDDEN_TICKS = 40, SIEGE_REST = 220;

    static final AttachmentType<Vec3> HOME =
            AttachmentRegistry.create(ModItems.id("astral_sentinel_home"), b -> b.persistent(Vec3.CODEC));
    static final AttachmentType<Long> ARRIVED =
            AttachmentRegistry.create(ModItems.id("astral_sentinel_arrived"), b -> b.persistent(Codec.LONG));

    private double heading = Double.NaN;
    private int idle, hidden, siegeRest, humSound, brace, sweepTicks, ridden, shakeRest, bodyTick;
    private List<AABB> body = List.of();
    private Vec3 lastCrush, sweep = Vec3.ZERO;

    void brace(int ticks) {
        brace = Math.max(brace, ticks);
    }

    void sweep(Vec3 step, int ticks) {
        sweep = step;
        sweepTicks = ticks;
    }

    public AstralSentinel(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
        xpReward = 1500;
        setPersistenceRequired();
    }

    static void init() {}

    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, Balance.COSMIC_BOSS_HEALTH)
                .add(Attributes.MOVEMENT_SPEED, SPEED)
                .add(Attributes.ATTACK_DAMAGE, 10.5)
                .add(Attributes.FOLLOW_RANGE, 128)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1)
                .add(Attributes.ARMOR, 12);
    }

    @Override
    protected void registerGoals() {
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
    }

    boolean picksFights() {
        return targetSelector.getAvailableGoals().stream()
                .anyMatch(g -> g.getGoal()
                        instanceof net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal<?>);
    }

    @Override
    protected BodyRotationControl createBodyControl() {
        return new BodyRotationControl(this) {
            @Override
            public void clientTick() {
                yBodyRot = getYRot();
                yHeadRot = getYRot();
            }
        };
    }

    /** Exact-surface collision boxes matching AstralSentinelModel (1 unit = 1 world block). */
    private static final float[][] BODY = body();

    private static float[][] body() {
        var parts = new java.util.ArrayList<float[]>();
        // Sculpted pillar legs (open 20-block vault beneath x=-10..10, y=0..18).
        WorldBossBodies.tileRect(parts, -22, -10, -8, 8, 0, 50.5f);
        WorldBossBodies.tileRect(parts, 10, 22, -8, 8, 0, 50.5f);
        // Waist Star-Ring Terrace (exact top y = 52.0).
        WorldBossBodies.tileRect(parts, -24, 24, -12, 12, 48.0f, 52.0f);
        // Side ribs leaving open chest window cradling the star-core.
        WorldBossBodies.tileRect(parts, -26, -13, -10, 10, 52.0f, 76.0f);
        WorldBossBodies.tileRect(parts, 13, 26, -10, 10, 52.0f, 76.0f);
        WorldBossBodies.tileRect(parts, -13, 13, 4, 11, 52.0f, 76.0f);
        // Grand 88-block wide Shoulder Colonnade Bridge (exact top y = 78.5).
        WorldBossBodies.tileRect(parts, -44, 44, -12, 12, 76.0f, 78.5f);
        // Shoulder Bastion Towers (top y = 96.0).
        WorldBossBodies.tileRect(parts, -42, -28, -9, 9, 78.5f, 96.0f);
        WorldBossBodies.tileRect(parts, 28, 42, -9, 9, 78.5f, 96.0f);
        // Sentinel Head & Halo Crown Dais.
        WorldBossBodies.tileRect(parts, -10, 10, -10, 10, 78.5f, 106.0f);
        return parts.toArray(float[][]::new);
    }

    static List<AABB> layout(double x, double y, double z, float yaw) {
        double a = Math.toRadians(yaw), cos = Math.cos(a), sin = Math.sin(a);
        var boxes = new java.util.ArrayList<AABB>(BODY.length);
        for (float[] p : BODY) {
            double lx = p[0], lz = -p[1];
            double cx = x + lx * cos - lz * sin, cz = z + lx * sin + lz * cos, h = p[4] / 2;
            boxes.add(new AABB(cx - h, y + p[2], cz - h, cx + h, y + p[3], cz + h));
        }
        return List.copyOf(boxes);
    }

    @Override
    public List<AABB> bodyBoxes() {
        return body;
    }

    @Override
    public double bodyRadius() {
        return 96;
    }

    @Override
    public Vec3 carried(Vec3 point) {
        double d = Math.toRadians(Mth.wrapDegrees(yBodyRot - yBodyRotO)), cos = Math.cos(d), sin = Math.sin(d);
        double rx = point.x - xo, rz = point.z - zo;
        return new Vec3(getX() + rx * cos - rz * sin, point.y + getY() - yo, getZ() + rx * sin + rz * cos);
    }

    @Override
    public int bodyTick() {
        return bodyTick;
    }

    @Override
    public Entity self() {
        return this;
    }

    @Override
    public void tick() {
        super.tick();
        if (isRemoved()) return;
        body = isAlive() ? layout(getX(), getY(), getZ(), getYRot()) : List.of();
        bodyTick = tickCount;
        WorldBossBodies.tracked(this);
        if (level().isClientSide() && tickCount % 3 == 0) {
            var rng = getRandom();
            level().addParticle(
                            ParticleTypes.END_ROD,
                            getX() + (rng.nextDouble() - .5) * 40,
                            getY() + 20 + rng.nextDouble() * 68,
                            getZ() + (rng.nextDouble() - .5) * 28,
                            0,
                            .05,
                            0);
        }
    }

    List<ServerPlayer> riders(ServerLevel level) {
        var on = new java.util.ArrayList<ServerPlayer>();
        for (ServerPlayer p : level.players())
            if (p.distanceToSqr(this) < 100 * 100 && WorldBossBodies.under(p) == this) on.add(p);
        return on;
    }

    @Override
    public void travel(Vec3 input) {}

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void pushEntities() {}

    @Override
    public boolean isInWall() {
        return false;
    }

    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    @Override
    public boolean causeFallDamage(double distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean canUsePortal(boolean allowPassengers) {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public int getMaxHeadYRot() {
        return 20;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (getAttached(HOME) == null) setAttached(HOME, position());
        if (getAttached(ARRIVED) == null) setAttached(ARRIVED, level.getGameTime());
        stride(level);
        if (siegeRest > 0) siegeRest--;
        if (shakeRest > 0) shakeRest--;
        if (getTarget() != null && brace == 0 && !riders(level).isEmpty()) {
            if (++ridden >= RIDDEN_TICKS && shakeRest == 0) {
                AstralSentinelMoves.shakeOff(level, this);
                shakeRest = SHAKE_REST;
                ridden = 0;
            }
        } else ridden = 0;
        if (getTarget() instanceof ServerPlayer quarry && quarry.isAlive() && distanceTo(quarry) < 92) {
            hidden = hiding(level, quarry) ? hidden + 1 : 0;
            if (hidden >= HIDDEN_TICKS && siegeRest == 0) {
                AstralSentinelMoves.siege(level, this, quarry);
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

    private void stride(ServerLevel level) {
        LivingEntity quarry = getTarget();
        Vec3 home = getAttachedOrElse(HOME, position());
        Vec3 goal;
        double speed = getAttributeValue(Attributes.MOVEMENT_SPEED);
        if (quarry != null && quarry.isAlive() && quarry.level() == level && distanceTo(quarry) < 128) {
            idle = 0;
            goal = quarry.position();
            if (horizontal(goal) < REACH) speed = 0;
        } else {
            idle++;
            if (idle > RETURN_AFTER_IDLE
                    && level.getGameTime() - getAttachedOrElse(ARRIVED, level.getGameTime()) > RETURN_AFTER_AGE) {
                ascend(level);
                return;
            }
            if (idle % 640 == 1 || Double.isNaN(heading)) heading = wanderHeading(level, home);
            speed = idle % 780 < 80 ? 0 : speed * .56;
            goal = position().add(Math.cos(heading) * 34, 0, Math.sin(heading) * 34);
        }
        double dx = goal.x - getX(), dz = goal.z - getZ();
        if (brace > 0) {
            brace--;
            speed = 0;
        }
        if (sweepTicks > 0) {
            sweepTicks--;
            double rx = getX() + sweep.x, rz = getZ() + sweep.z;
            setPos(rx, getY() + Mth.clamp(CastleCrab.ground(level, rx, rz, getY()) - getY(), -.5, .5), rz);
            lastCrush = position();
            crush(level);
            return;
        }
        if (dx * dx + dz * dz > .25) {
            float maxTurn = quarry != null ? TURN : TURN * .45f;
            float yaw = Mth.approachDegrees(getYRot(), (float) Math.toDegrees(Math.atan2(-dx, dz)), maxTurn);
            setYRot(yaw);
            setYBodyRot(yaw);
            setYHeadRot(yaw);
        }
        Vec3 step = speed > 0 && dx * dx + dz * dz > .25
                ? new Vec3(dx, 0, dz).normalize().scale(speed)
                : Vec3.ZERO;
        double nx = getX() + step.x, nz = getZ() + step.z;
        double ground = CastleCrab.ground(level, nx, nz, getY());
        double diff = ground - getY();
        double ny = Math.abs(diff) <= .02 ? ground : getY() + Mth.clamp(diff, -.35, .30);
        setPos(nx, ny, nz);
        if (step.lengthSqr() > 0) {
            if (++humSound % 42 == 0) {
                level.playSound(null, nx, ny + 26, nz, SoundEvents.BEACON_AMBIENT, SoundSource.HOSTILE, 5.0f, .42f);
                level.playSound(null, nx, ny + 10, nz, SoundEvents.IRON_GOLEM_STEP, SoundSource.HOSTILE, 4.0f, .35f);
            }
            if (lastCrush == null || lastCrush.distanceToSqr(position()) > 1) {
                lastCrush = position();
                crush(level);
            }
        }
    }

    private double horizontal(Vec3 at) {
        return Math.sqrt((at.x - getX()) * (at.x - getX()) + (at.z - getZ()) * (at.z - getZ()));
    }

    private double wanderHeading(ServerLevel level, Vec3 home) {
        var rng = level.getRandom();
        Vec3 back = home.subtract(position());
        for (int tries = 0; tries < 8; tries++) {
            double h;
            if (back.horizontalDistance() > LEASH) {
                h = Math.atan2(back.z, back.x) + (rng.nextDouble() - .5) * .5;
            } else if (Double.isNaN(heading) || tries >= 4) {
                h = rng.nextDouble() * Math.PI * 2;
            } else if (rng.nextDouble() < .80) {
                h = heading + (rng.nextDouble() - .5) * .7;
            } else {
                h = heading + (rng.nextBoolean() ? 1 : -1) * (.75 + rng.nextDouble() * .95);
            }
            BlockPos ahead = BlockPos.containing(getX() + Math.cos(h) * 34, getY(), getZ() + Math.sin(h) * 34);
            if (!level.hasChunkAt(ahead)) continue;
            if (LightWards.near(level, ahead, 10)) continue;
            return h;
        }
        return Double.isNaN(heading) ? Math.atan2(back.z, back.x) : heading;
    }

    private void crush(ServerLevel level) {
        if (!level.getGameRules().get(GameRules.MOB_GRIEFING)) return;
        int cx = getBlockX(), cy = Mth.floor(getY()), cz = getBlockZ(), crushed = 0;
        var pos = new BlockPos.MutableBlockPos();
        for (int dy = 0; dy <= CRUSH_HEIGHT && crushed < CRUSH_PER_PASS; dy++)
            for (int dx = -CRUSH_RADIUS; dx <= CRUSH_RADIUS && crushed < CRUSH_PER_PASS; dx++)
                for (int dz = -CRUSH_RADIUS; dz <= CRUSH_RADIUS && crushed < CRUSH_PER_PASS; dz++) {
                    if (dx * dx + dz * dz > CRUSH_RADIUS * CRUSH_RADIUS) continue;
                    pos.set(cx + dx, cy + dy, cz + dz);
                    if (CastleCrab.smash(level, pos, false, crushed % 4 == 0)) crushed++;
                }
    }

    private void ascend(ServerLevel level) {
        level.sendParticles(ParticleTypes.END_ROD, true, true, getX(), getY() + 36, getZ(), 260, 22, 24, 22, .14);
        level.playSound(
                null, getX(), getY() + 32, getZ(), SoundEvents.BEACON_DEACTIVATE, SoundSource.HOSTILE, 6f, .38f);
        Bosses.untrack(this);
        discard();
    }

    @Override
    public boolean canBeCollidedWith(Entity other) {
        return false;
    }
}
