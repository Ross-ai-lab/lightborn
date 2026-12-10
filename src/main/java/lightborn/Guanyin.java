package lightborn;

import static lightborn.Spell.GUANYIN;
import static lightborn.SpellUpgrades.Stat.*;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A held Light channel. The player stays on the mark while the guardian aims with their gaze. */
public final class Guanyin {
    private Guanyin() {}

    private static final AttachmentType<Boolean> LOCK = AttachmentRegistry.create(
            ModData.id("guanyin_channel"),
            builder -> builder.syncWith(ByteBufCodecs.BOOL, AttachmentSyncPredicate.targetOnly()));
    private static final Map<ServerPlayer, Channel> CHANNELS = new IdentityHashMap<>();
    /** Ticks before the first palm; the spell bench steps back far enough to finish it. */
    static final int WINDUP = 60;

    private static final int KEY_TIMEOUT = 12;
    static final int STRIKE_TICKS = 4, RECOVERY_TICKS = 6;
    static final int UPKEEP_PER_SECOND = 5, PALM_MANA = 2;
    static final DustParticleOptions GOLD = new DustParticleOptions(0xFFCF56, 1.25f);
    static final DustParticleOptions WHITE_GOLD = new DustParticleOptions(0xFFF4B5, 1.45f);

    public static boolean locked(Entity entity) {
        return entity instanceof net.minecraft.world.entity.player.Player
                && Boolean.TRUE.equals(entity.getAttached(LOCK));
    }

    static boolean start(ServerPlayer player, double damage) {
        if (player.isPassenger() || FormSpells.spiritSight(player) || ChestTravel.flying(player)) return false;
        float discount = (float) LightGearPerks.staffManaMultiplier(player.getMainHandItem());
        float upkeep = (SpellUpgrades.perk(player, GUANYIN, "Steady Prayer") ? 4 : UPKEEP_PER_SECOND) * discount / 20f;
        if (Progression.mana(player) < upkeep) {
            player.sendOverlayMessage(
                    Component.literal("Guanyin needs mana to channel.").withStyle(ChatFormatting.GOLD));
            return false;
        }
        Channel channel = new Channel(player, damage, upkeep, discount);
        CHANNELS.put(player, channel);
        player.setAttached(LOCK, true);
        player.stopFallFlying();
        SpellKit.pushPlayer(player, Vec3.ZERO);
        SpellKit.sound(channel.level, channel.mark, SoundEvents.BEACON_ACTIVATE, 1.45f, .72f);
        return true;
    }

    static void bindKey(ServerPlayer player, int slot) {
        Channel channel = CHANNELS.get(player);
        if (channel != null) channel.slot = slot;
    }

    static void keepKey(ServerPlayer player, int slot) {
        Channel channel = CHANNELS.get(player);
        if (channel != null && channel.slot == slot) channel.lastHeld = channel.age;
    }

    static void release(ServerPlayer player, int slot) {
        Channel channel = CHANNELS.get(player);
        if (channel != null && channel.slot == slot) {
            CHANNELS.remove(player);
            channel.close();
        }
    }

    static void tick() {
        var entries = CHANNELS.values().iterator();
        while (entries.hasNext()) {
            Channel channel = entries.next();
            if (channel.tick()) {
                entries.remove();
                channel.close();
            }
        }
    }

    static void clear() {
        CHANNELS.values().forEach(Channel::close);
        CHANNELS.clear();
    }

    record Palm(long launch, Vec3 point) {}

    private static final class Channel {
        final ServerPlayer player;
        final ServerLevel level;
        final Vec3 mark;
        final double damage, reach, radius;
        final int rampTicks, shortestInterval;
        final float upkeep, palmMana;
        final boolean slow, heal;
        final CastContext.Cast cast;
        final GuanyinFigure figure;
        final Palm[] palms = new Palm[GuanyinFigure.ARMS];
        long age, lastHeld, nextStrike = WINDUP, nextHeal, nextImpactFx, nextSweepFx;
        int slot, nextArm;

        Channel(ServerPlayer player, double damage, float upkeep, float discount) {
            this.player = player;
            level = player.level();
            mark = player.position();
            this.damage = damage;
            reach = SpellUpgrades.scale(GUANYIN, REACH, 18);
            radius = SpellUpgrades.scale(GUANYIN, AREA, 2.8);
            rampTicks = perk("Quickening Hands") ? 180 : 240;
            shortestInterval = perk("Hundred Hands") ? 1 : 2;
            this.upkeep = upkeep;
            palmMana = (perk("Centered Breath") ? 1.5f : PALM_MANA) * discount;
            slow = perk("Weight of Heaven");
            heal = perk("Luminous Mercy");
            cast = CastContext.current();
            figure = new GuanyinFigure(level, mark);
        }

        boolean perk(String name) {
            return SpellUpgrades.perk(player, GUANYIN, name);
        }

        boolean held() {
            if (!ModItems.isStaff(player.getMainHandItem()) || LightGear.broken(player.getMainHandItem())) return false;
            if (slot == 0) return player.isUsingItem() && TomeItem.spellOf(Spellstone.rightClick(player)) == GUANYIN;
            return age - lastHeld <= KEY_TIMEOUT
                    && Spellstone.is(player.getOffhandItem())
                    && TomeItem.spellOf(
                                    Spellstone.tomes(player.getOffhandItem()).get(slot))
                            == GUANYIN;
        }

        boolean tick() {
            if (!player.isAlive()
                    || player.isRemoved()
                    || player.isSpectator()
                    || player.isPassenger()
                    || player.level() != level
                    || player.position().distanceToSqr(mark) > 4
                    || !held()) return true;
            age++;
            boolean striking = age == nextStrike;
            if (player.position().distanceToSqr(mark) > 1e-4) {
                player.connection.teleport(
                        new PositionMoveRotation(mark, Vec3.ZERO, 0, 0), Set.of(Relative.Y_ROT, Relative.X_ROT));
            }
            player.setDeltaMovement(Vec3.ZERO);
            player.resetFallDistance();
            for (int i = 0; i < palms.length; i++) {
                Palm palm = palms[i];
                if (palm == null) continue;
                long flight = age - palm.launch();
                if (flight == STRIKE_TICKS && !WardCombat.inside(player)) impact(palm.point());
                if (flight >= STRIKE_TICKS + RECOVERY_TICKS) palms[i] = null;
            }
            // Upkeep starts on the first held tick. A launched palm also costs mana, even if it misses.
            float cost = upkeep + (striking ? palmMana : 0);
            float available = Progression.mana(player);
            if (available < cost) {
                player.sendOverlayMessage(
                        Component.literal("Guanyin faded: not enough mana.").withStyle(ChatFormatting.GOLD));
                return true;
            }
            Progression.setMana(player, available - cost);
            if (striking) {
                palms[GuanyinFigure.strikingArm(nextArm)] = new Palm(age, aim());
                nextArm = (nextArm + 1) % palms.length;
                double ramp = Math.min(1, (age - WINDUP) / (double) rampTicks);
                int interval = (int) Math.ceil(18 + (shortestInterval - 18) * ramp);
                nextStrike = age + interval;
                if (age >= nextSweepFx) {
                    nextSweepFx = age + 2;
                    SpellKit.sound(level, mark, SoundEvents.PLAYER_ATTACK_SWEEP, 1.1f, .76f + (float) ramp * .5f);
                }
            }
            figure.render(mark, player.getYRot(), age, palms);
            if (age % 8 == 1) {
                StoryGlow.near(level, mark.add(0, 1, 0), 15, 10);
                Bosses.ring(level, mark.add(0, -.14, 0), 1.65, GOLD, 22);
            }
            if (age < WINDUP && age % 20 == 0) {
                Bosses.ring(level, mark.add(0, .65, 0), 2.2, WHITE_GOLD, 28);
                SpellKit.sound(level, mark, SoundEvents.BEACON_POWER_SELECT, .9f, .75f + age / 140f);
            }
            return false;
        }

        Vec3 aim() {
            Vec3 eye = player.getEyePosition(), direction = player.getLookAngle();
            Vec3 end = eye.add(direction.scale(reach));
            var block =
                    level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            if (block.getType() != HitResult.Type.MISS)
                end = block.getLocation().subtract(direction.scale(.15));
            LivingEntity target = Spells.lookTarget(player, reach, e -> SpellKit.monster(player, e));
            if (target == null) return end;
            Vec3 center = target.getBoundingBox().getCenter();
            return center.distanceToSqr(eye) <= end.distanceToSqr(eye) ? center : end;
        }

        void impact(Vec3 at) {
            // Overlapping palms stay distinct through their arms and sparks. Limit heavy flashes at full speed.
            level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 8, .6, .32, .6, .14);
            if (age >= nextImpactFx) {
                nextImpactFx = age + 5;
                Bosses.ring(level, at.add(0, -.35, 0), radius, WHITE_GOLD, 34);
                SpellKit.sound(level, at, SoundEvents.WARDEN_ATTACK_IMPACT, 1.5f, 1.04f);
                level.sendParticles(
                        ColorParticleOption.create(ParticleTypes.FLASH, 0xFFFFE4A0), at.x, at.y, at.z, 1, 0, 0, 0, 0);
                StoryGlow.near(level, at, 15, 13);
            }
            var eye = player.getEyePosition();
            boolean hit = false;
            for (var foe : level.getEntitiesOfClass(
                    LivingEntity.class,
                    new AABB(at, at).inflate(radius),
                    e -> SpellKit.monster(player, e) && e.getBoundingBox().distanceToSqr(at) <= radius * radius)) {
                Vec3 center = foe.getBoundingBox().getCenter();
                if (level.clip(new ClipContext(eye, center, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player))
                                        .getType()
                                != HitResult.Type.MISS
                        || WardCombat.blocksEffect(foe, player)) continue;
                Spells.hit(player, foe, damage, GUANYIN, cast);
                if (slow && foe.isAlive()) foe.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 1));
                hit = true;
            }
            if (heal && hit && age >= nextHeal) {
                nextHeal = age + 10;
                player.heal(1);
            }
        }

        void close() {
            player.removeAttached(LOCK);
            player.setDeltaMovement(Vec3.ZERO);
            if (slot == 0 && player.isUsingItem() && player.getUseItem().getItem() instanceof StaffItem)
                player.stopUsingItem();
            figure.close();
        }
    }
}
