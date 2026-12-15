package com.farlands.g1.worldgen;

import java.util.BitSet;
import java.util.concurrent.atomic.AtomicLong;

/** Offline testgen probe. Mirrors the two BitSet operations used by OreFeature.doPlace. */
public final class OreBitSetVerification extends BitSet {
    private static final AtomicLong READS = new AtomicLong();
    private final BitSet reused;
    private final BitSet fresh;

    public OreBitSetVerification(BitSet reused, int bits) {
        this.reused = reused;
        this.fresh = new BitSet(bits);
    }

    @Override
    public boolean get(int index) {
        boolean actual = reused.get(index);
        boolean expected = fresh.get(index);
        if (actual != expected) {
            throw new IllegalStateException("Ore bitset mismatch at index " + index);
        }
        long reads = READS.incrementAndGet();
        if (reads % 100_000 == 0) {
            System.out.println("[OreBitsVerified] matchingReads=" + reads);
        }
        return actual;
    }

    @Override
    public void set(int index) {
        reused.set(index);
        fresh.set(index);
    }
}
