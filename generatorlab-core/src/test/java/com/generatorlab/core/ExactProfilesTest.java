package com.generatorlab.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.generatorlab.core.compile.CompiledGenerator;
import com.generatorlab.core.compile.JavaGeneratorCompiler;
import com.generatorlab.core.doc.DocumentCodec;
import com.generatorlab.core.doc.GeneratorDocument;
import com.generatorlab.core.graph.GraphCodec;
import com.generatorlab.core.graph.GraphDocument;
import com.generatorlab.core.graph.GraphMaterializer;
import com.generatorlab.core.template.TemplateDefinition;
import com.generatorlab.core.template.TemplateInstance;
import com.generatorlab.core.template.TemplateInstanceCodec;
import com.generatorlab.core.template.Templates;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.math.BigInteger;
import org.junit.jupiter.api.Test;

class ExactProfilesTest {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    @Test
    void everyTemplateHasBothParallelProfilesAndNoDoubleCoordinatesInExact() {
        for (TemplateDefinition definition : Templates.all()) {
            String id = "exact_" + definition.id().replace('.', '_');
            TemplateInstance exact = definition.instantiate(id, "Exact " + definition.id(), "", new JsonObject(),
                    Precision.EXACT);
            TemplateInstance portable = definition.instantiate(id + "_p", "Portable " + definition.id(), "",
                    new JsonObject());
            assertEquals(Precision.PORTABLE, portable.precision());
            assertEquals(Precision.EXACT, exact.precision());
            assertTrue(TemplateInstanceCodec.pretty(exact).contains("\"precision\": \"exact\""));
            GeneratorDocument exactDoc = definition.materialize(exact);
            GeneratorDocument portableDoc = definition.materialize(portable);
            assertEquals(DocumentCodec.CAPABILITY_H1_EXACT, exactDoc.capability());
            assertEquals(DocumentCodec.CAPABILITY_PORTABLE, portableDoc.capability());
            String exactSource = exactDoc.sourceFiles().values().iterator().next();
            assertFalse(exactSource.contains("xd(") || exactSource.contains("yd(") || exactSource.contains("zd("),
                    "exact template must not use double coordinate accessors: " + definition.id());
            assertTrue(exactSource.contains("ExactGradientNoise"), definition.id());
            CompiledGenerator compiled = JavaGeneratorCompiler.compile(exactDoc);
            BigInteger far = BigInteger.TEN.pow(307).add(BigInteger.valueOf(64));
            float a = compiled.sample(far, BigInteger.valueOf(64), BigInteger.ZERO, 1729L);
            float b = compiled.sample(far.add(BigInteger.ONE), BigInteger.valueOf(64), BigInteger.ZERO, 1729L);
            assertTrue(Float.isFinite(a) && Float.isFinite(b), definition.id() + " exact sample finite");
            assertNotEquals(Float.floatToRawIntBits(a), Float.floatToRawIntBits(b),
                    definition.id() + " must retain block resolution at x=1e307");
        }
    }

    @Test
    void graphPrecisionIsStrictAndDefaultsPortable() {
        JsonObject root = exactGraph();
        root.remove("precision");
        assertEquals(Precision.PORTABLE, GraphCodec.parse(GSON.toJson(root)).precision());
        root.addProperty("precision", "exact");
        GraphDocument graph = GraphCodec.parse(GSON.toJson(root));
        assertEquals(Precision.EXACT, graph.precision());
        GeneratorDocument doc = GraphMaterializer.materialize(graph);
        assertEquals(DocumentCodec.CAPABILITY_H1_EXACT, doc.capability());
        String source = doc.sourceFiles().values().iterator().next();
        assertFalse(source.contains("xd(") || source.contains("yd(") || source.contains("zd("));
        assertTrue(source.contains("ExactMath.toDensity"));
        CompiledGenerator compiled = JavaGeneratorCompiler.compile(doc);
        BigInteger far = BigInteger.TEN.pow(307).add(BigInteger.valueOf(64));
        float a = compiled.sample(far, BigInteger.ZERO, BigInteger.ZERO, 1729L);
        float b = compiled.sample(far.add(BigInteger.ONE), BigInteger.ZERO, BigInteger.ZERO, 1729L);
        assertNotEquals(Float.floatToRawIntBits(a), Float.floatToRawIntBits(b),
                "exact graph must retain block resolution at 1e307");
        JsonObject bad = exactGraph();
        bad.addProperty("precision", "mixed");
        org.junit.jupiter.api.Assertions.assertThrows(com.generatorlab.core.GeneratorLabException.class,
                () -> GraphCodec.parse(GSON.toJson(bad)));
    }

    @Test
    void oldInstanceJsonWithoutPrecisionLoadsAsPortable() {
        JsonObject root = new JsonObject();
        root.addProperty("schema", "generatorlab.instance/1");
        root.addProperty("template", "heightfield.fbm");
        root.addProperty("templateVersion", 1);
        root.addProperty("id", "legacy_instance");
        root.addProperty("name", "Legacy");
        root.add("parameters", new JsonObject());
        assertEquals(Precision.PORTABLE, TemplateInstanceCodec.parse(GSON.toJson(root)).precision());
    }

    @Test
    void exactTemplatePreservesRawDecimalParameterText() {
        TemplateInstance base = Templates.get("heightfield.fbm").instantiate("raw_decimal", "Raw", "",
                new JsonObject(), Precision.EXACT);
        String raw = "0.0000012345678901234567890123456789";
        String pretty = TemplateInstanceCodec.pretty(base);
        assertTrue(pretty.contains("0.0078125"), pretty);
        TemplateInstance parsed = TemplateInstanceCodec.parse(pretty.replace("0.0078125", raw));
        String source = Templates.materialize(parsed).sourceFiles().values().iterator().next();
        assertTrue(source.contains("new BigDecimal(\"" + raw + "\")"), "raw decimal literal must survive exact codegen");
    }

    private static JsonObject exactGraph() {
        JsonArray nodes = new JsonArray();
        addNode(nodes, "x", "x", null);
        addNode(nodes, "z", "z", null);
        JsonObject freq = addNode(nodes, "freq", "const", null);
        JsonObject freqParams = new JsonObject();
        freqParams.addProperty("value", 0.0078125);
        freq.add("params", freqParams);
        JsonObject zero = addNode(nodes, "zero", "const", null);
        JsonObject zeroParams = new JsonObject();
        zeroParams.addProperty("value", 0.0);
        zero.add("params", zeroParams);
        addNode(nodes, "bx", "mul", new String[] {"a", "x", "b", "freq"});
        addNode(nodes, "bz", "mul", new String[] {"a", "z", "b", "freq"});
        JsonObject noise = addNode(nodes, "n", "noise.fbm", new String[] {"x", "bx", "y", "zero", "z", "bz"});
        JsonObject noiseParams = new JsonObject();
        noiseParams.addProperty("seedSalt", 0);
        noiseParams.addProperty("octaves", 3);
        noiseParams.addProperty("persistence", 0.5);
        noiseParams.addProperty("lacunarity", 2.0);
        noise.add("params", noiseParams);
        addNode(nodes, "out", "output", new String[] {"value", "n"});
        JsonObject root = new JsonObject();
        root.addProperty("schema", "generatorlab.graph/1");
        root.addProperty("id", "exact_graph");
        root.addProperty("name", "Exact Graph");
        root.addProperty("precision", "exact");
        root.add("nodes", nodes);
        return root;
    }

    private static JsonObject addNode(JsonArray nodes, String id, String type, String[] inputPairs) {
        JsonObject node = new JsonObject();
        node.addProperty("id", id);
        node.addProperty("type", type);
        if (inputPairs != null) {
            JsonObject inputs = new JsonObject();
            for (int i = 0; i < inputPairs.length; i += 2) {
                inputs.addProperty(inputPairs[i], inputPairs[i + 1]);
            }
            node.add("inputs", inputs);
        }
        nodes.add(node);
        return node;
    }
}
