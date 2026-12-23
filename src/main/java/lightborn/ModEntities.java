package lightborn;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.biome.v1.BiomeModificationContext;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.biome.v1.ModificationPhase;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityType;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.random.Weighted;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.skeleton.Skeleton;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.entity.monster.zombie.Drowned;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The mod's own creatures: kinds of zombie, skeleton and spider that roam beside the plain ones (owner, 2026-11-09,
 * in place of champions), each with its trait built in.
 * <p>
 * Zombies, against the vanilla zombie's 95 plus the mod's extra 95 (Lightborn): darkness 95, vampire 60, giant 35.
 * That is the same number of zombies as before the split (the extra plain-zombie weight went from 190 to 95).
 * <p>
 * Skeletons and spiders: in every biome, each vanilla skeleton or spider spawn entry is split, keeping its total
 * weight and pack size: 55% stays plain, 25% becomes ember skeletons or weaver spiders, 20% deadeye skeletons or
 * hunter spiders. So there are exactly as many skeletons and spiders as in vanilla, only of more kinds.
 */
public final class ModEntities {
    private ModEntities() {}

    public static EntityType<DarknessZombie> DARKNESS_ZOMBIE;
    public static EntityType<VampireZombie> VAMPIRE_ZOMBIE;
    public static EntityType<GiantZombie> GIANT_ZOMBIE;
    public static EntityType<EmberSkeleton> EMBER_SKELETON;
    public static EntityType<DeadeyeSkeleton> DEADEYE_SKELETON;
    public static EntityType<WeaverSpider> WEAVER_SPIDER;
    public static EntityType<HunterSpider> HUNTER_SPIDER;
    public static EntityType<FrostbittenZombie> FROSTBITTEN_ZOMBIE;
    public static EntityType<MireZombie> MIRE_ZOMBIE;
    public static EntityType<DuneSkeleton> DUNE_SKELETON;
    public static EntityType<CanopySpider> CANOPY_SPIDER;
    public static EntityType<DeepStalkerSpider> DEEP_STALKER_SPIDER;
    public static EntityType<DrownedCaptain> DROWNED_CAPTAIN;
    /** A zombie and a spider grown into one; spawns wherever zombies do. */
    /** A zombie and a bat grown into one; caves only. */
    public static EntityType<BatZombie> BAT_ZOMBIE;

    public static EntityType<LanternMoth> LANTERN_MOTH;
    public static EntityType<ShadeStalker> SHADE_STALKER;
    /** Never spawns on its own: raised by the Spirit Wolves tome. */
    public static EntityType<SpiritWolf> SPIRIT_WOLF;

    public static EntityType<KeeperHound> KEEPER_HOUND;

    public static EntityType<SpiritSteed> SPIRIT_STEED;
    public static EntityType<LightButterfly> LIGHT_BUTTERFLY;

    public static EntityType<LightDragon> LIGHT_DRAGON;
    public static EntityType<BriarRavager> BRIAR_RAVAGER;
    public static EntityType<AncientBoss> FALLEN_ORRERY;
    public static EntityType<AncientBoss> RIMESHELL;
    public static EntityType<AncientBoss> BLOOM_STAG;
    public static EntityType<AncientBoss> TIDEBELL;
    public static EntityType<AncientBoss> STORMCREST_ROC;
    public static EntityType<AncientBoss> LAMPLIGHTER;
    public static EntityType<AncientBoss> FOXFIRE;
    public static EntityType<AncientBoss> SUN_SCARAB;
    public static EntityType<AncientBoss> MOTH_QUEEN;
    public static EntityType<AncientBoss> HOARFROST_OWL;
    public static EntityType<AncientBoss> HARVEST_WIGHT;
    public static EntityType<AncientBoss> LIGHTKEEPER;
    public static EntityType<AncientBoss> SKYRAY;
    public static EntityType<AncientBoss> TERRACOTTA_TITAN;
    public static EntityType<AncientBoss> CANOPY_SERPENT;
    public static EntityType<AncientBoss> CINDER_MANTIS;
    public static EntityType<AncientBoss> STAINED_SERAPH;
    public static EntityType<CastleCrab> CASTLE_CRAB;
    public static EntityType<StarWhale> STAR_WHALE;
    public static EntityType<TempleMammoth> TEMPLE_MAMMOTH;
    public static EntityType<ForgeColossus> FORGE_COLOSSUS;
    public static EntityType<CoralNautilus> CORAL_NAUTILUS;
    public static EntityType<ElderWorldTree> ELDER_WORLD_TREE;
    public static EntityType<EclipseLeviathan> ECLIPSE_LEVIATHAN;
    public static EntityType<AstralSentinel> ASTRAL_SENTINEL;
    public static EntityType<AstralChoir> ASTRAL_CHOIR;
    public static EntityType<Naglfar> NAGLFAR;
    public static EntityType<GreatMoai> GREAT_MOAI;
    public static EntityType<Lamassu> LAMASSU;
    public static EntityType<WorldTurtle> WORLD_TURTLE;
    public static EntityType<Anansi> ANANSI;
    public static EntityType<BalorsEye> BALORS_EYE;
    public static EntityType<AncientBoss> JACKAL_JUDGE;
    public static EntityType<AncientBoss> THUNDER_DRUMMER;
    public static EntityType<AncientBoss> WITCH_HUT;
    public static EntityType<Jiangshi> JIANGSHI;
    public static EntityType<Minotaur> MINOTAUR;
    public static EntityType<Kelpie> KELPIE;
    public static EntityType<AncientBoss> WALKING_MAUSOLEUM;
    public static EntityType<WardAura> WARD_AURA;
    public static EntityType<RadiantPulse.Wave> RADIANT_WAVE;
    public static EntityType<LastScribe> LAST_SCRIBE;
    /** The frightened stranger who runs into a home's ward before dawn on some nights (Refugee). */
    public static EntityType<Refugee> REFUGEE;
    /** Each kind's spawn egg, kind name to item. */
    public static final Map<String, Item> EGGS = new LinkedHashMap<>();

    static void init() {
        WardAura.init();
        StaffFlight.init();
        SunTeam.init();
        Pegasus.init();
        Taunt.init();
        var pulseKey = ResourceKey.create(Registries.ENTITY_TYPE, ModItems.id("radiant_wave"));
        RADIANT_WAVE = Registry.register(
                BuiltInRegistries.ENTITY_TYPE,
                pulseKey,
                EntityType.Builder.<RadiantPulse.Wave>of(RadiantPulse.Wave::new, MobCategory.MISC)
                        .sized(.1f, .1f)
                        .clientTrackingRange(12)
                        .build(pulseKey));
        var wardKey = ResourceKey.create(Registries.ENTITY_TYPE, ModItems.id("ward_aura"));
        WARD_AURA = Registry.register(
                BuiltInRegistries.ENTITY_TYPE,
                wardKey,
                EntityType.Builder.<WardAura>of(WardAura::new, MobCategory.MISC)
                        .sized(1, 1)
                        .clientTrackingRange(12)
                        .build(wardKey));
        var scribeKey = ResourceKey.create(Registries.ENTITY_TYPE, ModItems.id("last_scribe"));
        LAST_SCRIBE = Registry.register(
                BuiltInRegistries.ENTITY_TYPE,
                scribeKey,
                FabricEntityType.Builder.<LastScribe>createMob(
                                LastScribe::new,
                                MobCategory.MONSTER,
                                b -> b.defaultAttributes(Zombie::createAttributes))
                        .sized(.7f, 2.2f)
                        .eyeHeight(1.9f)
                        .clientTrackingRange(12)
                        .build(scribeKey));
        var refugeeKey = ResourceKey.create(Registries.ENTITY_TYPE, ModItems.id("refugee"));
        REFUGEE = Registry.register(
                BuiltInRegistries.ENTITY_TYPE,
                refugeeKey,
                FabricEntityType.Builder.<Refugee>createMob(
                                Refugee::new, MobCategory.MISC, b -> b.defaultAttributes(Refugee::createAttributes))
                        .sized(.6f, 1.8f)
                        .eyeHeight(1.62f)
                        .clientTrackingRange(10)
                        .build(refugeeKey));
        Refugee.init();
        var dragonKey = ResourceKey.create(Registries.ENTITY_TYPE, ModItems.id("light_dragon"));
        LIGHT_DRAGON = Registry.register(
                BuiltInRegistries.ENTITY_TYPE,
                dragonKey,
                FabricEntityType.Builder.<LightDragon>createMob(
                                LightDragon::new, MobCategory.MISC, b -> b.defaultAttributes(Mob::createMobAttributes))
                        .sized(1.6f, 3.4f)
                        .eyeHeight(3.0f)
                        .clientTrackingRange(12)
                        .build(dragonKey));
        BRIAR_RAVAGER = mob("briar_ravager", BriarRavager::new, BriarRavager::attributes, 1.95f, 2.2f, 1.6f);
        FALLEN_ORRERY = mob("fallen_orrery", AncientBoss::new, AncientBoss::attributes, 5.85f, 6.15f, 3.65f);
        SHADE_STALKER = mob("shade_stalker", ShadeStalker::new, ShadeStalker::createAttributes, .8f, 2.9f, 2.6f);
        RIMESHELL = mob("rimeshell", AncientBoss::new, AncientBoss::attributes, 5.6f, 5.4f, 3.4f);
        BLOOM_STAG = mob("bloom_stag", AncientBoss::new, AncientBoss::attributes, 3.4f, 5.2f, 4.6f);
        TIDEBELL = mob("tidebell", AncientBoss::new, AncientBoss::attributes, 3.6f, 7.4f, 5.6f);
        STORMCREST_ROC = mob("stormcrest_roc", AncientBoss::new, AncientBoss::attributes, 2.8f, 5.6f, 5f);
        LAMPLIGHTER = mob("lamplighter", AncientBoss::new, AncientBoss::attributes, 2.2f, 6.2f, 5.4f);
        FOXFIRE = mob("foxfire", AncientBoss::new, AncientBoss::attributes, 2.6f, 3.6f, 3f);
        SUN_SCARAB = mob("sun_scarab", AncientBoss::new, AncientBoss::attributes, 3.2f, 4.8f, 2.2f);
        MOTH_QUEEN = mob("moth_queen", AncientBoss::new, AncientBoss::attributes, 2.6f, 5.2f, 2.2f);
        HOARFROST_OWL = mob("hoarfrost_owl", AncientBoss::new, AncientBoss::attributes, 2.8f, 5f, 4.2f);
        HARVEST_WIGHT = mob("harvest_wight", AncientBoss::new, AncientBoss::attributes, 2.4f, 6.2f, 5.4f);
        LIGHTKEEPER = mob("lightkeeper", AncientBoss::new, AncientBoss::attributes, 3.2f, 7.4f, 6f);
        SKYRAY = mob("skyray", AncientBoss::new, AncientBoss::attributes, 4f, 4.4f, 3.6f);
        TERRACOTTA_TITAN = mob("terracotta_titan", AncientBoss::new, AncientBoss::attributes, 3f, 6.4f, 5.4f);
        CANOPY_SERPENT = mob("canopy_serpent", AncientBoss::new, AncientBoss::attributes, 3.2f, 5.6f, 5f);
        CINDER_MANTIS = mob("cinder_mantis", AncientBoss::new, AncientBoss::attributes, 3.0f, 6.2f, 5.2f);
        STAINED_SERAPH = mob("stained_seraph", AncientBoss::new, AncientBoss::attributes, 2.8f, 6.5f, 5.5f);
        CASTLE_CRAB =
                colossus("castle_crab", CastleCrab::new, CastleCrab::attributes, CastleCrab.WIDTH, CastleCrab.HEIGHT);
        STAR_WHALE = colossus("star_whale", StarWhale::new, StarWhale::attributes, StarWhale.WIDTH, StarWhale.HEIGHT);
        TEMPLE_MAMMOTH = colossus(
                "temple_mammoth",
                TempleMammoth::new,
                TempleMammoth::attributes,
                TempleMammoth.WIDTH,
                TempleMammoth.HEIGHT);
        FORGE_COLOSSUS = colossus(
                "forge_colossus",
                ForgeColossus::new,
                ForgeColossus::attributes,
                ForgeColossus.WIDTH,
                ForgeColossus.HEIGHT);
        CORAL_NAUTILUS = colossus(
                "coral_nautilus",
                CoralNautilus::new,
                CoralNautilus::attributes,
                CoralNautilus.WIDTH,
                CoralNautilus.HEIGHT);
        ELDER_WORLD_TREE = colossus(
                "elder_world_tree",
                ElderWorldTree::new,
                ElderWorldTree::attributes,
                ElderWorldTree.WIDTH,
                ElderWorldTree.HEIGHT);
        ECLIPSE_LEVIATHAN = colossus(
                "eclipse_leviathan",
                EclipseLeviathan::new,
                EclipseLeviathan::attributes,
                EclipseLeviathan.WIDTH,
                EclipseLeviathan.HEIGHT);
        ASTRAL_SENTINEL = colossus(
                "astral_sentinel",
                AstralSentinel::new,
                AstralSentinel::attributes,
                AstralSentinel.WIDTH,
                AstralSentinel.HEIGHT);
        ASTRAL_CHOIR = colossus(
                "astral_choir", AstralChoir::new, AstralChoir::attributes, AstralChoir.WIDTH, AstralChoir.HEIGHT);
        NAGLFAR = colossus("naglfar", Naglfar::new, Naglfar::attributes, Naglfar.WIDTH, Naglfar.HEIGHT);
        GREAT_MOAI = colossus("great_moai", GreatMoai::new, GreatMoai::attributes, GreatMoai.WIDTH, GreatMoai.HEIGHT);
        LAMASSU = colossus("lamassu", Lamassu::new, Lamassu::attributes, Lamassu.WIDTH, Lamassu.HEIGHT);
        WORLD_TURTLE = colossus(
                "world_turtle", WorldTurtle::new, WorldTurtle::attributes, WorldTurtle.WIDTH, WorldTurtle.HEIGHT);
        ANANSI = colossus("anansi", Anansi::new, Anansi::attributes, Anansi.WIDTH, Anansi.HEIGHT);
        BALORS_EYE = colossus("balors_eye", BalorsEye::new, BalorsEye::attributes, BalorsEye.WIDTH, BalorsEye.HEIGHT);
        JACKAL_JUDGE = mob("jackal_judge", AncientBoss::new, AncientBoss::attributes, 2.6f, 6.6f, 5.6f);
        THUNDER_DRUMMER = mob("thunder_drummer", AncientBoss::new, AncientBoss::attributes, 3.2f, 6f, 4.8f);
        WITCH_HUT = mob("witch_hut", AncientBoss::new, AncientBoss::attributes, 3.8f, 7.2f, 4.6f);
        JIANGSHI = mob("jiangshi", Jiangshi::new, Jiangshi::createAttributes, .7f, 2.2f, 1.9f);
        MINOTAUR =
                mob("minotaur", Minotaur::new, Minotaur::createAttributes, 1.3f, 2.7f, 2.3f, Minotaur::checkSpawnRules);
        KELPIE = mob("kelpie", Kelpie::new, Kelpie::createAttributes, 1.2f, 2f, 1.8f, Kelpie::checkSpawnRules);
        WALKING_MAUSOLEUM = mob("walking_mausoleum", AncientBoss::new, AncientBoss::attributes, 5.55f, 6.05f, 3.85f);
        DARKNESS_ZOMBIE = zombie("darkness_zombie", DarknessZombie::new, Zombie::createAttributes, 1f);
        VAMPIRE_ZOMBIE = zombie("vampire_zombie", VampireZombie::new, Zombie::createAttributes, 1f);
        GIANT_ZOMBIE = zombie("giant_zombie", GiantZombie::new, GiantZombie::createAttributes, GiantZombie.SIZE);
        // Vanilla skeleton and spider shapes.
        EMBER_SKELETON = mob("ember_skeleton", EmberSkeleton::new, Skeleton::createAttributes, 0.6f, 1.99f, 1.74f);
        DEADEYE_SKELETON =
                mob("deadeye_skeleton", DeadeyeSkeleton::new, DeadeyeSkeleton::createAttributes, 0.6f, 1.99f, 1.74f);
        WEAVER_SPIDER = mob("weaver_spider", WeaverSpider::new, Spider::createAttributes, 1.4f, 0.9f, 0.65f);
        HUNTER_SPIDER = mob("hunter_spider", HunterSpider::new, HunterSpider::createAttributes, 1.4f, 0.9f, 0.65f);
        FROSTBITTEN_ZOMBIE = zombie("frostbitten_zombie", FrostbittenZombie::new, Zombie::createAttributes, 1f);
        MIRE_ZOMBIE = zombie("mire_zombie", MireZombie::new, Zombie::createAttributes, 1f);
        DUNE_SKELETON = mob("dune_skeleton", DuneSkeleton::new, Skeleton::createAttributes, .6f, 1.99f, 1.74f);
        CANOPY_SPIDER = mob("canopy_spider", CanopySpider::new, Spider::createAttributes, 1.4f, .9f, .65f);
        DEEP_STALKER_SPIDER =
                mob("deep_stalker_spider", DeepStalkerSpider::new, Spider::createAttributes, 1.4f, .9f, .65f);
        var batKey = ResourceKey.create(Registries.ENTITY_TYPE, ModItems.id("bat_zombie"));
        BAT_ZOMBIE = Registry.register(
                BuiltInRegistries.ENTITY_TYPE,
                batKey,
                FabricEntityType.Builder.<BatZombie>createMob(
                                BatZombie::new,
                                MobCategory.MONSTER,
                                b -> b.defaultAttributes(BatZombie::createAttributes)
                                        .spawnPlacement(
                                                SpawnPlacementTypes.ON_GROUND,
                                                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                                                BatZombie::checkSpawnRules))
                        .sized(.75f, .8f)
                        .eyeHeight(.45f)
                        .notInPeaceful()
                        .clientTrackingRange(8)
                        .build(batKey));
        var mothKey = ResourceKey.create(Registries.ENTITY_TYPE, ModItems.id("lantern_moth"));
        LANTERN_MOTH = Registry.register(
                BuiltInRegistries.ENTITY_TYPE,
                mothKey,
                FabricEntityType.Builder.<LanternMoth>createMob(
                                LanternMoth::new,
                                MobCategory.MONSTER,
                                b -> b.defaultAttributes(LanternMoth::createAttributes)
                                        .spawnPlacement(
                                                SpawnPlacementTypes.ON_GROUND,
                                                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                                                LanternMoth::checkSpawnRules))
                        .sized(1.1f, .7f)
                        .eyeHeight(.4f)
                        .notInPeaceful()
                        .clientTrackingRange(8)
                        .build(mothKey));
        var captainKey = ResourceKey.create(Registries.ENTITY_TYPE, ModItems.id("drowned_captain"));
        DROWNED_CAPTAIN = Registry.register(
                BuiltInRegistries.ENTITY_TYPE,
                captainKey,
                FabricEntityType.Builder.<DrownedCaptain>createMob(
                                DrownedCaptain::new,
                                MobCategory.MONSTER,
                                b -> b.defaultAttributes(Drowned::createAttributes)
                                        .spawnPlacement(
                                                SpawnPlacementTypes.IN_WATER,
                                                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                                                (type, level, reason, pos, random) -> SpawnPlacements.checkSpawnRules(
                                                        EntityTypes.DROWNED, level, reason, pos, random)))
                        .sized(.6f, 1.95f)
                        .eyeHeight(1.74f)
                        .clientTrackingRange(8)
                        .build(captainKey));
        ResourceKey<EntityType<?>> wolfKey = ResourceKey.create(Registries.ENTITY_TYPE, ModItems.id("spirit_wolf"));
        SPIRIT_WOLF = Registry.register(
                BuiltInRegistries.ENTITY_TYPE,
                wolfKey,
                FabricEntityType.Builder.<SpiritWolf>createMob(
                                SpiritWolf::new, MobCategory.CREATURE, b -> b.defaultAttributes(Wolf::createAttributes))
                        .sized(0.6f, 0.85f)
                        .eyeHeight(0.68f)
                        .clientTrackingRange(10)
                        .build(wolfKey));
        ResourceKey<EntityType<?>> houndKey = ResourceKey.create(Registries.ENTITY_TYPE, ModItems.id("keeper_hound"));
        KEEPER_HOUND = Registry.register(
                BuiltInRegistries.ENTITY_TYPE,
                houndKey,
                FabricEntityType.Builder.<KeeperHound>createMob(
                                KeeperHound::new,
                                MobCategory.MONSTER,
                                b -> b.defaultAttributes(KeeperHound::attributes))
                        .sized(.78f, 1.1f)
                        .eyeHeight(.88f)
                        .clientTrackingRange(10)
                        .build(houndKey));
        ResourceKey<EntityType<?>> butterflyKey =
                ResourceKey.create(Registries.ENTITY_TYPE, ModItems.id("light_butterfly"));
        LIGHT_BUTTERFLY = Registry.register(
                BuiltInRegistries.ENTITY_TYPE,
                butterflyKey,
                FabricEntityType.Builder.<LightButterfly>createMob(
                                LightButterfly::new,
                                MobCategory.AMBIENT,
                                b -> b.defaultAttributes(LightButterfly::attributes))
                        .sized(0.6f, 0.5f)
                        .eyeHeight(0.25f)
                        .clientTrackingRange(8)
                        .build(butterflyKey));
        ResourceKey<EntityType<?>> steedKey = ResourceKey.create(Registries.ENTITY_TYPE, ModItems.id("spirit_steed"));
        SPIRIT_STEED = Registry.register(
                BuiltInRegistries.ENTITY_TYPE,
                steedKey,
                FabricEntityType.Builder.<SpiritSteed>createMob(
                                SpiritSteed::new,
                                MobCategory.CREATURE,
                                b -> b.defaultAttributes(SpiritSteed::attributes))
                        .sized(1.3964844f, 1.6f)
                        .eyeHeight(1.52f)
                        .clientTrackingRange(10)
                        .build(steedKey));
        egg("darkness_zombie", DARKNESS_ZOMBIE);
        egg("vampire_zombie", VAMPIRE_ZOMBIE);
        egg("giant_zombie", GIANT_ZOMBIE);
        egg("ember_skeleton", EMBER_SKELETON);
        egg("deadeye_skeleton", DEADEYE_SKELETON);
        egg("weaver_spider", WEAVER_SPIDER);
        egg("hunter_spider", HUNTER_SPIDER);
        egg("frostbitten_zombie", FROSTBITTEN_ZOMBIE);
        egg("mire_zombie", MIRE_ZOMBIE);
        egg("dune_skeleton", DUNE_SKELETON);
        egg("canopy_spider", CANOPY_SPIDER);
        egg("deep_stalker_spider", DEEP_STALKER_SPIDER);
        egg("drowned_captain", DROWNED_CAPTAIN);
        egg("bat_zombie", BAT_ZOMBIE);
        egg("lantern_moth", LANTERN_MOTH);
        egg("shade_stalker", SHADE_STALKER);
        egg("jiangshi", JIANGSHI);
        egg("minotaur", MINOTAUR);
        egg("kelpie", KELPIE);
        for (BossKind kind : BossKind.ALL) {
            EGGS.put(
                    kind.id,
                    ModItems.register(
                            kind.id + "_spawn_egg",
                            properties -> new BossEgg(properties, kind),
                            BossHeads.glint(new Item.Properties(), kind.world())));
        }
        for (StoryBosses.Kind kind : StoryBosses.Kind.values()) {
            EGGS.put(
                    kind.id,
                    ModItems.register(
                            kind.id + "_spawn_egg",
                            properties -> new BossEgg(properties, kind),
                            new Item.Properties()));
        }

        // Vanilla leaves the Ender Dragon and Wither eggs out of creative, so creative search for "boss" could not
        // list them (owner, 2026-12-13: every boss under "boss"). They join the spawn-egg tab beside their neighbours.
        net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents.modifyOutputEvent(
                        net.minecraft.world.item.CreativeModeTabs.SPAWN_EGGS)
                .register(out -> {
                    out.insertAfter(
                            net.minecraft.world.item.Items.ELDER_GUARDIAN_SPAWN_EGG,
                            net.minecraft.world.item.Items.ENDER_DRAGON_SPAWN_EGG);
                    out.insertAfter(
                            net.minecraft.world.item.Items.WITCH_SPAWN_EGG,
                            net.minecraft.world.item.Items.WITHER_SPAWN_EGG);
                });

        var zombieBiomes = BiomeSelectors.spawnsOneOf(EntityTypes.ZOMBIE);
        BiomeModifications.addSpawn(zombieBiomes, MobCategory.MONSTER, DARKNESS_ZOMBIE, 95, 2, 4);
        BiomeModifications.addSpawn(zombieBiomes, MobCategory.MONSTER, VAMPIRE_ZOMBIE, 60, 1, 3);
        BiomeModifications.addSpawn(zombieBiomes, MobCategory.MONSTER, GIANT_ZOMBIE, 35, 1, 1);
        BiomeModifications.addSpawn(zombieBiomes, MobCategory.MONSTER, SHADE_STALKER, 22, 1, 2);
        // The mythology kinds (2026-12-22): the jiangshi walks the open night, the minotaur's own rule keeps it to dark
        // caves below y 40, and the kelpie's to dry land beside water.
        BiomeModifications.addSpawn(zombieBiomes, MobCategory.MONSTER, JIANGSHI, 22, 1, 3);
        BiomeModifications.addSpawn(BiomeSelectors.foundInOverworld(), MobCategory.MONSTER, MINOTAUR, 12, 1, 1);
        BiomeModifications.addSpawn(zombieBiomes, MobCategory.MONSTER, KELPIE, 30, 1, 1);
        // Bat zombies ask for the Overworld everywhere, but their own spawn rule keeps them to dark caves below y 40.
        BiomeModifications.addSpawn(BiomeSelectors.foundInOverworld(), MobCategory.MONSTER, BAT_ZOMBIE, 30, 1, 3);
        // Lantern moths (2026-12-12) ask for the Overworld everywhere; their own rule keeps them to the open night sky.
        BiomeModifications.addSpawn(BiomeSelectors.foundInOverworld(), MobCategory.MONSTER, LANTERN_MOTH, 25, 1, 3);
        BiomeModifications.create(ModItems.id("monster_kinds"))
                .add(
                        ModificationPhase.REPLACEMENTS,
                        BiomeSelectors.spawnsOneOf(EntityTypes.SKELETON, EntityTypes.SPIDER),
                        (biome, ctx) -> {
                            split(ctx.getMobSpawnSettings(), EntityTypes.SKELETON, EMBER_SKELETON, DEADEYE_SKELETON);
                            split(ctx.getMobSpawnSettings(), EntityTypes.SPIDER, WEAVER_SPIDER, HUNTER_SPIDER);
                        });
        RegionalSpawns.init();
        Giants.init();
    }

    static void egg(String kind, EntityType<?> type) {
        EGGS.put(kind, ModItems.register(kind + "_spawn_egg", SpawnEggItem::new, new Item.Properties().spawnEgg(type)));
    }

    /** Splits each spawn entry of {@code plain} into plain 55%, {@code a} 25%, {@code b} 20%, same total and pack size. */
    static void split(
            BiomeModificationContext.MobSpawnSettingsContext spawns,
            EntityType<?> plain,
            EntityType<?> a,
            EntityType<?> b) {
        List<Weighted<MobSpawnSettings.SpawnerData>> found = spawns.getMobs(MobCategory.MONSTER).stream()
                .filter(w -> w.value().type() == plain)
                .toList();
        if (found.isEmpty()) return;
        spawns.removeSpawns((category, data) -> category == MobCategory.MONSTER && data.type() == plain);
        for (var w : found) {
            int[] parts = splitWeight(w.weight());
            spawns.addSpawn(MobCategory.MONSTER, w.value(), parts[0]);
            spawns.addSpawn(
                    MobCategory.MONSTER,
                    new MobSpawnSettings.SpawnerData(a, w.value().count()),
                    parts[1]);
            spawns.addSpawn(
                    MobCategory.MONSTER,
                    new MobSpawnSettings.SpawnerData(b, w.value().count()),
                    parts[2]);
        }
    }

    /** {plain, first kind, second kind} weights adding up to {@code total}. */
    static int[] splitWeight(int total) {
        int a = Math.max(1, Math.round(total * 0.25f)), b = Math.max(1, Math.round(total * 0.20f));
        return new int[] {Math.max(1, total - a - b), a, b};
    }

    /** A vanilla zombie's spawn rules and shape, times {@code size}. */
    private static <T extends Zombie> EntityType<T> zombie(
            String name,
            EntityType.EntityFactory<T> factory,
            Supplier<AttributeSupplier.Builder> attributes,
            float size) {
        ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, ModItems.id(name));
        return Registry.register(
                BuiltInRegistries.ENTITY_TYPE,
                key,
                FabricEntityType.Builder.<T>createMob(
                                factory,
                                MobCategory.MONSTER,
                                b -> b.spawnPlacement(
                                                SpawnPlacementTypes.ON_GROUND,
                                                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                                                name.equals("giant_zombie")
                                                        ? Giants.daylight(Monster::checkMonsterSpawnRules)
                                                        : Monster::checkMonsterSpawnRules)
                                        .defaultAttributes(attributes))
                        .sized(0.6f * size, 1.95f * size)
                        .eyeHeight(1.74f * size)
                        .ridingOffset(-0.7f * size)
                        .clientTrackingRange(8)
                        .build(key));
    }

    /** A ground monster with a vanilla monster's spawn rules. */
    /**
     * A world boss's type: tracked from as far as the server shows anything (a 50-block body is seen from afar), sent
     * every other tick so its slow stride stays smooth, and immune to fire. It never spawns naturally (WorldBosses).
     */
    private static <T extends Monster> EntityType<T> colossus(
            String name,
            EntityType.EntityFactory<T> factory,
            Supplier<AttributeSupplier.Builder> attributes,
            float width,
            float height) {
        ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, ModItems.id(name));
        return Registry.register(
                BuiltInRegistries.ENTITY_TYPE,
                key,
                FabricEntityType.Builder.<T>createMob(
                                factory, MobCategory.MONSTER, b -> b.defaultAttributes(attributes))
                        .sized(width, height)
                        .eyeHeight(height * .86f)
                        .clientTrackingRange(16)
                        .updateInterval(1)
                        .fireImmune()
                        .build(key));
    }

    private static <T extends Monster> EntityType<T> mob(
            String name,
            EntityType.EntityFactory<T> factory,
            Supplier<AttributeSupplier.Builder> attributes,
            float width,
            float height,
            float eye) {
        return mob(name, factory, attributes, width, height, eye, Monster::checkMonsterSpawnRules);
    }

    /** A ground monster with a spawn rule of its own. */
    private static <T extends Monster> EntityType<T> mob(
            String name,
            EntityType.EntityFactory<T> factory,
            Supplier<AttributeSupplier.Builder> attributes,
            float width,
            float height,
            float eye,
            SpawnPlacements.SpawnPredicate<T> rule) {
        ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, ModItems.id(name));
        return Registry.register(
                BuiltInRegistries.ENTITY_TYPE,
                key,
                FabricEntityType.Builder.<T>createMob(
                                factory,
                                MobCategory.MONSTER,
                                b -> b.spawnPlacement(
                                                SpawnPlacementTypes.ON_GROUND,
                                                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                                                rule)
                                        .defaultAttributes(attributes))
                        .sized(width, height)
                        .eyeHeight(eye)
                        .clientTrackingRange(8)
                        .build(key));
    }
}
