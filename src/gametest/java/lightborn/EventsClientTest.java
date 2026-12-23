package lightborn;

import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/**
 * The world events as a player meets them (2026-12-23): the pirate ship is boarded by its anchor and won, the circus is
 * played for gold in both acts, a parrot brings the first of three maps and each is dug up. After each the world must be
 * block for block what it was.
 */
public final class EventsClientTest implements FabricClientGameTest {
    private static void require(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    private static ServerPlayer player(net.minecraft.server.MinecraftServer s) {
        return s.getPlayerList().getPlayers().getFirst();
    }

    private static void stand(
            TestSingleplayerContext sp, ClientGameTestContext ctx, GameType mode, Vec3 at, float yaw, float pitch) {
        sp.getServer().runOnServer(s -> {
            var p = player(s);
            p.setGameMode(mode);
            p.teleportTo(s.overworld(), at.x, at.y, at.z, Set.of(), yaw, pitch, false);
            p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 12000, 4, false, false, false));
        });
        ctx.waitTicks(3);
        ctx.getInput().lookAt(yaw, pitch);
        ctx.waitTicks(2);
    }

    private static void shot(TestSingleplayerContext sp, ClientGameTestContext ctx, Vec3 at, Vec3 to, String name) {
        Vec3 d = to.subtract(at.add(0, 1.62, 0));
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)),
                pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
        stand(sp, ctx, GameType.SPECTATOR, at, yaw, pitch);
        ctx.waitTicks(25);
        ctx.takeScreenshot("event_" + name);
    }

    /** Every block of a box, to be the same again afterwards. */
    private static java.util.Map<BlockPos, net.minecraft.world.level.block.state.BlockState> print(
            net.minecraft.server.MinecraftServer s, BlockPos at, int r, int down, int up) {
        var all = new java.util.HashMap<BlockPos, net.minecraft.world.level.block.state.BlockState>();
        for (var q : BlockPos.betweenClosed(at.offset(-r, -down, -r), at.offset(r, up, r)))
            all.put(q.immutable(), s.overworld().getBlockState(q));
        return all;
    }

    /** What is not as it was. Grass that crept over bared earth meanwhile, or paled under a roof, is the world's own doing. */
    private static int changed(
            net.minecraft.server.MinecraftServer s,
            java.util.Map<BlockPos, net.minecraft.world.level.block.state.BlockState> before) {
        int n = 0;
        for (var e : before.entrySet()) {
            var now = s.overworld().getBlockState(e.getKey());
            var was = e.getValue();
            if (now == was
                    || now.is(net.minecraft.tags.BlockTags.DIRT) && was.is(net.minecraft.tags.BlockTags.DIRT)
                    || now.is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK)
                            && !was.isAir()
                            && was.is(net.minecraft.world.level.block.Blocks.DIRT)
                    || was.is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK)
                            && (now.is(was.getBlock()) || now.is(net.minecraft.world.level.block.Blocks.DIRT)))
                continue;
            if (n++ < 12)
                Lightborn.LOG.info(
                        "EVENT changed at {}: {} is now {}", e.getKey().toShortString(), was, now);
        }
        return n;
    }

    @Override
    public void runTest(ClientGameTestContext ctx) {
        ctx.getInput().resizeWindow(1920, 919);
        String only = System.getenv("LIGHTBORN_EVENT"); // Some alone, while working on them.
        try (TestSingleplayerContext sp = ctx.worldBuilder()
                .setUseConsistentSettings(false)
                .adjustSettings(s -> {
                    s.setSeed("lightborn");
                    s.setAllowCommands(true);
                })
                .create()) {
            ctx.waitTicks(100);
            sp.getServer().runCommand("time set 1000");
            sp.getServer().runCommand("weather clear 100000");
            if (only == null || only.contains("pirates")) pirates(sp, ctx);
            if (only == null || only.contains("circus")) circus(sp, ctx);
            if (only == null || only.contains("treasure")) treasure(sp, ctx);
            if (only != null && only.contains("places")) places(sp, ctx);
        }
    }

    private static BlockPos meet(TestSingleplayerContext sp, ClientGameTestContext ctx, WorldEvents.Kind kind) {
        BlockPos at = null;
        for (int i = 0; i < 12 && at == null; i++) {
            int x = i * 160;
            Vec3 on = sp.getServer().computeOnServer(s -> {
                s.overworld().getChunk(x >> 4, 0);
                return Vec3.atBottomCenterOf(
                        TreasureHunt.top(s.overworld(), x, 0).above());
            });
            stand(sp, ctx, GameType.SURVIVAL, on, 0, 0);
            ctx.waitTicks(120);
            at = sp.getServer()
                    .computeOnServer(s -> kind == WorldEvents.Kind.PIRATES
                            ? SkyPirates.find(s.overworld(), player(s))
                            : Circus.find(s.overworld(), player(s)));
        }
        require(at != null, "No room for " + kind + " in two thousand blocks of land");
        return at;
    }

    private static void pirates(TestSingleplayerContext sp, ClientGameTestContext ctx) {
        BlockPos at = meet(sp, ctx, WorldEvents.Kind.PIRATES);
        var before = sp.getServer().computeOnServer(s -> print(s, at, 28, 10, 32));
        stand(sp, ctx, GameType.SPECTATOR, Vec3.atCenterOf(at).add(0, -6, 38), 180, -10);
        long ms = sp.getServer().computeOnServer(s -> {
            WorldEvents.begin(WorldEvents.Kind.PIRATES, s.overworld(), at);
            long from = System.nanoTime();
            MythPlaces.finish();
            return (System.nanoTime() - from) / 1_000_000;
        });
        ctx.waitTicks(110);
        Lightborn.LOG.info(
                "EVENT the ship of {} blocks stands after {} ms",
                sp.getServer().computeOnServer(s -> WorldEvents.now.ground.size()),
                ms);
        var ship = sp.getServer().computeOnServer(s -> (SkyPirates) WorldEvents.now);
        Vec3 c = Vec3.atCenterOf(at);
        shot(sp, ctx, ship.at(20, 4, 34), c.add(0, 8, 0), "ship_side");
        shot(sp, ctx, ship.at(38, 10, -20), c.add(0, 8, 0), "ship_bow");
        shot(sp, ctx, ship.at(-30, 14, 18), ship.at(-6, 6, 0), "ship_stern");
        shot(sp, ctx, ship.at(-4, 5, 0), ship.at(14, 6, 0), "ship_deck");
        shot(sp, ctx, ship.hook().add(9, 1, 9), ship.hook().add(0, 8, 0), "ship_anchor");

        // Up the anchor, and the first watch comes.
        stand(sp, ctx, GameType.SURVIVAL, ship.hook().add(1.4, .2, 0), 0, 0);
        double top = -99;
        for (int i = 0; i < 20 && ship.stage == 0; i++) {
            ctx.waitTicks(10);
            top = Math.max(top, sp.getServer().computeOnServer(s -> player(s).getY()) - at.getY());
        }
        ctx.waitTicks(20);
        ctx.takeScreenshot("event_ship_watch");
        double on = sp.getServer().computeOnServer(s -> player(s).getY()) - at.getY();
        require(
                ship.stage == 1 && ship.crew().size() == 5,
                "The anchor carries to " + top + ", stage " + ship.stage + ", crew "
                        + ship.crew().size());
        Lightborn.LOG.info("EVENT hauled up to {} above the deck, stands at {}", top, on);
        parade(sp, ctx, ship, "crew");
        for (int k = 0; k < 2; k++) {
            sp.getServer().runOnServer(s -> {
                for (var m : java.util.List.copyOf(ship.crew()))
                    m.hurtServer(s.overworld(), s.overworld().damageSources().playerAttack(player(s)), 10000);
            });
            ctx.waitTicks(30);
        }
        ctx.waitTicks(20);
        require(ship.stage == 3 && ship.master() != null, "The Captain does not come out: stage " + ship.stage);
        stand(sp, ctx, GameType.SURVIVAL, ship.at(4, 1.1, 0), 0, 0);
        ctx.waitTicks(20);
        parade(sp, ctx, ship, "captain_close");
        Vec3 him = sp.getServer().computeOnServer(s -> ship.master().position());
        Vec3 me = ctx.computeOnClient(mc -> mc.player.getEyePosition());
        ctx.getInput().lookAt((float) Math.toDegrees(Math.atan2(-(him.x - me.x), him.z - me.z)), 4f);
        ctx.waitTicks(4);
        ctx.takeScreenshot("event_ship_captain");
        float full = ctx.computeOnClient(mc -> mc.player.getHealth());
        for (int i = 0; i < 6; i++) {
            ctx.waitTicks(40);
            if (i == 2 || i == 4) ctx.takeScreenshot("event_ship_fight_" + i);
        }
        boolean still = sp.getServer().computeOnServer(s -> ship.aboard(player(s)));
        Lightborn.LOG.info(
                "EVENT after 12 s with the Captain: aboard {}, his health {}",
                still,
                sp.getServer().computeOnServer(s -> ship.master().getHealth()));
        sp.getServer()
                .runOnServer(s -> ship.master()
                        .hurtServer(s.overworld(), s.overworld().damageSources().playerAttack(player(s)), 10000));
        ctx.waitTicks(30);
        stand(sp, ctx, GameType.SURVIVAL, ship.at(-10.5, 1.1, 0), 0, 0);
        Vec3 box = ship.at(-14, 1.6, 0), eye = ctx.computeOnClient(mc -> mc.player.getEyePosition());
        ctx.getInput().lookAt((float) Math.toDegrees(Math.atan2(-(box.x - eye.x), box.z - eye.z)), 14f);
        ctx.waitTicks(10);
        ctx.takeScreenshot("event_ship_cabin");
        stand(sp, ctx, GameType.SURVIVAL, ship.at(-12.6, 1.1, 0), 0, 0);
        ctx.waitTicks(120);
        ctx.takeScreenshot("event_ship_treasure");
        boolean[] got = sp.getServer().computeOnServer(s -> new boolean[] {
            Relics.carries(player(s), EventLoot.COMPASS),
            Relics.carries(player(s), net.minecraft.world.item.Items.FILLED_MAP),
            EventLoot.point(player(s)) != null
        });
        require(
                ship.stage == 5 && got[0] && got[1] && got[2],
                "The Captain's chest: stage " + ship.stage + ", compass " + got[0] + ", map " + got[1] + ", needle "
                        + got[2]);
        // Over the rail: a cloud catches them.
        stand(sp, ctx, GameType.SURVIVAL, ship.at(0, 2, 19), 0, 30);
        sp.getServer().runOnServer(s -> player(s).removeAllEffects());
        ctx.waitTicks(40);
        boolean caught = sp.getServer().computeOnServer(s -> player(s).hasEffect(MobEffects.SLOW_FALLING));
        long gone = sp.getServer().computeOnServer(s -> {
            long from = System.nanoTime();
            WorldEvents.end();
            return (System.nanoTime() - from) / 1_000_000;
        });
        ctx.waitTicks(20);
        int after = sp.getServer().computeOnServer(s -> changed(s, before));
        Lightborn.LOG.info(
                "EVENT the ship left in {} ms, the sky as it was {}, a cloud caught the fallen {}",
                gone,
                after == 0,
                caught);
        require(
                after == 0 && caught,
                "The ship left something behind, or let somebody fall: " + (after == 0) + ", " + caught);
    }

    /** The crew in a row before the camera, held still for one picture. */
    private static void parade(TestSingleplayerContext sp, ClientGameTestContext ctx, SkyPirates ship, String name) {
        Vec3 eye = ship.at(6, 1.1, 0),
                row = ship.at(2.6, 1.05, 0),
                side = ship.at(2.6, 1.05, 1.5).subtract(row);
        float back = (float) Math.toDegrees(Math.atan2(-(eye.x - row.x), eye.z - row.z));
        sp.getServer().runOnServer(s -> {
            int i = 0;
            for (var m : ship.crew()) {
                Vec3 at = row.add(side.scale(i - (ship.crew().size() - 1) / 2.0));
                i++;
                m.setNoAi(true);
                m.snapTo(at.x, at.y, at.z, back, 0);
                m.setYHeadRot(back);
                m.setYBodyRot(back);
            }
        });
        stand(sp, ctx, GameType.SPECTATOR, eye, back + 180, 6);
        ctx.waitTicks(20);
        ctx.takeScreenshot("event_ship_" + name);
        sp.getServer().runOnServer(s -> ship.crew().forEach(m -> m.setNoAi(false)));
        stand(sp, ctx, GameType.SURVIVAL, eye, back + 180, 6);
        ctx.waitTicks(4);
    }

    private static void circus(TestSingleplayerContext sp, ClientGameTestContext ctx) {
        BlockPos at = meet(sp, ctx, WorldEvents.Kind.CIRCUS);
        var before = sp.getServer().computeOnServer(s -> print(s, at, 26, 12, 26));
        stand(sp, ctx, GameType.SPECTATOR, Vec3.atCenterOf(at).add(0, 12, 38), 180, 14);
        long ms = sp.getServer().computeOnServer(s -> {
            WorldEvents.begin(WorldEvents.Kind.CIRCUS, s.overworld(), at);
            long from = System.nanoTime();
            MythPlaces.finish();
            return (System.nanoTime() - from) / 1_000_000;
        });
        ctx.waitTicks(40);
        Lightborn.LOG.info(
                "EVENT the circus of {} blocks stands after {} ms",
                sp.getServer().computeOnServer(s -> WorldEvents.now.ground.size()),
                ms);
        var tent = sp.getServer().computeOnServer(s -> (Circus) WorldEvents.now);
        Vec3 c = Vec3.atBottomCenterOf(at);
        shot(sp, ctx, c.add(10, 9, 38), c.add(-2, 6, 0), "circus_outside");
        shot(sp, ctx, c.add(0, 1.2, 9), c.add(0, 4, -4), "circus_inside");
        shot(sp, ctx, c.add(-24, 4, 24), tent.gun(), "circus_cannon");
        shot(sp, ctx, c.add(1.4, .4, -.2), c.add(0, 1.5, -3), "circus_master");

        if (System.getenv("LIGHTBORN_EVENT") != null
                && System.getenv("LIGHTBORN_EVENT").contains("look")) {
            sp.getServer().runOnServer(s -> WorldEvents.end());
            return;
        }
        stand(sp, ctx, GameType.SURVIVAL, c.add(0, .1, 5), 180, -8);
        ctx.waitTicks(20);
        ctx.getInput().holdKeyFor(o -> o.keyShift, 6);
        ctx.waitTicks(130);
        ctx.takeScreenshot("event_circus_balloons");
        int seen = sp.getServer().computeOnServer(s -> tent.balloons().size());
        require(seen >= 2, "Only " + seen + " balloons are up");
        // One by an arrow's blow, the rest as fast as a good shot.
        for (int i = 0; i < 40; i++) {
            sp.getServer()
                    .runOnServer(s -> tent.balloons().keySet().stream()
                            .filter(net.minecraft.world.entity.LivingEntity::isAlive)
                            .findFirst()
                            .ifPresent(b -> Spells.hit(player(s), b, 3)));
            ctx.waitTicks(15);
        }
        ctx.waitTicks(30);
        int[] first = sp.getServer().computeOnServer(s -> tent.medals(player(s)));
        ctx.takeScreenshot("event_circus_gold");
        require(first[0] == 3, "Popping " + first[2] + " balloons is worth medal " + first[0]);

        // Into the cannon, aimed as the hoops hang.
        stand(sp, ctx, GameType.SURVIVAL, tent.gun().add(0, .1, 0), 180, -45);
        float[] aim = sp.getServer().computeOnServer(s -> tent.ideal());
        ctx.getInput().lookAt(aim[0], aim[1]);
        ctx.waitTicks(20);
        ctx.takeScreenshot("event_circus_aim");
        ctx.getInput().holdKeyFor(o -> o.keyShift, 4);
        for (int i = 0; i < 40; i++) {
            ctx.waitTicks(1);
            if (i == 24) ctx.takeScreenshot("event_circus_flight");
        }
        ctx.waitTicks(130);
        int[] second = sp.getServer().computeOnServer(s -> tent.medals(player(s)));
        boolean whistle = sp.getServer().computeOnServer(s -> Relics.carries(player(s), EventLoot.WHISTLE));
        Lightborn.LOG.info(
                "EVENT circus: {} balloons, medal {}; the cannon's medal {} after {} flights; the whistle {}",
                first[2],
                first[0],
                second[1],
                second[3],
                whistle);
        require(
                second[1] == 3 && whistle,
                "The cannon gives medal " + second[1] + " after " + second[3] + " flights, whistle " + whistle);
        int fooled = sp.getServer().computeOnServer(s -> {
            var level = s.overworld();
            for (int i = 0; i < 4; i++) {
                var z = net.minecraft.world.entity.EntityTypes.HUSK.create(
                        level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
                z.snapTo(player(s).getX() + 3 + i, player(s).getY(), player(s).getZ(), 0, 0);
                level.addFreshEntity(z);
            }
            return EventLoot.blow(player(s));
        });
        require(fooled >= 4, "The whistle fools " + fooled + " of 4 monsters");
        sp.getServer().runOnServer(s -> WorldEvents.end());
        ctx.waitTicks(20);
        int after = sp.getServer().computeOnServer(s -> changed(s, before));
        require(after == 0, "The circus left " + after + " blocks changed");
    }

    /** The five old places as they stand between real hills: found the way a player finds them, looked at from two sides. */
    private static void places(TestSingleplayerContext sp, ClientGameTestContext ctx) {
        var tried = new java.util.HashSet<BlockPos>();
        for (var kind : MythPlaces.Kind.values()) {
            for (int go = 0; go < 4; go++) {
                var site = sp.getServer().computeOnServer(s -> {
                    Vec3 from = new Vec3(0, 0, 0);
                    MythPlaces.Site best = null;
                    for (int x = -2; x <= 2; x++)
                        for (int z = -2; z <= 2; z++) {
                            var near = MythPlaces.nearest(s.overworld(), from.add(x * 900, 0, z * 900), k -> k == kind);
                            if (near == null || tried.contains(near.at())) continue;
                            if (best == null
                                    || near.at().distToCenterSqr(from)
                                            < best.at().distToCenterSqr(from)) best = near;
                        }
                    return best;
                });
                if (site == null) {
                    Lightborn.LOG.info("EVENT no {} anywhere near", kind);
                    break;
                }
                tried.add(site.at());
                Vec3 mark = Vec3.atBottomCenterOf(site.at());
                // Only somebody who is really there has places built for them, so not a spectator.
                stand(sp, ctx, GameType.CREATIVE, new Vec3(mark.x + 40, 150, mark.z + 60), 146, 40);
                sp.getServer().runOnServer(s -> {
                    player(s).getAbilities().flying = true;
                    player(s).onUpdateAbilities();
                });
                MythPlaces.Site stands = null;
                for (int i = 0; i < 24 && stands == null; i++) {
                    ctx.waitTicks(20);
                    stands = sp.getServer()
                            .computeOnServer(s -> MythPlaces.sites(s.overworld()).stream()
                                    .filter(q -> Math.hypot(q.at().getX() - mark.x, q.at().getZ() - mark.z) < 200)
                                    .findFirst()
                                    .orElse(null));
                }
                if (stands == null) {
                    Lightborn.LOG.info(
                            "EVENT nothing was built for {} at {}",
                            kind,
                            site.at().toShortString());
                    continue;
                }
                Lightborn.LOG.info(
                        "EVENT {} asked for, {} stands at {}",
                        kind,
                        stands.kind(),
                        stands.at().toShortString());
                ctx.waitTicks(60);
                Vec3 c = Vec3.atBottomCenterOf(stands.at());
                int r = stands.kind().reach;
                String name = "place_" + stands.kind().name().toLowerCase(java.util.Locale.ROOT);
                shot(sp, ctx, c.add(r + 16, 16, r + 16), c.add(0, 3, 0), name + "_far");
                shot(sp, ctx, c.add(-r - 5, 5, -r - 3), c.add(0, 3, 0), name + "_near");
                if (stands.kind() == kind) break;
            }
        }
    }

    /** On the ground so many blocks south of a spot. */
    private static Vec3 beside(TestSingleplayerContext sp, Vec3 x, int south) {
        return sp.getServer()
                .computeOnServer(s -> Vec3.atBottomCenterOf(
                                TreasureHunt.top(s.overworld(), (int) Math.floor(x.x), (int) Math.floor(x.z) + south)
                                        .above())
                        .add(0, .1, 0));
    }

    private static void treasure(TestSingleplayerContext sp, ClientGameTestContext ctx) {
        BlockPos near = meet(sp, ctx, WorldEvents.Kind.CIRCUS); // Good land for a circus is good land to bury things.
        stand(sp, ctx, GameType.SURVIVAL, Vec3.atBottomCenterOf(near).add(0, .1, 0), 0, 0);
        ctx.waitTicks(40);
        sp.getServer().runOnServer(s -> player(s).getInventory().clearContent());
        boolean came = sp.getServer().computeOnServer(s -> TreasureHunt.parrot(s.overworld(), player(s)));
        require(came, "The parrot does not come");
        ctx.waitTicks(80);
        ctx.takeScreenshot("event_parrot");
        ctx.waitTicks(40);
        ctx.takeScreenshot("event_map");
        for (int stage = 1; stage <= 3; stage++) {
            int want = stage;
            var mark = sp.getServer()
                    .computeOnServer(s -> TreasureHunt.marks(s.overworld()).stream()
                            .filter(m -> m.stage() == want)
                            .findFirst()
                            .orElse(null));
            require(mark != null, "There is no map " + stage);
            Vec3 x = Vec3.atBottomCenterOf(mark.at());
            stand(sp, ctx, GameType.SURVIVAL, beside(sp, x, 3), 180, 34);
            ctx.waitTicks(40);
            if (stage == 1) {
                sp.getServer().runOnServer(s -> player(s).getInventory().setSelectedSlot(8));
                ctx.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(8));
                ctx.waitTicks(12);
                ctx.takeScreenshot("event_treasure_x");
            }
            stand(sp, ctx, GameType.SURVIVAL, x.add(0, .2, 1), 180, 40);
            ctx.getInput().holdKey(o -> o.keyShift);
            ctx.waitTicks(70);
            ctx.getInput().releaseKey(o -> o.keyShift);
            int guards = sp.getServer()
                    .computeOnServer(s -> TreasureHunt.guards(mark.at()).size());
            require(guards == new int[] {1, 4, 6}[stage - 1], "Map " + stage + " is guarded by " + guards);
            if (stage == 3) {
                stand(sp, ctx, GameType.SURVIVAL, beside(sp, x, 8), 180, 10);
                ctx.waitTicks(4);
                ctx.takeScreenshot("event_treasure_guards");
            }
            sp.getServer().runOnServer(s -> {
                for (var g : java.util.List.copyOf(TreasureHunt.guards(mark.at())))
                    g.hurtServer(s.overworld(), s.overworld().damageSources().playerAttack(player(s)), 10000);
            });
            stand(sp, ctx, GameType.SURVIVAL, beside(sp, x, 4), 180, 18);
            ctx.waitTicks(28);
            if (stage == 3) ctx.takeScreenshot("event_treasure_chest");
            ctx.waitTicks(50);
        }
        int left = sp.getServer()
                .computeOnServer(s -> TreasureHunt.marks(s.overworld()).size());
        int sparks =
                sp.getServer().computeOnServer(s -> player(s).getInventory().countItem(ModItems.SPARK));
        boolean old = sp.getServer()
                .computeOnServer(s -> Relics.carries(player(s), net.minecraft.world.item.Items.FILLED_MAP));
        Lightborn.LOG.info("EVENT the hunt gave {} Sparks, marks left {}, old maps kept {}", sparks, left, old);
        require(left == 0 && !old, "Marks left " + left + ", old maps kept " + old);
    }
}
