package lightborn;

import static lightborn.SelfTest.caster;
import static lightborn.SelfTest.check;
import static lightborn.SelfTest.level;
import static lightborn.SpellTestKit.*;

import java.util.HashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.phys.AABB;

/**
 * The mythology update (2026-12-22): its ten spells, each cast for real on the spell field and run to its end, its three
 * monsters' own tricks, and the two hooks its screenshot scenes need.
 */
public final class SelfTestMyth {
    private SelfTestMyth() {}

    /** Has {@code boss} use its move {@code move} on {@code target} at once, however it is feeling. */
    public static void act(String id, int move, Mob boss, ServerPlayer target) {
        for (var kind : BossKind.values())
            if (kind.id.equals(id)) BossAbilities.cast(kind, move, (ServerLevel) boss.level(), boss, target);
    }

    /** Shows a kelpie for what it is, whoever is near. */
    public static void showKelpie(Mob kelpie) {
        if (kelpie instanceof Kelpie k) k.reveal((ServerLevel) k.level());
    }

    static void run() {
        try {
            kraken();
            chariot();
            fenrir();
            // The box costs more than a bare hundred (owner, 2026-12-22): a caster needs mana from gear to open it.
            var most = caster.getAttribute(ModAttributes.MAX_MANA);
            double bare = most.getBaseValue();
            most.setBaseValue(150);
            try {
                pandora();
            } finally {
                most.setBaseValue(bare);
            }
            trojan();
            hydra();
            bifrost();
            gorgon();
            cornucopia();
            cupid();
            broadside();
            roger();
            balloons();
            lions();
            knives();
            vanish();
            monsters();
        } finally {
            clean();
            faceFresh();
        }
    }

    /** Runs whatever is showing for {@code ticks}, or until it is over; true when it ended by itself and left nothing up. */
    private static boolean play(int ticks) {
        for (int i = 0; i < ticks; i++) SpellShow.tick();
        return SpellShow.running(SpellShow.class).isEmpty() && SpellKit.live("displays") == 0;
    }

    private static void fresh() {
        clean();
        faceFresh();
    }

    private static float lost(LivingEntity e) {
        return e.getMaxHealth() - e.getHealth();
    }

    private static void kraken() {
        fresh();
        var near = tough(9, 0);
        lookDown(9);
        boolean cast = cast(Spell.KRAKEN_GRASP);
        play(60);
        float early = lost(near);
        boolean slowed = near.hasEffect(MobEffects.SLOWNESS);
        boolean over = play(160);
        check(
                "spell_krakens_grasp_slams_then_sinks",
                cast && early > 0 && slowed && lost(near) > early * 1.5 && over,
                early + " then " + lost(near));
    }

    private static void chariot() {
        fresh();
        var foe = tough(10, 0);
        boolean cast = cast(Spell.SUN_CHARIOT);
        float mana = Progression.mana(caster);
        play(40);
        float trampled = lost(foe), spent = mana - Progression.mana(caster);
        double thrown = foe.getDeltaMovement().horizontalDistance();
        boolean riding = SpellShow.running(SunChariot.class).stream().anyMatch(SunChariot::ridden);
        // Two seconds at a gallop, on whatever staff the test holds.
        boolean drains = spent > SunChariot.MANA * 1.2 && spent <= SunChariot.MANA * 2.01;
        boolean over = play(SunChariot.HUNT + 40 + SunChariot.TRACK);
        check(
                "spell_sun_chariot_runs_monsters_down_and_drains_mana_then_bursts",
                cast && riding && trampled > 0 && !foe.isOnFire() && drains && lost(foe) > trampled && over,
                "trampled " + trampled + " of " + lost(foe) + ", mana " + spent);
        check("spell_sun_chariot_throws_far_what_it_runs_down", thrown > 2, "thrown at " + thrown);
        // The explosion alone: this one stands beside the team's road, out of reach of its hooves and wheels.
        fresh();
        cast(Spell.SUN_CHARIOT);
        play(4);
        var blast = SpellShow.running(SunChariot.class).getFirst();
        var beside = tough(5, 5);
        blast.explode();
        play(SunChariot.BOLT + 2);
        check(
                "spell_sun_chariot_explodes_far_harder_than_it_tramples",
                lost(beside) > trampled * 5 && beside.getDeltaMovement().horizontalDistance() > 2,
                "lost " + lost(beside) + " to the burst, " + trampled + " to the hooves");
        play(SunChariot.TRACK + 40);
        // One the ride ran down and threw far out of reach is struck all the same.
        fresh();
        var far = tough(6, 0);
        cast(Spell.SUN_CHARIOT);
        // A few ticks at least: the reins take no explosion in the first instants of a ride.
        for (int i = 0; i < 60 && (i < 6 || lost(far) == 0); i++) play(1);
        float hooves = lost(far);
        far.setPos(caster.getX() + 45, caster.getY(), caster.getZ());
        SpellShow.running(SunChariot.class).getFirst().explode();
        play(SunChariot.BOLT + 2);
        check(
                "spell_sun_chariot_explosion_finds_what_the_ride_threw",
                hooves > 0 && lost(far) > hooves * 5,
                hooves + " to the hooves, " + lost(far) + " after the burst");
        play(SunChariot.TRACK + 40);
        fresh();
        cast(Spell.SUN_CHARIOT);
        play(6);
        var ride = SpellShow.running(SunChariot.class).getFirst();
        Progression.setMana(caster, 1);
        play(6);
        boolean ended = !ride.ridden();
        over = play(SunChariot.TRACK + 40);
        check(
                "spell_sun_chariot_fades_when_the_mana_runs_out",
                ended && over && ride.team().isRemoved(),
                null);
        TravelSpells.DASH_SAFE.remove(caster);
        // In creative a spell dearer than the whole bar still goes off, and the bar stays full.
        caster.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        float bar = (float) Progression.maxMana(caster);
        boolean pays = Progression.mana(caster) > 100_000;
        Progression.setMana(caster, Progression.mana(caster) - 500);
        boolean full = caster.getAttached(ModData.MANA) == bar;
        caster.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        Progression.setMana(caster, bar);
        check("creative_mana_never_runs_out", pays && full, "pays " + pays + ", bar full " + full);
    }

    private static void fenrir() {
        fresh();
        caster.getAttribute(ModAttributes.SPELL_CRIT).setBaseValue(0);
        var whole = tough(9, 1);
        var hurt = tough(9, -1);
        hurt.setHealth(120);
        lookDown(9);
        boolean cast = cast(Spell.FENRIR_BITE);
        play(FenrirBite.SNAP - 1);
        boolean waits = lost(whole) == 0;
        boolean over = play(40);
        float one = lost(whole), two = 120 - hurt.getHealth();
        check(
                "spell_fenrirs_bite_doubles_on_the_wounded",
                cast && waits && over && one > 0 && Math.abs(two - 2 * one) < .1,
                one + " and " + two);
        fresh();
        mob(EntityTypes.ZOMBIE, 9, 0).setHealth(1);
        lookDown(9);
        castPerk(Spell.FENRIR_BITE, "Broken Chain");
        play(FenrirBite.SNAP + 1);
        check("fenrir_broken_chain_frees_the_next_bite", Perks.free(caster, Spell.FENRIR_BITE), null);
        Perks.spendFree(caster, Spell.FENRIR_BITE);
    }

    private static void pandora() {
        fresh();
        Collection.ensure(caster);
        var all = Collection.everything();
        long kinds = all.stream().map(f -> f.getFirst().getItem()).distinct().count();
        boolean fair =
                kinds == all.size() && all.size() > 1200; // each thing in the draw once, and the whole world in it
        boolean clean = all.stream()
                .flatMap(List::stream)
                .noneMatch(s -> s.isEmpty()
                        || s.getItem() instanceof net.minecraft.world.item.SpawnEggItem
                        || Collection.UNOBTAINABLE.contains(Collection.idOf(s.getItem())));
        var round = new AABB(caster.blockPosition()).inflate(10);
        level.getEntitiesOfClass(ItemEntity.class, round).forEach(ItemEntity::discard);
        boolean cast = cast(Spell.PANDORA_BOX);
        boolean over = play(120);
        var out = level.getEntitiesOfClass(ItemEntity.class, round);
        check(
                "spell_pandoras_box_gives_five_things_from_everything",
                cast && over && fair && clean && out.size() == PandoraBox.ITEMS,
                out.size() + " out of " + all.size() + ": "
                        + out.stream()
                                .map(i -> Collection.idOf(i.getItem().getItem()))
                                .toList());
        out.forEach(ItemEntity::discard);
        // Strong things come out seldom: 400 draws hold about 16 of them.
        var mighty = all.stream().filter(f -> PandoraBox.strong(f.getFirst())).toList();
        int strong = PandoraBox.countStrong(caster, 400);
        boolean known = List.of(
                        ModItems.TOMES.get(Spell.METEOR),
                        ModItems.STARTER_STAFF,
                        Items.TOTEM_OF_UNDYING,
                        Items.DIAMOND_SWORD)
                .stream()
                .allMatch(i -> PandoraBox.strong(new ItemStack(i)));
        check(
                "pandoras_box_seldom_gives_strong_things",
                strong <= 36
                        && known
                        && !PandoraBox.strong(new ItemStack(Items.STICK))
                        && mighty.size() < all.size() / 2,
                strong + " of 400 draws; " + mighty.size() + " strong of " + all.size() + "; Lightborn's ordinary: "
                        + all.stream()
                                .filter(f -> !PandoraBox.strong(f.getFirst()))
                                .map(f -> Collection.idOf(f.getFirst().getItem()))
                                .filter(i -> i.startsWith("lightborn:"))
                                .toList());
        cast = castPerk(Spell.PANDORA_BOX, "Something Special");
        over = play(120);
        out = level.getEntitiesOfClass(ItemEntity.class, round);
        check(
                "pandoras_something_special_is_uncommon_or_better",
                cast
                        && over
                        && out.stream()
                                .anyMatch(i -> i.getItem().getRarity() != net.minecraft.world.item.Rarity.COMMON),
                null);
        out.forEach(ItemEntity::discard);
    }

    private static void trojan() {
        fresh();
        var foe = tough(12, 0);
        lookDown(12);
        boolean cast = cast(Spell.TROJAN_HORSE);
        play(TrojanHorse.ROLL + TrojanHorse.LURE - 1);
        boolean waits = lost(foe) == 0;
        play(1);
        float burst = lost(foe);
        boolean over = play(160);
        check(
                "spell_trojan_horse_bursts_and_its_soldiers_strike",
                cast && waits && burst > 0 && lost(foe) > burst * 2 && over,
                burst + " then " + lost(foe));
    }

    private static void hydra() {
        fresh();
        for (int i = 0; i < 3; i++) mob(EntityTypes.ZOMBIE, 9, i - 1).setHealth(1);
        lookDown(7);
        boolean cast = cast(Spell.HYDRA_BLOOM);
        int first = SpellShow.running(HydraBloom.class).stream()
                .mapToInt(HydraBloom::heads)
                .sum();
        play(60);
        int grown = SpellShow.running(HydraBloom.class).stream()
                .mapToInt(HydraBloom::heads)
                .sum();
        boolean over = play(130);
        check(
                "spell_hydra_bloom_grows_a_head_for_each_kill",
                cast && first == 3 && grown > 3 && grown <= HydraBloom.MOST && over,
                first + " then " + grown);
    }

    private static void bifrost() {
        fresh();
        lookDown(14);
        boolean cast = castPerk(Spell.BIFROST, "Return Crossing");
        play(1);
        boolean sets = caster.getDeltaMovement().x > 0
                && TravelSpells.DASH_SAFE.containsKey(caster)
                && Perks.free(caster, Spell.BIFROST);
        Perks.spendFree(caster, Spell.BIFROST);
        boolean over = play(Bifrost.RIDE + Bifrost.STAND + 10);
        caster.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        TravelSpells.DASH_SAFE.remove(caster);
        check("spell_bifrost_carries_you_and_breaks_the_fall", cast && sets && over, null);
    }

    private static void gorgon() {
        fresh();
        var ahead = mob(EntityTypes.ZOMBIE, 2, 0);
        var behind = mob(EntityTypes.ZOMBIE, -2, 0);
        boolean cast = cast(Spell.GORGON_AEGIS);
        play(5);
        float front = SpellSchools.incoming(caster, level.damageSources().mobAttack(ahead), 10);
        float back = SpellSchools.incoming(caster, level.damageSources().mobAttack(behind), 10);
        check(
                "spell_gorgons_aegis_halves_the_front_and_petrifies",
                cast && front == 5 && back == 10 && Freeze.frozen(ahead) && !Freeze.frozen(behind),
                front + " and " + back);
        Freeze.thaw(ahead);
        play(GorgonAegis.LIFE);
        check(
                "gorgons_aegis_ends",
                SpellSchools.incoming(caster, level.damageSources().mobAttack(ahead), 10) == 10 && play(0),
                null);
    }

    private static void cornucopia() {
        fresh();
        BlockPos soil = caster.blockPosition().offset(3, -1, 1);
        var wasSoil = level.getBlockState(soil);
        level.setBlockAndUpdate(soil, Blocks.FARMLAND.defaultBlockState());
        level.setBlockAndUpdate(soil.above(), Blocks.WHEAT.defaultBlockState());
        var table = new AABB(caster.blockPosition()).inflate(8);
        level.getEntitiesOfClass(ItemEntity.class, table).forEach(ItemEntity::discard); // what earlier tests dropped
        boolean cast = cast(Spell.CORNUCOPIA);
        boolean over = play(80);
        var near = level.getEntitiesOfClass(ItemEntity.class, table);
        var kinds = new HashSet<Item>();
        near.forEach(i -> kinds.add(i.getItem().getItem()));
        int age = level.getBlockState(soil.above()).getBlock() instanceof CropBlock crop
                ? crop.getAge(level.getBlockState(soil.above()))
                : -1;
        check(
                "spell_cornucopia_pours_six_foods_and_leaves_crops_alone",
                cast && over && near.size() == 6 && kinds.size() == 6 && age == 0,
                near.size() + " of " + kinds.size() + " kinds, wheat " + age);
        near.forEach(ItemEntity::discard);
        level.setBlockAndUpdate(soil.above(), Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(soil, wasSoil);
    }

    private static void cupid() {
        fresh();
        var lover = tough(8, 0);
        var rival = tough(11, 2);
        boolean cast = cast(Spell.CUPID_ARROW);
        play(12);
        boolean charmed = CupidArrow.charmed(lover) && lover.getTarget() == rival && !CupidArrow.charmed(rival);
        boolean kind = SpellSchools.incoming(caster, level.damageSources().mobAttack(lover), 10) == 0;
        boolean over = play(CupidArrow.CHARM + 5);
        check(
                "spell_cupids_arrow_turns_a_monster_on_its_own",
                cast && charmed && kind && over && !CupidArrow.charmed(lover),
                null);
    }

    // The pirates' and the circus' spells (2026-12-23).

    private static void broadside() {
        fresh();
        var foe = tough(12, 0);
        boolean cast = cast(Spell.BROADSIDE);
        play(Broadside.RUN_OUT + 40);
        float early = lost(foe);
        boolean over = play(200);
        check(
                "spell_broadside_fires_in_turn_then_all_at_once",
                cast && early > 0 && lost(foe) > early * 1.6 && over,
                early + " then " + lost(foe));
    }

    private static void roger() {
        fresh();
        var foe = tough(8, 0);
        lookDown(8);
        boolean cast = cast(Spell.JOLLY_ROGER);
        play(12);
        var flag = SpellShow.running(JollyRoger.class);
        boolean cursed = !flag.isEmpty() && flag.getFirst().cursed() == 1;
        float more = SpellSchools.incoming(foe, level.damageSources().playerAttack(caster), 10);
        play(50);
        float hunted = lost(foe);
        var weak = mob(net.minecraft.world.entity.EntityTypes.HUSK, 9, 2);
        play(3);
        int before = flag.isEmpty() ? 0 : flag.getFirst().skulls();
        weak.hurtServer(level, level.damageSources().playerAttack(caster), 10000);
        play(2);
        int after = flag.isEmpty() ? 0 : flag.getFirst().skulls();
        boolean over = play(300);
        check(
                "spell_jolly_roger_curses_hunts_and_avenges",
                cast && cursed && more > 12 && hunted > 0 && after >= before + 2 && over,
                "cursed " + cursed + ", 10 became " + more + ", skulls took " + hunted + ", " + before + " skulls then "
                        + after + ", over " + over);
    }

    private static void balloons() {
        fresh();
        var foe = tough(8, 0);
        lookDown(8);
        double floor = foe.getY();
        boolean cast = cast(Spell.BALLOON_BOUQUET);
        play(10);
        boolean tied = SpellShow.running(BalloonBouquet.class).stream().anyMatch(b -> b.aloft() == 1);
        boolean rises = foe.getDeltaMovement().y > .05;
        play(BalloonBouquet.RISE);
        float burst = lost(foe);
        boolean over = play(80);
        check(
                "spell_balloon_bouquet_lifts_bursts_and_drops",
                cast && tied && rises && burst > 0 && lost(foe) > burst && over && foe.getY() <= floor + 9,
                "tied " + tied + ", rises " + rises + ", " + burst + " then " + lost(foe) + ", over " + over);
    }

    private static void lions() {
        fresh();
        var foe = tough(12, 0);
        var other = tough(15, 3);
        boolean cast = cast(Spell.RING_OF_FIRE);
        play(60);
        float first = lost(foe) + lost(other);
        boolean over = play(200);
        check(
                "spell_ring_of_fire_lions_leap_from_one_to_the_next",
                cast && first > 0 && lost(foe) > 0 && lost(other) > 0 && foe.isOnFire() && over,
                lost(foe) + " and " + lost(other) + ", over " + over);
    }

    private static void knives() {
        fresh();
        var foe = tough(8, 0);
        boolean cast = cast(Spell.JUGGLERS_KNIVES);
        play(40);
        var act = SpellShow.running(JugglersKnives.class);
        int early = act.isEmpty() ? 0 : act.getFirst().hits();
        play(100);
        int late = act.isEmpty() ? 0 : act.getFirst().hits();
        boolean over = play(120);
        check(
                "spell_jugglers_knives_come_back_when_they_strike",
                cast && early >= 2 && late > JugglersKnives.KNIVES && lost(foe) > 0 && over,
                early + " hits, then " + late + ", took " + lost(foe) + ", over " + over);
    }

    private static void vanish() {
        fresh();
        var foe = mob(net.minecraft.world.entity.EntityTypes.HUSK, 5, 0);
        foe.setTarget(caster);
        boolean cast = cast(Spell.VANISHING_ACT);
        play(12);
        boolean lostYou = foe.getTarget() == null && caster.hasEffect(MobEffects.INVISIBILITY);
        SpellSchools.incoming(foe, level.damageSources().playerAttack(caster), 1);
        boolean seen = !caster.hasEffect(MobEffects.INVISIBILITY)
                && SpellShow.running(VanishingAct.class).stream().noneMatch(VanishingAct::unseen);
        boolean over = play(VanishingAct.HIDDEN + 20);
        check(
                "spell_vanishing_act_hides_until_you_strike",
                cast && lostYou && seen && over,
                "forgotten " + lostYou + ", seen after a blow " + seen + ", over " + over);
    }

    private static void monsters() {
        fresh();
        var bull = mob(ModEntities.MINOTAUR, 5, 0);
        float calm = blow(bull);
        ((Minotaur) bull).stun();
        float reeling = blow(bull);
        var kelpie = mob(ModEntities.KELPIE, 8, 0);
        boolean horse = !((Kelpie) kelpie).shown();
        ((Kelpie) kelpie).reveal(level);
        var hopper = mob(ModEntities.JIANGSHI, 8, 3);
        check(
                "myth_monsters_keep_their_tricks",
                reeling > calm * 1.4 && horse && ((Kelpie) kelpie).shown() && hopper.getMaxHealth() > 0,
                "minotaur " + calm + " calm, " + reeling + " reeling");
        for (var type : List.of(ModEntities.JIANGSHI, ModEntities.MINOTAUR, ModEntities.KELPIE))
            check(
                    "myth_monster_drops_"
                            + net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                                    .getKey(type)
                                    .getPath(),
                    type.getDefaultLootTable().isPresent()
                            && level.getServer()
                                            .reloadableRegistries()
                                            .getLootTable(
                                                    type.getDefaultLootTable().get())
                                    != net.minecraft.world.level.storage.loot.LootTable.EMPTY,
                    null);
    }

    private static float blow(Mob m) {
        m.setHealth(m.getMaxHealth());
        m.damageCooldownTime = 0;
        m.hurtServer(level, level.damageSources().generic(), 6);
        return lost(m);
    }
}
