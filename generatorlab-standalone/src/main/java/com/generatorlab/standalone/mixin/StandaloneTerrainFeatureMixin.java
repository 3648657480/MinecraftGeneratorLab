package com.generatorlab.standalone.mixin;

import com.generatorlab.standalone.StandaloneTerrainRuntime;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** M1 default-off vanilla decoration gate for an active developer terrain. */
@Mixin(ChunkGenerator.class)
public class StandaloneTerrainFeatureMixin {
    @Inject(method = "applyBiomeDecoration", at = @At("HEAD"), cancellable = true)
    private void glab$skipDecoration(CallbackInfo ci,
            @Local(argsOnly = true) WorldGenLevel level) {
        if (StandaloneTerrainRuntime.isActiveFor(level.getLevel().dimension())
                && !StandaloneTerrainRuntime.vanillaDecorationEnabled()) {
            ci.cancel();
        }
    }
}
