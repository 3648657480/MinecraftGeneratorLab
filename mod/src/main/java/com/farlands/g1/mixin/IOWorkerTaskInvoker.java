package com.farlands.g1.mixin;

import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.minecraft.world.level.chunk.storage.IOWorker;
import net.minecraft.world.level.chunk.storage.RegionFileStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(IOWorker.class)
public interface IOWorkerTaskInvoker {
    @Accessor("storage")
    RegionFileStorage farlands$storage();

    @Invoker("submitTask")
    <T> CompletableFuture<T> farlands$submitTask(Supplier<T> task);
}
