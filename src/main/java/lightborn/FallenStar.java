package lightborn;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * The Fallen Star (2026-12-12), a night event. Some nights a burning star streaks down the sky and crashes 40 to 70
 * blocks from a player on the surface, leaving a white-gold star core turning over a scorched crater. Its light draws
 * a swarm of Lantern Moths that circle and guard it, more coming while it lies unclaimed. When no moth is left within
 * 14 blocks, a player who touches the core claims its treasure: Sparks and two rolled pieces of gear. Unclaimed, the
 * star burns out at dawn. Nothing in the world is changed: the crater is particles, the star a display.
 */
public final class FallenStar {
    private FallenStar() {}

    static final int CHECK = 20 * 20, COOLDOWN = 24000, FALL_TICKS = 60, REINFORCE = 15 * 20, MAX_MOTHS = 12;
    static final double CLAIM_RANGE = 2.4, GUARD_RANGE = 14;
    private static final AttachmentType<Long> NEXT = AttachmentRegistry.create(
            ModItems.id("next_fallen_star"), b -> b.persistent(Codec.LONG).copyOnDeath());
    static final List<Star> STARS = new ArrayList<>();

    static void init() {} // Register the cooldown before player saves load.

    public static final class Star {
        final ServerLevel level;
        final Vec3 sky, at;
        final List<LanternMoth> moths = new ArrayList<>();
        Display.ItemDisplay body;
        int age, spawned, warned;

        Star(ServerLevel level, Vec3 sky, Vec3 at) {
            this.level = level;
            this.sky = sky;
            this.at = at;
        }

        boolean landed() {
            return age >= FALL_TICKS;
        }

        void drop() {
            SpellKit.drop(body);
        }
    }

    static void tick(MinecraftServer server) {
        tickStars(server);
        if (server.getTickCount() % CHECK != 0) return;
        var level = server.overworld();
        if (level.getDifficulty() == Difficulty.PEACEFUL || !LightDragons.night(level)) return;
        long now = level.getGameTime();
        for (var p : level.players()) {
            if (!Hordes.huntable(p) || !p.onGround() || WardCombat.inside(p)) continue;
            if (level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.getBlockX(), p.getBlockZ()) - p.getBlockY()
                    > 3) continue;
            long due = p.getAttachedOrElse(NEXT, 0L);
            if (due > now) continue;
            p.setAttached(NEXT, now + CHECK);
            if (due == 0 || level.getRandom().nextInt(40) != 0) continue;
            if (fall(level, p) != null) p.setAttached(NEXT, now + COOLDOWN);
        }
    }

    /** Sends a star down somewhere 40 to 70 blocks from the player; null when no open ground was found. */
    static Star fall(ServerLevel level, ServerPlayer p) {
        var rng = level.getRandom();
        for (int probe = 0; probe < 10; probe++) {
            double angle = rng.nextDouble() * Math.PI * 2, radius = 40 + rng.nextInt(31);
            BlockPos column =
                    BlockPos.containing(p.position().add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius));
            if (!level.hasChunkAt(column)) continue;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ());
            BlockPos feet = column.atY(y);
            if (Math.abs(y - p.getY()) > 20
                    || !level.getFluidState(feet.below()).isEmpty()
                    || !level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), Direction.UP)) continue;
            return start(level, Vec3.atBottomCenterOf(feet), p);
        }
        return null;
    }

    public static Star start(ServerLevel level, Vec3 at, ServerPlayer witness) {
        double a = level.getRandom().nextDouble() * Math.PI * 2;
        Vec3 sky = at.add(Math.cos(a) * 70, 80, Math.sin(a) * 70);
        var star = new Star(level, sky, at);
        star.body = SpellKit.effectItem(level, sky, Items.NETHER_STAR, "star_core");
        STARS.add(star);
        if (witness != null) {
            SpellKit.say(witness, "A star is falling from the sky...");
            level.playSound(
                    null,
                    witness.blockPosition(),
                    SoundEvents.FIREWORK_ROCKET_LARGE_BLAST_FAR,
                    net.minecraft.sounds.SoundSource.AMBIENT,
                    2f,
                    .5f);
        }
        return star;
    }

    private static void tickStars(MinecraftServer server) {
        for (var it = STARS.iterator(); it.hasNext(); ) {
            var s = it.next();
            if (s.level.getServer() != server || !s.level.hasChunkAt(BlockPos.containing(s.at))) {
                s.drop();
                it.remove();
                continue;
            }
            s.age++;
            if (!s.landed()) {
                streak(s);
                if (s.landed()) impact(s);
                continue;
            }
            glow(s);
            s.moths.removeIf(m -> !m.isAlive());
            if ((s.age - FALL_TICKS) % REINFORCE == 0 && s.spawned < MAX_MOTHS && s.moths.size() < 8) summon(s, 2);
            if (claim(s) || !LightDragons.night(s.level)) {
                if (!LightDragons.night(s.level)) fade(s);
                s.drop();
                it.remove();
            }
        }
    }

    private static void streak(Star s) {
        double f = Math.pow(s.age / (double) FALL_TICKS, 1.6);
        Vec3 pos = s.sky.lerp(s.at.add(0, 1.2, 0), f),
                prev = s.sky.lerp(s.at.add(0, 1.2, 0), Math.pow(Math.max(0, s.age - 1) / (double) FALL_TICKS, 1.6));
        if (s.body != null) {
            s.body.setPos(pos.x, pos.y, pos.z);
            SpellKit.poseItem(s.body, new Quaternionf().rotationXYZ(s.age * .3f, s.age * .4f, 0), 3.2f, 3.2f, 3.2f);
        }
        // A long burning tail behind it.
        for (int k = 0; k < 6; k++) {
            Vec3 t =
                    prev.lerp(pos, k / 6.0).add(s.sky.subtract(s.at).normalize().scale(k * .8));
            s.level.sendParticles(ParticleTypes.FLAME, t.x, t.y, t.z, 3, .25, .25, .25, .02);
            s.level.sendParticles(ParticleTypes.END_ROD, t.x, t.y, t.z, 2, .2, .2, .2, .01);
            s.level.sendParticles(ParticleTypes.FIREWORK, t.x, t.y, t.z, 1, .3, .3, .3, .02);
        }
        if (s.age % 10 == 0)
            s.level.playSound(
                    null,
                    pos.x,
                    pos.y,
                    pos.z,
                    SoundEvents.FIREWORK_ROCKET_LAUNCH,
                    net.minecraft.sounds.SoundSource.AMBIENT,
                    3f,
                    .4f);
    }

    private static void impact(Star s) {
        Vec3 c = s.at;
        s.level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y + .5, c.z, 2, .5, .2, .5, 0);
        s.level.sendParticles(ParticleTypes.END_ROD, c.x, c.y + 1, c.z, 120, 2, 1.5, 2, .25);
        s.level.sendParticles(ParticleTypes.LAVA, c.x, c.y + .5, c.z, 40, 1.5, .3, 1.5, .1);
        for (double r = 1.5; r <= 5.5; r += 1)
            Bosses.ring(s.level, c.add(0, .1, 0), r, ParticleTypes.FLAME, (int) (r * 10));
        s.level.playSound(
                null,
                c.x,
                c.y,
                c.z,
                SoundEvents.GENERIC_EXPLODE.value(),
                net.minecraft.sounds.SoundSource.AMBIENT,
                4f,
                .6f);
        s.level.playSound(
                null,
                c.x,
                c.y,
                c.z,
                SoundEvents.AMETHYST_BLOCK_RESONATE,
                net.minecraft.sounds.SoundSource.AMBIENT,
                4f,
                .5f);
        summon(s, 5);
    }

    private static void glow(Star s) {
        Vec3 c = s.at.add(0, 1.3 + Math.sin(s.age * .08) * .25, 0);
        if (s.body != null) {
            s.body.setPos(c.x, c.y, c.z);
            SpellKit.poseItem(s.body, new Quaternionf().rotationY(s.age * .05f).rotateX(.3f), 1.6f, 1.6f, 1.6f);
        }
        if (s.age % 3 == 0) s.level.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 2, .5, .5, .5, .02);
        if (s.age % 10 == 0) {
            Bosses.ring(s.level, s.at.add(0, .1, 0), 3.5, ParticleTypes.SMALL_FLAME, 24);
            s.level.sendParticles(ParticleTypes.SMOKE, s.at.x, s.at.y + .2, s.at.z, 8, 2.5, .1, 2.5, .01);
        }
    }

    private static void summon(Star s, int count) {
        var rng = s.level.getRandom();
        for (int i = 0; i < count && s.spawned < MAX_MOTHS; i++) {
            var moth = ModEntities.LANTERN_MOTH.create(s.level, EntitySpawnReason.EVENT);
            if (moth == null) continue;
            double a = rng.nextDouble() * Math.PI * 2;
            moth.snapTo(s.at.x + Math.cos(a) * 4, s.at.y + 3 + rng.nextDouble() * 2, s.at.z + Math.sin(a) * 4, 0, 0);
            if (!s.level.addFreshEntity(moth)) continue;
            s.moths.add(moth);
            s.spawned++;
        }
    }

    private static boolean claim(Star s) {
        for (var p : s.level.getEntitiesOfClass(
                ServerPlayer.class, new AABB(s.at, s.at).inflate(CLAIM_RANGE, 3, CLAIM_RANGE))) {
            if (p.isSpectator()) continue;
            boolean guarded =
                    s.moths.stream().anyMatch(m -> m.isAlive() && m.distanceToSqr(s.at) < GUARD_RANGE * GUARD_RANGE);
            if (guarded) {
                if (s.age - s.warned > 60) {
                    SpellKit.say(p, "The moths still guard the fallen star");
                    s.warned = s.age;
                }
                return false;
            }
            reward(s, p);
            return true;
        }
        return false;
    }

    private static void reward(Star s, ServerPlayer p) {
        var rng = s.level.getRandom();
        Vec3 c = s.at.add(0, 1, 0);
        drop(s.level, c, new ItemStack(ModItems.SPARK, 4 + rng.nextInt(3)));
        drop(s.level, c, new ItemStack(Items.GLOWSTONE_DUST, 3 + rng.nextInt(4)));
        for (var rarity : new LootRoller.Rarity[] {LootRoller.Rarity.RARE, LootRoller.Rarity.UNCOMMON}) {
            var tier = OreTiers.pick(rng, p, 2);
            if (tier != null) LootBeams.onDrop(drop(s.level, c, LootRoller.roll(rng, tier, rarity)), rarity);
        }
        s.level.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 80, .8, 1.2, .8, .2);
        s.level.sendParticles(ParticleTypes.FIREWORK, c.x, c.y, c.z, 40, .6, .8, .6, .15);
        s.level.playSound(
                null, c.x, c.y, c.z, SoundEvents.PLAYER_LEVELUP, net.minecraft.sounds.SoundSource.PLAYERS, 1.2f, .7f);
        SpellKit.say(p, "You claim the fallen star");
    }

    private static void fade(Star s) {
        Vec3 c = s.at.add(0, 1.3, 0);
        s.level.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 30, .5, .5, .5, .05);
    }

    private static ItemEntity drop(ServerLevel level, Vec3 at, ItemStack stack) {
        var item = new ItemEntity(level, at.x, at.y, at.z, stack);
        item.setDefaultPickUpDelay();
        level.addFreshEntity(item);
        return item;
    }
}
