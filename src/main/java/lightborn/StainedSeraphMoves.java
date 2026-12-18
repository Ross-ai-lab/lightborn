package lightborn;

import static lightborn.BossAbilities.area;
import static lightborn.BossAbilities.hit;
import static lightborn.BossAbilities.later;
import static lightborn.BossAbilities.sound;

import java.util.HashSet;
import java.util.UUID;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * The Stained Seraph, gothic cathedral-glass roamer: Prism Fan (five jewel-colored beam lanes fanning from her wings),
 * Cathedral Rain (six tall stained-glass shards plunging from overhead), and Sanctum Ring (an inward-closing ring with
 * safe glowing gaps).
 */
final class StainedSeraphMoves {
    private StainedSeraphMoves() {}

    private static final DustParticleOptions[] PRISM = {
        new DustParticleOptions(0xFF4F7E, 1.8f), // ruby
        new DustParticleOptions(0x52C2FF, 1.8f), // sapphire
        new DustParticleOptions(0x52F2A8, 1.8f), // emerald
        new DustParticleOptions(0xFFD652, 1.8f), // amber
        new DustParticleOptions(0xC278FF, 1.8f), // amethyst
    };
    private static final DustParticleOptions GOLD = new DustParticleOptions(0xFFF0B0, 1.7f);

    static void cast(int move, ServerLevel level, Mob boss, ServerPlayer target) {
        switch (move) {
            case 0 -> prismFan(level, boss, target);
            case 1 -> cathedralRain(level, boss, target);
            default -> sanctumRing(level, boss);
        }
    }

    private static Vec3 flatDir(Mob boss, ServerPlayer target) {
        Vec3 d = target.position().subtract(boss.position()).multiply(1, 0, 1);
        return d.lengthSqr() < .01 ? new Vec3(1, 0, 0) : d.normalize();
    }

    private static void brace(Mob boss, int ticks) {
        boss.getNavigation().stop();
        boss.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ticks, 8, false, false));
    }

    /** Prism Fan: five jewel-colored beams fan out across the ground; stand between the colors. */
    private static void prismFan(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 40);
        Vec3 from = boss.position();
        Vec3 dir = flatDir(boss, target);
        double base = Math.atan2(dir.z, dir.x), len = 17.0;
        boss.setYRot((float) Math.toDegrees(Math.atan2(-dir.x, dir.z)));
        boss.setYBodyRot(boss.getYRot());
        sound(level, from, SoundEvents.AMETHYST_BLOCK_CHIME);
        for (int t = 0; t < 22; t += 4)
            later(level, boss, t + 1, () -> {
                for (int i = 0; i < 5; i++) {
                    double a = base + (i - 2) * .32;
                    SpellKit.line(
                            level,
                            from.add(0, .2, 0),
                            from.add(Math.cos(a) * len, .2, Math.sin(a) * len),
                            PRISM[i],
                            .65);
                }
            });
        later(level, boss, 17, () -> boss.swingForAttack(InteractionHand.MAIN_HAND));
        later(level, boss, 24, () -> {
            sound(level, from, SoundEvents.GLASS_BREAK);
            sound(level, from, SoundEvents.BEACON_ACTIVATE);
            var struck = new HashSet<UUID>();
            for (int i = 0; i < 5; i++) {
                double a = base + (i - 2) * .32;
                Vec3 tip = from.add(Math.cos(a) * len, 1.0, Math.sin(a) * len);
                SpellKit.line(level, from.add(0, 1.2, 0), tip, PRISM[i], .4);
                level.sendParticles(ParticleTypes.END_ROD, tip.x, tip.y, tip.z, 10, .3, .4, .3, .08);
                area(level, from, len + 1, p -> {
                    if (struck.contains(p.getUUID())) return;
                    if (SpellKit.distToSegment(p.position(), from, tip) < 1.1 && hit(level, boss, p, 7)) {
                        struck.add(p.getUUID());
                        p.addEffect(new MobEffectInstance(MobEffects.GLOWING, 80, 0, false, true), boss);
                        p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 50, 0, false, true), boss);
                    }
                });
            }
        });
    }

    /** Cathedral Rain: six tall stained-glass prism spears hover above marked circles, then plunge down. */
    private static void cathedralRain(ServerLevel level, Mob boss, ServerPlayer target) {
        brace(boss, 34);
        sound(level, boss.position(), SoundEvents.AMETHYST_BLOCK_RESONATE);
        later(level, boss, 16, () -> boss.swingForAttack(InteractionHand.MAIN_HAND));
        var rng = level.getRandom();
        for (int k = 0; k < 6; k++) {
            double a = k * (Math.PI * 2 / 6) + rng.nextDouble() * .35;
            double r = k == 0 ? 0 : 2.6 + rng.nextDouble() * 3.8;
            Vec3 aim = target.position().add(Math.cos(a) * r, 0, Math.sin(a) * r);
            var spot = SpellKit.standing(level, aim);
            Vec3 c = spot != null ? Vec3.atBottomCenterOf(spot) : aim;
            DustParticleOptions col = PRISM[k % PRISM.length];
            int delay = 22 + k * 4;
            for (int t = 0; t < delay; t += 4)
                later(level, boss, t + 1, () -> Bosses.ring(level, c.add(0, .14, 0), 2.1, col, 18));
            var shard = SpellKit.effectItem(level, c.add(0, 9.5, 0), Items.AMETHYST_SHARD, "stained_shard");
            if (shard != null) {
                SpellKit.poseItem(shard, new Quaternionf(), 0, 0, 0);
                for (int t = 1; t <= delay; t++) {
                    int tick = t;
                    Scheduler.later(t, () -> {
                        if (shard.isRemoved()) return;
                        float drop = tick < delay - 6 ? 0f : (tick - (delay - 6)) / 6f;
                        double y = c.y + 9.5 * (1 - drop * drop) + 1.4;
                        shard.setPos(c.x, y, c.z);
                        SpellKit.poseItem(shard, new Quaternionf().rotationY(tick * .18f), 1.4f, 3.0f, 1.4f);
                    });
                }
                SpellKit.dropLater(shard, delay + 4);
            }
            later(level, boss, delay, () -> {
                sound(level, c, SoundEvents.GLASS_BREAK);
                level.sendParticles(col, c.x, c.y + .7, c.z, 26, .65, .7, .65, 0);
                level.sendParticles(ParticleTypes.END_ROD, c.x, c.y + 1.0, c.z, 16, .5, .8, .5, .12);
                area(level, c, 2.2, p -> hit(level, boss, p, 7));
            });
        }
    }

    /** Sanctum Ring: a stained-glass halo closes inward from 12 to 3.5 blocks, leaving one wide golden safe arc. */
    private static void sanctumRing(ServerLevel level, Mob boss) {
        brace(boss, 56);
        Vec3 c = boss.position();
        double safeAngle = level.getRandom().nextDouble() * Math.PI * 2;
        sound(level, c, SoundEvents.BELL_RESONATE);
        later(level, boss, 36, () -> boss.swingForAttack(InteractionHand.MAIN_HAND));
        var struck = new HashSet<UUID>();
        for (int t = 0; t <= 42; t++) {
            int tick = t;
            later(level, boss, t, () -> {
                double r = 12.0 - 8.5 * (tick / 42.0);
                for (int i = 0; i < 36; i++) {
                    double a = i * (Math.PI * 2 / 36);
                    double diff = Math.abs(Math.atan2(Math.sin(a - safeAngle), Math.cos(a - safeAngle)));
                    if (diff < .42) {
                        if (tick % 4 == 0)
                            level.sendParticles(
                                    GOLD, c.x + Math.cos(a) * r, c.y + .2, c.z + Math.sin(a) * r, 1, 0, 0, 0, 0);
                        continue;
                    }
                    level.sendParticles(
                            PRISM[i % PRISM.length],
                            c.x + Math.cos(a) * r,
                            c.y + .45,
                            c.z + Math.sin(a) * r,
                            1,
                            0,
                            0,
                            0,
                            0);
                }
                if (tick >= 12) {
                    area(level, c, r + .8, p -> {
                        Vec3 rel = p.position().subtract(c).multiply(1, 0, 1);
                        double d = rel.length();
                        if (Math.abs(d - r) > .9 || !p.onGround()) return;
                        double ang = Math.atan2(rel.z, rel.x);
                        double diff = Math.abs(Math.atan2(Math.sin(ang - safeAngle), Math.cos(ang - safeAngle)));
                        if (diff < .42) return;
                        if (struck.add(p.getUUID())) hit(level, boss, p, 8);
                    });
                }
                if (tick == 42) {
                    sound(level, c, SoundEvents.AMETHYST_CLUSTER_BREAK);
                    level.sendParticles(ParticleTypes.END_ROD, c.x, c.y + 1.2, c.z, 40, 2, .8, 2, .12);
                }
            });
        }
    }
}
