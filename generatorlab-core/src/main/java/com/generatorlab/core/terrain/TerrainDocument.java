package com.generatorlab.core.terrain;

import com.generatorlab.core.doc.DocumentCodec;
import com.google.gson.JsonObject;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** A validated block-level terrain source document. Immutable. */
public record TerrainDocument(String id, String name, String description, int terrainApi,
        String kind, String entryClass, Map<String, String> sourceFiles, JsonObject root) {
    public TerrainDocument {
        sourceFiles = Collections.unmodifiableMap(new LinkedHashMap<>(sourceFiles));
        root = root.deepCopy();
    }

    public String documentHash() {
        return DocumentCodec.sha256Hex(DocumentCodec.canonicalJson(root).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
}
