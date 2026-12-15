package com.farlands.g1.mixin;

import com.farlands.g1.client.ClientRenderShift;
import com.farlands.g1.client.ChunkTiming;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SectionRenderDispatcher.class)
public abstract class SectionRenderDispatcherFrameMixin implements ClientRenderShift.Workers {
    @Unique private volatile ReentrantReadWriteLock farlands$frameGate;

    @Unique private static final long FARLANDS_UPLOAD_BUDGET_NS =
            Math.clamp(com.farlands.g1.util.TenStackTrial.uploadBudgetMs(), 0, 50) * 1_000_000L;
    @Unique private long farlands$uploadStart;
    @Unique private boolean farlands$loggedUploadBudget;
    @Unique private boolean farlands$budgetStoppedPreviousUpload;
    @Unique private boolean farlands$uploadBudgetActive;

    @Inject(method = "uploadTerrainBuffersToGpu", at = @At("HEAD"))
    private void farlands$beginTerrainUpload(CallbackInfo ci) {
        if (ChunkTiming.ENABLED || FARLANDS_UPLOAD_BUDGET_NS > 0) farlands$uploadStart = System.nanoTime();
        // Give later buffer groups an unbudgeted pass after a budget stop.
        farlands$uploadBudgetActive = FARLANDS_UPLOAD_BUDGET_NS > 0 && !farlands$budgetStoppedPreviousUpload;
        farlands$budgetStoppedPreviousUpload = false;
    }

    @ModifyExpressionValue(method = "uploadTerrainBuffersToGpu", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/UberGpuBuffer;uploadStagedAllocations("
                    + "Lcom/mojang/renderpearl/api/device/GpuDevice;"
                    + "Lcom/mojang/blaze3d/vertex/StagingBuffer$Uploader;)Z", ordinal = 0))
    private boolean farlands$limitTerrainUploadGroup(boolean vanillaStop) {
        if (vanillaStop || !farlands$uploadBudgetActive
                || System.nanoTime() - farlands$uploadStart < FARLANDS_UPLOAD_BUDGET_NS) return vanillaStop;
        if (!farlands$loggedUploadBudget) {
            farlands$loggedUploadBudget = true;
            com.mojang.logging.LogUtils.getLogger().info("[ClientChunks] terrain-upload-budget-v1 budgetMs={}",
                    FARLANDS_UPLOAD_BUDGET_NS / 1_000_000L);
        }
        farlands$budgetStoppedPreviousUpload = true;
        // The paired index upload still runs before vanilla checks this stop flag.
        return true;
    }

    @Inject(method = "uploadTerrainBuffersToGpu", at = @At("RETURN"))
    private void farlands$endTerrainUpload(CallbackInfo ci) {
        if (ChunkTiming.ENABLED) {
            var dispatcher = (SectionRenderDispatcher) (Object) this;
            ChunkTiming.upload(System.nanoTime() - farlands$uploadStart, dispatcher.getCompileQueueSize());
        }
    }

    @Override
    public ReentrantReadWriteLock farlands$frameGate() {
        var gate = farlands$frameGate;
        if (gate != null) return gate;
        synchronized (this) {
            if (farlands$frameGate == null) {
                farlands$frameGate = new ReentrantReadWriteLock(true);
            }
            return farlands$frameGate;
        }
    }

    @ModifyArg(method = {"schedule", "runTask"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/TracingExecutor;execute(Ljava/lang/Runnable;)V"))
    private Runnable farlands$guardFrameWorker(Runnable task) {
        if (!ClientRenderShift.ENABLED) {
            return task;
        }
        return () -> {
            var lock = farlands$frameGate().readLock();
            lock.lock();
            try {
                task.run();
            } finally {
                lock.unlock();
            }
        };
    }
}
