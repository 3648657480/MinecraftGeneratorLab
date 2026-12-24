package com.farlands.g1.mixin;

import com.farlands.g1.client.FarLandsI18n;
import com.farlands.g1.client.FarLandsWorldTab;
import com.farlands.g1.client.FarLandsTerrainTab;
import com.farlands.g1.client.FarLandsNoiseTab;
import com.farlands.g1.client.WorldDraft;
import com.farlands.g1.client.H1TerrainCreation;
import com.farlands.g1.worldgen.terrain.H1TerrainRuntime;
import com.mojang.logging.LogUtils;
import com.farlands.g1.util.FarConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.tabs.MenuTabBar;
import net.minecraft.client.gui.components.tabs.Tab;
import net.minecraft.client.gui.screens.AlertScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.WorldOpenFlows;
import net.minecraft.core.LayeredRegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.server.RegistryLayer;
import net.minecraft.server.ReloadableServerResources;
import net.minecraft.server.WorldStem;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.LevelDataAndDimensions.WorldDataAndGenSettings;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;

/**
 * Adds the FarLands tabs to the create-world screen and writes the chosen
 * configuration into the new world folder before generation.
 *
 * <p>This is the whole point of the config design: the properties are set
 * BEFORE world creation, and never edited from inside a running world.</p>
 */
@Mixin(CreateWorldScreen.class)
public class CreateWorldScreenMixin {

    @Redirect(method = "init",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/tabs/MenuTabBar$Builder;addTabs([Lnet/minecraft/client/gui/components/tabs/Tab;)Lnet/minecraft/client/gui/components/tabs/MenuTabBar$Builder;"))
    private MenuTabBar.Builder farlands$addConfigTabs(MenuTabBar.Builder builder, Tab[] tabs) {
        return builder.addTabs(tabs)
            .addTab(new FarLandsWorldTab())
            .addTab(new FarLandsNoiseTab())
            .addTab(new FarLandsTerrainTab());
    }

    @Inject(method = "onCreate", at = @At("HEAD"), cancellable = true)
    private void farlands$checkWorldDraftBeforeCreate(CallbackInfo ci) {
        try {
            FarConfig.checkWorldDraft(WorldDraft.get());
        } catch (FarConfig.ConfigException e) {
            Minecraft minecraft = Minecraft.getInstance();
            CreateWorldScreen screen = (CreateWorldScreen) (Object) this;
            minecraft.gui.setScreen(new AlertScreen(() -> minecraft.gui.setScreen(screen),
                FarLandsI18n.t("FarLands 设置无效", "Invalid FarLands settings"),
                Component.literal(e.getMessage())));
            ci.cancel();
        }
    }

    @Inject(method = "onClose", at = @At("HEAD"))
    private void farlands$discardDraft(CallbackInfo ci) {
        WorldDraft.clear();
    }

    // 26.3 normally reuses registries loaded before the picker existed. Only a
    // terrain selection needs another registry load, now with the actual world packs.
    @Redirect(method = "createNewWorld", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/screens/worldselection/WorldOpenFlows;createLevelFromExistingSettings("
            + "Lnet/minecraft/world/level/storage/LevelStorageSource$LevelStorageAccess;"
            + "Lnet/minecraft/server/ReloadableServerResources;Lnet/minecraft/core/LayeredRegistryAccess;"
            + "Lnet/minecraft/world/level/storage/LevelDataAndDimensions$WorldDataAndGenSettings;Ljava/util/Optional;)V"))
    private void farlands$createWorld(WorldOpenFlows flows, LevelStorageSource.LevelStorageAccess access,
            ReloadableServerResources resources, LayeredRegistryAccess<RegistryLayer> registries,
            WorldDataAndGenSettings settings, Optional<GameRules> rules) {
        Minecraft minecraft = Minecraft.getInstance();
        Path world = access.getLevelDirectory().path();
        WorldStem stem = null;
        PackRepository repository = null;
        try {
            WorldDraft.writeTo(world);
            if (H1TerrainRuntime.installForCreation(world)) {
                var ui = ((CreateWorldScreen) (Object) this).getUiState();
                var preset = ui.getWorldType().preset();
                repository = ServerPacksSource.createPackRepository(access);
                var load = H1TerrainCreation.load(world, repository, settings, registries,
                        preset == null || ui.getPresetEditor() != null ? Optional.empty() : preset.unwrapKey(),
                        minecraft);
                minecraft.managedBlock(load::isDone);
                stem = load.join();
            }
        } catch (IOException | RuntimeException e) {
            access.safeClose();
            LogUtils.getLogger().error("Cannot prepare FarLands world {}", world, e);
            minecraft.gui.setScreen(new AlertScreen(() -> minecraft.gui.setScreen(new TitleScreen()),
                    Component.literal("World creation failed"), Component.literal(e.toString())));
            return;
        }
        if (stem == null) {
            flows.createLevelFromExistingSettings(access, resources, registries, settings, rules);
        } else {
            minecraft.doWorldLoad(access, repository, stem, rules, true);
        }
    }
}
