package com.farlands.g1.worldgen.terrain;

import com.farlands.g1.client.H1TerrainCreation;
import com.farlands.g1.client.WorldDraft;
import com.farlands.g1.util.FarConfig;
import com.farlands.g1.worldgen.generatorlab.GeneratorLibrary;
import com.generatorlab.core.terrain.TerrainDocumentCodec;
import com.generatorlab.core.terrain.TerrainLibrary;
import com.generatorlab.core.terrain.TerrainPack;
import com.generatorlab.core.terrain.TerrainPackBuilder;
import com.generatorlab.core.terrain.TerrainWorldStore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import net.minecraft.SharedConstants;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.WorldLoader;
import net.minecraft.server.WorldStem;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.storage.LevelDataAndDimensions.WorldDataAndGenSettings;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.PrimaryLevelData;

/** Headless 26.3 pack load and chunk write, without a Fabric launcher or a graphical client. */
public final class TerrainPickerCheck {
    public static void main(String[] args) throws Exception {
        Path root = Files.createTempDirectory(Path.of("."), "picker-").toAbsolutePath().normalize();
        Path fixture = Path.of(args[0]);
        System.setProperty(GeneratorLibrary.OVERRIDE, root.resolve("generatorlab").toString());
        System.out.println("terrain-picker-check-v1 " + H1TerrainRuntime.VERSION + " root=" + root);
        System.out.flush();
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        FarConfig.loadGlobalTemplate(root.resolve("config"));
        var document = TerrainDocumentCodec.parse(Files.readString(fixture.resolve("terrain-document.json")));
        TerrainPackBuilder.build(document, fixture.resolve("datapack"), root);
        TerrainPack pack = TerrainLibrary.list(GeneratorLibrary.root()).getFirst();
        String choice = "terrain:" + pack.id() + "@" + pack.hash();
        try (WorldStem vanilla = vanillaStem()) {
            check(vanilla.worldDataAndGenSettings().genSettings().dimensions().overworld()
                    .getBiomeSource().possibleBiomes().size() > 1, "expected vanilla normal preset");
            for (String name : List.of("baseline", "level-dat", "client-level-dat")) {
                Path world = draft(root, name, choice);
                if (!name.equals("baseline")) Files.write(world.resolve("level.dat"), new byte[]{10, 0, 0, 0});
                boolean installed = name.equals("client-level-dat") ? H1TerrainRuntime.installForCreation(world)
                        : H1TerrainRuntime.installFromWorldProperties(world);
                check(installed, "config install");
                check(!H1TerrainRuntime.installFromWorldProperties(world), "already bound");
                check(TerrainWorldStore.readBinding(world).terrainHash().equals(pack.hash()), "binding");
                check(TerrainPack.read(world.resolve(TerrainWorldStore.SNAPSHOT)).hash().equals(pack.hash()), "snapshot");
                H1TerrainRuntime.activate(world);
                checkChunk(world, vanilla);
            }

            var storage = LevelStorageSource.createDefault(root.resolve("worlds"));
            try (var access = storage.createAccess("copied-packs")) {
                Path world = access.getLevelDirectory().path();
                writeDraft(world, choice);
                Path extra = Files.createDirectories(world.resolve("datapacks/extra"));
                Files.copy(fixture.resolve("datapack/pack.mcmeta"), extra.resolve("pack.mcmeta"));
                check(!H1TerrainRuntime.installFromWorldProperties(world), "dedicated pack guard");
                check(H1TerrainRuntime.installForCreation(world), "screen with copied pack");
                var repository = ServerPacksSource.createPackRepository(access);
                try (WorldStem terrain = H1TerrainCreation.load(world, repository, vanilla.worldDataAndGenSettings(),
                        vanilla.registries(), Optional.of(WorldPresets.NORMAL), Runnable::run).join()) {
                    var options = terrain.worldDataAndGenSettings().genSettings().options();
                    check(options.seed() == 1729 && !options.generateStructures(), "world options");
                    var biomes = terrain.registries().compositeAccess().lookupOrThrow(Registries.LEVEL_STEM)
                            .getValue(LevelStem.OVERWORLD).generator().getBiomeSource().possibleBiomes();
                    check(biomes.size() == 1 && biomes.iterator().next().is(Biomes.THE_VOID), "preset override");
                    String managed = TerrainWorldStore.readBinding(world).managedPack();
                    check(terrain.worldDataAndGenSettings().data().getDataConfiguration().dataPacks()
                            .getEnabled().contains("file/" + managed), "persisted pack selection");
                    H1TerrainCreation.activateForLoad(world, repository.getSelectedIds());
                    System.out.println("managed preset=minecraft:the_void selected=" + repository.getSelectedIds());
                    checkChunk(world, terrain);
                    Files.move(world.resolve("datapacks").resolve(managed), world.resolve("removed-pack"));
                    H1TerrainCreation.prepareReopen(world);
                    check(Files.isRegularFile(world.resolve("datapacks").resolve(managed).resolve("pack.mcmeta")),
                            "restore from snapshot");
                    try {
                        H1TerrainCreation.activateForLoad(world, List.of("vanilla"));
                        throw new AssertionError("disabled pack accepted");
                    } catch (IllegalStateException expected) {
                        check(!H1TerrainRuntime.isActiveFor(Level.OVERWORLD), "stale terrain after rejection");
                    }
                    H1TerrainCreation.activateForLoad(world, repository.getSelectedIds());
                }
            }
        }
        Path ordinary = Files.createDirectory(root.resolve("ordinary"));
        WorldDraft.selectNoise(choice);
        WorldDraft.selectNoise("post118");
        WorldDraft.writeTo(ordinary);
        check(!H1TerrainRuntime.installForCreation(ordinary), "deselected terrain");
        H1TerrainCreation.activateForLoad(ordinary, List.of("vanilla"));
        check(!H1TerrainRuntime.isActiveFor(Level.OVERWORLD), "stale terrain in ordinary world");
        Path dedicated = Files.createDirectory(root.resolve("dedicated-terrain-selector"));
        WorldDraft.selectTerrain(choice);
        WorldDraft.writeTo(dedicated);
        String dedicatedConfig = Files.readString(dedicated.resolve("farlands.properties"));
        check(dedicatedConfig.contains("terrain=" + choice.substring(8) + "\n")
                && dedicatedConfig.contains("noise=mc263\n"), "dedicated terrain selector");
        Path dedicatedOff = Files.createDirectory(root.resolve("dedicated-terrain-off"));
        WorldDraft.selectTerrain("off");
        WorldDraft.writeTo(dedicatedOff);
        check(Files.readString(dedicatedOff.resolve("farlands.properties")).contains("terrain=\n"),
                "dedicated terrain off");
        for (String marker : List.of("region", "dimensions", "generatorlab")) {
            Path guarded = draft(root, "guard-" + marker, choice);
            Files.createDirectory(guarded.resolve(marker));
            check(!H1TerrainRuntime.installFromWorldProperties(guarded), marker);
            check(!Files.exists(guarded.resolve(TerrainWorldStore.BINDING)), "unexpected binding");
        }
        Path conflict = draft(root, "conflict", choice);
        Files.writeString(conflict.resolve("farlands.properties"),
                "terrain=" + choice.substring(8) + "\nnoise=lab:other@" + pack.hash() + "\n");
        try {
            H1TerrainRuntime.installForCreation(conflict);
            throw new AssertionError("density conflict accepted");
        } catch (IllegalStateException expected) {
            check(expected.getMessage().contains("cannot select both"), "unexpected conflict error");
            check(!Files.exists(conflict.resolve(TerrainWorldStore.BINDING)), "conflict binding");
        }
        Path creationSwitches = Files.createDirectory(root.resolve("creation-terrain-switches"));
        WorldDraft.selectTerrain(choice);
        WorldDraft.setTerrainSwitch("features", true);
        WorldDraft.setTerrainSwitch("structures", false);
        WorldDraft.writeTo(creationSwitches);
        check(com.generatorlab.core.terrain.TerrainWorldSwitches.read(creationSwitches)
                        .equals(java.util.Map.of("features", true, "structures", false)),
                "create-world terrain switch draft");
        check(WorldDraft.terrainSwitch("features") == null, "create-world terrain switch draft cleared");
        check(H1TerrainRuntime.installForCreation(creationSwitches), "create-world terrain install");
        H1TerrainRuntime.activate(creationSwitches);
        check(H1TerrainRuntime.runtimeSwitches().equals(java.util.Map.of("features", true, "structures", false)),
                "create-world terrain switches applied at activation");
        H1TerrainRuntime.deactivate();
        var commandDispatcher = new com.mojang.brigadier.CommandDispatcher<net.minecraft.commands.CommandSourceStack>();
        TerrainCommands.registerInto(commandDispatcher);
        var terrainCommand = commandDispatcher.getRoot().getChild("generatorlab").getChild("terrain");
        check(terrainCommand.getChild("status") != null && terrainCommand.getChild("switch") != null,
                "terrain command tree");
        System.out.println("terrain-picker-check-v1 PASS");
        System.out.flush();
    }

    private static Path draft(Path root, String name, String choice) throws Exception {
        Path world = Files.createDirectories(root.resolve(name).normalize());
        writeDraft(world, choice);
        return world;
    }

    private static void writeDraft(Path world, String choice) throws Exception {
        WorldDraft.selectNoise(choice);
        WorldDraft.writeTo(world);
        String config = Files.readString(world.resolve("farlands.properties"));
        check(config.contains("noise=mc263\n") && config.contains("terrain=" + choice.substring(8) + "\n"),
                "picker properties");
        check(FarConfig.draft() == null, "draft cleared");
    }

    private static WorldStem vanillaStem() {
        var config = new WorldLoader.PackConfig(ServerPacksSource.createVanillaTrustedRepository(),
                WorldDataConfiguration.DEFAULT, false, true);
        var init = new WorldLoader.InitConfig(config, Commands.CommandSelection.INTEGRATED,
                LevelBasedPermissionSet.GAMEMASTER);
        return WorldLoader.load(init, context -> {
            var dimensions = WorldPresets.createNormalWorldDimensions(context.datapackWorldRegistries());
            var baked = dimensions.bake(context.datapackDimensions().lookupOrThrow(Registries.LEVEL_STEM));
            var settings = new LevelSettings("Picker", GameType.SURVIVAL, LevelSettings.DifficultySettings.DEFAULT,
                    false, context.dataConfiguration());
            var data = new PrimaryLevelData(settings, baked.specialWorldProperty(), baked.lifecycle());
            var gen = new WorldGenSettings(new WorldOptions(1729, false, false), dimensions);
            return new WorldLoader.DataLoadOutput<>(new WorldDataAndGenSettings(data, gen),
                    baked.dimensionsRegistryAccess());
        }, WorldStem::new, Runnable::run, Runnable::run).join();
    }

    private static void checkChunk(Path world, WorldStem stem) {
        check(H1TerrainRuntime.isBoundTo(world) && !H1TerrainRuntime.isActiveFor(Level.NETHER), "world isolation");
        var chunk = new ProtoChunk(new ChunkPos(0, 0), UpgradeData.EMPTY, LevelHeightAccessor.create(-64, 384),
                PalettedContainerFactory.create(stem.registries().compositeAccess()), null);
        H1TerrainRuntime.fillChunk(chunk, 1729L);
        int count = 0;
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) for (int y = -64; y < 320; y++) {
            var expected = switch (y) {
                case 0 -> Blocks.GOLD_BLOCK.defaultBlockState();
                case 1 -> ((x + z) & 1) == 1 ? Blocks.LAPIS_BLOCK.defaultBlockState() : Blocks.AIR.defaultBlockState();
                case 2 -> x == 0 || z == 0 ? Blocks.DIAMOND_BLOCK.defaultBlockState() : Blocks.AIR.defaultBlockState();
                case 5 -> x == 7 && z == 9 ? Blocks.OAK_LOG.defaultBlockState().setValue(
                        RotatedPillarBlock.AXIS, net.minecraft.core.Direction.Axis.X) : Blocks.AIR.defaultBlockState();
                default -> Blocks.AIR.defaultBlockState();
            };
            var actual = chunk.getBlockState(new BlockPos(x, y, z));
            if (actual != expected) throw new AssertionError("unexpected " + actual + " at " + x + "," + y + "," + z);
            if (!actual.isAir()) count++;
        }
        check(count == 416, "non-air count");
        System.out.println(world.getFileName() + " seed=1729 chunk=0,0 cells=98304 mismatches=0 nonAir=" + count);
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
