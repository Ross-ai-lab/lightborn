package lightborn;

import java.util.List;

/**
 * The spells. Each lives in its own tome: hold the tome in the off hand and right-click with a staff.
 * Numbers are base values, before Spell Power and upgrades.
 * Mana and cooldowns are the owner's own per-spell numbers (bolt 8 / 1 s, fireball 16 / 2 s, frost nova 18 / 5 s,
 * chain 15 / 2 s, meteor 30 / 6 s, blink 40 / 10 s, Trees 30 s, Excavate 10 mana). The other
 * non-combat spells carry first-pass numbers.
 * For defence spells baseDamage is their power (shield or heal), scaled exactly like damage.
 */
public enum Spell {
    // Owner, 2026-11-30: 10 mana and 1 s, 1.5 a bolt in play (base 3; it was 9 mana, 0.8 s). The golden yardstick.
    ARCANE_BOLT(
            "Arcane Bolt", "minecraft:amethyst_shard", 10, 20, 3, 1, true, "A fast bolt of arcane force.", Kind.ATTACK),
    // Tier 2 and a little stronger (owner, 2026-11-18): 10 damage, was 9, and a 2-block blast, was 1.75.
    // Owner, 2026-11-29: a bit of all three, 16 mana, 4 s and 3 a hit in play (was 10, 2.5 s, 5).
    FIREBALL(
            "Fireball",
            "minecraft:fire_charge",
            25, // owner, 2026-12-10: 25 mana, 1.6 a hit in play and a 2 s burn (was 16, 3, 4 s; then 30 mana read weak)
            80,
            5, // owner retune 2026-12-11: was 3.2
            2,
            true,
            "Explodes on impact and sets its targets alight. No block damage.",
            Kind.ATTACK),
    // No damage since 2026-11-29 (owner): it shoves and freezes, a defence spell like Cage.
    FROST_NOVA(
            "Ice Nova",
            "minecraft:blue_ice",
            20,
            140,
            0,
            3, // tier 3 since the ice-block freeze (owner, 2026-11-18)
            true,
            "A ring of ice around you: knocks back hard and freezes what it hits in a block of ice for 3 seconds."
                    + " No damage.",
            Kind.DEFENCE),
    // Owner, 2026-11-29: a slower rhythm and lighter bolts, 3 s and 3.2 a hit in play (was 2 s, 4).
    CHAIN_LIGHTNING(
            "Arc",
            "minecraft:lightning_rod",
            15,
            60,
            4.5, // owner, 2026-12-10: 2.25 a hit in play (was 3.2)
            3,
            true,
            "Strikes the enemy you look at, then jumps to 4 more.",
            Kind.ATTACK),
    // owner, 2026-12-10: 10 in play and 35 mana (base 20; it was 11.25 and 25). 2026-11-29: it was 18.75.
    METEOR(
            "Comet",
            "minecraft:magma_block",
            35,
            120,
            30, // owner retune 2026-12-11: was 20
            5,
            true,
            "Calls a meteor straight down from the sky where you look. It lands after 3 seconds.",
            Kind.ATTACK),
    BLINK("Blink", "minecraft:ender_pearl", 40, 400, 0, 3, true, "Teleport up to 12 blocks forward.", Kind.UTILITY),
    STONESKIN(
            "Stoneskin",
            "minecraft:iron_block",
            25,
            400,
            8,
            2,
            true,
            "Your skin turns to stone: a shield that soaks damage, and Resistance for 12 s.",
            Kind.DEFENCE),
    // Item ids stay tome_mending_light and tome_verdant_surge, so tomes already in a world keep working.
    MENDING_LIGHT(
            "Light",
            "minecraft:glistering_melon_slice",
            30,
            240,
            12,
            2,
            true,
            "Heals you and every friendly creature within 8 blocks: players, pets, villagers, animals.",
            Kind.DEFENCE),
    VERDANT_SURGE(
            "Trees",
            "minecraft:bone_meal",
            100,
            600,
            0,
            2,
            true,
            "Everything within 15 blocks grows as if bone-mealed, and saplings shoot up into full trees.",
            Kind.FARMING),
    REAP(
            "Reap",
            "minecraft:wheat",
            10,
            60,
            0,
            1,
            true,
            "Harvests every ripe crop within 8 blocks to your feet, and replants it.",
            Kind.FARMING),
    EXCAVATE(
            "Excavate",
            "minecraft:iron_pickaxe",
            10,
            40,
            0,
            2,
            true,
            "Breaks a 3 by 3 tunnel, 3 deep, into the block you look at. Mines like an iron pickaxe.",
            Kind.MINING),
    ORE_SIGHT(
            "Ore Sight",
            "minecraft:spyglass",
            100,
            4800,
            0,
            3,
            true,
            "Ores within 10 blocks glow through stone for 4 minutes.",
            Kind.MINING),
    FELLING(
            "Felling",
            "minecraft:iron_axe",
            100, // owner, 2026-11-23: 100 mana and 45 seconds (was 15 and 2)
            900,
            0,
            1,
            true,
            "Fells the whole tree you look at: every log drops at your feet.",
            Kind.FARMING),
    HERD_CALL(
            "Herd Call",
            "minecraft:lead",
            20,
            200,
            0,
            1,
            true,
            "Every grown animal within 10 blocks falls in love, as if fed.",
            Kind.FARMING),
    FORGE_FIRE(
            "Forge Fire",
            "minecraft:blast_furnace",
            25,
            400,
            0,
            2,
            true,
            "Smelts up to 32 raw ores, ore blocks and raw food you carry.",
            Kind.MINING),
    GATHERING(
            "Gathering",
            "minecraft:hopper",
            10,
            100,
            0,
            1,
            true,
            "Pulls every dropped item within 16 blocks to your feet.",
            Kind.UTILITY),
    HOMEWARD(
            "Homeward",
            "minecraft:recovery_compass",
            100,
            3600,
            0,
            2, // tier 2; given at the start again in the Spellstone (owner, 2026-11-23)
            true,
            "After 10 s, carries you to the placed Chest of Light, or your first spawn if it is not placed.",
            Kind.UTILITY),
    SKIES(
            "Skies",
            "minecraft:sunflower",
            40,
            1200,
            0,
            2,
            true,
            "Turns the weather: rain clears for 10 minutes, a clear sky brings 5 minutes of rain.",
            Kind.UTILITY),
    // The second shelf (owner, 2026-11-09: ten more, "quality bangers").
    // Owner's retune, 2026-11-10: Gravity Well 9 s; Earthshatter 25 mana, 6 s; Siphon
    // 40 mana, 8 s, a third more damage; Updraft 20 s. Water Splash replaced Spectral Blades. Dominate is gone
    // (owner, 2026-11-17: a weaker copy of the Book of Souls).
    GRAVITY_WELL(
            "Gravity Well",
            "minecraft:crying_obsidian",
            50,
            260,
            5.1, // owner, 2026-12-10: 2.55 in play (was 3.75)
            4,
            true,
            "Aim up to 40 blocks away. The star pulls creatures within 8.75 blocks for 3 s, then implodes and throws them up.",
            Kind.ATTACK),
    WATER_SPLASH(
            "Water Splash",
            "minecraft:water_bucket",
            35, // owner, 2026-12-10: 35 mana (was 20)
            80, // owner, 2026-11-29: 4 s and 3.75 a hit in play (was 3 s, 4)
            8.9, // owner retune 2026-12-11: was 7.5
            2,
            true,
            "A wave bursts from you in an arc: it strikes and throws back everything in front, puts out fire, and turns lava to stone.",
            Kind.ATTACK),
    EARTHSHATTER(
            "Earthshatter",
            "minecraft:pointed_dripstone",
            30, // owner, 2026-12-10: 30 mana (was 25)
            120,
            15.3, // owner retune 2026-12-11: was 12
            4,
            true,
            "The ground splits along your gaze for 14 blocks: stone spears strike and throw everything on the line.",
            Kind.ATTACK),
    SIPHON(
            "Essence Drain",
            "minecraft:ghast_tear",
            40,
            160,
            4.2, // owner retune 2026-12-11: was 2.4; owner, 2026-12-10: 1.2 a pulse in play (was 1.33)
            4,
            true,
            "Threads drain up to 3 creatures in sight for 4 s; half of what they lose heals you.",
            Kind.ATTACK),
    CONTAGION(
            "Contagion",
            "minecraft:fermented_spider_eye",
            40, // owner, 2026-12-10: 40 mana, 0.73 a time in play (was 20, 1)
            160, // owner, 2026-11-29: 8 s (was 6 s)
            2, // owner retune 2026-12-11: was 1.45
            3,
            true,
            "A plague on the creature you look at and its pack. When a sick monster dies, it leaps to every monster near.",
            Kind.ATTACK),
    SPIRIT_WOLVES(
            "Spirit Wolves",
            "minecraft:bone",
            100, // owner, 2026-12-10: 100 mana, 45 s, 2.1 a bite in play (was 40, 45 s, 3; they stay out every fight)
            900,
            4.2,
            4,
            true,
            "Two glowing spirit wolves join you and stay until they fall. Cast again to call them back, healed, or to raise a fallen one.",
            Kind.ATTACK),
    MIRROR_WARD(
            "Mirror Ward",
            "minecraft:glass",
            30,
            400,
            5,
            4,
            true,
            "For 8 s creatures' hits do half damage, and whoever struck takes one and a half times the hit back.",
            Kind.DEFENCE),
    UPDRAFT(
            "Jump",
            "minecraft:phantom_membrane",
            10,
            100, // 5 s (owner, 2026-11-18)
            0,
            3,
            true,
            "Hold to gather the wind, release to be thrown up: a full 1.5 s charge throws you about 40 blocks, a short one less. Scatters monsters around you; you drift down slowly for 20 s.",
            Kind.UTILITY),
    ECLIPSE(
            "Eclipse",
            "minecraft:echo_shard",
            50,
            Balance.ECLIPSE_COOLDOWN,
            0,
            4,
            true,
            "Monsters lose sight of you and you fade from view for 20 seconds. Striking anything ends it; building, mining and the rest do not.",
            Kind.UTILITY),
    SOULS(
            "Book of Souls",
            "minecraft:echo_shard",
            100,
            400,
            0,
            3, // tier 3, found like any tome; no longer given at the start (owner, 2026-11-18)
            true,
            "Raises every spirit placed in the book to fight for you. A kind's spirit is earned by slaying enough of it: every kind has a tier, 1 to 5, and needs 80, 40, 20, 10 or 5 kills by tier. Claim, rank up and place spirits at the Chest of Light; a spirit takes as many of the book's slots as its tier.",
            Kind.UTILITY),
    RADIANT_PULSE(
            "Radiant Pulse",
            "minecraft:glowstone_dust",
            30,
            600,
            0,
            1,
            true,
            "A sphere of light ripples outward from the book to 24 blocks. Open paths stay lit for 30 seconds. No damage.",
            Kind.UTILITY),
    // A line of light running to treasure (owner, 2026-11-16).
    TREASURE_THREAD(
            "Treasure Thread",
            "minecraft:gold_nugget",
            100,
            2400,
            0,
            3,
            true,
            "A line of light runs from the book to the nearest unopened chest within 60 blocks, and the chest shows"
                    + " through stone, like ore under Ore Sight, for a minute.",
            Kind.UTILITY),
    // Owner, 2026-11-18: ride your staff like a broom, 15 mana a second.
    FLIGHT(
            "Flying",
            "minecraft:breeze_rod",
            15,
            60,
            0,
            5,
            true,
            "Ride your staff through the air: it flies where you look, Space rises, Shift gets off. Costs 15 mana a"
                    + " second aloft; when the mana runs dry you drift down slowly. Cast again to land.",
            Kind.UTILITY),
    // Owner, 2026-11-18: one monster in a visible cage for 20 seconds; 20 mana, 20 second cooldown.
    CAGE(
            "Cage",
            "minecraft:iron_bars",
            20,
            400,
            0,
            3,
            true,
            "Shuts the monster or animal you look at (within 16 blocks) in a cage of iron bars for 20 seconds: it cannot move,"
                    + " turn, strike or be hurt. Can't be cast on bosses.",
            Kind.DEFENCE),
    // Taunt (owner, 2026-11-18): a totem of light that draws every nearby monster onto itself.
    TAUNT(
            "Taunt",
            "minecraft:bell",
            30,
            300,
            0,
            3,
            true,
            "Raises a chiming totem of light a few blocks ahead for 10 seconds: every monster within 12 blocks turns to"
                    + " attack it. It has your health and armour. Strike a taunted monster and it comes for you"
                    + " instead. No effect on bosses.",
            Kind.DEFENCE),
    // The third shelf (owner, 2026-11-21: "add 10 new spells"). Sanctuary took the
    // place of a planned Veil, which only copied Nyx's Eclipse.
    // Owner, 2026-11-29: no cooldown, and a charge: the longer it pours, the harder and thicker it grows.
    SUNBEAM(
            "Incinerate",
            "minecraft:blaze_powder",
            3, // owner, 2026-12-10: 3 mana a pulse (was 4)
            0,
            2.2, // owner retune 2026-12-11: was 1.5; owner, 2026-12-10: 0.75 a hit in play (was 1.2); at 3 mana and 1.2
            // it read 1.67x
            3,
            true,
            "Hold to pour a growing stream of fire. It strikes every creature in its path up to the first wall. The longer"
                    + " you pour, the harder and thicker it burns: from almost nothing at first to its full power"
                    + " after 6 seconds.",
            Kind.ATTACK),
    WISPS(
            "Wisps",
            "minecraft:glow_berries",
            60, // owner, 2026-12-10: 60 mana, 0.5 a strike in play (was 30, 0.72); back every 16 s
            320,
            1.1, // owner retune 2026-12-11: was 1.0
            2,
            true,
            "Five motes of light leave the book for 10 seconds. Each hunts the nearest monster within 16 blocks and"
                    + " strikes it once a second until it fades.",
            Kind.ATTACK),
    // Owner, 2026-11-29: 24 mana, 3 s (was 12, 1.5 s).
    HALO_DISC(
            "Halo Disc",
            "minecraft:gold_ingot",
            24,
            60,
            4.15, // owner retune 2026-12-11: was 3.7; owner, 2026-11-29: lighter cuts, 1.85 in play (was 3)
            2,
            true,
            "Throws a spinning blade of light 14 blocks that comes back to you, cutting every creature both ways.",
            Kind.ATTACK),
    // Owner, 2026-11-29: 15 s and double damage (was 10 s, 7 a star), then 35 stars at 7.75 a star in play, 18 s.
    STARFALL(
            "Starfall",
            "minecraft:nether_star",
            40,
            360,
            11.3, // owner retune 2026-12-11: was 9.4; owner, 2026-12-10: 4.7 a star in play (was 7.75; 5.25 read 1.12x
            // over 64 fights)
            4,
            true,
            "For 6 seconds small stars fall over the place you aim at (up to 32 blocks away), each bursting where it"
                    + " lands.",
            Kind.ATTACK),
    STONE_WALL(
            "Stone Wall",
            "minecraft:cobblestone_wall",
            10,
            200,
            0,
            2,
            true,
            "A wall of stone 8 wide and 3 high rises across your gaze where you look, and crumbles after 10 seconds.",
            Kind.DEFENCE),
    SANCTUARY(
            "Ward",
            "minecraft:beacon",
            35,
            2400,
            0,
            3,
            true,
            "A ward of light 5 blocks round you for 20 seconds: monsters are thrust out and cannot step in, and"
                    + " their shots stop at its edge.",
            Kind.DEFENCE),
    LIGHT_BRIDGE(
            "Light Bridge",
            "minecraft:end_rod",
            20,
            100,
            0,
            2,
            true,
            "A path of light runs 24 blocks from your feet along your gaze, over gaps, water, lava and goo, and fades"
                    + " after 30 seconds.",
            Kind.UTILITY),
    OWL_SIGHT(
            "Owl Sight",
            "minecraft:ender_eye",
            30,
            3200,
            0,
            2,
            true,
            "You see in the dark, and every monster within 32 blocks glows through walls for you, for 30 seconds.",
            Kind.UTILITY),
    SPIRIT_STEED(
            "Light Steed",
            "minecraft:saddle",
            100,
            4800,
            0,
            3,
            true,
            "A horse of light to ride for 2 minutes: swift, tireless, never hurt by a fall, and it lights the way like"
                    + " a piece of Light gear. It fades the moment you leave it.",
            Kind.UTILITY),
    // The fourth shelf (owner, 2026-11-21: "build another 10 spells").
    TETHER(
            "Tether",
            "minecraft:tripwire_hook",
            15,
            60,
            0,
            2,
            true,
            "A line of light to the block you look at, up to 24 blocks away, pulls you to it.",
            Kind.UTILITY),
    WAYGLOW(
            "Wayglow",
            "minecraft:glow_ink_sac",
            4,
            10,
            0,
            1,
            true,
            "Throws a mote of light up to 32 blocks: it stays where it lands, or where its flight ends, and lights the"
                    + " place like a torch, for good. A touch takes it down.",
            Kind.MINING),
    THORNFIELD(
            "Thornfield",
            "minecraft:sweet_berries",
            30,
            400, // owner, 2026-11-29: 20 s, as long as it grows (was 10 s, growing 8)
            0.65, // owner retune 2026-12-11: was 0.44; owner, 2026-12-10: 0.22 a second in play (was 0.9)
            2,
            true,
            "Roots tear up out of the ground where you aim, in a patch 4 blocks round and half as long again away from"
                    + " you, for 8 seconds: monsters in them are slowed and cut every second.",
            Kind.ATTACK),
    LIGHTBRAND(
            "Fire Infusion",
            "minecraft:golden_sword",
            100,
            3600,
            0.7, // owner retune 2026-12-11: was 1.7; owner, 2026-12-10: 0.85 extra damage per blow at neutral Spell
            // Power (was 2, then 1.15)
            2,
            true,
            "For 3 minutes the weapons you hold shed golden light. Your weapon hits deal 0.35 extra damage"
                    + " at neutral Spell Power and set targets alight.",
            Kind.ATTACK),
    BALL_LIGHTNING(
            "Ball Lightning",
            "minecraft:copper_bulb",
            30,
            120,
            2, // owner retune 2026-12-11: was 2.55; owner, 2026-12-10: 1.275 a zap in play (was 1.5)
            3,
            true,
            "A shining orb drifts through walls for 8 seconds, zapping the three monsters nearest it (within"
                    + " 5 blocks) about every 0.63 seconds.",
            Kind.ATTACK),
    BLADE_RING(
            "Blade Ring",
            "minecraft:iron_sword",
            60, // owner, 2026-12-10: 60 mana, 0.875 a cut in play (was 30, 2)
            600, // owner, 2026-11-29: 30 s, once a fight (was 15 s)
            2.3, // owner retune 2026-12-11: was 1.75
            3,
            true,
            "Three blades of light circle you for 8 seconds, cutting every monster that comes within 2.5 blocks.",
            Kind.ATTACK),
    REWIND(
            "Rewind",
            "minecraft:clock",
            30,
            1200,
            0,
            3,
            true,
            "Marks the moment: 10 seconds later (it counts down) you are pulled back to where you stood, with the"
                    + " health you had then, if it was more. A blow that would kill you meanwhile pulls you back at once.",
            Kind.DEFENCE),
    TWINCAST(
            "Twincast",
            "minecraft:amethyst_cluster",
            30,
            0,
            0,
            4,
            true,
            "The next spell you cast within 5 seconds is cast a second time a moment later, for free. Spells that"
                    + " last or call one thing (a steed, a sight, a brand) are not twinned.",
            Kind.UTILITY),
    // The fifth and last shelf (owner, 2026-11-22: "add 10 more spells, this will be the final 10").
    CYCLONE(
            "Cyclone",
            "minecraft:wind_charge",
            30,
            240,
            1.2, // owner retune 2026-12-11: was 1.0; owner, 2026-12-10: 0.5 a hit in play (was 1.5, then 0.55)
            2, // owner, 2026-11-29: Uncommon, as it measured weak (0.49) at Rare
            true,
            "A whirlwind spins away along the ground where you look for 5 seconds, catching monsters, lifting and"
                    + " cutting them, then flinging them out.",
            Kind.ATTACK),
    RUNE_SNARE(
            "Trap",
            "minecraft:tripwire_hook",
            30, // owner retune 2026-12-11: was 40; owner, 2026-12-10: 40 mana (was 15, then 30)
            80, // owner, 2026-11-29: 4 s (was 3 s); it now arms after 4 s too
            11.5, // owner retune 2026-12-11: was 8
            2,
            true,
            "Sets a magic trap on the ground you look at. When a monster steps on it, it bursts: every monster near it"
                    + " is struck, thrown up, blinded and dazed. Up to 3 traps wait until something sets them off.",
            Kind.ATTACK),
    // Owner, 2026-11-29: 25 a monster in play (base 50; it was 7, then 20), 80 mana, 35 s, no undead bonus (was 1.5x),
    // and everything struck burns 10 s.
    DAWNBREAK(
            "Dawnbreak",
            "minecraft:sunflower",
            100, // owner, 2026-12-10: 100 mana, 65 s, 20 a monster in play (was 80, 35 s, 25)
            1300,
            52, // owner retune 2026-12-11: was 40
            5,
            true,
            "You gather the light for a moment, then a sun bursts from you: every monster within 16 blocks is struck"
                    + " hard, thrown back and set alight.",
            Kind.ATTACK),
    EMBERWALK(
            "Emberwalk",
            "minecraft:magma_block",
            30,
            3600,
            0,
            3,
            true,
            "For a minute you cannot burn, monsters that strike you catch fire, and lava hardens to a glowing crust"
                    + " under your feet. It melts back once you have passed.",
            Kind.DEFENCE),
    CRYSTAL_SHELL(
            "Ice Crystal",
            "minecraft:amethyst_block",
            50,
            1600,
            0,
            3,
            true,
            "Seals you in crystal for 5 seconds: nothing can hurt you, you mend fast, and harm and fire leave you."
                    + " When it shatters, monsters within 8 blocks are thrown back and frozen for 3 seconds.",
            Kind.DEFENCE),
    TRANSPOSE(
            "Transpose",
            "minecraft:ender_pearl",
            0,
            60,
            0,
            1,
            true,
            "You and the creature you look at, up to 40 blocks away, trade places. It does nothing to bosses.",
            Kind.UTILITY),
    MOONGATE(
            "Moongate",
            "minecraft:crying_obsidian",
            100,
            1200,
            0,
            2,
            true,
            "Opens a portal just ahead of you and another where you look, up to 100 blocks away. For a minute, players,"
                    + " animals and items that walk into one walk on out of the other. Monsters cannot pass.",
            Kind.UTILITY),
    QUICKENING(
            "Quickening",
            "minecraft:wheat",
            100,
            1200,
            0,
            1,
            true,
            "Every baby animal and villager within 12 blocks grows up at once.",
            Kind.FARMING),
    LIGHT_BORE(
            "Light Bore",
            "minecraft:iron_pickaxe",
            100,
            200,
            0,
            3, // Rare: Uncommon is capped at 20 spells (owner, 2026-11-22), and it was "a bit too op"
            true,
            "A beam bores a tunnel 2 high and 8 long straight ahead, level with your feet, as an iron pickaxe"
                    + " would. What it digs lands at your feet.",
            Kind.MINING),
    // The sixth shelf (owner, 2026-11-22: "create 6 legendary spells and 7 mythic spells"; reworked the same day).
    SENTINEL(
            "Sentinel",
            "minecraft:blue_ice",
            80, // owner, 2026-12-10: 80 mana and 100 s, shards unchanged (was 50, 60 s)
            2000,
            6.9, // owner retune 2026-12-11: was 5
            4,
            true,
            "A great crystal of ice rises from the ground where you look, up to 24 blocks away, for 30 seconds. Every"
                    + " second it shoots an ice shard at the nearest monster it can see within 16 blocks, which"
                    + " chills it: slowed, and taking 30% more harm from everything else.",
            Kind.ATTACK),
    BLIZZARD(
            "Blizzard",
            "minecraft:powder_snow_bucket",
            50, // owner retune 2026-12-11: was 80; owner, 2026-12-10: 80 mana and 90 s, bites unchanged (was 50, 25 s)
            500, // owner retune 2026-12-11: was 1800
            3.4, // owner retune 2026-12-11: was 2
            4,
            true,
            "A blizzard rages for 8 seconds where you look, up to 32 blocks away, 6 blocks round. Monsters in it are"
                    + " slowed hard, frozen through and bitten every half second.",
            Kind.ATTACK),
    WELLSPRING(
            "Mana Tempest",
            "minecraft:feather",
            0,
            3600,
            0,
            4,
            true,
            "For 15 seconds your spells cost no mana.",
            Kind.UTILITY),
    BANISH(
            "Smite",
            "minecraft:end_rod",
            60, // owner retune 2026-12-11: was 100; owner, 2026-12-10: 100 mana, 43 in play (was 80, 60)
            1400, // owner, 2026-11-23: 70 s, and a fifth harder
            130, // owner retune 2026-12-11: was 86; owner, 2026-11-29: one huge blow (was 24 in play), his choice over
            // his old no-insta-kill rule
            4,
            true,
            "A pillar of light strikes the monster you look at, up to 32 blocks away, for a huge blow. Only that one"
                    + " monster is struck.",
            Kind.ATTACK),
    // Owner, 2026-11-29: Soul Link became Chain Link: no damage, 30 mana, 30 s cooldown, 8 s of chains (was 40, 30 s,
    // 10 s).
    SOUL_LINK(
            "Chain Link",
            "minecraft:iron_chain",
            30,
            600,
            0,
            3, // owner, 2026-11-29: Rare, with no damage (was Legendary)
            true,
            "Chains bind the monster you look at, up to 24 blocks away, to the 4 monsters nearest it within 8 blocks,"
                    + " for 8 seconds. The chains drag them in toward it and slow them all.",
            Kind.DEFENCE),
    TIME_STOP(
            "Time Stop",
            "minecraft:clock",
            100,
            3600,
            0,
            5,
            true,
            "Time stands still round you for 10 seconds: every monster within 24 blocks, and every shot in the air,"
                    + " hangs where it is. Bosses are only slowed.",
            Kind.DEFENCE),
    TEMPEST(
            "Tempest",
            "minecraft:lightning_rod",
            80, // owner, 2026-12-10: 80 mana and 95 s, bolts unchanged (was 50, 1 min); 2026-11-29: 15 s of storm
            1900,
            7.9, // owner retune 2026-12-11: was 5.4; owner, 2026-11-29: 2.7 a bolt in play (was 4.5), so the longer,
            // cheaper storm stays on target
            5,
            true,
            "A storm gathers over you for 15 seconds: every second lightning strikes the 3 monsters nearest you"
                    + " within 20 blocks and sets them alight.",
            Kind.ATTACK),
    COLOSSUS(
            "Giant Golem",
            "minecraft:iron_block",
            100,
            4800,
            6.4, // owner retune 2026-12-11: was 2.4; owner, 2026-12-10: 1.2 a blow in play, each blow exactly that
            // (GiantGolemBlowMixin; was 3.5)
            5,
            true,
            "One giant golem fights beside you while this tome is equipped. It slams nearby monsters and uses no"
                    + " Command. Cast again to recall and heal it.",
            Kind.ATTACK),
    ASCENSION(
            "Gigantify",
            "minecraft:nether_star",
            100,
            4800,
            0,
            5,
            true,
            "For 30 seconds you stand three times as tall: you reach and step far, strike twice as hard, take less"
                    + " harm, and every blow you land shakes the monsters round your target. Grows only as far as the"
                    + " space round you allows.",
            Kind.UTILITY),
    RENEWAL(
            "Golden Apple",
            "minecraft:golden_apple",
            100,
            12000,
            0,
            5,
            true,
            "You gain what eating a golden apple gives: Regeneration II for 5 seconds and Absorption for 2 minutes.",
            Kind.DEFENCE),
    TRANSMUTE(
            "Transmute",
            "minecraft:coal",
            100,
            3600,
            0,
            5,
            true,
            "Every solid block within 10 blocks of you turns to coal ore (not ores, chests and the like, or anything"
                    + " inside a ward of light). Its upgrades add other ores to the mix.",
            Kind.MINING),
    // The seventh shelf (owner, 2026-11-22: "5 more legendary spells ... transformations into beasts / monsters /
    // spirits", Shrinking at tier 1, and 11 more Basic spells).
    WOLF_FORM(
            "Wolf Form",
            "minecraft:bone",
            100, // every transformation costs 100 (owner, 2026-11-23)
            3100, // owner, 2026-12-10: 155 s (was 2 min)
            8.5, // owner retune 2026-12-11: was 6
            4,
            true,
            "For 30 seconds you become a great wolf: you run fast and leap high, your bites strike half again as hard,"
                    + " and right-click pounces on the monster you look at, up to 12 blocks away.",
            Kind.ATTACK),
    BEAR_FORM(
            "Bear Form",
            "minecraft:leather",
            100,
            3200, // owner, 2026-12-10: 160 s (was 3 min)
            6,
            4,
            true,
            "For 30 seconds you become a great bear: 10 more hearts, Resistance, no knockback, blows twice as hard, and"
                    + " right-click roars, striking and throwing back every monster within 5 blocks.",
            Kind.ATTACK),
    SPIDER_FORM(
            "Spider Form",
            "minecraft:spider_eye",
            100,
            2400,
            0,
            4,
            true,
            "For 45 seconds you become a spider: you climb any wall, see in the dark, take no fall damage, your bites"
                    + " poison, and right-click shoots a web that pins the monster you look at, up to 24 blocks away, for as"
                    + " long as you stay a spider.",
            Kind.UTILITY),
    BLAZE_FORM(
            "Blaze Form",
            "minecraft:blaze_rod",
            100,
            3600,
            3.95, // owner retune 2026-12-11: was 3.8; owner, 2026-12-10: 1.9 a fireball in play (was 2.5)
            4,
            true,
            "For 30 seconds you become a blaze: fire cannot hurt you, you drift down slowly and hold jump to rise, and"
                    + " right-click throws three fireballs that burst where they land.",
            Kind.ATTACK),
    SPIRIT_WALK(
            "Spirit Walk",
            "minecraft:phantom_membrane",
            100,
            1200,
            0,
            1, // Basic (owner, 2026-11-23)
            true,
            "For 30 seconds your spirit flies through walls with Night Vision while your body waits. Nothing can touch"
                    + " your spirit. Hold right-click to zoom. Press Q to return early.",
            Kind.UTILITY),
    SHRINKING(
            "Shrinking",
            "minecraft:red_mushroom",
            100,
            1200,
            0,
            1,
            true,
            "For 30 seconds you are six times smaller: you fit through the smallest gaps and are hard to hit. You grow"
                    + " back only where there is room.",
            Kind.UTILITY),
    GILLS(
            "Gills",
            "minecraft:tropical_fish",
            10,
            3000,
            0,
            1,
            true,
            "For 2 minutes you breathe, see and dig under water as on land, and swim fast.",
            Kind.UTILITY),
    PURIFY(
            "Purify",
            "minecraft:milk_bucket",
            15,
            600,
            0,
            1,
            true,
            "Every harmful effect on you is lifted, fire and frost leave you, and no harmful effect can take hold"
                    + " for 8 seconds.",
            Kind.DEFENCE),
    ENDER_POCKET(
            "Ender Pocket",
            "minecraft:ender_chest",
            100,
            0, // no cooldown (owner, 2026-11-23)
            0,
            1,
            true,
            "Opens your ender chest, wherever you are.",
            Kind.UTILITY),
    WORKBENCH(
            "Workbench",
            "minecraft:crafting_table",
            100,
            40,
            0,
            1,
            true,
            "Opens a crafting table, wherever you are. Its upgrades add other stations (one in each tier), and the"
                    + " arrows or the left and right keys switch between them.",
            Kind.UTILITY),
    ENFEEBLE( // Weaken until 2026-12-22 (owner chose it for a rework)
            "Chicken Hex",
            "minecraft:feather",
            15,
            500, // owner, 2026-11-23: 25 s
            0,
            1,
            true,
            "Turns the monster you look at, up to 24 blocks away, into a harmless chicken for 8 seconds. "
                    + "Bosses only deal half their harm and slow down for 10 seconds.",
            Kind.DEFENCE),
    BOULDER(
            "Boulder",
            "minecraft:cobblestone",
            30, // owner, 2026-12-10: 30 mana, 3.5 in play (was 15, 5.3)
            120, // owner, 2026-11-23: 6 s
            5.4, // owner retune 2026-12-11: was 7; owner, 2026-11-29: a smash within 3.5 (was 4.5 within 2)
            1,
            true,
            "You hurl a heavy boulder that falls in a steep arc and smashes every monster within 3.5 blocks of where it lands,"
                    + " throwing them back.",
            Kind.ATTACK),
    FROSTWALK(
            "Frostwalk",
            "minecraft:packed_ice",
            100,
            1200,
            0,
            1,
            true,
            "For 60 seconds water freezes under your feet as you walk, 5 blocks round you and ahead of you, even"
                    + " as you jump, and melts behind you.",
            Kind.UTILITY),
    FRIGHT(
            "Fright",
            "minecraft:goat_horn",
            40,
            500, // 2026-12-22, with its rework (owner, 2026-11-23: 40 s)
            0,
            1,
            true,
            "A giant ghost face bursts out of you and rushes 18 blocks ahead, screaming. Everything it passes, "
                    + "monster, animal or villager, flees from you for 6 seconds. Bosses only slow down and deal half damage.",
            Kind.DEFENCE),
    // In place of The Dragon (owner, 2026-11-23: "remove dragon spell. add another form instead").
    WARDEN_FORM(
            "Warden Form",
            "minecraft:echo_shard",
            100,
            6000,
            41, // owner retune 2026-12-11: was 16; owner, 2026-12-10: an 8 boom in play (was 10)
            5,
            true,
            "For 30 seconds you become a warden: 20 more hearts, Resistance, no knockback, blows twice as hard, and"
                    + " right-click lets out a sonic boom that tears through every monster in a line 16 blocks long.",
            Kind.ATTACK),

    // The eighth shelf (owner, 2026-11-23: five Legendary spells; he deleted Bounty and Exile the same day).
    COMET_DASH(
            "Comet Dash",
            "minecraft:firework_rocket",
            40,
            300,
            11.6, // owner retune 2026-12-11: was 8.9; owner, 2026-12-10: 4.45 a hit in play (was 8.7)
            2, // Uncommon since 2026-11-29 (owner; was Legendary), in Uncommon's one free place
            true,
            "You streak 14 blocks along your gaze as a comet, striking every monster you pass and throwing it aside."
                    + " No fall harm for a moment after.",
            Kind.ATTACK),
    DOOM(
            "Doom",
            "minecraft:wither_skeleton_skull",
            40,
            900,
            0,
            4,
            true,
            "Sets a skull of doom over the creature you look at for 15 seconds: it takes 35% more harm from"
                    + " everything and suffers one curse drawn at random. Each upgrade adds a curse it always suffers.",
            Kind.DEFENCE),
    LIFEBLOOM(
            "Lifebloom",
            "minecraft:spore_blossom",
            50,
            900,
            0,
            4,
            true,
            "A flowering tree of light grows where you look for 20 seconds, its ring of reach glowing on the ground."
                    + " Every 2 seconds it heals players, pets and villagers inside by 2 and lifts one harmful effect"
                    + " from each.",
            Kind.DEFENCE),
    EYE_OF_WINTER(
            "Eye of Winter",
            "minecraft:blue_ice",
            60,
            160,
            4, // owner retune 2026-12-11: was 2.6; owner, 2026-12-10: 1.3 a shard in play (was 2.75)
            4,
            true,
            "A slow frost vortex flies straight for 6 seconds, shedding a spiral of ice shards. The shards slow their targets. Each monster hit has a 35% chance per cast to freeze for 2 seconds.",
            Kind.ATTACK),
    ORB_OF_STORMS( // Orb of Storms until 2026-12-22 (owner chose it for a rework)
            "Storm Rod",
            "minecraft:lightning_rod",
            18, // for one of two rods; the orb cost 25 every 8 s
            40,
            3.7, // 3.5 read 0.93x (bench, two rods, 2026-12-22)
            3,
            true,
            "Raises a storm rod where you look, for 30 seconds. Two can stand at once, joined by a lightning fence: "
                    + "monsters that cross it are shocked and thrown back. Each rod also zaps the nearest monster.",
            Kind.ATTACK),
    BONESTORM(
            "Bonestorm",
            "minecraft:bone_block",
            30,
            120,
            0.63, // owner, 2026-12-10: 0.31 a spike in play (was 0.7)
            3,
            true,
            "Hold the cast to gather up to 35 bone spikes over 5 seconds. Release to hurl them in a tight fan, or throw automatically when full.",
            Kind.ATTACK),
    FROST_BOMB(
            "Frost Bomb",
            "minecraft:packed_ice",
            25,
            120,
            7.25, // owner retune 2026-12-11: was 5.8; owner, 2026-12-10: a 2.9 burst in play (was 4.5)
            3,
            true,
            "Raise an ice crystal from the ground where you aim. Three pulses slow and hurt nearby monsters, then the crystal bursts after 4 seconds.",
            Kind.ATTACK),
    FLAME_WALL(
            "Flame Wall",
            "minecraft:magma_cream",
            55, // owner, 2026-12-10: 55 mana (was 30)
            180,
            4.3, // owner, 2026-12-10: 2.15 a second in play (was 2.5)
            3,
            true,
            "Raise a seven-block wall of flame for 5 seconds. It burns monsters in its path and kindles your arrows and spell projectiles passing through.",
            Kind.ATTACK),
    SPARK(
            "Spark",
            "minecraft:lightning_rod",
            15, // owner, 2026-12-10: 15 mana (was 18)
            28,
            3.15, // owner retune 2026-12-11: was 1.7
            2,
            true,
            "Scatter seven airborne sparks for up to 5 seconds. They pass through monsters, striking each once per spark, and ricochet off blocks.",
            Kind.ATTACK),
    FROSTBOLT(
            "Frostbolt",
            "minecraft:packed_ice",
            18,
            48,
            6.25, // owner retune 2026-12-11: was 5.4; owner, 2026-12-10: 2.7 a hit in play (was 3)
            2,
            true,
            "Send a slow orb of frost through creatures in its path. It chills for 2 seconds and shatters into an icy burst on striking terrain.",
            Kind.ATTACK),
    EMBER_FUSILLADE(
            "Ember Fusillade",
            "minecraft:fire_charge",
            25, // owner, 2026-12-10: 25 mana (was 28)
            70,
            1.95, // owner retune 2026-12-11: was 2.6
            3,
            true,
            "Gather eight embers overhead over 3 seconds. They launch together where you are aiming, each bursting in a small area on impact.",
            Kind.ATTACK),
    POOR_MANS_ROSE(
            "Poor Man's Rose",
            "minecraft:wither_rose",
            100,
            8 * 60 * 20,
            200,
            4,
            true,
            "Cast to arm the Rose. Keep it equipped. If you take a fatal hit, survive with 6 hearts,"
                    + " blast nearby terrain, and strike monsters within 40 blocks.",
            Kind.DEFENCE),
    WINTERS_BREATH(
            "Winter's Breath",
            "minecraft:snowball",
            12,
            30,
            2.6, // owner, 2026-12-11: the tenth shelf, set by the real-fight bench (1.00 on its first run)
            1,
            true,
            "Breathe a cone of freezing air 8 blocks ahead: every creature in it that you can see is struck and "
                    + "chilled.",
            Kind.ATTACK),
    THUNDERPEAL(
            "Thunderpeal",
            "minecraft:copper_ingot",
            20,
            120,
            3.7, // owner, 2026-12-11: the tenth shelf, set by the real-fight bench (first draft 4.0)
            1,
            true,
            "A clap of thunder round you: every monster within 4.5 blocks is struck, thrown back and dazed for 2 "
                    + "seconds.",
            Kind.ATTACK),
    STORMCLOUD(
            "Stormcloud",
            "minecraft:lightning_rod",
            30,
            200,
            1.8, // owner, 2026-12-11: the tenth shelf, set by the real-fight bench (first draft 2.4)
            2,
            true,
            "A storm cloud gathers over the creature you look at and follows it for 8 seconds, striking it with "
                    + "lightning every second. If it dies, the cloud moves on to the nearest monster once.",
            Kind.ATTACK),
    SINKHOLE(
            "Sinkhole",
            "minecraft:coarse_dirt",
            35,
            160,
            12.5, // owner, 2026-12-11: the tenth shelf, set by the real-fight bench (first draft 7.0)
            4,
            true,
            "The ground where you look (up to 20 blocks) gives way 3.5 blocks round: monsters in it, and any that "
                    + "walk in, sink and are held, then crushed as it closes after 3 seconds.",
            Kind.ATTACK),
    CINDERSEED(
            "Cinderseed",
            "minecraft:torchflower_seeds",
            45,
            200,
            10.0, // owner, 2026-12-11: the tenth shelf, set by the real-fight bench (first draft 6.0)
            4,
            true,
            "Plant a burning seed in the creature you look at. After 3 seconds it bursts within 3 blocks and "
                    + "seeds the 2 nearest monsters, whose seeds burst and spread in turn, three times over.",
            Kind.ATTACK),
    TIDAL_WAVE(
            "Tidal Wave",
            "minecraft:heart_of_the_sea",
            50,
            240,
            17.6, // owner, 2026-12-11: the tenth shelf, set by the real-fight bench (first draft 9.0)
            4,
            true,
            "A wall of water 7 blocks wide rolls 16 blocks along your gaze, striking every creature once, "
                    + "sweeping it along and putting out its fire.",
            Kind.ATTACK),
    RUNIC_ORBIT(
            "Crystal Orbit",
            "minecraft:amethyst_shard",
            30,
            300,
            6.5, // 2026-12-22, with its rework: six crystals for the old three of 13
            4,
            true,
            "Six great crystals wheel round you for 10 seconds, and each breaks on one shot meant for you. Cast again "
                    + "to hurl all that are left, spiralling, where you look.",
            Kind.ATTACK),
    WORLDROOT(
            "Worldroot",
            "minecraft:mangrove_roots",
            70,
            400,
            27.7, // owner, 2026-12-11: the tenth shelf, set by the real-fight bench (first draft 22.0)
            5,
            true,
            "A giant root bursts up under the monster you look at, throwing it and every monster within 4 blocks "
                    + "high into the air, then slams them back down.",
            Kind.ATTACK),
    RIMEWYRM(
            "Rimewyrm",
            "minecraft:blue_ice",
            60,
            300,
            50.0, // 2026-12-11: Frost's tenth spell, set by the real-fight bench (first draft 16.0)
            5,
            true,
            "An ice serpent winds out toward the monster you look at (28 blocks), wounding and chilling all it "
                    + "passes through, then coils round its prey and bursts, striking every monster within 3.5 blocks.",
            Kind.ATTACK),
    ASTRAL_SIGIL(
            "Astral Sigil",
            "minecraft:amethyst_cluster",
            55,
            260,
            6.4, // 2026-12-11: Arcane's tenth spell, set by the real-fight bench (first draft 4.0)
            4,
            true,
            "Two vast circles of stars open where you look (28 blocks), one on the ground and one in the sky, slowing "
                    + "everything inside; a second later a pillar of starlight crashes between them, striking every "
                    + "monster within 4 blocks five times.",
            Kind.ATTACK),
    PHOENIX_DIVE(
            "Phoenix Dive",
            "minecraft:fire_charge",
            50,
            240,
            10.8, // 2026-12-12: a new Fire spell; 8.0 benched 0.87, 9.6 benched 0.96 then 0.80 (dive hits vary)
            4,
            true,
            "A phoenix of fire bursts up beside you, wheels overhead and dives where you look (30 blocks), searing "
                    + "every monster its wings sweep past, then bursts into a ring of fire striking all within 4 blocks.",
            Kind.ATTACK),
    PETAL_TEMPEST(
            "Petal Tempest",
            "minecraft:pink_petals",
            50,
            260,
            6.0, // 2026-12-12: a new Nature spell; first draft 3.0 benched 0.51
            4,
            true,
            "A cyclone of blade petals spins up where you look (24 blocks), 4 blocks round, cutting every monster inside "
                    + "twice a second for 3 seconds and slowing it; then the petals burst outward, striking all within "
                    + "5 blocks for double.",
            Kind.ATTACK),
    GUANYIN(
            "100-Type Guanyin Bodhisattva",
            "minecraft:totem_of_undying",
            0,
            0,
            6.8, // owner retune 2026-12-11: was 2.6; owner, 2026-12-10: 1.3 a palm in play (was 3.5)
            5,
            true,
            "Hold to summon a golden guardian. The first palm launches after 3 seconds, then the barrage quickens."
                    + " You stay still, even in midair, until you release or run out of mana.",
            Kind.ATTACK),
    EVENT_HORIZON(
            "Singularity",
            "minecraft:crying_obsidian",
            70,
            360,
            26.0,
            5,
            true,
            "Opens a black star with twin accretion rings where you look (28 blocks). It pulls and crushes monsters"
                    + " within 9 blocks for 1.8 seconds, then snaps shut in a supernova.",
            Kind.ATTACK),
    SKY_ANVIL(
            "Skybreaker",
            "minecraft:anvil",
            65,
            320,
            28.0,
            5,
            true,
            "Forges a colossal storm warhammer overhead where you look (28 blocks). It slams down into a ring of"
                    + " cracked stone and radial lightning, then rains sky bolts for 2.5 seconds.",
            Kind.ATTACK),
    // The mythology spells (2026-12-22), each its own class run by SpellShow.
    KRAKEN_GRASP(
            "Kraken's Grasp",
            "minecraft:prismarine",
            90,
            400,
            4.8,
            5,
            true,
            "Opens a black whirlpool where you look (26 blocks). Eight arms rise from it, draw monsters"
                    + " in and slam the nearest one after another for 6 seconds, then all come down together for"
                    + " double.",
            Kind.ATTACK),
    SUN_CHARIOT(
            "Sun Chariot",
            "minecraft:sunflower",
            20,
            360,
            25.0, // 18 read 0.73x of its target (bench, 2026-12-22, once the burst reached all it threw)
            5,
            true,
            "Ride the sun's own chariot. Its burning horses gallop where you look, throw monsters far"
                    + " aside and leave a burning track. Hold right-click to go faster, left-click to explode it"
                    + " (it strikes all you threw aside too), Shift to step off.",
            Kind.ATTACK),
    FENRIR_BITE(
            "Fenrir's Bite",
            "minecraft:blue_ice",
            45,
            200,
            22.0,
            4,
            true,
            "A giant ice wolf's jaws rise round the spot you look at (24 blocks) and snap shut. Monsters"
                    + " below 35% health take double.",
            Kind.ATTACK),
    PANDORA_BOX(
            "Pandora's Box",
            "minecraft:chest",
            110,
            8400,
            0,
            4,
            true,
            "Sets down a box that opens, and five random things fly out. It can be anything in the world, but"
                    + " strong things (gear, tomes, totems) come out only now and then.",
            Kind.UTILITY),
    TROJAN_HORSE(
            "Trojan Horse",
            "minecraft:hay_block",
            70,
            500,
            3.2,
            4,
            true,
            "Rolls out a great wooden horse (18 blocks) that monsters within 13 blocks cannot resist."
                    + " After 4.5 seconds it bursts, and the five soldiers hidden inside run them down, three blows"
                    + " each.",
            Kind.ATTACK),
    HYDRA_BLOOM(
            "Hydra Bloom",
            "minecraft:big_dripleaf",
            45,
            240,
            1.7,
            3,
            true,
            "Plants a three-headed flower (18 blocks) that spits at monsters within 14 blocks for 8"
                    + " seconds. Each one it kills grows it another head, up to six.",
            Kind.ATTACK),
    BIFROST(
            "Bifrost",
            "minecraft:amethyst_shard",
            30,
            200,
            0,
            3,
            true,
            "A rainbow arches from your feet to the ground you look at, up to 40 blocks away, and carries"
                    + " you over it. No fall harm when you land.",
            Kind.UTILITY),
    GORGON_AEGIS(
            "Gorgon's Aegis",
            "minecraft:shield",
            30,
            400,
            0,
            3,
            true,
            "A bronze shield with a gorgon's face hangs before you for 8 seconds. It halves every hit"
                    + " from the front and turns the monster that struck it to stone for 2.5 seconds. Bosses are"
                    + " only held in place.",
            Kind.DEFENCE),
    CORNUCOPIA(
            "Cornucopia",
            "minecraft:goat_horn",
            100,
            6000,
            0,
            2,
            true,
            "The horn of plenty pours out six different foods.",
            Kind.FARMING),
    CUPID_ARROW(
            "Cupid's Arrow",
            "minecraft:arrow",
            15,
            160,
            5.5,
            2,
            true,
            "A winged arrow (32 blocks). The monster it strikes loves you for 8 seconds and fights the"
                    + " monsters round it. A boss takes triple damage instead.",
            Kind.ATTACK),
    // The pirates' and the circus' spells (2026-12-23), prizes of the world events and found like any other.
    BROADSIDE(
            "Broadside",
            "minecraft:iron_block",
            85,
            380,
            5.55 /* 5.1 read 0.92 of its target (bench, 2026-12-24) */,
            5,
            true,
            "The guns of a ghost ship run out beside you. All six follow your look (40 blocks) and fire one"
                    + " after another, two rounds each, and then all at once.",
            Kind.ATTACK),
    JOLLY_ROGER(
            "Jolly Roger",
            "minecraft:black_banner",
            60,
            420,
            4.0,
            4,
            true,
            "Drives a pirate flag into the ground (20 blocks) for 10 seconds. Monsters within 9 blocks"
                    + " take 25% more damage from everything. A ghost skull hunts one of them each second, and each"
                    + " that dies there sends out three more.",
            Kind.ATTACK),
    BALLOON_BOUQUET(
            "Balloon Bouquet",
            "minecraft:red_wool",
            45,
            260,
            3.2 /* 3.65 read 1.14 of its target (bench, 2026-12-24) */,
            3,
            true,
            "Ties balloons to up to six monsters where you look (24 blocks). They float up out of the fight,"
                    + " then each balloon bursts and they crash down. A boss is too heavy to lift, but the burst"
                    + " strikes it twice as hard.",
            Kind.ATTACK),
    RING_OF_FIRE(
            "Ring of Fire",
            "minecraft:blaze_powder",
            60,
            300,
            2.03 /* 2.35 read 1.16 of its target (bench, 2026-12-24) */,
            4,
            true,
            "A burning hoop opens beside you and three lions of flame leap through it at the monsters you"
                    + " look at (28 blocks). Each lands in a burst of fire and leaps on, three times in all.",
            Kind.ATTACK),
    JUGGLERS_KNIVES(
            "Juggler's Knives",
            "minecraft:iron_sword",
            20,
            180,
            .87,
            2,
            true,
            "Juggles five knives over your head for 7 seconds. One after another flies at the monster you"
                    + " look at (24 blocks) and comes back to be thrown again, up to four times each.",
            Kind.ATTACK),
    VANISHING_ACT(
            "Vanishing Act",
            "minecraft:red_banner",
            40,
            400,
            0,
            3,
            true,
            "A curtain sweeps round you and a cardboard magician takes your place. Monsters go for him for"
                    + " 5 seconds while they cannot see you, until you strike. Then he bursts into confetti that"
                    + " leaves them reeling. Bosses are not fooled.",
            Kind.DEFENCE);

    /** What a spell is primarily for. Some defensive spells retaliate with damage. */
    public enum Kind {
        ATTACK,
        DEFENCE,
        FARMING,
        MINING,
        UTILITY
    }

    public final String label;
    public final String icon;
    public final int mana;
    public final int cooldownTicks;
    public final double baseDamage;
    /**
     * Power tier, 1 to 5 (owner, 2026-11-18): how strong the spell is in play, not only its damage (Flight is 5
     * because it does what the End's wings do). The tier sets everything about getting the tome: its drop weight,
     * the weakest monster that may drop it (a tier-N monster drops tiers 1 to N only, see
     * {@link TomeItem#roll(net.minecraft.util.RandomSource, int)}), and its shop band.
     */
    public final int tier;
    /** The rarity this spell's tier is shown as: tier 1 Basic up to tier 5 Mythic (owner, 2026-11-22). */
    public LootRoller.Rarity rarity() {
        return LootRoller.Rarity.ofTier(tier);
    }

    /** False for a tome that is only given: it never drops and is never sold (none today; Eclipse dropped since 2026-11-22). */
    public final boolean drops;
    /**
     * Which shop band sells this tome, from its tier: the daily shop offers tomes whose band has opened by the world's
     * age (1, 5, 10, 15, 20).
     */
    public final int shopTier;
    /** Relative weight among tome drops, from its tier; 0 for a tome that never drops. */
    public final int dropWeight;

    /** Held in a nested class: an enum's own static fields are not set yet while its constants are built. */
    private static final class Tiers {
        /** Drop weight of one spell by tier: each tier rarer than the one below. */
        static final int[] DROP = {0, 12, 8, 5, 3, 2};
        /** Shop band by tier: week 1 sells tier 1, week 2 tier 2, week 3 tier 3, week 4 tiers 4 and 5. */
        static final int[] SHOP = {0, 1, 5, 10, 15, 20};
    }

    /**
     * What every tome recipe of a tier pays besides the book and the spell's own theme items (owner, 2026-11-18: a
     * recipe fills all nine slots and its cost follows the tier). Item ids; {@code tools/make_tome_recipes.py} writes
     * the recipes from the same table and the self-test holds them to it.
     */
    public static List<String> recipePrice(int tier) {
        return switch (tier) {
            case 1 -> List.of("lapis_lazuli", "lapis_lazuli");
            case 2 -> List.of("lapis_lazuli", "lapis_lazuli", "lapis_lazuli", "iron_ingot", "iron_ingot");
            case 3 -> List.of("lapis_lazuli", "lapis_lazuli", "gold_ingot", "gold_ingot", "diamond");
            case 4 -> List.of("lapis_block", "gold_ingot", "diamond", "diamond");
            default -> List.of("lapis_block", "netherite_scrap", "diamond", "diamond");
        };
    }

    public final String description;
    public final Kind kind;

    Spell(
            String label,
            String icon,
            int mana,
            int cooldownTicks,
            double baseDamage,
            int tier,
            boolean drops,
            String description,
            Kind kind) {
        this.label = label;
        this.icon = icon;
        this.mana = mana;
        this.cooldownTicks = cooldownTicks;
        this.baseDamage = baseDamage;
        this.tier = tier;
        this.drops = drops;
        this.shopTier = Tiers.SHOP[tier];
        this.dropWeight = drops ? Tiers.DROP[tier] : 0;
        this.description = description;
        this.kind = kind;
    }

    /** Registry path of its tome, e.g. tome_arcane_bolt. */
    public String tomeId() {
        return "tome_" + name().toLowerCase();
    }

    public static Spell byId(int id) {
        Spell[] all = values();
        return id >= 0 && id < all.length ? all[id] : null;
    }
}
