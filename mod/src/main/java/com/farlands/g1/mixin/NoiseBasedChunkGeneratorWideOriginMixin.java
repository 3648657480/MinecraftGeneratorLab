package com.farlands.g1.mixin;

import com.farlands.g1.runtime.FarRandom;
import com.farlands.g1.util.FarProjection;
import com.farlands.g1.util.GenerationCoordinateProbe;
import com.farlands.g1.util.WideIdentity;
import com.farlands.g1.window.FrameCoordinates;
import com.farlands.g1.window.LocalGenerationBounds;
import com.farlands.g1.worldgen.cwg.CwgNoiseSystem;
import com.farlands.g1.worldgen.pre118.Pre118TerrainProvider;
import java.math.BigInteger;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.Heightmap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Carries the absolute X/Z input into the terrain worker with the original local chunk. */
@Mixin(NoiseBasedChunkGenerator.class)
public abstract class NoiseBasedChunkGeneratorWideOriginMixin {

    @Inject(method = "getBaseHeight", at = @At("HEAD"))
    private void farlands$checkHeightCoordinates(int x, int z, Heightmap.Types type,
            LevelHeightAccessor level, RandomState randomState, CallbackInfoReturnable<Integer> cir) {
        LocalGenerationBounds.require(x, z, "NoiseBasedChunkGenerator.getBaseHeight");
    }

    @Redirect(method = "buildTerrain", at = @At(value = "INVOKE",
            target = "Ljava/util/concurrent/CompletableFuture;supplyAsync(Ljava/util/function/Supplier;"
                    + "Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"))
    private CompletableFuture<ChunkAccess> farlands$submitTerrain(
            Supplier<ChunkAccess> task, Executor executor, ChunkAccess chunk, Blender blender,
            RandomState randomState, StructureManager structureManager, BiomeManager biomeManager,
            WorldGenRegion region, Set<Holder<Biome>> biomes) {
        ChunkPos local = chunk.getPos();
        var frame = FrameCoordinates.of(region.getLevel());
        if (Pre118TerrainProvider.applies(region.getLevel(),
                (NoiseBasedChunkGenerator) (Object) this, chunk)) {
            var absolute = frame.absoluteChunk(local.x(), local.z());
            long seed = randomState.seed();
            FarProjection.countTestgenInterpolation();
            return CompletableFuture.supplyAsync(() -> GenerationCoordinateProbe.terrain(
                    absolute.x(), absolute.z(), local.getMinBlockX(), local.getMinBlockZ(),
                    absolute.x().shiftLeft(SectionPos.SECTION_BITS), absolute.z().shiftLeft(SectionPos.SECTION_BITS),
                    () -> Pre118TerrainProvider.fillTerrain(seed, absolute, chunk, frame.sectionOrigin().y().shiftLeft(4))), executor);
        }
        if (CwgNoiseSystem.uses(randomState) || com.farlands.g1.worldgen.generatorlab.GeneratorLabNoiseSystem.uses(randomState)) {
            FarProjection.countTestgenInterpolation();
            return CompletableFuture.supplyAsync(() -> FarRandom.inFrame(frame,
                    () -> FarProjection.withGenerationFrame(frame, local,
                            () -> FarProjection.withCwgSectionY(frame.sectionOrigin().y(), task),
                            GenerationCoordinateProbe.ENABLED)), executor);
        }
        if (frame.sectionOrigin().x().signum() == 0 && frame.sectionOrigin().z().signum() == 0) {
            FarProjection.countTestgenInterpolation();
            if (!Boolean.getBoolean("farlands.sample_wide") || !WideIdentity.available()) {
                return CompletableFuture.supplyAsync(task, executor);
            }

            // Preserve P2's wide-identity projection in the zero runtime frame.
            var wide = WideIdentity.widePos(local);
            BigInteger blockX = wide.x().toBigInteger().shiftLeft(SectionPos.SECTION_BITS);
            BigInteger blockZ = wide.z().toBigInteger().shiftLeft(SectionPos.SECTION_BITS);
            return CompletableFuture.supplyAsync(() -> FarProjection.withGenerationOrigin(
                    blockX.intValue(), blockZ.intValue(), blockX, blockZ, task), executor);
        }

        FarProjection.countTestgenInterpolation();
        return CompletableFuture.supplyAsync(() -> FarRandom.inFrame(frame,
                () -> FarProjection.withGenerationFrame(frame, local, task, GenerationCoordinateProbe.ENABLED)), executor);
    }
}
