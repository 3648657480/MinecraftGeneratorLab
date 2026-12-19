package com.generatorlab.core.graph;

import com.google.gson.JsonObject;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A {@code generatorlab.graph/1} project: a small typed expression DAG. */
public record GraphDocument(String id, String name, String description, List<GraphNode> nodes) {
    public GraphDocument {
        nodes = List.copyOf(nodes);
    }

    public record GraphNode(String id, String type, Map<String, String> inputs, JsonObject params,
            Double x, Double y) {
        public GraphNode {
            inputs = Collections.unmodifiableMap(new LinkedHashMap<>(inputs));
            params = params.deepCopy();
        }
    }
}
