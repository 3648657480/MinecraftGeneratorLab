package com.farlands.g1.window.storage;

import com.farlands.g1.window.FrameCoordinates;
import java.math.BigInteger;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.LevelHeightAccessor;

/** Absolute section identities in the column, with a local projection for the vanilla codec. */
public final class VerticalChunkTags {
    private static final String HEIGHT = "farlands:window_sections";
    private static final String WINDOW_DATA = "farlands:window_data";
    private static final String OFFSETS = "farlands:post_processing";
    private static final String[] COLUMN_DATA = {"structures", "blending_data", "below_zero_retrogen", "UpgradeData"};
    private static final String ARCHIVE = "farlands:outside_window";
    private static final String[] POSITIONED = {"block_ticks", "fluid_ticks", "block_entities"};

    private VerticalChunkTags() {}

    public static CompoundTag save(CompoundTag tag, FrameCoordinates frame, int sectionCount) {
        if (frame.sectionOrigin().y().signum() == 0) return tag;
        tag.putInt(HEIGHT, sectionCount);
        FramePositionTags.writeInteger(tag, "yPos",
                frame.absoluteSectionY(tag.getIntOr("yPos", 0)), true);
        for (var section : tag.getListOrEmpty("sections").compoundStream().toList()) {
            FramePositionTags.writeInteger(section, "Y", frame.absoluteSectionY(section.getIntOr("Y", 0)), true);
        }
        return tag;
    }

    public static CompoundTag merge(CompoundTag previous, CompoundTag next) {
        if (previous == null || next == null || (!previous.contains(HEIGHT) && !next.contains(HEIGHT))) {
            return next;
        }
        if (!previous.contains(HEIGHT) && previous.getIntOr("DataVersion", -1) != next.getIntOr("DataVersion", -2)) {
            throw new IllegalStateException("Upgrade the original column before storing a vertical window");
        }
        BigInteger min = minimum(next);
        BigInteger max = min.add(BigInteger.valueOf(next.getIntOr(HEIGHT, 24)));
        var archive = new CompoundTag();
        retain(previous, archive, min, max);
        retain(previous.getCompoundOrEmpty(ARCHIVE), archive, min, max);
        var windows = previous.getCompoundOrEmpty(WINDOW_DATA);
        var previousMin = minimum(previous);
        if (!previousMin.equals(min)) {
            var metadata = new CompoundTag();
            for (String key : COLUMN_DATA) {
                if (previous.contains(key)) metadata.put(key, previous.get(key));
            }
            windows.put(previousMin.toString(), metadata);
        }
        windows.remove(min.toString());
        next.put(WINDOW_DATA, windows);
        var offsets = previous.getCompoundOrEmpty(OFFSETS);
        for (int index = 0; index < previous.getListOrEmpty("PostProcessing").size(); index++) {
            var y = previousMin.add(BigInteger.valueOf(index));
            offsets.put(y.toString(), previous.getListOrEmpty("PostProcessing").get(index));
        }
        for (String y : java.util.List.copyOf(offsets.keySet())) {
            if (inRange(new BigInteger(y), min, max)) offsets.remove(y);
        }
        next.put(OFFSETS, offsets);
        next.put(ARCHIVE, archive);
        next.putInt(HEIGHT, next.getIntOr(HEIGHT, 24));
        return next;
    }

    private static void retain(CompoundTag source, CompoundTag target, BigInteger min, BigInteger max) {
        for (String key : new String[]{"sections", "block_ticks", "fluid_ticks", "block_entities"}) {
            var retained = target.getList(key).orElseGet(ListTag::new);
            source.getListOrEmpty(key).compoundStream()
                    .filter(entry -> !key.equals("sections") || entry.contains("block_states"))
                    .filter(entry -> !inRange(sectionY(key, entry), min, max)).forEach(retained::add);
            target.put(key, retained);
        }
    }

    public static CompoundTag load(CompoundTag source, FrameCoordinates frame, LevelHeightAccessor height) {
        if (!source.contains(HEIGHT) && frame.sectionOrigin().y().signum() == 0) return source;
        BigInteger min = frame.absoluteSectionY(height.getMinSectionY());
        BigInteger max = min.add(BigInteger.valueOf(height.getSectionsCount()));
        boolean sameWindow = minimum(source).equals(min);
        CompoundTag tag = source.copy();
        CompoundTag archive = tag.getCompoundOrEmpty(ARCHIVE);
        tag.remove(ARCHIVE);
        tag.remove(HEIGHT);
        var windows = tag.getCompoundOrEmpty(WINDOW_DATA);
        var offsets = tag.getCompoundOrEmpty(OFFSETS);
        tag.remove(WINDOW_DATA);
        tag.remove(OFFSETS);
        tag.putInt("yPos", height.getMinSectionY());
        var sections = new ListTag();
        projectSections(tag, sections, frame, min, max, sameWindow);
        if (!sameWindow) projectSections(archive, sections, frame, min, max, false);
        tag.put("sections", sections);
        for (String key : POSITIONED) {
            var entries = new ListTag();
            appendInRange(tag, entries, key, min, max);
            appendInRange(archive, entries, key, min, max);
            tag.put(key, entries);
        }
        if (!sameWindow) {
            tag.remove("Heightmaps");
            tag.remove("isLightOn");
            tag.remove("entities");
            var metadata = windows.getCompoundOrEmpty(min.toString());
            for (String key : COLUMN_DATA) {
                tag.remove(key);
                if (metadata.contains(key)) tag.put(key, metadata.get(key));
            }
            var originalOffsets = source.getListOrEmpty("PostProcessing");
            var projectedOffsets = new ListTag();
            var sourceMin = minimum(source);
            for (int index = 0; index < height.getSectionsCount(); index++) {
                var y = min.add(BigInteger.valueOf(index));
                var previousIndex = y.subtract(sourceMin);
                if (previousIndex.signum() >= 0 && previousIndex.compareTo(BigInteger.valueOf(originalOffsets.size())) < 0) {
                    projectedOffsets.add(originalOffsets.get(previousIndex.intValueExact()));
                } else {
                    projectedOffsets.add(offsets.getListOrEmpty(y.toString()));
                }
            }
            tag.put("PostProcessing", projectedOffsets);
        }
        return tag;
    }

    private static void projectSections(CompoundTag source, ListTag sections, FrameCoordinates frame,
            BigInteger min, BigInteger max, boolean keepLight) {
        source.getListOrEmpty("sections").compoundStream().forEach(section -> {
            BigInteger y = sectionY("sections", section);
            if (!inRange(y, keepLight ? min.subtract(BigInteger.ONE) : min,
                    keepLight ? max.add(BigInteger.ONE) : max)) return;
            section.putByte("Y", (byte) frame.localSectionY(y));
            if (!keepLight) {
                section.remove("BlockLight");
                section.remove("SkyLight");
            }
            sections.add(section);
        });
    }

    private static void appendInRange(CompoundTag source, ListTag destination, String key,
            BigInteger min, BigInteger max) {
        source.getListOrEmpty(key).compoundStream().filter(entry -> inRange(sectionY(key, entry), min, max))
                .forEach(destination::add);
    }

    private static BigInteger minimum(CompoundTag tag) {
        return FramePositionTags.readInteger(tag, "yPos").orElse(BigInteger.ZERO);
    }

    private static BigInteger sectionY(String key, CompoundTag entry) {
        if (key.equals("sections")) return FramePositionTags.readInteger(entry, "Y").orElseThrow();
        return FramePositionTags.readInteger(entry, "y").orElseThrow().shiftRight(4);
    }

    private static boolean inRange(BigInteger y, BigInteger min, BigInteger max) {
        return y.compareTo(min) >= 0 && y.compareTo(max) < 0;
    }
}
