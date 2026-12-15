package com.farlands.g1.mixin;

import com.farlands.g1.util.FarConfig;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Loads {@code <world>/farlands.properties} before any chunk is created.
 *
 * <p>This used to live in the epoch mixin; the epoch is retired but the config
 * still has to be applied before world generation (mode, fluid limit, test
 * harness keys). A {@link FarConfig.ConfigException} propagates so an invalid
 * config becomes a normal crash report instead of a silent default run.</p>
 */
@Mixin(MinecraftServer.class)
public abstract class MinecraftServerConfigMixin {

    @Inject(method = "createLevels", at = @At("HEAD"))
    private void farlands$loadConfig(CallbackInfo ci) {
        MinecraftServer self = (MinecraftServer) (Object) this;
        FarConfig.load(self.getWorldPath(LevelResource.ROOT));
        if (System.getProperty("farlands.testgen.origin") != null && FarConfig.testgen() != null
                && (Integer.getInteger("farlands.testgen.grid", 0) > 0
                    || Integer.getInteger("farlands.testgen.scan", 0) == 1
                    || System.getProperty("farlands.testgen.seam") != null)
                && self.getWorldData().overworldData().isInitialized()) {
            throw new IllegalArgumentException("farlands.testgen.origin requires a fresh world");
        }
    }
}
