package com.farlands.g1.mixin;

import com.farlands.g1.net.FrameAckPayload;
import com.farlands.g1.net.FrameChangePayload;
import com.farlands.g1.client.ClientFrameSwitch;
import com.farlands.g1.client.ChunkTiming;
import com.farlands.g1.client.LightRingProbe;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.client.Minecraft;
import com.mojang.logging.LogUtils;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerFrameMixin {
    @Unique private static final Logger FARLANDS_FRAME_LOGGER = LogUtils.getLogger();
    @Unique private final Map<ResourceKey<Level>, Long> farlands$expectedFrameEpoch = new HashMap<>();

    @Unique private long farlands$chunkPacketStart;

    @Inject(method = "handleLevelChunkWithLight", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V"))
    private void farlands$beginChunkPacket(ClientboundLevelChunkWithLightPacket packet, CallbackInfo ci) {
        if (LightRingProbe.ENABLED) LightRingProbe.received(packet, ((ClientPacketListener) (Object) this).registryAccess());
        if (ChunkTiming.ENABLED) farlands$chunkPacketStart = System.nanoTime();
    }

    @Inject(method = "handleLevelChunkWithLight", at = @At("RETURN"))
    private void farlands$endChunkPacket(ClientboundLevelChunkWithLightPacket packet, CallbackInfo ci) {
        if (ChunkTiming.ENABLED) ChunkTiming.packetApplied(System.nanoTime() - farlands$chunkPacketStart);
    }

    @Shadow public abstract ClientLevel getLevel();
    @Shadow public abstract Connection getConnection();

    @Inject(method = "handleCustomPayload(Lnet/minecraft/network/protocol/common/custom/CustomPacketPayload;)V",
            at = @At("HEAD"), cancellable = true)
    private void farlands$receiveFrame(CustomPacketPayload payload, CallbackInfo ci) {
        if (!(payload instanceof FrameChangePayload frame)) {
            return;
        }
        ci.cancel();

        long epoch = frame.epoch();
        var dimension = getLevel().dimension();
        // The first observation can occur after the server level already advanced.
        long expected = farlands$expectedFrameEpoch.getOrDefault(dimension, epoch);
        FARLANDS_FRAME_LOGGER.info("[Frame] recv epoch={} origin=({},{},{}) expected={}", epoch,
                ClientFrameSwitch.describeOrigin(frame.originX()), ClientFrameSwitch.describeOrigin(frame.originY()),
                ClientFrameSwitch.describeOrigin(frame.originZ()),
                expected);
        if (epoch != expected) {
            FARLANDS_FRAME_LOGGER.warn("[Frame] epoch mismatch");
        }
        farlands$expectedFrameEpoch.put(dimension, epoch + 1);

        var minecraft = Minecraft.getInstance();
        var current = ((com.farlands.g1.client.ClientFrameLevel) getLevel()).farlands$frame();
        if (ClientFrameSwitch.enabled(minecraft, getLevel())
                || new java.math.BigInteger(frame.originY()).signum() != 0
                || current.origin().y().signum() != 0) {
            ClientFrameSwitch.enqueue(minecraft.packetProcessor(), (ClientPacketListener) (Object) this,
                    getLevel(), frame);
            return;
        }

        try {
            getConnection().send(new ServerboundCustomPayloadPacket(new FrameAckPayload(epoch)), future -> {
                if (!future.isSuccess()) {
                    FARLANDS_FRAME_LOGGER.error("[Frame] ack send failed epoch={}", epoch, future.cause());
                }
            });
        } catch (RuntimeException e) {
            FARLANDS_FRAME_LOGGER.error("[Frame] ack send failed epoch={}", epoch, e);
        }
    }
}
