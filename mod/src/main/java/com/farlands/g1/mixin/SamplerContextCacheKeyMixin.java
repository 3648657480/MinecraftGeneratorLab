package com.farlands.g1.mixin;

import com.farlands.g1.runtime.GenerationCachePoint;
import com.farlands.g1.runtime.PointCacheCell;
import com.farlands.g1.runtime.VanillaBlockPosKey;
import com.farlands.g1.util.FarConfig;
import com.farlands.g1.util.FarProjection;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = "net.minecraft.world.level.levelgen.densityfunction.SamplerContext")
abstract class SamplerContextCacheKeyMixin {
    @Redirect(method = "sampleValueCached", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/core/BlockPos;asLong(III)J"))
    private long farlands$packSample(int x, int y, int z) {
        if (FarConfig.wideTerrainCacheKeys()) {
            return 0L;
        }
        return VanillaBlockPosKey.pack(FarProjection.samplerIntX(x), y, FarProjection.samplerIntZ(z));
    }

    @Redirect(method = "sampleValueCached", at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
            target = "Lnet/minecraft/world/level/levelgen/densityfunction/SamplerContext$CacheCell;valueKey:J"))
    private long farlands$comparePoint(@Coerce Object cell, int slot, DensitySampler sampler, int x, int y, int z) {
        PointCacheCell cache = (PointCacheCell) cell;
        if (FarConfig.wideTerrainCacheKeys()) {
            // Vanilla compares this value to the zero returned by farlands$packSample.
            return GenerationCachePoint.at(x, y, z).equals(cache.farlands$wideKey()) ? 0L : 1L;
        }
        return cache.farlands$packedKey();
    }

    @Redirect(method = "sampleValueCached", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD,
            target = "Lnet/minecraft/world/level/levelgen/densityfunction/SamplerContext$CacheCell;valueKey:J"))
    private void farlands$rememberPoint(@Coerce Object cell, long key,
            int slot, DensitySampler sampler, int x, int y, int z) {
        PointCacheCell cache = (PointCacheCell) cell;
        if (FarConfig.wideTerrainCacheKeys()) {
            cache.farlands$wideKey(GenerationCachePoint.at(x, y, z));
        } else {
            cache.farlands$packedKey(key);
        }
    }

    @Redirect(method = "sampleValueCached", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/densityfunction/DensityVolume;indexOfBlock(III)I"))
    private int farlands$indexCachedVolume(DensityVolume volume, int x, int y, int z) {
        return volume.indexOfBlock(FarProjection.pointToVolumeX(x), y, FarProjection.pointToVolumeZ(z));
    }
}
