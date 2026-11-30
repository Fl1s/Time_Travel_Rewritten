package com.fl1s.rewritten.timetravel.client;

import com.fl1s.rewritten.timetravel.TimeTravel;
import com.fl1s.rewritten.timetravel.config.TimeTravelConfigNeoForge;
import com.fl1s.rewritten.timetravel.net.TimelineNet;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.network.PacketDistributor;

@Mod(value = TimeTravel.MOD_ID, dist = Dist.CLIENT)
@EventBusSubscriber(modid = TimeTravel.MOD_ID, value = Dist.CLIENT)
public class TimeTravelClientMod {
    public TimeTravelClientMod(ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, TimeTravelConfigNeoForge.CLIENT_SPEC);
        if (!ModList.get().isLoaded("configured")) {
            container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        }
    }

    @SubscribeEvent
    public static void onRegisterKeys(RegisterKeyMappingsEvent event) {
        for (KeyMapping key : TimelineClient.ALL_KEYS) event.register(key);
        TimelineNet.toServerSender = PacketDistributor::sendToServer;
    }

    @SubscribeEvent
    public static void onRegisterGuiLayers(RegisterGuiLayersEvent event) {
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(TimeTravel.MOD_ID, "timeline"), TimelineClient::render);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        TimelineClient.clientTick(Minecraft.getInstance());
    }

    @SubscribeEvent
    public static void vanishBegin(RenderLivingEvent.Pre<?, ?> event) {
        CloneVanishFx.begin(event.getEntity(), event.getPartialTick());
    }

    @SubscribeEvent
    public static void vanishEnd(RenderLivingEvent.Post<?, ?> event) {
        CloneVanishFx.end();
    }


    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            CloneVanishFx.renderWorld(event.getPoseStack(), event.getCamera().getPosition(), event.getPartialTick().getGameTimeDeltaPartialTick(false));
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        TimelineClient.reset();
    }
}
