package lightborn;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * Pegasus, who comes to the {@link Relics#BRIDLE}: the reward for all five relics. He swoops out of the sky and takes you
 * on his back where you stand, or fall. As with {@link SunTeam} the rider's own client steers, so he answers at once: he
 * gallops where you look, Space lifts him off, and in the air he flies where you look, up and down too; Space climbs, and
 * with no key held he hovers. Coming down on the ground he runs on. Whoever slips off in the air falls softly. He goes
 * when nobody rides him, and is never saved.
 */
public final class Pegasus extends Entity {
    public static EntityType<Pegasus> TYPE;

    static final double GALLOP = .52, FLIGHT = .95;
    private static final double GRAVITY = .08;
    /** Who has called him, and the one that came. */
    private static final Map<UUID, Pegasus> CALLED = new HashMap<>();

    /** What the client draws from: how far his hooves have run, how open his wings are, and how his nose points. */
    public float stride, strideO, wings, wingsO, nose, noseO;

    /** Ticks from the sky to the one who called. */
    static final int SWOOP = 26;

    private boolean flying;
    private int alone, coming;
    private Vec3 from;
    private ServerPlayer caller;

    public Pegasus(EntityType<? extends Pegasus> type, Level level) {
        super(type, level);
        setNoGravity(true); // his own sums, and a vehicle with gravity off is never taken for a floating cheat
    }

    static void init() {
        var key = ResourceKey.create(Registries.ENTITY_TYPE, ModItems.id("pegasus"));
        TYPE = Registry.register(
                BuiltInRegistries.ENTITY_TYPE,
                key,
                EntityType.Builder.<Pegasus>of(Pegasus::new, MobCategory.MISC)
                        .sized(1.3f, 1.7f)
                        .fireImmune() // and no noSave(): the game lets nobody ride a kind it never saves
                        .clientTrackingRange(10)
                        .updateInterval(1)
                        .build(key));
    }

    /** The golden bridle: right-click and he is there, under you. */
    static final class Bridle extends Item {
        Bridle(Properties props) {
            super(props);
        }

        @Override
        public InteractionResult use(Level level, Player p, InteractionHand hand) {
            if (hand != InteractionHand.MAIN_HAND
                    || p.isPassenger()
                    || p.getCooldowns().isOnCooldown(p.getItemInHand(hand))) return InteractionResult.PASS;
            if (p instanceof ServerPlayer sp && call(sp) != null)
                p.getCooldowns().addCooldown(p.getItemInHand(hand), 60);
            return InteractionResult.SUCCESS;
        }
    }

    static Pegasus call(ServerPlayer p) {
        var old = CALLED.remove(p.getUUID());
        if (old != null) old.discard();
        var level = p.level();
        if (level.getBiome(p.blockPosition()).is(CrystalCastle::ours)) {
            SpellKit.say(p, "He cannot hear you inside the castle");
            return null;
        }
        var horse = new Pegasus(TYPE, level);
        horse.snapTo(p.getX(), p.getY(), p.getZ(), p.getYRot(), 0);
        if (!level.noCollision(horse, horse.getBoundingBox().deflate(.05))) {
            SpellKit.say(p, "Pegasus needs more room");
            return null;
        }
        // Out of the sky behind the caller's shoulder, down in a bow.
        horse.caller = p;
        horse.coming = SWOOP;
        horse.from = p.position().add(horse.way().scale(-17)).add(horse.way().z * 6, 15, -horse.way().x * 6);
        horse.snapTo(horse.from.x, horse.from.y, horse.from.z, p.getYRot(), 0);
        CALLED.put(p.getUUID(), horse);
        level.addFreshEntity(horse);
        level.playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.2f, 1.3f);
        level.playSound(null, p.blockPosition(), SoundEvents.HORSE_ANGRY, SoundSource.PLAYERS, .8f, 1.2f);
        return horse;
    }

    /** One tick of the way down; at its end the caller sits on his back, however far they have run or fallen since. */
    private void swoop() {
        if (caller == null
                || !caller.isAlive()
                || caller.hasDisconnected()
                || caller.level() != level()
                || caller.isPassenger()) {
            leave();
            return;
        }
        var level = (ServerLevel) level();
        coming--;
        double k = 1 - coming / (double) SWOOP;
        // Fast first, then he reins himself in; the bow swings out to the side.
        double t = 1 - (1 - k) * (1 - k), side = Math.sin(k * Math.PI) * 4;
        Vec3 to = caller.position(), at = from.lerp(to, t).add(way().z * side, 0, -way().x * side);
        Vec3 gone = at.subtract(position());
        if (gone.horizontalDistanceSqr() > .01) setYRot(SunTeam.yawOf(gone));
        setPos(at);
        level.sendParticles(ParticleTypes.END_ROD, at.x, at.y + 1, at.z, 5, .5, .4, .5, .02);
        level.sendParticles(ParticleTypes.CLOUD, at.x, at.y + .6, at.z, 2, .4, .2, .4, .01);
        if (coming > 0) return;
        snapTo(to.x, to.y, to.z, caller.getYRot(), 0);
        caller.startRiding(this, true, true);
        caller.resetFallDistance();
        level.sendParticles(ParticleTypes.CLOUD, to.x, to.y + .3, to.z, 30, .9, .2, .9, .05);
        level.sendParticles(ParticleTypes.END_ROD, to.x, to.y + 1.2, to.z, 30, 1.1, .8, 1.1, .08);
        level.playSound(null, blockPosition(), SoundEvents.HORSE_GALLOP, SoundSource.PLAYERS, 1, 1.1f);
        SpellKit.say(caller, "Jump to take off. Fly where you look");
        caller = null;
    }

    private void leave() {
        CALLED.values().remove(this);
        ((ServerLevel) level()).sendParticles(ParticleTypes.END_ROD, getX(), getY() + 1, getZ(), 40, .8, .7, .8, .08);
        discard();
    }

    /** Before the rider is saved: the game would write their mount into their own file. */
    static void onDisconnect(ServerPlayer p) {
        var horse = CALLED.remove(p.getUUID());
        if (horse == null) return;
        if (p.getVehicle() == horse) p.stopRiding();
        horse.discard();
    }

    static void clear() {
        for (var h : java.util.List.copyOf(CALLED.values())) h.discard();
        CALLED.clear();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {}

    Vec3 way() {
        double yaw = Math.toRadians(getYRot());
        return new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
    }

    /** Whether there is only air under him. */
    public boolean aloft() {
        return level().noCollision(this, getBoundingBox().move(0, -.45, 0));
    }

    // ---------------------------------------------------------------- moving

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide()) {
            // The game writes a rider's mount into the rider's own file: one that comes back that way was called by
            // nobody.
            if (!CALLED.containsValue(this)) {
                discard();
                return;
            }
            if (coming > 0) {
                swoop();
                return;
            }
            alone = isVehicle() ? 0 : alone + 1;
            if (alone > 30) leave();
            else if (aloft() && tickCount % 9 == 0)
                level().playSound(null, blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.PLAYERS, .5f, 1.5f);
            return;
        }
        if (isLocalInstanceAuthoritative() && getControllingPassenger() instanceof Player rider)
            steer(rider.getYRot() - rider.xxa * 30, rider.getXRot(), rider.zza, rider.isJumping());
        double dx = getX() - xo, dy = getY() - yo, dz = getZ() - zo, gone = Math.sqrt(dx * dx + dz * dz);
        boolean up = aloft();
        strideO = stride;
        stride += (float) gone;
        wingsO = wings;
        wings += ((up ? 1 : 0) - wings) * .2f;
        noseO = nose;
        float to = up && gone > .05 ? (float) Mth.clamp(Math.atan2(dy, gone), -.7, .7) * .7f : 0;
        nose += (to - nose) * .2f;
        if (up && tickCount % 3 == 0)
            level().addParticle(ParticleTypes.END_ROD, getRandomX(1), getY() + .6, getRandomZ(1), 0, -.02, 0);
    }

    /** One tick at the rider's word. */
    void steer(float yaw, float pitch, double forward, boolean jump) {
        setYRot(Mth.approachDegrees(getYRot(), yaw, flying ? 9 : 14));
        Vec3 v = getDeltaMovement();
        if (!flying
                && jump
                && (onGround() || !level().getFluidState(blockPosition()).isEmpty())) {
            flying = true;
            v = new Vec3(v.x, .62, v.z);
        } else if (flying) {
            double down = Math.toRadians(Mth.clamp(pitch, -60, 60));
            Vec3 goal = forward > 0
                    ? way().scale(Math.cos(down) * FLIGHT).add(0, -Math.sin(down) * FLIGHT, 0)
                    : forward < 0 ? way().scale(-.18) : Vec3.ZERO;
            if (jump) goal = goal.add(0, .42, 0);
            v = v.lerp(goal, forward > 0 ? .1 : .14);
        } else {
            double pace = forward > 0 ? GALLOP : forward < 0 ? -.18 : 0;
            Vec3 flat = new Vec3(v.x, 0, v.z).lerp(way().scale(pace), .2);
            boolean wet = !level().getFluidState(blockPosition()).isEmpty();
            v = flat.add(0, wet ? .12 : onGround() ? -GRAVITY : (v.y - GRAVITY) * .98, 0);
            if (!onGround() && v.y < -.5) flying = true; // Off a cliff he opens his wings by himself.
        }
        setDeltaMovement(v);
        move(MoverType.SELF, v);
        resetFallDistance();
        if (flying && onGround() && v.y <= .05) flying = false;
        if (horizontalCollision) setDeltaMovement(getDeltaMovement().multiply(.4, 1, .4));
    }

    @Override
    public float maxUpStep() {
        return 1.2f;
    }

    // ---------------------------------------------------------------- the rider

    @Override
    public LivingEntity getControllingPassenger() {
        return getFirstPassenger() instanceof Player p ? p : null;
    }

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions size, float scale) {
        return new Vec3(0, 1.62, 0);
    }

    @Override
    protected void removePassenger(Entity passenger) {
        super.removePassenger(passenger);
        if (passenger instanceof ServerPlayer p && p.isAlive() && aloft())
            p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 300, 0, false, false, true));
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        return position().add(0, .1, 0);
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
