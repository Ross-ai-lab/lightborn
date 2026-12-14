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
 * The Elder World-Tree, Lightborn's physical Cosmic tier boss (owner, 2026-12-14): a ~128-block-tall, ~108-block-wide
 * walking ancient great-oak with six colossal root-legs, a glowing golden hollow heart, titanic bough-arms, and ruined
 * wooden and stone bridges woven through its canopy. Its entity hitbox stays at 44 by 56 on its trunk so chunk-section
 * tracking never stalls, while its solid body boxes and model reach 128 blocks into the sky. Never speaks.
 */
public final class ElderWorldTree extends Monster implements WorldBossBodies.Body {
    /** Sensible trunk hitbox so Minecraft's chunk-section index stays fast while players can hit its trunk and heart. */
    static final float WIDTH = 44, HEIGHT = 56;
    /** Monumental slow turn (degrees a tick): a quarter turn takes nine seconds. */
    static final float TURN = .5f;
    /** Immense, earth-shaking pace in blocks a tick. */
    static final double SPEED = .07;

    static final int RIDDEN_TICKS = 40, SHAKE_REST = 160;
    /** Crushing stays capped at a 20-block trunk disc so stepping never causes a block-break lag spike. */
    static final int CRUSH_RADIUS = 20, CRUSH_HEIGHT = 28, CRUSH_PER_PASS = 450;

    static final double REACH = 18, LEASH = 160;
    static final int RETURN_AFTER_IDLE = 6000;
    static final long RETURN_AFTER_AGE = 48000;
    static final int HIDDEN_TICKS = 40, SIEGE_REST = 220;

    static final AttachmentType<Vec3> HOME =
            AttachmentRegistry.create(ModItems.id("elder_world_tree_home"), b -> b.persistent(Vec3.CODEC));
    static final AttachmentType<Long> ARRIVED =
            AttachmentRegistry.create(ModItems.id("elder_world_tree_arrived"), b -> b.persistent(Codec.LONG));

    private double heading = Double.NaN;
    private int idle, hidden, siegeRest, stepSound, brace, sweepTicks, ridden, shakeRest, bodyTick;
    private List<AABB> body = List.of();
    private Vec3 lastCrush, sweep = Vec3.ZERO;

    void brace(int ticks) {
        brace = Math.max(brace, ticks);
    }

    void sweep(Vec3 step, int ticks) {
        sweep = step;
        sweepTicks = ticks;
    }

    public ElderWorldTree(EntityType<? extends Monster> type, Level level) {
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

    // ---------------------------------------------------------------- solid 128-block body (WorldBossBodies)

    /**
     * Exact-surface tiled collision boxes {x, z, bottom, top, width} matching ElderWorldTreeModel: six climbable
     * root-legs (leaving a vaulted 14-block arch underneath its centre), main trunk & buttresses, full wrap-around
     * wooden bridges (y 34.0 / 35.0 / 36.0), high overlook bridges (y 63.0), bough-arms, and all canopy tiers (y 102,
     * 116, 126, 130).
     */
    private static final float[][] BODY = body();

    private static float[][] body() {
        var parts = new java.util.ArrayList<float[]>();
        // Six colossal root-legs radiating out in climbable steps (center arch y 0..14 stays open to walk beneath).
        for (int i = 0; i < 6; i++) {
            double a = i * Math.PI / 3.0 + Math.PI / 6.0;
            float rx = (float) Math.cos(a), rz = (float) Math.sin(a);
            parts.add(new float[] {rx * 17, rz * 17, 14, 22.5f, 7});
            parts.add(new float[] {rx * 24, rz * 24, 6, 20, 7});
            parts.add(new float[] {rx * 30, rz * 30, 0, 8, 7.5f});
            parts.add(new float[] {rx * 34, rz * 34, 0, 4, 5.5f});
        }
        // Main ancient trunk (above the 14-block vaulted root arch) and four heavy corner buttresses.
        parts.add(new float[] {0, 0, 14, 46, 24});
        parts.add(new float[] {0, 0, 44, 72, 21});
        parts.add(new float[] {0, 0, 70, 84, 24});
        for (int sx : new int[] {-1, 1})
            for (int sz : new int[] {-1, 1}) parts.add(new float[] {sx * 10, sz * 10, 16, 58, 7});
        // Full edge-to-edge lower wooden bridge ring (br_f/br_b top 34.0, br_l/br_r top 36.0, corners top 35.0).
        WorldBossBodies.tileRect(parts, -10, 10, -22, -12, 31.8f, 34.0f);
        WorldBossBodies.tileRect(parts, -10, 10, 12, 22, 31.8f, 34.0f);
        WorldBossBodies.tileRect(parts, -22, -12, -10, 10, 33.8f, 36.0f);
        WorldBossBodies.tileRect(parts, 12, 22, -10, 10, 33.8f, 36.0f);
        for (int sx : new int[] {-1, 1})
            for (int sz : new int[] {-1, 1})
                WorldBossBodies.tileRect(
                        parts,
                        sx < 0 ? -20 : 12,
                        sx < 0 ? -12 : 20,
                        sz < 0 ? -20 : 12,
                        sz < 0 ? -12 : 20,
                        32.8f,
                        35.0f);
        // High overlook wooden bridge decks (hi_f 24x12, hi_b 20x12, exact top y 63.0).
        WorldBossBodies.tileRect(parts, -12, 12, -24, -12, 60.4f, 63.0f);
        WorldBossBodies.tileRect(parts, -10, 10, 12, 24, 60.4f, 63.0f);
        // Titanic sweeping mossy bough-arms (stepped solid ledges along both outstretched arms).
        for (int side : new int[] {-1, 1}) {
            parts.add(new float[] {side * 19, -2, 57, 64.5f, 10});
            parts.add(new float[] {side * 30, -2, 54, 61.5f, 10});
            parts.add(new float[] {side * 42, -2, 50, 57.5f, 11});
        }
        // Great canopy primary branches & exact-height layered emerald foliage crowns (y 102, 112, 116, 126, 130).
        WorldBossBodies.tileRect(parts, -42, 42, -5, 5, 79, 88);
        WorldBossBodies.tileRect(parts, -5, 5, -42, 42, 79, 88);
        WorldBossBodies.tileRect(parts, -54, -18, -26, 26, 82, 102);
        WorldBossBodies.tileRect(parts, 18, 54, -26, 26, 82, 102);
        WorldBossBodies.tileRect(parts, -28, 28, -52, -18, 82, 102);
        WorldBossBodies.tileRect(parts, -28, 28, 18, 52, 82, 102);
        WorldBossBodies.tileRect(parts, -40, -16, -16, 16, 96, 112);
        WorldBossBodies.tileRect(parts, 16, 40, -16, 16, 96, 112);
        WorldBossBodies.tileRect(parts, -34, 34, -34, 34, 94, 116);
        WorldBossBodies.tileRect(parts, -22, 22, -22, 22, 112, 126);
        WorldBossBodies.tileRect(parts, -12, 12, -12, 12, 122, 130);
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
                            ParticleTypes.SPORE_BLOSSOM_AIR,
                            getX() + (rng.nextDouble() - .5) * 64,
                            getY() + 72 + rng.nextDouble() * 36,
                            getZ() + (rng.nextDouble() - .5) * 64,
                            0,
                            -.05,
                            0);
        }
    }

    List<ServerPlayer> riders(ServerLevel level) {
        var on = new java.util.ArrayList<ServerPlayer>();
        for (ServerPlayer p : level.players())
            if (p.distanceToSqr(this) < 110 * 110 && WorldBossBodies.under(p) == this) on.add(p);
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
        return 15;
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
                ElderWorldTreeMoves.shakeOff(level, this);
                shakeRest = SHAKE_REST;
                ridden = 0;
            }
        } else ridden = 0;
        if (getTarget() instanceof ServerPlayer quarry && quarry.isAlive() && distanceTo(quarry) < 92) {
            hidden = hiding(level, quarry) ? hidden + 1 : 0;
            if (hidden >= HIDDEN_TICKS && siegeRest == 0) {
                ElderWorldTreeMoves.siege(level, this, quarry);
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
                returnToEarth(level);
                return;
            }
            if (idle % 680 == 1 || Double.isNaN(heading)) heading = wanderHeading(level, home);
            speed = idle % 800 < 90 ? 0 : speed * .55;
            goal = position().add(Math.cos(heading) * 36, 0, Math.sin(heading) * 36);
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
            if (++stepSound % 30 == 0) {
                level.playSound(null, nx, ny, nz, SoundEvents.RAVAGER_STEP, SoundSource.HOSTILE, 6f, .25f);
                level.playSound(null, nx, ny, nz, SoundEvents.WOOD_BREAK, SoundSource.HOSTILE, 3f, .4f);
            }
            if (lastCrush == null || lastCrush.distanceToSqr(position()) > 1.5) {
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
            BlockPos ahead = BlockPos.containing(getX() + Math.cos(h) * 36, getY(), getZ() + Math.sin(h) * 36);
            if (!level.hasChunkAt(ahead)) continue;
            if (CastleCrab.waterDepth(level, ahead.getX(), ahead.getZ()) > 12 || LightWards.near(level, ahead, 12))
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
                    if (CastleCrab.smash(level, pos, false, crushed % 5 == 0)) crushed++;
                }
    }

    private void returnToEarth(ServerLevel level) {
        var leaves = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.OAK_LEAVES.defaultBlockState());
        level.sendParticles(leaves, true, true, getX(), getY() + 40, getZ(), 260, 26, 20, 26, .25);
        level.sendParticles(ParticleTypes.END_ROD, true, true, getX(), getY() + 36, getZ(), 160, 18, 18, 18, .12);
        level.playSound(null, getX(), getY() + 24, getZ(), SoundEvents.WARDEN_ROAR, SoundSource.HOSTILE, 6f, .3f);
        Bosses.untrack(this);
        discard();
    }

    @Override
    public boolean canBeCollidedWith(Entity other) {
        return false;
    }
}
