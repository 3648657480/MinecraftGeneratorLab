package com.farlands.g1.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record FrameAckPayload(long epoch) implements CustomPacketPayload {
    public static final Type<FrameAckPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("farlands", "frame_ack"));
    public static final StreamCodec<FriendlyByteBuf, FrameAckPayload> STREAM_CODEC =
            CustomPacketPayload.codec(FrameAckPayload::write, buf -> new FrameAckPayload(buf.readLong()));

    private void write(FriendlyByteBuf buf) {
        buf.writeLong(epoch);
    }

    @Override
    public Type<FrameAckPayload> type() {
        return TYPE;
    }
}
