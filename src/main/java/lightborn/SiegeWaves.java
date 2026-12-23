package lightborn;

import static lightborn.SiegeFoe.Kind.ARCHER;
import static lightborn.SiegeFoe.Kind.BOMBER;
import static lightborn.SiegeFoe.Kind.BOSS;
import static lightborn.SiegeFoe.Kind.DARK;
import static lightborn.SiegeFoe.Kind.DJINN;
import static lightborn.SiegeFoe.Kind.EMBER;
import static lightborn.SiegeFoe.Kind.GIANT;
import static lightborn.SiegeFoe.Kind.KNIGHT;
import static lightborn.SiegeFoe.Kind.MAGE;
import static lightborn.SiegeFoe.Kind.OGRE;
import static lightborn.SiegeFoe.Kind.PHANTOM;
import static lightborn.SiegeFoe.Kind.RAM;
import static lightborn.SiegeFoe.Kind.RUNNER;
import static lightborn.SiegeFoe.Kind.SPIDER;
import static lightborn.SiegeFoe.Kind.VAMPIRE;
import static lightborn.SiegeFoe.Kind.ZOMBIE;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;

/** Who comes in each wave of the {@link Siege}, from which gate and when. */
final class SiegeWaves {
    private SiegeWaves() {}

    /**
     * So many of a kind, the first {@code from} ticks into the wave, one every {@code gap}. {@code side} is the road they
     * take where there are three: see {@link #road}.
     */
    private record Pack(int side, SiegeFoe.Kind kind, int count, int from, int gap) {}

    /** One monster due at a tick. */
    record Coming(int at, CastleMap.Lane lane, SiegeFoe.Kind kind, String boss) {}

    private static final int NORTH = 0, WEST = 1, EAST = 2;

    private static Pack p(int side, SiegeFoe.Kind kind, int count, int from, int gap) {
        return new Pack(side, kind, count, from, gap);
    }

    private static final List<List<Pack>> WAVES = List.of(
            // One gate, the plain dead: room to learn.
            List.of(p(NORTH, ZOMBIE, 10, 40, 40), p(NORTH, ZOMBIE, 14, 520, 22)),
            // A second gate, archers who shoot at towers, and the first that fly.
            List.of(
                    p(NORTH, ZOMBIE, 14, 40, 26),
                    p(NORTH, ARCHER, 6, 320, 36),
                    p(WEST, ZOMBIE, 13, 160, 26),
                    p(WEST, RUNNER, 10, 640, 14),
                    p(NORTH, BOMBER, 2, 700, 60),
                    p(NORTH, PHANTOM, 4, 560, 50)),
            // The third gate; bombers go for the walls, knights keep their shields up, a mage heals.
            List.of(
                    p(EAST, RUNNER, 14, 40, 18),
                    p(NORTH, ZOMBIE, 12, 80, 24),
                    p(NORTH, BOMBER, 5, 300, 60),
                    p(WEST, DARK, 12, 200, 28),
                    p(EAST, ARCHER, 7, 400, 30),
                    p(WEST, KNIGHT, 4, 460, 40),
                    p(EAST, ZOMBIE, 10, 560, 24),
                    p(NORTH, DARK, 8, 620, 24),
                    p(NORTH, MAGE, 1, 680, 1),
                    p(WEST, OGRE, 1, 700, 1),
                    p(NORTH, SPIDER, 4, 760, 30),
                    p(NORTH, OGRE, 1, 860, 1)),
            // Everything at once.
            List.of(
                    p(NORTH, DARK, 12, 40, 30),
                    p(WEST, VAMPIRE, 14, 60, 28),
                    p(EAST, ZOMBIE, 16, 60, 24),
                    p(EAST, BOMBER, 6, 320, 46),
                    p(WEST, EMBER, 7, 380, 34),
                    p(NORTH, PHANTOM, 7, 420, 34),
                    p(NORTH, RUNNER, 12, 480, 16),
                    p(EAST, MAGE, 1, 520, 1),
                    p(WEST, DJINN, 2, 560, 220),
                    p(WEST, OGRE, 2, 640, 160),
                    p(NORTH, RAM, 1, 700, 1),
                    p(EAST, KNIGHT, 5, 720, 36),
                    p(EAST, OGRE, 1, 800, 1),
                    p(EAST, DARK, 9, 860, 22),
                    p(WEST, RAM, 1, 900, 1)),
            // The boss walks in from the north while the side gates pour.
            List.of(
                    p(WEST, DARK, 12, 40, 30),
                    p(EAST, VAMPIRE, 12, 40, 30),
                    p(NORTH, EMBER, 7, 160, 32),
                    p(NORTH, PHANTOM, 6, 300, 40),
                    p(WEST, MAGE, 1, 360, 1),
                    p(NORTH, BOSS, 1, 440, 1),
                    p(WEST, BOMBER, 6, 480, 46),
                    p(EAST, RUNNER, 12, 520, 18),
                    p(NORTH, KNIGHT, 5, 560, 44),
                    p(EAST, DJINN, 2, 600, 200),
                    p(NORTH, SPIDER, 5, 700, 40),
                    p(WEST, OGRE, 2, 760, 140),
                    p(EAST, OGRE, 2, 820, 140),
                    p(WEST, RAM, 1, 900, 1),
                    p(WEST, VAMPIRE, 6, 960, 26),
                    p(EAST, GIANT, 1, 1040, 1)));

    /** The boss of each round, in turn: walkers that fit the lane. */
    static final List<String> BOSSES = List.of("terracotta_titan", "jackal_judge", "harvest_wight", "thunder_drummer");

    /** From the second round on, some come sooner than anyone expects them. */
    private static List<Pack> packs(int wave, int round) {
        var plain = WAVES.get(Math.clamp(wave, 1, WAVES.size()) - 1);
        if (round < 2) return plain;
        var out = new ArrayList<>(plain);
        int more = Math.min(round, 5);
        if (wave == 1) out.add(p(NORTH, KNIGHT, 2 * more, 300, 40));
        if (wave == 1) out.add(p(NORTH, PHANTOM, 2 * more, 600, 30));
        if (wave == 2) out.add(p(WEST, MAGE, 1, 400, 1));
        if (wave == 2) out.add(p(WEST, OGRE, more - 1, 600, 80));
        if (wave == 3) out.add(p(EAST, RAM, 1, 640, 1));
        if (wave == 3) out.add(p(WEST, DJINN, more - 1, 500, 160));
        if (wave == 4) out.add(p(NORTH, GIANT, more - 1, 960, 200));
        return out;
    }

    /** The road for the {@code n}th of a pack: with two or four gates those from the north share themselves out. */
    private static CastleMap.Lane road(CastleMap map, int side, int n) {
        var lanes = map.lanes;
        return lanes.get(
                switch (lanes.size()) {
                    case 1 -> 0;
                    case 2 -> side == NORTH ? n % 2 : side - 1;
                    case 4 -> side == NORTH ? n % 2 * 3 : side;
                    default -> side;
                });
    }

    static List<Coming> queue(CastleMap map, int wave, int round) {
        var out = new ArrayList<Coming>();
        String boss = BOSSES.get((round - 1) % BOSSES.size());
        for (var p : packs(wave, round))
            for (int i = 0; i < p.count; i++)
                out.add(new Coming(p.from + i * p.gap, road(map, p.side, i), p.kind, boss));
        out.sort(Comparator.comparingInt(Coming::at));
        return out;
    }

    /** What comes through this gate, a line each; empty when none does. */
    static String sign(CastleMap map, int wave, int round, CastleMap.Lane lane) {
        var who = new LinkedHashMap<SiegeFoe.Kind, Integer>();
        for (var c : queue(map, wave, round)) if (c.lane == lane) who.merge(c.kind, 1, Integer::sum);
        // The big ones on top; a long list keeps to the seven that matter most.
        return String.join(
                "\n",
                who.entrySet().stream()
                        .sorted(Comparator.comparingInt(e -> -e.getKey().light))
                        .limit(7)
                        .map(e -> e.getKey() == BOSS
                                ? "a boss"
                                : e.getValue() + " " + (e.getValue() == 1 ? e.getKey().one : e.getKey().many))
                        .toList());
    }

    /** The kinds that come for the first time in this wave of a first round. */
    static List<SiegeFoe.Kind> news(CastleMap map, int wave) {
        var known = new HashSet<SiegeFoe.Kind>();
        for (int w = 1; w < wave; w++) for (var p : packs(w, 1)) known.add(p.kind);
        return packs(wave, 1).stream()
                .map(Pack::kind)
                .distinct()
                .filter(k -> !known.contains(k) && k != BOSS && k != ZOMBIE && k != DARK && k != VAMPIRE)
                .toList();
    }

    static String summary(CastleMap map, int wave, int round) {
        var all = queue(map, wave, round);
        long gates = all.stream().map(Coming::lane).distinct().count();
        String from = gates == 1
                ? "one gate"
                : gates == map.lanes.size()
                        ? "all " + (gates == 2 ? "two" : gates == 3 ? "three" : "four") + " gates"
                        : gates + " gates";
        return all.size() + " monsters from " + from
                + (all.stream().anyMatch(c -> c.kind == BOSS) ? ", and a boss" : "");
    }
}
