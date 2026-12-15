package com.farlands.g1.mixin;

import com.farlands.g1.window.LocalGenerationBounds;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.level.levelgen.densityfunction.DensitySamplerSet;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Aquifer.Config.class)
public class AquiferConfigFrameMixin {
    @Inject(method = "create", at = @At("HEAD"))
    private void farlands$checkVolume(DensitySamplerSet samplers, PositionalRandomFactory random,
            DensityVolume volume, Aquifer.FluidPicker picker, CallbackInfoReturnable<Aquifer> cir) {
        LocalGenerationBounds.require(volume.minBlockX(), volume.minBlockZ(), "Aquifer.Config.create minimum");
        LocalGenerationBounds.require(volume.maxBlockX(), volume.maxBlockZ(), "Aquifer.Config.create maximum");
    }
}
