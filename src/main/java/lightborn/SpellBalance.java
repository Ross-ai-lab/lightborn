package lightborn;

import java.util.EnumMap;
import java.util.Map;

/**
 * The one formula every damaging spell is weighed by (README, 5. Spells and tomes, Spell balance). {@link SpellBench}
 * measures the damage parts in a real fight; this class holds the formula, its fixed constants, and the per-spell
 * profile of what a fight cannot show (what else the spell does beside damage).
 *
 * <pre>
 *   Strength = sqrt(D1 x Dpack) / F  x  (1 + side)  x  (M / 100)^-0.8
 *   D        = damage a cast brings (bench chain)  x  share of fights it is cast in (castShare, a long session)
 *   Target   = basic x 1.35^(tier - 1)          Balance = Strength / Target
 * </pre>
 *
 * D1 and Dpack are the health one caster strips in a fight of F seconds from one dummy and from a pack of five,
 * casting whenever cooldown and mana allow, averaged over a chain of fights ({@link #CHAIN_GAPS}) in which cooldowns,
 * mana and lasting effects carry from one fight to the next. The geometric mean values area damage with diminishing
 * returns: a spell that hits all five equally is worth sqrt(5) = 2.24 of a single-target one, not 5. M is the mana the
 * spell spends in a fight it is cast in ({@link #MANA_WEIGHT}; owner, 2026-12-10): a spell cast in one fight of four pays its whole
 * price in that fight, not a quarter of it in each, since a bar that holds 100 cannot save up in the quiet fights.
 */
final class SpellBalance {
    private SpellBalance() {}

    /** A fight's length in seconds; the bench casts for this long and counts only damage that landed in it. */
    static final double FIGHT_SECONDS = 20;
    /**
     * The fight chain (owner, 2026-12-10): fights of {@link #FIGHT_SECONDS} with these rests between them, in turn, so every
     * cooldown from a few seconds to a few minutes costs what it costs in play, and mana spent in one fight is missing
     * in the next. It replaced "a fight every 60 s, each starting fresh", under which every cooldown from 20 to 60 s
     * read the same (a 55 s cooldown was as good as a 20 s one) and every fight began on a full bar.
     */
    static final int[] CHAIN_GAPS = {10, 30, 60, 120};
    /**
     * How many fights the long session behind {@link #castShare} has (owner, 2026-12-10). The bench's own chain is too short to
     * tell long cooldowns apart (in it a 180 s and a 300 s Warden Form were each cast in one fight of four), so how
     * often a spell is cast comes from this session, with rests drawn at random from {@link #CHAIN_GAPS}.
     */
    static final int SESSION_FIGHTS = 100_000;
    /**
     * The chain is played this many times over and the first pass is not counted: it brings every cooldown, the mana
     * bar and every lasting effect to where a long session has them, so no spell gets a free cast for starting ready.
     */
    static final int CHAIN_PASSES = 3;
    /** How much stronger each rarity is than the one below (owner, 2026-11-30: +35%, was +25%; a Mythic is 3.32 Basics). */
    static final double TIER_STEP = 1.35;
    /**
     * Monsters in the pack: three that close to melee and {@link #PACK_ARCHERS} that hold back at
     * {@link #ARCHER_RANGE} and shoot (owner, 2026-12-10), as a horde of zombies and skeletons does, so the pack has depth.
     */
    static final int PACK = 5, PACK_ARCHERS = 2;
    /** How far from the caster an archer stops, in blocks. */
    static final double ARCHER_RANGE = 10;
    /**
     * Where every fight starts (owner, 2026-12-10: "same distance for all"): the monsters this many blocks off, walking at the
     * caster. Before, each spell's dummies stood still at its own best distance (Water Splash 4, Arcane Bolt 8, Blade
     * Ring 1.8), and hand-typed guesses for how surely it lands and how far it reaches stood in for what that hid.
     */
    static final double START_DISTANCE = 16;
    /**
     * How far apart the pack walks in (owner, 2026-12-10): it stood in a plus 1.5 blocks across, which let an area spell catch all
     * five far more easily than a real horde.
     */
    static final double PACK_SPACING = 3;
    /**
     * A pack monster's health (owner, 2026-12-10): 24 on average (a vindicator's own; zombies and skeletons have 20), spread from 16
     * to 32 in turn, so a spell's damage does not fall on one lucky or unlucky number of blows: with every monster at
     * 24, a 6.85 blow killed in as many blows as a 6 one and Fire Infusion added nothing to the pack. It dies, so
     * overkill is wasted as in play, and another walks in from {@link #START_DISTANCE}. The single monster keeps a
     * great deal of health: it stands for a boss.
     */
    static final double[] PACK_HEALTH = {24, 16, 28, 20, 32, 18, 26, 22, 30};
    /**
     * The golden yardstick (owner, 2026-11-30): Arcane Bolt, the starting spell, is the one spell whose power is set by
     * how it feels in play, and every other spell is weighed against it. The bench takes its measured strength as the
     * Basic target, so Arcane Bolt always reads 1.00 and retuning it moves every other spell's balance with it. It
     * replaced a target fitted to the median of all spells (1.679, then 1.899 with the mana charge).
     */
    static final Spell GOLDEN = Spell.ARCANE_BOLT;
    /**
     * How much of a spell's price is its mana (owner, 2026-11-30: 0.8). Mana is one bar shared by every spell on the
     * Spellstone, so each point a spell spends is a point the others lose: strength is charged (M / 100)^-0.8 for the
     * M mana it spends in a fight, and doubling a cost always multiplies strength by 2^-0.8 = 0.57. Measured: raising
     * one spell's cost 10% costs a whole loadout of 3 to 5 spells about 0.85 to 1.0 times as much damage (log for
     * log) with mana at 4% of the bar a second; the owner took 0.8 so a slow spell earns about 40% more damage per
     * mana than a fast one for its wait (at 0.9, 20%; at 1, none). 0 would charge mana only when a spell ran dry,
     * which let cheap one-cast spells buy six times the damage per mana of fast ones.
     */
    static final double MANA_WEIGHT = .8;
    /** The mana a fight's spend is measured against: a full starting bar. Any value moves every spell alike. */
    static final double MANA_REFERENCE = 100;
    /** Spend below this counts as this, so a spell that costs next to nothing is not counted as near infinitely strong. */
    static final double MANA_FLOOR = 10;
    /**
     * Blood Price is paid in health, priced here as mana (owner, 2026-12-11): the health bar is 20 against a 100 mana
     * bar, so a point of health is a fifth of the bar, the same share as 5 mana.
     */
    static final double MANA_PER_HEALTH = 5;
    /**
     * The balance rule (owner, 2026-12-10): a spell from 0.95 to 1.10 is on target (green; first 0.94 to 1.15); above is nerfed, below is
     * buffed. Within {@link #YELLOW} either way it is worth a look (yellow), beyond it red.
     */
    static final double GREEN_LOW = .95, GREEN_HIGH = 1.10, YELLOW = 1.5;

    /** How the bench aims a spell. */
    enum Aim {
        /** At the target's chest: projectiles, looked-at targets, beams, lines along the gaze. */
        LOOK,
        /** At the ground under the target: the spell lands where you look. */
        GROUND,
        /** Flat ahead, the dummies in a ring round the caster: novas and auras centred on you. */
        AROUND,
        /** One cast, then the form's right-click power whenever it is ready, and sword blows. */
        FORM,
        /** One cast, then sword blows: the spell adds damage to melee. */
        MELEE
    }

    /**
     * How the bench plays a spell, and what the fight cannot measure. {@code reach}: the farthest the spell reaches, in
     * blocks (the radius for one centred on you); the bench casts it only with a monster that close, as a player
     * would. {@code side}: what else the spell is worth beside damage, as a share of it (crowd control, healing, a body
     * that takes hits), 0 to about 0.3. How surely it lands and what its reach is worth are measured now (owner, 2026-12-10:
     * monsters walk in from {@link #START_DISTANCE} and the caster steps back from them), so the hand-typed
     * reliability (0.7 to 1) and range ((reach / 12)^0.25) factors are gone.
     */
    record Profile(Aim aim, double reach, double side, String why) {}

    /**
     * Placed spells that start hurting late, and by how many seconds: the bench aims them where the monster will be
     * by then, as a player leads a walking monster (owner, 2026-12-10). Trap arms 4 s after it lands; Comet falls 3 s after the cast.
     */
    static final Map<Spell, Double> LEAD_SECONDS = Map.of(Spell.RUNE_SNARE, 4.0, Spell.METEOR, 3.0);

    static final Map<Spell, Profile> PROFILES = new EnumMap<>(Spell.class);

    private static void p(Spell s, Aim aim, double reach, double side, String why) {
        PROFILES.put(s, new Profile(aim, reach, side, why));
    }

    static {
        // Basic
        p(Spell.ARCANE_BOLT, Aim.LOOK, 32, 0, "fast projectile");
        p(Spell.BOULDER, Aim.LOOK, 6, .05, "slow arc; throws back");
        // Uncommon
        p(Spell.FIREBALL, Aim.LOOK, 32, 0, "projectile; its burn is measured");
        p(Spell.WATER_SPLASH, Aim.LOOK, 8, .05, "instant arc; throws back, puts out fire");
        p(Spell.WISPS, Aim.LOOK, 16, 0, "homing motes");
        p(Spell.HALO_DISC, Aim.LOOK, 14, 0, "out-and-back blade");
        p(Spell.THORNFIELD, Aim.GROUND, 16, .05, "placed thicket; slows");
        p(Spell.LIGHTBRAND, Aim.MELEE, 3, 0, "adds to weapon hits; its burn is measured");
        p(Spell.SPARK, Aim.LOOK, 29, 0, "airborne sparks pierce monsters and bank off blocks");
        p(Spell.FROSTBOLT, Aim.LOOK, 17, .10, "slow piercing ice with a terrain burst and chill");
        p(Spell.RUNE_SNARE, Aim.GROUND, 24, .2, "arms after 4 s, then waits for a monster; blinds and dazes 5 s");
        // Rare
        p(Spell.CHAIN_LIGHTNING, Aim.LOOK, 24, 0, "instant, jumps to 4 more");
        p(Spell.CONTAGION, Aim.LOOK, 24, 0, "instant; leaps on a death (measured: pack monsters die)");
        p(Spell.SUNBEAM, Aim.LOOK, 24, 0, "held fire stream charging 1% to 100% over 6 s");
        p(Spell.BALL_LIGHTNING, Aim.LOOK, 16, 0, "slow orb zapping the nearest");
        p(Spell.ORB_OF_STORMS, Aim.GROUND, 18, .15, "rods joined by a fence that shock and throw back");
        p(Spell.BONESTORM, Aim.LOOK, 23, 0, "charged fan of bone spikes");
        p(Spell.FROST_BOMB, Aim.GROUND, 20, .08, "placed pulses and a delayed ice burst; slows");
        p(Spell.FLAME_WALL, Aim.GROUND, 18, .12, "placed narrow wall; kindles passing shots");
        p(Spell.EMBER_FUSILLADE, Aim.LOOK, 20, 0, "eight delayed embers with small impact bursts");
        p(Spell.BLADE_RING, Aim.AROUND, 2.5, 0, "blades round you");
        p(Spell.CYCLONE, Aim.GROUND, 12, .1, "travelling funnel; lifts and flings");
        // Legendary
        p(Spell.GRAVITY_WELL, Aim.GROUND, 40, .15, "pulls the pack together and holds it 3 s");
        p(Spell.EARTHSHATTER, Aim.LOOK, 14, .05, "line along the gaze; throws up");
        p(Spell.SIPHON, Aim.LOOK, 12, .1, "instant threads; half of it heals you");
        p(Spell.SPIRIT_WOLVES, Aim.LOOK, 16, .1, "two wolves that stay out and also take hits");
        p(Spell.STARFALL, Aim.GROUND, 32, 0, "stars over an area");
        p(Spell.SENTINEL, Aim.GROUND, 16, .15, "turret; chilled take 30% more from everything else");
        p(Spell.EYE_OF_WINTER, Aim.LOOK, 18, .15, "slow, straight vortex with freezing shards");
        p(Spell.BLIZZARD, Aim.GROUND, 32, .15, "storm; Slowness III and freezing");
        p(Spell.BANISH, Aim.LOOK, 32, 0, "one huge instant blow");
        p(Spell.WOLF_FORM, Aim.FORM, 12, .1, "pounce and 1.5x melee; speed and jump");
        p(Spell.BEAR_FORM, Aim.FORM, 5, .2, "roar and 1.5x melee; +10 hearts, Resistance");
        p(Spell.BLAZE_FORM, Aim.FORM, 24, .1, "bursting fireball volleys; fire and fall immunity");
        p(Spell.COMET_DASH, Aim.LOOK, 14, .1, "dash through the pack; also moves you");
        // Mythic
        p(Spell.METEOR, Aim.GROUND, 32, 0, "lands 3 s after the cast");
        p(Spell.DAWNBREAK, Aim.AROUND, 16, .05, "burst round you after 1.5 s; throws out; its burn is measured");
        p(Spell.TEMPEST, Aim.AROUND, 20, 0, "bolts on the nearest each second");
        p(Spell.COLOSSUS, Aim.LOOK, 16, .15, "a 200-health golem that stays out and also takes hits");
        p(Spell.WARDEN_FORM, Aim.FORM, 16, .25, "sonic boom and 1.5x melee; +20 hearts, Resistance");
        p(Spell.GUANYIN, Aim.LOOK, 18, 0, "aimed palms accelerate after a 3 s windup; the caster stays rooted");
        // The tenth shelf (owner, 2026-12-11)
        p(Spell.WINTERS_BREATH, Aim.LOOK, 8, .05, "cone of freezing breath; chills");
        p(Spell.THUNDERPEAL, Aim.AROUND, 4.5, .15, "clap round you; throws back and dazes 2 s");
        p(Spell.STORMCLOUD, Aim.LOOK, 24, 0, "a cloud follows one monster, striking each second");
        p(Spell.SINKHOLE, Aim.GROUND, 20, .15, "holds a patch 3 s, then crushes it");
        p(Spell.CINDERSEED, Aim.LOOK, 24, 0, "delayed burst that seeds its neighbours, three times over");
        p(Spell.TIDAL_WAVE, Aim.LOOK, 16, .1, "a wave that sweeps monsters away");
        p(Spell.RUNIC_ORBIT, Aim.LOOK, 24, .1, "six crystals round you, each a shield or a missile");
        p(Spell.WORLDROOT, Aim.LOOK, 24, .1, "lifts and slams; the fall counts");
        // The refill (2026-12-11)
        p(Spell.RIMEWYRM, Aim.LOOK, 24, 0, "an ice serpent hits what it passes, then coils and bursts");
        p(Spell.ASTRAL_SIGIL, Aim.LOOK, 24, 0, "binds a circle 1 s, then a pillar strikes five times");
        p(Spell.PHOENIX_DIVE, Aim.LOOK, 24, 0, "a phoenix dives along the look line, searing, then bursts");
        p(Spell.PETAL_TEMPEST, Aim.LOOK, 24, 0, "a petal cyclone cuts six times, then bursts for double");
        p(Spell.EVENT_HORIZON, Aim.LOOK, 28, .15, "black star pulls and crushes, then snaps into a supernova");
        p(Spell.SKY_ANVIL, Aim.LOOK, 28, .1, "storm warhammer slams a crater and rains lightning bolts");
        // The mythology spells (2026-12-22)
        p(Spell.KRAKEN_GRASP, Aim.GROUND, 26, .15, "a pool that draws in, slams one at a time, then all at once");
        p(Spell.SUN_CHARIOT, Aim.LOOK, 32, .15, "ridden: outruns everything, runs it down, then bursts");
        p(Spell.FENRIR_BITE, Aim.GROUND, 24, .05, "one bite after a breath; double on the badly hurt");
        p(Spell.TROJAN_HORSE, Aim.GROUND, 18, .15, "draws monsters off you, bursts, then soldiers strike");
        p(Spell.HYDRA_BLOOM, Aim.GROUND, 18, 0, "a turret that grows with each kill");
        p(Spell.CUPID_ARROW, Aim.LOOK, 32, .25, "turns one monster on the others; triple on a boss");
        // The pirates' and the circus' spells (2026-12-23)
        p(Spell.BROADSIDE, Aim.LOOK, 40, 0, "six guns fire in turn where you look, then all at once");
        p(Spell.JOLLY_ROGER, Aim.GROUND, 20, .2, "a flag that curses, looses skulls, and three more for each dead");
        p(
                Spell.BALLOON_BOUQUET,
                Aim.GROUND,
                24,
                .2,
                "lifts six out of the fight, bursts, drops them; double on a boss");
        p(Spell.RING_OF_FIRE, Aim.LOOK, 28, 0, "three lions, three leaps each, a burst at every landing");
        p(Spell.JUGGLERS_KNIVES, Aim.LOOK, 24, 0, "knives that come back when they strike");
        // Chaos (owner, 2026-12-11)
    }

    /**
     * Companions that stay out between fights until they fall (owner, 2026-12-10): the bench dismisses them and makes
     * them ready again at the start of every fight, so they are recast and pay their full mana each fight, as if they
     * fell every fight (dummies never strike back, so in the bench they would otherwise never fall).
     */
    static final java.util.Set<Spell> COMPANIONS = java.util.EnumSet.of(Spell.SPIRIT_WOLVES, Spell.COLOSSUS);

    static double strength(double single, double pack, double manaPerFight, Profile p) {
        double perFight = Math.sqrt(Math.max(0, single) * Math.max(0, pack));
        return perFight / FIGHT_SECONDS * (1 + p.side()) * manaCharge(manaPerFight);
    }

    /**
     * The share of fights a spell is cast in over a long session (owner, 2026-12-10): fights of {@link #FIGHT_SECONDS} with rests
     * drawn at random from {@link #CHAIN_GAPS}, the spell cast at the first moment in a fight it is ready. Smooth in
     * the cooldown: 1 up to 30 s, 0.77 at 60 s, 0.49 at 2 min, 0.22 at 5 min. A companion counts 1 (it is made ready
     * for every fight). The same seed every time, so a run gives the same numbers twice.
     */
    static double castShare(Spell spell, int cooldownTicks) {
        if (COMPANIONS.contains(spell)) return 1;
        double cd = cooldownTicks / 20.0;
        int shortest = java.util.Arrays.stream(CHAIN_GAPS).min().orElse(0);
        // Ready again before the next fight can even begin: cast in every one.
        if (cd <= shortest + FIGHT_SECONDS) return 1;
        var rng = new java.util.Random(20_261_210L);
        double t = 0, ready = 0;
        int cast = 0;
        for (int i = 0; i < SESSION_FIGHTS; i++) {
            double end = t + FIGHT_SECONDS;
            if (ready < end) {
                cast++;
                for (double s = Math.max(t, ready); s < end; s = ready) ready = s + cd;
            }
            t = end + CHAIN_GAPS[rng.nextInt(CHAIN_GAPS.length)];
        }
        return (double) cast / SESSION_FIGHTS;
    }

    /** (M / 100)^-0.8 for the mana M a spell spends in a fight: 1 at a full bar, 0.57 at two bars. */
    static double manaCharge(double manaPerFight) {
        return Math.pow(Math.max(MANA_FLOOR, manaPerFight) / MANA_REFERENCE, -MANA_WEIGHT);
    }

    static double target(double basic, int tier) {
        return basic * Math.pow(TIER_STEP, tier - 1);
    }

    /** Green from {@link #GREEN_LOW} to {@link #GREEN_HIGH}, yellow within {@link #YELLOW} either way, red beyond. */
    static String verdict(double balance) {
        double off = balance >= 1 ? balance : 1 / Math.max(1e-9, balance);
        String way = balance >= 1 ? "strong" : "weak";
        if (balance >= GREEN_LOW && balance <= GREEN_HIGH) return "green";
        return (off <= YELLOW ? "yellow " : "red ") + way;
    }
}
