package com.farlands.g1.window;

import com.farlands.g1.window.MovingOrigin.Address;
import com.mojang.logging.LogUtils;
import java.math.BigInteger;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.server.level.ServerLevel;
import org.slf4j.Logger;

/** Immutable coordinate conversion for one snapshot of a level's runtime chunk frame. */
public final class FrameCoordinates {
    public interface Access {
        FrameCoordinates farlands$runtimeFrame();
    }

    public record AbsoluteChunk(BigInteger x, BigInteger z) {
        public AbsoluteChunk(int x, int z) {
            this(BigInteger.valueOf(x), BigInteger.valueOf(z));
        }
    }

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final AtomicLong CONVERSIONS = new AtomicLong();
    private static final int SAMPLE_INTERVAL = 1000;
    public static final FrameCoordinates IDENTITY =
            new FrameCoordinates(new Address(BigInteger.ZERO, BigInteger.ZERO, BigInteger.ZERO));

    private final Address sectionOrigin;
    private final LocalFrame blocks;
    private final BigInteger originX;
    private final BigInteger originZ;

    public FrameCoordinates(Address sectionOrigin) {
        // A horizontal section and a chunk column use the same X/Z units.
        this.sectionOrigin = sectionOrigin;
        blocks = new LocalFrame(sectionOrigin);
        originX = sectionOrigin.x();
        originZ = sectionOrigin.z();
    }

    public static FrameCoordinates of(ServerLevel level) {
        FrameCoordinates frame = ((Access) level).farlands$runtimeFrame();
        return frame == null ? IDENTITY : frame;
    }

    public Address sectionOrigin() {
        return sectionOrigin;
    }

    public LocalFrame blocks() {
        return blocks;
    }

    public boolean isIdentity() {
        return originX.signum() == 0 && sectionOrigin.y().signum() == 0 && originZ.signum() == 0;
    }

    public AbsoluteChunk absoluteChunk(int localChunkX, int localChunkZ) {
        return new AbsoluteChunk(absoluteChunkX(localChunkX), absoluteChunkZ(localChunkZ));
    }

    public BigInteger absoluteChunkX(int localChunkX) {
        return absolute(localChunkX, originX, "chunk X");
    }

    public BigInteger absoluteSectionY(int localSectionY) {
        return absolute(localSectionY, sectionOrigin.y(), "section Y");
    }

    public int localSectionY(BigInteger absoluteSectionY) {
        return local(absoluteSectionY, sectionOrigin.y(), "section Y");
    }

    public BigInteger absoluteChunkZ(int localChunkZ) {
        return absolute(localChunkZ, originZ, "chunk Z");
    }

    public int localChunkX(BigInteger absoluteChunkX) {
        return local(absoluteChunkX, originX, "chunk X");
    }

    public int localChunkZ(BigInteger absoluteChunkZ) {
        return local(absoluteChunkZ, originZ, "chunk Z");
    }

    private static BigInteger absolute(int local, BigInteger origin, String axis) {
        BigInteger absolute = LocalFrame.toAbsolute(local, origin);
        if (FrameDiagnostics.ADAPTER) {
            long count = CONVERSIONS.incrementAndGet();
            if (count % SAMPLE_INTERVAL != 0) {
                return absolute;
            }
            int roundTrip = LocalFrame.toLocal(absolute, origin, axis);
            checkRoundTrip(roundTrip == local, axis, origin, local, absolute, roundTrip);
            LOGGER.info("[Frame] adapter ok n={}", count);
        }
        return absolute;
    }

    private static int local(BigInteger absolute, BigInteger origin, String axis) {
        int local = LocalFrame.toLocal(absolute, origin, axis);
        if (FrameDiagnostics.ADAPTER) {
            long count = CONVERSIONS.incrementAndGet();
            if (count % SAMPLE_INTERVAL != 0) {
                return local;
            }
            BigInteger roundTrip = LocalFrame.toAbsolute(local, origin);
            checkRoundTrip(roundTrip.equals(absolute), axis, origin, local, absolute, roundTrip);
            LOGGER.info("[Frame] adapter ok n={}", count);
        }
        return local;
    }

    private static void checkRoundTrip(boolean matches, String axis, BigInteger origin, int local,
            BigInteger absolute, Object roundTrip) {
        if (!matches) {
            throw new IllegalStateException("[Frame] adapter mismatch axis=" + axis + ", origin=" + origin
                    + ", local=" + local + ", absolute=" + absolute + ", roundTrip=" + roundTrip);
        }
    }
}
