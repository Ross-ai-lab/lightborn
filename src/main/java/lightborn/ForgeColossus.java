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
 * The Forge Colossus, world boss (800 effective HP): a 58-block volcanic basalt-and-brass walking furnace titan
 * carrying twin belching smokestacks, a blazing open-hearth chest grate, a pouring crucible arm, a great molten
 * sledgehammer, and a walkable Foundry Shoulder Deck (y 34.5) with an upper bridge (y 46.5). Peaceful until struck,
 * slow to walk and turn, solid and smooth to ride, crushes builds (obeying mobGriefing), and never speaks.
 */
public final class ForgeColossus extends Monster implements WorldBossBodies.Body {
    static final float WIDTH = 34, HEIGHT = 42;
    static final float TURN = .72f;
    static final double SPEED = .08;
    static final int RIDDEN_TICKS = 40, SHAKE_REST = 160;
    static final int CRUSH_RADIUS = 17, CRUSH_HEIGHT = 24, CRUSH_PER_PASS = 400;
    static final double REACH = 14, LEASH = 140;
    static final int RETURN_AFTER_IDLE = 6000;
    static final long RETURN_AFTER_AGE = 48000;
    static final int HIDDEN_TICKS = 40, SIEGE_REST = 220;

    static final AttachmentType<Vec3> HOME =
            AttachmentRegistry.create(ModItems.id("forge_colossus_home"), b -> b.persistent(Vec3.CODEC));
    static final AttachmentType<Long> ARRIVED =
            AttachmentRegistry.create(ModItems.id("forge_colossus_arrived"), b -> b.persistent(Codec.LONG));

    private double heading = Double.NaN;
    private int idle, hidden, siegeRest, stepSound, brace, rushTicks, ridden, shakeRest, bodyTick;
    private List<AABB> body = List.of();
    private Vec3 lastCrush, rush = Vec3.ZERO;

    void brace(int ticks) {
        brace = Math.max(brace, ticks);
    }

    void rush(Vec3 step, int ticks) {
        rush = step;
        rushTicks = ticks;
    }

    public ForgeColossus(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
        xpReward = 500;
        setPersistenceRequired();
    }

    static void init() {}

    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, Balance.WORLD_BOSS_HEALTH)
                .add(Attributes.MOVEMENT_SPEED, SPEED)
                .add(Attributes.ATTACK_DAMAGE, 8.4)
                .add(Attributes.FOLLOW_RANGE, 96)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1)
                .add(Attributes.ARMOR, 10);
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

    /** Exact-surface collision boxes matching ForgeColossusModel (1 unit = 1 world block). */
    private static final float[][] BODY = body();

    private static float[][] body() {
        var parts = new java.util.ArrayList<float[]>();
        // Pillar legs (open vault x=-5..5, y=0..14).
        WorldBossBodies.tileRect(parts, -12, -5, -4.5f, 4.5f, 0, 14);
        WorldBossBodies.tileRect(parts, 5, 12, -4.5f, 4.5f, 0, 14);
        // Main furnace torso.
        WorldBossBodies.tileRect(parts, -13, 13, -7, 7, 14, 33);
        // Broad walkable Foundry Shoulder Deck (matches ForgeColossusModel deck y = 33.0..34.5).
        WorldBossBodies.tileRect(parts, -19, 19, -9, 9, 33.0f, 34.5f);
        // Twin smokestacks + upper catwalk bridge (top y = 46.5).
        WorldBossBodies.tileRect(parts, -16.5f, -11.5f, 3.5f, 8.5f, 34.5f, 56.5f);
        WorldBossBodies.tileRect(parts, 11.5f, 16.5f, 3.5f, 8.5f, 34.5f, 56.5f);
        WorldBossBodies.tileRect(parts, -12, 12, 4.0f, 8.0f, 45.2f, 46.5f);
        // Foundry head (top y = 45.5).
        WorldBossBodies.tileRect(parts, -5.5f, 5.5f, -6.5f, 4.5f, 34.5f, 45.5f);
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
        if (level().isClientSide() && tickCount % 2 == 0) {
            double a = Math.toRadians(getYRot()), cos = Math.cos(a), sin = Math.sin(a);
            for (int side : new int[] {-14, 14}) {
                double lx = side, lz = -6.0;
                double sx = getX() + lx * cos - lz * sin, sz = getZ() + lx * sin + lz * cos;
                level().addParticle(ParticleTypes.LARGE_SMOKE, sx, getY() + 57.5, sz, 0, .14, 0);
                level().addParticle(ParticleTypes.FLAME, sx, getY() + 56.8, sz, 0, .09, 0);
            }
        }
    }

    List<ServerPlayer> riders(ServerLevel level) {
        var on = new java.util.ArrayList<ServerPlayer>();
        for (ServerPlayer p : level.players())
            if (p.distanceToSqr(this) < 80 * 80 && WorldBossBodies.under(p) == this) on.add(p);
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
        walk(level);
        if (siegeRest > 0) siegeRest--;
        if (shakeRest > 0) shakeRest--;
        if (getTarget() != null && brace == 0 && !riders(level).isEmpty()) {
            if (++ridden >= RIDDEN_TICKS && shakeRest == 0) {
                ForgeColossusMoves.shakeOff(level, this);
                shakeRest = SHAKE_REST;
                ridden = 0;
            }
        } else ridden = 0;
        if (getTarget() instanceof ServerPlayer quarry && quarry.isAlive() && distanceTo(quarry) < 72) {
            hidden = hiding(level, quarry) ? hidden + 1 : 0;
            if (hidden >= HIDDEN_TICKS && siegeRest == 0) {
                ForgeColossusMoves.siege(level, this, quarry);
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

    private void walk(ServerLevel level) {
        LivingEntity quarry = getTarget();
        Vec3 home = getAttachedOrElse(HOME, position());
        Vec3 goal;
        double speed = getAttributeValue(Attributes.MOVEMENT_SPEED);
        if (quarry != null && quarry.isAlive() && quarry.level() == level && distanceTo(quarry) < 96) {
            idle = 0;
            goal = quarry.position();
            if (horizontal(goal) < REACH) speed = 0;
        } else {
            idle++;
            if (idle > RETURN_AFTER_IDLE
                    && level.getGameTime() - getAttachedOrElse(ARRIVED, level.getGameTime()) > RETURN_AFTER_AGE) {
                retire(level);
                return;
            }
            if (idle % 620 == 1 || Double.isNaN(heading)) heading = wanderHeading(level, home);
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
            if (++stepSound % 36 == 0) {
                level.playSound(null, nx, ny + 4, nz, SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 3.2f, .42f);
                level.playSound(null, nx, ny + 18, nz, SoundEvents.FIRE_AMBIENT, SoundSource.HOSTILE, 3.0f, .5f);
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
            BlockPos ahead = BlockPos.containing(getX() + Math.cos(h) * 32, getY(), getZ() + Math.sin(h) * 32);
            if (!level.hasChunkAt(ahead)) continue;
            if (LightWards.near(level, ahead, 8)) continue;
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

    private void retire(ServerLevel level) {
        level.sendParticles(ParticleTypes.LARGE_SMOKE, true, true, getX(), getY() + 20, getZ(), 200, 14, 14, 14, .12);
        level.sendParticles(ParticleTypes.FLAME, true, true, getX(), getY() + 18, getZ(), 180, 14, 12, 14, .12);
        level.playSound(null, getX(), getY() + 16, getZ(), SoundEvents.ANVIL_DESTROY, SoundSource.HOSTILE, 5f, .4f);
        Bosses.untrack(this);
        discard();
    }

    @Override
    public boolean canBeCollidedWith(Entity other) {
        return false;
    }
}
