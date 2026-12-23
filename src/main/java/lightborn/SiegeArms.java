package lightborn;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import lightborn.SiegeFoe.Harm;
import lightborn.SiegeFoe.Ill;
import lightborn.SiegeTower.Kind;
import lightborn.SiegeTower.Shape;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;

/** What each {@link SiegeTower} does, tick by tick. */
final class SiegeArms {
    private SiegeArms() {}

    private static DustParticleOptions dust(int colour, double size) {
        return new DustParticleOptions(colour, (float) size);
    }

    private static final DustParticleOptions EMBER = dust(0xFF8A2A, 1.2),
            RIME = dust(0xBFF0FF, 1.1),
            ARCANE = dust(0xB487FF, .9),
            VENOM = dust(0x86D94A, 1.2),
            TAR = dust(0x2A2230, 1.4),
            HOLY = dust(0xFFE9A0, 1.1),
            CRYSTAL = dust(0xC59BFF, 1),
            GLOOM = dust(0x3A1E5C, 1.8),
            RAGE = dust(0xFF4438, 1.3),
            SPARK = dust(0x9ED4FF, .9);

    static void act(SiegeTower t) {
        // Between waves they keep watch and look alive, but nothing is spent.
        switch (t.kind) {
            case BALLISTA -> {
                if (!t.ready(true)) return;
                var s = shot(t, "castle_bolt", 1.1, 2.6);
                s.reach = .6;
                s.hit = (q, f) -> pierced(t, f, t.power());
                sound(t, SoundEvents.CROSSBOW_SHOOT, .9, .7);
            }
            case CANNON -> {
                if (!t.ready(false)) return;
                var s = lob(t, "castle_bomb", .8, 18);
                s.trail = EMBER;
                s.last = q -> burst(t, q.at, 3.2, t.power(), Harm.FIRE, 0);
                smoke(t);
                sound(t, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1, .7);
            }
            case FROST -> frost(t);
            case STORM -> {
                if (!t.ready(false)) return;
                chain(t, t.muzzle(), t.mark, 4, t.power(), .8, 6, 0);
                sound(t, SoundEvents.TRIDENT_THUNDER.value(), .35, 1.8);
            }
            case FIRE -> strip(t);
            case WALL, SPIKES, MAGIC_WALL, BULWARK, PHYSICAL, PRESENT, DELUXE, EXTRAVAGANT, EXTRA_DELUXE, BUFF -> {}

            case BOUNCER -> bouncer(t);
            case HARPOON -> {
                if (!t.ready(true)) return;
                var s = shot(t, "castle_harpoon_shot", 1.5, 2.4);
                s.pierce = 99;
                s.reach = .7;
                s.life = (int) (t.range() / 2.4) + 4;
                s.trail = ParticleTypes.CRIT;
                s.hit = (q, f) -> pierced(t, f, t.power());
                sound(t, SoundEvents.CROSSBOW_SHOOT, 1.2, .5);
            }
            case BOWLING -> bowl(t);
            case SLICE -> slice(t);
            case MORTAR -> {
                if (!t.ready(false)) return;
                var s = lob(t, "castle_shell", 1.1, 26);
                s.trail = ParticleTypes.SMOKE;
                s.last = q -> {
                    burst(t, q.at, 4, t.power(), Harm.FIRE, .35);
                    burn(t, SpellKit.floor(t.siege.level, q.at, 8), 2.8, 60, t.power() * .06);
                };
                smoke(t);
                sound(t, SoundEvents.GENERIC_EXPLODE.value(), .7, 1.5);
            }

            case MISSILE -> {
                if (!t.ready(true)) return;
                var s = shot(t, "castle_missile_shot", .85, .95);
                follow(s, t.mark, .3);
                s.trail = ARCANE;
                s.hit = (q, f) -> {
                    harm(t, f, t.power(), Harm.PLAIN);
                    puff(t, ARCANE, SpellKit.chest(f.mob), 8, .25);
                };
                sound(t, SoundEvents.AMETHYST_BLOCK_CHIME, 1, 1.7);
            }
            case FIREBALL -> {
                if (!t.ready(true)) return;
                fireball(t, .85, 2.8, t.power(), .45);
                sound(t, SoundEvents.BLAZE_SHOOT, .6, .9);
            }
            case LIGHTNING -> {
                if (!t.ready(true)) return;
                chain(t, t.muzzle(), t.mark, 5, t.power(), .85, 6, 12);
                sound(t, SoundEvents.TRIDENT_THUNDER.value(), .4, 1.5);
            }
            case STRIKER -> {
                if (!t.ready(false)) return;
                var s = shot(t, "castle_striker_shot", 1.3, 3);
                s.ghostly = true;
                follow(s, t.mark, .8);
                s.trail = dust(0xFF7AE0, 1.3);
                s.hit = (q, f) -> {
                    harm(t, f, t.power(), Harm.PLAIN);
                    puff(t, dust(0xFFB0F0, 1.4), SpellKit.chest(f.mob), 22, .4);
                };
                sound(t, SoundEvents.WARDEN_SONIC_BOOM, .35, 1.9);
            }

            case MINE, GAS, INFERNO, DARKNESS, SPIKE_TRAP, OIL -> trap(t);
            case ENSNARE, ELECTRIC, HEALING, DRAIN, ENRAGE -> aura(t);
            case PROTON, REFLECT, SHOCK, WEB_WALL -> beam(t);

            case SAM -> {
                if (!t.ready(false)) return;
                for (int i = 0; i < 2; i++) {
                    int side = i * 2 - 1;
                    Scheduler.later(1 + i * 5, () -> {
                        if (t.gone || t.mark == null) return;
                        Vec3 dir = t.aim.add(SpellShow.right(t.aim).scale(.35 * side))
                                .add(0, .5, 0)
                                .normalize();
                        var s = new SiegeShot(t, "castle_rocket", 1, t.muzzle(), dir.scale(.95));
                        s.ghostly = true;
                        follow(s, t.mark, .12);
                        s.trail = ParticleTypes.SMOKE;
                        s.last = q -> burst(t, q.at, 2.5, t.power(), Harm.FIRE, .2);
                        sound(t, SoundEvents.FIREWORK_ROCKET_LAUNCH, 1, .8);
                    });
                }
            }

            case ARCHER -> {
                if (!t.ready(true)) return;
                var s = shot(t, "castle_arrow", 1, 2.3);
                s.trail = CRYSTAL;
                s.hit = (q, f) -> pierced(t, f, t.power());
                sound(t, SoundEvents.SKELETON_SHOOT, .8, 1.4);
            }
            case SPIDER -> {
                if (!t.ready(true)) return;
                web(t, t.mark, 1);
                sound(t, SoundEvents.SPIDER_AMBIENT, .7, 1.5);
            }
            case ORC -> {
                if (!t.ready(false)) return;
                sweep(t, t.range(), t.power(), .3);
                sound(t, SoundEvents.PLAYER_ATTACK_SWEEP, 1, .7);
            }
            case MAGE -> {
                if (t.age % 90 == 0 && t.siege.fighting()) mendNear(t, 7, .1, 2);
                if (!t.ready(true)) return;
                fireball(t, .7, 2.2, t.power(), .1);
                sound(t, SoundEvents.BLAZE_SHOOT, .5, 1.3);
            }
            case WARRIOR -> {
                if (!t.ready(false)) return;
                var foe = t.mark;
                Vec3 to = foe.mob.position();
                t.leap = to.subtract(SpellKit.flat(to.subtract(t.foot)).scale(.8 + foe.mob.getBbWidth() * .5));
                t.leapt = 0;
                Scheduler.later(5, () -> {
                    if (t.gone) return;
                    if (foe.target()) harm(t, foe, t.power(), Harm.PLAIN);
                    for (var f : t.siege.near(to, 1.8)) if (f != foe) harm(t, f, t.power() * .5, Harm.PLAIN);
                    t.siege.level.sendParticles(ParticleTypes.SWEEP_ATTACK, to.x, to.y + 1.1, to.z, 2, .3, .2, .3, 0);
                    SpellKit.sound(t.siege.level, to, SoundEvents.PLAYER_ATTACK_CRIT, 1, .8f);
                });
            }
            case OGRE -> {
                if (t.second == 0) {
                    var far = t.seek(15, true);
                    if (far != null && Siege.flat(far.mob.position(), t.foot) > t.range()) {
                        t.second = 90;
                        t.kick = 6;
                        t.aim = SpellKit.flat(far.mob.position().subtract(t.foot));
                        venom(t, far, 3, t.power() * .4);
                        sound(t, SoundEvents.LLAMA_SPIT, 1.2, .5);
                    }
                }
                if (!t.ready(false)) return;
                slam(t, t.foot.add(SpellKit.flat(t.aim).scale(2)), t.range(), t.power(), .7);
            }
            case HARBINGER -> {
                if (t.second == 0 && t.seek(5, false) instanceof SiegeFoe near) {
                    t.second = 30;
                    chain(t, t.muzzle(), near, 3, t.power() * 1.2, 1, 6, 8);
                    sound(t, SoundEvents.TRIDENT_THUNDER.value(), .4, 1.3);
                }
                if (!t.ready(true)) return;
                fireball(t, .75, 1.6, t.power(), .1);
                sound(t, SoundEvents.BLAZE_SHOOT, .5, .6);
            }
            case QUEEN -> {
                if (!t.ready(false)) return;
                int n = 0;
                for (var f : nearest(t.siege.near(t.foot, t.range()), t.foot, 5))
                    if (Siege.flat(f.mob.position(), t.foot) < 4) {
                        harm(t, f, t.power() * 1.6, Harm.POISON);
                        f.afflict(Ill.SOFT, 80);
                    } else
                        Scheduler.later(1 + n++ * 2, () -> {
                            if (!t.gone && f.target()) web(t, f, 1.5);
                        });
                sound(t, SoundEvents.SPIDER_AMBIENT, 1.4, .5);
            }

            case JACK -> {
                if (!t.ready(false)) return;
                Vec3 dir = SpellKit.flat(t.aim);
                for (var f : t.siege.near(t.foot, t.range())) {
                    Vec3 d = f.mob.position().subtract(t.foot);
                    if (d.dot(dir) < 0
                            || d.subtract(dir.scale(d.dot(dir)))
                                            .multiply(1, 0, 1)
                                            .length()
                                    > 1.7) continue;
                    harm(t, f, t.power(), Harm.PLAIN);
                    f.shove(t.foot, 1.7, .42);
                }
                sound(t, SoundEvents.NOTE_BLOCK_BIT.value(), .8, .6);
                sound(t, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1, 1);
            }
            case POPPER -> popper(t);

            case SEED -> {
                if (!t.ready(false)) return;
                var s = lob(t, "castle_seed_shot", 1, 22);
                s.trail = VENOM;
                s.last = q -> {
                    burst(t, q.at, 2.4, t.power(), Harm.POISON, 0);
                    for (var f : t.siege.near(q.at, 2.4)) f.poison(t, t.power() * .3, 5);
                    puff(t, VENOM, q.at, 26, .9);
                };
                sound(t, SoundEvents.SLIME_SQUISH, .9, .8);
            }
            case PYLON -> {
                if (t.age % 20 != 0) return;
                for (var p : t.siege.players())
                    if (p.position().distanceTo(t.foot) < t.range()) {
                        p.addEffect(new MobEffectInstance(MobEffects.SPEED, 50, 0, true, false, false));
                        Progression.setMana(p, Progression.mana(p) + 1);
                    }
                puff(t, dust(0x8BE36A, 1), t.foot.add(0, 1.6 * t.size(), 0), 5, .4);
            }
            case SPORE -> {
                if (!t.ready(false)) return;
                var from = t.muzzle();
                var to = SpellKit.chest(t.mark.mob);
                SpellKit.line(t.siege.level, from, to, dust(0xC6E05A, 1.3), .5);
                t.mark.infect(t, t.power(), 14);
                puff(t, dust(0xE0A6FF, 1.3), from, 14, .4);
                sound(t, SoundEvents.FUNGUS_BREAK, 1.1, .7);
            }
            case GOLEM -> {
                if (t.age % 100 == 0 && t.siege.fighting()) mendNear(t, 7, .1, 2);
                if (t.second == 0) {
                    var far = t.seek(15, true);
                    if (far != null && Siege.flat(far.mob.position(), t.foot) > t.range()) {
                        t.second = 80;
                        t.kick = 7;
                        t.aim = SpellKit.flat(far.mob.position().subtract(t.foot));
                        var s = lob(t, "castle_rock", 1.4, 20, far);
                        s.tumbles = true;
                        s.last = q -> burst(t, q.at, 2.4, t.power() * .8, Harm.PLAIN, .5);
                        sound(t, SoundEvents.GRAVEL_BREAK, 1.4, .6);
                    }
                }
                if (!t.ready(false)) return;
                sweep(t, t.range(), t.power(), .7);
                sound(t, SoundEvents.IRON_GOLEM_ATTACK, 1, .7);
            }

            case BLOSSOM -> {
                if (!t.ready(true)) return;
                var s = shot(t, "castle_seed_shot", .8, 1.7);
                s.pierce = 1;
                s.trail = dust(0xFF9AC6, .9);
                s.hit = (q, f) -> {
                    harm(t, f, t.power(), Harm.PLAIN);
                    if (q.struck.size() > 1) burst(t, q.at, 2, t.power(), Harm.PLAIN, 0);
                };
                sound(t, SoundEvents.CHORUS_FLOWER_GROW, .8, 1.4);
            }
            case SLUDGE -> {
                if (!t.ready(false)) return;
                venom(t, t.mark, 3, t.power());
                sound(t, SoundEvents.SLIME_ATTACK, 1, .6);
            }
            case CLOUD -> {
                if (!t.ready(false)) return;
                for (var f : nearest(t.siege.near(t.foot, t.range()), t.foot, 5)) {
                    var s = loose(t, "castle_spark", .7, f, .8);
                    s.trail = SPARK;
                    s.hit = (q, o) -> {
                        harm(t, o, t.power(), Harm.SPARK);
                        puff(t, SPARK, SpellKit.chest(o.mob), 7, .25);
                    };
                }
                sound(t, SoundEvents.TRIDENT_THUNDER.value(), .25, 2);
            }
            case WISPS -> {
                if (!t.ready(false)) return;
                for (int i = 0; i < 5; i++)
                    Scheduler.later(1 + i * 4, () -> {
                        if (t.gone) return;
                        var foes = t.siege.near(t.foot, t.range());
                        if (foes.isEmpty()) return;
                        var s = loose(
                                t,
                                "castle_wisp",
                                .8,
                                foes.get(t.siege.level.getRandom().nextInt(foes.size())),
                                .62);
                        s.trail = dust(0x9CFFE0, .9);
                        s.hit = (q, f) -> {
                            harm(t, f, t.power(), Harm.PLAIN);
                            puff(t, dust(0xC8FFF0, 1), SpellKit.chest(f.mob), 8, .25);
                        };
                        sound(t, SoundEvents.ALLAY_ITEM_GIVEN, .6, 1.2);
                    });
            }
            case SHROOM -> {
                if (!t.ready(false)) return;
                Vec3 up = t.foot.add(0, .5, 0);
                var s = new SiegeShot(
                        t,
                        "castle_shroomboy",
                        1.1,
                        up,
                        SpellKit.flat(t.mark.mob.position().subtract(up)).scale(.4));
                s.ghostly = true;
                follow(s, t.mark, .25);
                s.life = 140;
                s.trail = dust(0xE0A6FF, 1);
                s.last = q -> {
                    Vec3 g = SpellKit.floor(t.siege.level, q.at, 8);
                    puff(t, dust(0xE0A6FF, 1.6), g.add(0, .4, 0), 30, 1);
                    t.siege.during(120, k -> {
                        if (k % 4 == 0) spread(t, dust(k % 8 == 0 ? 0xE0A6FF : 0x9BD45A, 1.5), g, 3, 5);
                        if (k % 10 == 0)
                            for (var f : level(t, g, 3)) {
                                harm(t, f, t.power(), Harm.POISON);
                                f.afflict(Ill.SOFT, 15);
                            }
                    });
                    SpellKit.sound(t.siege.level, g, SoundEvents.PUFFER_FISH_BLOW_UP, 1, .8f);
                };
                sound(t, SoundEvents.FUNGUS_PLACE, 1.2, .8);
            }

            case HOLY -> {
                if (!t.ready(true)) return;
                var s = shot(t, "castle_holy_ball", .9, 1.1);
                s.trail = HOLY;
                s.last = q -> {
                    burst(t, q.at, 2.2, t.power(), Harm.PLAIN, .15);
                    puff(t, HOLY, q.at, 24, .8);
                };
                sound(t, SoundEvents.BELL_BLOCK, .5, 1.8);
            }
            case OBELISK -> {
                if (!t.ready(true)) return;
                Vec3 from = t.muzzle(), to = SpellKit.chest(t.mark.mob);
                SpellKit.line(t.siege.level, from, to, dust(0xFFD75E, 1.5), .3);
                SpellKit.line(t.siege.level, from, to, ParticleTypes.END_ROD, 1.2);
                burst(t, to, 3, t.power(), Harm.PLAIN, 0);
                for (var f : t.siege.near(to, 3)) {
                    f.slow(60, 1);
                    f.afflict(Ill.OIL, 80);
                }
                sound(t, SoundEvents.BEACON_POWER_SELECT, .7, 1.8);
            }
            case OWL -> {
                if (t.away || !t.ready(false)) return;
                t.away = true;
                var s = new SiegeShot(
                        t,
                        "castle_owl_flying",
                        1.5,
                        t.muzzle(),
                        SpellKit.chest(t.mark.mob)
                                .subtract(t.muzzle())
                                .normalize()
                                .scale(.95));
                s.ghostly = true;
                s.home = t.foot.add(0, 1.2 * t.size(), 0);
                follow(s, t.mark, .3);
                s.pierce = 99;
                s.life = 240;
                s.reach = .8;
                s.trail = ParticleTypes.WHITE_ASH;
                s.hit = (q, f) -> {
                    harm(t, f, t.power(), Harm.PLAIN);
                    SpellKit.sound(t.siege.level, q.at, SoundEvents.PHANTOM_BITE, .6f, 1.5f);
                    q.seek = nearest(t.siege.near(t.foot, t.range()), q.at, 99).stream()
                            .filter(o -> !q.struck.contains(o))
                            .findFirst()
                            .orElse(null);
                };
                s.last = q -> t.away = false;
                sound(t, SoundEvents.PARROT_FLY, 1.4, .7);
            }
            case SHRINE -> {
                if (t.age % 20 == 0) {
                    puff(t, HOLY, t.foot.add(0, 1.2 * t.size(), 0), 6, .5);
                    if (t.age % 60 == 0) ring(t, HOLY, t.foot, t.range());
                }
            }
        }
    }

    // ---------------------------------------------------------------- shared

    private static void sound(SiegeTower t, SoundEvent s, double volume, double pitch) {
        SpellKit.sound(t.siege.level, t.foot.add(0, 1, 0), s, (float) volume, (float) pitch);
    }

    private static void puff(SiegeTower t, ParticleOptions what, Vec3 at, int count, double wide) {
        t.siege.level.sendParticles(what, at.x, at.y, at.z, count, wide, wide * .8, wide, .02);
    }

    private static void smoke(SiegeTower t) {
        Vec3 from = t.muzzle();
        t.siege.level.sendParticles(ParticleTypes.LARGE_SMOKE, from.x, from.y, from.z, 8, .15, .15, .15, .04);
    }

    private static void ring(SiegeTower t, ParticleOptions what, Vec3 at, double r) {
        int n = (int) (r * 6);
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n;
            t.siege.level.sendParticles(what, at.x + Math.cos(a) * r, at.y + .2, at.z + Math.sin(a) * r, 1, 0, 0, 0, 0);
        }
    }

    /** A few grains anywhere on a round of ground. */
    private static void spread(SiegeTower t, ParticleOptions what, Vec3 at, double r, int count) {
        var random = t.siege.level.getRandom();
        for (int i = 0; i < count; i++) {
            double a = random.nextDouble() * Math.PI * 2, d = Math.sqrt(random.nextDouble()) * r;
            t.siege.level.sendParticles(
                    what,
                    at.x + Math.cos(a) * d,
                    at.y + .15 + random.nextDouble() * .5,
                    at.z + Math.sin(a) * d,
                    1,
                    .05,
                    .1,
                    .05,
                    .01);
        }
    }

    static void harm(SiegeTower t, SiegeFoe f, double amount, Harm how) {
        if (f.flies() && t.kind == SiegeTower.Kind.SAM) amount *= 2.5;
        t.dealt += f.take(amount * f.guarded(t.foot), how);
    }

    private static void pierced(SiegeTower t, SiegeFoe f, double amount) {
        harm(t, f, amount, Harm.PLAIN);
        Vec3 c = SpellKit.chest(f.mob);
        t.siege.level.sendParticles(ParticleTypes.CRIT, c.x, c.y, c.z, 8, .2, .2, .2, .25);
        SpellKit.sound(t.siege.level, c, SoundEvents.CROSSBOW_HIT, .7f, 1);
    }

    /** Everyone on the same floor within reach: what lies on a terrace does not touch the lane below. */
    static List<SiegeFoe> level(SiegeTower t, Vec3 at, double r) {
        return t.siege.near(at, r).stream()
                .filter(f -> Math.abs(f.mob.getY() - at.y) < 3.2)
                .toList();
    }

    private static List<SiegeFoe> nearest(List<SiegeFoe> foes, Vec3 to, int most) {
        return foes.stream()
                .filter(SiegeFoe::target)
                .sorted(Comparator.comparingDouble(f -> f.mob.position().distanceToSqr(to)))
                .limit(most)
                .toList();
    }

    /** A straight shot at where its mark will be. */
    private static SiegeShot shot(SiegeTower t, String model, double size, double speed) {
        return shot(t, model, size, speed, t.mark);
    }

    private static SiegeShot shot(SiegeTower t, String model, double size, double speed, SiegeFoe at) {
        Vec3 from = t.muzzle(), to = SpellKit.chest(at.mob);
        to = to.add(at.mob.getDeltaMovement().multiply(1, 0, 1).scale(from.distanceTo(to) / speed));
        return new SiegeShot(t, model, size, from, to.subtract(from).normalize().scale(speed));
    }

    private static SiegeShot lob(SiegeTower t, String model, double size, int ticks) {
        return lob(t, model, size, ticks, t.mark);
    }

    private static SiegeShot lob(SiegeTower t, String model, double size, int ticks, SiegeFoe at) {
        Vec3 from = t.muzzle();
        Vec3 to = at.mob.position().add(0, .3, 0).add(at.mob.getDeltaMovement().multiply(ticks * .8, 0, ticks * .8));
        var s = new SiegeShot(t, model, size, from, SiegeShot.lob(from, to, ticks, .06));
        s.gravity = .06;
        s.tumbles = true;
        s.life = ticks + 20;
        return s;
    }

    private static void follow(SiegeShot s, SiegeFoe foe, double turn) {
        s.seek = foe;
        s.turn = turn;
    }

    /** Let go in any direction, it finds its own way through walls. */
    private static SiegeShot loose(SiegeTower t, String model, double size, SiegeFoe foe, double speed) {
        var r = t.siege.level.getRandom();
        Vec3 dir = new Vec3(r.nextGaussian(), 1 + r.nextDouble(), r.nextGaussian()).normalize();
        var s = new SiegeShot(t, model, size, t.muzzle(), dir.scale(speed));
        s.ghostly = true;
        follow(s, foe, .16);
        return s;
    }

    static void burst(SiegeTower t, Vec3 at, double r, double amount, Harm how, double shove) {
        var level = t.siege.level;
        level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + .3, at.z, r > 3 ? 4 : 2, r * .2, .2, r * .2, 0);
        if (how == Harm.FIRE) {
            level.sendParticles(ParticleTypes.FLAME, at.x, at.y + .3, at.z, (int) (r * 11), r * .32, .3, r * .32, .09);
            level.sendParticles(ParticleTypes.LAVA, at.x, at.y + .3, at.z, 5, r * .2, .2, r * .2, 0);
        }
        SpellKit.sound(level, at, SoundEvents.GENERIC_EXPLODE.value(), .6f, r > 3 ? .9f : 1.4f);
        for (var f : t.siege.near(at, r)) {
            if (Math.abs(f.mob.getY() - at.y) > 4) continue;
            harm(t, f, amount, how);
            if (how == Harm.FIRE && f.mob.isAlive()) f.mob.igniteForSeconds(2);
            if (shove > 0) f.shove(at, shove, .25);
        }
    }

    /** Ground that burns for a while. */
    private static void burn(SiegeTower t, Vec3 at, double r, int ticks, double amount) {
        t.siege.during(ticks, k -> {
            if (k % 2 == 0) spread(t, k % 6 == 0 ? ParticleTypes.LAVA : ParticleTypes.FLAME, at, r, 6);
            if (k % 10 == 0)
                for (var f : level(t, at, r)) {
                    harm(t, f, amount, Harm.FIRE);
                    if (f.mob.isAlive()) f.mob.igniteForSeconds(1);
                }
        });
    }

    private static void fireball(SiegeTower t, double size, double r, double amount, double shove) {
        fireball(t, t.mark, size, r, amount, shove);
    }

    private static void fireball(SiegeTower t, SiegeFoe at, double size, double r, double amount, double shove) {
        var s = shot(t, "castle_bomb", size, .95, at);
        s.trail = ParticleTypes.FLAME;
        s.tumbles = true;
        s.last = q -> burst(t, q.at, r, amount, Harm.FIRE, shove);
    }

    private static void web(SiegeTower t, SiegeFoe foe, double strong) {
        var s = shot(t, "castle_web", 1.1, 1.3, foe);
        follow(s, foe, .4);
        s.tumbles = true;
        s.trail = ParticleTypes.WHITE_ASH;
        s.hit = (q, f) -> {
            harm(t, f, t.power(), Harm.PLAIN);
            f.slow((int) (70 * strong), 2);
            f.afflict(Ill.SOFT, (int) (80 * strong));
            puff(t, ParticleTypes.ITEM_COBWEB, SpellKit.chest(f.mob), 12, .35);
            SpellKit.sound(t.siege.level, q.at, SoundEvents.COBWEB_PLACE, 1, .9f);
        };
    }

    private static void venom(SiegeTower t, SiegeFoe at, double r, double amount) {
        var s = lob(t, "castle_snot", 1.2, 20, at);
        s.trail = VENOM;
        s.last = q -> {
            for (var f : t.siege.near(q.at, r)) {
                harm(t, f, amount, Harm.POISON);
                f.slow(80, 1);
                f.afflict(Ill.SOFT, 80);
                f.poison(t, amount * .15, 4);
            }
            puff(t, VENOM, q.at, 40, r * .4);
            puff(t, ParticleTypes.ITEM_SLIME, q.at, 20, r * .3);
            SpellKit.sound(t.siege.level, q.at, SoundEvents.SLIME_SQUISH, 1.2f, .6f);
        };
    }

    /** Lightning from one to the next, a little weaker each time. */
    private static void chain(
            SiegeTower t, Vec3 from, SiegeFoe foe, int most, double amount, double keep, double jump, int stun) {
        var hit = new ArrayList<SiegeFoe>();
        for (int i = 0; i < most && foe != null; i++) {
            Vec3 to = SpellKit.chest(foe.mob);
            StormSpells.bolt(t.siege.level, from, to);
            harm(t, foe, amount * Math.pow(keep, i), Harm.SPARK);
            if (stun > 0 && !foe.big()) foe.afflict(Ill.STUN, stun);
            hit.add(foe);
            from = to;
            foe = nearest(t.siege.near(to, jump), to, 99).stream()
                    .filter(f -> !hit.contains(f))
                    .findFirst()
                    .orElse(null);
        }
    }

    /** One wide swing in front. */
    private static void sweep(SiegeTower t, double r, double amount, double shove) {
        Vec3 dir = SpellKit.flat(t.aim), mid = t.foot.add(dir.scale(r * .55));
        for (var f : level(t, t.foot, r)) {
            Vec3 d = f.mob.position().subtract(t.foot).multiply(1, 0, 1);
            if (d.length() > 1.4 && d.normalize().dot(dir) < -.1) continue;
            harm(t, f, amount, Harm.PLAIN);
            f.shove(t.foot, shove, .18);
        }
        t.siege.level.sendParticles(ParticleTypes.SWEEP_ATTACK, mid.x, mid.y + 1.2, mid.z, 3, r * .3, .2, r * .3, 0);
    }

    private static void slam(SiegeTower t, Vec3 at, double r, double amount, double shove) {
        for (var f : level(t, at, r)) {
            harm(t, f, amount, Harm.PLAIN);
            f.shove(at, shove, .4);
        }
        var level = t.siege.level;
        level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + .2, at.z, 2, .5, .1, .5, 0);
        level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, at.x, at.y + .2, at.z, 14, r * .35, .1, r * .35, .02);
        sound(t, SoundEvents.MACE_SMASH_GROUND_HEAVY, 1, .8);
    }

    private static void mendNear(SiegeTower t, double r, double share, float hearts) {
        for (var o : t.siege.towers)
            if (Siege.flat(o.middle(), t.foot) < r && o.kind.solid() && o.health < o.kind.health(o.rank)) {
                o.heal(share);
                puff(t, ParticleTypes.HAPPY_VILLAGER, o.middle().add(0, 1.2, 0), 6, .5);
            }
        for (var p : t.siege.players())
            if (p.isAlive() && p.position().distanceTo(t.foot) < r && p.getHealth() < p.getMaxHealth()) {
                p.heal(hearts);
                puff(t, ParticleTypes.HEART, p.position().add(0, 2, 0), 2, .3);
            }
    }

    // ---------------------------------------------------------------- one of a kind

    private static void frost(SiegeTower t) {
        if (t.age % t.pause() != 0) return;
        var caught = t.siege.near(t.foot, t.range());
        if (caught.isEmpty()) return;
        t.kick = 6;
        var level = t.siege.level;
        for (int i = 0; i < 26; i++) {
            double a = Math.PI * 2 * i / 26;
            level.sendParticles(
                    ParticleTypes.SNOWFLAKE,
                    t.foot.x,
                    t.foot.y + 2.4,
                    t.foot.z,
                    0,
                    Math.cos(a),
                    -.12,
                    Math.sin(a),
                    .55);
        }
        sound(t, SoundEvents.POWDER_SNOW_STEP, 1, .7);
        for (var f : caught) {
            harm(t, f, t.power(), Harm.PLAIN);
            f.slow(45, t.rank);
            puff(t, RIME, SpellKit.chest(f.mob), 5, .3);
        }
    }

    private static void strip(SiegeTower t) {
        var side = t.way.getClockWise().getUnitVec3();
        double half = SiegeTower.strip(t.at) + .5;
        var random = t.siege.level.getRandom();
        if (t.age % 3 == 0) {
            Vec3 p = t.foot.add(side.scale(random.nextDouble() * half * 2 - half));
            t.siege.level.sendParticles(ParticleTypes.FLAME, p.x, p.y + .25, p.z, 2, .3, .05, .3, .01);
        }
        if (t.age % t.pause() != 0) return;
        boolean any = false;
        for (var f : level(t, t.foot, half + 1)) {
            Vec3 d = f.mob.position().subtract(t.foot);
            double wide = f.mob.getBbWidth() * .5;
            if (Math.abs(d.dot(side)) > half + wide || Math.abs(d.dot(t.way.getUnitVec3())) > 1 + wide) continue;
            any = true;
            harm(t, f, t.power(), Harm.FIRE);
            if (f.mob.isAlive()) f.mob.igniteForSeconds(3);
        }
        if (!any) return;
        for (double o = -half + .5; o < half; o++) {
            Vec3 p = t.foot.add(side.scale(o));
            t.siege.level.sendParticles(ParticleTypes.FLAME, p.x, p.y + .6, p.z, 4, .3, .5, .3, .03);
        }
        if (t.age % 20 == 0) sound(t, SoundEvents.BLAZE_SHOOT, .5, .8);
    }

    private static void bouncer(SiegeTower t) {
        t.pace = Math.max(0, t.pace - .03f);
        if (t.wait > 0) t.wait--;
        var foes = level(t, t.foot, t.range());
        if (foes.isEmpty() || t.wait > 0) return;
        t.wait = t.pause();
        t.pace = 1;
        for (var f : foes) {
            harm(t, f, t.power(), Harm.PLAIN);
            f.shove(t.foot, 1.35, .36);
        }
        sound(t, SoundEvents.SLIME_BLOCK_BREAK, 1.4, .7);
        ring(t, ParticleTypes.CLOUD, t.foot.add(0, .8, 0), 1.3);
    }

    private static void slice(SiegeTower t) {
        var foes = level(t, t.foot, t.range());
        t.pace = Math.clamp(t.pace + (foes.isEmpty() ? -.012f : .018f), 0, 1);
        if (t.pace < .15f || t.age % t.pause() != 0) return;
        for (var f : foes) {
            harm(t, f, t.power() * t.pace, Harm.PLAIN);
            puff(t, ParticleTypes.CRIT, SpellKit.chest(f.mob), 3, .3);
        }
        if (!foes.isEmpty() && t.age % (t.pause() * 2) == 0)
            sound(t, SoundEvents.PLAYER_ATTACK_SWEEP, .8, .8 + t.pace * .9);
    }

    private static void bowl(SiegeTower t) {
        if (!t.ready(true)) return;
        Vec3 from = t.muzzle(), to = t.mark.mob.position();
        Vec3 dir = SpellKit.flat(to.add(t.mark.mob.getDeltaMovement().scale(from.distanceTo(to) / .8))
                .subtract(from));
        var s = new SiegeShot(t, "castle_ball", 1.15, from, dir.scale(.85));
        s.rolls = true;
        s.gravity = .05;
        s.bounces = 4;
        s.pierce = 6;
        s.reach = .7;
        s.life = 80;
        s.hit = (q, f) -> {
            harm(t, f, t.power(), Harm.PLAIN);
            f.shove(q.at.subtract(q.v), .8, .3);
            // Off one, toward the next: a new way every time.
            double a = (t.siege.level.getRandom().nextDouble() - .5) * 1.8;
            q.v = new Vec3(q.v.x * Math.cos(a) - q.v.z * Math.sin(a), 0, q.v.x * Math.sin(a) + q.v.z * Math.cos(a));
            q.struck.clear();
            q.struck.add(f);
            SpellKit.sound(t.siege.level, q.at, SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 1.4f, .7f);
        };
        sound(t, SoundEvents.PISTON_EXTEND, 1.1, .6);
    }

    private static void popper(SiegeTower t) {
        if (!t.ready(true)) return;
        var random = t.siege.level.getRandom();
        Vec3 m = t.muzzle();
        for (int i = 0; i < 12; i++)
            t.siege.level.sendParticles(
                    dust(new int[] {0xFF5A6E, 0xFFD84A, 0x5AD1FF, 0x8BE36A}[i % 4], 1.1),
                    m.x,
                    m.y,
                    m.z,
                    1,
                    .25,
                    .25,
                    .25,
                    0);
        sound(t, SoundEvents.FIREWORK_ROCKET_BLAST, 1, 1 + random.nextFloat() * .5);
        switch (random.nextInt(6)) {
            case 0 -> {
                var s = shot(t, "castle_missile_shot", .85, 1);
                follow(s, t.mark, .3);
                s.trail = ARCANE;
                s.hit = (q, f) -> harm(t, f, t.power(), Harm.PLAIN);
            }
            case 1 -> {
                var s = shot(t, "castle_arrow", 1, 2.3);
                s.pierce = 2;
                s.hit = (q, f) -> pierced(t, f, t.power());
            }
            case 2 -> fireball(t, .75, 2.2, t.power() * .8, .2);
            case 3 -> chain(t, m, t.mark, 3, t.power() * .8, .9, 6, 0);
            case 4 -> {
                var s = shot(t, "castle_striker_shot", 1.1, 3);
                s.trail = dust(0xFF7AE0, 1.2);
                s.hit = (q, f) -> harm(t, f, t.power() * 2.2, Harm.PLAIN);
            }
            default -> venom(t, t.mark, 2.4, t.power() * .7);
        }
    }

    // ---------------------------------------------------------------- traps

    private static void trap(SiegeTower t) {
        if (t.wait > 0) {
            t.wait--;
            return;
        }
        var level = t.siege.level;
        if (t.age % 14 == 0)
            puff(
                    t,
                    switch (t.kind) {
                        case MINE, INFERNO -> EMBER;
                        case GAS -> VENOM;
                        case DARKNESS -> GLOOM;
                        case OIL -> TAR;
                        default -> SPARK;
                    },
                    t.foot.add(0, .35, 0),
                    2,
                    .25);
        if (level(t, t.foot, 1.7).stream().noneMatch(SiegeFoe::target)) return;
        t.wait = t.pause();
        double r = t.range(), power = t.power();
        Vec3 at = t.foot;
        switch (t.kind) {
            case MINE -> burst(t, at, r, power, Harm.FIRE, .5);
            case GAS -> {
                for (var f : level(t, at, r)) f.afflict(Ill.STUN, 80 + 20 * t.rank);
                t.siege.during(90, k -> {
                    if (k % 2 == 0) spread(t, k % 4 == 0 ? VENOM : dust(0xC9E85A, 2.2), at.add(0, .3, 0), r, 7);
                    // Whoever walks in later is caught too.
                    if (k % 10 == 0) for (var f : level(t, at, r)) f.afflict(Ill.STUN, 30);
                });
                sound(t, SoundEvents.PUFFER_FISH_BLOW_OUT, 1.4, .6);
            }
            case INFERNO -> {
                burst(t, at, r, power, Harm.FIRE, 0);
                burn(t, at, r, 110, power);
                sound(t, SoundEvents.FIRECHARGE_USE, 1.2, .7);
            }
            case DARKNESS -> {
                for (var f : level(t, at, r)) f.afflict(Ill.BLIND, 130 + 30 * t.rank);
                puff(t, GLOOM, at.add(0, 1, 0), 90, r * .4);
                puff(t, ParticleTypes.SQUID_INK, at.add(0, .8, 0), 40, r * .35);
                sound(t, SoundEvents.ILLUSIONER_CAST_SPELL, 1.2, .5);
            }
            case SPIKE_TRAP -> {
                for (var f : nearest(level(t, at, r), at, 3)) {
                    Vec3 p = f.mob.position();
                    var spike = t.piece("castle_spike", p);
                    if (spike != null) {
                        SpellKit.poseFromBase(spike, t.facing(), 1.2f, .1f, 0);
                        Scheduler.later(1, () -> SpellKit.poseFromBase(spike, t.facing(), 1.2f, 2.4f, 3));
                        Scheduler.later(12, () -> SpellKit.poseFromBase(spike, t.facing(), 1.2f, .05f, 5));
                        SpellKit.dropLater(spike, 18);
                    }
                    harm(t, f, power, Harm.SPARK);
                    puff(t, SPARK, SpellKit.chest(f.mob), 16, .3);
                }
                sound(t, SoundEvents.TRIDENT_HIT, 1.3, .7);
            }
            default -> {
                for (var f : level(t, at, r)) {
                    harm(t, f, power, Harm.PLAIN);
                    f.afflict(Ill.OIL, 200);
                }
                puff(t, TAR, at.add(0, .6, 0), 60, r * .4);
                puff(t, ParticleTypes.SQUID_INK, at.add(0, .3, 0), 14, r * .35);
                sound(t, SoundEvents.HONEY_BLOCK_BREAK, 1.4, .5);
            }
        }
        t.wear(1);
    }

    // ---------------------------------------------------------------- auras

    private static void aura(SiegeTower t) {
        double r = t.range();
        if (t.kind == Kind.HEALING) {
            if (t.age % 5 == 0) spread(t, t.age % 10 == 0 ? HOLY : ParticleTypes.HAPPY_VILLAGER, t.foot, r, 1);
            if (t.age % t.pause() != 0) return;
            for (var p : t.siege.players())
                if (p.isAlive() && p.position().distanceTo(t.foot) < r && p.getHealth() < p.getMaxHealth()) {
                    p.heal((float) t.power());
                    t.dealt += t.power();
                    puff(t, ParticleTypes.HEART, p.position().add(0, 2, 0), 1, .3);
                    if (t.siege.fighting()) t.wear(1.2);
                }
            return;
        }
        if (t.age % 5 == 0)
            spread(
                    t,
                    switch (t.kind) {
                        case ENSNARE -> VENOM;
                        case ELECTRIC -> ParticleTypes.ELECTRIC_SPARK;
                        case DRAIN -> GLOOM;
                        default -> RAGE;
                    },
                    t.foot,
                    r,
                    3);
        if (t.age % t.pause() != 0) return;
        var foes = level(t, t.foot, r);
        if (foes.isEmpty()) return;
        for (var f : foes)
            switch (t.kind) {
                case ENSNARE -> {
                    f.slow(25, t.rank);
                    f.afflict(Ill.NUMB, 25);
                }
                case ELECTRIC -> {
                    harm(t, f, t.power(), Harm.SPARK);
                    if (t.siege.level.getRandom().nextInt(3) == 0)
                        StormSpells.bolt(t.siege.level, t.foot.add(0, 1.4 * t.size(), 0), SpellKit.chest(f.mob));
                }
                case DRAIN -> f.afflict(Ill.WEAK, 25);
                default -> {
                    if (!f.has(Ill.RAGE) && t.siege.level.getRandom().nextFloat() < .22f + .1f * t.rank)
                        f.afflict(Ill.RAGE, 120);
                }
            }
        if (t.kind == Kind.ELECTRIC) sound(t, SoundEvents.BEE_LOOP, .3, 2);
        t.wear(.32 * Math.min(8, foes.size()) * t.pause() / 20.0);
    }

    // ---------------------------------------------------------------- beams

    /** Everyone touching the line between its posts. */
    private static List<SiegeFoe> crossing(SiegeTower t, double wide) {
        Vec3 a = t.foot, b = Vec3.atBottomCenterOf(t.end);
        return t.siege.foes.stream()
                .filter(f -> f.target()
                        && Math.abs(f.mob.getY() - a.y) < 2.2
                        && SpellKit.distToSegment(
                                        f.mob.position().multiply(1, 0, 1), a.multiply(1, 0, 1), b.multiply(1, 0, 1))
                                < wide + f.mob.getBbWidth() * .5)
                .toList();
    }

    private static void beam(SiegeTower t) {
        if (t.wait > 0) t.wait--;
        Vec3 a = t.foot, b = Vec3.atBottomCenterOf(t.end);
        switch (t.kind) {
            case PROTON -> {
                if (t.age % t.pause() != 0) return;
                var foes = crossing(t, .7);
                for (var f : foes) {
                    harm(t, f, t.power(), Harm.PLAIN);
                    puff(t, dust(0x7CFFF2, 1), SpellKit.chest(f.mob), 5, .25);
                }
                if (foes.isEmpty()) return;
                t.wear(.45 * foes.size());
                SpellKit.sound(t.siege.level, t.middle(), SoundEvents.BEACON_AMBIENT, .8f, 2);
            }
            case SHOCK -> {
                if (t.wait > 0 || crossing(t, .6).isEmpty()) return;
                t.wait = t.pause();
                SpellKit.sound(t.siege.level, t.middle(), SoundEvents.LEVER_CLICK, 1, 1.6f);
                Scheduler.later(9, () -> {
                    if (t.gone || t.spent()) return;
                    Vec3 up = new Vec3(0, .9, 0);
                    for (int i = 0; i < 3; i++) StormSpells.bolt(t.siege.level, a.add(up), b.add(up));
                    for (var f : crossing(t, 1.7)) {
                        harm(t, f, t.power(), Harm.SPARK);
                        f.afflict(Ill.STUN, 70);
                        puff(t, SPARK, SpellKit.chest(f.mob), 14, .35);
                    }
                    SpellKit.sound(t.siege.level, t.middle(), SoundEvents.TRIDENT_THUNDER.value(), .6f, 1.4f);
                    t.wear(1);
                });
            }
            case WEB_WALL -> {
                if (t.age % t.pause() != 0) return;
                for (var f : crossing(t, .8)) {
                    if (!f.has(Ill.SOFT)) puff(t, ParticleTypes.ITEM_COBWEB, SpellKit.chest(f.mob), 8, .3);
                    f.slow(80, 1 + t.rank);
                    f.afflict(Ill.SOFT, 100);
                }
            }
            case REFLECT -> {
                for (var arrow : t.siege.level.getEntitiesOfClass(
                        net.minecraft.world.entity.projectile.arrow.AbstractArrow.class,
                        new net.minecraft.world.phys.AABB(a, b).inflate(1.5, 2.5, 1.5),
                        e -> e.getOwner() instanceof net.minecraft.world.entity.Mob m && Monsters.isMonster(m))) {
                    Vec3 p = arrow.position(), n = p.add(arrow.getDeltaMovement());
                    if (p.y - a.y > 2.3 || !crosses(p, n, a, b)) continue;
                    var foe = t.siege.of((net.minecraft.world.entity.Mob) arrow.getOwner());
                    arrow.discard();
                    if (foe != null) reflect(t, p, foe);
                }
            }
            default -> {}
        }
    }

    /** Whether the way from p to q passes between a beam's posts, seen from above. */
    static boolean crosses(Vec3 p, Vec3 q, Vec3 a, Vec3 b) {
        return side(p, a, b) != side(q, a, b) && side(a, p, q) != side(b, p, q);
    }

    private static boolean side(Vec3 p, Vec3 a, Vec3 b) {
        return (b.x - a.x) * (p.z - a.z) - (b.z - a.z) * (p.x - a.x) > 0;
    }

    /** A Reflection Beam between an archer and its mark, that still has strength. */
    static SiegeTower mirror(Siege siege, Vec3 from, Vec3 to) {
        for (var t : siege.towers)
            if (t.kind == Kind.REFLECT
                    && !t.spent()
                    && Math.abs(from.y - t.foot.y) < 3
                    && crosses(from, to, t.foot, Vec3.atBottomCenterOf(t.end))) return t;
        return null;
    }

    static void reflect(SiegeTower t, Vec3 at, SiegeFoe archer) {
        t.wear(10);
        if (!archer.target()) return;
        var s = new SiegeShot(
                t,
                "castle_arrow",
                1,
                at,
                SpellKit.chest(archer.mob).subtract(at).normalize().scale(1.8));
        s.ghostly = true;
        follow(s, archer, .5);
        s.trail = RIME;
        s.hit = (q, f) -> pierced(t, f, t.power());
        puff(t, RIME, at, 12, .2);
        SpellKit.sound(t.siege.level, at, SoundEvents.SHIELD_BLOCK.value(), .8f, 1.6f);
    }

    // ---------------------------------------------------------------- being struck

    /** What a wall does to whoever strikes it. */
    static void struck(SiegeTower t, SiegeFoe foe) {
        switch (t.kind) {
            case SPIKES -> {
                harm(t, foe, t.power(), Harm.PLAIN);
                puff(t, ParticleTypes.CRIT, SpellKit.chest(foe.mob), 6, .2);
            }
            case MAGIC_WALL -> {
                foe.slow(50, t.rank);
                foe.afflict(Ill.NUMB, 50);
                puff(t, ARCANE, SpellKit.chest(foe.mob), 8, .3);
            }
            case BULWARK -> {
                harm(t, foe, t.power(), Harm.PLAIN);
                puff(t, HOLY, SpellKit.chest(foe.mob), 10, .3);
                if (t.second == 0) {
                    t.second = 20;
                    mendNear(t, 6, .03, 1);
                }
            }
            default -> {}
        }
    }

    // ---------------------------------------------------------------- presents

    /** Opens a Jester's present where it stood. */
    static void unwrap(SiegeTower t) {
        var siege = t.siege;
        var level = siege.level;
        var random = level.getRandom();
        int big = (int) t.kind.power;
        Vec3 c = t.foot.add(0, .8, 0);
        for (int i = 0; i < 40; i++)
            level.sendParticles(
                    dust(new int[] {0xFF5A6E, 0xFFD84A, 0x5AD1FF, 0x8BE36A}[i % 4], 1.4),
                    c.x,
                    c.y,
                    c.z,
                    1,
                    .6,
                    .6,
                    .6,
                    0);
        level.sendParticles(ParticleTypes.FIREWORK, c.x, c.y, c.z, 20, .2, .2, .2, .12);
        SpellKit.sound(level, c, SoundEvents.FIREWORK_ROCKET_TWINKLE, 1.4f, 1);
        double luck = random.nextDouble();
        if (luck < .5) {
            var pool = java.util.Arrays.stream(Kind.values())
                    .filter(k -> k.shape == Shape.BODY
                            && !k.present()
                            && k.hero != SiegeTower.Hero.CASTLE
                            && k.cost >= t.kind.cost
                            && k.cost <= t.kind.cost * 2.6)
                    .toList();
            var kind = pool.get(random.nextInt(pool.size()));
            siege.stand(kind, t.at, t.yaw, null);
            siege.tell("The present held a " + kind.label + "!", net.minecraft.ChatFormatting.GOLD);
        } else if (luck < .72) {
            siege.loot.gems(c, (int) (t.kind.cost * (1.2 + random.nextDouble())), 8);
            siege.tell("The present was full of Light!", net.minecraft.ChatFormatting.AQUA);
        } else if (luck < .86) {
            for (int i = 0; i < 1 + big / 2; i++) siege.loot.drop(c, big);
            siege.tell("The present held loot!", net.minecraft.ChatFormatting.GOLD);
        } else {
            for (int i = 0; i < 1 + big; i++)
                SiegeFoe.arrive(siege, big == 4 && i == 0 ? SiegeFoe.Kind.OGRE : SiegeFoe.Kind.RUNNER, t.foot);
            siege.tell("The present was full of monsters!", net.minecraft.ChatFormatting.RED);
        }
    }
}
