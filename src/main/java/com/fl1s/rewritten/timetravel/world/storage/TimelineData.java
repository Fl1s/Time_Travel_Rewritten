package com.fl1s.rewritten.timetravel.world.storage;

import com.fl1s.rewritten.timetravel.TimeTravel;
import com.fl1s.rewritten.timetravel.data.PlayerData;
import com.fl1s.rewritten.timetravel.util.JsonStore;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.io.IOException;

public final class TimelineData {
    public String scenePrefix = "timeline_scene";
    public boolean firstStart = true;
    public boolean isLooping = false;
    public long timelineTick = 0;
    public long dayTimeOrigin = 0;
    public int nextVisitId = 1;
    public int dataVersion = 2;
    public Map<String, Long> marks = new LinkedHashMap<>();

    public Map<String, PlayerData> recordingPlayers;

    private static Path dataPath;

    private TimelineData() {
    }

    public static TimelineData load(Path worldDir) {
        dataPath = worldDir.resolve("timetravel_rewritten/timeline.json");
        TimelineData data = null;

        if (Files.exists(dataPath)) {
            data = JsonStore.load(dataPath, TimelineData.class);
        }

        if (data == null) {
            data = new TimelineData();
            TimeTravel.TIMELINE_LOGGER.info("Timeline data file not found or invalid. Using defaults.");
        }

        if (data.recordingPlayers != null && !data.recordingPlayers.isEmpty()) {
            TimeTravel.TIMELINE_LOGGER.info("Migrating {} legacy player(s) to perplayer files", data.recordingPlayers.size());
            for (PlayerData pd : data.recordingPlayers.values()) {
                savePlayerFile(worldDir, pd);
            }
            data.recordingPlayers = null;
        }

        if (data.marks == null) data.marks = new LinkedHashMap<>();
        if (data.timelineTick < 0) data.timelineTick = 0;
        if (data.nextVisitId < 1) data.nextVisitId = 1;
        if (data.dataVersion < 2) data.dataVersion = 2;

        data.save();
        return data;
    }

    public void save() {
        if (dataPath == null) {
            TimeTravel.TIMELINE_LOGGER.error("Cannot save timeline data: dataPath is null (load() not called yet)");
            return;
        }
        JsonStore.save(dataPath, this, TimelineData.class);
    }

    public static Path playersDir(Path worldDir) {
        return worldDir.resolve("timetravel_rewritten/players");
    }

    public static Path playerFile(Path worldDir, String name) {
        return playersDir(worldDir).resolve(name.toLowerCase() + ".json");
    }

    public static PlayerData loadPlayer(Path worldDir, String name) {
        Path f = playerFile(worldDir, name);
        if (!Files.exists(f)) return null;
        PlayerData pd = JsonStore.load(f, PlayerData.class);
        if (pd != null) pd.initTransients();
        return pd;
    }

    public static void savePlayerFile(Path worldDir, PlayerData pd) {
        if (pd == null || worldDir == null) return;
        JsonStore.save(playerFile(worldDir, pd.getName()), pd, PlayerData.class);
    }

    public static Map<String, PlayerData> loadAllPlayers(Path worldDir) {
        Map<String, PlayerData> out = new HashMap<>();
        if (worldDir == null) return out;
        Path dir = playersDir(worldDir);
        if (!Files.isDirectory(dir)) return out;
        try (var stream = Files.list(dir)) {
            stream.filter(p -> p.getFileName().toString().endsWith(".json"))
                    .forEach(p -> {
                        PlayerData pd = JsonStore.load(p, PlayerData.class);
                        if (pd != null) {
                            pd.initTransients();
                            out.put(pd.getName(), pd);
                        }
                    });
        } catch (IOException e) {
            TimeTravel.TIMELINE_LOGGER.error("Failed to scan players dir", e);
        }
        return out;
    }
}
