package com.generatorlab.core;

/** A user-facing GeneratorLab error: invalid document, compile failure or runtime failure. */
public class GeneratorLabException extends RuntimeException {
    public GeneratorLabException(String message) {
        super(message);
    }

    public GeneratorLabException(String message, Throwable cause) {
        super(message, cause);
    }
}
