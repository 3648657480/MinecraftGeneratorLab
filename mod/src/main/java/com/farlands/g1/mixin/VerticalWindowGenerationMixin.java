package com.farlands.g1.mixin;

import com.farlands.g1.window.FrameCoordinates;
import java.util.concurrent.CompletableFuture;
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

/** The additional vertical windows use empty terrain until their generators can sample absolute Y. */
@Mixin(ChunkStatusTasks.class)
public class VerticalWindowGenerationMixin {
    @Inject(method = {"generateStructureStarts", "generateStructureReferences", "buildTerrain",
            "generateFeatures", "generateSpawn"}, at = @At("HEAD"), cancellable = true, require = 5)
    private static void farlands$emptyVerticalTerrain(WorldGenContext context, ChunkStep step,
            StaticCache2D<GenerationChunkHolder> cache, ChunkAccess chunk,
            CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir) {
        if (FrameCoordinates.of(context.level()).sectionOrigin().y().signum() != 0) {
            cir.setReturnValue(CompletableFuture.completedFuture(chunk));
        }
    }
}
