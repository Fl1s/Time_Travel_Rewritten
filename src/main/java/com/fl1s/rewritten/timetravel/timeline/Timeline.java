package com.fl1s.rewritten.timetravel.timeline;

import com.fl1s.rewritten.timetravel.*;
import com.fl1s.rewritten.timetravel.api.TimelineEventBus;
import com.fl1s.rewritten.timetravel.clone.CloneManager;
import com.fl1s.rewritten.timetravel.clone.CloneTracks;
import com.fl1s.rewritten.timetravel.compat.VoicechatCompat;
import com.fl1s.rewritten.timetravel.compat.VoicechatInteractionCompat;
import com.fl1s.rewritten.timetravel.data.PlayerData;
import com.fl1s.rewritten.timetravel.data.ReplayState;
import com.fl1s.rewritten.timetravel.data.TimelineSession;
import com.fl1s.rewritten.timetravel.entity.EntityJournal;
import com.fl1s.rewritten.timetravel.journal.*;
import com.fl1s.rewritten.timetravel.journal.mob.MobJournal;
import com.fl1s.rewritten.timetravel.journal.mob.MobSpawnJournal;
import com.fl1s.rewritten.timetravel.journal.mob.MobStateJournal;
import com.fl1s.rewritten.timetravel.journal.mob.MobTrailJournal;
import com.fl1s.rewritten.timetravel.mob.*;
import com.fl1s.rewritten.timetravel.mocap.MocapAdapter;
import com.fl1s.rewritten.timetravel.util.TimeFormat;
import com.fl1s.rewritten.timetravel.vehicle.VehicleSpawnJournal;
import com.fl1s.rewritten.timetravel.vehicle.VehicleTrailJournal;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameRules;

import java.util.ArrayList;
import java.util.List;
/**
 * Core timeline: shared clock, jump orchestration, and per-server-tick work.
 */
public final class Timeline {

    public void start() {
        if (TimeTravel.isLooping) {
            TimeTravel.TIMELINE_LOGGER.info("Timeline already running");
            return;
        }
        if (!MocapAdapter.isReady()) {
            TimeTravel.TIMELINE_LOGGER.error("Mocap controller is not ready yet - cannot start timeline");
            return;
        }

        TimeTravel.isLooping = true;
        TimeTravel.timelineData.isLooping = true;
        long sleepOffset = CloneTracks.sleepOffsetAt(TimeTravel.timelineTick);
        TimeTravel.dayTimeOrigin = TimeTravel.serverLevel.getDayTime() - TimeTravel.timelineTick - sleepOffset;
        TimeTravel.timelineData.dayTimeOrigin = TimeTravel.dayTimeOrigin;

        MobSpawnJournal.snapshotInitial();
        MobStateJournal.snapshotInitial();
        MobTrailJournal.seedInitial();
        BlockEntityJournal.snapshotInitial();
        WeatherJournal.snapshotInitial();
        VehicleSpawnJournal.snapshotInitial();
        VehicleTrailJournal.seedInitial();
        RedstoneJournal.rebuildUpcoming();

        TimelineSession s = TimeTravel.session();
        CloneManager clones = s.clones;
        clones.setIdle(false);
        clones.markNeedsRebuild();

        TimeTravel.forEachOnlineRecorded(s.visits::beginVisit);
        TimeTravel.JOURNALS.rebuildUpcomingAll();
        if (TimeTravel.timelineSceneManager != null) {
            warmupRecordings();
        }
        ProcessJournal.snapshotOrigins(TimeTravel.server.getPlayerList().getPlayers());
        TimeTravel.timelineData.save();
        TimeTravel.broadcastSync();
        TimeTravel.TIMELINE_LOGGER.info("Timeline started at tick {}", TimeTravel.timelineTick);
        TimelineEventBus.fireStart();
    }

    public void stop() {
        if (!TimeTravel.isLooping) return;
        TimeTravel.TIMELINE_LOGGER.info("Stopping timeline at tick {}", TimeTravel.timelineTick);

        TimelineSession s = TimeTravel.session();
        BlockJournal.flushWatches();
        MobTrailJournal.releaseAll();
        s.visits.endAllVisits();
        s.clones.stopAll();
        s.clones.clearPending();
        TimeTravel.JOURNALS.saveAll();
        MobBinding.save();

        TimeTravel.isLooping = false;
        TimeTravel.timelineData.isLooping = false;
        TimeTravel.timelineData.timelineTick = TimeTravel.timelineTick;
        TimeTravel.timelineSceneManager.saveRecordingPlayers();
        VoicechatInteractionCompat.clearCooldowns();
        TimeTravel.timelineData.save();
        TimeTravel.broadcastSync();
        TimelineEventBus.fireStop();
    }

    public void reset() {
        stop();
        TimelineSession s = TimeTravel.session();
        s.clones.stopAll();
        s.clones.clearPending();

        TimeTravel.removeAllRecordings();
        TimeTravel.JOURNALS.clearAll();
        ReplayState.reset();
        RedstoneJournal.clear();
        MobBinding.clear();
        VoicechatCompat.deleteAllAudio();
        TimeTravel.timelineSceneManager.forEachRecordingPlayer(pd -> pd.getVisits().clear());
        TimeTravel.timelineSceneManager.saveRecordingPlayers();

        TimeTravel.timelineTick = 0;
        TimeTravel.timelineData.timelineTick = 0;
        TimeTravel.timelineData.nextVisitId = 1;
        TimeTravel.timelineSceneManager.forEachRecordingPlayer(pd -> pd.setLastJumpServerTick(-1));
        s.lastJumpOrigin = -1;
        s.clones.markNeedsRebuild();
        TimeTravel.timelineData.save();
        TimeTravel.broadcastSync();
    }

    public String jumpTo(long target, String initiatorName) {
        if (!TimeTravel.isLooping) return "Timeline is not running (use /timetravel start)";
        if (!MocapAdapter.isReady()) return "Mocap is not ready yet";

        target = Math.max(0, target);
        if (TimeTravelConfig.SERVER.maxJumpTicks.get() > 0) {
            long min = Math.max(0, TimeTravel.timelineTick - TimeTravelConfig.SERVER.maxJumpTicks.get());
            long max = TimeTravel.timelineTick + TimeTravelConfig.SERVER.maxJumpTicks.get();
            target = Math.clamp(target, min, max);
        }
        if (target == TimeTravel.timelineTick) return "Already at " + TimeFormat.clock(target);

        TimelineSession s = TimeTravel.session();
        PlayerData initiatorPd = TimeTravel.timelineSceneManager.getRecordingPlayer(initiatorName);
        long nowServerTick = TimeTravel.server.getTickCount();
        if (initiatorPd != null) {
            int cooldown = TimeTravelConfig.SERVER.jumpCooldownTicks.get();
            if (cooldown > 0 && initiatorPd.getLastJumpServerTick() >= 0
                    && nowServerTick - initiatorPd.getLastJumpServerTick() < cooldown) {
                ServerPlayer player = TimeTravel.server.getPlayerList().getPlayerByName(initiatorName);
                if (player != null) {
                    player.displayClientMessage(Component.translatable("hud.timetravel_rewritten.jump_cooldown"), true);
                }
                return "Jump is on cooldown";
            }
            initiatorPd.setLastJumpServerTick(nowServerTick);
        }

        long from = TimeTravel.timelineTick;
        s.lastJumpOrigin = from;
        int dir = target > from ? 1 : -1;
        TimeTravel.TIMELINE_LOGGER.info("Time jump by {}: {} -> {}", initiatorName, from, target);

        TimelineEventBus.fireBeforeJump(from, target);
        BlockJournal.flushWatches();
        BlockJournal.beforeJump();
        EntityJournal.fastForward(from, target);
        MobJournal.fastForward(from, target);
        ProcessJournal.beforeJump();
        s.visits.endAllVisits(dir);

        CloneManager clones = s.clones;
        clones.stopAll();

        TimeTravel.timelineTick = target;
        TimeTravel.timelineData.timelineTick = target;
        if (TimeTravelConfig.SERVER.syncDayTime.getAsBoolean() && TimeTravel.serverLevel.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)) {
            long sleepOffset = CloneTracks.sleepOffsetAt(target);
            TimeTravel.serverLevel.setDayTime(TimeTravel.dayTimeOrigin + target + sleepOffset);
        }
        clones.setIdle(false);

        TimeTravel.JOURNALS.onJumpAll(from, target);
        if (target < from) EffectJournal.onJumpBack(target);
        TimeTravel.broadcastStopDragonSound();

        TimeTravel.forEachOnlineRecorded((p, pd) -> s.visits.beginVisit(p, pd, dir));
        clones.rebuild();
        clones.flushPending();
        clones.flushSounds();

        TimeTravel.broadcastSync();
        TimelineEventBus.fireAfterJump(from, target);

        if (TimeTravelConfig.CLIENT.showTimelineMessages.get()) {
            String msg = initiatorName + " jumped " + (target > from ? "forward" : "back") + " to "
                    + TimeFormat.format(target, TimeTravelConfig.CLIENT.displayTimeInTicks.getAsBoolean()) + " ("
                    + TimeFormat.delta(target - from, TimeTravelConfig.CLIENT.displayTimeInTicks.getAsBoolean()) + ")";
            TimeTravel.server.getPlayerList().broadcastSystemMessage(Component.literal(msg), false);
        }
        return null;
    }

    public static void warmupRecordings() {
        if (TimeTravel.timelineSceneManager == null || !MocapAdapter.isReady()) return;

        List<String> recNames = new ArrayList<>();
        TimeTravel.timelineSceneManager.forEachRecordingPlayer(pd -> {
            if (pd.getSkin() != null) {
                MocapAdapter.warmupSkin(pd.getSkin());
            }
            for (var v : pd.getVisits()) {
                for (var p : v.pieces) {
                    if (p.recording != null && !p.recording.isBlank()) {
                        recNames.add(p.recording);
                    }
                }
            }
        });
        MocapAdapter.warmupRecordings(recNames);
    }

    public void tick() {
        TimelineSession s = TimeTravel.session();
        Runnable task;
        while ((task = s.delayedTasks.poll()) != null) {
            try {
                task.run();
            } catch (Exception e) {
                TimeTravel.TIMELINE_LOGGER.error("Error executing delayed task", e);
            }
        }

        BlockJournal.flushWatches();

        if (!TimeTravel.isLooping || !MocapAdapter.isReady()) return;

        CloneManager clones = s.clones;
        if (TimeTravel.countOnlineRecorded() == 0) {
            if (!clones.isIdle()) {
                clones.setIdle(true);
                clones.stopAll();
                clones.markNeedsRebuild();
            }
            return;
        }
        clones.setIdle(false);

        if (clones.consumeNeedsRebuild()) clones.rebuild();
        clones.flushPending();
        clones.flushSounds();

        TimeTravel.timelineTick++;
        TimeTravel.timelineData.timelineTick = TimeTravel.timelineTick;
        CloneTracks.pollAll();
        CloneTracks.applySleepSkipsAll();
        clones.replayEvents();
        TimeTravel.JOURNALS.tickAll();

        clones.tickActive();
        CloneTracks.applyHealthAll();
        if (TimeTravelConfig.SERVER.trackVoice.getAsBoolean()) VoicechatCompat.onTick();
        s.deathChain.tick();

        if (TimeTravel.timelineTick % 20 == 0) TimeTravel.broadcastSync();
        if (TimeTravel.timelineTick % 1200 == 0) TimeTravel.timelineData.save();
        if (TimeTravel.timelineTick % 1200 == 0) MobBinding.prune();
        if (TimeTravel.timelineTick % 6000 == 0) {
            TimeTravel.JOURNALS.saveIfDirtyAll();
            MobBinding.saveIfDirty();
            TimeTravel.timelineSceneManager.saveRecordingPlayers();
        }
    }
}
