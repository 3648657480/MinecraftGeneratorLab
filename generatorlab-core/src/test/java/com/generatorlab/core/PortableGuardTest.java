package com.generatorlab.core;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.generatorlab.core.doc.DocumentCodec;
import com.generatorlab.core.doc.GeneratorDocument;
import com.generatorlab.core.guard.PortableGuard;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

class PortableGuardTest {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    private static GeneratorDocument document(String className, String source) {
        String path = className.replace('.', '/') + ".java";
        JsonObject files = new JsonObject();
        files.addProperty(path, source);
        return DocumentCodec.parse(GSON.toJson(DocumentCodecTest.baseJson("guard_test", "Guard Test",
                className, files)));
    }

    @Test
    void obviousNonPortableApisAreFlagged() {
        GeneratorDocument evil = document("generatorlab.user.EvilTerrain", """
                package generatorlab.user;
                import com.generatorlab.api.DensityGenerator;
                import com.generatorlab.api.SamplePoint;
                public final class EvilTerrain implements DensityGenerator {
                    public float density(SamplePoint p) {
                        if (p.xd() == 0.0) System.exit(1);
                        return 0.0f;
                    }
                }
                """);
        GeneratorLabException error = assertThrows(GeneratorLabException.class,
                () -> PortableGuard.requirePortable(evil));
        assertTrue(error.getMessage().contains("System"));
        assertTrue(error.getMessage().contains("not a sandbox"));

        GeneratorDocument io = document("generatorlab.user.IoTerrain", """
                package generatorlab.user;
                import com.generatorlab.api.DensityGenerator;
                import com.generatorlab.api.SamplePoint;
                import java.nio.file.Files;
                public final class IoTerrain implements DensityGenerator {
                    public float density(SamplePoint p) { return Files.exists(null) ? 1.0f : 0.0f; }
                }
                """);
        assertThrows(GeneratorLabException.class, () -> PortableGuard.requirePortable(io));
    }

    @Test
    void templateOutputIsPortable() {
        var instance = com.generatorlab.core.template.Templates.get("heightfield.fbm")
                .instantiate("guard_ok", "Guard OK", "", new JsonObject());
        GeneratorDocument doc = com.generatorlab.core.template.Templates.materialize(instance);
        assertDoesNotThrow(() -> PortableGuard.requirePortable(doc));
    }
}
