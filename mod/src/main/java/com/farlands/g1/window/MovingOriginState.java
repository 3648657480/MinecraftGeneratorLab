package com.farlands.g1.window;

/** Last committed window origin, for the debug screen. Server thread writes, client thread reads. */
public final class MovingOriginState {
    private static volatile String text = "-";

    private MovingOriginState() {
    }

    public static void set(String value) {
        text = value;
    }

    public static String describe() {
        return text;
    }
}
