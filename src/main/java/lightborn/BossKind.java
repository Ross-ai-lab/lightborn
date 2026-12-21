package lightborn;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;

/** Fixed roster. The order is the scheduled Hunt progression. */
enum BossKind {
    GORATH("gorath", "Zomboid", () -> ModEntities.GIANT_ZOMBIE),
    MAELIS("maelis", "The Weaver", () -> ModEntities.WEAVER_SPIDER),
    BRAMBLEBACK("brambleback", "The Briar King", () -> ModEntities.BRIAR_RAVAGER),
    ASTERION("asterion", "Fallen Orrery", () -> ModEntities.FALLEN_ORRERY),
    OSSKARA("osskara", "Walking Mausoleum", () -> ModEntities.WALKING_MAUSOLEUM),
    RIMESHELL("rimeshell", "Rimeshell", () -> ModEntities.RIMESHELL),
    BLOOM_STAG("bloom_stag", "The Bloom Stag", () -> ModEntities.BLOOM_STAG),
    TIDEBELL("tidebell", "The Tidebell", () -> ModEntities.TIDEBELL),
    STORMCREST("stormcrest_roc", "The Stormcrest Roc", () -> ModEntities.STORMCREST_ROC),
    LAMPLIGHTER("lamplighter", "The Lamplighter", () -> ModEntities.LAMPLIGHTER),
    FOXFIRE("foxfire", "The Foxfire", () -> ModEntities.FOXFIRE),
    SUN_SCARAB("sun_scarab", "The Sun Scarab", () -> ModEntities.SUN_SCARAB),
    MOTH_QUEEN("moth_queen", "The Moth Queen", () -> ModEntities.MOTH_QUEEN),
    HOARFROST_OWL("hoarfrost_owl", "The Hoarfrost Owl", () -> ModEntities.HOARFROST_OWL),
    HARVEST_WIGHT("harvest_wight", "The Harvest Wight", () -> ModEntities.HARVEST_WIGHT),
    LIGHTKEEPER("lightkeeper", "The Lightkeeper", () -> ModEntities.LIGHTKEEPER),
    SKYRAY("skyray", "The Skyray", () -> ModEntities.SKYRAY),
    TERRACOTTA_TITAN("terracotta_titan", "The Terracotta Titan", () -> ModEntities.TERRACOTTA_TITAN),
    CANOPY_SERPENT("canopy_serpent", "The Canopy Serpent", () -> ModEntities.CANOPY_SERPENT),
    CINDER_MANTIS("cinder_mantis", "The Cinder Mantis", () -> ModEntities.CINDER_MANTIS),
    STAINED_SERAPH("stained_seraph", "The Stained Seraph", () -> ModEntities.STAINED_SERAPH),
    JACKAL_JUDGE("jackal_judge", "The Jackal Judge", () -> ModEntities.JACKAL_JUDGE),
    THUNDER_DRUMMER("thunder_drummer", "The Thunder Drummer", () -> ModEntities.THUNDER_DRUMMER),
    WITCH_HUT("witch_hut", "The Witch's Hut", () -> ModEntities.WITCH_HUT),
    // World bosses: about 50 blocks across, met only as rare world events (WorldBosses) or from their eggs.
    CASTLE_CRAB("castle_crab", "The Castle Crab", () -> ModEntities.CASTLE_CRAB),
    STAR_WHALE("star_whale", "The Star Whale", () -> ModEntities.STAR_WHALE),
    TEMPLE_MAMMOTH("temple_mammoth", "The Temple Mammoth", () -> ModEntities.TEMPLE_MAMMOTH),
    FORGE_COLOSSUS("forge_colossus", "The Forge Colossus", () -> ModEntities.FORGE_COLOSSUS),
    CORAL_NAUTILUS("coral_nautilus", "The Coral Nautilus", () -> ModEntities.CORAL_NAUTILUS),
    NAGLFAR("naglfar", "Naglfar", () -> ModEntities.NAGLFAR),
    GREAT_MOAI("great_moai", "The Great Moai", () -> ModEntities.GREAT_MOAI),
    LAMASSU("lamassu", "The Lamassu", () -> ModEntities.LAMASSU),
    // Cosmic tier bosses: the tier above world bosses — physical titans and sky-looming celestial apparitions.
    ELDER_WORLD_TREE("elder_world_tree", "The Elder World-Tree", () -> ModEntities.ELDER_WORLD_TREE),
    ECLIPSE_LEVIATHAN("eclipse_leviathan", "The Eclipse Leviathan", () -> ModEntities.ECLIPSE_LEVIATHAN),
    ASTRAL_SENTINEL("astral_sentinel", "The Astral Sentinel", () -> ModEntities.ASTRAL_SENTINEL),
    ASTRAL_CHOIR("astral_choir", "The Astral Choir", () -> ModEntities.ASTRAL_CHOIR),
    WORLD_TURTLE("world_turtle", "The World Turtle", () -> ModEntities.WORLD_TURTLE),
    ANANSI("anansi", "Anansi", () -> ModEntities.ANANSI),
    BALORS_EYE("balors_eye", "Balor's Eye", () -> ModEntities.BALORS_EYE),

    // Decode old encounters so they can be retired without treating their mobs as another boss.
    VEXMORA("vexmora", "Bonecaller", null),
    SYRITH("syrith", "The Undying", null),
    OZRIK("ozrik", "Ashbringer", null),
    NYX("nyx", "Moon Herald", null),
    VEYRA("veyra", "Veyra", null);

    static final List<BossKind> ROSTER = List.of(GORATH, MAELIS);
    static final List<BossKind> ALL =
            Arrays.stream(values()).filter(BossKind::active).toList();
    static final List<String> RETIRED_IDS = Arrays.stream(values())
            .filter(kind -> !kind.active())
            .map(kind -> kind.id)
            .toList();
    static final Codec<BossKind> CODEC = Codec.STRING.comapFlatMap(
            id -> Arrays.stream(values())
                    .filter(kind -> kind.id.equals(id))
                    .findFirst()
                    .map(DataResult::success)
                    .orElseGet(() -> DataResult.error(() -> "Unknown Lightborn boss " + id)),
            kind -> kind.id);
    final String id, title;
    private final Supplier<EntityType<? extends Mob>> body;

    BossKind(String id, String title, Supplier<EntityType<? extends Mob>> body) {
        this.id = id;
        this.title = title;
        this.body = body;
    }

    EntityType<? extends Mob> body() {
        return body.get();
    }

    boolean active() {
        return body != null;
    }

    /** A world or Cosmic boss: colossal, never part of roaming encounters or the Dragon's hunts, met as a rare event. */
    boolean world() {
        return this == CASTLE_CRAB
                || this == STAR_WHALE
                || this == TEMPLE_MAMMOTH
                || this == FORGE_COLOSSUS
                || this == CORAL_NAUTILUS
                || this == NAGLFAR
                || this == GREAT_MOAI
                || this == LAMASSU
                || cosmic();
    }

    /** Cosmic tier: the tier above world bosses (twice the health, 5 Mythics, 128 Sparks, rarer event). */
    boolean cosmic() {
        return this == ELDER_WORLD_TREE
                || this == ECLIPSE_LEVIATHAN
                || this == ASTRAL_SENTINEL
                || this == ASTRAL_CHOIR
                || this == WORLD_TURTLE
                || this == ANANSI
                || this == BALORS_EYE;
    }

    static BossKind random(RandomSource random) {
        return ROSTER.get(random.nextInt(ROSTER.size()));
    }

    static BossKind scheduled(int faced, RandomSource random) {
        int index = faced - 2;
        return index >= 0 && index < ROSTER.size() ? ROSTER.get(index) : random(random);
    }
}
