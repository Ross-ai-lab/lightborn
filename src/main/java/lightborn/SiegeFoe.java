package lightborn;

import java.util.EnumSet;
import java.util.function.Supplier;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** One monster of a {@link Siege}: it follows its lane to the crystal and strikes what stands in its way. */
final class SiegeFoe {
    enum Kind {
        ZOMBIE("Zombie", "Zombies", () -> EntityTypes.ZOMBIE, 1, 1.05, 5, 3, .035, "It walks to the crystal."),
        RUNNER("Runner", "Runners", () -> EntityTypes.HUSK, 1, .95, 4, 2, .025, "Small and very fast."),
        ARCHER("Archer", "Archers", () -> EntityTypes.SKELETON, 1, 1, 4, 4, .05, "It shoots at towers from afar."),
        BOMBER("Bomber", "Bombers", () -> EntityTypes.CREEPER, 1, 1.05, 45, 4, .05, "It blows up next to a tower."),
        DARK(
                "Darkness Zombie",
                "Darkness Zombies",
                () -> ModEntities.DARKNESS_ZOMBIE,
                1,
                1.1,
                7,
                4,
                .05,
                "Stronger than a Zombie."),
        VAMPIRE(
                "Vampire Zombie",
                "Vampire Zombies",
                () -> ModEntities.VAMPIRE_ZOMBIE,
                1,
                1.2,
                7,
                4,
                .05,
                "Fast, and it bites hard."),
        EMBER(
                "Ember Archer",
                "Ember Archers",
                () -> ModEntities.EMBER_SKELETON,
                1,
                1,
                6,
                5,
                .07,
                "Its burning arrows fly far."),
        OGRE("Minotaur", "Minotaurs", () -> ModEntities.MINOTAUR, 1, 1, 24, 18, 1, "Huge. It smashes walls."),
        PHANTOM(
                "Phantom",
                "Phantoms",
                () -> EntityTypes.PHANTOM,
                .8,
                1,
                5,
                4,
                .05,
                "It flies over your walls. Put shooting towers up high, or use a SAM Unit."),
        KNIGHT(
                "Black Knight",
                "Black Knights",
                () -> EntityTypes.WITHER_SKELETON,
                2,
                .9,
                10,
                7,
                .1,
                "Its shield stops shots from the front. Shoot it from the side or from behind."),
        RAM(
                "Battering Ram",
                "Battering Rams",
                () -> EntityTypes.RAVAGER,
                1.3,
                1,
                20,
                16,
                .5,
                "It tears down walls three times as fast. Stop it before it arrives."),
        MAGE(
                "Dark Mage",
                "Dark Mages",
                () -> EntityTypes.EVOKER,
                2.4,
                .85,
                5,
                14,
                .4,
                "It heals the others and raises the dead. Kill it first."),
        SPIDER(
                "Hunter Spider",
                "Hunter Spiders",
                () -> ModEntities.HUNTER_SPIDER,
                1,
                1.2,
                5,
                4,
                .05,
                "It climbs in behind your walls and hunts you."),
        DJINN(
                "Djinn",
                "Djinns",
                () -> EntityTypes.ILLUSIONER,
                1.6,
                1,
                6,
                14,
                .4,
                "It flies from tower to tower and switches them off for a while."),
        GIANT(
                "Giant Minotaur",
                "Giant Minotaurs",
                () -> ModEntities.MINOTAUR,
                3.2,
                .8,
                50,
                50,
                1,
                "Its hammer hits every tower around it."),
        BOSS("Boss", "Bosses", null, 1, 1, 40, 100, 1, "The strongest of the round.");
        final String one, many, tip;
        final Supplier<EntityType<? extends Mob>> body;
        /** Its health, against others of its body in the wild. */
        final double hearty;
        /** Its pace, what a blow takes from the crystal or a tower, and the Light it leaves. */
        final double pace;

        final int smash, light;
        /** How often it leaves a staff or a piece of armour. */
        final double spoils;

        final boolean shoots;

        Kind(
                String one,
                String many,
                Supplier<EntityType<? extends Mob>> body,
                double hearty,
                double pace,
                int smash,
                int light,
                double spoils,
                String tip) {
            this.one = one;
            this.many = many;
            this.body = body;
            this.pace = pace;
            this.smash = smash;
            this.light = light;
            this.spoils = spoils;
            this.hearty = hearty;
            this.tip = tip;
            shoots = one.endsWith("Archer");
        }
    }

    /** How a tower hurts it: oil makes fire far worse. */
    enum Harm {
        PLAIN,
        FIRE,
        POISON,
        SPARK
    }

    /** What a tower can leave on it for a while. */
    enum Ill {
        STUN,
        NUMB,
        BLIND,
        WEAK,
        RAGE,
        OIL,
        SOFT
    }

    final Siege siege;
    final Kind kind;
    final CastleMap.Lane lane;
    final Mob mob;
    /** How far to the left of the lane's middle it walks, so a pack fills the lane. */
    private final double side;

    /** Called up by a Dark Mage: it leaves nothing. */
    boolean raised;

    private int corner = 1;
    private int swing, shot, stuck, high, fuse = -1;
    private Vec3 last;
    private final int[] ills = new int[Ill.values().length];
    /** Poison: how much each bite takes, how many are left, and the tower to thank. */
    private double venom;

    private int bites, sick;
    private double plague;
    private SiegeTower poisoner, carrier;

    private SiegeFoe(Siege siege, Kind kind, CastleMap.Lane lane, Mob mob, double side) {
        this.siege = siege;
        this.kind = kind;
        this.lane = lane;
        this.mob = mob;
        this.side = side;
        last = mob.position();
        flight = flies() ? new SiegeFlight(this) : null;
        mob.removeAllGoals(g -> !(g instanceof FloatGoal));
        mob.targetSelector.removeAllGoals(g -> true);
        mob.getGoalSelector().addGoal(1, new March());
    }

    /** Its wings, for one that flies. */
    private final SiegeFlight flight;

    static SiegeFoe spawn(Siege siege, Kind kind, CastleMap.Lane lane, String boss) {
        if (kind == Kind.SPIDER) {
            var foe = climb(siege);
            if (foe != null) return foe;
        }
        var in = lane.in();
        double side = kind == Kind.BOSS || kind == Kind.OGRE || kind == Kind.GIANT || kind == Kind.RAM
                ? 0
                : siege.level.getRandom().nextDouble() * 5.4 - 2.7;
        Vec3 at = lane.corner(0)
                .add(in.getStepX() * -2.5, 0, in.getStepZ() * -2.5)
                .add(left(in.getUnitVec3(), side));
        return enter(siege, kind, lane, boss, at, in.toYRot(), side);
    }

    /** A Hunter Spider: up through the terrace, somewhere near a player and behind the walls. */
    private static SiegeFoe climb(Siege siege) {
        var r = siege.level.getRandom();
        var hunted = siege.players().stream()
                .filter(p -> p.isAlive() && !p.isCreative() && !p.isSpectator())
                .toList();
        if (hunted.isEmpty()) return null;
        var prey = hunted.get(r.nextInt(hunted.size()));
        for (int i = 0; i < 40; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = 12 + r.nextDouble() * 8;
            int x = (int) Math.floor(prey.getX() + Math.cos(a) * d),
                    z = (int) Math.floor(prey.getZ() + Math.sin(a) * d);
            var at = new net.minecraft.core.BlockPos(x, Castle.TOP, z);
            if (Math.max(Math.abs(x), Math.abs(z)) > 42 || Castle.floor(x, z) != Castle.TOP) continue;
            if (!siege.level
                    .getBlockState(at)
                    .getCollisionShape(siege.level, at)
                    .isEmpty()) continue;
            var foe = arrive(siege, Kind.SPIDER, Vec3.atBottomCenterOf(at));
            if (foe == null) return null;
            var dirt = new net.minecraft.core.particles.BlockParticleOption(
                    ParticleTypes.BLOCK, siege.level.getBlockState(at.below()));
            siege.level.sendParticles(dirt, x + .5, at.getY() + .3, z + .5, 50, .6, .3, .6, .1);
            SpellKit.sound(siege.level, Vec3.atBottomCenterOf(at), SoundEvents.ROOTED_DIRT_BREAK, 1.4f, .6f);
            return foe;
        }
        return null;
    }

    /** One that is simply there, out of a Jester's present: it takes the nearest lane from where it stands. */
    static SiegeFoe arrive(Siege siege, Kind kind, Vec3 at) {
        CastleMap.Lane lane = null;
        for (var l : Castle.lanes())
            if (lane == null || flat(Castle.nearest(l, at), at) < flat(Castle.nearest(lane, at), at)) lane = l;
        var r = siege.level.getRandom();
        var foe = enter(
                siege,
                kind,
                lane,
                null,
                at.add(r.nextDouble() * 2 - 1, .1, r.nextDouble() * 2 - 1),
                r.nextFloat() * 360,
                r.nextDouble() * 4 - 2);
        if (foe == null) return null;
        double least = Double.MAX_VALUE;
        for (int i = 1; i < lane.corners(); i++) {
            double d = SpellKit.distToSegment(at.multiply(1, 0, 1), lane.corner(i - 1), lane.corner(i));
            if (d > least) continue;
            least = d;
            foe.corner = i;
        }
        return foe;
    }

    private static SiegeFoe enter(
            Siege siege, Kind kind, CastleMap.Lane lane, String boss, Vec3 at, float yaw, double side) {
        var level = siege.level;
        Mob mob;
        if (kind == Kind.BOSS) {
            mob = Bosses.spawnNamed(level, net.minecraft.core.BlockPos.containing(at), boss);
            if (mob == null) return null;
        } else {
            mob = VariantCompat.keepKind(kind.body.get().create(level, EntitySpawnReason.EVENT));
            if (mob == null) return null;
            mob.setPos(at);
            mob.setYRot(yaw);
            mob.setYHeadRot(yaw);
            Monsters.setRank(mob, MonsterInfo.NORMAL);
            if (kind == Kind.RUNNER) mob.setBaby(true);
            if (kind.shoots) mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
            dress(kind, mob);
            for (var slot : EquipmentSlot.values()) mob.setDropChance(slot, 0);
        }
        mob.setPersistenceRequired();
        mob.addTag(Hordes.HUNTER_TAG);
        double tough = siege.toughness() * kind.hearty;
        if (tough != 1)
            Monsters.modifier(
                    mob,
                    Attributes.MAX_HEALTH,
                    "siege_round",
                    tough - 1,
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        mob.setHealth(mob.getMaxHealth());
        var foe = new SiegeFoe(siege, kind, lane, mob, side);
        siege.foes.add(foe);
        if (kind != Kind.BOSS && !level.addFreshEntity(mob)) {
            siege.foes.remove(foe);
            return null;
        }
        return foe;
    }

    private static void dress(Kind kind, Mob mob) {
        switch (kind) {
            case PHANTOM -> {
                if (mob instanceof net.minecraft.world.entity.monster.Phantom p) p.setPhantomSize(4);
                mob.setHealth(mob.getMaxHealth());
            }
            case KNIGHT -> {
                mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.NETHERITE_SWORD));
                mob.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
                mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.NETHERITE_HELMET));
                mob.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.NETHERITE_CHESTPLATE));
                mob.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.NETHERITE_LEGGINGS));
                mob.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.NETHERITE_BOOTS));
            }
            case MAGE, DJINN -> mob.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            case GIANT -> {
                var size = mob.getAttribute(Attributes.SCALE);
                if (size != null) size.setBaseValue(size.getBaseValue() * 1.7);
            }
            default -> {}
        }
    }

    // ---------------------------------------------------------------- what towers do to it

    /** Alive, in the castle and an enemy still: worth a shot. */
    boolean target() {
        return !over() && Castle.inside(mob.getX(), mob.getZ());
    }

    boolean big() {
        return kind == Kind.BOSS || heavy();
    }

    /** Too heavy to be thrown about, and hard to stop. */
    private boolean heavy() {
        return kind == Kind.OGRE || kind == Kind.GIANT || kind == Kind.RAM;
    }

    boolean flies() {
        return kind == Kind.PHANTOM || kind == Kind.DJINN;
    }

    /** Whether something at this height with this reach gets to it: a flyer passes over what is short and low. */
    boolean low(double from, double reach) {
        return !flies() || mob.getY() + mob.getBbHeight() * .5 - from <= Math.max(3.2, reach);
    }

    /** What gets past a Black Knight's shield of a blow from there: little from the front, all from the back. */
    double guarded(Vec3 from) {
        if (kind != Kind.KNIGHT || has(Ill.STUN)) return 1;
        Vec3 to = SpellKit.flat(from.subtract(mob.position()));
        if (to.dot(SiegeTower.toward(mob.yBodyRot)) < .35) return 1;
        if (mob.tickCount % 4 == 0)
            SpellKit.sound(siege.level, mob.position(), SoundEvents.SHIELD_BLOCK.value(), .5f, 1.1f);
        return .3;
    }

    /** A blow from a tower; returns what it truly took. */
    double take(double amount, Harm how) {
        if (over()) return 0;
        if (how == Harm.FIRE && has(Ill.OIL)) amount *= 1.7;
        if (has(Ill.SOFT)) amount *= 1.35;
        double before = mob.getHealth();
        Siege.strike(siege.level, mob, amount);
        return Math.max(0, before - Math.max(0, mob.getHealth()));
    }

    boolean has(Ill ill) {
        return ills[ill.ordinal()] > mob.tickCount;
    }

    /** Leaves something on it for so many ticks. Bosses shrug off what would stop them, Minotaurs half of it. */
    void afflict(Ill ill, int ticks) {
        boolean stops = ill == Ill.STUN || ill == Ill.BLIND || ill == Ill.RAGE;
        if (stops && (kind == Kind.BOSS || (heavy() || flies()) && ill == Ill.RAGE)) return;
        if (stops && heavy()) ticks /= 2;
        ills[ill.ordinal()] = Math.max(ills[ill.ordinal()], mob.tickCount + ticks);
        if (stops) mob.getNavigation().stop();
        if (ill == Ill.WEAK)
            mob.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.WEAKNESS, ticks, 0, false, false, false));
    }

    void slow(int ticks, int level) {
        mob.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                net.minecraft.world.effect.MobEffects.SLOWNESS,
                ticks,
                kind == Kind.BOSS ? 0 : Math.clamp(level, 0, 3),
                false,
                false,
                false));
    }

    /** Knocks it back. Bosses never move; a Minotaur does one time in five. */
    void shove(Vec3 from, double out, double up) {
        if (kind == Kind.BOSS || kind == Kind.GIANT || over()) return;
        if (flight != null) {
            flight.push(SpellKit.flat(mob.position().subtract(from)).scale(out * .6));
            return;
        }
        if (heavy() && siege.level.getRandom().nextFloat() > .2f) return;
        Vec3 away = SpellKit.flat(mob.position().subtract(from));
        SpellKit.push(mob, away.scale(out * (heavy() ? .6 : 1)).add(0, up, 0));
    }

    /** Poison: so many bites, half a second apart. A stronger one takes a weaker one's place. */
    void poison(SiegeTower by, double each, int times) {
        venom = Math.max(venom, each);
        bites = Math.min(10, bites + times);
        poisoner = by;
    }

    /** A Mushroom Spore Tower's sickness: it bites, weakens, and jumps to whoever is close. */
    void infect(SiegeTower by, double each, int bitesLeft) {
        plague = each;
        sick = bitesLeft;
        carrier = by;
    }

    private static final net.minecraft.core.particles.DustParticleOptions
            GREEN = new net.minecraft.core.particles.DustParticleOptions(0x86D94A, 1),
            TAR = new net.minecraft.core.particles.DustParticleOptions(0x2A2230, 1.2f),
            RED = new net.minecraft.core.particles.DustParticleOptions(0xFF4438, 1.1f);

    /** Whatever was left on it goes on working. */
    void tick() {
        if (over()) return;
        if (flight != null) flight.tick();
        if (kind == Kind.MAGE) conjure();
        var level = siege.level;
        Vec3 c = SpellKit.chest(mob), top = mob.position().add(0, mob.getBbHeight() + .25, 0);
        if (mob.tickCount % 10 == 0) {
            if (bites > 0) {
                bites--;
                SiegeArms.harm(poisoner, this, venom, Harm.POISON);
                level.sendParticles(GREEN, c.x, c.y, c.z, 4, .25, .35, .25, 0);
                if (bites == 0) venom = 0;
            }
            if (sick > 0) {
                sick--;
                SiegeArms.harm(carrier, this, plague, Harm.POISON);
                afflict(Ill.SOFT, 15);
                level.sendParticles(ParticleTypes.WITCH, c.x, c.y, c.z, 4, .25, .35, .25, 0);
                if (sick % 2 == 0)
                    for (var f : siege.near(mob.position(), 2.8))
                        if (f != this && f.sick == 0 && level.getRandom().nextFloat() < .4f)
                            f.infect(carrier, plague, Math.max(6, sick));
            }
        }
        if (mob.tickCount % 6 != 0) return;
        if (has(Ill.STUN)) level.sendParticles(ParticleTypes.ELECTRIC_SPARK, top.x, top.y, top.z, 3, .3, .05, .3, .02);
        if (has(Ill.RAGE)) level.sendParticles(RED, top.x, top.y, top.z, 4, .25, .15, .25, 0);
        if (has(Ill.BLIND)) level.sendParticles(ParticleTypes.SQUID_INK, top.x, top.y - .4, top.z, 2, .2, .1, .2, 0);
        if (has(Ill.OIL)) level.sendParticles(TAR, c.x, c.y, c.z, 2, .3, .4, .3, 0);
    }

    /** How hard its blow lands on the crystal or a tower now. */
    float blow() {
        return kind.smash * (float) siege.fury() * (has(Ill.WEAK) ? .4f : 1);
    }

    /** {@code by} blocks to the left of a way. */
    private static Vec3 left(Vec3 way, double by) {
        return new Vec3(way.z * by, 0, -way.x * by);
    }

    /** Blocks of lane still between it and the crystal: the least is the most dangerous. */
    double toGo() {
        if (flight != null) return flat(mob.position(), Castle.crystal());
        double sum = flat(goal(corner), mob.position());
        for (int i = corner; i + 1 < lane.corners(); i++) sum += flat(lane.corner(i), lane.corner(i + 1));
        return sum;
    }

    private static double flat(Vec3 a, Vec3 b) {
        return Math.hypot(a.x - b.x, a.z - b.z);
    }

    private Vec3 way(int i) {
        return lane.corner(i).subtract(lane.corner(i - 1)).normalize();
    }

    /** Its own turn of a corner, keeping its place in the lane; at the end, its place round the crystal. */
    private Vec3 goal(int i) {
        if (i < lane.corners() - 1)
            return lane.corner(i).add(left(way(i), side)).add(left(way(i + 1), side));
        Vec3 from = way(i).scale(-1);
        double a = Math.atan2(from.z, from.x) + side * .42;
        return Castle.crystal().add(Math.cos(a) * 3.3, 0, Math.sin(a) * 3.3);
    }

    /** The march down the lane. It holds the body, so nothing vanilla walks it anywhere else. */
    private final class March extends Goal {
        March() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return true;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            march();
        }
    }

    private void march() {
        // Numbed, it strikes half as often.
        if (!has(Ill.NUMB) || mob.tickCount % 2 == 0) {
            if (swing > 0) swing--;
            if (shot > 0) shot--;
        }
        // Frightened, it runs (ChaosSpells moves it) and does nothing else.
        if (ChaosSpells.afraid(mob) || !siege.fighting()) return;
        if (has(Ill.STUN)) {
            mob.getNavigation().stop();
            return;
        }
        if (has(Ill.BLIND)) {
            mob.setTarget(null);
            if (mob.tickCount % 18 == 0) {
                double a = mob.getRandom().nextDouble() * Math.PI * 2;
                mob.getNavigation().moveTo(mob.getX() + Math.cos(a) * 3, 0, mob.getZ() + Math.sin(a) * 3, .6);
            }
            return;
        }
        if (kind == Kind.SPIDER && hunt()) return;
        rescue();
        if (chant > 0) {
            mob.getNavigation().stop();
            return;
        }
        while (corner < lane.corners() - 1 && flat(mob.position(), goal(corner)) < 2.4 + mob.getBbWidth() * .5)
            corner++;
        if (fuse >= 0) {
            burn();
            return;
        }
        if (has(Ill.RAGE) && rampage()) return;
        if (kind.shoots) shoot();
        double reach = 1.5 + mob.getBbWidth() * .5;
        double gap = flat(mob.position(), Castle.crystal());
        if (gap < 3 + reach) {
            strike(Castle.crystal().add(0, 2, 0), () -> siege.hurtCrystal(blow(), mob));
            return;
        }
        var wall = siege.blocker(mob, reach);
        if (wall != null) {
            boolean barrier = wall.kind.shape != SiegeTower.Shape.BODY;
            strike(siege.closest(wall, mob.position()).add(0, 1, 0), () -> {
                if (kind == Kind.GIANT) quake();
                else wall.hurt(blow() * siege.wreck() * (kind == Kind.RAM && barrier ? 3 : 1));
                SiegeArms.struck(wall, this);
            });
            return;
        }
        var prey = kind == Kind.BOMBER ? null : siege.prey(mob, kind == Kind.BOSS ? 26 : 7);
        mob.setTarget(prey);
        boolean close = prey != null && Math.abs(prey.getY() - mob.getY()) < 2.2;
        if (close && mob.distanceTo(prey) < reach + .9) {
            mob.getLookControl().setLookAt(prey, 30, 30);
            if (swing == 0 && mob.level() instanceof net.minecraft.server.level.ServerLevel l) {
                swing = 24;
                mob.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
                mob.doHurtTarget(l, prey);
            }
        }
        if (mob.tickCount % 10 != Math.floorMod(mob.getId(), 10)
                && !mob.getNavigation().isDone()) return;
        // Whoever stands in the lane is worth a few steps aside, never a walk back.
        if (close
                && kind != Kind.BOSS
                && prey.distanceTo(mob) < 6
                && Castle.floor(prey.getBlockX(), prey.getBlockZ()) == 0) {
            mob.getNavigation().moveTo(prey, kind.pace);
            return;
        }
        // A tower beside its way draws it, a wall from further off.
        var lure = kind == Kind.BOSS ? null : siege.lure(mob, goal(corner));
        if (lure != null) {
            Vec3 at = siege.closest(lure, mob.position());
            if (mob.getNavigation().moveTo(at.x, at.y, at.z, kind.pace)) return;
        }
        Vec3 to = goal(corner), d = to.subtract(mob.position()).multiply(1, 0, 1);
        if (d.length() > 11) to = mob.position().add(d.normalize().scale(11)).multiply(1, 0, 1);
        if (!mob.getNavigation().moveTo(to.x, 0, to.z, kind.pace)) {
            // No way through at all (a lane walled right across): straight at it.
            mob.getMoveControl().setWantedPosition(to.x, 0, to.z, kind.pace);
        }
    }

    /** A Giant Minotaur's hammer: everything standing round it feels it. */
    private void quake() {
        Vec3 p = mob.position();
        for (int i = 0; i < 26; i++) {
            double a = i * Math.PI / 13;
            siege.level.sendParticles(
                    ParticleTypes.CAMPFIRE_COSY_SMOKE,
                    p.x + Math.cos(a) * 4,
                    p.y + .2,
                    p.z + Math.sin(a) * 4,
                    1,
                    .2,
                    .05,
                    .2,
                    .01);
        }
        SpellKit.sound(siege.level, p, SoundEvents.MACE_SMASH_GROUND_HEAVY, 2, .6f);
        for (var t : java.util.List.copyOf(siege.towers))
            if (Math.abs(t.foot.y - p.y) < 2.2 && siege.closest(t, p).distanceTo(p) < 5.5)
                t.hurt(blow() * siege.wreck());
        for (var pl : siege.players())
            if (pl.distanceTo(mob) < 5.5 && !pl.isCreative()) SpellKit.push(pl, new Vec3(0, .7, 0));
    }

    /** Ticks of a Dark Mage's present spell still to go, and how many dead it has raised. */
    private int chant, called;

    /** A Dark Mage stops, lifts its arms, heals everyone near it and calls the fallen back. */
    private void conjure() {
        if (!siege.fighting() || has(Ill.STUN) || has(Ill.BLIND)) return;
        if (chant == 0) {
            if (mob.tickCount < 60 || (mob.tickCount + mob.getId()) % 130 != 0) return;
            chant = 36;
            if (mob instanceof net.minecraft.world.entity.monster.illager.SpellcasterIllager s)
                s.setIsCastingSpell(
                        net.minecraft.world.entity.monster.illager.SpellcasterIllager.IllagerSpell.SUMMON_VEX);
            mob.playSound(SoundEvents.EVOKER_PREPARE_SUMMON, 1.6f, .8f);
        }
        Vec3 p = mob.position();
        if (chant % 3 == 0) siege.level.sendParticles(ParticleTypes.WITCH, p.x, p.y + 1.2, p.z, 6, .6, .7, .6, 0);
        if (--chant > 0) return;
        if (mob instanceof net.minecraft.world.entity.monster.illager.SpellcasterIllager s)
            s.setIsCastingSpell(net.minecraft.world.entity.monster.illager.SpellcasterIllager.IllagerSpell.NONE);
        for (var f : siege.near(p, 9)) {
            if (f == this || f.kind == Kind.BOSS || f.mob.getHealth() >= f.mob.getMaxHealth()) continue;
            f.mob.heal(f.mob.getMaxHealth() * .2f);
            Vec3 c = SpellKit.chest(f.mob);
            siege.level.sendParticles(ParticleTypes.HAPPY_VILLAGER, c.x, c.y, c.z, 6, .3, .5, .3, 0);
        }
        if (called >= 9) return;
        for (var at : siege.unearth(p, 12, 3)) {
            var up = arrive(siege, Kind.ZOMBIE, at);
            if (up == null) continue;
            up.raised = true;
            called++;
            siege.level.sendParticles(ParticleTypes.SOUL, at.x, at.y + .6, at.z, 18, .3, .6, .3, .04);
        }
        SpellKit.sound(siege.level, p, SoundEvents.EVOKER_CAST_SPELL, 1.4f, .8f);
    }

    /** A Hunter Spider goes for a player wherever that player stands; false when there is nobody to hunt. */
    private boolean hunt() {
        var prey = siege.prey(mob, 60);
        mob.setTarget(prey);
        if (prey == null) return false;
        if (mob.distanceTo(prey) < 2.2) {
            mob.getLookControl().setLookAt(prey, 30, 30);
            if (swing == 0) {
                swing = 22;
                mob.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
                if (mob.doHurtTarget(siege.level, prey))
                    prey.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                            net.minecraft.world.effect.MobEffects.SLOWNESS, 50, 1));
            }
            return true;
        }
        if (mob.tickCount % 10 == Math.floorMod(mob.getId(), 10)
                || mob.getNavigation().isDone()) {
            if (!mob.getNavigation().moveTo(prey, kind.pace) && mob.tickCount % 60 == 0) return false;
        }
        return true;
    }

    /** Enraged, it goes for its own kind; false when nobody is near. */
    private boolean rampage() {
        SiegeFoe prey = null;
        for (var f : siege.near(mob.position(), 9))
            if (f != this && f.target() && (prey == null || f.mob.distanceToSqr(mob) < prey.mob.distanceToSqr(mob)))
                prey = f;
        if (prey == null) return false;
        if (mob.distanceTo(prey.mob) > 1.6 + (mob.getBbWidth() + prey.mob.getBbWidth()) * .5) {
            if (mob.tickCount % 8 == 0) mob.getNavigation().moveTo(prey.mob, kind.pace * 1.15);
            return true;
        }
        mob.getNavigation().stop();
        mob.getLookControl().setLookAt(prey.mob, 30, 30);
        if (swing > 0) return true;
        swing = 18;
        mob.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
        prey.take(7 * siege.toughness(), Harm.PLAIN);
        return true;
    }

    private void strike(Vec3 at, Runnable blow) {
        mob.getNavigation().stop();
        mob.getLookControl().setLookAt(at.x, at.y, at.z, 30, 30);
        stuck = 0;
        if (kind == Kind.BOMBER) {
            fuse = 28;
            return;
        }
        if (swing > 0) return;
        swing = kind == Kind.GIANT ? 50 : big() ? 34 : 24;
        mob.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
        blow.run();
    }

    /** A bomber's last second. */
    private void burn() {
        mob.getNavigation().stop();
        if (mob instanceof net.minecraft.world.entity.monster.Creeper c) c.setSwellDir(1);
        if (fuse == 28) mob.playSound(SoundEvents.CREEPER_PRIMED, 1, .6f);
        if (--fuse > 0) return;
        var level = siege.level;
        Vec3 p = mob.position();
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, p.x, p.y + 1, p.z, 1, 0, 0, 0, 0);
        SpellKit.sound(level, p, SoundEvents.GENERIC_EXPLODE.value(), 1.6f, 1);
        float harm = blow();
        for (var t : java.util.List.copyOf(siege.towers))
            if (siege.closest(t, p).distanceTo(p) < 4.2) t.hurt(harm);
        if (flat(p, Castle.crystal()) < 6.5) siege.hurtCrystal(harm, mob);
        for (var pl : siege.players())
            if (pl.distanceTo(mob) < 4 && !pl.isCreative())
                pl.hurtServer(level, level.damageSources().mobAttack(mob), 9);
        siege.spent(this);
        mob.discard();
    }

    private void shoot() {
        if (shot > 0) return;
        var level = siege.level;
        Vec3 eye = mob.getEyePosition();
        var prey = siege.prey(mob, 15);
        if (prey != null && SpellKit.clearLine(level, eye, prey.getEyePosition(), mob)) {
            shot = 50;
            mob.setTarget(prey);
            mob.getLookControl().setLookAt(prey, 30, 30);
            if (mob instanceof RangedAttackMob bow) bow.performRangedAttack(prey, 1);
            return;
        }
        SiegeTower mark = null;
        for (var t : siege.towers)
            if (t.kind.solid()
                    && t.kind != SiegeTower.Kind.WARRIOR
                    && t.foot.distanceTo(mob.position()) < 16
                    && (mark == null || t.foot.distanceToSqr(eye) < mark.foot.distanceToSqr(eye))) mark = t;
        if (mark == null) return;
        shot = 60;
        var hit = mark;
        Vec3 to = mark.foot.add(0, mark.kind.shape == SiegeTower.Shape.WALL ? 1 : 1.6, 0), d = to.subtract(eye);
        mob.getLookControl().setLookAt(to.x, to.y, to.z, 30, 30);
        mob.playSound(SoundEvents.SKELETON_SHOOT, 1, 1);
        var arrow = EntityTypes.ARROW.create(level, EntitySpawnReason.TRIGGERED);
        if (arrow != null) {
            arrow.setPos(eye);
            arrow.setOwner(mob);
            arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
            if (kind == Kind.EMBER) arrow.igniteForSeconds(4);
            arrow.shoot(d.x, d.y + d.horizontalDistance() * .12, d.z, 1.7f, 2);
            level.addFreshEntity(arrow);
            Scheduler.later(50, arrow::discard);
        }
        // A Reflection Beam on the way throws the arrow itself back, and nothing arrives.
        if (SiegeArms.mirror(siege, eye, to) != null) return;
        Scheduler.later(Math.max(2, (int) (d.length() / 1.6)), () -> {
            if (!hit.gone) hit.hurt(blow() * siege.wreck());
        });
    }

    /** Puts right what a spell or a crowd did to it: thrown up on the terrace, over the wall, or wedged. */
    private void rescue() {
        high = mob.getY() > 4 && mob.onGround() ? high + 1 : 0;
        boolean fell = siege.map == CastleMap.SKY && mob.getY() < -9;
        if (fell) {
            // Off the edge and into the clouds: it comes back, but not whole.
            take(mob.getMaxHealth() * (big() ? .1 : .4), Harm.PLAIN);
            if (over()) return;
        }
        boolean out = fell
                || !Castle.inside(mob.getX(), mob.getZ()) && corner > 1
                || mob.getY() < (siege.map == CastleMap.SKY ? -12 : -3)
                || mob.getY() > 40;
        if (mob.tickCount % 20 == 0) {
            stuck = flat(last, mob.position()) < .6 ? stuck + 1 : 0;
            last = mob.position();
        }
        if (high < 50 && !out && stuck < 9) return;
        high = stuck = 0;
        Vec3 to = Castle.nearest(lane, mob.position());
        if (Castle.floor((int) Math.floor(to.x), (int) Math.floor(to.z)) != 0)
            to = lane.corner(Math.max(1, corner - 1));
        siege.level.sendParticles(ParticleTypes.POOF, mob.getX(), mob.getY() + 1, mob.getZ(), 12, .3, .6, .3, .02);
        mob.teleportTo(to.x, .1, to.z);
        siege.level.sendParticles(ParticleTypes.POOF, to.x, 1, to.z, 12, .3, .6, .3, .02);
    }

    static boolean living(LivingEntity e) {
        return e != null && e.isAlive() && !e.isRemoved();
    }

    /** Whether it is out of the fight: dead, taken away by a spell, or fighting for the player now. */
    boolean over() {
        return !living(mob) || SummonSpells.isThrall(mob);
    }

    ServerPlayer slayer() {
        return mob.getLastHurtByPlayer() instanceof ServerPlayer p ? p : null;
    }
}
