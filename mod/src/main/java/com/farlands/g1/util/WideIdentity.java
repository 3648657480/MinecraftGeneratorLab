package com.farlands.g1.util;

import com.scalarwide.mc.integer.WideChunkPos;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.world.level.ChunkPos;

/**
 * Runtime bridge to the 2560-bit identity added by the bytecode patch set
 * ({@code ChunkPos.widePos()}, gated by {@code -Dfarlands.wide2560}).
 *
 * <p>The mod must compile whether or not that patch is installed (the default
 * patch set does not include it), so the method is looked up reflectively once
 * instead of being referenced directly. Callers must check
 * {@link #available()} before use.</p>
 */
public final class WideIdentity {

    private static final MethodHandle WIDE_POS = lookup();
    private static final MethodHandle CHUNK_POS_LONGS = lookupCtor();

    private static final MethodHandle CHUNK_X_LONG = lookupLong("xLong");
    private static final MethodHandle CHUNK_Z_LONG = lookupLong("zLong");

    private WideIdentity() {
    }

    private static MethodHandle lookup() {
        try {
            return MethodHandles.lookup().findVirtual(ChunkPos.class, "widePos",
                MethodType.methodType(WideChunkPos.class));
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    private static MethodHandle lookupCtor() {
        try {
            return MethodHandles.lookup().findConstructor(ChunkPos.class,
                MethodType.methodType(void.class, long.class, long.class));
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    private static MethodHandle lookupLong(String name) {
        try {
            return MethodHandles.lookup().findVirtual(ChunkPos.class, name, MethodType.methodType(long.class));
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    /** Exact long identity on either fork, with the vanilla int view as fallback. */
    public static long chunkX(ChunkPos pos) {
        return available() ? widePos(pos).x().toBigInteger().longValueExact()
                : chunkCoordinate(CHUNK_X_LONG, pos, pos.x());
    }

    public static long chunkZ(ChunkPos pos) {
        return available() ? widePos(pos).z().toBigInteger().longValueExact()
                : chunkCoordinate(CHUNK_Z_LONG, pos, pos.z());
    }

    private static long chunkCoordinate(MethodHandle accessor, ChunkPos pos, int vanilla) {
        if (accessor == null) {
            return vanilla;
        }
        try {
            return (long) accessor.invokeExact(pos);
        } catch (Throwable e) {
            throw new IllegalStateException("Cannot read ChunkPos long coordinate", e);
        }
    }

    /** True when the running jar carries the wide2560 identity patch. */
    public static boolean available() {
        return WIDE_POS != null;
    }

    /**
     * Builds a {@code ChunkPos} from wide chunk coordinates. Requires the wide
     * patch ({@code ChunkPos(long,long)} constructor).
     */
    public static ChunkPos chunkPos(long x, long z) {
        MethodHandle ctor = CHUNK_POS_LONGS;
        if (ctor == null) {
            throw new IllegalStateException(
                "ChunkPos(long,long) missing: the jar was patched without -Dfarlands.wide");
        }
        try {
            return (ChunkPos) ctor.invoke(x, z);
        } catch (Throwable t) {
            throw new IllegalStateException("ChunkPos(long,long) failed", t);
        }
    }

    /** The 1024-bit chunk identity; throws if the patch set is absent. */
    public static WideChunkPos widePos(ChunkPos pos) {
        MethodHandle handle = WIDE_POS;
        if (handle == null) {
            throw new IllegalStateException(
                "ChunkPos.widePos() missing: the jar was patched without -Dfarlands.wide2560");
        }
        try {
            return (WideChunkPos) handle.invoke(pos);
        } catch (Throwable t) {
            throw new IllegalStateException("ChunkPos.widePos() failed", t);
        }
    }
}
