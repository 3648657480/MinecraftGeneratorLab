import java.util.Arrays;
import java.util.Random;
import java.util.Scanner;

/** Compiled only against the unmodified official Beta 1.7.3 client jar. */
public final class Beta173Reference {
    public static void main(String[] args) {
        long seed = Long.parseLong(args[0]);
        Random originalRandom = new Random(seed);
        Random probeRandom = new Random(seed);
        int compared = 0;
        for (int count : new int[]{16, 16, 8, 4, 4, 10, 16}) {
            uf original = new uf(originalRandom, count);
            Pre118Spike.Octaves probe = new Pre118Spike.Octaves(probeRandom, count);
            for (int x : new int[]{-3_400_000, -3_137_707, -3_137_706, -1, 0, 1, 31,
                    3_137_704, 3_137_705, 3_137_706, 3_137_707, 3_400_000}) {
                for (int z : new int[]{-3_137_706, -57, 0, 4, 16, 64, 3_137_706}) {
                    for (int field = 0; field < 4; field++) {
                        int levels = field < 2 ? 17 : 1;
                        double horizontal = switch (field) {
                            case 0 -> 684.412;
                            case 1 -> 684.412 / 80;
                            case 2 -> 1.121;
                            default -> 200;
                        };
                        double vertical = field == 1 ? 684.412 / 160 : 684.412;
                        double[] expected = original.a(null, x, 0, z, 1, levels, 1,
                                horizontal, vertical, horizontal);
                        double[] actual = probe.column(x, z, horizontal, vertical, levels, false);
                        if (!Arrays.equals(expected, actual)) {
                            throw new AssertionError("Noise bits differ at lattice " + x + "," + z
                                    + ", octave count " + count + ", field " + field);
                        }
                        compared += levels;
                    }
                }
            }
        }
        int columns = compareTerrain(seed);
        System.out.printf("beta173-reference-v1 seed=%d bit_equal=%d solid_masks_equal=%d%n",
                seed, compared, columns);
    }

    private static int compareTerrain(long seed) {
        TerrainWorld world = new TerrainWorld(seed);
        double[] temperature = new double[256];
        Arrays.fill(temperature, Pre118Spike.TEMPERATURE);
        world.a().a = temperature;
        world.a().b = new double[256];
        Arrays.fill(world.a().b, Pre118Spike.HUMIDITY);
        yf original = new yf(world, seed);
        Pre118Spike probe = new Pre118Spike(seed, false);
        int columns = 0;
        try (Scanner points = new Scanner(System.in)) {
            while (points.hasNextInt()) {
                int x = points.nextInt();
                int z = points.nextInt();
                byte[] blocks = new byte[16 * 16 * Pre118Spike.HEIGHT];
                original.a(Math.floorDiv(x, 16), Math.floorDiv(z, 16), blocks, null, temperature);
                boolean[] solid = probe.column(x, z);
                int base = ((x & 15) * 16 + (z & 15)) * Pre118Spike.HEIGHT;
                for (int y = 0; y < solid.length; y++) {
                    if (solid[y] != (blocks[base + y] == (byte) uu.u.bn)) {
                        throw new AssertionError("Base terrain differs at " + x + "," + y + "," + z);
                    }
                }
                columns++;
            }
        }
        return columns;
    }

    private static final class TerrainWorld extends fd {
        TerrainWorld(long seed) {
            super(null, "pre118-reference", xa.a(0), seed);
        }

        @Override protected cl b() { return null; }
    }
}
