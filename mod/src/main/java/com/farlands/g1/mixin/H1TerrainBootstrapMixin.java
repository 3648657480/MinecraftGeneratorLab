package com.farlands.g1.mixin;

import com.farlands.g1.worldgen.terrain.H1TerrainRuntime;
import com.generatorlab.core.terrain.TerrainWorldStore;
import com.llamalad7.mixinextras.sugar.Local;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.WorldLoader;
import net.minecraft.server.packs.repository.PackRepository;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** M3 dedicated H1: activate a world-bound terrain snapshot before pack/registry load. */
@Mixin(WorldLoader.class)
public class H1TerrainBootstrapMixin {
    @Inject(method = "load", at = @At("HEAD"))
    private static void glab$terrainBootstrap(CallbackInfoReturnable<CompletableFuture<?>> ci,
            @Local(argsOnly = true) WorldLoader.InitConfig initConfig) {
        Path world = H1TerrainRuntime.locateWorldDir();
        if (world == null) {
            return;
        }
        try {
            H1TerrainRuntime.installFromWorldProperties(world);
            if (!Files.isRegularFile(world.resolve(TerrainWorldStore.BINDING))) {
                return;
            }
            TerrainWorldStore.Binding binding = TerrainWorldStore.readBinding(world);
            TerrainWorldStore.ensureManagedPack(world, binding);
            H1TerrainRuntime.activate(world);
            PackRepository repository = initConfig.packConfig().packRepository();
            repository.reload();
            String wanted = binding.managedPack();
            String packId = repository.getAvailableIds().stream()
                    .filter(id -> id.equals("file/" + wanted) || id.endsWith("/" + wanted))
                    .findFirst().orElse(null);
            if (packId == null) {
                throw new IllegalStateException("H1 managed terrain datapack unavailable: " + wanted
                        + " available=" + repository.getAvailableIds());
            }
            boolean enabled = repository.getSelectedIds().contains(packId) || repository.addPack(packId);
            System.out.println("[GeneratorLab] " + H1TerrainRuntime.VERSION + " world-bootstrap id="
                    + binding.id() + " terrainHash=" + binding.terrainHash() + " packId=" + packId
                    + " enabled=" + enabled);
            System.out.flush();
            if (!enabled) throw new IllegalStateException("H1 cannot enable managed terrain datapack " + packId);
        } catch (IOException e) {
            throw new IllegalStateException("H1 terrain bootstrap failed for " + world, e);
        } finally {
            H1TerrainRuntime.clearPendingWorldDir(world);
        }
    }
}
