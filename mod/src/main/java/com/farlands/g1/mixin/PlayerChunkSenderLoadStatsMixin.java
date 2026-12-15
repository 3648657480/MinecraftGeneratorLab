package com.farlands.g1.mixin;

import com.farlands.g1.window.FarTeleport;
import com.farlands.g1.window.LoadingWindow;
import com.farlands.g1.window.SenderSample;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerChunkSender.class)
abstract class PlayerChunkSenderLoadStatsMixin implements LoadingWindow.SendStats, SenderSample.Access {
    @Unique private static final boolean FARLANDS_PACE_LOCAL_CHUNKS =
        Boolean.getBoolean("farlands.worldgen.paceLocalChunks");

    @ModifyExpressionValue(method = "collectChunksToSend", at = @At(value = "FIELD",
        target = "Lnet/minecraft/server/network/PlayerChunkSender;memoryConnection:Z"))
    private boolean farlands$applyLocalChunkQuota(boolean memoryConnection) {
        return memoryConnection && !FARLANDS_PACE_LOCAL_CHUNKS;
    }
    @Unique private int farlands$latestSendTick;
    @Unique private int farlands$latestSendCount;
    @Unique private int farlands$priorSendTick;
    @Unique private int farlands$priorSendCount;

    @Shadow @Final private LongSet pendingChunks;
    @Shadow private float desiredChunksPerTick;
    @Shadow private float batchQuota;
    @Shadow private int unacknowledgedBatches;
    @Shadow private int maxUnacknowledgedBatches;

    @Unique private static final boolean FARLANDS_DELIVERY_TIMING =
            Boolean.parseBoolean(System.getProperty("farlands.chunkDeliveryTiming", "true"));
    @Unique private int farlands$marked;
    @Unique private int farlands$sent;
    @Unique private int farlands$pendingPeak;
    @Unique private int farlands$ackBlocked;
    @Unique private int farlands$quotaBlocked;
    @Unique private int farlands$empty;
    @Unique private int farlands$noCandidate;
    @Unique private int farlands$samples;
    @Unique private int farlands$sentBeforePoll;
    @Unique private boolean farlands$canTrySend;
    @Unique private long farlands$deliveryWindowStart;

    @Unique private SenderSample farlands$senderSample;

    @Override
    public SenderSample farlands$senderSample() {
        if (farlands$senderSample == null) farlands$senderSample = new SenderSample();
        return farlands$senderSample;
    }

    @Override
    public int farlands$pendingChunkCount() {
        return pendingChunks.size();
    }

    @ModifyExpressionValue(method = "markChunkPendingToSend", at = @At(value = "INVOKE",
            target = "Lit/unimi/dsi/fastutil/longs/LongSet;add(J)Z"))
    private boolean farlands$countReadyMark(boolean added, LevelChunk chunk) {
        if (FARLANDS_DELIVERY_TIMING) farlands$marked++;
        if (SenderSample.ENABLED) farlands$senderSample().mark(chunk, added);
        return added;
    }

    @Inject(method = "sendNextChunks", at = @At("HEAD"))
    private void farlands$sampleDeliveryStart(ServerPlayer player, CallbackInfo ci) {
        if (!FARLANDS_DELIVERY_TIMING) return;
        if (farlands$samples++ == 0) farlands$deliveryWindowStart = System.nanoTime();
        int pending = pendingChunks.size();
        farlands$pendingPeak = Math.max(farlands$pendingPeak, pending);
        farlands$sentBeforePoll = farlands$sent;
        farlands$canTrySend = false;
        if (pending == 0) farlands$empty++;
        else if (unacknowledgedBatches >= maxUnacknowledgedBatches) farlands$ackBlocked++;
        else if (batchQuota + desiredChunksPerTick < 1.0F) farlands$quotaBlocked++;
        else farlands$canTrySend = true;
    }

    @Inject(method = "sendNextChunks", at = @At("RETURN"))
    private void farlands$sampleDeliveryEnd(ServerPlayer player, CallbackInfo ci) {
        if (!FARLANDS_DELIVERY_TIMING) return;
        if (farlands$canTrySend && farlands$sentBeforePoll == farlands$sent) farlands$noCandidate++;
        if (farlands$samples < 40) return;

        if (farlands$marked != 0 || farlands$sent != 0 || farlands$pendingPeak != 0) {
            LogUtils.getLogger().info(
                    "[ChunkDelivery] version=chunk-delivery-v1 player={} windowMs={} polls={} marked={} sent={} "
                            + "pendingPeak={} empty={} ackBlocked={} quotaBlocked={} noCandidate={} desiredPerTick={}",
                    player.getGameProfile().name(), (System.nanoTime() - farlands$deliveryWindowStart) / 1_000_000,
                    farlands$samples, farlands$marked, farlands$sent, farlands$pendingPeak, farlands$empty,
                    farlands$ackBlocked, farlands$quotaBlocked, farlands$noCandidate, desiredChunksPerTick);
        }
        farlands$marked = farlands$sent = farlands$pendingPeak = farlands$samples = 0;
        farlands$ackBlocked = farlands$quotaBlocked = farlands$empty = farlands$noCandidate = 0;
    }

    @Inject(method = "sendChunk", at = @At("RETURN"))
    private static void farlands$countSend(ServerGamePacketListenerImpl connection, ServerLevel level,
            LevelChunk chunk, CallbackInfo ci) {
        ((FarTeleport.PlayerTiming) connection).farlands$targetChunkSent(level, chunk.getPos());
        ((LoadingWindow.SendStats) connection.chunkSender).farlands$recordChunkSent(level.getServer().getTickCount());
        if (SenderSample.ENABLED) {
            ((SenderSample.Access) connection.chunkSender).farlands$senderSample().sent(level, chunk, false);
        }
    }

    @Override
    public void farlands$recordChunkSent(int tick) {
        if (FARLANDS_DELIVERY_TIMING) farlands$sent++;
        if (farlands$latestSendTick != tick) {
            farlands$priorSendTick = farlands$latestSendTick;
            farlands$priorSendCount = farlands$latestSendCount;
            farlands$latestSendTick = tick;
            farlands$latestSendCount = 0;
        }
        farlands$latestSendCount++;
    }

    @Override
    public int farlands$chunksSentAt(int tick) {
        if (farlands$latestSendTick == tick) return farlands$latestSendCount;
        return farlands$priorSendTick == tick ? farlands$priorSendCount : 0;
    }
}
