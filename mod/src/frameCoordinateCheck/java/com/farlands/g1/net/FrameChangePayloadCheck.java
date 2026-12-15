package com.farlands.g1.net;

import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import java.math.BigInteger;
import java.util.Arrays;
import net.minecraft.network.FriendlyByteBuf;

public final class FrameChangePayloadCheck {
    private FrameChangePayloadCheck() {}

    public static void run() {
        BigInteger extreme = BigInteger.TEN.pow(307).shiftRight(4);
        BigInteger wide = BigInteger.ONE.shiftLeft(63);
        byte[] zero = BigInteger.ZERO.toByteArray();
        check(new FrameChangePayload(1, extreme.toByteArray(), zero, extreme.negate().toByteArray()));
        check(new FrameChangePayload(2, wide.toByteArray(), zero, wide.negate().toByteArray()));
        System.out.printf("PASS frame-change-payload-v1 origin bytes extreme=%d/%d wide=%d/%d%n",
                extreme.toByteArray().length, extreme.negate().toByteArray().length,
                wide.toByteArray().length, wide.negate().toByteArray().length);
    }

    private static void check(FrameChangePayload original) {
        var encoded = new FriendlyByteBuf(Unpooled.buffer());
        var reencoded = new FriendlyByteBuf(Unpooled.buffer());
        try {
            FrameChangePayload.STREAM_CODEC.encode(encoded, original);
            byte[] wire = ByteBufUtil.getBytes(encoded);
            var decoded = FrameChangePayload.STREAM_CODEC.decode(encoded);
            if (decoded.epoch() != original.epoch() || encoded.isReadable()
                    || !Arrays.equals(original.originX(), decoded.originX())
                    || !Arrays.equals(original.originY(), decoded.originY())
                    || !Arrays.equals(original.originZ(), decoded.originZ())) {
                throw new AssertionError("Frame payload changed during decode, epoch " + original.epoch());
            }
            FrameChangePayload.STREAM_CODEC.encode(reencoded, decoded);
            if (!Arrays.equals(wire, ByteBufUtil.getBytes(reencoded))) {
                throw new AssertionError("Frame payload changed during re-encode, epoch " + original.epoch());
            }
        } finally {
            reencoded.release();
            encoded.release();
        }
    }
}
