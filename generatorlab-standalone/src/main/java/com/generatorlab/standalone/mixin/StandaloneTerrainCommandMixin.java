package com.generatorlab.standalone.mixin;

import com.generatorlab.standalone.StandaloneTerrainCommands;
import net.minecraft.commands.Commands;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Commands.class)
public class StandaloneTerrainCommandMixin {
    @Inject(method = "<init>", at = @At("TAIL"))
    private void glab$registerTerrainCommands(CallbackInfo ci) {
        StandaloneTerrainCommands.registerInto(((Commands) (Object) this).getDispatcher());
    }
}
