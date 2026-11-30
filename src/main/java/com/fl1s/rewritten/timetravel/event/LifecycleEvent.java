package com.fl1s.rewritten.timetravel.event;

import com.fl1s.rewritten.timetravel.*;
import com.fl1s.rewritten.timetravel.commands.TimelineCommands;
import com.fl1s.rewritten.timetravel.compat.VoicechatCompat;
import com.fl1s.rewritten.timetravel.compat.VoicechatInteractionCompat;
import com.fl1s.rewritten.timetravel.data.Clones;
import com.fl1s.rewritten.timetravel.journal.BlockJournal;
import com.fl1s.rewritten.timetravel.journal.ProcessJournal;
import com.fl1s.rewritten.timetravel.mob.MobBinding;
import com.fl1s.rewritten.timetravel.mob.MobJournal;
import com.fl1s.rewritten.timetravel.mob.MobStateJournal;
import com.fl1s.rewritten.timetravel.mocap.MocapAdapter;
import com.fl1s.rewritten.timetravel.timeline.ChatTimeline;
import com.fl1s.rewritten.timetravel.util.TimelineSceneManager;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.network.Connection;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@EventBusSubscriber(modid = TimeTravel.MOD_ID)
public class LifecycleEvent {
    public static final Logger TIMELINE_LOGGER = LoggerFactory.getLogger("TimeTravel");

    public static void onServerStart(MinecraftServer server) {
        TimeTravel.resetSession();
        ProcessJournal.clear();
        TimeTravel.worldFolder = server.getWorldPath(LevelResource.ROOT);
        TimeTravel.config = TimeTravelConfig.load(TimeTravel.worldFolder);
        TimeTravel.timelineSceneManager = new TimelineSceneManager(TimeTravel.config);

        TimeTravelConfig c = TimeTravel.config;
        TimeTravel.isLooping = c.isLooping;
        TimeTravel.timelineTick = c.timelineTick;
        TimeTravel.dayTimeOrigin = c.dayTimeOrigin;
        TimeTravel.syncDayTime = c.syncDayTime;
        TimeTravel.jumpRequiresOp = c.jumpRequiresOp;
        TimeTravel.chainDeath = c.chainDeath;
        TimeTravel.jumpCooldownTicks = c.jumpCooldownTicks;
        TimeTravel.maxJumpTicks = c.maxJumpTicks;
        TimeTravel.cloneLookaheadTicks = c.cloneLookaheadTicks;

        TimeTravel.showTimelineInfo = c.showTimelineInfo;
        TimeTravel.displayTimeInTicks = c.displayTimeInTicks;
        TimeTravel.trackItems = c.trackItems;
        TimeTravel.entityTrackingDistance = c.entityTrackingDistance;
        TimeTravel.trackChat = c.trackChat;
        TimeTravel.oldSfx = c.oldSfx;
        TimeTravel.hurtPastSelves = c.hurtPastSelves;

        TimeTravel.voiceInteractionEnabled = c.voiceInteractionEnabled;
        TimeTravel.voiceInteractionThresholdDb = c.voiceInteractionThresholdDb;
        TimeTravel.voiceInteractionCooldownTicks = c.voiceInteractionCooldownTicks;
        TimeTravel.voiceAudioDistance = c.voiceAudioDistance;
        TimeTravel.showPlayerVoiceIcon = c.showPlayerVoiceIcon;
        TimeTravel.trackVoice = c.trackVoice;

        TimeTravel.timelineSceneManager.setRecordingPlayers(c.recordingPlayers);

        TimeTravel.server = server;
        TimeTravel.serverLevel = server.overworld();

        TimeTravel.JOURNALS.loadAll();
        MobBinding.load();

        MocapAdapter.init(server, TimeTravel.hurtPastSelves, TimeTravel.trackItems, TimeTravel.entityTrackingDistance);

        VoicechatInteractionCompat.resolveGameEvent();
        VoicechatCompat.loadAudio();
    }

    public static void onServerStopping() {
        TimeTravel.onServerStopping();
        if (TimeTravel.voiceChatLoaded) {
            try {
                VoicechatCompat.saveAudio().get(10, TimeUnit.SECONDS);
            } catch (TimeoutException e) {
                TimeTravel.TIMELINE_LOGGER.warn("Timed out saving voice audio on shutdown");
            } catch (Exception e) {
                TimeTravel.TIMELINE_LOGGER.error("Failed to save voice audio on shutdown", e);
            }
        }

        VoicechatCompat.shutdown();
    }

    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (event.getPlayer() instanceof ServerPlayer sp) BlockJournal.watch(sp, event.getPos());
    }

    @SubscribeEvent
    public static void onEquipmentChange(LivingEquipmentChangeEvent event) {
        if (event.getEntity() instanceof Mob mob) {
            MobStateJournal.onChanged(mob);
        }
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer sp) BlockJournal.watch(sp, event.getPos());
    }

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (event.getEntity() instanceof ServerPlayer sp) BlockJournal.watchLookTarget(sp);
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        MobJournal.onEntityDeath(event.getEntity(), event.getSource());
    }

    @SubscribeEvent
    public static void onServerChat(ServerChatEvent event) {
        ChatTimeline.onPlayerChat(event.getPlayer(), event.getRawText());
    }

    // Command registration handler
    @SubscribeEvent
    public static void registerCommands(RegisterCommandsEvent event) {
        TIMELINE_LOGGER.info("Registering TimeTravel commands (NeoForge)");
        TimelineCommands.register(event.getDispatcher());
    }

    // Server Tick handler
    @SubscribeEvent
    public static void onEndServerTick(ServerTickEvent.Post event) {
        TickNeoForgeEvent.onEndServerTick(event.getServer());
    }

    // Server Started handler
    @SubscribeEvent
    public static void onServerStart(ServerStartedEvent event) {
        onServerStart(event.getServer());
    }

    // Server Stopping handler
    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        onServerStopping();
    }

    // Player Join handler
    @SubscribeEvent
    public static void onPlayerJoin(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event) {
        // Cast the entity to ServerPlayer to access server-side fields/methods
        if (event.getEntity() instanceof ServerPlayer player) {
            // Get the network connection handler from the player
            ServerGamePacketListenerImpl connection = player.connection;
            MinecraftServer server = player.level().getServer(); // Get server from player

            PlayConnectionNeoForgeEvent.onJoin(connection, server);
        } else {
            TIMELINE_LOGGER.warn("PlayerLoggedInEvent received a non-ServerPlayer entity?");
        }
    }

    // Player Disconnect handler
    @SubscribeEvent
    public static void onPlayerDisconnect(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        // Cast the entity to ServerPlayer
        if (event.getEntity() instanceof ServerPlayer player) {
            // Get the network connection handler from the player
            ServerGamePacketListenerImpl connection = player.connection;

            PlayConnectionNeoForgeEvent.onDisconnect(connection);
        } else {
            TIMELINE_LOGGER.warn("PlayerLoggedOutEvent received a non-ServerPlayer entity?");
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer serverPlayer) {
            PlayerNeoForgeEvent.dimensionChange(serverPlayer);
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            PlayerNeoForgeEvent.respawn(sp);
        }
    }

    // FIXME - remove when mocap updates as it implements its own EmbeddedChannel
    @SubscribeEvent
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            if (Clones.is(player)) {
                try {
                    Connection conn = player.connection.getConnection();
                    if (conn.channel() == null) {
                        Field channelField = Connection.class.getDeclaredField("channel");
                        channelField.setAccessible(true);
                        channelField.set(conn, new EmbeddedChannel());
                        TIMELINE_LOGGER.debug("Injected EmbeddedChannel into FakePlayer connection to prevent NeoForge crashes.");
                    }
                } catch (Exception e) {
                    TIMELINE_LOGGER.error("Failed to inject dummy channel into FakePlayer", e);
                }
            }
        }
    }
}
