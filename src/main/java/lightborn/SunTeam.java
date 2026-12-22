package lightborn;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * The Sun Chariot's horses and car, with its rider standing in it (owner, 2026-12-22: "you ride the chariot yourself").
 * As with {@link StaffFlight} the rider's own client steers, so it answers without lag: forward gallops where you look,
 * back reins in, the side keys swing the team wide, Space leaps. It climbs a block, and runs over water and lava. What
 * it does to monsters, its mana and its end are {@link SunChariot}'s. Never saved with the world.
 */
public final class SunTeam extends Entity {
    public static EntityType<SunTeam> TYPE;

    /** Ticks it takes to come up with the sun, and to fade once nobody holds the reins. */
    public static final int DAWN = 10, FADE = 14;
    /** How much faster it runs while the rider spurs it on. */
    static final double SPUR = 1.65;

    private static final double LEAP = .72, GRAVITY = .08;

    private static final EntityDataAccessor<Float> SPEED =
            SynchedEntityData.defineId(SunTeam.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> LEAVING =
            SynchedEntityData.defineId(SunTeam.class, EntityDataSerializers.BOOLEAN);

    /** Whether the rider holds the spur: set by their own client, and on the server by its word. */
    public boolean spurred;
    /** What the client draws from: how far the hooves have run, how far it leans uphill, and how long it has faded. */
    public float stride, strideO, tilt, tiltO;

    public int faded;
    private double pace;

    public SunTeam(EntityType<? extends SunTeam> type, Level level) {
        super(type, level);
        setNoGravity(true); // it falls by its own sums; a vehicle with gravity off is never taken for a floating cheat
    }

    static void init() {
        var key = ResourceKey.create(Registries.ENTITY_TYPE, ModItems.id("sun_chariot"));
        TYPE = Registry.register(
                BuiltInRegistries.ENTITY_TYPE,
                key,
                EntityType.Builder.<SunTeam>of(SunTeam::new, MobCategory.MISC)
                        .sized(1.5f, 2.7f)
                        .fireImmune() // and no noSave(): the game lets nobody ride a kind it never saves
                        .clientTrackingRange(10)
                        .updateInterval(1)
                        .build(key));
        SunChariot.initReins();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(SPEED, SunChariot.SPEED);
        b.define(LEAVING, false);
    }

    void setSpeed(double speed) {
        entityData.set(SPEED, (float) speed);
    }

    void leave() {
        entityData.set(LEAVING, true);
    }

    /** The way it faces, flat. */
    Vec3 way() {
        double yaw = Math.toRadians(getYRot());
        return new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
    }

    static float yawOf(Vec3 way) {
        return (float) Math.toDegrees(Math.atan2(-way.x, way.z));
    }

    // ---------------------------------------------------------------- running

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide()) {
            // The game writes a rider's mount into the rider's own file, whatever shouldBeSaved says: one that comes
            // back that way has no spell behind it.
            if (SpellShow.running(SunChariot.class).stream().noneMatch(ride -> ride.team() == this)) {
                if (getFirstPassenger() instanceof ServerPlayer p) SunChariot.onDisconnect(p);
                discard();
            }
            return;
        }
        if (isLocalInstanceAuthoritative() && getControllingPassenger() instanceof Player rider) {
            double forward = rider.zza;
            double top = entityData.get(SPEED) * (spurred ? SPUR : 1);
            run(rider.getYRot() - rider.xxa * 38, forward > 0 ? top : forward < 0 ? -.22 : 0, rider.isJumping());
        }
        if (entityData.get(LEAVING)) faded++;
        double dx = getX() - xo, dy = getY() - yo, dz = getZ() - zo, gone = Math.sqrt(dx * dx + dz * dz);
        strideO = stride;
        stride += (float) (dx * way().x + dz * way().z < 0 ? -gone : gone);
        tiltO = tilt;
        tilt += ((gone < .05 ? 0 : (float) Mth.clamp(Math.atan2(dy, gone), -.5, .5) * .55f) - tilt) * .3f;
    }

    /** One tick's running: it swings round toward {@code yaw} as a team does, and gathers speed toward {@code goal}. */
    void run(float yaw, double goal, boolean leap) {
        setYRot(Mth.approachDegrees(getYRot(), yaw, 11));
        pace += (goal - pace) * (Math.abs(goal) > Math.abs(pace) ? .13 : .18);
        if (Math.abs(pace) < .005) pace = 0;
        double fall = getDeltaMovement().y;
        boolean sunk = !level().getFluidState(blockPosition()).isEmpty();
        boolean afloat = !level().getFluidState(BlockPos.containing(getX(), getY() - .1, getZ()))
                .isEmpty();
        if (sunk) fall = .3;
        else if (onGround() || afloat && fall <= 0) fall = leap ? LEAP : afloat ? 0 : -GRAVITY;
        else fall = (fall - GRAVITY) * .98;
        double x = getX(), z = getZ();
        setDeltaMovement(way().scale(pace).add(0, fall, 0));
        move(MoverType.SELF, getDeltaMovement());
        resetFallDistance();
        // Stopped short by a wall: it starts again from what it managed.
        double managed = Math.hypot(getX() - x, getZ() - z);
        if (horizontalCollision && managed < Math.abs(pace)) pace = Math.copySign(managed, pace);
    }

    @Override
    public float maxUpStep() {
        return 1.6f;
    }

    // ---------------------------------------------------------------- the rider

    @Override
    public LivingEntity getControllingPassenger() {
        return getFirstPassenger() instanceof Player p ? p : null;
    }

    /** Standing on the car's floor (a rider's own seat height, .6, is taken off again). */
    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions size, float scale) {
        return new Vec3(0, 1.45, 0);
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        return passenger.position();
    }

    @Override
    public boolean causeFallDamage(double distance, float multiplier, DamageSource source) {
        return false; // nor its rider's
    }

    @Override
    protected InterpolationHandler createInterpolationHandler() {
        return LinearInterpolationHandler.create(this, 3);
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {}

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {}
}
