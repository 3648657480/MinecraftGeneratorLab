package com.farlands.g1.mixin;

import com.farlands.g1.net.FrameChangePayload;
import com.farlands.g1.net.WideChunkPayload;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ClientCommonPacketListener;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientboundCustomPayloadPacket.class)
public class ClientboundCustomPayloadPacketWideMixin {
    @Shadow public CustomPacketPayload payload() { throw new AssertionError(); }

    @Inject(method = "handle(Lnet/minecraft/network/protocol/common/ClientCommonPacketListener;)V", at = @At("HEAD"))
    private void farlands$traceFrameDispatch(ClientCommonPacketListener listener, CallbackInfo ci) {
        if (payload() instanceof FrameChangePayload frame) {
            LogUtils.getLogger().info("[Frame] frame-dispatch-v1 epoch={}", frame.epoch());
        }
    }

    @ModifyArg(method = "<clinit>", at = @At(value = "INVOKE", ordinal = 0, target =
            "Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload;codec("
                    + "Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload$FallbackProvider;"
                    + "Ljava/util/List;)Lnet/minecraft/network/codec/StreamCodec;"), index = 1)
    private static List<CustomPacketPayload.TypeAndCodec<? super RegistryFriendlyByteBuf, ?>>
            farlands$registerPayloads(List<CustomPacketPayload.TypeAndCodec<? super RegistryFriendlyByteBuf, ?>> vanilla) {
        var types = new ArrayList<>(vanilla);
        types.add(new CustomPacketPayload.TypeAndCodec<>(FrameChangePayload.TYPE, FrameChangePayload.STREAM_CODEC));
        types.add(new CustomPacketPayload.TypeAndCodec<>(WideChunkPayload.TYPE, WideChunkPayload.STREAM_CODEC));
        return types;
    }
}
