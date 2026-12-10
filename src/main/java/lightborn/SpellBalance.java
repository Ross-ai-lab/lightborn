package lightborn;

import java.util.EnumMap;
import java.util.Map;

/**
 * The one formula every damaging spell is weighed by (README, 5. Spells and tomes, Spell balance). {@link SpellBench}
 * measures the damage parts in a real fight; this class holds the formula, its fixed constants, and the per-spell
 * profile of what a dummy fight cannot show (how surely the damage lands, how far away you can stand, what else the
 * spell does).
 *
 * <pre>
 *   Strength = sqrt(D1 x Dpack) / F  x  availability  x  reliability  x  range  x  (1 + side)  x  (M / 100)^-0.8
 *   Target   = basic x 1.35^(tier - 1)          Balance = Strength / Target
 * </pre>
 *
 * D1 and Dpack are the health one caster strips in a fight of F seconds from one dummy and from a pack of five,
 * casting whenever cooldown and mana allow, starting full. The geometric mean values area damage with diminishing
 * returns: a spell that hits all five equally is worth sqrt(5) = 2.24 of a single-target one, not 5. M is the mana the
 * spell spends in a fight ({@link #MANA_WEIGHT}).
 */
final class SpellBalance {
    private SpellBalance() {}

    /** A fight's length in seconds; the bench casts for this long and counts only damage that landed in it. */
    static final double FIGHT_SECONDS = 20;
    /** One fight starts this often (a fight plus the rest after it): a longer cooldown misses some fights. */
    static final double FIGHT_EVERY_SECONDS = 60;
    /** How much stronger each rarity is than the one below (owner, 2026-11-30: +35%, was +25%; a Mythic is 3.32 Basics). */
    static final double TIER_STEP = 1.35;
    /** Dummies in the pack scenario. */
    static final int PACK = 5;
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
     * What the dummy fight cannot measure. {@code dist}: how far the target stands (the ring's radius for AROUND).
     * {@code reach}: the farthest the damage can be dealt from, in blocks. {@code reliability}: the share of the damage
     * that lands on monsters that move and dodge (1 for instant or homing, lower for slow, delayed or placed damage).
     * {@code side}: what else the spell is worth beside damage, as a share of it (crowd control, healing, a body that
     * takes hits, damage the dummies cannot show), 0 to about 0.3.
     */
    record Profile(Aim aim, double dist, double reach, double reliability, double side, String why) {}

    static final Map<Spell, Profile> PROFILES = new EnumMap<>(Spell.class);

    private static void p(Spell s, Aim aim, double dist, double reach, double rel, double side, String why) {
        PROFILES.put(s, new Profile(aim, dist, reach, rel, side, why));
    }

    static {
        // Basic
        p(Spell.ARCANE_BOLT, Aim.LOOK, 8, 32, .9, 0, "fast projectile");
        p(Spell.BOULDER, Aim.LOOK, 6, 6, .8, .05, "slow arc; throws back");
        // Uncommon
        p(Spell.FIREBALL, Aim.LOOK, 8, 32, .9, 0, "projectile; its burn is measured");
        p(Spell.WATER_SPLASH, Aim.LOOK, 4, 8, 1, .05, "instant arc; throws back, puts out fire");
        p(Spell.WISPS, Aim.LOOK, 6, 16, 1, 0, "homing motes");
        p(Spell.HALO_DISC, Aim.LOOK, 6, 14, .9, 0, "out-and-back blade");
        p(Spell.THORNFIELD, Aim.GROUND, 6, 16, .9, .05, "placed thicket; slows");
        p(Spell.LIGHTBRAND, Aim.MELEE, 2.5, 3, 1, 0, "adds to weapon hits; its burn is measured");
        p(Spell.SPARK, Aim.LOOK, 5, 29, .85, 0, "airborne sparks pierce monsters and bank off blocks");
        p(Spell.FROSTBOLT, Aim.LOOK, 6, 17, .85, .10, "slow piercing ice with a terrain burst and chill");
        p(
                Spell.RUNE_SNARE,
                Aim.GROUND,
                6,
                24,
                .7,
                .2,
                "arms after 4 s, then waits for a monster; blinds and dazes 5 s");
        // Rare
        p(Spell.CHAIN_LIGHTNING, Aim.LOOK, 8, 24, 1, 0, "instant, jumps to 4 more");
        p(Spell.CONTAGION, Aim.LOOK, 8, 24, 1, .1, "instant; leaps on a death (the dummies never die)");
        p(Spell.SUNBEAM, Aim.LOOK, 8, 24, 1, 0, "held fire stream charging 1% to 100% over 6 s");
        p(Spell.BALL_LIGHTNING, Aim.LOOK, 5, 16, .9, 0, "slow orb zapping the nearest");
        p(
                Spell.ORB_OF_STORMS,
                Aim.GROUND,
                7,
                20,
                .92,
                .08,
                "stationary area strikes; other Storm casts can trigger a bonus strike");
        p(Spell.BONESTORM, Aim.LOOK, 7, 23, .9, 0, "charged fan of bone spikes");
        p(Spell.FROST_BOMB, Aim.GROUND, 7, 20, .8, .08, "placed pulses and a delayed ice burst; slows");
        p(Spell.FLAME_WALL, Aim.GROUND, 6, 18, .8, .12, "placed narrow wall; kindles passing shots");
        p(Spell.EMBER_FUSILLADE, Aim.LOOK, 7, 20, .84, 0, "eight delayed embers with small impact bursts");
        p(Spell.BLADE_RING, Aim.AROUND, 1.8, 2.5, 1, 0, "blades round you");
        p(Spell.CYCLONE, Aim.GROUND, 5, 12, .85, .1, "travelling funnel; lifts and flings");
        // Legendary
        p(Spell.GRAVITY_WELL, Aim.GROUND, 8, 40, .95, .15, "pulls the pack together and holds it 3 s");
        p(Spell.EARTHSHATTER, Aim.LOOK, 6, 14, .95, .05, "line along the gaze; throws up");
        p(Spell.SIPHON, Aim.LOOK, 8, 12, 1, .1, "instant threads; half of it heals you");
        p(Spell.SPIRIT_WOLVES, Aim.LOOK, 6, 16, 1, .1, "two wolves that stay out and also take hits");
        p(Spell.STARFALL, Aim.GROUND, 8, 32, .85, 0, "stars over an area");
        p(Spell.SENTINEL, Aim.GROUND, 6, 16, 1, .15, "turret; chilled take 30% more from everything else");
        p(Spell.EYE_OF_WINTER, Aim.LOOK, 7, 18, .80, .15, "slow, straight vortex with freezing shards");
        p(Spell.BLIZZARD, Aim.GROUND, 8, 32, .9, .15, "storm; Slowness III and freezing");
        p(Spell.BANISH, Aim.LOOK, 8, 32, 1, 0, "one huge instant blow");
        p(Spell.WOLF_FORM, Aim.FORM, 3, 12, 1, .1, "pounce and 1.5x melee; speed and jump");
        p(Spell.BEAR_FORM, Aim.FORM, 3, 5, 1, .2, "roar and 1.5x melee; +10 hearts, Resistance");
        p(Spell.BLAZE_FORM, Aim.FORM, 3, 24, .9, .1, "bursting fireball volleys; fire and fall immunity");
        p(Spell.COMET_DASH, Aim.LOOK, 4, 14, .95, .1, "dash through the pack; also moves you");
        // Mythic
        p(Spell.METEOR, Aim.GROUND, 8, 32, .7, 0, "lands 3 s after the cast");
        p(Spell.DAWNBREAK, Aim.AROUND, 6, 16, 1, .05, "burst round you after 1.5 s; throws out; its burn is measured");
        p(Spell.TEMPEST, Aim.AROUND, 8, 20, 1, 0, "bolts on the nearest each second");
        p(Spell.COLOSSUS, Aim.LOOK, 6, 16, 1, .15, "a 200-health golem that stays out and also takes hits");
        p(Spell.WARDEN_FORM, Aim.FORM, 3, 16, 1, .25, "sonic boom and 1.5x melee; +20 hearts, Resistance");
        p(Spell.GUANYIN, Aim.LOOK, 8, 18, .8, 0, "aimed palms accelerate after a 3 s windup; the caster stays rooted");
    }

    /**
     * Companions that stay out between fights until they fall (owner, 2026-12-10): ready for every fight, whatever their
     * cooldown, and still charged their full mana each fight, as if they fell every fight.
     */
    static final java.util.Set<Spell> COMPANIONS = java.util.EnumSet.of(Spell.SPIRIT_WOLVES, Spell.COLOSSUS);

    /** The share of fights a spell is ready for: 1 when its cooldown is no longer than the gap between fights. */
    static double availability(Spell spell, int cooldownTicks) {
        if (COMPANIONS.contains(spell)) return 1;
        // Lightbrand can carry into subsequent fights before its next cast.
        double window = spell == Spell.LIGHTBRAND ? LightSpells.BRAND_TICKS : FIGHT_EVERY_SECONDS * 20;
        return Math.min(1, window / Math.max(1, cooldownTicks));
    }

    /** Standing farther off is safer: 12 blocks counts 1, a quarter more at 40, a sixth less at 6. */
    static double range(double reach) {
        return Math.clamp(Math.pow(reach / 12, .25), .75, 1.35);
    }

    static double strength(double single, double pack, double manaPerFight, Spell spell, int cooldownTicks, Profile p) {
        double perFight = Math.sqrt(Math.max(0, single) * Math.max(0, pack));
        return perFight
                / FIGHT_SECONDS
                * availability(spell, cooldownTicks)
                * p.reliability()
                * range(p.reach())
                * (1 + p.side())
                * manaCharge(manaPerFight);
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
