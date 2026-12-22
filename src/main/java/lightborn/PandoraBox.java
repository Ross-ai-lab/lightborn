package lightborn;

import static lightborn.SpellUpgrades.Stat.COUNT;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * Pandora's Box (Chaos, Legendary). A gold box sets itself down before you, rattles, and its lid flies up: five things
 * leap out, drawn from everything the world holds. Ordinary things all share one chance; strong ones ({@link #strong})
 * come out {@link #STRONG} of the time (owner, 2026-12-22: ten things at one chance for all gave "a ton of spells and op
 * gear just from 2 rolls").
 */
final class PandoraBox extends SpellShow {
    static final int OPEN = 14, EVERY = 5, ITEMS = 5;
    /** The chance that one thing out of the box is a strong one: about one box in five holds any. */
    static final double STRONG = .04;

    /** One thing in the air, trailing its own colour. */
    private record Gift(ItemEntity item, int born, int colour) {}

    private final Vec3 at, face;
    private final int items;
    private final boolean threes, fresh, magpie, hopeful, missing, special;
    private final Display.ItemDisplay box, lid, light;
    private final List<Gift> gifts = new ArrayList<>();
    private Display.ItemDisplay hope;
    private Vec3 hopeAt;
    private int given, shut;

    private PandoraBox(ServerPlayer p, Vec3 at) {
        super(Spell.PANDORA_BOX, p, 0);
        this.at = at;
        face = ahead(p).scale(-1);
        items = SpellUpgrades.add(spell, COUNT, ITEMS);
        threes = perk("In Threes");
        fresh = perk("Nothing Twice");
        magpie = perk("Magpie");
        hopeful = perk("Hope Remains");
        missing = perk("Missing Piece");
        special = perk("Something Special");
        box = piece("pandora_box", at);
        lid = piece("pandora_lid", at);
        light = piece("pandora_light", at);
    }

    static boolean cast(ServerPlayer p) {
        Collection.ensure(p);
        Vec3 spot = p.position().add(ahead(p).scale(2.8));
        var feet = SpellKit.standing(p.level(), spot.add(0, .5, 0));
        Vec3 at = feet == null ? p.position() : new Vec3(spot.x, feet.getY(), spot.z);
        var b = new PandoraBox(p, at);
        b.sound(at, SoundEvents.CHEST_LOCKED, 1.5f, .6f);
        SpellKit.atFeet(p, dust(0xE8C15A, 1.4), ParticleTypes.WITCH, 12);
        return true;
    }

    @Override
    boolean step() {
        double size = 1.6 * spring(age / 8.0), rattle = age > 5 && age < OPEN ? .11 * (age - 5) / 9 : 0;
        if (shut > 0) size *= Math.clamp(1 - (age - shut - 8) / 8.0, 0, 1);
        double open = age < OPEN
                ? 0
                : shut > 0
                        ? Math.max(0, 1.9 - (age - shut) * .5)
                        : Math.min(1.9, (age - OPEN + 1) * .7) + Math.sin(age * .4) * .05;
        // It hops a little as each thing leaves it.
        double kick = age >= OPEN && shut == 0 ? Math.max(0, 1 - (age - OPEN) % EVERY / 3.0) * .07 : 0;
        var turn = facing(face).rotateZ((float) (Math.sin(age * 2.4) * rattle)).rotateX((float)
                (Math.cos(age * 1.9) * rattle));
        Vec3 stand = at.add(0, size * .5 + kick, 0);
        put(box, stand, turn, size);
        // The lid turns on the box's back edge: its model's middle is that hinge.
        put(
                lid,
                stand.add(face.scale(-.38 * size)).add(0, .22 * size, 0),
                new Quaternionf(turn).rotateX((float) -open),
                size);
        double shine = open / 1.9;
        put(
                light,
                stand.add(0, (.3 + .9 * shine) * size, 0),
                new Quaternionf().rotationY(age * .08f),
                size * 1.1 * shine,
                size * 1.7 * shine,
                size * 1.1 * shine);
        if (age < OPEN && age % 3 == 0) sound(at, SoundEvents.CHEST_LOCKED, .8f, .8f + age * .06f);
        if (age == OPEN) {
            sound(at, SoundEvents.CHEST_OPEN, 1.8f, .6f);
            sound(at, SoundEvents.ILLUSIONER_MIRROR_MOVE, 1.4f, .6f);
            puff(ParticleTypes.WITCH, stand.add(0, 1, 0), 40, .5, .6, .5, .1);
        }
        if (age >= OPEN && given < items && (age - OPEN) % EVERY == 0) give(stand);
        gifts.removeIf(g -> !fly(g));
        int done = OPEN + items * EVERY;
        if (age == done + 4) {
            if (hopeful) {
                hope = piece("pandora_hope", stand);
                hopeAt = stand.add(0, .4, 0);
                sound(at, SoundEvents.AMETHYST_BLOCK_CHIME, 2f, 1.2f);
            } else close();
        }
        if (hope != null) hope(done);
        return shut == 0 || age - shut < 18 || !gifts.isEmpty();
    }

    // ---------------------------------------------------------------- what comes out

    private void give(Vec3 stand) {
        var stack = given == 0 && missing
                ? draw(s -> Collection.newForLight(owner, s))
                : given == 1 && special ? draw(s -> s.getRarity() != Rarity.COMMON) : draw(s -> true);
        given++;
        if (stack.isEmpty()) return;
        if (threes) stack.setCount(Math.min(3, stack.getMaxStackSize()));
        Vec3 from = stand.add(0, 1, 0);
        var item = new ItemEntity(level, from.x, from.y, from.z, stack);
        // Up and over toward whoever opened it, fanned out so they land apart.
        double fan = (given % 2 == 0 ? 1 : -1) * (.02 + given * .009);
        item.setDeltaMovement(face.scale(.05 + level.getRandom().nextDouble() * .06)
                .add(right(face).scale(fan))
                .add(0, .36 + random(.08), 0));
        item.setPickUpDelay(16);
        level.addFreshEntity(item);
        int colour = Mth.hsvToRgb((given * .137f) % 1, .55f, 1);
        gifts.add(new Gift(item, age, colour & 0xFFFFFF));
        puff(dust(colour & 0xFFFFFF, 1.8), from, 16, .25, .25, .25, 0);
        puff(ParticleTypes.WITCH, from, 8, .2, .2, .2, .05);
        sound(from, SoundEvents.ITEM_PICKUP, 1f, .5f + given * .06f);
        sound(from, SoundEvents.NOTE_BLOCK_CHIME.value(), 1.2f, .6f + given * .08f);
    }

    /**
     * What makes a player stronger by itself: gear, staffs, spell tomes, totems, enchanted books, netherite, and
     * whatever the game itself calls Rare or Epic (a nether star, a beacon, a boss's head).
     */
    static boolean strong(ItemStack s) {
        return s.getItem() instanceof TomeItem
                || s.getItem() instanceof StaffItem
                || s.isDamageableItem()
                || s.has(DataComponents.DEATH_PROTECTION)
                || s.has(DataComponents.STORED_ENCHANTMENTS)
                || !s.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY)
                        .modifiers()
                        .isEmpty()
                || s.getRarity() == Rarity.RARE
                || s.getRarity() == Rarity.EPIC
                || Collection.idOf(s.getItem()).contains("netherite");
    }

    /** One thing out of the pool; one with many forms (a potion) then picks one. */
    private ItemStack draw(Predicate<ItemStack> wanted) {
        var all = Collection.everything();
        var pool = all.stream().filter(forms -> wanted.test(forms.getFirst())).toList();
        if (pool.isEmpty()) pool = all;
        if (pool.isEmpty()) return ItemStack.EMPTY;
        var rng = level.getRandom();
        var halves = pool.stream().collect(Collectors.partitioningBy(forms -> strong(forms.getFirst())));
        pool = halves.get(rng.nextDouble() < STRONG);
        if (pool.isEmpty()) pool = halves.get(halves.get(false).isEmpty());
        ItemStack out = ItemStack.EMPTY;
        for (int tries = 0; tries < (fresh ? 30 : 1); tries++) {
            var forms = pool.get(rng.nextInt(pool.size()));
            out = forms.get(rng.nextInt(forms.size())).copyWithCount(1);
            var kind = out.getItem();
            if (!owner.getInventory().contains(s -> s.is(kind))
                    && gifts.stream().noneMatch(g -> g.item().getItem().is(kind))) break;
        }
        return out;
    }

    /** For the self-test: how many of {@code draws} from an open box are strong. */
    static int countStrong(ServerPlayer p, int draws) {
        var b = new PandoraBox(p, p.position());
        int n = 0;
        for (int i = 0; i < draws; i++) if (strong(b.draw(s -> true))) n++;
        b.stop();
        return n;
    }

    private boolean fly(Gift g) {
        int flown = age - g.born();
        if (!g.item().isAlive()) return false;
        if (magpie && flown >= 12) {
            g.item().setNoPickUpDelay();
            g.item().setPos(owner.getX(), owner.getY() + .4, owner.getZ());
        }
        if (flown > 30 || g.item().onGround()) return false;
        puff(dust(g.colour(), 1.3), g.item().position().add(0, .25, 0), 3, .05, .05, .05, 0);
        return true;
    }

    // ---------------------------------------------------------------- hope, and the end

    /** Hope comes out last: a small gold light on wings, straight to whoever opened the box. */
    private void hope(int done) {
        Vec3 to = owner.position().add(0, owner.getBbHeight() * .4, 0).subtract(hopeAt);
        double gone = to.length();
        if (gone < .9 || age > done + 120) {
            owner.heal(10);
            owner.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 400, 1));
            SpellKit.atFeet(owner, dust(0xFFE9A0, 1.4), ParticleTypes.END_ROD, 20);
            sound(owner.position(), SoundEvents.PLAYER_LEVELUP, .7f, 1.7f);
            drop(hope);
            hope = null;
            close();
            return;
        }
        hopeAt = hopeAt.add(to.normalize().scale(Math.min(.4, gone))).add(0, Math.sin(age * .45) * .07, 0);
        double beat = 1 + Math.sin(age * 1.3) * .35;
        put(hope, hopeAt, facing(to), 1.0 * beat, 1.0, 1.0);
        if (gone > 2) puff(dust(0xFFE08A, 1.2), hopeAt, 2, .08, .08, .08, 0);
    }

    private void close() {
        shut = age;
        sound(at, SoundEvents.CHEST_CLOSE, 1.8f, .6f);
        puff(ParticleTypes.WITCH, at.add(0, 1, 0), 14, .4, .3, .4, .05);
    }
}
