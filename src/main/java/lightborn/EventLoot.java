package lightborn;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * What the {@link WorldEvents} leave behind: Captain Grimtide's compass, which knows the way to the old places whose
 * relics a player has not found yet, and the Ringmaster's whistle, which makes every monster near turn a somersault.
 */
public final class EventLoot {
    private EventLoot() {}

    public static Item COMPASS, WHISTLE;

    static final double CALL = 14;
    static final int CALL_WAIT = 400;

    static void register() {
        COMPASS = ModItems.register(
                "grimtide_compass",
                Compass::new,
                words("Right-click: shows the way to an old place", "whose relic you have not found yet"));
        WHISTLE = ModItems.register(
                "ringmaster_whistle",
                Whistle::new,
                words("Right-click: every monster near you", "does a somersault and forgets you"));
    }

    private static Item.Properties words(String... words) {
        return new Item.Properties()
                .stacksTo(1)
                .rarity(Rarity.EPIC)
                .fireResistant()
                .component(
                        DataComponents.LORE,
                        new ItemLore(List.of(words).stream()
                                .<Component>map(w -> Component.literal(w)
                                        .withStyle(s ->
                                                s.withColor(ChatFormatting.GRAY).withItalic(false)))
                                .toList()));
    }

    /** The Captain's chest: his compass the first time, more Sparks after that, and always one of his maps. */
    static void pirates(ServerPlayer p) {
        tome(p, Spell.BROADSIDE, Spell.JOLLY_ROGER);
        if (!Relics.carries(p, COMPASS)) MythPlaces.give(p, COMPASS, "It knows the way to the old places");
        else small(p.level(), p, p.position().add(0, 1, 0), 6, LootRoller.Rarity.RARE);
        Scheduler.later(80, () -> TreasureHunt.hand(p, 2));
    }

    static void circus(ServerPlayer p) {
        tome(p, Spell.RING_OF_FIRE, Spell.VANISHING_ACT, Spell.BALLOON_BOUQUET, Spell.JUGGLERS_KNIVES);
        if (!Relics.carries(p, WHISTLE)) MythPlaces.give(p, WHISTLE, "The star of the show");
        else MythPlaces.hoard(p.level(), p, p.position().add(0, 1, 0), 6);
    }

    /** The third chest of a hunt: a tome beside the hoard. */
    static void treasure(ServerPlayer p) {
        tome(
                p,
                Spell.JOLLY_ROGER,
                Spell.BALLOON_BOUQUET,
                Spell.RING_OF_FIRE,
                Spell.BROADSIDE,
                Spell.JUGGLERS_KNIVES,
                Spell.VANISHING_ACT);
    }

    /** One of these tomes, the first the player does not own; any of them once all are owned. */
    private static void tome(ServerPlayer p, Spell... any) {
        Spell pick = null;
        var owned = TomeItem.ownedSpells(p);
        for (var s : any)
            if (!owned.contains(s)) {
                pick = s;
                break;
            }
        if (pick == null) pick = any[p.getRandom().nextInt(any.length)];
        MythPlaces.drop(p.level(), p.position().add(0, 1.2, 0), new ItemStack(ModItems.TOMES.get(pick)));
    }

    static void small(ServerLevel level, ServerPlayer p, Vec3 at, int sparks, LootRoller.Rarity rarity) {
        MythPlaces.drop(level, at, new ItemStack(ModItems.SPARK, sparks));
        var tier = OreTiers.pick(level.getRandom(), p, 3);
        if (tier != null)
            LootBeams.onDrop(MythPlaces.drop(level, at, LootRoller.roll(level.getRandom(), tier, rarity)), rarity);
    }

    private static final class Compass extends Item {
        Compass(Properties props) {
            super(props);
        }

        @Override
        public InteractionResult use(Level level, Player p, InteractionHand hand) {
            if (p.getCooldowns().isOnCooldown(p.getItemInHand(hand))) return InteractionResult.PASS;
            if (p instanceof ServerPlayer sp) {
                point(sp);
                p.getCooldowns().addCooldown(p.getItemInHand(hand), 40);
            }
            return InteractionResult.SUCCESS;
        }
    }

    /** A line of light from the hand toward the nearest place that still keeps its relic. */
    static MythPlaces.Site point(ServerPlayer p) {
        var level = p.level();
        if (level.dimension() != Level.OVERWORLD
                || level.getBiome(p.blockPosition()).is(CrystalCastle::ours)) {
            SpellKit.say(p, "The needle spins and spins");
            return null;
        }
        var site = MythPlaces.nearest(level, p.position(), k -> !Relics.found(p, k));
        if (site == null) {
            SpellKit.say(p, "The needle rests: nothing is left to find near here");
            return null;
        }
        Vec3 way = Vec3.atCenterOf(site.at()).subtract(p.position()).multiply(1, 0, 1);
        Vec3 hand = p.getEyePosition().add(0, -.35, 0), dir = way.normalize();
        for (int i = 2; i < 26; i++) {
            Vec3 q = hand.add(dir.scale(i * .5));
            level.sendParticles(
                    p, new DustParticleOptions(0xFFD060, 1.1f), true, true, q.x, q.y, q.z, 2, .02, .02, .02, 0);
        }
        level.playSound(null, p.blockPosition(), SoundEvents.LODESTONE_COMPASS_LOCK, SoundSource.PLAYERS, 1, 1);
        SpellKit.say(
                p,
                site.kind().title + ": " + MythPlaces.compass(way) + ", about " + Math.round(way.length() / 10) * 10
                        + " blocks");
        return site;
    }

    private static final class Whistle extends Item {
        Whistle(Properties props) {
            super(props);
        }

        @Override
        public InteractionResult use(Level level, Player p, InteractionHand hand) {
            if (p.getCooldowns().isOnCooldown(p.getItemInHand(hand))) return InteractionResult.PASS;
            if (p instanceof ServerPlayer sp) {
                blow(sp);
                p.getCooldowns().addCooldown(p.getItemInHand(hand), CALL_WAIT);
            }
            return InteractionResult.SUCCESS;
        }
    }

    static int blow(ServerPlayer p) {
        var level = p.level();
        level.playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_FLUTE.value(), SoundSource.PLAYERS, 2, 1.8f);
        Scheduler.later(
                4,
                () -> level.playSound(
                        null, p.blockPosition(), SoundEvents.NOTE_BLOCK_FLUTE.value(), SoundSource.PLAYERS, 2, 2));
        int n = 0;
        for (var e : Perks.nearestMonsters(p, null, p.position(), CALL, 24)) {
            if (SpellKit.mighty(e)) continue;
            SpellKit.push(e, new Vec3(0, .85, 0));
            SpellKit.daze(e, p, 70);
            if (e instanceof net.minecraft.world.entity.Mob m) m.setTarget(null);
            level.sendParticles(ParticleTypes.NOTE, e.getX(), e.getEyeY() + .6, e.getZ(), 6, .4, .3, .4, 1);
            n++;
        }
        return n;
    }
}
