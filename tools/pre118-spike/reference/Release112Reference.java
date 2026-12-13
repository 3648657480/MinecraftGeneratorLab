import java.io.PrintStream;
import java.util.Scanner;

/** Reads pre-surface stone from the default overworld generator in the official 1.12.2 client. */
public final class Release112Reference {
    public static void main(String[] args) {
        PrintStream output = System.out;
        ni.c();
        long seed = Long.parseLong(args[0]);
        bfd info = new bfd(new amx(seed, ams.a, false, false, amz.b), "pre118-reference");
        aze generator = new aze(new TerrainWorld(info), seed, false, "");
        output.printf("1.12.2-reference-v1 seed=%d%n", seed);
        try (Scanner points = new Scanner(System.in)) {
            while (points.hasNextInt()) {
                int x = points.nextInt();
                int z = points.nextInt();
                ayw primer = new ayw();
                generator.a(Math.floorDiv(x, 16), Math.floorDiv(z, 16), primer);
                int y = 255;
                while (y >= 0 && primer.a(x & 15, y, z & 15).u() != aox.b) {
                    y--;
                }
                output.printf("%d,%d,%d%n", x, z, y);
            }
        }
    }

    private static final class TerrainWorld extends amu {
        private final anl biomes;

        TerrainWorld(bfd info) {
            super(null, info, new aym() {
                @Override public ayn q() { return ayn.a; }
            }, null, false);
            biomes = new anl(info);
        }

        @Override public anl C() { return biomes; }
        @Override protected axr n() { throw new UnsupportedOperationException("No chunk provider"); }
        @Override protected boolean a(int x, int z, boolean empty) { return false; }
    }
}
