package lightborn;

import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/**
 * The five old places as a player meets them (2026-12-23): each built, photographed and played to its relic. The maze
 * can be walked from its gate to its heart, the dewdrops carry a player to the cloud, the giant sleeps through crouching
 * and wakes from running, the knights must fall before the sword comes free, and the feather jumps in the air.
 */
public final class MythPlacesClientTest implements FabricClientGameTest {
    private static void require(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    private static ServerPlayer player(net.minecraft.server.MinecraftServer s) {
        return s.getPlayerList().getPlayers().getFirst();
    }

    /** Nothing hurts it, and monsters still see it as prey. */
    private static void shield(ServerPlayer p) {
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                net.minecraft.world.effect.MobEffects.RESISTANCE, 12000, 4, false, false, false));
    }

    private static void stand(
            TestSingleplayerContext sp, ClientGameTestContext ctx, GameType mode, Vec3 at, float yaw, float pitch) {
        sp.getServer().runOnServer(s -> {
            var p = player(s);
            p.setGameMode(mode);
            p.teleportTo(s.overworld(), at.x, at.y, at.z, Set.of(), yaw, pitch, false);
        });
        ctx.waitTicks(3);
        ctx.getInput().lookAt(yaw, pitch);
        ctx.waitTicks(4);
    }

    private static void shot(
            TestSingleplayerContext sp, ClientGameTestContext ctx, Vec3 at, float yaw, float pitch, String name) {
        stand(sp, ctx, GameType.SPECTATOR, at, yaw, pitch);
        ctx.waitTicks(25);
        ctx.takeScreenshot("myth_" + name);
    }

    private static BlockPos raise(
            TestSingleplayerContext sp, ClientGameTestContext ctx, MythPlaces.Kind kind, int x, int z) {
        BlockPos at = sp.getServer().computeOnServer(s -> {
            var level = s.overworld();
            level.getChunk(x >> 4, z >> 4); // Land not loaded yet has no height.
            int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z);
            return new BlockPos(x, y, z);
        });
        stand(sp, ctx, GameType.SPECTATOR, Vec3.atCenterOf(at).add(0, 40, 40), 180, 45);
        ctx.waitTicks(60);
        long ms = sp.getServer().computeOnServer(s -> {
            long from = System.nanoTime();
            MythPlaces.raise(s.overworld(), kind, at);
            MythPlaces.finish();
            return (System.nanoTime() - from) / 1_000_000;
        });
        Lightborn.LOG.info("MYTH {} built in {} ms", kind, ms);
        ctx.waitTicks(60);
        return at;
    }

    /** What a player carries afterwards must not help it through the next place. */
    private static void empty(TestSingleplayerContext sp) {
        sp.getServer().runOnServer(s -> {
            player(s).getInventory().clearContent();
            player(s).removeAllEffects();
        });
    }

    private static MythCave hall(BlockPos at) {
        return (MythCave) MythPlaces.awake(at);
    }

    private static void cave(TestSingleplayerContext sp, ClientGameTestContext ctx) {
        // High in the air: a flat world is four blocks thick, and the hall lies twenty deep.
        BlockPos at = new BlockPos(60, 100, 260);
        Vec3 c = Vec3.atBottomCenterOf(at);
        int floor = -MythCave.DEEP, mid = MythCave.MIDDLE;
        stand(sp, ctx, GameType.SPECTATOR, c.add(0, 20, 30), 180, 30);
        ctx.waitTicks(60);
        long ms = sp.getServer().computeOnServer(s -> {
            long from = System.nanoTime();
            MythPlaces.raise(s.overworld(), MythPlaces.Kind.CAVE, at);
            MythPlaces.finish();
            return (System.nanoTime() - from) / 1_000_000;
        });
        Lightborn.LOG.info("MYTH CAVE built in {} ms", ms);
        ctx.waitTicks(60);
        shot(sp, ctx, c.add(0, 6, 22), 180, 6, "cave_tiger");
        shot(sp, ctx, c.add(0, -5, -7), 180, 40, "cave_stairs");
        shot(sp, ctx, c.add(0, floor + 7, mid + 13), 180, 22, "cave_hall");
        sp.getServer().runOnServer(s -> shield(player(s)));
        stand(sp, ctx, GameType.SURVIVAL, c.add(0, floor + 2.1, mid + 1.5), 180, 0);
        ctx.waitTicks(10);
        require(sp.getServer().computeOnServer(s -> Relics.carries(player(s), Relics.LAMP)), "The lamp is not taken");
        require(sp.getServer().computeOnServer(s -> hall(at).sinking() < 0), "Taking the lamp sinks the cave");
        // Its wishes: the page opens on a right click, and a click on it grants one.
        sp.getServer().runOnServer(s -> {
            player(s).getInventory().clearContent();
            player(s).setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Relics.LAMP));
        });
        ctx.waitTicks(80);
        ctx.takeScreenshot("myth_lamp_held");
        ctx.getInput().pressKey(o -> o.keyUse);
        ctx.waitTicks(8);
        ctx.takeScreenshot("myth_wishes");
        require(
                ctx.computeOnClient(mc -> mc.gui.screen() instanceof lightborn.client.WishScreen),
                "Rubbing the lamp opens nothing");
        ctx.getInput().pressKey(o -> o.keyInventory);
        ctx.waitTicks(4);
        String wrong = sp.getServer().computeOnServer(s -> {
            var p = player(s);
            int had = p.getInventory().countItem(ModItems.SPARK);
            if (!Wishes.grant(p, Wishes.Wish.RICHES) || p.getInventory().countItem(ModItems.SPARK) != had + 12)
                return "Riches gave " + (p.getInventory().countItem(ModItems.SPARK) - had) + " Sparks";
            p.setHealth(4);
            if (!Wishes.grant(p, Wishes.Wish.LIFE) || p.getHealth() < p.getMaxHealth()) return "Life healed nothing";
            Progression.setMana(p, 1);
            if (!Wishes.grant(p, Wishes.Wish.POWER)) return "Power was refused";
            if (Wishes.left(p) != 0 || Wishes.grant(p, Wishes.Wish.LIFE)) return "A fourth wish came true";
            return "";
        });
        require(wrong.isEmpty(), wrong);
        ctx.waitTicks(6);
        require(
                sp.getServer().computeOnServer(s -> Progression.mana(player(s)) >= Progression.maxMana(player(s)) - 1),
                "Power does not fill the mana");
        // Greed: one block of gold, and the floor gives way.
        BlockPos gold = sp.getServer().computeOnServer(s -> {
            for (BlockPos q :
                    BlockPos.betweenClosed(at.offset(-14, floor, mid - 14), at.offset(14, floor + 5, mid + 14)))
                if (s.overworld().getBlockState(q).is(net.minecraft.world.level.block.Blocks.GOLD_BLOCK)
                        && s.overworld().getBlockState(q.above()).isAir()) return q.immutable();
            return null;
        });
        require(gold != null, "There is no gold in the hall");
        stand(sp, ctx, GameType.SURVIVAL, Vec3.atBottomCenterOf(gold.above()), 0, 60);
        sp.getServer().runOnServer(s -> player(s).gameMode.destroyBlock(gold));
        ctx.waitTicks(20);
        require(sp.getServer().computeOnServer(s -> hall(at).sinking() > 0), "Breaking gold does not sink the cave");
        ctx.takeScreenshot("myth_cave_greed");
        stand(sp, ctx, GameType.SPECTATOR, c.add(0, floor + 7, mid + 13), 180, 26);
        long lavaFrom = System.nanoTime();
        ctx.waitTicks(MythCave.GRACE + 3 * MythCave.RISE);
        Lightborn.LOG.info(
                "MYTH a tick takes the server {} ms while the lava rises, {} ticks took {} s",
                sp.getServer().computeOnServer(s -> s.getAverageTickTimeNanos() / 1e6),
                MythCave.GRACE + 3 * MythCave.RISE,
                (System.nanoTime() - lavaFrom) / 1e9);
        ctx.takeScreenshot("myth_cave_lava");
        require(
                sp.getServer()
                        .computeOnServer(s -> s.overworld()
                                .getBlockState(at.offset(1, floor + 1, mid + 7))
                                .is(net.minecraft.world.level.block.Blocks.LAVA)),
                "No lava rises in the hall");
        long shut = sp.getServer().computeOnServer(s -> {
            long from = System.nanoTime();
            hall(at).close();
            MythPlaces.finish();
            return (System.nanoTime() - from) / 1_000_000;
        });
        Lightborn.LOG.info("MYTH the cave shut in {} ms", shut);
        require(shut < 4000, "Shutting the cave holds the server for " + shut + " ms");
        require(
                sp.getServer()
                        .computeOnServer(s -> !s.overworld()
                                .getBlockState(at.offset(1, floor + 1, mid + 7))
                                .is(net.minecraft.world.level.block.Blocks.LAVA)),
                "Lava stays under the shut cave");
        shot(sp, ctx, c.add(0, 6, 22), 180, 6, "cave_shut");
        empty(sp);
    }

    private static MythSphinx sphinx(BlockPos at) {
        return (MythSphinx) MythPlaces.awake(at);
    }

    private static void sphinx(TestSingleplayerContext sp, ClientGameTestContext ctx) {
        BlockPos at = raise(sp, ctx, MythPlaces.Kind.SPHINX, 60, 420);
        Vec3 c = Vec3.atBottomCenterOf(at);
        shot(sp, ctx, c.add(16, 9, 32), 153, 8, "sphinx");
        shot(sp, ctx, c.add(-26, 10, 8), -115, 14, "sphinx_side");
        sp.getServer().runOnServer(s -> shield(player(s)));
        stand(sp, ctx, GameType.SURVIVAL, c.add(0, .1, 23), 180, -6);
        ctx.waitTicks(30);
        ctx.takeScreenshot("myth_riddle");
        int right = sp.getServer().computeOnServer(s -> sphinx(at).right());
        require(right >= 0, "The sphinx asks nothing");
        stand(
                sp,
                ctx,
                GameType.SURVIVAL,
                c.add(((right + 1) % 3 - 1) * MythSphinx.APART, .1, MythSphinx.STONES_AT),
                180,
                0);
        ctx.waitTicks(MythSphinx.HOLD + 10);
        ctx.takeScreenshot("myth_sphinx_wrong");
        require(
                sp.getServer().computeOnServer(s -> sphinx(at).guards().size()) == 3,
                "A wrong answer wakes no guardians");
        sp.getServer().runOnServer(s -> {
            for (var g : java.util.List.copyOf(sphinx(at).guards())) g.kill(s.overworld());
        });
        for (int i = 0; i < MythSphinx.WINS; i++) {
            stand(sp, ctx, GameType.SURVIVAL, c.add(0, .1, 21.5), 180, 0);
            int now = -1;
            for (int k = 0; k < 20 && now < 0; k++) {
                ctx.waitTicks(5);
                now = sp.getServer().computeOnServer(s -> sphinx(at).right());
            }
            require(now >= 0, "After " + i + " right answers she asks no more");
            stand(sp, ctx, GameType.SURVIVAL, c.add((now - 1) * MythSphinx.APART, .1, MythSphinx.STONES_AT), 180, 0);
            ctx.waitTicks(MythSphinx.HOLD + 8);
        }
        require(
                sp.getServer().computeOnServer(s -> Relics.carries(player(s), Relics.EYE)),
                "Three right answers win no eye");
        sp.getServer().runOnServer(s -> {
            var z = net.minecraft.world.entity.EntityTypes.PIG.create(
                    s.overworld(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            z.setNoAi(true);
            z.snapTo(c.x, c.y, c.z - 20, 0, 0);
            z.addTag("myth_seen");
            s.overworld().addFreshEntity(z);
        });
        stand(sp, ctx, GameType.SURVIVAL, c.add(0, .1, 5.5), 180, 0);
        ctx.getInput().holdKey(o -> o.keyShift);
        ctx.waitTicks(15);
        boolean seen = sp.getServer().computeOnServer(s -> {
            for (var e : s.overworld().getAllEntities())
                if (e.entityTags().contains("myth_seen")) return e.isCurrentlyGlowing();
            return false;
        });
        ctx.getInput().releaseKey(o -> o.keyShift);
        require(seen, "The eye shows nothing behind the statue");
        empty(sp);
    }

    @Override
    public void runTest(ClientGameTestContext ctx) {
        ctx.getInput().resizeWindow(1920, 919);
        String only = System.getenv("LIGHTBORN_MYTH"); // One place alone, while working on it.
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            ctx.waitTicks(40);
            sp.getServer().runCommand("time set 1000");
            if (only == null || only.equals("cave")) cave(sp, ctx);
            if (only == null || only.equals("sphinx")) sphinx(sp, ctx);
            if (only == null || only.equals("beanstalk")) beanstalk(sp, ctx);
            if (only == null || only.equals("feather")) feather(sp, ctx);
            if (only == null || only.equals("pegasus")) pegasus(sp, ctx);
            if (only == null || only.equals("sword")) sword(sp, ctx);
            if (only == null || only.equals("labyrinth")) labyrinth(sp, ctx);
        }
    }

    private static void sword(TestSingleplayerContext sp, ClientGameTestContext ctx) {
        BlockPos at = raise(sp, ctx, MythPlaces.Kind.SWORD, 60, 0);
        Vec3 c = Vec3.atBottomCenterOf(at);
        shot(sp, ctx, c.add(0, 5, 17), 180, 14, "sword_ring");
        shot(sp, ctx, c.add(2.6, 2.4, 4), 147, 4, "sword_stone");
        stand(sp, ctx, GameType.SURVIVAL, c.add(0, .1, 3), 180, 0);
        sp.getServer().runOnServer(s -> {
            shield(player(s));
            player(s).heal(100);
        });
        ctx.getInput().holdKey(o -> o.keyShift);
        ctx.waitTicks(60);
        ctx.getInput().releaseKey(o -> o.keyShift);
        int[] first = sp.getServer().computeOnServer(s -> state(at));
        require(first[0] == 1 && first[1] == 4, "Pulling the sword woke " + first[1] + " knights, trial " + first[0]);
        ctx.waitTicks(20);
        ctx.takeScreenshot("myth_sword_knights");
        slay(sp, at);
        ctx.waitTicks(30);
        int[] second = sp.getServer().computeOnServer(s -> state(at));
        require(second[0] == 2 && second[1] == 5, "The second company is " + second[1] + ", trial " + second[0]);
        shot(sp, ctx, c.add(0, 3, 8), 180, 8, "sword_captain");
        stand(sp, ctx, GameType.SURVIVAL, c.add(0, .1, 4), 180, 0);
        slay(sp, at);
        ctx.waitTicks(30);
        ctx.takeScreenshot("myth_sword_rises");
        ctx.waitTicks(60);
        require(
                sp.getServer().computeOnServer(s -> Relics.carries(player(s), Relics.EXCALIBUR)),
                "The sword did not come to its winner");
        // In the hand, and its light.
        double hurt = sp.getServer().computeOnServer(s -> {
            var p = player(s);
            p.getInventory().clearContent();
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Relics.EXCALIBUR));
            var z = net.minecraft.world.entity.EntityTypes.HUSK.create(
                    s.overworld(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            z.setNoAi(true);
            z.snapTo(c.x + 18, c.y, c.z + 4, 90, 0);
            z.addTag("myth_target");
            s.overworld().addFreshEntity(z);
            return (double) z.getHealth();
        });
        stand(sp, ctx, GameType.SURVIVAL, c.add(12, .1, 4), -90, 6);
        ctx.waitTicks(10);
        ctx.takeScreenshot("myth_excalibur_held");
        ctx.getInput().pressKey(o -> o.keyUse);
        ctx.waitTicks(4);
        ctx.takeScreenshot("myth_excalibur_light");
        ctx.waitTicks(20);
        boolean struck = sp.getServer().computeOnServer(s -> {
            for (var e : s.overworld().getAllEntities())
                if (e instanceof net.minecraft.world.entity.LivingEntity l
                        && l.entityTags().contains("myth_target")) {
                    boolean yes = l.getHealth() < hurt - 5 || !l.isAlive();
                    l.discard();
                    return yes;
                }
            return true;
        });
        require(struck, "The sword's light struck nothing six blocks away");
    }

    private static int[] state(BlockPos at) {
        var m = (MythSword) MythPlaces.awake(at);
        return m == null ? new int[] {-1, 0} : new int[] {m.trial(), m.knights().size()};
    }

    private static void slay(TestSingleplayerContext sp, BlockPos at) {
        sp.getServer().runOnServer(s -> {
            for (var k : java.util.List.copyOf(((MythSword) MythPlaces.awake(at)).knights())) k.kill(s.overworld());
        });
    }

    private static void labyrinth(TestSingleplayerContext sp, ClientGameTestContext ctx) {
        BlockPos at = raise(sp, ctx, MythPlaces.Kind.LABYRINTH, 60, 160);
        Vec3 c = Vec3.atBottomCenterOf(at);
        int steps = MythLabyrinth.way(MythLabyrinth.plan(at));
        require(steps > 45, "The way from the gate to the heart is " + steps + " blocks");
        Lightborn.LOG.info("MYTH the shortest way to the heart is {} blocks", steps);
        shot(sp, ctx, c.add(0, 34, 40), 180, 42, "maze_above");
        shot(sp, ctx, c.add(0, 5, 42), 180, 2, "maze_gate");
        shot(sp, ctx, c.add(4.5, 4.5, 4.5), 135, 30, "maze_heart");
        // The beast finds the one who stands at the gate, through the whole maze.
        sp.getServer().runOnServer(s -> shield(player(s)));
        stand(sp, ctx, GameType.SURVIVAL, c.add(0, .1, 20), 180, 4);
        ctx.waitTicks(20);
        ctx.takeScreenshot("myth_maze_inside");
        double far = sp.getServer().computeOnServer(s -> beast(s, at));
        ctx.waitTicks(200);
        double near = sp.getServer().computeOnServer(s -> beast(s, at));
        Lightborn.LOG.info("MYTH the Minotaur was {} blocks off, and after 10 s {}", far, near);
        require(near >= 0 && near < far - 5, "The Minotaur does not hunt: " + far + " to " + near);
        ctx.takeScreenshot("myth_maze_hunted");
        stand(sp, ctx, GameType.SURVIVAL, c.add(1.8, .1, 0), 90, 10);
        ctx.waitTicks(20);
        require(
                sp.getServer().computeOnServer(s -> Relics.carries(player(s), Relics.FEATHER)),
                "The feather is not taken by walking up to it");
    }

    private static double beast(net.minecraft.server.MinecraftServer s, BlockPos at) {
        var m = ((MythLabyrinth) MythPlaces.awake(at)).beast();
        return m == null ? -1 : m.distanceTo(player(s));
    }

    private static void beanstalk(TestSingleplayerContext sp, ClientGameTestContext ctx) {
        BlockPos at = raise(sp, ctx, MythPlaces.Kind.BEANSTALK, 200, 60);
        Vec3 c = Vec3.atBottomCenterOf(at);
        int cloud = MythBeanstalk.CLOUD, north = MythBeanstalk.NORTH;
        shot(sp, ctx, c.add(-34, 14, 44), -142, -28, "stalk_below");
        shot(sp, ctx, c.add(14, 30, 16), 138, 10, "stalk_leaves");
        shot(sp, ctx, c.add(30, cloud + 26, north + 34), 138, 34, "cloud_above");
        shot(sp, ctx, c.add(-1, cloud + 10, north + 8), 128, 30, "giant_asleep");
        shot(sp, ctx, c.add(0, cloud + 13, north + 8), -132, 18, "giant_table");

        // Dewdrop by dewdrop to the top, without a key pressed.
        Vec3 drop = MythBeanstalk.leaf(0);
        stand(sp, ctx, GameType.SURVIVAL, c.add(Math.round(drop.x), .2, Math.round(drop.z)), 180, 10);
        double top = 0;
        for (int i = 0; i < 30 && top < cloud - 1; i++) {
            ctx.waitTicks(20);
            top = Math.max(top, sp.getServer().computeOnServer(s -> player(s).getY()) - at.getY());
            if (i == 2) ctx.takeScreenshot("myth_stalk_bounce");
        }
        Lightborn.LOG.info("MYTH the dewdrops carried the player {} blocks up", top);
        ctx.waitTicks(40);
        require(
                sp.getServer().computeOnServer(s -> player(s).getY()) >= at.getY() + cloud - .1,
                "The last dewdrop does not land a player on the cloud");
        require(top >= cloud - 1, "The dewdrops carry a player only " + top + " blocks up");

        // Crouching is not heard, running is.
        stand(sp, ctx, GameType.SURVIVAL, c.add(3, cloud + .1, north + 6), 0, 10);
        float quiet = sp.getServer().computeOnServer(s -> stalk(at).noise());
        ctx.getInput().holdKey(o -> o.keyShift);
        ctx.getInput().holdKey(o -> o.keyUp);
        ctx.waitTicks(30);
        ctx.getInput().releaseKey(o -> o.keyUp);
        float after = sp.getServer().computeOnServer(s -> stalk(at).noise());
        require(after <= quiet + 1, "Crouching was heard: " + quiet + " to " + after);
        ctx.getInput().releaseKey(o -> o.keyShift);
        ctx.takeScreenshot("myth_giant_bar");
        sp.getServer().runOnServer(s -> shield(player(s)));
        boolean roused = false;
        for (int i = 0; i < 20 && !roused; i++) {
            stand(sp, ctx, GameType.SURVIVAL, c.add(3, cloud + .1, north + 6), i % 2 * 180, 10);
            ctx.getInput().holdKey(o -> o.keySprint);
            ctx.getInput().holdKey(o -> o.keyUp);
            ctx.waitTicks(16);
            ctx.getInput().releaseKey(o -> o.keyUp);
            ctx.getInput().releaseKey(o -> o.keySprint);
            roused = sp.getServer().computeOnServer(s -> stalk(at).roused());
        }
        require(roused, "Running did not wake the giant");
        shot(sp, ctx, c.add(4, cloud + 5, north + 14), 150, -8, "giant_awake");
        stand(sp, ctx, GameType.SURVIVAL, c.add(8.2, cloud + 9.1, north - 3), -90, 10);
        ctx.waitTicks(10);
        require(
                sp.getServer().computeOnServer(s -> Relics.carries(player(s), Relics.GOOSE)),
                "The goose is not taken by walking up to it");
        int sparks = sp.getServer().computeOnServer(s -> {
            var p = player(s);
            int had = p.getInventory().countItem(ModItems.SPARK);
            Relics.brood(p, Relics.LAYING);
            return p.getInventory().countItem(ModItems.SPARK) - had;
        });
        require(sparks == Relics.EGG, "The goose laid " + sparks + " Sparks");
    }

    private static MythBeanstalk stalk(BlockPos at) {
        return (MythBeanstalk) MythPlaces.awake(at);
    }

    /** One jump and a second in the air go higher than one alone. */
    /** All five relics bring the bridle; he comes, runs, climbs, turns where the rider looks and lets them down softly. */
    private static void pegasus(TestSingleplayerContext sp, ClientGameTestContext ctx) {
        BlockPos ground = sp.getServer().computeOnServer(s -> {
            s.overworld().getChunk(-90 >> 4, -90 >> 4);
            int y = s.overworld()
                    .getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, -90, -90);
            return new BlockPos(-90, y, -90);
        });
        stand(sp, ctx, GameType.SURVIVAL, Vec3.atBottomCenterOf(ground), 0, 6);
        sp.getServer().runOnServer(s -> {
            var bag = player(s).getInventory();
            bag.clearContent();
            int i = 9;
            for (var relic : java.util.List.of(Relics.FEATHER, Relics.GOOSE, Relics.EXCALIBUR, Relics.LAMP, Relics.EYE))
                bag.setItem(i++, new ItemStack(relic));
        });
        ctx.waitTicks(140);
        ctx.takeScreenshot("myth_bridle");
        require(
                sp.getServer().computeOnServer(s -> Relics.carries(player(s), Relics.BRIDLE)),
                "All five relics do not bring the bridle");
        sp.getServer().runOnServer(s -> {
            player(s).getInventory().clearContent();
            player(s).getInventory().setItem(0, new ItemStack(Relics.BRIDLE));
        });
        ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
        ctx.getInput().lookAt(180f, -12f); // Looking back at where he comes from.
        ctx.waitTicks(20);
        ctx.getInput().holdKeyFor(o -> o.keyUse, 2);
        ctx.waitTicks(9);
        ctx.takeScreenshot("myth_pegasus_comes");
        ctx.waitTicks(30);
        require(
                ctx.computeOnClient(mc -> mc.player.getVehicle() instanceof Pegasus),
                "He does not take the caller on his back");
        ctx.getInput().lookAt(215f, 8f);
        ctx.waitTicks(12);
        ctx.takeScreenshot("myth_pegasus_stands");
        ctx.getInput().lookAt(0f, 0f);
        ctx.waitTicks(20);
        double z = ctx.computeOnClient(mc -> mc.player.getZ());
        ctx.getInput().holdKey(o -> o.keyUp);
        ctx.waitTicks(40);
        ctx.takeScreenshot("myth_pegasus_gallop");
        double ran = ctx.computeOnClient(mc -> mc.player.getZ()) - z;
        ctx.getInput().holdKeyFor(o -> o.keyJump, 3);
        ctx.getInput().lookAt(0f, -35f);
        ctx.waitTicks(60);
        double high = ctx.computeOnClient(mc -> mc.player.getY()) - ground.getY();
        ctx.getInput().lookAt(0f, 14f);
        ctx.waitTicks(14);
        ctx.takeScreenshot("myth_pegasus_flies");
        ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
        ctx.getInput().lookAt(0f, -12f);
        for (int i = 0; i < 4; i++) {
            ctx.waitTicks(5);
            ctx.takeScreenshot("myth_pegasus_front_" + i);
        }
        ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
        ctx.waitTicks(10);
        ctx.takeScreenshot("myth_pegasus_ridden");
        ctx.getInput().releaseKey(o -> o.keyUp);
        ctx.waitTicks(40);
        double hover = ctx.computeOnClient(mc -> mc.player.getY());
        ctx.waitTicks(20);
        double sunk = hover - ctx.computeOnClient(mc -> mc.player.getY());
        ctx.getInput().holdKeyFor(o -> o.keyShift, 10);
        ctx.waitTicks(30);
        boolean soft = sp.getServer()
                .computeOnServer(s -> player(s).getVehicle() == null
                        && player(s).hasEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING));
        ctx.waitTicks(20);
        int left = sp.getServer().computeOnServer(s -> {
            int n = 0;
            for (var e : s.overworld().getAllEntities()) if (e instanceof Pegasus) n++;
            return n;
        });
        Lightborn.LOG.info(
                "MYTH Pegasus ran {} blocks in 2 s, climbed to {} in 3 s, sank {} hovering for a second, off him softly {}, left behind {}",
                ran,
                high,
                sunk,
                soft,
                left);
        require(ran > 12 && high > 18 && Math.abs(sunk) < .5 && soft && left == 0, "Pegasus does not fly as he should");
        empty(sp);
    }

    private static void feather(TestSingleplayerContext sp, ClientGameTestContext ctx) {
        double[] high = new double[2];
        for (int k = 0; k < 2; k++) {
            boolean with = k == 1;
            sp.getServer().runOnServer(s -> {
                player(s).removeAllEffects();
                player(s).getInventory().clearContent();
                if (with) player(s).getInventory().setItem(20, new ItemStack(Relics.FEATHER));
            });
            BlockPos ground = sp.getServer().computeOnServer(s -> {
                s.overworld().getChunk(-40 >> 4, -40 >> 4);
                int y = s.overworld()
                        .getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, -40, -40);
                return new BlockPos(-40, y, -40);
            });
            stand(sp, ctx, GameType.SURVIVAL, Vec3.atBottomCenterOf(ground), 0, 10);
            ctx.waitTicks(40);
            double from = ctx.computeOnClient(mc -> mc.player.getY());
            ctx.getInput().holdKeyFor(o -> o.keyJump, 2);
            ctx.waitTicks(4);
            ctx.getInput().holdKeyFor(o -> o.keyJump, 2);
            for (int i = 0; i < 16; i++) {
                high[k] = Math.max(high[k], ctx.computeOnClient(mc -> mc.player.getY()) - from);
                ctx.waitTick();
            }
            ctx.waitTicks(20);
        }
        Lightborn.LOG.info("MYTH a jump reaches {} blocks, with the feather {}", high[0], high[1]);
        require(high[0] < 1.4 && high[1] > 2, "Jumps reach " + high[0] + " and with the feather " + high[1]);
    }
}
