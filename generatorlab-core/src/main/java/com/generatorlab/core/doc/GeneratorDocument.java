package com.generatorlab.core.doc;

import com.google.gson.JsonObject;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** A validated GeneratorLab document. Immutable. */
public record GeneratorDocument(String id, String name, String description, int apiVersion,
        String capability, String kind, String entryClass, Map<String, String> sourceFiles,
        JsonObject root) {
    public GeneratorDocument {
        sourceFiles = Collections.unmodifiableMap(new LinkedHashMap<>(sourceFiles));
        root = root.deepCopy();
    }

    public String documentHash() {
        return DocumentCodec.hash(this);
    }
}
