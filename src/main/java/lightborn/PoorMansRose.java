package lightborn;

import static lightborn.Spell.POOR_MANS_ROSE;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** A Fire tome that pays to arm a single defensive blast, active as long as it stays equipped. */
final class PoorMansRose {
    private PoorMansRose() {}

    private static final double RADIUS = 40;
    private static final float TERRAIN_POWER = 18;
    private static final DustParticleOptions HOT = new DustParticleOptions(0xFFB16C, 1.65f);
    private static final DustParticleOptions SCARLET = new DustParticleOptions(0xE42B45, 1.8f);
    private static final DustParticleOptions ASH = new DustParticleOptions(0x641C38, 2f);
    private static final DustParticleOptions WHITE = new DustParticleOptions(0xFFF1C4, 1.75f);
    private static final List<Bloom> BLOOMS = new ArrayList<>();
    static final AttachmentType<Long> READY_AT = AttachmentRegistry.create(
            ModData.id("poor_mans_rose_ready_at"),
            builder -> builder.persistent(Codec.LONG).copyOnDeath());
    static final AttachmentType<Armed> ARMED =
            AttachmentRegistry.create(ModData.id("poor_mans_rose_armed"), builder -> builder.persistent(Armed.CODEC));

    record Armed(ItemStack tome, double damage) {
        static final Codec<Armed> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                        ItemStack.CODEC.fieldOf("tome").forGetter(Armed::tome),
                        Codec.DOUBLE.fieldOf("damage").forGetter(Armed::damage))
                .apply(instance, Armed::new));
    }

    /** Vanilla crater and block drops. The spell applies its own entity damage and push once. */
    private static final ExplosionDamageCalculator TERRAIN = new ExplosionDamageCalculator() {
        @Override
        public boolean shouldBlockExplode(
                Explosion blast, BlockGetter level, BlockPos pos, BlockState state, float power) {
            return !(level instanceof ServerLevel server && LightWards.covers(server, pos));
        }

        @Override
        public boolean shouldDamageEntity(Explosion blast, Entity entity) {
            return false;
        }

        @Override
        public float getKnockbackMultiplier(Entity entity) {
            return 0;
        }
    };

    static void init() {
        ServerLivingEntityEvents.ALLOW_DEATH.register(PoorMansRose::allowDeath);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> syncCooldown(handler.player));
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> syncCooldown(newPlayer));
    }

    private static int remaining(ServerPlayer player) {
        long now = player.level().getServer().overworld().getGameTime();
        return (int) Math.clamp(player.getAttachedOrElse(READY_AT, 0L) - now, 0, POOR_MANS_ROSE.cooldownTicks);
    }

    private static void syncCooldown(ServerPlayer player) {
        int ticks = remaining(player);
        if (ticks > 0) player.getCooldowns().addCooldown(new ItemStack(ModItems.TOMES.get(POOR_MANS_ROSE)), ticks);
    }

    static boolean arm(ServerPlayer player, ItemStack tome) {
        if (Spellstone.armed(player, POOR_MANS_ROSE).isEmpty()) return false;
        if (player.getAttached(ARMED) != null) return refuse(player, "Poor Man's Rose is already armed.");
        int seconds = (remaining(player) + 19) / 20;
        if (seconds > 0 && !StaffItem.skipsCooldown(player))
            return refuse(player, "Poor Man's Rose recharges in " + seconds + " s.");
        float mana = Progression.mana(player);
        if (mana < POOR_MANS_ROSE.mana) return refuse(player, "Poor Man's Rose needs 100 mana to arm.");
        player.setAttached(ARMED, new Armed(tome.copy(), Spells.damage(player, POOR_MANS_ROSE)));
        Progression.setMana(player, mana - POOR_MANS_ROSE.mana);
        player.sendOverlayMessage(Component.literal("Poor Man's Rose armed. Keep the tome equipped.")
                .withStyle(ChatFormatting.GOLD));
        return true;
    }

    private static boolean refuse(ServerPlayer player, String line) {
        player.sendOverlayMessage(Component.literal(line).withStyle(ChatFormatting.GOLD));
        return false;
    }

    static boolean disarmIfUnequipped(ServerPlayer player) {
        if (player.getAttached(ARMED) == null
                || !Spellstone.armed(player, POOR_MANS_ROSE).isEmpty()) return false;
        player.removeAttached(ARMED);
        player.sendOverlayMessage(Component.literal("Poor Man's Rose disarmed.").withStyle(ChatFormatting.GOLD));
        return true;
    }

    static boolean allowDeath(LivingEntity entity, DamageSource source, float amount) {
        if (!(entity instanceof ServerPlayer player)
                || source.is(DamageTypes.GENERIC_KILL)
                || source.is(DamageTypes.FELL_OUT_OF_WORLD)) return true;
        Armed armed = player.getAttached(ARMED);
        if (armed == null || disarmIfUnequipped(player)) return true;

        ServerLevel level = player.level();
        long now = level.getServer().overworld().getGameTime();
        player.removeAttached(ARMED);
        player.setAttached(READY_AT, now + POOR_MANS_ROSE.cooldownTicks);
        player.getCooldowns().addCooldown(armed.tome(), POOR_MANS_ROSE.cooldownTicks);

        CastContext.perform(player, POOR_MANS_ROSE, armed.tome(), armed.damage(), () -> {
            save(player);
            var center = player.position();
            double radius = SpellUpgrades.scale(POOR_MANS_ROSE, SpellUpgrades.Stat.AREA, RADIUS);
            if (!WardCombat.inside(player)) {
                hurtMonsters(
                        player,
                        center,
                        radius,
                        SpellUpgrades.scale(POOR_MANS_ROSE, SpellUpgrades.Stat.POWER, armed.damage()));
                level.explode(
                        player,
                        null,
                        TERRAIN,
                        center.x,
                        center.y + .3,
                        center.z,
                        TERRAIN_POWER,
                        false,
                        Level.ExplosionInteraction.TNT,
                        ParticleTypes.EXPLOSION,
                        ParticleTypes.EXPLOSION_EMITTER,
                        WeightedList.of(),
                        SoundEvents.GENERIC_EXPLODE);
            } else {
                SpellKit.sound(level, center, SoundEvents.GENERIC_EXPLODE.value(), 3.4f, .55f);
            }
            BLOOMS.add(new Bloom(level, center, radius));
            StoryGlow.near(level, center.add(0, 1, 0), 15, 35);
            SpellKit.sound(level, center, SoundEvents.WARDEN_SONIC_BOOM, .95f, .64f);
            player.sendOverlayMessage(
                    Component.literal("Poor Man's Rose blooms").withStyle(ChatFormatting.RED));
            return true;
        });
        return false;
    }

    private static boolean perk(ServerPlayer player, String name) {
        return SpellUpgrades.perk(player, POOR_MANS_ROSE, name);
    }

    private static void save(ServerPlayer player) {
        player.setHealth(Math.min(perk(player, "Second Breath") ? 16 : 12, player.getMaxHealth()));
        player.clearFire();
        player.resetFallDistance();
        player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, perk(player, "Ember Shield") ? 80 : 40, 4));
        if (perk(player, "Phoenix Heart")) player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 160, 1));
    }

    private static void hurtMonsters(ServerPlayer player, Vec3 center, double radius, double damage) {
        boolean full = perk(player, "White Heat");
        boolean burn = perk(player, "Afterburn");
        boolean weaken = perk(player, "Ashen Silence");
        double force = perk(player, "Concussive Force") ? 2.1 : 1.4;
        var source = player.level().damageSources().indirectMagic(player, player);
        for (var foe : Perks.nearestMonsters(player, null, center, radius, Integer.MAX_VALUE)) {
            if (WardCombat.prevents(foe, source)) continue;
            double falloff = 1 - .5 * foe.position().distanceTo(center) / radius;
            float dealt = (float) (damage * (full ? 1 : falloff));
            Spells.hit(player, foe, dealt, POOR_MANS_ROSE);
            if (!foe.isAlive()) continue;
            if (burn) foe.igniteForSeconds(5);
            if (weaken) foe.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 120, 1));
            foe.knockback(force * falloff, center.x - foe.getX(), center.z - foe.getZ(), source, dealt);
        }
    }

    static void clear() {
        BLOOMS.clear();
    }

    static void tick(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) disarmIfUnequipped(player);
        BLOOMS.removeIf(Bloom::tick);
    }

    /** The fire rushes out along the ground while the smoke folds into five rose petals over the caster. */
    private static final class Bloom {
        private final ServerLevel level;
        private final Vec3 center;
        private final double radius;
        private int age;

        Bloom(ServerLevel level, Vec3 center, double radius) {
            this.level = level;
            this.center = center;
            this.radius = radius;
        }

        boolean tick() {
            if (age == 0) {
                level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, center.x, center.y + 1, center.z, 1, 0, 0, 0, 0);
                level.sendParticles(ParticleTypes.FLAME, center.x, center.y + .7, center.z, 90, .8, .35, .8, .32);
            }
            if (age < 24 && age % 3 == 0) {
                double reach = radius * (age + 3) / 24;
                Bosses.ring(level, center.add(0, .35, 0), reach, age < 12 ? WHITE : HOT, 88);
                Bosses.ring(level, center.add(0, .65, 0), reach * .84, SCARLET, 72);
            }
            if (age % 3 == 0) plume();
            return ++age >= 42;
        }

        private void plume() {
            double growth = Math.min(1, (age + 3) / 18.0);
            double rise = 10 * growth + age * .07;
            for (int layer = 0; layer < 5; layer++) {
                double stemY = rise * layer / 5;
                level.sendParticles(
                        ParticleTypes.LARGE_SMOKE, center.x, center.y + stemY, center.z, 4, .38, .28, .38, .03);
            }
            for (int i = 0; i < 42; i++) {
                double angle = i * Math.TAU / 42 + age * .028;
                double petal = .5 + .5 * Math.cos(angle * 5 - age * .10);
                double reach = growth * (2.75 + 5.5 * petal);
                double x = center.x + Math.cos(angle) * reach;
                double y = center.y + rise + petal * .9;
                double z = center.z + Math.sin(angle) * reach;
                if (i % 2 == 0) level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, x, y, z, 1, .15, .15, .15, .01);
                ParticleOptions rim = age < 24 ? (petal > .7 ? HOT : SCARLET) : ASH;
                level.sendParticles(rim, x, y, z, 1, .08, .07, .08, .01);
            }
        }
    }
}
