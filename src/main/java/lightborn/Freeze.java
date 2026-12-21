package lightborn;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Frozen solid (owner, 2026-11-18): what Frost Nova hits turns into a block of ice for a few seconds. Inside, its mind
 * stops: it cannot walk, turn, target or strike, a bow is never drawn and a creeper's fuse winds back. This is the path
 * vanilla takes for an immobile mob ({@code LivingEntity.isImmobile}, hooked in LivingEntityMixin), so the nova's
 * knockback and gravity still carry it: it slides back as an ice block and stays where it lands. A clear ice block its
 * own size rides on it (a passenger, so the two are drawn together), and it can still be hurt. When the time is up, or it dies, the ice shatters.
 * <p>
 * Most spells root bosses and giants ({@link Cage#mighty}); Ice Crystal also freezes them solid; a caged
 * creature is already held. Frozen creatures live in memory only: one saved mid-freeze wakes when it loads.
 * <p>
 * Turned to stone (Gorgon's Aegis, 2026-12-22) is the same hold in another shell: a cracked stone crust the creature
 * still shows through, which crumbles instead of shattering.
 */
public final class Freeze {
    private Freeze() {}

    /** {@code crumbled} is null for ice; a stone crust runs it as it falls away. */
    private record Ice(Mob mob, long until, Display block, Runnable crumbled) {}

    private static final Map<Mob, Ice> FROZEN = new LinkedHashMap<>();

    public static boolean frozen(Entity e) {
        return e instanceof Mob m && FROZEN.containsKey(m);
    }

    /** Freezes {@code e} solid for {@code ticks} (a longer freeze already on it stands); a giant is only rooted. */
    static void freeze(ServerLevel level, ServerPlayer by, LivingEntity e, int ticks) {
        freeze(level, by, e, ticks, false);
    }

    /** Turns {@code e} to stone for {@code ticks}, then runs {@code crumbled}; what is too mighty is only rooted. */
    static void petrify(ServerLevel level, ServerPlayer by, LivingEntity e, int ticks, Runnable crumbled) {
        hold(level, by, e, ticks, false, crumbled);
    }

    static void freeze(ServerLevel level, ServerPlayer by, LivingEntity e, int ticks, boolean includeMighty) {
        hold(level, by, e, ticks, includeMighty, null);
    }

    private static void hold(
            ServerLevel level, ServerPlayer by, LivingEntity e, int ticks, boolean includeMighty, Runnable crumbled) {
        if (!(e instanceof Mob m) || !includeMighty && Cage.mighty(m) || Cage.caged(m)) {
            Perks.root(e, by, ticks);
            return;
        }
        long until = level.getGameTime() + ticks;
        var old = FROZEN.get(m);
        if (old != null) {
            if (until > old.until()) FROZEN.put(m, new Ice(m, until, old.block(), old.crumbled()));
            return;
        }
        if (m instanceof Creeper c) c.setSwellDir(-1); // its swell goal will not run to keep the fuse burning
        m.getNavigation().stop();
        float w = m.getBbWidth() + .7f, h = m.getBbHeight() + .25f; // wide enough for arms held out
        Display block = null;
        Display d;
        if (crumbled != null) d = block = SpellKit.effectItem(level, m.position(), Items.STONE, "stone_crust");
        else {
            var ice = EntityTypes.BLOCK_DISPLAY.create(level, EntitySpawnReason.COMMAND);
            if (ice != null) {
                ice.setBlockState(Blocks.ICE.defaultBlockState());
                block = SpellKit.track(level, ice, m.position());
            }
            d = ice;
        }
        if (d != null) {
            // The ice rides its creature: the client then draws both from one position every frame. A block set to
            // follow it instead runs ahead while it flies, since a mob's own drawn position trails the server's.
            var seat = Vec3.ZERO;
            if (d.startRiding(m, true, false)) {
                m.positionRider(d);
                seat = d.position().subtract(m.position());
            }
            // A block is drawn from its corner, an item model from its middle.
            double side = crumbled == null ? -w / 2 : 0, foot = crumbled == null ? -.1 : h / 2 - .1;
            d.setTransformation(new com.mojang.math.Transformation(
                    new Vector3f((float) (side - seat.x), (float) (foot - seat.y), (float) (side - seat.z)),
                    new Quaternionf(),
                    new Vector3f(w, h, w),
                    new Quaternionf()));
        }
        FROZEN.put(m, new Ice(m, until, block, crumbled));
        var sound = crumbled == null ? SoundEvents.GLASS_PLACE : SoundEvents.STONE_PLACE;
        level.playSound(
                null, m.getX(), m.getY(), m.getZ(), sound, SoundSource.PLAYERS, .9f, crumbled == null ? 1.5f : .6f);
    }

    /** Each server tick: the ice follows its creature, and shatters when the time is up or the creature dies. */
    static void tick(MinecraftServer server) {
        if (FROZEN.isEmpty()) return;
        for (var ice : List.copyOf(FROZEN.values())) {
            Mob m = ice.mob();
            if (m.isRemoved() || !(m.level() instanceof ServerLevel level)) {
                thaw(ice, false);
                continue;
            }
            if (!m.isAlive() || level.getGameTime() >= ice.until()) {
                thaw(ice, true);
                continue;
            }
            var block = ice.block(); // rides along; only a creature that refused the rider is followed by hand
            if (block != null && !block.isPassenger() && block.level() == level)
                block.setPos(m.getX(), m.getY(), m.getZ());
        }
    }

    /** Ends a freeze now, if {@code m} is frozen (tests). */
    static void thaw(Mob m) {
        var ice = FROZEN.get(m);
        if (ice != null) thaw(ice, false);
    }

    private static void thaw(Ice ice, boolean shatter) {
        FROZEN.remove(ice.mob());
        SpellKit.drop(ice.block());
        Mob m = ice.mob();
        if (!shatter || !(m.level() instanceof ServerLevel level)) return;
        boolean stone = ice.crumbled() != null;
        var sound = stone ? SoundEvents.STONE_BREAK : SoundEvents.GLASS_BREAK;
        level.playSound(null, m.getX(), m.getY(), m.getZ(), sound, SoundSource.PLAYERS, 1f, stone ? .8f : 1.3f);
        level.sendParticles(
                new BlockParticleOption(ParticleTypes.BLOCK, (stone ? Blocks.STONE : Blocks.ICE).defaultBlockState()),
                m.getX(),
                m.getY() + m.getBbHeight() / 2,
                m.getZ(),
                30,
                m.getBbWidth() / 2,
                m.getBbHeight() / 3,
                m.getBbWidth() / 2,
                .15);
        if (stone) ice.crumbled().run();
    }
}
