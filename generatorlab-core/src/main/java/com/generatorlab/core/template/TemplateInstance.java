package com.generatorlab.core.template;

import com.generatorlab.core.Precision;
import com.google.gson.JsonObject;

/** A versioned template instance: template id/version plus parameter values. */
public record TemplateInstance(String id, String name, String description, String templateId,
        int templateVersion, JsonObject parameters, Precision precision) {
    public TemplateInstance {
        parameters = parameters.deepCopy();
        precision = precision == null ? Precision.PORTABLE : precision;
    }
}
