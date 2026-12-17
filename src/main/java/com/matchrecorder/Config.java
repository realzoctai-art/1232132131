package com.matchrecorder;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/** Tiny config: config/matchrecorder.json. Key codes are GLFW key codes (5 = 53, F9 = 298). */
public final class Config {
    public int toggleKey = GLFW.GLFW_KEY_5;
    public int menuKey = GLFW.GLFW_KEY_F9;
    /** Recordings shorter than this are discarded. */
    public int minSeconds = 5;

    private static Config instance = new Config();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static Config get() { return instance; }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("matchrecorder.json");
    }

    public static void load() {
        try {
            Path f = file();
            if (Files.exists(f)) {
                Config c = GSON.fromJson(Files.readString(f), Config.class);
                if (c != null) instance = c;
            } else {
                Files.writeString(f, GSON.toJson(instance));
            }
        } catch (Exception e) {
            System.err.println("[MatchRecorder] Could not read config: " + e);
        }
    }

    public static String keyName(int key) {
        if (key >= GLFW.GLFW_KEY_F1 && key <= GLFW.GLFW_KEY_F25) return "F" + (key - GLFW.GLFW_KEY_F1 + 1);
        String n = GLFW.glfwGetKeyName(key, 0);
        return n != null ? n.toUpperCase(Locale.ROOT) : "Key " + key;
    }
}
