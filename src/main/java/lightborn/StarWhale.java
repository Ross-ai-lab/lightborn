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
 * The Star Whale, Lightborn's second world boss (owner, 2026-12-14): a 55-block sky whale of starlit indigo stone
 * carrying ruined moonstone sky-shrines and glowing golden lanterns along its back. It descends from the sky and
 * glides slowly just above the natural ground, never stuck, crushing trees and buildings in its sweep (obeying
 * mobGriefing), peaceful until struck, slow to glide and slow to turn, solid so players can land on its back and
 * shrines, bucking off angered riders and lancing down through roofs where its quarry hides. It never speaks.
 */
public final class StarWhale extends Monster implements WorldBossBodies.Body {
    /** Its hitbox reaches up through its central sky-shrine, so a player riding on its back can strike it. */
    static final float WIDTH = 34, HEIGHT = 38;
    /** Most it turns in a tick, in degrees: a slow, majestic quarter turn takes six seconds. */
    static final float TURN = .75f;
    /** Its gliding speed in blocks a tick. */
    static final double SPEED = .09;
    /** Ticks an angered player may ride its back before its shrines buck them off, and its rest between. */
    static final int RIDDEN_TICKS = 40, SHAKE_REST = 160;
    /** Space its hull sweeps, crushing what is built or grown in its path, and a pass's cap. */
    static final int CRUSH_RADIUS = 16, CRUSH_HEIGHT = 24, CRUSH_PER_PASS = 400;
    /** It halts this close to its quarry and fights from where it hovers. */
    static final double REACH = 14;
    /** How far it strays from where it descended when it has no quarry. */
    static final double LEASH = 140;
    /** With no quarry for 5 minutes, once it has been out two days, it rises back into the sky. */
    static final int RETURN_AFTER_IDLE = 6000;

    static final long RETURN_AFTER_AGE = 48000;
    /** Ticks its quarry must stay hidden before Starlance breaks in, and the rest between break-ins. */
    static final int HIDDEN_TICKS = 40, SIEGE_REST = 220;

    static final AttachmentType<Vec3> HOME =
            AttachmentRegistry.create(ModItems.id("star_whale_home"), b -> b.persistent(Vec3.CODEC));
    static final AttachmentType<Long> ARRIVED =
            AttachmentRegistry.create(ModItems.id("star_whale_arrived"), b -> b.persistent(Codec.LONG));

    private double heading = Double.NaN;
    private int idle, hidden, siegeRest, humSound, brace, sweepTicks, ridden, shakeRest, bodyTick;
    private List<AABB> body = List.of();
    private Vec3 lastCrush, sweep = Vec3.ZERO;

    /** Holds still for a move's wind-up. */
    void brace(int ticks) {
        brace = Math.max(brace, ticks);
    }

    /** Banks sideways {@code step} a tick for {@code ticks} ticks, crushing all the way (Fin Sweep). */
    void sweep(Vec3 step, int ticks) {
        sweep = step;
        sweepTicks = ticks;
    }

    boolean sweeping() {
        return sweepTicks > 0;
    }

    public StarWhale(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
        xpReward = 500;
        setPersistenceRequired();
    }

    /** Registers the saved home and arrival time before any Star Whale loads. */
    static void init() {}

    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, Balance.WORLD_BOSS_HEALTH)
                .add(Attributes.MOVEMENT_SPEED, SPEED)
                // In line with the Castle Crab after its 40% damage reduction (14 * .6 = 8.4).
                .add(Attributes.ATTACK_DAMAGE, 8.4)
                .add(Attributes.FOLLOW_RANGE, 96)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1)
                .add(Attributes.ARMOR, 10);
    }

    /** Peaceful until struck: it only ever takes as its quarry whoever hurt it. */
    @Override
    protected void registerGoals() {
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
    }

    /** Whether it would pick a fight on sight (the self-test holds it to never). */
    boolean picksFights() {
        return targetSelector.getAvailableGoals().stream()
                .anyMatch(g -> g.getGoal()
                        instanceof net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal<?>);
    }

    /** Its body always faces where it is turned; vanilla would whip it round after its head. */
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

    // ---------------------------------------------------------------- a solid body (WorldBossBodies)

    /**
     * Exact-surface tiled collision boxes {x, z, bottom, top, width} matching StarWhaleModel: hovering hull (open
     * clearance beneath y 0..6.6), back deck (y 21.2), forehead (y 20.7), fins & flukes, walkable Star-Sanctuary floor
     * (y 23.7) ringed by colonnade pillars, stepped sanctuary roof (y 36.6 / 38.2 / 39.6) & spire, fore and aft
     * pavilions.
     */
    private static final float[][] BODY = body();

    private static float[][] body() {
        var parts = new java.util.ArrayList<float[]>();
        // Whale hull: forehead, broad core & back deck (top 21.2), aft torso, tail stock and flukes.
        WorldBossBodies.tileRect(parts, -8.5f, 8.5f, -14, 6, 7.0f, 20.5f);
        WorldBossBodies.tileRect(parts, -7.2f, 7.2f, -13, 7, 20.0f, 21.2f);
        WorldBossBodies.tileRect(parts, -7.2f, 7.2f, -23.5f, -14, 10.7f, 19.5f);
        WorldBossBodies.tileRect(parts, -5.8f, 5.8f, -22, -13.5f, 19.2f, 20.7f);
        WorldBossBodies.tileRect(parts, -6.0f, 6.0f, -26.2f, -23.2f, 12.0f, 18.2f);
        WorldBossBodies.tileRect(parts, -6.4f, 6.4f, 6, 16, 9.5f, 19.5f);
        WorldBossBodies.tileRect(parts, -4.5f, 4.5f, 15.5f, 24, 10.7f, 18.3f);
        WorldBossBodies.tileRect(parts, -3.0f, 3.0f, 23.5f, 31, 11.9f, 17.1f);
        parts.add(new float[] {-8, 31, 13.0f, 15.7f, 10});
        parts.add(new float[] {8, 31, 13.0f, 15.7f, 10});
        // Sweeping pectoral fins.
        parts.add(new float[] {-13, -7, 10.0f, 12.2f, 9});
        parts.add(new float[] {13, -7, 10.0f, 12.2f, 9});
        parts.add(new float[] {-21, -4, 9.0f, 11.5f, 7});
        parts.add(new float[] {21, -4, 9.0f, 11.5f, 7});
        // Central Star-Sanctuary (pivot z=-1): walkable golden terrace (y 23.7), 8 perimeter pillars, stepped roof.
        WorldBossBodies.tileRect(parts, -6.2f, 6.2f, -7.2f, 5.2f, 20.7f, 22.5f);
        WorldBossBodies.tileRect(parts, -5.8f, 5.8f, -6.8f, 4.8f, 22.3f, 23.7f);
        float[][] cols = {
            {-4.6f, -5.6f, 33.6f},
            {0, -5.6f, 33.6f},
            {4.6f, -5.6f, 33.6f},
            {-4.6f, -1.0f, 33.6f},
            {4.6f, -1.0f, 33.6f},
            {-4.6f, 3.6f, 28.7f},
            {0, 3.6f, 33.6f},
            {4.6f, 3.6f, 33.6f}
        };
        for (float[] c : cols) parts.add(new float[] {c[0], c[1], 23.5f, c[2], 1.4f});
        WorldBossBodies.tileRect(parts, -6.2f, 6.2f, -7.2f, 5.2f, 34.5f, 36.6f);
        WorldBossBodies.tileRect(parts, -4.8f, 4.8f, -5.8f, 3.8f, 36.6f, 38.2f);
        WorldBossBodies.tileRect(parts, -3.2f, 3.2f, -4.2f, 2.2f, 38.2f, 39.6f);
        parts.add(new float[] {0, -1, 39.6f, 48.8f, 3.2f});
        // Fore and aft pavilions (walkable bases and solid roofs).
        WorldBossBodies.tileRect(parts, -3.4f, 3.4f, -16.4f, -11.6f, 19.6f, 21.0f);
        WorldBossBodies.tileRect(parts, -4.0f, 4.0f, -15.2f, -12.8f, 27.9f, 29.7f);
        WorldBossBodies.tileRect(parts, -3.2f, 3.2f, 7.0f, 13.0f, 19.6f, 21.0f);
        WorldBossBodies.tileRect(parts, -3.4f, 3.4f, 6.8f, 13.2f, 26.1f, 27.6f);
        WorldBossBodies.tileRect(parts, -2.2f, 2.2f, 8.0f, 12.0f, 27.6f, 28.9f);
        return parts.toArray(float[][]::new);
    }

    /** Its body's boxes for a pose: feet at (x, y, z), turned {@code yaw} degrees. */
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
        // Gentle trail of falling star-motes on the client as it glides.
        if (level().isClientSide() && tickCount % 3 == 0) {
            var rng = getRandom();
            level().addParticle(
                            ParticleTypes.END_ROD,
                            getX() + (rng.nextDouble() - .5) * 28,
                            getY() + 10 + rng.nextDouble() * 20,
                            getZ() + (rng.nextDouble() - .5) * 32,
                            0,
                            -.04,
                            0);
        }
    }

    /** Players standing on its back or shrines. */
    List<ServerPlayer> riders(ServerLevel level) {
        var on = new java.util.ArrayList<ServerPlayer>();
        for (ServerPlayer p : level.players())
            if (p.distanceToSqr(this) < 80 * 80 && WorldBossBodies.under(p) == this) on.add(p);
        return on;
    }

    // ---------------------------------------------------------------- a body too big for vanilla movement

    @Override
    public void travel(Vec3 input) {
        // It glides itself: vanilla physics would wedge a 34-block body in the first tree or hill.
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void pushEntities() {
        // Players walk beneath its hovering belly freely.
    }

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
        glide(level);
        if (siegeRest > 0) siegeRest--;
        if (shakeRest > 0) shakeRest--;
        // Once angered it bucks off whoever stands on its back; until then they may ride its shrines in peace.
        if (getTarget() != null && brace == 0 && !riders(level).isEmpty()) {
            if (++ridden >= RIDDEN_TICKS && shakeRest == 0) {
                StarWhaleMoves.shakeOff(level, this);
                shakeRest = SHAKE_REST;
                ridden = 0;
            }
        } else ridden = 0;
        if (getTarget() instanceof ServerPlayer quarry && quarry.isAlive() && distanceTo(quarry) < 72) {
            hidden = hiding(level, quarry) ? hidden + 1 : 0;
            if (hidden >= HIDDEN_TICKS && siegeRest == 0) {
                StarWhaleMoves.siege(level, this, quarry);
                siegeRest = SIEGE_REST;
                hidden = 0;
            }
        } else hidden = 0;
    }

    /** Out of its sight, or under a roof: the quarry Starlance must break in to reach. */
    private boolean hiding(ServerLevel level, ServerPlayer quarry) {
        if (!Hordes.huntable(quarry) || WorldBossBodies.under(quarry) == this) return false;
        int roof = level.getHeight(Heightmap.Types.MOTION_BLOCKING, quarry.getBlockX(), quarry.getBlockZ());
        return roof > quarry.getEyeY() + 1 || !hasLineOfSight(quarry);
    }

    // ---------------------------------------------------------------- the glide

    private void glide(ServerLevel level) {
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
                ascendToSky(level);
                return;
            }
            if (idle % 600 == 1 || Double.isNaN(heading)) heading = wanderHeading(level, home);
            // Glides steadily in long straight arcs, pausing briefly now and then.
            speed = idle % 760 < 80 ? 0 : speed * .58;
            goal = position().add(Math.cos(heading) * 32, 0, Math.sin(heading) * 32);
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
            if (++humSound % 44 == 0) {
                level.playSound(null, nx, ny + 14, nz, SoundEvents.BEACON_AMBIENT, SoundSource.HOSTILE, 3.5f, .55f);
                level.playSound(
                        null, nx, ny + 14, nz, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 2.5f, .6f);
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

    /** A heading for a slow wander: turns back toward where it descended past its leash, and avoids Light Wards. */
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

    // ---------------------------------------------------------------- crushing

    /** Crushes what is built or grown in the space its sweeping hull and shrines cross. */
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

    // ---------------------------------------------------------------- leaving

    private void ascendToSky(ServerLevel level) {
        // World bosses never speak (owner, 2026-12-14): dissolve in a shower of starlight and chimes only.
        level.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 18, getZ(), 220, 16, 10, 16, .12);
        level.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 14, getZ(), 90, 14, 6, 14, .1);
        level.playSound(null, getX(), getY() + 14, getZ(), SoundEvents.BEACON_DEACTIVATE, SoundSource.HOSTILE, 5f, .5f);
        level.playSound(
                null, getX(), getY() + 14, getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 4f, .55f);
        Bosses.untrack(this);
        discard();
    }

    @Override
    public boolean canBeCollidedWith(Entity other) {
        return false;
    }
}
