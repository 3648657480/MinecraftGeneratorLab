package com.generatorlab.standalone.mixin;

import com.generatorlab.standalone.StandaloneTerrainRuntime;
import com.generatorlab.core.terrain.TerrainWorldStore;
import com.llamalad7.mixinextras.sugar.Local;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.WorldLoader;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.FolderRepositorySource;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.repository.RepositorySource;
import net.minecraft.world.level.validation.DirectoryValidator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** M1/M2 developer gate: bring a terrain datapack into the world before registry loading. */
@Mixin(WorldLoader.class)
public class StandaloneTerrainBootstrapMixin {
    private static boolean glab$sourceAdded;
    private static String glab$packId;

    @Inject(method = "load", at = @At("HEAD"))
    private static void glab$addTerrainDatapack(CallbackInfoReturnable<CompletableFuture<?>> ci,
            @Local(argsOnly = true) WorldLoader.InitConfig initConfig) {
        String worldEnv = System.getenv(StandaloneTerrainRuntime.ENV_WORLD_DIR);
        Path world = StandaloneTerrainRuntime.locateWorldDir();
        if (world != null && ((worldEnv != null && !worldEnv.isBlank())
                || Files.isRegularFile(world.resolve(TerrainWorldStore.BINDING)))) {
            try {
                TerrainWorldStore.Binding binding = TerrainWorldStore.readBinding(world);
                TerrainWorldStore.ensureManagedPack(world, binding);
                StandaloneTerrainRuntime.initializeFromWorld(world);
                PackRepository repository = initConfig.packConfig().packRepository();
                repository.reload();
                String wanted = binding.managedPack();
                String packId = repository.getAvailableIds().stream()
                        .filter(id -> id.equals("file/" + wanted) || id.endsWith("/" + wanted))
                        .findFirst().orElse(null);
                if (packId == null) {
                    throw new IllegalStateException("managed terrain datapack is not available: " + wanted
                            + " available=" + repository.getAvailableIds());
                }
                boolean enabled = repository.getSelectedIds().contains(packId) || repository.addPack(packId);
                System.out.println("[GeneratorLab] " + StandaloneTerrainRuntime.VERSION + " world-bootstrap id="
                        + binding.id() + " terrainHash=" + binding.terrainHash() + " packId=" + packId
                        + " enabled=" + enabled + " selected=" + repository.getSelectedIds());
                System.out.flush();
                if (!enabled) {
                    throw new IllegalStateException("cannot enable managed terrain datapack " + packId);
                }
                return;
            } catch (IOException e) {
                throw new IllegalStateException("GeneratorLab M2 terrain world bootstrap failed for " + world, e);
            }
        }
        String rootEnv = System.getenv(StandaloneTerrainRuntime.ENV_ROOT);
        if (rootEnv == null || rootEnv.isBlank()) {
            return;
        }
        Path root = Paths.get(rootEnv).toAbsolutePath().normalize();
        if (!Files.isDirectory(root) || !Files.isRegularFile(root.resolve("datapack/pack.mcmeta"))) {
            throw new IllegalStateException("GeneratorLab terrain pack root has no datapack/pack.mcmeta: " + root);
        }
        PackRepository repository = initConfig.packConfig().packRepository();
        StandalonePackRepositorySourcesAccessor access =
                (StandalonePackRepositorySourcesAccessor) (Object) repository;
        if (!glab$sourceAdded) {
            Set<RepositorySource> sources = new HashSet<>(access.glab$sources());
            sources.add(new FolderRepositorySource(root, PackType.SERVER_DATA, PackSource.DEFAULT,
                    new DirectoryValidator(path -> false)));
            access.glab$setSources(sources);
            glab$sourceAdded = true;
        }
        Set<String> before = new HashSet<>(repository.getAvailableIds());
        repository.reload();
        Set<String> after = new HashSet<>(repository.getAvailableIds());
        after.removeAll(before);
        if (glab$packId == null) {
            if (after.contains("file/datapack") || repository.isAvailable("file/datapack")) {
                glab$packId = "file/datapack";
            } else if (!after.isEmpty()) {
                glab$packId = after.iterator().next();
            }
        }
        if (glab$packId == null) {
            throw new IllegalStateException("GeneratorLab terrain bootstrap discovered no datapack pack at " + root);
        }
        boolean enabled = repository.getSelectedIds().contains(glab$packId) || repository.addPack(glab$packId);
        System.out.println("[GeneratorLab] " + StandaloneTerrainRuntime.VERSION + " bootstrap root=" + root
                + " packId=" + glab$packId + " enabled=" + enabled + " selected=" + repository.getSelectedIds());
        System.out.flush();
        if (!enabled) {
            throw new IllegalStateException("GeneratorLab terrain bootstrap could not enable datapack " + glab$packId);
        }
    }
}
