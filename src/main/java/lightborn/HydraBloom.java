package lightborn;

import static lightborn.SpellUpgrades.Stat.COUNT;
import static lightborn.SpellUpgrades.Stat.DURATION;
import static lightborn.SpellUpgrades.Stat.REACH;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * Hydra Bloom (Nature, Rare, 2026-12-22). A bulb splits the ground and puts up three snapping flower heads on long
 * necks, each spitting at the nearest monster. As with the old beast, every death feeds it: another head grows, up to six.
 */
final class HydraBloom extends SpellShow {
    static final int GROW = 12, LIFE = 160, SPIT = 20, HEADS = 3, MOST = 6;
    static final double RANGE = 14;

    private static final class Head {
        final Display.ItemDisplay bud;
        final Display.ItemDisplay[] neck = new Display.ItemDisplay[3];
        final int born;
        Vec3 look = new Vec3(0, 0, 1), at = Vec3.ZERO;
        int spat;

        Head(Display.ItemDisplay bud, int born) {
            this.bud = bud;
            this.born = born;
        }
    }

    private static final class Glob {
        final Display.ItemDisplay model;
        final LivingEntity prey;
        Vec3 at;
        int life = 30;

        Glob(Display.ItemDisplay model, LivingEntity prey, Vec3 at) {
            this.model = model;
            this.prey = prey;
            this.at = at;
        }
    }

    private final Vec3 at;
    private final double range;
    private final int life, most;
    private final boolean venom, two, roots;
    private final Display.ItemDisplay bulb;
    private final List<Head> heads = new ArrayList<>();
    private final List<Glob> globs = new ArrayList<>();

    private HydraBloom(ServerPlayer p, Vec3 at, double dmg) {
        super(Spell.HYDRA_BLOOM, p, dmg);
        this.at = at;
        range = SpellUpgrades.scale(spell, REACH, RANGE);
        life = SpellUpgrades.scaleInt(spell, DURATION, LIFE);
        venom = perk("Venom Sacs");
        two = perk("Two for One");
        roots = perk("Deep Roots");
        bulb = piece("hydra_bulb", at);
        int first = SpellUpgrades.add(spell, COUNT, HEADS);
        most = MOST + first - HEADS;
        for (int i = 0; i < first; i++) sprout(i * 3);
    }

    static boolean cast(ServerPlayer p, double dmg) {
        Vec3 at = SpellKit.groundAim(p, 18);
        if (at == null) return false;
        var h = new HydraBloom(p, at, dmg);
        h.sound(at, SoundEvents.ROOTED_DIRT_BREAK, 1.8f, .6f);
        h.sound(at, SoundEvents.BONE_MEAL_USE, 1.4f, .6f);
        SpellKit.atFeet(p, dust(0x8BE05A, 1.4), ParticleTypes.HAPPY_VILLAGER, 10);
        return true;
    }

    /** How many heads it has now (tests). */
    int heads() {
        return heads.size();
    }

    private void sprout(int wait) {
        var h = new Head(piece("hydra_head", at), age + wait);
        for (int k = 0; k < 3; k++) h.neck[k] = piece("hydra_neck", at);
        h.spat = age + wait + GROW;
        heads.add(h);
    }

    @Override
    boolean step() {
        double left = age > life ? Math.max(0, 1 - (age - life) / 12.0) : 1;
        double breathe = 1 + Math.sin(age * .14) * .05;
        put(
                bulb,
                at.add(0, .5 * left, 0),
                new Quaternionf().rotationY(.4f),
                1.7 * spring(age / 9.0) * left * breathe,
                1.7 * spring(age / 9.0) * left / breathe,
                1.7 * spring(age / 9.0) * left * breathe);
        if (age < 10)
            puff(
                    new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ROOTED_DIRT.defaultBlockState()),
                    at.add(0, .2, 0),
                    12,
                    .6,
                    .1,
                    .6,
                    .1);
        var prey = left < 1 ? List.<LivingEntity>of() : monsters(at.add(0, 1, 0), range);
        for (int i = 0; i < heads.size(); i++) pose(i, prey, left);
        globs.removeIf(g -> !fly(g));
        if (roots && age % 10 == 0 && left == 1)
            for (var e : near(at, 4)) {
                Perks.root(e, owner, 15);
                puff(
                        new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MANGROVE_ROOTS.defaultBlockState()),
                        e.position().add(0, .2, 0),
                        5,
                        .3,
                        .1,
                        .3,
                        0);
            }
        if (age == life) sound(at, SoundEvents.AZALEA_LEAVES_BREAK, 1.4f, .6f);
        return age < life + 14;
    }

    private void pose(int i, List<LivingEntity> prey, double left) {
        var h = heads.get(i);
        double up = spring((age - h.born) / (double) GROW) * left;
        if (age < h.born) return;
        double a = i * Math.PI * 2 / Math.max(3, heads.size()) + Math.sin(age * .04) * .3, sway = age * .11 + i * 2.1;
        LivingEntity target = prey.isEmpty() ? null : prey.get(i % Math.min(prey.size(), 3));
        Vec3 want = target == null
                ? round(a).add(0, Math.sin(sway) * .3, 0)
                : SpellKit.chest(target).subtract(h.at).normalize();
        h.look = h.look.scale(.7).add(want.scale(.3)).normalize();
        int since = age - h.spat;
        // It draws back, then snaps forward as it spits.
        double jab = target == null
                ? 0
                : since > SPIT - 6
                        ? -.45 * (since - SPIT + 6) / 6.0
                        : since < 4 && h.spat > h.born + GROW ? .6 * (1 - since / 4.0) : 0;
        Vec3 top = at.add(round(a).scale(1.05 + .12 * heads.size() + Math.sin(sway) * .16))
                .add(0, 1.9 + (i % 2) * .55 + Math.sin(sway * 1.3) * .14, 0)
                .add(h.look.scale(jab));
        Vec3 root = at.add(0, .7, 0);
        top = root.add(top.subtract(root).scale(Math.max(.03, up)));
        Vec3 bow = root.lerp(top, .5).add(round(a).scale(.5 * up));
        Vec3 last = root;
        for (int k = 0; k < 3; k++) {
            double t = (k + 1) / 3.0;
            Vec3 q = root.scale((1 - t) * (1 - t))
                    .add(bow.scale(2 * t * (1 - t)))
                    .add(top.scale(t * t));
            SpellKit.span(
                    h.neck[k],
                    last,
                    q.add(q.subtract(last).scale(.12)),
                    (float) ((.62 - k * .09) * Math.max(.05, up)),
                    i);
            last = q;
        }
        h.at = top;
        double gape = since < 4 || since > SPIT - 5 ? 1.16 : 1;
        put(h.bud, top.add(h.look.scale(.22)), facing(h.look), 1.35 * up, 1.35 * up * gape, 1.35 * up);
        if (target != null && since >= SPIT && up > .95) {
            h.spat = age;
            globs.add(new Glob(piece("hydra_glob", top), target, top.add(h.look.scale(.6))));
            sound(top, SoundEvents.LLAMA_SPIT, 1f, .7f + i * .08f);
        }
    }

    private boolean fly(Glob g) {
        Vec3 to = SpellKit.chest(g.prey).subtract(g.at);
        if (--g.life < 0 || g.prey.isRemoved()) {
            drop(g.model);
            return false;
        }
        double step = 1.15;
        if (to.length() > step) {
            g.at = g.at.add(to.normalize().scale(step));
            put(g.model, g.at, facing(to).rotateZ(age * .5f), .62, .62, .85);
            puff(dust(0x9BE84A, 1.1), g.at, 2, .06, .06, .06, 0);
            return true;
        }
        boolean lived = g.prey.isAlive();
        if (lived) {
            if (venom) g.prey.addEffect(new MobEffectInstance(MobEffects.POISON, 80, 1), owner);
            hit(g.prey, dmg);
        }
        puff(dust(0x9BE84A, 1.5), g.at, 12, .25, .25, .25, 0);
        puff(ParticleTypes.ITEM_SLIME, g.at, 6, .2, .2, .2, .05);
        sound(g.at, SoundEvents.SLIME_BLOCK_BREAK, .7f, 1.4f);
        drop(g.model);
        if (lived && !g.prey.isAlive())
            for (int n = 0; n < (two ? 2 : 1) && heads.size() < most; n++) {
                sprout(n * 3);
                sound(at, SoundEvents.BIG_DRIPLEAF_TILT_UP, 1.6f, .6f);
                puff(ParticleTypes.HAPPY_VILLAGER, at.add(0, 1.4, 0), 14, .6, .6, .6, 0);
            }
        return false;
    }
}
