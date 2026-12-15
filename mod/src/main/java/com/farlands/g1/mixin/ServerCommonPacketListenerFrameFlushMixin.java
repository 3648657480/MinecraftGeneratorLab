package com.farlands.g1.mixin;

import com.farlands.g1.net.FrameChangePayload;
import com.mojang.logging.LogUtils;
import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerCommonPacketListenerImpl.class)
abstract class ServerCommonPacketListenerFrameFlushMixin {
    @Shadow private volatile boolean suspendFlushingOnServerThread;

    @Unique private long farlands$frameSendStarted;
    @Unique private long farlands$frameAwaitingFlush;

    @Inject(method = "send(Lnet/minecraft/network/protocol/Packet;Lio/netty/channel/ChannelFutureListener;)V",
            at = @At("HEAD"))
    private void farlands$traceFrameSend(Packet<?> packet, ChannelFutureListener callback, CallbackInfo ci) {
        if (packet instanceof ClientboundCustomPayloadPacket custom && custom.payload() instanceof FrameChangePayload frame) {
            if (suspendFlushingOnServerThread) {
                farlands$frameSendStarted = System.nanoTime();
                farlands$frameAwaitingFlush = frame.epoch();
            }
            LogUtils.getLogger().info("[Frame] frame-flush-send-v1 epoch={} suspended={}",
                    frame.epoch(), suspendFlushingOnServerThread);
        }
    }

    @Inject(method = "resumeFlushing", at = @At("HEAD"))
    private void farlands$traceFrameFlush(CallbackInfo ci) {
        if (farlands$frameSendStarted == 0) return;
        LogUtils.getLogger().info("[Frame] frame-flush-resume-v1 epoch={} waitMs={}",
                farlands$frameAwaitingFlush, (System.nanoTime() - farlands$frameSendStarted) / 1_000_000.0);
        farlands$frameSendStarted = 0;
    }
}
