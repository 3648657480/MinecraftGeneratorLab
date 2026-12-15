import java.io.BufferedWriter;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;

public final class ColumnSpike {
    private static final String VERSION = "precision-spike-v2.4";
    private static final int SEED = 1729;
    private static final int FIRST_Z = -32;
    private static final int SIDE = 16;
    private static final int MIN_Y = -64;
    private static final int MAX_Y = 320;
    private static final int SAMPLE_COUNT = MAX_Y - MIN_Y + 1;
    private static final int CHUNK_COLUMNS = SIDE * SIDE;
    private static final int HORIZONTAL_STEP = 4;
    private static final int VERTICAL_STEP = 8;

    public static void main(String[] args) {
        if (args.length != 1 || !args[0].matches("[+-]?[0-9]+")) {
            System.err.println("Usage: java ColumnSpike <decimal-first-x>");
            System.exit(2);
        }

        BigInteger firstX = new BigInteger(args[0]);
        PrintWriter output = new PrintWriter(new BufferedWriter(
                new OutputStreamWriter(System.out, StandardCharsets.UTF_8)));
        output.printf(Locale.ROOT, "%s seed=%d firstX=%s side=%d y=%d..%d z=%d..%d%n",
                VERSION, SEED, firstX, SIDE, MIN_Y, MAX_Y, FIRST_Z, FIRST_Z + SIDE - 1);
        output.flush();

        Chunk warmup = generateChunk(firstX);
        long start = System.nanoTime();
        Chunk chunk = generateChunk(firstX);
        double chunkMs = (System.nanoTime() - start) / 1_000_000.0;
        if (!Arrays.equals(warmup.heights, chunk.heights)
                || !Arrays.deepEquals(warmup.densities, chunk.densities)) {
            throw new IllegalStateException("Chunk changed after warmup");
        }

        int minHeight = Arrays.stream(chunk.heights).min().orElseThrow();
        int maxHeight = Arrays.stream(chunk.heights).max().orElseThrow();
        int maxDeltaX = 0;
        int maxDeltaZ = 0;
        for (int x = 0; x < SIDE; x++) {
            for (int z = 0; z < SIDE; z++) {
                int index = x * SIDE + z;
                int height = chunk.heights[index];
                if (x > 0) {
                    maxDeltaX = Math.max(maxDeltaX, Math.abs(height - chunk.heights[index - SIDE]));
                }
                if (z > 0) {
                    maxDeltaZ = Math.max(maxDeltaZ, Math.abs(height - chunk.heights[index - 1]));
                }
                output.println("dx=" + x + " z=" + (FIRST_Z + z) + " surfaceY=" + height);
                for (int y = MIN_Y; y <= MAX_Y; y++) {
                    output.println("y=" + y + " density=" + Double.toHexString(chunk.densities[index][y - MIN_Y]));
                }
            }
        }
        output.printf(Locale.ROOT, "heightRange=%d..%d maxDeltaX=%d maxDeltaZ=%d%n",
                minHeight, maxHeight, maxDeltaX, maxDeltaZ);
        output.flush();
        if (output.checkError()) {
            throw new IllegalStateException("Could not write chunk output");
        }
        System.err.printf(Locale.ROOT, "meanColumnMs=%.6f chunkMs=%.6f%n", chunkMs / CHUNK_COLUMNS, chunkMs);
    }

    private static Chunk generateChunk(BigInteger firstX) {
        double[][] densities = generateDensities(firstX);
        int[] heights = new int[CHUNK_COLUMNS];
        for (int column = 0; column < CHUNK_COLUMNS; column++) {
            int y = MAX_Y;
            while (y >= MIN_Y && densities[column][y - MIN_Y] < 0.0) {
                y--;
            }
            heights[column] = y;
        }
        return new Chunk(densities, heights);
    }

    private static double[][] generateDensities(BigInteger firstX) {
        double[][] densities = new double[CHUNK_COLUMNS][SAMPLE_COUNT];
        // Both octave caches live only for this chunk, including during warmup.
        LatticeNoise noise = new LatticeNoise(SEED);
        // Keep the interpolation grid anchored in absolute coordinates for unaligned inputs.
        int xOffset = firstX.intValue() & (HORIZONTAL_STEP - 1);
        BigInteger gridX = firstX.subtract(BigInteger.valueOf(xOffset));
        int cornersX = (xOffset + SIDE - 1) / HORIZONTAL_STEP + 2;
        int cornersZ = SIDE / HORIZONTAL_STEP + 1;
        LatticeNoise.ColumnSampler[][] samplers = new LatticeNoise.ColumnSampler[cornersX][cornersZ];
        for (int x = 0; x < cornersX; x++) {
            BigInteger cornerX = gridX.add(BigInteger.valueOf(x * HORIZONTAL_STEP));
            for (int z = 0; z < cornersZ; z++) {
                BigInteger cornerZ = BigInteger.valueOf(FIRST_Z + z * HORIZONTAL_STEP);
                samplers[x][z] = noise.column(cornerX, MIN_Y, cornerZ);
            }
        }

        // A section spans two vertical cells. Reuse the shared plane at each cell boundary.
        double[][] lower = new double[cornersX][cornersZ];
        double[][] upper = new double[cornersX][cornersZ];
        samplePlane(samplers, lower);
        for (int y = MIN_Y; y < MAX_Y; y += VERTICAL_STEP) {
            samplePlane(samplers, upper);
            fillColumns(densities, xOffset, y, VERTICAL_STEP, lower, upper);
            double[][] previous = lower;
            lower = upper;
            upper = previous;
        }
        fillColumns(densities, xOffset, MAX_Y, 1, lower, lower);
        return densities;
    }

    private static void samplePlane(LatticeNoise.ColumnSampler[][] samplers, double[][] plane) {
        for (int x = 0; x < plane.length; x++) {
            for (int z = 0; z < plane[x].length; z++) {
                LatticeNoise.ColumnSampler sampler = samplers[x][z];
                plane[x][z] = sampler.sample();
                sampler.advance(VERTICAL_STEP);
            }
        }
    }

    private static void fillColumns(double[][] densities, int xOffset, int baseY, int layers,
            double[][] lower, double[][] upper) {
        for (int dx = 0; dx < SIDE; dx++) {
            int gridX = xOffset + dx;
            int x = gridX / HORIZONTAL_STEP;
            double fx = (gridX % HORIZONTAL_STEP) / (double) HORIZONTAL_STEP;
            for (int dz = 0; dz < SIDE; dz++) {
                int z = dz / HORIZONTAL_STEP;
                double fz = (dz % HORIZONTAL_STEP) / (double) HORIZONTAL_STEP;
                double low = interpolatePlane(lower, x, z, fx, fz);
                double high = interpolatePlane(upper, x, z, fx, fz);
                double[] column = densities[dx * SIDE + dz];
                for (int dy = 0; dy < layers; dy++) {
                    int y = baseY + dy;
                    double fy = dy / (double) VERTICAL_STEP;
                    column[y - MIN_Y] = 96.0 - y + LatticeNoise.lerp(low, high, fy);
                }
            }
        }
    }

    private static double interpolatePlane(double[][] plane, int x, int z, double fx, double fz) {
        double near = LatticeNoise.lerp(plane[x][z], plane[x + 1][z], fx);
        double far = LatticeNoise.lerp(plane[x][z + 1], plane[x + 1][z + 1], fx);
        return LatticeNoise.lerp(near, far, fz);
    }

    private record Chunk(double[][] densities, int[] heights) {}
}
