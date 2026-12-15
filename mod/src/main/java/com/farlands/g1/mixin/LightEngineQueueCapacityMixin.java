package com.farlands.g1.mixin;

import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.world.level.lighting.LightEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(LightEngine.class)
abstract class LightEngineQueueCapacityMixin {
    @Unique private static final boolean FARLANDS_PREALLOCATE_LIGHT_QUEUES =
            com.farlands.g1.util.TenStackTrial.flag("farlands.perf.preallocateLightQueues");
    @Unique private static final int FARLANDS_LIGHT_QUEUE_CAPACITY = 4096;
    @Unique private static final AtomicBoolean FARLANDS_LIGHT_QUEUE_LOGGED = new AtomicBoolean();

    @Redirect(method = "<init>", at = @At(value = "NEW",
            target = "()Lit/unimi/dsi/fastutil/longs/LongArrayFIFOQueue;"), require = 2, allow = 2)
    private LongArrayFIFOQueue farlands$allocatePropagationQueue() {
        if (!FARLANDS_PREALLOCATE_LIGHT_QUEUES) return new LongArrayFIFOQueue();
        if (FARLANDS_LIGHT_QUEUE_LOGGED.compareAndSet(false, true)) {
            LogUtils.getLogger().info("[WorldGen] light-queue-capacity-v1 capacity={}", FARLANDS_LIGHT_QUEUE_CAPACITY);
        }
        return new LongArrayFIFOQueue(FARLANDS_LIGHT_QUEUE_CAPACITY);
    }
}
