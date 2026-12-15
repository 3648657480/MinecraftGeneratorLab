package com.farlands.g1.mixin;

import com.farlands.g1.worldgen.cwg.CwgNoiseSystem;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.Optional;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(NoiseChunk.class)
public class NoiseChunkCwgMixin {
    @Unique private static final Aquifer.FluidStatus FARLANDS_CWG_AIR =
            new Aquifer.FluidStatus(Integer.MIN_VALUE, Blocks.AIR.defaultBlockState());

    @WrapOperation(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/NoiseGeneratorSettings;aquifers()Ljava/util/Optional;"))
    private Optional<Aquifer.Config> farlands$disableCwgAquifer(NoiseGeneratorSettings settings,
            Operation<Optional<Aquifer.Config>> original, @Local(argsOnly = true) RandomState state) {
        return CwgNoiseSystem.uses(state) ? Optional.empty() : original.call(settings);
    }

    @WrapOperation(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/Aquifer;createDisabled("
                    + "Lnet/minecraft/world/level/levelgen/Aquifer$FluidPicker;)"
                    + "Lnet/minecraft/world/level/levelgen/Aquifer;"))
    private Aquifer farlands$cwgAir(Aquifer.FluidPicker picker, Operation<Aquifer> original,
            @Local(argsOnly = true) RandomState state) {
        if (CwgNoiseSystem.uses(state)) {
            return original.call((Aquifer.FluidPicker) (x, y, z) -> FARLANDS_CWG_AIR);
        }
        return original.call(picker);
    }
}
