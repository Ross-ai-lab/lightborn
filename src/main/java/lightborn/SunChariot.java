package lightborn;

import static lightborn.SpellUpgrades.Stat.AREA;
import static lightborn.SpellUpgrades.Stat.COST;
import static lightborn.SpellUpgrades.Stat.DURATION;
import static lightborn.SpellUpgrades.Stat.REACH;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * Sun Chariot (Fire, Mythic; owner, 2026-12-22: "you ride the chariot yourself, it draws on mana every second, right
 * click goes faster for more mana, left click explodes it"). You stand in the sun's own car behind two burning horses
 * ({@link SunTeam}): they throw aside what they run down and leave a burning track. Left-click springs you off
 * backwards while the team bolts on ahead, and there the sun bursts. Out of mana, or stepping off, the team runs on
 * without you and fades. The cooldown starts when the ride ends.
 */
public final class SunChariot extends SpellShow {
    /** Mana a second at a gallop, and while spurred on. */
    public static final int MANA = 10, FAST_MANA = 20;

    static final float SPEED = .85f;
    static final int TRACK = 100, BOLT = 8, BLOOM = 14;
    /** What it does beside its trample: spurred on it strikes harder, and the sun bursts harder still. */
    static final double TRAMPLE = 1 / 18.0, FAST_HIT = 1.5, BURN = .0075;
    /** How hard it throws what it runs down, and what the sunburst strikes (owner, 2026-12-22: "triple its knockback"). */
    static final double SHOVE = 3.3, BLAST = 2.7;
    /** The sunburst's radius in blocks (owner, 2026-12-22: doubled from 8). */
    static final double BLAST_REACH = 16;
    /** How far off a monster the ride threw aside is still struck by the sunburst ({@link #burst}). */
    static final double MARKED = 64;
    /** Ticks before one monster can be thrown aside again, and before running it down hurts it again. */
    static final int FLING = 20, AGAIN = 60;
    /** How long a team with no player at the reins hunts before it bursts ({@link #hunt}). */
    static final int HUNT = 80;

    private record Print(Vec3 at, int born) {}

    private final SunTeam team;
    private final double lane, thrift;
    private final int track;
    private final boolean lap, noon, wake, free, alone;
    private final List<Print> prints = new ArrayList<>();
    private final Map<LivingEntity, Integer> struck = new HashMap<>(), flung = new HashMap<>();
    private Vec3 last, at;
    private Display.ItemDisplay sun, rays;
    /** The ticks the ride ended, the team bolted and the sun burst; 0 until then. */
    private int ended, bolted, burst;

    private SunChariot(ServerPlayer p, double dmg, SunTeam team) {
        super(Spell.SUN_CHARIOT, p, dmg);
        this.team = team;
        lane = SpellUpgrades.scale(spell, AREA, 2.4);
        track = SpellUpgrades.scaleInt(spell, DURATION, TRACK);
        thrift = SpellUpgrades.scale(spell, COST, 1) * LightGearPerks.staffManaMultiplier(p.getMainHandItem());
        lap = perk("Second Lap");
        noon = perk("Noon Blaze");
        wake = perk("Golden Wake");
        free = Perks.free(p, spell);
        alone = p instanceof FakePlayer;
        last = at = team.position();
        team.setSpeed(SpellUpgrades.scale(spell, REACH, SPEED));
    }

    static boolean cast(ServerPlayer p, double dmg) {
        if (p.getVehicle() instanceof SunTeam) return false;
        if (p.isPassenger()) {
            SpellKit.say(p, "Get off what you are riding first");
            return false;
        }
        var team = new SunTeam(SunTeam.TYPE, p.level());
        team.snapTo(p.getX(), p.getY(), p.getZ(), p.getYRot(), 0);
        if (!p.level().noCollision(team)) {
            SpellKit.say(p, "The chariot needs more room");
            return false;
        }
        if (!p.level().addFreshEntity(team)) return false;
        var c = new SunChariot(p, dmg, team);
        if (!c.alone && !p.startRiding(team, true, true)) {
            c.stop();
            return false;
        }
        c.sound(p.position(), SoundEvents.BEACON_ACTIVATE, 1.6f, 1.4f);
        c.sound(p.position(), SoundEvents.HORSE_ANGRY, 1.4f, 1.1f);
        c.puff(ParticleTypes.FLAME, p.position().add(0, .3, 0), 50, 1.4, .2, 1.4, .06);
        SpellKit.atFeet(p, dust(0xFFC23C, 1.6), ParticleTypes.FLAME, 16);
        return true;
    }

    // ---------------------------------------------------------------- the ride

    @Override
    boolean step() {
        if (ended == 0) {
            if (alone ? hunt() : owner.isAlive() && owner.getVehicle() == team) ride();
            else if (ended == 0) finish();
        } else if (bolted > 0 && burst == 0) {
            team.run(team.getYRot(), 1.25, false);
            trample();
            if (age - bolted >= BOLT || team.horizontalCollision) burst();
        } else if (burst == 0 && !team.isRemoved()) {
            team.run(team.getYRot(), .7, false);
            if (age - ended > SunTeam.FADE) team.discard();
        }
        if (burst > 0 && age - burst <= BLOOM) bloom();
        embers();
        return ended == 0 || !team.isRemoved() || burst > 0 && age - burst <= BLOOM || !prints.isEmpty();
    }

    private void ride() {
        owner.resetFallDistance();
        if (age % 5 == 0 && !ArcaneSpells.flowing(owner)) {
            float cost = (float) ((team.spurred ? FAST_MANA : MANA) * thrift / 4), mana = Progression.mana(owner);
            if (mana < cost) {
                finish();
                return;
            }
            Progression.setMana(owner, mana - cost);
        }
        trample();
        if (age % 6 == 0)
            for (var e : flung.keySet())
                if (e.isAlive() && e.level() == level)
                    puff(ParticleTypes.SMALL_FLAME, e.position().add(0, e.getBbHeight() + .3, 0), 3, .15, .1, .15, .01);
    }

    /** Runs down what is in front of the team, and marks its track. */
    private void trample() {
        Vec3 now = team.position(), step = now.subtract(last).multiply(1, 0, 1);
        last = now;
        double pace = step.length();
        if (pace < .15) return;
        Vec3 way = step.normalize(), side = right(way);
        boolean fast = team.spurred && bolted == 0;
        if (prints.isEmpty() || prints.getLast().at().distanceToSqr(now) > .8)
            prints.add(new Print(SpellKit.floor(level, now.add(0, .5, 0), 5), age));
        // Bolting, it throws nothing aside: what stands in its way is still there when the sun bursts.
        for (var e : bolted > 0
                ? List.<LivingEntity>of()
                : near(now.add(way.scale(2)).add(0, 1, 0), lane + 1.2)) {
            if (flung.getOrDefault(e, 0) > age) continue;
            flung.put(e, age + FLING);
            if (struck.getOrDefault(e, 0) <= age) {
                struck.put(e, age + AGAIN);
                hit(e, dmg * TRAMPLE * (fast ? FAST_HIT : 1));
            }
            Vec3 aside = side.scale(e.position().subtract(now).dot(side) >= 0 ? 1 : -1);
            if (!SpellKit.mighty(e)) SpellKit.fling(e, aside.add(way.scale(.5)), SHOVE, .5);
            puff(ParticleTypes.LAVA, SpellKit.chest(e), 6, .3, .3, .3, 0);
            sound(e.position(), SoundEvents.MACE_SMASH_GROUND, 1f, 1.2f);
        }
        // Fire off both wheels, behind the rider's own view.
        for (int s = -1; s <= 1; s += 2)
            puff(
                    ParticleTypes.FLAME,
                    now.add(side.scale(s * 1.1)).subtract(way.scale(1.2)).add(0, .25, 0),
                    fast ? 9 : 4,
                    .15,
                    .1,
                    .15,
                    fast ? .06 : .02);
        if (age % (fast ? 3 : 4) == 0) sound(now, SoundEvents.HORSE_GALLOP, 1.2f, fast ? 1.05f : .8f);
        if (age % 6 == 0) sound(now, SoundEvents.FIRECHARGE_USE, fast ? .8f : .45f, fast ? .9f : .7f);
    }

    /** The ride is over: out of mana, or off the car. The team runs on by itself and fades. */
    private void finish() {
        over();
        team.leave();
        sound(team.position(), SoundEvents.FIRE_EXTINGUISH, .7f, .7f);
    }

    private void over() {
        ended = age;
        if (owner.getVehicle() == team) owner.stopRiding();
        TravelSpells.DASH_SAFE.put(owner, 100);
        // The cast set the cooldown going; the wait counts from here.
        int wait = Spells.cooldownTicks(owner, spell, cast.tome());
        if (!free && !cast.replay() && wait > 0) owner.getCooldowns().addCooldown(cast.tome(), wait);
    }

    /** Left-click: the rider springs off backwards, and the team bolts where they look and bursts. */
    void explode() {
        if (ended != 0 || age < 4) return;
        Vec3 way = alone ? team.way() : ahead(owner);
        over();
        bolted = age;
        team.setYRot(SunTeam.yawOf(way));
        if (!alone) SpellKit.pushPlayer(owner, way.scale(-.3).add(0, .85, 0));
        sound(team.position(), SoundEvents.HORSE_ANGRY, 1.8f, 1.3f);
        if (lap && !free) Perks.grantFree(owner, spell, 120);
    }

    private void burst() {
        burst = age;
        at = team.position().add(0, 4, 0); // over the ground, so the rider in the air looks into it
        team.discard();
        sun = piece("sun_disc", at);
        rays = piece("sun_rays", at);
        double r = BLAST_REACH * lane / 2.4;
        Vec3 under = SpellKit.floor(level, at, 5); // the ground it ran on; over a cliff, the height it left at
        // The ride throws monsters far out of the blast's reach, so whatever it threw carries the sun's fire and is
        // struck wherever it came down (owner, 2026-12-22: the harm comes before the knockback).
        var all = new LinkedHashSet<>(near(under, r));
        for (var e : flung.keySet())
            if (e.isAlive()
                    && e.level() == level
                    && Spells.canHitArea(owner, e)
                    && e.distanceToSqr(under) < MARKED * MARKED) all.add(e);
        for (var e : all) {
            if (e.distanceToSqr(under) > r * r) {
                SpellKit.line(level, at, SpellKit.chest(e), dust(0xFFC23C, 1.8), .8);
                puff(ParticleTypes.LAVA, SpellKit.chest(e), 12, .4, .4, .4, 0);
                puff(ParticleTypes.FLAME, SpellKit.chest(e), 40, .3, .5, .3, .15);
                sound(e.position(), SoundEvents.GENERIC_EXPLODE.value(), 1f, 1.3f);
            }
            boolean dead = e.getType().builtInRegistryHolder().is(EntityTypeTags.UNDEAD);
            hit(e, dmg * (noon && dead ? 1.5 : 1));
            if (noon) {
                e.igniteForSeconds(8);
                e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 120, 0), owner);
            }
            SpellKit.throwFrom(e, under, BLAST, .5);
        }
        puff(ParticleTypes.LAVA, at, 40, 1.5, 1, 1.5, 0);
        puff(ParticleTypes.FLAME, at, 160, 1.4, 1.4, 1.4, .35);
        puff(ParticleTypes.END_ROD, at, 70, 1, 1, 1, .4);
        for (double a = 0; a < 6.28; a += .12)
            puff(dust(0xFFD25A, 2.2), under.add(round(a).scale(r)).add(0, .3, 0), 2, .2, .3, .2, 0);
        sound(at, SoundEvents.GENERIC_EXPLODE.value(), 2f, .8f);
        sound(at, SoundEvents.BEACON_POWER_SELECT, 2f, 1.5f);
    }

    /** The sun opens like a flower and goes out. */
    private void bloom() {
        double k = (age - burst) / (double) BLOOM, wide = (3.4 + 26 * smooth(k * 1.6)) * (k > .6 ? (1 - k) / .4 : 1);
        put(sun, at, new Quaternionf(), wide * .7, wide * .7, 1);
        put(rays, at, new Quaternionf(), wide * 1.25, wide * 1.25, 1);
    }

    /** The track it leaves: embers, and harm to what stands on it. */
    private void embers() {
        prints.removeIf(p -> age - p.born() > track);
        if (prints.isEmpty()) return;
        var rng = level.getRandom();
        for (int i = 0; i < 1 + prints.size() * .2; i++) {
            var print = prints.get(rng.nextInt(prints.size()));
            puff(
                    i % 3 == 0 ? ParticleTypes.SMALL_FLAME : dust(i % 2 == 0 ? 0xFFB02E : 0xFF6A1C, 1.6),
                    print.at().add(random(lane * 1.5), .15, random(lane * 1.5)),
                    1,
                    .2,
                    .05,
                    .2,
                    .004);
        }
        if (age % 10 != 0) return;
        var ground = new AABB(prints.getFirst().at(), prints.getFirst().at());
        for (var print : prints) ground = ground.minmax(new AABB(print.at(), print.at()));
        for (var e : level.getEntitiesOfClass(
                LivingEntity.class, ground.inflate(lane), e -> Spells.canHitArea(owner, e) && onTrack(e.position()))) {
            // It burns where it stands: a blow's shove, twice a second, would only bounce it along.
            Vec3 pace = e.getDeltaMovement();
            hit(e, dmg * BURN);
            e.setDeltaMovement(pace);
        }
        if (!wake || !onTrack(owner.position())) return;
        if (age % 20 == 0) owner.heal(1);
        owner.addEffect(new MobEffectInstance(MobEffects.SPEED, 40, 1));
    }

    private boolean onTrack(Vec3 q) {
        for (var print : prints) if (print.at().distanceToSqr(q) < lane * lane) return true;
        return false;
    }

    @Override
    void end() {
        if (owner.getVehicle() == team) owner.stopRiding();
        team.discard();
    }

    // ---------------------------------------------------------------- the reins

    /** Client to server: what the rider's mouse asks of the team. */
    public record Reins(int pull) implements CustomPacketPayload {
        public static final int EASE = 0, SPUR = 1, EXPLODE = 2;
        public static final Type<Reins> TYPE = new Type<>(ModItems.id("sun_reins"));
        static final StreamCodec<RegistryFriendlyByteBuf, Reins> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, Reins::pull, Reins::new);

        @Override
        public Type<Reins> type() {
            return TYPE;
        }
    }

    static void initReins() {
        PayloadTypeRegistry.serverboundPlay().register(Reins.TYPE, Reins.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Reins.TYPE, (reins, ctx) -> pull(ctx.player(), reins.pull()));
    }

    static void pull(ServerPlayer p, int pull) {
        for (var ride : running(SunChariot.class)) {
            if (ride.owner != p || ride.ended != 0) continue;
            if (pull == Reins.EXPLODE) ride.explode();
            else ride.team.spurred = pull == Reins.SPUR;
        }
    }

    /** Before a rider leaves the game: off the car, or it is saved with them, and they drift down when they come back. */
    static void onDisconnect(ServerPlayer p) {
        if (!(p.getVehicle() instanceof SunTeam)) return;
        p.stopRiding();
        StaffFlight.fall(p);
    }

    /**
     * A test's or the spell bench's caster has no client to hold the reins, so the team hunts as a player would: at the
     * nearest monster it has not just run down, round again for the next, and after four seconds it turns on the nearest
     * of all and is exploded once that one stands ahead.
     */
    private boolean hunt() {
        boolean finale = age >= HUNT;
        var all = monsters(team.position(), 40);
        var next = all.stream()
                .filter(e -> finale || struck.getOrDefault(e, 0) <= age)
                .findFirst()
                .or(() -> all.stream().findFirst())
                .map(e -> e.position().subtract(team.position()).multiply(1, 0, 1));
        double off = next.map(Vec3::length).orElse(0.0);
        double facing = next.map(to -> to.normalize().dot(team.way())).orElse(1.0);
        boolean aimed = off > 4 && off < 14 && facing > .9;
        if (finale && (aimed || age >= HUNT + 40)) {
            explode();
            return false;
        }
        // Past one, it runs on a little (nearer, it would only circle what it hunts), then reins in to swing round.
        // Before a drop it reins in at once and makes for its caster.
        Vec3 ahead = team.position().add(team.way().scale(8));
        Vec3 home = owner.position().subtract(team.position()).multiply(1, 0, 1);
        boolean edge = home.lengthSqr() > 1
                && level.noCollision(new AABB(ahead, ahead).inflate(.4).expandTowards(0, -5, 0));
        boolean on = facing > .7, turn = off > 5;
        Vec3 way = edge ? home : on || turn ? next.orElse(team.way()) : team.way();
        team.run(SunTeam.yawOf(way), edge || !on && turn ? SPEED * .3 : SPEED, false);
        return true;
    }

    SunTeam team() {
        return team;
    }

    boolean ridden() {
        return ended == 0;
    }
}
