package com.fl1s.rewritten.timetravel.mocap;

import com.fl1s.rewritten.timetravel.data.Skin;
import com.fl1s.rewritten.timetravel.TimeTravel;
import com.fl1s.rewritten.timetravel.entity.EntityJournal;
import com.fl1s.rewritten.timetravel.timeline.Timeline;
import com.fl1s.rewritten.timetravel.types.SkinTypes;
import com.fl1s.rewritten.timetravel.vehicle.VehicleSpawnJournal;
import net.minecraft.Util;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.mt1006.mocap.api.impl.controller.MocapControllerImpl;
import net.mt1006.mocap.api.v1.MocapAPI;
import net.mt1006.mocap.api.v1.controller.MocapController;
import net.mt1006.mocap.api.v1.controller.MocapPlaybackRoot;
import net.mt1006.mocap.api.v1.controller.config.MocapPlaybackConfig;
import net.mt1006.mocap.api.v1.controller.config.MocapPlayerNameHandling;
import net.mt1006.mocap.api.v1.controller.config.MocapRecordingConfig;
import net.mt1006.mocap.api.v1.controller.playable.MocapActiveRecording;
import net.mt1006.mocap.api.v1.controller.playable.MocapRecordingFile;
import net.mt1006.mocap.api.v1.io.CommandOutput;
import net.mt1006.mocap.api.v1.modifiers.MocapModifiers;
import net.mt1006.mocap.api.v1.modifiers.MocapPlayerSkin;
import net.mt1006.mocap.api.v1.modifiers.MocapTime;
import net.mt1006.mocap.api.v1.modifiers.MocapTimeModifiers;
import net.mt1006.mocap.mocap.actions.BreakBlock;
import net.mt1006.mocap.mocap.actions.PlaceBlock;
import net.mt1006.mocap.mocap.actions.RightClickBlock;
import net.mt1006.mocap.mocap.playing.PlaybackDataManager;
import net.mt1006.mocap.mocap.playing.PlaybackManager;
import net.mt1006.mocap.mocap.playing.playable.RecordingFile;
import net.mt1006.mocap.mocap.playing.playback.PlaybackRoot;
import net.mt1006.mocap.mocap.playing.playable.ActiveRecording;
import net.mt1006.mocap.mocap.playing.playback.RecordingPlayback;
import net.mt1006.mocap.mocap.playing.skins.MineSkinSkins;
import net.mt1006.mocap.mocap.recording.RecordingContext;
import net.mt1006.mocap.mocap.recording.RecordingManager;
import net.mt1006.mocap.utils.ProfileUtils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Single point of contact with the Motion Capture mod.
 * <p>
 * All {@code net.mt1006.mocap.*} imports live here so that a Mocap API change
 * (or a change to the impl casts this mod relies on, e.g. {@code ActiveRecording}
 * and {@code PlaybackRoot}) needs to be fixed in one file instead of being
 * scattered across {@code TimeTravel} and {@code LifecycleEvent}.
 * <p>
 * Motion Capture records vehicles, projectiles and items but does not play them
 * back: playback of every tracked entity is delegated to the mod's own journals
 * ({@link EntityJournal},
 * {@link VehicleSpawnJournal}), so a backward
 * time jump can discard TNT, arrows and loot that mocap would otherwise leave
 * orphaned in the world.
 */
public final class MocapAdapter {
    private MocapAdapter() {
    }

    private static MocapController controller;
    private static final Map<String, MocapActiveRecording> activeRecordings = new ConcurrentHashMap<>();
    private static final Map<String, MocapRecordingFile> recordingFileCache = new ConcurrentHashMap<>();
    private static final Map<String, PreparedRecording> preparedRecordings = new ConcurrentHashMap<>();
    private static final Map<String, MocapPlayerSkin> skinCache = new ConcurrentHashMap<>();

    public static void init(MinecraftServer server, boolean hurtPastSelves,
                            boolean trackItems, int entityTrackingDistance) {
        MocapAPI.executeAfterInit(() -> {
            controller = new MocapControllerImpl(server, TimeTravel.MOD_ID);

            controller.setSetting("experimental_release_warning", "false");
            controller.setSetting("start_as_recorded", "true");
            controller.setSetting("assign_player_name", "true");
            controller.setSetting("start_instantly", "true");
            controller.setSetting("on_death", "continue_synced");
            controller.setSetting("on_change_dimension", "split_recording");
            controller.setSetting("chat_recording", "false");
            controller.setSetting("chat_playback", "false");
            controller.setSetting("invulnerable_playback", String.valueOf(!hurtPastSelves));
            controller.setSetting("use_creative_game_mode", String.valueOf(!hurtPastSelves));
            controller.setSetting("entity_tracking_distance", "1");
            controller.setSetting("hit_range", "0");
            controller.setSetting("block_initialization", "false");
            controller.setSetting("drop_from_blocks", "false");

            updateEntitiesToTrack(trackItems, entityTrackingDistance);

            try {
                Class.forName("net.mt1006.mocap.mocap.playing.playback.PlaybackRoot");
                Class.forName("net.mt1006.mocap.mocap.playing.playable.ActiveRecording");
            } catch (ClassNotFoundException ignored) {
            }

            if (TimeTravel.isLooping) {
                Timeline.warmupRecordings();
            }
            TimeTravel.TIMELINE_LOGGER.info("Mocap API controller initialized");
        });
    }

    public static boolean isReady() {
        return controller != null;
    }

    public static void reset() {
        activeRecordings.clear();
        recordingFileCache.clear();
        preparedRecordings.clear();
        skinCache.clear();
    }

    public static void warmupSkin(Skin skin) {
        if (skin == null) return;

        Util.ioPool().execute(() -> {
            try {
                getCachedSkin(skin);

                if (skin.skinType == SkinTypes.NAME && skin.value != null && !skin.value.isBlank()) {
                    ProfileUtils.getProfile(TimeTravel.server, MocapPlayerNameHandling.IGNORE_AND_REPLACE_CASING, skin.value, true);
                } else if (skin.skinType == SkinTypes.MINESKIN) {
                    MineSkinSkins.getProperty(skin.value);
                }
            } catch (Exception e) {
                TimeTravel.TIMELINE_LOGGER.error("Failed to warm up mocap skin '{}'", skin.value, e);
            }
        });
    }

    private static MocapPlayerSkin getCachedSkin(Skin skin) {
        if (skin == null) return MocapPlayerSkin.fromPlayer("");
        String key = skin.skinType.name() + ":" + skin.value;
        return skinCache.computeIfAbsent(key, k -> switch (skin.skinType) {
            case MINESKIN -> MocapPlayerSkin.fromMineSkin(skin.value);
            case FILE -> MocapPlayerSkin.fromFile(skin.value);
            default -> MocapPlayerSkin.fromPlayer(skin.value);
        });
    }

    private static void touchFilePageCache(String name) {
        if (TimeTravel.worldFolder == null || name == null || name.isBlank()) return;
        Path path = TimeTravel.worldFolder.resolve("mocap_files").resolve("recordings").resolve(name + ".mcmocap_rec");
        Util.ioPool().execute(() -> {
            if (!Files.exists(path)) return;
            byte[] buf = new byte[8192];
            try (var in = Files.newInputStream(path)) {
                while (in.read(buf) != -1) {
                }
            } catch (Exception ignored) {
            }
        });
    }

    public static void warmupRecordings(Collection<String> names) {
        if (controller == null || names == null || names.isEmpty()) return;
        for (String name : names) {
            if (name == null || name.isBlank()) continue;

            MocapRecordingFile file = getRecordingFileCached(name);
            if (!(file instanceof RecordingFile recordingFile)) continue;

            try {
                PlaybackDataManager dataManager = new PlaybackDataManager();

                if (dataManager.loadRecording(CommandOutput.LOGS, recordingFile)) {
                    preparedRecordings.put(name, new PreparedRecording(recordingFile, dataManager));
                } else {
                    preparedRecordings.remove(name);
                    TimeTravel.TIMELINE_LOGGER.warn("Failed to preload mocap recording '{}'", name);
                }
            } catch (Exception e) {
                preparedRecordings.remove(name);
                TimeTravel.TIMELINE_LOGGER.error("Failed to preload mocap recording '{}'", name, e);
            }
        }
    }

    public static void updateEntitiesToTrack(boolean items, int entityTrackingDistance) {
        if (controller == null) return;
        String trackEntities = "@vehicles" + (items ? ";@items" : "");
        controller.setSetting("track_entities", trackEntities);
        controller.setSetting("play_entities", "");
        controller.setSetting("entity_tracking_distance", String.valueOf(items ? entityTrackingDistance : 1));
    }

    public static void setInvulnerablePlayback(boolean invulnerable, boolean creative) {
        if (controller == null) return;
        controller.setSetting("invulnerable_playback", String.valueOf(invulnerable));
        controller.setSetting("use_creative_game_mode", String.valueOf(creative));
    }

    public static void startRecording(ServerPlayer player, String playerName) {
        if (controller == null) {
            TimeTravel.TIMELINE_LOGGER.error("Mocap controller not ready, cannot record for {}", playerName);
            return;
        }
        MocapRecordingConfig recConfig = MocapRecordingConfig.createFromSettings();
        MocapActiveRecording recording = controller.startRecording(player, recConfig, true);
        if (recording != null) {
            activeRecordings.put(playerName, recording);
        } else {
            TimeTravel.TIMELINE_LOGGER.error("Failed to start mocap recording for player: {}", playerName);
        }
    }

    public static final class RecordingHandle {
        private final MocapActiveRecording rec;

        private RecordingHandle(MocapActiveRecording rec) {
            this.rec = rec;
        }
    }

    public static List<RecordingHandle> stopAllRecordings(String playerName) {
        List<RecordingHandle> result = new ArrayList<>();
        CommandOutput out = CommandOutput.LOGS;

        MocapActiveRecording primaryRec = activeRecordings.remove(playerName);
        if (primaryRec != null && primaryRec.isValid()) {
            RecordingContext ctx = ((ActiveRecording) primaryRec).ctx;
            ctx.stop(out);
            if (ctx.state == RecordingContext.State.WAITING_FOR_DECISION) {
                result.add(new RecordingHandle(primaryRec));
            } else {
                TimeTravel.TIMELINE_LOGGER.warn("Primary recording for '{}' failed to stop properly (state: {}). Skipping save.",
                        playerName, ctx.state);
            }
        } else {
            TimeTravel.TIMELINE_LOGGER.warn("No primary mocap recording found for player: {}", playerName);
        }

        List<RecordingContext> splitContexts = new ArrayList<>();
        for (RecordingContext ctx : new ArrayList<>(RecordingManager.allContexts())) {
            if (!ctx.source.name.equals("+" + TimeTravel.MOD_ID)) continue;
            if (!ctx.recordedPlayer.getName().getString().equals(playerName)) continue;
            if (ctx.isRemoved()) continue;
            splitContexts.add(ctx);
        }

        for (RecordingContext ctx : splitContexts) {
            ctx.stop(out);
            if (ctx.state == RecordingContext.State.WAITING_FOR_DECISION) {
                result.add(new RecordingHandle(ActiveRecording.get(ctx)));
            } else {
                TimeTravel.TIMELINE_LOGGER.warn("Split context for {} in unexpected state: {}, skipping", playerName, ctx.state);
            }
        }

        return result;
    }

    public static boolean save(RecordingHandle handle, String name) {
        if (handle == null) return false;
        try {
            stripBlockActions(handle.rec);
            MocapRecordingFile file = handle.rec.save(CommandOutput.LOGS, name);
            if (file != null) {
                recordingFileCache.put(name, file);
                preparedRecordings.remove(name);
                touchFilePageCache(name);
                return true;
            }
            return false;
        } catch (Exception e) {
            TimeTravel.TIMELINE_LOGGER.error("Failed to save recording '{}'", name, e);
            return false;
        }
    }

    public static void discard(RecordingHandle handle) {
        if (handle == null) return;
        try {
            handle.rec.discard(CommandOutput.LOGS);
        } catch (Exception ignored) {
        }
    }

    public static void discardAllRecordings(String playerName) {
        MocapActiveRecording primary = activeRecordings.remove(playerName);
        if (primary != null) {
            try {
                primary.discard(CommandOutput.LOGS);
            } catch (Exception ignored) {
            }
        }
        for (RecordingContext ctx : new ArrayList<>(RecordingManager.allContexts())) {
            if (!ctx.source.name.equals("+" + TimeTravel.MOD_ID)) continue;
            if (!ctx.recordedPlayer.getName().getString().equals(playerName)) continue;
            if (ctx.isRemoved()) continue;
            try {
                ctx.stop(CommandOutput.LOGS);
            } catch (Exception ignored) {
            }
        }
    }

    public static void deleteRecording(String name) {
        recordingFileCache.remove(name);
        preparedRecordings.remove(name);

        try {
            MocapRecordingFile file = MocapRecordingFile.get(CommandOutput.LOGS, name);
            if (file != null && file.exists()) file.remove(CommandOutput.LOGS);
        } catch (Exception e) {
            TimeTravel.TIMELINE_LOGGER.error("Failed to delete recording {}", name, e);
        }
    }

    private static void stripBlockActions(MocapActiveRecording rec) {
        try {
            if (!(rec instanceof ActiveRecording active) || active.ctx == null) return;
            Predicate<Object> isWorldAction = a -> a instanceof PlaceBlock
                    || a instanceof BreakBlock || a instanceof RightClickBlock;
            active.ctx.data.actions.removeIf(isWorldAction);
            active.ctx.data.blockActions.removeIf(isWorldAction);
        } catch (Exception e) {
            TimeTravel.TIMELINE_LOGGER.error("Failed to strip block actions from a recording", e);
        }
    }

    private static MocapRecordingFile getRecordingFileCached(String recordingName) {
        MocapRecordingFile cached = recordingFileCache.get(recordingName);
        if (cached != null && cached.exists()) return cached;
        MocapRecordingFile file = MocapRecordingFile.get(CommandOutput.LOGS, recordingName);
        if (file != null && file.exists()) {
            recordingFileCache.put(recordingName, file);
            return file;
        }
        recordingFileCache.remove(recordingName);
        preparedRecordings.remove(recordingName);
        return null;
    }

    public static ClonePlayback startPlayback(String recordingName, String nickname, Skin skin,
                                              int delayTicks) {
        if (controller == null) return null;

        MocapRecordingFile file = getRecordingFileCached(recordingName);
        if (file == null) {
            return null;
        }

        MocapPlayerSkin mocapSkin = getCachedSkin(skin);
        MocapModifiers modifiers = MocapModifiers.playerName(nickname).withPlayerSkin(mocapSkin);
        MocapTimeModifiers timeMods = modifiers.getTimeModifiers();
        if (delayTicks > 0) {
            timeMods = timeMods.withStartDelay(MocapTime.fromTicks(delayTicks));
        }
        modifiers = modifiers.withTimeModifiers(timeMods);

        try {
            PreparedRecording prepared = preparedRecordings.get(recordingName);
            MocapPlaybackRoot root;

            if (prepared != null && prepared.file == file) {
                var playback = RecordingPlayback.start(
                        controller.getCommandInfo(),
                        true,
                        prepared.dataManager,
                        prepared.dataManager.getRecording(file),
                        MocapPlaybackConfig.createFromSettings(),
                        modifiers,
                        null
                );

                root = playback != null
                        ? PlaybackManager.addPlayback((RecordingFile) file, playback, false)
                        : null;
            } else {
                root = file.startPlayback(controller.getCommandInfo(), modifiers);
            }

            if (root == null) return null;
            return new ClonePlaybackImpl(root);
        } catch (Exception e) {
            TimeTravel.TIMELINE_LOGGER.error("Failed to start clone '{}': {}", recordingName, e.getMessage(), e);
            return null;
        }
    }

    private record ClonePlaybackImpl(MocapPlaybackRoot root) implements ClonePlayback {

        @Override
        public boolean isFinished() {
            return root.isFinished();
        }

        @Override
        public void stop() {
            root.stop();
        }

        @Override
        public void tick(int count) {
            if (!(root instanceof PlaybackRoot playbackRoot)) return;
            for (int i = 0; i < count && !root.isFinished(); i++) {
                playbackRoot.tick();
            }
        }
    }

    private record PreparedRecording(RecordingFile file, PlaybackDataManager dataManager) {}
}