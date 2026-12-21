package lightborn;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Each boss cycles through its active moves. Half-health moves have their own triggers. */
final class BossAbilities {
    private BossAbilities() {}

    /** Every boss cycles five moves (owner, 2026-12-13: at least five); the new ones live in {@link BossPatterns}. */
    static final int MOVES = 5;

    static void cast(BossKind kind, int step, ServerLevel level, Mob boss, ServerPlayer target) {
        int move = Math.floorMod(step, MOVES);
        if (BossPatterns.cast(kind, move, level, boss, target)) return;
        // The older moves land a second or so after they are cast; the boss throws itself into the cast.
        // A world boss times its own blows (CastleCrabMoves).
        if (!kind.world()) boss.swingForAttack(net.minecraft.world.InteractionHand.MAIN_HAND);
        switch (kind) {
            case GORATH -> {
                if (move == 0) slam(level, boss, 5.5, Balance.GORATH_SLAM_HIT, 20);
                else boulder(level, boss, target.position());
            }
            case MAELIS -> {
                if (move == 0) webs(level, boss, target.position());
                else if (move == 1) pounce(level, boss, target.position());
                else {
                    sound(level, boss.position(), SoundEvents.SPIDER_AMBIENT);
                    for (int i = 0; i < 4; i++) Bosses.add(level, boss, EntityTypes.CAVE_SPIDER, boss.position());
                }
            }
            case BRAMBLEBACK -> RoamingBossMoves.cast(move, level, boss, target);
            case ASTERION, OSSKARA -> AncientBossMoves.cast(kind, move, level, boss, target);
            case RIMESHELL -> RimeshellMoves.cast(move, level, boss, target);
            case BLOOM_STAG -> BloomStagMoves.cast(move, level, boss, target);
            case TIDEBELL -> TidebellMoves.cast(move, level, boss, target);
            case STORMCREST -> StormcrestMoves.cast(move, level, boss, target);
            case LAMPLIGHTER -> LamplighterMoves.cast(move, level, boss, target);
            case FOXFIRE -> FoxfireMoves.cast(move, level, boss, target);
            case SUN_SCARAB -> SunScarabMoves.cast(move, level, boss, target);
            case MOTH_QUEEN -> MothQueenMoves.cast(move, level, boss, target);
            case HOARFROST_OWL -> HoarfrostOwlMoves.cast(move, level, boss, target);
            case HARVEST_WIGHT -> HarvestWightMoves.cast(move, level, boss, target);
            case LIGHTKEEPER -> LightkeeperMoves.cast(move, level, boss, target);
            case SKYRAY -> SkyrayMoves.cast(move, level, boss, target);
            case TERRACOTTA_TITAN -> TerracottaTitanMoves.cast(move, level, boss, target);
            case CANOPY_SERPENT -> CanopySerpentMoves.cast(move, level, boss, target);
            case CINDER_MANTIS -> CinderMantisMoves.cast(move, level, boss, target);
            case STAINED_SERAPH -> StainedSeraphMoves.cast(move, level, boss, target);
            case CASTLE_CRAB -> CastleCrabMoves.cast(move, level, boss, target);
            case STAR_WHALE -> StarWhaleMoves.cast(move, level, boss, target);
            case TEMPLE_MAMMOTH -> TempleMammothMoves.cast(move, level, boss, target);
            case FORGE_COLOSSUS -> ForgeColossusMoves.cast(move, level, boss, target);
            case CORAL_NAUTILUS -> CoralNautilusMoves.cast(move, level, boss, target);
            case ELDER_WORLD_TREE -> ElderWorldTreeMoves.cast(move, level, boss, target);
            case ECLIPSE_LEVIATHAN -> EclipseLeviathanMoves.cast(move, level, boss, target);
            case ASTRAL_SENTINEL -> AstralSentinelMoves.cast(move, level, boss, target);
            case ASTRAL_CHOIR -> AstralChoirMoves.cast(move, level, boss, target);
            case JACKAL_JUDGE -> JackalJudgeMoves.cast(move, level, boss, target);
            case THUNDER_DRUMMER -> ThunderDrummerMoves.cast(move, level, boss, target);
            case WITCH_HUT -> WitchHutMoves.cast(move, level, boss, target);
            case NAGLFAR, GREAT_MOAI, LAMASSU, WORLD_TURTLE, ANANSI, BALORS_EYE -> {
                if (boss instanceof Colossus giant) giant.cast(move, level, target);
            }
            default -> {} // Retired fights are discarded before they can act.
        }
    }

    static void gorathEnrage(ServerLevel level, Mob boss) {
        for (int i = 0; i < Balance.GORATH_ENRAGE_GIANTS; i++)
            Bosses.add(level, boss, ModEntities.GIANT_ZOMBIE, boss.position());
    }

    private static void slam(ServerLevel level, Mob boss, double radius, float damage, int delay) {
        sound(level, boss.position(), SoundEvents.RAVAGER_ROAR);
        var dust = new DustParticleOptions(0xEF433F, 1.5f);
        Bosses.ring(level, boss.position(), radius, dust, 48);
        later(level, boss, delay / 2, () -> Bosses.ring(level, boss.position(), radius, dust, 48));
        later(level, boss, delay, () -> {
            Vec3 at = boss.position();
            sound(level, at, SoundEvents.GENERIC_EXPLODE.value());
            level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + 0.3, at.z, 14, 1.2, 0.2, 1.2, 0);
            area(level, at, radius, p -> {
                hit(level, boss, p, damage);
                double lift = 0.9 * (1 - p.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
                p.setDeltaMovement(p.getDeltaMovement().add(0, lift, 0));
                p.needsSync = true;
            });
        });
    }

    private static void boulder(ServerLevel level, Mob boss, Vec3 at) {
        sound(level, boss.position(), SoundEvents.STONE_BREAK);
        var dust = new DustParticleOptions(0xE6A261, 1.4f);
        Bosses.ring(level, at, Balance.BOULDER_RADIUS, dust, 36);
        later(level, boss, 8, () -> {
            Bosses.ring(level, at, Balance.BOULDER_RADIUS, dust, 36);
            FireSpells.thrownRock(level, boss.getEyePosition(), at, Balance.BOULDER_FLIGHT, () -> {
                if (!boss.isAlive() || boss.level() != level) return;
                sound(level, at, SoundEvents.STONE_BREAK);
                var stone = new net.minecraft.core.particles.BlockParticleOption(
                        ParticleTypes.BLOCK, net.minecraft.world.level.block.Blocks.COBBLESTONE.defaultBlockState());
                level.sendParticles(stone, at.x, at.y + .4, at.z, 40, 1.2, .3, 1.2, .2);
                level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + .4, at.z, 2, .6, .1, .6, 0);
                Bosses.ring(level, at.add(0, .2, 0), Balance.BOULDER_RADIUS, dust, 36);
                area(level, at, Balance.BOULDER_RADIUS, p -> hit(level, boss, p, Balance.BOULDER_HIT));
            });
        });
    }

    private static void webs(ServerLevel level, Mob boss, Vec3 at) {
        Bosses.ring(level, at, Balance.WEB_BURST_RADIUS, new DustParticleOptions(0xEEE3F6, 1.5f), 32);
        sound(level, at, SoundEvents.SPIDER_AMBIENT);
        later(level, boss, 12, () -> {
            BlockPos center = BlockPos.containing(at);
            int radius = (int) Balance.WEB_BURST_RADIUS;
            for (int x = -radius; x <= radius; x++)
                for (int z = -radius; z <= radius; z++) {
                    if (x * x + z * z > radius * radius || ((x + z) & 1) != 0) continue;
                    var spot = SpellKit.standing(level, Vec3.atBottomCenterOf(center.offset(x, 0, z)));
                    if (spot != null) WeaverSpider.spin(level, spot, Balance.BOSS_WEB_TICKS);
                }
        });
    }

    private static void pounce(ServerLevel level, Mob boss, Vec3 at) {
        sound(level, boss.position(), SoundEvents.SPIDER_AMBIENT);
        Bosses.ring(level, at, 3.5, new DustParticleOptions(0xA977BC, 1.5f), 32);
        later(level, boss, 12, () -> {
            Vec3 horizontal = at.subtract(boss.position()).multiply(1, 0, 1);
            boss.setDeltaMovement(horizontal
                    .normalize()
                    .scale(Math.min(1.5, horizontal.length() * 0.11))
                    .add(0, 0.8, 0));
            boss.needsSync = true;
            slam(level, boss, 3.5, Balance.BOSS_POUNCE_HIT, 18);
        });
    }

    static void area(ServerLevel level, Vec3 at, double radius, Consumer<ServerPlayer> effect) {
        List<ServerPlayer> players = level.getEntitiesOfClass(
                ServerPlayer.class,
                new AABB(at, at).inflate(radius),
                p -> Hordes.huntable(p) && p.distanceToSqr(at) <= radius * radius);
        players.forEach(effect);
    }

    static boolean hit(ServerLevel level, Mob boss, ServerPlayer player, float amount) {
        return Hordes.huntable(player)
                && player.hurtServer(level, level.damageSources().mobAttack(boss), amount);
    }

    static void later(ServerLevel level, Mob boss, int delay, Runnable action) {
        Scheduler.later(delay, () -> {
            if (boss.isAlive() && boss.level() == level && !boss.isRemoved()) action.run();
        });
    }

    static void sound(ServerLevel level, Vec3 at, SoundEvent event) {
        level.playSound(null, at.x, at.y, at.z, event, SoundSource.HOSTILE, 1.25f, 0.8f);
    }
}
