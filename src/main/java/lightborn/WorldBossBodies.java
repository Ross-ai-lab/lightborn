package lightborn;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * World bosses are solid (owner, 2026-12-13: "you can't just pass through them ... its legs would block you ... you can
 * jump on top of him on his castle and you would not fall down"). A world boss lays out its body as boxes each tick
 * ({@link Body#bodyBoxes}); {@code WorldBossCollisionMixin} adds the ones in reach to every entity's collision check,
 * so players, mobs and dropped items walk into its legs and stand on its back. They are not entities of their own:
 * Minecraft only looks for colliding entities within two blocks of where a mover is, so a 13-block body piece would
 * leave holes to fall through. The client carries its own player along on a body it stands on and eases it out of a
 * leg that walks into it.
 */
public final class WorldBossBodies {
    private WorldBossBodies() {}

    /** A world boss whose body is solid. */
    public interface Body {
        /** Its body as world boxes, laid out for its current position and facing. */
        List<AABB> bodyBoxes();

        /** Where a point riding on it has moved to since its last tick (its step and its turn). */
        Vec3 carried(Vec3 point);

        /** The tick the boss last laid out its body, so a rider is carried once per step. */
        int bodyTick();

        /** Horizontal reach of its solid body from its centre, for collision culling (64 for world bosses, larger for Cosmic). */
        default double bodyRadius() {
            return 64;
        }

        Entity self();
    }

    /** The world bosses each side has loaded; each adds itself as it ticks and drops out once removed. */
    private static final List<Body> SERVER = new ArrayList<>(), CLIENT = new ArrayList<>();

    private static List<Body> side(Level level) {
        return level.isClientSide() ? CLIENT : SERVER;
    }

    static void tracked(Body body) {
        var list = side(body.self().level());
        if (!list.contains(body)) list.add(body);
    }

    /** Alive world and Cosmic bosses currently loaded in {@code level}. */
    static List<Body> live(Level level) {
        var list = side(level);
        if (list.isEmpty()) return List.of();
        list.removeIf(b -> b.self().isRemoved());
        var out = new ArrayList<Body>(list.size());
        for (Body b : list) if (b.self().level() == level && b.self().isAlive()) out.add(b);
        return out;
    }

    /**
     * Shortest hit distance from {@code eye} along the ray to {@code end} against a colossus's entity hitbox or any of
     * its solid body boxes (inflated slightly for comfortable spell aim), or {@code Double.POSITIVE_INFINITY} on miss.
     */
    static double clipBody(Body body, Vec3 eye, Vec3 end) {
        double best = clipBox(body.self().getBoundingBox().inflate(1.2), eye, end);
        for (AABB part : body.bodyBoxes()) best = Math.min(best, clipBox(part.inflate(1.2), eye, end));
        return best;
    }

    private static double clipBox(AABB box, Vec3 eye, Vec3 end) {
        if (box.contains(eye)) return 0;
        return box.clip(eye, end).map(hit -> hit.distanceTo(eye)).orElse(Double.POSITIVE_INFINITY);
    }

    /**
     * Tiles a rectangular platform {@code [x0..x1] x [z0..z1]} at height {@code [bottom..top]} into square collision
     * entries {@code {cx, cz, bottom, top, size}} whose union covers the whole rectangle without hollow edges.
     */
    static void tileRect(List<float[]> out, float x0, float x1, float z0, float z1, float bottom, float top) {
        float w = Math.abs(x1 - x0), d = Math.abs(z1 - z0);
        float minX = Math.min(x0, x1), minZ = Math.min(z0, z1);
        float size = Math.min(w, d);
        if (size <= 0.01f) return;
        int nx = Math.max(1, (int) Math.ceil(w / size));
        int nz = Math.max(1, (int) Math.ceil(d / size));
        for (int ix = 0; ix < nx; ix++) {
            float cx = nx == 1 ? minX + w / 2f : minX + size / 2f + (w - size) * ix / (nx - 1f);
            for (int iz = 0; iz < nz; iz++) {
                float cz = nz == 1 ? minZ + d / 2f : minZ + size / 2f + (d - size) * iz / (nz - 1f);
                out.add(new float[] {cx, cz, bottom, top, size});
            }
        }
    }

    /** The boxes of every world boss near {@code box} in {@code level} that {@code mover} would run into. */
    public static List<VoxelShape> collisions(Level level, Entity mover, AABB box, List<VoxelShape> shapes) {
        var list = side(level);
        if (list.isEmpty()) return shapes;
        list.removeIf(b -> b.self().isRemoved());
        List<VoxelShape> out = null;
        for (Body body : list) {
            Entity boss = body.self();
            if (boss == mover || boss.level() != level || mover != null && mover.noPhysics) continue;
            double reach = body.bodyRadius();
            if (Math.abs(boss.getX() - box.getCenter().x) > reach || Math.abs(boss.getZ() - box.getCenter().z) > reach)
                continue;
            for (AABB part : body.bodyBoxes()) {
                if (!part.intersects(box)) continue;
                if (out == null) out = new ArrayList<>(shapes);
                out.add(Shapes.create(part));
            }
        }
        return out == null ? shapes : out;
    }

    /** True when {@code box} touches no world boss's body (the self-test's probe). */
    static boolean clear(Level level, AABB box) {
        return collisions(level, null, box, List.of()).isEmpty();
    }

    /** The world boss whose back {@code who} stands on, or null. */
    public static Body under(Entity who) {
        var list = side(who.level());
        if (list.isEmpty()) return null;
        AABB feet = who.getBoundingBox();
        AABB below = new AABB(feet.minX, feet.minY - .3, feet.minZ, feet.maxX, feet.minY + .05, feet.maxZ);
        for (Body body : list) {
            if (body.self().level() != who.level() || body.self().isRemoved()) continue;
            for (AABB part : body.bodyBoxes()) if (part.intersects(below) && part.maxY <= feet.minY + .35) return body;
        }
        return null;
    }

    private static int carriedTick = -1;
    private static Body carriedBy;

    /**
     * Client, once a tick before the player moves: a player standing on a world boss rides its last step and turn, and
     * one a leg has walked into is eased out of it the shortest way.
     */
    public static void ride(Player player) {
        if (CLIENT.isEmpty() || player.noPhysics) return;
        CLIENT.removeIf(b -> b.self().isRemoved());
        Body body = player.onGround() ? under(player) : null;
        if (body != null && (carriedBy != body || carriedTick != body.bodyTick())) {
            carriedBy = body;
            carriedTick = body.bodyTick();
            Vec3 now = player.position(), to = body.carried(now);
            Vec3 step = to.subtract(now);
            if (step.lengthSqr() > 1e-8 && step.lengthSqr() < 4) player.move(MoverType.SHULKER, step);
            float turn = Mth.wrapDegrees(body.self().getYRot() - body.self().yRotO);
            if (Math.abs(turn) < 10) player.setYRot(player.getYRot() + turn);
            return;
        }
        AABB box = player.getBoundingBox();
        for (Body b : CLIENT) {
            if (b.self().level() != player.level()) continue;
            for (AABB part : b.bodyBoxes()) {
                if (!part.intersects(box.deflate(.05))) continue;
                // If feet intersect the top surface (e.g. landing as the boss climbs a block), step cleanly onto it
                // instead of sinking in or shoving sideways.
                double up = part.maxY - box.minY;
                if (up > 0 && up <= .85) {
                    player.move(MoverType.SHULKER, new Vec3(0, up + .01, 0));
                    return;
                }
                double east = part.maxX - box.minX, west = box.maxX - part.minX;
                double south = part.maxZ - box.minZ, north = box.maxZ - part.minZ;
                double least = Math.min(Math.min(east, west), Math.min(south, north));
                if (least > 3) continue; // deep inside: not a leg stepping onto it, leave it be
                Vec3 out = least == east
                        ? new Vec3(east + .02, 0, 0)
                        : least == west
                                ? new Vec3(-west - .02, 0, 0)
                                : least == south ? new Vec3(0, 0, south + .02) : new Vec3(0, 0, -north - .02);
                player.move(MoverType.SHULKER, out.scale(.5));
                return;
            }
        }
    }
}
