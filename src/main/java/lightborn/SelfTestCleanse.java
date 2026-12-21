package lightborn;

import static lightborn.SelfTest.check;
import static lightborn.SelfTest.level;

import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemStackWithSlot;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.projectile.hurtingprojectile.LargeFireball;
import net.minecraft.world.entity.projectile.hurtingprojectile.WitherSkull;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level.ExplosionInteraction;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Self-test checks for moon nights, the Cleanse, named bosses and the Chest of Light ward. */
final class SelfTestCleanse {
    private SelfTestCleanse() {}

    static void testMoonNights(BlockPos center) {
        var clock = level.registryAccess().getOrThrow(WorldClocks.OVERWORLD);
        long originalTime = level.getOverworldClockTime();
        level.clockManager().setTotalTicks(clock, Balance.DUSK_TICK);
        LongNights.tick(level.getServer());
        float nightRate = level.clockManager().getInstance(clock).rate();
        level.clockManager().setTotalTicks(clock, Balance.DAWN_TICK);
        LongNights.tick(level.getServer());
        float dayRate = level.clockManager().getInstance(clock).rate();
        double nightTicks = Balance.DAWN_TICK - Balance.DUSK_TICK;
        double ratio = (nightTicks / nightRate) / ((Hordes.DAY_TICKS - nightTicks) / dayRate);
        check("night_matches_day", dayRate == 1 && nightRate == 1 && Math.abs(ratio - 1) < 0.0001, ratio);
        level.clockManager().setTotalTicks(clock, originalTime);
        LongNights.tick(level.getServer());
        var box = new AABB(center).inflate(55, 12, 55);
        int[] scoutCounts = {0, 1, 1, 3, 0, 0, 0, 0};
        boolean schedule = true;
        for (int day = 0; day <= 8; day++) {
            level.clockManager().setTotalTicks(clock, day * Hordes.DAY_TICKS + 18_000);
            var night = Hordes.MoonNight.read(level);
            schedule &= night.day() == day
                    && night.phase().index() == day % 8
                    && night.darkHours()
                    && Hordes.scoutPacks(night.phase()) == scoutCounts[day % 8]
                    && night.latestHunt() == (day < 4 ? -4 : 4);
        }
        check("moon_night_table", schedule, null);

        for (int x = -38; x <= 38; x++)
            for (int z = -38; z <= 38; z++) {
                level.setBlockAndUpdate(center.offset(x, -1, z), Blocks.STONE.defaultBlockState());
            }
        var first = FakePlayer.get(
                level, new GameProfile(UUID.fromString("1c639f33-3645-43e0-8f36-b92eb25a4069"), "MoonTester"));
        var second = FakePlayer.get(
                level, new GameProfile(UUID.fromString("1c639f33-3645-43e0-8f36-b92eb25a4070"), "MoonPartner"));
        first.setPos(center.getX() + 0.5, center.getY(), center.getZ() + 0.5);
        second.setPos(first.getX() + 4, first.getY(), first.getZ());
        var chest = center.offset(0, 0, 2);
        try {
            var pack = Hordes.scoutPack(level, first, false);
            check(
                    "moon_scout_spawn",
                    pack.size() >= 2
                            && pack.size() <= 3
                            && pack.stream()
                                    .allMatch(m -> m.distanceTo(first) >= Balance.HUNTER_SPAWN_MIN
                                            && m.distanceTo(first) <= Balance.HUNTER_SPAWN_MAX
                                            && m.entityTags().contains(Hordes.SCOUT_TAG)
                                            && m.getTarget() == first
                                            && m.getAttributeValue(Attributes.FOLLOW_RANGE)
                                                    >= Balance.HUNTER_FOLLOW_RANGE),
                    pack.size());
            pack.forEach(Mob::discard);
            boolean eve = true;
            int window = (Balance.DAWN_TICK - Balance.SCOUT_START_TICK) / Balance.EVE_PACKS;
            for (int slot = 0; slot < Balance.EVE_PACKS; slot++) {
                var eveNight = moonAt(3, Balance.SCOUT_START_TICK + (slot + 1) * window - 1);
                Hordes.scoutTick(level, first, eveNight);
                var scouts = level.getEntitiesOfClass(
                        Mob.class, box, m -> m.entityTags().contains(Hordes.SCOUT_TAG));
                eve &= scouts.size() >= Balance.EVE_MIN && scouts.size() <= Balance.EVE_MAX;
                scouts.forEach(Mob::discard);
                Hordes.scoutTick(level, first, eveNight);
                eve &= level.getEntitiesOfClass(
                                Mob.class, box, m -> m.entityTags().contains(Hordes.SCOUT_TAG))
                        .isEmpty();
            }
            check("moon_eve_three_packs", eve, null);
            level.setBlockAndUpdate(chest, ModItems.LIGHT_CHEST.defaultBlockState());
            check(
                    "moon_ward_scout_veto",
                    LightWards.covers(level, first.blockPosition())
                            && Hordes.scoutPack(level, first, true).isEmpty()
                            && LightWards.covers(level, chest.east(Balance.LIGHT_WARD_RADIUS))
                            && !LightWards.covers(level, chest.east(Balance.LIGHT_WARD_RADIUS + 1)),
                    null);
            first.setAttached(ModData.WARD_TIER, Balance.WARD_RADII.length - 1); // the largest ward, bought with Sparks
            LightWards.claim(level, chest, first);
            int largestRadius = LightWards.radiusFor(first);
            for (int x = largestRadius - 3; x <= largestRadius + 8; x++)
                for (int z = -30; z <= 30; z++) {
                    level.setBlockAndUpdate(center.offset(x, -1, z), Blocks.STONE.defaultBlockState());
                }
            var approach = Hordes.prepare(level, first.position(), EntityTypes.ZOMBIE, 0, true, null);
            check(
                    "hunt_reaches_largest_ward",
                    approach != null
                            && approach.blockPosition().distSqr(chest) > largestRadius * largestRadius
                            && !LightWards.covers(level, approach.blockPosition())
                            && approach.getAttributeValue(Attributes.FOLLOW_RANGE) > approach.distanceTo(first),
                    approach == null ? "no approach" : approach.position());
            if (approach != null) approach.discard();
            first.removeAttached(ModData.WARD_TIER); // back to the starting ward
            LightWards.updateOwned(first);

            long now = Scheduler.now();
            level.setBlockAndUpdate(chest, ModItems.LIGHT_CHEST.defaultBlockState());
            LightWards.claim(level, chest, first);
            testCleanse(chest, box, first, second, now);
            // The roster is fought from the arena's centre: no ward may stand there (a player inside one cannot
            // strike).
            level.setBlockAndUpdate(chest, Blocks.AIR.defaultBlockState());
            testBossRoster(center, box, first, now);
            testRoamingBosses(center);
            testBossEggs(center.offset(9, 0, 0));
            testStoryBossEggs(center.offset(9, 0, 0));
            testBossRetreat(center.offset(9, 0, 0), first, second);
            level.setBlockAndUpdate(chest, ModItems.LIGHT_CHEST.defaultBlockState());
            // Exercise the boundary with an upgraded ward as well as the starting ward.
            first.setAttached(ModData.WARD_TIER, 2);
            LightWards.claim(level, chest, first);
            testWard(chest, first);
        } finally {
            Cleanse.clear();
            level.removeAttached(ModData.CLEANSE);
            LightWards.suspend(level, chest, false);
            level.setBlockAndUpdate(chest, Blocks.AIR.defaultBlockState());
            check("moon_ward_removed", !LightWards.covers(level, first.blockPosition()), null);
            level.clockManager().setTotalTicks(clock, originalTime);
        }
    }

    private static void testBossEggs(BlockPos feet) {
        BlockPos ground = feet.below();
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(feet), Direction.UP, ground, false);
        var nearby = new AABB(feet).inflate(4, 8, 4);
        for (BossKind kind : BossKind.ALL) {
            var egg = new ItemStack(ModEntities.EGGS.get(kind.id));
            var context = new UseOnContext(level, null, InteractionHand.MAIN_HAND, egg, hit);
            boolean used = egg.getItem().useOn(context).consumesAction();
            var mobs = level.getEntitiesOfClass(Mob.class, nearby, mob -> mob.getType() == kind.body());
            var boss = mobs.size() == 1 ? mobs.getFirst() : null;
            var encounter = Bosses.identity(boss);
            check(
                    kind.id + "_egg_spawns_the_full_named_encounter",
                    used
                            && egg.isEmpty()
                            && encounter != null
                            && encounter.kind() == kind
                            && Monsters.info(boss).rank() == MonsterInfo.BOSS
                            && boss.getName().getString().equals(kind.title)
                            && boss.getHealth() == boss.getMaxHealth(),
                    "mobs=" + mobs.size() + ", encounter=" + encounter);
            if (kind == BossKind.MAELIS && boss != null) {
                float newWidth = boss.getBbWidth();
                Monsters.modifier(
                        boss,
                        Attributes.SCALE,
                        "boss_scale",
                        1,
                        net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
                boss.refreshDimensions();
                float oldWidth = boss.getBbWidth();
                Bosses.track(boss);
                check(
                        "existing_weaver_doubles_in_size",
                        Math.abs(newWidth - 2 * oldWidth) < .001 && Math.abs(newWidth - boss.getBbWidth()) < .001,
                        oldWidth + " -> " + boss.getBbWidth());
            }
            mobs.forEach(Mob::discard);
        }

        // Asterion's centre fits, but its wide body would intersect this block.
        BlockPos obstruction = feet.east(2);
        var previous = level.getBlockState(obstruction);
        level.setBlockAndUpdate(obstruction, Blocks.STONE.defaultBlockState());
        try {
            var egg = new ItemStack(ModEntities.EGGS.get(BossKind.ASTERION.id));
            var context = new UseOnContext(level, null, InteractionHand.MAIN_HAND, egg, hit);
            var result = egg.getItem().useOn(context);
            var mobs = level.getEntitiesOfClass(Mob.class, nearby, mob -> mob.getType() == BossKind.ASTERION.body());
            check(
                    "giant_boss_egg_rejects_an_obstruction_and_keeps_the_egg",
                    !result.consumesAction() && egg.getCount() == 1 && mobs.isEmpty(),
                    result);
            mobs.forEach(Mob::discard);
        } finally {
            level.setBlockAndUpdate(obstruction, previous);
        }
    }

    private static void testStoryBossEggs(BlockPos feet) {
        var player = FakePlayer.get(
                level, new GameProfile(UUID.fromString("140cd8d1-559f-4ecb-bdf7-f5a44477cc76"), "StoryEggTester"));
        int ending = DragonStory.ending(level);
        player.setPos(Vec3.atBottomCenterOf(feet.west(3)));
        var bosses = new java.util.ArrayList<Mob>();
        for (StoryBosses.Kind kind : StoryBosses.Kind.values()) {
            var egg = new ItemStack(ModEntities.EGGS.get(kind.id));
            BlockPos at = feet.south(kind.ordinal() * 9);
            var hit = new BlockHitResult(Vec3.atBottomCenterOf(at), Direction.UP, at.below(), false);
            var context = new UseOnContext(level, player, InteractionHand.MAIN_HAND, egg, hit);
            boolean used = egg.getItem().useOn(context).consumesAction();
            var mob = level
                    .getEntitiesOfClass(
                            Mob.class, new AABB(at).inflate(4, 8, 4), entity -> entity.getType() == kind.body())
                    .stream()
                    .findFirst()
                    .orElse(null);
            check(
                    kind.id + "_egg_starts_a_story_practice_fight",
                    used
                            && egg.isEmpty()
                            && mob != null
                            && mob.getName().getString().equals(kind.title)
                            && Monsters.info(mob).rank() == MonsterInfo.BOSS,
                    mob);
            if (mob != null) bosses.add(mob);
        }
        for (Mob boss : bosses) {
            boss.hurtServer(level, level.damageSources().playerAttack(player), Float.MAX_VALUE);
        }
        check(
                "story_egg_wins_do_not_advance_the_quest",
                bosses.size() == 2
                        && bosses.stream().noneMatch(Mob::isAlive)
                        && DragonStory.ending(level) == ending
                        && !DragonStory.hasFlag(player, 16),
                bosses);
        bosses.forEach(Mob::discard);
    }

    private static void testRoamingBosses(BlockPos center) {
        BlockPos at = center.offset(9, 0, 0);
        var nether = level.getServer().getLevel(net.minecraft.world.level.Level.NETHER);
        boolean outside = !RoamingBosses.validSite(nether, at);
        var briar = Bosses.spawnNamed(level, at, "brambleback");
        var retired = Bosses.spawnNamed(level, at.offset(-7, 0, 9), "veyra");
        boolean bodies = briar instanceof BriarRavager
                && briar.getName().getString().equals("The Briar King")
                && Bosses.identity(briar).kind() == BossKind.BRAMBLEBACK
                && retired == null
                && !ModEntities.EGGS.containsKey("veyra")
                && BossKind.ALL.size() == 39;
        check(
                "roaming_bosses_have_distinct_bodies_and_overworld_spacing",
                bodies
                        && outside
                        && !RoamingBosses.validSite(level, at)
                        && BossHeads.BLOCKS.containsKey(BossKind.BRAMBLEBACK),
                "bodies=" + bodies + ", Overworld only=" + outside);
        if (briar != null) {
            briar.discard();
            Bosses.untrack(briar);
        }
        var orrery = Bosses.spawnNamed(level, at, "asterion");
        var mausoleum = Bosses.spawnNamed(level, at.offset(-12, 0, 8), "osskara");
        boolean ancientBodies = orrery instanceof AncientBoss
                && mausoleum instanceof AncientBoss
                && orrery.getType() == ModEntities.FALLEN_ORRERY
                && mausoleum.getType() == ModEntities.WALKING_MAUSOLEUM
                && orrery.getBbHeight() >= 5.8
                && mausoleum.getBbHeight() >= 5.8
                && orrery.getMaxHealth() >= 450
                && mausoleum.getMaxHealth() >= 450
                && BossHeads.BLOCKS.containsKey(BossKind.ASTERION)
                && BossHeads.BLOCKS.containsKey(BossKind.OSSKARA)
                && BossHeads.BLOCKS.containsKey(BossKind.RIMESHELL)
                && BossHeads.BLOCKS.containsKey(BossKind.BLOOM_STAG)
                && BossHeads.BLOCKS.containsKey(BossKind.TIDEBELL)
                && BossHeads.BLOCKS.containsKey(BossKind.STORMCREST)
                && BossHeads.BLOCKS.containsKey(BossKind.LAMPLIGHTER)
                && BossHeads.BLOCKS.containsKey(BossKind.FOXFIRE)
                && BossHeads.BLOCKS.containsKey(BossKind.SUN_SCARAB)
                && BossHeads.BLOCKS.containsKey(BossKind.MOTH_QUEEN)
                && BossHeads.BLOCKS.containsKey(BossKind.HOARFROST_OWL)
                && BossHeads.BLOCKS.containsKey(BossKind.HARVEST_WIGHT)
                && BossHeads.BLOCKS.containsKey(BossKind.LIGHTKEEPER)
                && BossHeads.BLOCKS.containsKey(BossKind.SKYRAY)
                && BossHeads.BLOCKS.containsKey(BossKind.TERRACOTTA_TITAN)
                && BossHeads.BLOCKS.containsKey(BossKind.CANOPY_SERPENT)
                && BossHeads.BLOCKS.containsKey(BossKind.CINDER_MANTIS)
                && BossHeads.BLOCKS.containsKey(BossKind.STAINED_SERAPH)
                && BossHeads.BLOCKS.containsKey(BossKind.JACKAL_JUDGE)
                && BossHeads.BLOCKS.containsKey(BossKind.THUNDER_DRUMMER)
                && BossHeads.BLOCKS.containsKey(BossKind.WITCH_HUT);
        check("ancient_roamers_have_boss_sized_bodies_and_trophies", ancientBodies, ancientBodies);
        if (orrery != null) {
            orrery.discard();
            Bosses.untrack(orrery);
        }
        if (mausoleum != null) {
            mausoleum.discard();
            Bosses.untrack(mausoleum);
        }
        Vec3 start = Vec3.atBottomCenterOf(at), end = start.add(8, 0, 0);
        var biomes = level.registryAccess().lookupOrThrow(Registries.BIOME);
        var habitats = List.of(
                        Biomes.PLAINS,
                        Biomes.SWAMP,
                        Biomes.FOREST,
                        Biomes.WINDSWEPT_HILLS,
                        Biomes.DESERT,
                        Biomes.SNOWY_PLAINS,
                        Biomes.CHERRY_GROVE,
                        Biomes.BEACH,
                        Biomes.DARK_FOREST,
                        Biomes.TAIGA,
                        Biomes.JUNGLE,
                        Biomes.BADLANDS)
                .stream()
                .map(key -> RoamingBosses.candidates(biomes.getOrThrow(key)))
                .toList();
        var roamers = new java.util.HashSet<BossKind>();
        habitats.forEach(roamers::addAll);
        check(
                "all_active_non_story_bosses_have_roaming_habitats_several_per_biome",
                roamers.equals(new java.util.HashSet<>(
                                BossKind.ALL.stream().filter(k -> !k.world()).toList()))
                        && habitats.stream().allMatch(list -> list.size() >= 2),
                habitats);
        check(
                "retired_bosses_have_no_spawn_eggs_or_named_summon",
                BossKind.RETIRED_IDS.stream().noneMatch(ModEntities.EGGS::containsKey)
                        && BossKind.RETIRED_IDS.stream().allMatch(id -> Bosses.spawnNamed(level, at, id) == null),
                BossKind.RETIRED_IDS);
        var oldBoss = ModEntities.DEADEYE_SKELETON.create(level, EntitySpawnReason.LOAD);
        oldBoss.setPos(start);
        oldBoss.setAttached(ModData.BOSS_IDENTITY, Bosses.Encounter.normal(BossKind.VEXMORA));
        Monsters.setRank(oldBoss, MonsterInfo.BOSS);
        level.addFreshEntity(oldBoss);
        check("saved_retired_boss_is_discarded", oldBoss.isRemoved(), oldBoss);
        check(
                "roaming_boss_telegraphs_leave_dodge_space",
                RoamingBossMoves.inLane(start.add(4, 0, .7), start, end, 1.25)
                        && !RoamingBossMoves.inLane(start.add(4, 0, 1.7), start, end, 1.25),
                "side-step charge");
        check(
                "ancient_boss_attacks_leave_center_and_corner_routes",
                AncientBossMoves.inCorona(start.add(5, 0, 0), start)
                        && !AncientBossMoves.inCorona(start.add(2, 0, 0), start)
                        && AncientBossMoves.onBellFront(start.add(5, 0, 2), start, 5)
                        && !AncientBossMoves.onBellFront(start.add(5, 0, 5), start, 5),
                "the corona leaves its center free and the bell front leaves the diagonals clear");
    }

    private static void testBossRetreat(BlockPos at, ServerPlayer first, ServerPlayer second) {
        var boss = Bosses.spawnNamed(level, at, "brambleback");
        check("retreat_test_boss_spawned", boss != null, at);
        if (boss == null) return;
        var hit = level.damageSources().mobAttack(boss);
        Bosses.rememberDeath(first, hit);
        boolean firstLossKeepsBoss = boss.isAlive() && Bosses.revengeFor(first) != null;
        Bosses.rememberDeath(second, hit);
        boolean separatePlayers = boss.isAlive() && Bosses.revengeFor(second) != null;
        Bosses.rememberDeath(first, level.damageSources().indirectMagic(boss, boss));
        check(
                "boss_retreats_after_two_losses_by_the_same_player",
                firstLossKeepsBoss && separatePlayers && boss.isRemoved() && Bosses.revengeFor(first) == null,
                "first loss=" + firstLossKeepsBoss + ", separate players=" + separatePlayers);
        second.removeAttached(ModData.BOSS_GRUDGE);
        if (!boss.isRemoved()) {
            Bosses.untrack(boss);
            boss.discard();
        }
    }

    private static void testBossRoster(BlockPos center, AABB box, FakePlayer hunter, long now) {
        var collector = FakePlayer.get(
                level, new GameProfile(UUID.fromString("92780c4a-cc50-4331-a9fb-208a4bd42f7e"), "RosterTester"));
        collector.setPos(Vec3.atBottomCenterOf(center));
        boolean roster = true, guaranteed = true, enrage = false, order = true;
        for (BossKind kind : BossKind.ROSTER) {
            int index = kind.ordinal();
            order &= BossKind.scheduled(index + 2, level.getRandom()) == kind;
            double angle = index * Math.PI / 3;
            var at = center.offset((int) Math.round(19 * Math.cos(angle)), 0, (int) Math.round(19 * Math.sin(angle)));
            var boss = Bosses.spawn(level, at, Bosses.Encounter.normal(kind));
            if (boss == null) {
                roster = false;
                continue;
            }
            roster &= boss.getType() == kind.body()
                    && boss.getName().getString().equals(kind.title)
                    && !boss.isCustomNameVisible()
                    && boss.getAttributeValue(Attributes.SCALE) == (kind == BossKind.MAELIS ? 4 : 2)
                    && (!(boss instanceof GiantZombie giant) || !giant.isSunSensitive());
            if (kind == BossKind.MAELIS) {
                Bosses.rememberDeath(hunter, level.damageSources().mobAttack(boss));
            }
            if (kind == BossKind.GORATH) {
                boss.setHealth(boss.getMaxHealth() * 0.49f);
                Bosses.tick(level.getServer());
                enrage = Bosses.enraged(boss)
                        && boss.getAttribute(Attributes.MAX_HEALTH).getBaseValue() == Balance.GORATH_BASE_HEALTH
                        && Math.abs(Bosses.modifyDamage(boss, 100) - 100 * Balance.GORATH_ENRAGED_DAMAGE) < 0.01
                        && level.getEntitiesOfClass(
                                                GiantZombie.class,
                                                new AABB(at).inflate(8),
                                                m -> m.entityTags().contains(Bosses.ADD_TAG))
                                        .size()
                                == Balance.GORATH_ENRAGE_GIANTS;
            }
            int before = trophyCount(box, kind);
            boss.hurtServer(level, level.damageSources().playerAttack(collector), Float.MAX_VALUE);
            guaranteed &= trophyCount(box, kind) == before + 1;
        }
        check("named_boss_roster_and_rotation", roster && order, null);
        check("zomboid_enrages", enrage, null);
        var history = collector.getAttachedOrElse(ModData.BOSS_KILLS, List.of());
        check(
                "boss_first_trophies",
                guaranteed && history.size() == BossKind.ROSTER.size(),
                "dropped=" + guaranteed + ", first kills=" + history);
        testBossSpawnSources(center, collector);
        testEclipse(center, collector);
        testRetiredItems();
        testOldStormRodInventories();

        hunter.setAttached(ModData.BOSS_KILLS, List.of(BossKind.MAELIS));
        var night = moonAt(36, Balance.DUSK_TICK);
        var chest = center.offset(0, 0, 2);
        level.setBlockAndUpdate(chest, ModItems.LIGHT_CHEST.defaultBlockState());
        LightWards.claim(level, chest, hunter);
        hunter.getInventory().add(new ItemStack(ModItems.SPARK, ChestStations.PRICE));
        ChestStations.purchase(hunter, chest, ChestStations.Station.CLEANSE.ordinal());
        hunter.getInventory().add(new ItemStack(ModItems.DARK_SHARD, Balance.CLEANSE_BOSS_SHARDS));
        boolean begun =
                Cleanse.begin(hunter, chest, Balance.CLEANSE_BOSS_SHARDS).isEmpty();
        var solo = List.<ServerPlayer>of(hunter);
        boolean revenge = false;
        int bosses = 0;
        String bossSeen = "none";
        for (int elapsed = 0; elapsed < 6_000 && Cleanse.running(); elapsed += Hordes.POLL_TICKS) {
            Cleanse.tick(level, night, solo, now + elapsed);
            for (Mob m : hunters(box)) {
                var identity = Bosses.identity(m);
                if (identity != null) {
                    bosses++;
                    revenge |= identity.kind() == BossKind.MAELIS
                            && identity.revenge().isPresent()
                            && Monsters.info(m).rank() == MonsterInfo.BOSS;
                    bossSeen =
                            identity.kind() + " revenge=" + identity.revenge().isPresent() + " rank="
                                    + Monsters.info(m).rank();
                }
                m.damageCooldownTime = 0; // the world does not tick here, so hit immunity would never wear off
                m.hurtServer(level, level.damageSources().playerAttack(hunter), Float.MAX_VALUE);
            }
        }
        check(
                "boss_grudge_next_cleanse",
                begun
                        && revenge
                        && bosses == 1
                        && !Cleanse.running()
                        && hunter.getAttached(ModData.BOSS_GRUDGE) == null,
                "begun=" + begun + " revenge=" + revenge + " bosses=" + bosses + " seen=" + bossSeen + " grudge="
                        + hunter.getAttached(ModData.BOSS_GRUDGE));
        level.setBlockAndUpdate(chest, Blocks.AIR.defaultBlockState());
    }

    private static int trophyCount(AABB box, BossKind kind) {
        var head = BossHeads.BLOCKS.get(kind).asItem();
        return level.getEntitiesOfClass(ItemEntity.class, box, e -> e.getItem().is(head)).stream()
                .mapToInt(e -> e.getItem().getCount())
                .sum();
    }

    private static void testBossSpawnSources(BlockPos center, FakePlayer player) {
        player.setPos(Vec3.atBottomCenterOf(center));
        player.setYRot(-90);
        player.setXRot(0);
        boolean cast = Bosses.summonNear(level, player);
        var summoned = level.getEntitiesOfClass(
                Mob.class,
                new AABB(center).inflate(10),
                m -> m.isAlive() && Bosses.identity(m) != null && m.getTarget() == player);
        check(
                "boss_summon_named",
                cast
                        && summoned.size() == 1
                        && summoned.getFirst().getType()
                                == Bosses.identity(summoned.getFirst()).kind().body(),
                summoned.size());
        summoned.forEach(Mob::discard);

        var original = EntityTypes.HUSK.create(level, EntitySpawnReason.NATURAL);
        var position = center.west(9);
        original.setPos(Vec3.atBottomCenterOf(position));
        Monsters.setRank(original, MonsterInfo.NORMAL);
        level.addFreshEntity(original);
        boolean replaced = Bosses.replaceWild(level, original, level.getRandom());
        var wild = level.getEntitiesOfClass(
                Mob.class, new AABB(position).inflate(3), m -> m.isAlive() && Bosses.identity(m) != null);
        check(
                "boss_wild_named",
                replaced
                        && original.isRemoved()
                        && wild.size() == 1
                        && wild.getFirst().getType()
                                == Bosses.identity(wild.getFirst()).kind().body(),
                wild.size());
        wild.forEach(Mob::discard);
    }

    private static void testEclipse(BlockPos center, FakePlayer player) {
        var dummy = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
        dummy.setPos(Vec3.atBottomCenterOf(center.north(2)));
        Monsters.setRank(dummy, MonsterInfo.NORMAL);
        level.addFreshEntity(dummy);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.STARTER_STAFF));
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModItems.TOMES.get(Spell.ECLIPSE)));
        dummy.setTarget(player);
        boolean cast = Spells.cast(player, player.getOffhandItem());
        dummy.setTarget(player);
        check(
                "eclipse_drops_enemy_targets",
                cast
                        && BossTrophies.concealed(player)
                        && dummy.getTarget() == null
                        && !dummy.canAttack(player)
                        && player.getCooldowns().isOnCooldown(player.getOffhandItem()),
                null);
        // Striking anything ends Eclipse (owner, 2026-11-22); a block placed or broken does not.
        boolean kept = BossTrophies.concealed(player);
        dummy.damageCooldownTime = 0;
        dummy.hurtServer(level, level.damageSources().playerAttack(player), 1);
        check("eclipse_ends_on_a_strike", kept && !BossTrophies.concealed(player), "before=" + kept);
        dummy.discard();
    }

    private static void testRetiredItems() {
        var removed = new java.util.ArrayList<>(List.of(
                "unbroken_plate",
                "storm_staff",
                "thornwood_staff",
                "archmage_staff",
                "adept_staff",
                "apprentice_staff",
                "bone_staff",
                "bonecallers_staff"));
        for (String retired : BossKind.RETIRED_IDS) {
            removed.add(retired + "_head");
            removed.add(retired + "_spawn_egg");
        }
        check(
                "retired_items_are_unregistered",
                removed.stream().noneMatch(id -> BuiltInRegistries.ITEM.containsKey(ModItems.id(id))),
                removed);
        var ops = level.registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE);
        var encoded = com.google.gson.JsonParser.parseString("""
                [{"id":"lightborn:unbroken_plate","count":1},
                 {"item":{"id":"lightborn:veyra_head","count":1},"quantity":3},
                 {"item":{"id":"lightborn:storm_staff","count":1},"quantity":1},
                 {"id":"lightborn:storm_staff","count":1},
                 {"item":{"id":"lightborn:thornwood_staff","count":1},"quantity":2},
                 {"id":"lightborn:archmage_staff","count":1},
                 {"id":"lightborn:adept_staff","count":1},
                 {"id":"lightborn:apprentice_staff","count":1},
                 {"item":{"id":"minecraft:oak_log","count":1},"quantity":80},
                 {"item":{"id":"lightborn:bone_staff","count":1},"quantity":1},
                 {"id":"lightborn:bonecallers_staff","count":1},
                 {"item":{"id":"lightborn:ashbringer","count":1},"quantity":1}]
                """);
        var remaining = ModData.CHEST_STORAGE_CODEC.parse(ops, encoded).result().orElse(List.of());
        check(
                "old_chest_storage_drops_removed_boss_items_and_keeps_other_stacks",
                remaining.size() == 2
                        && remaining.getFirst().is(Items.OAK_LOG)
                        && remaining.getFirst().getCount() == 80
                        && remaining.get(1).is(ModItems.FIRE_STAFF),
                remaining);
    }

    private static void testOldStormRodInventories() {
        var player = FakePlayer.get(
                level, new GameProfile(UUID.fromString("493dde65-963c-4a06-a307-7d686b9d45b1"), "RetiredItemTester"));
        net.minecraft.nbt.CompoundTag legacy;
        try {
            legacy = TagParser.parseCompoundFully("""
                    {Inventory:[
                      {Slot:0b,id:"lightborn:storm_staff",count:1},
                      {Slot:1b,id:"lightborn:diamond_storm_staff",count:1},
                      {Slot:4b,id:"lightborn:bone_staff",count:1},
                      {Slot:2b,id:"minecraft:shulker_box",count:1,components:{"minecraft:container":[
                        {slot:0,item:{id:"lightborn:storm_staff",count:1}},
                        {slot:1,item:{id:"minecraft:diamond",count:4}}
                      ]}},
                      {Slot:3b,id:"minecraft:bundle",count:1,components:{"minecraft:bundle_contents":[
                        {id:"lightborn:storm_staff",count:1},{id:"minecraft:oak_log",count:3}
                      ]}}
                    ],EnderItems:[
                      {Slot:0b,id:"lightborn:storm_staff",count:1},
                      {Slot:2b,id:"lightborn:bonecallers_staff",count:1},
                      {Slot:1b,id:"minecraft:emerald",count:2}
                    ]}
                    """);
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException error) {
            throw new IllegalStateException("Invalid legacy Storm Rod inventory fixture", error);
        }
        var input = TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), legacy);
        var inventory = player.getInventory();
        inventory.load(input.listOrEmpty("Inventory", ItemStackWithSlot.CODEC));
        var enderChest = player.getEnderChestInventory();
        enderChest.fromSlots(input.listOrEmpty("EnderItems", ItemStackWithSlot.CODEC));
        var boxed = inventory
                .getItem(2)
                .getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY)
                .nonEmptyItemCopyStream()
                .toList();
        var bundled = inventory
                .getItem(3)
                .getOrDefault(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY)
                .itemCopies()
                .toList();
        check(
                "retired_staffs_leave_loaded_player_and_ender_chest_inventories",
                inventory.getItem(0).isEmpty()
                        && inventory.getItem(1).is(ModItems.STORM_STAFF)
                        && inventory.getItem(4).isEmpty()
                        && enderChest.getItem(0).isEmpty()
                        && enderChest.getItem(1).is(Items.EMERALD)
                        && enderChest.getItem(2).isEmpty()
                        && enderChest.getItem(1).getCount() == 2,
                inventory.getItem(0) + " / " + enderChest.getItem(0));
        check(
                "old_storm_rod_preserves_shulkers_bundles_and_their_other_contents",
                inventory.getItem(2).is(Items.SHULKER_BOX)
                        && inventory.getItem(3).is(Items.BUNDLE)
                        && boxed.size() == 1
                        && boxed.getFirst().is(Items.DIAMOND)
                        && boxed.getFirst().getCount() == 4
                        && bundled.size() == 1
                        && bundled.getFirst().is(Items.OAK_LOG)
                        && bundled.getFirst().getCount() == 3,
                boxed + " / " + bundled);
    }

    private static void testWard(BlockPos chest, FakePlayer player) {
        int radius = LightWards.radiusAt(level, chest);
        var mutantType = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse("mutantmonsters:mutant_creeper"));
        var mutant = (Mob) mutantType.create(level, EntitySpawnReason.NATURAL);
        // Make the underlying vanilla checks pass so this comparison isolates the actual mixin veto.
        var candidate = new Zombie(EntityTypes.ZOMBIE, level) {
            @Override
            public boolean checkSpawnRules(LevelAccessor world, EntitySpawnReason reason) {
                return true;
            }

            @Override
            public boolean checkSpawnObstruction(LevelReader world) {
                return true;
            }
        };
        try {
            var naturalCheck = NaturalSpawner.class.getDeclaredMethod(
                    "isValidPositionForMob", ServerLevel.class, Mob.class, double.class);
            naturalCheck.setAccessible(true);
            var inside = Vec3.atBottomCenterOf(chest.east(radius));
            var outside = Vec3.atBottomCenterOf(chest.east(radius + 1));
            candidate.setPos(inside);
            boolean ordinaryInside = (boolean) naturalCheck.invoke(null, level, candidate, 1024.0);
            candidate.getAttribute(Attributes.MAX_HEALTH).setBaseValue(Monsters.HEAVY_HEALTH);
            boolean heavyVeto = !(boolean) naturalCheck.invoke(null, level, candidate, 1024.0);
            candidate.setPos(outside);
            boolean heavyOutside = (boolean) naturalCheck.invoke(null, level, candidate, 1024.0);
            mutant.setPos(inside);
            boolean mutantVeto = LightWards.preventsNaturalSpawn(level, mutant);
            var rim = Vec3.atCenterOf(chest).add(radius + 1, 3, 0);
            candidate.snapTo(rim.x, rim.y, rim.z);
            candidate.tickCount = 30;
            candidate.setPos(rim.add(-12, -6, 0));
            var diagonal = new Vec3(-12, -.25, 1);
            var stopped = LightWards.limitMovement(candidate, diagonal);
            check(
                    "ward_rejects_direct_positions_without_pushing_mobs_down",
                    candidate.position().distanceToSqr(rim) < .0001 && stopped.y >= diagonal.y - .0001,
                    candidate.position() + " " + stopped);
            Entity fromEgg = mutantType.spawn(level, chest.west(15), EntitySpawnReason.SPAWN_ITEM_USE);
            check(
                    "ward_natural_hostile_boundary",
                    heavyVeto
                            && heavyOutside
                            && !ordinaryInside
                            && mutantVeto
                            && fromEgg != null
                            && !Bosses.canSpawnWild(level, chest),
                    "heavy inside veto=" + heavyVeto + ", heavy outside=" + heavyOutside + ", ordinary inside="
                            + ordinaryInside + ", mutant veto=" + mutantVeto + ", egg=" + (fromEgg != null));
            if (fromEgg != null) fromEgg.discard();

            var minionType = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse("mutantmonsters:creeper_minion"));
            var hostile =
                    (net.minecraft.world.entity.TamableAnimal) minionType.create(level, EntitySpawnReason.MOB_SUMMONED);
            hostile.setOwner(mutant);
            hostile.setPos(inside);
            var pet =
                    (net.minecraft.world.entity.TamableAnimal) minionType.create(level, EntitySpawnReason.MOB_SUMMONED);
            pet.setOwner(player);
            pet.setPos(inside);
            level.addFreshEntity(hostile);
            check(
                    "ward_vetoes_mutant_minion_before_aggro",
                    hostile.isRemoved() && !LightWards.rejectsCreeperMinion(level, pet),
                    null);
            pet.discard();

            var creeper = EntityTypes.CREEPER.create(level, EntitySpawnReason.COMMAND);
            var protectedBlock = chest.east(radius);
            var exposedBlock = chest.east(radius + 1);
            Vec3 blast = Vec3.atCenterOf(exposedBlock).add(-0.55, 0, -1.25);
            var pig = EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
            pig.setPos(Vec3.atBottomCenterOf(chest.offset(radius + 3, 0, -2)));
            pig.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
            pig.setHealth(pig.getMaxHealth());
            level.addFreshEntity(pig);
            var shelteredPig = EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
            shelteredPig.setPos(Vec3.atBottomCenterOf(chest.offset(radius - 2, 0, -2)));
            level.addFreshEntity(shelteredPig);
            level.setBlockAndUpdate(protectedBlock, Blocks.GLASS.defaultBlockState());
            level.setBlockAndUpdate(exposedBlock, Blocks.GLASS.defaultBlockState());
            explodeForWard(creeper, blast, false, ExplosionInteraction.MOB);
            check(
                    "ward_creeper_blast_boundary",
                    level.getBlockState(protectedBlock).is(Blocks.GLASS)
                            && level.getBlockState(exposedBlock).isAir(),
                    null);
            check(
                    "ward_blast_entity_damage",
                    pig.getHealth() < pig.getMaxHealth()
                            && pig.getDeltaMovement().lengthSqr() > 0
                            && shelteredPig.getHealth() == shelteredPig.getMaxHealth(),
                    pig.getHealth() + "/" + pig.getMaxHealth() + " outside, " + shelteredPig.getHealth()
                            + " sheltered");
            pig.discard();
            shelteredPig.discard();
            creeper.discard();

            var ghast = EntityTypes.GHAST.create(level, EntitySpawnReason.COMMAND);
            var fireball = new LargeFireball(level, ghast, new Vec3(1, 0, 0), 4);
            var ghastWall = chest.north(12);
            level.setBlockAndUpdate(ghastWall, Blocks.GLASS.defaultBlockState());
            var fireOrigin = ghastWall.east();
            explodeForWard(fireball, Vec3.atCenterOf(fireOrigin), true, ExplosionInteraction.MOB);
            boolean noFire = true;
            for (BlockPos at : BlockPos.betweenClosed(fireOrigin.offset(-5, 0, -5), fireOrigin.offset(5, 3, 5))) {
                if (LightWards.covers(level, at))
                    noFire &= !level.getBlockState(at).is(BlockTags.FIRE);
            }
            check("ward_ghast_blast_and_fire", level.getBlockState(ghastWall).is(Blocks.GLASS) && noFire, null);
            fireball.discard();
            ghast.discard();

            var wither = EntityTypes.WITHER.create(level, EntitySpawnReason.COMMAND);
            var skull = new WitherSkull(level, wither, new Vec3(1, 0, 0));
            var skullWall = chest.west(13);
            level.setBlockAndUpdate(skullWall, Blocks.GLASS.defaultBlockState());
            explodeForWard(skull, Vec3.atCenterOf(skullWall.south()), false, ExplosionInteraction.MOB);
            check("ward_wither_skull", level.getBlockState(skullWall).is(Blocks.GLASS), null);
            skull.discard();
            wither.discard();

            var mutantWall = chest.south(13);
            level.setBlockAndUpdate(mutantWall, Blocks.GLASS.defaultBlockState());
            mutant.setPos(Vec3.atCenterOf(mutantWall.east()));
            var mutantBlast = Class.forName("fuzs.mutantmonsters.common.world.level.MutatedExplosionHelper")
                    .getMethod("explode", Entity.class, float.class, boolean.class, ExplosionInteraction.class);
            mutantBlast.invoke(null, mutant, 4f, true, ExplosionInteraction.MOB);
            check("ward_real_mutant_blast", level.getBlockState(mutantWall).is(Blocks.GLASS), null);

            var tntWall = chest.east(12);
            level.setBlockAndUpdate(tntWall, Blocks.GLASS.defaultBlockState());
            blast = Vec3.atCenterOf(tntWall.south());
            var tnt = new PrimedTnt(level, blast.x, blast.y, blast.z, player);
            explodeForWard(tnt, blast, false, ExplosionInteraction.TNT);
            check("ward_player_tnt_unfiltered", level.getBlockState(tntWall).isAir(), null);
            tnt.discard();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not run the ward tests through the game hooks", e);
        } finally {
            mutant.discard();
            candidate.discard();
        }
    }

    private static void explodeForWard(Entity source, Vec3 at, boolean fire, ExplosionInteraction type) {
        level.explode(source, at.x, at.y, at.z, 4, fire, type);
    }

    /** The Cleanse at a claimed chest: gates, the fee, the suspended ward, the wave, the cache, resume, dawn, defeat. */
    private static void testCleanse(BlockPos chest, AABB box, FakePlayer player, FakePlayer bystander, long now) {
        var solo = List.<ServerPlayer>of(player);
        // The cache's gear comes in the materials the caller has mined: this caller has mined all three.
        player.setAttached(OreTiers.MINED, 7);
        var day = moonAt(29, 1000);
        boolean gates = Cleanse.problem(level, chest, day) != null
                && Cleanse.problem(level, chest.east(3), moonAt(29, Balance.DUSK_TICK)) != null;
        var night = moonAt(29, Balance.DUSK_TICK);
        gates &= Cleanse.problem(level, chest, night) == null;
        player.removeAttached(ChestTabs.FOUNTAINS_BEATEN);
        String early = Cleanse.begin(player, chest, 1);
        gates &= early.contains("20 Sparks") && !ChestTabs.cleanse(player);
        player.getInventory().add(new ItemStack(ModItems.SPARK, ChestStations.PRICE));
        String purchase = ChestStations.purchase(player, chest, ChestStations.Station.CLEANSE.ordinal());
        gates &= purchase.startsWith("Opened") && ChestTabs.cleanse(player) && !ChestTabs.travel(player);
        player.getInventory().add(new ItemStack(ModItems.DARK_SHARD, 2));
        String short_ = Cleanse.begin(player, chest, 3);
        gates &= short_.startsWith("You carry only 2") && !Cleanse.running();
        check("cleanse_gates", gates, early + " / " + short_);
        check(
                "cleanse_beaten_at_nine_in_ten",
                Cleanse.beatenAt(20) == 18 && Cleanse.beatenAt(10) == 9 && Cleanse.beatenAt(30) == 27,
                Cleanse.beatenAt(20));

        player.getInventory().add(new ItemStack(ModItems.DARK_SHARD, 1));
        String began = Cleanse.begin(player, chest, 3);
        var inside = Vec3.atCenterOf(chest).add(3, 0, 0);
        check(
                "cleanse_starts_and_lifts_shield",
                began.isEmpty()
                        && Cleanse.running()
                        && player.getInventory().countItem(ModItems.DARK_SHARD) == 0
                        && LightWards.suspended(level, chest)
                        && !LightWards.contains(level, inside)
                        && LightWards.covers(level, BlockPos.containing(inside))
                        && Cleanse.problem(level, chest, night) != null,
                began);

        Cleanse.tick(level, night, solo, now);
        var opening = hunters(box);
        check(
                "cleanse_wave_from_beyond_the_ward",
                !opening.isEmpty()
                        && opening.size() <= Balance.HUNT_PACK_MAX
                        && opening.stream()
                                .allMatch(m -> chest.equals(m.getHomePosition())
                                        && Monsters.info(m).rank() == MonsterInfo.NORMAL
                                        && m.getTarget() == player
                                        && !LightWards.covers(level, m.blockPosition())),
                opening.size());
        var drops = existing(box);
        long cleared = player.getAttachedOrElse(ModData.HUNTS_CLEARED, 0L);
        int[] killed = killAll(player, night, solo, box, now);
        var prizes = level.getEntitiesOfClass(ItemEntity.class, box, e -> !drops.contains(e.getUUID()));
        long gear = prizes.stream()
                .filter(e -> LootBeams.rarityOf(e) >= 0 && e.distanceToSqr(Vec3.atCenterOf(chest)) < 9)
                .count();
        check(
                "cleanse_one_wave_cleared_pays",
                killed[0] >= Cleanse.beatenAt(Cleanse.size(1, 3))
                        && killed[0] <= Cleanse.size(1, 3)
                        && killed[1] == 0
                        && gear == Balance.cleanseItems(3)
                        && !Cleanse.running()
                        && !LightWards.suspended(level, chest)
                        && LightWards.contains(level, inside)
                        && level.getAttached(ModData.CLEANSE) == null
                        && player.getAttachedOrElse(ModData.HUNTS_CLEARED, 0L) == cleared + 1,
                "killed=" + killed[0] + "/" + Cleanse.size(1, 3) + " bosses=" + killed[1] + " gear=" + gear
                        + " running=" + Cleanse.running() + " suspended=" + LightWards.suspended(level, chest)
                        + " inside=" + LightWards.contains(level, inside) + " saved="
                        + (level.getAttached(ModData.CLEANSE) != null) + " cleared="
                        + (player.getAttachedOrElse(ModData.HUNTS_CLEARED, 0L) - cleared));

        player.getInventory().add(new ItemStack(ModItems.DARK_SHARD, Balance.CLEANSE_MAX_SHARDS));
        Cleanse.begin(player, chest, Balance.CLEANSE_MAX_SHARDS);
        var before = existing(box);
        killed = killAll(player, night, solo, box, now);
        prizes = level.getEntitiesOfClass(ItemEntity.class, box, e -> !before.contains(e.getUUID()));
        gear = prizes.stream()
                .filter(e -> LootBeams.rarityOf(e) >= 0 && e.distanceToSqr(Vec3.atCenterOf(chest)) < 9)
                .count();
        long legendary = prizes.stream()
                .filter(e -> LootBeams.rarityOf(e) == LootRoller.Rarity.LEGENDARY.ordinal()
                        && e.distanceToSqr(Vec3.atCenterOf(chest)) < 9)
                .count();
        check(
                "cleanse_ten_shards_one_boss",
                killed[1] == 1
                        && killed[0] >= Cleanse.beatenAt(Cleanse.size(1, Balance.CLEANSE_MAX_SHARDS)) + 1
                        && killed[0] <= Cleanse.size(1, Balance.CLEANSE_MAX_SHARDS) + 1
                        && gear == Balance.cleanseItems(Balance.CLEANSE_MAX_SHARDS)
                        && legendary >= 1
                        && !Cleanse.running(),
                "killed=" + killed[0] + "/" + (Cleanse.size(1, Balance.CLEANSE_MAX_SHARDS) + 1) + " bosses=" + killed[1]
                        + " gear=" + gear + "/" + Balance.cleanseItems(Balance.CLEANSE_MAX_SHARDS) + " legendary="
                        + legendary + " running=" + Cleanse.running() + " " + Cleanse.debug());

        player.getInventory().add(new ItemStack(ModItems.DARK_SHARD, 1));
        Cleanse.begin(player, chest, 1);
        Cleanse.tick(level, night, solo, now);
        var first = hunters(box);
        var saved = level.getAttached(ModData.CLEANSE);
        Cleanse.clear();
        boolean retained = saved != null
                && saved.equals(level.getAttached(ModData.CLEANSE))
                && !Cleanse.running()
                && first.stream().allMatch(Mob::isRemoved);
        Cleanse.tick(level, night, solo, now + 1);
        check(
                "cleanse_resumes_after_restart",
                retained
                        && Cleanse.active(player)
                        && LightWards.suspended(level, chest)
                        && !hunters(box).isEmpty(),
                null);

        var alive = hunters(box);
        int sparks = player.getInventory().countItem(ModItems.SPARK);
        Cleanse.tick(level, moonAt(29, Balance.DAWN_TICK), solo, now + 2);
        check(
                "cleanse_dawn_ends_it",
                !alive.isEmpty()
                        && !Cleanse.running()
                        && level.getAttached(ModData.CLEANSE) == null
                        && !LightWards.suspended(level, chest)
                        && player.getInventory().countItem(ModItems.DARK_SHARD) == 0
                        && player.getInventory().countItem(ModItems.SPARK) == sparks + Balance.HUNT_SURVIVE_SPARKS
                        && alive.stream().noneMatch(m -> m.entityTags().contains(Hordes.HUNTER_TAG)),
                "alive=" + alive.size() + " running=" + Cleanse.running() + " saved="
                        + (level.getAttached(ModData.CLEANSE) != null) + " suspended="
                        + LightWards.suspended(level, chest) + " shards="
                        + player.getInventory().countItem(ModItems.DARK_SHARD) + " sparks+"
                        + (player.getInventory().countItem(ModItems.SPARK) - sparks) + "/"
                        + Balance.HUNT_SURVIVE_SPARKS);
        alive.forEach(Mob::discard);

        night = moonAt(37, Balance.DUSK_TICK);
        player.getInventory().add(new ItemStack(ModItems.DARK_SHARD, 1));
        Cleanse.begin(player, chest, 1);
        Cleanse.tick(level, night, solo, now);
        var defeat = hunters(box);
        Cleanse.onDeath(player); // FakePlayer refuses damage, so exercise the same death event directly.
        boolean paused = Cleanse.running();
        Cleanse.onDeath(player);
        check(
                "cleanse_lost_after_two_deaths",
                paused && !Cleanse.running() && !LightWards.suspended(level, chest),
                null);
        defeat.forEach(Mob::discard);
        check("cleanse_bystander_untouched", !Cleanse.active(bystander), null);
    }

    private static java.util.Set<UUID> existing(AABB box) {
        return level.getEntitiesOfClass(ItemEntity.class, box).stream()
                .map(Entity::getUUID)
                .collect(Collectors.toSet());
    }

    /** Kills every monster the Cleanse sends until it ends: {monsters killed, bosses among them}. */
    private static int[] killAll(
            FakePlayer killer, Hordes.MoonNight night, List<ServerPlayer> players, AABB box, long now) {
        int[] killed = new int[2];
        var seen = new java.util.HashSet<UUID>();
        for (int elapsed = 0; elapsed < 12_000 && Cleanse.running(); elapsed += Hordes.POLL_TICKS) {
            Cleanse.tick(level, night, players, now + elapsed);
            for (Mob m : hunters(box)) {
                if (seen.add(m.getUUID())) {
                    killed[0]++;
                    if (Lightborn.isBoss(m)) killed[1]++;
                }
                // The world does not tick here, so hit immunity never wears off: without this a Syrith boss, who
                // revives once, survives the second blow and the Cleanse never ends (a flaky failure, 2026-11-17).
                m.damageCooldownTime = 0;
                m.hurtServer(level, level.damageSources().playerAttack(killer), Float.MAX_VALUE);
            }
        }
        return killed;
    }

    private static Hordes.MoonNight moonAt(int day, int tick) {
        var clock = level.registryAccess().getOrThrow(WorldClocks.OVERWORLD);
        level.clockManager().setTotalTicks(clock, day * Hordes.DAY_TICKS + tick);
        return Hordes.MoonNight.read(level);
    }

    private static List<Mob> hunters(AABB box) {
        return level.getEntitiesOfClass(
                Mob.class, box, m -> m.isAlive() && m.entityTags().contains(Hordes.HUNTER_TAG));
    }
}
