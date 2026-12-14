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
 * The Eclipse Leviathan, Lightborn's sky-looming Cosmic tier boss (owner, 2026-12-14): its colossal ~400-block
 * celestial serpent coiled around a shattered Black Sun looms high across the sky via {@code EclipseLeviathanSkyView}
 * (immune to fog and chunk-section lag), while this entity manifests its fightable ~76-block Solar Nexus, three solid
 * 50-block Solar Anchor pylons and descending crowned serpent head on the battlefield below. Peaceful until struck,
 * slow to glide and turn, solid and climbable, crushes builds in its sweep, and never speaks.
 */
public final class EclipseLeviathan extends Monster implements WorldBossBodies.Body {
    static final float WIDTH = 44, HEIGHT = 64;
    static final float TURN = .65f;
    static final double SPEED = .08;
    static final int RIDDEN_TICKS = 40, SHAKE_REST = 160;
    static final int CRUSH_RADIUS = 20, CRUSH_HEIGHT = 28, CRUSH_PER_PASS = 450;
    static final double REACH = 15, LEASH = 160;
    static final int RETURN_AFTER_IDLE = 6000;
    static final long RETURN_AFTER_AGE = 48000;
    static final int HIDDEN_TICKS = 40, SIEGE_REST = 220;

    static final AttachmentType<Vec3> HOME =
            AttachmentRegistry.create(ModItems.id("eclipse_leviathan_home"), b -> b.persistent(Vec3.CODEC));
    static final AttachmentType<Long> ARRIVED =
            AttachmentRegistry.create(ModItems.id("eclipse_leviathan_arrived"), b -> b.persistent(Codec.LONG));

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

    public EclipseLeviathan(EntityType<? extends Monster> type, Level level) {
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

    // ---------------------------------------------------------------- solid Solar Anchors & Nexus (WorldBossBodies)

    /**
     * Exact-surface tiled collision boxes {x, z, bottom, top, width} matching EclipseLeviathanModel scaled 1.75x
     * (SCALE_RENDER = 7 vs K = 4 -> ~76 blocks tall): three 50-block Solar Anchor pylons standing on the ground
     * (center y 0..20 open to walk beneath), elevated Solar Ring walkways (y 40.25), central Altar floor (y 42.875),
     * and the manifested crowned serpent head (y 63.0 / 76.1).
     */
    private static final float[][] BODY = body();

    private static float[][] body() {
        float s = 1.75f;
        var parts = new java.util.ArrayList<float[]>();
        // Three colossal obsidian-and-gold Solar Anchor pylons driven into the ground (y 0..49.9).
        float[][] pylons = {{0, -14.5f}, {-12.6f, 7.5f}, {12.6f, 7.5f}};
        for (float[] p : pylons) {
            float px = p[0] * s, pz = p[1] * s;
            parts.add(new float[] {px, pz, 0, 4 * s, 5.2f * s});
            parts.add(new float[] {px, pz, 4 * s, 25.5f * s, 4.0f * s});
            parts.add(new float[] {px, pz, 25.5f * s, 28.5f * s, 3.2f * s});
        }
        // Elevated Solar Ring walkways (top 23 * 1.75 = 40.25) and central Golden Altar floor (top 24.5 * 1.75 =
        // 42.875).
        WorldBossBodies.tileRect(parts, -12 * s, -5 * s, -8 * s, 4 * s, 18.5f * s, 23 * s);
        WorldBossBodies.tileRect(parts, 5 * s, 12 * s, -8 * s, 4 * s, 18.5f * s, 23 * s);
        WorldBossBodies.tileRect(parts, -7 * s, 7 * s, 4.5f * s, 11.5f * s, 18.5f * s, 23 * s);
        WorldBossBodies.tileRect(parts, -6.3f * s, 6.3f * s, -6.3f * s, 6.3f * s, 21 * s, 24.5f * s);
        // Hovering Black-Sun Core (y 20.1..32.4, leaving y 0..20 open to walk beneath!).
        parts.add(new float[] {0, 0, 11.5f * s, 18.5f * s, 7 * s});
        // Manifested Crowned Serpent Head (top skull 36 * 1.75 = 63.0, crown tips 43.5 * 1.75 = 76.1).
        WorldBossBodies.tileRect(parts, -4.5f * s, 4.5f * s, -3 * s, 6 * s, 23 * s, 33 * s);
        WorldBossBodies.tileRect(parts, -5.2f * s, 5.2f * s, -13.5f * s, -2 * s, 28.5f * s, 36 * s);
        WorldBossBodies.tileRect(parts, -4.0f * s, 4.0f * s, -17.5f * s, -13 * s, 29.3f * s, 34.5f * s);
        parts.add(new float[] {-5.1f * s, -6.25f * s, 35.5f * s, 41.5f * s, 2.2f * s});
        parts.add(new float[] {5.1f * s, -6.25f * s, 35.5f * s, 41.5f * s, 2.2f * s});
        parts.add(new float[] {0, -8.4f * s, 35.5f * s, 43.5f * s, 3.2f * s});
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
        return 72;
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
                            ParticleTypes.FLAME,
                            getX() + (rng.nextDouble() - .5) * 26,
                            getY() + 12 + rng.nextDouble() * 24,
                            getZ() + (rng.nextDouble() - .5) * 26,
                            0,
                            .06,
                            0);
        }
    }

    List<ServerPlayer> riders(ServerLevel level) {
        var on = new java.util.ArrayList<ServerPlayer>();
        for (ServerPlayer p : level.players())
            if (p.distanceToSqr(this) < 84 * 84 && WorldBossBodies.under(p) == this) on.add(p);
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
        glide(level);
        if (siegeRest > 0) siegeRest--;
        if (shakeRest > 0) shakeRest--;
        if (getTarget() != null && brace == 0 && !riders(level).isEmpty()) {
            if (++ridden >= RIDDEN_TICKS && shakeRest == 0) {
                EclipseLeviathanMoves.shakeOff(level, this);
                shakeRest = SHAKE_REST;
                ridden = 0;
            }
        } else ridden = 0;
        if (getTarget() instanceof ServerPlayer quarry && quarry.isAlive() && distanceTo(quarry) < 92) {
            hidden = hiding(level, quarry) ? hidden + 1 : 0;
            if (hidden >= HIDDEN_TICKS && siegeRest == 0) {
                EclipseLeviathanMoves.siege(level, this, quarry);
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

    private void glide(ServerLevel level) {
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
                endEclipse(level);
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
                level.playSound(null, nx, ny + 18, nz, SoundEvents.BEACON_AMBIENT, SoundSource.HOSTILE, 4.5f, .4f);
                level.playSound(null, nx, ny + 18, nz, SoundEvents.WITHER_AMBIENT, SoundSource.HOSTILE, 2f, .45f);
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

    private void endEclipse(ServerLevel level) {
        level.sendParticles(ParticleTypes.FLAME, true, true, getX(), getY() + 20, getZ(), 240, 16, 12, 16, .18);
        level.sendParticles(ParticleTypes.END_ROD, true, true, getX(), getY() + 24, getZ(), 180, 14, 14, 14, .12);
        level.playSound(null, getX(), getY() + 18, getZ(), SoundEvents.BEACON_DEACTIVATE, SoundSource.HOSTILE, 6f, .4f);
        Bosses.untrack(this);
        discard();
    }

    @Override
    public boolean canBeCollidedWith(Entity other) {
        return false;
    }
}
