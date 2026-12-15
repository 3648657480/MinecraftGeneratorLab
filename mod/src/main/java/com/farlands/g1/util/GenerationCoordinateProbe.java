package com.farlands.g1.util;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

/** Opt-in trace of the first single-chunk absolute testgen terrain worker. */
public final class GenerationCoordinateProbe {
    public static final boolean ENABLED = Boolean.getBoolean("farlands.gen.coordProbe");
    private static final AtomicReference<Target> TARGET = new AtomicReference<>();
    private static final ThreadLocal<Trace> ACTIVE = new ThreadLocal<>();
    private static final int FOLD_SAMPLE_LIMIT = 64;

    private record Target(BigInteger x, BigInteger z) {}

    private static final class Trace {
        final Set<String> axes = new HashSet<>();
        final Set<Long> folds = new HashSet<>();
        final Set<String> stages = new HashSet<>();
        boolean originLogged;
        int densitySamples;
        int nonfiniteDensity;
        int positiveDensity;
        double minimumDensity = Double.POSITIVE_INFINITY;
        double maximumDensity = Double.NEGATIVE_INFINITY;
    }

    private GenerationCoordinateProbe() {}

    public static void request(BigInteger chunkX, BigInteger chunkZ) {
        if (ENABLED && TARGET.compareAndSet(null, new Target(chunkX, chunkZ))) {
            log("request chunk BigInteger=(%s,%s)", chunkX, chunkZ);
        }
    }

    public static <T> T terrain(BigInteger chunkX, BigInteger chunkZ, int localX, int localZ,
            BigInteger blockX, BigInteger blockZ, Supplier<T> task) {
        Target target = ENABLED ? TARGET.get() : null;
        if (target == null || !target.x().equals(chunkX) || !target.z().equals(chunkZ)
                || !TARGET.compareAndSet(target, null)) {
            return task.get();
        }
        Trace trace = new Trace();
        ACTIVE.set(trace);
        long start = System.nanoTime();
        try {
            log("FrameCoordinates chunk BigInteger=(%s,%s) block BigInteger=(%s,%s) local block int=(%d,%d)",
                    chunkX, chunkZ, blockX, blockZ, localX, localZ);
            return task.get();
        } finally {
            if (trace.densitySamples > 0) {
                log("terrain density count=%d nonfinite=%d positive=%d min=%a max=%a timeMs=%.3f",
                        trace.densitySamples, trace.nonfiniteDensity, trace.positiveDensity,
                        trace.minimumDensity, trace.maximumDensity, (System.nanoTime() - start) / 1e6);
            }
            ACTIVE.remove();
        }
    }

    static void origin(String type, int localX, int localZ, Object blockX, Object blockZ) {
        Trace trace = ENABLED ? ACTIVE.get() : null;
        if (trace != null && !trace.originLogged) {
            trace.originLogged = true;
            log("withGenerationOrigin local int=(%d,%d) absolute %s=(%s,%s)", localX, localZ, type, blockX, blockZ);
        }
    }

    static double projection(String axis, int local, BigInteger base, int offset, double value) {
        Trace trace = ENABLED ? ACTIVE.get() : null;
        if (trace != null && trace.axes.add(axis + (offset == 0 ? "/origin" : "/offset"))) {
            String caller = StackWalker.getInstance().walk(stack -> stack.skip(2).findFirst()
                    .map(frame -> frame.getClassName() + "." + frame.getMethodName()).orElse("?"));
            log("fork %s axis=%s input int=%d offset int=%d absolute BigInteger=%s noise input %s",
                    caller, axis, local, offset, base.add(BigInteger.valueOf(offset)), describe(value));
        }
        return value;
    }

    public static void fold(String mode, double input, double result) {
        Trace trace = ENABLED ? ACTIVE.get() : null;
        if (trace == null || trace.folds.size() >= FOLD_SAMPLE_LIMIT
                || Math.abs(input) < 0x1.0p24 || !trace.folds.add(Double.doubleToRawLongBits(input))) {
            return;
        }
        double quotient = Math.floor(input / 0x1.0p25 + 0.5);
        log("GradientNoise.wrap mode=%s input %s floor %s legacy d2l=%d result %s",
                mode, describe(input), describe(quotient), (long) quotient, describe(result));
    }

    public static void aquifer(BigInteger exactX, int x, int packedX, BigInteger exactZ, int z, int packedZ) {
        if (first("aquifer")) {
            log("aquifer center BigInteger=(%s,%s) low int=(%d,%d) decoded packed int=(%d,%d)",
                    exactX, exactZ, x, z, packedX, packedZ);
        }
    }

    public static void aquiferDensity(int x, int y, int z, double density, Object block) {
        Trace trace = ACTIVE.get();
        if (trace == null) {
            return;
        }
        trace.densitySamples++;
        if (Double.isFinite(density)) {
            trace.minimumDensity = Math.min(trace.minimumDensity, density);
            trace.maximumDensity = Math.max(trace.maximumDensity, density);
            if (density > 0.0) {
                trace.positiveDensity++;
            }
        } else if (++trace.nonfiniteDensity == 1) {
            log("aquifer computeSubstance local int=(%d,%d,%d) final density %s -> %s",
                    x, y, z, describe(density), block);
        }
    }

    public static boolean active() {
        return ENABLED && ACTIVE.get() != null;
    }

    public static void lattice(double x, int floor) {
        if (x > Integer.MAX_VALUE && first("lattice/" + Math.getExponent(x))) {
            log("SmearedPerlinNoise lattice X %s -> floor int=%d -> relative float=%s",
                    describe(x), floor, (float) (x - floor));
        }
    }

    public static void fade(float x, float result) {
        if (!Float.isFinite(result) && first("fade")) {
            log("SmearedPerlinNoise smoothstep float=%s -> float=%s bits=0x%08x",
                    x, result, Float.floatToRawIntBits(result));
        }
    }

    public static void density(float value) {
        if (!Float.isFinite(value) && first("density")) {
            log("SmearedPerlinNoise DensityBuffer.addTo float=%s bits=0x%08x",
                    value, Float.floatToRawIntBits(value));
        }
    }

    public static void legacyBlend(double x, int y, double z, double density, float stored) {
        if (first("legacyBlend")) {
            log("26.2 blend x=%a y=%d z=%a density=%a buffer=%a", x, y, z, density, stored);
        }
    }

    public static void exactBlend(int x, int y, int z, BigDecimal scaledX, float density) {
        Trace trace = ACTIVE.get();
        if (trace != null && trace.stages.size() < 64 && trace.stages.add("exact-blend/" + x)) {
            log("exact terrain local=(%d,%d,%d) scaledX=%s blend=%a", x, y, z, scaledX, density);
        }
    }

    public static void legacyPerlin(double x, double y, double z, double density, float stored) {
        if (first(Double.isFinite(density) ? "legacyPerlin" : "legacyPerlinNonFinite")) {
            log("26.2 Perlin x=%a y=%a z=%a density=%a buffer=%a", x, y, z, density, stored);
            if (!Double.isFinite(density)) {
                var callers = StackWalker.getInstance().walk(stack -> stack.skip(2).limit(8).toList());
                log("26.2 Perlin callers %s", callers);
            }
        }
    }

    private static boolean first(String stage) {
        Trace trace = ENABLED ? ACTIVE.get() : null;
        return trace != null && trace.stages.add(stage);
    }

    private static String describe(double value) {
        return String.format(Locale.ROOT, "double=%s bits=0x%016x", value, Double.doubleToRawLongBits(value));
    }

    private static void log(String format, Object... args) {
        System.out.println("[CoordProbe k0-v1] " + String.format(Locale.ROOT, format, args));
        System.out.flush();
    }
}
