package com.farlands.g1.mixin;

import com.farlands.g1.runtime.GenerationCachePoint;
import com.farlands.g1.runtime.PointCacheCell;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(targets = "net.minecraft.world.level.levelgen.densityfunction.SamplerContext$CacheCell")
abstract class SamplerCacheCellMixin implements PointCacheCell {
    @Shadow private long valueKey;
    @Unique private GenerationCachePoint farlands$widePoint;

    @Override
    public long farlands$packedKey() {
        return valueKey;
    }

    @Override
    public void farlands$packedKey(long key) {
        valueKey = key;
    }

    @Override
    public GenerationCachePoint farlands$wideKey() {
        return farlands$widePoint;
    }

    @Override
    public void farlands$wideKey(GenerationCachePoint key) {
        farlands$widePoint = key;
    }
}
