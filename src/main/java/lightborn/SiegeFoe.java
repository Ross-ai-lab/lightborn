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
        ZOMBIE("Zombie", "Zombies", () -> EntityTypes.ZOMBIE, 1.05, 5, 3, false),
        RUNNER("Runner", "Runners", () -> EntityTypes.HUSK, .95, 4, 2, false),
        ARCHER("Archer", "Archers", () -> EntityTypes.SKELETON, 1, 4, 4, true),
        BOMBER("Bomber", "Bombers", () -> EntityTypes.CREEPER, 1.05, 45, 4, false),
        DARK("Darkness Zombie", "Darkness Zombies", () -> ModEntities.DARKNESS_ZOMBIE, 1.1, 7, 4, false),
        VAMPIRE("Vampire Zombie", "Vampire Zombies", () -> ModEntities.VAMPIRE_ZOMBIE, 1.2, 7, 4, false),
        EMBER("Ember Archer", "Ember Archers", () -> ModEntities.EMBER_SKELETON, 1, 6, 5, true),
        OGRE("Minotaur", "Minotaurs", () -> ModEntities.MINOTAUR, 1, 24, 18, false),
        BOSS("Boss", "Bosses", null, 1, 40, 100, false);
        final String one, many;
        final Supplier<EntityType<? extends Mob>> body;
        /** Its pace, what a blow takes from the crystal or a tower, and the Light it leaves. */
        final double pace;

        final int smash, light;
        final boolean shoots;

        Kind(
                String one,
                String many,
                Supplier<EntityType<? extends Mob>> body,
                double pace,
                int smash,
                int light,
                boolean shoots) {
            this.one = one;
            this.many = many;
            this.body = body;
            this.pace = pace;
            this.smash = smash;
            this.light = light;
            this.shoots = shoots;
        }
    }

    final Siege siege;
    final Kind kind;
    final Castle.Lane lane;
    final Mob mob;
    /** How far to the left of the lane's middle it walks, so a pack fills the lane. */
    private final double side;

    private int corner = 1;
    private int swing, shot, stuck, high, fuse = -1;
    private Vec3 last;

    private SiegeFoe(Siege siege, Kind kind, Castle.Lane lane, Mob mob, double side) {
        this.siege = siege;
        this.kind = kind;
        this.lane = lane;
        this.mob = mob;
        this.side = side;
        last = mob.position();
        mob.removeAllGoals(g -> !(g instanceof FloatGoal));
        mob.targetSelector.removeAllGoals(g -> true);
        mob.getGoalSelector().addGoal(1, new March());
    }

    static SiegeFoe spawn(Siege siege, Kind kind, Castle.Lane lane, String boss) {
        var level = siege.level;
        var in = lane.in();
        double side =
                kind == Kind.BOSS || kind == Kind.OGRE ? 0 : level.getRandom().nextDouble() * 5.4 - 2.7;
        Vec3 at = lane.corner(0)
                .add(in.getStepX() * -2.5, 0, in.getStepZ() * -2.5)
                .add(left(in.getUnitVec3(), side));
        Mob mob;
        if (kind == Kind.BOSS) {
            mob = Bosses.spawnNamed(level, net.minecraft.core.BlockPos.containing(at), boss);
            if (mob == null) return null;
        } else {
            mob = VariantCompat.keepKind(kind.body.get().create(level, EntitySpawnReason.EVENT));
            if (mob == null) return null;
            mob.setPos(at);
            mob.setYRot(in.toYRot());
            mob.setYHeadRot(in.toYRot());
            Monsters.setRank(mob, MonsterInfo.NORMAL);
            if (kind == Kind.RUNNER) mob.setBaby(true);
            if (kind.shoots) mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
            for (var slot : EquipmentSlot.values()) mob.setDropChance(slot, 0);
        }
        mob.setPersistenceRequired();
        mob.addTag(Hordes.HUNTER_TAG);
        double tough = siege.toughness();
        if (tough > 1)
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

    /** {@code by} blocks to the left of a way. */
    private static Vec3 left(Vec3 way, double by) {
        return new Vec3(way.z * by, 0, -way.x * by);
    }

    /** Blocks of lane still between it and the crystal: the least is the most dangerous. */
    double toGo() {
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
        return Castle.CRYSTAL.add(Math.cos(a) * 3.3, 0, Math.sin(a) * 3.3);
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
        if (swing > 0) swing--;
        if (shot > 0) shot--;
        // Frightened, it runs (ChaosSpells moves it) and does nothing else.
        if (ChaosSpells.afraid(mob) || !siege.fighting()) return;
        rescue();
        while (corner < lane.corners() - 1 && flat(mob.position(), goal(corner)) < 2.4 + mob.getBbWidth() * .5)
            corner++;
        if (fuse >= 0) {
            burn();
            return;
        }
        if (kind.shoots) shoot();
        double reach = 1.5 + mob.getBbWidth() * .5;
        double gap = flat(mob.position(), Castle.CRYSTAL);
        if (gap < 3 + reach) {
            strike(Castle.CRYSTAL.add(0, 2, 0), () -> siege.hurtCrystal(kind.smash * (float) siege.fury(), mob));
            return;
        }
        var wall = siege.wallNear(mob, reach);
        if (wall != null) {
            strike(wall.foot.add(0, 1, 0), () -> wall.hurt(kind.smash * (float) siege.fury()));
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
        Vec3 to = goal(corner), d = to.subtract(mob.position()).multiply(1, 0, 1);
        if (d.length() > 11) to = mob.position().add(d.normalize().scale(11)).multiply(1, 0, 1);
        if (!mob.getNavigation().moveTo(to.x, 0, to.z, kind.pace)) {
            // No way through at all (a lane walled right across): straight at it.
            mob.getMoveControl().setWantedPosition(to.x, 0, to.z, kind.pace);
        }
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
        swing = kind == Kind.BOSS || kind == Kind.OGRE ? 34 : 24;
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
        float harm = kind.smash * (float) siege.fury();
        for (var t : java.util.List.copyOf(siege.towers)) if (t.foot.distanceTo(p) < 4.2) t.hurt(harm);
        if (flat(p, Castle.CRYSTAL) < 6.5) siege.hurtCrystal(harm, mob);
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
            if (t.kind != SiegeTower.Kind.FIRE
                    && t.foot.distanceTo(mob.position()) < 16
                    && (mark == null || t.foot.distanceToSqr(eye) < mark.foot.distanceToSqr(eye))) mark = t;
        if (mark == null) return;
        shot = 60;
        var hit = mark;
        Vec3 to = mark.foot.add(0, mark.kind.lane ? 1 : 2, 0), d = to.subtract(eye);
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
        Scheduler.later(Math.max(2, (int) (d.length() / 1.6)), () -> {
            if (!hit.gone) hit.hurt(kind.smash * (float) siege.fury());
        });
    }

    /** Puts right what a spell or a crowd did to it: thrown up on the ramparts, over the wall, or wedged. */
    private void rescue() {
        high = mob.getY() > 4 && mob.onGround() ? high + 1 : 0;
        boolean out = !Castle.inside(mob.getX(), mob.getZ()) && corner > 1 || mob.getY() < -3 || mob.getY() > 40;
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
