package lightborn;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;

/** The Spirit Wolves' own positional sound set. */
final class SpiritWolfSounds {
    static final SoundEvent SUMMON = sound("summon");
    static final SoundEvent HOWL = sound("howl");
    static final SoundEvent AMBIENT = sound("ambient");
    static final SoundEvent GROWL = sound("growl");
    static final SoundEvent STEP = sound("step");
    static final SoundEvent BITE = sound("bite");
    static final SoundEvent SHAKE = sound("shake");
    static final SoundEvent WAKE = sound("wake");
    static final SoundEvent ATTUNE = sound("attune");
    static final SoundEvent FADE = sound("fade");

    private SpiritWolfSounds() {}

    static void init() {} // Register before the sound registry freezes.

    private static SoundEvent sound(String action) {
        var id = ModItems.id("spirit_wolf." + action);
        return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
    }
}
