package com.generatorlab.core.template;

import com.google.gson.JsonObject;

/** Declarative description of one template parameter. */
public record ParameterSpec(String key, String label, String type, double defaultValue,
        double min, double max, String description, String unit) {
    public static final String DOUBLE = "double";
    public static final String INT = "int";

    public ParameterSpec {
        if (key == null || key.isBlank() || label == null || label.isBlank()) {
            throw new IllegalArgumentException("parameter key/label must not be blank");
        }
        if (!DOUBLE.equals(type) && !INT.equals(type)) {
            throw new IllegalArgumentException("unsupported parameter type " + type);
        }
        if (!Double.isFinite(defaultValue) || !Double.isFinite(min) || !Double.isFinite(max)
                || min > max || defaultValue < min || defaultValue > max) {
            throw new IllegalArgumentException("invalid range/default for parameter " + key);
        }
    }

    public static ParameterSpec integer(String key, String label, int defaultValue, int min, int max,
            String description, String unit) {
        return new ParameterSpec(key, label, INT, defaultValue, min, max, description, unit);
    }

    public static ParameterSpec decimal(String key, String label, double defaultValue, double min, double max,
            String description, String unit) {
        return new ParameterSpec(key, label, DOUBLE, defaultValue, min, max, description, unit);
    }

    public JsonObject toJson() {
        JsonObject object = new JsonObject();
        object.addProperty("key", key);
        object.addProperty("label", label);
        object.addProperty("type", type);
        object.addProperty("defaultValue", defaultValue);
        object.addProperty("min", min);
        object.addProperty("max", max);
        object.addProperty("description", description == null ? "" : description);
        object.addProperty("unit", unit == null ? "" : unit);
        return object;
    }
}
