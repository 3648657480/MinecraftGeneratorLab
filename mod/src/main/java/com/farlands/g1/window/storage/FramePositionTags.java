package com.farlands.g1.window.storage;

import com.farlands.g1.window.FrameCoordinates;
import java.math.BigInteger;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;

/** Translates serialized block positions before codecs narrow them to int. */
public final class FramePositionTags {
    private FramePositionTags() {}

    public static CompoundTag chunk(CompoundTag source, FrameCoordinates frame, boolean save) {
        if (frame.isIdentity()) {
            return source;
        }
        CompoundTag tag = source.copy();
        readInteger(tag, "xPos").ifPresent(x -> writeInteger(tag, "xPos",
                save ? frame.absoluteChunkX(x.intValueExact()) : BigInteger.valueOf(frame.localChunkX(x)), true));
        readInteger(tag, "zPos").ifPresent(z -> writeInteger(tag, "zPos",
                save ? frame.absoluteChunkZ(z.intValueExact()) : BigInteger.valueOf(frame.localChunkZ(z)), true));
        for (String key : new String[]{"block_ticks", "fluid_ticks", "block_entities"}) {
            for (var element : tag.getListOrEmpty(key)) {
                if (element instanceof CompoundTag entry) {
                    blockPosition(entry, frame, save);
                    if (key.equals("block_entities")) {
                        blockEntityReferences(entry, frame, save);
                    }
                }
            }
        }
        FrameEntityPositions.entities(tag, "entities", frame, save);
        return tag;
    }

    public static CompoundTag blockEntity(CompoundTag source, FrameCoordinates frame, boolean save) {
        if (frame.isIdentity()) {
            return source;
        }
        CompoundTag tag = source.copy();
        blockPosition(tag, frame, save);
        blockEntityReferences(tag, frame, save);
        return tag;
    }

    private static void blockPosition(CompoundTag entry, FrameCoordinates frame, boolean save) {
        readInteger(entry, "x").ifPresent(x -> writeInteger(entry, "x",
                save ? frame.blocks().blockXFromLocal(x.intValueExact())
                        : BigInteger.valueOf(frame.blocks().localBlockX(x)), true));
        readInteger(entry, "y").ifPresent(y -> writeInteger(entry, "y",
                save ? frame.blocks().blockYFromLocal(y.intValueExact())
                        : BigInteger.valueOf(frame.blocks().localBlockY(y)), true));
        readInteger(entry, "z").ifPresent(z -> writeInteger(entry, "z",
                save ? frame.blocks().blockZFromLocal(z.intValueExact())
                        : BigInteger.valueOf(frame.blocks().localBlockZ(z)), true));
    }

    private static void blockEntityReferences(CompoundTag entry, FrameCoordinates frame, boolean save) {
        vector(entry, "exit_portal", frame, save);
        vector(entry, "flower_pos", frame, save);
        for (var element : entry.getListOrEmpty("bees")) {
            if (element instanceof CompoundTag bee) {
                bee.getCompound("entity_data").ifPresent(data -> hiveOccupant(data, frame, save));
            }
        }
        for (String list : new String[]{"errors", "cursors"}) {
            for (var element : entry.getListOrEmpty(list)) {
                if (element instanceof CompoundTag record) {
                    vector(record, "pos", frame, save);
                }
            }
        }
        entry.getCompound("listener").ifPresent(listener -> {
            listener.getCompound("event").ifPresent(event -> vibrationPosition(event, frame, save));
            listener.getCompound("selector").flatMap(selector -> selector.getCompound("event"))
                    .ifPresent(event -> vibrationPosition(event, frame, save));
        });
    }

    public static void hiveOccupant(CompoundTag entity, FrameCoordinates frame, boolean save) {
        if (frame.isIdentity()) {
            return;
        }
        vector(entity, "flower_pos", frame, save);
        vector(entity, "hive_pos", frame, save);
    }

    private static void vibrationPosition(CompoundTag event, FrameCoordinates frame, boolean save) {
        event.getList("pos").filter(pos -> pos.size() == 3).ifPresent(pos -> {
            double direction = save ? 1 : -1;
            pos.getDouble(0).ifPresent(x -> pos.set(0,
                    DoubleTag.valueOf(x + direction * frame.blocks().blockXFromLocal(0).doubleValue())));
            pos.getDouble(1).ifPresent(y -> pos.set(1,
                    DoubleTag.valueOf(y + direction * frame.blocks().blockYFromLocal(0).doubleValue())));
            pos.getDouble(2).ifPresent(z -> pos.set(2,
                    DoubleTag.valueOf(z + direction * frame.blocks().blockZFromLocal(0).doubleValue())));
        });
    }

    public static CompoundTag poi(CompoundTag source, FrameCoordinates frame, boolean save) {
        if (frame.isIdentity()) {
            return source;
        }
        CompoundTag tag = source.copy();
        CompoundTag sections = tag.getCompoundOrEmpty("Sections");
        var projected = new CompoundTag();
        for (String key : sections.keySet()) {
            BigInteger absolute = new BigInteger(key);
            BigInteger shifted = save ? frame.absoluteSectionY(absolute.intValueExact())
                    : absolute.subtract(frame.sectionOrigin().y());
            if (!save && shifted.bitLength() > 15) continue;
            var section = sections.getCompoundOrEmpty(key);
            for (var element : section.getListOrEmpty("Records")) {
                if (element instanceof CompoundTag entry) {
                    vector(entry, "pos", frame, save);
                }
            }
            projected.put(shifted.toString(), section);
        }
        tag.put("Sections", projected);
        return tag;
    }

    private static void vector(CompoundTag tag, String key, FrameCoordinates frame, boolean save) {
        BigInteger[] xyz = readVector(tag, key);
        if (xyz == null) {
            return;
        }
        var blocks = frame.blocks();
        BigInteger x = save ? blocks.blockXFromLocal(xyz[0].intValueExact())
                : BigInteger.valueOf(blocks.localBlockX(xyz[0]));
        BigInteger z = save ? blocks.blockZFromLocal(xyz[2].intValueExact())
                : BigInteger.valueOf(blocks.localBlockZ(xyz[2]));
        BigInteger y = save ? blocks.blockYFromLocal(xyz[1].intValueExact())
                : BigInteger.valueOf(blocks.localBlockY(xyz[1]));
        if (x.bitLength() <= 31 && y.bitLength() <= 31 && z.bitLength() <= 31) {
            tag.putIntArray(key, new int[]{x.intValueExact(), y.intValueExact(), z.intValueExact()});
        } else if (x.bitLength() <= 63 && y.bitLength() <= 63 && z.bitLength() <= 63) {
            tag.putLongArray(key, new long[]{x.longValueExact(), y.longValueExact(), z.longValueExact()});
        } else {
            var wide = new CompoundTag();
            writeInteger(wide, "x", x, true);
            writeInteger(wide, "y", y, true);
            writeInteger(wide, "z", z, true);
            tag.put(key, wide);
        }
    }

    private static BigInteger[] readVector(CompoundTag tag, String key) {
        var wide = tag.getCompound(key).orElse(null);
        if (wide != null) {
            return new BigInteger[]{readInteger(wide, "x").orElseThrow(),
                    readInteger(wide, "y").orElseThrow(), readInteger(wide, "z").orElseThrow()};
        }
        long[] longs = tag.getLongArray(key).orElse(null);
        if (longs != null && longs.length == 3) {
            return new BigInteger[]{BigInteger.valueOf(longs[0]), BigInteger.valueOf(longs[1]), BigInteger.valueOf(longs[2])};
        }
        int[] ints = tag.getIntArray(key).orElse(null);
        if (ints != null && ints.length == 3) {
            return new BigInteger[]{BigInteger.valueOf(ints[0]), BigInteger.valueOf(ints[1]), BigInteger.valueOf(ints[2])};
        }
        return null;
    }

    static Optional<BigInteger> readInteger(CompoundTag tag, String key) {
        return tag.getLong(key).map(BigInteger::valueOf)
                .or(() -> tag.getByteArray(key).map(BigInteger::new));
    }

    static void writeInteger(CompoundTag tag, String key, BigInteger value, boolean preferInt) {
        if (preferInt && value.bitLength() <= 31) {
            tag.putInt(key, value.intValueExact());
        } else if (value.bitLength() <= 63) {
            tag.putLong(key, value.longValueExact());
        } else {
            tag.putByteArray(key, value.toByteArray());
        }
    }
}
