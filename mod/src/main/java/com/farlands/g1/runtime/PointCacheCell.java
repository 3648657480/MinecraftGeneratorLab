package com.farlands.g1.runtime;

public interface PointCacheCell {
    long farlands$packedKey();
    void farlands$packedKey(long key);
    GenerationCachePoint farlands$wideKey();
    void farlands$wideKey(GenerationCachePoint key);
}
