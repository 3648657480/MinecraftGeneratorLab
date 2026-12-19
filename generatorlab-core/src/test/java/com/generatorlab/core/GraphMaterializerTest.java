package com.generatorlab.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.generatorlab.core.compile.CompiledGenerator;
import com.generatorlab.core.compile.JavaGeneratorCompiler;
import com.generatorlab.core.doc.DocumentCodec;
import com.generatorlab.core.doc.GeneratorDocument;
import com.generatorlab.core.graph.GraphCodec;
import com.generatorlab.core.graph.GraphDocument;
import com.generatorlab.core.graph.GraphMaterializer;
import com.generatorlab.core.template.TemplateInstance;
import com.generatorlab.core.template.Templates;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

class GraphMaterializerTest {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    private static JsonObject node(JsonArray nodes, String id, String type) {
        JsonObject node = new JsonObject();
        node.addProperty("id", id);
        node.addProperty("type", type);
        nodes.add(node);
        return node;
    }

    private static void inputs(JsonObject node, String... pairs) {
        JsonObject inputs = new JsonObject();
        for (int i = 0; i < pairs.length; i += 2) {
            inputs.addProperty(pairs[i], pairs[i + 1]);
        }
        node.add("inputs", inputs);
    }

    private static JsonObject graph() {
        JsonArray nodes = new JsonArray();
        node(nodes, "x", "x");
        node(nodes, "y", "y");
        node(nodes, "z", "z");
        node(nodes, "zero", "const").add("params", number("value", 0.0));
        node(nodes, "freq", "const").add("params", number("value", 0.0078125));
        inputs(node(nodes, "bx", "mul"), "a", "x", "b", "freq");
        inputs(node(nodes, "bz", "mul"), "a", "z", "b", "freq");
        JsonObject noise = node(nodes, "n", "noise.fbm");
        inputs(noise, "x", "bx", "y", "zero", "z", "bz");
        JsonObject noiseParams = new JsonObject();
        noiseParams.addProperty("seedSalt", 0);
        noiseParams.addProperty("octaves", 3);
        noiseParams.addProperty("persistence", 0.5);
        noiseParams.addProperty("lacunarity", 2.0);
        noise.add("params", noiseParams);
        node(nodes, "amp", "const").add("params", number("value", 16.0));
        node(nodes, "base", "const").add("params", number("value", 64.0));
        inputs(node(nodes, "scaled", "mul"), "a", "n", "b", "amp");
        inputs(node(nodes, "height", "add"), "a", "base", "b", "scaled");
        inputs(node(nodes, "density", "sub"), "a", "height", "b", "y");
        inputs(node(nodes, "out", "output"), "value", "density");
        JsonObject root = new JsonObject();
        root.addProperty("schema", GraphCodec.SCHEMA);
        root.addProperty("id", "graph_hills");
        root.addProperty("name", "Graph Hills");
        root.add("nodes", nodes);
        return root;
    }

    private static JsonObject number(String key, double value) {
        JsonObject object = new JsonObject();
        object.addProperty(key, value);
        return object;
    }

    @Test
    void graphAndEquivalentTemplateCompileToTheSameSamples() {
        GraphDocument graph = GraphCodec.parse(GSON.toJson(graph()));
        GeneratorDocument document = GraphMaterializer.materialize(graph);
        CompiledGenerator compiled = JavaGeneratorCompiler.compile(document);
        JsonObject overrides = new JsonObject();
        overrides.addProperty("octaves", 3);
        TemplateInstance instance = Templates.get("heightfield.fbm")
                .instantiate("template_equiv", "Template Equiv", "", overrides);
        CompiledGenerator template = JavaGeneratorCompiler.compile(Templates.materialize(instance));
        for (int i = 0; i < 20; i++) {
            long x = i * 37 - 300;
            long y = i * 11 - 64;
            long z = i * 53 - 400;
            float a = compiled.sample(x, y, z, 1729L);
            float b = template.sample(x, y, z, 1729L);
            assertEquals(Float.floatToRawIntBits(b), Float.floatToRawIntBits(a),
                    "graph/template sample mismatch at " + x + "," + y + "," + z);
        }
        assertTrue(compiled.sample(0, 0, 0, 1729L) > 0);
        assertTrue(compiled.sample(0, 300, 0, 1729L) < 0);
        assertEquals(document.documentHash(), compiled.documentHash());
        assertEquals(document, DocumentCodec.parse(DocumentCodec.canonicalJson(document)));
    }

    @Test
    void arithmeticAndClampNodesCompile() {
        JsonArray nodes = new JsonArray();
        node(nodes, "x", "x");
        node(nodes, "low", "const").add("params", number("value", -1.0));
        node(nodes, "high", "const").add("params", number("value", 1.0));
        inputs(node(nodes, "clamped", "clamp"), "a", "x", "min", "low", "max", "high");
        node(nodes, "half", "const").add("params", number("value", 0.5));
        inputs(node(nodes, "scaled", "mul"), "a", "clamped", "b", "half");
        node(nodes, "neg", "neg").add("inputs", new JsonObject());
        inputs(nodes.get(nodes.size() - 1).getAsJsonObject(), "a", "scaled");
        inputs(node(nodes, "magnitude", "abs"), "a", "neg");
        inputs(node(nodes, "out", "output"), "value", "magnitude");
        JsonObject root = new JsonObject();
        root.addProperty("schema", GraphCodec.SCHEMA);
        root.addProperty("id", "graph_clamp");
        root.addProperty("name", "Graph Clamp");
        root.add("nodes", nodes);
        GeneratorDocument document = GraphMaterializer.materialize(GraphCodec.parse(GSON.toJson(root)));
        CompiledGenerator compiled = JavaGeneratorCompiler.compile(document);
        assertEquals(0.5f, compiled.sample(10, 0, 0, 1L));
        assertEquals(0.5f, compiled.sample(-10, 0, 0, 1L));
        assertEquals(0.0f, compiled.sample(0, 0, 0, 1L));
    }

    @Test
    void invalidGraphsAreRejected() {
        JsonObject cycle = graph();
        // Turn the density node into a reference to the downstream output's variable.
        for (var element : cycle.getAsJsonArray("nodes")) {
            JsonObject node = element.getAsJsonObject();
            if (node.get("id").getAsString().equals("density")) {
                inputs(node, "a", "out", "b", "y");
            }
        }
        GeneratorLabException e1 = assertThrows(GeneratorLabException.class,
                () -> GraphCodec.parse(GSON.toJson(cycle)));
        assertTrue(e1.getMessage().contains("cycle"));

        JsonObject unknownRef = graph();
        for (var element : unknownRef.getAsJsonArray("nodes")) {
            JsonObject node = element.getAsJsonObject();
            if (node.get("id").getAsString().equals("density")) {
                inputs(node, "a", "does_not_exist", "b", "y");
            }
        }
        assertThrows(GeneratorLabException.class, () -> GraphCodec.parse(GSON.toJson(unknownRef)));

        JsonObject noOutput = graph();
        for (var element : noOutput.getAsJsonArray("nodes")) {
            JsonObject node = element.getAsJsonObject();
            if (node.get("id").getAsString().equals("out")) {
                node.addProperty("type", "abs");
                inputs(node, "a", "density");
            }
        }
        assertThrows(GeneratorLabException.class, () -> GraphCodec.parse(GSON.toJson(noOutput)));

        JsonObject wrongType = graph();
        wrongType.getAsJsonArray("nodes").get(0).getAsJsonObject().addProperty("type", "mystery");
        assertThrows(GeneratorLabException.class, () -> GraphCodec.parse(GSON.toJson(wrongType)));

        JsonObject unknownField = graph();
        unknownField.addProperty("hello", 1);
        assertThrows(GeneratorLabException.class, () -> GraphCodec.parse(GSON.toJson(unknownField)));
    }
}
