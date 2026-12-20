package com.generatorlab.core;

import com.generatorlab.core.doc.DocumentCodec;

/** The two parallel GeneratorLab number models: double portable or exact BigDecimal. */
public enum Precision {
    PORTABLE("portable", "portable"),
    EXACT("exact", "h1-exact");

    private final String id;
    private final String capability;

    Precision(String id, String capability) {
        this.id = id;
        this.capability = capability;
    }

    public String id() {
        return id;
    }

    public String capability() {
        return capability;
    }

    public static Precision parse(String value, String where) {
        if (value == null) {
            return PORTABLE;
        }
        return switch (value) {
            case "portable" -> PORTABLE;
            case "exact" -> EXACT;
            default -> throw new GeneratorLabException(where + ": precision must be 'portable' or 'exact', got '"
                    + value + "'");
        };
    }

    public static Precision fromCapability(String capability) {
        return DocumentCodec.CAPABILITY_H1_EXACT.equals(capability) ? EXACT : PORTABLE;
    }
}
