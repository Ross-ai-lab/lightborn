package lightborn;

import static lightborn.Castle.Lane.EAST;
import static lightborn.Castle.Lane.NORTH;
import static lightborn.Castle.Lane.WEST;
import static lightborn.SiegeFoe.Kind.ARCHER;
import static lightborn.SiegeFoe.Kind.BOMBER;
import static lightborn.SiegeFoe.Kind.BOSS;
import static lightborn.SiegeFoe.Kind.DARK;
import static lightborn.SiegeFoe.Kind.EMBER;
import static lightborn.SiegeFoe.Kind.OGRE;
import static lightborn.SiegeFoe.Kind.RUNNER;
import static lightborn.SiegeFoe.Kind.VAMPIRE;
import static lightborn.SiegeFoe.Kind.ZOMBIE;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Who comes in each wave of the {@link Siege}, from which gate and when. */
final class SiegeWaves {
    private SiegeWaves() {}

    /** So many of a kind through one gate, the first {@code from} ticks into the wave, one every {@code gap}. */
    private record Pack(Castle.Lane lane, SiegeFoe.Kind kind, int count, int from, int gap) {}

    /** One monster due at a tick. */
    record Coming(int at, Castle.Lane lane, SiegeFoe.Kind kind, String boss) {}

    private static Pack p(Castle.Lane lane, SiegeFoe.Kind kind, int count, int from, int gap) {
        return new Pack(lane, kind, count, from, gap);
    }

    private static final List<List<Pack>> WAVES = List.of(
            // One gate, the plain dead: room to learn.
            List.of(p(NORTH, ZOMBIE, 10, 40, 40), p(NORTH, ZOMBIE, 14, 520, 22)),
            // A second gate, and archers who shoot at towers.
            List.of(
                    p(NORTH, ZOMBIE, 14, 40, 26),
                    p(NORTH, ARCHER, 6, 320, 36),
                    p(WEST, ZOMBIE, 14, 160, 26),
                    p(WEST, RUNNER, 12, 640, 14),
                    p(NORTH, BOMBER, 2, 700, 60)),
            // The third gate; bombers go for the walls.
            List.of(
                    p(EAST, RUNNER, 16, 40, 18),
                    p(NORTH, ZOMBIE, 14, 80, 24),
                    p(NORTH, BOMBER, 5, 300, 60),
                    p(WEST, DARK, 14, 200, 28),
                    p(EAST, ARCHER, 8, 400, 30),
                    p(EAST, ZOMBIE, 12, 560, 24),
                    p(NORTH, DARK, 10, 620, 24),
                    p(WEST, OGRE, 1, 700, 1),
                    p(NORTH, OGRE, 1, 860, 1)),
            // Everything at once.
            List.of(
                    p(NORTH, DARK, 16, 40, 28),
                    p(WEST, VAMPIRE, 16, 60, 28),
                    p(EAST, ZOMBIE, 20, 60, 22),
                    p(EAST, BOMBER, 6, 320, 46),
                    p(WEST, EMBER, 8, 380, 34),
                    p(NORTH, RUNNER, 16, 480, 14),
                    p(WEST, OGRE, 2, 640, 160),
                    p(EAST, OGRE, 2, 700, 160),
                    p(NORTH, OGRE, 2, 800, 160),
                    p(EAST, DARK, 12, 900, 20)),
            // The boss walks in from the north while the side gates pour.
            List.of(
                    p(WEST, DARK, 18, 40, 26),
                    p(EAST, VAMPIRE, 18, 40, 26),
                    p(NORTH, EMBER, 10, 160, 30),
                    p(NORTH, BOSS, 1, 440, 1),
                    p(WEST, BOMBER, 6, 480, 46),
                    p(EAST, RUNNER, 18, 520, 14),
                    p(NORTH, DARK, 14, 560, 28),
                    p(WEST, OGRE, 3, 760, 120),
                    p(EAST, OGRE, 3, 820, 120),
                    p(WEST, VAMPIRE, 10, 960, 24)));

    /** The boss of each round, in turn: walkers that fit the lane. */
    static final List<String> BOSSES = List.of("terracotta_titan", "jackal_judge", "harvest_wight", "thunder_drummer");

    private static List<Pack> packs(int wave) {
        return WAVES.get(Math.clamp(wave, 1, WAVES.size()) - 1);
    }

    static List<Coming> queue(int wave, int round) {
        var out = new ArrayList<Coming>();
        String boss = BOSSES.get((round - 1) % BOSSES.size());
        for (var p : packs(wave))
            for (int i = 0; i < p.count; i++) out.add(new Coming(p.from + i * p.gap, p.lane, p.kind, boss));
        out.sort(Comparator.comparingInt(Coming::at));
        return out;
    }

    private static Map<SiegeFoe.Kind, Integer> count(int wave, Castle.Lane lane) {
        var out = new LinkedHashMap<SiegeFoe.Kind, Integer>();
        for (var p : packs(wave)) if (lane == null || p.lane == lane) out.merge(p.kind, p.count, Integer::sum);
        return out;
    }

    private static String list(Map<SiegeFoe.Kind, Integer> who, String between) {
        return String.join(
                between,
                who.entrySet().stream()
                        .map(e -> e.getKey() == BOSS
                                ? "a boss"
                                : e.getValue() + " " + (e.getValue() == 1 ? e.getKey().one : e.getKey().many))
                        .toList());
    }

    /** What comes through this gate, a line each; empty when none does. */
    static String sign(int wave, Castle.Lane lane) {
        return list(count(wave, lane), "\n");
    }

    static String summary(int wave) {
        int all = packs(wave).stream().mapToInt(Pack::count).sum();
        long gates = packs(wave).stream().map(Pack::lane).distinct().count();
        String from = gates == 1 ? "the north gate" : gates == 2 ? "two gates" : "all three gates";
        return all + " monsters from " + from + (count(wave, null).containsKey(BOSS) ? ", and a boss" : "");
    }
}
