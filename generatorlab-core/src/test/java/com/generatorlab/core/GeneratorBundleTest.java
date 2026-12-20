package com.generatorlab.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.generatorlab.core.bundle.GeneratorBundle;
import com.generatorlab.core.bundle.LoadedGenerator;
import com.generatorlab.core.compile.CompiledGenerator;
import com.generatorlab.core.compile.JavaGeneratorCompiler;
import com.generatorlab.core.doc.DocumentCodec;
import com.generatorlab.core.doc.GeneratorDocument;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GeneratorBundleTest {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final String CLASS_NAME = "generatorlab.user.BundleTerrain";
    private static final String SOURCE = """
            package generatorlab.user;
            import com.generatorlab.api.DensityGenerator;
            import com.generatorlab.api.SamplePoint;
            public final class BundleTerrain implements DensityGenerator {
                @Override
                public float density(SamplePoint p) {
                    return (float) (32.0 - p.yd());
                }
            }
            """;

    private static CompiledGenerator compile() {
        JsonObject files = new JsonObject();
        files.addProperty(CLASS_NAME.replace('.', '/') + ".java", SOURCE);
        GeneratorDocument doc = DocumentCodec.parse(GSON.toJson(
                DocumentCodecTest.baseJson("bundle_terrain", "Bundle Terrain", CLASS_NAME, files)));
        return JavaGeneratorCompiler.compile(doc);
    }

    @Test
    void bundleRoundTripVerifiesHashesAndSamples(@TempDir Path dir) throws Exception {
        CompiledGenerator compiled = compile();
        Path bundle = dir.resolve("bundle");
        GeneratorBundle.write(bundle, compiled);
        assertTrue(Files.isRegularFile(bundle.resolve("generator.json")));
        assertTrue(Files.isRegularFile(bundle.resolve("manifest.json")));
        assertTrue(Files.isRegularFile(bundle.resolve("classes/generatorlab/user/BundleTerrain.class")));
        String manifest = Files.readString(bundle.resolve("manifest.json"));
        assertTrue(manifest.contains("\"schema\": \"generatorlab.bundle/1\""));
        assertTrue(manifest.contains("\"classHashes\""));
        assertTrue(manifest.contains("\"bundleHash\""));

        LoadedGenerator loaded = GeneratorBundle.read(bundle);
        assertEquals(compiled.documentHash(), loaded.documentHash());
        assertEquals(64, loaded.bundleHash().length());
        assertEquals("Bundle Terrain", GeneratorBundle.inspect(bundle, "bundle_terrain", loaded.bundleHash()).name());
        assertThrows(GeneratorLabException.class, () -> GeneratorBundle.inspect(bundle, "wrong_id", loaded.bundleHash()));
        assertEquals(compiled.sample(1, 16, 3, 1729L), loaded.compiled().sample(1, 16, 3, 1729L));
        assertEquals(compiled.sample(1, 80, 3, 1729L), loaded.compiled().sample(1, 80, 3, 1729L));
    }

    @Test
    void tamperedClassIsRejected(@TempDir Path dir) throws Exception {
        Path bundle = dir.resolve("bundle");
        GeneratorBundle.write(bundle, compile());
        Path classFile = bundle.resolve("classes/generatorlab/user/BundleTerrain.class");
        byte[] bytes = Files.readAllBytes(classFile);
        bytes[bytes.length - 1] ^= 0x01;
        Files.write(classFile, bytes);
        GeneratorLabException error = assertThrows(GeneratorLabException.class, () -> GeneratorBundle.read(bundle));
        assertTrue(error.getMessage().contains("class hash mismatch"));
    }

    @Test
    void documentTamperAndExtraClassesAreRejected(@TempDir Path dir) throws Exception {
        Path bundle = dir.resolve("bundle");
        GeneratorBundle.write(bundle, compile());
        Path document = bundle.resolve("generator.json");
        String changed = Files.readString(document).replace("Bundle Terrain", "Changed Terrain");
        Files.writeString(document, changed, StandardCharsets.UTF_8);
        GeneratorLabException error = assertThrows(GeneratorLabException.class, () -> GeneratorBundle.read(bundle));
        assertTrue(error.getMessage().contains("documentHash does not match"));

        Path other = dir.resolve("bundle2");
        GeneratorBundle.write(other, compile());
        Path extra = other.resolve("classes/generatorlab/user/Extra.class");
        Files.write(extra, new byte[] {1, 2, 3});
        GeneratorLabException extraError = assertThrows(GeneratorLabException.class,
                () -> GeneratorBundle.read(other));
        assertTrue(extraError.getMessage().contains("do not match manifest"));
    }
}
