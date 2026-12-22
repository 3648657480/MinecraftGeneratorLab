package com.farlands.g1.mixin;

import com.farlands.g1.client.H1TerrainCreation;
import com.mojang.serialization.Dynamic;
import java.io.IOException;
import net.minecraft.client.gui.screens.worldselection.WorldOpenFlows;
import net.minecraft.server.WorldStem;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WorldOpenFlows.class)
abstract class H1TerrainReopenMixin {
    @Inject(method = "loadWorldStem", at = @At("HEAD"))
    private void glab$restoreTerrainPack(LevelStorageAccess access, Dynamic<?> data, boolean safeMode,
            PackRepository repository, CallbackInfoReturnable<WorldStem> ci) throws IOException {
        H1TerrainCreation.prepareReopen(access.getLevelDirectory().path());
    }
}
