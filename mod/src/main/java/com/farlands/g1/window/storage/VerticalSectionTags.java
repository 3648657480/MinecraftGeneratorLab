package com.farlands.g1.window.storage;

import com.farlands.g1.window.FrameCoordinates;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.HashSet;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.LevelHeightAccessor;

/** A write replaces only the sections visible to the producer. */
public final class VerticalSectionTags {
    private static final String MIN = "farlands:write_min_y";
    private static final String MAX = "farlands:write_max_y";
    private static final String EXTENDED = "farlands:vertical_sections";

    private VerticalSectionTags() {}

    public static CompoundTag mark(CompoundTag tag, FrameCoordinates frame, LevelHeightAccessor height) {
        if (height.getHeight() != 384) return tag;
        FramePositionTags.writeInteger(tag, MIN, frame.absoluteSectionY(height.getMinSectionY()), true);
        FramePositionTags.writeInteger(tag, MAX, frame.absoluteSectionY(height.getMaxSectionY()).add(BigInteger.ONE), true);
        if (frame.sectionOrigin().y().signum() != 0) tag.putBoolean(EXTENDED, true);
        return tag;
    }

    public static boolean needsMerge(CompoundTag tag) {
        return tag != null && tag.contains(MIN);
    }

    public static CompoundTag merge(CompoundTag previous, CompoundTag next, boolean poi) {
        if (!needsMerge(next)) return next;
        BigInteger min = FramePositionTags.readInteger(next, MIN).orElseThrow();
        BigInteger max = FramePositionTags.readInteger(next, MAX).orElseThrow();
        next.remove(MIN);
        next.remove(MAX);
        if (previous == null || (!previous.contains(EXTENDED) && !next.contains(EXTENDED))) return next;
        next.putBoolean(EXTENDED, true);
        if (poi) {
            var entries = next.getCompound("Sections").orElseGet(CompoundTag::new);
            var saved = previous.getCompoundOrEmpty("Sections");
            for (String y : saved.keySet()) {
                if (!contains(new BigInteger(y), min, max)) entries.put(y, saved.get(y));
            }
            next.put("Sections", entries);
        } else {
            var entries = next.getList("Entities").orElseGet(ListTag::new);
            var activeIds = new HashSet<UUID>();
            entries.compoundStream().forEach(entry -> entry.read("UUID", UUIDUtil.CODEC).ifPresent(activeIds::add));
            previous.getListOrEmpty("Entities").compoundStream()
                    .filter(entry -> !contains(entitySection(entry), min, max))
                    .filter(entry -> entry.read("UUID", UUIDUtil.CODEC).filter(activeIds::contains).isEmpty())
                    .forEach(entries::add);
            next.put("Entities", entries);
        }
        return next;
    }

    public static CompoundTag loadEntities(CompoundTag source, FrameCoordinates frame, LevelHeightAccessor height) {
        if (frame.sectionOrigin().y().signum() == 0 && !source.contains(EXTENDED)) return source;
        var min = frame.absoluteSectionY(height.getMinSectionY());
        var max = frame.absoluteSectionY(height.getMaxSectionY()).add(BigInteger.ONE);
        var tag = source.copy();
        tag.getListOrEmpty("Entities").removeIf(entry -> !contains(entitySection((CompoundTag) entry), min, max));
        return tag;
    }

    private static BigInteger entitySection(CompoundTag tag) {
        var y = FrameEntityPositions.readAbsoluteY(tag).orElseThrow();
        return y.setScale(0, RoundingMode.FLOOR).toBigIntegerExact().shiftRight(4);
    }

    private static boolean contains(BigInteger y, BigInteger min, BigInteger max) {
        return y.compareTo(min) >= 0 && y.compareTo(max) < 0;
    }
}
