package lightborn;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Ground a {@link WorldEvents world event} stands on for a while: every block it sets is written down with what was there
 * before, and all of it is given back when the event leaves. The debt is saved with the world, so a game that ends in the
 * middle pays it the next time it starts.
 */
final class Borrowed {
    private record Debt(List<Long> where, List<Integer> which, List<BlockState> palette) {
        static final Codec<Debt> CODEC = RecordCodecBuilder.create(i -> i.group(
                        Codec.LONG.listOf().fieldOf("where").forGetter(Debt::where),
                        Codec.INT.listOf().fieldOf("which").forGetter(Debt::which),
                        BlockState.CODEC.listOf().fieldOf("palette").forGetter(Debt::palette))
                .apply(i, Debt::new));
    }

    private static final AttachmentType<List<Debt>> DEBTS =
            AttachmentRegistry.create(ModItems.id("event_ground"), b -> b.persistent(Debt.CODEC.listOf()));

    static void init() {}

    private final ServerLevel level;
    private final Map<BlockPos, BlockState> old = new LinkedHashMap<>();
    private Debt debt;

    Borrowed(ServerLevel level) {
        this.level = level;
    }

    void set(BlockPos at, BlockState s) {
        old.putIfAbsent(at.immutable(), level.getBlockState(at));
        MythPlaces.set(level, at, s);
    }

    void set(BlockPos at, Block b) {
        set(at, b.defaultBlockState());
    }

    boolean holds(BlockPos at) {
        return old.containsKey(at);
    }

    int size() {
        return old.size();
    }

    /** Fences, panes and walls look round and join hands: done once, when everything stands. */
    void join() {
        for (var at : old.keySet()) {
            var s = level.getBlockState(at);
            if (s.isAir()) continue;
            var joined = Block.updateFromNeighbourShapes(s, level, at);
            if (joined != s && !joined.isAir()) MythPlaces.set(level, at, joined);
        }
    }

    /** Writes the debt into the world's own save. */
    void keep() {
        var palette = new ArrayList<BlockState>();
        var where = new ArrayList<Long>();
        var which = new ArrayList<Integer>();
        old.forEach((at, s) -> {
            int i = palette.indexOf(s);
            if (i < 0) {
                i = palette.size();
                palette.add(s);
            }
            where.add(at.asLong());
            which.add(i);
        });
        var all = new ArrayList<>(level.getAttachedOrElse(DEBTS, List.<Debt>of()));
        if (debt != null) all.remove(debt);
        debt = new Debt(List.copyOf(where), List.copyOf(which), List.copyOf(palette));
        all.add(debt);
        level.setAttached(DEBTS, List.copyOf(all));
    }

    /** Everything as it was, last set first. */
    void giveBack() {
        var all = new ArrayList<>(old.entrySet());
        for (int i = all.size() - 1; i >= 0; i--)
            MythPlaces.set(level, all.get(i).getKey(), all.get(i).getValue());
        old.clear();
        if (debt == null) return;
        var debts = new ArrayList<>(level.getAttachedOrElse(DEBTS, List.<Debt>of()));
        debts.remove(debt);
        if (debts.isEmpty()) level.removeAttached(DEBTS);
        else level.setAttached(DEBTS, List.copyOf(debts));
        debt = null;
    }

    /** After a crash: what an event of the last session never gave back. Called before any event of this one begins. */
    static int settle(ServerLevel level) {
        var debts = level.getAttachedOrElse(DEBTS, List.<Debt>of());
        int n = 0;
        for (var d : debts)
            for (int i = d.where.size() - 1; i >= 0; i--) {
                var at = BlockPos.of(d.where.get(i));
                level.getChunk(at.getX() >> 4, at.getZ() >> 4);
                MythPlaces.set(level, at, d.palette.get(d.which.get(i)));
                n++;
            }
        if (!debts.isEmpty()) level.removeAttached(DEBTS);
        return n;
    }
}
