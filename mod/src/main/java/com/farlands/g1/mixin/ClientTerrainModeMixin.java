package com.farlands.g1.mixin;

import com.farlands.g1.util.FarConfig;
import com.mojang.logging.LogUtils;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.AlertScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.WorldStem;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class ClientTerrainModeMixin {
    @Inject(method = "doWorldLoad", at = @At("HEAD"), cancellable = true)
    private void farlands$checkTerrainMode(LevelStorageAccess access, PackRepository packs, WorldStem stem,
            Optional<GameRules> gameRules, boolean quickPlay, CallbackInfo ci) {
        try {
            FarConfig.checkTerrainConfig(access.getLevelPath(LevelResource.ROOT));
        } catch (UnsupportedOperationException e) {
            LogUtils.getLogger().error("[TerrainMode] World load rejected: {}", e.toString());
            try {
                stem.close();
            } finally {
                access.safeClose();
            }
            Minecraft minecraft = (Minecraft) (Object) this;
            minecraft.getDownloadedPackSource().popAll();
            minecraft.gui.setScreen(new AlertScreen(() -> minecraft.gui.setScreen(new TitleScreen()),
                    Component.literal("World load rejected"), Component.literal(e.getMessage())));
            ci.cancel();
        }
    }
}
