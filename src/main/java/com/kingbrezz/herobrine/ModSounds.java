package com.kingbrezz.herobrine;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

public final class ModSounds {
    public static final SoundEvent JUMPSCARE = create("jumpscare");
    public static final SoundEvent STATIC = create("static");
    public static final SoundEvent DRONE = create("drone");
    public static final SoundEvent HEARTBEAT = create("heartbeat");
    public static final SoundEvent KNOCK = create("knock");
    public static final SoundEvent BREATH = create("breath");
    public static final SoundEvent WHISPER = create("whisper");
    public static final SoundEvent SCREAM_FAR = create("scream_far");
    public static final SoundEvent BELL = create("bell");
    public static final SoundEvent GLITCH = create("glitch");

    // --- placeholders: the audio files are made by the mod author (see SOUNDS_TODO.md) ---
    /** Sign that he is about to appear (watch / stalk). */
    public static final SoundEvent OMEN_CALM = create("omen_calm");
    /** Sign that he is about to appear (behind / rush). */
    public static final SoundEvent OMEN_DANGER = create("omen_danger");
    /** The moment he materialises, played at his position. */
    public static final SoundEvent APPEAR = create("appear");
    /** Random sound effects while the player is in a cave (5 variants). */
    public static final SoundEvent CAVE_SFX = create("cave_sfx");
    /** Ambience: caves (5 variants). */
    public static final SoundEvent AMBIENCE_CAVE = create("ambience_cave");
    /** Ambience: above ground (3 variants). */
    public static final SoundEvent AMBIENCE_SURFACE = create("ambience_surface");
    /** Ambience: inside a house / base, terror mood (3 variants). */
    public static final SoundEvent AMBIENCE_HOUSE = create("ambience_house");

    private ModSounds() {
    }

    private static SoundEvent create(String name) {
        Identifier id = HerobrineMod.id(name);
        return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
    }

    /** Touching the class registers the events; called once from the mod initializer. */
    public static void register() {
    }
}
