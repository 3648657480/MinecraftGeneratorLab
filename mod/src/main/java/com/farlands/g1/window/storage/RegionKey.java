package com.farlands.g1.window.storage;

/** Exact region coordinate key (no digest truncation, no collision alias). */
public record RegionKey(long rx, long rz) {
}
