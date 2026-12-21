package lightborn;

import static lightborn.SelfTest.check;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Self-test for all world bosses and Cosmic tier bosses (owner, 2026-12-13, 2026-12-14): on a stone causeway in the
 * sky, tests the Castle Crab (including its 40% damage reduction), Star Whale, Temple Mammoth, Elder World-Tree and
 * Eclipse Leviathan against every world/Cosmic boss rule — arrival, peaceful until struck, slow stride/glide and slow
 * turn, climbs natural ground, crushes builds while sparing stone, solid climbable body with open ground beneath,
 * breaks into a hiding hut, exact Mythic + Sparks + head rewards, glowing head and egg, and all 8 moves without crash.
 */
final class SelfTestWorldBoss {
    private SelfTestWorldBoss() {}

    static void run(ServerLevel level, BlockPos center, Runnable release) {
        double worldHp = Balance.WORLD_BOSS_HEALTH * Balance.BOSS_HEALTH;
        double cosmicHp = Balance.COSMIC_BOSS_HEALTH * Balance.BOSS_HEALTH;
        check(
                "world_and_cosmic_boss_hp_rules",
                Math.abs(worldHp - 800.0) < .1 && Math.abs(cosmicHp - 1600.0) < .1,
                String.format("world=%.1f, cosmic=%.1f", worldHp, cosmicHp));
        BlockPos base = new BlockPos(center.getX(), 230, center.getZ());
        testCrab(
                level,
                base,
                () -> testColossus(
                        level,
                        base,
                        BossKind.STAR_WHALE,
                        "star_whale",
                        StarWhale.TURN,
                        20.4,
                        21.0,
                        19,
                        24,
                        "aa112233-1122-4333-8444-556677889900",
                        () -> testColossus(
                                level,
                                base,
                                BossKind.TEMPLE_MAMMOTH,
                                "temple_mammoth",
                                TempleMammoth.TURN,
                                29.0,
                                30.0,
                                28,
                                32,
                                "aa223344-2233-4444-8555-667788990011",
                                () -> testColossus(
                                        level,
                                        base,
                                        BossKind.ELDER_WORLD_TREE,
                                        "elder_world_tree",
                                        ElderWorldTree.TURN,
                                        62.5,
                                        63.5,
                                        61,
                                        65,
                                        "aa334455-3344-4555-8666-778899001122",
                                        () -> testColossus(
                                                level,
                                                base,
                                                BossKind.ECLIPSE_LEVIATHAN,
                                                "eclipse_leviathan",
                                                EclipseLeviathan.TURN,
                                                39.8,
                                                40.8,
                                                38,
                                                43,
                                                "aa445566-4455-4666-8777-889900112233",
                                                () -> testColossus(
                                                        level,
                                                        base,
                                                        BossKind.FORGE_COLOSSUS,
                                                        "forge_colossus",
                                                        ForgeColossus.TURN,
                                                        34.0,
                                                        35.0,
                                                        33,
                                                        37,
                                                        "aa556677-5566-4777-8888-990011223344",
                                                        () -> testColossus(
                                                                level,
                                                                base,
                                                                BossKind.CORAL_NAUTILUS,
                                                                "coral_nautilus",
                                                                CoralNautilus.TURN,
                                                                28.5,
                                                                29.5,
                                                                27.5,
                                                                31,
                                                                "aa667788-6677-4888-8999-001122334455",
                                                                () -> testColossus(
                                                                        level,
                                                                        base,
                                                                        BossKind.ASTRAL_SENTINEL,
                                                                        "astral_sentinel",
                                                                        AstralSentinel.TURN,
                                                                        95.5,
                                                                        96.5,
                                                                        94,
                                                                        98,
                                                                        "aa778899-7788-4999-8aaa-112233445566",
                                                                        () -> testColossus(
                                                                                level,
                                                                                base,
                                                                                BossKind.ASTRAL_CHOIR,
                                                                                "astral_choir",
                                                                                AstralChoir.TURN,
                                                                                43.2,
                                                                                44.2,
                                                                                41,
                                                                                47,
                                                                                "aa8899aa-8899-4aaa-8bbb-223344556677",
                                                                                () -> testMyths(
                                                                                        level, base, 0,
                                                                                        release))))))))));
    }

    /** One of the mythology colossi: its slowest turn, the top of the deck an item is dropped on, and its test id. */
    private record Myth(BossKind kind, float turn, double deck, String uuid) {}

    private static final java.util.List<Myth> MYTHS = java.util.List.of(
            new Myth(BossKind.NAGLFAR, Naglfar.TURN, 17.2, "bb112233-1122-4333-8444-556677889900"),
            new Myth(BossKind.GREAT_MOAI, GreatMoai.TURN, 69.5, "bb223344-2233-4444-8555-667788990011"),
            new Myth(BossKind.LAMASSU, Lamassu.TURN, 40, "bb334455-3344-4555-8666-778899001122"),
            new Myth(BossKind.WORLD_TURTLE, WorldTurtle.TURN, 69, "bb445566-4455-4666-8777-889900112233"),
            new Myth(BossKind.ANANSI, Anansi.TURN, 69, "bb556677-5566-4777-8888-990011223344"),
            new Myth(BossKind.BALORS_EYE, BalorsEye.TURN, 41, "bb667788-6677-4888-8999-001122334455"));

    /** The mythology colossi (2026-12-22), one after another from {@code index}, each held to every world boss rule. */
    private static void testMyths(ServerLevel level, BlockPos base, int index, Runnable release) {
        if (index >= MYTHS.size()) {
            release.run();
            return;
        }
        Myth m = MYTHS.get(index);
        testColossus(
                level,
                base,
                m.kind(),
                m.kind().id,
                m.turn(),
                m.deck() - .5,
                m.deck() + .5,
                m.deck() - 1.5,
                m.deck() + 3,
                m.uuid(),
                () -> testMyths(level, base, index + 1, release));
    }

    private static ArrayList<BlockPos> buildCauseway(ServerLevel level, BlockPos base, BlockPos hut) {
        var placed = new ArrayList<BlockPos>();
        for (int x = -45; x <= 75; x++)
            for (int z = -15; z <= 15; z++) put(level, placed, base.offset(x, 0, z), Blocks.STONE.defaultBlockState());
        for (int z = -3; z <= 3; z++)
            for (int y = 1; y <= 6; y++)
                put(level, placed, base.offset(0, y, z), Blocks.OAK_PLANKS.defaultBlockState());
        for (int y = 1; y <= 8; y++) put(level, placed, base.offset(2, y, 6), Blocks.OAK_LOG.defaultBlockState());
        for (int x = 2; x <= 14; x++)
            for (int z = -15; z <= 15; z++)
                for (int y = 1; y <= 3; y++) put(level, placed, base.offset(x, y, z), Blocks.STONE.defaultBlockState());
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++)
                for (int dy = 0; dy <= 3; dy++)
                    if (dy == 3 || Math.abs(dx) == 2 || Math.abs(dz) == 2)
                        put(level, placed, hut.offset(dx, dy, dz), Blocks.SPRUCE_PLANKS.defaultBlockState());
        return placed;
    }

    private static void testCrab(ServerLevel level, BlockPos base, Runnable next) {
        BlockPos hut = base.offset(-40, 1, 12);
        var placed = buildCauseway(level, base, hut);

        var quarry = player(level, "6f5e3b2a-6d9c-4e77-9c73-4a2a9dbe8c33", "CrabQuarry", base.offset(72, 1, 0));
        quarry.setGameMode(GameType.SURVIVAL);
        var hider = player(level, "7a6f4c3b-7ead-4f88-ad84-5b3baecf9d44", "CrabHider", hut);
        var mob = Bosses.spawn(level, base.offset(-20, 1, 0), Bosses.Encounter.normal(BossKind.CASTLE_CRAB));
        check(
                "world_boss_arrives_whatever_stands_round_it",
                mob instanceof CastleCrab && mob.getBbWidth() >= 30,
                mob == null ? "none" : mob.getBbWidth() + " wide");
        if (!(mob instanceof CastleCrab crab)) {
            clear(level, placed);
            next.run();
            return;
        }
        double startX = crab.getX();
        float[] lastYaw = new float[1], fastest = new float[1];
        SelfTest.at(20, () -> {
            check(
                    "world_boss_is_peaceful_until_struck",
                    crab.getTarget() == null && !crab.picksFights(),
                    String.valueOf(crab.getTarget()));
            crab.hurtServer(level, level.damageSources().playerAttack(quarry), 1f);
        });
        SelfTest.at(30, () -> {
            check(
                    "world_boss_strikes_back_at_whoever_struck_it",
                    crab.getTarget() == quarry,
                    String.valueOf(crab.getTarget()));
            lastYaw[0] = crab.getYRot();
        });
        for (int t = 31; t <= 240; t++)
            SelfTest.at(t, () -> {
                fastest[0] = Math.max(fastest[0], Math.abs(Mth.wrapDegrees(crab.getYRot() - lastYaw[0])));
                lastYaw[0] = crab.getYRot();
            });
        ItemEntity[] dropped = new ItemEntity[1];
        AABB[] keep = new AABB[1];
        SelfTest.at(240, () -> {
            double walked = crab.getX() - startX;
            check(
                    "world_boss_walks_slowly_at_its_quarry",
                    walked > 12 && walked < 230 * crab.getAttributeValue(Attributes.MOVEMENT_SPEED) + 1,
                    String.format("%.1f blocks in 210 ticks", walked));
            check("world_boss_turns_slowly", fastest[0] <= CastleCrab.TURN + .01, fastest[0] + " degrees a tick");
            check(
                    "world_boss_climbs_natural_ground",
                    crab.getY() > base.getY() + 1.8
                            && level.getBlockState(base.offset(4, 2, 0)).is(Blocks.STONE),
                    String.format("feet at %.1f over a causeway top at %d", crab.getY(), base.getY() + 1));
            check(
                    "world_boss_crushes_what_is_built_in_its_way",
                    level.getBlockState(base.offset(0, 3, 0)).isAir()
                            && level.getBlockState(base.offset(2, 4, 6)).isAir()
                            && level.getBlockState(base.offset(0, 0, 0)).is(Blocks.STONE),
                    level.getBlockState(base.offset(0, 3, 0)) + ", " + level.getBlockState(base.offset(2, 4, 6)));
            keep[0] = crab.bodyBoxes().stream()
                    .filter(b -> b.getXsize() > 11 && b.getXsize() < 12)
                    .findFirst()
                    .orElse(null);
            if (keep[0] == null) return;
            Vec3 roof = new Vec3(keep[0].getCenter().x, keep[0].maxY, keep[0].getCenter().z);
            dropped[0] = new ItemEntity(level, roof.x, roof.y + 3, roof.z, new ItemStack(Items.COBBLESTONE));
            dropped[0].setDeltaMovement(Vec3.ZERO);
            dropped[0].setNeverPickUp();
            level.addFreshEntity(dropped[0]);
            var rider = player(level, "8b7a5d4c-8fbe-4a99-be95-6c4cbfd0ae55", "CrabRider", BlockPos.containing(roof));
            rider.setPos(roof);
            check(
                    "world_boss_can_be_stood_on_and_walked_under",
                    WorldBossBodies.under(rider) == crab
                            && WorldBossBodies.clear(
                                    level,
                                    new AABB(
                                            crab.getX() - 1,
                                            crab.getY() + 1,
                                            crab.getZ() - 1,
                                            crab.getX() + 1,
                                            crab.getY() + 3,
                                            crab.getZ() + 1)),
                    keep[0]);
        });
        SelfTest.at(270, () -> {
            check(
                    "world_boss_body_holds_up_what_lands_on_it",
                    dropped[0] != null && dropped[0].getY() > crab.getY() + 30 && dropped[0].getY() < crab.getY() + 40,
                    dropped[0] == null
                            ? "no keep"
                            : String.format("rests %.1f above its feet", dropped[0].getY() - crab.getY()));
            if (dropped[0] != null) dropped[0].discard();
            quarry.setGameMode(GameType.CREATIVE);
            var victim =
                    new FakePlayer(
                            level,
                            new GameProfile(UUID.fromString("9c8b6e5d-90cf-4ba0-cf06-7d5dc0e1bf66"), "CrabVictim")) {
                        @Override
                        public boolean isInvulnerableTo(
                                ServerLevel l, net.minecraft.world.damagesource.DamageSource source) {
                            return false;
                        }
                    };
            victim.setGameMode(GameType.SURVIVAL);
            victim.setPos(Vec3.atBottomCenterOf(base.offset(16, 1, 0)));
            victim.getInventory().clearContent();
            victim.setHealth(victim.getMaxHealth());
            float hpBefore = victim.getHealth();
            boolean hit = CastleCrabMoves.strike(level, crab, victim, 14f);
            float taken = hpBefore - victim.getHealth();
            float expected = 14f * CastleCrab.DAMAGE * (float) Balance.BOSS_DAMAGE * Balance.BOSS_DAMAGE_FACTOR;
            boolean attrOk =
                    Math.abs(crab.getAttributeBaseValue(Attributes.ATTACK_DAMAGE) - 14.0 * CastleCrab.DAMAGE) < .01;
            check(
                    "castle_crab_damage_reduced_by_40_percent",
                    hit && Math.abs(taken - expected) < .05f && attrOk,
                    String.format(
                            "hit=%s took %.2f (expected %.2f), attack=%.2f",
                            hit, taken, expected, crab.getAttributeBaseValue(Attributes.ATTACK_DAMAGE)));
            CastleCrabMoves.siege(level, crab, hider);
        });
        int[] before = new int[1];
        SelfTest.at(320, () -> {
            check(
                    "world_boss_breaks_in_where_you_hide",
                    level.getBlockState(hut.above(3)).isAir()
                            && level.getBlockState(hut.below()).is(Blocks.STONE),
                    level.getBlockState(hut.above(3)));
            verifyRewards(level, crab, BossKind.CASTLE_CRAB, quarry, "world_boss");
            before[0] = Scheduler.failures;
            for (int move = 0; move <= 7; move++) CastleCrabMoves.castFor(move, level, crab, hider);
        });
        SelfTest.at(420, () -> {
            check(
                    "world_boss_moves_play_out_without_a_crash",
                    Scheduler.failures == before[0],
                    (Scheduler.failures - before[0]) + " crashed");
            level.getEntitiesOfClass(ItemEntity.class, crab.getBoundingBox().inflate(40))
                    .forEach(net.minecraft.world.entity.Entity::discard);
            Bosses.untrack(crab);
            crab.discard();
            clear(level, placed);
            next.run();
        });
    }

    private static void testColossus(
            ServerLevel level,
            BlockPos base,
            BossKind kind,
            String prefix,
            float maxTurn,
            double deckMinTop,
            double deckMaxTop,
            double restMinY,
            double restMaxY,
            String uuidBase,
            Runnable next) {
        BlockPos hut = base.offset(-40, 1, 12);
        var placed = buildCauseway(level, base, hut);
        var quarry = player(level, uuidBase, prefix + "Quarry", base.offset(72, 1, 0));
        quarry.setGameMode(GameType.SURVIVAL);
        var hider = player(level, UUID.randomUUID().toString(), prefix + "Hider", hut);
        var mob = Bosses.spawn(level, base.offset(-20, 1, 0), Bosses.Encounter.normal(kind));
        check(
                prefix + "_arrives_whatever_stands_round_it",
                mob instanceof WorldBossBodies.Body && mob.getBbWidth() >= 30,
                mob == null ? "none" : mob.getBbWidth() + " wide");
        if (!(mob instanceof WorldBossBodies.Body body)) {
            clear(level, placed);
            next.run();
            return;
        }
        double startX = mob.getX();
        float[] lastYaw = new float[1], fastest = new float[1];
        SelfTest.at(20, () -> {
            boolean picks = mob instanceof StarWhale w
                    ? w.picksFights()
                    : mob instanceof TempleMammoth m
                            ? m.picksFights()
                            : mob instanceof ElderWorldTree t
                                    ? t.picksFights()
                                    : mob instanceof EclipseLeviathan e
                                            ? e.picksFights()
                                            : mob instanceof ForgeColossus f
                                                    ? f.picksFights()
                                                    : mob instanceof CoralNautilus n
                                                            ? n.picksFights()
                                                            : mob instanceof AstralSentinel s
                                                                    ? s.picksFights()
                                                                    : mob instanceof AstralChoir c
                                                                            ? c.picksFights()
                                                                            : mob instanceof Colossus g
                                                                                    && g.picksFights();
            check(
                    prefix + "_is_peaceful_until_struck",
                    mob.getTarget() == null && !picks,
                    String.valueOf(mob.getTarget()));
            mob.hurtServer(level, level.damageSources().playerAttack(quarry), 1f);
        });
        SelfTest.at(30, () -> {
            check(
                    prefix + "_strikes_back_at_whoever_struck_it",
                    mob.getTarget() == quarry,
                    String.valueOf(mob.getTarget()));
            lastYaw[0] = mob.getYRot();
        });
        for (int t = 31; t <= 240; t++)
            SelfTest.at(t, () -> {
                fastest[0] = Math.max(fastest[0], Math.abs(Mth.wrapDegrees(mob.getYRot() - lastYaw[0])));
                lastYaw[0] = mob.getYRot();
            });
        ItemEntity[] dropped = new ItemEntity[1];
        AABB[] deck = new AABB[1];
        SelfTest.at(240, () -> {
            double walked = mob.getX() - startX;
            check(
                    prefix + "_moves_slowly_at_its_quarry",
                    walked > 10 && walked < 230 * mob.getAttributeValue(Attributes.MOVEMENT_SPEED) + 1,
                    String.format("%.1f blocks in 210 ticks", walked));
            check(prefix + "_turns_slowly", fastest[0] <= maxTurn + .01, fastest[0] + " degrees a tick");
            check(
                    prefix + "_climbs_natural_ground",
                    mob.getY() > base.getY() + 1.8
                            && level.getBlockState(base.offset(4, 2, 0)).is(Blocks.STONE),
                    String.format("feet at %.1f over causeway %d", mob.getY(), base.getY() + 1));
            check(
                    prefix + "_crushes_what_is_built_in_its_way",
                    level.getBlockState(base.offset(0, 3, 0)).isAir()
                            && level.getBlockState(base.offset(2, 4, 6)).isAir()
                            && level.getBlockState(base.offset(0, 0, 0)).is(Blocks.STONE),
                    level.getBlockState(base.offset(0, 3, 0)) + ", " + level.getBlockState(base.offset(2, 4, 6)));
            deck[0] = body.bodyBoxes().stream()
                    .filter(b -> b.maxY - mob.getY() > deckMinTop && b.maxY - mob.getY() < deckMaxTop)
                    .findFirst()
                    .orElse(null);
            if (deck[0] == null) return;
            Vec3 roof = new Vec3(deck[0].getCenter().x, deck[0].maxY, deck[0].getCenter().z);
            dropped[0] = new ItemEntity(level, roof.x, roof.y + 3, roof.z, new ItemStack(Items.COBBLESTONE));
            dropped[0].setDeltaMovement(Vec3.ZERO);
            dropped[0].setNeverPickUp();
            level.addFreshEntity(dropped[0]);
            var rider = player(level, UUID.randomUUID().toString(), prefix + "Rider", BlockPos.containing(roof));
            rider.setPos(roof);
            check(
                    prefix + "_can_be_stood_on_and_walked_under",
                    WorldBossBodies.under(rider) == body
                            && WorldBossBodies.clear(
                                    level,
                                    new AABB(
                                            mob.getX() - 1,
                                            mob.getY() + 1,
                                            mob.getZ() - 1,
                                            mob.getX() + 1,
                                            mob.getY() + 3,
                                            mob.getZ() + 1)),
                    deck[0]);
            // Verify Smite (Spell.BANISH) locks onto and damages every colossus from outside its trunk/anchors.
            var caster = player(
                    level,
                    UUID.randomUUID().toString(),
                    prefix + "SmiteCaster",
                    BlockPos.containing(mob.getX() - 36, mob.getY() + 2, mob.getZ()));
            caster.setPos(mob.getX() - 36, mob.getY() + 2, mob.getZ());
            Vec3 toBody = new Vec3(mob.getX(), mob.getY() + 20, mob.getZ()).subtract(caster.getEyePosition());
            double hDist = Math.sqrt(toBody.x * toBody.x + toBody.z * toBody.z);
            caster.setYRot((float) Math.toDegrees(Math.atan2(-toBody.x, toBody.z)));
            caster.setXRot((float) Math.toDegrees(-Math.atan2(toBody.y, hDist)));
            caster.setYHeadRot(caster.getYRot());
            caster.setItemInHand(
                    net.minecraft.world.InteractionHand.MAIN_HAND,
                    new ItemStack(ModItems.SCHOOL_STAFFS.get(SpellSchools.School.LIGHT)));
            var smiteTome = new ItemStack(ModItems.TOMES.get(Spell.BANISH));
            Progression.setMana(caster, (float) Progression.maxMana(caster));
            caster.getCooldowns().removeCooldown(caster.getCooldowns().getCooldownGroup(smiteTome));
            float hpBeforeSmite = mob.getHealth();
            boolean smote = Spells.cast(caster, smiteTome);
            check(
                    prefix + "_can_be_smited",
                    smote && mob.getHealth() < hpBeforeSmite,
                    String.format("cast=%s hp %.1f -> %.1f", smote, hpBeforeSmite, mob.getHealth()));
            // Boss-specific exact surface checks requested by the owner (2026-12-14).
            if (kind == BossKind.ELDER_WORLD_TREE) {
                Vec3 edge = localToWorld(mob, -17, 36.0, 8);
                rider.setPos(edge);
                check("elder_world_tree_side_wood_bridge_is_solid", WorldBossBodies.under(rider) == body, edge);
            } else if (kind == BossKind.TEMPLE_MAMMOTH) {
                Vec3 floor = localToWorld(mob, 0, 27.8, 6);
                rider.setPos(floor);
                boolean floorOk = WorldBossBodies.under(rider) == body;
                Vec3 topRoof = localToWorld(mob, 0, 42.2, 3);
                rider.setPos(topRoof);
                boolean roofOk = WorldBossBodies.under(rider) == body;
                check(
                        "temple_mammoth_temple_floor_and_roof_are_solid",
                        floorOk && roofOk,
                        "floor=" + floorOk + ", roof=" + roofOk);
                // Living Fortress on The Temple Mammoth (owner, 2026-12-14): place real blocks, stand on the built
                // roof, toggle anchored (stand still), and break a block cleanly.
                if (mob instanceof TempleMammoth mammoth) {
                    boolean p1 = MammothFortress.placeBlock(
                            level, mammoth, quarry, 0, 0, 0, Blocks.OAK_PLANKS.defaultBlockState());
                    boolean p2 = MammothFortress.placeBlock(
                            level, mammoth, quarry, 0, 1, 0, Blocks.OAK_PLANKS.defaultBlockState());
                    boolean p3 = MammothFortress.placeBlock(
                            level, mammoth, quarry, 0, 2, 0, Blocks.OAK_PLANKS.defaultBlockState());
                    boolean p4 = MammothFortress.placeBlock(
                            level, mammoth, quarry, 2, 0, 0, Blocks.CRAFTING_TABLE.defaultBlockState());
                    boolean p5 = MammothFortress.placeBlock(
                            level, mammoth, quarry, -2, 0, 0, Blocks.BARREL.defaultBlockState());
                    boolean p6 = MammothFortress.placeBlock(
                            level, mammoth, quarry, 1, 0, 1, Blocks.OAK_DOOR.defaultBlockState());
                    mammoth.tick();
                    Vec3 builtRoof = localToWorld(mammoth, 0, MammothFortress.FLOOR_Y + 3.0, -1);
                    rider.setPos(builtRoof);
                    boolean standsOnHouse = WorldBossBodies.under(rider) == body;
                    boolean anchoredOn =
                            MammothFortress.toggleAnchor(level, mammoth, quarry) && MammothFortress.anchored(mammoth);
                    boolean anchoredOff =
                            !MammothFortress.toggleAnchor(level, mammoth, quarry) && !MammothFortress.anchored(mammoth);
                    boolean broke = MammothFortress.breakBlock(level, mammoth, quarry, -2, 0, 0);
                    check(
                            "temple_mammoth_living_fortress_works",
                            p1 && p2 && p3 && p4 && p5 && p6 && standsOnHouse && anchoredOn && anchoredOff && broke,
                            String.format(
                                    "placed=%s/%s/%s/%s/%s/%s stand=%s anchor=%s/%s broke=%s",
                                    p1, p2, p3, p4, p5, p6, standsOnHouse, anchoredOn, anchoredOff, broke));
                    // Clean up the test fortress blocks so the rest of the boss test runs cleanly.
                    for (var b : new java.util.ArrayList<>(MammothFortress.blocksOf(mammoth)))
                        MammothFortress.breakBlock(level, mammoth, quarry, b.x(), b.y(), b.z());
                }
            }
        });
        SelfTest.at(270, () -> {
            check(
                    prefix + "_body_holds_up_what_lands_on_it",
                    dropped[0] != null
                            && dropped[0].getY() > mob.getY() + restMinY
                            && dropped[0].getY() < mob.getY() + restMaxY,
                    dropped[0] == null
                            ? "no deck"
                            : String.format("rests %.1f above its feet", dropped[0].getY() - mob.getY()));
            if (dropped[0] != null) dropped[0].discard();
            quarry.setGameMode(GameType.CREATIVE);
            castColossusMove(kind, 6, level, mob, hider);
        });
        int[] before = new int[1];
        SelfTest.at(320, () -> {
            check(
                    prefix + "_breaks_in_where_you_hide",
                    level.getBlockState(hut.above(3)).isAir()
                            && level.getBlockState(hut.below()).is(Blocks.STONE),
                    level.getBlockState(hut.above(3)));
            verifyRewards(level, mob, kind, quarry, prefix);
            WorldBosses.announce(level, mob);
            before[0] = Scheduler.failures;
            for (int move = 0; move <= 7; move++) castColossusMove(kind, move, level, mob, hider);
        });
        SelfTest.at(420, () -> {
            check(
                    prefix + "_moves_play_out_without_a_crash",
                    Scheduler.failures == before[0],
                    (Scheduler.failures - before[0]) + " crashed");
            level.getEntitiesOfClass(ItemEntity.class, mob.getBoundingBox().inflate(50))
                    .forEach(net.minecraft.world.entity.Entity::discard);
            Bosses.untrack(mob);
            mob.discard();
            clear(level, placed);
            next.run();
        });
    }

    private static void castColossusMove(
            BossKind kind, int move, ServerLevel level, Mob mob, net.minecraft.server.level.ServerPlayer target) {
        switch (kind) {
            case STAR_WHALE -> StarWhaleMoves.castFor(move, level, mob, target);
            case TEMPLE_MAMMOTH -> TempleMammothMoves.castFor(move, level, mob, target);
            case ELDER_WORLD_TREE -> ElderWorldTreeMoves.castFor(move, level, mob, target);
            case ECLIPSE_LEVIATHAN -> EclipseLeviathanMoves.castFor(move, level, mob, target);
            case FORGE_COLOSSUS -> ForgeColossusMoves.castFor(move, level, mob, target);
            case CORAL_NAUTILUS -> CoralNautilusMoves.castFor(move, level, mob, target);
            case ASTRAL_SENTINEL -> AstralSentinelMoves.castFor(move, level, mob, target);
            case ASTRAL_CHOIR -> AstralChoirMoves.castFor(move, level, mob, target);
            default -> {
                if (mob instanceof Colossus giant) giant.move(move, level, target);
            }
        }
    }

    private static void verifyRewards(ServerLevel level, Mob boss, BossKind kind, FakePlayer quarry, String prefix) {
        var drops = WorldBosses.reward(level, boss, kind, quarry);
        int staffs = 0, gear = 0, tomes = 0;
        for (ItemStack s : drops) {
            var spell = TomeItem.spellOf(s);
            if (spell != null && spell.tier == 5) tomes++;
            else if (ModItems.isStaff(s) && LootRoller.rarity(s) == LootRoller.Rarity.MYTHIC) staffs++;
            else if (LootRoller.rarity(s) == LootRoller.Rarity.MYTHIC) gear++;
        }
        var lying =
                level.getEntitiesOfClass(ItemEntity.class, boss.getBoundingBox().inflate(12));
        int sparks = lying.stream()
                .filter(e -> e.getItem().is(ModItems.SPARK))
                .mapToInt(e -> e.getItem().getCount())
                .sum();
        boolean head = lying.stream()
                .anyMatch(e -> e.getItem().is(BossHeads.BLOCKS.get(kind).asItem()));
        int wantDrops = kind.cosmic() ? 5 : 3;
        int wantGear = kind.cosmic() ? 2 : 1;
        int wantTomes = kind.cosmic() ? 2 : 1;
        int wantSparks = kind.cosmic() ? Balance.COSMIC_BOSS_SPARKS : Balance.WORLD_BOSS_SPARKS;
        check(
                prefix + "_drops_mythics_sparks_and_its_head",
                drops.size() == wantDrops
                        && staffs == 1
                        && gear == wantGear
                        && tomes == wantTomes
                        && sparks == wantSparks
                        && head,
                staffs + " staff, " + gear + " gear, " + tomes + " tome, " + sparks + " sparks, head " + head);
        lying.forEach(net.minecraft.world.entity.Entity::discard);
        quarry.removeAttached(ModData.BOSS_KILLS);
        var headBlock = BossHeads.BLOCKS.get(kind);
        check(
                prefix + "_head_and_egg_glow",
                headBlock.defaultBlockState().getLightEmission() > 0
                        && headBlock.asItem().getDefaultInstance().hasFoil()
                        && ModEntities.EGGS.get(kind.id).getDefaultInstance().hasFoil(),
                null);
    }

    private static Vec3 localToWorld(Mob mob, double mx, double my, double mz) {
        double a = Math.toRadians(mob.getYRot()), cos = Math.cos(a), sin = Math.sin(a);
        double lx = mx, lz = -mz;
        return new Vec3(mob.getX() + lx * cos - lz * sin, mob.getY() + my, mob.getZ() + lx * sin + lz * cos);
    }

    private static FakePlayer player(ServerLevel level, String uuid, String name, BlockPos at) {
        var p = FakePlayer.get(level, new GameProfile(UUID.fromString(uuid), name));
        p.setGameMode(GameType.CREATIVE);
        p.setPos(Vec3.atBottomCenterOf(at));
        return p;
    }

    private static void put(ServerLevel level, ArrayList<BlockPos> placed, BlockPos pos, BlockState state) {
        level.setBlockAndUpdate(pos, state);
        placed.add(pos);
    }

    private static void clear(ServerLevel level, ArrayList<BlockPos> placed) {
        for (BlockPos pos : placed) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
    }
}
