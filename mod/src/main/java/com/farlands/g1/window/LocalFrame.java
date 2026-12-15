package com.farlands.g1.window;

import com.farlands.g1.window.MovingOrigin.Address;

import java.math.BigInteger;
import java.util.Objects;

/** Immutable coordinate frame with a section-aligned origin. */
public final class LocalFrame {
    private final Address origin;
    private final BigInteger blockOriginX;
    private final BigInteger blockOriginY;
    private final BigInteger blockOriginZ;

    public LocalFrame(Address origin) {
        this.origin = Objects.requireNonNull(origin);
        blockOriginX = origin.x().shiftLeft(4);
        blockOriginY = origin.y().shiftLeft(4);
        blockOriginZ = origin.z().shiftLeft(4);
    }

    /** Converts local X in blocks to absolute X in blocks. */
    public BigInteger blockXFromLocal(int localBlock) {
        return toAbsolute(localBlock, blockOriginX);
    }

    /** Converts absolute X in blocks to local X in blocks. */
    public int localBlockX(BigInteger absoluteBlock) {
        return toLocal(absoluteBlock, blockOriginX, "block X");
    }

    /** Converts local Y in blocks to absolute Y. */
    public BigInteger blockYFromLocal(int localBlock) {
        return toAbsolute(localBlock, blockOriginY);
    }

    /** Converts absolute Y in blocks to local Y. */
    public int localBlockY(BigInteger absoluteBlock) {
        return toLocal(absoluteBlock, blockOriginY, "block Y");
    }

    /** Converts local Z in blocks to absolute Z in blocks. */
    public BigInteger blockZFromLocal(int localBlock) {
        return toAbsolute(localBlock, blockOriginZ);
    }

    /** Converts absolute Z in blocks to local Z in blocks. */
    public int localBlockZ(BigInteger absoluteBlock) {
        return toLocal(absoluteBlock, blockOriginZ, "block Z");
    }

    /** Converts local X in chunks to absolute X in chunks. */
    public BigInteger chunkFromLocal(int localChunk) {
        return toAbsolute(localChunk, origin.x());
    }

    /** Converts absolute X in chunks to local X in chunks. */
    public int localChunk(BigInteger absoluteChunk) {
        return toLocal(absoluteChunk, origin.x(), "chunk X");
    }

    /** Converts local X in sections to absolute X in sections. */
    public BigInteger sectionFromLocal(int localSection) {
        return toAbsolute(localSection, origin.x());
    }

    /** Converts absolute X in sections to local X in sections. */
    public int localSection(BigInteger absoluteSection) {
        return toLocal(absoluteSection, origin.x(), "section X");
    }

    /** Returns a new frame with the given absolute origin in sections. */
    public LocalFrame withOrigin(Address newOrigin) {
        return new LocalFrame(newOrigin);
    }

    static BigInteger toAbsolute(int local, BigInteger offset) {
        return offset.add(BigInteger.valueOf(local));
    }

    /** Explicit boundary for callers that require a signed long. */
    public static long absoluteNarrow(BigInteger absolute, String coordinate) {
        if (absolute.bitLength() > 63) {
            throw new ArithmeticException(coordinate + ": absolute=" + absolute + " is outside long range");
        }
        return absolute.longValueExact();
    }

    /** Explicit boundary for vanilla APIs that require a signed int. */
    public static int absoluteIntNarrow(BigInteger absolute, String coordinate) {
        if (absolute.bitLength() > 31) {
            throw new ArithmeticException(coordinate + ": absolute=" + absolute + " is outside int range");
        }
        return absolute.intValueExact();
    }

    static int toLocal(BigInteger absolute, BigInteger offset, String coordinate) {
        BigInteger local = absolute.subtract(offset);
        if (local.bitLength() > 31) {
            throw new ArithmeticException(coordinate + ": absolute=" + absolute + ", origin=" + offset
                    + ", local=" + local + " is outside int range");
        }
        return local.intValueExact();
    }
}
