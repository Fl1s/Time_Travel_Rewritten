package com.fl1s.rewritten.timetravel.net.payload;

import com.fl1s.rewritten.timetravel.TimeTravel;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record TimelineHistoryPayload(long[] jumps) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<TimelineHistoryPayload> TYPE = new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(TimeTravel.MOD_ID, "history"));

    public static final StreamCodec<FriendlyByteBuf, TimelineHistoryPayload> CODEC = new StreamCodec<>() {
        @Override
        public TimelineHistoryPayload decode(FriendlyByteBuf buf) {
            int n = buf.readVarInt();
            long[] arr = new long[n];
            for (int i = 0; i < n; i++) arr[i] = buf.readLong();
            return new TimelineHistoryPayload(arr);
        }

        @Override
        public void encode(FriendlyByteBuf buf, TimelineHistoryPayload payload) {
            long[] arr = payload.jumps();
            buf.writeVarInt(arr.length);
            for (long v : arr) buf.writeLong(v);
        }
    };

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}