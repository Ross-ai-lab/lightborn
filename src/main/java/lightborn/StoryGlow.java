package lightborn;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

/** Temporary world light for magic, with chunk records to clean up lights after a restart. */
final class StoryGlow {
    static void init() {}

    private static final AttachmentType<List<CollectionLight.Placed>> SAVED = AttachmentRegistry.create(
            ModItems.id("staff_impact_lights"), b -> b.persistent(CollectionLight.Placed.CODEC.listOf()));

    private record Site(ServerLevel level, BlockPos pos) {}

    private record Glow(int strength, long expires) {}

    private static final Map<Site, Glow> LIVE = new HashMap<>();

    static void place(ServerLevel level, BlockPos at) {
        place(level, at, 15, 60);
    }

    /** Sample moving cast effects every few ticks. Each light fades shortly after the effect passes. */
    static void projectile(ServerLevel level, Vec3 position, int age) {
        if (Math.floorMod(age, 3) == 1) near(level, position, 13, 6);
    }

    /** A brief flash along a resolved beam, travelling through the route it already reached. */
    static void beam(ServerLevel level, Vec3 from, Vec3 to) {
        int sections = Math.max(1, (int) Math.ceil(from.distanceTo(to) / 6));
        for (int i = 1; i <= sections; i++) near(level, from.lerp(to, (double) i / sections), 13, 6);
    }

    static void near(ServerLevel level, Vec3 position, int strength, int ticks) {
        var at = BlockPos.containing(position);
        if (place(level, at, strength, ticks)) return;
        for (var face : net.minecraft.core.Direction.values())
            if (place(level, at.relative(face), strength, ticks)) return;
    }

    static boolean owns(ServerLevel level, BlockPos at, BlockState state) {
        if (!state.is(Blocks.LIGHT)) return false;
        var glow = LIVE.get(new Site(level, at));
        return glow != null && state.getValue(LightBlock.LEVEL) == glow.strength;
    }

    static boolean place(ServerLevel level, BlockPos at, int strength, int ticks) {
        if (!level.hasChunkAt(at)) return false;
        var site = new Site(level, at.immutable());
        var before = level.getBlockState(at);
        var old = LIVE.get(site);
        boolean extending = old != null && before.is(Blocks.LIGHT) && before.getValue(LightBlock.LEVEL) == old.strength;
        if (extending) {
            strength = Math.max(strength, old.strength);
        } else if (!before.isAir()) {
            return false;
        } else {
            var chunk = level.getChunkAt(at);
            var records = new ArrayList<>(chunk.getAttachedOrElse(SAVED, List.of()));
            records.removeIf(r -> r.pos().equals(site.pos));
            records.add(new CollectionLight.Placed(site.pos, before));
            chunk.setAttached(SAVED, List.copyOf(records));
        }
        long expiry = Math.max(Scheduler.now() + ticks, old == null ? 0 : old.expires);
        var glow = new Glow(strength, expiry);
        if (extending && glow.equals(old)) return true;
        LIVE.put(site, glow);
        if (!extending || strength != old.strength)
            level.setBlockAndUpdate(at, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, strength));
        if (old == null) Scheduler.later(ticks, () -> expire(site));
        return true;
    }

    private static void expire(Site site) {
        var glow = LIVE.get(site);
        if (glow == null) return;
        long left = glow.expires - Scheduler.now();
        if (left > 0) Scheduler.later((int) left, () -> expire(site));
        else remove(site);
    }

    private static void remove(Site site) {
        var glow = LIVE.remove(site);
        if (!site.level.hasChunkAt(site.pos)) return;
        var chunk = site.level.getChunkAt(site.pos);
        var entries = chunk.getAttachedOrElse(SAVED, List.of());
        var current = site.level.getBlockState(site.pos);
        if (current.is(Blocks.LIGHT) && current.getValue(LightBlock.LEVEL) == glow.strength)
            for (var record : entries)
                if (record.pos().equals(site.pos)) site.level.setBlockAndUpdate(site.pos, record.original());
        chunk.setAttached(
                SAVED,
                entries.stream()
                        .filter(record -> !record.pos().equals(site.pos))
                        .toList());
    }

    static void loaded(ServerLevel level, LevelChunk chunk) {
        var keep = new ArrayList<CollectionLight.Placed>();
        for (var record : chunk.getAttachedOrElse(SAVED, List.of())) {
            if (LIVE.containsKey(new Site(level, record.pos()))) {
                keep.add(record);
                continue;
            }
            var block = chunk.getBlockState(record.pos());
            if (block.is(Blocks.LIGHT) && block.getValue(LightBlock.LEVEL) >= 12) {
                chunk.setBlockState(record.pos(), record.original(), 0);
                level.getChunkSource().getLightEngine().checkBlock(record.pos());
            }
        }
        chunk.setAttached(SAVED, List.copyOf(keep));
    }

    static void clear() {
        for (var site : List.copyOf(LIVE.keySet())) remove(site);
    }
}
