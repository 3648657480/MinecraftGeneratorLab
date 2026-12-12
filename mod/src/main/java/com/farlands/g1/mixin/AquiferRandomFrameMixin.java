package com.farlands.g1.mixin;

import com.farlands.g1.runtime.FarRandom;
import com.farlands.g1.runtime.VanillaBlockPosKey;
import com.farlands.g1.util.FarConfig;
import com.farlands.g1.util.FarProjection;
import com.farlands.g1.util.GenerationCoordinateProbe;
import com.farlands.g1.util.WideChunkKeys;
import com.farlands.g1.window.FrameCoordinates;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.SectionPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.world.level.levelgen.Aquifer$NoiseBasedAquifer")
abstract class AquiferRandomFrameMixin {
    @Inject(method = "computeSubstance", at = @At("RETURN"))
    private void farlands$traceFinalDensity(int x, int y, int z, double density,
            CallbackInfoReturnable<BlockState> cir) {
        if (GenerationCoordinateProbe.ENABLED && !Double.isFinite(density)) {
            GenerationCoordinateProbe.aquiferDensity(x, y, z, density, cir.getReturnValue());
        }
    }

    @Redirect(method = "computeSubstance", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/core/BlockPos;asLong(III)J"))
    private long farlands$packCenter(int x, int y, int z) {
        // Each aquifer owns its cache. The frame's ±30M bounds and the generation
        // band's build heights fit losslessly, including the aquifer's grid halo.
        if (FarConfig.wideTerrainCacheKeys()) {
            return VanillaBlockPosKey.pack(x, y, z);
        }
        int absoluteX = x + farlands$blockOriginX();
        int absoluteZ = z + farlands$blockOriginZ();
        long key = VanillaBlockPosKey.pack(absoluteX, y, absoluteZ);
        if (GenerationCoordinateProbe.active()) {
            GenerationCoordinateProbe.aquifer(FarProjection.samplerBlockX(x), absoluteX, VanillaBlockPosKey.x(key),
                    FarProjection.samplerBlockZ(z), absoluteZ, VanillaBlockPosKey.z(key));
        }
        return key;
    }

    // Vanilla subtracts the absolute query from the decoded center using int arithmetic.
    // Translating the center back modulo 2^32 keeps the original subtraction and squaring intact.
    @Redirect(method = {"computeSubstance", "getAquiferStatus"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/core/BlockPos;getX(J)I"))
    private int farlands$decodeCenterX(long key) {
        int x = VanillaBlockPosKey.x(key);
        return FarConfig.wideTerrainCacheKeys() ? x : x - farlands$blockOriginX();
    }

    @Redirect(method = {"computeSubstance", "getAquiferStatus"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/core/BlockPos;getY(J)I"))
    private int farlands$decodeCenterY(long key) {
        return VanillaBlockPosKey.y(key);
    }

    @Redirect(method = {"computeSubstance", "getAquiferStatus"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/core/BlockPos;getZ(J)I"))
    private int farlands$decodeCenterZ(long key) {
        int z = VanillaBlockPosKey.z(key);
        return FarConfig.wideTerrainCacheKeys() ? z : z - farlands$blockOriginZ();
    }

    // Fluid status is sampled at the decoded absolute center, including vanilla's truncation.
    @WrapMethod(method = "computeFluid")
    private Aquifer.FluidStatus farlands$sampleCenter(int x, int y, int z,
            Operation<Aquifer.FluidStatus> original) {
        if (FarConfig.wideTerrainCacheKeys() || !FarRandom.rebased(FarRandom.frame())) {
            return original.call(x, y, z);
        }
        int absoluteX = x + farlands$blockOriginX();
        int absoluteZ = z + farlands$blockOriginZ();
        return FarRandom.inFrame(FrameCoordinates.IDENTITY, () -> FarProjection.withAbsolutePointSampling(
                () -> original.call(absoluteX, y, absoluteZ)));
    }

    @Redirect(method = {"surfaceLevel", "maxSurfaceLevel"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/ChunkPos;pack(II)J"))
    private long farlands$packSurfaceSample(int x, int z) {
        // Surface prefill and fallback both use this aquifer's full local int pair.
        if (FarConfig.wideTerrainCacheKeys()) {
            return WideChunkKeys.vanillaPack(x, z);
        }
        return WideChunkKeys.vanillaPack(x + farlands$blockOriginX(), z + farlands$blockOriginZ());
    }

    @Unique
    private static int farlands$blockOriginX() {
        return FarRandom.frame().sectionOrigin().x().intValue() << SectionPos.SECTION_BITS;
    }

    @Unique
    private static int farlands$blockOriginZ() {
        return FarRandom.frame().sectionOrigin().z().intValue() << SectionPos.SECTION_BITS;
    }

    // The continuity fork already goes through FarAquiferHelper.
    @Redirect(method = "computeSubstance", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/PositionalRandomFactory;at(III)Lnet/minecraft/util/RandomSource;"),
            require = 0)
    private RandomSource farlands$gridRandom(PositionalRandomFactory factory, int x, int y, int z) {
        return FarRandom.atAquiferGrid(factory, x, y, z);
    }

    @Redirect(method = "computeRandomizedFluidSurfaceLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/densityfunction/DensitySampler$Bound;sampleValue(III)F"))
    private float farlands$fluidLevelNoise(DensitySampler.Bound noise, int x, int y, int z,
            int blockX, int blockY, int blockZ, int lowestSurfaceLevel) {
        return farlands$sampleCellNoise(noise, x, y, z, blockX, blockZ, 4);
    }

    @Redirect(method = "computeFluidType", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/densityfunction/DensitySampler$Bound;sampleValue(III)F"))
    private float farlands$lavaNoise(DensitySampler.Bound noise, int x, int y, int z,
            int blockX, int blockY, int blockZ, Aquifer.FluidStatus globalFluid, int fluidSurfaceLevel) {
        return farlands$sampleCellNoise(noise, x, y, z, blockX, blockZ, 6);
    }

    @Unique
    private static float farlands$sampleCellNoise(DensitySampler.Bound noise, int x, int y, int z,
            int blockX, int blockZ, int cellShift) {
        var frame = FarRandom.frame();
        if (!FarRandom.rebased(frame)) {
            return noise.sampleValue(x, y, z);
        }
        var blocks = frame.blocks();
        return FarProjection.withGenerationOrigin(x, z,
                blocks.blockXFromLocal(blockX).shiftRight(cellShift),
                blocks.blockZFromLocal(blockZ).shiftRight(cellShift),
                () -> noise.sampleValue(x, y, z));
    }
}
