package com.farlands.g1.mixin;

import com.farlands.g1.worldgen.terrain.H1TerrainRuntime;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftServer.class)
public class H1TerrainSpawnMixin {
    @Inject(method = "createLevels", at = @At("RETURN"))
    private void glab$applyTerrainSpawn(CallbackInfo ci) {
        H1TerrainRuntime.applySpawn((MinecraftServer) (Object) this);
    }
}
