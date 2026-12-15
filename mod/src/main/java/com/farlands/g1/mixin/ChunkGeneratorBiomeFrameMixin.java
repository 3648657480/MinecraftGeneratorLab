package com.farlands.g1.mixin;

import com.farlands.g1.runtime.FarRandom;
import com.farlands.g1.util.FarProjection;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Supplier;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ChunkGenerator.class)
abstract class ChunkGeneratorBiomeFrameMixin {
    @Redirect(method = "createBiomes", at = @At(value = "INVOKE",
            target = "Ljava/util/concurrent/CompletableFuture;supplyAsync(Ljava/util/function/Supplier;"
                    + "Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"))
    private CompletableFuture<ChunkAccess> farlands$submitBiomes(Supplier<ChunkAccess> task, Executor executor,
            RandomState randomState, Blender blender, StructureManager structureManager, ChunkAccess chunk) {
        var frame = FarRandom.frame();
        if (!FarRandom.rebased(frame)) {
            return CompletableFuture.supplyAsync(task, executor);
        }
        return CompletableFuture.supplyAsync(() -> FarRandom.inFrame(frame,
                () -> FarProjection.withGenerationFrame(frame, chunk.getPos(), task)), executor);
    }
}
