package lightborn;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/** The exceptional Book of Souls pages use bodies and attacks designed for companions. */
final class SoulCompanions {
    private SoulCompanions() {}

    static final String WITHER = "minecraft:wither",
            DRAGON = "minecraft:ender_dragon",
            GIANT = "minecraft:giant",
            SCRIBE = "lightborn:last_scribe";
    private static final DustParticleOptions INK = new DustParticleOptions(0x9977BD, .9f);
    private static final DustParticleOptions BREATH = new DustParticleOptions(0xBC6CF7, 1.15f);

    static Mob create(Souls.Page page, ServerLevel level) {
        var type = switch (page.id()) {
            case WITHER -> EntityTypes.WITHER_SKELETON;
            case DRAGON -> ModEntities.LIGHT_DRAGON;
            case GIANT -> ModEntities.GIANT_ZOMBIE;
            default -> page.type().get();
        };
        if (type == null) return null;
        var mob = VariantCompat.keepKind(type.create(level, EntitySpawnReason.MOB_SUMMONED));
        if (mob != null) {
            mob.setAttached(ModData.SOUL_KIND, page.id());
            configure(mob, page.id());
            mob.setHealth(mob.getMaxHealth());
        }
        return mob;
    }

    private static void configure(Mob mob, String kind) {
        switch (kind) {
            case WITHER -> mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(86);
            case GIANT -> mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
            case DRAGON -> {
                var dragon = (LightDragon) mob;
                dragon.role(LightDragon.SOUL_ROLE);
                dragon.size(.5);
                dragon.noPhysics = false;
                dragon.setPermanentlyInvulnerable(false);
                dragon.getAttribute(Attributes.MAX_HEALTH).setBaseValue(90);
            }
            case SCRIBE -> {
                mob.setNoAi(false);
                mob.setNoGravity(false);
            }
            default -> {}
        }
    }

    /**
     * Upgrade old bodies before they can tick. The roster follows the replacement UUID, and the conversion carries
     * over the old health fraction and rank.
     */
    static boolean onLoad(Mob mob, ServerLevel level) {
        String kind = mob.getAttached(ModData.SOUL_KIND);
        if (kind == null || mob.getAttached(ModData.THRALL_MASTER) == null) return false;
        boolean outdated = switch (kind) {
            case WITHER -> mob.getType() != EntityTypes.WITHER_SKELETON;
            case DRAGON -> mob.getType() != ModEntities.LIGHT_DRAGON;
            case GIANT -> mob.getType() != ModEntities.GIANT_ZOMBIE;
            default -> false;
        };
        if (!outdated) {
            configure(mob, kind);
            return false;
        }
        var replacement = create(Souls.page(kind), level);
        if (replacement == null) return false;
        replacement.snapTo(mob.getX(), mob.getY(), mob.getZ(), mob.getYRot(), mob.getXRot());
        if (mob.entityTags().contains(SummonSpells.MEND_TAG)) replacement.addTag(SummonSpells.MEND_TAG);
        var speed = mob.getAttribute(Attributes.MOVEMENT_SPEED);
        var newSpeed = replacement.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null && newSpeed != null && speed.hasModifier(Souls.SWIFT_DEAD))
            newSpeed.addOrReplacePermanentModifier(speed.getModifier(Souls.SWIFT_DEAD));
        SummonSpells.converted(mob, replacement);
        mob.discard();
        Scheduler.later(1, () -> level.addFreshEntity(replacement));
        return true;
    }

    static void followThroughAir(Mob mob, ServerPlayer owner, LivingEntity target) {
        if (!(mob instanceof LightDragon dragon) || dragon.role() != LightDragon.SOUL_ROLE) return;
        Vec3 perch =
                owner.position().add(0, 1.9, 0).subtract(owner.getLookAngle().multiply(2, 0, 2));
        if (target != null && mob.distanceTo(target) > 9) {
            Vec3 toward = target.position()
                    .subtract(owner.position())
                    .multiply(1, 0, 1)
                    .normalize();
            perch = owner.position().add(toward.scale(4)).add(0, 2, 0);
        }
        Vec3 delta = perch.subtract(mob.position());
        mob.move(MoverType.SELF, delta.scale(Math.min(.19, .36 / Math.max(.1, delta.length()))));
        Vec3 facing = target == null ? owner.getEyePosition() : SpellKit.chest(target);
        Vec3 direction = facing.subtract(mob.getEyePosition());
        float yaw = (float) Math.toDegrees(Math.atan2(direction.z, direction.x)) - 90;
        mob.setYRot(yaw);
        mob.setYHeadRot(yaw);
    }

    static void attack(Mob mob, LivingEntity target, long now) {
        if (target == null || !target.isAlive() || mob.distanceToSqr(target) > 11 * 11) return;
        String kind = mob.getAttached(ModData.SOUL_KIND);
        if (kind == null) return;
        int period = switch (kind) {
            case WITHER -> 30;
            case DRAGON -> 28;
            case SCRIBE -> 36;
            default -> 0;
        };
        if (period == 0 || now % period != 0 || !mob.hasLineOfSight(target)) return;
        var level = (ServerLevel) mob.level();
        boolean wither = kind.equals(WITHER), dragon = kind.equals(DRAGON);
        var source = level.damageSources().indirectMagic(mob, mob);
        if (WardCombat.prevents(target, source)) return;
        Vec3 from = SpellKit.chest(mob), to = SpellKit.chest(target);
        SpellKit.line(level, from, to, wither ? ParticleTypes.SMOKE : dragon ? BREATH : INK, .36);
        SpellKit.sound(
                level,
                from,
                wither
                        ? SoundEvents.WITHER_SHOOT
                        : dragon ? SoundEvents.ENDER_DRAGON_SHOOT : SoundEvents.ENCHANTMENT_TABLE_USE,
                .54f,
                1.12f);
        float damage = dragon ? 8 : wither ? 7 : 5;
        if (target.hurtServer(level, source, damage) && wither && target.isAlive())
            target.addEffect(new MobEffectInstance(MobEffects.WITHER, 50), mob);
    }
}
