package com.farlands.g1.window;

import java.math.BigInteger;

/** Exact absolute X/Z identity, in chunk columns. */
public record WideColumnKey(BigInteger x, BigInteger z) {
    public boolean fitsInt() {
        return x.bitLength() <= 31 && z.bitLength() <= 31;
    }
}
