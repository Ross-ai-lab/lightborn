package lightborn;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/**
 * How a flying monster of a {@link Siege} moves: out of its gate, over the walls and straight at what it wants. A Phantom
 * circles the crystal and dives at it or at a player; a Djinn hangs before one tower after the other and curses it.
 */
final class SiegeFlight {
    private static final DustParticleOptions CURSE = new DustParticleOptions(0xB05CFF, 1.4f);

    private final SiegeFoe foe;
    private final double turn;
    private Vec3 v = Vec3.ZERO, thrown = Vec3.ZERO;
    private int age, wait = 60, curse;
    private boolean diving;
    private net.minecraft.server.level.ServerPlayer prey;
    private SiegeTower mark;

    SiegeFlight(SiegeFoe foe) {
        this.foe = foe;
        turn = foe.mob.getRandom().nextDouble() * Math.PI * 2;
        foe.mob.setNoGravity(true);
        foe.mob.setNoAi(true);
    }

    void push(Vec3 by) {
        thrown = thrown.add(by);
    }

    void tick() {
        var mob = foe.mob;
        if (Freeze.frozen(mob) || foe.has(SiegeFoe.Ill.STUN) || !foe.siege.fighting()) return;
        // Whatever held it still gives it back its wits: it has none to use.
        if (!mob.isNoAi()) mob.setNoAi(true);
        age++;
        if (wait > 0) wait--;
        var speed = mob.getAttribute(Attributes.MOVEMENT_SPEED);
        double slow = speed == null ? 1 : Math.clamp(speed.getValue() / Math.max(.01, speed.getBaseValue()), .2, 1.5);
        Vec3 at = mob.position(), gate = foe.lane.corner(0), in = foe.lane.in().getUnitVec3();
        double out = at.subtract(gate).dot(in);
        Vec3 to;
        double pace = foe.kind == SiegeFoe.Kind.PHANTOM ? .34 : .24;
        if (out < 9 && !clear) to = gate.add(in.scale(12)).add(0, 3.2, 0);
        else {
            clear = true;
            to = foe.kind == SiegeFoe.Kind.PHANTOM ? phantom(at) : djinn(at);
            if (diving) pace = .62;
        }
        Vec3 d = to.subtract(at);
        Vec3 want = d.length() < .3 ? Vec3.ZERO : d.normalize().scale(Math.min(pace, d.length() * .3) * slow);
        v = v.lerp(want, .12);
        thrown = thrown.scale(.86);
        Vec3 next = at.add(v).add(thrown);
        if (foe.siege.wall(next) && clear) next = at.add(0, .35, 0);
        double face = SiegeTower.yaw(v.horizontalDistance() > .05 || mark == null ? v : mark.foot.subtract(at));
        mob.setPos(next);
        mob.setYRot((float) face);
        mob.yBodyRot = (float) face;
        mob.setYHeadRot((float) face);
        mob.setXRot(foe.kind == SiegeFoe.Kind.PHANTOM ? (float) Math.clamp(-v.y * 90, -40, 60) : 0);
        if (foe.kind == SiegeFoe.Kind.DJINN && age % 2 == 0)
            foe.siege.level.sendParticles(ParticleTypes.CLOUD, next.x, next.y - .1, next.z, 2, .25, .05, .25, .01);
    }

    private boolean clear;

    private Vec3 phantom(Vec3 at) {
        Vec3 crystal = Castle.crystal().add(0, 4, 0);
        double far = Siege.flat(at, crystal);
        if (diving) {
            Vec3 goal = prey != null && prey.isAlive() ? prey.position().add(0, 1, 0) : crystal;
            if (at.distanceTo(goal) < (prey != null ? 1.9 : 2.6)) {
                if (prey == null) foe.siege.hurtCrystal(foe.blow(), foe.mob);
                else
                    prey.hurtServer(
                            foe.siege.level,
                            foe.siege.level.damageSources().mobAttack(foe.mob),
                            4 + 1.5f * foe.siege.round);
                diving = false;
                wait = 50 + foe.mob.getRandom().nextInt(40);
            } else if (++dive > 90) diving = false;
            return goal;
        }
        if (far > 15) return crystal.add(0, 7, 0);
        if (wait == 0) {
            diving = true;
            dive = 0;
            prey = foe.mob.getRandom().nextInt(3) == 0 ? foe.siege.prey(foe.mob, 18) : null;
            foe.mob.playSound(SoundEvents.PHANTOM_SWOOP, 2, 1);
        }
        double a = turn + age * .045;
        return crystal.add(Math.cos(a) * 9, 6 + Math.sin(age * .06) * .8, Math.sin(a) * 9);
    }

    private int dive;

    private Vec3 djinn(Vec3 at) {
        if (mark == null || mark.gone || mark.dark > 40) {
            curse = 0;
            mark = null;
            double least = Double.MAX_VALUE;
            for (var t : foe.siege.towers) {
                if (t.kind.shape != SiegeTower.Shape.BODY || t.dark > 0 || t.kind.present()) continue;
                double d = t.foot.distanceToSqr(at);
                if (d < least) {
                    least = d;
                    mark = t;
                }
            }
        }
        // No tower left to curse: the crystal itself.
        if (mark == null) {
            Vec3 c = Castle.crystal().add(0, 4, 0);
            if (Siege.flat(at, c) < 6 && wait == 0) {
                wait = 40;
                beam(at.add(0, 1.2, 0), c);
                foe.siege.hurtCrystal(foe.blow(), foe.mob);
            }
            return c.add(Math.cos(turn) * 5, 0, Math.sin(turn) * 5);
        }
        Vec3 over = mark.foot.add(Math.cos(turn) * 3.5, 2.6, Math.sin(turn) * 3.5);
        if (at.distanceTo(over) > 2.5) {
            curse = 0;
            // High over everything on the way, down only when it is there.
            return Siege.flat(at, over) > 6 ? new Vec3(over.x, Math.max(over.y, Castle.TOP + 3.5), over.z) : over;
        }
        curse++;
        if (curse % 4 == 0) beam(at.add(0, 1.2, 0), mark.foot.add(0, 1.4, 0));
        if (curse == 1) foe.mob.playSound(SoundEvents.ILLUSIONER_PREPARE_BLINDNESS, 1.4f, 1);
        if (curse >= 50) {
            mark.dark = 240;
            SpellKit.sound(foe.siege.level, mark.foot, SoundEvents.BEACON_DEACTIVATE, 1.2f, 1.2f);
            foe.siege.tell("A Djinn switched off your " + mark.kind.label, net.minecraft.ChatFormatting.LIGHT_PURPLE);
            mark = null;
        }
        return over;
    }

    private void beam(Vec3 from, Vec3 to) {
        int n = (int) (from.distanceTo(to) * 3);
        for (int i = 0; i <= n; i++) {
            Vec3 p = from.lerp(to, i / (double) Math.max(1, n));
            foe.siege.level.sendParticles(CURSE, p.x, p.y, p.z, 1, .03, .03, .03, 0);
        }
    }
}
