package com.fl1s.rewritten.timetravel.net;

import com.fl1s.rewritten.timetravel.TimeTravelConfig;
import com.fl1s.rewritten.timetravel.client.CloneVanishFx;
import com.fl1s.rewritten.timetravel.client.TimelineClient;
import com.fl1s.rewritten.timetravel.data.PlayerData;
import com.fl1s.rewritten.timetravel.net.client.DragonDeathClient;
import com.fl1s.rewritten.timetravel.net.client.HurtFlashClient;
import com.fl1s.rewritten.timetravel.net.client.WardenAnimClient;
import com.fl1s.rewritten.timetravel.net.payload.*;
import com.fl1s.rewritten.timetravel.util.TimeFormat;
import com.fl1s.rewritten.timetravel.TimeTravel;
import com.fl1s.rewritten.timetravel.mocap.MocapAdapter;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

public final class TimelineNet {
    private TimelineNet() {
    }

    public static BiConsumer<ServerPlayer, CustomPacketPayload> toPlayerSender;
    public static Consumer<CustomPacketPayload> toServerSender;

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1").optional();

        registrar.playToClient(TimelineSyncPayload.TYPE, TimelineSyncPayload.CODEC, (payload, context) -> context.enqueueWork(() -> TimelineClient.onSync(payload)));

        registrar.playToClient(CloneVanishPayload.TYPE, CloneVanishPayload.CODEC, (payload, context) -> context.enqueueWork(() -> CloneVanishFx.handle(payload)));

        registrar.playToClient(CloneAppearPayload.TYPE, CloneAppearPayload.CODEC, (payload, context) -> context.enqueueWork(() -> CloneVanishFx.handleAppear(payload)));

        registrar.playToClient(HurtFlashPayload.TYPE, HurtFlashPayload.CODEC, (payload, context) -> context.enqueueWork(() -> HurtFlashClient.handle(payload)));

        registrar.playToClient(WardenAnimPayload.TYPE, WardenAnimPayload.CODEC, (payload, context) -> context.enqueueWork(() -> WardenAnimClient.handle(payload)));

        registrar.playToClient(DragonDeathPayload.TYPE, DragonDeathPayload.CODEC, (payload, context) -> context.enqueueWork(() -> DragonDeathClient.handle(payload)));

        registrar.playToClient(StopDragonSoundPayload.TYPE, StopDragonSoundPayload.CODEC, (payload, context) -> context.enqueueWork(DragonDeathClient::stopDeathSound));

        registrar.playToClient(ClearChatPayload.TYPE, ClearChatPayload.CODEC, (payload, context) -> context.enqueueWork(TimelineClient::onClearChat));

        registrar.playToClient(TimelineHistoryPayload.TYPE, TimelineHistoryPayload.CODEC, (payload, context) -> context.enqueueWork(() -> TimelineClient.onSyncHistory(payload)));

        registrar.playToServer(ToggleTimelinePayload.TYPE, ToggleTimelinePayload.CODEC, (payload, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                TimelineNet.handleToggleRequest(player);
            }
        }));

        registrar.playToServer(JumpRequestPayload.TYPE, JumpRequestPayload.CODEC, (payload, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                TimelineNet.handleJumpRequest(player, payload.targetTick());
            }
        }));
    }

    public static void sendToPlayer(ServerPlayer player, CustomPacketPayload payload) {
        if (toPlayerSender == null) return;
        try {
            toPlayerSender.accept(player, payload);
        } catch (Throwable t) {
            TimeTravel.TIMELINE_LOGGER.debug("Could not send {} to {}: {}", payload.type().id(), player.getName().getString(), t.toString());
        }
    }

    public static void sendToServer(CustomPacketPayload payload) {
        if (toServerSender != null) toServerSender.accept(payload);
    }

    public static void handleToggleRequest(ServerPlayer player) {
        if (TimeTravel.timelineData == null) return;

        if (TimeTravelConfig.SERVER.jumpRequiresOp.get() && !player.hasPermissions(2)) {
            player.displayClientMessage(Component.translatable("message.timetravel_rewritten.no_permission"), true);
            return;
        }

        if (TimeTravel.isLooping) {
            TimeTravel.stopTimeline();
            player.displayClientMessage(Component.translatable("hud.timetravel_rewritten.panel_off"), true);
        } else {
            if (!MocapAdapter.isReady() || TimeTravel.serverLevel == null) {
                player.displayClientMessage(Component.literal("Motion Capture is not ready yet"), true);
                return;
            }
            TimeTravel.startTimeline();
            player.displayClientMessage(Component.translatable("hud.timetravel_rewritten.panel_on"), true);
        }
    }

    public static void handleJumpRequest(ServerPlayer player, long targetTick) {
        if (TimeTravel.timelineData == null || TimeTravel.timelineSceneManager == null) return;

        if (TimeTravelConfig.SERVER.jumpRequiresOp.get() && !player.hasPermissions(2)) {
            player.displayClientMessage(Component.translatable("message.timetravel_rewritten.no_permission"), true);
            return;
        }

        PlayerData pd = TimeTravel.timelineSceneManager.getRecordingPlayer(player.getName().getString());
        if (pd == null || !pd.getActive()) return;

        String error = TimeTravel.jumpTo(targetTick, player.getName().getString());
        if (error != null) {
            player.displayClientMessage(Component.literal(error), true);
        } else {
            player.displayClientMessage(Component.literal("-> " + TimeFormat.format(TimeTravel.timelineTick, TimeTravelConfig.CLIENT.displayTimeInTicks.getAsBoolean())), true);
        }
    }
}
