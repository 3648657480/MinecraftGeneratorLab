package com.generatorlab.core.template;

import com.generatorlab.core.GeneratorLabException;
import com.generatorlab.core.Precision;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.StringReader;
import java.math.BigDecimal;
import java.util.Set;
import java.util.regex.Pattern;

/** Parses, validates and serializes {@code generatorlab.instance/1} files. */
public final class TemplateInstanceCodec {
    public static final String SCHEMA = "generatorlab.instance/1";
    public static final String INSTANCE_ID = "[a-z][a-z0-9_]{1,31}";
    public static final String TEMPLATE_ID = "[a-z][a-z0-9_.]{1,47}";
    private static final Pattern ID = Pattern.compile(INSTANCE_ID);
    private static final Pattern TEMPLATE = Pattern.compile(TEMPLATE_ID);
    private static final Set<String> FIELDS = Set.of(
            "schema", "template", "templateVersion", "id", "name", "description", "parameters", "precision");
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();

    private TemplateInstanceCodec() {
    }

    public static TemplateInstance parse(String text) {
        JsonElement element;
        try {
            JsonReader reader = new JsonReader(new StringReader(text));
            reader.setStrictness(Strictness.STRICT);
            element = com.google.gson.JsonParser.parseReader(reader);
            if (reader.peek() != JsonToken.END_DOCUMENT) {
                throw new GeneratorLabException("instance: trailing data after JSON value");
            }
        } catch (JsonParseException | java.io.IOException e) {
            throw new GeneratorLabException("instance: invalid JSON: " + e.getMessage(), e);
        }
        if (!(element instanceof JsonObject root)) {
            throw new GeneratorLabException("instance: must be a JSON object");
        }
        for (String key : root.keySet()) {
            if (!FIELDS.contains(key)) {
                throw new GeneratorLabException("instance: unknown field '" + key + "'");
            }
        }
        if (!SCHEMA.equals(string(root, "schema"))) {
            throw new GeneratorLabException("instance.schema: expected '" + SCHEMA + "'");
        }
        String template = string(root, "template");
        if (!TEMPLATE.matcher(template).matches()) {
            throw new GeneratorLabException("instance.template: invalid template id '" + template + "'");
        }
        int templateVersion = integer(root, "templateVersion");
        if (templateVersion < 1 || templateVersion > 10000) {
            throw new GeneratorLabException("instance.templateVersion: must be a positive version");
        }
        String id = string(root, "id");
        if (!ID.matcher(id).matches()) {
            throw new GeneratorLabException("instance.id: must match [a-z][a-z0-9_]{1,31}, got '" + id + "'");
        }
        String name = string(root, "name");
        if (name.isBlank() || name.length() > 120) {
            throw new GeneratorLabException("instance.name: must be 1..120 characters");
        }
        String description = root.has("description") ? string(root, "description") : "";
        if (description.length() > 2000) {
            throw new GeneratorLabException("instance.description: longer than 2000 characters");
        }
        JsonElement parameters = root.get("parameters");
        if (!(parameters instanceof JsonObject params)) {
            throw new GeneratorLabException("instance.parameters: must be an object");
        }
        Precision precision = root.has("precision")
                ? Precision.parse(string(root, "precision"), "instance.precision") : Precision.PORTABLE;
        return new TemplateInstance(id, name, description, template, templateVersion, params, precision);
    }

    public static JsonObject toJson(TemplateInstance instance) {
        JsonObject root = new JsonObject();
        root.addProperty("schema", SCHEMA);
        root.addProperty("template", instance.templateId());
        root.addProperty("templateVersion", instance.templateVersion());
        root.addProperty("id", instance.id());
        root.addProperty("name", instance.name());
        root.addProperty("precision", instance.precision().id());
        if (instance.description() != null && !instance.description().isEmpty()) {
            root.addProperty("description", instance.description());
        }
        root.add("parameters", instance.parameters().deepCopy());
        return root;
    }

    public static String pretty(TemplateInstance instance) {
        return GSON.toJson(toJson(instance));
    }

    private static String string(JsonObject root, String key) {
        JsonElement value = root.get(key);
        if (!(value instanceof JsonPrimitive primitive) || !primitive.isString()) {
            throw new GeneratorLabException("instance." + key + ": must be a string");
        }
        return primitive.getAsString();
    }

    private static int integer(JsonObject root, String key) {
        JsonElement value = root.get(key);
        if (!(value instanceof JsonPrimitive primitive) || !primitive.isNumber()) {
            throw new GeneratorLabException("instance." + key + ": must be an integer");
        }
        try {
            BigDecimal decimal = primitive.getAsBigDecimal();
            if (decimal.stripTrailingZeros().scale() > 0) {
                throw new GeneratorLabException("instance." + key + ": must be an integer");
            }
            return decimal.intValueExact();
        } catch (ArithmeticException | NumberFormatException e) {
            throw new GeneratorLabException("instance." + key + ": must be a 32-bit integer");
        }
    }
}
