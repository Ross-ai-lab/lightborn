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
import net.minecraft.tags.BlockTags;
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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The Castle Crab, the world boss (owner, 2026-12-13): a hermit crab about 50 blocks tall wearing a ruined castle for
 * a shell. A body this size cannot use Minecraft's pathfinding (no gap is ever wide enough, so it would freeze), so it
 * walks itself: it strides straight at its quarry, or wanders round where it came ashore, its height following the
 * natural ground under it with trees, buildings and water skipped. It climbs hills, wades rivers and cannot get stuck.
 * What is built or grown in its body's way is crushed for good (owner: it "crushes trees and building as it walks",
 * nothing rebuilds); the mobGriefing rule turns that off, as it does for the Wither. When its quarry hides out of its
 * sight or under a roof, it breaks in ({@link CastleCrabMoves#siege}).
 */
public final class CastleCrab extends Monster implements WorldBossBodies.Body {
    /** Its hitbox reaches up through the castle, so a player standing on it can still strike it. */
    static final float WIDTH = 34, HEIGHT = 40;
    /**
     * Most it turns in a tick, in degrees (owner, 2026-12-13: world bosses are slow to walk and slow to turn; it
     * "turns as snappy as any other mob"): a quarter turn takes it about six seconds.
     */
    static final float TURN = .8f;
    /** Its walking speed in blocks a tick, half what it first had (owner, 2026-12-13). */
    static final double SPEED = .085;
    /** Damage scale (owner, 2026-12-14: "decrease damage of crab by 40%"). */
    static final float DAMAGE = .6f;
    /** Ticks a player who has angered it may stand on its back before it bucks them off, and its rest between. */
    static final int RIDDEN_TICKS = 40, SHAKE_REST = 160;
    /** The radius and height of the space its body sweeps, crushing what is built or grown there, and a pass's cap. */
    static final int CRUSH_RADIUS = 17, CRUSH_HEIGHT = 22, CRUSH_PER_PASS = 400;
    /** It stops walking this close to its quarry and fights from where it stands. */
    static final double REACH = 13;
    /** How far it strays from where it came ashore with no quarry. */
    static final double LEASH = 120;
    /** With no quarry for 5 minutes, once it has been out two days, it goes back to the sea. */
    static final int RETURN_AFTER_IDLE = 6000;

    static final long RETURN_AFTER_AGE = 48000;
    /** Ticks its quarry must stay hidden before it breaks in, and the rest between break-ins. */
    static final int HIDDEN_TICKS = 40, SIEGE_REST = 220;

    static final AttachmentType<Vec3> HOME =
            AttachmentRegistry.create(ModItems.id("castle_crab_home"), b -> b.persistent(Vec3.CODEC));
    static final AttachmentType<Long> ARRIVED =
            AttachmentRegistry.create(ModItems.id("castle_crab_arrived"), b -> b.persistent(Codec.LONG));

    private double heading = Double.NaN;
    private int idle, hidden, siegeRest, stepSound, brace, rushTicks, ridden, shakeRest, bodyTick;
    private List<AABB> body = List.of();
    private Vec3 lastCrush, rush = Vec3.ZERO;

    /** Stands still for a move's wind-up. */
    void brace(int ticks) {
        brace = Math.max(brace, ticks);
    }

    /** Scuttles {@code step} a tick for {@code ticks} ticks, crushing all the way (the Sidelong Rush). */
    void rush(Vec3 step, int ticks) {
        rush = step;
        rushTicks = ticks;
    }

    boolean rushing() {
        return rushTicks > 0;
    }

    public CastleCrab(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
        xpReward = 500;
        setPersistenceRequired();
    }

    /** Registers the saved home and arrival time before any crab loads. */
    static void init() {}

    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, Balance.WORLD_BOSS_HEALTH)
                .add(Attributes.MOVEMENT_SPEED, SPEED)
                .add(Attributes.ATTACK_DAMAGE, 14 * DAMAGE)
                .add(Attributes.FOLLOW_RANGE, 96)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1)
                .add(Attributes.ARMOR, 10);
    }

    /**
     * World bosses are peaceful until struck (owner, 2026-12-13: "they will not attack you unless you attack them
     * first"): it only ever takes as its quarry whoever hurt it.
     */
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

    /** Its body always faces where it is turned; vanilla would swing it round after its head within a second. */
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
     * Its body as boxes, in model blocks (x to its left, z toward its tail, as CastleCrabModel draws it; heights up from
     * its feet): {x, z, bottom, top, width}. The shell, the curtain wall, the gatehouse, four towers, the keep and its
     * spire, the two claws, and each leg's shin and foot, so its legs block the way and its back can be stood on.
     */
    private static final float[][] BODY = body();

    private static float[][] body() {
        var parts = new java.util.ArrayList<float[]>();
        for (int sx : new int[] {-1, 1})
            for (int sz : new int[] {-1, 1}) {
                parts.add(new float[] {sx * 6.5f, sz * 6, 10, 21, 13});
                parts.add(new float[] {sx * 5.5f, sz < 0 ? -2.5f : 4.5f, 21, 29, 11});
                parts.add(new float[] {sx * 10, sz < 0 ? -7 : 9, 21, 35, 6});
            }
        parts.add(new float[] {0, -7.5f, 21, 32, 6});
        parts.add(new float[] {0, 1.5f, 21, 37, 11.5f});
        parts.add(new float[] {0, 1.5f, 37, 45, 6});
        parts.add(new float[] {0, 1.5f, 45, 50, 3.5f});
        parts.add(new float[] {-9, -28, 5, 13, 6});
        parts.add(new float[] {9, -33, 3, 13.5f, 8});
        float[] legZ = {-6, -1.5f, 3, 7.5f}, fan = {.45f, .15f, -.15f, -.45f};
        for (int side : new int[] {-1, 1})
            for (int k = 0; k < 4; k++) {
                float dx = side * Mth.cos(fan[k]), dz = -Mth.sin(fan[k]);
                parts.add(new float[] {side * 14.5f + dx * 11, legZ[k] + dz * 11, 8, 19.5f, 2.5f});
                parts.add(new float[] {side * 14.5f + dx * 13.6f, legZ[k] + dz * 13.6f, 0, 8, 2.5f});
            }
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
    }

    /** Players standing on its back. */
    List<ServerPlayer> riders(ServerLevel level) {
        var on = new java.util.ArrayList<ServerPlayer>();
        for (ServerPlayer p : level.players())
            if (p.distanceToSqr(this) < 80 * 80 && WorldBossBodies.under(p) == this) on.add(p);
        return on;
    }

    // ---------------------------------------------------------------- a body too big for vanilla movement

    @Override
    public void travel(Vec3 input) {
        // It walks itself (stride): vanilla physics would wedge a 34-block body in the first wood it met.
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void pushEntities() {
        // Players stand under it and between its legs; nothing is shoved out from beneath it.
    }

    @Override
    public boolean isInWall() {
        // Its legs stand in hillsides and its belly in treetops; that is no reason to suffocate.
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
        // Once angered it bucks off whoever stands on its back; until then they may ride it in peace.
        if (getTarget() != null && brace == 0 && !riders(level).isEmpty()) {
            if (++ridden >= RIDDEN_TICKS && shakeRest == 0) {
                CastleCrabMoves.shakeOff(level, this);
                shakeRest = SHAKE_REST;
                ridden = 0;
            }
        } else ridden = 0;
        if (getTarget() instanceof ServerPlayer quarry && quarry.isAlive() && distanceTo(quarry) < 72) {
            hidden = hiding(level, quarry) ? hidden + 1 : 0;
            if (hidden >= HIDDEN_TICKS && siegeRest == 0) {
                CastleCrabMoves.siege(level, this, quarry);
                siegeRest = SIEGE_REST;
                hidden = 0;
            }
        } else hidden = 0;
    }

    /** Out of its sight, or under a roof: the quarry it must break in to reach. */
    private boolean hiding(ServerLevel level, ServerPlayer quarry) {
        if (!Hordes.huntable(quarry) || WorldBossBodies.under(quarry) == this) return false;
        int roof = level.getHeight(Heightmap.Types.MOTION_BLOCKING, quarry.getBlockX(), quarry.getBlockZ());
        return roof > quarry.getEyeY() + 1 || !hasLineOfSight(quarry);
    }

    // ---------------------------------------------------------------- the stride

    private void stride(ServerLevel level) {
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
                returnToSea(level);
                return;
            }
            if (idle % 520 == 1 || Double.isNaN(heading)) heading = wanderHeading(level, home);
            // Marches forward in long steady stretches, pausing briefly now and then.
            speed = idle % 720 < 90 ? 0 : speed * .55;
            goal = position().add(Math.cos(heading) * 30, 0, Math.sin(heading) * 30);
        }
        double dx = goal.x - getX(), dz = goal.z - getZ();
        if (brace > 0) {
            brace--;
            speed = 0;
        }
        if (rushTicks > 0) {
            rushTicks--;
            double rx = getX() + rush.x, rz = getZ() + rush.z;
            setPos(rx, getY() + Mth.clamp(ground(level, rx, rz, getY()) - getY(), -.6, .6), rz);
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
        // A crab sidles: it walks straight at its goal whichever way its claws face.
        Vec3 step = speed > 0 && dx * dx + dz * dz > .25
                ? new Vec3(dx, 0, dz).normalize().scale(speed)
                : Vec3.ZERO;
        double nx = getX() + step.x, nz = getZ() + step.z;
        double ground = ground(level, nx, nz, getY());
        double diff = ground - getY();
        double ny = Math.abs(diff) <= .02 ? ground : getY() + Mth.clamp(diff, -.35, .30);
        setPos(nx, ny, nz);
        if (step.lengthSqr() > 0) {
            if (++stepSound % 22 == 0) {
                level.playSound(null, nx, ny, nz, SoundEvents.RAVAGER_STEP, SoundSource.HOSTILE, 5f, .35f);
                level.playSound(null, nx, ny, nz, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1.2f, .4f);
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

    /**
     * A heading for a wander: back toward home when it strays past its leash, otherwise anywhere, turned away from deep
     * water and Light Wards it can see ahead.
     */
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
            BlockPos ahead = BlockPos.containing(getX() + Math.cos(h) * 30, getY(), getZ() + Math.sin(h) * 30);
            if (!level.hasChunkAt(ahead)) continue;
            if (waterDepth(level, ahead.getX(), ahead.getZ()) > 14 || LightWards.near(level, ahead, 8)) continue;
            return h;
        }
        return Double.isNaN(heading) ? Math.atan2(back.z, back.x) : heading;
    }

    /** Blocks of water over the floor of a column. */
    static int waterDepth(ServerLevel level, int x, int z) {
        int floor = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z), depth = 0;
        var pos = new BlockPos.MutableBlockPos(x, floor, z);
        while (depth < 40 && level.getFluidState(pos).is(net.minecraft.tags.FluidTags.WATER)) {
            depth++;
            pos.move(0, 1, 0);
        }
        return depth;
    }

    /**
     * The ground its body stands on at (x, z): the natural ground (trees, buildings and water skipped) at its centre and
     * four points 10 blocks out, the highest of them less a block and a half, so its legs reach down over hummocks
     * rather than its belly ploughing the higher ground.
     */
    static double ground(ServerLevel level, double x, double z, double fallback) {
        double best = Double.NEGATIVE_INFINITY;
        for (int[] o : new int[][] {{0, 0}, {10, 0}, {-10, 0}, {0, 10}, {0, -10}}) {
            int px = Mth.floor(x) + o[0], pz = Mth.floor(z) + o[1];
            if (!level.hasChunkAt(new BlockPos(px, 0, pz))) continue;
            double y = natural(level, px, pz, level.getHeight(Heightmap.Types.OCEAN_FLOOR, px, pz));
            best = Math.max(best, o[0] == 0 && o[1] == 0 ? y : y - 1.5);
        }
        return best == Double.NEGATIVE_INFINITY ? fallback : best;
    }

    /** The top of the natural ground in a column, scanning down from {@code top} past what is built or grown. */
    static double natural(ServerLevel level, int x, int z, int top) {
        var pos = new BlockPos.MutableBlockPos(x, top - 1, z);
        int floor = Math.max(level.getMinY(), top - 48);
        while (pos.getY() > floor) {
            if (natural(level.getBlockState(pos))) return pos.getY() + 1;
            pos.move(0, -1, 0);
        }
        return top;
    }

    /** Ground the world was made of: the crab stands on it and never crushes it while walking. */
    static boolean natural(BlockState state) {
        return state.is(BlockTags.DIRT)
                || state.is(BlockTags.SAND)
                || state.is(BlockTags.BASE_STONE_OVERWORLD)
                || state.is(BlockTags.SUBSTRATE_OVERWORLD)
                || state.is(BlockTags.TERRACOTTA)
                || state.is(BlockTags.BADLANDS_TERRACOTTA)
                || state.is(BlockTags.ORES)
                || state.is(Blocks.GRAVEL)
                || state.is(Blocks.SANDSTONE)
                || state.is(Blocks.RED_SANDSTONE)
                || state.is(Blocks.SNOW_BLOCK)
                || state.is(Blocks.POWDER_SNOW)
                || state.is(Blocks.ICE)
                || state.is(Blocks.PACKED_ICE)
                || state.is(Blocks.BLUE_ICE)
                || state.is(Blocks.CLAY)
                || state.is(Blocks.CALCITE)
                || state.is(Blocks.DRIPSTONE_BLOCK)
                || state.is(Blocks.MAGMA_BLOCK)
                || state.is(Blocks.BEDROCK);
    }

    // ---------------------------------------------------------------- crushing

    /** Crushes what is built or grown in the space its body sweeps: a disc round it, up to its back. */
    private void crush(ServerLevel level) {
        if (!level.getGameRules().get(GameRules.MOB_GRIEFING)) return;
        int cx = getBlockX(), cy = Mth.floor(getY()), cz = getBlockZ(), crushed = 0;
        var pos = new BlockPos.MutableBlockPos();
        for (int dy = 0; dy <= CRUSH_HEIGHT && crushed < CRUSH_PER_PASS; dy++)
            for (int dx = -CRUSH_RADIUS; dx <= CRUSH_RADIUS && crushed < CRUSH_PER_PASS; dx++)
                for (int dz = -CRUSH_RADIUS; dz <= CRUSH_RADIUS && crushed < CRUSH_PER_PASS; dz++) {
                    if (dx * dx + dz * dz > CRUSH_RADIUS * CRUSH_RADIUS) continue;
                    pos.set(cx + dx, cy + dy, cz + dz);
                    if (smash(level, pos, false, crushed % 4 == 0)) crushed++;
                }
    }

    /**
     * Breaks one block for good, without drops (a container still spills what it held): anything but air, fluids,
     * blocks that cannot be broken and the Wither-proof, and natural ground unless {@code ground} is set.
     */
    static boolean smash(ServerLevel level, BlockPos pos, boolean ground, boolean show) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir()
                || state.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock
                || state.getDestroySpeed(level, pos) < 0
                || state.is(BlockTags.WITHER_IMMUNE)
                || !ground && natural(state)) return false;
        if (show) level.levelEvent(2001, pos, Block.getId(state));
        level.setBlock(pos, state.getFluidState().createLegacyBlock(), Block.UPDATE_ALL);
        return true;
    }

    // ---------------------------------------------------------------- leaving

    private void returnToSea(ServerLevel level) {
        // World bosses never speak (owner, 2026-12-14): announce its departure with a big splash only.
        level.sendParticles(ParticleTypes.SPLASH, getX(), getY() + 3, getZ(), 220, 14, 4, 14, .4);
        level.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 5, getZ(), 80, 12, 3, 12, .15);
        level.playSound(null, getX(), getY(), getZ(), SoundEvents.GENERIC_SPLASH, SoundSource.HOSTILE, 5f, .45f);
        level.playSound(null, getX(), getY(), getZ(), SoundEvents.ELDER_GUARDIAN_CURSE, SoundSource.HOSTILE, 4f, .5f);
        Bosses.untrack(this);
        discard();
    }

    @Override
    public boolean canBeCollidedWith(Entity other) {
        return false;
    }
}
