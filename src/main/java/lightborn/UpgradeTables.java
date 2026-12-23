package lightborn;

import static lightborn.SpellUpgrades.Stat.AREA;
import static lightborn.SpellUpgrades.Stat.COOLDOWN;
import static lightborn.SpellUpgrades.Stat.COST;
import static lightborn.SpellUpgrades.Stat.COUNT;
import static lightborn.SpellUpgrades.Stat.DURATION;
import static lightborn.SpellUpgrades.Stat.POWER;
import static lightborn.SpellUpgrades.Stat.REACH;
import static lightborn.SpellUpgrades.Stat.SPECIAL;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import lightborn.SpellUpgrades.Stat;
import lightborn.SpellUpgrades.Upgrade;

/**
 * Every spell's nine upgrades, one method per school so a school's whole tree reads in one place (owner, 2026-12-11:
 * moved out of {@link SpellUpgrades}, which keeps the rules that use them). Spells run in {@link Spell} order.
 *
 * <p>The rules every table keeps:
 * Owner, 2026-11-17: never two of one kind in a tier; every tier III node is a perk, a new thing the spell does
 * (the model is Twin Stars' second meteor), never a bigger number. Owner, 2026-11-23: one aspect per tree, so
 * no stat is raised in both tier I and tier II; where a spell had no other number left, its tier II holds small
 * new things of its own (perks) instead.
 */
final class UpgradeTables {
    private UpgradeTables() {}

    private static final Map<Spell, List<List<Upgrade>>> TABLE = new EnumMap<>(Spell.class);

    /** The tables, built once; throws if any spell has none. */
    static Map<Spell, List<List<Upgrade>>> build() {
        arcane();
        fire();
        phoenix();
        petals();
        singularity();
        skybreaker();
        myths();
        showmen();
        storm();
        frost();
        nature();
        light();
        chaos();
        travel();
        form();
        summon();
        work();
        for (Spell s : Spell.values())
            if (!TABLE.containsKey(s)) throw new IllegalStateException("No upgrades for " + s);
        return TABLE;
    }

    private static Upgrade u(String name, String text, Stat stat, double amount) {
        return new Upgrade(name, text, stat, amount);
    }

    private static Upgrade perk(String name, String text) {
        return new Upgrade(name, text, Stat.PERK, 1);
    }

    private static void spell(Spell spell, Upgrade... nine) {
        int tiers = SpellUpgrades.TIERS, choices = SpellUpgrades.CHOICES;
        if (nine.length != tiers * choices) throw new IllegalStateException(spell + " needs nine upgrades");
        var rows = new ArrayList<List<Upgrade>>();
        for (int t = 0; t < tiers; t++) rows.add(List.of(Arrays.copyOfRange(nine, t * choices, t * choices + choices)));
        TABLE.put(spell, List.copyOf(rows));
    }

    // ---------------------------------------------------------------- Arcane

    private static void arcane() {
        spell(
                Spell.ARCANE_BOLT,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                u("More Pierces", "Passes through two more creatures.", COUNT, 2),
                u("Longer Reach", "Flies 60% farther.", REACH, .60),
                perk("Hexing Bolt", "Struck creatures are weakened for 3 seconds."),
                perk(
                        "Splitting Bolt",
                        "A bolt that strikes splits into two shards that seek the nearest monsters within 8 blocks, each for half the damage."),
                perk("Arcane Echo", "Every sixth cast fires three bolts at once in a tight spread."),
                perk("Mana Leech", "Each creature a bolt strikes gives you 3 mana back, 10 if it dies."));
        spell(
                Spell.GRAVITY_WELL,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                u("Lasts Longer", "Holds 5 seconds instead of 3.", DURATION, 2 / 3.0),
                perk("Crushing Weight", "Struck monsters are slowed hard for a second."),
                perk("Mana Star", "Its blows give you back a tenth of their harm as mana."),
                perk("Supernova", "The collapse is twice as wide and sets everything it throws on fire."),
                perk("Leech Star", "Each bite of the well heals you for a fifth of what it took."),
                perk("Drifting Well", "The well drifts toward the nearest monster while it lives."));
        spell(
                Spell.MIRROR_WARD,
                u("Stronger Throw", "Throws back 20% more.", POWER, .20),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                u("Lasts Longer", "Holds 12 seconds instead of 8.", DURATION, .50),
                perk("Glass Skin", "Resistance I while the ward holds."),
                perk("Mirror Mend", "Raising the ward heals you two hearts."),
                perk("Arrow Mirror", "Arrows and other shots glance off the glass and do nothing."),
                perk(
                        "Shard Burst",
                        "When the ward ends, its glass bursts, hitting monsters within 5 blocks for twice its power."),
                perk("Glass Haste", "You move faster while the ward holds: Speed I."));
        spell(
                Spell.REWIND,
                u("Waits Longer", "Waits 50% longer before pulling you back.", DURATION, .50),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                perk("Safe Return", "Resistance II for 3 seconds after it pulls you back."),
                perk("Swift Return", "Speed II for 4 seconds after it pulls you back."),
                perk(
                        "Shadow Return",
                        "Invisible for 3 seconds after it pulls you back, and the monsters hunting you lose you."),
                perk("Cleansing Return", "Harmful effects and fire are gone when you return."),
                perk("Mana Rewind", "Your mana goes back too, if it was more."),
                perk("Parting Shock", "Where you leave, monsters within 4 blocks are struck and thrown back."));
        spell(
                Spell.TWINCAST,
                u("Waits Longer", "Waits 50% longer for your next spell.", DURATION, .50),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Sooner Echo", "The echo comes twice as soon.", SPECIAL, 1),
                perk("Echo Ward", "Each echo gives you Absorption I for 10 seconds."),
                perk("Echo Sparks", "Each echo strikes the 2 nearest monsters within 8 for 3."),
                u("Two Charges", "Twins your next two spells, not one.", COUNT, 1),
                perk("Triple Cast", "Your spell is cast a third time too."),
                perk("Mana Echo", "Each echo gives you 5 mana."),
                perk("Empowered Echo", "The echoed casts are a quarter stronger."));
        spell(
                Spell.RUNE_SNARE,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                u("Wider Area", "Bursts 40% wider.", AREA, .40),
                u("More Traps", "Up to five traps wait at once instead of three.", COUNT, 2),
                perk("Frost Trap", "The burst freezes monsters for 3 seconds: slowed hard and shaking with cold."),
                perk("Binding Trap", "Monsters it bursts on are held fast for 3 seconds."),
                perk("Searing Trap", "Monsters it bursts on are set alight."),
                perk("Echo Trap", "A trap bursts twice before it is spent."));
        spell(
                Spell.WELLSPRING,
                u("Lasts Longer", "Lasts 25% longer.", DURATION, .25),
                u("Shorter Cooldown", "15% shorter cooldown.", COOLDOWN, -.15),
                perk("Light Feet", "While it lasts you run faster: Speed I."),
                perk("Spell Ward", "Absorption I while it lasts."),
                perk("Mana Surge", "When it ends, your mana is full."),
                perk("Free Fall", "While it lasts you take no fall damage."),
                perk("Swift Hands", "While it lasts, your spells' cooldowns are halved."),
                perk("Fierce Tempest", "While it lasts, your spells strike 25% harder."),
                perk("Soothing Waters", "While it lasts you mend: Regeneration I."));
        spell(
                Spell.TIME_STOP,
                u("Lasts Longer", "Holds 25% longer.", DURATION, .25),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Wider Area", "Reaches 40% farther.", AREA, .40),
                perk("Time Runner", "Speed II while time stands still."),
                u("Shorter Cooldown", "35% shorter cooldown.", COOLDOWN, -.35),
                perk("Timeless Rest", "Regeneration I while time stands still."),
                perk("Stored Blows", "Harm done to a held monster lands again, half as hard, when time runs on."),
                perk("Shattered Hour", "When time runs on, every held monster is struck for 10."),
                perk("Frozen Bosses", "Bosses are held too, for half as long."));
        spell(
                Spell.RUNIC_ORBIT,
                u("More Power", "+20% to each crystal.", POWER, .20),
                u("Less Mana", "Costs 25% less mana.", COST, -.25),
                u("Shorter Cooldown", "20% shorter cooldown.", COOLDOWN, -.20),
                u("One More Crystal", "Seven crystals wheel round you, not six.", COUNT, 1),
                u("Longer Orbit", "The crystals wheel 50% longer.", DURATION, .50),
                perk("Seeking Crystals", "The volley bends toward monsters near its path."),
                perk("Crystal Burst", "Each hurled crystal also strikes monsters within 2 blocks for half."),
                perk("Overflow", "Cast above 80% mana, the volley strikes half as hard again."),
                perk("Siphoning Crystals", "Each hurled crystal that strikes gives you 2 mana back."));
        spell(
                Spell.ASTRAL_SIGIL,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 25% less mana.", COST, -.25),
                u("Shorter Cooldown", "20% shorter cooldown.", COOLDOWN, -.20),
                u("Wider Sigil", "The circles reach 30% farther round.", AREA, 0.3),
                u("Farther Reach", "Opens 30% farther away.", REACH, 0.3),
                perk("Binding Stars", "Monsters in the circle are held fast while it gathers, not only slowed."),
                perk("Starlight Tithe", "Each monster the pillar strikes gives you 1 mana."),
                perk("Collapsing Sigil", "As the circles fold, monsters near them are pulled to the centre."),
                perk("Overflow", "Cast above 80% mana, the pillar strikes half as hard again."));
    }

    // ---------------------------------------------------------------- Fire

    private static void fire() {
        spell(
                Spell.FIREBALL,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                u("Wider Area", "The blast is 40% wider.", AREA, .40),
                u("Lasts Longer", "Targets burn twice as long.", DURATION, 1.0),
                perk("Blinding Smoke", "Monsters in the blast lose track of you."),
                perk("Twin Fireball", "Throws a second fireball beside the first."),
                perk(
                        "Lingering Flames",
                        "The blast leaves the ground burning for 4 seconds, scorching monsters that stand in it."),
                perk(
                        "Living Bomb",
                        "A monster the blast kills bursts in turn, hitting everything within 3 blocks for half the damage."));
        spell(
                Spell.METEOR,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 25% less mana.", COST, -.25),
                u("Shorter Cooldown", "20% shorter cooldown.", COOLDOWN, -.20),
                u("Wider Area", "The impact is 40% wider.", AREA, .40),
                u("Lands Sooner", "Lands after 2 seconds instead of 3.", DURATION, -1 / 3.0),
                perk("Impact Daze", "Struck creatures are rooted for a second."),
                perk("Twin Stars", "A second meteor falls a few blocks away."),
                perk("Molten Crater", "The crater burns for 5 seconds, scorching monsters that stand in it."),
                perk("Gravity Stone", "As the stone comes down, it drags monsters near the circle into it."));
        spell(
                Spell.EMBERWALK,
                u("Lasts Longer", "Lasts 50% longer.", DURATION, .50),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                u("Wider Area", "The crust spreads 60% wider.", AREA, .60),
                perk("Ember Speed", "Speed I while you walk on your embers."),
                perk("Cinder Shield", "Resistance I while it lasts."),
                // The owner's own exception to "tier III is all perks" (2026-11-22: a cooldown cut in Haste's place).
                u("Cool Embers", "50% shorter cooldown.", COOLDOWN, -.50),
                perk("Smouldering Aura", "Monsters within 3 blocks of you catch fire."),
                perk("Lava Heart", "Standing on the crust or in lava restores half a heart every 2 seconds."));
        spell(
                Spell.FLAME_WALL,
                u("More Damage", "+20% damage to monsters in the wall.", POWER, .20),
                u("Less Mana", "Costs 25% less mana.", COST, -.25),
                u("Shorter Cooldown", "20% shorter cooldown.", COOLDOWN, -.20),
                u("Wider Wall", "The wall is 40% wider.", AREA, .40),
                u("Lasts Longer", "The wall lasts 7 seconds.", DURATION, .40),
                perk("Hot Foot", "The wall slows monsters it burns for 2 seconds."),
                perk("Kindled Shots", "Arrows and spell shots kindled by the wall deal 25% more direct damage."),
                perk("Walking Wall", "The wall walks forward, away from you."),
                perk("Cross Wall", "A second wall crosses the first at a right angle."));
        spell(
                Spell.EMBER_FUSILLADE,
                u("Hotter Embers", "+20% damage per ember.", POWER, .20),
                u("Less Mana", "Costs 25% less mana.", COST, -.25),
                u("Shorter Cooldown", "20% shorter cooldown.", COOLDOWN, -.20),
                u("Wider Bursts", "Each ember's blast reaches 35% farther.", AREA, .35),
                u("More Embers", "Gathers two extra embers.", COUNT, 2),
                perk("Quick Ignition", "The volley gathers in 2 seconds."),
                perk("Seeking Volley", "Embers spread among visible monsters near your aim."),
                perk("Cinders", "Hits ignite targets for 3 seconds."),
                perk("Kindling", "The fourth ember to strike the same monster sets off a blast."));
        spell(
                Spell.POOR_MANS_ROSE,
                u("Hotter Bloom", "+20% blast damage.", POWER, .20),
                u("Wider Shockwave", "+25% blast radius.", AREA, .25),
                perk("Second Breath", "Survive with 8 hearts instead of 6."),
                perk("Afterburn", "Monsters hit burn for 5 seconds."),
                perk("Concussive Force", "The shockwave throws monsters 50% harder."),
                perk("Ember Shield", "Your resistance lasts 4 seconds."),
                perk("Ashen Silence", "Monsters hit suffer Weakness II for 6 seconds."),
                perk("White Heat", "The blast keeps full damage everywhere inside its radius."),
                perk("Phoenix Heart", "Regenerate health for 8 seconds after the blast."));
        spell(
                Spell.CINDERSEED,
                u("More Power", "+20% to every burst.", POWER, .20),
                u("Less Mana", "Costs 25% less mana.", COST, -.25),
                u("Shorter Cooldown", "20% shorter cooldown.", COOLDOWN, -.20),
                u("Bigger Bursts", "Bursts reach 30% farther.", AREA, 0.3),
                u("Wider Spread", "Each burst seeds one more monster.", COUNT, 1),
                perk("Short Fuse", "Seeds burst after 2 seconds instead of 3."),
                perk("Spreading Blaze", "The fire spreads five times over instead of three."),
                perk("Lingering Embers", "Bursts set monsters burning for 6 seconds instead of 3."),
                perk("Kindling Soul", "Each burst gives you 2 mana back."));
    }

    // ---------------------------------------------------------------- Storm

    private static void storm() {
        spell(
                Spell.CHAIN_LIGHTNING,
                u("More Damage", "+15% damage.", POWER, .15),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                u("More Jumps", "Jumps to two more creatures.", COUNT, 2),
                perk("Sparking", "Struck creatures catch fire for 2 seconds."),
                perk("Charged Mana", "1 mana back for each creature it strikes."),
                perk(
                        "Overload",
                        "The last creature struck bursts in a thunderclap, hitting all within 3 blocks for 60% of the damage."),
                perk(
                        "Building Charge",
                        "Gives struck creatures a charge. At three charges lightning strikes it and leaps to two others."),
                perk(
                        "Ball Lightning",
                        "A crackling orb stays at the first target for 3 seconds, zapping the nearest monster for a quarter of the damage each half second."));
        spell(
                Spell.WATER_SPLASH,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                u("Wider Wave", "The wave runs 12 blocks in a 100-degree arc.", SPECIAL, 1),
                perk("Soaking Wave", "Struck monsters are slowed for 3 seconds."),
                perk("Ride the Wave", "You surge forward with the wave."),
                perk("Undertow", "The wave drags monsters toward you instead of throwing them back."),
                perk("Healing Spring", "You and your friends within 8 blocks are healed 4 and put out."),
                perk("Freezing Wave", "Monsters the wave strikes are chilled for 3 seconds."));
        spell(
                Spell.BALL_LIGHTNING,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Lasts Longer", "Lasts 50% longer.", DURATION, .50),
                u("Wider Area", "Zaps 40% farther.", AREA, .40),
                u("More Targets", "Zaps five monsters at a time instead of three.", COUNT, 2),
                perk("Mana Spark", "1 mana back for each zap."),
                perk("Homing Orb", "The orb drifts toward the nearest monster."),
                perk("Thunderclap", "When it fades it bursts, striking monsters within 4 blocks for triple."),
                perk(
                        "Charging Arc",
                        "Each zap gives a charge. At three charges lightning strikes it and leaps to two others."));
        spell(
                Spell.CYCLONE,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                u("Lasts Longer", "Blows 50% longer.", DURATION, .50),
                u("Wider Area", "The funnel is 40% wider.", AREA, .40),
                perk("Dust Devil", "Monsters caught in the funnel are weakened, their blows softer."),
                perk("Twin Cyclones", "Two whirlwinds leave you, a little apart."),
                perk("Firestorm", "The whirlwind burns: monsters it catches are set alight."),
                perk("Steering Wind", "The whirlwind follows where you look."));
        spell(
                Spell.TEMPEST,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Wider Area", "Strikes 40% farther out.", AREA, .40),
                u("Lasts Longer", "Rages 50% longer.", DURATION, .50),
                u("More Bolts", "Strikes 2 more monsters each second.", COUNT, 2),
                perk("Storm Ward", "Resistance I while the storm rages."),
                perk("Chain Bolts", "Each bolt leaps on to a monster within 5 blocks of the first, for half."),
                perk("Charged Air", "Each bolt gives you 2 mana back."),
                perk(
                        "Storm Charge",
                        "Each bolt gives a charge. At three charges lightning strikes it and leaps to two others."));
        spell(
                Spell.ORB_OF_STORMS,
                u("More Damage", "+20% damage per shock.", POWER, .20),
                u("Less Mana", "Costs 25% less mana.", COST, -.25),
                u("Shorter Cooldown", "20% shorter cooldown.", COOLDOWN, -.20),
                u("Longer Fences", "Fences stretch 30% farther.", AREA, .30),
                u("Third Rod", "Three rods can stand at once, not two.", COUNT, 1),
                perk("Conduction", "Each shock slows its target for 2 seconds."),
                perk("Forked Storm", "Each fence shock arcs to one more monster within 4 blocks for half."),
                perk("Final Discharge", "A rod ends with a clap that shocks monsters within 3.5 blocks."),
                perk("Storm Surge", "Your other Storm spells make the fences strike all within 3 blocks."));
        spell(
                Spell.SPARK,
                u("Hotter Sparks", "+20% damage per spark.", POWER, .20),
                u("Less Mana", "Costs 25% less mana.", COST, -.25),
                u("Shorter Cooldown", "20% shorter cooldown.", COOLDOWN, -.20),
                u("More Sparks", "Fires another two sparks.", COUNT, 2),
                u("Longer Fuse", "Sparks last 50% longer.", DURATION, .50),
                perk("Static Shock", "Hits apply Slowness II for 1.5 seconds."),
                perk("Fork on Hit", "Each spark arcs to one other nearby monster for half damage."),
                perk("Live Wire", "Sparks move 38% faster after their first ricochet."),
                perk("Ground Surge", "After half a second, each hit bursts for 35% damage within 1.8 blocks."));
        spell(
                Spell.THUNDERPEAL,
                u("More Power", "+20% to the clap.", POWER, .20),
                u("Less Mana", "Costs 25% less mana.", COST, -.25),
                u("Shorter Cooldown", "20% shorter cooldown.", COOLDOWN, -.20),
                u("Wider Clap", "Reaches 35% farther round you.", AREA, 0.35),
                u("Longer Daze", "Dazes 50% longer.", DURATION, 0.5),
                perk("Thunder Ward", "You gain Resistance for 4 seconds."),
                perk(
                        "Static Charge",
                        "Gives struck monsters two charges. At three charges lightning strikes it and leaps to two others."),
                perk("Gathering Thunder", "12% stronger for each monster struck, up to eight."),
                perk("Shock Step", "You gain Speed II for 3 seconds."));
        spell(
                Spell.STORMCLOUD,
                u("More Power", "+20% to every strike.", POWER, .20),
                u("Less Mana", "Costs 25% less mana.", COST, -.25),
                u("Shorter Cooldown", "20% shorter cooldown.", COOLDOWN, -.20),
                u("Longer Storm", "The cloud lasts 50% longer.", DURATION, 0.5),
                u("Farther Call", "Reaches creatures 30% farther away.", REACH, 0.3),
                perk("Soaking Rain", "Each strike slows its target for 1.5 seconds."),
                perk("Wandering Storm", "When its target dies the cloud moves on every time, not once."),
                perk("Fed by Thunder", "Cast another Storm spell and the cloud strikes twice at once."),
                perk("Downpour", "Strikes every 0.75 seconds instead of every second."));
        spell(
                Spell.TIDAL_WAVE,
                u("More Power", "+20% to the wave.", POWER, .20),
                u("Less Mana", "Costs 25% less mana.", COST, -.25),
                u("Shorter Cooldown", "20% shorter cooldown.", COOLDOWN, -.20),
                u("Longer Wave", "The wave rolls 30% farther.", REACH, 0.3),
                u("Wider Wave", "The wave is 30% wider.", AREA, 0.3),
                perk("Riptide", "Swept monsters are slowed hard for 2 seconds when the wave breaks."),
                perk("Crashing Surf", "The wave crashes where it ends for half damage within 3 blocks."),
                perk("Ebb Tide", "The water runs back and drags monsters to where the wave began."),
                perk("Lost at Sea", "Struck monsters lose track of you."));
    }

    // ---------------------------------------------------------------- Frost

    private static void frost() {
        spell(
                Spell.FROST_NOVA,
                // No damage since 2026-11-29 (owner): More Damage became a longer freeze.
                u("Longer Freeze", "What it hits stays frozen 4 seconds instead of 3.", DURATION, 1 / 3.0),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                u("Wider Area", "The ring reaches 35% farther.", AREA, .35),
                perk("Glacial Mana", "1 mana back for each creature it freezes."),
                perk("Nova Dash", "Speed II for 3 seconds after."),
                perk("Ice Prison", "What it hits stays frozen in its block of ice for 5 seconds."),
                perk("Frost Armour", "Each monster it hits gives you 1 heart of ice shielding, up to 5 hearts."),
                perk(
                        "Breaking Point",
                        "Your next hit on a frozen monster bursts the ice. Shards can set off the ice beside it."));
        spell(
                Spell.SENTINEL,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Lasts Longer", "Stands 50% longer.", DURATION, .50),
                u("Wider Area", "Sees 40% farther.", AREA, .40),
                perk("Chilling Rise", "As it rises, monsters within 4 blocks freeze for 3 seconds."),
                u("Shorter Cooldown", "35% shorter cooldown.", COOLDOWN, -.35),
                perk("Twin Crystals", "Two crystals rise, one each side of where you look."),
                perk("Splitting Shards", "Each shard splits on to a second monster near the first, for half."),
                perk(
                        "Shatter",
                        "A chilled monster that dies bursts into shards that strike and chill the monsters within 3"
                                + " blocks."));
        spell(
                Spell.BLIZZARD,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Wider Area", "40% wider.", AREA, .40),
                u("Lasts Longer", "Rages 50% longer.", DURATION, .50),
                perk("Snowblind", "Monsters in the storm as it gathers lose track of you."),
                u("Shorter Cooldown", "35% shorter cooldown.", COOLDOWN, -.35),
                perk("Hailstones", "Each second a hailstone strikes a monster in the storm for triple."),
                perk("Whiteout", "Monsters in the storm lose sight of the players they were after."),
                perk("Eye of the Storm", "The storm rages round you instead, and goes where you go."));
        spell(
                Spell.FROSTWALK,
                u("Lasts Longer", "Lasts 25% longer.", DURATION, .25),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Wider Area", "Freezes 35% wider.", AREA, .35),
                perk("Warm Heart", "Cold never freezes you while it lasts."),
                u("Shorter Cooldown", "40% shorter cooldown.", COOLDOWN, -.40),
                perk("Ice Armour", "Resistance I while you stand on ice."),
                perk("Ice Skates", "You run faster on ice: Speed II."),
                perk("Lasting Ice", "The ice it makes takes three times as long to melt."),
                perk("Chill Steps", "Monsters within 3 blocks of you are slowed."));
        spell(
                Spell.EYE_OF_WINTER,
                u("More Damage", "+20% damage per shard.", POWER, .20),
                u("Less Mana", "Costs 25% less mana.", COST, -.25),
                u("Shorter Cooldown", "20% shorter cooldown.", COOLDOWN, -.20),
                u("Lasts Longer", "The eye lasts 8 seconds.", DURATION, 1d / 3),
                u("Longer Shard Reach", "The shards travel 40% farther.", REACH, .40),
                perk("Deep Chill", "Shards inflict Slowness II."),
                perk("Frozen Wake", "Each volley also slows monsters within 3.5 blocks of the eye."),
                perk("Twin Eyes", "Two eyes fly out, each firing shards at 65% damage."),
                perk("Last Flurry", "The final spiral releases ten shards."));
        spell(
                Spell.FROST_BOMB,
                u("More Damage", "+20% pulse and burst damage.", POWER, .20),
                u("Less Mana", "Costs 25% less mana.", COST, -.25),
                u("Shorter Cooldown", "20% shorter cooldown.", COOLDOWN, -.20),
                u("Wider Area", "Pulses and the burst reach 30% farther.", AREA, .30),
                u("Longer Reach", "Place the crystal 30% farther away.", REACH, .30),
                perk("Deep Frost", "Pulses and the burst inflict Slowness II."),
                perk("Crystal Lock", "The final burst roots monsters for 2 seconds."),
                perk("Shatter Ring", "The final burst throws monsters away from the centre."),
                perk(
                        "Icebreaker",
                        "The pulses freeze monsters through, and the burst breaks them into flying shards."));
        spell(
                Spell.FROSTBOLT,
                u("More Damage", "+20% to the bolt and the burst.", POWER, .20),
                u("Less Mana", "Costs 25% less mana.", COST, -.25),
                u("Shorter Cooldown", "20% shorter cooldown.", COOLDOWN, -.20),
                u("Longer Reach", "The bolt travels 30% farther.", REACH, .30),
                u("Wider Shatter", "The terrain burst reaches 35% farther.", AREA, .35),
                perk("Lingering Chill", "Slowness lasts 4 seconds."),
                perk("Flash Freeze", "The terrain burst freezes enemies for 1.5 seconds."),
                perk("Gathering Rime", "Each monster pierced makes the next direct hit 12% stronger, up to +60%."),
                perk("Glass Cold", "The next hit on what the bolt strikes does 40% more, whoever lands it."));
        spell(
                Spell.WINTERS_BREATH,
                u("More Power", "+20% to the breath.", POWER, .20),
                u("Less Mana", "Costs 25% less mana.", COST, -.25),
                u("Shorter Cooldown", "20% shorter cooldown.", COOLDOWN, -.20),
                u("Longer Breath", "The breath reaches 30% farther.", REACH, 0.3),
                u("Wider Breath", "The cone is 30% wider.", AREA, 0.3),
                perk("Bitter Breath", "Chills for 4 seconds instead of 2, and deeper."),
                perk("Frozen Breath", "Each creature struck has a 25% chance to freeze for 1.5 seconds."),
                perk("Crack the Ice", "Frozen or frostbitten monsters burst: shards strike all within 3 blocks."),
                perk("Ice Lungs", "Each creature struck gives you 1 mana back."));
        spell(
                Spell.RIMEWYRM,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 25% less mana.", COST, -.25),
                u("Shorter Cooldown", "20% shorter cooldown.", COOLDOWN, -.20),
                u("Wider Burst", "The burst reaches 30% farther.", AREA, 0.3),
                u("Farther Reach", "Hunts 30% farther away.", REACH, 0.3),
                perk("Hoarfrost Trail", "Monsters it passes through are slowed hard and chilled twice as long."),
                perk("Frozen Coil", "Its prey is held fast in the coil, and the burst holds every monster 3 s."),
                perk("Twin Wyrms", "A second, smaller wyrm hunts the nearest other monster, half as strong."),
                perk("Glacial Heart", "The burst gives you Resistance I for 5 seconds."));
    }

    /** Nature's eleventh spell (2026-12-12), kept apart like Phoenix Dive's. */
    private static void petals() {
        spell(
                Spell.PETAL_TEMPEST,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 25% less mana.", COST, -.25),
                u("Shorter Cooldown", "20% shorter cooldown.", COOLDOWN, -.20),
                u("Wider Cyclone", "The cyclone and its burst reach 30% farther.", AREA, 0.3),
                u("Farther Reach", "Opens 30% farther away.", REACH, 0.3),
                perk("Thorned Petals", "Monsters inside are held fast, not only slowed."),
                perk("Pull of the Wind", "The cyclone draws monsters toward its heart."),
                perk("Sap Drinker", "Each cut heals you 0.5 health."),
                perk("Second Bloom", "The burst opens a second, smaller cyclone for 1.5 seconds."));
    }

    /** Fire's eleventh spell (2026-12-12): the table sits apart so the Fire list above stays as it was. */
    private static void phoenix() {
        spell(
                Spell.PHOENIX_DIVE,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 25% less mana.", COST, -.25),
                u("Shorter Cooldown", "20% shorter cooldown.", COOLDOWN, -.20),
                u("Wider Burst", "The burst reaches 30% farther.", AREA, 0.3),
                u("Farther Reach", "Dives 30% farther away.", REACH, 0.3),
                perk("Searing Wings", "Monsters its wings sweep past take twice as much."),
                perk("Rebirth Flame", "The burst heals you 4 health."),
                perk("Wildfire", "When a monster it struck dies within 6 seconds, its fire leaps to two others."),
                perk(
                        "Born Again",
                        "If the burst kills, the phoenix rises and dives at the next monster, up to three dives."));
    }

    /** Chaos's Mythic black-star spectacle spell: Singularity. */
    private static void singularity() {
        spell(
                Spell.EVENT_HORIZON,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Wider Pull", "Pull and supernova reach 25% farther.", AREA, .25),
                u("Less Mana", "Costs 25% less mana.", COST, -.25),
                u("Longer Collapse", "Pulls and crushes 30% longer before collapsing.", DURATION, .30),
                u("Farther Aim", "Opens 25% farther away.", REACH, .25),
                u("Shorter Cooldown", "20% shorter cooldown.", COOLDOWN, -.20),
                perk("Event Horizon", "Monsters pulled inside the core take 40% more damage from the supernova."),
                perk("Void Harvest", "Each monster hit by the supernova restores 4 mana and heals 1 health."),
                perk("Blood Star", "Costs 2 hearts. The supernova strikes 60% harder."));
    }

    /** Storm's Mythic sky-forged warhammer spectacle spell: Skybreaker. */
    private static void skybreaker() {
        spell(
                Spell.SKY_ANVIL,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Wider Crater", "Slam and lightning cracks reach 25% farther.", AREA, .25),
                u("Less Mana", "Costs 25% less mana.", COST, -.25),
                u("Longer Storm", "Aftershock sky bolts rain 30% longer.", DURATION, .30),
                u("Farther Aim", "Calls the hammer 25% farther away.", REACH, .25),
                u("Shorter Cooldown", "20% shorter cooldown.", COOLDOWN, -.20),
                perk("Chain Fracture", "Aftershock bolts arc to 2 extra monsters nearby."),
                perk(
                        "Lightning Rod",
                        "The slam gives two charges. At three charges lightning strikes it and leaps to two others."),
                perk("Magnetize", "The embedded hammer pulls monsters within 8 blocks inward toward its shaft."));
    }

    // ---------------------------------------------------------------- The mythology spells (2026-12-22)

    private static void myths() {
        spell(
                Spell.KRAKEN_GRASP,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Wider Pool", "The whirlpool and its arms reach 20% farther.", AREA, .20),
                u("Less Mana", "Costs 25% less mana.", COST, -.25),
                u("Longer Hunt", "The arms hunt 30% longer.", DURATION, .30),
                u("Farther Aim", "Opens 25% farther away.", REACH, .25),
                u("Shorter Cooldown", "20% shorter cooldown.", COOLDOWN, -.20),
                perk("Ink Cloud", "Monsters on the pool are blinded and weakened."),
                perk("Dragged Under", "The last slam drowns any monster below 25% health. Not bosses."),
                perk("Feeding Frenzy", "Each monster the arms kill makes them slam faster."));
        spell(
                Spell.SUN_CHARIOT,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 25% less mana, to call and to ride.", COST, -.25),
                u("Wider Track", "The team, its track and the sunburst reach 25% wider.", AREA, .25),
                u("Faster Horses", "Gallops 20% faster.", REACH, .20),
                u("Shorter Cooldown", "20% shorter cooldown.", COOLDOWN, -.20),
                u("Slow Embers", "The track burns 50% longer.", DURATION, .50),
                perk("Second Lap", "After it explodes, your next chariot within 6 seconds is free, with no wait."),
                perk("Noon Blaze", "The sunburst strikes undead half as hard again, sets monsters alight and weakens."),
                perk("Golden Wake", "Its track heals you 1 health a second, riding or on foot, and gives Speed II."));
        spell(
                Spell.FENRIR_BITE,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 25% less mana.", COST, -.25),
                u("Wider Jaws", "The head is 25% larger, and so is its bite.", AREA, .25),
                u("Farther Aim", "Rises 30% farther away.", REACH, .30),
                u("Shorter Cooldown", "20% shorter cooldown.", COOLDOWN, -.20),
                perk("Dread Howl", "As it rises, monsters within 8 blocks are slowed and weakened for 3 seconds."),
                perk("Broken Chain", "A kill makes your next bite within 6 seconds free, with no wait."),
                perk("Frostbitten Fangs", "Monsters that live through the bite are frozen solid for 2.5 seconds."),
                perk("Pack Hunger", "Two smaller heads bite the two nearest other monsters for half."));
        spell(
                Spell.PANDORA_BOX,
                u("Fuller Box", "Seven things instead of five.", COUNT, 2),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                perk("Magpie", "Everything flies straight to you."),
                u("Shorter Cooldown", "20% shorter cooldown.", COOLDOWN, -.20),
                perk("In Threes", "Things that stack come out three at a time."),
                perk("Nothing Twice", "It gives you nothing you already carry."),
                perk(
                        "Hope Remains",
                        "Hope comes out last: it heals 10 health and gives 4 golden hearts for 20 seconds."),
                perk("Missing Piece", "One of them is something your Chest of Light still lacks."),
                perk("Something Special", "One of them is always Uncommon or better."));
        spell(
                Spell.TROJAN_HORSE,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 25% less mana.", COST, -.25),
                u("Longer Wait", "Draws monsters 40% longer before it bursts.", DURATION, .40),
                u("Finer Gift", "Draws and bursts 30% farther.", AREA, .30),
                u("Shorter Cooldown", "20% shorter cooldown.", COOLDOWN, -.20),
                perk("Splintered Oak", "The burst holds every monster it strikes for 2 seconds."),
                perk("Greek Fire", "The burst sets every monster it strikes alight for 6 seconds."),
                perk("Bigger Army", "Eight soldiers instead of five."),
                perk("Hollow Victory", "Each kill by a soldier gives you 5 mana and heals 1 health."));
        spell(
                Spell.HYDRA_BLOOM,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 25% less mana.", COST, -.25),
                u("Longer Bloom", "Blooms 30% longer.", DURATION, .30),
                u("Longer Necks", "Spits 30% farther.", REACH, .30),
                u("Shorter Cooldown", "20% shorter cooldown.", COOLDOWN, -.20),
                u("Another Head", "Starts with four heads, and can grow seven.", COUNT, 1),
                perk("Venom Sacs", "Its spit poisons for 4 seconds."),
                perk("Two for One", "Each kill grows two heads."),
                perk("Deep Roots", "Monsters within 4 blocks of it are held fast."));
        spell(
                Spell.BIFROST,
                u("Longer Arch", "Reaches 30% farther.", REACH, .30),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                perk("Fleet of Foot", "Speed II until 6 seconds after you land."),
                perk("Dazzling Arrival", "Monsters within 5 blocks of where you land are blinded for 3 seconds."),
                perk("Clean Colours", "Setting out washes every harmful effect off you."),
                perk("Rainbow's End", "Landing heals you 4 health and throws monsters within 5 blocks back."),
                perk("Guarded Crossing", "Resistance II on the way over and for 3 seconds after."),
                perk("Return Crossing", "Your next Bifrost within 8 seconds is free, with no wait."));
        spell(
                Spell.GORGON_AEGIS,
                u("Lasts Longer", "Guards you 40% longer.", DURATION, .40),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                perk("Deep Stone", "Monsters stay stone for 4 seconds."),
                perk("Circling Guard", "The shield circles you and guards you from every side."),
                perk("Cold Stare", "A monster you look at within 10 blocks is slowed hard."),
                perk("Shattered Statues", "When the stone breaks it bursts, striking all within 3 blocks."),
                perk("Serpent Hair", "Her snakes poison monsters within 4 blocks of you."),
                perk("Perfect Polish", "Arrows and other shots at the shield fly back at whoever loosed them."));
        spell(
                Spell.CORNUCOPIA,
                u("Fuller Horn", "Two more foods.", COUNT, 2),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                perk("Packed Lunch", "The food flies straight to you."),
                u("Shorter Cooldown", "30% shorter cooldown.", COOLDOWN, -.30),
                perk("Warm From the Oven", "The food comes out cooked and baked."),
                perk("Feast Day", "You eat your fill as it pours, with Regeneration I for 10 seconds."),
                perk("Clean Plate", "The meal washes every harmful effect off you."),
                perk("Golden Apple", "The first thing out of the horn is a golden apple."),
                perk("Shared Table", "You and every player within 8 blocks eat your fill at once."));
        spell(
                Spell.CUPID_ARROW,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 25% less mana.", COST, -.25),
                u("Longer Love", "The charm lasts 40% longer.", DURATION, .40),
                u("Farther Flight", "Flies 30% farther.", REACH, .30),
                u("Shorter Cooldown", "20% shorter cooldown.", COOLDOWN, -.20),
                perk("Tender Hearted", "The charmed monster mends as it fights: Regeneration II."),
                perk(
                        "Heartbreak",
                        "When the charm ends it hurts: four times the arrow's damage, and double to monsters near it."),
                perk("Double Date", "The arrow also strikes the nearest other monster within 8 blocks."),
                perk("Blind Love", "The charmed monster's blows deal double."));
    }

    /** The pirates' and the circus' spells (2026-12-23). */
    private static void showmen() {
        spell(
                Spell.BROADSIDE,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 25% less mana.", COST, -.25),
                u("Bigger Shot", "Each ball bursts 25% wider.", AREA, .25),
                u("Another Pair", "Eight guns instead of six.", COUNT, 2),
                u("Shorter Cooldown", "20% shorter cooldown.", COOLDOWN, -.20),
                perk("Chain Shot", "What a ball strikes is held fast for 1.2 seconds."),
                perk("Hot Shot", "The balls glow red and set monsters alight for 4 seconds."),
                perk(
                        "Grapeshot",
                        "Each gun that fires also strikes monsters within 5 blocks of you and throws them back."),
                perk("Powder Monkey", "Each kill gives 3 mana and fires the next gun at once."));
        spell(
                Spell.JOLLY_ROGER,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 25% less mana.", COST, -.25),
                u("Longer Shadow", "Curses and hunts 25% farther.", AREA, .25),
                u("Colours Nailed Up", "The flag stands 30% longer.", DURATION, .30),
                u("Shorter Cooldown", "20% shorter cooldown.", COOLDOWN, -.20),
                perk("Black Spot", "Cursed monsters strike much weaker: Weakness II."),
                perk("Dead Man's Curse", "Cursed monsters take 40% more damage instead of 25%."),
                perk("Plunder", "Each monster that dies in its shadow gives you 6 mana and heals 1 health."),
                perk("Under One Flag", "Within its shadow you have Speed II and Resistance I."));
        spell(
                Spell.BALLOON_BOUQUET,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 25% less mana.", COST, -.25),
                u("Wider Bunch", "Catches monsters 30% farther from the spot.", AREA, .30),
                u("Two More", "Lifts eight monsters instead of six.", COUNT, 2),
                u("Shorter Cooldown", "20% shorter cooldown.", COOLDOWN, -.20),
                perk("Confetti", "Each burst blinds and slows other monsters within 4 blocks for 3 seconds."),
                perk("Sky High", "They rise half as high again, and the crash hurts half as much again."),
                perk("Loaded Balloons", "Each burst also strikes other monsters within 4 blocks for half."),
                perk("Party Favours", "Each kill gives you 5 mana."));
        spell(
                Spell.RING_OF_FIRE,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 25% less mana.", COST, -.25),
                u("Longer Leaps", "The lions go for monsters 25% farther away.", REACH, .25),
                u("Another Lion", "Four lions instead of three.", COUNT, 1),
                u("Shorter Cooldown", "20% shorter cooldown.", COOLDOWN, -.20),
                u("Heavier Paws", "Each landing bursts 25% wider.", AREA, .25),
                perk("King's Roar", "Each lion roars at its first landing: monsters there are slowed and weakened."),
                perk("Encore", "A lion whose last leap kills leaps again, up to three times."),
                perk("Burning Mane", "Monsters a lion leaps past catch fire and take 40% of its damage."));
        spell(
                Spell.JUGGLERS_KNIVES,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 25% less mana.", COST, -.25),
                u("Longer Act", "Juggles 30% longer.", DURATION, .30),
                u("Sixth Knife", "Six knives instead of five.", COUNT, 1),
                u("Shorter Cooldown", "20% shorter cooldown.", COOLDOWN, -.20),
                perk("Between the Eyes", "Half as much damage again to monsters above 80% health."),
                perk("Quick Hands", "Throws half as fast again."),
                perk("Showstopper", "When the act ends, every knife still in the round flies at once for double."),
                perk("Trick Throw", "Every fourth hit deals double."));
        spell(
                Spell.VANISHING_ACT,
                u("Longer Act", "Hides you and draws them 40% longer.", DURATION, .40),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                perk("Swift Exit", "Speed III while you are hidden."),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                perk("Escape Artist", "Washes every harmful effect and fire off you."),
                perk("Rabbit from the Hat", "Heals you 6 health."),
                perk("Sleight of Hand", "Your first blow out of hiding deals double."),
                perk("Pie in the Face", "The burst also blinds, and leaves them reeling twice as long."),
                perk("Two of You", "A second magician stands 6 blocks ahead."));
    }

    // ---------------------------------------------------------------- Nature

    private static void nature() {
        spell(
                Spell.STONESKIN,
                u("Stronger Shield", "The shield is 25% stronger.", POWER, .25),
                u("Lasts Longer", "Lasts 40% longer.", DURATION, .40),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                perk("Mossy Skin", "Regeneration I while it holds."),
                perk("Stone Fists", "Strength I while it holds."),
                u("Shorter Cooldown", "50% shorter cooldown.", COOLDOWN, -.50),
                perk("Rooted", "Nothing can knock you back while the stone holds."),
                perk("Living Rock", "You mend while the stone holds: Regeneration I."),
                perk(
                        "Shatterburst",
                        "When the shield breaks, its stone bursts outward, hitting monsters within 4 blocks for the shield's strength."));
        spell(
                Spell.EARTHSHATTER,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                u("Longer Fissure", "The fissure runs 20 blocks instead of 14, half as wide again.", SPECIAL, 1),
                perk("Shrapnel", "Struck monsters bleed for 3 seconds."),
                perk("Stone Skin", "Striking a monster gives you Resistance I for 5 seconds."),
                perk("Aftershock", "Every monster on the line is struck again a second later for half the damage."),
                perk("Quicksand", "Monsters on the line are held fast for 3 seconds."),
                perk(
                        "Boulder Toss",
                        "A boulder flies to the far end of the line and bursts, hitting all within 3 blocks."));
        spell(
                Spell.STONE_WALL,
                u("Lasts Longer", "Stands 50% longer.", DURATION, .50),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                u("Wider Area", "Eleven blocks wide instead of eight.", AREA, .40),
                u("Longer Reach", "Rises up to 18 blocks away instead of 12.", REACH, .50),
                perk("Wall Ward", "Resistance I for 5 seconds as it rises."),
                perk("Thorn Wall", "Monsters touching the wall take damage twice a second."),
                perk("Rising Wall", "Creatures where it rises are thrown up and back, and monsters struck."),
                perk("Ring Fort", "The wall rises as a ring round you instead."));
        spell(
                Spell.THORNFIELD,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Wider Area", "The brambles spread 25% wider.", AREA, .25),
                u("Lasts Longer", "Grows 25 seconds instead of 20.", DURATION, .25),
                perk("Healing Roots", "Standing in your thicket, you heal 1 each second."),
                u("Shorter Cooldown", "35% shorter cooldown.", COOLDOWN, -.35),
                perk("Strangling Roots", "Monsters in it cannot move at all."),
                perk("Venom Thorns", "Monsters it cuts are poisoned."),
                perk("Last Bloom", "When it fades it bursts, striking every monster still in it for triple."));
        spell(
                Spell.CRYSTAL_SHELL,
                u("Lasts Longer", "Holds 50% longer.", DURATION, .50),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                u("Wider Area", "The shatter throws and freezes monsters within 12 blocks instead of 8.", AREA, .50),
                perk("Healing Crystal", "Inside, you heal twice as fast."),
                perk("Hidden Shell", "Monsters lose you while you are inside."),
                perk(
                        "Blinding Shatter",
                        "Monsters the shatter throws are blinded and slowed for 5 seconds, and lose sight of you."),
                perk("Shard Burst", "The shatter strikes each monster it throws for 8."),
                perk("Mana Crystal", "You regain 5 mana a second inside."));
        spell(
                Spell.RENEWAL,
                u("Lasts Longer", "Its effects last 50% longer.", DURATION, .50),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "15% shorter cooldown.", COOLDOWN, -.15),
                perk("Hearty Meal", "It fills 6 hunger as well."),
                perk("Cleansing Apple", "It lifts every harmful effect too."),
                perk("Golden Stride", "Speed I for 30 seconds."),
                perk(
                        "Enchanted Golden Apple",
                        "You gain an enchanted golden apple's effects instead: Regeneration II 20 s, Absorption IV 2"
                                + " min, Resistance and Fire Resistance 5 min."),
                perk("Shared Apple", "Players within 8 blocks gain the same."),
                perk("Golden Feast", "It fills your hunger and saturation too."));
        spell(
                Spell.PURIFY,
                u("Lasts Longer", "New harmful effects are kept off 50% longer.", DURATION, .50),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                perk("Fireproof Ward", "Fire Resistance for as long as the ward holds."),
                perk("Ward Burst", "Monsters within 3 blocks are thrown back."),
                perk("Mana Back", "3 mana back for each harmful effect lifted."),
                perk("Shared Purify", "Players within 8 blocks are purified too."),
                perk("Mending Purity", "You heal a heart for each effect it lifts."),
                perk("Spark of Life", "You mend for 5 seconds after: Regeneration I."));
        spell(
                Spell.BOULDER,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Wider Area", "Smashes 40% wider.", AREA, .40),
                u("Shorter Cooldown", "35% shorter cooldown.", COOLDOWN, -.35),
                perk("Quake", "Monsters round where it lands are slowed hard for 3 seconds."),
                perk("Long Throw", "It flies half again as far."),
                perk("Rolling Boulder", "After it lands it rolls on and smashes once more."),
                perk("Gathering Speed", "The farther it flies the harder it hits, up to twice as hard."),
                perk(
                        "Shatterstone",
                        "It breaks into stones that strike the 3 monsters nearest, within 5 blocks, for half."));
        spell(
                Spell.LIFEBLOOM,
                u("Wider Area", "Heals 30% farther out.", AREA, .30),
                u("Lasts Longer", "Blooms 25% longer.", DURATION, .25),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                perk("Regrowth", "Each pulse also gives Regeneration I for 3 seconds."),
                perk("Mana Bloom", "Each pulse gives you 3 mana while you stand in the ring."),
                u("Shorter Cooldown", "35% shorter cooldown.", COOLDOWN, -.35),
                perk("Thornbloom", "Monsters within its reach are struck for 2 every 2 seconds."),
                perk("Deep Roots", "It heals 4 at a time."),
                perk("Seedfall", "When it fades, everyone near it gets Absorption I for 30 seconds."));
        spell(
                Spell.SINKHOLE,
                u("More Power", "+20% to the sinkhole.", POWER, .20),
                u("Less Mana", "Costs 25% less mana.", COST, -.25),
                u("Shorter Cooldown", "20% shorter cooldown.", COOLDOWN, -.20),
                u("Wider Sinkhole", "The ground gives way 30% wider.", AREA, 0.3),
                u("Longer Hold", "Holds monsters 50% longer before it closes.", DURATION, 0.5),
                perk("Grasping Earth", "The crush holds survivors 2 more seconds."),
                perk("Hungry Earth", "Monsters within 3 blocks of the rim are dragged in."),
                perk("Blossoming Grave", "Each monster crushed to death leaves a flower that heals 2 hearts."),
                perk("Swallowed Whole", "Monsters left under a quarter of their health are swallowed for good."));
        spell(
                Spell.WORLDROOT,
                u("More Power", "+20% to the root.", POWER, .20),
                u("Less Mana", "Costs 25% less mana.", COST, -.25),
                u("Shorter Cooldown", "20% shorter cooldown.", COOLDOWN, -.20),
                u("Wider Burst", "Lifts monsters 30% farther from the root.", AREA, 0.3),
                u("Farther Reach", "Reaches 30% farther.", REACH, 0.3),
                perk("Rootbind", "The slammed are held for 3 seconds."),
                perk("Thornspray", "The slam throws thorns at monsters within 8 blocks for a quarter."),
                perk("Taproot", "The slam heals you 1 for each monster slammed."),
                perk(
                        "Sleeping Root",
                        "The root stays under the ground and bursts once more under the next monster to walk there."));
    }

    // ---------------------------------------------------------------- Light

    private static void light() {
        spell(
                Spell.MENDING_LIGHT,
                u("More Healing", "Heals 25% more.", POWER, .25),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                u("Cures Effects", "Also cures every harmful effect.", SPECIAL, 1),
                perk("Light Ward", "You get Absorption I for 10 seconds."),
                u("Wider Area", "Reaches 12 blocks instead of 8.", AREA, .50),
                perk(
                        "Beacon of Hope",
                        "A pillar of light stays for 8 seconds, mending you and your friends within 8 blocks half a heart per second."),
                perk("Smite", "Monsters in the light take damage equal to half the heal."),
                perk("Restoring Light", "You also regain 25 mana and 3 food."));
        spell(
                Spell.SUNBEAM,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Longer Reach", "Reaches 36 blocks instead of 24.", REACH, .50),
                perk("Blinding Beam", "Struck monsters lose track of you."),
                u("Wider Area", "The beam is 75% wider.", AREA, .75),
                perk("Solar Mana", "1 mana back for each monster struck."),
                perk(
                        "Prism",
                        "The beam splits at the first creature it strikes into two side beams, each half as strong."),
                perk("Kindling Light", "Creatures the beam strikes catch fire for 3 seconds."),
                perk("Sun's Gift", "Each pulse that strikes heals you a quarter of a heart."));
        spell(
                Spell.WISPS,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                u("More Wisps", "Seven wisps instead of five.", COUNT, 2),
                u("Lasts Longer", "Wisps last 50% longer.", DURATION, .5),
                perk("Glowing Wisps", "Struck monsters glow for 5 seconds."),
                perk("Bursting Wisps", "A wisp bursts where it strikes, hitting everything within 2 blocks for half."),
                perk("Leeching Motes", "Each wisp that strikes gives you 2 mana."),
                perk("Splitting Light", "A wisp that kills splits into two new wisps."));
        spell(
                Spell.HALO_DISC,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Longer Reach", "Flies 40% farther.", REACH, .40),
                u("Shorter Cooldown", "35% shorter cooldown.", COOLDOWN, -.35),
                u("Wider Area", "The blade is half as wide again.", AREA, .50),
                perk("Dazzling Halo", "Struck monsters are slowed hard for 2 seconds."),
                perk("Twin Halos", "Throws two blades, a little apart."),
                perk(
                        "Ricochet",
                        "At the end of its flight the blade darts to the nearest monster within 8 blocks first."),
                perk("Bleeding Edge", "What it cuts bleeds a fifth of the hit each second for 4 seconds."));
        spell(
                Spell.STARFALL,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                u("Wider Area", "The stars fall over a place 40% wider.", AREA, .40),
                u("Lasts Longer", "Stars fall half as long again, and half as many more.", DURATION, .50),
                perk("Stardazed", "Struck monsters lose track of you."),
                perk("Shooting Star", "When the shower ends, a great star falls at its heart for triple damage."),
                perk(
                        "Stardust",
                        "Each monster a star strikes heals you half a heart, or gives half a golden heart at full health."),
                perk("Guiding Stars", "Each star falls on a monster in the area, if there is one."));
        spell(
                Spell.SANCTUARY,
                u("Lasts Longer", "Holds 50% longer.", DURATION, .50),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                u("Wider Area", "The ward is 40% wider.", AREA, .40),
                perk("Cleansing Ward", "Every second it lifts one harmful effect from each player inside."),
                perk("Swift Ward", "Players inside move with Speed I."),
                perk("Healing Ground", "You and your friends inside regenerate."),
                perk("Smiting Edge", "A monster the ward thrusts out is struck once."),
                perk("Mana Spring", "Inside it your mana comes back twice as fast."));
        spell(
                Spell.LIGHT_BRIDGE,
                u("Longer Reach", "Runs 50% farther.", REACH, .50),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Lasts Longer", "Stands 50% longer.", DURATION, .50),
                u("Wider Bridge", "Three blocks wide instead of one.", SPECIAL, 1),
                perk("Warm Path", "Regeneration I for 10 seconds."),
                u("Shorter Cooldown", "50% shorter cooldown.", COOLDOWN, -.50),
                perk("Swift Bridge", "You run fast on your bridge: Speed II."),
                perk("Guard Rails", "Low rails of light run along both edges."),
                perk("Featherfall", "Fall from near your bridge and you drift down slowly."));
        spell(
                Spell.SPIRIT_STEED,
                u("Lasts Longer", "Stays 50% longer.", DURATION, .50),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                perk("Swift Steed", "The steed runs with Speed II."),
                u("Higher Leap", "It leaps far higher.", SPECIAL, 1),
                perk("Healing Ride", "While you ride, you heal a heart every 3 seconds."),
                perk("Trample", "Galloping into monsters strikes them and throws them aside."),
                perk("Ice Hooves", "Water freezes under its hooves, so it runs across lakes."),
                perk("Steadfast", "You take 30% less damage while riding it."));
        spell(
                Spell.LIGHTBRAND,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Lasts Longer", "Burns 50% longer.", DURATION, .50),
                perk("Searing Brand", "Branded blows set monsters alight for 3 seconds."),
                perk("Brand Guard", "Resistance I while the brand burns."),
                u("Shorter Cooldown", "40% shorter cooldown.", COOLDOWN, -.40),
                perk("Cleave", "Each blow also strikes the monsters within 2.5 blocks of what you hit."),
                perk("Radiant Thirst", "Each blow heals you half a heart."),
                perk("Mana Edge", "Each blow gives you 2 mana."));
        spell(
                Spell.BLADE_RING,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Lasts Longer", "Circles 50% longer.", DURATION, .50),
                u("Wider Area", "The ring is 40% wider.", AREA, .40),
                u("More Blades", "Five blades instead of three, so they cut more often.", COUNT, 2),
                perk("Bleeding Blades", "The blades make monsters bleed for 3 seconds."),
                perk("Parry", "The blades knock monsters' shots out of the air."),
                perk("Bladestorm", "When it ends, the blades fly at the nearest monsters, each striking for double."),
                perk("Whirling Guard", "What the blades cut is thrown back."));
        spell(
                Spell.DAWNBREAK,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                u("Wider Area", "Reaches 40% farther.", AREA, .40),
                perk("Sun Ward", "You get Absorption II for 10 seconds."),
                perk("Purging Light", "The dawn lifts every harmful effect and fire from you."),
                perk(
                        "Blinding Dawn",
                        "Monsters that live through it are blinded and slowed for 5 seconds, and lose sight of you."),
                perk("Morning Warmth", "You and the players in reach are healed 3 hearts."),
                perk(
                        "Lingering Sun",
                        "A small sun hangs over the place for 6 seconds, striking and burning monsters within 8 blocks each second."));
        spell(
                Spell.BANISH,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Longer Reach", "Reaches 50% farther.", REACH, .50),
                u("Shorter Cooldown", "35% shorter cooldown.", COOLDOWN, -.35),
                perk("Stunning Light", "The smitten monster is rooted for 2 seconds."),
                perk("Holy Ground", "Monsters within 3 blocks of the pillar are thrown back."),
                perk("Execution", "Strikes twice as hard at a monster below half its health."),
                perk("Soul Price", "If the blow kills, you get 20 mana back."),
                perk("Searing Light", "A monster that lives through it burns for 6 seconds and glows for 10."));
        spell(
                Spell.GUANYIN,
                u("Heavier Palms", "+20% damage per palm.", POWER, .20),
                perk("Steady Prayer", "Channel upkeep falls from 5 to 4 mana per second."),
                u("Wider Impact", "+25% palm impact radius.", AREA, .25),
                perk("Quickening Hands", "Reach full strike speed in 9 seconds after the first palm."),
                u("Farther Reach", "Aim 25% farther.", REACH, .25),
                perk("Centered Breath", "Each palm costs 1.5 mana."),
                perk("Hundred Hands", "At full speed, the guardian strikes up to 20 times a second."),
                perk("Weight of Heaven", "Palm hits inflict Slowness II for 3 seconds."),
                perk("Luminous Mercy", "Palm hits restore half a heart, up to twice per second."));
    }

    // ---------------------------------------------------------------- Chaos

    private static void chaos() {
        spell(
                Spell.SIPHON,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                u("More Threads", "Five threads latch on instead of three.", COUNT, 2),
                perk("Wither Threads", "Struck monsters wither for 3 seconds."),
                perk("Sapping Threads", "Struck monsters are weakened for 3 seconds."),
                perk("Blood Shield", "Life drained past your full health becomes a shield of up to 4 hearts."),
                perk("Mana Drain", "Each pulse also gives you 2 mana."),
                perk("Death Grip", "A creature that dies on a thread makes the tome ready again at once."));
        spell(
                Spell.CONTAGION,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                u("Longer Reach", "The plague leaps 8 blocks instead of 5.", REACH, .60),
                perk("Feverish", "Infected monsters are slowed for 3 seconds."),
                perk("Plague Glow", "Infected monsters glow for 5 seconds."),
                perk("Plague Bearer", "Sick creatures take 30% more from all your spells."),
                perk(
                        "Pestilence Cloud",
                        "A sick monster that dies leaves a cloud for 5 seconds that sickens monsters inside it."),
                perk("Blood Feast", "Your hits on sick monsters heal you for a tenth of their harm."));
        spell(
                Spell.ECLIPSE,
                u("Lasts Longer", "Concealment lasts 25% longer.", DURATION, .25),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "15% shorter cooldown.", COOLDOWN, -.15),
                perk("Shadow Strength", "Strength I for 20 seconds."),
                perk("Shadow Cloak", "Resistance I for 20 seconds."),
                perk("Shadow Mana", "15 mana back."),
                perk("Shadow Strike", "The spell that strikes from concealment, and so ends it, does double damage."),
                perk("Night Runner", "You run fast while concealed: Speed II."),
                perk("Dark Mend", "You mend while concealed: Regeneration I."));
        spell(
                Spell.CAGE,
                u("Lasts Longer", "The cage holds 25% longer.", DURATION, .25),
                u("Longer Reach", "Reaches 50% farther.", REACH, .50),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                perk("Jailer's Haste", "Speed I for 5 seconds."),
                u("Shorter Cooldown", "35% shorter cooldown.", COOLDOWN, -.35),
                u("Second Cage", "Also cages the nearest other monster within 6 blocks of the first.", COUNT, 1),
                perk("Long Shadow", "When the cage opens, the freed monster deals 30% less damage for 10 seconds."),
                perk(
                        "Shatter",
                        "When the cage opens it bursts: 8 damage to the monster, and monsters near it thrown"
                                + " back."),
                perk("Holding Cell", "Monsters within 4 blocks of the cage are slowed: Slowness II."));
        spell(
                Spell.TAUNT,
                u("Lasts Longer", "The totem stands 30% longer.", DURATION, .30),
                u("Wider Area", "Taunts monsters 50% farther away.", AREA, .50),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Tougher Totem", "The totem has half as much health again as you.", SPECIAL, .50),
                u("Shorter Cooldown", "35% shorter cooldown.", COOLDOWN, -.35),
                perk("Safe Distance", "Speed I for 10 seconds, to get clear of the totem."),
                perk("Thorned Light", "A monster that strikes the totem takes 2 damage back."),
                perk("Parting Gift", "When the totem ends or falls, it heals you 2 hearts."),
                perk("Rallying Chime", "While you stand near your totem you regenerate."));
        spell(
                Spell.SOUL_LINK,
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Lasts Longer", "The chains hold 50% longer.", DURATION, .50),
                u("Farther Reach", "Reaches a monster 50% farther away.", REACH, .50),
                u("Wider Area", "Gathers from 40% farther.", AREA, .40),
                u("More Chains", "Chains 2 more monsters.", COUNT, 2),
                u("Shorter Cooldown", "35% shorter cooldown.", COOLDOWN, -.35),
                perk("Short Leash", "The chains drag twice as hard."),
                perk("Anchor", "The monster at the centre is held all but still."),
                perk("Shared Pain", "30% of the harm one chained monster takes strikes the others too."));
        spell(
                Spell.ENFEEBLE,
                u("Lasts Longer", "Lasts 25% longer.", DURATION, .25),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Longer Reach", "Reaches 50% farther.", REACH, .50),
                perk("Brittle", "The chicken takes 15% more harm."),
                u("Shorter Cooldown", "40% shorter cooldown.", COOLDOWN, -.40),
                perk("Groggy", "When it turns back, it can hardly move for 4 seconds."),
                perk("Whole Flock", "Up to two monsters within 4 blocks of it turn into chickens too."),
                perk("Sitting Duck", "Your first hit on the chicken deals double."),
                perk("Rotten Egg", "As it turns back it leaves an egg that bursts for 4 within 3 blocks."));
        spell(
                Spell.FRIGHT,
                u("Wider Face", "The ghost face is 35% wider.", AREA, .35),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Lasts Longer", "Monsters flee 50% longer.", DURATION, .50),
                perk("Marked Prey", "Frightened monsters glow while they run."),
                u("Shorter Cooldown", "40% shorter cooldown.", COOLDOWN, -.40),
                perk("Fleet Foot", "Speed I for 5 seconds."),
                perk("Cowering", "While afraid, they deal half their harm."),
                perk("Scattering Blow", "Each is struck for 3 and thrown back as it flees."),
                perk("Panic", "A frightened monster frightens every one it runs into."));
        // Doom (owner, 2026-11-23): every node is a curse the doomed creature always suffers, on top of one drawn at
        // random from the rest (ChaosSpells.Curse holds the same names).
        spell(
                Spell.DOOM,
                perk("Slowness", "It always suffers Slowness II."),
                perk("Weakness", "It always deals 30% less harm."),
                perk("Glowing", "It always glows, seen through walls."),
                perk("Poison", "It always suffers Poison (Wither for the undead)."),
                perk("Burning", "It always burns."),
                perk("Frostbite", "It always freezes: slowed hard and shaking with cold."),
                perk("Bleeding", "It always bleeds, 1 harm a second."),
                perk("Rooted", "It always stands rooted, unable to walk."),
                perk("Terror", "It always runs from you in terror."));
        spell(
                Spell.BONESTORM,
                u("More Damage", "+20% damage per spike.", POWER, .20),
                u("Less Mana", "Costs 25% less mana.", COST, -.25),
                u("Shorter Cooldown", "20% shorter cooldown.", COOLDOWN, -.20),
                u("Longer Reach", "Spikes fly 25% farther.", REACH, .25),
                u("More Spikes", "Every volley fires one additional spike.", COUNT, 1),
                perk("Bone Dust", "Each spike slows its target for 2 seconds."),
                perk("Marrow Lance", "Each spike can pierce one creature."),
                perk("Bone Shrapnel", "A hit throws fragments at up to two other nearby monsters for 25% damage."),
                perk("Marrow Leech", "Each direct hit restores half a heart."));
    }

    // ---------------------------------------------------------------- Travel

    private static void travel() {
        spell(
                Spell.BLINK,
                u("Longer Reach", "Reaches 25% farther.", REACH, .25),
                u("Less Mana", "Costs 40% less mana.", COST, -.40),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                perk("Blink Ward", "Resistance II for 2 seconds after you blink."),
                perk("Safe Landing", "No fall harm from where you blink to."),
                perk("Blink Mend", "Each blink heals you a heart."),
                perk("Phase Burst", "You arrive in a burst that throws back and slows monsters within 4 blocks."),
                perk("Echo Step", "Blink again within 4 seconds for 40 mana, without waiting for the cooldown."),
                perk("Shadow Step", "You arrive unseen and quick: Invisibility and Speed II for 3 seconds."));
        spell(
                Spell.HOMEWARD,
                u("Quicker Channel", "The channel is 25% shorter.", DURATION, -.25),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                perk("Steady Channel", "Resistance II while you channel."),
                perk("Calm Channel", "Monsters hunting you lose you as you begin."),
                perk("Warm Welcome", "Regeneration I through the channel and 10 seconds after."),
                perk(
                        "Return Trip",
                        "Within 5 minutes of arriving, cast again, free and without waiting, to go back where you left."),
                perk("Safe Harbour", "You arrive with Regeneration II and Resistance II for 10 seconds."),
                perk("Fellowship", "Players within 4 blocks and your spirit wolves travel with you."));
        spell(
                Spell.UPDRAFT,
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                u("Lasts Longer", "Slow Falling lasts 50% longer.", DURATION, .50),
                u("Higher Throw", "Throws you half as high again, with 30 seconds of Slow Falling.", SPECIAL, 1),
                perk("Cloud Step", "Jump Boost II for 10 seconds."),
                perk("Gust", "Monsters within 3 blocks are blown away as you rise."),
                perk(
                        "Thunder Landing",
                        "When you land, the ground slams out, hitting and tossing monsters within 4 blocks."),
                perk("Tailwind", "The wind throws you far forward as well as up."),
                perk(
                        "Lift Friends",
                        "Players and your pets within 4 blocks are thrown up with you, with Slow Falling."));
        spell(
                Spell.FLIGHT,
                u("Less Mana", "Costs 30% less mana each second.", COST, -.30),
                u("Faster Flight", "Flies 25% faster.", REACH, .25),
                u("Shorter Cooldown", "50% shorter cooldown.", COOLDOWN, -.50),
                perk("Sky Ward", "Resistance I for 10 seconds as you take off."),
                perk("Lift Off", "You spring up as you take off."),
                u("Free Hovering", "Hanging still in the air costs no mana.", SPECIAL, 1),
                perk("Ram", "Flying fast into a monster strikes it for 6 and throws it aside."),
                perk("Wind Shield", "While you ride you take 30% less damage."),
                perk("Soft Landing", "Getting off (or running dry) gives Slow Falling for 20 seconds, not 6."));
        spell(
                Spell.TETHER,
                u("Longer Reach", "Reaches 50% farther.", REACH, .50),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                perk("Soft Landing", "You take no fall damage after a pull."),
                u("Faster Pull", "Pulls nearly twice as fast.", SPECIAL, 1),
                perk("Running Start", "Speed I for 4 seconds after the line lands you."),
                perk("Lasso", "Aim at a creature and it is pulled to you instead. It does nothing to bosses."),
                perk("Slingshot", "Pulled to a block, you are flung on past it and up, instead of stopping."),
                perk("Double Line", "After each tether you may cast one more within 3 seconds, free."));
        spell(
                Spell.TRANSPOSE,
                u("Longer Reach", "Reaches 50% farther.", REACH, .50),
                perk("Soft Landing", "Slow Falling for 3 seconds after the swap."),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                perk("Swap Ward", "Resistance II for 2 seconds after the swap."),
                perk("Swift Swap", "Speed II for 3 seconds after the swap."),
                perk("Mending Swap", "The swap heals you a heart."),
                perk("Dazing Swap", "A monster you trade places with is dazed for 3 seconds and loses sight of you."),
                perk("Shocking Swap", "A monster you trade places with is struck for 6."),
                perk("Return Swap", "You can trade places once more within 4 seconds, free."));
        spell(
                Spell.MOONGATE,
                u("Longer Reach", "The far gate opens 50% farther away.", REACH, .50),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                u("Lasts Longer", "The gates stay 2 minutes instead of 1.", DURATION, 1.0),
                perk("Warm Gate", "Passing through heals you 2 hearts."),
                perk("Safe Passage", "Resistance I for 5 seconds after you pass through."),
                perk("Homegate", "The far gate opens beside your Chest of Light instead, wherever you are."),
                perk("Swift Passage", "Passing through gives Speed II for 10 seconds."),
                perk("Banishing Gate", "A monster that steps into a gate is struck for 8 and thrown out."));
        spell(
                Spell.COMET_DASH,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Longer Reach", "Dashes 30% farther.", REACH, .30),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "35% shorter cooldown.", COOLDOWN, -.35),
                perk("Dazing Strike", "Struck monsters are slowed hard for 2 seconds."),
                perk("Momentum", "Speed II for 3 seconds after the dash."),
                perk("Blazing Trail", "Monsters you strike burn for 4 seconds."),
                perk("Second Wind", "Within 3 seconds of a dash, a second one is free."),
                perk(
                        "Shockwave",
                        "Where you stop, monsters within 3 blocks are struck for half the damage and thrown."));
    }

    // ---------------------------------------------------------------- Form

    private static void form() {
        spell(
                Spell.ASCENSION,
                u("Lasts Longer", "Lasts 25% longer.", DURATION, .25),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "15% shorter cooldown.", COOLDOWN, -.15),
                perk("Thick Skin", "Resistance II instead of I."),
                perk("Fire Hide", "Fire Resistance while you are a giant."),
                perk("Giant Heart", "Absorption II while you are a giant."),
                perk("Titan's Stride", "You run faster and leap higher: Speed II and Jump Boost II."),
                perk("Radiant Form", "You mend while you are a giant: Regeneration I."),
                perk("Trample", "Monsters at your feet are struck for 4 and thrown aside, twice a second."));
        spell(
                Spell.WOLF_FORM,
                u("More Damage", "+20% pounce damage.", POWER, .20),
                u("Lasts Longer", "Lasts 25% longer.", DURATION, .25),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Longer Reach", "Pounces 50% farther.", REACH, .50),
                perk("Healing Bite", "Each pounce that lands heals you a heart."),
                u("Shorter Cooldown", "35% shorter cooldown.", COOLDOWN, -.35),
                perk("Feral Bite", "Your bites and pounces make monsters bleed, 1 a second for 5 seconds."),
                perk("Rending Pounce", "A pounce strikes every monster within 2.5 blocks of where it lands."),
                perk("Moon Wolf", "You see in the dark and bite harder still: Night Vision and Strength I."));
        spell(
                Spell.BEAR_FORM,
                u("More Damage", "+20% roar damage.", POWER, .20),
                u("Lasts Longer", "Lasts 25% longer.", DURATION, .25),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Wider Area", "The roar reaches 40% farther.", AREA, .40),
                perk("Bear's Heart", "Each roar heals you a heart."),
                u("Shorter Cooldown", "35% shorter cooldown.", COOLDOWN, -.35),
                perk("Thick Hide", "Resistance II, not I."),
                perk("Mother Bear", "Players within 8 blocks take less harm too: Resistance I."),
                perk("Thunderous Roar", "Monsters the roar strikes are slowed hard for 3 seconds."));
        spell(
                Spell.SPIDER_FORM,
                u("Lasts Longer", "Lasts 25% longer.", DURATION, .25),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Longer Reach", "Webs reach 50% farther.", REACH, .50),
                perk("Sticky Bite", "Your bites slow monsters for 2 seconds."),
                u("Shorter Cooldown", "35% shorter cooldown.", COOLDOWN, -.35),
                perk("Spider Leap", "Jump Boost II while you are a spider."),
                perk("Venom", "Your bites and webs poison harder and longer: Poison II for 6 seconds."),
                perk("Web Nest", "A web catches every monster within 3 blocks of the one you aim at."),
                perk("Skitter", "You run faster: Speed II."));
        spell(
                Spell.BLAZE_FORM,
                u("More Damage", "+20% fireball damage.", POWER, .20),
                u("Lasts Longer", "Lasts 25% longer.", DURATION, .25),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                perk("Searing Touch", "Your blows set monsters alight for 4 seconds."),
                u("Shorter Cooldown", "35% shorter cooldown.", COOLDOWN, -.35),
                perk("Heat Haze", "Monsters that strike you burn for 3 seconds."),
                perk("Blazing Volley", "Right-click throws five fireballs, not three."),
                perk("Bursting Flame", "Fireballs burst wider, burning every creature within 3.5 blocks, not 2."),
                perk("Fire Ring", "Right-click throws a ring of eight fireballs out round you instead."));
        spell(
                Spell.SPIRIT_WALK,
                u("Lasts Longer", "Lasts 25% longer.", DURATION, .25),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "20% shorter cooldown.", COOLDOWN, -.20),
                perk("Spirit Sense", "Monsters within 16 blocks glow while you walk."),
                perk("Swift Spirit", "You fly twice as fast."),
                perk("Mana Well", "You regain 2 mana a second while you walk."),
                perk("Restful Spirit", "Your body mends while you walk, a heart every 2 seconds."),
                perk("Haunting", "When you return, monsters within 6 blocks are struck for 8 and flee."),
                perk("Unseen Return", "When you return, monsters lose you and you stay unseen for 5 seconds."));
        spell(
                Spell.SHRINKING,
                u("Lasts Longer", "Lasts 25% longer.", DURATION, .25),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                perk("Hard to Hit", "Resistance I while you are small."),
                perk("Small Leaps", "Jump Boost II while you are small."),
                perk("Small Mend", "You mend while small: Regeneration I."),
                perk("Quick Feet", "You run faster while small: Speed II."),
                perk("Light as a Mote", "You take no fall damage while small."),
                perk("Unnoticed", "Monsters more than 4 blocks away lose sight of you."));
        spell(
                Spell.GILLS,
                u("Lasts Longer", "Lasts 25% longer.", DURATION, .25),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                perk("Tide Healing", "In water, you heal a heart every 4 seconds."),
                perk("Pressure Ward", "Resistance I while you are in water."),
                perk("Sonar", "Monsters in the water within 24 blocks glow."),
                perk("Heavy Water", "Monsters in the water within 8 blocks are dragged down: Slowness II."),
                perk("Shared Gills", "Players within 8 blocks gain the same."),
                perk("Tidal Strength", "You strike harder while you are in water: Strength I."));
        spell(
                Spell.WARDEN_FORM,
                u("More Damage", "+20% sonic boom damage.", POWER, .20),
                u("Lasts Longer", "Lasts 25% longer.", DURATION, .25),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Longer Reach", "The sonic boom reaches 50% farther.", REACH, .50),
                perk("Sculk Sense", "Monsters within 16 blocks glow while you are a warden."),
                u("Shorter Cooldown", "35% shorter cooldown.", COOLDOWN, -.35),
                perk("Ancient Hide", "Resistance II, not I."),
                perk("Echoing Boom", "The 2 monsters nearest the boom's end, within 6 blocks, are struck for half."),
                perk("Deep Dark", "Monsters the boom strikes are slowed hard for 3 seconds."));
    }

    // ---------------------------------------------------------------- Summon

    private static void summon() {
        spell(
                Spell.SPIRIT_WOLVES,
                u("Harder Bites", "Wolves bite 20% harder.", POWER, .20),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                u("Stronger Wolves", "Wolves bite half as hard again and recover half a heart per second.", SPECIAL, 1),
                perk("Pack Speed", "Speed I for 30 seconds as they come."),
                perk("Howl", "Their howl sends monsters within 8 blocks running for 2 seconds."),
                perk("Third Wolf", "A third wolf joins the pack."),
                perk("Frost Fangs", "A wolf's bite slows its prey for 2 seconds."),
                perk("Spirit Return", "A wolf that falls returns to you as light, healing you 6."));
        spell(
                Spell.SOULS,
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                u("Healed Summons", "Summons rise healed whole, with 2 absorption hearts for 20 seconds.", SPECIAL, 1),
                perk("Grave Speed", "Speed I for 20 seconds."),
                perk("Soul Mend", "Calling them heals you two hearts."),
                perk("Swift Dead", "Your spirits move 30% faster."),
                perk("Soul Harvest", "Each monster your spirits slay gives you 5 mana."),
                perk("Vengeful Dead", "A spirit that falls bursts, hitting monsters within 3 blocks."),
                perk("Spirit Ward", "With two or more of your spirits within 16 blocks, you take 15% less damage."));
        spell(
                Spell.COLOSSUS,
                u("More Damage", "+20% damage.", POWER, .20),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                perk("Reinforced Core", "The golem rises with 250 health."),
                perk("Swift Golem", "The golem moves with Speed II."),
                u("Shorter Cooldown", "35% shorter cooldown.", COOLDOWN, -.35),
                perk("Iron Will", "Resistance I while the golem stands."),
                perk("Guardian", "Monsters within 12 blocks that are after you turn on the golem instead."),
                perk("Stoneheart", "It takes far less harm: Resistance II."),
                perk("Earthshaker", "Its slam reaches twice as far."));
    }

    // ---------------------------------------------------------------- Work

    private static void work() {
        spell(
                Spell.VERDANT_SURGE,
                u("Wider Area", "Reaches 30% farther.", AREA, .30),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                perk("Fresh Picking", "It fills 4 hunger."),
                perk("Nature's Gift", "Regeneration I for 10 seconds."),
                perk("Green Stride", "Speed I for 30 seconds."),
                perk("Full Ripeness", "Crops in reach grow all the way to ripe in one cast."),
                perk("Sower", "Bare farmland in reach is sown with seeds from your pack."),
                perk("Wildflowers", "Grass in reach bursts into flowers and tall grass."));
        spell(
                Spell.REAP,
                u("Wider Area", "Reaches 25% farther.", AREA, .25),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                perk("Reaper's Edge", "The sweep strikes monsters within 4 blocks for 4."),
                perk("Farmer's Feast", "It fills 4 hunger."),
                perk("Swift Harvest", "Speed I for 20 seconds."),
                perk("Rich Harvest", "One crop in three gives double."),
                perk("Straight to the Pack", "The harvest goes into your pack instead of onto the ground."),
                perk("Second Crop", "Replanted crops start half grown."));
        spell(
                Spell.EXCAVATE,
                u("Digs Deeper", "Digs one block deeper.", REACH, 1 / 3.0),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                perk("Digging Rush", "Haste II for 30 seconds."),
                perk("Tidy Digger", "What it digs lands at your feet."),
                perk("Gravel Guard", "Resistance I for 10 seconds."),
                perk("Vein Follower", "An ore it digs pulls out the rest of its vein too, up to 32 blocks."),
                perk("Smelting Bore", "What it digs comes out smelted: ingots, stone, glass."),
                perk("Wide Bore", "Bores a 5 by 5 face instead of 3 by 3."));
        spell(
                Spell.ORE_SIGHT,
                u("Wider Area", "Reaches 25% farther.", AREA, .25),
                u("Lasts Longer", "The glow lasts 50% longer.", DURATION, .50),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                perk("Feather Step", "Slow Falling for 30 seconds."),
                perk("Danger Sense", "Monsters within 24 blocks glow for 10 seconds."),
                u("Less Mana", "Costs 60% less mana.", COST, -.60),
                perk("Treasure Sense", "Unopened loot chests glow gold, spawners red and budding amethyst purple."),
                perk("Ore Ledger", "Tells you how many of each ore it found."),
                perk("Miner's Haste", "You dig faster for a minute: Haste II."));
        spell(
                Spell.FELLING,
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                u("Longer Reach", "Reaches trunks 9 blocks away instead of 6.", REACH, .50),
                u("Drops Leaves", "The tree's leaves fall with it: saplings, sticks, apples.", SPECIAL, 1),
                perk("Lumber Haste", "Haste I for 30 seconds."),
                perk("Apple Picker", "The tree drops an apple or two."),
                perk("Replant", "A sapling of the same tree is planted where the trunk stood."),
                perk("Forest Sweep", "Fells up to four more trees standing within 5 blocks of the first."),
                perk("Charcoal Kiln", "A quarter of the logs come out as charcoal."));
        spell(
                Spell.HERD_CALL,
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                u("Wider Area", "Reaches 50% farther.", AREA, .50),
                u("Grows Babies", "Babies in reach grow up on the spot.", SPECIAL, 1),
                perk("Herd Speed", "Animals within 24 blocks run to you with Speed II."),
                perk("Herd Heal", "Animals within 24 blocks heal fully."),
                perk("Shearer", "Sheep in reach are shorn, their wool at your feet."),
                perk("Henhouse", "Every chicken in reach lays an egg."),
                perk("Herd Lure", "Animals within 32 blocks come walking to you."));
        spell(
                Spell.FORGE_FIRE,
                u("Smelts More", "Smelts 16 more things.", COUNT, 16),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                perk("Fire Hands", "Fire Resistance for a minute."),
                perk("Forge Strength", "Strength I for 20 seconds."),
                perk("Fire Burst", "Monsters within 4 blocks catch fire for 3 seconds."),
                perk("Rich Ore", "One raw ore in three smelts into two."),
                perk("Kiln", "Also fires sand, cobblestone, clay and logs: glass, stone, bricks, charcoal."),
                perk("Ember Heart", "The forge's heat stays in you: Fire Resistance for a minute."));
        spell(
                Spell.GATHERING,
                u("Wider Area", "Reaches 25% farther.", AREA, .25),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                perk("Shake Off", "Each cast lifts one harmful effect from you."),
                perk("Arrow Pull", "Your arrows lying in reach come back to you."),
                perk("Gatherer's Haste", "Speed I for 10 seconds."),
                perk("Pack Mule", "What it pulls goes into your pack instead of onto the ground."),
                perk("Lingering Pull", "For 30 seconds, anything dropped within 6 blocks flies to you."),
                perk("Smelter's Pull", "Raw ore and raw food it pulls arrive smelted and cooked."));
        spell(
                Spell.SKIES,
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                u("Lasts Longer", "The weather you call lasts 50% longer.", DURATION, .50),
                u("Thunderstorm", "The rain it calls comes as a thunderstorm.", SPECIAL, 1),
                perk("Rain Dance", "Speed I for 30 seconds."),
                perk("Rainbow Mend", "Regeneration I for 10 seconds."),
                perk(
                        "Storm Lord",
                        "For 30 seconds, lightning strikes a monster within 16 blocks of you every 5 seconds."),
                perk("Harvest Rain", "For a minute, the crops within 12 blocks of you grow a stage every 10 seconds."),
                perk("Sunblessed", "Whatever the sky does, you gain Speed and Haste for 2 minutes."));
        spell(
                Spell.RADIANT_PULSE,
                u("Lasts Longer", "The light lasts 25% longer.", DURATION, .25),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                perk("Radiant Ward", "Resistance I for 10 seconds."),
                perk("Pulse Burst", "Monsters within 4 blocks are thrown back."),
                perk("Holy Glow", "Monsters within 16 blocks glow for 10 seconds."),
                perk("Searing Light", "Monsters within reach that the light can see catch fire for 5 seconds."),
                perk("Dazzle", "Monsters within 12 blocks lose sight of you and are slowed for 5 seconds."),
                perk("Dense Light", "Lights sit every 4 blocks instead of 6."));
        spell(
                Spell.TREASURE_THREAD,
                u("Wider Area", "Reaches 25% farther.", AREA, .25),
                u("Lasts Longer", "The glow lasts 50% longer.", DURATION, .50),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                perk("Treasure Stride", "Speed I for 20 seconds."),
                u("Less Mana", "Costs 50% less mana.", COST, -.50),
                perk("Lucky Find", "Luck for 2 minutes."),
                perk("Second Thread", "A second thread runs to the next nearest chest."),
                perk("Pathfinder", "You walk the thread quickly: Speed I while the chest glows."),
                perk("Spawner Sense", "Monster spawners within reach glow red too."));
        spell(
                Spell.OWL_SIGHT,
                u("Lasts Longer", "Lasts 50% longer.", DURATION, .50),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                u("Wider Area", "Reaches 48 blocks instead of 32.", AREA, .50),
                perk("Owl's Glide", "Slow Falling while it lasts."),
                perk("Owl's Calm", "Regeneration I while it lasts."),
                perk("Hunter's Mark", "Monsters it shows take 15% more from your spells."),
                perk("Night Stalker", "You run faster while it lasts: Speed I."),
                perk("Watchful", "A chime warns you each time a monster it shows turns on you."));
        spell(
                Spell.WAYGLOW,
                u("Longer Reach", "Flies 50% farther.", REACH, .50),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                u("More Motes", "Throws three motes in a spread instead of one.", COUNT, 2),
                perk("Gentle Light", "Each throw heals you a heart."),
                perk("Feather Fall", "Slow Falling for 5 seconds when you throw, to mark a drop and take it."),
                perk("Bright Motes", "Motes are twice the size, easy to spot from far off."),
                perk("Flare", "Where a mote lands, monsters within 16 blocks glow for 10 seconds."),
                perk("Kindled Stride", "Taking down a mote gives a second of Speed, adding up with each one."));
        spell(
                Spell.QUICKENING,
                u("Wider Area", "Reaches 40% farther.", AREA, .40),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                perk("Breeding Mood", "Grown animals in reach are ready to breed."),
                perk("Quick Saplings", "Saplings within 8 blocks grow into trees."),
                perk("Sprouting", "Crops within 8 blocks grow a stage."),
                perk("Ready Again", "Grown animals resting after breeding are ready to breed again."),
                perk("Shepherd's Bounty", "Shorn sheep in reach grow their wool back."),
                perk("Hearty Herd", "Hurt animals in reach are healed to full and mend for a minute."));
        spell(
                Spell.LIGHT_BORE,
                u("Bores Deeper", "Bores 50% deeper.", REACH, .50),
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                u("Shorter Cooldown", "25% shorter cooldown.", COOLDOWN, -.25),
                perk("Wide Bore", "The tunnel is three blocks wide."),
                perk("Smelting Bore", "What it digs comes out smelted, as from a furnace."),
                perk("Swift Digger", "Haste II for 30 seconds after."),
                perk("Ore Snatcher", "Ore within 2 blocks of the tunnel's walls comes out too."),
                perk("Torchlit Bore", "A mote of light hangs in the tunnel every 8 blocks."),
                perk("Sealed Walls", "Water and lava touching the tunnel turn to stone."));
        spell(
                Spell.TRANSMUTE,
                perk("Iron Vein", "Iron ore joins the mix."),
                perk("Copper Vein", "Copper ore joins the mix."),
                perk("Redstone Vein", "Redstone ore joins the mix."),
                perk("Gold Vein", "Gold ore joins the mix."),
                perk("Lapis Vein", "Lapis ore joins the mix."),
                perk("Emerald Vein", "Emerald ore joins the mix."),
                perk("Diamond Vein", "Diamond ore joins the mix."),
                perk("Ancient Vein", "Ancient debris joins the mix, now and then."),
                perk("Mother Lode", "A little of every ore of tiers I and II joins the mix."));
        spell(
                Spell.ENDER_POCKET,
                // No cooldown to shorten since 2026-11-23 (owner: 100 mana, no cooldown).
                u("Less Mana", "Costs 30% less mana.", COST, -.30),
                perk("Gathering Pocket", "Dropped items within 8 blocks go into your ender chest first."),
                perk("Stow Plants", "Seeds, saplings, flowers and crops in your pack (not your hotbar) go in first."),
                perk("Stow Potions", "Every potion in your pack (not your hotbar) goes in first."),
                perk("Stow Blocks", "Every stack of blocks in your pack (not your hotbar) goes in first."),
                perk("Stow Food", "Everything you can eat in your pack goes in first."),
                perk("Stow Ores", "Every ore, raw metal, ingot and gem in your pack goes in first."),
                perk(
                        "Stow Monster Loot",
                        "Bones, string, flesh, gunpowder and other monster drops in your pack go in first."),
                perk("Stow All", "Everything in your pack (not your hotbar) goes in first."));
        spell(
                Spell.WORKBENCH,
                // Owner, 2026-11-23: the crafting table at first, the other seven stations as upgrades; one in use
                // per tier, so four stations at most. The names are Workbench.Station's perk names.
                perk("Stonecutter", "A stonecutter joins the crafting table."),
                perk("Smithing Table", "A smithing table joins the crafting table."),
                perk("Grindstone", "A grindstone joins the crafting table."),
                perk("Loom", "A loom joins the stations."),
                perk("Cartography Table", "A cartography table joins the stations."),
                u("Less Mana", "Costs 40% less mana.", COST, -.40),
                perk("Anvil", "An anvil joins the stations."),
                perk(
                        "Enchanting Table",
                        "An enchanting table joins the stations (it counts real bookshelves round you)."),
                perk("Safe Crafting", "No creature can harm you while a station is open."));
    }
}
