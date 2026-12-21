package lightborn;

import static lightborn.BossAbilities.area;
import static lightborn.BossAbilities.hit;
import static lightborn.BossAbilities.later;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * The fourth and fifth moves of every roaming boss, and Zomboid's third to fifth (owner, 2026-12-13: every boss has at
 * least five moves, and every attack shows where it lands). Eight attack shapes, each drawn on the ground before it
 * hits and shown when it lands, worn in each boss's own colours, material, sounds and name: shock rings rolling out
 * from it, a meteor of its own stuff on a counting-down circle, eruptions that chase you, a vortex that drags you to a
 * bursting centre, spokes that sweep round it, a cleave across its front, a chain of mines round you, and a leap that
 * lands on you. Each boss takes two shapes none of its first three moves use. The boss swings into each blow (its
 * model's strike pose), timed so the blow lands as the hit does.
 */
public final class BossPatterns {
    private BossPatterns() {}

    /** A boss's look for its new moves: warning and accent dust, its material, and its two sounds. */
    record Theme(int warn, int accent, Block material, SoundEvent windup, SoundEvent impact) {
        DustParticleOptions warnDust() {
            return new DustParticleOptions(warn, 1.6f);
        }

        DustParticleOptions accentDust() {
            return new DustParticleOptions(accent, 1.9f);
        }

        ParticleOptions debris() {
            return new BlockParticleOption(ParticleTypes.BLOCK, material.defaultBlockState());
        }
    }

    enum Shape {
        RINGS,
        METEOR,
        CHASE,
        VORTEX,
        SPOKES,
        CLEAVE,
        MINES,
        LEAP
    }

    record Move(String name, Shape shape) {}

    record Kit(Theme theme, Move... moves) {}

    static Kit kit(BossKind kind) {
        return switch (kind) {
            case GORATH ->
                new Kit(
                        new Theme(
                                0xEF433F,
                                0xB07A48,
                                Blocks.COBBLESTONE,
                                SoundEvents.RAVAGER_ROAR,
                                SoundEvents.GENERIC_EXPLODE.value()),
                        new Move("Quake Leap", Shape.LEAP),
                        new Move("Ground Rings", Shape.RINGS),
                        new Move("Fissure", Shape.CHASE));
            case MAELIS ->
                new Kit(
                        new Theme(
                                0xEEE3F6,
                                0x8E5FB0,
                                Blocks.COBWEB,
                                SoundEvents.SPIDER_AMBIENT,
                                SoundEvents.SLIME_SQUISH),
                        new Move("Web Spokes", Shape.SPOKES),
                        new Move("Egg Sacs", Shape.MINES));
            case BRAMBLEBACK ->
                new Kit(
                        new Theme(
                                0x7FBF3F,
                                0x4E7A2A,
                                Blocks.MOSS_BLOCK,
                                SoundEvents.RAVAGER_ROAR,
                                SoundEvents.SWEET_BERRY_BUSH_BREAK),
                        new Move("Bramble Run", Shape.CHASE),
                        new Move("Thorn Seeds", Shape.MINES));
            case ASTERION ->
                new Kit(
                        new Theme(
                                0xFFD86B,
                                0xFFF4C2,
                                Blocks.GLOWSTONE,
                                SoundEvents.BEACON_POWER_SELECT,
                                SoundEvents.GENERIC_EXPLODE.value()),
                        new Move("Falling Star", Shape.METEOR),
                        new Move("Gravity Rings", Shape.RINGS));
            case OSSKARA ->
                new Kit(
                        new Theme(
                                0x3FE0D0,
                                0x9AA3A8,
                                Blocks.CHISELED_STONE_BRICKS,
                                SoundEvents.BELL_BLOCK,
                                SoundEvents.STONE_BREAK),
                        new Move("Grave Hands", Shape.CHASE),
                        new Move("Falling Tombstone", Shape.METEOR));
            case RIMESHELL ->
                new Kit(
                        new Theme(
                                0xA8E4FF,
                                0xE8F8FF,
                                Blocks.PACKED_ICE,
                                SoundEvents.POLAR_BEAR_WARNING,
                                SoundEvents.GLASS_BREAK),
                        new Move("Frost Whirl", Shape.VORTEX),
                        new Move("Glacier Spines", Shape.SPOKES));
            case BLOOM_STAG ->
                new Kit(
                        new Theme(
                                0xFF9ECF,
                                0xFFE3F1,
                                Blocks.PINK_PETALS,
                                SoundEvents.GOAT_SCREAMING_RAM_IMPACT,
                                SoundEvents.CHERRY_LEAVES_BREAK),
                        new Move("Stag Leap", Shape.LEAP),
                        new Move("Blossom Rings", Shape.RINGS));
            case TIDEBELL ->
                new Kit(
                        new Theme(
                                0x45D6E8,
                                0xC6F6FF,
                                Blocks.PRISMARINE,
                                SoundEvents.ELDER_GUARDIAN_AMBIENT,
                                SoundEvents.GENERIC_SPLASH),
                        new Move("Undertow", Shape.VORTEX),
                        new Move("Geyser Trail", Shape.CHASE));
            case STORMCREST ->
                new Kit(
                        new Theme(
                                0xFFE860,
                                0x9EB4D8,
                                Blocks.TUFF,
                                SoundEvents.PARROT_IMITATE_RAVAGER,
                                SoundEvents.LIGHTNING_BOLT_IMPACT),
                        new Move("Talon Drop", Shape.LEAP),
                        new Move("Lightning Wheel", Shape.SPOKES));
            case LAMPLIGHTER ->
                new Kit(
                        new Theme(
                                0x5FB8FF,
                                0xC9F1FF,
                                Blocks.SOUL_LANTERN,
                                SoundEvents.SOUL_ESCAPE.value(),
                                SoundEvents.SOUL_SAND_BREAK),
                        new Move("Soul Drain", Shape.VORTEX),
                        new Move("Candle Wake", Shape.MINES));
            case FOXFIRE ->
                new Kit(
                        new Theme(
                                0x4FA8FF,
                                0xFF8A3D,
                                Blocks.SOUL_FIRE,
                                SoundEvents.FOX_SCREECH,
                                SoundEvents.FIRECHARGE_USE),
                        new Move("Foxfire Trail", Shape.CHASE),
                        new Move("Will-o'-Wisps", Shape.MINES));
            case SUN_SCARAB ->
                new Kit(
                        new Theme(
                                0xFF9A2E,
                                0xFFE07A,
                                Blocks.SANDSTONE,
                                SoundEvents.BLAZE_SHOOT,
                                SoundEvents.GENERIC_EXPLODE.value()),
                        new Move("Sunfall", Shape.METEOR),
                        new Move("Heat Rings", Shape.RINGS));
            case MOTH_QUEEN ->
                new Kit(
                        new Theme(
                                0x8E7BFF,
                                0xFFE9A8,
                                Blocks.SHROOMLIGHT,
                                SoundEvents.PHANTOM_FLAP,
                                SoundEvents.AMETHYST_CLUSTER_BREAK),
                        new Move("Dust Motes", Shape.MINES),
                        new Move("Wing Beams", Shape.SPOKES));
            case HOARFROST_OWL ->
                new Kit(
                        new Theme(
                                0xCFEFFF,
                                0x7FC8FF,
                                Blocks.PACKED_ICE,
                                SoundEvents.SNOW_GOLEM_SHOOT,
                                SoundEvents.GLASS_BREAK),
                        new Move("Hailstone", Shape.METEOR),
                        new Move("Snow Whirl", Shape.VORTEX));
            case HARVEST_WIGHT ->
                new Kit(
                        new Theme(
                                0xFF9B30,
                                0xE8C25A,
                                Blocks.HAY_BLOCK,
                                SoundEvents.CROP_BREAK,
                                SoundEvents.PLAYER_ATTACK_SWEEP),
                        new Move("Reaping Arc", Shape.CLEAVE),
                        new Move("Scythe Wheel", Shape.SPOKES));
            case LIGHTKEEPER ->
                new Kit(
                        new Theme(
                                0xFFF1A0,
                                0xD8463A,
                                Blocks.STONE_BRICKS,
                                SoundEvents.IRON_GOLEM_ATTACK,
                                SoundEvents.ANVIL_LAND),
                        new Move("Hammer Fists", Shape.CLEAVE),
                        new Move("Lighthouse Beams", Shape.SPOKES));
            case SKYRAY ->
                new Kit(
                        new Theme(
                                0xDDF4FF,
                                0x8FD3FF,
                                Blocks.CALCITE,
                                SoundEvents.BREEZE_WIND_CHARGE_BURST.value(),
                                SoundEvents.LIGHTNING_BOLT_THUNDER),
                        new Move("Wind Rings", Shape.RINGS),
                        new Move("Static Charges", Shape.MINES));
            case TERRACOTTA_TITAN ->
                new Kit(
                        new Theme(
                                0xD9713A,
                                0xF3C34A,
                                Blocks.TERRACOTTA,
                                SoundEvents.IRON_GOLEM_ATTACK,
                                SoundEvents.DECORATED_POT_SHATTER),
                        new Move("Titan Punch", Shape.CLEAVE),
                        new Move("Earthquake Leap", Shape.LEAP));
            case CANOPY_SERPENT ->
                new Kit(
                        new Theme(
                                0x78FF50,
                                0xEC4638,
                                Blocks.MOSS_BLOCK,
                                SoundEvents.CREEPER_PRIMED,
                                SoundEvents.SLIME_SQUISH),
                        new Move("Venom Bloom", Shape.MINES),
                        new Move("Rattle Rings", Shape.RINGS));
            case CINDER_MANTIS ->
                new Kit(
                        new Theme(
                                0xFF7B24,
                                0xFFD66B,
                                Blocks.MAGMA_BLOCK,
                                SoundEvents.BLAZE_AMBIENT,
                                SoundEvents.FIRECHARGE_USE),
                        new Move("Molten Cleave", Shape.CLEAVE),
                        new Move("Cinder Trail", Shape.CHASE));
            case STAINED_SERAPH ->
                new Kit(
                        new Theme(
                                0x52C2FF,
                                0xFF6B9E,
                                Blocks.AMETHYST_BLOCK,
                                SoundEvents.AMETHYST_BLOCK_CHIME,
                                SoundEvents.GLASS_BREAK),
                        new Move("Halo Spokes", Shape.SPOKES),
                        new Move("Judgement Fall", Shape.METEOR));
            case JACKAL_JUDGE ->
                new Kit(
                        new Theme(0xFFD35A, 0x7A5AC8, Blocks.SAND, SoundEvents.HUSK_AMBIENT, SoundEvents.SAND_BREAK),
                        new Move("Khopesh Reap", Shape.CLEAVE),
                        new Move("Grave Sands", Shape.VORTEX));
            case THUNDER_DRUMMER ->
                new Kit(
                        new Theme(
                                0xFFF27A,
                                0x9FB4E8,
                                Blocks.SNOW_BLOCK,
                                SoundEvents.NOTE_BLOCK_BASEDRUM.value(),
                                SoundEvents.LIGHTNING_BOLT_IMPACT),
                        new Move("Thunder Leap", Shape.LEAP),
                        new Move("Storm Spokes", Shape.SPOKES));
            case WITCH_HUT ->
                new Kit(
                        new Theme(
                                0x86E05A,
                                0xF3EBD6,
                                Blocks.BONE_BLOCK,
                                SoundEvents.WITCH_AMBIENT,
                                SoundEvents.BONE_BLOCK_BREAK),
                        new Move("Bone Fence", Shape.RINGS),
                        new Move("Lantern Skulls", Shape.MINES));
            default -> null;
        };
    }

    /** Fires a boss's move by its id, for the photo scenes. */
    public static boolean castFor(String id, int move, ServerLevel level, Mob boss, ServerPlayer target) {
        for (var kind : BossKind.values()) if (kind.id.equals(id)) return cast(kind, move, level, boss, target);
        return false;
    }

    /** Index of a boss's first new move: Zomboid had two moves, the rest three. */
    static int firstNew(BossKind kind) {
        // World bosses are built with five moves of their own (CastleCrabMoves, StarWhaleMoves).
        if (kind.world()) return BossAbilities.MOVES;
        return kind == BossKind.GORATH ? 2 : 3;
    }

    /** Casts move {@code move} (0 to 4) if it is one of the new ones; false when an older move should run. */
    static boolean cast(BossKind kind, int move, ServerLevel level, Mob boss, ServerPlayer target) {
        Kit kit = kit(kind);
        int i = move - firstNew(kind);
        if (kit == null || i < 0 || i >= kit.moves().length) return false;
        Theme th = kit.theme();
        switch (kit.moves()[i].shape()) {
            case RINGS -> rings(level, boss, th);
            case METEOR -> meteor(level, boss, target, th);
            case CHASE -> chase(level, boss, target, th);
            case VORTEX -> vortex(level, boss, target, th);
            case SPOKES -> spokes(level, boss, target, th);
            case CLEAVE -> cleave(level, boss, target, th);
            case MINES -> mines(level, boss, target, th);
            case LEAP -> leap(level, boss, target, th);
        }
        return true;
    }

    // ---------------------------------------------------------------- shared helpers

    /** The boss swings so its blow (the middle of its 16-tick strike) lands on tick {@code hit}. */
    private static void blowAt(ServerLevel level, Mob boss, int hit) {
        later(level, boss, Math.max(1, hit - 7), () -> boss.swingForAttack(InteractionHand.MAIN_HAND));
    }

    private static void brace(Mob boss, int ticks) {
        boss.getNavigation().stop();
        boss.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                net.minecraft.world.effect.MobEffects.SLOWNESS, ticks, 6, false, false));
    }

    private static void play(ServerLevel level, Vec3 at, SoundEvent sound, float pitch) {
        level.playSound(null, at.x, at.y, at.z, sound, SoundSource.HOSTILE, 1.4f, pitch);
    }

    private static Vec3 ground(ServerLevel level, Vec3 at) {
        var feet = SpellKit.standing(level, at);
        return feet != null ? Vec3.atBottomCenterOf(feet) : at;
    }

    private static Vec3 flat(Vec3 v) {
        Vec3 f = v.multiply(1, 0, 1);
        return f.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : f.normalize();
    }

    /** A burst where a blow lands: its accent, its material's debris and a flash, then its impact sound. */
    private static void burst(ServerLevel level, Vec3 c, double radius, Theme th) {
        level.sendParticles(
                th.accentDust(), c.x, c.y + .4, c.z, (int) (14 * radius), radius * .45, .3, radius * .45, 0);
        level.sendParticles(th.debris(), c.x, c.y + .3, c.z, (int) (18 * radius), radius * .4, .2, radius * .4, .15);
        level.sendParticles(ParticleTypes.EXPLOSION, c.x, c.y + .4, c.z, 1, 0, 0, 0, 0);
        play(level, c, th.impact(), .9f);
    }

    /** A chunk of the boss's material that bursts out of the ground at {@code c} and sinks back. */
    private static void upheave(ServerLevel level, Vec3 c, Theme th, float size) {
        var d = SpellKit.effectBlock(level, c.add(0, -.6, 0), th.material().defaultBlockState());
        if (d == null) return;
        var rng = level.getRandom();
        var rot = new Quaternionf()
                .rotationXYZ(
                        (float) (rng.nextDouble() - .5) * .9f,
                        (float) rng.nextDouble() * 6.28f,
                        (float) (rng.nextDouble() - .5) * .9f);
        SpellKit.centred(d, .1f, rot, 0);
        Scheduler.later(1, () -> {
            if (d.isRemoved()) return;
            d.setPos(c.x, c.y + size * .35, c.z);
            SpellKit.centred(d, size, rot, 3);
        });
        Scheduler.later(14, () -> {
            if (d.isRemoved()) return;
            d.setPos(c.x, c.y - size * .2, c.z);
            SpellKit.centred(d, size * .3f, rot, 6);
        });
        SpellKit.dropLater(d, 21);
    }

    private static void lane(ServerLevel level, Vec3 a, Vec3 b, DustParticleOptions dust) {
        SpellKit.line(level, a.add(0, .15, 0), b.add(0, .15, 0), dust, .45);
    }

    // ---------------------------------------------------------------- the eight shapes

    /**
     * Shock rings: it rears and three rings of its material roll out from it one after another, 2 to 13 blocks. A
     * ring hurts what it passes under, so jump it or be past it. Each ring is drawn where it is, every tick.
     */
    private static void rings(ServerLevel level, Mob boss, Theme th) {
        brace(boss, 70);
        Vec3 c = boss.position();
        play(level, c, th.windup(), .8f);
        for (int t = 0; t < 18; t += 3)
            later(level, boss, t, () -> Bosses.ring(level, c.add(0, .1, 0), 2.2, th.warnDust(), 24));
        blowAt(level, boss, 18);
        Set<UUID> struck = new HashSet<>();
        for (int k = 0; k < 3; k++) {
            int start = 18 + k * 12;
            for (int t = 0; t <= 22; t++) {
                int tick = t;
                later(level, boss, start + tick, () -> {
                    double r = 2 + tick * .5;
                    Bosses.ring(level, c.add(0, .2, 0), r, th.accentDust(), (int) (r * 7));
                    if (tick % 2 == 0) Bosses.ring(level, c.add(0, .35, 0), r, th.debris(), (int) (r * 4));
                    if (tick == 0) play(level, c, th.impact(), 1.1f);
                    area(level, c, r + .8, p -> {
                        double d = p.position().subtract(c).multiply(1, 0, 1).length();
                        if (d < r - .8 || !p.onGround() || !struck.add(p.getUUID())) return;
                        hit(level, boss, p, 6);
                    });
                });
            }
            later(level, boss, start + 23, struck::clear);
        }
    }

    /**
     * Meteor: a circle marks where you stand and an inner ring shrinks inside it as a countdown; a great block of its
     * material falls out of the sky onto it and shatters.
     */
    private static void meteor(ServerLevel level, Mob boss, ServerPlayer target, Theme th) {
        brace(boss, 30);
        Vec3 c = ground(level, target.position());
        double radius = 3.5;
        play(level, boss.position(), th.windup(), .9f);
        for (int t = 0; t < 34; t += 2) {
            int tick = t;
            later(level, boss, t, () -> {
                Bosses.ring(level, c.add(0, .1, 0), radius, th.warnDust(), 34);
                Bosses.ring(level, c.add(0, .1, 0), radius * (1 - tick / 34.0), th.accentDust(), 22);
            });
        }
        blowAt(level, boss, 10);
        var rock = SpellKit.effectBlock(level, c.add(0, 20, 0), th.material().defaultBlockState());
        if (rock != null) {
            var spin = new Quaternionf().rotationXYZ(.4f, .7f, .2f);
            SpellKit.centred(rock, 2.6f, spin, 0);
            for (int t = 22; t <= 34; t++) {
                int tick = t;
                Scheduler.later(t, () -> {
                    if (rock.isRemoved()) return;
                    double f = (tick - 22) / 12.0;
                    rock.setPos(c.x, c.y + 20 * (1 - f * f), c.z);
                    SpellKit.centred(rock, 2.6f, new Quaternionf(spin).rotateY(tick * .3f), 1);
                    level.sendParticles(th.accentDust(), c.x, c.y + 20 * (1 - f * f) + 1.5, c.z, 4, .5, .5, .5, 0);
                });
            }
            SpellKit.dropLater(rock, 36);
        }
        later(level, boss, 34, () -> {
            burst(level, c, radius, th);
            for (int k = 0; k < 5; k++) {
                double a = k * Math.PI * 2 / 5;
                upheave(level, c.add(Math.cos(a) * 2, 0, Math.sin(a) * 2), th, 1.1f);
            }
            area(level, c, radius, p -> {
                if (!hit(level, boss, p, 9)) return;
                double keep = 1 - p.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
                p.setDeltaMovement(p.getDeltaMovement().add(0, .6 * keep, 0));
                p.needsSync = true;
            });
        });
    }

    /**
     * Chasing eruptions: seven spots are marked one after another from it toward wherever you are now, each erupting
     * in a burst of its material ten ticks after it is marked. Keep moving sideways.
     */
    private static void chase(ServerLevel level, Mob boss, ServerPlayer target, Theme th) {
        brace(boss, 60);
        play(level, boss.position(), th.windup(), .9f);
        Vec3[] at = {boss.position()};
        Set<UUID> struck = new HashSet<>();
        blowAt(level, boss, 14);
        for (int k = 0; k < 7; k++) {
            int mark = 4 + k * 6;
            later(level, boss, mark, () -> {
                Vec3 toward = flat(target.position().subtract(at[0]));
                double step = Math.min(2.6, Math.max(1.2, target.position().distanceTo(at[0])));
                Vec3 spot = ground(level, at[0].add(toward.scale(step)));
                at[0] = spot;
                for (int t = 0; t < 10; t += 3)
                    later(level, boss, t, () -> Bosses.ring(level, spot.add(0, .1, 0), 1.6, th.warnDust(), 16));
                later(level, boss, 10, () -> {
                    upheave(level, spot, th, 1.5f);
                    level.sendParticles(th.debris(), spot.x, spot.y + .5, spot.z, 20, .5, .6, .5, .2);
                    level.sendParticles(th.accentDust(), spot.x, spot.y + 1, spot.z, 16, .4, .8, .4, 0);
                    play(level, spot, th.impact(), 1.2f);
                    area(level, spot, 1.7, p -> {
                        if (struck.add(p.getUUID())) hit(level, boss, p, 5);
                    });
                });
            });
        }
    }

    /**
     * Vortex: a spinning ring of its colour opens round you and drags you toward its marked heart for two seconds, then
     * the heart bursts. Run outward against the pull.
     */
    private static void vortex(ServerLevel level, Mob boss, ServerPlayer target, Theme th) {
        brace(boss, 50);
        Vec3 c = ground(level, target.position());
        double radius = 6, heart = 2;
        play(level, c, th.windup(), .7f);
        for (int t = 0; t < 44; t++) {
            int tick = t;
            later(level, boss, t, () -> {
                double spin = tick * .25;
                for (int k = 0; k < 3; k++) {
                    double a = spin + k * Math.PI * 2 / 3;
                    for (int j = 0; j < 10; j++) {
                        double r = radius * (1 - j / 12.0), aa = a + j * .25;
                        level.sendParticles(
                                th.accentDust(),
                                c.x + Math.cos(aa) * r,
                                c.y + .3,
                                c.z + Math.sin(aa) * r,
                                1,
                                0,
                                0,
                                0,
                                0);
                    }
                }
                if (tick % 3 == 0) {
                    Bosses.ring(level, c.add(0, .1, 0), radius, th.warnDust(), 40);
                    Bosses.ring(level, c.add(0, .1, 0), heart, th.warnDust(), 18);
                }
                if (tick > 6)
                    area(level, c, radius, p -> {
                        Vec3 in = c.subtract(p.position()).multiply(1, 0, 1);
                        if (in.lengthSqr() < .2) return;
                        double keep = 1 - p.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
                        p.setDeltaMovement(
                                p.getDeltaMovement().add(in.normalize().scale(.07 * keep)));
                        p.needsSync = true;
                    });
            });
        }
        blowAt(level, boss, 44);
        later(level, boss, 44, () -> {
            burst(level, c, heart + 1, th);
            upheave(level, c, th, 2.2f);
            area(level, c, heart + .5, p -> hit(level, boss, p, 9));
        });
    }

    /**
     * Spokes: four lines are drawn out from it; then they turn a quarter round it over two seconds, and whatever a
     * turning spoke passes over is struck. Stand between two spokes and turn with them.
     */
    private static void spokes(ServerLevel level, Mob boss, ServerPlayer target, Theme th) {
        brace(boss, 70);
        Vec3 c = boss.position();
        double length = 11, base = Math.atan2(target.getZ() - c.z, target.getX() - c.x) + Math.PI / 4;
        int sweep = 40;
        play(level, c, th.windup(), .8f);
        for (int t = 0; t < 20; t += 3)
            later(level, boss, t, () -> {
                for (int k = 0; k < 4; k++) {
                    double a = base + k * Math.PI / 2;
                    lane(level, c, c.add(Math.cos(a) * length, 0, Math.sin(a) * length), th.warnDust());
                }
            });
        blowAt(level, boss, 20);
        Set<UUID> struck = new HashSet<>();
        for (int t = 0; t <= sweep; t++) {
            int tick = t;
            later(level, boss, 20 + t, () -> {
                double turn = base + (Math.PI / 2) * tick / sweep;
                for (int k = 0; k < 4; k++) {
                    double a = turn + k * Math.PI / 2;
                    Vec3 tip = c.add(Math.cos(a) * length, 0, Math.sin(a) * length);
                    SpellKit.line(level, c.add(0, .6, 0), tip.add(0, .6, 0), th.accentDust(), .6);
                    if (tick % 4 == 0) level.sendParticles(th.debris(), tip.x, tip.y + .3, tip.z, 6, .3, .2, .3, .1);
                    area(level, c, length, p -> {
                        if (struck.contains(p.getUUID())) return;
                        if (SpellKit.distToSegment(p.position(), c, tip) < 1 && hit(level, boss, p, 6))
                            struck.add(p.getUUID());
                    });
                }
                if (tick % 10 == 0) play(level, c, th.impact(), 1.3f);
            });
        }
    }

    /**
     * Cleave: a half-moon is drawn across the ground in front of it, six blocks out, and it brings its weapon or arms
     * down through the whole of it. Get behind it or out of reach.
     */
    private static void cleave(ServerLevel level, Mob boss, ServerPlayer target, Theme th) {
        brace(boss, 30);
        Vec3 c = boss.position();
        Vec3 face = flat(target.position().subtract(c));
        double reach = 6.5, faceAngle = Math.atan2(face.z, face.x);
        boss.setYRot((float) Math.toDegrees(Math.atan2(-face.x, face.z)));
        boss.setYBodyRot(boss.getYRot());
        play(level, c, th.windup(), .8f);
        for (int t = 0; t < 22; t += 3)
            later(level, boss, t, () -> {
                for (int k = 0; k <= 12; k++) {
                    double a = faceAngle - Math.PI / 2 + k * Math.PI / 12;
                    lane(level, c, c.add(Math.cos(a) * reach, 0, Math.sin(a) * reach), th.warnDust());
                }
            });
        blowAt(level, boss, 22);
        later(level, boss, 22, () -> {
            for (int k = 0; k <= 16; k++) {
                double a = faceAngle - Math.PI / 2 + k * Math.PI / 16, r = reach * .75;
                Vec3 at = c.add(Math.cos(a) * r, 0, Math.sin(a) * r);
                level.sendParticles(ParticleTypes.SWEEP_ATTACK, at.x, at.y + 1, at.z, 1, 0, 0, 0, 0);
                level.sendParticles(th.accentDust(), at.x, at.y + .8, at.z, 6, .5, .4, .5, 0);
                if (k % 4 == 0) upheave(level, ground(level, at), th, 1.2f);
            }
            play(level, c, th.impact(), .8f);
            area(level, c, reach, p -> {
                Vec3 to = p.position().subtract(c).multiply(1, 0, 1);
                if (to.lengthSqr() > .5 && to.normalize().dot(face) < 0) return;
                if (!hit(level, boss, p, 9)) return;
                double keep = 1 - p.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
                p.setDeltaMovement(
                        p.getDeltaMovement().add(face.scale(1.1 * keep)).add(0, .4 * keep, 0));
                p.needsSync = true;
            });
        });
    }

    /** Mines: seven small circles are scattered round you; after a second they go off one after another. */
    private static void mines(ServerLevel level, Mob boss, ServerPlayer target, Theme th) {
        brace(boss, 30);
        Vec3 centre = target.position();
        var rng = level.getRandom();
        play(level, boss.position(), th.windup(), 1f);
        blowAt(level, boss, 8);
        Set<UUID> struck = new HashSet<>();
        for (int k = 0; k < 7; k++) {
            double a = rng.nextDouble() * Math.PI * 2, r = k == 0 ? 0 : 2 + rng.nextDouble() * 4.5;
            Vec3 spot = ground(level, centre.add(Math.cos(a) * r, 0, Math.sin(a) * r));
            int fuse = 22 + k * 5;
            for (int t = 0; t < fuse; t += 3) {
                int tick = t;
                later(level, boss, t, () -> {
                    Bosses.ring(level, spot.add(0, .1, 0), 1.8, th.warnDust(), 16);
                    if (tick % 6 == 0)
                        level.sendParticles(th.accentDust(), spot.x, spot.y + .3, spot.z, 3, .2, .1, .2, 0);
                });
            }
            later(level, boss, fuse, () -> {
                burst(level, spot, 1.8, th);
                area(level, spot, 1.9, p -> {
                    if (struck.add(p.getUUID())) hit(level, boss, p, 6);
                });
            });
        }
    }

    /**
     * Leap: a circle marks where you stand; it crouches, springs in a high arc and lands on the circle, and a ring of
     * its material bursts out where it lands.
     */
    private static void leap(ServerLevel level, Mob boss, ServerPlayer target, Theme th) {
        Vec3 c = ground(level, target.position());
        double radius = 4.5;
        boss.getNavigation().stop();
        play(level, boss.position(), th.windup(), .7f);
        for (int t = 0; t < 40; t += 2)
            later(level, boss, t, () -> Bosses.ring(level, c.add(0, .1, 0), radius, th.warnDust(), 36));
        later(level, boss, 14, () -> {
            Vec3 from = boss.position();
            for (int t = 1; t <= 16; t++) {
                int tick = t;
                later(level, boss, t, () -> {
                    double f = tick / 16.0;
                    Vec3 at = from.lerp(c, f).add(0, Math.sin(f * Math.PI) * 7, 0);
                    boss.setPos(at.x, at.y, at.z);
                    boss.setDeltaMovement(Vec3.ZERO);
                    boss.fallDistance = 0;
                    level.sendParticles(th.accentDust(), at.x, at.y + 1, at.z, 6, .6, .4, .6, 0);
                });
            }
        });
        blowAt(level, boss, 30);
        later(level, boss, 31, () -> {
            burst(level, c, radius, th);
            for (int k = 0; k < 8; k++) {
                double a = k * Math.PI / 4;
                upheave(level, ground(level, c.add(Math.cos(a) * 3, 0, Math.sin(a) * 3)), th, 1.3f);
            }
            Bosses.ring(level, c.add(0, .3, 0), radius, th.debris(), 50);
            area(level, c, radius, p -> {
                if (!hit(level, boss, p, 8)) return;
                double keep = 1 - p.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
                Vec3 away = flat(p.position().subtract(c));
                p.setDeltaMovement(
                        p.getDeltaMovement().add(away.scale(.9 * keep)).add(0, .5 * keep, 0));
                p.needsSync = true;
            });
        });
    }

    /** The names of a boss's new moves, for the README and its tests. */
    static java.util.List<String> names(BossKind kind) {
        Kit kit = kit(kind);
        return kit == null
                ? java.util.List.of()
                : java.util.Arrays.stream(kit.moves()).map(Move::name).toList();
    }
}
