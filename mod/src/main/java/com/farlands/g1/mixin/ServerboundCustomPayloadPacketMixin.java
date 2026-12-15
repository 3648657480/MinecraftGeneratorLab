package com.farlands.g1.mixin;

import com.farlands.g1.net.FrameAckPayload;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(ServerboundCustomPayloadPacket.class)
public class ServerboundCustomPayloadPacketMixin {
    @ModifyArg(method = "<clinit>", at = @At(value = "INVOKE", ordinal = 0, target =
            "Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload;codec("
                    + "Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload$FallbackProvider;"
                    + "Ljava/util/List;)Lnet/minecraft/network/codec/StreamCodec;"), index = 1)
    private static List<CustomPacketPayload.TypeAndCodec<? super FriendlyByteBuf, ?>>
            farlands$registerPayloads(List<CustomPacketPayload.TypeAndCodec<? super FriendlyByteBuf, ?>> vanilla) {
        var types = new ArrayList<>(vanilla);
        types.add(new CustomPacketPayload.TypeAndCodec<>(FrameAckPayload.TYPE, FrameAckPayload.STREAM_CODEC));
        return types;
    }
}
