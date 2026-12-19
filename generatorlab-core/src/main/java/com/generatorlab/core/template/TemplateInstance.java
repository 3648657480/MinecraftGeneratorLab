package com.generatorlab.core.template;

import com.google.gson.JsonObject;

/** A versioned template instance: template id/version plus parameter values. */
public record TemplateInstance(String id, String name, String description, String templateId,
        int templateVersion, JsonObject parameters) {
    public TemplateInstance {
        parameters = parameters.deepCopy();
    }
}
