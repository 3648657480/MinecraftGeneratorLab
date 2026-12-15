package com.farlands.g1.mixin;

import com.farlands.g1.window.FrameCoordinates;
import com.farlands.g1.worldgen.cwg.CwgNoiseSystem;
import com.farlands.g1.worldgen.pre118.Pre118TerrainProvider;
import com.farlands.g1.worldgen.VerticalTerrain;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatusTasks;
import net.minecraft.world.level.chunk.status.ChunkStep;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.chunk.status.WorldGenContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keeps local-only stages out of displaced vertical windows. */
@Mixin(ChunkStatusTasks.class)
public class VerticalWindowGenerationMixin {
    @Inject(method = {"generateStructureStarts", "generateStructureReferences",
            "generateSpawn"}, at = @At("HEAD"), cancellable = true, require = 3)
    private static void farlands$emptyVerticalTerrain(WorldGenContext context, ChunkStep step,
            StaticCache2D<GenerationChunkHolder> cache, ChunkAccess chunk,
            CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir) {
        if (FrameCoordinates.of(context.level()).sectionOrigin().y().signum() != 0
                && !Pre118TerrainProvider.applies(context.level(), context.generator(), chunk)) {
            cir.setReturnValue(CompletableFuture.completedFuture(chunk));
        }
    }
    @Redirect(method = "generateBiomes", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/ChunkGenerator;createBiomes("
                    + "Lnet/minecraft/world/level/levelgen/RandomState;Lnet/minecraft/world/level/levelgen/blending/Blender;"
                    + "Lnet/minecraft/world/level/StructureManager;Lnet/minecraft/world/level/chunk/ChunkAccess;)"
                    + "Ljava/util/concurrent/CompletableFuture;"))
    private static CompletableFuture<ChunkAccess> farlands$absoluteBiomes(ChunkGenerator generator,
            RandomState randomState, Blender blender, StructureManager structures, ChunkAccess chunk,
            WorldGenContext context, ChunkStep step, StaticCache2D<GenerationChunkHolder> cache, ChunkAccess original) {
        var level = context.level();
        var sectionY = FrameCoordinates.of(level).sectionOrigin().y();
        if (sectionY.signum() != 0 && generator instanceof NoiseBasedChunkGenerator noise
                && VerticalTerrain.intersects(noise, chunk, sectionY.shiftLeft(4))) {
            var absolute = new VerticalTerrain.Column(level, chunk, sectionY.intValueExact());
            return generator.createBiomes(randomState, blender, structures, absolute)
                    .thenApply(generated -> absolute.publishBiomes());
        }
        return generator.createBiomes(randomState, blender, structures, chunk);
    }

    @Redirect(method = "buildTerrain", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/ChunkGenerator;buildTerrain("
                    + "Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/world/level/levelgen/blending/Blender;"
                    + "Lnet/minecraft/world/level/levelgen/RandomState;Lnet/minecraft/world/level/StructureManager;"
                    + "Lnet/minecraft/world/level/biome/BiomeManager;Lnet/minecraft/server/level/WorldGenRegion;"
                    + "Ljava/util/Set;)Ljava/util/concurrent/CompletableFuture;"))
    private static CompletableFuture<ChunkAccess> farlands$absoluteTerrain(ChunkGenerator generator, ChunkAccess chunk,
            Blender blender, RandomState randomState, StructureManager structures, BiomeManager biomeManager,
            WorldGenRegion region, Set<Holder<Biome>> biomes,
            WorldGenContext context, ChunkStep step, StaticCache2D<GenerationChunkHolder> cache, ChunkAccess original) {
        var level = region.getLevel();
        var frame = FrameCoordinates.of(level);
        var sectionY = frame.sectionOrigin().y();
        if (sectionY.signum() == 0 || CwgNoiseSystem.uses(randomState)
                || Pre118TerrainProvider.applies(level, generator, chunk)) {
            return generator.buildTerrain(chunk, blender, randomState, structures, biomeManager, region, biomes);
        }
        if (!(generator instanceof NoiseBasedChunkGenerator noise)
                || !VerticalTerrain.intersects(noise, chunk, sectionY.shiftLeft(4))) {
            return CompletableFuture.completedFuture(chunk);
        }
        var absoluteRegion = new VerticalTerrain.AbsoluteRegion(level, cache, step, chunk, sectionY.intValueExact());
        var absolute = (VerticalTerrain.Column) absoluteRegion.getChunk(chunk.getPos().x(), chunk.getPos().z());
        absolute.beginTerrain();
        var absoluteBiomes = new HashSet<Holder<Biome>>();
        var pos = chunk.getPos();
        for (int z = pos.z() - 1; z <= pos.z() + 1; z++) {
            for (int x = pos.x() - 1; x <= pos.x() + 1; x++) {
                absoluteRegion.getChunk(x, z).collectBiomesInPalette(absoluteBiomes);
            }
        }
        return generator.buildTerrain(absolute, blender, randomState, structures,
                absoluteRegion.getBiomeManager(), absoluteRegion, absoluteBiomes)
                .thenApply(generated -> absolute.project());
    }

    @Inject(method = "generateFeatures", at = @At("HEAD"), cancellable = true)
    private static void farlands$absoluteFeatures(WorldGenContext context, ChunkStep step,
            StaticCache2D<GenerationChunkHolder> cache, ChunkAccess chunk,
            CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir) {
        var level = context.level();
        var sectionY = FrameCoordinates.of(level).sectionOrigin().y();
        if (sectionY.signum() == 0 || Pre118TerrainProvider.applies(level, context.generator(), chunk)) return;
        if (!CwgNoiseSystem.uses(level.getChunkSource().randomState())
                && !SharedConstants.DEBUG_DISABLE_FEATURES && context.generator() instanceof NoiseBasedChunkGenerator noise
                && VerticalTerrain.intersects(noise, chunk, sectionY.shiftLeft(4))) {
            var region = new VerticalTerrain.AbsoluteRegion(level, cache, step, chunk, sectionY.intValueExact());
            noise.applyBiomeDecoration(region, region.getChunk(chunk.getPos().x(), chunk.getPos().z()),
                    level.structureManager().forWorldGenRegion(region));
            region.finishDecoration();
        }
        cir.setReturnValue(CompletableFuture.completedFuture(chunk));
    }
}
