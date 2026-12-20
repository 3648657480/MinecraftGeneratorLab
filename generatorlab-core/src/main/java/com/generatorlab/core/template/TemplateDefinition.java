package com.generatorlab.core.template;

import com.generatorlab.api.GeneratorLabApi;
import com.generatorlab.core.GeneratorLabException;
import com.generatorlab.core.Precision;
import com.generatorlab.core.doc.DocumentCodec;
import com.generatorlab.core.doc.GeneratorDocument;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** A built-in GeneratorLab template: fixed generator shape with exposed parameters. */
public final class TemplateDefinition {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final Pattern ID = Pattern.compile(TemplateInstanceCodec.TEMPLATE_ID);

    @FunctionalInterface
    public interface Emitter {
        String emit(String className, Params params, Precision precision);
    }

    private final String id;
    private final int version;
    private final String name;
    private final String category;
    private final String description;
    private final List<ParameterSpec> parameters;
    private final Map<String, ParameterSpec> byKey;
    private final Emitter emitter;

    public TemplateDefinition(String id, int version, String name, String category, String description,
            List<ParameterSpec> parameters, Emitter emitter) {
        if (!ID.matcher(id).matches()) {
            throw new IllegalArgumentException("invalid template id " + id);
        }
        if (version < 1) {
            throw new IllegalArgumentException("template version must be positive");
        }
        this.id = id;
        this.version = version;
        this.name = name;
        this.category = category;
        this.description = description;
        this.parameters = List.copyOf(parameters);
        Map<String, ParameterSpec> map = new LinkedHashMap<>();
        for (ParameterSpec spec : parameters) {
            if (map.put(spec.key(), spec) != null) {
                throw new IllegalArgumentException("duplicate parameter " + spec.key());
            }
        }
        this.byKey = Collections.unmodifiableMap(map);
        this.emitter = emitter;
    }

    public String id() {
        return id;
    }

    public int version() {
        return version;
    }

    public String name() {
        return name;
    }

    public List<ParameterSpec> parameters() {
        return parameters;
    }

    /** Editor-facing metadata (no implementation details). */
    public JsonObject describe() {
        JsonObject object = new JsonObject();
        object.addProperty("id", id);
        object.addProperty("version", version);
        object.addProperty("name", name);
        object.addProperty("category", category);
        object.addProperty("description", description);
        var list = new com.google.gson.JsonArray();
        for (ParameterSpec spec : parameters) {
            list.add(spec.toJson());
        }
        object.add("parameters", list);
        var precisions = new com.google.gson.JsonArray();
        precisions.add("portable");
        precisions.add("exact");
        object.add("precisions", precisions);
        return object;
    }

    /** Creates an instance using defaults plus the given overrides. */
    public TemplateInstance instantiate(String id, String name, String description, JsonObject overrides) {
        return instantiate(id, name, description, overrides, Precision.PORTABLE);
    }

    /** Creates an instance with an explicit parallel precision profile. */
    public TemplateInstance instantiate(String id, String name, String description, JsonObject overrides,
            Precision precision) {
        JsonObject params = new JsonObject();
        for (ParameterSpec spec : parameters) {
            params.addProperty(spec.key(), spec.defaultValue());
        }
        if (overrides != null) {
            for (Map.Entry<String, JsonElement> entry : overrides.entrySet()) {
                if (!byKey.containsKey(entry.getKey())) {
                    throw new GeneratorLabException("unknown parameter '" + entry.getKey()
                            + "' for template " + this.id);
                }
                params.add(entry.getKey(), entry.getValue().deepCopy());
            }
        }
        validate(params);
        TemplateInstance instance = new TemplateInstance(id, name, description == null ? "" : description,
                this.id, version, params, precision == null ? Precision.PORTABLE : precision);
        // Enforce the instance codec's id/name rules for direct callers too.
        return TemplateInstanceCodec.parse(TemplateInstanceCodec.pretty(instance));
    }

    /** Strictly validates every declared parameter and rejects unknown ones. */
    public void validate(JsonObject params) {
        for (String key : params.keySet()) {
            if (!byKey.containsKey(key)) {
                throw new GeneratorLabException("unknown parameter '" + key + "' for template " + id);
            }
        }
        for (ParameterSpec spec : parameters) {
            JsonElement element = params.get(spec.key());
            if (!(element instanceof JsonPrimitive primitive) || !primitive.isNumber()) {
                throw new GeneratorLabException("parameter '" + spec.key() + "' must be a number");
            }
            double value;
            try {
                value = primitive.getAsDouble();
            } catch (NumberFormatException e) {
                throw new GeneratorLabException("parameter '" + spec.key() + "' is not a valid number");
            }
            if (!Double.isFinite(value)) {
                throw new GeneratorLabException("parameter '" + spec.key() + "' must be finite");
            }
            if (value < spec.min() || value > spec.max()) {
                throw new GeneratorLabException("parameter '" + spec.key() + "' must be in ["
                        + spec.min() + ", " + spec.max() + "], got " + value);
            }
            if (ParameterSpec.INT.equals(spec.type()) && (Math.rint(value) != value
                    || value < Integer.MIN_VALUE || value > Integer.MAX_VALUE)) {
                throw new GeneratorLabException("parameter '" + spec.key() + "' must be a 32-bit integer, got "
                        + value);
            }
        }
    }

    /** Expands a template instance into a canonical Java generator document. */
    public GeneratorDocument materialize(TemplateInstance instance) {
        if (!id.equals(instance.templateId()) || version != instance.templateVersion()) {
            throw new GeneratorLabException("instance " + instance.id() + " targets " + instance.templateId()
                    + "@" + instance.templateVersion() + ", this template is " + id + "@" + version);
        }
        validate(instance.parameters());
        String className = "Generator_" + instance.id();
        Precision precision = instance.precision();
        String source = emitter.emit(className, new Params(instance.parameters()), precision);
        JsonObject files = new JsonObject();
        files.addProperty("generatorlab/generated/" + className + ".java", source);
        JsonObject doc = new JsonObject();
        doc.addProperty("schema", DocumentCodec.SCHEMA);
        doc.addProperty("id", instance.id());
        doc.addProperty("name", instance.name());
        String description = "GeneratorLab template " + id + "@" + version
                + (instance.description() == null || instance.description().isEmpty() ? ""
                        : ": " + instance.description());
        doc.addProperty("description", description);
        doc.addProperty("apiVersion", GeneratorLabApi.VERSION);
        doc.addProperty("capability", precision.capability());
        doc.addProperty("kind", DocumentCodec.KIND_JAVA);
        JsonObject sourceObject = new JsonObject();
        sourceObject.addProperty("entryClass", "generatorlab.generated." + className);
        sourceObject.add("files", files);
        doc.add("source", sourceObject);
        return DocumentCodec.parse(GSON.toJson(doc));
    }

    /** Typed parameter access for emitters. */
    public final class Params {
        private final JsonObject values;

        private Params(JsonObject values) {
            this.values = values;
        }

        public double d(String key) {
            ParameterSpec spec = byKey.get(key);
            if (spec == null) {
                throw new IllegalStateException("template " + id + " has no parameter " + key);
            }
            return values.get(key).getAsDouble();
        }

        public int i(String key) {
            ParameterSpec spec = byKey.get(key);
            if (spec == null || !ParameterSpec.INT.equals(spec.type())) {
                throw new IllegalStateException("template " + id + " has no integer parameter " + key);
            }
            return (int) values.get(key).getAsDouble();
        }

        /** Raw JSON decimal text, used by the exact emitters so double rounding never enters a lattice. */
        public String decimal(String key) {
            ParameterSpec spec = byKey.get(key);
            if (spec == null) {
                throw new IllegalStateException("template " + id + " has no parameter " + key);
            }
            JsonElement value = values.get(key);
            if (!(value instanceof JsonPrimitive primitive) || !primitive.isNumber()) {
                throw new GeneratorLabException("parameter '" + key + "' must be a number");
            }
            return primitive.getAsString();
        }
    }

    public static String num(double value) {
        if (!Double.isFinite(value)) {
            throw new GeneratorLabException("non-finite template constant " + value);
        }
        return Double.toString(value);
    }
}
