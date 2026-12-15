import java.util.Arrays;
import java.util.Locale;
import java.util.Random;

/** Standalone Beta-style base terrain probe. Coordinates are absolute block coordinates. */
public final class Pre118Spike {
    static final long EDGE = 12_550_824;
    static final double LIMIT_SCALE = 684.412;
    static final double TEMPERATURE = 0.8;
    static final double HUMIDITY = 0.4;
    static final int LEVELS = 17;
    static final int HEIGHT = 128;

    private final Octaves low;
    private final Octaves high;
    private final Octaves selector;
    private final Octaves scale;
    private final Octaves depth;
    private final boolean folded;

    Pre118Spike(long seed, boolean folded) {
        this.folded = folded;
        Random random = new Random(seed);
        low = new Octaves(random, 16);
        high = new Octaves(random, 16);
        selector = new Octaves(random, 8);
        // Beta's two independent four-octave surface fields are constructed first.
        new Octaves(random, 4);
        new Octaves(random, 4);
        scale = new Octaves(random, 10);
        depth = new Octaves(random, 16);
    }

    public static void main(String[] args) {
        if (!(args.length == 2 || args.length == 3 || args.length == 4)
                || !(args[0].equals("classic") || args[0].equals("folded"))) {
            throw new IllegalArgumentException("Usage: Pre118Spike classic|folded seed [X Z | scan]");
        }
        long seed = Long.parseLong(args[1]);
        Pre118Spike probe = new Pre118Spike(seed, args[0].equals("folded"));
        System.out.printf("pre118-spike-v1 mode=%s seed=%d climate=0.8,0.4%n", args[0], seed);
        System.out.println("group,x,z,solid_y,solid_count,internal_air,solid_runs,highest_x_saturated");
        if (args.length == 4) {
            probe.print("point", Long.parseLong(args[2]), Long.parseLong(args[3]));
        } else {
            if (args.length == 3 && !args[2].equals("scan")) {
                throw new IllegalArgumentException("Expected scan or X Z");
            }
            for (long x = -64; x <= 64; x += 8) {
                probe.print("origin", x, 0);
            }
            for (long offset = -1_000_000; offset <= 1_000_000; offset += 100_000) {
                probe.print("wide", EDGE + offset, 0);
            }
            for (long offset = -100_000; offset <= 100_000; offset += 10_000) {
                probe.print("near", EDGE + offset, 0);
            }
            for (long z : new long[]{0, 16, 64, 256}) {
                for (long x = EDGE - 64; x <= EDGE + 64; x++) {
                    probe.print("edge", x, z);
                }
            }
        }
    }

    private void print(String group, long x, long z) {
        boolean[] solid = column(x, z);
        int top = -1;
        int count = 0;
        int runs = 0;
        int internalAir = 0;
        int start = -1;
        int first = -1;
        StringBuilder intervals = new StringBuilder();
        for (int y = 0; y <= solid.length; y++) {
            if (y < solid.length && solid[y]) {
                if (start == -1) {
                    start = y;
                    if (first == -1) {
                        first = y;
                    }
                }
                top = y;
                count++;
            } else if (start != -1) {
                if (runs++ > 0) {
                    intervals.append('|');
                }
                intervals.append(start).append('-').append(y - 1);
                start = -1;
            }
        }
        if (first >= 0) {
            internalAir = top - first + 1 - count;
        }
        System.out.printf(Locale.ROOT, "%s,%d,%d,%d,%d,%d,%s,%s%n", group, x, z, top, count,
                internalAir, intervals, saturatedX(Math.floorDiv(x, 4)));
    }

    private boolean saturatedX(long latticeX) {
        double x = latticeX * LIMIT_SCALE;
        if (folded) {
            x = fold(x);
        }
        double lowX = x + low.layers[0].offsetX;
        double highX = x + high.layers[0].offsetX;
        return Math.max(lowX, highX) >= 0x1.0p31 || Math.min(lowX, highX) < -0x1.0p31;
    }

    boolean[] column(long x, long z) {
        long gx = Math.floorDiv(x, 4);
        long gz = Math.floorDiv(z, 4);
        double[][] corners = {
                density(gx, gz), density(gx + 1, gz), density(gx, gz + 1), density(gx + 1, gz + 1)
        };
        return interpolate(corners, Math.floorMod(x, 4), Math.floorMod(z, 4), HEIGHT);
    }

    static boolean[] interpolate(double[][] corners, int dx, int dz, int height) {
        boolean[] solid = new boolean[height];
        for (int gy = 0; gy < height / 8; gy++) {
            double[] values = new double[corners.length];
            double[] increments = new double[corners.length];
            for (int i = 0; i < corners.length; i++) {
                values[i] = corners[i][gy];
                increments[i] = (corners[i][gy + 1] - values[i]) * 0.125;
            }
            for (int dy = 0; dy < 8; dy++) {
                double near = advance(values[0], (values[1] - values[0]) * 0.25, dx);
                double far = advance(values[2], (values[3] - values[2]) * 0.25, dx);
                solid[gy * 8 + dy] = advance(near, (far - near) * 0.25, dz) > 0.0;
                for (int i = 0; i < corners.length; i++) {
                    values[i] += increments[i];
                }
            }
        }
        return solid;
    }

    private static double advance(double value, double step, int count) {
        for (int i = 0; i < count; i++) {
            value += step;
        }
        return value;
    }

    private double[] density(long x, long z) {
        double[] min = low.column(x, z, LIMIT_SCALE, LIMIT_SCALE, LEVELS, folded);
        double[] max = high.column(x, z, LIMIT_SCALE, LIMIT_SCALE, LEVELS, folded);
        double[] mix = selector.column(x, z, LIMIT_SCALE / 80, LIMIT_SCALE / 160, LEVELS, folded);
        double climate = 1.0 - TEMPERATURE * HUMIDITY;
        climate *= climate;
        climate = 1.0 - climate * climate;
        double relief = Math.min(1.0, (scale.column(x, z, 1.121, 1, 1, folded)[0] + 256) / 512 * climate);
        double shift = depth.column(x, z, 200, 1, 1, folded)[0] / 8000;
        if (shift < 0) {
            shift *= -0.3;
        }
        shift = shift * 3 - 2;
        if (shift < 0) {
            shift = Math.max(-1, shift / 2) / 1.4 / 2;
            relief = 0;
        } else {
            shift = Math.min(1, shift) / 8;
        }
        relief = Math.max(0, relief) + 0.5;
        double middle = LEVELS / 2.0 + (shift * LEVELS / 16) * 4;
        for (int y = 0; y < LEVELS; y++) {
            double falloff = (y - middle) * 12 / relief;
            if (falloff < 0) {
                falloff *= 4;
            }
            double alpha = (mix[y] / 10 + 1) / 2;
            double a = min[y] / 512;
            double b = max[y] / 512;
            double blend = alpha < 0 ? a : (alpha > 1 ? b : lerp(alpha, a, b));
            double value = blend - falloff;
            if (y > LEVELS - 4) {
                double slide = (float) (y - (LEVELS - 4)) / 3.0f;
                value = value * (1 - slide) - 10 * slide;
            }
            min[y] = value;
        }
        return min;
    }

    private static double fold(double coordinate) {
        long integer = (long) Math.floor(coordinate);
        return coordinate - integer + integer % 16_777_216L;
    }

    static final class Octaves {
        private final Improved[] layers;

        Octaves(Random random, int count) {
            layers = new Improved[count];
            Arrays.setAll(layers, i -> new Improved(random));
        }

        double[] column(long x, long z, double horizontal, double vertical, int levels, boolean folded) {
            double[] result = new double[levels];
            double frequency = 1;
            for (Improved layer : layers) {
                double sampleX = x * (horizontal * frequency);
                double sampleZ = z * (horizontal * frequency);
                if (folded) {
                    sampleX = fold(sampleX);
                    sampleZ = fold(sampleZ);
                }
                layer.addColumn(result, sampleX, sampleZ, vertical * frequency, 1 / frequency);
                frequency *= 0.5;
            }
            return result;
        }

        double[] release112Column(int startX, int startZ, int x, int z, double horizontal,
                                  double vertical, int levels, boolean folded) {
            double[] result = new double[levels];
            double frequency = 1;
            for (Improved layer : layers) {
                double sampleX = startX * frequency * horizontal;
                double sampleZ = startZ * frequency * horizontal;
                if (folded) {
                    sampleX = fold(sampleX);
                    sampleZ = fold(sampleZ);
                }
                layer.addColumn(result, sampleX + x * (horizontal * frequency),
                        sampleZ + z * (horizontal * frequency), vertical * frequency, 1 / frequency, true);
                frequency *= 0.5;
            }
            return result;
        }
    }

    private static final class Improved {
        private static final int[] GRAD_X = {1, -1, 1, -1, 1, -1, 1, -1, 0, 0, 0, 0, 1, 0, -1, 0};
        private static final int[] GRAD_Y = {1, 1, -1, -1, 0, 0, 0, 0, 1, -1, 1, -1, 1, -1, 1, -1};
        private static final int[] GRAD_Z = {0, 0, 0, 0, 1, 1, -1, -1, 1, 1, -1, -1, 0, 1, 0, -1};
        private final int[] permutation;
        private final double offsetX;
        private final double offsetY;
        private final double offsetZ;

        Improved(Random random) {
            offsetX = random.nextDouble() * 256;
            offsetY = random.nextDouble() * 256;
            offsetZ = random.nextDouble() * 256;
            permutation = noisePermutation(random);
        }

        void addColumn(double[] result, double sampleX, double sampleZ, double stepY, double amplitude) {
            addColumn(result, sampleX, sampleZ, stepY, amplitude, false);
        }

        void addColumn(double[] result, double sampleX, double sampleZ, double stepY, double amplitude,
                       boolean release112) {
            double x = sampleX + offsetX;
            double z = sampleZ + offsetZ;
            int latticeX = classicFloor(x);
            int latticeZ = classicFloor(z);
            x -= latticeX;
            z -= latticeZ;
            double u = fade(x);
            double w = fade(z);
            int ix = latticeX & 255;
            int iz = latticeZ & 255;

            // The height-1 batch has its own XZ path with Y fixed at zero.
            if (result.length == 1) {
                double front;
                if (release112) {
                    // The first corner is the only one using the two-term gradient.
                    int a = permutation[permutation[permutation[ix]] + iz] & 15;
                    int b = permutation[permutation[permutation[ix + 1]] + iz] & 15;
                    front = lerp(u, GRAD_X[a] * x + GRAD_Z[a] * z,
                            GRAD_X[b] * (x - 1) + GRAD_Y[b] * 0.0 + GRAD_Z[b] * z);
                } else {
                    front = row(ix, 0, iz, x, 0, z, u, false);
                }
                double back = row(ix, 0, iz + 1, x, 0, z - 1, u, release112);
                result[0] += lerp(w, front, back) * amplitude;
                return;
            }

            int lastY = -1;
            double frontBottom = 0;
            double frontTop = 0;
            double backBottom = 0;
            double backTop = 0;
            for (int row = 0; row < result.length; row++) {
                double y = row * stepY + offsetY;
                int latticeY = classicFloor(y);
                y -= latticeY;
                int iy = latticeY & 255;
                // Old bulk sampler retains these gradient lerps within the same Y cell.
                if (iy != lastY) {
                    frontBottom = row(ix, iy, iz, x, y, z, u, release112);
                    frontTop = row(ix, iy + 1, iz, x, y - 1, z, u, release112);
                    backBottom = row(ix, iy, iz + 1, x, y, z - 1, u, release112);
                    backTop = row(ix, iy + 1, iz + 1, x, y - 1, z - 1, u, release112);
                    lastY = iy;
                }
                double v = fade(y);
                result[row] += lerp(w, lerp(v, frontBottom, frontTop), lerp(v, backBottom, backTop)) * amplitude;
            }
        }

        private double row(int ix, int iy, int iz, double x, double y, double z, double u, boolean release112) {
            int a = permutation[permutation[ix] + iy] + iz;
            int b = permutation[permutation[ix + 1] + iy] + iz;
            if (release112) {
                int ga = permutation[a] & 15, gb = permutation[b] & 15;
                return lerp(u, GRAD_X[ga] * x + GRAD_Y[ga] * y + GRAD_Z[ga] * z,
                        GRAD_X[gb] * (x - 1) + GRAD_Y[gb] * y + GRAD_Z[gb] * z);
            }
            return lerp(u, gradient(permutation[a], x, y, z), gradient(permutation[b], x - 1, y, z));
        }
    }

    static int[] noisePermutation(Random random) {
        int[] permutation = new int[512];
        for (int i = 0; i < 256; i++) {
            permutation[i] = i;
        }
        for (int i = 0; i < 256; i++) {
            int swap = i + random.nextInt(256 - i);
            int entry = permutation[swap];
            permutation[swap] = permutation[i];
            permutation[i] = entry;
            permutation[i + 256] = entry;
        }
        return permutation;
    }

    private static int classicFloor(double value) {
        int narrowed = (int) value;
        return value < narrowed ? narrowed - 1 : narrowed;
    }

    private static double fade(double fraction) {
        return fraction * fraction * fraction * (fraction * (fraction * 6 - 15) + 10);
    }

    private static double lerp(double t, double a, double b) {
        return a + t * (b - a);
    }

    // The low four hash bits select the original sixteen gradient entries.
    private static double gradient(int hash, double x, double y, double z) {
        int index = hash & 15;
        double a = index < 8 ? x : y;
        double b = index < 4 ? y : (index == 12 || index == 14 ? x : z);
        return ((index & 1) == 0 ? a : -a) + ((index & 2) == 0 ? b : -b);
    }
}
