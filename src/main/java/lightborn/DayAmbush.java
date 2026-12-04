package lightborn;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Daylight packs hunt by cover, misdirection and traps. They never acquire a normal attack target. */
public final class DayAmbush {
    private DayAmbush() {}

    private static final String TAG = "lightborn_day_ambusher";
    private static final int LIFETIME = 1300, MAX_PACKS = 4;
    private static final Map<UUID, Pack> PACKS = new HashMap<>();
    private static final Map<UUID, Long> NEXT = new HashMap<>();
    private static final Map<UUID, Mob> MEMBERS = new HashMap<>();
    private static final DustParticleOptions WIRE = new DustParticleOptions(0xB5A06A, .65f);

    public static boolean member(Entity entity) {
        return entity.entityTags().contains(TAG);
    }

    static void init() {
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (member(entity) && MEMBERS.get(entity.getUUID()) != entity) entity.discard();
        });
    }

    static void clear() {
        MEMBERS.values().forEach(Entity::discard);
        MEMBERS.clear();
        PACKS.clear();
        NEXT.clear();
    }

    static void tick(ServerLevel level, Hordes.MoonNight clock) {
        long now = level.getGameTime();
        boolean day = !clock.darkHours() && Hordes.enabled(level);
        for (var it = PACKS.values().iterator(); it.hasNext(); ) {
            Pack pack = it.next();
            if (!day || !eligible(pack.quarry, level) || now >= pack.expires || pack.done()) {
                pack.disband();
                it.remove();
            } else pack.tick(now);
        }
        if (!day || PACKS.size() >= MAX_PACKS) return;
        NEXT.entrySet()
                .removeIf(entry -> entry.getValue() <= now
                        && level.getServer().getPlayerList().getPlayer(entry.getKey()) == null);
        for (var player : level.players()) {
            if (PACKS.size() >= MAX_PACKS) break;
            if (!eligible(player, level) || PACKS.containsKey(player.getUUID())) continue;
            Long next = NEXT.get(player.getUUID());
            if (next == null) {
                NEXT.put(player.getUUID(), now + 900 + level.getRandom().nextInt(1200));
                continue;
            }
            if (now < next) continue;
            Pack pack = spawn(level, player, now);
            NEXT.put(
                    player.getUUID(),
                    now + (pack == null ? 160 : 2400 + level.getRandom().nextInt(1600)));
            if (pack != null) PACKS.put(player.getUUID(), pack);
        }
    }

    private static boolean eligible(ServerPlayer player, ServerLevel level) {
        return player.level() == level
                && player.isAlive()
                && !player.isSpectator()
                && !player.isRemoved()
                && !player.isPassenger()
                && !WardCombat.inside(player)
                && !Cleanse.active(player)
                && player.getY()
                        >= level.getHeight(
                                        net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                                        player.getBlockX(),
                                        player.getBlockZ())
                                - 3;
    }

    private static Pack spawn(ServerLevel level, ServerPlayer quarry, long now) {
        var random = level.getRandom();
        BlockPos cover = null;
        for (int i = 0; i < 18 && cover == null; i++) {
            double angle = random.nextDouble() * Math.TAU;
            int x = quarry.getBlockX() + (int) Math.round(Math.cos(angle) * (22 + random.nextInt(16)));
            int z = quarry.getBlockZ() + (int) Math.round(Math.sin(angle) * (22 + random.nextInt(16)));
            var site = Hordes.surface(level, x, z);
            if (floor(level, site) && Math.abs(site.getY() - quarry.getY()) <= 13 && hidden(quarry, site)) cover = site;
        }
        if (cover == null) return null;
        var pack = new Pack(quarry, now);
        for (var type : List.of(EntityTypes.ZOMBIE, EntityTypes.SKELETON, EntityTypes.SPIDER)) {
            var mob = type.create(level, EntitySpawnReason.MOB_SUMMONED);
            if (mob == null || !putInCover(pack, cover, mob)) continue;
            mob.addTag(TAG);
            mob.setSilent(true);
            mob.setInvisible(true);
            MEMBERS.put(mob.getUUID(), mob);
            if (level.addFreshEntity(mob)) pack.mobs.add(mob);
            else MEMBERS.remove(mob.getUUID());
        }
        if (pack.mobs.size() >= 2) return pack;
        pack.disband();
        return null;
    }

    private static boolean putInCover(Pack pack, BlockPos center, Mob mob) {
        // Give every pack member a separate patch of terrain. Their normal hitboxes remain active.
        for (int radius = 0; radius <= 4; radius++) {
            for (int x = -radius; x <= radius; x++)
                for (int z = -radius; z <= radius; z++) {
                    if (Math.max(Math.abs(x), Math.abs(z)) != radius) continue;
                    BlockPos at = Hordes.surface(pack.level, center.getX() + x, center.getZ() + z);
                    if (!floor(pack.level, at) || Math.abs(at.getY() - center.getY()) > 3 || !hidden(pack.quarry, at))
                        continue;
                    Vec3 point = Vec3.atBottomCenterOf(at);
                    if (pack.mobs.stream().anyMatch(other -> other.distanceToSqr(point) < 4)) continue;
                    mob.snapTo(point.x, point.y, point.z, 0, 0);
                    if (pack.level.noCollision(mob, mob.getBoundingBox())) return true;
                }
        }
        return false;
    }

    private static boolean floor(ServerLevel level, BlockPos site) {
        return site != null
                && Hordes.usable(level, site, true)
                && level.isEmptyBlock(site)
                && level.isEmptyBlock(site.above());
    }

    private static boolean hidden(ServerPlayer player, BlockPos site) {
        return player.level()
                        .clip(new ClipContext(
                                player.getEyePosition(),
                                Vec3.atBottomCenterOf(site).add(0, 1, 0),
                                ClipContext.Block.COLLIDER,
                                ClipContext.Fluid.NONE,
                                player))
                        .getType()
                != HitResult.Type.MISS;
    }

    private static final class Pack {
        final ServerPlayer quarry;
        final ServerLevel level;
        final List<Mob> mobs = new ArrayList<>();
        final long expires;
        long nextTrap;
        int triggered;
        Trap trap;
        Vec3 previous;

        Pack(ServerPlayer quarry, long now) {
            this.quarry = quarry;
            level = quarry.level();
            expires = now + LIFETIME;
            nextTrap = now + 100;
            previous = quarry.position();
        }

        boolean done() {
            return triggered >= 3
                    || mobs.stream().noneMatch(Entity::isAlive)
                    || mobs.stream().allMatch(m -> m.distanceToSqr(quarry) > 64 * 64);
        }

        void tick(long now) {
            Vec3 from = previous;
            previous = quarry.position();
            Vec3 movement = previous.subtract(from).multiply(1, 0, 1);
            Vec3 forward = movement.lengthSqr() > .5
                    ? movement.normalize()
                    : quarry.getLookAngle().multiply(1, 0, 1).normalize();
            Vec3 side = new Vec3(-forward.z, 0, forward.x);
            for (int i = 0; i < mobs.size(); i++) {
                var member = mobs.get(i);
                if (!member.isAlive()) continue;
                boolean seen = quarry.hasLineOfSight(member);
                boolean concealed = member.distanceToSqr(quarry) >= 25 && (!seen || inFoliage(member));
                member.setInvisible(concealed);
                if (concealed && member.distanceToSqr(quarry) < 20 * 20) {
                    level.sendParticles(
                            new BlockParticleOption(ParticleTypes.BLOCK, Blocks.OAK_LEAVES.defaultBlockState()),
                            member.getX(),
                            member.getY() + .5,
                            member.getZ(),
                            3,
                            .3,
                            .2,
                            .3,
                            .02);
                }
                // Flank at standoff distance. When spotted, give ground and seek a blocked sight line.
                Vec3 flank = quarry.position()
                        .add(forward.scale(i == 0 ? -7 : 7))
                        .add(side.scale((i == 1 ? -1 : 1) * (seen ? 17 : 13)));
                BlockPos cover = coverNear(flank);
                if (cover != null && member.distanceToSqr(Vec3.atBottomCenterOf(cover)) > 4)
                    member.getNavigation()
                            .moveTo(cover.getX() + .5, cover.getY(), cover.getZ() + .5, seen ? 1.18 : .78);
            }
            if (trap != null) {
                if (now >= trap.expires || LightWards.covers(level, trap.feet) || !trap.setter.isAlive()) trap = null;
                else if (nearTrap(trap, from, previous)) {
                    trigger(trap);
                    trap = null;
                    triggered++;
                    nextTrap = now + 200;
                } else showTrap(trap.feet);
            }
            if (trap == null && now >= nextTrap && movement.lengthSqr() > .5) layTrap(forward, side, now);
        }

        private boolean inFoliage(Mob mob) {
            var at = mob.blockPosition();
            for (var direction : net.minecraft.core.Direction.Plane.HORIZONTAL)
                if (level.getBlockState(at.relative(direction).above()).is(net.minecraft.tags.BlockTags.LEAVES))
                    return true;
            return level.getBlockState(at.above(2)).is(net.minecraft.tags.BlockTags.LEAVES);
        }

        private BlockPos coverNear(Vec3 aim) {
            BlockPos wanted = BlockPos.containing(aim);
            for (int i = 0; i < 6; i++) {
                int x = wanted.getX() + (i == 0 ? 0 : level.getRandom().nextInt(7) - 3);
                int z = wanted.getZ() + (i == 0 ? 0 : level.getRandom().nextInt(7) - 3);
                var site = Hordes.surface(level, x, z);
                if (floor(level, site) && hidden(quarry, site)) return site;
            }
            return null;
        }

        private void layTrap(Vec3 forward, Vec3 side, long now) {
            nextTrap = now + 70;
            for (int ahead = 5; ahead <= 9; ahead++) {
                BlockPos horizontal = BlockPos.containing(quarry.position().add(forward.scale(ahead)));
                var site = Hordes.surface(level, horizontal.getX(), horizontal.getZ());
                if (!floor(level, site) || Math.abs(site.getY() - quarry.getY()) > 2) continue;
                for (var setter : mobs) {
                    if (!setter.isAlive()
                            || !setter.isInvisible()
                            || setter.distanceToSqr(Vec3.atBottomCenterOf(site)) > 15 * 15) continue;
                    trap = new Trap(site, setter, (triggered & 1) == 1, now + 8, now + 200);
                    // A twig snap off the path draws the eye away from the actual tripwire.
                    var lure = BlockPos.containing(
                            quarry.position().add(forward.scale(4)).add(side.scale(7)));
                    level.playSound(null, lure, SoundEvents.WOOD_BREAK, SoundSource.HOSTILE, .7f, .65f);
                    return;
                }
            }
        }

        private void showTrap(BlockPos feet) {
            var at = Vec3.atBottomCenterOf(feet).add(0, .08, 0);
            Bosses.ring(level, at.add(0, -.15, 0), 1, WIRE, 8);
        }

        private boolean nearTrap(Trap trap, Vec3 from, Vec3 to) {
            Vec3 at = Vec3.atBottomCenterOf(trap.feet);
            return level.getGameTime() >= trap.arms
                    && Math.abs(at.y - quarry.getY()) < 1.25
                    && (to.subtract(at).horizontalDistanceSqr() <= 1.15 * 1.15
                            || from.distanceToSqr(to) <= 12 * 12 && SpellKit.distToSegment(at, from, to) <= 1.15);
        }

        private void trigger(Trap trap) {
            Vec3 at = Vec3.atBottomCenterOf(trap.feet);
            var source = level.damageSources().indirectMagic(trap.setter, trap.setter);
            if (WardCombat.prevents(quarry, source)) return;
            level.playSound(null, trap.feet, SoundEvents.TRIPWIRE_CLICK_ON, SoundSource.HOSTILE, 1.1f, .7f);
            if (trap.smoke) {
                level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y + .4, at.z, 30, .6, .4, .6, .06);
                quarry.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 65), trap.setter);
            } else {
                level.sendParticles(ParticleTypes.CRIT, at.x, at.y + .4, at.z, 14, .5, .25, .5, .08);
                quarry.hurtServer(level, source, 4);
                quarry.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 65, 2), trap.setter);
            }
        }

        void disband() {
            for (var mob : mobs) {
                MEMBERS.remove(mob.getUUID());
                mob.discard();
            }
        }
    }

    private record Trap(BlockPos feet, Mob setter, boolean smoke, long arms, long expires) {}
}
