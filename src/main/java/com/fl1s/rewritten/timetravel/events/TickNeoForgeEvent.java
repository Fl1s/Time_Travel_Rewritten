package com.fl1s.rewritten.timetravel.events;

import net.minecraft.server.MinecraftServer;

public class TickNeoForgeEvent {
    public static void onEndServerTick(MinecraftServer server) {
        TickEvent.onEndServerTick();
    }
}
