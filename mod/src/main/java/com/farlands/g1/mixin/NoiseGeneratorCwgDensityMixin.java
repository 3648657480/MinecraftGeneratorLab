package com.farlands.g1.mixin;

import com.farlands.g1.worldgen.cwg.CwgNoiseSystem;
import com.farlands.g1.worldgen.generatorlab.GeneratorLabNoiseSystem;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(NoiseBasedChunkGenerator.class)
public class NoiseGeneratorCwgDensityMixin {
    @WrapOperation(method = "doFill", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/NoiseRouter;finalDensity()"
                    + "Lnet/minecraft/world/level/levelgen/densityfunction/DensityFunction;"))
    private DensityFunction farlands$fillDensity(NoiseRouter vanilla, Operation<DensityFunction> original,
            @Local(argsOnly = true) NoiseChunk chunk) {
        RandomState state = ((NoiseChunkRandomStateAccessor) chunk).farlands$randomState();
        if (CwgNoiseSystem.uses(state)) {
            return CwgNoiseSystem.router(state).finalDensity();
        }
        if (GeneratorLabNoiseSystem.uses(state)) {
            return GeneratorLabNoiseSystem.router(state).finalDensity();
        }
        return original.call(vanilla);
    }

    @WrapOperation(method = "iterateNoiseColumn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/NoiseRouter;finalDensity()"
                    + "Lnet/minecraft/world/level/levelgen/densityfunction/DensityFunction;"))
    private DensityFunction farlands$columnDensity(NoiseRouter vanilla, Operation<DensityFunction> original,
            @Local(argsOnly = true) RandomState state) {
        if (CwgNoiseSystem.uses(state)) {
            return CwgNoiseSystem.router(state).finalDensity();
        }
        if (GeneratorLabNoiseSystem.uses(state)) {
            return GeneratorLabNoiseSystem.router(state).finalDensity();
        }
        return original.call(vanilla);
    }
}
