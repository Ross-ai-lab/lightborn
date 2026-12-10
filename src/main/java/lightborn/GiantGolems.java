package lightborn;

import static lightborn.SpellKit.*;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;

/** An equipped Giant Golem tome has one companion slot of its own. */
public final class GiantGolems {
    private GiantGolems() {}

    static final double SCALE = 2;
    private static final int SLAM_PERIOD = 80;
    private static final DustParticleOptions GLOW = new DustParticleOptions(0xFFE7A8, 1.6f);

    record Bond(UUID owner, double damage, double radius, boolean guardian, boolean ironWill, boolean retuned) {
        static final Codec<Bond> CODEC = RecordCodecBuilder.create(i -> i.group(
                        UUIDUtil.CODEC.fieldOf("owner").forGetter(Bond::owner),
                        Codec.DOUBLE.fieldOf("damage").forGetter(Bond::damage),
                        Codec.DOUBLE.fieldOf("radius").forGetter(Bond::radius),
                        Codec.BOOL.fieldOf("guardian").forGetter(Bond::guardian),
                        Codec.BOOL.fieldOf("iron_will").forGetter(Bond::ironWill),
                        Codec.BOOL.optionalFieldOf("retuned", false).forGetter(Bond::retuned))
                .apply(i, Bond::new));
    }

    private record Active(IronGolem mob, SummonSpells.Thrall master, CastContext.Cast cast) {}

    private static final Map<UUID, Active> LOADED = new HashMap<>();

    public static boolean isBound(Entity entity) {
        return entity != null && entity.getAttached(ModData.GOLEM_BOND) != null;
    }

    static ServerPlayer owner(Entity entity) {
        if (!isBound(entity)) return null;
        var active = LOADED.get(entity.getUUID());
        if (active != null && active.mob() == entity)
            return active.master().owner(entity.level().getServer());
        var server = entity.level().getServer();
        return server == null
                ? null
                : server.getPlayerList()
                        .getPlayer(entity.getAttached(ModData.GOLEM_BOND).owner());
    }

    static boolean onLoad(IronGolem golem, ServerLevel level) {
        var bond = golem.getAttached(ModData.GOLEM_BOND);
        if (bond == null) return false;
        if (!bond.retuned()) {
            bond = new Bond(bond.owner(), bond.damage() * .5, bond.radius(), bond.guardian(), bond.ironWill(), true);
            golem.setAttached(ModData.GOLEM_BOND, bond);
            golem.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(bond.damage());
        }
        var owner = level.getServer().getPlayerList().getPlayer(bond.owner());
        if (owner != null && !valid(owner, golem)) {
            golem.discard();
            return true;
        }
        LOADED.put(golem.getUUID(), new Active(golem, new SummonSpells.Thrall(bond.owner(), owner), null));
        return true;
    }

    static boolean cast(ServerLevel level, ServerPlayer p, double damage) {
        if (Spellstone.armed(p, Spell.COLOSSUS).isEmpty()) return false;
        var previous = p.getAttached(ModData.BOUND_GOLEM);
        var prior = previous == null ? null : LOADED.get(previous);
        boolean recall = prior != null && prior.mob().isAlive() && prior.mob().level() == level;
        var golem = recall ? prior.mob() : EntityTypes.IRON_GOLEM.create(level, EntitySpawnReason.MOB_SUMMONED);
        if (golem == null) return false;
        if (!recall) {
            golem.setPlayerCreated(true);
            golem.setPersistenceRequired();
            golem.getAttribute(Attributes.SCALE).setBaseValue(SCALE);
            golem.refreshDimensions();
        }
        Vec3 spot = safeSpot(level, p, golem);
        if (spot == null) {
            if (!recall) golem.discard();
            say(p, "No room for the Giant Golem to rise here");
            return false;
        }

        golem.snapTo(spot.x, spot.y, spot.z, p.getYRot(), 0);
        golem.setYHeadRot(p.getYRot());
        golem.setTarget(null);
        golem.getNavigation().stop();
        golem.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(damage);
        golem.getAttribute(Attributes.MAX_HEALTH)
                .setBaseValue(SpellUpgrades.perk(p, Spell.COLOSSUS, "Reinforced Core") ? 250 : 200);
        golem.setHealth(golem.getMaxHealth());
        golem.removeEffect(MobEffects.SPEED);
        golem.removeEffect(MobEffects.RESISTANCE);
        if (SpellUpgrades.perk(p, Spell.COLOSSUS, "Swift Golem"))
            golem.addEffect(
                    new MobEffectInstance(MobEffects.SPEED, MobEffectInstance.INFINITE_DURATION, 1, false, false));
        if (SpellUpgrades.perk(p, Spell.COLOSSUS, "Stoneheart"))
            golem.addEffect(
                    new MobEffectInstance(MobEffects.RESISTANCE, MobEffectInstance.INFINITE_DURATION, 1, false, false));
        var bond = new Bond(
                p.getUUID(),
                damage,
                SpellUpgrades.perk(p, Spell.COLOSSUS, "Earthshaker") ? 8 : 4,
                SpellUpgrades.perk(p, Spell.COLOSSUS, "Guardian"),
                SpellUpgrades.perk(p, Spell.COLOSSUS, "Iron Will"),
                true);
        golem.setAttached(ModData.GOLEM_BOND, bond);
        SummonSpells.mark(golem);
        p.setAttached(ModData.BOUND_GOLEM, golem.getUUID());
        if (!recall && !level.addFreshEntity(golem)) {
            if (previous == null) p.removeAttached(ModData.BOUND_GOLEM);
            else p.setAttached(ModData.BOUND_GOLEM, previous);
            golem.discard();
            return false;
        }
        if (prior != null && prior.mob() != golem) discard(prior.mob());
        LOADED.put(
                golem.getUUID(), new Active(golem, new SummonSpells.Thrall(p.getUUID(), p), CastContext.elemental()));
        level.sendParticles(ParticleTypes.END_ROD, spot.x, spot.y + golem.getBbHeight() / 2, spot.z, 50, 1, 2, 1, .08);
        sound(level, spot, SoundEvents.IRON_GOLEM_REPAIR, 1.6f, .5f);
        sound(level, spot, SoundEvents.ANVIL_LAND, .8f, .5f);
        return true;
    }

    private static Vec3 safeSpot(ServerLevel level, ServerPlayer p, IronGolem golem) {
        Vec3 look = p.getLookAngle().multiply(1, 0, 1);
        look = look.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : look.normalize();
        for (Vec3 direction : List.of(look, look.scale(-1), look.yRot(1.57f), look.yRot(-1.57f))) {
            var at = p.position().add(direction.scale(3.5));
            Vec3 spot = floor(level, at.add(0, 1, 0), 4);
            var bounds = golem.getBoundingBox().move(spot.subtract(golem.position()));
            if (!level.getBlockCollisions(golem, bounds).iterator().hasNext()
                    && !level.containsAnyLiquid(bounds)
                    && level.getWorldBorder().isWithinBounds(BlockPos.containing(spot))) return spot;
        }
        return null;
    }

    private static boolean valid(ServerPlayer owner, IronGolem golem) {
        return golem.getUUID().equals(owner.getAttached(ModData.BOUND_GOLEM))
                && !Spellstone.armed(owner, Spell.COLOSSUS).isEmpty();
    }

    static void dismissUnequipped(ServerPlayer owner) {
        var id = owner.getAttached(ModData.BOUND_GOLEM);
        if (id != null && Spellstone.armed(owner, Spell.COLOSSUS).isEmpty()) {
            owner.removeAttached(ModData.BOUND_GOLEM);
            var active = LOADED.get(id);
            if (active != null) discard(active.mob());
        }
    }

    static void died(Entity entity) {
        var owner = owner(entity);
        if (owner != null && entity.getUUID().equals(owner.getAttached(ModData.BOUND_GOLEM)))
            owner.removeAttached(ModData.BOUND_GOLEM);
    }

    static void tick(MinecraftServer server) {
        for (var p : server.getPlayerList().getPlayers()) dismissUnequipped(p);
        for (var it = LOADED.values().iterator(); it.hasNext(); ) {
            var active = it.next();
            var golem = active.mob();
            if (golem.isRemoved() || !golem.isAlive()) {
                it.remove();
                continue;
            }
            var p = active.master().owner(server);
            if (p != null && !valid(p, golem)) {
                discard(golem);
                it.remove();
                continue;
            }
            if (p == null || !p.isAlive() || p.level() != golem.level()) {
                golem.setTarget(null);
                golem.getNavigation().stop();
                continue;
            }
            var level = p.level();
            var bond = golem.getAttached(ModData.GOLEM_BOND);
            int tick = golem.tickCount;
            if (tick % 5 == 0) {
                var at = chest(golem);
                level.sendParticles(GLOW, at.x, at.y, at.z, 3, .9, 1.4, .9, 0);
            }
            if (tick % 10 == 0) follow(level, p, golem);
            if (tick % 20 == 0) {
                if (bond.ironWill())
                    p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 30, 0, false, false, true));
                if (bond.guardian())
                    for (var mob : level.getEntitiesOfClass(
                            Mob.class,
                            p.getBoundingBox().inflate(12),
                            m -> m instanceof Enemy && m.getTarget() == p && !mighty(m))) mob.setTarget(golem);
            }
            if (tick % SLAM_PERIOD == 0) slam(level, p, golem, bond, active.cast());
        }
    }

    private static void follow(ServerLevel level, ServerPlayer p, IronGolem golem) {
        double distance = golem.distanceTo(p);
        var target = golem.getTarget();
        if (target != null
                && (!(target instanceof Enemy)
                        || !Spells.canHitDirect(p, target)
                        || target.distanceTo(p) > SummonSpells.THRALL_LEASH)) golem.setTarget(null);
        if (distance > SummonSpells.THRALL_LEASH) {
            Vec3 spot = safeSpot(level, p, golem);
            if (spot != null) {
                golem.snapTo(spot.x, spot.y, spot.z, p.getYRot(), 0);
                golem.setTarget(null);
                golem.getNavigation().stop();
            }
        }
        if (golem.getTarget() == null) {
            var enemy = SummonSpells.nearestMonster(p, golem.position(), SummonSpells.THRALL_SEEK, golem);
            if (enemy != null && enemy.distanceTo(p) <= SummonSpells.THRALL_LEASH) golem.setTarget(enemy);
            else if (distance > 6) golem.getNavigation().moveTo(p, 1.1);
        }
    }

    private static void slam(ServerLevel level, ServerPlayer p, IronGolem golem, Bond bond, CastContext.Cast cast) {
        var near = Perks.nearestMonsters(p, null, golem.position(), bond.radius(), 16);
        if (near.isEmpty()) return;
        for (var enemy : near) {
            Spells.hit(p, enemy, bond.damage() * .5, Spell.COLOSSUS, cast);
            throwFrom(enemy, golem.position(), 1.2, .55);
        }
        for (double r = 1; r <= bond.radius(); r++)
            Spells.ring(
                    level,
                    golem.position().add(0, .15, 0),
                    r,
                    new BlockParticleOption(
                            ParticleTypes.BLOCK,
                            level.getBlockState(golem.blockPosition().below())));
        level.sendParticles(ParticleTypes.EXPLOSION, golem.getX(), golem.getY() + .3, golem.getZ(), 2, 1, 0, 1, 0);
        sound(level, golem.position(), SoundEvents.IRON_GOLEM_ATTACK, 1.6f, .5f);
        sound(level, golem.position(), SoundEvents.GENERIC_EXPLODE.value(), .6f, .7f);
    }

    private static void discard(IronGolem golem) {
        if (golem.isRemoved()) return;
        var level = (ServerLevel) golem.level();
        level.sendParticles(ParticleTypes.END_ROD, golem.getX(), chest(golem).y, golem.getZ(), 40, 1, 2, 1, .05);
        sound(level, golem.position(), SoundEvents.IRON_GOLEM_DEATH, 1f, .6f);
        golem.discard();
    }

    static void clear() {
        LOADED.clear();
    }

    static int live() {
        return LOADED.size();
    }
}
