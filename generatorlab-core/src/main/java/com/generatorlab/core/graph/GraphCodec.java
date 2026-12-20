package com.generatorlab.core.graph;

import com.generatorlab.core.GeneratorLabException;
import com.generatorlab.core.Precision;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.StringReader;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Strict parser/validator for {@code generatorlab.graph/1} documents. */
public final class GraphCodec {
    public static final String SCHEMA = "generatorlab.graph/1";
    private static final Pattern ID = Pattern.compile("[a-z][a-z0-9_]{1,31}");
    private static final Pattern NODE_ID = Pattern.compile("[A-Za-z_][A-Za-z0-9_]{0,31}");
    private static final Set<String> ROOT_FIELDS = Set.of("schema", "id", "name", "description", "precision", "nodes");
    private static final Set<String> NODE_FIELDS = Set.of("id", "type", "inputs", "params", "x", "y");

    private record Shape(Set<String> inputs, Set<String> params) {
    }

    private static final Map<String, Shape> TYPES = new HashMap<>();

    static {
        TYPES.put("x", new Shape(Set.of(), Set.of()));
        TYPES.put("y", new Shape(Set.of(), Set.of()));
        TYPES.put("z", new Shape(Set.of(), Set.of()));
        TYPES.put("const", new Shape(Set.of(), Set.of("value")));
        for (String type : List.of("add", "sub", "mul", "div", "min", "max")) {
            TYPES.put(type, new Shape(Set.of("a", "b"), Set.of()));
        }
        TYPES.put("abs", new Shape(Set.of("a"), Set.of()));
        TYPES.put("neg", new Shape(Set.of("a"), Set.of()));
        TYPES.put("clamp", new Shape(Set.of("a", "min", "max"), Set.of()));
        TYPES.put("lerp", new Shape(Set.of("a", "b", "t"), Set.of()));
        TYPES.put("noise.fbm", new Shape(Set.of("x", "y", "z"),
                Set.of("seedSalt", "octaves", "persistence", "lacunarity")));
        TYPES.put("noise.ridged", new Shape(Set.of("x", "y", "z"),
                Set.of("seedSalt", "octaves", "persistence", "lacunarity")));
        TYPES.put("output", new Shape(Set.of("value"), Set.of()));
    }

    public static Set<String> nodeTypes() {
        return TYPES.keySet();
    }

    private GraphCodec() {
    }

    public static GraphDocument parse(String text) {
        JsonElement element;
        try {
            JsonReader reader = new JsonReader(new StringReader(text));
            reader.setStrictness(Strictness.STRICT);
            element = com.google.gson.JsonParser.parseReader(reader);
            if (reader.peek() != JsonToken.END_DOCUMENT) {
                throw new GeneratorLabException("graph: trailing data after JSON value");
            }
        } catch (JsonParseException | java.io.IOException e) {
            throw new GeneratorLabException("graph: invalid JSON: " + e.getMessage(), e);
        }
        if (!(element instanceof JsonObject root)) {
            throw new GeneratorLabException("graph: must be a JSON object");
        }
        allowOnly(root, "graph", ROOT_FIELDS);
        if (!SCHEMA.equals(string(root, "schema"))) {
            throw new GeneratorLabException("graph.schema: expected '" + SCHEMA + "'");
        }
        String id = string(root, "id");
        if (!ID.matcher(id).matches()) {
            throw new GeneratorLabException("graph.id: must match [a-z][a-z0-9_]{1,31}, got '" + id + "'");
        }
        String name = string(root, "name");
        if (name.isBlank() || name.length() > 120) {
            throw new GeneratorLabException("graph.name: must be 1..120 characters");
        }
        String description = root.has("description") ? string(root, "description") : "";
        if (description.length() > 2000) {
            throw new GeneratorLabException("graph.description: longer than 2000 characters");
        }
        Precision precision = root.has("precision")
                ? Precision.parse(string(root, "precision"), "graph.precision") : Precision.PORTABLE;
        JsonElement nodesElement = root.get("nodes");
        if (!(nodesElement instanceof com.google.gson.JsonArray array) || array.isEmpty()
                || array.size() > 256) {
            throw new GeneratorLabException("graph.nodes: must be an array of 1..256 nodes");
        }
        List<GraphDocument.GraphNode> nodes = new ArrayList<>();
        Map<String, GraphDocument.GraphNode> byId = new LinkedHashMap<>();
        for (int index = 0; index < array.size(); index++) {
            String where = "graph.nodes[" + index + "]";
            if (!(array.get(index) instanceof JsonObject object)) {
                throw new GeneratorLabException(where + ": must be an object");
            }
            allowOnly(object, where, NODE_FIELDS);
            String nodeId = string(object, "id");
            if (!NODE_ID.matcher(nodeId).matches()) {
                throw new GeneratorLabException(where + ".id: invalid node id '" + nodeId + "'");
            }
            if (byId.containsKey(nodeId)) {
                throw new GeneratorLabException(where + ".id: duplicate node id '" + nodeId + "'");
            }
            String type = string(object, "type");
            Shape shape = TYPES.get(type);
            if (shape == null) {
                throw new GeneratorLabException(where + ".type: unknown node type '" + type + "'");
            }
            Map<String, String> inputs = new LinkedHashMap<>();
            JsonElement inputsElement = object.get("inputs");
            if (inputsElement != null) {
                if (!(inputsElement instanceof JsonObject inputObject)) {
                    throw new GeneratorLabException(where + ".inputs: must be an object");
                }
                for (Map.Entry<String, JsonElement> entry : inputObject.entrySet()) {
                    if (!shape.inputs().contains(entry.getKey())) {
                        throw new GeneratorLabException(where + ".inputs: unknown input '" + entry.getKey()
                                + "' for type " + type);
                    }
                    if (!entry.getValue().isJsonPrimitive() || !entry.getValue().getAsJsonPrimitive().isString()) {
                        throw new GeneratorLabException(where + ".inputs." + entry.getKey()
                                + ": must be a node id string");
                    }
                    inputs.put(entry.getKey(), entry.getValue().getAsString());
                }
            }
            for (String required : shape.inputs()) {
                if (!inputs.containsKey(required)) {
                    throw new GeneratorLabException(where + ".inputs: type " + type + " needs input '"
                            + required + "'");
                }
            }
            JsonObject params = object.has("params")
                    ? object(required(object, "params", where), where + ".params") : new JsonObject();
            for (String key : params.keySet()) {
                if (!shape.params().contains(key)) {
                    throw new GeneratorLabException(where + ".params: unknown parameter '" + key + "' for type "
                            + type);
                }
            }
            validateParams(type, params, where);
            Double x = optionalNumber(object, "x", where);
            Double y = optionalNumber(object, "y", where);
            GraphDocument.GraphNode node = new GraphDocument.GraphNode(nodeId, type, inputs,
                    params.deepCopy(), x, y);
            nodes.add(node);
            byId.put(nodeId, node);
        }
        int outputs = 0;
        for (GraphDocument.GraphNode node : nodes) {
            if (node.type().equals("output")) {
                outputs++;
            }
            for (Map.Entry<String, String> input : node.inputs().entrySet()) {
                if (input.getValue().equals(node.id())) {
                    throw new GeneratorLabException("graph node '" + node.id() + "' input '" + input.getKey()
                            + "' references itself");
                }
                if (!byId.containsKey(input.getValue())) {
                    throw new GeneratorLabException("graph node '" + node.id() + "' input '" + input.getKey()
                            + "' references unknown node '" + input.getValue() + "'");
                }
            }
        }
        if (outputs != 1) {
            throw new GeneratorLabException("graph must contain exactly one 'output' node, got " + outputs);
        }
        List<String> order = topologicalOrder(nodes, byId);
        if (order == null) {
            throw new GeneratorLabException("graph contains a cycle");
        }
        return new GraphDocument(id, name, description, precision, nodes);
    }

    private static void validateParams(String type, JsonObject params, String where) {
        switch (type) {
            case "const" -> {
                if (!params.has("value")) {
                    throw new GeneratorLabException(where + ".params.value: const needs a finite number");
                }
                finite(params.get("value"), where + ".params.value");
            }
            case "noise.fbm", "noise.ridged" -> {
                if (params.has("seedSalt")) {
                    int salt = integer(params.get("seedSalt"), where + ".params.seedSalt");
                }
                if (params.has("octaves")) {
                    int octaves = integer(params.get("octaves"), where + ".params.octaves");
                    if (octaves < 1 || octaves > 16) {
                        throw new GeneratorLabException(where + ".params.octaves: must be 1..16");
                    }
                }
                if (params.has("persistence")) {
                    double value = finite(params.get("persistence"), where + ".params.persistence");
                    if (value < 0.01 || value > 1.0) {
                        throw new GeneratorLabException(where + ".params.persistence: must be 0.01..1.0");
                    }
                }
                if (params.has("lacunarity")) {
                    double value = finite(params.get("lacunarity"), where + ".params.lacunarity");
                    if (value < 1.0 || value > 4.0) {
                        throw new GeneratorLabException(where + ".params.lacunarity: must be 1.0..4.0");
                    }
                }
            }
            default -> {
                // no params for this node type
            }
        }
    }

    /** Kahn topological sort preserving declaration order for stable code generation. */
    static List<String> topologicalOrder(List<GraphDocument.GraphNode> nodes,
            Map<String, GraphDocument.GraphNode> byId) {
        Map<String, Integer> indegree = new LinkedHashMap<>();
        Map<String, List<String>> dependents = new HashMap<>();
        for (GraphDocument.GraphNode node : nodes) {
            indegree.put(node.id(), node.inputs().size());
            for (String source : node.inputs().values()) {
                if (!byId.containsKey(source)) {
                    return null;
                }
                dependents.computeIfAbsent(source, ignored -> new ArrayList<>()).add(node.id());
            }
        }
        ArrayDeque<String> queue = new ArrayDeque<>();
        for (GraphDocument.GraphNode node : nodes) {
            if (indegree.get(node.id()) == 0) {
                queue.add(node.id());
            }
        }
        List<String> order = new ArrayList<>();
        while (!queue.isEmpty()) {
            String id = queue.poll();
            order.add(id);
            for (String dependent : dependents.getOrDefault(id, List.of())) {
                int remaining = indegree.merge(dependent, -1, Integer::sum);
                if (remaining == 0) {
                    queue.add(dependent);
                }
            }
        }
        return order.size() == nodes.size() ? order : null;
    }

    private static void allowOnly(JsonObject object, String where, Set<String> allowed) {
        for (String key : object.keySet()) {
            if (!allowed.contains(key)) {
                throw new GeneratorLabException(where + ": unknown field '" + key + "'");
            }
        }
    }

    private static JsonElement required(JsonObject object, String key, String where) {
        JsonElement value = object.get(key);
        if (value == null || value.isJsonNull()) {
            throw new GeneratorLabException(where + "." + key + ": missing");
        }
        return value;
    }

    private static String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        if (!(value instanceof JsonPrimitive primitive) || !primitive.isString()) {
            throw new GeneratorLabException("graph." + key + ": must be a string");
        }
        return primitive.getAsString();
    }

    private static JsonObject object(JsonElement element, String where) {
        if (!(element instanceof JsonObject object)) {
            throw new GeneratorLabException(where + ": must be an object");
        }
        return object;
    }

    private static double finite(JsonElement element, String where) {
        if (!(element instanceof JsonPrimitive primitive) || !primitive.isNumber()) {
            throw new GeneratorLabException(where + ": must be a number");
        }
        double value = primitive.getAsDouble();
        if (!Double.isFinite(value)) {
            throw new GeneratorLabException(where + ": must be finite");
        }
        return value;
    }

    private static int integer(JsonElement element, String where) {
        double value = finite(element, where);
        if (Math.rint(value) != value || value < Integer.MIN_VALUE || value > Integer.MAX_VALUE) {
            throw new GeneratorLabException(where + ": must be a 32-bit integer");
        }
        return (int) value;
    }

    private static Double optionalNumber(JsonObject object, String key, String where) {
        if (!object.has(key)) {
            return null;
        }
        return finite(object.get(key), where + "." + key);
    }
}
