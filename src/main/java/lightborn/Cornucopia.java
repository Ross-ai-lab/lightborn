package lightborn;

import static lightborn.SpellUpgrades.Stat.AREA;
import static lightborn.SpellUpgrades.Stat.COUNT;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.phys.Vec3;

/**
 * Cornucopia (Work, Uncommon, 2026-12-22). The horn of plenty tips over in front of you and pours out a meal, no two
 * things alike, and the crops round it ripen as it pours.
 */
final class Cornucopia extends SpellShow {
    static final int TIP = 14, EVERY = 4, FOODS = 8, RIPEN = 4;
    static final List<Item> TABLE = List.of(
            Items.BREAD,
            Items.APPLE,
            Items.CARROT,
            Items.MELON_SLICE,
            Items.SWEET_BERRIES,
            Items.BEETROOT,
            Items.COOKIE,
            Items.GLOW_BERRIES,
            Items.POTATO,
            Items.HONEY_BOTTLE);
    static final List<Item> OVEN = List.of(
            Items.COOKED_BEEF,
            Items.PUMPKIN_PIE,
            Items.BAKED_POTATO,
            Items.COOKED_CHICKEN,
            Items.BREAD,
            Items.COOKED_PORKCHOP,
            Items.COOKED_SALMON,
            Items.GOLDEN_CARROT,
            Items.COOKED_MUTTON,
            Items.COOKIE);

    private final Vec3 at, dir;
    private final int foods, first;
    private final double area;
    private final boolean oven, ripe, golden, feast, gift;
    private final Display.ItemDisplay horn;
    private int poured;

    private Cornucopia(ServerPlayer p) {
        super(Spell.CORNUCOPIA, p, 0);
        dir = ahead(p);
        at = p.position().add(dir.scale(3.6)).add(0, 1.5, 0);
        foods = SpellUpgrades.add(spell, COUNT, FOODS);
        area = SpellUpgrades.scale(spell, AREA, RIPEN);
        oven = perk("Warm From the Oven");
        ripe = perk("High Summer");
        golden = perk("Golden Apple");
        feast = perk("Feast Day");
        gift = perk("Shared Table");
        first = level.getRandom().nextInt(TABLE.size());
        horn = piece("cornucopia", at);
    }

    static boolean cast(ServerPlayer p) {
        var c = new Cornucopia(p);
        c.sound(c.at, SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(0).value(), .8f, 1.3f);
        SpellKit.atFeet(p, dust(0xF0C04A, 1.4), ParticleTypes.HAPPY_VILLAGER, 12);
        return true;
    }

    @Override
    boolean step() {
        int done = TIP + foods * EVERY;
        double size = 1.45 * spring(age / 10.0) * (age > done + 10 ? Math.max(0, 1 - (age - done - 10) / 8.0) : 1);
        double tip = .75 * smooth((age - 6) / 8.0), shake = poured > 0 && age < done ? Math.sin(age * 1.7) * .06 : 0;
        Vec3 side = right(dir);
        // The mouth points across the caster's view, so the caster sees the horn's whole curve.
        Vec3 mouth = side.scale(Math.cos(tip)).add(0, -Math.sin(tip), 0);
        put(horn, at.add(0, Math.sin(age * .12) * .06, 0), facing(mouth).rotateZ((float) shake), size);
        if (age >= TIP && age < done && (age - TIP) % EVERY == 0) pour(mouth);
        if (age % 3 == 0) puff(dust(0xFFE08A, 1.2), at.add(mouth.scale(.9)), 4, .25, .2, .25, 0);
        if (age == TIP) ripen();
        if (age == done + 4 && (feast || gift)) feed();
        return age < done + 20;
    }

    private void pour(Vec3 mouth) {
        var table = oven ? OVEN : TABLE;
        var stack =
                new ItemStack(golden && poured == 0 ? Items.GOLDEN_APPLE : table.get((first + poured) % table.size()));
        poured++;
        Vec3 from = at.add(mouth.scale(1));
        var food = new ItemEntity(level, from.x, from.y, from.z, stack);
        food.setDeltaMovement(mouth.multiply(1, 0, 1)
                .scale(.12)
                .add(random(.12), .16, random(.12))
                .subtract(dir.scale(.12)));
        food.setPickUpDelay(12);
        level.addFreshEntity(food);
        puff(
                new ItemParticleOption(
                        ParticleTypes.ITEM, net.minecraft.world.item.ItemStackTemplate.fromNonEmptyStack(stack)),
                from,
                5,
                .1,
                .1,
                .1,
                .06);
        sound(from, SoundEvents.CHICKEN_EGG, .8f, .8f + poured * .06f);
    }

    /** Crops within reach gain two stages, or all of them under High Summer. */
    private void ripen() {
        int grown = 0;
        int r = (int) Math.round(area);
        BlockPos c = BlockPos.containing(at);
        for (BlockPos pos : BlockPos.betweenClosed(c.offset(-r, -3, -r), c.offset(r, 1, r))) {
            var state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof CropBlock crop) || crop.isMaxAge(state) || !level.mayInteract(owner, pos))
                continue;
            if (!SeasonCompat.allows(level, pos, state)) continue;
            int stage = ripe ? crop.getMaxAge() : Math.min(crop.getMaxAge(), crop.getAge(state) + 2);
            level.setBlock(pos.immutable(), crop.getStateForAge(stage), Block.UPDATE_CLIENTS);
            puff(ParticleTypes.HAPPY_VILLAGER, Vec3.atCenterOf(pos), 5, .3, .3, .3, 0);
            grown++;
        }
        if (grown > 0) sound(at, SoundEvents.BONE_MEAL_USE, 1.4f, 1);
        Spells.ring(level, at.add(0, -1.5, 0), area, dust(0xA6E05A, 1.2));
    }

    private void feed() {
        for (var p : SpellKit.withFriends(owner, gift)) {
            if (feast) p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 0));
            p.getFoodData().eat(6, .6f);
            puff(ParticleTypes.HEART, p.position().add(0, 2, 0), 3, .3, .2, .3, 0);
        }
    }
}
