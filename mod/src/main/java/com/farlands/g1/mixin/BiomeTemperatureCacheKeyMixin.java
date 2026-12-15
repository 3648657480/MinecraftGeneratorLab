package com.farlands.g1.mixin;

import com.farlands.g1.runtime.FarRandom;
import com.farlands.g1.runtime.GenerationCachePoint;
import com.farlands.g1.runtime.VanillaBlockPosKey;
import com.farlands.g1.util.FarConfig;
import com.farlands.g1.util.FarProjection;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import it.unimi.dsi.fastutil.objects.Object2FloatLinkedOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Biome.class)
abstract class BiomeTemperatureCacheKeyMixin {
    @Shadow protected abstract float getHeightAdjustedTemperature(BlockPos pos, int seaLevel);

    @Unique private final ThreadLocal<Object2FloatLinkedOpenHashMap<GenerationCachePoint>> farlands$wideTemperature =
            ThreadLocal.withInitial(() -> {
                var cache = new Object2FloatLinkedOpenHashMap<GenerationCachePoint>(1024, 0.25f);
                cache.defaultReturnValue(Float.NaN);
                return cache;
            });

    @WrapMethod(method = "getTemperature")
    private float farlands$temperatureWide(BlockPos local, int seaLevel, Operation<Float> original) {
        if (!FarConfig.wideTerrainCacheKeys() || !FarRandom.generationActive()) {
            return original.call(local, seaLevel);
        }
        GenerationCachePoint key = GenerationCachePoint.at(local.getX(), local.getY(), local.getZ());
        var cache = farlands$wideTemperature.get();
        float value = cache.getFloat(key);
        if (Float.isNaN(value)) {
            BlockPos pos = new BlockPos(key.x().intValue(), key.y(), key.z().intValue());
            value = getHeightAdjustedTemperature(pos, seaLevel);
            if (cache.size() == 1024) {
                cache.removeFirstFloat();
            }
            cache.put(key, value);
        }
        return value;
    }

    @ModifyVariable(method = "getTemperature", at = @At("HEAD"), argsOnly = true)
    private BlockPos farlands$absoluteTemperaturePosition(BlockPos local) {
        if (!FarRandom.rebased(FarRandom.frame())) {
            return local;
        }
        return new BlockPos(FarProjection.samplerIntX(local.getX()), local.getY(),
                FarProjection.samplerIntZ(local.getZ()));
    }

    @Redirect(method = "getTemperature", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/core/BlockPos;asLong()J"))
    private long farlands$packTemperaturePosition(BlockPos pos) {
        return FarRandom.generationActive()
                ? VanillaBlockPosKey.pack(pos.getX(), pos.getY(), pos.getZ())
                : pos.asLong();
    }
}
