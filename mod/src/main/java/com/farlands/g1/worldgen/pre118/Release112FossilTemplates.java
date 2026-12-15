package com.farlands.g1.worldgen.pre118;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;

final class Release112FossilTemplates {
    private Release112FossilTemplates() {}

    static Release112Fossils.Template get(int index) {
        return Vanilla.TEMPLATES.get(index);
    }

    private static final class Vanilla {
        private static final List<Release112Fossils.Template> TEMPLATES = loadAll();
    }

    private static List<Release112Fossils.Template> loadAll() {
        var templates = new ArrayList<Release112Fossils.Template>(16);
        for (String overlay : List.of("", "_coal")) {
            for (String shape : List.of("spine", "skull")) {
                for (int i = 1; i <= 4; i++) templates.add(load(shape + "_" + i + overlay));
            }
        }
        return List.copyOf(templates);
    }

    private static Release112Fossils.Template load(String name) {
        String resource = "/data/minecraft/structure/fossil/" + name + ".nbt";
        try (var in = Release112FossilTemplates.class.getResourceAsStream(resource)) {
            if (in == null) throw new IOException("Missing vanilla template " + resource);
            var tag = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
            var size = tag.getList("size").orElseThrow();
            var palette = tag.getList("palette").orElseThrow();
            var cells = new ArrayList<Release112Fossils.Cell>();
            var blocks = tag.getList("blocks").orElseThrow();
            for (int i = 0; i < blocks.size(); i++) {
                var block = blocks.getCompound(i).orElseThrow();
                var pos = block.getList("pos").orElseThrow();
                var state = palette.getCompound(block.getInt("state").orElseThrow()).orElseThrow();
                int legacy = switch (state.getString("id").orElseThrow()) {
                    case "minecraft:coal_ore" -> Release112Ores.COAL;
                    case "minecraft:bone_block" -> Release112BiomeSuffix.BONE_BLOCK | switch (
                            state.getCompound("properties").orElseThrow().getString("axis").orElseThrow()) {
                        case "x" -> 4 << 12;
                        case "y" -> 0;
                        case "z" -> 8 << 12;
                        default -> throw new IOException("Invalid vanilla fossil axis in " + resource);
                    };
                    default -> throw new IOException("Invalid vanilla fossil block in " + resource);
                };
                cells.add(new Release112Fossils.Cell(pos.getInt(0).orElseThrow(), pos.getInt(1).orElseThrow(),
                        pos.getInt(2).orElseThrow(), legacy));
            }
            // The legacy template writer traversed Z, Y, X. Integrity draws must use that order.
            cells.sort(Comparator.comparingInt(Release112Fossils.Cell::z)
                    .thenComparingInt(Release112Fossils.Cell::y).thenComparingInt(Release112Fossils.Cell::x));
            return new Release112Fossils.Template(size.getInt(0).orElseThrow(), size.getInt(2).orElseThrow(),
                    List.copyOf(cells));
        } catch (IOException e) {
            throw new UncheckedIOException("Unable to load pre118 fossil template " + name, e);
        }
    }
}
