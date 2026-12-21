package lightborn.test;

import static lightborn.test.VisualTest.*;

import java.util.List;
import lightborn.Bosses;
import lightborn.ModEntities;
import lightborn.Spell;
import lightborn.SpellSchools;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.gamerules.GameRules;

/**
 * The mythology update's pictures (2026-12-22), run by {@link VisualTest}: every creature seen whole, from behind, and
 * partway through its own moves, so each look is judged by eye. {@code -Shots myth_enemies,myth_bosses,myth_world,
 * myth_cosmic}; {@code LIGHTBORN_MYTH=naglfar,anansi} keeps to those bosses.
 */
final class MythScenes {
    private MythScenes() {}

    static final String TAG = "lightborn_visual_myth";

    /** A view: the camera's place and what it looks at, both from the field spot (the boss stands to the +z of it). */
    private record View(String name, double x, double y, double z, double tx, double ty, double tz) {}

    /** A move caught {@code ticks} after it is cast. */
    private record Act(String name, int move, int ticks, View from) {}

    private static boolean kept(String id) {
        String only = System.getenv().getOrDefault("LIGHTBORN_MYTH", "");
        return only.isBlank() || List.of(only.split(",")).contains(id);
    }

    private static void sweep(TestSingleplayerContext sp) {
        sp.getServer().runOnServer(server -> {
            SpellSchools.clear();
            server.overworld().getGameRules().set(GameRules.SPAWN_MOBS, false, server);
            var gone = new java.util.ArrayList<net.minecraft.world.entity.Entity>();
            for (var e : server.overworld().getAllEntities()) if (e instanceof Mob) gone.add(e);
            gone.forEach(net.minecraft.world.entity.Entity::discard);
        });
    }

    private static void quiet(ClientGameTestContext ctx, TestSingleplayerContext sp) {
        sp.getServer().runCommand("title @a clear");
        ctx.runOnClient(mc -> {
            mc.gui.hud.getChat().clearMessages(false);
            mc.gui.toastManager().clear();
        });
    }

    static void enemies(ClientGameTestContext ctx, TestSingleplayerContext sp) {
        fresh(ctx, sp, 18000, true);
        sweep(sp);
        sp.getServer().runOnServer(server -> {
            var p = player(server);
            var kinds = List.<EntityType<? extends Mob>>of(
                    ModEntities.JIANGSHI, ModEntities.MINOTAUR, ModEntities.KELPIE, ModEntities.KELPIE);
            for (int i = 0; i < 4; i++) {
                var m = kinds.get(i).create(p.level(), EntitySpawnReason.COMMAND);
                float yaw = i == 3 ? 20 : 70;
                m.snapTo(p.getX() + 5.4, p.getY(), p.getZ() - 4.2 + i * 2.9, yaw, 0f);
                m.setYHeadRot(yaw);
                m.setYBodyRot(yaw);
                m.setNoAi(true);
                m.addTag("lightborn_lineup");
                p.level().addFreshEntity(m);
                if (i == 3) lightborn.SelfTestMyth.showKelpie(m);
            }
        });
        ctx.waitTicks(25);
        quiet(ctx, sp);
        ctx.getInput().lookAt(-90f, 0f);
        ctx.waitTicks(3);
        ctx.takeScreenshot("lightborn_myth_enemies");
        ctx.getInput().lookAt(-58f, 2f);
        ctx.waitTicks(3);
        ctx.takeScreenshot("lightborn_myth_enemies_left");
        // And alive: each let loose on the player.
        for (String id : List.of("jiangshi", "minotaur", "kelpie")) {
            fresh(ctx, sp, 18000, true);
            sweep(sp);
            sp.getServer().runOnServer(server -> {
                var p = player(server);
                var type = id.equals("jiangshi")
                        ? ModEntities.JIANGSHI
                        : id.equals("minotaur") ? ModEntities.MINOTAUR : ModEntities.KELPIE;
                Mob m = type.create(p.level(), EntitySpawnReason.COMMAND);
                m.snapTo(p.getX() + 11, p.getY(), p.getZ() + 1, 90f, 0f);
                m.addTag("lightborn_lineup");
                p.level().addFreshEntity(m);
                m.setTarget(p);
            });
            ctx.getInput().lookAt(-90f, 0f);
            for (int k = 0; k < 2; k++) {
                ctx.waitTicks(id.equals("minotaur") ? 22 : 16);
                quiet(ctx, sp);
                ctx.takeScreenshot("lightborn_myth_" + id + "_live" + k);
            }
        }
        sweep(sp);
    }

    static void bosses(ClientGameTestContext ctx, TestSingleplayerContext sp) {
        View front = new View("front", -4.5, 3, 1, 0, 3.4, 10), back = new View("back", 5, 4, 18, 0, 3.2, 10);
        View side = new View("side", -9, 4.5, 3, 0, 2.2, 8);
        boss(
                ctx,
                sp,
                "jackal_judge",
                10,
                List.of(front, back),
                List.of(new Act("scales", 0, 26, side), new Act("m1", 1, 24, side), new Act("m2", 2, 34, side)));
        boss(
                ctx,
                sp,
                "thunder_drummer",
                10,
                List.of(front, back),
                List.of(new Act("m0", 0, 24, side), new Act("sticks", 1, 28, side), new Act("drum", 2, 26, side)));
        boss(
                ctx,
                sp,
                "witch_hut",
                10,
                List.of(front, back),
                List.of(new Act("pestle", 0, 24, side), new Act("m1", 1, 26, side), new Act("oven", 2, 24, side)));
    }

    static void world(ClientGameTestContext ctx, TestSingleplayerContext sp) {
        View whole = new View("whole", -38, 16, 6, 0, 25, 60), near = new View("near", 16, 3, 24, 0, 28, 58);
        View deck = new View("above", 26, 66, 26, 0, 26, 60);
        for (String id : List.of("naglfar", "great_moai", "lamassu"))
            boss(
                    ctx,
                    sp,
                    id,
                    60,
                    List.of(whole, near, deck),
                    List.of(
                            new Act("m0", 0, 34, whole),
                            new Act("m1", 1, 34, whole),
                            new Act("m2", 2, 34, whole),
                            new Act("m3", 3, 40, whole),
                            new Act("m4", 4, 40, whole)));
    }

    static void cosmic(ClientGameTestContext ctx, TestSingleplayerContext sp) {
        // The rig shows 80 blocks, so stand within that and widen the lens to fit all of a giant.
        ctx.runOnClient(mc -> mc.options.fov().set(100));
        View whole = new View("whole", -30, 24, 8, 0, 52, 72), near = new View("near", 18, 3, 6, 0, 46, 66);
        View above = new View("above", 34, 112, 22, 0, 66, 72), sky = new View("sky", 10, 4, 14, 0, 110, 72);
        for (String id : List.of("world_turtle", "anansi", "balors_eye"))
            boss(
                    ctx,
                    sp,
                    id,
                    72,
                    List.of(whole, near, above, sky),
                    List.of(
                            new Act("m0", 0, 40, whole),
                            new Act("m1", 1, 40, whole),
                            new Act("m2", 2, 40, whole),
                            new Act("m3", 3, 44, whole),
                            new Act("m4", 4, 44, whole)));
        ctx.runOnClient(mc -> mc.options.fov().set(70));
    }

    /** One spell cast once and caught at several moments; {@code third} looks over the caster's shoulder. */
    private record Take(Spell spell, float pitch, int mobs, double ahead, boolean third, int... ticks) {}

    static void spells(ClientGameTestContext ctx, TestSingleplayerContext sp) {
        for (var t : List.of(
                new Take(Spell.KRAKEN_GRASP, -2f, 4, 13, false, 12, 40, 62, 148),
                new Take(Spell.SUN_CHARIOT, 0f, 4, 15, false, 10, 18, 26, 53),
                new Take(Spell.FENRIR_BITE, -4f, 3, 9, false, 9, 14, 18, 32),
                new Take(Spell.PANDORA_BOX, 6f, 4, 9, false, 12, 26, 40, 60),
                new Take(Spell.TROJAN_HORSE, -2f, 5, 13, false, 16, 80, 116, 126),
                new Take(Spell.HYDRA_BLOOM, 4f, 3, 8, false, 10, 24, 60),
                new Take(Spell.BIFROST, 14f, 0, 0, false, 5, 14, 22),
                new Take(Spell.GORGON_AEGIS, 0f, 1, 2.4, false, 12, 60),
                new Take(Spell.CORNUCOPIA, 6f, 0, 0, false, 12, 30),
                new Take(Spell.CUPID_ARROW, 2f, 3, 10, false, 3, 20))) {
            if (!kept(t.spell.name().toLowerCase(java.util.Locale.ROOT))) continue;
            fresh(ctx, sp, 13000, true);
            sweep(sp);
            lineUp(
                    sp,
                    java.util.Collections.<EntityType<? extends Mob>>nCopies(t.mobs, EntityTypes.HUSK),
                    (i, pl) -> pl.position().add(t.ahead + i % 2 * 1.8, 0, (i - (t.mobs - 1) / 2.0) * 2.2));
            boolean alive =
                    t.spell == Spell.GORGON_AEGIS || t.spell == Spell.CUPID_ARROW || t.spell == Spell.TROJAN_HORSE;
            if (alive)
                sp.getServer()
                        .runOnServer(server -> server.overworld()
                                .getAllEntities()
                                .forEach(e -> {
                                    if (e instanceof Mob m) m.setNoAi(false);
                                }));
            float look = t.spell == Spell.KRAKEN_GRASP
                            || t.spell == Spell.TROJAN_HORSE
                            || t.spell == Spell.HYDRA_BLOOM
                            || t.spell == Spell.PANDORA_BOX
                    ? 8f
                    : t.spell == Spell.BIFROST ? 3f : t.pitch;
            ctx.getInput().lookAt(-90f, look);
            ctx.waitTicks(3);
            castGreater(sp, t.spell);
            ctx.waitTicks(1);
            ctx.getInput().lookAt(-90f, t.pitch);
            int at = 1;
            for (int tick : t.ticks) {
                ctx.waitTicks(tick - at);
                at = tick;
                quiet(ctx, sp);
                ctx.takeScreenshot(
                        "lightborn_myth_spell_" + t.spell.name().toLowerCase(java.util.Locale.ROOT) + "_" + tick);
            }
        }
        // From the side: the Chariot's team in profile, and the Aegis and Bifrost as others see them.
        for (var s : List.of(Spell.SUN_CHARIOT, Spell.GORGON_AEGIS, Spell.CORNUCOPIA, Spell.BIFROST)) {
            if (!kept(s.name().toLowerCase(java.util.Locale.ROOT))) continue;
            fresh(ctx, sp, 6000, false);
            sweep(sp);
            ctx.getInput().lookAt(-90f, s == Spell.BIFROST ? 3f : 0f);
            ctx.waitTicks(2);
            castGreater(sp, s);
            ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
            if (s == Spell.SUN_CHARIOT) {
                sp.getServer().runOnServer(server -> look(server, BlockPos.containing(field), 14, 3, 11, 12, 1.6, 0));
                ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
                ctx.waitTicks(18);
            } else if (s == Spell.GORGON_AEGIS) ctx.waitTicks(30);
            else {
                boolean arch = s == Spell.BIFROST;
                ctx.waitTicks(arch ? 34 : 22);
                sp.getServer().runOnServer(server -> {
                    if (arch) look(server, BlockPos.containing(field), 12, 5, 26, 14, 3, 0);
                    else look(server, BlockPos.containing(field), 4, 1.4, 5, 3.5, 1.2, 0);
                });
                ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
                ctx.waitTicks(4);
            }
            quiet(ctx, sp);
            ctx.takeScreenshot("lightborn_myth_spell_" + s.name().toLowerCase(java.util.Locale.ROOT) + "_side");
            ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
        }
        sweep(sp);
    }

    /** One boss alone on the field, facing the camera's side: its views in daylight, then its moves. */
    private static void boss(
            ClientGameTestContext ctx,
            TestSingleplayerContext sp,
            String id,
            int off,
            List<View> views,
            List<Act> acts) {
        if (!kept(id)) return;
        String moves = System.getenv().getOrDefault("LIGHTBORN_MYTH_MOVES", "1");
        fresh(ctx, sp, 5000, false);
        sweep(sp);
        sp.getServer().runOnServer(server -> {
            var p = player(server);
            var boss = Bosses.spawnNamed(p.level(), BlockPos.containing(field).offset(0, 0, off), id);
            if (boss == null) return;
            boss.addTag(TAG);
            boss.setNoAi(true);
            boss.setYRot(168f);
            boss.setYHeadRot(168f);
            boss.yBodyRot = 168f;
        });
        for (View v : views) {
            sp.getServer()
                    .runOnServer(server -> look(server, BlockPos.containing(field), v.x, v.y, v.z, v.tx, v.ty, v.tz));
            ctx.waitTicks(v == views.getFirst() ? 40 : 14);
            quiet(ctx, sp);
            ctx.waitTicks(1);
            ctx.takeScreenshot("lightborn_myth_" + id + "_" + v.name);
        }
        if (moves.equals("0")) return;
        for (Act a : acts) {
            sp.getServer().runOnServer(server -> {
                var p = player(server);
                var o = BlockPos.containing(field);
                look(server, o, 0, 0, off * .35, 0, 1.6, off);
                for (var e : p.level()
                        .getEntitiesOfClass(
                                Mob.class,
                                p.getBoundingBox().inflate(160),
                                m -> m.entityTags().contains(TAG))) lightborn.SelfTestMyth.act(id, a.move, e, p);
                View v = a.from;
                look(server, o, v.x, v.y, v.z, v.tx, v.ty * .8, v.tz * .8);
            });
            ctx.waitTicks(a.ticks);
            quiet(ctx, sp);
            ctx.takeScreenshot("lightborn_myth_" + id + "_" + a.name);
            ctx.waitTicks(off > 20 ? 90 : 60);
        }
        sweep(sp);
    }
}
