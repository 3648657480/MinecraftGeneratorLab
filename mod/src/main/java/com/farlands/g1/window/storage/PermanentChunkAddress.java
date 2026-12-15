package com.farlands.g1.window.storage;

import com.farlands.g1.window.MovingOrigin.Address;
import com.scalarwide.mc.WideChunkPos;
import java.math.BigInteger;

/** Converts a window-local chunk to its permanent storage identity. */
public final class PermanentChunkAddress {
    private PermanentChunkAddress() {}

    public static WideChunkPos fromLocal(Address origin, BigInteger localChunkX, BigInteger localChunkZ) {
        BigInteger x = origin.x().add(localChunkX);
        BigInteger z = origin.z().add(localChunkZ);
        try {
            return WideChunkPos.of(x, z);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(
                "Permanent chunk outside signed 1024-bit range: x=" + x + ", z=" + z, e);
        }
    }
}
