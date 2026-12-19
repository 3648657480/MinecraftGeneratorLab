package com.generatorlab.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.generatorlab.core.compile.CompiledGenerator;
import com.generatorlab.core.compile.JavaGeneratorCompiler;
import com.generatorlab.core.doc.GeneratorDocument;
import com.generatorlab.core.preview.PreviewSampler;
import com.generatorlab.core.template.ParameterSpec;
import com.generatorlab.core.template.TemplateDefinition;
import com.generatorlab.core.template.TemplateInstance;
import com.generatorlab.core.template.TemplateInstanceCodec;
import com.generatorlab.core.template.Templates;
import com.google.gson.JsonObject;
import java.math.BigInteger;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class TemplatePreviewTest {
    @Test
    void catalogHasThreeDescribedTemplates() {
        assertEquals(3, Templates.all().size());
        Set<String> ids = new HashSet<>();
        for (TemplateDefinition definition : Templates.all()) {
            ids.add(definition.id());
            JsonObject description = definition.describe();
            assertEquals(1, description.get("version").getAsInt());
            assertTrue(description.getAsJsonArray("parameters").size() >= 7);
            assertTrue(description.get("description").getAsString().length() > 10);
            for (var element : description.getAsJsonArray("parameters")) {
                JsonObject spec = element.getAsJsonObject();
                assertTrue(spec.has("key") && spec.has("type") && spec.has("defaultValue")
                        && spec.has("min") && spec.has("max") && spec.has("label"));
            }
        }
        assertEquals(Set.of("heightfield.fbm", "island.fbm3d", "mountain.ridged"), ids);
    }

    @Test
    void heightfieldDefaultsMaterializeCompileAndSample() {
        TemplateInstance instance = Templates.get("heightfield.fbm")
                .instantiate("my_hills", "My Hills", "test", new JsonObject());
        GeneratorDocument document = Templates.materialize(instance);
        assertEquals("my_hills", document.id());
        assertEquals("generatorlab.generated.Generator_my_hills", document.entryClass());
        assertTrue(document.description().contains("heightfield.fbm@1"));
        CompiledGenerator compiled = JavaGeneratorCompiler.compile(document);
        float low = compiled.sample(4, 0, 7, 1729L);
        float mid = compiled.sample(4, 64, 7, 1729L);
        float high = compiled.sample(4, 300, 7, 1729L);
        assertTrue(low > 0.0f, "density at y=0 should be positive, got " + low);
        assertTrue(high < 0.0f, "density at y=300 should be negative, got " + high);
        assertNotNull(mid);
        assertEquals(Float.floatToRawIntBits(low),
                Float.floatToRawIntBits(compiled.sample(4, 0, 7, 1729L)));
    }

    @Test
    void everyTemplateCompilesWithDefaultsAndReactsToAParameter() {
        for (TemplateDefinition definition : Templates.all()) {
            TemplateInstance instance = definition.instantiate("test_" + definition.id().replace('.', '_'),
                    "Template Test", "", new JsonObject());
            CompiledGenerator compiled = JavaGeneratorCompiler.compile(definition.materialize(instance));
            float a = compiled.sample(10, 40, 10, 1729L);
            float b = compiled.sample(10, 40, 10, 1729L);
            assertEquals(Float.floatToRawIntBits(a), Float.floatToRawIntBits(b));
            assertTrue(Float.isFinite(a));
            JsonObject params = instance.parameters().deepCopy();
            ParameterSpec amplitude = definition.parameters().stream()
                    .filter(spec -> spec.key().equals("amplitude")).findFirst().orElseThrow();
            params.addProperty("amplitude", Math.min(amplitude.max(), amplitude.defaultValue() + 1.0));
            TemplateInstance changed = definition.instantiate(instance.id(), instance.name(), "", params);
            GeneratorDocument changedDoc = definition.materialize(changed);
            assertTrue(!documentHash(definition.materialize(instance)).equals(documentHash(changedDoc)),
                    "changing amplitude must change the materialized generator: " + definition.id());
        }
    }

    private static String documentHash(GeneratorDocument document) {
        return document.documentHash();
    }

    @Test
    void parametersAreStrictlyValidated() {
        TemplateDefinition heightfield = Templates.get("heightfield.fbm");
        JsonObject badOctaves = new JsonObject();
        badOctaves.addProperty("octaves", 0);
        assertThrows(GeneratorLabException.class, () -> heightfield.instantiate("bad_octaves", "Bad", "",
                badOctaves));

        JsonObject unknown = new JsonObject();
        unknown.addProperty("mystery", 1);
        assertThrows(GeneratorLabException.class, () -> heightfield.instantiate("bad_unknown", "Bad", "",
                unknown));

        JsonObject wrongType = new JsonObject();
        wrongType.addProperty("octaves", "four");
        assertThrows(GeneratorLabException.class, () -> heightfield.instantiate("bad_type", "Bad", "",
                wrongType));

        JsonObject fractionalInt = new JsonObject();
        fractionalInt.addProperty("octaves", 3.5);
        assertThrows(GeneratorLabException.class, () -> heightfield.instantiate("bad_fraction", "Bad", "",
                fractionalInt));

        JsonObject badFrequency = new JsonObject();
        badFrequency.addProperty("frequency", 0.0);
        assertThrows(GeneratorLabException.class, () -> heightfield.instantiate("bad_freq", "Bad", "",
                badFrequency));

        assertThrows(GeneratorLabException.class, () -> heightfield.instantiate("BadId", "Bad", "",
                new JsonObject()));

        TemplateInstance instance = heightfield.instantiate("round_trip", "Round Trip", "desc",
                new JsonObject());
        TemplateInstance parsed = TemplateInstanceCodec.parse(TemplateInstanceCodec.pretty(instance));
        assertEquals(instance.id(), parsed.id());
        assertEquals(instance.parameters(), parsed.parameters());
    }

    @Test
    void previewSliceIsDeterministicAndBounded() {
        TemplateInstance instance = Templates.get("mountain.ridged")
                .instantiate("ridge_demo", "Ridge Demo", "", new JsonObject());
        CompiledGenerator compiled = JavaGeneratorCompiler.compile(Templates.materialize(instance));
        JsonObject first = PreviewSampler.sample(compiled, "xy", BigInteger.valueOf(-8),
                BigInteger.valueOf(32), BigInteger.ZERO, 16, 12, 2, 1729L);
        JsonObject second = PreviewSampler.sample(compiled, "xy", BigInteger.valueOf(-8),
                BigInteger.valueOf(32), BigInteger.ZERO, 16, 12, 2, 1729L);
        assertEquals(first, second);
        assertEquals(192, first.getAsJsonArray("values").size());
        assertEquals(16, first.get("width").getAsInt());
        assertEquals(12, first.get("height").getAsInt());
        assertTrue(first.get("min").getAsFloat() <= first.get("max").getAsFloat());
        assertEquals(0, first.get("nonFinite").getAsInt());
        JsonObject xz = PreviewSampler.sample(compiled, "xz", BigInteger.ZERO, BigInteger.valueOf(64),
                BigInteger.valueOf(-4), 8, 8, 1, 1729L);
        assertEquals(64, xz.getAsJsonArray("values").size());
        assertThrows(GeneratorLabException.class, () -> PreviewSampler.sample(compiled, "yz",
                BigInteger.ZERO, BigInteger.ZERO, BigInteger.ZERO, 8, 8, 1, 0));
        assertThrows(GeneratorLabException.class, () -> PreviewSampler.sample(compiled, "xy",
                BigInteger.ZERO, BigInteger.ZERO, BigInteger.ZERO, 0, 8, 1, 0));
    }
}
