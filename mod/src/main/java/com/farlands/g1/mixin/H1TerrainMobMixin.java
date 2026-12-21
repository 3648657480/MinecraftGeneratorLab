package com.farlands.g1.mixin;

import com.farlands.g1.worldgen.terrain.H1TerrainRuntime;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NoiseBasedChunkGenerator.class)
public class H1TerrainMobMixin {
    @Inject(method = "spawnOriginalMobs", at = @At("HEAD"), cancellable = true)
    private void glab$mobSwitch(WorldGenRegion region, CallbackInfo ci) {
        if (H1TerrainRuntime.isActiveFor(region.getLevel().dimension())
                && !H1TerrainRuntime.mobsEnabled()) {
            ci.cancel();
        }
    }
}
