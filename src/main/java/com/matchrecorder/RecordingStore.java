package com.matchrecorder;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** Recordings live in .minecraft/matchrecorder/recordings/*.json */
public final class RecordingStore {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static Path dir() {
        Path d = FabricLoader.getInstance().getGameDir().resolve("matchrecorder").resolve("recordings");
        try { Files.createDirectories(d); } catch (IOException ignored) {}
        return d;
    }

    public static void save(Recording r) {
        try {
            Files.writeString(dir().resolve(r.id + ".json"), GSON.toJson(r));
        } catch (IOException e) {
            System.err.println("[MatchRecorder] Could not save recording: " + e);
        }
    }

    public static void delete(Recording r) {
        try { Files.deleteIfExists(dir().resolve(r.id + ".json")); } catch (IOException ignored) {}
    }

    public static List<Recording> loadAll() {
        List<Recording> out = new ArrayList<>();
        try (Stream<Path> s = Files.list(dir())) {
            s.filter(p -> p.toString().endsWith(".json")).forEach(p -> {
                try {
                    Recording r = GSON.fromJson(Files.readString(p), Recording.class);
                    if (r != null && r.id != null) out.add(r);
                } catch (Exception ignored) {}
            });
        } catch (IOException ignored) {}
        out.sort(Comparator.comparingLong((Recording r) -> r.startedAt).reversed());
        return out;
    }
}
