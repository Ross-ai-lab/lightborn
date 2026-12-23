package lightborn;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;

/**
 * The places a {@link Siege} can be played in (owner, 2026-12-23: "make it different theme each time: caves, flying"),
 * each with its own roads: {@link Castle} builds the chosen one on the same ground. All keep the players' base in the
 * south and use the same two heights, the roads at 0 and the terrace six blocks up.
 */
public enum CastleMap {
    CASTLE(
            "Ruined Castle",
            "Three roads to the crystal.",
            "Classic: a mix of long and short towers works.",
            0xFFB58CFF,
            .85,
            new Vec3(.5, 0, 22.5),
            List.of(
                    new Lane("north", 0, -49, 0, -30, -16, -30, -16, -12, 0, -12, 0, 22),
                    new Lane("west", -49, -6, -34, -6, -34, 10, -22, 10, -22, 22, 0, 22),
                    new Lane("east", 49, -6, 34, -6, 34, 10, 22, 10, 22, 22, 0, 22)),
            List.of(
                    new Flight(0, 34, Direction.SOUTH, 3),
                    new Flight(-29, -5, Direction.EAST, 1),
                    new Flight(29, -5, Direction.WEST, 1),
                    new Flight(-11, -20, Direction.EAST, 1),
                    new Flight(5, -42, Direction.EAST, 1)),
            List.of(
                    new Bridge(0, -37, true),
                    new Bridge(0, 2, true),
                    new Bridge(-34, 3, true),
                    new Bridge(34, 3, true),
                    new Bridge(-15, 22, false),
                    new Bridge(15, 22, false)),
            new BlockPos(3, 0, 3)),
    CAVE(
            "Crystal Cave",
            "Two long roads that cross once.",
            "Stalactites fall on the monsters. Hold the crossing.",
            0xFF5FE3DA,
            1.2,
            new Vec3(.5, 0, 22.5),
            List.of(
                    new Lane("west", -49, -30, -14, -30, -14, -16, 0, -16, 0, -2, 34, -2, 34, 22, 0, 22),
                    new Lane("east", 49, -30, 14, -30, 14, -16, 0, -16, 0, -2, -34, -2, -34, 22, 0, 22)),
            List.of(
                    new Flight(0, 34, Direction.SOUTH, 3),
                    new Flight(-9, -23, Direction.EAST, 1),
                    new Flight(9, -23, Direction.WEST, 1),
                    new Flight(16, 3, Direction.SOUTH, 1),
                    new Flight(-16, 3, Direction.SOUTH, 1)),
            List.of(
                    new Bridge(0, -9, true),
                    new Bridge(34, 10, true),
                    new Bridge(-34, 10, true),
                    new Bridge(20, 22, false),
                    new Bridge(-20, 22, false),
                    new Bridge(28, -30, false),
                    new Bridge(-28, -30, false)),
            new BlockPos(0, 0, -5)),
    SKY(
            "Sky Islands",
            "Four short roads, the crystal in the middle.",
            "Knock monsters off the edge: the fall hurts them.",
            0xFF8AD8FF,
            .68,
            new Vec3(.5, 0, .5),
            List.of(
                    new Lane("north-west", -24, -49, -24, -24, 0, -24, 0, 0),
                    new Lane("west", -49, 20, -24, 20, -24, 0, 0, 0),
                    new Lane("east", 49, 20, 24, 20, 24, 0, 0, 0),
                    new Lane("north-east", 24, -49, 24, -24, 0, -24, 0, 0)),
            List.of(
                    new Flight(0, 12, Direction.SOUTH, 3),
                    new Flight(-19, -37, Direction.EAST, 1),
                    new Flight(19, -37, Direction.WEST, 1),
                    new Flight(-34, 25, Direction.SOUTH, 1),
                    new Flight(34, 25, Direction.SOUTH, 1)),
            List.of(
                    new Bridge(0, -16, true),
                    new Bridge(-24, -31, true),
                    new Bridge(24, -31, true),
                    new Bridge(-24, 10, true),
                    new Bridge(24, 10, true),
                    new Bridge(-16, 0, false),
                    new Bridge(16, 0, false)),
            new BlockPos(3, 0, -20)),
    SEA(
            "Sunken City",
            "One very long road, and everyone comes along it.",
            "Every now and then a wave slows them all.",
            0xFF4F9BFF,
            1.45,
            new Vec3(.5, 0, 22.5),
            List.of(new Lane("west", -49, -30, 34, -30, 34, -14, -34, -14, -34, 22, 0, 22)),
            List.of(
                    new Flight(0, 34, Direction.SOUTH, 3),
                    new Flight(-10, -35, Direction.NORTH, 1),
                    new Flight(8, -9, Direction.SOUTH, 1),
                    new Flight(-29, 6, Direction.EAST, 1)),
            List.of(
                    new Bridge(6, -30, false),
                    new Bridge(-22, -30, false),
                    new Bridge(-14, -14, false),
                    new Bridge(20, -14, false),
                    new Bridge(-34, 0, true),
                    new Bridge(-20, 22, false)),
            new BlockPos(-8, 0, -14));

    /** A road: its gate and its corners, the last one the crystal. */
    public static final class Lane {
        public final String name;
        final int[] at;

        Lane(String name, int... at) {
            this.name = name;
            this.at = at;
        }

        public int corners() {
            return at.length / 2;
        }

        public int x(int i) {
            return at[i * 2];
        }

        public int z(int i) {
            return at[i * 2 + 1];
        }

        Vec3 corner(int i) {
            return new Vec3(at[i * 2] + .5, 0, at[i * 2 + 1] + .5);
        }

        /** Out of the gate, along the first stretch. */
        Direction in() {
            return Direction.getNearest(at[2] - at[0], 0, at[3] - at[1], Direction.SOUTH);
        }

        /** Over the inside of the gate, where the next wave is announced. */
        Vec3 sign() {
            var d = in();
            return corner(0).add(d.getStepX() * 8, 11.5, d.getStepZ() * 8);
        }
    }

    /** A flight of six steps out of a lane: its first step, the way it climbs and half its width. */
    record Flight(int x, int z, Direction way, int half) {
        /** Which step a column is, 0 to 5, or -1. */
        int step(int px, int pz) {
            int along = (px - x) * way.getStepX() + (pz - z) * way.getStepZ();
            int off = Math.abs(way.getStepX() != 0 ? pz - z : px - x);
            return along >= 0 && along < Castle.TOP && off <= half ? along : -1;
        }
    }

    /** A bridge over a lane: its middle, and whether it is walked along x. */
    record Bridge(int x, int z, boolean alongX) {}

    public final String label, words, tip;
    /** Its colour in the menu. */
    public final int hue;
    /** Monster health here, so a long road and a short one ask about the same of the towers. */
    final double tough;

    final Vec3 crystal;
    public final List<Lane> lanes;
    final List<Flight> flights;
    final List<Bridge> bridges;
    /** Where chests of Light stand after a wave: two by the crystal, one by the books, one down a road. */
    final List<BlockPos> chests;
    /** Its own air: the sky, the fog and what drifts in it. */
    final ResourceKey<Biome> biome;

    CastleMap(
            String label,
            String words,
            String tip,
            int hue,
            double tough,
            Vec3 crystal,
            List<Lane> lanes,
            List<Flight> flights,
            List<Bridge> bridges,
            BlockPos far) {
        this.label = label;
        this.words = words;
        this.tip = tip;
        this.hue = hue;
        this.tough = tough;
        this.crystal = crystal;
        this.lanes = lanes;
        this.flights = flights;
        this.bridges = bridges;
        int cz = (int) Math.floor(crystal.z);
        this.chests =
                List.of(new BlockPos(-7, 0, cz - 6), new BlockPos(7, 0, cz - 6), new BlockPos(6, Castle.TOP, 38), far);
        this.biome = ResourceKey.create(
                Registries.BIOME,
                ModItems.id(name().equals("CASTLE") ? "crystal_castle" : "castle_" + name().toLowerCase()));
    }

    /** Where the crystal lies, for the little map in the menu. */
    public int crystalX() {
        return (int) Math.floor(crystal.x);
    }

    public int crystalZ() {
        return (int) Math.floor(crystal.z);
    }

    static CastleMap named(String name) {
        for (var m : values()) if (m.name().equals(name)) return m;
        return CASTLE;
    }
}
