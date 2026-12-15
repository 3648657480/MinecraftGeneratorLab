import java.lang.reflect.Field;
import java.util.Random;
import java.util.Scanner;

/** Calls the terrain phases in the verified vanilla server jar, before structures and population. */
public final class Release112Server {
    private record Chunk(ayw base, ayw surface, ayw caves, ayw carved, anh[] biomes) {}

    public static void main(String[] args) throws ReflectiveOperationException {
        var output = System.out;
        var errors = System.err;
        Thread.currentThread().setUncaughtExceptionHandler((thread, error) -> error.printStackTrace(errors));
        ni.c(); // Bootstrap the server registries.
        long seed = Long.parseLong(args[0]);
        bfd info = new bfd(new amx(seed, ams.a, false, false, amz.b), "pre118-reference");
        var world = new Release112Reference.TerrainWorld(info);
        var generator = new aze(world, seed, false, "");
        var caves = new aza();
        var ravines = new ayv();
        Field randomField = aze.class.getDeclaredField("i");
        randomField.setAccessible(true);
        Random surfaceRandom = (Random) randomField.get(generator);
        Chunk chunk = null;
        int previousX = 0, previousZ = 0;
        output.printf("1.12.2-server-carvers-v1 seed=%d%n", seed);
        try (Scanner points = new Scanner(System.in)) {
            while (points.hasNextInt()) {
                int x = points.nextInt(), z = points.nextInt();
                int chunkX = x >> 4, chunkZ = z >> 4;
                if (chunk == null || chunkX != previousX || chunkZ != previousZ) {
                    var base = new ayw();
                    var surface = new ayw();
                    generator.a(chunkX, chunkZ, base);
                    generator.a(chunkX, chunkZ, surface);
                    anh[] biomes = world.C().b(null, chunkX * 16, chunkZ * 16, 16, 16);
                    // Same seed and phase order as the server's generateChunk.
                    surfaceRandom.setSeed(chunkX * 341873128712L + chunkZ * 132897987541L);
                    generator.a(chunkX, chunkZ, surface, biomes);
                    var cavePrimer = copy(surface);
                    caves.a(world, chunkX, chunkZ, cavePrimer);
                    var carved = copy(cavePrimer);
                    ravines.a(world, chunkX, chunkZ, carved);
                    chunk = new Chunk(base, surface, cavePrimer, carved, biomes);
                    previousX = chunkX;
                    previousZ = chunkZ;
                }
                int localX = x & 15, localZ = z & 15;
                output.printf("%d,%d,%d,%s,%s,%s,%s%n", x, z,
                        anh.a(chunk.biomes[localX + localZ * 16]),
                        column(chunk.base, localX, localZ), column(chunk.surface, localX, localZ),
                        column(chunk.caves, localX, localZ), column(chunk.carved, localX, localZ));
            }
        }
    }

    private static ayw copy(ayw source) {
        var copy = new ayw();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = 0; y < 256; y++) {
                    copy.a(x, y, z, source.a(x, y, z));
                }
            }
        }
        return copy;
    }

    private static String column(ayw primer, int x, int z) {
        StringBuilder cells = new StringBuilder();
        for (int y = 0; y < 256; y++) {
            awt state = primer.a(x, y, z);
            if (y != 0) cells.append(' ');
            cells.append((aow.j(state) << 1) | (state.a().a() ? 1 : 0));
        }
        return cells.toString();
    }
}
