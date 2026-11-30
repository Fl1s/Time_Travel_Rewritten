package com.fl1s.rewritten.timetravel.events;

import net.minecraft.server.MinecraftServer;

public class LifecycleNeoForgeEvent {
    public static void onServerStart(MinecraftServer server) {
        LifecycleEvent.onServerStart(server);
    }

    public static void onServerStopping(MinecraftServer server) {
        LifecycleEvent.onServerStopping();
    }
}
