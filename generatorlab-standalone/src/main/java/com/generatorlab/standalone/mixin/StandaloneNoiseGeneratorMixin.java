package com.generatorlab.standalone.mixin;

import com.generatorlab.standalone.StandaloneGeneratorRuntime;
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
public class StandaloneNoiseGeneratorMixin {
    @WrapOperation(method = "doFill", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/NoiseRouter;finalDensity()"
                    + "Lnet/minecraft/world/level/levelgen/densityfunction/DensityFunction;"))
    private DensityFunction glab$fillDensity(NoiseRouter vanilla, Operation<DensityFunction> original,
            @Local(argsOnly = true) NoiseChunk chunk) {
        RandomState state = ((StandaloneNoiseChunkAccessor) chunk).glab$randomState();
        if (StandaloneGeneratorRuntime.uses(state)) {
            return ((StandaloneRandomStateAccessor) (Object) state).glab$router().finalDensity();
        }
        return original.call(vanilla);
    }

    @WrapOperation(method = "iterateNoiseColumn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/NoiseRouter;finalDensity()"
                    + "Lnet/minecraft/world/level/levelgen/densityfunction/DensityFunction;"))
    private DensityFunction glab$columnDensity(NoiseRouter vanilla, Operation<DensityFunction> original,
            @Local(argsOnly = true) RandomState state) {
        if (StandaloneGeneratorRuntime.uses(state)) {
            return ((StandaloneRandomStateAccessor) (Object) state).glab$router().finalDensity();
        }
        return original.call(vanilla);
    }
}
