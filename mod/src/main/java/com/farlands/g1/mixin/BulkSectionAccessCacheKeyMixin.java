package com.farlands.g1.mixin;

import com.farlands.g1.runtime.FarRandom;
import com.farlands.g1.util.FarConfig;
import com.farlands.g1.util.FarProjection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.chunk.BulkSectionAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(BulkSectionAccess.class)
abstract class BulkSectionAccessCacheKeyMixin {
    @Redirect(method = "getSection", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/core/SectionPos;asLong(Lnet/minecraft/core/BlockPos;)J"))
    private long farlands$packSectionSample(BlockPos pos) {
        if (!FarRandom.generationActive()) {
            return SectionPos.asLong(pos);
        }
        boolean wide = FarConfig.wideTerrainCacheKeys();
        int x = SectionPos.blockToSectionCoord(wide ? pos.getX() : FarProjection.samplerIntX(pos.getX()));
        int y = SectionPos.blockToSectionCoord(pos.getY());
        int z = SectionPos.blockToSectionCoord(wide ? pos.getZ() : FarProjection.samplerIntZ(pos.getZ()));
        // A bulk access belongs to one feature invocation. Its local sections
        // fit the 22/20/22-bit fields throughout the generation window.
        return ((x & 0x3FFFFFL) << 42) | ((z & 0x3FFFFFL) << 20) | (y & 0xFFFFFL);
    }
}
