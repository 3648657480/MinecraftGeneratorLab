package com.generatorlab.core.preview;

import com.generatorlab.core.GeneratorLabException;
import com.generatorlab.core.compile.CompiledGenerator;
import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import java.math.BigInteger;

/** Computes a deterministic 2D slice of final density values for the editor preview. */
public final class PreviewSampler {
    public static final String SCHEMA = "generatorlab.preview/1";
    public static final int MAX_WIDTH = 512;
    public static final int MAX_HEIGHT = 512;
    public static final int MAX_STEP = 64;
    public static final int MAX_SAMPLES = 262144;

    private PreviewSampler() {
    }

    /**
     * {@code xy}: columns are x, rows are y, z is fixed. {@code xz}: columns
     * are x, rows are z, y is fixed. Row 0 is the smallest second coordinate.
     */
    public static JsonObject sample(CompiledGenerator generator, String orientation,
            BigInteger originX, BigInteger originY, BigInteger originZ, int width, int height, int step, long seed) {
        boolean xy;
        if ("xy".equals(orientation)) {
            xy = true;
        } else if ("xz".equals(orientation)) {
            xy = false;
        } else {
            throw new GeneratorLabException("preview orientation must be xy or xz, got '" + orientation + "'");
        }
        if (width < 1 || width > MAX_WIDTH || height < 1 || height > MAX_HEIGHT) {
            throw new GeneratorLabException("preview size must be 1.." + MAX_WIDTH + " x 1.." + MAX_HEIGHT
                    + ", got " + width + "x" + height);
        }
        if (step < 1 || step > MAX_STEP) {
            throw new GeneratorLabException("preview step must be 1.." + MAX_STEP + ", got " + step);
        }
        if ((long) width * height > MAX_SAMPLES) {
            throw new GeneratorLabException("preview has too many samples: " + (long) width * height
                    + " > " + MAX_SAMPLES);
        }
        JsonArray values = new JsonArray();
        float min = Float.POSITIVE_INFINITY;
        float max = Float.NEGATIVE_INFINITY;
        int nonFinite = 0;
        for (int row = 0; row < height; row++) {
            for (int column = 0; column < width; column++) {
                BigInteger x = originX.add(BigInteger.valueOf((long) column * step));
                BigInteger y = originY;
                BigInteger z = originZ;
                if (xy) {
                    y = originY.add(BigInteger.valueOf((long) row * step));
                } else {
                    z = originZ.add(BigInteger.valueOf((long) row * step));
                }
                float value = generator.sample(x, y, z, seed);
                if (Float.isFinite(value)) {
                    values.add(value);
                    if (value < min) {
                        min = value;
                    }
                    if (value > max) {
                        max = value;
                    }
                } else {
                    values.add(JsonNull.INSTANCE);
                    nonFinite++;
                }
            }
        }
        JsonObject result = new JsonObject();
        result.addProperty("schema", SCHEMA);
        result.addProperty("id", generator.document().id());
        result.addProperty("documentHash", generator.documentHash());
        result.addProperty("orientation", orientation);
        result.addProperty("seed", seed);
        JsonArray origin = new JsonArray();
        origin.add(originX.toString());
        origin.add(originY.toString());
        origin.add(originZ.toString());
        result.add("origin", origin);
        result.addProperty("width", width);
        result.addProperty("height", height);
        result.addProperty("step", step);
        result.addProperty("min", Float.isFinite(min) ? min : 0.0f);
        result.addProperty("max", Float.isFinite(max) ? max : 0.0f);
        result.addProperty("nonFinite", nonFinite);
        result.add("values", values);
        return result;
    }
}
