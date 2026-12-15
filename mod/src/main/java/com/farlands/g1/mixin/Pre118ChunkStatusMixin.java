package com.farlands.g1.mixin;

import com.farlands.g1.window.FrameCoordinates;
import com.farlands.g1.worldgen.pre118.Pre118TerrainProvider;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatusTasks;
import net.minecraft.world.level.chunk.status.ChunkStep;
import net.minecraft.world.level.chunk.status.WorldGenContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkStatusTasks.class)
abstract class Pre118ChunkStatusMixin {
    @Inject(method = "generateBiomes", at = @At("HEAD"), cancellable = true)
    private static void farlands$pre118Biomes(WorldGenContext context, ChunkStep step,
            StaticCache2D<GenerationChunkHolder> cache, ChunkAccess chunk,
            CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir) {
        var level = context.level();
        if (Pre118TerrainProvider.applies(level, context.generator(), chunk)) {
            var pos = chunk.getPos();
            var absolute = FrameCoordinates.of(level).absoluteChunk(pos.x(), pos.z());
            Pre118TerrainProvider.fillBiomes(level.getSeed(), absolute, chunk,
                    level.registryAccess().lookupOrThrow(Registries.BIOME));
            cir.setReturnValue(CompletableFuture.completedFuture(chunk));
        }
    }

    @Inject(method = "generateStructureStarts", at = @At("HEAD"), cancellable = true)
    private static void farlands$skipModernStructureStarts(WorldGenContext context, ChunkStep step,
            StaticCache2D<GenerationChunkHolder> cache, ChunkAccess chunk,
            CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir) {
        if (Pre118TerrainProvider.applies(context.level(), context.generator(), chunk)) {
            context.level().onStructureStartsAvailable(chunk);
            cir.setReturnValue(CompletableFuture.completedFuture(chunk));
        }
    }

    @Inject(method = "generateFeatures", at = @At("HEAD"), cancellable = true)
    private static void farlands$pre118Features(WorldGenContext context, ChunkStep step,
            StaticCache2D<GenerationChunkHolder> cache, ChunkAccess chunk,
            CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir) {
        var level = context.level();
        if (Pre118TerrainProvider.applies(level, context.generator(), chunk)) {
            var pos = chunk.getPos();
            var frame = FrameCoordinates.of(level);
            var absolute = frame.absoluteChunk(pos.x(), pos.z());
            Pre118TerrainProvider.decorate(level, absolute, chunk, frame.sectionOrigin().y().shiftLeft(4));
            cir.setReturnValue(CompletableFuture.completedFuture(chunk));
        }
    }

    @Inject(method = "generateSpawn", at = @At("HEAD"), cancellable = true)
    private static void farlands$skipModernPopulation(WorldGenContext context, ChunkStep step,
            StaticCache2D<GenerationChunkHolder> cache, ChunkAccess chunk,
            CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir) {
        if (Pre118TerrainProvider.applies(context.level(), context.generator(), chunk)) {
            cir.setReturnValue(CompletableFuture.completedFuture(chunk));
        }
    }
}
