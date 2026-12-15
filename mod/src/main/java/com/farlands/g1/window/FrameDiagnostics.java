package com.farlands.g1.window;

public final class FrameDiagnostics {
    private static final boolean ENABLED = Boolean.getBoolean("farlands.frame.diagnostics");

    public static final boolean ADAPTER = ENABLED || Boolean.getBoolean("farlands.frame.adapter.check");
    public static final boolean STORAGE = ENABLED || Boolean.getBoolean("farlands.frame.storage.check");

    private FrameDiagnostics() {}
}
