package com.farlands.g1.mixin;

import com.farlands.g1.worldgen.StartupPregen;
import java.util.function.BooleanSupplier;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftServer.class)
abstract class DedicatedServerStartupPregenMixin {
    @Unique private static final String FARLANDS_PREGEN_SPEC = System.getProperty("farlands.pregen");
    @Unique private StartupPregen farlands$pregen;
    @Unique private boolean farlands$pregenFinished;

    @Inject(method = "tickServer", at = @At("HEAD"))
    private void farlands$advanceStartupPregen(BooleanSupplier hasTime, CallbackInfo ci) {
        var server = (MinecraftServer) (Object) this;
        if (FARLANDS_PREGEN_SPEC == null || farlands$pregenFinished || !server.isDedicatedServer()) return;
        try {
            if (farlands$pregen == null) {
                farlands$pregen = new StartupPregen(server.overworld(), FARLANDS_PREGEN_SPEC);
            }
            if (!farlands$pregen.tick()) return;
        } catch (RuntimeException failure) {
            if (farlands$pregen != null) farlands$pregen.releasePending();
            com.mojang.logging.LogUtils.getLogger().error("[Pregen] stopped before completion", failure);
        }
        farlands$pregen = null;
        farlands$pregenFinished = true;
        server.halt(false);
    }
}
