package com.generatorlab.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.generatorlab.api.terrain.TerrainChunk;
import com.generatorlab.core.cli.Main;
import com.generatorlab.core.compile.CompiledTerrainGenerator;
import com.generatorlab.core.compile.JavaTerrainCompiler;
import com.generatorlab.core.terrain.LoadedTerrainGenerator;
import com.generatorlab.core.terrain.TerrainBlockState;
import com.generatorlab.core.terrain.TerrainBuffer;
import com.generatorlab.core.terrain.TerrainBundle;
import com.generatorlab.core.terrain.TerrainDocument;
import com.generatorlab.core.terrain.TerrainDocumentCodec;
import com.generatorlab.core.terrain.TerrainPack;
import com.generatorlab.core.terrain.TerrainPackBuilder;
import com.generatorlab.core.terrain.TerrainPackZip;
import com.generatorlab.core.terrain.TerrainLibrary;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.generatorlab.core.terrain.TerrainWorldStore;
import com.generatorlab.core.terrain.TerrainWorldSwitches;
import com.google.gson.JsonObject;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TerrainCoreTest {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final String ENTRY = "generatorlab.testing.PatternTerrain";
    private static final String SOURCE = """
            package generatorlab.testing;
            import com.generatorlab.api.terrain.*;
            public final class PatternTerrain implements TerrainGenerator {
                @Override
                public void generate(TerrainChunk chunk, TerrainWriter out) {
                    int baseX = chunk.chunkX() * 16;
                    int baseZ = chunk.chunkZ() * 16;
                    long parity = Long.hashCode(chunk.seed()) & 1L;
                    for (int x = 0; x < 16; x++) {
                        for (int z = 0; z < 16; z++) {
                            int wx = baseX + x;
                            int wz = baseZ + z;
                            out.setBlock(x, 0, z, "minecraft:gold_block");
                            if (((wx + wz) & 1L) == parity) {
                                out.setBlock(x, 1, z, "minecraft:lapis_block");
                            }
                            if (Math.floorMod(wx, 16) == 0 || Math.floorMod(wz, 16) == 0) {
                                out.setBlock(x, 2, z, "minecraft:diamond_block");
                            }
                        }
                    }
                    if (((chunk.chunkX() + chunk.chunkZ()) & 1) == 0) {
                        out.setBlock(7, 5, 9, "minecraft:oak_log[axis=x]");
                    }
                }
            }
            """;

    private static String documentJson(String id, String name) {
        JsonObject files = new JsonObject();
        files.addProperty(ENTRY.replace('.', '/') + ".java", SOURCE);
        JsonObject source = new JsonObject();
        source.addProperty("entryClass", ENTRY);
        source.add("files", files);
        JsonObject root = new JsonObject();
        root.addProperty("schema", TerrainDocumentCodec.SCHEMA);
        root.addProperty("id", id);
        root.addProperty("name", name);
        root.addProperty("description", "Synthetic M1 terrain fixture");
        root.addProperty("terrainApi", 1);
        root.addProperty("kind", "java");
        root.add("source", source);
        return GSON.toJson(root);
    }

    private static TerrainDocument document() {
        return TerrainDocumentCodec.parse(documentJson("m1_fixture", "M1 fixture"));
    }

    private static TerrainBuffer fill(TerrainDocument document, int cx, int cz, long seed) {
        CompiledTerrainGenerator compiled = JavaTerrainCompiler.compile(document);
        return TerrainBuffer.fill(new TerrainChunk(cx, cz, -64, 320, seed), compiled.generator());
    }

    @Test
    void documentCompileFillIsDeterministicAndUsesSignedCoordinates() {
        TerrainDocument document = document();
        CompiledTerrainGenerator first = JavaTerrainCompiler.compile(document);
        CompiledTerrainGenerator second = JavaTerrainCompiler.compile(document);
        assertEquals(document.documentHash(), first.documentHash());
        assertEquals(first.documentHash(), second.documentHash());
        assertEquals(java.util.Arrays.equals(first.classFiles().get(ENTRY), second.classFiles().get(ENTRY)), true);

        TerrainBuffer a = TerrainBuffer.fill(new TerrainChunk(0, 0, -64, 320, 1729), first.generator());
        TerrainBuffer b = TerrainBuffer.fill(new TerrainChunk(0, 0, -64, 320, 1729), second.generator());
        assertEquals(98304, a.blockCount());
        assertEquals(256, a.nonAirCount() - 128 - 31 - 1);
        assertEquals("minecraft:gold_block", a.blockAt(0, 0, 0));
        assertEquals(a.nonAirCount(), b.nonAirCount());
        assertEquals(a.blockAt(7, 5, 9), "minecraft:oak_log[axis=x]");

        TerrainBuffer signed = TerrainBuffer.fill(new TerrainChunk(-1, 0, -64, 320, 1729), first.generator());
        assertEquals(98304, signed.blockCount());
        assertEquals("minecraft:gold_block", signed.blockAt(0, 0, 0));
        assertEquals("minecraft:diamond_block", signed.blockAt(0, 2, 0));
        assertNotEquals(a.writes(), signed.writes());
    }

    @Test
    void invalidWritesAndBlockStatesAreRejectedBeforeAcceptance() {
        TerrainBuffer buffer = new TerrainBuffer(-64, 320);
        assertThrows(GeneratorLabException.class, () -> buffer.setBlock(16, 0, 0, "minecraft:stone"));
        assertThrows(GeneratorLabException.class, () -> buffer.setBlock(0, 320, 0, "minecraft:stone"));
        assertThrows(GeneratorLabException.class, () -> buffer.setBlock(0, 0, 0, "minecraft:stone{nbt}"));
        assertThrows(GeneratorLabException.class, () -> buffer.setBlock(0, 0, 0, "#minecraft:logs"));
        buffer.setBlock(0, -64, 0, "minecraft:oak_log[waterlogged=false,axis=x]");
        assertEquals("minecraft:oak_log[axis=x,waterlogged=false]", buffer.blockAt(0, -64, 0));
        assertEquals("minecraft:stone", TerrainBlockState.parse("minecraft:stone"));
        assertThrows(GeneratorLabException.class, () -> TerrainDocumentCodec.parse(
                documentJson("m1_fixture", "M1 fixture").replace("terrainApi\":1", "terrainApi\":2")));
    }

    @Test
    void bundleRoundTripAndTamperRejection(@TempDir Path dir) throws Exception {
        CompiledTerrainGenerator compiled = JavaTerrainCompiler.compile(document());
        Path bundle = dir.resolve("bundle");
        TerrainBundle.write(bundle, compiled);
        assertTrue(Files.isRegularFile(bundle.resolve(TerrainBundle.DOCUMENT)));
        assertTrue(Files.isRegularFile(bundle.resolve(TerrainBundle.MANIFEST)));
        assertTrue(Files.isRegularFile(bundle.resolve("classes/generatorlab/testing/PatternTerrain.class")));
        LoadedTerrainGenerator loaded = TerrainBundle.read(bundle);
        assertEquals(compiled.documentHash(), loaded.documentHash());
        assertEquals(compiled.classFiles().get(ENTRY).length, loaded.compiled().classFiles().get(ENTRY).length);
        assertEquals("m1_fixture", loaded.document().id());

        byte[] bytes = loaded.compiled().classFiles().get(ENTRY);
        Path classFile = bundle.resolve("classes/generatorlab/testing/PatternTerrain.class");
        bytes[bytes.length - 1] ^= 1;
        Files.write(classFile, bytes);
        GeneratorLabException error = assertThrows(GeneratorLabException.class, () -> TerrainBundle.read(bundle));
        assertTrue(error.getMessage().contains("hash mismatch"));
    }

    @Test
    void cliTerrainCompileAndFillProduceTsv(@TempDir Path dir) throws Exception {
        Path doc = dir.resolve("terrain-document.json");
        Files.writeString(doc, documentJson("m1_cli", "M1 CLI"), StandardCharsets.UTF_8);
        Path bundle = dir.resolve("bundle");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        assertEquals(0, Main.run(new String[]{"terrain-compile", doc.toString(), "--out", bundle.toString()},
                new PrintStream(out, true, StandardCharsets.UTF_8), new PrintStream(err, true, StandardCharsets.UTF_8)));
        assertTrue(out.toString(StandardCharsets.UTF_8).contains("terrain-compiled id=m1_cli"));

        Path tsv = dir.resolve("chunk.tsv");
        out.reset();
        assertEquals(0, Main.run(new String[]{"terrain-fill", bundle.toString(), "--chunk-x", "-1", "--chunk-z", "0",
                        "--seed", "1729", "--min-y", "-64", "--max-y", "320", "--out", tsv.toString()},
                new PrintStream(out, true, StandardCharsets.UTF_8), new PrintStream(err, true, StandardCharsets.UTF_8)));
        assertTrue(out.toString(StandardCharsets.UTF_8).contains("blocks=98304"));
        assertTrue(Files.size(tsv) > 100000);
        assertEquals('-' , Files.readAllLines(tsv).get(0).charAt(0));
        assertTrue(err.toString(StandardCharsets.UTF_8).isEmpty(), err.toString(StandardCharsets.UTF_8));
    }

    @Test
    void terrainPackSealAndWorldBindingRestoreManagedDatapack(@TempDir Path dir) throws Exception {
        Path pack = dir.resolve("pack");
        CompiledTerrainGenerator compiled = JavaTerrainCompiler.compile(document());
        TerrainBundle.write(pack, compiled);
        Files.createDirectories(pack.resolve("datapack"));
        Files.writeString(pack.resolve("datapack/pack.mcmeta"), "{}", StandardCharsets.UTF_8);
        String digest = TerrainPack.datapackDigest(pack);
        LoadedTerrainGenerator written = TerrainBundle.read(pack);
        String hash = TerrainPack.computeHash("m1_fixture", written.bundleHash(), digest);
        JsonObject manifest = new JsonObject();
        manifest.addProperty("schema", TerrainPack.SCHEMA);
        manifest.addProperty("id", "m1_fixture");
        manifest.addProperty("name", "M1 fixture pack");
        manifest.addProperty("hash", hash);
        manifest.addProperty("bundleHash", written.bundleHash());
        manifest.addProperty("documentHash", written.documentHash());
        manifest.addProperty("dataPackDigest", digest);
        Files.writeString(pack.resolve(TerrainPack.MANIFEST), GSON.toJson(manifest), StandardCharsets.UTF_8);
        assertEquals(hash, TerrainPack.read(pack).hash());
        String validManifest = Files.readString(pack.resolve(TerrainPack.MANIFEST), StandardCharsets.UTF_8);
        Files.writeString(pack.resolve(TerrainPack.MANIFEST),
                validManifest.replace(hash, "0".repeat(64)), StandardCharsets.UTF_8);
        assertThrows(GeneratorLabException.class, () -> TerrainPack.read(pack));
        Files.writeString(pack.resolve(TerrainPack.MANIFEST), validManifest, StandardCharsets.UTF_8);

        Path world = dir.resolve("world");
        TerrainWorldStore.install(world, pack);
        TerrainWorldStore.Binding binding = TerrainWorldStore.readBinding(world);
        assertEquals(hash, binding.terrainHash());
        Path managed = world.resolve("datapacks").resolve(binding.managedPack());
        assertEquals(digest, TerrainPack.treeDigest(managed));
        assertTrue(Files.isRegularFile(world.resolve(TerrainWorldStore.SNAPSHOT).resolve(TerrainPack.MANIFEST)));
        var tree = Files.walk(managed).sorted(java.util.Comparator.reverseOrder()).toList();
        for (Path path : tree) Files.delete(path);
        assertTrue(Files.notExists(managed));
        TerrainWorldStore.ensureManagedPack(world, binding);
        assertEquals(digest, TerrainPack.treeDigest(managed));
        Files.writeString(managed.resolve("pack.mcmeta"), "tampered", StandardCharsets.UTF_8);
        assertThrows(GeneratorLabException.class, () -> TerrainWorldStore.ensureManagedPack(world, binding));
        Path repaired = TerrainWorldStore.restoreManagedPack(world);
        assertEquals(digest, TerrainPack.treeDigest(repaired));
        TerrainWorldStore.ensureManagedPack(world, binding);

        Files.writeString(pack.resolve("datapack/extra.json"), "{}", StandardCharsets.UTF_8);
        assertThrows(GeneratorLabException.class, () -> TerrainPack.read(pack));
    }

    @Test
    void terrainPackBuilderSealsIntoVersionLibrary(@TempDir Path dir) throws Exception {
        Path datapack = dir.resolve("datapack");
        Files.createDirectories(datapack);
        Files.writeString(datapack.resolve("pack.mcmeta"), "{}", StandardCharsets.UTF_8);
        Path version = dir.resolve("version");
        TerrainPack pack = TerrainPackBuilder.build(document(), datapack, version);
        assertTrue(Files.isRegularFile(version.resolve("generatorlab/terrains/m1_fixture")
                .resolve(pack.hash()).resolve("terrain.json")));
        assertEquals(pack.hash(), TerrainPackBuilder.build(document(), datapack, version).hash());
        TerrainPack found = TerrainLibrary.find(version, "m1_fixture", pack.hash());
        assertEquals(pack.bundleHash(), found.bundleHash());
        assertEquals(1, TerrainLibrary.list(version).size());
    }

    @Test
    void terrainInstallRollsBackNewSnapshotOnManagedFailure(@TempDir Path dir) throws Exception {
        Path datapack = dir.resolve("datapack");
        Files.createDirectories(datapack);
        Files.writeString(datapack.resolve("pack.mcmeta"), "{}", StandardCharsets.UTF_8);
        TerrainPack pack = TerrainPackBuilder.build(document(), datapack, dir.resolve("version"));
        Path world = dir.resolve("world");
        Path managed = world.resolve("datapacks").resolve("generatorlab-terrain-" + pack.hash());
        Files.createDirectories(managed.getParent());
        Files.writeString(managed, "blocker", StandardCharsets.UTF_8);
        assertThrows(java.io.IOException.class, () -> TerrainWorldStore.install(world, pack.directory()));
        org.junit.jupiter.api.Assertions.assertFalse(Files.exists(world.resolve(TerrainWorldStore.SNAPSHOT)));
        org.junit.jupiter.api.Assertions.assertFalse(Files.exists(world.resolve(TerrainWorldStore.BINDING)));
        Files.delete(managed);
        TerrainWorldStore.install(world, pack.directory());
        TerrainWorldStore.Binding binding = TerrainWorldStore.readBinding(world);
        assertEquals(pack.hash(), binding.terrainHash());
        assertTrue(Files.isDirectory(managed));
    }

    @Test
    void terrainInstallRejectsConcurrentFileLock(@TempDir Path dir) throws Exception {
        Path datapack = dir.resolve("datapack");
        Files.createDirectories(datapack);
        Files.writeString(datapack.resolve("pack.mcmeta"), "{}", StandardCharsets.UTF_8);
        TerrainPack pack = TerrainPackBuilder.build(document(), datapack, dir.resolve("version"));
        Path world = dir.resolve("world");
        Path lockFile = world.resolve(TerrainWorldStore.TERRAIN_DIR).resolve(".install.lock");
        Files.createDirectories(lockFile.getParent());
        try (FileChannel channel = FileChannel.open(lockFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             FileLock ignored = channel.lock()) {
            assertThrows(GeneratorLabException.class, () -> TerrainWorldStore.install(world, pack.directory()));
        }
        TerrainWorldStore.install(world, pack.directory());
        assertEquals(pack.hash(), TerrainWorldStore.readBinding(world).terrainHash());
    }

    @Test
    void terrainInstallIsRejectedWhenAnotherProcessHoldsLock(@TempDir Path dir) throws Exception {
        Path datapack = dir.resolve("datapack");
        Files.createDirectories(datapack);
        Files.writeString(datapack.resolve("pack.mcmeta"), "{}", StandardCharsets.UTF_8);
        TerrainPack pack = TerrainPackBuilder.build(document(), datapack, dir.resolve("version"));
        Path world = dir.resolve("world");
        Path lockFile = world.resolve(TerrainWorldStore.TERRAIN_DIR).resolve(".install.lock");
        Files.createDirectories(lockFile.getParent());
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        Process process = new ProcessBuilder(java, "-cp", System.getProperty("java.class.path"),
                "com.generatorlab.core.TerrainLockProbe", lockFile.toString())
                .redirectErrorStream(true).start();
        try {
            Thread.sleep(1500);
            if (!process.isAlive()) {
                throw new AssertionError("lock probe exited early: "
                        + new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8));
            }
            assertThrows(GeneratorLabException.class, () -> TerrainWorldStore.install(world, pack.directory()));
        } finally {
            process.destroyForcibly();
            process.waitFor();
        }
        TerrainWorldStore.install(world, pack.directory());
        assertEquals(pack.hash(), TerrainWorldStore.readBinding(world).terrainHash());
    }

    @Test
    void terrainInstallWithExistingBindingFailureKeepsOldWorldReadable(@TempDir Path dir) throws Exception {
        Path datapack = dir.resolve("datapack");
        Files.createDirectories(datapack);
        Files.writeString(datapack.resolve("pack.mcmeta"), "{}", StandardCharsets.UTF_8);
        TerrainPack pack = TerrainPackBuilder.build(document(), datapack, dir.resolve("version"));
        Path world = dir.resolve("world");
        TerrainWorldStore.install(world, pack.directory());
        TerrainWorldStore.Binding original = TerrainWorldStore.readBinding(world);
        String bindingBefore = Files.readString(world.resolve(TerrainWorldStore.BINDING), StandardCharsets.UTF_8);
        Path managed = world.resolve("datapacks").resolve(original.managedPack());
        var tree = Files.walk(managed).sorted(java.util.Comparator.reverseOrder()).toList();
        for (Path path : tree) Files.delete(path);
        Files.writeString(managed, "blocker", StandardCharsets.UTF_8);
        assertThrows(java.io.IOException.class, () -> TerrainWorldStore.install(world, pack.directory()));
        assertEquals(bindingBefore, Files.readString(world.resolve(TerrainWorldStore.BINDING), StandardCharsets.UTF_8));
        assertEquals(original.terrainHash(), TerrainWorldStore.readBinding(world).terrainHash());
        assertEquals(pack.hash(), TerrainPack.read(world.resolve(TerrainWorldStore.SNAPSHOT)).hash());
        Files.delete(managed);
        TerrainWorldStore.ensureManagedPack(world, original);
        assertEquals(pack.dataPackDigest(), TerrainPack.treeDigest(managed));
    }

    @Test
    void corruptedBindingAndSnapshotAreRejected(@TempDir Path dir) throws Exception {
        Path datapack = dir.resolve("datapack");
        Files.createDirectories(datapack);
        Files.writeString(datapack.resolve("pack.mcmeta"), "{}", StandardCharsets.UTF_8);
        TerrainPack pack = TerrainPackBuilder.build(document(), datapack, dir.resolve("version"));
        Path world = dir.resolve("world");
        TerrainWorldStore.install(world, pack.directory());
        Path bindingFile = world.resolve(TerrainWorldStore.BINDING);
        String binding = Files.readString(bindingFile, StandardCharsets.UTF_8);
        Files.writeString(bindingFile, "{not-json", StandardCharsets.UTF_8);
        assertThrows(GeneratorLabException.class, () -> TerrainWorldStore.readBinding(world));
        Files.writeString(bindingFile, binding.replace(pack.hash(), "0".repeat(64)), StandardCharsets.UTF_8);
        assertThrows(GeneratorLabException.class, () -> TerrainWorldStore.readBinding(world));
        Files.writeString(bindingFile, binding, StandardCharsets.UTF_8);
        TerrainWorldStore.Binding valid = TerrainWorldStore.readBinding(world);
        Path snapshotManifest = world.resolve(TerrainWorldStore.SNAPSHOT).resolve(TerrainPack.MANIFEST);
        String snapshot = Files.readString(snapshotManifest, StandardCharsets.UTF_8);
        Files.writeString(snapshotManifest, snapshot.replace(pack.hash(), "0".repeat(64)), StandardCharsets.UTF_8);
        assertThrows(GeneratorLabException.class, () -> TerrainWorldStore.ensureManagedPack(world, valid));
        Files.writeString(snapshotManifest, snapshot, StandardCharsets.UTF_8);
        TerrainWorldStore.ensureManagedPack(world, valid);
    }

    @Test
    void terrainRuntimeSwitchesOverrideManifestWithoutRewritingHash(@TempDir Path dir) throws Exception {
        Path datapack = dir.resolve("datapack");
        Files.createDirectories(datapack);
        Files.writeString(datapack.resolve("pack.mcmeta"), "{}", StandardCharsets.UTF_8);
        TerrainPack pack = TerrainPackBuilder.build(document(), datapack, dir.resolve("version"));
        Path world = dir.resolve("world");
        assertEquals(Map.of(), TerrainWorldSwitches.read(world));
        TerrainWorldSwitches.write(world, Map.of("features", true, "mobs", true));
        Map<String, Boolean> overrides = TerrainWorldSwitches.read(world);
        assertEquals(true, TerrainWorldSwitches.effective(pack, overrides, "features"));
        assertEquals(false, TerrainWorldSwitches.effective(pack, overrides, "structures"));
        assertEquals(true, TerrainWorldSwitches.effective(pack, overrides, "mobs"));
        assertEquals(pack.hash(), TerrainPack.read(pack.directory()).hash());
        assertTrue(Files.isRegularFile(world.resolve(TerrainWorldSwitches.FILE)));
        TerrainWorldSwitches.write(world, Map.of());
        assertEquals(Map.of(), TerrainWorldSwitches.read(world));
        org.junit.jupiter.api.Assertions.assertFalse(Files.exists(world.resolve(TerrainWorldSwitches.FILE)));
    }

    @Test
    void terrainZipRejectsCaseAliasesAndTraversal(@TempDir Path dir) throws Exception {
        Path alias = dir.resolve("alias.zip");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(alias))) {
            out.putNextEntry(new ZipEntry("a.txt"));
            out.write(1);
            out.closeEntry();
            out.putNextEntry(new ZipEntry("A.txt"));
            out.write(2);
            out.closeEntry();
        }
        assertThrows(GeneratorLabException.class, () -> TerrainPackZip.importZip(alias, dir.resolve("alias-version")));
        Path traversal = dir.resolve("traversal.zip");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(traversal))) {
            out.putNextEntry(new ZipEntry("../outside.txt"));
            out.write(1);
            out.closeEntry();
        }
        assertThrows(GeneratorLabException.class, () -> TerrainPackZip.importZip(traversal, dir.resolve("traversal-version")));
        org.junit.jupiter.api.Assertions.assertFalse(Files.exists(dir.resolve("outside.txt")));
    }

    @Test
    void terrainInstallDoesNotMigrateExistingWorldToDifferentPack(@TempDir Path dir) throws Exception {
        Path datapackA = dir.resolve("datapack-a");
        Files.createDirectories(datapackA);
        Files.writeString(datapackA.resolve("pack.mcmeta"), "{}", StandardCharsets.UTF_8);
        Path datapackB = dir.resolve("datapack-b");
        Files.createDirectories(datapackB);
        Files.writeString(datapackB.resolve("pack.mcmeta"), "{}", StandardCharsets.UTF_8);
        Files.writeString(datapackB.resolve("extra.json"), "{}", StandardCharsets.UTF_8);
        Path version = dir.resolve("version");
        TerrainPack a = TerrainPackBuilder.build(document(), datapackA, version);
        TerrainPack b = TerrainPackBuilder.build(document(), datapackB, version);
        assertNotEquals(a.hash(), b.hash());
        Path world = dir.resolve("world");
        TerrainWorldStore.install(world, a.directory());
        assertThrows(GeneratorLabException.class, () -> TerrainWorldStore.install(world, b.directory()));
        TerrainWorldStore.Binding binding = TerrainWorldStore.readBinding(world);
        assertEquals(a.hash(), binding.terrainHash());
        assertEquals(a.hash(), TerrainPack.read(world.resolve(TerrainWorldStore.SNAPSHOT)).hash());
        TerrainWorldStore.ensureManagedPack(world, binding);
        TerrainWorldStore.install(world, a.directory());
        assertEquals(a.hash(), TerrainWorldStore.readBinding(world).terrainHash());
    }

    @Test
    void terrainPackBuilderRejectsJunctionInsideDatapack(@TempDir Path dir) throws Exception {
        org.junit.jupiter.api.Assumptions.assumeTrue(System.getProperty("os.name").startsWith("Windows"));
        Path datapack = dir.resolve("datapack");
        Files.createDirectories(datapack);
        Files.writeString(datapack.resolve("pack.mcmeta"), "{}", StandardCharsets.UTF_8);
        Path external = dir.resolve("external");
        Files.createDirectories(external);
        Files.writeString(external.resolve("secret.txt"), "outside", StandardCharsets.UTF_8);
        Path link = datapack.resolve("linked");
        Process junction = new ProcessBuilder("cmd", "/c", "mklink", "/J",
                link.toString(), external.toString()).redirectErrorStream(true).start();
        assertEquals(0, junction.waitFor());
        try {
            assertThrows(GeneratorLabException.class,
                    () -> TerrainPackBuilder.build(document(), datapack, dir.resolve("version")));
        } finally {
            Files.deleteIfExists(link);
        }
        Files.deleteIfExists(link);
        Path pack = TerrainPackBuilder.build(document(), datapack, dir.resolve("version")).directory();
        Process laterJunction = new ProcessBuilder("cmd", "/c", "mklink", "/J",
                pack.resolve("datapack/linked").toString(), external.toString())
                .redirectErrorStream(true).start();
        assertEquals(0, laterJunction.waitFor());
        try {
            assertThrows(GeneratorLabException.class, () -> TerrainPack.read(pack));
        } finally {
            Files.deleteIfExists(pack.resolve("datapack/linked"));
        }
    }

    @Test
    void terrainInstallRollsBackWhenBindingTargetBlocks(@TempDir Path dir) throws Exception {
        Path datapack = dir.resolve("datapack");
        Files.createDirectories(datapack);
        Files.writeString(datapack.resolve("pack.mcmeta"), "{}", StandardCharsets.UTF_8);
        TerrainPack pack = TerrainPackBuilder.build(document(), datapack, dir.resolve("version"));
        Path world = dir.resolve("world");
        Path binding = world.resolve(TerrainWorldStore.BINDING);
        Files.createDirectories(binding);
        Files.writeString(binding.resolve("blocker"), "x", StandardCharsets.UTF_8);
        assertThrows(java.io.IOException.class, () -> TerrainWorldStore.install(world, pack.directory()));
        org.junit.jupiter.api.Assertions.assertFalse(Files.exists(world.resolve(TerrainWorldStore.SNAPSHOT)));
        org.junit.jupiter.api.Assertions.assertFalse(Files.exists(
                world.resolve("datapacks").resolve("generatorlab-terrain-" + pack.hash())));
        try (var walk = Files.walk(binding)) {
            for (Path path : walk.sorted(java.util.Comparator.reverseOrder()).toList()) Files.delete(path);
        }
        TerrainWorldStore.install(world, pack.directory());
        assertEquals(pack.hash(), TerrainWorldStore.readBinding(world).terrainHash());
    }

    @Test
    void terrainPackZipRoundTripPreservesIdentity(@TempDir Path dir) throws Exception {
        Path datapack = dir.resolve("datapack");
        Files.createDirectories(datapack);
        Files.writeString(datapack.resolve("pack.mcmeta"), "{}", StandardCharsets.UTF_8);
        TerrainPack pack = TerrainPackBuilder.build(document(), datapack, dir.resolve("version"));
        Path zip = dir.resolve("terrain.zip");
        int entries = TerrainPackZip.export(pack, zip);
        assertTrue(entries >= 5);
        assertTrue(Files.size(zip) > 100);
        Path importedVersion = dir.resolve("imported");
        TerrainPack imported = TerrainPackZip.importZip(zip, importedVersion);
        assertEquals(pack.hash(), imported.hash());
        assertEquals(pack.bundleHash(), imported.bundleHash());
        assertEquals(pack.id(), TerrainLibrary.find(importedVersion, "m1_fixture", pack.hash()).id());
        // Idempotent re-import returns the existing verified pack.
        assertEquals(pack.hash(), TerrainPackZip.importZip(zip, importedVersion).hash());
    }

    @Test
    void vanillaDecorationSwitchRequiresMatchingConfirmation(@TempDir Path dir) throws Exception {
        Path datapack = dir.resolve("datapack");
        Files.createDirectories(datapack);
        Files.writeString(datapack.resolve("pack.mcmeta"), "{}", StandardCharsets.UTF_8);
        TerrainPack plain = TerrainPackBuilder.build(document(), datapack, dir.resolve("plain"));
        assertEquals(false, plain.vanillaDecoration());
        assertEquals(false, plain.featuresEnabled());
        assertEquals(false, plain.structuresEnabled());
        assertEquals(TerrainPack.computeHash(plain.id(), plain.bundleHash(), plain.dataPackDigest()), plain.hash());
        assertEquals(false, plain.mobsEnabled());
        assertThrows(GeneratorLabException.class, () -> TerrainPackBuilder.build(
                document(), datapack, dir.resolve("unconfirmed"), Map.of("vanillaDecoration", true), Set.of()));
        TerrainPack enabled = TerrainPackBuilder.build(document(), datapack, dir.resolve("enabled"),
                Map.of("vanillaDecoration", true), Set.of("vanillaDecoration"));
        assertEquals(true, enabled.vanillaDecoration());
        assertTrue(enabled.featuresEnabled());
        assertTrue(enabled.structuresEnabled());
        assertEquals(Set.of("vanillaDecoration"), enabled.confirmedSwitches());
        assertNotEquals(plain.hash(), enabled.hash());
        assertThrows(GeneratorLabException.class, () -> TerrainPackBuilder.build(
                document(), datapack, dir.resolve("extra-confirm"), Map.of(), Set.of("vanillaDecoration")));
        Path manifest = enabled.directory().resolve("terrain.json");
        String original = Files.readString(manifest, StandardCharsets.UTF_8);
        JsonObject forged = JsonParser.parseString(original).getAsJsonObject();
        forged.add("confirmedSwitches", new JsonArray());
        Files.writeString(manifest, new Gson().toJson(forged), StandardCharsets.UTF_8);
        assertThrows(GeneratorLabException.class, () -> TerrainPack.read(enabled.directory()));
        Files.writeString(manifest, original, StandardCharsets.UTF_8);
        JsonObject legacy = JsonParser.parseString(original).getAsJsonObject();
        legacy.getAsJsonObject("switches").remove("features");
        legacy.getAsJsonObject("switches").remove("structures");
        Files.writeString(manifest, GSON.toJson(legacy));
        TerrainPack reopened = TerrainPack.read(enabled.directory());
        assertTrue(reopened.featuresEnabled() && reopened.structuresEnabled());
        assertEquals(enabled.hash(), reopened.hash());
        assertThrows(GeneratorLabException.class, () -> TerrainPackBuilder.build(
                document(), datapack, dir.resolve("mobs-unconfirmed"), Map.of("mobs", true), Set.of()));
        TerrainPack mobs = TerrainPackBuilder.build(document(), datapack, dir.resolve("mobs"),
                Map.of("mobs", true), Set.of("mobs"));
        assertEquals(true, mobs.mobsEnabled());
        assertNotEquals(plain.hash(), mobs.hash());
    }

    @Test
    void independentSwitchesRoundTripAndRequireExactNames(@TempDir Path dir) throws Exception {
        Path datapack = Files.createDirectory(dir.resolve("datapack"));
        Files.writeString(datapack.resolve("pack.mcmeta"), "{}");
        Path version = dir.resolve("version");
        TerrainPack features = TerrainPackBuilder.build(document(), datapack, version,
                Map.of("features", true), Set.of("features"));
        TerrainPack structures = TerrainPackBuilder.build(document(), datapack, version,
                Map.of("structures", true), Set.of("structures"));
        assertTrue(features.featuresEnabled() && !features.structuresEnabled());
        assertTrue(structures.structuresEnabled() && !structures.featuresEnabled());
        assertNotEquals(features.hash(), structures.hash());
        for (TerrainPack pack : new TerrainPack[]{features, structures}) {
            assertTrue(!pack.vanillaDecoration() && !pack.mobsEnabled());
            assertNotEquals(TerrainPack.computeHash(pack.id(), pack.bundleHash(), pack.dataPackDigest()), pack.hash());
            Path world = dir.resolve(pack.hash());
            TerrainWorldStore.install(world, pack.directory());
            assertEquals(pack.confirmedSwitches(), TerrainWorldStore.readBinding(world).enabledSwitches());
            assertThrows(GeneratorLabException.class, () -> TerrainPackBuilder.build(
                    document(), datapack, version, pack.switches(), Set.of("vanillaDecoration")));
        }
        assertThrows(GeneratorLabException.class, () -> TerrainPackBuilder.build(
                document(), datapack, version, Map.of("carvers", true), Set.of("carvers")));
        Path manifest = features.directory().resolve(TerrainPack.MANIFEST);
        JsonObject forged = JsonParser.parseString(Files.readString(manifest)).getAsJsonObject();
        forged.add("confirmedSwitches", GSON.toJsonTree(Set.of("structures")));
        Files.writeString(manifest, GSON.toJson(forged));
        assertThrows(GeneratorLabException.class, () -> TerrainPack.read(features.directory()));
        forged.add("switches", GSON.toJsonTree(Map.of("structures", true)));
        Files.writeString(manifest, GSON.toJson(forged));
        assertThrows(GeneratorLabException.class, () -> TerrainPack.read(features.directory()));
    }

    @Test
    void cliAcceptsCommaSeparatedSwitchesAndChecksConfirmations(@TempDir Path dir) throws Exception {
        Path doc = dir.resolve("terrain-document.json");
        Files.writeString(doc, documentJson("m1_fixture", "M1 fixture"));
        Path datapack = Files.createDirectory(dir.resolve("datapack"));
        Files.writeString(datapack.resolve("pack.mcmeta"), "{}");
        String[] args = {"terrain-pack-build", doc.toString(), "--datapack", datapack.toString(),
                "--version", dir.toString(), "--switch", "features,structures,mobs",
                "--confirm", "mobs, structures,features"};
        ByteArrayOutputStream log = new ByteArrayOutputStream();
        PrintStream stream = new PrintStream(log, true, StandardCharsets.UTF_8);
        assertEquals(0, Main.run(args, stream, stream), log.toString(StandardCharsets.UTF_8));
        TerrainPack pack = TerrainLibrary.list(dir).getFirst();
        assertEquals(Set.of("features", "structures", "mobs"), pack.confirmedSwitches());
        assertTrue(pack.featuresEnabled() && pack.structuresEnabled() && pack.mobsEnabled());
        assertEquals(false, pack.vanillaDecoration());
        for (String invalid : new String[]{"features,mobs", "features,structures,mobs,mobs", "features,structures,mobs,"}) {
            args[args.length - 1] = invalid;
            assertNotEquals(0, Main.run(args, stream, stream));
        }
    }
}
