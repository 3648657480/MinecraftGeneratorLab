package com.farlands.g1.mixin;

import com.farlands.g1.worldgen.terrain.H1TerrainRuntime;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(NoiseBasedChunkGenerator.class)
public class H1TerrainGenerationMixin {
    @Inject(method = "buildTerrain", at = @At("HEAD"), cancellable = true)
    private void glab$buildTerrain(CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir,
            @Local(argsOnly = true) ChunkAccess chunk,
            @Local(argsOnly = true) WorldGenRegion region) {
        if (H1TerrainRuntime.isActiveFor(region.getLevel().dimension())) {
            H1TerrainRuntime.fillChunk(chunk, region);
            cir.setReturnValue(CompletableFuture.completedFuture(chunk));
        }
    }
}
