import java.io.PrintStream;
import java.util.Scanner;

/** Calls the official 1.16.5 default overworld's OCEAN_FLOOR_WG base height. */
public final class Release116Reference {
    public static void main(String[] args) {
        PrintStream output = System.out;
        vm.a();
        long seed = Long.parseLong(args[0]);
        gn registries = gn.b();
        cho generator = chw.a(registries.b(gm.ay), registries.b(gm.ar), seed);
        output.printf("1.16.5-reference-v1 seed=%d%n", seed);
        try (Scanner points = new Scanner(System.in)) {
            while (points.hasNextInt()) {
                int x = points.nextInt();
                int z = points.nextInt();
                output.printf("%d,%d,%d%n", x, z, generator.a(x, z, chn.a.c) - 1);
            }
        }
    }
}
