package com.farlands.g1.mixin;

import com.farlands.g1.worldgen.terrain.H1TerrainRuntime;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkGenerator.class)
public class H1TerrainDecorationMixin {
    @Inject(method = "applyBiomeDecoration", at = @At("HEAD"), cancellable = true)
    private void glab$skipDecoration(CallbackInfo ci, @Local(argsOnly = true) WorldGenLevel level) {
        if (H1TerrainRuntime.isActiveFor(level.getLevel().dimension())
                && !H1TerrainRuntime.vanillaDecorationEnabled()) {
            ci.cancel();
        }
    }
}
