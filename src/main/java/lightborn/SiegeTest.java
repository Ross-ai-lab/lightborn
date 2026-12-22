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
    private static int least, part, ticks, waveTicks, lost, planned;
    /** LIGHTBORN_HERO scales the stand-in's spells: 0 is towers alone. */
    private static double heroShare = Double.parseDouble(System.getenv().getOrDefault("LIGHTBORN_HERO", "1"));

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
            if (Math.max(Math.abs(at.getX()), Math.abs(at.getZ())) > Castle.HALF + 6 || at.getY() < 0) out = at;
            for (var d : Direction.values()) {
                var to = at.relative(d);
                // Above y 58 the game itself carries a player home.
                if (to.getY() > 58 || seen.contains(to)) continue;
                if (level.getBlockState(to).getCollisionShape(level, to).isEmpty()) next.add(to);
            }
        }
        check(
                "nobody_gets_out",
                out == null,
                out == null ? seen.size() + " open blocks, all inside" : "a way out at " + out);
        for (var lane : Castle.Lane.values()) {
            String shut = "";
            for (int i = 0; i + 1 < lane.corners(); i++) {
                Vec3 a = lane.corner(i), b = lane.corner(i + 1);
                for (double k = i == 0 ? 0 : 0; k <= a.distanceTo(b); k++) {
                    Vec3 p = a.lerp(b, k / a.distanceTo(b));
                    if (Math.hypot(p.x - Castle.CRYSTAL.x, p.z - Castle.CRYSTAL.z) < 5) break;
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
                    "lane_open_" + lane.name().toLowerCase(java.util.Locale.ROOT),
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
                            new Siege.Spot(new BlockPos(24, Castle.TOP, -30), Direction.NORTH, null),
                            null);
                    before = game.save;
                    game.begin(null);
                    // A tower built in the wave must be gone again afterwards.
                    game.raise(
                            SiegeTower.Kind.BALLISTA,
                            new Siege.Spot(new BlockPos(30, Castle.TOP, -30), Direction.NORTH, null),
                            null);
                }
                if (ticks > 6 && ticks % 1200 == 0) Lightborn.LOG.info("CASTLE undefended {} {}", ticks, game.state());
                if (ticks > 10 && game.phase == Siege.Phase.BUILD) {
                    check("undefended_crystal_falls", game.wins() == 0 && game.wave == 1, "after " + ticks / 20 + " s");
                    check(
                            "lost_wave_comes_back_as_it_was",
                            game.save.equals(before)
                                    && game.towers.size() == 1
                                    && game.crystal == Siege.CRYSTAL
                                    && game.foes.isEmpty(),
                            game.state().toString());
                    check(
                            "no_body_left_standing",
                            game.tidy()
                                    && game.level
                                            .getBlockState(new BlockPos(30, Castle.TOP, -30))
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
            case 1 -> play();
            case 2 -> {
                check(
                        "second_round_begins",
                        game.round == 2 && game.wave == 1 && game.towers.isEmpty(),
                        "round " + game.round);
                finish();
            }
            default -> {}
        }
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

    /** One whole round. */
    private static void play() {
        switch (game.phase) {
            case BUILD -> {
                if (game.wins() > 0) {
                    Lightborn.LOG.info("CASTLE wave 5 held in {} s, crystal fell to {}", waveTicks / 20, least);
                    check("five_waves_won", true, "lost " + lost + " waves on the way");
                    next();
                    return;
                }
                build();
                waveTicks = 0;
                least = 999;
                Lightborn.LOG.info("CASTLE wave {} begins: {} light left, towers {}", game.wave, game.light, list());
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
                    Lightborn.LOG.info("CASTLE wave {} LOST after {} s", game.wave, waveTicks / 20);
                    waveTicks = -1;
                    heroShare *= 1.25;
                    if (lost > 3) {
                        check("five_waves_won", false, "stuck on wave " + game.wave);
                        finish();
                    }
                }
            }
        }
    }

    private static String list() {
        return Siege.names(game.towers.stream().map(t -> t.kind + "" + t.rank).toArray());
    }

    /** A plain plan: a tower where a lane bends, then more beside it, barricades last. Never clever. */
    private static final Object[][] PLAN = {
        {SiegeTower.Kind.BALLISTA, 6, -16}, {SiegeTower.Kind.BALLISTA, -9, 2}, {SiegeTower.Kind.CANNON, -7, -22},
        {SiegeTower.Kind.FROST, 6, 5}, {SiegeTower.Kind.BALLISTA, -19, 28}, {SiegeTower.Kind.STORM, -16, 16},
        {SiegeTower.Kind.BALLISTA, 19, 28}, {SiegeTower.Kind.STORM, 16, 16}, {SiegeTower.Kind.FIRE, 0, 6},
        {SiegeTower.Kind.CANNON, 28, 16}, {SiegeTower.Kind.CANNON, -28, 16}, {SiegeTower.Kind.FROST, -14, 28},
        {SiegeTower.Kind.FROST, 14, 28}, {SiegeTower.Kind.BALLISTA, 8, -3}, {SiegeTower.Kind.WALL, 0, 0},
        {SiegeTower.Kind.WALL, 3, 0}, {SiegeTower.Kind.WALL, -3, 0},
    };

    private static void build() {
        for (var p : PLAN) {
            var kind = (SiegeTower.Kind) p[0];
            Siege.Spot spot = null;
            boolean there = false;
            // The first free block near the planned one.
            for (int r = 0; r < 5 && spot == null && !there; r++)
                for (int dx = -r; dx <= r && spot == null && !there; dx++)
                    for (int dz = -r; dz <= r && spot == null && !there; dz++) {
                        var at = new BlockPos((int) p[1] + dx, kind.lane ? 0 : Castle.TOP, (int) p[2] + dz);
                        there = game.towers.stream()
                                .anyMatch(t -> t.kind == kind && t.at.distSqr(at) < (kind.lane ? 2 : 7));
                        if (there) break;
                        var s = game.spot(kind, at);
                        if (s.problem() == null) spot = s;
                    }
            if (there) continue;
            if (spot == null) {
                if (planned++ < 20) Lightborn.LOG.info("CASTLE no room for {} at {} {}", kind, p[1], p[2]);
                continue;
            }
            if (!game.raise(kind, spot, null)) return;
        }
        for (var t : game.towers)
            if (t.kind.upgrade(t.rank) > 0 && game.light >= t.kind.upgrade(t.rank)) {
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
