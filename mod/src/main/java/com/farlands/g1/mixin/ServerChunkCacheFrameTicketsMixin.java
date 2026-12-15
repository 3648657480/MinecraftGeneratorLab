package com.farlands.g1.mixin;

import com.farlands.g1.window.BootTiming;
import com.farlands.g1.window.FrameCoordinates;
import com.farlands.g1.window.storage.FrameTicketStorage;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.TicketStorage;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.storage.SavedDataStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerChunkCache.class)
public abstract class ServerChunkCacheFrameTicketsMixin implements com.farlands.g1.window.FrameSwitchGate.LightUpdates,
        com.farlands.g1.worldgen.StartupPregen.ChunkRequests {
    @Override
    @Invoker("getChunkFutureMainThread")
    public abstract CompletableFuture<net.minecraft.server.level.ChunkResult<ChunkAccess>> farlands$pregenRequest(
            int x, int z, ChunkStatus status, boolean load);

    @Unique private static final boolean FARLANDS_SKIP_COMPLETED_CHUNK_WAIT =
            com.farlands.g1.util.TenStackTrial.flag("farlands.worldgen.skipCompletedChunkWait");
    @Unique private boolean farlands$loggedCompletedChunkWait;

    @Redirect(method = "getChunk", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerChunkCache$MainThreadExecutor;"
                    + "managedBlock(Ljava/util/function/BooleanSupplier;)V"))
    private void farlands$skipCompletedChunkWait(@Coerce Object processor,
            java.util.function.BooleanSupplier completed) {
        if (FARLANDS_SKIP_COMPLETED_CHUNK_WAIT && completed.getAsBoolean()) {
            if (!farlands$loggedCompletedChunkWait) {
                farlands$loggedCompletedChunkWait = true;
                com.mojang.logging.LogUtils.getLogger().info("[WorldGen] completed-chunk-wait-v1");
            }
            return;
        }
        ((net.minecraft.util.thread.BlockableEventLoop<?>) processor).managedBlock(completed);
    }

    @Unique private static final boolean FARLANDS_BATCH_LIGHT_UPDATES =
            Boolean.getBoolean("farlands.worldgen.batchLightUpdates");
    @Unique private java.util.ArrayList<Runnable> farlands$lightBatch;
    @Unique private int farlands$pendingLightBatches;
    @Unique private boolean farlands$loggedLightBatch;

    @Override
    public synchronized boolean farlands$hasPendingLightUpdates() {
        return farlands$pendingLightBatches != 0;
    }

    @Redirect(method = "onLightUpdate", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerChunkCache$MainThreadExecutor;execute(Ljava/lang/Runnable;)V"))
    private void farlands$enqueueLightUpdate(@Coerce Object processor, Runnable notification) {
        var executor = (java.util.concurrent.Executor) processor;
        if (!FARLANDS_BATCH_LIGHT_UPDATES || level.getServer().isSameThread()) {
            executor.execute(notification);
            return;
        }

        synchronized (this) {
            if (farlands$lightBatch != null && farlands$lightBatch.size() < 64) {
                farlands$lightBatch.add(notification);
                return;
            }
            var batch = new java.util.ArrayList<Runnable>(64);
            batch.add(notification);
            farlands$lightBatch = batch;
            farlands$pendingLightBatches++;
            try {
                executor.execute(() -> farlands$drainLightBatch(batch));
            } catch (RuntimeException failure) {
                farlands$lightBatch = null;
                farlands$pendingLightBatches--;
                throw failure;
            }
        }
    }

    @Unique
    private void farlands$drainLightBatch(java.util.ArrayList<Runnable> batch) {
        synchronized (this) {
            if (farlands$lightBatch == batch) farlands$lightBatch = null;
        }
        try {
            if (!farlands$loggedLightBatch && batch.size() > 1) {
                farlands$loggedLightBatch = true;
                com.mojang.logging.LogUtils.getLogger().info(
                        "[WorldGen] light-notify-batch-v1 size={}", batch.size());
            }
            batch.forEach(Runnable::run);
        } finally {
            synchronized (this) {
                farlands$pendingLightBatches--;
            }
        }
    }

    @Unique private static final boolean FARLANDS_END_TICK_POLL =
            Boolean.getBoolean("farlands.worldgen.endTickPoll");
    @Unique private boolean farlands$loggedEndTickPoll;

    @Shadow public abstract boolean pollTask();

    @Inject(method = "tickChunks()V", at = @At("RETURN"))
    private void farlands$pollAfterChunkIteration(CallbackInfo ci) {
        if (!FARLANDS_END_TICK_POLL) return;
        if (!farlands$loggedEndTickPoll) {
            farlands$loggedEndTickPoll = true;
            com.mojang.logging.LogUtils.getLogger().info("[WorldGen] end-tick-poll-v1 dimension={}", level.dimension());
        }
        pollTask();
    }

    @Shadow @Final private ServerLevel level;

    @Inject(method = "getChunk(IILnet/minecraft/world/level/chunk/status/ChunkStatus;Z)Lnet/minecraft/world/level/chunk/ChunkAccess;",
            at = @At("HEAD"))
    private void farlands$firstColumnRequest(int x, int z, ChunkStatus status, boolean create,
            CallbackInfoReturnable<ChunkAccess> cir) {
        if (create) {
            farlands$recordBootRequest("getChunk");
        }
    }

    @Inject(method = "addTicketAndLoadWithRadius", at = @At("HEAD"))
    private void farlands$firstTicketAndLoad(TicketType type, ChunkPos pos, int radius,
            CallbackInfoReturnable<CompletableFuture<?>> cir) {
        farlands$recordBootRequest("addTicketAndLoadWithRadius");
    }

    @Unique
    private void farlands$recordBootRequest(String source) {
        var server = level.getServer();
        if (BootTiming.ENABLED && server.isSameThread()) {
            BootTiming boot = BootTiming.of(server);
            if (boot != null) {
                boot.firstRequest(source);
            }
        }
    }

    @Redirect(method = "<init>", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/storage/SavedDataStorage;computeIfAbsent("
                    + "Lnet/minecraft/world/level/saveddata/SavedDataType;)"
                    + "Lnet/minecraft/world/level/saveddata/SavedData;"), require = 1, allow = 1)
    private SavedData farlands$bindTicketCodec(SavedDataStorage storage, SavedDataType<?> type) {
        if (!TicketStorage.TYPE.equals(type)) {
            return storage.computeIfAbsent(type);
        }
        return storage.computeIfAbsent(FrameTicketStorage.type(
                () -> FrameCoordinates.of(level),
                tickets -> ((TicketStorageInvoker) tickets).farlands$packTickets(),
                TicketStorageInvoker::farlands$fromPacked));
    }
}
