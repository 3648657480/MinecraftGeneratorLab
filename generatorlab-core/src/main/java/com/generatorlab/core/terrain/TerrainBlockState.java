package com.generatorlab.core.terrain;

import com.generatorlab.core.GeneratorLabException;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

/** Syntax-level block-state parsing/normalization used by the core preview buffer. */
public final class TerrainBlockState {
    private static final Pattern BLOCK = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    private static final Pattern PROPERTY = Pattern.compile("[a-z_][a-z0-9_]*");
    private static final Pattern VALUE = Pattern.compile("[a-z0-9_./-]+");

    private TerrainBlockState() {
    }

    /**
     * Returns a canonical string. Properties are sorted by name; block ids
     * and values are kept exactly. Does not consult a Minecraft registry.
     */
    public static String parse(String raw) {
        if (raw == null) {
            throw new GeneratorLabException("block state must not be null");
        }
        String text = raw.trim();
        if (text.isEmpty() || text.length() > 300) {
            throw new GeneratorLabException("invalid block state: " + raw);
        }
        int bracket = text.indexOf('[');
        String block = bracket < 0 ? text : text.substring(0, bracket);
        if (!BLOCK.matcher(block).matches()) {
            throw new GeneratorLabException("invalid block state id: " + raw);
        }
        if (bracket < 0) {
            return block;
        }
        if (!text.endsWith("]") || bracket == text.length() - 2) {
            throw new GeneratorLabException("invalid block state properties: " + raw);
        }
        Map<String, String> properties = new TreeMap<>();
        String body = text.substring(bracket + 1, text.length() - 1);
        for (String entry : body.split(",", -1)) {
            int equals = entry.indexOf('=');
            if (equals <= 0 || equals == entry.length() - 1 || entry.indexOf('=', equals + 1) >= 0) {
                throw new GeneratorLabException("invalid block state property: " + raw);
            }
            String key = entry.substring(0, equals).trim();
            String value = entry.substring(equals + 1).trim();
            if (!PROPERTY.matcher(key).matches() || !VALUE.matcher(value).matches()
                    || properties.put(key, value) != null) {
                throw new GeneratorLabException("invalid or duplicate block state property: " + raw);
            }
        }
        StringBuilder out = new StringBuilder(block).append('[');
        boolean first = true;
        for (Map.Entry<String, String> entry : properties.entrySet()) {
            if (!first) out.append(',');
            first = false;
            out.append(entry.getKey()).append('=').append(entry.getValue());
        }
        return out.append(']').toString();
    }
}
