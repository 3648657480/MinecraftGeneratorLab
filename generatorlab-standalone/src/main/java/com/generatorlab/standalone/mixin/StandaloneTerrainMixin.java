package com.generatorlab.standalone.mixin;

import com.generatorlab.standalone.StandaloneTerrainRuntime;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Developer-gated M1 over world block-layer hook (replaces vanilla buildTerrain). */
@Mixin(NoiseBasedChunkGenerator.class)
public class StandaloneTerrainMixin {
    @Inject(method = "buildTerrain", at = @At("HEAD"), cancellable = true)
    private void glab$buildTerrain(CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir,
            @Local(argsOnly = true) ChunkAccess chunk,
            @Local(argsOnly = true) WorldGenRegion region) {
        if (StandaloneTerrainRuntime.isActiveFor(region.getLevel().dimension())) {
            StandaloneTerrainRuntime.fillChunk(chunk, region);
            cir.setReturnValue(CompletableFuture.completedFuture(chunk));
        }
    }
}
