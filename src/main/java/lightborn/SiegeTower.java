package lightborn;

import static lightborn.SiegeTower.Head.AIM;
import static lightborn.SiegeTower.Head.FIGURE;
import static lightborn.SiegeTower.Head.NONE;
import static lightborn.SiegeTower.Head.SPIN;
import static lightborn.SiegeTower.Hero.APPRENTICE;
import static lightborn.SiegeTower.Hero.CASTLE;
import static lightborn.SiegeTower.Hero.EV;
import static lightborn.SiegeTower.Hero.GUARDIAN;
import static lightborn.SiegeTower.Hero.HERMIT;
import static lightborn.SiegeTower.Hero.HUNTRESS;
import static lightborn.SiegeTower.Hero.JESTER;
import static lightborn.SiegeTower.Hero.MONK;
import static lightborn.SiegeTower.Hero.SQUIRE;
import static lightborn.SiegeTower.Hero.SUMMONER;
import static lightborn.SiegeTower.Hero.WARDEN;
import static lightborn.SiegeTower.Shape.AURA;
import static lightborn.SiegeTower.Shape.BEAM;
import static lightborn.SiegeTower.Shape.BODY;
import static lightborn.SiegeTower.Shape.STRIP;
import static lightborn.SiegeTower.Shape.TRAP;
import static lightborn.SiegeTower.Shape.WALL;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * One thing the player built in the {@link Siege}: what it costs, where it stands, how it looks and how long it lasts.
 * What each one does is in {@link SiegeArms}. The first six are this mod's own; the rest are the defenses of Dungeon
 * Defenders with their own prices and Defense Units (owner, 2026-12-23: "copy all dungeon defenders towers").
 * It is drawn with item displays and blocks the way with unseen blocks.
 */
public final class SiegeTower {
    /** Whose defense it is. */
    public enum Hero {
        CASTLE("Castle"),
        SQUIRE("Squire"),
        APPRENTICE("Apprentice"),
        HUNTRESS("Huntress"),
        MONK("Monk"),
        EV("Series EV"),
        SUMMONER("Summoner"),
        JESTER("Jester"),
        HERMIT("Hermit"),
        WARDEN("Warden"),
        GUARDIAN("Guardian");
        public final String label;

        Hero(String label) {
            this.label = label;
        }
    }

    /**
     * BODY stands on one block and can be attacked; WALL is three blocks wide; STRIP lies across a lane; TRAP lies flat
     * and has so many uses; AURA works all round it until its strength runs out; BEAM is strung between two posts.
     */
    public enum Shape {
        BODY,
        WALL,
        STRIP,
        TRAP,
        AURA,
        BEAM
    }

    /** What moves on it: a barrel that aims, a figure that turns on its feet, or a part that spins. */
    enum Head {
        NONE,
        AIM,
        FIGURE,
        SPIN
    }

    /**
     * Every defense: hero, name, Light, Defense Units, shape, health (a trap's uses, an aura's strength), the angle it
     * covers, reach, ticks between two acts, power, moving part, size, and what it does in one line.
     */
    public enum Kind {
        BALLISTA(
                CASTLE,
                "Ballista",
                40,
                3,
                BODY,
                100,
                120,
                24,
                24,
                10,
                AIM,
                1.5,
                "Shoots one monster at a time, from far away."),
        FROST(
                CASTLE,
                "Frost Spire",
                50,
                4,
                BODY,
                100,
                360,
                10,
                30,
                2,
                SPIN,
                1.5,
                "Slows every monster near it and nips at them."),
        CANNON(
                CASTLE,
                "Ember Cannon",
                70,
                5,
                BODY,
                100,
                120,
                18,
                56,
                10,
                AIM,
                1.5,
                "Lobs a fire bomb into the thick of them."),
        STORM(
                CASTLE,
                "Storm Rod",
                80,
                6,
                BODY,
                100,
                150,
                15,
                40,
                8,
                SPIN,
                1.5,
                "Lightning leaps from monster to monster, up to four."),
        FIRE(
                CASTLE,
                "Flame Trap",
                45,
                3,
                STRIP,
                0,
                360,
                0,
                10,
                2.5,
                NONE,
                1,
                "A strip of fire, right across a lane. It never runs out."),
        WALL(
                CASTLE,
                "Barricade",
                20,
                1,
                Shape.WALL,
                180,
                360,
                0,
                0,
                0,
                NONE,
                1,
                "A plain wall. Monsters stop to chop at it."),

        SPIKES(
                SQUIRE,
                "Spike Blockade",
                30,
                3,
                Shape.WALL,
                260,
                360,
                0,
                0,
                4,
                NONE,
                1,
                "A wall that hurts whoever strikes it."),
        BOUNCER(
                SQUIRE,
                "Bouncer Blockade",
                40,
                4,
                BODY,
                240,
                360,
                2.8,
                50,
                4,
                SPIN,
                1.9,
                "Spins and knocks monsters back."),
        HARPOON(
                SQUIRE,
                "Harpoon Turret",
                80,
                4,
                BODY,
                140,
                70,
                26,
                44,
                17,
                AIM,
                1.5,
                "Its harpoon goes through a whole line of monsters."),
        BOWLING(
                SQUIRE,
                "Bowling Ball Turret",
                100,
                5,
                BODY,
                160,
                70,
                22,
                64,
                18,
                AIM,
                1.6,
                "Rolls a heavy ball that bounces off monsters and walls."),
        SLICE(
                SQUIRE,
                "Slice N Dice Blockade",
                140,
                6,
                BODY,
                380,
                360,
                3,
                6,
                5,
                SPIN,
                2,
                "Spins up slowly, then cuts everything around it."),
        MORTAR(
                SQUIRE,
                "Mortar Turret",
                150,
                7,
                BODY,
                160,
                120,
                15,
                80,
                28,
                AIM,
                1.6,
                "Short reach. Bombs that burst wide and leave fire."),

        MISSILE(
                APPRENTICE,
                "Magic Missile Tower",
                40,
                3,
                BODY,
                100,
                130,
                17,
                17,
                5,
                SPIN,
                1.5,
                "Quick bolts that follow one monster."),
        MAGIC_WALL(
                APPRENTICE,
                "Magic Blockade",
                20,
                1,
                Shape.WALL,
                140,
                360,
                0,
                0,
                0,
                NONE,
                1,
                "A light wall that slows whoever strikes it."),
        FIREBALL(
                APPRENTICE,
                "Fireball Tower",
                80,
                5,
                BODY,
                120,
                120,
                17,
                48,
                11,
                SPIN,
                1.5,
                "Fireballs that burst and push small monsters back."),
        LIGHTNING(
                APPRENTICE,
                "Lightning Tower",
                120,
                7,
                BODY,
                120,
                130,
                15,
                36,
                11,
                SPIN,
                1.6,
                "Lightning jumps between five and stuns for a moment."),
        STRIKER(
                APPRENTICE,
                "Deadly Striker Tower",
                150,
                8,
                BODY,
                130,
                100,
                36,
                60,
                40,
                SPIN,
                1.7,
                "Very far, right through walls, at the strongest first."),

        MINE(
                HUNTRESS,
                "Proximity Mine Trap",
                40,
                3,
                TRAP,
                5,
                360,
                4,
                60,
                20,
                NONE,
                1.3,
                "Blows up when a monster steps near."),
        GAS(HUNTRESS, "Gas Trap", 30, 3, TRAP, 4, 360, 4, 170, 0, NONE, 1.3, "A cloud that stuns everyone in it."),
        INFERNO(
                HUNTRESS,
                "Inferno Trap",
                60,
                4,
                TRAP,
                4,
                360,
                3.6,
                150,
                4,
                NONE,
                1.3,
                "Sets the ground on fire for a while."),
        DARKNESS(
                HUNTRESS,
                "Darkness Trap",
                70,
                3,
                TRAP,
                4,
                360,
                4.6,
                200,
                0,
                NONE,
                1.3,
                "Blinds monsters. They forget what they came for."),
        SPIKE_TRAP(
                HUNTRESS,
                "Ethereal Spike Trap",
                80,
                3,
                TRAP,
                8,
                360,
                3.6,
                50,
                45,
                NONE,
                1.3,
                "Skewers the three nearest, very hard."),
        OIL(
                HUNTRESS,
                "Oil Trap",
                80,
                4,
                TRAP,
                5,
                360,
                4.2,
                120,
                10,
                NONE,
                1.3,
                "Splashes oil. Oiled monsters burn far worse."),

        ENSNARE(
                MONK,
                "Ensnare Aura",
                30,
                3,
                AURA,
                100,
                360,
                6,
                10,
                0,
                SPIN,
                1.4,
                "Monsters inside walk and strike slowly."),
        ELECTRIC(
                MONK,
                "Electric Aura",
                50,
                5,
                AURA,
                100,
                360,
                5,
                20,
                4,
                SPIN,
                1.4,
                "Shocks everything inside, over and over."),
        HEALING(MONK, "Healing Aura", 40, 4, AURA, 100, 360, 6, 20, 2, SPIN, 1.4, "Heals you while you stand in it."),
        DRAIN(
                MONK,
                "Strength Drain Aura",
                60,
                5,
                AURA,
                100,
                360,
                6,
                10,
                0,
                SPIN,
                1.4,
                "Monsters inside hit much softer."),
        ENRAGE(
                MONK,
                "Enrage Aura",
                100,
                5,
                AURA,
                100,
                360,
                5.4,
                20,
                0,
                SPIN,
                1.4,
                "Monsters inside may turn on each other."),

        PROTON(EV, "Proton Beam", 40, 2, BEAM, 100, 360, 8, 10, 3, NONE, 1, "Burns whoever walks through it."),
        PHYSICAL(EV, "Physical Beam", 30, 2, BEAM, 200, 360, 8, 0, 0, NONE, 1, "A wall as long as you string it."),
        REFLECT(EV, "Reflection Beam", 20, 1, BEAM, 100, 360, 8, 0, 9, NONE, 1, "Throws arrows back at the archer."),
        SHOCK(
                EV,
                "Shock Beam",
                55,
                2,
                BEAM,
                6,
                360,
                8,
                110,
                12,
                NONE,
                1,
                "When crossed, it shocks and stuns the whole line."),
        BUFF(EV, "Tower Buff Beam", 70, 4, BEAM, 0, 360, 8, 0, 0, NONE, 1, "Towers it touches hit harder and faster."),
        SAM(
                EV,
                "SAM Unit",
                150,
                7,
                BODY,
                150,
                150,
                26,
                52,
                13,
                AIM,
                1.6,
                "Two rockets that follow their target. Flying monsters take far more."),

        ARCHER(
                SUMMONER,
                "Archer Minion",
                40,
                4,
                BODY,
                90,
                360,
                17,
                20,
                6,
                FIGURE,
                1.8,
                "Shoots arrows in every direction."),
        SPIDER(
                SUMMONER,
                "Spider Minion",
                80,
                5,
                BODY,
                110,
                360,
                13,
                28,
                5,
                FIGURE,
                1.7,
                "Its webs slow a monster and make it take more damage."),
        ORC(
                SUMMONER,
                "Orc Minion",
                140,
                6,
                BODY,
                300,
                360,
                3.8,
                26,
                13,
                FIGURE,
                2,
                "Swings an axe through everyone near."),
        MAGE(
                SUMMONER,
                "Mage Minion",
                180,
                7,
                BODY,
                120,
                360,
                15,
                34,
                10,
                FIGURE,
                1.8,
                "Throws fire, and heals towers and you nearby."),
        WARRIOR(
                SUMMONER,
                "Warrior Minion",
                300,
                8,
                BODY,
                200,
                360,
                10,
                24,
                32,
                FIGURE,
                1.9,
                "Leaps at monsters with two blades. They cannot see it."),
        OGRE(
                SUMMONER,
                "Ogre Minion",
                500,
                13,
                BODY,
                700,
                360,
                4.6,
                36,
                42,
                FIGURE,
                3,
                "Clubs whole packs flat and spits poison."),
        HARBINGER(
                SUMMONER,
                "Harbinger Minion",
                550,
                12,
                BODY,
                350,
                360,
                20,
                14,
                17,
                FIGURE,
                2.4,
                "Rains fire from afar and shocks who comes near."),
        QUEEN(
                SUMMONER,
                "Spider Queen Minion",
                600,
                30,
                BODY,
                900,
                360,
                15,
                40,
                24,
                FIGURE,
                3,
                "Webs and bites five monsters at once."),

        JACK(
                JESTER,
                "Jack-in-the-Box",
                40,
                3,
                BODY,
                140,
                100,
                4.6,
                36,
                8,
                FIGURE,
                1.5,
                "A boxing glove punches monsters far back."),
        POPPER(
                JESTER,
                "Party Popper",
                50,
                4,
                BODY,
                110,
                120,
                17,
                24,
                8,
                AIM,
                1.5,
                "Fires something different every time."),
        PRESENT(
                JESTER,
                "Small Present",
                40,
                2,
                BODY,
                60,
                360,
                0,
                0,
                1,
                NONE,
                1.1,
                "Opens when the wave starts. A tower, Light, loot or trouble."),
        DELUXE(
                JESTER,
                "Deluxe Present",
                80,
                3,
                BODY,
                60,
                360,
                0,
                0,
                2,
                NONE,
                1.3,
                "Like the small one, with better things in it."),
        EXTRAVAGANT(
                JESTER,
                "Extravagant Present",
                120,
                4,
                BODY,
                60,
                360,
                0,
                0,
                3,
                NONE,
                1.5,
                "Expensive things in it, or big trouble."),
        EXTRA_DELUXE(
                JESTER,
                "Extra-Deluxe Present",
                150,
                5,
                BODY,
                60,
                360,
                0,
                0,
                4,
                NONE,
                1.7,
                "The best things of all, or the worst."),

        SEED(
                HERMIT,
                "Seed Bomb Tower",
                40,
                4,
                BODY,
                120,
                120,
                15,
                54,
                5,
                FIGURE,
                1.6,
                "Lobs seeds that burst into poison."),
        WEB_WALL(
                HERMIT,
                "Web Wall",
                20,
                2,
                BEAM,
                0,
                360,
                8,
                10,
                0,
                NONE,
                1,
                "Monsters walk through, slow and easier to hurt."),
        PYLON(
                HERMIT,
                "Nature Pylon",
                80,
                5,
                BODY,
                200,
                360,
                7,
                20,
                0,
                SPIN,
                1.6,
                "Towers near it are tougher and see farther. You run faster."),
        SPORE(
                HERMIT,
                "Mushroom Spore Tower",
                120,
                7,
                BODY,
                130,
                360,
                11,
                50,
                3,
                NONE,
                1.7,
                "A sickness that spreads from monster to monster."),
        GOLEM(
                HERMIT,
                "Forest Golem",
                300,
                8,
                BODY,
                650,
                360,
                4.2,
                32,
                24,
                FIGURE,
                2.6,
                "Punches, throws rocks, and heals what is near."),

        BLOSSOM(
                WARDEN,
                "Angry Blossom",
                30,
                3,
                BODY,
                100,
                110,
                15,
                26,
                3.5,
                FIGURE,
                1.6,
                "A seed that passes through one and bursts on the next."),
        SLUDGE(
                WARDEN,
                "Sludge Launcher",
                80,
                5,
                BODY,
                130,
                120,
                14,
                54,
                8,
                AIM,
                1.5,
                "Sticky poison that slows a whole group."),
        CLOUD(
                WARDEN,
                "Cloud Tower",
                100,
                6,
                BODY,
                110,
                360,
                15,
                44,
                8,
                SPIN,
                1.6,
                "Sparks fly at five monsters at once."),
        WISPS(WARDEN, "Wisp Den", 120, 7, BODY, 120, 360, 17, 60, 11, SPIN, 1.6, "Five wisps hunt through walls."),
        SHROOM(
                WARDEN,
                "Shroom Pit",
                180,
                5,
                TRAP,
                0,
                360,
                18,
                110,
                4,
                NONE,
                1.4,
                "A shroom boy runs out and leaves poison ground."),

        HOLY(
                GUARDIAN,
                "Holy Cannon",
                40,
                4,
                BODY,
                140,
                120,
                17,
                42,
                8,
                AIM,
                1.5,
                "Bursts of holy light. Weaker while it is damaged."),
        OBELISK(
                GUARDIAN,
                "Obelisk",
                130,
                6,
                BODY,
                160,
                130,
                17,
                50,
                14,
                SPIN,
                1.8,
                "Its ray bursts, slows and oils a group."),
        OWL(
                GUARDIAN,
                "Owl Nest",
                180,
                8,
                BODY,
                140,
                360,
                17,
                76,
                17,
                SPIN,
                1.6,
                "An owl strikes every monster in reach, one after another."),
        SHRINE(
                GUARDIAN,
                "Empowering Shrine",
                280,
                8,
                BODY,
                220,
                360,
                8,
                20,
                0,
                SPIN,
                1.7,
                "Your spells hit harder near it, and you take less."),
        BULWARK(
                GUARDIAN,
                "Holy Bulwark",
                300,
                4,
                Shape.WALL,
                800,
                360,
                0,
                0,
                12,
                NONE,
                1,
                "A great wall. It strikes back and heals who is near.");

        public final Hero hero;
        public final String label, about;
        public final int cost, units, health, arc, every;
        public final Shape shape;
        final double range, power, size;
        final Head head;

        Kind(
                Hero hero,
                String label,
                int cost,
                int units,
                Shape shape,
                int health,
                int arc,
                double range,
                int every,
                double power,
                Head head,
                double size,
                String about) {
            this.hero = hero;
            this.label = label;
            this.cost = cost;
            this.units = units;
            this.shape = shape;
            this.health = health;
            this.arc = arc;
            this.range = range;
            this.every = every;
            this.power = power;
            this.head = head;
            this.size = size;
            this.about = about;
        }

        public String id() {
            return "castle_" + name().toLowerCase(Locale.ROOT);
        }

        /** Placed in two clicks: where it stands, then where it looks (or where its beam ends). */
        public boolean aimed() {
            return shape == Shape.WALL || shape == BEAM || shape == BODY && arc < 360;
        }

        boolean present() {
            return this == PRESENT || this == DELUXE || this == EXTRAVAGANT || this == EXTRA_DELUXE;
        }

        /** Whether monsters can strike it at all: traps, auras and beams of light they walk through. */
        boolean solid() {
            return shape == BODY || shape == Shape.WALL || this == PHYSICAL;
        }

        /** The most Defense Units its longest beam takes; the shortest takes {@link #units}. */
        private int longest() {
            return switch (this) {
                case PROTON, SHOCK, BUFF -> 6;
                case PHYSICAL -> 5;
                case WEB_WALL -> 4;
                case REFLECT -> 3;
                default -> units;
            };
        }

        int units(int length) {
            return units + Math.round((longest() - units) * Math.clamp((length - 2) / 6f, 0, 1));
        }

        /** What kind of thing it is, in two or three words, for the menu. */
        public String sort() {
            return switch (shape) {
                case BODY ->
                    present()
                            ? "Surprise"
                            : head == FIGURE && hero == SUMMONER || this == GOLEM
                                    ? "Minion"
                                    : this == PYLON || this == SHRINE ? "Helper" : "Tower";
                case WALL -> "Wall";
                case STRIP, TRAP -> this == SHROOM ? "Tower in the ground" : "Trap";
                case AURA -> "Aura";
                case BEAM -> "Beam between two posts";
            };
        }

        /** What the next level costs once it stands at {@code level}, or 0 at the top. */
        int upgrade(int level) {
            return present() ? 0 : level == 1 ? cost : level == 2 ? cost * 2 : 0;
        }

        /** All the Light in one of this level. */
        int worth(int level) {
            return cost + (level > 1 ? upgrade(1) : 0) + (level > 2 ? upgrade(2) : 0);
        }

        double range(int level) {
            return range * (1 + (shape == BEAM ? 0 : .12) * (level - 1));
        }

        double power(int level) {
            return power * strength(level);
        }

        float health(int level) {
            return health * (float) strength(level);
        }

        private static double strength(int level) {
            return level == 1 ? 1 : level == 2 ? 1.7 : 2.7;
        }
    }

    static final int TOP_LEVEL = 3;
    /** The longest beam, in blocks. */
    static final int BEAM_REACH = 8;

    final Siege siege;
    final Kind kind;
    final BlockPos at;
    /** Where a beam ends; null for everything else. */
    final BlockPos end;
    /** The way it looks, in the game's degrees. */
    final float yaw;
    /** The same way, straightened to one of the four: walls and strips lie square. */
    final Direction way;

    final Vec3 foot, front;
    int rank;
    float health;
    boolean gone;

    /** Raised by a Tower Buff Beam or a Nature Pylon near it: harder, faster, farther, tougher. */
    double might = 1, haste = 1, sight = 1, guard = 1;

    final List<Display.ItemDisplay> body = new ArrayList<>();
    Display.ItemDisplay head;
    private final List<Display.ItemDisplay> gems = new ArrayList<>();
    Vec3 aim;
    SiegeFoe mark;
    int age, kick, wait, second;
    /** Ticks a Djinn's curse still keeps it from working. */
    int dark;
    /** A blade's or spinner's pace, 0 to 1, and how far it has turned. */
    float pace, turned;
    /** Where a figure has leapt to, and how far into the leap it is. */
    Vec3 leap;

    int leapt;
    /** Its bird is out hunting. */
    boolean away;
    /** All the harm it has done, for the castle test. */
    double dealt;

    SiegeTower(Siege siege, Kind kind, BlockPos at, float yaw, BlockPos end, int rank) {
        this.siege = siege;
        this.kind = kind;
        this.at = at;
        this.yaw = yaw;
        this.end = kind.shape == BEAM ? end : null;
        this.rank = rank;
        way = Direction.fromYRot(yaw);
        front = kind.shape == Shape.WALL || kind.shape == STRIP ? way.getUnitVec3() : toward(yaw);
        aim = front;
        health = kind.health(rank);
        foot = Vec3.atBottomCenterOf(at);
        draw();
        for (var b : blocks()) siege.level.setBlock(b, block(kind), Block.UPDATE_ALL);
    }

    static Vec3 toward(float yaw) {
        double a = Math.toRadians(yaw);
        return new Vec3(-Math.sin(a), 0, Math.cos(a));
    }

    static float yaw(Vec3 dir) {
        return (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
    }

    private static net.minecraft.world.level.block.state.BlockState block(Kind kind) {
        // A wall is one and a half blocks high to everyone: spells pass over it, nobody jumps it.
        return (kind.shape == BODY ? Blocks.BARRIER : SiegeBody.BLOCK).defaultBlockState();
    }

    /** The invisible blocks that give it a body. */
    List<BlockPos> blocks() {
        return blocks(kind, at, way, end);
    }

    static List<BlockPos> blocks(Kind kind, BlockPos at, Direction way, BlockPos end) {
        var out = new ArrayList<BlockPos>();
        if (kind.shape == Shape.WALL) for (int o = -1; o <= 1; o++) out.add(at.relative(way.getClockWise(), o));
        else if (kind == Kind.PHYSICAL && end != null)
            for (var b : BlockPos.betweenClosed(at, end)) out.add(b.immutable());
        else if (kind.shape == BODY) for (int y = 0; y < 3; y++) out.add(at.above(y));
        return out;
    }

    /** The line it stands along, for keeping two apart: a point for most. */
    static Vec3[] line(Kind kind, BlockPos at, Direction way, BlockPos end) {
        Vec3 c = Vec3.atBottomCenterOf(at);
        if (kind.shape == BEAM && end != null) return new Vec3[] {c, Vec3.atBottomCenterOf(end)};
        int half = kind.shape == Shape.WALL ? 1 : kind.shape == STRIP ? strip(at) : 0;
        Vec3 side = way.getClockWise().getUnitVec3().scale(half);
        return new Vec3[] {c.subtract(side), c.add(side)};
    }

    /** How far a Flame Trap reaches to each side: right across a lane, else three blocks in all. */
    static int strip(BlockPos at) {
        return at.getY() < 2 && Castle.run(at.getX(), at.getZ()) != null ? 4 : 1;
    }

    int units() {
        return kind.units(length());
    }

    int length() {
        return end == null ? 0 : (int) Math.round(Math.sqrt(at.distSqr(end)));
    }

    /** The middle of a beam; the foot of everything else. */
    Vec3 middle() {
        return end == null ? foot : foot.add(Vec3.atBottomCenterOf(end)).scale(.5);
    }

    // ---------------------------------------------------------------- strength

    double power() {
        double holy = kind == Kind.HOLY || kind == Kind.OBELISK || kind == Kind.OWL
                ? .5 + .5 * Math.clamp(health / kind.health(rank), 0, 1)
                : 1;
        return kind.power(rank) * might * holy;
    }

    double range() {
        return kind.range(rank) * sight;
    }

    int pause() {
        return Math.max(4, (int) Math.round(kind.every / haste));
    }

    /** Out of uses, or its strength run out: it lies dead until it is mended. */
    boolean spent() {
        return (kind.shape == TRAP || kind.shape == AURA || kind.shape == BEAM) && kind.health > 0 && health <= 0;
    }

    /** Uses up part of a trap, an aura or a beam. */
    void wear(double by) {
        if (kind.health == 0 || health <= 0) return;
        health -= (float) by;
        if (health > 0) return;
        health = 0;
        var level = siege.level;
        Vec3 m = middle();
        level.sendParticles(ParticleTypes.SMOKE, m.x, m.y + .4, m.z, 20, .6, .2, .6, .02);
        SpellKit.sound(level, m, SoundEvents.FIRE_EXTINGUISH, .5f, 1.4f);
        siege.tell(kind.label + " is used up until you mend it", net.minecraft.ChatFormatting.YELLOW);
        draw();
    }

    // ---------------------------------------------------------------- looks

    Display.ItemDisplay piece(String model, Vec3 where) {
        var d = SpellKit.effectItem(siege.level, where, net.minecraft.world.item.Items.STICK, model);
        if (d == null) return null;
        d.setBrightnessOverride(new Brightness(11, 11));
        d.setViewRange(2);
        return d;
    }

    private Display.ItemDisplay bright(String model, Vec3 where) {
        var d = piece(model, where);
        if (d != null) d.setBrightnessOverride(new Brightness(15, 15));
        return d;
    }

    float size() {
        return (float) (kind.size * (1 + .11 * (rank - 1)));
    }

    /**
     * The turn that points a castle model along {@code dir}. Their front is the south side, and an item display shows its
     * model half a turn round, so without the last half turn every tower would stand back to front (as they did until
     * 1.0.66).
     */
    static Quaternionf along(Vec3 dir) {
        return SpellShow.facing(dir).rotateY((float) Math.PI);
    }

    Quaternionf facing() {
        return along(front);
    }

    /** The one flat picture an aura lies on, and the colour of a beam. */
    static String glow(Kind kind) {
        return kind.id() + (kind.shape == BEAM ? "_ray" : "_field");
    }

    void draw() {
        undraw();
        float s = size();
        switch (kind.shape) {
            case WALL -> {
                var d = piece(kind.id(), foot);
                SpellKit.poseFromBase(d, facing(), 1, 1 + .12f * (rank - 1), 0);
                body.add(d);
            }
            case STRIP -> {
                var side = way.getClockWise().getUnitVec3();
                for (int o = strip(at) == 4 ? -1 : 0; o <= (strip(at) == 4 ? 1 : 0); o++) {
                    var d = piece(kind.id(), foot.add(side.scale(o * 3)));
                    SpellKit.poseFromBase(d, facing(), 1, 1, 0);
                    body.add(d);
                }
            }
            case BEAM -> drawBeam();
            case TRAP -> {
                var d = piece(kind.id(), foot);
                SpellKit.poseFromBase(d, facing(), s, spent() ? s * .4f : s, 0);
                body.add(d);
            }
            case AURA -> {
                var d = piece(kind.id(), foot);
                SpellKit.poseFromBase(d, facing(), s, s, 0);
                body.add(d);
                if (!spent()) head = bright(glow(kind), foot.add(0, .06, 0));
            }
            case BODY -> {
                boolean parts = kind.head != NONE;
                var d = piece(parts ? kind.id() + "_base" : kind.id(), foot);
                SpellKit.poseFromBase(d, facing(), s, s, 0);
                body.add(d);
                if (kind == Kind.STORM) {
                    head = bright("storm_orb", foot.add(0, 1.62 * s, 0));
                    if (head != null) head.setBillboardConstraints(Display.BillboardConstraints.CENTER);
                } else if (parts) head = piece(kind.id() + "_head", kind.head == AIM ? neck() : foot);
            }
        }
        for (int i = 1; i < rank; i++) gems.add(bright("orbit_crystal", foot));
        pose();
    }

    private void drawBeam() {
        Vec3 b = Vec3.atBottomCenterOf(end), dir = b.subtract(foot);
        Vec3 flat = dir.lengthSqr() < .01 ? front : dir.normalize();
        String post = kind == Kind.WEB_WALL ? "castle_web_post" : "castle_beam_post";
        for (int i = 0; i < 2; i++) {
            var d = piece(post, i == 0 ? foot : b);
            SpellKit.poseFromBase(d, along(i == 0 ? flat : flat.scale(-1)), 1.25f, 1.25f, 0);
            body.add(d);
        }
        if (spent()) return;
        float spin = (float) (Math.PI / 2 - Math.toRadians(yaw(flat)));
        if (kind == Kind.WEB_WALL) {
            // Web beside web, each about as wide as it is high.
            int n = Math.max(1, (int) Math.round(dir.length() / 1.7));
            Vec3 up = new Vec3(0, .95, 0);
            for (int i = 0; i < n; i++) {
                var web = bright(glow(kind), foot);
                SpellKit.span(
                        web,
                        foot.add(dir.scale(i / (double) n)).add(up),
                        foot.add(dir.scale((i + 1.0) / n)).add(up),
                        1.7f,
                        spin);
                body.add(web);
            }
            return;
        }
        double[] rows = kind == Kind.PHYSICAL ? new double[] {.3, .75, 1.2, 1.65} : new double[] {.55, 1.25};
        for (double y : rows) {
            var ray = bright(glow(kind), foot);
            Vec3 lift = new Vec3(0, y, 0);
            SpellKit.span(ray, foot.add(lift), b.add(lift), 1.1f, spin);
            body.add(ray);
        }
    }

    /** Where a barrel turns: six sixteenths over its model's middle, lower on the squat Ember Cannon. */
    Vec3 neck() {
        return foot.add(0, (kind == Kind.CANNON ? 11.4 : 14) / 16 * size(), 0);
    }

    Vec3 muzzle() {
        if (kind.head == AIM) return neck().add(aim.scale(.8 * size()));
        double up = switch (kind) {
            case STRIKER, OBELISK, CLOUD -> 1.5;
            case MISSILE, LIGHTNING, STORM -> 1.45;
            case FIREBALL, WISPS, SPORE -> 1.2;
            case SPIDER, QUEEN -> .45;
            default -> .85;
        };
        return foot.add(0, up * size(), 0)
                .add(kind.head == FIGURE ? SpellKit.flat(aim).scale(.45 * size()) : Vec3.ZERO);
    }

    private void pose() {
        float s = size();
        if (head != null) {
            switch (kind.head) {
                case AIM -> {
                    head.setPos(neck().subtract(aim.scale(kick * .06)));
                    SpellKit.poseItem(head, along(aim), s, s, s);
                }
                case FIGURE -> {
                    Vec3 dir = SpellKit.flat(aim), to = foot;
                    float lean = Math.min(kick, 8) * .055f;
                    if (leap != null) {
                        double k = leapt < 5 ? leapt / 5.0 : 1 - (leapt - 5) / 7.0;
                        to = foot.lerp(leap, Math.clamp(k, 0, 1))
                                .add(0, Math.sin(Math.clamp(k, 0, 1) * Math.PI) * .9, 0);
                    }
                    // The glove shoots out of its box; everyone else leans into the blow.
                    if (kind == Kind.JACK) {
                        to = foot.add(dir.scale(Math.min(kick, 8) * .34));
                        lean = 0;
                    }
                    head.setPos(to);
                    SpellKit.poseFromBase(
                            head, SpellShow.facing(dir).rotateX(lean).rotateY((float) Math.PI), s, s, 1);
                }
                case SPIN -> {
                    if (kind == Kind.FROST) {
                        head.setPos(foot.add(0, 1.55 * s, 0));
                        SpellKit.poseItem(head, new Quaternionf().rotationY(age * .05f), s, s, s);
                    } else if (kind == Kind.STORM) {
                        float throb = s * (.62f + .1f * (float) Math.sin(age * .3) + kick * .05f);
                        SpellKit.poseItem(head, new Quaternionf(), throb, throb, throb);
                    } else if (kind.shape == AURA) {
                        float wide = (float) (range() * 2 * (1 + .02 * Math.sin(age * .08)));
                        SpellKit.poseItem(
                                head,
                                new Quaternionf().rotationY(age * .012f).rotateX((float) (-Math.PI / 2)),
                                wide,
                                wide,
                                1);
                    } else {
                        turned += kind == Kind.BOUNCER || kind == Kind.SLICE ? .04f + .9f * pace : .045f + kick * .03f;
                        double bob = kind == Kind.BOUNCER || kind == Kind.SLICE ? 0 : Math.sin(age * .07) * .05;
                        head.setPos(foot.add(0, bob, 0));
                        float show = away ? .01f : s;
                        SpellKit.poseFromBase(head, new Quaternionf().rotationY(turned), show, show, 1);
                    }
                }
                default -> {}
            }
        }
        for (int i = 0; i < gems.size(); i++) {
            var gem = gems.get(i);
            if (gem == null) continue;
            double a = age * .045 + Math.PI * 2 * i / Math.max(1, gems.size());
            Vec3 to = switch (kind.shape) {
                case WALL, STRIP ->
                    foot.add(way.getClockWise().getUnitVec3().scale(i * 1.4 - .7 * (gems.size() - 1)))
                            .add(0, kind.shape == Shape.WALL ? 2.5 : 1.1, 0);
                case TRAP, AURA, BEAM -> foot.add(Math.cos(a) * .5, 1.9, Math.sin(a) * .5);
                case BODY ->
                    foot.add(
                            Math.cos(a) * .62 * s,
                            (kind.present() ? 1.2 : 1.4) * s + .1 * Math.sin(age * .08 + i),
                            Math.sin(a) * .62 * s);
            };
            gem.setPos(to);
            SpellKit.poseItem(gem, new Quaternionf().rotationY(age * .06f), .34f, .34f, .34f);
        }
    }

    private void undraw() {
        body.forEach(SpellKit::drop);
        gems.forEach(SpellKit::drop);
        SpellKit.drop(head);
        body.clear();
        gems.clear();
        head = null;
    }

    // ---------------------------------------------------------------- life

    void raise() {
        rank++;
        health = kind.health(rank);
        draw();
        Vec3 m = middle();
        SpellKit.sound(siege.level, m, SoundEvents.SMITHING_TABLE_USE, 1, 1.2f);
        siege.level.sendParticles(ParticleTypes.END_ROD, m.x, m.y + 1.4, m.z, 24, .5, .8, .5, .06);
    }

    void mend() {
        boolean dead = spent();
        health = kind.health(rank);
        if (dead) draw();
    }

    /** Heals a share of its health; never what is spent. */
    void heal(double share) {
        if (kind.solid()) health = Math.min(kind.health(rank), health + (float) (kind.health(rank) * share));
    }

    boolean hurt(float amount) {
        if (gone || !kind.solid()) return false;
        health -= amount * (float) guard;
        var level = siege.level;
        Vec3 m = middle();
        level.sendParticles(ParticleTypes.CRIT, m.x, m.y + 1.1, m.z, 6, .5, .5, .5, .1);
        boolean wood = kind == Kind.WALL || kind == Kind.SPIKES || kind.hero == HERMIT || kind.present();
        SpellKit.sound(level, m, wood ? SoundEvents.WOOD_HIT : SoundEvents.STONE_HIT, 1, .8f);
        if (health > 0) return false;
        siege.tell(kind.label + " destroyed", net.minecraft.ChatFormatting.RED);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, m.x, m.y + 1, m.z, 30, .6, .8, .6, .03);
        level.sendParticles(ParticleTypes.EXPLOSION, m.x, m.y + 1, m.z, 2, .4, .4, .4, 0);
        SpellKit.sound(level, m, SoundEvents.GENERIC_EXPLODE.value(), .8f, 1.2f);
        remove();
        siege.towers.remove(this);
        if (kind.present()) SiegeArms.unwrap(this);
        return true;
    }

    void remove() {
        if (gone) return;
        gone = true;
        undraw();
        for (var b : blocks()) {
            var state = siege.level.getBlockState(b);
            if (state.is(Blocks.BARRIER) || state.is(SiegeBody.BLOCK))
                siege.level.setBlock(b, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    void tick() {
        age++;
        if (kick > 0) kick--;
        if (second > 0) second--;
        if (leap != null && ++leapt > 12) leap = null;
        Vec3 m = middle();
        if (kind.solid() && health < kind.health(rank) * .5f && age % 8 == 0)
            siege.level.sendParticles(ParticleTypes.SMOKE, m.x, m.y + 1.8, m.z, 2, .3, .3, .3, .01);
        if (dark > 0) {
            dark--;
            if (age % 4 == 0) siege.level.sendParticles(ParticleTypes.WITCH, m.x, m.y + 1.6, m.z, 4, .4, .6, .4, 0);
        } else if (!spent()) SiegeArms.act(this);
        if (head != null || !gems.isEmpty()) pose();
    }

    // ---------------------------------------------------------------- aiming

    /** Whether a place lies in the slice it covers; what stands right at its feet always does. */
    boolean covers(Vec3 to) {
        if (kind.arc >= 360) return true;
        Vec3 d = to.subtract(foot).multiply(1, 0, 1);
        double len = d.length();
        return len < 1.6 || d.dot(front) / len >= Math.cos(Math.toRadians(kind.arc / 2.0));
    }

    /** The monster it would strike now: the one nearest the crystal, or the strongest for a Deadly Striker. */
    SiegeFoe seek(double range, boolean sees) {
        SiegeFoe best = null;
        double least = Double.MAX_VALUE;
        for (var f : siege.foes) {
            if (!f.target()
                    || Siege.flat(f.mob.position(), foot) > range + f.mob.getBbWidth() * .5
                    || !f.low(foot.y, range)
                    || !covers(f.mob.position())) continue;
            double go = kind == Kind.STRIKER ? -f.mob.getHealth() : f.toGo();
            if (go >= least) continue;
            if (sees && !siege.clear(muzzle(), SpellKit.chest(f.mob))) continue;
            least = go;
            best = f;
        }
        return best;
    }

    /** Turns to its target; true on the tick it strikes. */
    boolean ready(boolean sees) {
        if (wait > 0) wait--;
        if (mark == null || !mark.target() || age % 5 == 0) mark = seek(range(), sees);
        if (mark == null || !turn(SpellKit.chest(mark.mob)) || wait > 0) return false;
        wait = pause();
        kick = 8;
        return true;
    }

    /** Turns the head toward a point; true once it is on it. */
    private boolean turn(Vec3 to) {
        if (kind.head != AIM && kind.head != FIGURE) return true;
        Vec3 want = to.subtract(kind.head == AIM ? neck() : foot);
        if (kind.head == FIGURE) want = want.multiply(1, 0, 1);
        if (kind == Kind.MORTAR || kind == Kind.CANNON || kind == Kind.SLUDGE)
            want = want.multiply(1, 0, 1).add(0, want.horizontalDistance() * .55 + 1, 0);
        if (want.lengthSqr() < 1e-4) return true;
        want = want.normalize();
        Vec3 next = aim.lerp(want, .4);
        aim = next.lengthSqr() < 1e-4 ? want : next.normalize();
        return aim.dot(want) > .98;
    }
}
