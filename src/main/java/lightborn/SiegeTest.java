package lightborn;

import com.mojang.authlib.GameProfile;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.phys.Vec3;

/**
 * The Crystal Castle played by itself (tools\build.ps1 -Castle): the walls hold, an undefended crystal falls and the wave
 * comes back as it was, and a plain plan of towers with a stand-in for the player's spells gets through all five waves.
 * {@code -Dlightborn.castle=make} only builds the castle and stops: that world is the one the owner opens.
 */
final class SiegeTest {
    private SiegeTest() {}

    /** What an ordinary player's staff does each second, by wave: picks and better staves make it grow (spell-bench.md). */
    private static final double[] HERO = {0, 5, 7, 10, 14, 18};

    private static final List<String> OUT = new ArrayList<>();
    private static boolean failed;
    private static MinecraftServer server;
    private static Siege game;
    private static int least, part, ticks, waveTicks, lost, planned, turn;
    /** The plans still to play (LIGHTBORN_PLANS: "mixed", "terrace" or a hero's name), the first of which must win. */
    private static final ArrayDeque<String> PLANS = new ArrayDeque<>(
            List.of(System.getenv().getOrDefault("LIGHTBORN_PLANS", "mixed").split(",")));

    /** Scales the stand-in's spells: 0 is towers alone. */
    private static double heroShare;

    private static String plan = next(PLANS);
    private static final StringBuilder STORY = new StringBuilder();

    private static Siege.Save before;

    static void start(MinecraftServer started) {
        server = started;
        if (!CrystalCastle.on(started)) {
            check("castle_world", false, "this world is not a Crystal Castle");
            finish();
            return;
        }
        game = Siege.current();
        if ("make".equals(System.getProperty("lightborn.castle"))) {
            Lightborn.LOG.info("LIGHTBORN CASTLE MADE");
            started.halt(false);
            return;
        }
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            try {
                step();
            } catch (RuntimeException e) {
                Lightborn.LOG.error("LIGHTBORN CASTLE crashed", e);
                check("no_crash", false, e.toString());
                finish();
            }
        });
        started.tickRateManager().requestGameToSprint(10_000_000);
        var pilot = FakePlayer.get(game.level, new GameProfile(UUID.nameUUIDFromBytes("castle".getBytes()), "Keeper"));
        // Out of everyone's reach: only the towers and the stand-in's spells are measured.
        pilot.setPos(Castle.BASE.getX() + .5, Castle.BASE.getY(), Castle.BASE.getZ() + .5);
        game.pilot = pilot;
        game.kit(pilot);
        shut();
    }

    private static void check(String name, boolean ok, String detail) {
        OUT.add(name + (ok ? "=ok" : "=FAIL") + "(" + detail + ")");
        failed |= !ok;
        Lightborn.LOG.info("CASTLE CHECK {}", OUT.getLast());
    }

    /** Whether anyone inside could walk, climb or fly out, and whether every lane is open from gate to crystal. */
    private static void shut() {
        var level = game.level;
        var seen = new HashSet<BlockPos>();
        var next = new ArrayDeque<BlockPos>(List.of(Castle.BASE.above()));
        BlockPos out = null;
        while (!next.isEmpty() && out == null) {
            var at = next.poll();
            if (!seen.add(at)) continue;
            if (Math.max(Math.abs(at.getX()), Math.abs(at.getZ())) > Castle.HALF + 6
                    || at.getY() < (Castle.map == CastleMap.SKY ? CastleThemes.CLOUDS - 12 : 0)) out = at;
            for (var d : Direction.values()) {
                var to = at.relative(d);
                // Above y 58 the game itself carries a player home.
                if (to.getY() > 58 || seen.contains(to)) continue;
                if (level.getBlockState(to).getCollisionShape(level, to).isEmpty()) next.add(to);
            }
        }
        String on = Castle.map.name().toLowerCase(java.util.Locale.ROOT);
        check(
                "nobody_gets_out_" + on,
                out == null,
                out == null ? seen.size() + " open blocks, all inside" : "a way out at " + out);
        for (var lane : Castle.lanes()) {
            String shut = "";
            for (int i = 0; i + 1 < lane.corners(); i++) {
                Vec3 a = lane.corner(i), b = lane.corner(i + 1);
                for (double k = 0; k <= a.distanceTo(b); k++) {
                    Vec3 p = a.lerp(b, k / a.distanceTo(b));
                    if (Math.hypot(p.x - Castle.crystal().x, p.z - Castle.crystal().z) < 5) break;
                    for (int o = -1; o <= 1; o++)
                        for (int y = 0; y < 7; y++) {
                            boolean x = lane.corner(i).x != lane.corner(i + 1).x;
                            var at = BlockPos.containing(p.x + (x ? 0 : o), y, p.z + (x ? o : 0));
                            if (!level.getBlockState(at)
                                    .getCollisionShape(level, at)
                                    .isEmpty()) shut = at + " " + level.getBlockState(at);
                        }
                }
            }
            check(
                    "lane_open_" + on + "_" + lane.name,
                    shut.isEmpty(),
                    shut.isEmpty() ? "three wide and seven high" : shut);
        }
        long lit = 0, dark = 0;
        for (int x = -40; x <= 40; x += 2)
            for (int z = -40; z <= 38; z += 2) {
                var at = new BlockPos(x, Castle.floor(x, z), z);
                if (level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, at) > 2) lit++;
                else dark++;
            }
        Lightborn.LOG.info("CASTLE LIGHT {} lit, {} dark spots", lit, dark);
    }

    private static void step() {
        ticks++;
        switch (part) {
            case 0 -> { // Nobody defends: the crystal falls, and the wave comes back whole.
                if (ticks == 5) {
                    game.raise(
                            SiegeTower.Kind.BALLISTA,
                            new Siege.Spot(new BlockPos(24, Castle.TOP, -30), 180, null, null),
                            null);
                    before = game.save;
                    game.begin(null);
                    // A tower built in the wave must be gone again afterwards.
                    game.raise(SiegeTower.Kind.BALLISTA, new Siege.Spot(new BlockPos(30, 0, 10), 90, null, null), null);
                }
                if (ticks > 6 && ticks % 1200 == 0) Lightborn.LOG.info("CASTLE undefended {} {}", ticks, game.state());
                if (ticks > 10 && game.phase == Siege.Phase.BUILD) {
                    check("undefended_crystal_falls", game.wins() == 0 && game.wave == 1, "after " + ticks / 20 + " s");
                    check(
                            "lost_wave_comes_back_as_it_was",
                            game.save.equals(before.richer(Siege.RETRY))
                                    && game.towers.size() == 1
                                    && game.crystal == Siege.CRYSTAL
                                    && game.foes.isEmpty(),
                            game.state().toString());
                    check(
                            "no_body_left_standing",
                            game.tidy()
                                    && game.level
                                            .getBlockState(new BlockPos(30, 0, 10))
                                            .isAir(),
                            "barriers match towers");
                    game.restore(Siege.Save.fresh(1));
                    next();
                } else if (ticks > 20 * 240) {
                    where();
                    check("undefended_crystal_falls", false, "still " + game.state());
                    game.restore(Siege.Save.fresh(1));
                    next();
                }
            }
            case 1 -> floor();
            case 2 -> range();
            case 3 -> play();
            case 4 -> {
                if (plan.equals("mixed"))
                    check(
                            "second_round_begins",
                            game.round == 2 && game.wave == 1 && game.towers.isEmpty(),
                            "round " + game.round);
                Lightborn.LOG.info(
                        "CASTLE STORY {} (monsters x{}, hero ends at {}): {}",
                        plan,
                        Siege.trial,
                        Math.round(heroShare * 100) / 100.0,
                        STORY);
                STORY.setLength(0);
                if (PLANS.isEmpty()) {
                    finish();
                    return;
                }
                plan = next(PLANS);
                lost = 0;
                again();
                part = 3;
            }
            default -> {}
        }
    }

    private static int rest;

    /** How many rounds the plan is to win. */
    private static int rounds;

    /** The difficulty it is played at, and the skill points the player has spent. */
    private static Siege.Challenge hard; // No value here: the first plan is read before this line would run.

    private static int points;

    /**
     * "squire:0.5:2:3" is the Squire's defenses, a player half as good as the usual one, monsters twice as tough, three
     * rounds one after the other. "cave", "sky" and "sea" are plans for those maps. In place of the toughness a difficulty
     * may stand, with the skill points its player has spent: "mixed:1:hard+8", or "mixed:1:hard+8*1.2" with both.
     */
    private static String next(ArrayDeque<String> plans) {
        var parts = plans.poll().split(":");
        rounds = parts.length > 3 ? Integer.parseInt(parts[3]) : 1;
        heroShare = parts.length > 1 ? Double.parseDouble(parts[1]) : 1;
        hard = Siege.Challenge.MEDIUM;
        points = 0;
        Siege.trial = 1;
        if (parts.length > 2 && Character.isLetter(parts[2].charAt(0))) {
            var times = parts[2].split("\\*");
            if (times.length > 1) Siege.trial = Double.parseDouble(times[1]);
            var how = times[0].split("\\+");
            hard = Siege.Challenge.valueOf(how[0].toUpperCase(java.util.Locale.ROOT));
            points = how.length > 1 ? Integer.parseInt(how[1]) : 0;
        } else if (parts.length > 2) Siege.trial = Double.parseDouble(parts[2]);
        return parts[0];
    }

    private static void next() {
        part++;
        ticks = 0;
    }

    private static void where() {
        for (var f : game.foes)
            Lightborn.LOG.info(
                    "CASTLE foe {} {} at {} hp {} to go {}",
                    f.kind,
                    f.lane,
                    f.mob.blockPosition(),
                    f.mob.getHealth(),
                    Math.round(f.toGo()));
    }

    /** The map a plan is for. */
    private static CastleMap place() {
        return CastleMap.named(plan.toUpperCase(java.util.Locale.ROOT));
    }

    private static void again() {
        game.restore(Siege.Save.fresh(
                1, part < 2 ? CastleMap.CASTLE : place(), part < 2 ? Siege.Challenge.MEDIUM : hard, 0));
        game.forget();
        STANDS.clear();
        roads = null;
        if (part >= 2) shut();
        game.kit(game.pilot);
        CastleLevels.forget(game.pilot);
        if (part < 2 || points == 0) return;
        CastleLevels.gain(game.pilot, 200_000);
        var skills = List.of(
                CastleLevels.Skill.POWER,
                CastleLevels.Skill.HASTE,
                CastleLevels.Skill.MAGIC,
                CastleLevels.Skill.STURDY);
        for (int i = 0; i < points; i++) CastleLevels.learn(game.pilot, skills.get(i % skills.size()));
    }

    // ---------------------------------------------------------------- the ground, and what each tower does

    /** Where a tower may stand: on the floor before the crystal as much as on the terrace, never on the crystal. */
    private static void floor() {
        var no = new ArrayList<String>();
        record Try(int x, int y, int z, String want) {}
        for (var t : List.of(
                new Try(0, 0, 14, null),
                new Try(-5, 0, 26, null),
                new Try(0, 0, 0, null),
                new Try(-22, 0, 14, null),
                new Try(20, Castle.TOP, 30, null),
                new Try(4, 0, 20, "crystal"),
                new Try(0, 0, -41, "gate"),
                new Try(0, 2, 35, "flat"),
                new Try(-4, Castle.TOP, 38, "books"),
                new Try(-7, 0, 16, "Chests"))) {
            String why = game.spot(SiegeTower.Kind.MISSILE, new BlockPos(t.x, t.y, t.z), 180, null)
                    .problem();
            if (t.want == null ? why != null : why == null || !why.contains(t.want))
                no.add(t.x + " " + t.y + " " + t.z + ": " + why);
        }
        for (var at : Castle.chests())
            if (!game.level.getBlockState(at).isAir()
                    || !game.level.getBlockState(at.below()).isFaceSturdy(game.level, at.below(), Direction.UP))
                no.add("no room for the chest at " + at);
        // A world left by 1.0.65, when a tower had only one of four ways to look and there were no chests.
        var old = Siege.Save.CODEC.parse(
                com.mojang.serialization.JsonOps.INSTANCE,
                com.google.gson.JsonParser.parseString("{\"round\":1,\"wave\":2,\"light\":90,\"offer\":[],\"towers\":["
                        + "{\"kind\":\"BALLISTA\",\"at\":[6,6,-16],\"way\":2,\"rank\":2},"
                        + "{\"kind\":\"WALL\",\"at\":[0,0,-2],\"way\":2,\"rank\":1}]}"));
        old.result().ifPresent(game::restore);
        check(
                "old_world_opens",
                old.result().isPresent()
                        && game.light == 90
                        && game.wave == 2
                        && game.towers.size() == 2
                        && game.towers.getFirst().rank == 2
                        && game.towers.stream().noneMatch(t -> Float.isNaN(t.yaw)),
                old.error().map(Object::toString).orElse(game.state().toString()));
        again();
        check("towers_stand_on_the_floor", no.isEmpty(), no.isEmpty() ? "ten places tried" : String.join("; ", no));
        next();
    }

    private static final int LONG = 260;
    private static double plainGo, plainHurt;
    private static float hearts;
    private static SiegeTower tried, friend;
    private static boolean sick;
    private static final List<String> IDLE = new ArrayList<>(), ODD = new ArrayList<>();

    /** Every tower alone in the north lane against ten zombies: each must do what it says, and none may be far off. */
    private static void range() {
        var kinds = SiegeTower.Kind.values();
        int t = ticks % LONG;
        if (t == 1) {
            game.drill();
            tried = null;
            for (int i = 0; i < 10; i++) {
                var foe = SiegeFoe.arrive(
                        game, i < 8 ? SiegeFoe.Kind.ZOMBIE : SiegeFoe.Kind.ARCHER, new Vec3(.5, .1, -14 - i * .7));
                // Tough ones, so that the strong towers show what they can do.
                foe.mob
                        .getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH)
                        .setBaseValue(80);
                foe.mob.setHealth(80);
            }
            friend = null;
            sick = false;
            if (turn > 0) {
                var kind = kinds[turn - 1];
                BlockPos at = new BlockPos(0, 0, -3), end = null;
                if (kind.shape == SiegeTower.Shape.BEAM) {
                    at = new BlockPos(-4, 0, -4);
                    end = new BlockPos(4, 0, -4);
                }
                var spot = game.spot(kind, at, 180, end);
                if (spot.problem() != null) ODD.add(kind + " cannot stand: " + spot.problem());
                tried = game.stand(kind, spot.at(), spot.yaw(), spot.end());
                if (kind == SiegeTower.Kind.BUFF || kind == SiegeTower.Kind.PYLON)
                    friend = game.stand(SiegeTower.Kind.MISSILE, new BlockPos(0, 0, -5), 180, null);
                if (kind.present()) {
                    tried.remove();
                    game.towers.remove(tried);
                    SiegeArms.unwrap(tried);
                }
            }
            game.pilot.setPos(.5, 0, 3);
            game.pilot.setHealth(hearts = 6);
        }
        if (t > 1 && turn > 0) {
            var ill = switch (kinds[turn - 1]) {
                case GAS, SHOCK -> SiegeFoe.Ill.STUN;
                case DARKNESS -> SiegeFoe.Ill.BLIND;
                case DRAIN -> SiegeFoe.Ill.WEAK;
                case ENRAGE -> SiegeFoe.Ill.RAGE;
                case WEB_WALL, SPIDER -> SiegeFoe.Ill.SOFT;
                default -> null;
            };
            if (ill != null && game.foes.stream().anyMatch(f -> f.has(ill))) sick = true;
            if (tried.kind == SiegeTower.Kind.ENSNARE
                    && game.foes.stream()
                            .anyMatch(f -> f.mob.hasEffect(net.minecraft.world.effect.MobEffects.SLOWNESS)))
                sick = true;
            if (tried.kind == SiegeTower.Kind.SHRINE && game.pilot.getAttributeValue(ModAttributes.SPELL_POWER) > 1.2)
                sick = true;
            if (tried.kind.present()
                    && (!game.towers.isEmpty()
                            || game.loot.lying() > 0
                            || game.loot.dropped() > 0
                            || game.foes.size() > 10)) sick = true;
            if (friend != null && (friend.might > 1 && friend.haste > 1 || friend.sight > 1 && friend.guard < 1))
                sick = true;
        }
        if (t == LONG - 1) {
            double go = game.foes.stream().mapToDouble(SiegeFoe::toGo).average().orElse(60);
            int down = 10 - game.foes.size();
            if (turn == 0) plainGo = go;
            else {
                var k = kinds[turn - 1];
                double dealt = tried.dealt;
                boolean helps = switch (k) {
                    case HEALING -> game.pilot.getHealth() > hearts;
                    case WALL, PHYSICAL, MAGIC_WALL -> tried.gone || tried.health < k.health;
                    case GAS,
                            SHRINE,
                            SHOCK,
                            DARKNESS,
                            DRAIN,
                            ENRAGE,
                            ENSNARE,
                            WEB_WALL,
                            SPIDER,
                            BUFF,
                            PYLON,
                            PRESENT,
                            DELUXE,
                            EXTRAVAGANT,
                            EXTRA_DELUXE -> sick;
                    default -> dealt > 0;
                };
                if (!helps) IDLE.add(k.name());
                Lightborn.LOG.info(
                        "CASTLE RANGE {}",
                        String.format(
                                java.util.Locale.ROOT,
                                "%-13s %4d Light %2d DU  harm %5.0f  per 100 Light %5.0f  per DU %4.0f  down %2d  left to go %4.1f (alone %4.1f)  %s",
                                k,
                                k.cost,
                                tried.units(),
                                dealt,
                                dealt * 100 / k.cost,
                                dealt / tried.units(),
                                down,
                                go,
                                plainGo,
                                tried.gone ? "destroyed" : Math.round(tried.health) + "/" + k.health));
            }
            turn++;
            if (turn > kinds.length || System.getenv("LIGHTBORN_NORANGE") != null) {
                check(
                        "every_tower_works",
                        IDLE.isEmpty() && ODD.isEmpty(),
                        IDLE.isEmpty() && ODD.isEmpty() ? kinds.length + " tried" : "idle: " + IDLE + " " + ODD);
                game.pilot.setPos(Castle.BASE.getX() + .5, Castle.BASE.getY(), Castle.BASE.getZ() + .5);
                again();
                next();
            }
        }
    }

    /** One whole round. */
    private static void play() {
        switch (game.phase) {
            case BUILD -> {
                if (game.wins() > 0) {
                    Lightborn.LOG.info("CASTLE wave 5 held in {} s, crystal fell to {}", waveTicks / 20, least);
                    STORY.append("5:").append(least).append(" lost ").append(lost);
                    check(
                            "five_waves_won_" + plan + "_" + (game.round - 1),
                            true,
                            "lost " + lost + " waves on the way");
                    if (game.round <= rounds) {
                        STORY.append(" | round ").append(game.round).append(": ");
                        game.forget();
                        STANDS.clear();
                        return;
                    }
                    next();
                    return;
                }
                if (!game.loot.chests.isEmpty()) {
                    game.loot.openAll();
                    rest = 0;
                }
                // Until the gems out of the chests have come.
                if (game.loot.lying() > 0 && rest++ < 400) return;
                build();
                waveTicks = 0;
                least = 999;
                Lightborn.LOG.info(
                        "CASTLE wave {} begins: {} light left, {} of {} units, towers {}",
                        game.wave,
                        game.light,
                        game.units(),
                        game.room(),
                        list());
                game.begin(null);
            }
            case FIGHT -> {
                waveTicks++;
                least = Math.min(least, Math.round(game.crystal));
                // The stand-in's spells: the monster nearest the crystal, once a second, sometimes two at once.
                if (waveTicks % 20 == 0) {
                    var foes = game.foes.stream()
                            .filter(f -> f.mob.isAlive() && Castle.inside(f.mob.getX(), f.mob.getZ()))
                            .sorted(Comparator.comparingDouble(SiegeFoe::toGo))
                            .limit(2)
                            .toList();
                    for (int i = 0; i < foes.size(); i++)
                        Siege.strike(game.level, foes.get(i).mob, HERO[game.wave] * heroShare * (i == 0 ? 1 : .4));
                }
                if (waveTicks % 100 == 0) {
                    build();
                    int hurt = 0;
                    for (var t : List.copyOf(game.towers))
                        if (t.health < t.kind.health(t.rank) * .5f && game.light > 15) {
                            game.earn(-10);
                            t.mend();
                            hurt++;
                        }
                    if (waveTicks % 600 == 0 && game.wave >= 4)
                        Lightborn.LOG.info(
                                "CASTLE {} did {}",
                                plan,
                                game.towers.stream()
                                        .map(t -> t.kind + "" + t.rank + " " + Math.round(t.dealt) + " ("
                                                + Math.round(t.health) + ")")
                                        .toList());
                    if (waveTicks % 600 == 0)
                        Lightborn.LOG.info("CASTLE {} s {} mended {}", waveTicks / 20, game.state(), hurt);
                }
                if (waveTicks == 20 * 300) where();
                if (waveTicks > 20 * 420) {
                    check("wave_" + game.wave + "_ends", false, game.state().toString());
                    finish();
                }
            }
            case PICK -> {
                var offer = game.offered();
                boolean good = offer.size() == 3
                        && new HashSet<>(offer).size() == 3
                        && offer.stream()
                                        .filter(s -> s.kind == Spell.Kind.ATTACK)
                                        .count()
                                >= 2;
                STORY.append(game.wave - 1).append(':').append(least).append(' ');
                Lightborn.LOG.info(
                        "CASTLE wave {} held in {} s, crystal fell to {}", game.wave - 1, waveTicks / 20, least);
                check(
                        "wave_" + (game.wave - 1) + "_offers_three",
                        good,
                        Siege.names(offer.toArray()) + "; took " + waveTicks / 20 + " s");
                int had = Siege.spells(game.pilot).size();
                // Leaving now and coming back must show the same three books.
                var kept = game.save;
                game.restore(kept);
                check(
                        "offer_kept_" + (game.wave - 1),
                        game.offered().equals(offer),
                        Siege.names(game.offered().toArray()));
                game.choose(game.pilot, 0);
                check(
                        "spell_given_" + (game.wave - 1),
                        Siege.spells(game.pilot).size() == had + 1 && game.phase == Siege.Phase.BUILD,
                        Siege.names(Siege.spells(game.pilot).toArray()));
            }
            case FALLEN -> {
                if (waveTicks != -1) {
                    lost++;
                    STORY.append(game.wave).append(":LOST ");
                    Lightborn.LOG.info("CASTLE wave {} LOST after {} s", game.wave, waveTicks / 20);
                    waveTicks = -1;
                    heroShare *= 1.25;
                    // On the harder games a wave may take many tries: each one brings Light and a wiser player.
                    if (lost > (hard.ordinal() >= Siege.Challenge.HARD.ordinal() ? 9 : 3)) {
                        STORY.append("stuck");
                        if (plan.equals("mixed")) check("five_waves_won_" + plan, false, "stuck on wave " + game.wave);
                        part = 4;
                    }
                }
            }
        }
    }

    private static String list() {
        return Siege.names(game.towers.stream().map(t -> t.kind + "" + t.rank).toArray());
    }

    /** A place in a plan: x, z, and whether it is up on the terrace. */
    private record Place(SiegeTower.Kind kind, int x, int z, boolean up) {}

    private static Place low(SiegeTower.Kind kind, int x, int z) {
        return new Place(kind, x, z, false);
    }

    private static Place high(SiegeTower.Kind kind, int x, int z) {
        return new Place(kind, x, z, true);
    }

    /** A wall in each lane with towers behind it, all on the floor: how one plays Dungeon Defenders. */
    private static final List<Place> MIXED = List.of(
            low(SiegeTower.Kind.SPIKES, 0, -5),
            low(SiegeTower.Kind.MISSILE, -2, 0),
            low(SiegeTower.Kind.MISSILE, 2, 0),
            low(SiegeTower.Kind.ENSNARE, 0, -9),
            low(SiegeTower.Kind.SPIKES, -18, 22),
            low(SiegeTower.Kind.MISSILE, -14, 20),
            low(SiegeTower.Kind.FIREBALL, -14, 24),
            low(SiegeTower.Kind.SPIKES, 18, 22),
            low(SiegeTower.Kind.MISSILE, 14, 20),
            low(SiegeTower.Kind.FIREBALL, 14, 24),
            low(SiegeTower.Kind.HARPOON, 0, 3),
            low(SiegeTower.Kind.SPIKES, -3, -5),
            low(SiegeTower.Kind.SPIKES, 3, -5),
            low(SiegeTower.Kind.LIGHTNING, -11, 22),
            low(SiegeTower.Kind.LIGHTNING, 11, 22),
            low(SiegeTower.Kind.MINE, -20, 18),
            low(SiegeTower.Kind.MINE, 20, 18));

    /** The castle's own towers, up on the terrace and out of reach. */
    private static final List<Place> TERRACE = List.of(
            high(SiegeTower.Kind.BALLISTA, 6, -16),
            high(SiegeTower.Kind.BALLISTA, -9, 2),
            high(SiegeTower.Kind.CANNON, -7, -22),
            high(SiegeTower.Kind.FROST, 6, 5),
            high(SiegeTower.Kind.BALLISTA, -19, 28),
            high(SiegeTower.Kind.STORM, -16, 16),
            high(SiegeTower.Kind.BALLISTA, 19, 28),
            high(SiegeTower.Kind.STORM, 16, 16),
            low(SiegeTower.Kind.FIRE, 0, 6),
            high(SiegeTower.Kind.CANNON, 28, 16),
            high(SiegeTower.Kind.CANNON, -28, 16),
            high(SiegeTower.Kind.FROST, -14, 28),
            high(SiegeTower.Kind.FROST, 14, 28),
            high(SiegeTower.Kind.BALLISTA, 8, -3),
            low(SiegeTower.Kind.WALL, 0, 0),
            low(SiegeTower.Kind.WALL, 3, 0),
            low(SiegeTower.Kind.WALL, -3, 0));

    /** One hero's defenses only: whatever holds and hinders in front, whatever strikes behind, lane after lane. */
    private static List<Place> only(SiegeTower.Hero hero) {
        var front = new ArrayList<SiegeTower.Kind>();
        var back = new ArrayList<SiegeTower.Kind>();
        for (var k : SiegeTower.Kind.values()) {
            if (k.hero != hero
                    || k.shape == SiegeTower.Shape.BEAM && k != SiegeTower.Kind.PHYSICAL && k != SiegeTower.Kind.PROTON)
                continue;
            boolean first = k.shape != SiegeTower.Shape.BODY
                    || k == SiegeTower.Kind.BOUNCER
                    || k == SiegeTower.Kind.SLICE
                    || k == SiegeTower.Kind.ORC
                    || k == SiegeTower.Kind.JACK
                    || k == SiegeTower.Kind.GOLEM;
            (first ? front : back).add(k);
        }
        var out = new ArrayList<Place>();
        for (int depth = 0; depth < 4; depth++)
            for (int lane = 0; lane < 3; lane++) {
                for (int n = 0; n < 2; n++) {
                    var from = n == 0 ? back.isEmpty() ? front : back : front.isEmpty() ? back : front;
                    var kind = from.get((depth + (from == front && back.isEmpty() ? n : 0)) % from.size());
                    int across = depth % 2 == 0 ? -2 : 2,
                            along = n == 0 ? 3 + depth : -3 * (depth / 2) - (depth % 2) * 2;
                    if (n == 1 && from == front) across = depth == 0 ? 0 : across + (depth % 2 == 0 ? -1 : 1);
                    out.add(
                            lane == 0
                                    ? low(kind, across, -5 + along)
                                    : lane == 1
                                            ? low(kind, -18 + along, 22 + across)
                                            : low(kind, 18 - along, 22 + across));
                }
            }
        return out;
    }

    private static List<Place> roads;

    /** For any map: down every road from the crystal outwards, a wall with shooters behind it, then more of both. */
    private static List<Place> roads() {
        if (roads != null) return roads;
        var out = new ArrayList<Place>();
        record Step(SiegeTower.Kind kind, double back, int across, boolean up) {}
        for (var step : List.of(
                new Step(SiegeTower.Kind.SPIKES, 17, 0, false),
                new Step(SiegeTower.Kind.MISSILE, 13, -2, false),
                new Step(SiegeTower.Kind.MISSILE, 13, 2, false),
                new Step(SiegeTower.Kind.HARPOON, 10, 0, false),
                new Step(SiegeTower.Kind.FIREBALL, 15, 2, false),
                new Step(SiegeTower.Kind.SPIKES, 17, 3, false),
                new Step(SiegeTower.Kind.ENSNARE, 20, 0, false),
                new Step(SiegeTower.Kind.LIGHTNING, 11, -2, false),
                new Step(SiegeTower.Kind.SPIKES, 17, -3, false),
                new Step(SiegeTower.Kind.MINE, 22, 0, false),
                new Step(SiegeTower.Kind.MISSILE, 30, 7, true),
                new Step(SiegeTower.Kind.CANNON, 34, -7, true),
                new Step(SiegeTower.Kind.LIGHTNING, 26, 7, true)))
            for (var lane : Castle.lanes()) {
                double left = step.back;
                for (int i = lane.corners() - 1; i > 0; i--) {
                    Vec3 a = lane.corner(i), way = lane.corner(i - 1).subtract(a);
                    if (left > way.length() && i > 1) {
                        left -= way.length();
                        continue;
                    }
                    way = way.normalize();
                    Vec3 at = a.add(way.scale(left)).add(-way.z * step.across, 0, way.x * step.across);
                    int x = (int) Math.floor(at.x), z = (int) Math.floor(at.z);
                    // Two roads that end as one need it once.
                    if (out.stream().noneMatch(p -> p.kind == step.kind && Math.hypot(p.x - x, p.z - z) < 3))
                        out.add(new Place(step.kind, x, z, step.up));
                    break;
                }
            }
        return roads = out;
    }

    private static List<Place> places() {
        if (place() != CastleMap.CASTLE) return roads();
        if (plan.equals("mixed")) return MIXED;
        if (plan.equals("terrace")) return TERRACE;
        return only(SiegeTower.Hero.valueOf(plan.toUpperCase(java.util.Locale.ROOT)));
    }

    /** Back up the lane, the way the monsters come from. */
    private static float against(BlockPos at) {
        Vec3 c = Vec3.atBottomCenterOf(at);
        double least = Double.MAX_VALUE;
        float yaw = 180;
        for (var lane : Castle.lanes())
            for (int i = 1; i < lane.corners(); i++) {
                double d = SpellKit.distToSegment(c.multiply(1, 0, 1), lane.corner(i - 1), lane.corner(i));
                if (d >= least) continue;
                least = d;
                yaw = SiegeTower.yaw(lane.corner(i - 1).subtract(lane.corner(i)));
            }
        return yaw;
    }

    private static final java.util.Map<Place, SiegeTower> STANDS = new java.util.HashMap<>();

    private static void build() {
        for (var p : places()) {
            var kind = p.kind;
            var now = STANDS.get(p);
            if (now != null && game.towers.contains(now)) continue;
            Siege.Spot spot = null;
            boolean there = false;
            // The first free block near the planned one.
            for (int r = 0; r < 4 && spot == null && !there; r++)
                for (int dx = -r; dx <= r && spot == null && !there; dx++)
                    for (int dz = -r; dz <= r && spot == null && !there; dz++) {
                        var at = new BlockPos(p.x + dx, p.up ? Castle.TOP : 0, p.z + dz);
                        // Back after a lost wave: the same tower, set up again.
                        for (var t : game.towers)
                            if (t.kind == kind && t.at.distSqr(at) < 2 && !STANDS.containsValue(t)) {
                                STANDS.put(p, t);
                                there = true;
                            }
                        if (there) break;
                        float yaw = p.up ? Siege.lookout(at) : against(at);
                        BlockPos end = null;
                        if (kind.shape == SiegeTower.Shape.BEAM) {
                            var side = Direction.fromYRot(yaw).getClockWise();
                            at = at.relative(side, -4);
                            end = at.relative(side, 8);
                        }
                        var s = game.spot(kind, at, yaw, end);
                        if (s.problem() == null) spot = s;
                    }
            if (there) continue;
            if (spot == null) {
                if (planned++ < 30) Lightborn.LOG.info("CASTLE no room for {} at {} {}", kind, p.x, p.z);
                continue;
            }
            if (!game.raise(kind, spot, null)) break;
            STANDS.put(p, game.towers.getLast());
        }
        // Only between waves, and never what a missing tower would need.
        if (game.fighting()) return;
        for (var t : game.towers)
            if (t.kind.upgrade(t.rank) > 0 && game.light >= t.kind.upgrade(t.rank) + 60) {
                game.earn(-t.kind.upgrade(t.rank));
                t.raise();
            }
    }

    private static void finish() {
        part = 99;
        Lightborn.LOG.info("LIGHTBORN CASTLE {}: {}", failed ? "FAIL" : "PASS", String.join(", ", OUT));
        server.halt(false);
    }
}
