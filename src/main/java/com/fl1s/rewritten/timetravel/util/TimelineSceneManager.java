package com.fl1s.rewritten.timetravel.util;

import com.fl1s.rewritten.timetravel.TimeTravel;
import com.fl1s.rewritten.timetravel.data.PlayerData;
import com.fl1s.rewritten.timetravel.data.Visit;
import com.fl1s.rewritten.timetravel.world.storage.TimelineData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

import java.util.*;
import java.util.function.Consumer;

public class TimelineSceneManager {
    private final TimelineData timelineData;
    private final String scenePrefix;
    private Map<String, PlayerData> recordingPlayers;

    // Constructor to initialize recordingPlayers map
    public TimelineSceneManager(TimelineData timelineData) {
        this.timelineData = timelineData;
        this.scenePrefix = timelineData.scenePrefix;
        this.recordingPlayers = new HashMap<>();
    }

    // Method to add a player to the recordingPlayers map
    public void addPlayer(String playerName, Vec3 joinPosition) {
        if (playerName == null || playerName.isEmpty()) {
            TimeTravel.TIMELINE_LOGGER.error("Player name is null or empty. Skipping player addition.");
            return;
        }

        CompoundTag inventoryTag = new CompoundTag();

        PlayerData playerData = new PlayerData(playerName, playerName, playerName, joinPosition, inventoryTag);

        recordingPlayers.put(playerName, playerData);
    }

    // Method to generate playerSceneName for a given player
    public String getPlayerSceneName(String playerName) {
        return (playerName.startsWith(scenePrefix)) ? playerName : (scenePrefix + "_" + playerName).toLowerCase();
    }

    // Method to get all playerSceneNames for recordingPlayers
    public List<String> getAllPlayerSceneNames() {
        List<String> playerSceneNames = new ArrayList<>();
        for (PlayerData player : recordingPlayers.values()) {
            playerSceneNames.add(getPlayerSceneName(player.getName()));
        }
        return playerSceneNames;
    }

    public long[] buildJumpHistory() {
        List<long[]> pairs = new ArrayList<>();
        for (PlayerData pd : recordingPlayers.values()) {
            List<Visit> all = new ArrayList<>(pd.getVisits());
            if (pd.getCurrentVisit() != null) all.add(pd.getCurrentVisit());
            for (int i = 0; i + 1 < all.size(); i++) {
                Visit prev = all.get(i);
                Visit next = all.get(i + 1);
                if (prev.departDir != 0 || next.arrivalDir != 0) {
                    pairs.add(new long[]{prev.endTick, next.startTick});
                }
            }
        }
        Set<String> seen = new HashSet<>();
        List<long[]> uniq = new ArrayList<>();
        for (long[] p : pairs) {
            if (seen.add(p[0] + ":" + p[1])) uniq.add(p);
        }
        uniq.sort(Comparator.comparingLong(a -> a[0]));
        long[] arr = new long[uniq.size() * 2];
        for (int i = 0; i < uniq.size(); i++) {
            arr[i * 2] = uniq.get(i)[0];
            arr[i * 2 + 1] = uniq.get(i)[1];
        }
        return arr;
    }

    public void forEachPlayerSceneName(Consumer<String> action) {
        getAllPlayerSceneNames().forEach(action);
    }

    public Collection<PlayerData> getRecordingPlayers() {
        return recordingPlayers.values();
    }

    public PlayerData getRecordingPlayer(String playerName) {
        if (playerName == null) return null;
        PlayerData direct = recordingPlayers.get(playerName);
        if (direct != null) return direct;
        for (PlayerData pd : recordingPlayers.values()) {
            if (pd.getName().equalsIgnoreCase(playerName)) return pd;
        }
        return null;
    }

    // Method to perform an action for each recording player
    public void forEachRecordingPlayer(Consumer<PlayerData> action) {
        if (recordingPlayers == null) return;
        recordingPlayers.values().forEach(action);
    }

    // Method to set recording players with a new map
    public void setRecordingPlayers(Map<String, PlayerData> recordingPlayers) {
        this.recordingPlayers = recordingPlayers == null ? new HashMap<>() : recordingPlayers;
    }

    public void saveRecordingPlayers() {
        for (PlayerData pd : recordingPlayers.values()) {
            TimelineData.savePlayerFile(TimeTravel.worldFolder, pd);
        }
    }

    public void savePlayer(PlayerData pd) {
        TimelineData.savePlayerFile(TimeTravel.worldFolder, pd);
    }

}
