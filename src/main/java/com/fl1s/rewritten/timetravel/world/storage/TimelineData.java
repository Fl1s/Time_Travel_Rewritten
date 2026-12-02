package com.fl1s.rewritten.timetravel.world.storage;

import com.fl1s.rewritten.timetravel.TimeTravel;
import com.fl1s.rewritten.timetravel.data.PlayerData;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

public final class TimelineData {

    public String scenePrefix = "timeline_scene";
    public boolean firstStart = true;
    public boolean isLooping = false;
    public long timelineTick = 0;
    public long dayTimeOrigin = 0;
    public int nextVisitId = 1;
    public int dataVersion = 1;

    public Map<String, Long> marks = new LinkedHashMap<>();
    public Map<String, PlayerData> recordingPlayers = new HashMap<>();

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Path dataPath;

    private TimelineData() {
    }

    public static TimelineData load(Path worldDir) {
        dataPath = worldDir.resolve("timetravel_rewritten/timeline.json");
        TimelineData data = null;

        if (Files.exists(dataPath)) {
            try (Reader reader = Files.newBufferedReader(dataPath)) {
                data = GSON.fromJson(reader, TimelineData.class);
            } catch (Exception e) {
                TimeTravel.TIMELINE_LOGGER.error("Failed to load timeline data file", e);
            }
        }

        if (data == null) {
            data = new TimelineData();
            TimeTravel.TIMELINE_LOGGER.info("Timeline data file not found or invalid. Using defaults.");
        }

        if (data.recordingPlayers == null) data.recordingPlayers = new HashMap<>();
        if (data.marks == null) data.marks = new LinkedHashMap<>();

        data.recordingPlayers.values().forEach(PlayerData::initTransients);

        if (data.timelineTick < 0) data.timelineTick = 0;
        if (data.nextVisitId < 1) data.nextVisitId = 1;
        if (data.dataVersion < 1) data.dataVersion = 1;

        data.save();
        return data;
    }

    public void save() {
        if (dataPath == null) {
            TimeTravel.TIMELINE_LOGGER.error("Cannot save timeline data: dataPath is null (load() not called yet)");
            return;
        }
        try (Writer writer = Files.newBufferedWriter(dataPath)) {
            GSON.toJson(this, writer);
        } catch (IOException e) {
            TimeTravel.TIMELINE_LOGGER.error("Failed to save timeline data file", e);
        }
    }
}
