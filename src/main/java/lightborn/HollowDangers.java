package lightborn;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** The Hollow's moving threats. Encounters stay on loaded ground and disappear on departure. */
final class HollowDangers {
    private HollowDangers() {}

    static final int AMBUSH_WARNING = 24, HOUND_WARNING = 60;
    private static final int AMBUSH_RECOVERY = 540, ORE_WINDOW = 1500;
    private static final int HOUND_TRACKING = 160, HOUND_LIFETIME = 3600, HOUND_RESPITE = 2400;
    private static final String FADING = "lightborn_darkman_fading";

    private record Ambush(ServerPlayer quarry, Enderman attacker, Vec3 landing, Display.ItemDisplay mark, long until) {}

    private static final Map<UUID, Ambush> AMBUSHES = new HashMap<>();
    private static final Map<UUID, Long> NEXT_AMBUSH = new HashMap<>();

    private static final class Hunt {
        ServerPlayer miner;
        long firstOre, warnAt, loseScentAt, expires, quietUntil;
        int ore;
        KeeperHound hound;

        Hunt(ServerPlayer miner) {
            this.miner = miner;
        }
    }

    private static final Map<UUID, Hunt> HUNTS = new HashMap<>();

    static void mined(ServerPlayer p, BlockState block) {
        if (!Hollow.in(p.level()) || !block.is(Hollow.SPARK_ORE)) return;
        var tool = p.getMainHandItem();
        if (!tool.isCorrectToolForDrops(block)) return;
        var silk =
                p.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH);
        if (EnchantmentHelper.getItemEnchantmentLevel(silk, tool) == 0) noteOre(p, Scheduler.now());
    }

    static void noteOre(ServerPlayer p, long now) {
        if (!vulnerable(p)) return;
        var hunt = HUNTS.computeIfAbsent(p.getUUID(), id -> new Hunt(p));
        hunt.miner = p;
        if (hunt.hound != null || hunt.warnAt != 0 || now < hunt.quietUntil) return;
        if (hunt.ore == 0 || now - hunt.firstOre > ORE_WINDOW) {
            hunt.firstOre = now;
            hunt.ore = 0;
        }
        if (++hunt.ore < 3) return;
        hunt.ore = 0;
        hunt.warnAt = now + HOUND_WARNING;
        SpellKit.sound(p.level(), p.position(), SoundEvents.CHAIN_BREAK, 1.15f, .46f);
        hint(p, "Chains scrape in the ash. Something has caught your scent.");
    }

    static void tick(MinecraftServer server) {
        long now = Scheduler.now();
        tickAmbushes(now);
        HUNTS.values().removeIf(hunt -> advanceHunt(hunt, now));
        if (now % 20 != 0) return;
        NEXT_AMBUSH.values().removeIf(tick -> tick <= now);
        for (var p : server.getPlayerList().getPlayers())
            if (vulnerable(p) && !AMBUSHES.containsKey(p.getUUID()) && NEXT_AMBUSH.getOrDefault(p.getUUID(), 0L) <= now)
                watchDarkmen(p, now);
    }

    private static boolean vulnerable(ServerPlayer p) {
        return Hollow.in(p.level())
                && p.isAlive()
                && !p.isRemoved()
                && !p.isSpectator()
                && !p.isCreative()
                && p.level().getDifficulty() != Difficulty.PEACEFUL
                && !WardCombat.inside(p);
    }

    private static void watchDarkmen(ServerPlayer p, long now) {
        var nearby = p.level()
                .getEntitiesOfClass(Enderman.class, p.getBoundingBox().inflate(15), HollowDangers::freeDarkman);
        var threat = nearby.stream()
                .filter(e -> e.getTarget() == p && e.distanceToSqr(p) <= 12 * 12)
                .min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(p)))
                .orElse(null);
        if (threat == null) return;
        // With a second Darkman present, the first keeps the player's attention.
        var flanker = nearby.stream()
                .filter(e -> e != threat
                        && (e.getTarget() == null || e.getTarget() == p)
                        && e.distanceToSqr(threat) <= 10 * 10)
                .findFirst()
                .orElse(threat);
        var landing = site(p, flanker, 4.5, true);
        if (landing != null) beginAmbush(p, flanker, landing, now);
    }

    private static boolean freeDarkman(Enderman mob) {
        return mob.isAlive()
                && !mob.isNoAi()
                && !mob.isInvisible()
                && mob.getAttached(ModData.THRALL_MASTER) == null
                && !Souls.summoned(mob);
    }

    static boolean beginAmbush(ServerPlayer p, Enderman mob, Vec3 landing, long now) {
        if (!vulnerable(p)
                || mob.level() != p.level()
                || !freeDarkman(mob)
                || AMBUSHES.containsKey(p.getUUID())
                || !room(p.level(), mob, landing)) return false;
        var level = p.level();
        mob.getNavigation().stop();
        mob.setDeltaMovement(Vec3.ZERO);
        mob.setInvisible(true);
        mob.setNoAi(true);
        mob.addTag(FADING);
        var at = landing.add(0, 1.42, 0);
        var mark = SpellKit.effectItem(level, at, Items.ENDER_PEARL, "darkman_afterimage");
        if (mark != null) {
            mark.setBillboardConstraints(Display.BillboardConstraints.VERTICAL);
            SpellKit.poseItem(mark, new Quaternionf(), 1.25f, 2.85f, .12f);
        }
        AMBUSHES.put(p.getUUID(), new Ambush(p, mob, landing, mark, now + AMBUSH_WARNING));
        NEXT_AMBUSH.put(p.getUUID(), now + AMBUSH_RECOVERY);
        level.sendParticles(
                ParticleTypes.LARGE_SMOKE, mob.getX(), mob.getY() + 1.4, mob.getZ(), 16, .25, .63, .25, .02);
        SpellKit.sound(level, landing, SoundEvents.ENDERMAN_TELEPORT, .7f, .63f);
        return true;
    }

    static void tickAmbushes(long now) {
        for (var it = AMBUSHES.values().iterator(); it.hasNext(); ) {
            var ambush = it.next();
            var p = ambush.quarry();
            var mob = ambush.attacker();
            var at = ambush.landing();
            if (!mob.isAlive() || !vulnerable(p) || p.level() != mob.level() || p.distanceToSqr(at) > 20 * 20) {
                endAmbush(ambush);
                it.remove();
                continue;
            }
            var level = p.level();
            if (now < ambush.until()) {
                if (now % 3 == 0)
                    level.sendParticles(ParticleTypes.SMOKE, at.x, at.y + 1.45, at.z, 8, .22, .65, .22, .014);
                continue;
            }
            endAmbush(ambush);
            // The mark never follows the player, and newly placed blocks can cut off the ambush.
            if (p.distanceToSqr(at) >= 2.25 && room(level, mob, at)) {
                Vec3 look = p.position().subtract(at);
                float yaw = (float) Math.toDegrees(Math.atan2(look.z, look.x)) - 90;
                mob.snapTo(at.x, at.y, at.z, yaw, 0);
                mob.setTarget(p);
                level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y + 1.4, at.z, 12, .25, .6, .25, .018);
                SpellKit.sound(level, at, SoundEvents.ENDERMAN_TELEPORT, 1f, .95f);
            }
            it.remove();
        }
    }

    private static void endAmbush(Ambush ambush) {
        SpellKit.drop(ambush.mark());
        restore(ambush.attacker());
    }

    static void onLoad(Entity e) {
        if (e instanceof Enderman mob
                && e.entityTags().contains(FADING)
                && AMBUSHES.values().stream().noneMatch(ambush -> ambush.attacker() == mob)) restore(mob);
    }

    private static void restore(Enderman mob) {
        if (!mob.entityTags().contains(FADING)) return;
        mob.removeTag(FADING);
        mob.setInvisible(false);
        mob.setNoAi(false);
    }

    private static boolean advanceHunt(Hunt hunt, long now) {
        var p = hunt.miner;
        if (!vulnerable(p)) {
            if (hunt.hound != null) hunt.hound.discard();
            hunt.hound = null;
            hunt.warnAt = 0;
            hunt.ore = 0;
            return now >= hunt.quietUntil;
        }
        var level = p.level();
        var hound = hunt.hound;
        if (hound != null) {
            if (!hound.isAlive() || hound.isRemoved()) {
                if (hound.isDeadOrDying()) hint(p, "The ash goes quiet. You have time to mine.");
                hunt.quietUntil = now + HOUND_RESPITE;
                hunt.hound = null;
            } else {
                if (hound.distanceToSqr(p) <= 26 * 26 && hound.hasLineOfSight(p))
                    hunt.loseScentAt = now + HOUND_TRACKING;
                if (now >= hunt.expires || now >= hunt.loseScentAt || hound.distanceToSqr(p) > 55 * 55) {
                    hound.discard();
                    hunt.hound = null;
                    hunt.quietUntil = now + HOUND_RESPITE / 2;
                    hint(p, "The Hound has lost your scent.");
                } else if (now % 6 == 0) {
                    level.sendParticles(
                            ParticleTypes.ASH, hound.getX(), hound.getY() + .35, hound.getZ(), 9, .26, .16, .26, .02);
                }
            }
            return false;
        }
        if (hunt.warnAt == 0) return now >= hunt.quietUntil && (hunt.ore == 0 || now - hunt.firstOre > ORE_WINDOW);
        if (now < hunt.warnAt) return false;
        hunt.warnAt = 0;
        var newcomer = ModEntities.KEEPER_HOUND.create(level, EntitySpawnReason.MOB_SUMMONED);
        Vec3 at = newcomer == null ? null : site(p, newcomer, 13, false);
        if (at == null) {
            hunt.quietUntil = now + HOUND_RESPITE / 2;
            return false;
        }
        newcomer.snapTo(at.x, at.y, at.z, 0, 0);
        Monsters.setRank(newcomer, MonsterInfo.NORMAL);
        newcomer.setHealth(newcomer.getMaxHealth());
        newcomer.setTarget(p);
        if (!level.addFreshEntity(newcomer)) return false;
        hunt.hound = newcomer;
        hunt.loseScentAt = now + HOUND_TRACKING;
        hunt.expires = now + HOUND_LIFETIME;
        level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y + .7, at.z, 28, .43, .34, .43, .035);
        SpellKit.sound(level, at, SoundEvents.WOLF_GROWL_BABY.value(), 1.3f, .44f);
        hint(p, "The Keeper's Hound is hunting you.");
        return false;
    }

    static void tickHunt(ServerPlayer p, long now) {
        var hunt = HUNTS.get(p.getUUID());
        if (hunt != null && advanceHunt(hunt, now)) HUNTS.remove(p.getUUID());
    }

    private static Vec3 site(ServerPlayer p, Mob mob, double radius, boolean flank) {
        var level = p.level();
        Vec3 back = Vec3.directionFromRotation(0, p.getYRot() + 180);
        int directions = flank ? 9 : 12;
        for (int i = 0; i < directions; i++) {
            double angle = ((i + 1) / 2) * (i % 2 == 0 ? 1 : -1) * (flank ? .3 : .52);
            Vec3 point = p.position().add(back.yRot((float) angle).scale(radius));
            if (!level.hasChunkAt(BlockPos.containing(point))) continue;
            BlockPos feet = EarthSpells.standing(level, point);
            if (feet == null) continue;
            Vec3 at = Vec3.atBottomCenterOf(feet);
            if (room(level, mob, at)) return at;
        }
        return null;
    }

    private static boolean room(ServerLevel level, Mob mob, Vec3 at) {
        if (!level.hasChunkAt(BlockPos.containing(at))) return false;
        BlockPos feet = BlockPos.containing(at);
        return level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), net.minecraft.core.Direction.UP)
                && level.getWorldBorder().isWithinBounds(feet)
                && !LightWards.contains(level, at)
                && level.noCollision(mob, mob.getBoundingBox().move(at.subtract(mob.position())));
    }

    private static void hint(ServerPlayer p, String text) {
        p.sendOverlayMessage(Component.literal(text).withStyle(ChatFormatting.GRAY));
    }

    static void clear() {
        AMBUSHES.values().forEach(HollowDangers::endAmbush);
        AMBUSHES.clear();
        NEXT_AMBUSH.clear();
        for (var hunt : HUNTS.values()) if (hunt.hound != null) hunt.hound.discard();
        HUNTS.clear();
    }
}
