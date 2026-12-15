package com.farlands.g1.window;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Carries the wide references with the vanilla set through proto-to-level promotion.
 * Primitive operations address the packed subset; lookup and NBT read the wide subset explicitly.
 */
public final class StructureColumnReferences extends LongOpenHashSet {
    private final Set<WideColumnKey> wide = ConcurrentHashMap.newKeySet();

    private StructureColumnReferences(LongSet packed) {
        super(packed);
    }

    public static StructureColumnReferences withWide(LongSet packed, WideColumnKey key) {
        var refs = packed instanceof StructureColumnReferences existing ? existing
                : new StructureColumnReferences(packed == null ? LongSet.of() : packed);
        refs.wide.add(key);
        return refs;
    }

    public Set<WideColumnKey> wideColumns() {
        return Collections.unmodifiableSet(wide);
    }
}
