package com.generatorlab.standalone.mixin;

import com.generatorlab.standalone.StandaloneGeneratorRuntime;
import com.generatorlab.standalone.StandaloneTerrainRuntime;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftServer.class)
public abstract class StandaloneServerMixin {
    @Inject(method = "createLevels", at = @At("HEAD"))
    private void glab$bindWorld(CallbackInfo ci) {
        StandaloneGeneratorRuntime.bindWorld((MinecraftServer) (Object) this);
    }

    @Inject(method = "createLevels", at = @At("RETURN"))
    private void glab$applyTerrainSpawn(CallbackInfo ci) {
        StandaloneTerrainRuntime.applySpawn((MinecraftServer) (Object) this);
    }
}
