package com.generatorlab.standalone.mixin;

import com.generatorlab.standalone.StandaloneTerrainRuntime;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Initial biome mob spawning is a declared, default-off worldgen switch. */
@Mixin(NoiseBasedChunkGenerator.class)
public class StandaloneMobSwitchMixin {
    @Inject(method = "spawnOriginalMobs", at = @At("HEAD"), cancellable = true)
    private void glab$mobSwitch(WorldGenRegion region, CallbackInfo ci) {
        if (StandaloneTerrainRuntime.isActiveFor(region.getLevel().dimension())
                && !StandaloneTerrainRuntime.mobsEnabled()) {
            ci.cancel();
        }
    }
}
