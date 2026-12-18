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

        /** How many degrees this body turned over its last tick (matching its rendered bodyRot). */
        default float bodyTurn() {
            Entity e = self();
            if (e instanceof net.minecraft.world.entity.LivingEntity le)
                return Mth.wrapDegrees(le.yBodyRot - le.yBodyRotO);
            return Mth.wrapDegrees(e.getYRot() - e.yRotO);
        }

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
        if (body.self().level() instanceof net.minecraft.server.level.ServerLevel sl) liftRisingRiders(sl, body);
    }

    /**
     * When a climbing world or Cosmic boss steps upward on the server, carry non-player entities (dropped items, mobs)
     * resting on its roof upward with it so the rising collision slab cannot swallow them and let them fall through.
     * Local players are handled separately on the client by {@link #ride(Player)}.
     */
    private static void liftRisingRiders(net.minecraft.server.level.ServerLevel level, Body body) {
        Entity boss = body.self();
        if (!boss.isAlive()) return;
        double dy = boss.getY() - boss.yo;
        if (dy <= 1e-4 || dy > 1.0) return;
        List<AABB> parts = body.bodyBoxes();
        if (parts.isEmpty()) return;
        double minX = Double.POSITIVE_INFINITY, minY = Double.POSITIVE_INFINITY, minZ = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;
        for (AABB part : parts) {
            minX = Math.min(minX, part.minX);
            minY = Math.min(minY, part.minY);
            minZ = Math.min(minZ, part.minZ);
            maxX = Math.max(maxX, part.maxX);
            maxY = Math.max(maxY, part.maxY);
            maxZ = Math.max(maxZ, part.maxZ);
        }
        AABB bounds = new AABB(minX, minY, minZ, maxX, maxY, maxZ);
        double maxLift = Math.max(0.85, dy + 0.5);
        for (Entity e : level.getEntities(
                boss, bounds, e -> e.isAlive() && !e.noPhysics && !(e instanceof Player) && !(e instanceof Body))) {
            if (e.getDeltaMovement().y > 0.1) continue;
            AABB box = e.getBoundingBox();
            double bestTop = Double.NEGATIVE_INFINITY;
            for (AABB part : parts) {
                if (!part.intersects(box) || part.minY >= box.minY) continue;
                double up = part.maxY - box.minY;
                if (up > 0 && up <= maxLift && part.maxY > bestTop) bestTop = part.maxY;
            }
            if (bestTop == Double.NEGATIVE_INFINITY) continue;
            e.setPos(e.getX(), bestTop + 0.005, e.getZ());
            var vel = e.getDeltaMovement();
            if (vel.y < 0) e.setDeltaMovement(vel.x, 0, vel.z);
            e.setOnGround(true);
        }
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
        return under(who, .3);
    }

    private static Body under(Entity who, double reachDown) {
        var list = side(who.level());
        if (list.isEmpty()) return null;
        AABB feet = who.getBoundingBox();
        AABB below = new AABB(feet.minX, feet.minY - reachDown, feet.minZ, feet.maxX, feet.minY + .1, feet.maxZ);
        for (Body body : list) {
            if (body.self().level() != who.level() || body.self().isRemoved()) continue;
            for (AABB part : body.bodyBoxes()) if (part.intersects(below) && part.maxY <= feet.minY + .45) return body;
        }
        return null;
    }

    private static Double supportY(Body body, AABB feet, double refY) {
        AABB probe =
                new AABB(feet.minX + .02, refY - .65, feet.minZ + .02, feet.maxX - .02, refY + .65, feet.maxZ - .02);
        double best = Double.NEGATIVE_INFINITY;
        for (AABB part : body.bodyBoxes()) {
            if (part.intersects(probe) && part.maxY <= refY + .65 && part.maxY >= refY - .65 && part.maxY > best)
                best = part.maxY;
        }
        return best == Double.NEGATIVE_INFINITY ? null : best;
    }

    private static int carriedTick = -1;
    private static Body carriedBy;

    /**
     * Client, at END_CLIENT_TICK (after both the boss and the player have ticked): moves a player riding a world boss
     * by the boss's exact step and body turn WITHOUT touching {@code player.xo/yo/zo/yRotO}, so render-frame
     * interpolation matches the boss and any built Living Fortress blocks with zero relative jitter.
     */
    public static void ride(Player player) {
        if (CLIENT.isEmpty() || player.noPhysics) return;
        CLIENT.removeIf(b -> b.self().isRemoved());
        boolean stick = player.onGround() || (carriedBy != null && player.getDeltaMovement().y <= .08);
        Body body = stick ? under(player, carriedBy != null ? .65 : .3) : null;
        if (body != null) {
            if (carriedBy != body || carriedTick != body.bodyTick()) {
                carriedBy = body;
                carriedTick = body.bodyTick();
                Vec3 now = player.position(), to = body.carried(now);
                double dx = to.x - now.x, dz = to.z - now.z;
                double nx = now.x + dx, nz = now.z + dz;
                Double floorY = supportY(body, player.getBoundingBox().move(dx, 0, dz), now.y);
                double dy = floorY != null ? floorY - now.y : to.y - now.y;
                double lenSq = dx * dx + dy * dy + dz * dz;
                if (lenSq > 1e-10 && lenSq < 4) {
                    AABB dest = player.getBoundingBox().move(dx, dy, dz);
                    // Preserve xo/yo/zo for exact partialTick interpolation and avoid passive walk-bobbing when clear.
                    if (player.level().noCollision(player, dest.deflate(1e-3))) {
                        player.setPos(nx, now.y + dy, nz);
                    } else {
                        player.move(MoverType.SHULKER, new Vec3(dx, dy, dz));
                    }
                    if (floorY != null && player.getDeltaMovement().y <= 0) {
                        player.setOnGround(true);
                        var vel = player.getDeltaMovement();
                        if (vel.y < 0) player.setDeltaMovement(vel.x, 0, vel.z);
                    }
                }
                float turn = body.bodyTurn();
                if (Math.abs(turn) > 1e-5f && Math.abs(turn) < 10) player.setYRot(player.getYRot() + turn);
            }
            return;
        }
        carriedBy = null;
        AABB box = player.getBoundingBox();
        for (Body b : CLIENT) {
            if (b.self().level() != player.level()) continue;
            for (AABB part : b.bodyBoxes()) {
                if (!part.intersects(box.deflate(.05))) continue;
                // If feet intersect the top surface (e.g. landing as the boss climbs a block), step cleanly onto it
                // instead of sinking in or shoving sideways.
                double up = part.maxY - box.minY;
                if (up > 0 && up <= .85) {
                    player.setPos(player.getX(), part.maxY + .005, player.getZ());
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
