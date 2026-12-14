package lightborn;

/** Core progression, combat and timing constants. */
public final class Balance {
    private Balance() {}

    // ---- No levels, no experience (owner, 2026-11-16): power is gear plus what Sparks buy ----
    /** Enchanting costs lapis only; the table never asks for experience levels. */
    public static final int TABLE_LAPIS_PER_TIER = 3;

    public static final int ANVIL_LAPIS_CAP = 39;
    public static final int FOOD_DRAIN_TICKS = 4615;
    /** Book of Souls: one kill earns a kind's spirit; ranks II to V and slots 3 to 5 are bought with Sparks. */
    public static final int SPIRIT_KILL_COUNT_CAP = 9999, SPIRIT_MAX_RANK = 5;
    /**
     * Kills that earn a spirit, by its tier (its slot weight; owner, 2026-11-18): tier 1 80, tier 2 40, tier 3 20,
     * tier 4 10, tier 5 5. Index 0 is unused.
     */
    public static final int[] SPIRIT_KILLS_BY_WEIGHT = {0, 40, 30, 20, 10, 3}; // owner, 2026-11-20

    public static final int[] SPIRIT_RANK_COSTS = {10, 20, 40, 80};
    /** The Book of Souls starts with two slots; three more can be bought (owner, 2026-11-16). */
    public static final int SPIRIT_START_SLOTS = 2;

    public static final int[] SPIRIT_SLOT_COSTS = {20, 40, 100};
    /** Chapter 4, The Ash Lantern, is told once this many Cleanses are won (chapter 2 follows the first). */
    public static final int STORY_ASH_LANTERN_CLEANSES = 3;
    /** Each rank above I adds this much health and damage. */
    public static final double SPIRIT_RANK_BONUS = .2;

    public static final int COMMAND_BASE = 8;
    public static final int COMMAND_WOLF = 1, COMMAND_THRALL = 2, COMMAND_GIANT = 4;
    public static final double REGIONAL_SPAWN_SHARE = .2, STALKER_REVEAL = 6, CAPTAIN_PULL = .9;
    public static final int FROSTBITE_TICKS = 100,
            MIRE_POISON_TICKS = 100,
            DUNE_BLIND_TICKS = 40,
            CANOPY_DIVE_COOLDOWN = 80;

    // ---- Mana ----
    public static final double BASE_MANA = 100;
    /**
     * Extra Max Mana a staff carries by rarity (Basic, Magic, Rare, Legendary), a line of its own outside the affix
     * count (owner, 2026-11-16).
     */
    public static final int[] STAFF_RARITY_MANA = {0, 10, 20, 35, 55}; // by rarity, Basic to Mythic
    /**
     * Mana regenerates this share of the player's Max Mana a second, before Mana Regeneration bonuses (owner,
     * 2026-11-30: 4% as in Path of Exile 2, so a bar refills in 25 s whatever its size; it was a flat 5.6 a second).
     */
    public static final double MANA_REGEN_SHARE = .04;

    /** Mana a second for {@code player}: 4% of its Max Mana, raised by its Mana Regeneration attribute. */
    public static double manaRegenPerSecond(net.minecraft.world.entity.player.Player player) {
        return MANA_REGEN_SHARE
                * player.getAttributeValue(ModAttributes.MAX_MANA)
                * player.getAttributeValue(ModAttributes.MANA_REGEN);
    }

    public static final float NIGHT_AMBIENT_MULTIPLIER = 0f;

    /** Global multiplier on every spell's damage (0.5 = the 2026-11-09 nerf by half). */
    public static final double SPELL_DAMAGE = 0.5;

    // ---- Monsters: no levels, each kind keeps its own natural strength; bosses get these fixed multiples ----
    public static final double WILD_BOSS_CHANCE = 0.002;
    public static final double BOSS_HEALTH = 14;
    public static final double BOSS_DAMAGE = 1.8;
    public static final float BOSS_DAMAGE_FACTOR = 0.5f;
    static final double WILD_BOSS_SPACING = 256, BOSS_BAR_RANGE = 48, BOSS_MOVE_RANGE = 24;
    static final int BOSS_WARMUP = 80, BOSS_MOVE_COOLDOWN = 120, BOSS_ENRAGED_COOLDOWN = 80;
    static final float BOSS_ENRAGE_HEALTH = 0.5f, GORATH_ENRAGED_DAMAGE = 0.85f;
    static final double WEAVER_BOSS_SCALE_BONUS = 3;
    /**
     * Gorath walks in a giant zombie's body (50 health against a zombie's 20), so he was by far the tankiest boss
     * (owner, 2026-11-15: nerfed). His body counts this much base health as a boss, and his enrage raises one giant.
     */
    static final double GORATH_BASE_HEALTH = 28;

    static final int GORATH_ENRAGE_GIANTS = 1;
    static final int BOSS_ADD_CAP = 8;
    static final double BOSS_TROPHY_REPEAT = 0.25;
    static final int ECLIPSE_TICKS = 400, ECLIPSE_COOLDOWN = 2400;
    static final double BOULDER_RADIUS = 3, WEB_BURST_RADIUS = 4;
    static final int BOULDER_FLIGHT = 24, BOSS_WEB_TICKS = 80;
    static final float GORATH_SLAM_HIT = 7, BOULDER_HIT = 7, BOSS_POUNCE_HIT = 5;

    // ---- Moon nights ----
    static final int DUSK_TICK = 12_000, DAWN_TICK = 24_000, SCOUT_START_TICK = 13_000;
    /**
     * The dawn refugee (Refugee): one night in five per home whose owner is within 64 blocks, starting a minute before
     * dawn, 14 blocks outside the ward. At sunrise they offer up to three places within 40 chunks that no player has
     * spent a minute near; they wait when the player falls 24 blocks behind, go on within 10, count as arrived within
     * 10, and leave once unwatched for three seconds. Unclaimed by the next dusk, they go.
     */
    static final float REFUGEE_CHANCE = .20f;

    static final int REFUGEE_LEAD_TICKS = 1200,
            REFUGEE_START_OUTSIDE = 14,
            REFUGEE_GIVE_UP_TICKS = 2400,
            REFUGEE_DAY_WAIT_TICKS = 12_000,
            REFUGEE_SEARCH_CHUNKS = 40,
            REFUGEE_MIN_SITE_DISTANCE = 48,
            REFUGEE_KNOWN_TICKS = 1200,
            REFUGEE_WAIT_DISTANCE = 24,
            REFUGEE_RESUME_DISTANCE = 10,
            REFUGEE_ARRIVE_DISTANCE = 10,
            REFUGEE_UNSEEN_TICKS = 60,
            REFUGEE_MIN_SPARKS = 4,
            REFUGEE_MAX_SPARKS = 12,
            REFUGEE_DAWN_SHOUT_TICKS = 160,
            REFUGEE_GUIDE_SHOUT_TICKS = 320,
            // Lost: four seconds out of the player's sight, then a call every six.
            REFUGEE_LOST_TICKS = 80,
            REFUGEE_BEACON_TICKS = 120;
    /** Swimming: a stroke's push each tick and the speed it holds (water friction 0.8 settles it near 0.2). */
    static final double REFUGEE_SWIM_PUSH = .045, REFUGEE_SWIM_SPEED = .22;

    static final int STIRRING_PACKS = 1, EVE_PACKS = 3;
    static final int SCOUT_MIN = 2, SCOUT_MAX = 3, EVE_MIN = 4, EVE_MAX = 5;
    static final int HUNTER_SPAWN_MIN = 24, HUNTER_SPAWN_MAX = 48;
    static final int CAVE_SPAWN_MIN = 16, CAVE_SPAWN_MAX = 32;
    static final int HUNTER_LIGHT_LIMIT = 8;
    static final double HUNTER_FOLLOW_RANGE = 64;
    static final double SCOUT_GROAN_DISTANCE = 10;
    static final double SCOUT_SHARD_CHANCE = 0.075;
    /**
     * The ward (owner, 2026-11-16): it starts at radius 9, half the old 18, and grows only when bought with Sparks in
     * the chest's Shop tab, five steps to 30. Gifts to the collection no longer grow it.
     */
    public static final int LIGHT_WARD_RADIUS = 9;

    public static final int[] WARD_RADII = {LIGHT_WARD_RADIUS, 13, 17, 21, 25, 30};
    /** Sparks for each step: WARD_PRICES[i] grows WARD_RADII[i] to WARD_RADII[i + 1]. */
    public static final int[] WARD_PRICES = {20, 40, 80, 150, 250};
    /**
     * Moving home (the chest's Travel tab): a flat price, any distance. The Light picks completely random ground up to
     * a million blocks out (far beyond that the game's own rendering starts to shake) and at least two thousand away,
     * whose height varies by at most four blocks across the ward. The plug reaches four blocks under the chest.
     */
    public static final int HOME_MOVE_SPARKS = 25;
    /** How far from a structure's centre a Dragon flight looks for open ground to land on. */
    static final int TRAVEL_LANDING_REACH = 24;

    static final int HOME_MOVE_RANGE = 1_000_000,
            HOME_MOVE_MIN_DISTANCE = 2000,
            HOME_MOVE_TRIES = 256,
            HOME_MOVE_TRIES_PER_TICK = 8,
            HOME_MOVE_DEPTH = 4,
            HOME_MOVE_WAIT_TICKS = 1200;
    public static final int COLLECTION_QUARTERS = 4;
    static final int HUNT_WARD_SEARCH_STEP = 4, HUNT_APPROACH_LIMIT = 120;
    static final double HUNT_APPROACH_FOLLOW_MARGIN = 8;

    /** One Hunt wave for a single player, before the Cleanse's shard weight (was 6 to 20 by power level). */
    static final int HUNT_SIZE_BASE = 8;

    static final double HUNT_EXTRA_PLAYER_SIZE = 0.5;
    static final int HUNT_PACK_MIN = 4, HUNT_PACK_MAX = 6, HUNT_ALIVE_CAP = 24;
    static final int HUNT_APPROACH_MIN = 2, HUNT_APPROACH_MAX = 3;
    static final int HUNT_PACK_TICKS = 4 * 20;
    static final int HUNT_DEATH_PAUSE_TICKS = 15 * 20, HUNT_DEATH_LIMIT = 2;
    static final int HUNT_RANGED_DIVISOR = 4, HUNT_GIANT_DIVISOR = 6;
    static final double BOSS_SHARD_CHANCE = 0.5;

    // ---- The Cleanse (owner, 2026-11-15): one continuous wave, sized by the dark shards fed to the chest ----
    public static final int CLEANSE_MAX_SHARDS = 10;
    /** From this many shards the beaten wave is followed by one boss (never more than one). */
    public static final int CLEANSE_BOSS_SHARDS = 6;
    /** From this many shards the cache's first item is always Legendary. */
    public static final int CLEANSE_LEGENDARY_SHARDS = 8;
    /** Players this far beyond the ward's edge still count as in the fight. */
    static final int CLEANSE_ARENA_MARGIN = 32;

    public static final int CLEANSE_SPARKS_PER_ITEM = 2;

    /** The wave's size against one old Hunt wave: two at one shard, half a wave more per extra shard. */
    public static double cleanseWeight(int shards) {
        return 2 + 0.5 * (shards - 1);
    }

    /** Rolled items in the cache. */
    public static int cleanseItems(int shards) {
        return 3 + shards;
    }

    public static double cleanseRarity(int shards) {
        return 1 + 0.08 * (shards - 1);
    }

    // ---- Loot ----

    /** Mythic, the rung above Legendary (owner, 2026-11-22): one roll in a hundred; Legendary gave it a point. */
    public static final double MYTHIC_CHANCE = 0.01;

    public static final double LEGENDARY_CHANCE = 0.04;
    public static final double RARE_CHANCE = 0.25;
    public static final int BOSS_DROPS = 1;

    private static final double[] MOB_LOOT_CHANCES = {.01, .05, .10, .20, .40};

    public static double monsterLootChance(int tier) {
        return MOB_LOOT_CHANCES[Math.clamp(tier, 1, 5) - 1];
    }

    // ---- Spell tomes (casts per tome and drop weights live on Spell) ----
    /** Chance that any structure chest holds one tome. */
    public static final double TOME_CHEST_CHANCE = 0.15;
    /** A Cleanse's wave counts as beaten when this share of it is down (owner, 2026-11-18). */
    public static final double CLEANSE_BEATEN_SHARE = 0.9;
    /** Chance that any structure chest holds dark shards (one to SHARD_CHEST_MAX), the Cleanse's fuel. */
    public static final double SHARD_CHEST_CHANCE = 0.125;

    public static final int SHARD_CHEST_MAX = 2;
    /** Monsters a tome must slay itself (its own spell, from the off hand) before it awakens. */
    public static final int TOME_AWAKEN_KILLS = 100;

    // Sparks, the Light's own currency: the Chest of Light's shop takes nothing else, and villagers never pay them.
    public static final int QUEST_SPARKS = 8, ERRAND_SPARKS = 3, RETURN_GIFT_SPARKS = 2;
    /** A Dragon's boss hunt pays this on top of the boss's own rewards (owner, 2026-12-13: errands are hunts). */
    public static final int HUNT_SPARKS = 10;
    /** Blocks a wild boss sees before it first notices a player (owner, 2026-12-13: "easy to avoid them"). */
    public static final double BOSS_UNSEEN_SIGHT = 8;
    /**
     * World bosses (owner rule, 2026-12-14): 800 effective HP (base 800 / 14 with the boss rank's x14).
     */
    public static final double WORLD_BOSS_HEALTH = 800.0 / BOSS_HEALTH,
            WORLD_BOSS_MOVE_RANGE = 56,
            WORLD_BOSS_BAR_RANGE = 128;
    /** Game days between world boss events, and how many boss kinds a player must have beaten to meet one. */
    public static final int WORLD_BOSS_MIN_DAYS = 4, WORLD_BOSS_MAX_DAYS = 7, WORLD_BOSS_KILLS_NEEDED = 3;
    /**
     * Cosmic tier bosses (owner rule, 2026-12-14): 1,600 effective HP (base 1,600 / 14 with the boss rank's x14) — the
     * tier above world bosses: twice the health, wider fight and bar range, rarer arrival, and double the Sparks plus
     * five Mythic drops.
     */
    public static final double COSMIC_BOSS_HEALTH = 1600.0 / BOSS_HEALTH,
            COSMIC_BOSS_MOVE_RANGE = 76,
            COSMIC_BOSS_BAR_RANGE = 220;

    public static final int COSMIC_BOSS_MIN_DAYS = 10, COSMIC_BOSS_MAX_DAYS = 16, COSMIC_BOSS_KILLS_NEEDED = 5;
    /** Every boss pays the first; a named boss (one with a trophy) adds the second on top. */
    public static final int BOSS_SPARKS = 3, NAMED_BOSS_SPARKS = 5;
    /** A world boss pays 64 Sparks beside its 3 Mythics; a Cosmic boss pays 128 Sparks beside its 5 Mythics. */
    public static final int WORLD_BOSS_SPARKS = 64, COSMIC_BOSS_SPARKS = 128;
    /** A Cleanse still running at dawn pays this to each fighter in it. */
    public static final int HUNT_SURVIVE_SPARKS = 3;
    /** Each kind given to the Light for the first time. */
    public static final int COLLECTION_GIFT_SPARKS = 1;
    /**
     * Sparks every monster kill pays by its power tier ({@link Souls#tierOf}, 1 to 5), lowest and highest (owner,
     * 2026-11-24): Basic 1 to 2 (10% for two), Uncommon 2 to 4, Rare 5 to 6, Legendary 7 to 10, Mythic 11 to 20. Index 0 is unused.
     */
    public static final int[] KILL_SPARKS = {0, 1, 2, 3, 5, 10};

    /**
     * Chance a tier 5 monster drops a bonus Legendary piece, times Item Find.
     * Bosses have a separate guaranteed Legendary roll.
     */
    /** After dawn a Cleanse-cracked ward heals one crack this often (ten seconds; must be a multiple of 10). */
    public static final int SCAR_HEAL_TICKS = 200;
}
