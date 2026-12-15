package com.farlands.g1.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record FrameChangePayload(long epoch, byte[] originX, byte[] originY, byte[] originZ)
        implements CustomPacketPayload {

    public static final Type<FrameChangePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("farlands", "frame_change"));
    public static final StreamCodec<FriendlyByteBuf, FrameChangePayload> STREAM_CODEC =
            CustomPacketPayload.codec(FrameChangePayload::write, FrameChangePayload::read);

    private void write(FriendlyByteBuf buf) {
        buf.writeLong(epoch);
        buf.writeByteArray(originX);
        buf.writeByteArray(originY);
        buf.writeByteArray(originZ);
    }

    private static FrameChangePayload read(FriendlyByteBuf buf) {
        return new FrameChangePayload(buf.readLong(),
                buf.readByteArray(), buf.readByteArray(), buf.readByteArray());
    }

    @Override
    public Type<FrameChangePayload> type() {
        return TYPE;
    }
}
