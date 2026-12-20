package com.generatorlab.core.graph;

import com.generatorlab.api.GeneratorLabApi;
import com.generatorlab.core.GeneratorLabException;
import com.generatorlab.core.Precision;
import com.generatorlab.core.doc.DocumentCodec;
import com.generatorlab.core.doc.GeneratorDocument;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Compiles a validated {@link GraphDocument} into a Java generator document. */
public final class GraphMaterializer {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    private GraphMaterializer() {
    }

    public static GeneratorDocument materialize(GraphDocument graph) {
        if (graph.precision() == Precision.EXACT) {
            return materializeExact(graph);
        }
        Map<String, GraphDocument.GraphNode> byId = new LinkedHashMap<>();
        for (GraphDocument.GraphNode node : graph.nodes()) {
            byId.put(node.id(), node);
        }
        List<String> order = GraphCodec.topologicalOrder(graph.nodes(), byId);
        if (order == null) {
            throw new GeneratorLabException("graph contains a cycle");
        }
        Map<String, Integer> variable = new HashMap<>();
        for (int i = 0; i < order.size(); i++) {
            variable.put(order.get(i), i);
        }
        String className = "Generator_" + graph.id();
        StringBuilder body = new StringBuilder();
        StringBuilder fields = new StringBuilder();
        StringBuilder source = new StringBuilder();
        source.append("package generatorlab.generated;\n\n");
        source.append("import com.generatorlab.api.DensityGenerator;\n");
        source.append("import com.generatorlab.api.GenMath;\n");
        source.append("import com.generatorlab.api.SamplePoint;\n");
        source.append("import com.generatorlab.api.noise.PerlinNoise;\n");
        source.append("import java.util.concurrent.ConcurrentHashMap;\n\n");
        source.append("public final class ").append(className).append(" implements DensityGenerator {\n");
        for (int i = 0; i < order.size(); i++) {
            GraphDocument.GraphNode node = byId.get(order.get(i));
            if (node.type().startsWith("noise.")) {
                fields.append("    private final ConcurrentHashMap<Long, PerlinNoise> cache").append(i)
                        .append(" = new ConcurrentHashMap<>();\n");
            }
            emitNode(node, i, variable, byId, body);
        }
        source.append(fields);
        source.append("\n    @Override\n    public float density(SamplePoint p) {\n");
        source.append(body);
        String outputId = null;
        for (GraphDocument.GraphNode node : graph.nodes()) {
            if (node.type().equals("output")) {
                outputId = node.id();
            }
        }
        if (outputId == null) {
            throw new GeneratorLabException("graph has no output node");
        }
        source.append("        return (float) v").append(variable.get(outputId)).append(";\n");
        source.append("    }\n}\n");

        JsonObject files = new JsonObject();
        files.addProperty("generatorlab/generated/" + className + ".java", source.toString());
        JsonObject doc = new JsonObject();
        doc.addProperty("schema", DocumentCodec.SCHEMA);
        doc.addProperty("id", graph.id());
        doc.addProperty("name", graph.name());
        doc.addProperty("description", graph.description() == null || graph.description().isEmpty()
                ? "GeneratorLab graph" : "GeneratorLab graph: " + graph.description());
        doc.addProperty("apiVersion", GeneratorLabApi.VERSION);
        doc.addProperty("capability", DocumentCodec.CAPABILITY_PORTABLE);
        doc.addProperty("kind", DocumentCodec.KIND_JAVA);
        JsonObject sourceObject = new JsonObject();
        sourceObject.addProperty("entryClass", "generatorlab.generated." + className);
        sourceObject.add("files", files);
        doc.add("source", sourceObject);
        return DocumentCodec.parse(GSON.toJson(doc));
    }

    private static void emitNode(GraphDocument.GraphNode node, int index, Map<String, Integer> variable,
            Map<String, GraphDocument.GraphNode> byId, StringBuilder body) {
        String type = node.type();
        String var = "v" + index;
        switch (type) {
            case "x" -> body.append("        double ").append(var).append(" = p.xd();\n");
            case "y" -> body.append("        double ").append(var).append(" = p.yd();\n");
            case "z" -> body.append("        double ").append(var).append(" = p.zd();\n");
            case "const" -> {
                if (!node.params().has("value")) {
                    throw new GeneratorLabException("graph node '" + node.id() + "' needs parameter 'value'");
                }
                body.append("        double ").append(var).append(" = ")
                        .append(num(node.params().get("value").getAsDouble())).append(";\n");
            }
            case "add", "sub", "mul", "div", "min", "max" -> {
                String a = "v" + variable.get(node.inputs().get("a"));
                String b = "v" + variable.get(node.inputs().get("b"));
                String expr = switch (type) {
                    case "add" -> a + " + " + b;
                    case "sub" -> a + " - " + b;
                    case "mul" -> a + " * " + b;
                    case "div" -> a + " / " + b;
                    case "min" -> "Math.min(" + a + ", " + b + ")";
                    default -> "Math.max(" + a + ", " + b + ")";
                };
                body.append("        double ").append(var).append(" = ").append(expr).append(";\n");
            }
            case "abs", "neg" -> {
                String a = "v" + variable.get(node.inputs().get("a"));
                body.append("        double ").append(var).append(" = ")
                        .append(type.equals("abs") ? "Math.abs(" + a + ")" : "-" + a).append(";\n");
            }
            case "clamp" -> {
                String a = "v" + variable.get(node.inputs().get("a"));
                String min = "v" + variable.get(node.inputs().get("min"));
                String max = "v" + variable.get(node.inputs().get("max"));
                body.append("        double ").append(var).append(" = GenMath.clamp(").append(a).append(", ")
                        .append(min).append(", ").append(max).append(");\n");
            }
            case "lerp" -> {
                String a = "v" + variable.get(node.inputs().get("a"));
                String b = "v" + variable.get(node.inputs().get("b"));
                String t = "v" + variable.get(node.inputs().get("t"));
                body.append("        double ").append(var).append(" = GenMath.lerp(").append(t).append(", ")
                        .append(a).append(", ").append(b).append(");\n");
            }
            case "noise.fbm", "noise.ridged" -> {
                String x = "v" + variable.get(node.inputs().get("x"));
                String y = "v" + variable.get(node.inputs().get("y"));
                String z = "v" + variable.get(node.inputs().get("z"));
                int salt = intParam(node, "seedSalt", 0);
                int octaves = intParam(node, "octaves", 4);
                double persistence = doubleParam(node, "persistence", 0.5);
                double lacunarity = doubleParam(node, "lacunarity", 2.0);
                body.append("        PerlinNoise n").append(index).append(" = cache").append(index)
                        .append(".computeIfAbsent(p.seed(), s -> new PerlinNoise(s ^ (").append(salt)
                        .append("L)));\n");
                body.append("        double ").append(var).append(" = n").append(index).append('.')
                        .append(type.equals("noise.fbm") ? "fbm" : "ridged").append('(').append(x).append(", ")
                        .append(y).append(", ").append(z).append(", ").append(octaves).append(", ")
                        .append(num(persistence)).append(", ").append(num(lacunarity)).append(");\n");
            }
            case "output" -> body.append("        double ").append(var).append(" = v")
                    .append(variable.get(node.inputs().get("value"))).append(";\n");
            default -> throw new GeneratorLabException("graph: unsupported node type " + type);
        }
    }

    private static int intParam(GraphDocument.GraphNode node, String key, int fallback) {
        return node.params().has(key) ? node.params().get(key).getAsInt() : fallback;
    }

    private static double doubleParam(GraphDocument.GraphNode node, String key, double fallback) {
        return node.params().has(key) ? node.params().get(key).getAsDouble() : fallback;
    }

    private static String num(double value) {
        if (!Double.isFinite(value)) {
            throw new GeneratorLabException("non-finite graph constant " + value);
        }
        return Double.toString(value);
    }

    /** Exact-profile graphs keep every intermediate in BigDecimal and never call xd/yd/zd. */
    private static GeneratorDocument materializeExact(GraphDocument graph) {
        Map<String, GraphDocument.GraphNode> byId = new LinkedHashMap<>();
        for (GraphDocument.GraphNode node : graph.nodes()) {
            byId.put(node.id(), node);
        }
        List<String> order = GraphCodec.topologicalOrder(graph.nodes(), byId);
        if (order == null) {
            throw new GeneratorLabException("graph contains a cycle");
        }
        Map<String, Integer> variable = new HashMap<>();
        for (int i = 0; i < order.size(); i++) {
            variable.put(order.get(i), i);
        }
        String className = "Generator_" + graph.id();
        StringBuilder body = new StringBuilder();
        StringBuilder fields = new StringBuilder();
        for (int i = 0; i < order.size(); i++) {
            GraphDocument.GraphNode node = byId.get(order.get(i));
            if (node.type().startsWith("noise.")) {
                fields.append("    private final ConcurrentHashMap<Long, ExactGradientNoise> cache").append(i)
                        .append(" = new ConcurrentHashMap<>();\n");
            }
            emitExactNode(node, i, variable, body);
        }
        String outputId = null;
        for (GraphDocument.GraphNode node : graph.nodes()) {
            if (node.type().equals("output")) {
                outputId = node.id();
            }
        }
        if (outputId == null) {
            throw new GeneratorLabException("graph has no output node");
        }
        StringBuilder source = new StringBuilder();
        source.append("package generatorlab.generated;\n\n");
        source.append("import com.generatorlab.api.DensityGenerator;\n");
        source.append("import com.generatorlab.api.SamplePoint;\n");
        source.append("import com.generatorlab.api.exact.ExactGradientNoise;\n");
        source.append("import com.generatorlab.api.exact.ExactMath;\n");
        source.append("import java.math.BigDecimal;\n");
        source.append("import java.util.concurrent.ConcurrentHashMap;\n\n");
        source.append("public final class ").append(className).append(" implements DensityGenerator {\n");
        source.append(fields);
        source.append("\n    @Override\n    public float density(SamplePoint p) {\n");
        source.append(body);
        source.append("        return ExactMath.toDensity(v").append(variable.get(outputId)).append(");\n");
        source.append("    }\n}\n");

        JsonObject files = new JsonObject();
        files.addProperty("generatorlab/generated/" + className + ".java", source.toString());
        JsonObject doc = new JsonObject();
        doc.addProperty("schema", DocumentCodec.SCHEMA);
        doc.addProperty("id", graph.id());
        doc.addProperty("name", graph.name());
        doc.addProperty("description", graph.description() == null || graph.description().isEmpty()
                ? "GeneratorLab exact graph" : "GeneratorLab exact graph: " + graph.description());
        doc.addProperty("apiVersion", GeneratorLabApi.VERSION);
        doc.addProperty("capability", DocumentCodec.CAPABILITY_H1_EXACT);
        doc.addProperty("kind", DocumentCodec.KIND_JAVA);
        JsonObject sourceObject = new JsonObject();
        sourceObject.addProperty("entryClass", "generatorlab.generated." + className);
        sourceObject.add("files", files);
        doc.add("source", sourceObject);
        return DocumentCodec.parse(GSON.toJson(doc));
    }

    private static void emitExactNode(GraphDocument.GraphNode node, int index, Map<String, Integer> variable,
            StringBuilder body) {
        String type = node.type();
        String var = "v" + index;
        switch (type) {
            case "x", "y", "z" -> body.append("        BigDecimal ").append(var)
                    .append(" = new BigDecimal(p.").append(type).append("());\n");
            case "const" -> body.append("        BigDecimal ").append(var).append(" = new BigDecimal(\"")
                    .append(node.params().get("value").getAsBigDecimal().toString()).append("\");\n");
            case "add", "sub", "mul", "div", "min", "max" -> {
                String a = "v" + variable.get(node.inputs().get("a"));
                String b = "v" + variable.get(node.inputs().get("b"));
                String fn = switch (type) {
                    case "add" -> "add";
                    case "sub" -> "sub";
                    case "mul" -> "mul";
                    case "div" -> "div";
                    case "min" -> "min";
                    default -> "max";
                };
                body.append("        BigDecimal ").append(var).append(" = ExactMath.").append(fn).append('(')
                        .append(a).append(", ").append(b).append(");\n");
            }
            case "abs", "neg" -> {
                String a = "v" + variable.get(node.inputs().get("a"));
                body.append("        BigDecimal ").append(var).append(" = ExactMath.")
                        .append(type).append('(').append(a).append(");\n");
            }
            case "clamp" -> {
                String a = "v" + variable.get(node.inputs().get("a"));
                String min = "v" + variable.get(node.inputs().get("min"));
                String max = "v" + variable.get(node.inputs().get("max"));
                body.append("        BigDecimal ").append(var).append(" = ExactMath.clamp(").append(a).append(", ")
                        .append(min).append(", ").append(max).append(");\n");
            }
            case "lerp" -> {
                String a = "v" + variable.get(node.inputs().get("a"));
                String b = "v" + variable.get(node.inputs().get("b"));
                String t = "v" + variable.get(node.inputs().get("t"));
                body.append("        BigDecimal ").append(var).append(" = ExactMath.lerp(").append(t).append(", ")
                        .append(a).append(", ").append(b).append(");\n");
            }
            case "noise.fbm", "noise.ridged" -> {
                String x = "v" + variable.get(node.inputs().get("x"));
                String y = "v" + variable.get(node.inputs().get("y"));
                String z = "v" + variable.get(node.inputs().get("z"));
                int salt = intParam(node, "seedSalt", 0);
                int octaves = intParam(node, "octaves", 4);
                String persistenceText = node.params().has("persistence")
                        ? node.params().get("persistence").getAsString() : "0.5";
                String lacunarityText = node.params().has("lacunarity")
                        ? node.params().get("lacunarity").getAsString() : "2.0";
                body.append("        ExactGradientNoise n").append(index).append(" = cache").append(index)
                        .append(".computeIfAbsent(p.seed(), s -> new ExactGradientNoise(s ^ (").append(salt)
                        .append("L)));\n");
                if (type.equals("noise.fbm")) {
                    body.append("        BigDecimal ").append(var).append(" = BigDecimal.valueOf(n").append(index)
                            .append(".fbmBinary64V1(").append(x).append(", ").append(y).append(", ").append(z)
                            .append(", ").append(octaves).append(", new BigDecimal(\"").append(persistenceText)
                            .append("\"), new BigDecimal(\"").append(lacunarityText).append("\")));\n");
                } else {
                    body.append("        BigDecimal ").append(var).append(" = BigDecimal.valueOf(n").append(index)
                            .append(".ridgedBinary64V1(").append(x).append(", ").append(y).append(", ").append(z)
                            .append(", ").append(octaves).append(", new BigDecimal(\"").append(persistenceText)
                            .append("\"), new BigDecimal(\"").append(lacunarityText).append("\")));\n");
                }
            }
            case "output" -> body.append("        BigDecimal ").append(var).append(" = v")
                    .append(variable.get(node.inputs().get("value"))).append(";\n");
            default -> throw new GeneratorLabException("graph: unsupported exact node type " + type);
        }
    }
}
