package lightborn;

import static lightborn.SpellKit.*;
import static lightborn.SpellKit.chest;
import static lightborn.SpellKit.drop;
import static lightborn.SpellKit.knockResist;
import static lightborn.SpellKit.sound;
import static lightborn.SpellKit.track;
import static lightborn.SpellUpgrades.Stat.*;
import static lightborn.SpellUpgrades.Stat.AREA;
import static lightborn.SpellUpgrades.Stat.DURATION;
import static lightborn.SpellUpgrades.Stat.REACH;
import static lightborn.Spells.sound;

import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SpeleothemThickness;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Nature spells: living things that hold, heal and cleanse. Thornfield, Lifebloom, Golden Apple and Purify.
 */
public final class NatureSpells {
    private NatureSpells() {}

    static final net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> THORN_SLOW =
            net.minecraft.core.Registry.registerForHolder(
                    net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT,
                    ModItems.id("thornfield_slow"),
                    new ThornSlow());

    private static final class ThornSlow extends net.minecraft.world.effect.MobEffect {
        ThornSlow() {
            super(MobEffectCategory.HARMFUL, 0x516B43);
            addAttributeModifier(
                    net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED,
                    ModItems.id("thornfield_slow"),
                    -.225,
                    net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        }
    }

    static void init() {}

    static boolean perform(ServerLevel level, ServerPlayer p, Spell spell, double dmg) {
        return switch (spell) {
            case THORNFIELD -> thornfield(level, p, dmg);
            case LIFEBLOOM -> lifebloom(level, p);
            case RENEWAL -> goldenApple(level, p);
            case PURIFY -> purify(level, p);
            // The stone spells (owner, 2026-12-11: Earth merged into Nature).
            case STONESKIN -> {
                stoneskin(level, p, dmg, stoneskinTicks());
                yield true;
            }
            case STONE_WALL -> stoneWall(level, p);
            case EARTHSHATTER -> earthshatter(level, p, dmg, SpellUpgrades.special(spell));
            case BOULDER -> boulder(level, p, dmg);
            case PETAL_TEMPEST -> petalTempest(level, p, dmg);
            case CRYSTAL_SHELL -> crystalShell(level, p);
            case SINKHOLE -> sinkhole(level, p, dmg);
            case WORLDROOT -> worldroot(level, p, dmg);
            case HYDRA_BLOOM -> HydraBloom.cast(p, dmg);
            case GORGON_AEGIS -> GorgonAegis.cast(p);
            default -> throw new IllegalArgumentException(spell + " is not a nature spell");
        };
    }

    static void tick(MinecraftServer server) {
        tickSinks();
        tickThickets();
        tickBlooms();
        tickWards();
        tickFissures();
        tickShards();
        tickWalls();
        tickShells();
        tickBoulders();
        tickTempests();
    }

    static void clear() {
        SINKS.clear();
        THICKETS.forEach(t -> t.roots.forEach(r -> SpellKit.drop(r.d())));
        THICKETS.clear();
        BLOOMS.forEach(NatureSpells::fell);
        BLOOMS.clear();
        WARDED.clear();
        FISSURES.clear();
        SHARDS.clear();
        WALLS.clear();
        SHELLS.values().forEach(s -> s.walls.forEach(SpellKit::drop));
        SHELLS.keySet().forEach(NatureSpells::free);
        SHELLS.clear();
        BOULDERS.forEach(b -> SpellKit.drop(b.stone));
        BOULDERS.clear();
        PETAL_STORMS.forEach(PetalStorm::drop);
        PETAL_STORMS.clear();
    }

    /** How many of each effect are running, for the self-test. */
    static int live(String what) {
        return switch (what) {
            case "thickets" -> THICKETS.size();
            case "blooms" -> BLOOMS.size();
            case "warded" -> WARDED.size();
            case "fissures" -> FISSURES.size();
            case "shards" -> SHARDS.size();
            case "walls" -> WALLS.size();
            case "shells" -> SHELLS.size();
            case "boulders" -> BOULDERS.size();
            default -> -1;
        };
    }

    // ---------------------------------------------------------------- Thornfield

    static final double THORN_AREA = 4, THORN_REACH = 24;
    /** The field runs half again as far away from the caster as across (owner, 2026-11-22). */
    static final double THORN_LONG = 1.5;

    static final int THORN_TICKS = 400, ROOT_GROW = 8, ROOTS_MAX = 48; // 20 s (owner, 2026-11-29; was 8)

    static final class Thicket {
        final CastContext.Cast cast = CastContext.elemental();
        final ServerPlayer owner;
        final ServerLevel level;
        final Vec3 centre, along;
        final double radius, dmg;
        int ticks, age;
        final List<Root> roots = new ArrayList<>();

        Thicket(ServerPlayer owner, Vec3 centre, Vec3 along, double radius, int ticks, double dmg) {
            this.owner = owner;
            this.level = owner.level();
            this.centre = centre;
            this.along = along;
            this.radius = radius;
            this.ticks = ticks;
            this.dmg = dmg;
        }

        /** Inside the field: an oval, {@code radius} across and {@code THORN_LONG} times that along the caster's aim. */
        boolean holds(LivingEntity e) {
            double dx = e.getX() - centre.x, dz = e.getZ() - centre.z;
            double a = (dx * along.x + dz * along.z) / (radius * THORN_LONG),
                    b = (dx * -along.z + dz * along.x) / radius;
            return a * a + b * b <= 1 && e.getY() > centre.y - 1.5 && e.getY() < centre.y + 2.5;
        }
    }

    static final List<Thicket> THICKETS = new ArrayList<>();

    /**
     * Roots of light break from the ground you aim at: monsters among them are slowed hard and cut each second. The
     * field reaches half again as far away from you as across, its near edge where you aimed.
     */
    static boolean thornfield(ServerLevel level, ServerPlayer p, double dmg) {
        Vec3 at = floor(level, aim(level, p, SpellUpgrades.scale(Spell.THORNFIELD, REACH, THORN_REACH)), 24);
        double radius = SpellUpgrades.scale(Spell.THORNFIELD, AREA, THORN_AREA);
        Vec3 along = p.getLookAngle().multiply(1, 0, 1);
        along = along.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : along.normalize();
        Vec3 centre = at.add(along.scale(radius * (THORN_LONG - 1)));
        var t = new Thicket(
                p, centre, along, radius, SpellUpgrades.scaleInt(Spell.THORNFIELD, DURATION, THORN_TICKS), dmg);
        THICKETS.add(t);
        for (double offset : new double[] {-radius, 0, radius}) {
            var ground = floor(level, centre.add(along.scale(offset)).add(0, 1.5, 0), 4);
            StoryGlow.place(level, BlockPos.containing(ground.add(0, .35, 0)), 12, t.ticks);
        }
        sprout(t);
        sound(level, centre, SoundEvents.ROOTED_DIRT_BREAK, 1.4f, .7f);
        sound(level, centre, SoundEvents.SWEET_BERRY_BUSH_PLACE, 1.2f, .8f);
        sound(level, centre, SoundEvents.HANGING_ROOTS_PLACE, 1.2f, .7f);
        return true;
    }

    /**
     * The roots: hanging roots turned to grow upward, with a few clumps of mangrove root at their feet, each rising out
     * of the ground over {@link #ROOT_GROW} ticks to its own height and turn. Lit by the world, not self-lit, so they
     * read as roots.
     */
    private static void sprout(Thicket t) {
        var random = t.level.getRandom();
        double area = Math.PI * t.radius * t.radius * THORN_LONG;
        int n = (int) Math.min(ROOTS_MAX, Math.max(10, area * .6));
        for (int k = 0; k < n; k++) {
            double a = random.nextDouble() * Math.PI * 2, r = Math.sqrt(random.nextDouble());
            double u = Math.cos(a) * r * t.radius * THORN_LONG, v = Math.sin(a) * r * t.radius;
            Vec3 spot = t.centre.add(t.along.scale(u)).add(new Vec3(-t.along.z, 0, t.along.x).scale(v));
            Vec3 ground = floor(t.level, spot.add(0, 1.5, 0), 4);
            boolean clump = random.nextInt(4) == 0;
            var d = EntityTypes.BLOCK_DISPLAY.create(t.level, EntitySpawnReason.MOB_SUMMONED);
            if (d == null) continue;
            d.setBlockState((clump ? Blocks.MANGROVE_ROOTS : Blocks.HANGING_ROOTS).defaultBlockState());
            float w = clump ? .45f + random.nextFloat() * .2f : .8f + random.nextFloat() * .35f;
            float h = clump ? .25f + random.nextFloat() * .2f : .7f + random.nextFloat() * .7f;
            float turn = random.nextFloat() * (float) Math.PI * 2;
            root(d, w, .02f, turn, !clump, 0);
            SpellKit.track(t.level, d, ground);
            d.setBrightnessOverride(null);
            t.roots.add(new Root(d, w, !clump));
            int delay = random.nextInt(5);
            Scheduler.later(1 + delay, () -> {
                if (!d.isRemoved()) root(d, w, h, turn, !clump, ROOT_GROW);
            });
        }
        t.level.sendParticles(
                new net.minecraft.core.particles.BlockParticleOption(
                        ParticleTypes.BLOCK, Blocks.ROOTED_DIRT.defaultBlockState()),
                t.centre.x,
                t.centre.y + .2,
                t.centre.z,
                40,
                t.radius * .6,
                .1,
                t.radius * .6,
                .1);
    }

    /** One root {@code w} wide and {@code h} tall standing on its display's spot, flipped upright if it hangs. */
    private static void root(Display.BlockDisplay d, float w, float h, float turn, boolean flip, int ticks) {
        var rot = new Quaternionf().rotateY(turn);
        if (flip) rot.rotateX((float) Math.PI);
        var size = new Vector3f(w, h, w);
        Vector3f mid = rot.transform(new Vector3f(w / 2, h / 2, w / 2));
        var offset = new Vector3f(0, h / 2, 0).sub(mid);
        d.setTransformation(new Transformation(offset, rot, size, new Quaternionf()));
        d.setTransformationInterpolationDelay(0);
        d.setTransformationInterpolationDuration(ticks);
    }

    /** One root of a thicket: its display, how wide it grew, and whether it is a hanging root turned upright. */
    record Root(Display.BlockDisplay d, float w, boolean flip) {}

    /** The roots sink back into the ground, then go. */
    private static void wither(Thicket t) {
        var random = t.level.getRandom();
        for (var r : t.roots) {
            var d = r.d();
            if (d.isRemoved()) continue;
            float turn = random.nextFloat() * (float) Math.PI * 2;
            root(d, r.w(), .02f, turn, r.flip(), ROOT_GROW);
            Scheduler.later(ROOT_GROW + 1, () -> SpellKit.drop(d));
        }
        t.roots.clear();
    }

    static void tickThickets() {
        for (Iterator<Thicket> it = THICKETS.iterator(); it.hasNext(); ) {
            var t = it.next();
            var p = t.owner;
            if (p.isRemoved() || --t.ticks < 0) {
                if (!p.isRemoved() && SpellUpgrades.perk(p, Spell.THORNFIELD, "Last Bloom")) {
                    for (var e : inThicket(t)) Spells.hit(p, e, t.dmg * 3, Spell.THORNFIELD);
                    t.level.sendParticles(
                            new DustParticleOptions(0xFFE08A, 1.4f),
                            t.centre.x,
                            t.centre.y + .5,
                            t.centre.z,
                            60,
                            t.radius * .5,
                            .4,
                            t.radius * .5,
                            0);
                    sound(t.level, t.centre, SoundEvents.AMETHYST_CLUSTER_BREAK, 1.2f, .9f);
                }
                wither(t);
                sound(t.level, t.centre, SoundEvents.ROOTED_DIRT_PLACE, 1f, .6f);
                it.remove();
                continue;
            }
            boolean cut = t.age++ % 20 == 0;
            boolean strangle = SpellUpgrades.perk(p, Spell.THORNFIELD, "Strangling Roots");
            boolean venom = SpellUpgrades.perk(p, Spell.THORNFIELD, "Venom Thorns");
            if (cut && SpellUpgrades.perk(p, Spell.THORNFIELD, "Healing Roots") && t.holds(p)) p.heal(1);
            for (var e : inThicket(t)) {
                if (strangle) Perks.root(e, p, 10);
                else e.addEffect(new MobEffectInstance(THORN_SLOW, 10, 0, false, false, false), p);
                if (!cut) continue;
                Spells.hit(p, e, t.dmg, Spell.THORNFIELD, t.cast);
                if (venom) e.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 0), p);
                t.level.sendParticles(ParticleTypes.CRIT, e.getX(), e.getY() + .4, e.getZ(), 5, .3, .2, .3, .1);
                t.level.sendParticles(
                        new net.minecraft.core.particles.BlockParticleOption(
                                ParticleTypes.BLOCK, Blocks.HANGING_ROOTS.defaultBlockState()),
                        e.getX(),
                        e.getY() + .3,
                        e.getZ(),
                        6,
                        .3,
                        .2,
                        .3,
                        .05);
            }
        }
    }

    private static List<LivingEntity> inThicket(Thicket t) {
        double reach = t.radius * THORN_LONG + 1;
        return t.level.getEntitiesOfClass(
                LivingEntity.class,
                new AABB(t.centre, t.centre).inflate(reach, 3, reach),
                e -> monster(t.owner, e) && t.holds(e));
    }

    // ---------------------------------------------------------------- Golden Apple

    /** Regeneration II for 5 s and Absorption I for 2 min, as eating a golden apple gives. */
    static final int APPLE_REGEN = 100, APPLE_ABSORB = 2400;
    /** An enchanted golden apple: Regeneration II 20 s, Absorption IV 2 min, Resistance and Fire Resistance 5 min. */
    static final int GOD_REGEN = 400, GOD_ABSORB = 2400, GOD_GUARD = 6000;

    /** You gain the effects of a golden apple (an enchanted one with the upgrade). */
    static boolean goldenApple(ServerLevel level, ServerPlayer p) {
        boolean god = SpellUpgrades.perk(p, Spell.RENEWAL, "Enchanted Golden Apple");
        boolean feast = SpellUpgrades.perk(p, Spell.RENEWAL, "Golden Feast");
        int regen = SpellUpgrades.scaleInt(Spell.RENEWAL, DURATION, god ? GOD_REGEN : APPLE_REGEN),
                absorb = SpellUpgrades.scaleInt(Spell.RENEWAL, DURATION, god ? GOD_ABSORB : APPLE_ABSORB),
                guard = SpellUpgrades.scaleInt(Spell.RENEWAL, DURATION, GOD_GUARD);
        List<ServerPlayer> fed = new ArrayList<>(List.of(p));
        if (SpellUpgrades.perk(p, Spell.RENEWAL, "Shared Apple"))
            for (var other : level.getEntitiesOfClass(
                    ServerPlayer.class, p.getBoundingBox().inflate(8)))
                if (other != p && other.isAlive() && !other.isSpectator()) fed.add(other);
        boolean meal = SpellUpgrades.perk(p, Spell.RENEWAL, "Hearty Meal"),
                cleanse = SpellUpgrades.perk(p, Spell.RENEWAL, "Cleansing Apple"),
                stride = SpellUpgrades.perk(p, Spell.RENEWAL, "Golden Stride");
        for (var pl : fed) {
            if (meal) pl.getFoodData().eat(6, 1.2f);
            if (cleanse) cleanse(pl);
            if (stride) pl.addEffect(new MobEffectInstance(MobEffects.SPEED, 600, 0, false, true, true));
            pl.addEffect(new MobEffectInstance(MobEffects.REGENERATION, regen, 1));
            pl.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, absorb, god ? 3 : 0));
            if (god) {
                pl.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, guard, 0));
                pl.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, guard, 0));
            }
            if (feast) {
                pl.getFoodData().setFoodLevel(20);
                pl.getFoodData().setSaturation(20);
            }
            pl.level()
                    .sendParticles(
                            new net.minecraft.core.particles.ItemParticleOption(
                                    ParticleTypes.ITEM,
                                    god
                                            ? net.minecraft.world.item.Items.ENCHANTED_GOLDEN_APPLE
                                            : net.minecraft.world.item.Items.GOLDEN_APPLE),
                            pl.getX(),
                            pl.getY() + .3,
                            pl.getZ(),
                            16,
                            .3,
                            .1,
                            .3,
                            .08);
        }
        atFeet(p, new DustParticleOptions(0xFFD54A, 1.5f), ParticleTypes.WAX_ON, 24);
        forOthers(p, ParticleTypes.END_ROD, p.position().add(0, 1, 0), 20, .6, .1);
        sound(level, p.position(), SoundEvents.GENERIC_EAT.value(), 1f, 1f);
        sound(level, p.position(), SoundEvents.PLAYER_BURP, .8f, 1.1f);
        if (god) sound(level, p.position(), SoundEvents.TOTEM_USE, .5f, 1.6f);
        return true;
    }

    // ---------------------------------------------------------------- Purify

    static final int PURE_TICKS = 160;
    // owner, 2026-11-23: 8 s, was 5
    static final double WARD_BURST = 3;
    /** Players no harmful effect can touch for a moment after Purify. */
    static final Map<LivingEntity, Long> WARDED = new IdentityHashMap<>();

    /** Lifts every harmful effect, puts out fire and frost, and keeps new ones off for a moment. */
    static boolean purify(ServerLevel level, ServerPlayer p) {
        int ward = SpellUpgrades.scaleInt(Spell.PURIFY, DURATION, PURE_TICKS);
        for (var pl : withFriends(p, perk(p, Spell.PURIFY, "Shared Purify"))) {
            int lifted = 0;
            for (var effect : new ArrayList<>(pl.getActiveEffects()))
                if (effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) {
                    pl.removeEffect(effect.getEffect());
                    lifted++;
                }
            if (pl.isOnFire()) lifted++;
            pl.clearFire();
            pl.setTicksFrozen(0);
            if (perk(p, Spell.PURIFY, "Mending Purity") && lifted > 0) pl.heal(2 * lifted);
            if (perk(p, Spell.PURIFY, "Spark of Life"))
                pl.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 0, false, false, true));
            if (perk(p, Spell.PURIFY, "Fireproof Ward"))
                pl.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, ward, 0, false, false, true));
            if (perk(p, Spell.PURIFY, "Mana Back")) Perks.mana(p, 3 * lifted);
            WARDED.put(pl, level.getGameTime() + ward);
            pl.level().sendParticles(ParticleTypes.WAX_OFF, pl.getX(), pl.getY() + 1, pl.getZ(), 14, .3, .5, .3, .5);
        }
        if (perk(p, Spell.PURIFY, "Ward Burst"))
            for (var e : Perks.nearestMonsters(p, null, p.position(), WARD_BURST, 32)) {
                if (e instanceof Mob m && Cage.mighty(m)) continue;
                Vec3 away = e.position().subtract(p.position()).multiply(1, 0, 1);
                away = away.lengthSqr() < 1e-4 ? p.getLookAngle() : away.normalize();
                double keep = 1 - SpellKit.knockResist(e);
                e.setDeltaMovement(away.scale(1.1 * keep).add(0, .35 * keep, 0));
                e.needsSync = true;
            }
        flourish(p, 0xF4F7FF);
        sound(level, p.position(), SoundEvents.BREWING_STAND_BREW, 1f, 1.6f);
        sound(level, p.position(), SoundEvents.AMETHYST_BLOCK_CHIME, 1f, 1.4f);
        return true;
    }

    /** Whether a harmful effect may not take hold on {@code e} just now (Purify's moment). */
    public static boolean warded(LivingEntity e) {
        Long until = WARDED.get(e);
        return until != null && e.level().getGameTime() < until;
    }

    private static void tickWards() {
        WARDED.entrySet()
                .removeIf(en -> en.getKey().isRemoved() || en.getKey().level().getGameTime() >= en.getValue());
        for (var it = FormSpells.TIDAL.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            var p = en.getKey();
            var g = en.getValue();
            long now = p.level().getGameTime();
            if (p.isRemoved() || now >= g.until()) {
                it.remove();
                continue;
            }
            if (!p.isInWater() || now % 20 != 0) continue;
            if (g.tidal()) p.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 30, 0, false, false, true));
            if (g.pressure()) p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 30, 0, false, false, true));
            if (g.healing() && now % 80 == 0) p.heal(2);
            if (g.sonar())
                for (var e : Perks.nearestMonsters(p, null, p.position(), FormSpells.SONAR, 64))
                    if (e.isInWater())
                        e.addEffect(new MobEffectInstance(MobEffects.GLOWING, 30, 0, false, false, false));
            if (g.undertow())
                for (var e : Perks.nearestMonsters(p, null, p.position(), 8, 32))
                    if (e.isInWater()) e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 30, 1), p);
        }
    }

    // ---------------------------------------------------------------- Lifebloom

    static final double BLOOM_REACH = 16, BLOOM_RADIUS = 6, RING_STEP = .9;
    static final int BLOOM_TICKS = 400, BLOOM_PULSE = 40, SEEDFALL_TICKS = 600, GROW_TICKS = 16;

    /** One piece of the tree: a block, its centre above the root, its size and its turn. */
    record Piece(BlockState block, float x, float y, float z, float w, float h, float yaw, float tilt) {}

    /** A small flowering tree of light (owner, 2026-11-23: "an actual magical beautiful tree"). */
    static final List<Piece> TREE = List.of(
            new Piece(Blocks.STRIPPED_CHERRY_LOG.defaultBlockState(), 0, 1.086f, 0, .34f, 2.171f, 0, 0),
            new Piece(Blocks.STRIPPED_CHERRY_LOG.defaultBlockState(), .32f, 1.921f, .05f, .2f, .8f, .3f, -.6f),
            new Piece(Blocks.STRIPPED_CHERRY_LOG.defaultBlockState(), -.3f, 2.021f, -.1f, .2f, .75f, -.4f, .55f),
            new Piece(Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState(), 0, 2.621f, 0, 1.35f, 1.1f, .4f, 0),
            new Piece(Blocks.CHERRY_LEAVES.defaultBlockState(), .72f, 2.371f, .15f, 1f, .85f, .9f, 0),
            new Piece(Blocks.CHERRY_LEAVES.defaultBlockState(), -.68f, 2.421f, -.2f, 1f, .85f, .2f, 0),
            new Piece(Blocks.FLOWERING_AZALEA_LEAVES.defaultBlockState(), .1f, 2.371f, .72f, .9f, .8f, 1.2f, 0),
            new Piece(Blocks.CHERRY_LEAVES.defaultBlockState(), -.12f, 2.321f, -.72f, .9f, .8f, .7f, 0),
            new Piece(Blocks.CHERRY_LEAVES.defaultBlockState(), .05f, 3.321f, .05f, .85f, .7f, .1f, 0),
            // Lanterns of light hanging under the crown.
            new Piece(Blocks.PEARLESCENT_FROGLIGHT.defaultBlockState(), .62f, 1.851f, .38f, .2f, .2f, .5f, 0),
            new Piece(Blocks.PEARLESCENT_FROGLIGHT.defaultBlockState(), -.55f, 1.891f, -.42f, .2f, .2f, .2f, 0),
            new Piece(Blocks.PEARLESCENT_FROGLIGHT.defaultBlockState(), .18f, 1.821f, -.66f, .18f, .18f, .9f, 0),
            new Piece(Blocks.PEARLESCENT_FROGLIGHT.defaultBlockState(), -.35f, 1.871f, .6f, .18f, .18f, .3f, 0));

    /** The tree is drawn this much bigger than its pieces above: a crown a little over six blocks up. */
    static final float TREE_SCALE = 1.75f;

    static final class Bloom {
        final CastContext.Cast cast = CastContext.elemental();
        final ServerPlayer owner;
        final ServerLevel level;
        final List<Display.BlockDisplay> tree = new ArrayList<>(), ring = new ArrayList<>();
        final Vec3 at;
        final double radius, heal;
        final boolean thorns, seedfall;
        boolean regrowth, manaBloom;
        int left, pulse, age;
        /** The light it sheds while it stands, as much as two pieces of Light gear (owner, 2026-11-23). */
        BlockPos lamp;

        Bloom(
                ServerPlayer owner,
                ServerLevel level,
                Vec3 at,
                double radius,
                int left,
                double heal,
                boolean thorns,
                boolean seedfall) {
            this.owner = owner;
            this.level = level;
            this.at = at;
            this.radius = radius;
            this.left = left;
            this.heal = heal;
            this.thorns = thorns;
            this.seedfall = seedfall;
        }
    }

    static final List<Bloom> BLOOMS = new ArrayList<>();

    /** For the client test: where the first standing tree roots, or null. */
    public static Vec3 treeRoot() {
        return BLOOMS.isEmpty() ? null : BLOOMS.get(0).at;
    }

    /** Where a blossom roots: the ground under where you look (16), else under your feet. */
    static Vec3 bloomRoot(ServerLevel level, ServerPlayer p) {
        Vec3 aim = SpellKit.aimPoint(p, BLOOM_REACH);
        // Stepped back off a wall it was aimed at, then dropped to the ground.
        Vec3 from = aim == null ? p.position() : aim.subtract(p.getLookAngle().scale(.3));
        return ground(level, from.add(0, .6, 0), p);
    }

    private static Vec3 ground(ServerLevel level, Vec3 from, ServerPlayer p) {
        var hit = level.clip(
                new ClipContext(from, from.add(0, -6, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        return hit.getType() == HitResult.Type.MISS ? from.add(0, -.6, 0) : hit.getLocation();
    }

    /** A flowering tree of light where you look that heals your side within its ring every two seconds. */
    static boolean lifebloom(ServerLevel level, ServerPlayer p) {
        Vec3 at = bloomRoot(level, p);
        // One each: a new cast moves it.
        BLOOMS.removeIf(b -> {
            if (b.owner != p) return false;
            fell(b);
            return true;
        });
        var b = new Bloom(
                p,
                level,
                at,
                SpellUpgrades.scale(Spell.LIFEBLOOM, AREA, BLOOM_RADIUS),
                SpellUpgrades.scaleInt(Spell.LIFEBLOOM, DURATION, BLOOM_TICKS),
                perk(p, Spell.LIFEBLOOM, "Deep Roots") ? 4 : 2,
                perk(p, Spell.LIFEBLOOM, "Thornbloom"),
                perk(p, Spell.LIFEBLOOM, "Seedfall"));
        for (Piece piece : TREE) {
            var d = EntityTypes.BLOCK_DISPLAY.create(level, EntitySpawnReason.MOB_SUMMONED);
            if (d == null) continue;
            d.setBlockState(piece.block());
            shape(d, piece, .02f, 0);
            b.tree.add(SpellKit.track(level, d, at));
        }
        b.regrowth = perk(p, Spell.LIFEBLOOM, "Regrowth");
        b.manaBloom = perk(p, Spell.LIFEBLOOM, "Mana Bloom");
        ring(b);
        BLOOMS.add(b);
        level.sendParticles(ParticleTypes.CHERRY_LEAVES, at.x, at.y + 1.5, at.z, 40, .8, .8, .8, .02);
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, at.x, at.y + .3, at.z, 20, .6, .2, .6, .05);
        sound(level, at, SoundEvents.BONE_MEAL_USE, 1f, .8f);
        sound(level, at, SoundEvents.AMETHYST_BLOCK_CHIME, 1f, 1.2f);
        pulse(level, b);
        return true;
    }

    /** Draws a tree piece at {@code grow} of its size (it grows from its own base). */
    private static void shape(Display d, Piece piece, float grow, int interpolate) {
        grow *= TREE_SCALE;
        float w = piece.w() * grow, h = piece.h() * grow;
        var rot = new Quaternionf().rotateY(piece.yaw()).rotateZ(piece.tilt());
        // The piece's centre sits at (x, y, z) at full size; growing, it rises out of the root.
        Vector3f centre = new Vector3f(piece.x(), piece.y(), piece.z()).mul(grow);
        Vector3f offset =
                rot.transform(new Vector3f(w / 2, h / 2, w / 2)).negate().add(centre);
        d.setTransformation(new Transformation(offset, rot, new Vector3f(w, h, w), new Quaternionf()));
        d.setTransformationInterpolationDelay(0);
        d.setTransformationInterpolationDuration(interpolate);
    }

    /**
     * The healing ring, drawn for as long as the tree stands (owner, 2026-11-23: "always visible, not flashing in and
     * out"): thin glowing strips laid on the ground all round it.
     */
    private static void ring(Bloom b) {
        int n = Math.max(12, (int) Math.ceil(2 * Math.PI * b.radius / RING_STEP));
        float len = (float) (2 * Math.PI * b.radius / n) * .82f, w = .16f, h = .05f;
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * i / n;
            Vec3 on = new Vec3(b.at.x + Math.cos(a) * b.radius, b.at.y, b.at.z + Math.sin(a) * b.radius);
            Vec3 g = ground(b.level, on.add(0, 1.5, 0), b.owner);
            var d = EntityTypes.BLOCK_DISPLAY.create(b.level, EntitySpawnReason.MOB_SUMMONED);
            if (d == null) continue;
            d.setBlockState(Blocks.PEARLESCENT_FROGLIGHT.defaultBlockState());
            var rot = new Quaternionf().rotateY((float) (-a - Math.PI / 2));
            Vector3f offset = rot.transform(new Vector3f(len / 2, 0, w / 2)).negate();
            d.setTransformation(new Transformation(offset, rot, new Vector3f(len, h, w), new Quaternionf()));
            b.ring.add(SpellKit.track(b.level, d, g.add(0, .03, 0)));
        }
    }

    static final int BLOOM_LIGHT = 12;

    /** Lights the tree's foot, in the first open block above its root. */
    private static void lamp(Bloom b) {
        var bloomRoot = BlockPos.containing(b.at);
        for (int dy = 1; dy <= 2 && b.lamp == null; dy++) {
            var at = bloomRoot.above(dy);
            if (StoryGlow.place(b.level, at, BLOOM_LIGHT, b.left)) b.lamp = at;
        }
    }

    /** Takes a tree down: it shrinks back into the ground, then goes; the ring and its light go at once. */
    private static void fell(Bloom b) {
        b.ring.forEach(SpellKit::drop);
        b.ring.clear();
        for (int i = 0; i < b.tree.size() && i < TREE.size(); i++) shape(b.tree.get(i), TREE.get(i), .02f, 10);
        var gone = List.copyOf(b.tree);
        b.tree.clear();
        Scheduler.later(10, () -> gone.forEach(SpellKit::drop));
    }

    /** Players, tamed pets and villagers within the blossom's reach. */
    static List<LivingEntity> friends(ServerLevel level, Vec3 c, double r) {
        return level.getEntitiesOfClass(
                LivingEntity.class,
                new AABB(c, c).inflate(r),
                e -> e.isAlive()
                        && (e instanceof Player
                                || e instanceof AbstractVillager
                                || e instanceof OwnableEntity own && own.getOwner() != null)
                        && e.position().distanceToSqr(c) <= r * r);
    }

    private static void pulse(ServerLevel level, Bloom b) {
        Vec3 crown = b.at.add(0, (2.1 + 1 / TREE_SCALE) * TREE_SCALE, 0);
        for (var e : friends(level, b.at, b.radius)) {
            boolean hurt = e.getHealth() < e.getMaxHealth();
            e.heal((float) b.heal);
            if (b.regrowth) e.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, 0, false, true, true));
            for (var fx : List.copyOf(e.getActiveEffects()))
                if (fx.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) {
                    e.removeEffect(fx.getEffect());
                    break;
                }
            if (hurt)
                level.sendParticles(
                        ParticleTypes.HEART, e.getX(), e.getY() + e.getBbHeight() + .3, e.getZ(), 2, .3, .1, .3, 0);
            SpellKit.line(level, crown, chest(e), ParticleTypes.HAPPY_VILLAGER, .8);
        }
        if (b.thorns && !b.owner.isRemoved())
            for (var e : Perks.nearestMonsters(b.owner, null, b.at, b.radius, 32)) {
                Spells.hit(b.owner, e, Perks.flat(b.owner, 2, Spell.LIFEBLOOM, b.cast), Spell.LIFEBLOOM, b.cast);
                level.sendParticles(ParticleTypes.CRIT, e.getX(), chest(e).y, e.getZ(), 6, .3, .3, .3, .1);
            }
        if (b.manaBloom && !b.owner.isRemoved() && b.owner.position().distanceToSqr(b.at) <= b.radius * b.radius)
            Perks.mana(b.owner, 3);
        level.sendParticles(ParticleTypes.CHERRY_LEAVES, crown.x, crown.y, crown.z, 12, .7, .4, .7, .01);
        sound(level, b.at, SoundEvents.AMETHYST_BLOCK_CHIME, .8f, 1.5f);
    }

    static void tickBlooms() {
        for (Iterator<Bloom> it = BLOOMS.iterator(); it.hasNext(); ) {
            Bloom b = it.next();
            ServerLevel level = b.level;
            if (b.tree.isEmpty() || b.tree.get(0).isRemoved()) {
                fell(b);
                it.remove();
                continue;
            }
            if (b.age++ == 1) {
                for (int i = 0; i < b.tree.size() && i < TREE.size(); i++)
                    shape(b.tree.get(i), TREE.get(i), 1f, GROW_TICKS);
                lamp(b);
            }
            if (--b.left <= 0) {
                it.remove();
                if (b.seedfall)
                    for (var e : friends(level, b.at, b.radius))
                        e.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, SEEDFALL_TICKS, 0, false, true, true));
                level.sendParticles(ParticleTypes.CHERRY_LEAVES, b.at.x, b.at.y + 1.6, b.at.z, 50, .9, .8, .9, .02);
                fell(b);
                continue;
            }
            if (++b.pulse >= BLOOM_PULSE) {
                b.pulse = 0;
                pulse(level, b);
            }
            if (b.left % 4 == 0) {
                level.sendParticles(ParticleTypes.SPORE_BLOSSOM_AIR, b.at.x, b.at.y + 3.4, b.at.z, 3, 1.5, 1, 1.5, 0);
                level.sendParticles(ParticleTypes.CHERRY_LEAVES, b.at.x, b.at.y + 3.6, b.at.z, 2, 1.4, .5, 1.4, 0);
            }
            if (b.left % 7 == 0)
                level.sendParticles(ParticleTypes.END_ROD, b.at.x, b.at.y + 3.6, b.at.z, 1, 1.4, .8, 1.4, .01);
        }
    }

    // ---------------------------------------------------------------- Sinkhole and Worldroot (owner, 2026-12-11)

    static final List<Sink> SINKS = new ArrayList<>();

    /** Ground that gives way: monsters sink and are held, then crushed as it closes. */
    static final class Sink {
        final ServerPlayer owner;
        final ServerLevel level;
        final CastContext.Cast cast = CastContext.current();
        final Vec3 at;
        final double r, dmg;
        final int hold;
        final boolean quicksand, bloom, whole, grasp;
        /** Flowers grown on its dead. */
        int graves;
        /** The pit (a round black hole in the ground) and the rim of earth that crumbles into it. */
        Display.ItemDisplay pit;

        final List<Display.BlockDisplay> rim = new ArrayList<>();
        /** Every monster the pit has taken, at the cast or walking in later (owner, 2026-12-13). */
        final java.util.Set<java.util.UUID> caught = new java.util.HashSet<>();

        int age;

        Sink(ServerPlayer owner, Vec3 at, double dmg) {
            this.owner = owner;
            this.level = owner.level();
            this.at = at;
            this.dmg = dmg;
            r = SpellUpgrades.scale(Spell.SINKHOLE, SpellUpgrades.Stat.AREA, 3.5);
            hold = SpellUpgrades.scaleInt(Spell.SINKHOLE, SpellUpgrades.Stat.DURATION, 60);
            quicksand = SpellUpgrades.perk(owner, Spell.SINKHOLE, "Hungry Earth");
            bloom = SpellUpgrades.perk(owner, Spell.SINKHOLE, "Blossoming Grave");
            whole = SpellUpgrades.perk(owner, Spell.SINKHOLE, "Swallowed Whole");
            grasp = SpellUpgrades.perk(owner, Spell.SINKHOLE, "Grasping Earth");
        }
    }

    static boolean sinkhole(ServerLevel level, ServerPlayer p, double dmg) {
        Vec3 at = SpellKit.groundAim(p, 20);
        if (at == null) {
            SpellKit.say(p, "No ground there for a sinkhole");
            return false;
        }
        var sink = new Sink(p, at, dmg);
        swallow(sink);
        openPit(level, sink);
        SINKS.add(sink);
        SpellKit.sound(level, at, SoundEvents.ROOTED_DIRT_BREAK, 1.2f, .5f);
        SpellKit.sound(level, at, SoundEvents.STONE_BREAK, 1f, .6f);
        return true;
    }

    static void tickSinks() {
        for (Iterator<Sink> it = SINKS.iterator(); it.hasNext(); ) {
            Sink k = it.next();
            k.age++;
            crumble(k);
            // Monsters that walk in after it opens sink too (owner, 2026-12-13).
            if (k.age % 5 == 0 && k.age < k.hold) swallow(k);
            if (k.quicksand && k.age % 5 == 0 && k.age < k.hold) drag(k);
            if (k.age < k.hold) continue;
            crush(k, 1);
            slamShut(k);
            it.remove();
        }
    }

    /** Each monster in the pit not yet taken: the fall's quarter hit, then held until the crush. */
    private static void swallow(Sink k) {
        for (LivingEntity e : Perks.nearestMonsters(k.owner, null, k.at, k.r, 32)) {
            if (!k.caught.add(e.getUUID())) continue;
            Spells.hit(k.owner, e, k.dmg * .25, Spell.SINKHOLE, k.cast);
            if (e.isAlive()) Perks.root(e, k.owner, k.hold - k.age + 5);
        }
    }

    /** Hungry Earth: monsters within 3 blocks of the rim are dragged toward the pit. */
    private static void drag(Sink k) {
        for (LivingEntity e : Perks.nearestMonsters(k.owner, null, k.at, k.r + 3, 32)) {
            if (k.caught.contains(e.getUUID())) continue;
            Vec3 in = k.at.subtract(e.position()).multiply(1, 0, 1);
            if (in.lengthSqr() < .01) continue;
            e.setDeltaMovement(in.normalize().scale(.45).add(0, .05, 0));
            e.needsSync = true;
        }
    }

    private static void crush(Sink k, double power) {
        for (LivingEntity e : Perks.nearestMonsters(k.owner, null, k.at, k.r + .5, 32)) {
            Spells.hit(k.owner, e, k.dmg * power, Spell.SINKHOLE, k.cast);
            // Swallowed Whole: the ground keeps what is nearly dead.
            if (k.whole && e.isAlive() && !SpellKit.mighty(e) && e.getHealth() < e.getMaxHealth() * .25)
                Perks.quietly(() ->
                        Spells.hit(k.owner, e, e.getHealth() + e.getAbsorptionAmount() + 5, Spell.SINKHOLE, k.cast));
            if (k.bloom && !e.isAlive() && ++k.graves <= 5) SchoolPerks.blossom(k.level, e.position());
            if (!e.isAlive()) continue;
            if (k.grasp) Perks.root(e, k.owner, 40);
        }
        var earth = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ROOTED_DIRT.defaultBlockState());
        k.level.sendParticles(earth, k.at.x, k.at.y + .4, k.at.z, 80, k.r * .5, .3, k.r * .5, .2);
        k.level.sendParticles(ParticleTypes.CLOUD, k.at.x, k.at.y + .3, k.at.z, 20, k.r * .4, .1, k.r * .4, .02);
        SpellKit.sound(k.level, k.at, SoundEvents.GENERIC_EXPLODE.value(), .6f, .5f);
        SpellKit.sound(k.level, k.at, SoundEvents.ROOTED_DIRT_PLACE, 1.2f, .6f);
    }

    private static final Quaternionf FLAT = new Quaternionf().rotationX((float) (-Math.PI / 2));

    /**
     * The ground gives way (owner, 2026-12-11: "pitiful" before): a black pit spreads open where you looked and a ring
     * of earth chunks stands round its lip, ready to fall in.
     */
    private static void openPit(ServerLevel level, Sink k) {
        k.pit = SpellKit.effectItem(
                level, k.at.add(0, .04, 0), net.minecraft.world.item.Items.COARSE_DIRT, "sinkhole_pit");
        if (k.pit != null) SpellKit.poseItem(k.pit, FLAT, .4f, .4f, .02f);
        float full = (float) (k.r * 2.15);
        for (int i = 1; i <= 8; i++) {
            float size = .4f + (full - .4f) * (1 - (1 - i / 8f) * (1 - i / 8f));
            Scheduler.later(i, () -> {
                if (k.pit != null && !k.pit.isRemoved()) {
                    k.pit.setTransformation(new Transformation(
                            new Vector3f(), FLAT, new Vector3f(size, size, .02f), new Quaternionf()));
                    k.pit.setTransformationInterpolationDelay(0);
                    k.pit.setTransformationInterpolationDuration(1);
                }
            });
        }
        BlockState[] earth = {
            Blocks.GRASS_BLOCK.defaultBlockState(),
            Blocks.COARSE_DIRT.defaultBlockState(),
            Blocks.GRASS_BLOCK.defaultBlockState(),
            Blocks.ROOTED_DIRT.defaultBlockState(),
            Blocks.MUD.defaultBlockState()
        };
        int chunks = 14;
        for (int i = 0; i < chunks; i++) {
            double a = i * Math.PI * 2 / chunks;
            var chunk = SpellKit.effectBlock(
                    level, k.at.add(Math.cos(a) * k.r * .92, .2, Math.sin(a) * k.r * .92), earth[i % earth.length]);
            if (chunk == null) continue;
            SpellKit.centred(chunk, .75f, new Quaternionf().rotationY((float) a), 2);
            k.rim.add(chunk);
        }
    }

    /** Over the hold the lip tips inward and sinks, and loose earth streams toward the middle. */
    private static void crumble(Sink k) {
        float progress = Math.min(1, k.age / (float) k.hold);
        if (k.age % 2 == 0)
            for (int i = 0; i < k.rim.size(); i++) {
                var chunk = k.rim.get(i);
                double a = i * Math.PI * 2 / k.rim.size();
                // Tip about the tangent so the top falls toward the pit, and slide down and in.
                var tip = new Quaternionf().rotationY((float) a).rotateZ((float)
                        (-progress * 1.1 - .15 * Math.sin(i * 1.7)));
                double in = k.r * (.92 - .25 * progress), down = .2 - progress * .65;
                chunk.setPos(k.at.x + Math.cos(a) * in, k.at.y + down, k.at.z + Math.sin(a) * in);
                SpellKit.centred(chunk, .75f - .2f * progress, tip, 2);
            }
        if (k.age % 2 == 1) {
            var dirt = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.COARSE_DIRT.defaultBlockState());
            var rng = k.level.getRandom();
            for (int i = 0; i < 8; i++) {
                double a = rng.nextDouble() * Math.PI * 2, d = k.r * (.6 + .4 * rng.nextDouble());
                // Count 0 sends the offsets as a velocity: the grains run in toward the middle.
                k.level.sendParticles(
                        dirt,
                        k.at.x + Math.cos(a) * d,
                        k.at.y + .15,
                        k.at.z + Math.sin(a) * d,
                        0,
                        -Math.cos(a),
                        -.15,
                        -Math.sin(a),
                        .25);
            }
            k.level.sendParticles(ParticleTypes.SQUID_INK, k.at.x, k.at.y + .1, k.at.z, 2, k.r * .3, 0, k.r * .3, .01);
        }
    }

    /** The crush: the lip slams into the middle and the pit closes over it. */
    private static void slamShut(Sink k) {
        for (var chunk : k.rim) {
            chunk.setPos(k.at.x, k.at.y - .2, k.at.z);
            SpellKit.centred(chunk, .4f, new Quaternionf().rotationXYZ(1, 2, .5f), 3);
            SpellKit.dropLater(chunk, 4);
        }
        k.rim.clear();
        if (k.pit != null) {
            var pit = k.pit;
            Scheduler.later(1, () -> {
                if (pit.isRemoved()) return;
                pit.setTransformation(
                        new Transformation(new Vector3f(), FLAT, new Vector3f(.1f, .1f, .02f), new Quaternionf()));
                pit.setTransformationInterpolationDelay(0);
                pit.setTransformationInterpolationDuration(3);
            });
            SpellKit.dropLater(pit, 5);
        }
        k.level.sendParticles(ParticleTypes.EXPLOSION, k.at.x, k.at.y + .4, k.at.z, 2, k.r * .3, .1, k.r * .3, 0);
    }

    static final double ROOT_RADIUS = 4;

    /** A giant root bursts up under the monster you look at, lifting it and its neighbours, then slams them down. */
    static boolean worldroot(ServerLevel level, ServerPlayer p, double dmg) {
        Spell s = Spell.WORLDROOT;
        double reach = SpellUpgrades.scale(s, SpellUpgrades.Stat.REACH, 24);
        LivingEntity aimed = Spells.lookTarget(p, reach);
        Vec3 at = aimed != null ? aimed.position() : SpellKit.groundAim(p, reach);
        if (at == null) {
            SpellKit.say(p, "Look at a creature or the ground for the root");
            return false;
        }
        double r = SpellUpgrades.scale(s, SpellUpgrades.Stat.AREA, ROOT_RADIUS);
        var cast = CastContext.current();
        rootBurst(level, p, at, r, dmg, cast);
        if (SpellUpgrades.perk(p, s, "Sleeping Root"))
            SchoolPerks.sleep(p, level, at, 300, () -> rootBurst(level, p, at, r, dmg * .75, cast));
        return true;
    }

    /**
     * The root you see (owner, 2026-12-11: "it does not even show a root"): a giant twisting root bursts out of the
     * ground where you aimed, five smaller ones tear up round it leaning outward, all in four ticks.
     */
    private record RootPart(Display.ItemDisplay display, Quaternionf turn, float width) {}

    private static List<RootPart> growRoots(ServerLevel level, Vec3 at, double r) {
        List<RootPart> roots = new ArrayList<>();
        var rng = level.getRandom();
        var trunk = SpellKit.effectItem(level, at, net.minecraft.world.item.Items.MANGROVE_ROOTS, "worldroot_root");
        var twist = new Quaternionf()
                .rotationY((float) (rng.nextDouble() * Math.PI * 2))
                .rotateX(.08f);
        SpellKit.poseFromBase(trunk, twist, .6f, .3f, 0);
        Scheduler.later(1, () -> SpellKit.poseFromBase(trunk, twist, 3.4f, 5.6f, 3));
        roots.add(new RootPart(trunk, twist, 3.4f));
        for (int i = 0; i < 5; i++) {
            double a = i * Math.PI * 2 / 5 + rng.nextDouble() * .5;
            Vec3 foot = at.add(Math.cos(a) * r * .75, 0, Math.sin(a) * r * .75);
            var tendril =
                    SpellKit.effectItem(level, foot, net.minecraft.world.item.Items.MANGROVE_ROOTS, "worldroot_root");
            // Lean outward, away from the trunk.
            var lean = new Quaternionf()
                    .rotationTo(0, 1, 0, (float) Math.cos(a) * .55f, 1, (float) Math.sin(a) * .55f)
                    .rotateY((float) (rng.nextDouble() * Math.PI));
            SpellKit.poseFromBase(tendril, lean, .3f, .2f, 0);
            float h = 2.4f + (float) rng.nextDouble() * 1.4f;
            Scheduler.later(2 + i % 2, () -> SpellKit.poseFromBase(tendril, lean, 1.3f, h, 3));
            roots.add(new RootPart(tendril, lean, 1.3f));
        }
        return roots;
    }

    /** At the slam the roots drag back under in three ticks. */
    private static void sinkRoots(List<RootPart> roots) {
        for (var root : roots) {
            if (root.display() == null || root.display().isRemoved()) continue;
            SpellKit.poseFromBase(root.display(), root.turn(), root.width(), .1f, 3);
            SpellKit.dropLater(root.display(), 4);
        }
    }

    private static List<LivingEntity> rootBurst(
            ServerLevel level, ServerPlayer p, Vec3 at, double r, double dmg, CastContext.Cast cast) {
        Spell s = Spell.WORLDROOT;
        boolean strangle = SpellUpgrades.perk(p, s, "Rootbind"),
                thorns = SpellUpgrades.perk(p, s, "Thornspray"),
                deep = SpellUpgrades.perk(p, s, "Taproot");
        List<LivingEntity> lifted = Perks.nearestMonsters(p, null, at, r, 16);
        List<RootPart> roots = growRoots(level, at, r);
        for (LivingEntity e : lifted) {
            Spells.hit(p, e, dmg * .35, s, cast);
            if (e.isAlive() && !SpellKit.mighty(e))
                SpellKit.push(e, new Vec3(0, 1.15 * (1 - .5 * SpellKit.knockResist(e)), 0));
        }
        var dirt = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ROOTED_DIRT.defaultBlockState());
        level.sendParticles(dirt, at.x, at.y + .2, at.z, 60, r * .5, .2, r * .5, .15);
        SpellKit.sound(level, at, SoundEvents.ROOTED_DIRT_BREAK, 1.5f, .4f);
        SpellKit.sound(level, at, SoundEvents.STONE_BREAK, 1.2f, .5f);
        Scheduler.later(14, () -> {
            sinkRoots(roots);
            int slammed = 0;
            for (LivingEntity e : lifted) {
                if (!e.isAlive()) continue;
                if (!SpellKit.mighty(e)) SpellKit.push(e, new Vec3(0, -1.7, 0));
                Spells.hit(p, e, dmg, s, cast);
                slammed++;
                if (strangle && e.isAlive()) Perks.root(e, p, 60);
            }
            for (LivingEntity e : Perks.nearestMonsters(p, null, at, r, 16))
                if (!lifted.contains(e)) Spells.hit(p, e, dmg * .5, s, cast);
            if (thorns)
                for (LivingEntity e : Perks.nearestMonsters(p, null, at, 8, 16)) Spells.hit(p, e, dmg * .25, s, cast);
            if (deep && p.isAlive()) p.heal(slammed);
            level.sendParticles(dirt, at.x, at.y + .3, at.z, 90, r * .6, .3, r * .6, .25);
            level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + .5, at.z, 2, .5, .1, .5, 0);
            SpellKit.sound(level, at, SoundEvents.GENERIC_EXPLODE.value(), .9f, .6f);
        });
        return lifted;
    }

    // ================================================================ The stone spells
    // Stoneskin, Stone Wall, Earthshatter, Boulder and Crystal Shell (owner, 2026-12-11: Earth merged into Nature).

    // ---------------------------------------------------------------- Stoneskin

    static int stoneskinTicks() {
        return SpellUpgrades.scaleInt(Spell.STONESKIN, SpellUpgrades.Stat.DURATION, 240);
    }

    /** A shield of {@code power} health (absorption, golden hearts) plus Resistance I, both for {@code ticks}. */
    static void stoneskin(ServerLevel level, ServerPlayer p, double power, int ticks) {
        float before = p.getAbsorptionAmount();
        // The Absorption effect sets the cap (4 per amplifier step); the shield itself is set to the exact power.
        int amp = Math.max(0, (int) Math.ceil(power / 4.0) - 1);
        p.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, ticks, amp, false, false, true));
        p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, ticks, 0, false, false, true));
        p.setAbsorptionAmount(Math.max(before, (float) power));
        sound(level, p, SoundEvents.STONE_PLACE, 1.2f, 0.6f);
        level.playSound(
                null, p.getX(), p.getY(), p.getZ(), SoundEvents.ARMOR_EQUIP_IRON, SoundSource.PLAYERS, 1.0f, 0.8f);
        var stone = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState());
        for (int i = 0; i < 28; i++) {
            double a = i * Math.PI * 2 / 28, y = (i % 7) * 0.28;
            level.sendParticles(
                    stone, p.getX() + Math.cos(a) * 0.7, p.getY() + y, p.getZ() + Math.sin(a) * 0.7, 1, 0, 0, 0, 0);
        }
        if (SpellUpgrades.perk(p, Spell.STONESKIN, "Living Rock"))
            p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, ticks, 0, false, false, true));
        if (SpellUpgrades.perk(p, Spell.STONESKIN, "Rooted")) {
            var kb = p.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
            if (kb != null) {
                kb.removeModifier(ROOTED);
                kb.addTransientModifier(new AttributeModifier(ROOTED, 1, AttributeModifier.Operation.ADD_VALUE));
                long until = level.getGameTime() + ticks;
                p.setAttached(ModData.STONE_ROOTED_UNTIL, until);
                Scheduler.later(ticks, () -> {
                    if (p.getAttachedOrElse(ModData.STONE_ROOTED_UNTIL, 0L)
                            <= p.level().getGameTime()) kb.removeModifier(ROOTED);
                });
            }
        }
        if (SpellUpgrades.perk(p, Spell.STONESKIN, "Shatterburst")) {
            boolean[] burst = {false};
            for (int t = 5; t <= ticks; t += 5)
                Scheduler.later(t, () -> {
                    if (burst[0] || !p.isAlive() || p.getAbsorptionAmount() > 0) return;
                    burst[0] = true;
                    Spells.withSpell(
                            Spell.STONESKIN, () -> Perks.burst(p, p.position().add(0, 1, 0), 4, power, stone));
                });
        }
    }

    /** Rooted's knockback immunity; a newer cast pushes its end back. */
    static final net.minecraft.resources.Identifier ROOTED = ModItems.id("stoneskin_rooted");

    // ---------------------------------------------------------------- Earthshatter

    private static final class Fissure {
        final CastContext.Cast cast = CastContext.elemental();
        final ServerPlayer owner;
        final ServerLevel level;
        Vec3 pos;
        final Vec3 dir;
        int steps;
        final double dmg, radius;
        final boolean wide;
        final Set<UUID> struck = new HashSet<>();

        Fissure(
                ServerPlayer owner,
                ServerLevel level,
                Vec3 pos,
                Vec3 dir,
                int steps,
                double dmg,
                double radius,
                boolean wide) {
            this.owner = owner;
            this.level = level;
            this.pos = pos;
            this.dir = dir;
            this.steps = steps;
            this.dmg = dmg;
            this.radius = radius;
            this.wide = wide;
        }
    }

    /** One spike: a stack of pointed dripstone pieces (base, frustum, tip) leaning together. */
    private static final class Shard {
        final List<Display.BlockDisplay> parts;
        final Quaternionf rot;
        final float w, seg;
        int age;

        Shard(List<Display.BlockDisplay> parts, Quaternionf rot, float w, float seg) {
            this.parts = parts;
            this.rot = rot;
            this.w = w;
            this.seg = seg;
        }
    }

    static final List<Fissure> FISSURES = new ArrayList<>();
    static final List<Shard> SHARDS = new ArrayList<>();
    static final int FISSURE_STEPS = 14, FISSURE_LONG = 20;
    static final double FISSURE_RADIUS = 1.6, FISSURE_WIDE = 2.4;
    /** A spike stands this many ticks (owner, 2026-11-10: they vanished too soon), then sinks over SPIKE_SINK. */
    static final int SPIKE_HOLD = 60, SPIKE_SINK = 8;

    /**
     * The ground splits from your feet along your gaze, 14 blocks (upgraded 20, and half as wide again), a block a
     * tick. Stone spears burst up along it; every creature it passes is struck once and thrown into the air. It
     * climbs small steps and stops at a cliff or a wall.
     */
    static boolean earthshatter(ServerLevel level, ServerPlayer p, double dmg, boolean upgraded) {
        Vec3 look = p.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0, look.z);
        if (flat.lengthSqr() < 1e-3 || !groundBelow(level, p.blockPosition())) {
            p.sendSystemMessage(
                    Component.literal("Stand on solid ground and face where the earth should split")
                            .withStyle(ChatFormatting.GRAY),
                    true);
            return false;
        }
        // The first spear bursts two blocks out: one right under the eyes would fill the screen.
        FISSURES.add(new Fissure(
                p,
                level,
                p.position().add(flat.normalize()),
                flat.normalize(),
                upgraded ? FISSURE_LONG : FISSURE_STEPS,
                dmg,
                upgraded ? FISSURE_WIDE : FISSURE_RADIUS,
                upgraded));
        sound(level, p.position(), SoundEvents.POINTED_DRIPSTONE_LAND, 1.5f, 0.5f);
        sound(level, p.position(), SoundEvents.ANVIL_LAND, 0.6f, 0.4f);
        if (SpellUpgrades.perk(p, Spell.EARTHSHATTER, "Boulder Toss")) {
            Vec3 end = Perks.ground(
                    level,
                    p.position()
                            .add(flat.normalize().scale(upgraded ? FISSURE_LONG : FISSURE_STEPS))
                            .add(0, 2, 0));
            FireSpells.thrownRock(level, p.getEyePosition(), end, 24, () -> {
                if (p.isAlive() && p.level() == level)
                    Perks.burst(
                            p,
                            end.add(0, .5, 0),
                            3,
                            dmg,
                            new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState()));
            });
        }
        return true;
    }

    static void tickFissures() {
        for (Iterator<Fissure> it = FISSURES.iterator(); it.hasNext(); ) {
            Fissure f = it.next();
            ServerLevel level = f.level;
            if (f.owner.isRemoved() || f.owner.level() != level || f.steps-- <= 0) {
                it.remove();
                continue;
            }
            Vec3 ahead = f.pos.add(f.dir);
            BlockPos spot = standing(level, ahead.add(0, 0.5, 0));
            if (spot == null) {
                it.remove();
                continue;
            }
            f.pos = new Vec3(ahead.x, spot.getY(), ahead.z);
            BlockState ground = level.getBlockState(spot.below());
            if (!ground.isCollisionShapeFullBlock(level, spot.below())) ground = Blocks.STONE.defaultBlockState();
            spear(level, f.pos, 1.0f, true);
            StoryGlow.projectile(level, f.pos.add(0, 1.2, 0), f.steps);
            if (f.wide) {
                Vec3 side = new Vec3(-f.dir.z, 0, f.dir.x).scale(f.steps % 2 == 0 ? 0.9 : -0.9);
                spear(level, f.pos.add(side), 0.75f, false);
            }
            BlockParticleOption debris = new BlockParticleOption(ParticleTypes.BLOCK, ground);
            level.sendParticles(debris, f.pos.x, f.pos.y + 0.2, f.pos.z, 24, 0.4, 0.1, 0.4, 0.25);
            level.sendParticles(ParticleTypes.CRIT, f.pos.x, f.pos.y + 0.3, f.pos.z, 4, 0.3, 0.1, 0.3, 0.1);
            if (f.steps % 2 == 0)
                sound(
                        level,
                        f.pos,
                        SoundEvents.DRIPSTONE_BLOCK_BREAK,
                        1.2f,
                        0.6f + level.getRandom().nextFloat() * 0.3f);
            if (f.steps % 3 == 0) sound(level, f.pos, SoundEvents.POINTED_DRIPSTONE_LAND, 1.0f, 0.7f);
            for (LivingEntity e : level.getEntitiesOfClass(
                    LivingEntity.class,
                    new AABB(f.pos, f.pos).inflate(f.radius, 2.5, f.radius),
                    e -> Spells.canHitArea(f.owner, e))) {
                if (f.struck.contains(e.getUUID())) continue;
                double dx = e.getX() - f.pos.x, dz = e.getZ() - f.pos.z;
                if (dx * dx + dz * dz > f.radius * f.radius) continue;
                f.struck.add(e.getUUID());
                Spells.hit(f.owner, e, f.dmg, Spell.EARTHSHATTER, f.cast);
                e.setDeltaMovement(e.getDeltaMovement().multiply(0.3, 0, 0.3).add(0, 0.8 * (1 - knockResist(e)), 0));
            }
        }
    }

    private static final SpeleothemThickness[] TALL = {
        SpeleothemThickness.BASE, SpeleothemThickness.FRUSTUM, SpeleothemThickness.TIP
    };
    private static final SpeleothemThickness[] SHORT = {SpeleothemThickness.FRUSTUM, SpeleothemThickness.TIP};

    /**
     * One stone spike bursting up from below at a random lean: pointed dripstone stacked base, frustum, tip (a short
     * one skips the base), so it reads as a spike at a glance (owner, 2026-11-10: blocks of the ground looked like
     * stacked grass blocks).
     */
    static void spear(ServerLevel level, Vec3 at, float size, boolean tall) {
        var r = level.getRandom();
        Quaternionf rot = new Quaternionf().rotateY(r.nextFloat() * 6.28f).rotateX((r.nextFloat() - 0.5f) * 0.5f);
        float w = (1.3f + r.nextFloat() * 0.3f) * size, seg = (0.75f + r.nextFloat() * 0.2f) * size;
        List<Display.BlockDisplay> parts = new ArrayList<>();
        for (var thickness : tall ? TALL : SHORT) {
            Display.BlockDisplay d = EntityTypes.BLOCK_DISPLAY.create(level, EntitySpawnReason.COMMAND);
            if (d == null) continue;
            d.setBlockState(Blocks.POINTED_DRIPSTONE
                    .defaultBlockState()
                    .setValue(BlockStateProperties.VERTICAL_DIRECTION, Direction.UP)
                    .setValue(BlockStateProperties.SPELEOTHEM_THICKNESS, thickness));
            d.setViewRange(3f);
            parts.add(d);
        }
        if (parts.isEmpty()) return;
        Shard s = new Shard(parts, rot, w, seg);
        shardPose(s, -parts.size() * seg - 0.1f, 0);
        for (Display.BlockDisplay d : parts) track(level, d, at);
        SHARDS.add(s);
    }

    /** Places a spike with its base {@code rise} blocks above the ground point (negative = still buried). */
    private static void shardPose(Shard s, float rise, int interpolate) {
        for (int i = 0; i < s.parts.size(); i++) {
            Display.BlockDisplay d = s.parts.get(i);
            Vector3f offset =
                    s.rot.transform(new Vector3f(-s.w / 2, i * s.seg, -s.w / 2)).add(0, rise, 0);
            d.setTransformation(new Transformation(offset, s.rot, new Vector3f(s.w, s.seg, s.w), new Quaternionf()));
            d.setTransformationInterpolationDelay(0);
            d.setTransformationInterpolationDuration(interpolate);
        }
    }

    static void tickShards() {
        for (Iterator<Shard> it = SHARDS.iterator(); it.hasNext(); ) {
            Shard s = it.next();
            s.age++;
            if (s.parts.stream()
                    .anyMatch(Entity::isRemoved)) { // its chunk unloaded: saved copies are cleaned up when it loads
                for (Display.BlockDisplay d : s.parts) drop(d);
                it.remove();
                continue;
            }
            if (s.age == 1) shardPose(s, -0.2f, 3);
            else if (s.age == SPIKE_HOLD) shardPose(s, -s.parts.size() * s.seg - 0.1f, SPIKE_SINK);
            else if (s.age >= SPIKE_HOLD + SPIKE_SINK) {
                for (Display.BlockDisplay d : s.parts) drop(d);
                it.remove();
            }
        }
    }

    // ---------------------------------------------------------------- Stone Wall

    static final int WALL_TICKS = 200, WALL_WIDTH = 8, WALL_HEIGHT = 3;
    // 8 wide: owner, 2026-11-22
    static final double WALL_REACH = 12;

    static final class Wall {
        final CastContext.Cast cast = CastContext.elemental();
        final ServerPlayer owner;
        final ServerLevel level;
        final List<BlockPos> cells;
        int ticks;

        Wall(ServerPlayer owner, List<BlockPos> cells, int ticks) {
            this.owner = owner;
            this.level = owner.level();
            this.cells = cells;
            this.ticks = ticks;
        }
    }

    static final List<Wall> WALLS = new ArrayList<>();

    /** A wall of stone 8 wide and 3 high rises across your gaze where you look, and crumbles after 10 seconds. */
    static boolean stoneWall(ServerLevel level, ServerPlayer p) {
        int ticks = SpellUpgrades.scaleInt(Spell.STONE_WALL, DURATION, WALL_TICKS);
        if (SpellUpgrades.perk(p, Spell.STONE_WALL, "Wall Ward"))
            p.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 100, 0, false, false, true));
        var columns = new ArrayList<BlockPos>();
        if (SpellUpgrades.perk(p, Spell.STONE_WALL, "Ring Fort")) {
            BlockPos c = p.blockPosition();
            for (int dx = -3; dx <= 3; dx++)
                for (int dz = -3; dz <= 3; dz++) {
                    double d = Math.sqrt(dx * dx + dz * dz);
                    if (d >= 2.5 && d < 3.5) columns.add(c.offset(dx, 0, dz));
                }
        } else {
            double reach = SpellUpgrades.scale(Spell.STONE_WALL, REACH, WALL_REACH);
            Vec3 eye = p.getEyePosition();
            var hr = level.clip(new ClipContext(
                    eye,
                    eye.add(p.getLookAngle().scale(reach)),
                    ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE,
                    p));
            Vec3 at = hr.getType() == HitResult.Type.MISS
                    ? p.position()
                            .add(p.getLookAngle().multiply(1, 0, 1).normalize().scale(4))
                    : hr.getLocation().add(p.getLookAngle().scale(-.3));
            Direction facing = p.getDirection();
            Direction along = facing.getClockWise();
            int width = (int) Math.round(WALL_WIDTH * (1 + SpellUpgrades.sum(Spell.STONE_WALL, AREA)));
            BlockPos mid = BlockPos.containing(at);
            for (int i = -(width / 2); i < width - width / 2; i++) columns.add(mid.relative(along, i));
        }
        var cells = new ArrayList<BlockPos>();
        for (var col : columns) {
            BlockPos floor = floorOf(level, col);
            if (floor == null) continue;
            for (int y = 0; y < WALL_HEIGHT; y++) cells.add(floor.above(y));
        }
        if (cells.isEmpty()) return false;
        boolean rising = SpellUpgrades.perk(p, Spell.STONE_WALL, "Rising Wall");
        var cast = CastContext.elemental();
        var placed = new ArrayList<BlockPos>();
        for (int y = 0; y < WALL_HEIGHT; y++) {
            int row = y;
            Runnable raise = () -> {
                for (var cell : cells) {
                    if (cell.getY() - floorY(cells, cell) != row) continue;
                    shove(level, p, cell, rising, cast);
                    if (conjure(level, cell, ConjuredBlock.STONE, ticks - row * 2)) {
                        placed.add(cell);
                        level.sendParticles(
                                new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState()),
                                cell.getX() + .5,
                                cell.getY() + .5,
                                cell.getZ() + .5,
                                6,
                                .3,
                                .3,
                                .3,
                                .05);
                    }
                }
                sound(
                        level,
                        Vec3.atCenterOf(cells.get(cells.size() / 2)),
                        SoundEvents.STONE_PLACE,
                        1.3f,
                        .6f + row * .15f);
            };
            if (y == 0 || LightSpells.instant) raise.run();
            else Scheduler.later(y * 2, raise);
        }
        if (placed.isEmpty()) return false;
        WALLS.add(new Wall(p, placed, ticks));
        sound(level, Vec3.atCenterOf(placed.getFirst()), SoundEvents.RAVAGER_STEP, 1.2f, .5f);
        return true;
    }

    private static int floorY(List<BlockPos> cells, BlockPos cell) {
        int min = cell.getY();
        for (var c : cells) if (c.getX() == cell.getX() && c.getZ() == cell.getZ()) min = Math.min(min, c.getY());
        return min;
    }

    /** The first open block on solid ground in this column, searched from 3 above to 4 below; null if none. */
    static BlockPos floorOf(ServerLevel level, BlockPos col) {
        for (int dy = 3; dy >= -4; dy--) {
            BlockPos at = col.above(dy);
            var below = level.getBlockState(at.below());
            var here = level.getBlockState(at);
            if (!below.isAir()
                    && below.isFaceSturdy(level, at.below(), Direction.UP)
                    && (here.isAir() || here.canBeReplaced())) return at;
        }
        return null;
    }

    /** A creature standing where the wall rises is pushed out of it; with Rising Wall, thrown up and back and struck. */
    private static void shove(ServerLevel level, ServerPlayer p, BlockPos cell, boolean rising, CastContext.Cast cast) {
        for (var e : level.getEntitiesOfClass(LivingEntity.class, new AABB(cell))) {
            if (e == p) continue;
            Vec3 away = e.position().subtract(p.position()).multiply(1, 0, 1);
            away = away.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : away.normalize();
            e.setDeltaMovement(away.scale(rising ? 1.1 : .5).add(0, rising ? .7 : .3, 0));
            e.needsSync = true;
            if (rising && Spells.canHitArea(p, e))
                Spells.hit(p, e, Perks.flat(p, 4, Spell.STONE_WALL, cast), Spell.STONE_WALL, cast);
        }
    }

    static void tickWalls() {
        for (Iterator<Wall> it = WALLS.iterator(); it.hasNext(); ) {
            var w = it.next();
            if (--w.ticks < 0 || w.owner.isRemoved()) {
                it.remove();
                continue;
            }
            if (w.ticks % 10 != 0 || !SpellUpgrades.perk(w.owner, Spell.STONE_WALL, "Thorn Wall")) continue;
            var struck = new HashSet<LivingEntity>();
            for (var cell : w.cells) {
                if (!(w.level.getBlockState(cell).getBlock() instanceof ConjuredBlock)) continue;
                for (var e : w.level.getEntitiesOfClass(
                        LivingEntity.class, new AABB(cell).inflate(.3), e -> monster(w.owner, e)))
                    if (struck.add(e))
                        Spells.hit(
                                w.owner, e, Perks.flat(w.owner, 1, Spell.STONE_WALL, w.cast), Spell.STONE_WALL, w.cast);
            }
        }
    }

    // ---------------------------------------------------------------- Crystal Shell

    static final double SHELL_SHATTER = 8;
    static final int SHELL_TICKS = 100;
    // 10 s (owner, 2026-11-22)
    static final net.minecraft.resources.Identifier STILL = ModItems.id("crystal_shell_still");

    static final class Shell {
        final CastContext.Cast cast = CastContext.elemental();
        final double staffMultiplier;
        int ticks;
        final List<Display.BlockDisplay> walls = new ArrayList<>();

        Shell(int ticks, double staffMultiplier) {
            this.ticks = ticks;
            this.staffMultiplier = staffMultiplier;
        }
    }

    static final Map<ServerPlayer, Shell> SHELLS = new IdentityHashMap<>();

    /** Seals you in crystal: nothing can hurt you and you mend fast, then it shatters and throws monsters back. */
    static boolean crystalShell(ServerLevel level, ServerPlayer p) {
        var old = SHELLS.remove(p);
        if (old != null) old.walls.forEach(SpellKit::drop);
        var shell = new Shell(
                SpellUpgrades.scaleInt(Spell.CRYSTAL_SHELL, DURATION, SHELL_TICKS),
                Spells.staffDamageMultiplier(p, Spell.CRYSTAL_SHELL));
        SHELLS.put(p, shell);
        p.setAttached(ModData.ICE_CRYSTAL, true);
        cleanseShelled(p);
        for (var attr : List.of(Attributes.MOVEMENT_SPEED, Attributes.JUMP_STRENGTH)) {
            var inst = p.getAttribute(attr);
            if (inst != null)
                inst.addOrUpdateTransientModifier(
                        new AttributeModifier(STILL, -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        push(p, new Vec3(0, Math.min(0, p.getDeltaMovement().y), 0));
        // Four walls and a roof, each a thin slab, so their inner faces show from inside too.
        float w = .7f, h = 2.2f, t = .06f;
        float[][] slabs = {
            {-w, 0, -w, 2 * w, h, t},
            {-w, 0, w - t, 2 * w, h, t},
            {-w, 0, -w, t, h, 2 * w},
            {w - t, 0, -w, t, h, 2 * w},
            {-w, h - t, -w, 2 * w, t, 2 * w}
        };
        for (float[] s : slabs) {
            var wall = EntityTypes.BLOCK_DISPLAY.create(level, EntitySpawnReason.MOB_SUMMONED);
            if (wall == null) continue;
            wall.setBlockState(Blocks.STAINED_GLASS
                    .pick(net.minecraft.world.item.DyeColor.LIGHT_BLUE)
                    .defaultBlockState());
            wall.setTransformation(new Transformation(
                    new Vector3f(s[0], s[1], s[2]),
                    new Quaternionf(),
                    new Vector3f(s[3], s[4], s[5]),
                    new Quaternionf()));
            shell.walls.add(SpellKit.track(level, wall, p.position()));
        }
        forOthers(
                p,
                new BlockParticleOption(ParticleTypes.BLOCK, Blocks.AMETHYST_BLOCK.defaultBlockState()),
                p.position().add(0, 1, 0),
                20,
                .5,
                .1);
        atFeet(p, new DustParticleOptions(0xBFE6FF, 1f), ParticleTypes.END_ROD, 10);
        sound(level, p.position(), SoundEvents.AMETHYST_BLOCK_PLACE, 1.2f, .8f);
        sound(level, p.position(), SoundEvents.GLASS_PLACE, 1f, 1.2f);
        return true;
    }

    /** Harmful effects and fire leave the shelled player (owner, 2026-11-22: what Purifying Shell did, now always). */
    private static void cleanseShelled(ServerPlayer p) {
        for (var effect : new ArrayList<>(p.getActiveEffects()))
            if (effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL)
                p.removeEffect(effect.getEffect());
        p.clearFire();
    }

    static boolean shelled(ServerPlayer p) {
        return SHELLS.containsKey(p);
    }

    /** Nothing hurts a shelled player but what passes every guard (the void, /kill). */
    static boolean allowDamage(LivingEntity hurt, DamageSource source, float amount) {
        if (!(hurt instanceof ServerPlayer p) || !SHELLS.containsKey(p)) return true;
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return true;
        sound(p.level(), p.position(), SoundEvents.AMETHYST_BLOCK_HIT, 1f, 1.4f);
        p.level().sendParticles(ParticleTypes.ELECTRIC_SPARK, p.getX(), p.getY() + 1, p.getZ(), 6, .5, .6, .5, .1);
        return false;
    }

    private static void free(ServerPlayer p) {
        p.removeAttached(ModData.ICE_CRYSTAL);
        for (var attr : List.of(Attributes.MOVEMENT_SPEED, Attributes.JUMP_STRENGTH)) {
            var inst = p.getAttribute(attr);
            if (inst != null) inst.removeModifier(STILL);
        }
    }

    static void tickShells() {
        for (var it = SHELLS.entrySet().iterator(); it.hasNext(); ) {
            var entry = it.next();
            var p = entry.getKey();
            var s = entry.getValue();
            var level = p.level();
            if (p.isRemoved() || !p.isAlive() || s.walls.stream().anyMatch(w -> w.level() != level)) {
                s.walls.forEach(SpellKit::drop);
                free(p);
                it.remove();
                continue;
            }
            for (var w : s.walls) w.setPos(p.getX(), p.getY(), p.getZ());
            if (--s.ticks >= 0) {
                p.heal(.1f); // two health a second
                if (SpellUpgrades.perk(p, Spell.CRYSTAL_SHELL, "Mana Crystal")) Perks.mana(p, .25);
                if (SpellUpgrades.perk(p, Spell.CRYSTAL_SHELL, "Healing Crystal")) p.heal(.1f);
                if (s.ticks % 10 == 0 && SpellUpgrades.perk(p, Spell.CRYSTAL_SHELL, "Hidden Shell"))
                    for (var m : level.getEntitiesOfClass(
                            Mob.class, p.getBoundingBox().inflate(32))) if (m.getTarget() == p) m.setTarget(null);
                if (s.ticks % 5 == 0)
                    level.sendParticles(ParticleTypes.END_ROD, p.getX(), p.getY() + .1, p.getZ(), 1, .5, 0, .5, .01);
                continue;
            }
            s.walls.forEach(SpellKit::drop);
            free(p);
            it.remove();
            shatter(p, s);
        }
    }

    private static void shatter(ServerPlayer p, Shell shell) {
        var level = p.level();
        double radius = SpellUpgrades.scale(Spell.CRYSTAL_SHELL, AREA, SHELL_SHATTER);
        boolean shards = SpellUpgrades.perk(p, Spell.CRYSTAL_SHELL, "Shard Burst");
        boolean blind = SpellUpgrades.perk(p, Spell.CRYSTAL_SHELL, "Blinding Shatter");
        cleanseShelled(p);
        for (var e : Perks.nearestMonsters(p, null, p.position(), radius, Integer.MAX_VALUE)) {
            if (shards) Spells.hit(p, e, Perks.flat(p, 8) * shell.staffMultiplier, Spell.CRYSTAL_SHELL, shell.cast);
            throwFrom(e, p.position(), 2.2, .55);
            Freeze.freeze(level, p, e, 60, true);
            if (blind) daze(e, p, DAZE_TICKS);
        }
        level.sendParticles(
                new BlockParticleOption(
                        ParticleTypes.BLOCK,
                        Blocks.STAINED_GLASS
                                .pick(net.minecraft.world.item.DyeColor.LIGHT_BLUE)
                                .defaultBlockState()),
                p.getX(),
                p.getY() + 1,
                p.getZ(),
                60,
                .6,
                .9,
                .6,
                .2);
        sound(level, p.position(), SoundEvents.GLASS_BREAK, 1.2f, .9f);
        sound(level, p.position(), SoundEvents.AMETHYST_CLUSTER_BREAK, 1f, 1.2f);
    }

    // ---------------------------------------------------------------- Boulder

    /**
     * Owner, 2026-11-23: "40% as big and heavy ... the arc more pronounced", read as 40% bigger and heavier: a larger
     * stone thrown slower and falling harder, so it lands nearer in a steeper arc.
     */
    static final double QUAKE = 1.5, BOULDER_RADIUS = 3.5, BOULDER_SPEED = .8, BOULDER_UP = .18, BOULDER_GRAVITY = .09;

    /** Owner, 2026-11-23 (later): 30% smaller (was 1.26), "but still as heavy": the same throw and fall. */
    static final float BOULDER_SIZE = .75f;
    // owner, 2026-11-23 (was .88)

    static final class Boulder {
        final CastContext.Cast cast = CastContext.elemental();
        final ServerPlayer owner;
        final ServerLevel level;
        final Display.ItemDisplay stone;
        /** Quake: the landing slows every monster round it. */
        boolean quake;

        final double dmg, radius;
        final boolean rolls, gathers, shatters;
        double flown;
        Vec3 pos, vel;
        int life = 80, bounces, age;
        float spin;

        Boulder(
                ServerPlayer owner,
                Display.ItemDisplay stone,
                Vec3 pos,
                Vec3 vel,
                double dmg,
                double radius,
                boolean rolls,
                boolean gathers,
                boolean shatters) {
            this.owner = owner;
            this.level = owner.level();
            this.stone = stone;
            this.pos = pos;
            this.vel = vel;
            this.dmg = dmg;
            this.radius = radius;
            this.rolls = rolls;
            this.gathers = gathers;
            this.shatters = shatters;
        }
    }

    static final List<Boulder> BOULDERS = new ArrayList<>();

    /** A boulder thrown along your aim that falls in an arc and smashes what is round where it lands. */
    static boolean boulder(ServerLevel level, ServerPlayer p, double dmg) {
        Vec3 look = p.getLookAngle();
        Vec3 from = p.getEyePosition().add(look.scale(1.6)).add(0, -.3, 0);
        // A craggy rock of its own (2026-12-12, visuals first: it was a cobblestone cube), unseen until 3 blocks out.
        var d = SpellKit.effectItem(level, from, Items.COBBLESTONE, "boulder_rock");
        if (d == null) return false;
        SpellKit.poseItem(d, new Quaternionf(), 0, 0, 0);
        var made = new Boulder(
                p,
                d,
                from,
                look.scale(BOULDER_SPEED * (perk(p, Spell.BOULDER, "Long Throw") ? 1.5 : 1))
                        .add(0, BOULDER_UP, 0),
                dmg,
                SpellUpgrades.scale(Spell.BOULDER, AREA, BOULDER_RADIUS),
                perk(p, Spell.BOULDER, "Rolling Boulder"),
                perk(p, Spell.BOULDER, "Gathering Speed"),
                perk(p, Spell.BOULDER, "Shatterstone"));
        made.quake = perk(p, Spell.BOULDER, "Quake");
        BOULDERS.add(made);
        sound(level, p.position(), SoundEvents.STONE_BREAK, 1.2f, .6f);
        sound(level, p.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 1f, .6f);
        return true;
    }

    // ---------------------------------------------------------------- Petal Tempest

    /**
     * A cyclone of forty blade petals (2026-12-12): each petal (`petal_blade`) circles the heart at its own height,
     * radius and speed, climbing as it goes and dropping back to the ground when it reaches the top, tilted into the
     * wind; a swirl of pink sweeps the ground beneath. At the end every petal flies straight out and the burst strikes.
     */
    static final List<PetalStorm> PETAL_STORMS = new ArrayList<>();

    static final int PETAL_TICKS = 60, PETAL_COUNT = 40;

    static final class PetalStorm {
        final ServerPlayer owner;
        final ServerLevel level;
        final CastContext.Cast cast = CastContext.current();
        final Vec3 heart;
        final double dmg, radius, small;
        final int life;
        final List<Display.ItemDisplay> petals = new ArrayList<>();
        final double[] phase = new double[PETAL_COUNT], lift = new double[PETAL_COUNT], ring = new double[PETAL_COUNT];
        Display.ItemDisplay swirl;
        int age;

        PetalStorm(ServerPlayer owner, Vec3 heart, double dmg, double scale, int life) {
            this.owner = owner;
            this.level = owner.level();
            this.heart = heart;
            this.dmg = dmg;
            this.life = life;
            radius = SpellUpgrades.scale(Spell.PETAL_TEMPEST, AREA, 4) * scale;
            small = scale;
            var rng = level.getRandom();
            for (int i = 0; i < PETAL_COUNT; i++) {
                phase[i] = rng.nextDouble() * Math.PI * 2;
                lift[i] = rng.nextDouble() * 4.5;
                ring[i] = .35 + rng.nextDouble() * .75;
                var petal = effectItem(level, heart, Items.PINK_PETALS, "petal_blade");
                if (petal != null) poseItem(petal, new Quaternionf(), 0, 0, 0);
                petals.add(petal);
            }
            swirl = effectItem(level, heart.add(0, .08, 0), Items.PINK_PETALS, "petal_swirl");
        }

        void drop() {
            petals.forEach(SpellKit::drop);
            SpellKit.drop(swirl);
        }
    }

    static boolean petalTempest(ServerLevel level, ServerPlayer p, double dmg) {
        double reach = SpellUpgrades.scale(Spell.PETAL_TEMPEST, REACH, 24);
        LivingEntity t = Spells.lookTarget(p, reach);
        Vec3 heart = t != null ? t.position() : groundAim(p, reach);
        if (heart == null) {
            say(p, "Look at the ground or a creature to raise the tempest");
            return false;
        }
        PETAL_STORMS.add(new PetalStorm(p, heart, dmg, 1, PETAL_TICKS));
        sound(level, heart, SoundEvents.CHERRY_LEAVES_BREAK, 1.6f, .7f);
        sound(level, heart, SoundEvents.ELYTRA_FLYING, .5f, 1.6f);
        return true;
    }

    static void tickTempests() {
        var born = new ArrayList<PetalStorm>();
        for (var it = PETAL_STORMS.iterator(); it.hasNext(); ) {
            var s = it.next();
            if (!s.owner.isAlive() || s.owner.level() != s.level) {
                s.drop();
                it.remove();
                continue;
            }
            s.age++;
            float grow = Math.min(1, s.age / 10f);
            for (int i = 0; i < PETAL_COUNT; i++) {
                var petal = s.petals.get(i);
                if (petal == null) continue;
                double a = s.phase[i] + s.age * (.32 + .1 * s.ring[i]) / s.ring[i];
                double h = (s.lift[i] + s.age * .09) % (4.5 * s.small);
                double r = s.radius * s.ring[i] * grow * (.75 + .25 * h / (4.5 * s.small));
                Vec3 at = s.heart.add(Math.cos(a) * r, .3 + h, Math.sin(a) * r);
                petal.setPos(at.x, at.y, at.z);
                float size = (float) (.9 * s.small) * grow;
                // Tangent to the circle, tipped into the wind.
                poseItem(
                        petal,
                        new Quaternionf().rotationY((float) (-a)).rotateX(.6f).rotateZ(s.age * .4f + i),
                        size,
                        size,
                        size);
            }
            if (s.swirl != null) {
                float d = (float) (s.radius * 2.1) * grow;
                poseItem(
                        s.swirl,
                        new Quaternionf().rotationX((float) (-Math.PI / 2)).rotateZ(s.age * .25f),
                        d,
                        d,
                        .02f);
            }
            if (s.age % 3 == 0)
                s.level.sendParticles(
                        ParticleTypes.CHERRY_LEAVES,
                        s.heart.x,
                        s.heart.y + 1.5,
                        s.heart.z,
                        6,
                        s.radius * .5,
                        1.2,
                        s.radius * .5,
                        .02);
            if (s.age % 10 == 0) cutInside(s);
            if (s.age < s.life) continue;
            s.drop();
            it.remove();
            petalBurst(s);
            if (s.small >= 1 && SpellUpgrades.perk(s.owner, Spell.PETAL_TEMPEST, "Second Bloom"))
                born.add(new PetalStorm(s.owner, s.heart, s.dmg * .5, .6, 30));
        }
        PETAL_STORMS.addAll(born);
    }

    private static void cutInside(PetalStorm s) {
        boolean hold = SpellUpgrades.perk(s.owner, Spell.PETAL_TEMPEST, "Thorned Petals");
        boolean pull = SpellUpgrades.perk(s.owner, Spell.PETAL_TEMPEST, "Pull of the Wind");
        boolean sap = SpellUpgrades.perk(s.owner, Spell.PETAL_TEMPEST, "Sap Drinker");
        for (var e : Perks.nearestMonsters(s.owner, null, s.heart, s.radius, 32)) {
            Spells.hit(s.owner, e, s.dmg, Spell.PETAL_TEMPEST, s.cast);
            e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 15, 1, false, true, true));
            if (hold) Perks.root(e, s.owner, 12);
            if (pull) {
                Vec3 in = s.heart.subtract(e.position()).multiply(1, 0, 1);
                if (in.lengthSqr() > .25)
                    e.setDeltaMovement(e.getDeltaMovement().add(in.normalize().scale(.25)));
            }
            if (sap) s.owner.heal(.5f);
        }
    }

    private static void petalBurst(PetalStorm s) {
        double reach = s.radius * 1.25;
        for (var e : Perks.nearestMonsters(s.owner, null, s.heart, reach, 32))
            Spells.hit(s.owner, e, s.dmg * 2, Spell.PETAL_TEMPEST, s.cast);
        var rng = s.level.getRandom();
        for (int i = 0; i < 16; i++) {
            double a = i * Math.PI / 8 + rng.nextDouble() * .3;
            Vec3 from = s.heart.add(0, .8 + rng.nextDouble() * 2.5, 0);
            Vec3 dir = new Vec3(Math.cos(a), .1, Math.sin(a));
            var petal = effectItem(s.level, from, Items.PINK_PETALS, "petal_blade");
            if (petal == null) continue;
            for (int t = 0; t <= 7; t++) {
                int tick = t;
                Scheduler.later(tick, () -> {
                    if (petal.isRemoved()) return;
                    Vec3 at = from.add(dir.scale(reach * (1 - Math.pow(1 - tick / 7.0, 2))));
                    petal.setPos(at.x, at.y, at.z);
                    poseItem(petal, new Quaternionf().rotationY((float) (-a)).rotateZ(tick * .9f), 1.1f, 1.1f, 1.1f);
                });
            }
            dropLater(petal, 8);
        }
        s.level.sendParticles(
                ParticleTypes.CHERRY_LEAVES, s.heart.x, s.heart.y + 1.5, s.heart.z, 60, reach * .4, 1, reach * .4, .1);
        sound(s.level, s.heart, SoundEvents.PLAYER_ATTACK_SWEEP, 1.4f, .7f);
        sound(s.level, s.heart, SoundEvents.CHERRY_LEAVES_BREAK, 1.6f, 1.2f);
    }

    static void tickBoulders() {
        for (Iterator<Boulder> it = BOULDERS.iterator(); it.hasNext(); ) {
            var b = it.next();
            if (b.owner.isRemoved() || b.stone.isRemoved() || --b.life < 0) {
                SpellKit.drop(b.stone);
                it.remove();
                continue;
            }
            Vec3 next = b.pos.add(b.vel);
            BlockHitResult hit = b.level.clip(
                    new ClipContext(b.pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, b.owner));
            LivingEntity struck = null;
            for (var e : b.level.getEntitiesOfClass(
                    LivingEntity.class, new AABB(b.pos, next).inflate(.5), e -> Spells.canHitDirect(b.owner, e)))
                if (e.getBoundingBox()
                        .inflate(BOULDER_SIZE / 2)
                        .clip(b.pos, next)
                        .isPresent()) {
                    struck = e;
                    break;
                }
            if (struck != null || hit.getType() != HitResult.Type.MISS) {
                Vec3 at = struck != null ? struck.position() : hit.getLocation();
                // Gathering Speed: up to twice as hard, after twenty blocks in the air.
                smash(b, at, b.dmg * (b.gathers ? 1 + Math.min(1, b.flown / 20) : 1), b.radius);
                if (b.quake)
                    for (var e : Perks.nearestMonsters(b.owner, null, at, b.radius + QUAKE, 32))
                        e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 1, false, true, true));
                if (b.rolls && b.bounces == 0 && struck == null) {
                    // Rolling Boulder: on it goes along the ground, to smash once more.
                    b.bounces++;
                    Vec3 flat = new Vec3(b.vel.x, 0, b.vel.z);
                    b.vel = (flat.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : flat.normalize())
                            .scale(.5)
                            .add(0, .35, 0);
                    b.pos = at.add(0, .6, 0);
                    b.life = 30;
                    continue;
                }
                SpellKit.drop(b.stone);
                it.remove();
                continue;
            }
            b.pos = next;
            b.flown += b.vel.length();
            b.vel = b.vel.add(0, -BOULDER_GRAVITY, 0).scale(.99);
            b.spin += .35f;
            float rock = b.pos.distanceTo(b.owner.getEyePosition()) < 3 ? 0 : BOULDER_SIZE * 2.2f;
            SpellKit.poseItem(b.stone, new Quaternionf().rotateXYZ(b.spin, b.spin * .6f, 0), rock, rock, rock);
            b.stone.setPos(b.pos.x, b.pos.y, b.pos.z);
            StoryGlow.projectile(b.level, b.pos, ++b.age);
            if (b.life % 2 == 0)
                b.level.sendParticles(
                        new BlockParticleOption(ParticleTypes.BLOCK, Blocks.COBBLESTONE.defaultBlockState()),
                        b.pos.x,
                        b.pos.y,
                        b.pos.z,
                        1,
                        .1,
                        .1,
                        .1,
                        0);
        }
    }

    /**
     * Where the boulder lands it breaks: four chunks of it bounce away. No slabs of ground heave up (owner,
     * 2026-12-13: nine slabs were too big a show for its damage; a spell's visuals grow with its damage).
     */
    private static void breakRock(ServerLevel level, Vec3 at) {
        var rng = level.getRandom();
        Vec3 ground = new Vec3(at.x, Math.floor(at.y + .01), at.z);
        for (int i = 0; i < 4; i++) {
            Vec3 dir = new Vec3(rng.nextDouble() - .5, .9 + rng.nextDouble() * .6, rng.nextDouble() - .5).normalize();
            var chunk = SpellKit.effectItem(level, ground.add(0, .6, 0), Items.COBBLESTONE, "boulder_rock");
            if (chunk == null) continue;
            for (int t = 0; t <= 12; t++) {
                int tick = t;
                Scheduler.later(tick, () -> {
                    if (chunk.isRemoved()) return;
                    Vec3 p = ground.add(0, .6, 0).add(dir.scale(tick * .35)).add(0, -tick * tick * .035, 0);
                    chunk.setPos(p.x, Math.max(ground.y + .2, p.y), p.z);
                    SpellKit.poseItem(
                            chunk, new Quaternionf().rotationXYZ(tick * .5f, tick * .3f, 0), .55f, .55f, .55f);
                });
            }
            SpellKit.dropLater(chunk, 13);
        }
    }

    private static void smash(Boulder b, Vec3 at, double dmg, double radius) {
        breakRock(b.level, at);
        StoryGlow.near(b.level, at.add(0, .5, 0), 13, 6);
        b.level.sendParticles(
                new BlockParticleOption(ParticleTypes.BLOCK, Blocks.COBBLESTONE.defaultBlockState()),
                at.x,
                at.y + .3,
                at.z,
                50,
                radius / 2,
                .3,
                radius / 2,
                .2);
        b.level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + .4, at.z, 1, 0, 0, 0, 0);
        sound(b.level, at, SoundEvents.STONE_BREAK, 1.6f, .5f);
        sound(b.level, at, SoundEvents.GENERIC_EXPLODE.value(), .6f, 1.4f);
        for (var e : Perks.nearestMonsters(b.owner, null, at, radius, 32)) {
            Spells.hit(b.owner, e, dmg, Spell.BOULDER, b.cast);
            if (!(e instanceof Mob m && Cage.mighty(m))) {
                Vec3 away = e.position().subtract(at).multiply(1, 0, 1);
                away = away.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : away.normalize();
                double keep = 1 - SpellKit.knockResist(e);
                e.setDeltaMovement(away.scale(.9 * keep).add(0, .35 * keep, 0));
                e.needsSync = true;
            }
        }
        if (b.shatters)
            for (var e : Perks.nearestMonsters(b.owner, null, at, 5, 3)) {
                SpellKit.line(
                        b.level,
                        at.add(0, .5, 0),
                        chest(e),
                        new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState()),
                        .5);
                Spells.hit(b.owner, e, dmg / 2, Spell.BOULDER, b.cast);
            }
    }
}
