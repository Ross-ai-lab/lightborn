package lightborn;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.fabric.api.resource.v1.pack.PackActivationType;
import net.fabricmc.fabric.api.util.EventResult;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gamerules.GameRules;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Lightborn implements ModInitializer {
    public static final String MOD_ID = "lightborn";
    public static final Logger LOG = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        // Each rules pack overrides one companion mod's world generation, so it loads only beside that mod (a run
        // without the companions, tools\build.ps1 -Lean, would otherwise fail on the unbound structures).
        for (String[] pack : new String[][] {{"fog_rules", "watching"}, {"tavern_rules", "mr_dungeons_andtaverns"}}) {
            if (!FabricLoader.getInstance().isModLoaded(pack[1])) continue;
            ResourceLoader.registerBuiltinPack(
                    Identifier.fromNamespaceAndPath("lightborn", pack[0]),
                    FabricLoader.getInstance().getModContainer("lightborn").orElseThrow(),
                    PackActivationType.ALWAYS_ENABLED);
        }
        // Nothing hurts a caged monster (owner, 2026-11-18).
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.ALLOW_DAMAGE.register(
                (entity, source, amount) -> !Cage.harmless(entity, source) && Taunt.allow(entity, source));
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AFTER_DAMAGE.register(
                (entity, source, dealt, taken, blocked) -> Taunt.struck(entity, source));
        ModAttributes.init();
        ModData.init();
        SteadyFood.init();
        ChestTabs.init();
        LightFountains.init();
        SurfaceLights.init();
        WardCombat.init();
        NightSpawns.init();
        RadiantPulse.init();
        ChestGlow.init();
        ModItems.init();
        SpiritWolfSounds.init();
        ModEntities.init();
        NatureSpells.init();
        DarkRealm.initWorld();
        Hollow.initWorld();
        SpellSchools.init();
        Workbench.init();
        NightSounds.init();
        DarkPhantom.init();
        LightDragon.init();
        DragonForm.init();
        StoryBosses.init();
        StoryGlow.init();
        Hordes.init();
        DayAmbush.init();
        RoamingBosses.init();
        WorldBosses.init();
        MammothFortress.init();
        FallenStar.init();
        MythPlaces.init();
        WorldEvents.init();
        Cleanse.init();
        Net.init();
        ChestTravel.init();
        OreTiers.init();
        LightGear.initNet();
        Lighthouse.init();
        GameMusic.init();
        Lore.init();
        ChestLootRoll.init();
        TomeItem.initLoot();
        CrystalCastle.init();
        // Owner rule: more zombies. Wherever zombies already spawn, a second entry of weight 190 (vanilla's is 95) in
        // packs of 4, so about 40% of monster spawns there are zombies instead of about 18%.
        BiomeModifications.addSpawn(
                BiomeSelectors.spawnsOneOf(EntityTypes.ZOMBIE), MobCategory.MONSTER, EntityTypes.ZOMBIE, 95, 4, 4);
        UseBlockCallback.EVENT.register(LightChestBlock::onUse);
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            // A blow is loud: the Dark Phantoms hear it.
            if (player instanceof ServerPlayer fighter) DarkPhantom.heard(fighter, 2f);
            if (!(entity instanceof LightDragon dragon) || dragon.role() == 1 || player.isSpectator())
                return InteractionResult.PASS;
            if (player.distanceToSqr(dragon) <= 36) {
                if (player instanceof ServerPlayer) dragon.refract();
                else dragon.showRefraction();
            }
            return InteractionResult.SUCCESS;
        });
        EntitySleepEvents.ALLOW_SLEEPING.register(Cleanse::sleepProblem);
        EntitySleepEvents.ALLOW_NEARBY_MONSTERS.register((player, pos, vanilla) -> EventResult.ALLOW);
        // Waking from a bed (owner, 2026-11-17): a bed never moves where you wake after a fall.
        EntitySleepEvents.STOP_SLEEPING.register((entity, pos) -> {
            if (entity instanceof net.minecraft.server.level.ServerPlayer p)
                p.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                                "Your spawn is always tied to the Light chest. A bed never changes it.")
                        .withStyle(net.minecraft.ChatFormatting.GOLD));
        });
        ServerChunkEvents.CHUNK_LOAD.register(LightWards::onChunkLoad);
        ServerChunkEvents.CHUNK_LOAD.register((l, c, generated) -> SurfaceLights.loaded(l, c));
        ServerChunkEvents.CHUNK_UNLOAD.register(SurfaceLights::unloaded);
        ServerChunkEvents.CHUNK_LOAD.register(CollectionLight::onChunkLoad);
        ServerChunkEvents.CHUNK_LOAD.register((l, c, generated) -> StoryGlow.loaded(l, c));
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            server.setDifficulty(Difficulty.NORMAL, true);
            server.setDifficultyLocked(true);
            // From The Fog's watcher shows himself only at night (owner, 2026-11-16), older worlds included: its
            // option storage is plain command storage, so setting it here wins over a world's saved choice.
            if (FabricLoader.getInstance().isModLoaded("watching"))
                server.getCommands()
                        .performPrefixedCommand(
                                server.createCommandSourceStack().withSuppressedOutput(),
                                "data modify storage lunareclipse.watching:config_options options.sighting_window set"
                                        + " value \"night\"");
            CrystalCastle.start(server);
        });

        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            var encounter = Bosses.identity(entity);
            if (encounter != null && !encounter.kind().active()) {
                entity.discard();
                return;
            }
            if (LightWards.rejectsCreeperMinion(level, entity) || DarkNests.obsoleteGuard(entity)) {
                entity.discard();
                return;
            }
            if (entity instanceof Warden && DragonStory.sleepingWarden(level, entity.blockPosition())) {
                entity.discard();
                return;
            }
            if (entity instanceof Display.TextDisplay && entity.entityTags().contains(DamageNumbers.TAG)) {
                if (!DamageNumbers.isLive(entity)) entity.discard();
                return;
            }
            if (entity instanceof Display.BlockDisplay
                    && (entity.entityTags().contains(FireSpells.ROCK_TAG)
                            || entity.entityTags().contains(WorkSpells.ORE_TAG))) {
                if (!FireSpells.isLiveDisplay(entity)) entity.discard();
                return;
            }
            if (entity.entityTags().contains(Siege.TAG)) {
                if (Siege.leftover(entity)) entity.discard();
                return;
            }
            if (MythPlaces.leftover(entity)) {
                entity.discard();
                return;
            }
            Cage.onLoad(entity);
            HollowDangers.onLoad(entity);
            if (SpellSchools.onLoad(entity)) return;
            if (Bosses.onAddLoad(entity)) return;
            Cleanse.onLoad(entity);
            LootBeams.onLoad(entity);
            Monsters.onLoad(entity, level);
        });

        ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
            if (entity instanceof ItemEntity item && item.getY() < level.getMinY() - 16) LightGear.destroyed(item);
            if (entity instanceof net.minecraft.world.entity.projectile.arrow.AbstractArrow arrow)
                LightGearPerks.shot(arrow, level);
        });
        net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, be) -> {
            if (player instanceof ServerPlayer p) {
                LightGearPerks.broke(p, pos, state);
                HollowDangers.mined(p, state);
            }
        });
        net.fabricmc.fabric.api.loot.v3.LootTableEvents.MODIFY_DROPS.register(
                (table, context, drops) -> LightGearPerks.smelt(context, drops));
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
            Monsters.afterDamage(entity, source, taken);
            ArcaneSpells.afterDamage(entity, source, base, blocked);
            Perks.afterDamage(entity, source, taken);
            LightGearPerks.afterDamage(entity, source, taken);
            if (blocked) LightGearPerks.blocked(entity, source);
            if (source.getEntity() instanceof ServerPlayer striker
                    && entity != striker
                    && BossTrophies.concealed(striker)) BossTrophies.reveal(striker);
            LightGear.hit(entity, source, taken);
            if (entity instanceof ServerPlayer player && taken > 0) ChestTravel.damaged(player);
            if (taken > 0
                    && source.getEntity() instanceof ServerPlayer player
                    && entity != player
                    && entity.level() instanceof ServerLevel level) {
                double leech = player.getAttributeValue(ModAttributes.LIFE_LEECH);
                if (leech > 0) player.heal((float) (taken * leech));
                DamageNumbers.spawn(level, entity, taken, Spells.critHit || Crits.landed(entity));
            }
        });
        ServerLivingEntityEvents.ALLOW_DEATH.register(LightGearPerks::allowDeath);
        ServerLivingEntityEvents.AFTER_DEATH.register(Lightborn::onDeath);
        // Dying in a nest fight resets the fight (owner, 2026-11-17).
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayer p) DarkNests.playerDied(p);
            else if (entity instanceof net.minecraft.world.entity.Mob m) DarkNests.guardDied(m, source);
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (CrystalCastle.on(server)) {
                CrystalCastle.tick(server);
                return;
            }
            Scheduler.tick();
            Frostbite.tick();
            SchoolPerks.tick();
            LightButterfly.tick(server);
            Spells.tickProjectiles();
            WorkSpells.tickGlows();
            SpellSchools.tick(server);
            Hordes.tick(server);
            DarkNests.tick(server);
            LightFountains.tick(server);
            HollowDangers.tick(server);
            DarkPhantom.tick(server);
            NightSounds.tick(server);
            Cage.tick(server);
            Freeze.tick(server);
            Taunt.tick(server);
            RainGrowth.tick(server.overworld());
            DamageNumbers.tick();
            Progression.tick(server);
            // Rolled gear named under the old ladder ("Magic ...") takes its new name in a player's hands and pack.
            if (server.getTickCount() % 100 == 0)
                for (var p : server.getPlayerList().getPlayers()) {
                    for (var stack : p.getInventory()) LootRoller.refresh(stack);
                    for (var stack : p.getEnderChestInventory()) LootRoller.refresh(stack);
                    var stored =
                            Collection.storage(p).stream().map(ItemStack::copy).toList();
                    boolean changed = false;
                    for (var stack : stored) changed |= LootRoller.refresh(stack);
                    if (changed) p.setAttached(ModData.STORAGE, stored);
                }
            ChestTabs.tick(server);
            ChestStations.tick(server);
            NightHearing.tick(server);
            SteadyFood.tick(server);
            Command.tick(server);
            CollectionLight.tick(server);
            LightDragons.tick(server);
            LightWards.tick(server);
            for (var level : server.getAllLevels()) SurfaceLights.tick(level);
            DragonTalk.tick(server);
            DragonStory.tick(server);
            ChestTravel.tick(server);
            HomeMove.tick(server);
            LongNights.tick(server);
            Refugee.tick(server);
            GameMusic.tick(server);
            RoamingBosses.tick(server);
            WorldBosses.tick(server);
            FallenStar.tick(server);
            MythPlaces.tick(server);
            WorldEvents.tick(server);
            Relics.tick(server);
            Bosses.tick(server);
            LootBeams.tick();
            Wilds.tick(server);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            CrystalCastle.clear();
            WorldEvents.clear();
            MythPlaces.clear();
            Pegasus.clear();
            Wishes.clear();
            DragonForm.clear(server);
            StoryBosses.clear();
            HollowDangers.clear();
            StoryGlow.clear();
            ChestTravel.clear();
            HomeMove.clear();
            Refugee.clear();
            Cleanse.clear();
            ChestTabs.clear();
            CollectionLight.clear();
            LightDragons.clear();
            LightWards.clear();
            Bosses.clear();
            DamageNumbers.clear();
            FireSpells.clearDisplays();
            SpellSchools.clear();
            WeaverSpider.clearWebs();
            Collection.clearRecipes();
            Sources.clear();
            Scheduler.clear();
            LootBeams.clear();
            Wilds.clear();
            DayAmbush.clear();
        });

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            PlayerBonuses.apply(handler.player);
            clearExperience(handler.player);
            if (CrystalCastle.on(server)) Siege.current().join(handler.player);
            else SpawnHut.onJoin(handler.player);
            retireHomeBuffs(handler.player);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            DragonForm.end(handler.player);
            ChestTravel.forget(handler.player);
            TomeCycle.forget(handler.player);
            CollectionLight.release(handler.player);
            Cleanse.onDisconnect(handler.player);
            StaffFlight.onDisconnect(handler.player);
            SunChariot.onDisconnect(handler.player);
            Pegasus.onDisconnect(handler.player);
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            int sparks = newPlayer.getAttachedOrElse(ModData.SPARKS_AFTER_RESPAWN, 0);
            newPlayer.removeAttached(ModData.SPARKS_AFTER_RESPAWN);
            for (int remaining = sparks; remaining > 0; ) {
                int count = Math.min(remaining, ModItems.SPARK.getDefaultMaxStackSize());
                newPlayer
                        .getInventory()
                        .placeItemBackInInventory(new ItemStack(ModItems.SPARK, count), Prediction.SERVER_ONLY);
                remaining -= count;
            }
            PlayerBonuses.apply(newPlayer);
            clearExperience(newPlayer);
            newPlayer.setHealth(newPlayer.getMaxHealth());
            Progression.setMana(newPlayer, (float) Progression.maxMana(newPlayer));
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) ->
                dispatcher.register(Commands.literal(MOD_ID)
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.literal("roll")
                                .executes(ctx -> give(ctx.getSource(), 1))
                                .then(Commands.argument("count", IntegerArgumentType.integer(1, 36))
                                        .executes(ctx ->
                                                give(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "count")))))
                        .then(Commands.literal("event")
                                .then(event("pirates", WorldEvents.Kind.PIRATES))
                                .then(event("circus", WorldEvents.Kind.CIRCUS))
                                .then(event("treasure", WorldEvents.Kind.TREASURE)))
                        .then(Commands.literal("boss").executes(ctx -> {
                            ServerPlayer p = ctx.getSource().getPlayerOrException();
                            return Bosses.summonNear(p.level(), p) ? 1 : 0;
                        }))));

        if (Boolean.getBoolean("lightborn.selftest")) {
            ServerLifecycleEvents.SERVER_STARTED.register(SelfTest::start);
        }
        // The spell bench (tools\build.ps1 -Bench): every damaging spell fought for real and weighed by SpellBalance.
        if (Boolean.getBoolean("lightborn.spellbench")) {
            ServerLifecycleEvents.SERVER_STARTED.register(SpellBench::start);
        }
        // The Crystal Castle played by itself (tools\build.ps1 -Castle), or only built, for the world the owner opens.
        if (System.getProperty("lightborn.castle") != null) {
            ServerLifecycleEvents.SERVER_STARTED.register(SiegeTest::start);
        }
        LOG.info("Lightborn loaded: {} items", ModItems.MOD_ITEMS.size());
    }

    /** Who gets credit for a kill: the direct killer, the master of the thrall that killed it, or whoever hit it last. */
    static ServerPlayer killer(LivingEntity dead, DamageSource source) {
        if (source.getEntity() instanceof ServerPlayer p) return p;
        ServerPlayer master = SummonSpells.thrallOwner(source.getEntity());
        if (master != null) return master;
        Player last = dead.getLastHurtByPlayer();
        return last instanceof ServerPlayer p ? p : null;
    }

    public static void onPlayerDeath(ServerPlayer player, DamageSource source) {
        if (Boolean.TRUE.equals(player.getAttached(ModData.PLAYER_DEATH_SETTLED))) return;
        player.setAttached(ModData.PLAYER_DEATH_SETTLED, true);
        DragonForm.end(player);
        ChestTravel.forget(player);
        Progression.setMana(player, (float) Progression.maxMana(player));
        CollectionLight.release(player);
        Bosses.rememberDeath(player, source);
        Cleanse.onDeath(player);
        ChaosSpells.onDeath(player);
    }

    private static void onDeath(LivingEntity dead, DamageSource source) {
        DragonStory.killed(dead, source);
        if (StoryBosses.died(dead, source)) return;
        DragonTalk.killed(dead);
        if (dead instanceof ServerPlayer || !(dead.level() instanceof ServerLevel level)) return;
        if (Monsters.isAtmosphericProp(dead)) return;
        Perks.died(dead, source);
        SchoolPerks.died(dead);
        GiantGolems.died(dead);
        Command.died(dead);
        Cleanse.onDeath(dead);
        ChaosSpells.onDeath(dead);
        if (CrystalCastle.on(level)) {
            // The castle pays in Light and mana (Siege.fight): no loot, no Sparks, no trophies.
            if (dead instanceof Mob mob) Bosses.untrack(mob);
            var by = killer(dead, source);
            if (by != null) by.heal((float) by.getAttributeValue(ModAttributes.LIFE_ON_KILL));
            return;
        }
        if (dead.entityTags().contains(Bosses.ADD_TAG)) return;
        if (Souls.summoned(dead) || dead.getAttached(ModData.THRALL_MASTER) != null) return;
        MonsterInfo info = Monsters.info(dead);
        ServerPlayer killer = killer(dead, source);
        if (killer != null) Souls.killed(killer, dead);
        if (info != null && info.rank() == MonsterInfo.BOSS) {
            if (dead instanceof Mob mob) Bosses.untrack(mob);
            var slain = Bosses.identity(dead);
            if (slain != null && slain.kind().world()) {
                // World bosses drop their own reward and nothing else (WorldBosses.reward).
                WorldBosses.reward(level, dead, slain.kind(), killer);
                if (killer != null) {
                    double heal = killer.getAttributeValue(ModAttributes.LIFE_ON_KILL);
                    if (heal > 0) killer.heal((float) heal);
                    LightGearPerks.onKill(killer);
                }
                return;
            }
            if (level.getRandom().nextDouble() < Balance.BOSS_SHARD_CHANCE)
                dead.spawnAtLocation(level, new ItemStack(ModItems.DARK_SHARD));
            var identity = Bosses.identity(dead);
            dead.spawnAtLocation(
                    level,
                    new ItemStack(
                            ModItems.SPARK, Balance.BOSS_SPARKS + (identity != null ? Balance.NAMED_BOSS_SPARKS : 0)));
            if (identity != null) {
                if (killer != null) BossTrophies.awardKill(killer, dead, identity, level);
                else if (identity.revenge().isPresent()) BossTrophies.dropTrophy(dead, level, null);
            }
        }
        if (killer == null || info == null) return;
        if (dead.entityTags().contains(Hordes.SCOUT_TAG)
                && level.getRandom().nextDouble() < Balance.SCOUT_SHARD_CHANCE) {
            dead.spawnAtLocation(level, new ItemStack(ModItems.DARK_SHARD));
        }
        // Every monster pays Sparks by its tier (owner, 2026-11-20); a spawner's never do.
        if (!Monsters.fromSpawner(dead)) dead.spawnAtLocation(level, new ItemStack(ModItems.SPARK, killSparks(dead)));
        double onKill = killer.getAttributeValue(ModAttributes.LIFE_ON_KILL);
        if (onKill > 0) killer.heal((float) onKill);
        LightGearPerks.onKill(killer);

        dropLoot(level, dead, info, killer);
        DragonFavours.onMonsterKill(killer, dead);
    }

    static List<ItemStack> dropLoot(ServerLevel level, LivingEntity dead, MonsterInfo info, ServerPlayer killer) {
        if (Monsters.fromSpawner(dead)) return List.of();
        var random = level.getRandom();
        double find = killer.getAttributeValue(ModAttributes.ITEM_FIND);
        double rarity = killer.getAttributeValue(ModAttributes.ITEM_RARITY);
        boolean boss = info.rank() == MonsterInfo.BOSS;
        int mobTier = monsterTier(dead);
        double chance = Balance.monsterLootChance(mobTier) * find;
        int count = boss ? Balance.BOSS_DROPS + (random.nextBoolean() ? 1 : 0) : random.nextDouble() < chance ? 1 : 0;
        List<ItemStack> dropped = new ArrayList<>();
        int strength = boss ? OreTiers.BOSS : mobTier;
        for (int i = 0; i < count; i++) {
            ModItems.Tier tier = OreTiers.pick(random, killer, strength);
            // The guaranteed first drop falls back to iron before the player mines ore.
            boolean bossLegendary = boss && i == 0;
            if (tier == null && (monsterTier(dead) >= 3 || bossLegendary)) tier = ModItems.Tier.values()[0];
            if (tier == null) continue; // no ore mined yet that this monster could carry
            LootRoller.Rarity r = LootRoller.rollRarity(random, rarity);
            if (boss && r == LootRoller.Rarity.UNCOMMON) r = LootRoller.Rarity.RARE;
            if (bossLegendary) r = LootRoller.Rarity.LEGENDARY;
            r = LootRoller.combatRarity(random, r);
            ItemStack stack = LootRoller.roll(random, tier, r);
            LootBeams.onDrop(dead.spawnAtLocation(level, stack), r);
            dropped.add(stack);
            if (r.top()) {
                killer.sendSystemMessage(Component.literal("✦ " + r.label + " drop: ")
                        .withStyle(r.color)
                        .append(stack.getOrDefault(DataComponents.CUSTOM_NAME, stack.getHoverName())));
            }
        }
        // The boss reward stays guaranteed while an eligible unowned tome remains.
        if (boss || random.nextDouble() < chance) {
            ItemStack tome = TomeItem.rollUnowned(random, boss ? 5 : mobTier, boss, killer);
            if (!tome.isEmpty()) dead.spawnAtLocation(level, tome);
        }
        return dropped;
    }

    /** Test command: rolled gear of any material, ignoring the ore the player has mined. */
    private static int give(CommandSourceStack source, int count) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        var random = player.level().getRandom();
        for (int i = 0; i < count; i++) {
            ItemStack stack = LootRoller.roll(
                    random,
                    ModItems.Tier.values()[random.nextInt(ModItems.Tier.values().length)],
                    player.getAttributeValue(ModAttributes.ITEM_RARITY));
            if (!player.getInventory().add(stack)) player.spawnAtLocation(player.level(), stack);
        }
        return count;
    }

    /**
     * There is no experience at all (owner, 2026-11-16). A save from before still carries vanilla levels and points;
     * they are cleared so nothing reads them.
     */
    static void clearExperience(ServerPlayer player) {
        if (player.experienceLevel == 0 && player.totalExperience == 0 && player.experienceProgress == 0) return;
        player.experienceLevel = 0;
        player.totalExperience = 0;
        player.experienceProgress = 0;
    }

    /**
     * The Sparks a strong kind always pays, by its Book of Souls tier (owner, 2026-11-18): tier 3 two, tier 4 three,
     * tier 5 five; 0 for tiers 1 and 2.
     */
    /**
     * A monster's power tier, 1 to 5: its Book of Souls page's, a giant the book does not list counts 3, and any other
     * unlisted kind 1. Tier 3 and up (giants, mutants, the Drowned Captain) always drop gear (owner, 2026-11-17).
     */
    static int monsterTier(LivingEntity dead) {
        var page = Souls.page(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                .getKey(dead.getType())
                .toString());
        return page == null ? (Giants.is(dead) ? 3 : 1) : Math.clamp(page.weight(), 1, 5);
    }

    /** The Sparks one kill pays, by monster tier. */
    static int killSparks(LivingEntity dead) {
        return Balance.KILL_SPARKS[monsterTier(dead)];
    }

    /** Split carried Sparks before vanilla drops the inventory. Remainders stay with the player. */
    public static int dropSparks(ServerPlayer player) {
        if (Boolean.TRUE.equals(player.getAttached(ModData.PLAYER_DEATH_SETTLED))) return 0;
        ServerLevel level = player.level();
        var inventory = player.getInventory();
        int total = 0;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.is(ModItems.SPARK)) total += stack.getCount();
        }
        if (total == 0) return 0;
        int lost = total / 3, dropped = total / 3, kept = total - lost - dropped;
        boolean keepInventory = level.getGameRules().get(GameRules.KEEP_INVENTORY);
        int remove = keepInventory ? lost + dropped : total;
        for (int i = inventory.getContainerSize() - 1; i >= 0 && remove > 0; i--) {
            ItemStack stack = inventory.getItem(i);
            if (stack.is(ModItems.SPARK))
                remove -= inventory.removeItem(i, remove).getCount();
        }
        if (!keepInventory) player.setAttached(ModData.SPARKS_AFTER_RESPAWN, kept);
        if (lost == 0) return 0;
        for (int left = dropped; left > 0; ) {
            int n = Math.min(left, ModItems.SPARK.getDefaultMaxStackSize());
            ItemEntity drop = new ItemEntity(
                    level, player.getX(), player.getY() + 0.5, player.getZ(), new ItemStack(ModItems.SPARK, n));
            drop.setUnlimitedLifetime();
            drop.setDefaultPickUpDelay();
            level.addFreshEntity(drop);
            left -= n;
        }
        level.sendParticles(
                ParticleTypes.SMALL_FLAME, player.getX(), player.getY() + 1, player.getZ(), 20, .4, .6, .4, .02);
        player.sendSystemMessage(
                Component.literal("Sparks · " + lost + " burned, " + dropped + " dropped, " + kept + " kept.")
                        .withStyle(ChatFormatting.GOLD));
        return dropped;
    }

    /** Mob helper used by tests and commands. */
    static boolean isBoss(Mob mob) {
        MonsterInfo info = Monsters.info(mob);
        return info != null && info.rank() == MonsterInfo.BOSS;
    }

    /** Rested and Well Fed were removed: older saves still carry their permanent attribute modifiers. */
    static void retireHomeBuffs(ServerPlayer player) {
        for (var entry : java.util.List.of(
                java.util.Map.entry(ModAttributes.MANA_REGEN, "rested_mana"),
                java.util.Map.entry(
                        net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH, "well_fed_health"))) {
            var instance = player.getAttribute(entry.getKey());
            if (instance != null) instance.removeModifier(ModItems.id(entry.getValue()));
        }
        if (player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
    }

    /** Brings a world event to whoever asks, for trying it out. */
    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<net.minecraft.commands.CommandSourceStack> event(
            String name, WorldEvents.Kind kind) {
        return Commands.literal(name).executes(ctx -> {
            ServerPlayer p = ctx.getSource().getPlayerOrException();
            WorldEvents.end();
            return WorldEvents.come(kind, p.level().getServer().overworld(), p) ? 1 : 0;
        });
    }
}
