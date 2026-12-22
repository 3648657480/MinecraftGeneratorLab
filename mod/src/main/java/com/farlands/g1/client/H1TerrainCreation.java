package com.farlands.g1.client;

import com.farlands.g1.worldgen.terrain.H1TerrainRuntime;
import com.generatorlab.core.terrain.TerrainWorldStore;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.commands.Commands;
import net.minecraft.core.LayeredRegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.RegistryLayer;
import net.minecraft.server.WorldLoader;
import net.minecraft.server.WorldStem;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.util.Util;
import net.minecraft.world.level.DataPackConfig;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.storage.LevelDataAndDimensions.WorldDataAndGenSettings;

/** Loads the screen's selection against the new world's managed datapack. */
public final class H1TerrainCreation {
    private H1TerrainCreation() {}

    public static CompletableFuture<WorldStem> load(Path world, PackRepository repository,
            WorldDataAndGenSettings settings, LayeredRegistryAccess<RegistryLayer> previous,
            Optional<ResourceKey<WorldPreset>> preset, Executor client) throws IOException {
        String pack = "file/" + TerrainWorldStore.readBinding(world).managedPack();
        WorldDataConfiguration original = settings.data().getDataConfiguration();
        var enabled = new ArrayList<>(original.dataPacks().getEnabled());
        if (!enabled.contains(pack)) enabled.add(pack);
        var disabled = original.dataPacks().getDisabled().stream().filter(id -> !id.equals(pack)).toList();
        var config = new WorldDataConfiguration(new DataPackConfig(enabled, disabled), original.enabledFeatures());
        var init = new WorldLoader.InitConfig(new WorldLoader.PackConfig(repository, config, false, false),
                Commands.CommandSelection.INTEGRATED, LevelBasedPermissionSet.GAMEMASTER);
        return WorldLoader.load(init, context -> {
            if (!context.dataConfiguration().dataPacks().getEnabled().contains(pack)) {
                throw new IllegalStateException("Missing managed terrain datapack " + pack);
            }
            var registries = context.datapackWorldRegistries();
            WorldGenSettings gen;
            if (preset.isPresent()) {
                // A pack can replace the normal preset itself, including its biome source.
                var dimensions = registries.lookupOrThrow(Registries.WORLD_PRESET)
                        .getOrThrow(preset.get()).value().createWorldDimensions();
                gen = new WorldGenSettings(settings.genSettings().options(), dimensions);
            } else {
                // Preserve custom dimensions just as CreateWorldScreen.applyNewPackConfig does.
                var encoded = WorldGenSettings.CODEC.encodeStart(
                        previous.compositeAccess().createSerializationContext(JsonOps.INSTANCE),
                        settings.genSettings()).getOrThrow();
                gen = WorldGenSettings.CODEC.parse(registries.createSerializationContext(JsonOps.INSTANCE),
                        encoded).getOrThrow();
            }
            var baked = gen.dimensions().bake(context.datapackDimensions().lookupOrThrow(Registries.LEVEL_STEM));
            if (!(baked.dimensions().getValueOrThrow(LevelStem.OVERWORLD).generator() instanceof NoiseBasedChunkGenerator)) {
                throw new IllegalStateException("H1 terrain requires a noise-based overworld");
            }
            settings.data().setDataConfiguration(context.dataConfiguration());
            return new WorldLoader.DataLoadOutput<>(new WorldDataAndGenSettings(settings.data(), gen),
                    baked.dimensionsRegistryAccess());
        }, WorldStem::new, Util.backgroundExecutor(), client);
    }

    /** Restore only a frozen binding on reopen. Never install from an existing save's properties. */
    public static void prepareReopen(Path world) throws IOException {
        if (Files.exists(world.resolve(TerrainWorldStore.BINDING), LinkOption.NOFOLLOW_LINKS)) {
            TerrainWorldStore.ensureManagedPack(world, TerrainWorldStore.readBinding(world));
        }
    }

    public static void activateForLoad(Path world, Collection<String> selected) throws IOException {
        H1TerrainRuntime.deactivate();
        if (!Files.exists(world.resolve(TerrainWorldStore.BINDING), LinkOption.NOFOLLOW_LINKS)) return;
        String pack = "file/" + TerrainWorldStore.readBinding(world).managedPack();
        if (!selected.contains(pack)) throw new IllegalStateException("Required terrain datapack disabled: " + pack);
        H1TerrainRuntime.activate(world);
    }
}
