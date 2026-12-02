package com.theneru.knocker;

import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;
import net.minecraft.sound.SoundEvent;
import net.minecraft.registry.Registries;

public final class ModSounds {
    public static final SoundEvent WHISPER = register("whisper");
    public static final SoundEvent BREATH = register("breath");
    public static final SoundEvent KNOCK = register("knock");
    public static final SoundEvent HEARTBEAT = register("heartbeat");
    public static final SoundEvent LAUGH = register("laugh");
    public static final SoundEvent LAUGH_DISTORTED = register("laugh_distorted");
    public static final SoundEvent SCREAM = register("scream");
    public static final SoundEvent STINGER = register("stinger");
    public static final SoundEvent GLITCH = register("glitch");
    public static final SoundEvent STEP = register("step");
    public static final SoundEvent UNDERWATER = register("underwater");

    private ModSounds() {
    }

    private static SoundEvent register(String name) {
        Identifier id = Identifier.of("aiknocker", name);
        return (SoundEvent)Registry.register(Registries.SOUND_EVENT, id, SoundEvent.of(id));
    }

    public static void init() {
    }
}
