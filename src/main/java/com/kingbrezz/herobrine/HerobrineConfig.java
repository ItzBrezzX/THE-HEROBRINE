package com.kingbrezz.herobrine;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** config/the_herobrine.json. Change it by hand or with /herobrine config ... */
public final class HerobrineConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static HerobrineConfig instance = new HerobrineConfig();

    /** false = no events at all. */
    public boolean enabled = true;
    /** false = Herobrine never touches blocks (torches, doors, rush tunnel). */
    public boolean blockBreaking = true;
    /** false = no ambience sounds (caves / surface / house). */
    public boolean ambience = true;
    /** Percent: 100 = normal, 300 = events three times as often. */
    public int intensity = 100;

    public static HerobrineConfig get() {
        return instance;
    }

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("the_herobrine.json");
    }

    public static void load() {
        Path p = path();
        try {
            if (Files.exists(p)) {
                HerobrineConfig loaded = GSON.fromJson(Files.readString(p), HerobrineConfig.class);
                if (loaded != null) {
                    instance = loaded;
                }
            }
        } catch (IOException | RuntimeException e) {
            HerobrineMod.LOGGER.warn("Could not read {}, using defaults", p, e);
        }
        instance.intensity = Math.max(10, Math.min(1000, instance.intensity));
        save();
    }

    public static void save() {
        try {
            Files.writeString(path(), GSON.toJson(instance));
        } catch (IOException e) {
            HerobrineMod.LOGGER.warn("Could not write config", e);
        }
    }
}
