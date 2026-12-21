package lightborn;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

public final class Bosses {
    private Bosses() {}

    record Grudge(BossKind kind, UUID token) {
        static final Codec<Grudge> CODEC = RecordCodecBuilder.create(i -> i.group(
                        BossKind.CODEC.fieldOf("kind").forGetter(Grudge::kind),
                        UUIDUtil.CODEC.fieldOf("token").forGetter(Grudge::token))
                .apply(i, Grudge::new));
    }

    record Revenge(UUID player, UUID token) {
        static final Codec<Revenge> CODEC = RecordCodecBuilder.create(i -> i.group(
                        UUIDUtil.CODEC.fieldOf("player").forGetter(Revenge::player),
                        UUIDUtil.CODEC.fieldOf("token").forGetter(Revenge::token))
                .apply(i, Revenge::new));
    }

    record Encounter(BossKind kind, Optional<Revenge> revenge) {
        static final Codec<Encounter> CODEC = RecordCodecBuilder.create(i -> i.group(
                        BossKind.CODEC.fieldOf("kind").forGetter(Encounter::kind),
                        Revenge.CODEC.optionalFieldOf("revenge").forGetter(Encounter::revenge))
                .apply(i, Encounter::new));

        static Encounter normal(BossKind kind) {
            return new Encounter(kind, Optional.empty());
        }
    }

    static final String ADD_TAG = "lightborn_boss_add";
    private static final Map<UUID, State> BOSSES = new HashMap<>();
    private static final Map<UUID, Mob> ADDS = new HashMap<>();

    private static final class State {
        final Mob mob;
        final ServerBossEvent bar;
        final Encounter encounter;
        final List<Mob> adds = new ArrayList<>();
        long nextAbility = Scheduler.now() + Balance.BOSS_WARMUP;
        int move;

        State(Mob mob, Encounter encounter) {
            this.mob = mob;
            this.encounter = encounter;
            this.bar = new ServerBossEvent(
                    UUID.randomUUID(),
                    Component.literal(encounter.kind.title),
                    enraged(mob)
                            ? BossEvent.BossBarColor.PURPLE
                            : encounter.kind.cosmic() ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.RED,
                    BossEvent.BossBarOverlay.NOTCHED_10);
        }
    }

    /** Whether a world boss is out and loaded anywhere. */
    static boolean worldBossOut() {
        return BOSSES.values().stream().anyMatch(s -> s.encounter.kind.world() && s.mob.isAlive());
    }

    public static int liveCount() {
        return BOSSES.size();
    }

    static Encounter identity(Entity entity) {
        if (entity instanceof LastScribe || entity instanceof LightDragon) return null;
        return entity == null ? null : entity.getAttached(ModData.BOSS_IDENTITY);
    }

    static Encounter revengeFor(ServerPlayer player) {
        var grudge = player.getAttached(ModData.BOSS_GRUDGE);
        if (grudge == null) return null;
        if (!grudge.kind.active()) {
            player.removeAttached(ModData.BOSS_GRUDGE);
            return null;
        }
        return new Encounter(grudge.kind, Optional.of(new Revenge(player.getUUID(), grudge.token)));
    }

    static void rememberDeath(ServerPlayer player, DamageSource source) {
        Mob boss = attacker(player, source);
        if (boss == null || !boss.isAlive()) return;
        var encounter = identity(boss);
        var defeated = boss.getAttachedOrElse(ModData.BOSS_DEFEATED_PLAYERS, List.of());
        UUID victim = player.getUUID();
        var grudge = player.getAttached(ModData.BOSS_GRUDGE);
        boolean rematch = encounter != null
                && grudge != null
                && encounter
                        .revenge()
                        .filter(revenge -> revenge.player().equals(victim)
                                && revenge.token().equals(grudge.token()))
                        .isPresent();
        if (defeated.contains(victim) || rematch) {
            if (grudge != null && (rematch || grudge.token().equals(boss.getUUID()))) {
                player.removeAttached(ModData.BOSS_GRUDGE);
            }
            StoryBosses.retreat(boss, player);
            Cleanse.bossRetreated(boss);
            untrack(boss);
            boss.discard();
            if (encounter == null || !encounter.kind.world())
                player.sendSystemMessage(Component.translatable("message.lightborn.boss_retreats", boss.getName()));
            return;
        }
        var updated = new ArrayList<>(defeated);
        updated.add(victim);
        boss.setAttached(ModData.BOSS_DEFEATED_PLAYERS, List.copyOf(updated));
        if (encounter != null) {
            player.setAttached(ModData.BOSS_GRUDGE, new Grudge(encounter.kind, boss.getUUID()));
        } else {
            StoryBosses.waitForReturn(boss, player);
        }
    }

    record LingeringHit(Mob boss, long expires) {}

    static void ignite(Mob boss, LivingEntity target, int seconds) {
        target.igniteForSeconds(seconds);
        target.setAttached(
                ModData.BOSS_BURN, new LingeringHit(boss, target.level().getGameTime() + 20L * seconds));
    }

    static void poison(Mob boss, LivingEntity target, int ticks) {
        if (target.addEffect(new MobEffectInstance(MobEffects.POISON, ticks, 0), boss)) {
            target.setAttached(
                    ModData.BOSS_POISON, new LingeringHit(boss, target.level().getGameTime() + ticks));
        }
    }

    static Mob attacker(LivingEntity target, DamageSource source) {
        if (source.getEntity() instanceof Mob mob) {
            var info = Monsters.info(mob);
            if (identity(mob) != null || StoryBosses.hostile(mob) || info != null && info.rank() == MonsterInfo.BOSS)
                return mob;
            if (ADDS.get(mob.getUUID()) == mob) {
                for (State state : BOSSES.values()) if (state.adds.contains(mob)) return state.mob;
            }
        }
        if (source.getEntity() != null) return null;
        var linger = source.is(DamageTypes.ON_FIRE)
                ? target.getAttached(ModData.BOSS_BURN)
                : source.is(DamageTypes.MAGIC) && target.hasEffect(MobEffects.POISON)
                        ? target.getAttached(ModData.BOSS_POISON)
                        : null;
        return linger != null && linger.expires() >= target.level().getGameTime() ? linger.boss() : null;
    }

    static void settleGrudge(ServerPlayer player, Encounter encounter) {
        if (encounter == null) return;
        var grudge = player.getAttached(ModData.BOSS_GRUDGE);
        if (grudge != null
                && encounter
                        .revenge
                        .filter(r -> r.player.equals(player.getUUID()) && r.token.equals(grudge.token))
                        .isPresent()) {
            player.removeAttached(ModData.BOSS_GRUDGE);
        }
    }

    static boolean canSpawnWild(ServerLevel level, BlockPos pos) {
        if (LightWards.covers(level, pos)) return false;
        for (State s : BOSSES.values()) {
            if (s.mob.level() == level
                    && s.mob.isAlive()
                    && s.mob.blockPosition().closerThan(pos, Balance.WILD_BOSS_SPACING)) return false;
        }
        return true;
    }

    static boolean replaceWild(ServerLevel level, Mob original, RandomSource random) {
        Mob boss = create(level, original.position(), Encounter.normal(BossKind.random(random)));
        if (boss == null) return false;
        if (!level.addFreshEntity(boss)) {
            boss.discard();
            return false;
        }
        original.discard();
        return true;
    }

    static void promote(Mob mob, Encounter encounter) {
        mob.setAttached(ModData.BOSS_IDENTITY, encounter);
        double health = switch (encounter.kind) {
            case GORATH -> Balance.GORATH_BASE_HEALTH;
            case BRAMBLEBACK -> 27;
            case ASTERION -> 34;
            case OSSKARA -> 38;
            case RIMESHELL -> 40;
            case BLOOM_STAG -> 36;
            case TIDEBELL -> 38;
            case STORMCREST -> 36;
            case LAMPLIGHTER -> 34;
            case FOXFIRE -> 32;
            case SUN_SCARAB -> 36;
            case MOTH_QUEEN -> 32;
            case HOARFROST_OWL -> 36;
            case HARVEST_WIGHT -> 34;
            case LIGHTKEEPER -> 40;
            case SKYRAY -> 34;
            case TERRACOTTA_TITAN -> 42;
            case CANOPY_SERPENT -> 36;
            case CINDER_MANTIS -> 36;
            case STAINED_SERAPH -> 38;
            case JACKAL_JUDGE -> 38;
            case THUNDER_DRUMMER -> 40;
            case WITCH_HUT -> 42;
            case CASTLE_CRAB,
                    STAR_WHALE,
                    TEMPLE_MAMMOTH,
                    FORGE_COLOSSUS,
                    CORAL_NAUTILUS,
                    NAGLFAR,
                    GREAT_MOAI,
                    LAMASSU -> Balance.WORLD_BOSS_HEALTH;
            case ELDER_WORLD_TREE, ECLIPSE_LEVIATHAN, ASTRAL_SENTINEL, ASTRAL_CHOIR, WORLD_TURTLE, ANANSI, BALORS_EYE ->
                Balance.COSMIC_BOSS_HEALTH;
            default -> 0;
        };
        if (health > 0) {
            mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(health);
        }
        Monsters.setRank(mob, MonsterInfo.BOSS);
        double extraScale = switch (encounter.kind) {
            case MAELIS -> Balance.WEAVER_BOSS_SCALE_BONUS;
            case ASTERION,
                    OSSKARA,
                    RIMESHELL,
                    BLOOM_STAG,
                    TIDEBELL,
                    STORMCREST,
                    LAMPLIGHTER,
                    FOXFIRE,
                    SUN_SCARAB,
                    MOTH_QUEEN,
                    HOARFROST_OWL,
                    HARVEST_WIGHT,
                    LIGHTKEEPER,
                    SKYRAY,
                    TERRACOTTA_TITAN,
                    CANOPY_SERPENT,
                    CINDER_MANTIS,
                    STAINED_SERAPH,
                    CASTLE_CRAB,
                    STAR_WHALE,
                    TEMPLE_MAMMOTH,
                    FORGE_COLOSSUS,
                    CORAL_NAUTILUS,
                    ELDER_WORLD_TREE,
                    ECLIPSE_LEVIATHAN,
                    ASTRAL_SENTINEL,
                    ASTRAL_CHOIR,
                    JACKAL_JUDGE,
                    THUNDER_DRUMMER,
                    WITCH_HUT,
                    NAGLFAR,
                    GREAT_MOAI,
                    LAMASSU,
                    WORLD_TURTLE,
                    ANANSI,
                    BALORS_EYE -> 0;
            case BRAMBLEBACK -> .55;
            default -> 1;
        };
        Monsters.modifier(
                mob, Attributes.SCALE, "boss_scale", extraScale, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        Monsters.modifier(mob, Attributes.KNOCKBACK_RESISTANCE, "boss_kb", 0.8, AttributeModifier.Operation.ADD_VALUE);
        Monsters.modifier(mob, Attributes.ARMOR, "boss_armor", 8, AttributeModifier.Operation.ADD_VALUE);
        Monsters.modifier(
                mob, Attributes.MOVEMENT_SPEED, "boss_speed", 0.15, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        Monsters.modifier(mob, Attributes.FOLLOW_RANGE, "boss_follow", 32, AttributeModifier.Operation.ADD_VALUE);
        name(mob, encounter.kind);
        mob.setPersistenceRequired();
        mob.setItemSlot(
                EquipmentSlot.MAINHAND,
                encounter.kind == BossKind.GORATH ? new ItemStack(Items.NETHERITE_AXE) : ItemStack.EMPTY);
        for (EquipmentSlot slot : EquipmentSlot.values()) mob.setDropChance(slot, 0f);
        mob.refreshDimensions();
        mob.setHealth(mob.getMaxHealth());
    }

    private static void name(Mob mob, BossKind kind) {
        mob.setCustomName(Component.literal(kind.title).withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
        mob.setCustomNameVisible(false);
    }

    /** Place a random named boss in front of the caller (the /lightborn boss test command). */
    public static boolean summonNear(ServerLevel level, ServerPlayer player) {
        Vec3 look = player.getLookAngle().multiply(1, 0, 1).normalize();
        BlockPos pos = BlockPos.containing(player.position().add(look.scale(6)));
        var encounter = Encounter.normal(BossKind.random(level.getRandom()));
        for (int dy = 2; dy >= -3; dy--) {
            BlockPos p = pos.above(dy);
            if (!level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP)) continue;
            Mob boss = spawn(level, p, encounter);
            if (boss != null) {
                Hordes.aim(boss, player);
                return true;
            }
        }
        return false;
    }

    public static Mob spawn(ServerLevel level, BlockPos pos, RandomSource random) {
        return spawn(level, pos, Encounter.normal(BossKind.random(random)));
    }

    /** The named version of the test spawn, with the same kit as a natural encounter. */
    public static Mob spawnNamed(ServerLevel level, BlockPos pos, String id) {
        var kind = BossKind.ALL.stream()
                .filter(entry -> entry.id.equals(id))
                .findFirst()
                .orElse(null);
        return kind == null ? null : spawn(level, pos, Encounter.normal(kind));
    }

    static Mob spawn(ServerLevel level, BlockPos pos, Encounter encounter) {
        Mob mob = create(level, Vec3.atBottomCenterOf(pos), encounter);
        if (mob == null) return null;
        if (!level.addFreshEntity(mob)) {
            mob.discard();
            return null;
        }
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, mob.getX(), mob.getY() + 1, mob.getZ(), 1, 0, 0, 0, 0);
        level.sendParticles(
                ParticleTypes.SOUL_FIRE_FLAME, mob.getX(), mob.getY() + 1, mob.getZ(), 55, 0.9, 1.5, 0.9, 0.04);
        level.playSound(
                null, mob.getX(), mob.getY(), mob.getZ(), SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1.0f, 1.0f);
        return mob;
    }

    private static Mob create(ServerLevel level, Vec3 at, Encounter encounter) {
        if (!encounter.kind.active()) return null;
        Mob mob = VariantCompat.keepKind(encounter.kind.body().create(level, EntitySpawnReason.TRIGGERED));
        if (mob == null) return null;
        mob.setPos(at);
        promote(mob, encounter);
        // A world boss walks through whatever stands in its way, so trees and water round it never stop it arriving.
        if (encounter.kind.world())
            return level.getWorldBorder().isWithinBounds(mob.blockPosition()) ? mob : discard(mob);
        if (level.getBlockCollisions(mob, mob.getBoundingBox()).iterator().hasNext()
                || level.containsAnyLiquid(mob.getBoundingBox())
                || !level.getWorldBorder().isWithinBounds(mob.blockPosition())) {
            mob.discard();
            return null;
        }
        return mob;
    }

    private static Mob discard(Mob mob) {
        mob.discard();
        return null;
    }

    static void track(Mob mob) {
        if (StoryBosses.hostile(mob)) return;
        var encounter = identity(mob);
        if (encounter == null) {
            // Old named bosses keep their saved body and attributes, then take the matching or a stable kit.
            BossKind kind = BossKind.ALL.stream()
                    .filter(k -> k.body() == mob.getType())
                    .findFirst()
                    .orElseGet(() ->
                            BossKind.ROSTER.get(Math.floorMod(mob.getUUID().hashCode(), BossKind.ROSTER.size())));
            encounter = Encounter.normal(kind);
            mob.setAttached(ModData.BOSS_IDENTITY, encounter);
        }
        if (encounter.kind == BossKind.MAELIS) {
            var scale = mob.getAttribute(Attributes.SCALE);
            var old = scale.getModifier(ModItems.id("boss_scale"));
            if (old == null || old.amount() != Balance.WEAVER_BOSS_SCALE_BONUS) {
                Monsters.modifier(
                        mob,
                        Attributes.SCALE,
                        "boss_scale",
                        Balance.WEAVER_BOSS_SCALE_BONUS,
                        AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
                mob.refreshDimensions();
            }
        }
        name(mob, encounter.kind);
        State current = BOSSES.get(mob.getUUID());
        if (current != null && current.mob != mob) untrack(current.mob);
        if (!BOSSES.containsKey(mob.getUUID())) BOSSES.put(mob.getUUID(), new State(mob, encounter));
    }

    static void untrack(Mob mob) {
        State s = BOSSES.remove(mob.getUUID());
        if (s == null) return;
        s.bar.removeAllPlayers();
        for (Mob add : s.adds) {
            ADDS.remove(add.getUUID());
            if (!add.isRemoved()) add.discard();
        }
    }

    static boolean onAddLoad(Entity entity) {
        if (!entity.entityTags().contains(ADD_TAG)) return false;
        if (ADDS.get(entity.getUUID()) != entity) {
            entity.discard();
            return true;
        }
        return false;
    }

    static void clear() {
        for (State s : List.copyOf(BOSSES.values())) untrack(s.mob);
        ADDS.clear();
    }

    static boolean enraged(Entity entity) {
        return Boolean.TRUE.equals(entity.getAttached(ModData.BOSS_ENRAGED));
    }

    static float modifyDamage(LivingEntity target, float amount) {
        var encounter = identity(target);
        return encounter != null && encounter.kind == BossKind.GORATH && enraged(target)
                ? amount * Balance.GORATH_ENRAGED_DAMAGE
                : amount;
    }

    /** A wild boss that has noticed a player once: from then on it sees as far as it ever did. */
    static final String ENGAGED_TAG = "lightborn_boss_engaged";

    private static final net.minecraft.resources.Identifier UNSEEN = ModItems.id("boss_unseen");

    /**
     * Wild bosses see poorly until they first notice you (owner, 2026-12-13: they spotted players "from very far away
     * right off the bat", and should be easy to avoid). Until then their follow range, which is also the range they
     * pick a target in, is {@link Balance#BOSS_UNSEEN_SIGHT} blocks, and most need a clear line of sight. Once one
     * targets a player, whether it saw them up close or was struck from afar, it is engaged for good and its full range
     * returns. A Cleanse's hunters are engaged from the start: they were sent for you.
     */
    static void sight(Mob mob) {
        var range = mob.getAttribute(Attributes.FOLLOW_RANGE);
        if (range == null) return;
        boolean engaged = mob.entityTags().contains(ENGAGED_TAG);
        if (!engaged
                && (mob.entityTags().contains(Hordes.HUNTER_TAG)
                        || mob.getTarget() instanceof net.minecraft.world.entity.player.Player
                        || mob.getLastHurtByMob() instanceof net.minecraft.world.entity.player.Player)) {
            mob.addTag(ENGAGED_TAG);
            engaged = true;
        }
        boolean blind = range.getModifier(UNSEEN) != null;
        // A world boss picks no fight until struck, so it needs its full sight to find whoever struck it.
        if (mob instanceof WorldBossBodies.Body) engaged = true;
        double unseen = Balance.BOSS_UNSEEN_SIGHT;
        if (engaged && blind) range.removeModifier(UNSEEN);
        else if (!engaged && !blind)
            range.addPermanentModifier(
                    new AttributeModifier(UNSEEN, unseen - range.getValue(), AttributeModifier.Operation.ADD_VALUE));
    }

    static void tick(MinecraftServer server) {
        for (State s : List.copyOf(BOSSES.values())) {
            Mob mob = s.mob;
            if (mob.isRemoved() || !mob.isAlive()) {
                untrack(mob);
                continue;
            }
            if (!(mob.level() instanceof ServerLevel level)) continue;
            sight(mob);
            s.bar.setProgress(mob.getHealth() / mob.getMaxHealth());
            if (Scheduler.now() % 10 == 0) {
                for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                    if (p.level() == level
                            && p.distanceTo(mob)
                                    < (s.encounter.kind.cosmic()
                                            ? Balance.COSMIC_BOSS_BAR_RANGE
                                            : s.encounter.kind.world()
                                                    ? Balance.WORLD_BOSS_BAR_RANGE
                                                    : Balance.BOSS_BAR_RANGE)) s.bar.addPlayer(p);
                    else s.bar.removePlayer(p);
                }
            }
            if (!enraged(mob) && mob.getHealth() <= mob.getMaxHealth() * Balance.BOSS_ENRAGE_HEALTH) enrage(level, s);
            if (!mob.entityTags().contains(Hordes.HUNTER_TAG)
                    && !s.encounter.kind.world()
                    && mob.getTarget() == null
                    && mob.getNavigation().isDone()
                    && Scheduler.now() % 100 == Math.floorMod(mob.getId(), 100)) RoamingBosses.patrol(level, mob);
            if (mob.getTarget() instanceof ServerPlayer target
                    && target.isAlive()
                    && !BossTrophies.concealed(target)
                    && target.distanceTo(mob)
                            < (s.encounter.kind.cosmic()
                                    ? Balance.COSMIC_BOSS_MOVE_RANGE
                                    : s.encounter.kind.world()
                                            ? Balance.WORLD_BOSS_MOVE_RANGE
                                            : Balance.BOSS_MOVE_RANGE)
                    && Scheduler.now() >= s.nextAbility) {
                BossAbilities.cast(s.encounter.kind, s.move++, level, mob, target);
                s.nextAbility =
                        Scheduler.now() + (enraged(mob) ? Balance.BOSS_ENRAGED_COOLDOWN : Balance.BOSS_MOVE_COOLDOWN);
            }
        }
    }

    private static void enrage(ServerLevel level, State s) {
        Mob mob = s.mob;
        mob.setAttached(ModData.BOSS_ENRAGED, true);
        Monsters.modifier(
                mob, Attributes.MOVEMENT_SPEED, "boss_enrage", 0.3, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        s.bar.setColor(BossEvent.BossBarColor.PURPLE);
        level.playSound(null, mob.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.5f, 0.7f);
        level.sendParticles(ParticleTypes.ANGRY_VILLAGER, mob.getX(), mob.getY() + 2.5, mob.getZ(), 20, 1, 1, 1, 0);
        if (s.encounter.kind == BossKind.GORATH) BossAbilities.gorathEnrage(level, mob);
    }

    static void add(ServerLevel level, Mob master, EntityType<? extends Mob> type, Vec3 around) {
        var state = BOSSES.get(master.getUUID());
        if (state == null) return;
        state.adds.removeIf(add -> {
            if (!add.isRemoved() && add.isAlive()) return false;
            ADDS.remove(add.getUUID());
            return true;
        });
        if (state.adds.size() >= Balance.BOSS_ADD_CAP) return;
        Mob mob = VariantCompat.keepKind(type.create(level, EntitySpawnReason.MOB_SUMMONED));
        if (mob == null) return;
        for (int tryIndex = 0; tryIndex < 8; tryIndex++) {
            double angle = level.getRandom().nextDouble() * Math.PI * 2;
            var spot = SpellKit.standing(level, around.add(Math.cos(angle) * 3, 0, Math.sin(angle) * 3));
            if (spot == null) continue;
            mob.setPos(Vec3.atBottomCenterOf(spot));
            if (!level.noCollision(mob) || !mob.checkSpawnObstruction(level)) continue;
            Monsters.setRank(mob, MonsterInfo.NORMAL);
            if (mob instanceof AbstractSkeleton) mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
            for (EquipmentSlot slot : EquipmentSlot.values()) mob.setDropChance(slot, 0);
            mob.addTag(ADD_TAG);
            ADDS.put(mob.getUUID(), mob);
            if (level.addFreshEntity(mob)) {
                state.adds.add(mob);
                mob.setTarget(master.getTarget());
                level.sendParticles(
                        ParticleTypes.LARGE_SMOKE, mob.getX(), mob.getY() + 0.5, mob.getZ(), 18, 0.3, 0.5, 0.3, 0.02);
                return;
            }
            ADDS.remove(mob.getUUID());
        }
        mob.discard();
    }

    static void ring(ServerLevel level, Vec3 c, double radius, ParticleOptions particle, int points) {
        for (int i = 0; i < points; i++) {
            double a = Math.PI * 2 * i / points;
            level.sendParticles(
                    particle, c.x + Math.cos(a) * radius, c.y + 0.15, c.z + Math.sin(a) * radius, 1, 0, 0, 0, 0);
        }
    }
}
