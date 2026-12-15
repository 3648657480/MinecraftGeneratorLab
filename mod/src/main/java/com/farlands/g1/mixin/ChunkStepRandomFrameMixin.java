package com.farlands.g1.mixin;

import com.farlands.g1.runtime.FarRandom;
import com.farlands.g1.util.FarProjection;
import com.farlands.g1.util.FarConfig;
import com.farlands.g1.worldgen.GeneratedFluidReplacement;
import com.farlands.g1.worldgen.pre118.Pre118TerrainProvider;
import com.farlands.g1.window.FrameCoordinates;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.status.ChunkStatusTask;
import net.minecraft.world.level.chunk.status.ChunkStep;
import net.minecraft.world.level.chunk.status.WorldGenContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChunkStep.class)
abstract class ChunkStepRandomFrameMixin {
    @WrapOperation(method = "apply", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/status/ChunkStatusTask;doWork("
                    + "Lnet/minecraft/world/level/chunk/status/WorldGenContext;"
                    + "Lnet/minecraft/world/level/chunk/status/ChunkStep;Lnet/minecraft/util/StaticCache2D;"
                    + "Lnet/minecraft/world/level/chunk/ChunkAccess;)Ljava/util/concurrent/CompletableFuture;"))
    private CompletableFuture<ChunkAccess> farlands$withRandomFrame(ChunkStatusTask task, WorldGenContext context,
            ChunkStep step, StaticCache2D<GenerationChunkHolder> cache, ChunkAccess chunk,
            Operation<CompletableFuture<ChunkAccess>> original) {
        var frame = FrameCoordinates.of(context.level());
        CompletableFuture<ChunkAccess> result = FarRandom.inFrame(frame, () -> FarProjection.withGenerationFrame(frame, chunk.getPos(),
                () -> original.call(task, context, step, cache, chunk)));
        var options = FarConfig.generationOptions();
        if (step.targetStatus() != ChunkStatus.FEATURES
                || !chunk.getPersistedStatus().isBefore(ChunkStatus.FEATURES)
                || (options.waterReplacement() == null && options.lavaReplacement() == null)
                || context.level().dimension() != Level.OVERWORLD) {
            return result;
        }
        int seaLevel = Pre118TerrainProvider.applies(context.level(), context.generator(), chunk)
                ? Pre118TerrainProvider.seaLevel() : context.generator().getSeaLevel();
        return result.thenApply(generated -> {
            GeneratedFluidReplacement.apply(generated, options, seaLevel, frame.sectionOrigin().y().shiftLeft(4));
            return generated;
        });
    }
}
