package com.farlands.g1.util;

/**
 * Opt-in laboratory unlock, enabled only by {@code -Dfarlands.unlock=true}.
 *
 * <p>Raises the client render/simulation distance options to 96 and stops the
 * server ChunkMap clamp at 32. New worlds default to an unlimited fluid tick
 * limit. The default path is unchanged when the flag is absent.</p>
 */
public final class Unlock {
    public static final String FLAG = "farlands.unlock";
    public static final int MAX_DISTANCE = 96;

    private Unlock() {}

    public static boolean enabled() {
        return Boolean.parseBoolean(System.getProperty(FLAG, "false"));
    }
}
