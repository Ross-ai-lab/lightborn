package lightborn;

import com.mojang.serialization.Codec;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The Temple Mammoth, Lightborn's third world boss (owner, 2026-12-14): a 50-block ancient stone-and-ivory mammoth
 * carrying a ruined golden sandstone temple and blazing braziers on its back, striding slowly out of deserts and
 * savannas. Peaceful until struck, slow to stride and turn, solid legs and climbable temple roof, crushes trees and
 * buildings in its path (obeying mobGriefing), bucks off angered riders and smashes into hiding huts. Never speaks.
 */
public final class TempleMammoth extends Monster implements WorldBossBodies.Body {
    static final float WIDTH = 34, HEIGHT = 40;
    static final float TURN = .75f;
    static final double SPEED = .085;
    static final int RIDDEN_TICKS = 40, SHAKE_REST = 160;
    static final int CRUSH_RADIUS = 17, CRUSH_HEIGHT = 24, CRUSH_PER_PASS = 400;
    static final double REACH = 14, LEASH = 140;
    static final int RETURN_AFTER_IDLE = 6000;
    static final long RETURN_AFTER_AGE = 48000;
    static final int HIDDEN_TICKS = 40, SIEGE_REST = 220;

    static final AttachmentType<Vec3> HOME =
            AttachmentRegistry.create(ModItems.id("temple_mammoth_home"), b -> b.persistent(Vec3.CODEC));
    static final AttachmentType<Long> ARRIVED =
            AttachmentRegistry.create(ModItems.id("temple_mammoth_arrived"), b -> b.persistent(Codec.LONG));

    private double heading = Double.NaN;
    private int idle, hidden, siegeRest, stepSound, brace, chargeTicks, ridden, shakeRest, bodyTick;
    private List<AABB> body = List.of();
    private Vec3 lastCrush, charge = Vec3.ZERO;

    void brace(int ticks) {
        brace = Math.max(brace, ticks);
    }

    /** Charges forward along {@code step} for {@code ticks} ticks, crushing everything in its way (Stampede). */
    void charge(Vec3 step, int ticks) {
        charge = step;
        chargeTicks = ticks;
    }

    public TempleMammoth(EntityType<? extends Monster> type, Level level) {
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

    // ---------------------------------------------------------------- solid body (WorldBossBodies)

    /**
     * Exact-surface tiled collision boxes {x, z, bottom, top, width} matching TempleMammothModel: four pillar legs
     * (open clearance underneath its belly), torso & ceremonial rug (y 24.3), head & crown (y 29.5), tusks, walkable
     * golden temple floor (y 27.8) ringed by eight solid pillars, stepped sandstone roof (y 40.8 / 42.2) and obelisk.
     */
    private static final float[][] BODY = body();

    private static float[][] body() {
        var parts = new java.util.ArrayList<float[]>();
        // Four thick pillar legs (center belly y 0..8 stays open to walk beneath).
        parts.add(new float[] {-7.8f, -9.5f, 0, 12, 5.6f});
        parts.add(new float[] {7.8f, -9.5f, 0, 12, 5.6f});
        parts.add(new float[] {-7.8f, 9.5f, 0, 12, 5.6f});
        parts.add(new float[] {7.8f, 9.5f, 0, 12, 5.6f});
        // Torso, ceremonial rug (top 24.3), shoulder hump (top 25.5), and rump (top 23.0).
        WorldBossBodies.tileRect(parts, -9.3f, 9.3f, -11, 9, 9.0f, 24.3f);
        WorldBossBodies.tileRect(parts, -9.0f, 9.0f, -14, -11, 9.0f, 24.0f);
        WorldBossBodies.tileRect(parts, -7.5f, 7.5f, -13, -11, 24.0f, 25.5f);
        WorldBossBodies.tileRect(parts, -8.2f, 8.2f, 9, 14, 9.5f, 23.0f);
        // Head skull (top 27.0), head crown (top 29.5), and curved ivory tusks.
        WorldBossBodies.tileRect(parts, -6.5f, 6.5f, -24, -13.5f, 14.0f, 27.0f);
        WorldBossBodies.tileRect(parts, -5.2f, 5.2f, -23, -14.5f, 26.5f, 29.5f);
        parts.add(new float[] {-6.5f, -30, 8, 15, 5});
        parts.add(new float[] {6.5f, -30, 8, 15, 5});
        // Stepped sandstone plinth and walkable golden temple floor (top 27.8, open walkable interior between
        // pillars!).
        WorldBossBodies.tileRect(parts, -7.2f, 7.2f, -11, 9, 23.8f, 26.0f);
        WorldBossBodies.tileRect(parts, -6.4f, 6.4f, -10.2f, 8.2f, 25.8f, 27.8f);
        // Eight perimeter temple pillars (temple pivot z=-1) and four corner brazier pedestals.
        float[][] cols = {
            {-5.2f, -8.5f, 37.8f}, {5.2f, -8.5f, 37.8f},
            {-5.2f, -3.5f, 37.8f}, {5.2f, -3.5f, 37.8f},
            {-5.2f, 1.5f, 37.8f}, {5.2f, 1.5f, 37.8f},
            {-5.2f, 6.5f, 32.5f}, {5.2f, 6.5f, 37.8f}
        };
        for (float[] c : cols) parts.add(new float[] {c[0], c[1], 27.5f, c[2], 1.7f});
        float[][] braziers = {{-6.2f, -9.8f}, {6.2f, -9.8f}, {-6.2f, 7.8f}, {6.2f, 7.8f}};
        for (float[] b : braziers) parts.add(new float[] {b[0], b[1], 27.4f, 29.4f, 2.4f});
        // Solid temple frieze & stepped roof decks (top 39.2, 40.8, 42.2) — fully solid with zero sinking.
        WorldBossBodies.tileRect(parts, -6.2f, 6.2f, -9.5f, 7.5f, 37.4f, 39.2f);
        WorldBossBodies.tileRect(parts, -5.6f, 5.6f, -8.6f, 6.6f, 39.1f, 40.8f);
        WorldBossBodies.tileRect(parts, -4.4f, 4.4f, -7.0f, 5.0f, 40.7f, 42.2f);
        // Central Golden Sun-Obelisk rising above the roof to y 54.2.
        parts.add(new float[] {0, -1, 42.0f, 45.2f, 5.6f});
        parts.add(new float[] {0, -1, 45.0f, 49.4f, 4.0f});
        parts.add(new float[] {0, -1, 49.2f, 54.2f, 2.8f});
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
        if (isAlive()) {
            var boxes = new java.util.ArrayList<AABB>(layout(getX(), getY(), getZ(), getYRot()));
            MammothFortress.appendCollisions(this, boxes);
            body = List.copyOf(boxes);
        } else body = List.of();
        bodyTick = tickCount;
        WorldBossBodies.tracked(this);
        if (level() instanceof ServerLevel sl) MammothFortress.tickServer(sl, this);
        else {
            MammothFortress.tickClient(this);
            if (tickCount % 4 == 0) {
                var rng = getRandom();
                level().addParticle(
                                ParticleTypes.FLAME,
                                getX() + (rng.nextDouble() - .5) * 14,
                                getY() + 31 + rng.nextDouble() * 4,
                                getZ() + (rng.nextDouble() - .5) * 14,
                                0,
                                .04,
                                0);
            }
        }
    }

    @Override
    public void die(DamageSource source) {
        if (level() instanceof ServerLevel sl) MammothFortress.dropAll(sl, this);
        super.die(source);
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
        stride(level);
        if (siegeRest > 0) siegeRest--;
        if (shakeRest > 0) shakeRest--;
        if (getTarget() != null && brace == 0 && !riders(level).isEmpty()) {
            boolean onlyOwner = riders(level).stream().allMatch(r -> MammothFortress.isOwner(this, r));
            if (!onlyOwner && ++ridden >= RIDDEN_TICKS && shakeRest == 0) {
                TempleMammothMoves.shakeOff(level, this);
                shakeRest = SHAKE_REST;
                ridden = 0;
            }
        } else ridden = 0;
        if (getTarget() instanceof ServerPlayer quarry && quarry.isAlive() && distanceTo(quarry) < 72) {
            hidden = hiding(level, quarry) ? hidden + 1 : 0;
            if (hidden >= HIDDEN_TICKS && siegeRest == 0) {
                TempleMammothMoves.siege(level, this, quarry);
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
        // Anchored living fortress: stands completely still where parked until toggled back to walking.
        if (MammothFortress.anchored(this) && getTarget() == null) {
            idle = 0;
            return;
        }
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
            if (!MammothFortress.hasFortress(this)
                    && idle > RETURN_AFTER_IDLE
                    && level.getGameTime() - getAttachedOrElse(ARRIVED, level.getGameTime()) > RETURN_AFTER_AGE) {
                returnToDunes(level);
                return;
            }
            if (idle % 600 == 1 || Double.isNaN(heading)) heading = wanderHeading(level, home);
            speed = idle % 720 < 80 ? 0 : speed * .55;
            goal = position().add(Math.cos(heading) * 32, 0, Math.sin(heading) * 32);
        }
        double dx = goal.x - getX(), dz = goal.z - getZ();
        if (brace > 0) {
            brace--;
            speed = 0;
        }
        if (chargeTicks > 0) {
            chargeTicks--;
            double rx = getX() + charge.x, rz = getZ() + charge.z;
            setPos(rx, getY() + Mth.clamp(CastleCrab.ground(level, rx, rz, getY()) - getY(), -.6, .6), rz);
            lastCrush = position();
            crush(level);
            return;
        }
        if (dx * dx + dz * dz > .25) {
            float maxTurn = quarry != null ? TURN : TURN * .4f;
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
        double maxV = MammothFortress.hasFortress(this) ? .22 : .30;
        double ny = Math.abs(diff) <= .02 ? ground : getY() + Mth.clamp(diff, -maxV, maxV);
        setPos(nx, ny, nz);
        if (step.lengthSqr() > 0) {
            if (++stepSound % 24 == 0) {
                level.playSound(null, nx, ny, nz, SoundEvents.RAVAGER_STEP, SoundSource.HOSTILE, 5f, .3f);
                level.playSound(null, nx, ny, nz, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.3f, .35f);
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
        boolean freeRoam = MammothFortress.hasFortress(this);
        for (int tries = 0; tries < 8; tries++) {
            double h;
            if (!freeRoam && back.horizontalDistance() > LEASH) {
                h = Math.atan2(back.z, back.x) + (rng.nextDouble() - .5) * .5;
            } else if (Double.isNaN(heading) || tries >= 4) {
                h = rng.nextDouble() * Math.PI * 2;
            } else if (rng.nextDouble() < .80) {
                // Keep marching forward in a long straight line with only a gentle drift (~+-20 deg).
                h = heading + (rng.nextDouble() - .5) * .7;
            } else {
                // Occasional broader curve so it still turns and circles now and then.
                h = heading + (rng.nextBoolean() ? 1 : -1) * (.75 + rng.nextDouble() * .95);
            }
            BlockPos ahead = BlockPos.containing(getX() + Math.cos(h) * 32, getY(), getZ() + Math.sin(h) * 32);
            if (!level.hasChunkAt(ahead)) continue;
            if (CastleCrab.waterDepth(level, ahead.getX(), ahead.getZ()) > 12 || LightWards.near(level, ahead, 8))
                continue;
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

    private void returnToDunes(ServerLevel level) {
        var sand = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SANDSTONE.defaultBlockState());
        level.sendParticles(sand, true, true, getX(), getY() + 8, getZ(), 220, 14, 6, 14, .3);
        level.sendParticles(ParticleTypes.CLOUD, true, true, getX(), getY() + 10, getZ(), 90, 14, 5, 14, .12);
        level.playSound(null, getX(), getY() + 12, getZ(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 5f, .3f);
        Bosses.untrack(this);
        discard();
    }

    @Override
    public boolean canBeCollidedWith(Entity other) {
        return false;
    }
}
