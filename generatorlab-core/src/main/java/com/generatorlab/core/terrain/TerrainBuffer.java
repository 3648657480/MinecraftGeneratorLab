package com.generatorlab.core.terrain;

import com.generatorlab.api.terrain.TerrainChunk;
import com.generatorlab.api.terrain.TerrainWriter;
import com.generatorlab.core.GeneratorLabException;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * In-memory 16×16×height block volume used by CLI/preview and by both host
 * adapters. Cells are stored in (x, y, z) order, defaulting to air.
 */
public final class TerrainBuffer implements TerrainWriter {
    public static final String AIR = "minecraft:air";
    private final int minY;
    private final int maxYExclusive;
    private final int height;
    private final String[] cells;
    private int writes;

    public TerrainBuffer(int minY, int maxYExclusive) {
        if (minY >= maxYExclusive || ((maxYExclusive - minY) % 16) != 0) {
            throw new GeneratorLabException("terrain height must be a positive multiple of 16");
        }
        this.minY = minY;
        this.maxYExclusive = maxYExclusive;
        this.height = maxYExclusive - minY;
        this.cells = new String[16 * height * 16];
    }

    public int minY() {
        return minY;
    }

    public int maxYExclusive() {
        return maxYExclusive;
    }

    public int writes() {
        return writes;
    }

    private int index(int localX, int y, int localZ) {
        if (localX < 0 || localX >= 16 || localZ < 0 || localZ >= 16
                || y < minY || y >= maxYExclusive) {
            throw new GeneratorLabException("terrain write outside chunk: x=" + localX + " y=" + y + " z=" + localZ);
        }
        return (localX * height + (y - minY)) * 16 + localZ;
    }

    @Override
    public void setBlock(int localX, int y, int localZ, String blockState) {
        cells[index(localX, y, localZ)] = TerrainBlockState.parse(blockState);
        writes++;
    }

    public String blockAt(int localX, int y, int localZ) {
        return cells[index(localX, y, localZ)];
    }

    public int blockCount() {
        return cells.length;
    }

    public int nonAirCount() {
        int count = 0;
        for (int i = 0; i < cells.length; i++) {
            if (!isAir(cells, i)) count++;
        }
        return count;
    }

    private static boolean isAir(String[] cells, int i) {
        return cells[i] == null || AIR.equals(cells[i]);
    }

    /** Writes a tab-separated signed-coordinate volume matching compare-chunk-blockstates.py order. */
    public void writeTsv(Path target, int chunkX, int chunkZ) throws IOException {
        if (target.toAbsolutePath().getParent() != null) {
            Files.createDirectories(target.toAbsolutePath().getParent());
        }
        int baseX;
        int baseZ;
        try {
            baseX = Math.multiplyExact(chunkX, 16);
            baseZ = Math.multiplyExact(chunkZ, 16);
        } catch (ArithmeticException e) {
            throw new GeneratorLabException("chunk coordinates out of ordinary int range", e);
        }
        try (BufferedWriter out = Files.newBufferedWriter(target, StandardCharsets.UTF_8)) {
            for (int x = 0; x < 16; x++) {
                int worldX = Math.addExact(baseX, x);
                for (int y = minY; y < maxYExclusive; y++) {
                    for (int z = 0; z < 16; z++) {
                        String state = blockAt(x, y, z);
                        out.write(Integer.toString(worldX));
                        out.write('\t');
                        out.write(Integer.toString(y));
                        out.write('\t');
                        out.write(Integer.toString(Math.addExact(baseZ, z)));
                        out.write('\t');
                        out.write(state == null ? AIR : state);
                        out.newLine();
                    }
                }
            }
        }
    }

    /** Test/CLI helper: fill from one generator invocation into a new buffer. */
    public static TerrainBuffer fill(TerrainChunk chunk, com.generatorlab.api.terrain.TerrainGenerator generator) {
        TerrainBuffer buffer = new TerrainBuffer(chunk.minY(), chunk.maxYExclusive());
        generator.generate(chunk, buffer);
        return buffer;
    }
}
