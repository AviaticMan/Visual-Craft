package com.example.visualcraft.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Stores the independent Visual Craft video-audio volume setting. */
public final class VideoAudioConfig {
    private static final Path FILE = FMLPaths.CONFIGDIR.get().resolve("visualcraft-client.json");
    private static volatile float volume = 1.0F;
    private static volatile boolean loaded;

    private VideoAudioConfig() {
    }

    public static synchronized void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        if (!Files.isRegularFile(FILE)) {
            return;
        }
        try {
            JsonObject json = JsonParser.parseString(Files.readString(FILE)).getAsJsonObject();
            if (json.has("videoVolume") && json.get("videoVolume").isJsonPrimitive()) {
                volume = clamp(json.get("videoVolume").getAsFloat());
            }
        } catch (Exception ignored) {
            volume = 1.0F;
        }
    }

    public static float getVolume() {
        if (!loaded) {
            load();
        }
        return volume;
    }

    public static void setVolume(float value) {
        if (!loaded) {
            load();
        }
        volume = clamp(value);
    }

    public static synchronized void save() {
        if (!loaded) {
            load();
        }
        try {
            Files.createDirectories(FILE.getParent());
            JsonObject json = new JsonObject();
            json.addProperty("videoVolume", volume);
            Files.writeString(FILE, json.toString() + System.lineSeparator());
        } catch (IOException ignored) {
            // The live setting still works for this session if disk writing fails.
        }
    }

    private static float clamp(float value) {
        if (Float.isNaN(value) || Float.isInfinite(value)) {
            return 1.0F;
        }
        return Math.max(0.0F, Math.min(1.0F, value));
    }
}
