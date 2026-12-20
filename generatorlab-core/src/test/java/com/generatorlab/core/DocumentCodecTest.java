package com.generatorlab.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.generatorlab.api.GeneratorLabApi;
import com.generatorlab.core.doc.DocumentCodec;
import com.generatorlab.core.doc.GeneratorDocument;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DocumentCodecTest {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final String ENTRY = "generatorlab.user.ValidTerrain";
    private static final String PATH = "generatorlab/user/ValidTerrain.java";
    private static final String SOURCE = """
            package generatorlab.user;

            import com.generatorlab.api.DensityGenerator;
            import com.generatorlab.api.SamplePoint;

            public final class ValidTerrain implements DensityGenerator {
                @Override
                public float density(SamplePoint p) {
                    return (float) (64.0 - p.yd());
                }
            }
            """;

    static JsonObject baseJson() {
        JsonObject files = new JsonObject();
        files.addProperty(PATH, SOURCE);
        return baseJson("valid_terrain", "Valid Terrain", "generatorlab.user.ValidTerrain", files);
    }

    static JsonObject baseJson(String id, String name, String entryClass, JsonObject files) {
        JsonObject source = new JsonObject();
        source.addProperty("entryClass", entryClass);
        source.add("files", files);
        JsonObject root = new JsonObject();
        root.addProperty("schema", DocumentCodec.SCHEMA);
        root.addProperty("id", id);
        root.addProperty("name", name);
        root.addProperty("description", "codec test fixture");
        root.addProperty("apiVersion", GeneratorLabApi.VERSION);
        root.addProperty("capability", DocumentCodec.CAPABILITY_PORTABLE);
        root.addProperty("kind", DocumentCodec.KIND_JAVA);
        root.add("source", source);
        return root;
    }

    @Test
    void validDocumentParsesAndHashIsCanonical() {
        JsonObject first = baseJson();
        String shuffled = "{\"kind\":\"java\",\"apiVersion\":1,\"capability\":\"portable\","
                + "\"id\":\"valid_terrain\",\"name\":\"Valid Terrain\",\"schema\":\"generatorlab.document/1\","
                + "\"description\":\"codec test fixture\",\"source\":"
                + "{\"files\":{\"" + PATH + "\":" + GSON.toJson(SOURCE) + "},"
                + "\"entryClass\":\"generatorlab.user.ValidTerrain\"}}";
        GeneratorDocument a = DocumentCodec.parse(GSON.toJson(first));
        GeneratorDocument b = DocumentCodec.parse(shuffled);
        assertEquals(a.id(), "valid_terrain");
        assertEquals(a.name(), "Valid Terrain");
        assertEquals(a.apiVersion(), GeneratorLabApi.VERSION);
        assertEquals(a.capability(), "portable");
        assertEquals(a.kind(), "java");
        assertEquals(a.entryClass(), ENTRY);
        assertEquals(a.documentHash(), b.documentHash());
        assertEquals(64, a.documentHash().length());
        assertTrue(a.documentHash().matches("[0-9a-f]{64}"));

        JsonObject changed = baseJson();
        changed.addProperty("name", "Other Terrain");
        assertNotEquals(a.documentHash(), DocumentCodec.parse(GSON.toJson(changed)).documentHash());
    }

    @Test
    void unknownFieldsAreRejected() {
        JsonObject root = baseJson();
        root.addProperty("mystery", 1);
        assertRejected(root, "unknown field");

        JsonObject source = baseJson();
        source.getAsJsonObject("source").addProperty("mystery", 1);
        assertRejected(source, "unknown field");
    }

    @Test
    void schemaVersionCapabilityAndKindAreChecked() {
        JsonObject root = baseJson();
        root.addProperty("schema", "generatorlab.document/2");
        assertRejected(root, "expected");

        root = baseJson();
        root.addProperty("apiVersion", 2);
        assertRejected(root, "unsupported version");

        root = baseJson();
        root.addProperty("capability", "far-domain-only");
        assertRejected(root, "expected 'portable' or 'h1-exact'");

        root = baseJson();
        root.addProperty("kind", "graph");
        assertRejected(root, "only 'java'");

        root = baseJson();
        root.addProperty("apiVersion", "1");
        assertRejected(root, "must be an integer");
    }

    @Test
    void idsNamesAndEntryClassAreValidated() {
        for (String bad : new String[] {"A", "a", "1abc", "a-b", "a.b", "a b", "toolong_identifier_that_exceeds_limit"}) {
            JsonObject root = baseJson();
            root.addProperty("id", bad);
            assertRejected(root, "document.id");
        }
        JsonObject blankName = baseJson();
        blankName.addProperty("name", "   ");
        assertRejected(blankName, "must not be blank");

        JsonObject badEntry = baseJson();
        badEntry.getAsJsonObject("source").addProperty("entryClass", "no such class");
        assertRejected(badEntry, "entryClass");
    }

    @Test
    void sourcePathsAreRelativeJavaFilesInsideLimits() {
        for (String bad : new String[] {"../Evil.java", "/abs/Evil.java", "a\\Evil.java", "a/../Evil.java",
                "com/../../Evil.java", "Evil.txt", "C:/Evil.java", "a//Evil.java"}) {
            JsonObject root = baseJson();
            JsonObject files = new JsonObject();
            files.addProperty(bad, SOURCE);
            root.getAsJsonObject("source").add("files", files);
            assertThrows(GeneratorLabException.class, () -> DocumentCodec.parse(GSON.toJson(root)), bad);
        }

        JsonObject root = baseJson();
        JsonObject files = new JsonObject();
        files.addProperty(PATH, SOURCE);
        files.addProperty("generatorlab/user/Extra.java", "class Extra {}");
        root.getAsJsonObject("source").add("files", files);
        DocumentCodec.parse(GSON.toJson(root));

        JsonObject missingEntry = baseJson();
        JsonObject wrongFiles = new JsonObject();
        wrongFiles.addProperty("generatorlab/user/Other.java", SOURCE);
        missingEntry.getAsJsonObject("source").add("files", wrongFiles);
        assertRejected(missingEntry, "needs source file");

        JsonObject huge = baseJson();
        JsonObject hugeFiles = new JsonObject();
        hugeFiles.addProperty(PATH, SOURCE + " ".repeat(DocumentCodec.MAX_FILE_BYTES));
        huge.getAsJsonObject("source").add("files", hugeFiles);
        assertRejected(huge, "limit");
    }

    private static void assertRejected(JsonObject root, String expectedMessagePart) {
        GeneratorLabException error = assertThrows(GeneratorLabException.class,
                () -> DocumentCodec.parse(GSON.toJson(root)));
        assertTrue(error.getMessage().contains(expectedMessagePart),
                "expected message to contain '" + expectedMessagePart + "', got: " + error.getMessage());
    }
}
