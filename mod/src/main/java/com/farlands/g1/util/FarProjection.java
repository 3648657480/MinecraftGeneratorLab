package com.farlands.g1.util;

import com.farlands.g1.window.FrameCoordinates;
import java.math.BigInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;

/**
 * Coordinate helpers for the bytecode-patched call sites.
 *
 * <p>Ordinary engine coordinates use the identity projection. A terrain worker
 * can publish the local and absolute block origins of its chunk for sampling.</p>
 */
public final class FarProjection {

    private static final AtomicLong TESTGEN_INTERPOLATIONS = new AtomicLong();

    public static void countTestgenInterpolation() {
        if (FarConfig.testgen() != null) {
            TESTGEN_INTERPOLATIONS.incrementAndGet();
        }
    }

    public static long testgenInterpolationCount() {
        return TESTGEN_INTERPOLATIONS.get();
    }

    private FarProjection() {
    }

    /** Real block X of a local value: identity (no epoch). */
    public static double unwrapX(int v) {
        return (double) v;
    }

    /** Real block Z of a local value: identity (no epoch). */
    public static double unwrapZ(int v) {
        return (double) v;
    }

    private record GenerationOrigin(int localBlockX, int localBlockZ, BigInteger blockX, BigInteger blockZ,
            boolean shiftBAxes) {}

    private static final ThreadLocal<GenerationOrigin> GENERATION_ORIGIN = new ThreadLocal<>();
    private static final ThreadLocal<GenerationOrigin> POINT_VOLUME_ORIGIN = new ThreadLocal<>();

    /** Publishes a wide block origin whose local coordinates are its wrapped ints. */
    public static void setGenerationOrigin(long blockX, long blockZ) {
        GENERATION_ORIGIN.set(new GenerationOrigin((int) blockX, (int) blockZ,
                BigInteger.valueOf(blockX), BigInteger.valueOf(blockZ), false));
    }

    /** Sets the sampler input for one terrain worker while its writes use local coordinates. */
    public static <T> T withGenerationOrigin(int localBlockX, int localBlockZ, long blockX, long blockZ,
            Supplier<T> task) {
        if (GenerationCoordinateProbe.ENABLED) {
            GenerationCoordinateProbe.origin("long", localBlockX, localBlockZ, blockX, blockZ);
        }
        return withGenerationOrigin(localBlockX, localBlockZ, BigInteger.valueOf(blockX), BigInteger.valueOf(blockZ), task);
    }

    public static <T> T withGenerationOrigin(int localBlockX, int localBlockZ, BigInteger blockX, BigInteger blockZ,
            Supplier<T> task) {
        if (GenerationCoordinateProbe.ENABLED) {
            GenerationCoordinateProbe.origin("BigInteger", localBlockX, localBlockZ, blockX, blockZ);
        }
        GenerationOrigin previous = GENERATION_ORIGIN.get();
        GENERATION_ORIGIN.set(new GenerationOrigin(localBlockX, localBlockZ, blockX, blockZ, false));
        try {
            return task.get();
        } finally {
            if (previous == null) {
                clearGenerationOrigin();
            } else {
                GENERATION_ORIGIN.set(previous);
            }
        }
    }

    public static <T> T withGenerationFrame(FrameCoordinates frame, ChunkPos local, Supplier<T> task) {
        return withGenerationFrame(frame, local, task, false);
    }

    public static <T> T withGenerationFrame(FrameCoordinates frame, ChunkPos local, Supplier<T> task,
            boolean probeTerrain) {
        if (frame.sectionOrigin().x().signum() == 0 && frame.sectionOrigin().z().signum() == 0) {
            return task.get();
        }
        BigInteger chunkX = frame.absoluteChunkX(local.x());
        BigInteger chunkZ = frame.absoluteChunkZ(local.z());
        BigInteger x = chunkX.shiftLeft(SectionPos.SECTION_BITS);
        BigInteger z = chunkZ.shiftLeft(SectionPos.SECTION_BITS);
        int localX = local.getMinBlockX();
        int localZ = local.getMinBlockZ();
        if (probeTerrain) {
            return GenerationCoordinateProbe.terrain(chunkX, chunkZ, localX, localZ, x, z,
                    () -> withGenerationOrigin(localX, localZ, x, z, task));
        }
        return withGenerationOrigin(localX, localZ, x, z, task);
    }

    /** Scope for ShiftB, whose noise coordinates are (world Z, world X, 0). */
    public static void withShiftBVolume(Runnable task) {
        GenerationOrigin origin = GENERATION_ORIGIN.get();
        if (origin == null || origin.shiftBAxes()) {
            task.run();
            return;
        }
        GENERATION_ORIGIN.set(new GenerationOrigin(origin.localBlockX(), origin.localBlockZ(),
                origin.blockX(), origin.blockZ(), true));
        try {
            task.run();
        } finally {
            GENERATION_ORIGIN.set(origin);
        }
    }

    /** Clears the generation origin (end of {@code buildTerrain}). */
    public static void clearGenerationOrigin() {
        GENERATION_ORIGIN.remove();
    }

    /**
     * Noise sampler X: adds the current chunk's real origin to the wrapped int
     * coordinate. Identity when no origin is published (normal worlds, or the
     * P2 patch not active), so default generation stays bit-identical.
     */
    public static double samplerX(int v) {
        GenerationOrigin origin = GENERATION_ORIGIN.get();
        if (origin == null) {
            return (double) v;
        }
        // Keep the relative offset in the density stack's wrapped int domain.
        BigInteger base = origin.shiftBAxes() ? origin.blockZ() : origin.blockX();
        int offset = v - (origin.shiftBAxes() ? origin.localBlockZ() : origin.localBlockX());
        double value = samplerCoordinate(base, offset);
        return GenerationCoordinateProbe.ENABLED
                ? GenerationCoordinateProbe.projection(origin.shiftBAxes() ? "X(ShiftB/world Z)" : "X",
                        v, base, offset, value)
                : value;
    }

    /** Y is a horizontal coordinate only inside the permuted ShiftB volume. */
    public static double samplerY(int v) {
        GenerationOrigin origin = GENERATION_ORIGIN.get();
        return origin != null && origin.shiftBAxes() ? samplerCoordinate(origin.blockX(), v - origin.localBlockX()) : v;
    }

    private static final ThreadLocal<BigInteger> CWG_BLOCK_Y = new ThreadLocal<>();

    public static <T> T withCwgSectionY(BigInteger sectionY, Supplier<T> task) {
        BigInteger previous = CWG_BLOCK_Y.get();
        CWG_BLOCK_Y.set(sectionY.shiftLeft(SectionPos.SECTION_BITS));
        try {
            return task.get();
        } finally {
            if (previous == null) {
                CWG_BLOCK_Y.remove();
            } else {
                CWG_BLOCK_Y.set(previous);
            }
        }
    }

    public static double cwgSamplerY(int localY) {
        BigInteger origin = CWG_BLOCK_Y.get();
        return origin == null ? localY : samplerCoordinate(origin, localY);
    }

    /** Exact CWG absolute Y; same source as {@link #cwgSamplerY(int)} without the double round trip. */
    public static BigInteger exactCwgY(int localY) {
        BigInteger origin = CWG_BLOCK_Y.get();
        return origin == null ? BigInteger.valueOf(localY) : origin.add(BigInteger.valueOf(localY));
    }

    /** Noise sampler Z; see {@link #samplerX(int)}. */
    public static double samplerZ(int v) {
        GenerationOrigin origin = GENERATION_ORIGIN.get();
        if (origin == null || origin.shiftBAxes()) {
            return (double) v;
        }
        int offset = v - origin.localBlockZ();
        double value = samplerCoordinate(origin.blockZ(), offset);
        return GenerationCoordinateProbe.ENABLED
                ? GenerationCoordinateProbe.projection("Z", v, origin.blockZ(), offset, value) : value;
    }

    /** Absolute low words for vanilla's packed point-sample cache. */
    public static int samplerIntX(int local) {
        GenerationOrigin origin = GENERATION_ORIGIN.get();
        return origin == null ? local : origin.blockX().intValue() + (local - origin.localBlockX());
    }

    public static int samplerIntZ(int local) {
        GenerationOrigin origin = GENERATION_ORIGIN.get();
        return origin == null ? local : origin.blockZ().intValue() + (local - origin.localBlockZ());
    }

    public static BigInteger samplerBlockX(int local) {
        GenerationOrigin origin = GENERATION_ORIGIN.get();
        return origin == null ? BigInteger.valueOf(local)
                : origin.blockX().add(BigInteger.valueOf((long) local - origin.localBlockX()));
    }

    public static BigInteger samplerBlockZ(int local) {
        GenerationOrigin origin = GENERATION_ORIGIN.get();
        return origin == null ? BigInteger.valueOf(local)
                : origin.blockZ().add(BigInteger.valueOf((long) local - origin.localBlockZ()));
    }

    public static BigInteger exactSamplerX(int local) {
        GenerationOrigin origin = GENERATION_ORIGIN.get();
        if (origin == null) {
            return BigInteger.valueOf(local);
        }
        return origin.shiftBAxes()
                ? origin.blockZ().add(BigInteger.valueOf(local - origin.localBlockZ()))
                : origin.blockX().add(BigInteger.valueOf(local - origin.localBlockX()));
    }

    public static BigInteger exactSamplerY(int local) {
        GenerationOrigin origin = GENERATION_ORIGIN.get();
        return origin != null && origin.shiftBAxes()
                ? origin.blockX().add(BigInteger.valueOf(local - origin.localBlockX())) : BigInteger.valueOf(local);
    }

    public static BigInteger exactSamplerZ(int local) {
        GenerationOrigin origin = GENERATION_ORIGIN.get();
        return origin == null || origin.shiftBAxes() ? BigInteger.valueOf(local)
                : origin.blockZ().add(BigInteger.valueOf(local - origin.localBlockZ()));
    }

    /** Samples a decoded absolute point while existing density volumes still use the chunk frame. */
    public static <T> T withAbsolutePointSampling(Supplier<T> task) {
        GenerationOrigin previous = POINT_VOLUME_ORIGIN.get();
        POINT_VOLUME_ORIGIN.set(GENERATION_ORIGIN.get());
        try {
            return withGenerationOrigin(0, 0, 0, 0, task);
        } finally {
            if (previous == null) {
                POINT_VOLUME_ORIGIN.remove();
            } else {
                POINT_VOLUME_ORIGIN.set(previous);
            }
        }
    }

    public static int pointToVolumeX(int x) {
        GenerationOrigin origin = POINT_VOLUME_ORIGIN.get();
        return origin == null ? x : origin.localBlockX() + (x - origin.blockX().intValue());
    }

    public static int pointToVolumeZ(int z) {
        GenerationOrigin origin = POINT_VOLUME_ORIGIN.get();
        return origin == null ? z : origin.localBlockZ() + (z - origin.blockZ().intValue());
    }

    private static double samplerCoordinate(BigInteger block, int offset) {
        // Convert the exact absolute coordinate once, rounding to nearest with ties to even.
        if (block.bitLength() <= 62) {
            // A signed 63-bit origin plus an int fits in a long without allocation.
            return (double) (block.longValueExact() + offset);
        }
        return block.add(BigInteger.valueOf(offset)).doubleValue();
    }

    /** Collision-domain X: identity. */
    public static double collisionX(int v) {
        return (double) v;
    }

    /** Collision-domain Z: identity. */
    public static double collisionZ(int v) {
        return (double) v;
    }

    /** F3 display X: identity. */
    public static double displayX(double local) {
        return local;
    }

    /** F3 display Z: identity. */
    public static double displayZ(double local) {
        return local;
    }

    /** Chunk coordinate normalization: identity. */
    public static int chunkNorm(int chunk) {
        return chunk;
    }

    /** Real block X as double: identity. */
    public static double realBlockX(int local) {
        return (double) local;
    }

    /** Real block Z as double: identity. */
    public static double realBlockZ(int local) {
        return (double) local;
    }

    /** Exact real block X: identity. */
    public static BigInteger realBlockBigX(long local) {
        return BigInteger.valueOf(local);
    }

    /** Exact real block Z: identity. */
    public static BigInteger realBlockBigZ(long local) {
        return BigInteger.valueOf(local);
    }

    /** The epoch was retired; kept so legacy call sites stay inert. */
    public static boolean isEpochActive() {
        return false;
    }

    /** Retired: always 0. */
    public static double epochBlockX() {
        return 0.0;
    }

    /** Retired: always 0. */
    public static double epochBlockZ() {
        return 0.0;
    }

    /** Retired: always 0. */
    public static BigInteger epochBigX() {
        return BigInteger.ZERO;
    }

    /** Retired: always 0. */
    public static BigInteger epochBigZ() {
        return BigInteger.ZERO;
    }
}
