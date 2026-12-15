package com.farlands.g1.runtime;

import com.farlands.g1.window.FrameCoordinates;
import java.math.BigInteger;
import java.util.function.Supplier;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.level.levelgen.WorldgenRandom;

/** Coordinate-derived randomness within one generation task. */
public final class FarRandom {
    private static final ThreadLocal<FrameCoordinates> FRAME = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> AQUIFER_GRID = new ThreadLocal<>();

    private FarRandom() {
    }

    public static <T> T inFrame(FrameCoordinates frame, Supplier<T> task) {
        FrameCoordinates previous = FRAME.get();
        FRAME.set(frame);
        try {
            return task.get();
        } finally {
            if (previous == null) {
                FRAME.remove();
            } else {
                FRAME.set(previous);
            }
        }
    }

    public static boolean generationActive() {
        return FRAME.get() != null;
    }

    public static FrameCoordinates frame() {
        FrameCoordinates frame = FRAME.get();
        return frame == null ? FrameCoordinates.IDENTITY : frame;
    }

    public static boolean rebased(FrameCoordinates frame) {
        return frame.sectionOrigin().x().signum() != 0 || frame.sectionOrigin().z().signum() != 0;
    }

    public static long decorationSeed(WorldgenRandom random, long seed, BigInteger x, BigInteger z) {
        random.setSeed(seed);
        long scaleX = random.nextLong() | 1L;
        long scaleZ = random.nextLong() | 1L;
        long result = (seedCoordinate(x) * scaleX + seedCoordinate(z) * scaleZ) ^ seed;
        random.setSeed(result);
        return result;
    }

    public static void largeFeatureSeed(WorldgenRandom random, long seed, BigInteger x, BigInteger z) {
        random.setSeed(seed);
        long scaleX = random.nextLong();
        long scaleZ = random.nextLong();
        random.setSeed(seedCoordinate(x) * scaleX ^ seedCoordinate(z) * scaleZ ^ seed);
    }

    public static long saltedSeed(long seed, BigInteger x, BigInteger z, int salt) {
        return seedCoordinate(x) * 341873128712L + seedCoordinate(z) * 132897987541L + seed + salt;
    }

    public static long blockSeed(int x, int y, int z) {
        FrameCoordinates frame = frame();
        if (!rebased(frame)) {
            return Mth.getSeed(x, y, z);
        }
        if (AQUIFER_GRID.get() != null) {
            // The horizontal aquifer grid has one cell per section. Y stays in vanilla's grid.
            return positionSeed(frame.absoluteChunkX(x), y, frame.absoluteChunkZ(z));
        }
        return positionSeed(frame.blocks().blockXFromLocal(x), y, frame.blocks().blockZFromLocal(z));
    }

    public static RandomSource atAquiferGrid(PositionalRandomFactory factory, int x, int y, int z) {
        if (!rebased(frame())) {
            return factory.at(x, y, z);
        }
        AQUIFER_GRID.set(Boolean.TRUE);
        try {
            return factory.at(x, y, z);
        } finally {
            AQUIFER_GRID.remove();
        }
    }

    public static boolean fitsInt(BigInteger coordinate) {
        return coordinate.bitLength() <= 31;
    }

    private static long positionSeed(BigInteger x, int y, BigInteger z) {
        if (fitsInt(x) && fitsInt(z)) {
            return Mth.getSeed(x.intValue(), y, z.intValue());
        }
        return mix(seedCoordinate(x) * 3129871L ^ seedCoordinate(z) * 116129781L ^ y);
    }

    public static long seedCoordinate(BigInteger coordinate) {
        if (fitsInt(coordinate)) {
            return coordinate.intValue();
        }
        // Include every signed byte so coordinates with identical low words do not
        // systematically reuse a seed outside the vanilla int domain.
        long hash = 0xcbf29ce484222325L;
        for (byte part : coordinate.toByteArray()) {
            hash = (hash ^ Byte.toUnsignedInt(part)) * 0x100000001b3L;
        }
        return mix(hash);
    }

    private static long mix(long value) {
        value = (value ^ (value >>> 30)) * 0xbf58476d1ce4e5b9L;
        value = (value ^ (value >>> 27)) * 0x94d049bb133111ebL;
        return value ^ (value >>> 31);
    }
}
