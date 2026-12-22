package lightborn;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Display;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/**
 * A spell's piece that holds still is drawn holding still (owner, 2026-12-22: Fenrir's jaws, the Kraken's arms and the
 * rainbow "twitch like crazy"). A piece is turned a quarter, then told to keep that same pose every tick, as a running
 * spell does; what the client draws must stay on it. Before {@code DisplayHoldMixin} the client played the quarter turn
 * again from the start on every tick.
 */
public final class HeldPoseClientTest implements FabricClientGameTest {
    private static final Quaternionf START = new Quaternionf(), TURNED = new Quaternionf().rotationY(1.5f);

    @Override
    public void runTest(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            ctx.waitTicks(40);
            openField(ctx, sp);
            var piece = new AtomicReference<Display.ItemDisplay>();
            int id = sp.getServer().computeOnServer(s -> {
                var p = s.getPlayerList().getPlayers().getFirst();
                var d = SpellKit.effectItem(
                        p.level(), p.position().add(p.getLookAngle().scale(4)).add(0, 1, 0), Items.STICK, "sun_car");
                SpellKit.poseItem(d, new Quaternionf(START), 1, 1, 1);
                piece.set(d);
                return d.getId();
            });
            ctx.waitTicks(5);
            float worst = 0;
            for (int tick = 0; tick < 14; tick++) {
                sp.getServer().runOnServer(s -> SpellKit.poseItem(piece.get(), new Quaternionf(TURNED), 1, 1, 1));
                ctx.waitTick();
                if (tick < 4) continue; // the turn itself
                worst = Math.max(worst, ctx.computeOnClient(mc -> {
                    var d = (Display) mc.level.getEntity(id);
                    // At the start of a frame's tick, where a pose played over again shows in full.
                    var drawn = d.renderState().transformation().get(d.calculateInterpolationProgress(0));
                    d.calculateInterpolationProgress(1);
                    return new Quaternionf(drawn.leftRotation())
                            .difference(TURNED)
                            .angle();
                }));
            }
            sp.getServer().runOnServer(s -> SpellKit.drop(piece.get()));
            spells(ctx, sp);
            float off = Math.min(worst, (float) (Math.PI * 2 - worst));
            if (off > .01f)
                throw new AssertionError("A piece holding still is drawn " + Math.round(Math.toDegrees(off))
                        + " degrees off its pose: its last move is being played again every tick");
        }
    }

    /** A long floor in open sky, far from the starting hut: its walls stop the spells and its ward forbids them. */
    static void openField(ClientGameTestContext ctx, TestSingleplayerContext sp) {
        sp.getServer().runOnServer(s -> {
            var p = s.getPlayerList().getPlayers().getFirst();
            var level = s.overworld();
            var at = p.blockPosition().atY(180).offset(600, 0, 0);
            for (var pos : BlockPos.betweenClosed(at.offset(-20, -1, -14), at.offset(260, -1, 14)))
                level.setBlock(pos, Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
            p.teleportTo(level, at.getX() + .5, at.getY(), at.getZ() + .5, Set.of(), -90, 0, false);
        });
        ctx.waitTicks(60);
    }

    /**
     * The spells themselves, cast for real: a piece whose pose has not changed for four ticks has finished gliding, so it
     * must be drawn where it stands. A replayed move shows again every tick, so one slip alone is not counted: a server
     * that stalls hands over many moves at once, and the last of them is a real glide. Each spell must rest at least one piece, or the check saw nothing.
     */
    private static void spells(ClientGameTestContext ctx, TestSingleplayerContext sp) {
        ctx.getInput().lookAt(-90f, 12f);
        ctx.waitTicks(5);
        var wrong = new ArrayList<String>();
        for (var spell : List.of(
                Spell.FENRIR_BITE,
                Spell.KRAKEN_GRASP,
                Spell.BIFROST,
                Spell.HYDRA_BLOOM,
                Spell.TROJAN_HORSE,
                Spell.PANDORA_BOX,
                Spell.CORNUCOPIA,
                Spell.GORGON_AEGIS,
                Spell.ORB_OF_STORMS)) {
            sp.getServer().runOnServer(s -> {
                var p = s.getPlayerList().getPlayers().getFirst();
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.STARTER_STAFF));
                p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModItems.TOMES.get(spell)));
                // More than the bare hundred: Pandora's Box costs 110 (owner, 2026-12-22).
                p.getAttribute(ModAttributes.MAX_MANA).setBaseValue(150);
                Progression.setMana(p, 150);
                Spells.cast(p, p.getOffhandItem());
            });
            var stood = new HashMap<Integer, Matrix4f>();
            var rested = new HashMap<Integer, Integer>();
            var slipped = new HashMap<Integer, Integer>();
            int held = 0, slips = 0;
            for (int tick = 0; tick < 190; tick++) {
                ctx.waitTick();
                if (tick % 10 == 9
                        && sp.getServer()
                                .computeOnServer(
                                        s -> SpellShow.running(SpellShow.class).isEmpty())) break;
                int[] seen = ctx.computeOnClient(mc -> {
                    int still = 0, off = 0;
                    var now = new HashMap<Integer, Matrix4f>();
                    for (var e : mc.level.entitiesForRendering()) {
                        if (!(e instanceof Display d) || d.renderState() == null) continue;
                        var pose = d.renderState().transformation();
                        var goal = new Matrix4f(pose.get(1).getMatrix());
                        now.put(d.getId(), goal);
                        if (!goal.equals(stood.get(d.getId()), 1e-5f)) {
                            rested.remove(d.getId());
                            slipped.remove(d.getId());
                            continue;
                        }
                        if (rested.merge(d.getId(), 1, Integer::sum) < 4) continue;
                        still++;
                        var drawn =
                                pose.get(d.calculateInterpolationProgress(0)).getMatrix();
                        d.calculateInterpolationProgress(1);
                        if (goal.equals(drawn, .01f)) slipped.remove(d.getId());
                        else if (slipped.merge(d.getId(), 1, Integer::sum) > 1) off++;
                    }
                    stood.clear();
                    stood.putAll(now);
                    return new int[] {still, off};
                });
                held += seen[0];
                slips += seen[1];
            }
            System.out.println(
                    "LIGHTBORN CLIENT CHECK held pieces " + spell + ": " + held + " still, " + slips + " twitched");
            if (held == 0 || slips > 0) wrong.add(spell + " " + slips + " of " + held);
            sp.getServer().runOnServer(s -> SpellShow.clear());
            ctx.waitTicks(3);
        }
        if (!wrong.isEmpty()) throw new AssertionError("Pieces holding still were drawn twitching: " + wrong);
    }
}
