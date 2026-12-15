package com.farlands.g1.worldgen.pre118;

/** The final 1.12.2 populate loop, in precipitation height order within each column. */
final class Release112Weather {
    static final int SNOW_LAYER = 78;

    interface Terrain extends Release112Lakes.Terrain {
        boolean canSnow(int x, int y, int z);
    }

    private Release112Weather() {}

    static void populate(Terrain terrain, int startX, int startZ) {
        for (int x = startX; x < startX + 16; x++) {
            for (int z = startZ; z < startZ + 16; z++) {
                int y = precipitationHeight(terrain, x, z);
                if (terrain.canFreeze(x, y - 1, z)) terrain.set(x, y - 1, z, Release112Lakes.ICE);
                if (y >= 0 && y < Release112Terrain.HEIGHT && terrain.get(x, y, z) == Release112Terrain.AIR
                        && supportsSnow(terrain.get(x, y - 1, z)) && terrain.canSnow(x, y, z)) {
                    terrain.set(x, y, z, SNOW_LAYER);
                }
            }
        }
    }

    private static int precipitationHeight(Terrain terrain, int x, int z) {
        for (int y = Release112Terrain.HEIGHT - 1; y > 0; y--) {
            if (blocksPrecipitation(terrain.get(x, y, z) & 0xfff)) return y + 1;
        }
        return -1;
    }

    static boolean blocksPrecipitation(int block) {
        return switch (block) {
            case 0, 31, 32, 37, 38, 39, 40, 50, SNOW_LAYER, 83, 106, 111, 175 -> false;
            default -> true;
        };
    }

    private static boolean supportsSnow(int state) {
        int block = state & 0xfff;
        return switch (block) {
            case 44 -> (state >>> 12 & 8) != 0;
            case SNOW_LAYER -> state >>> 12 == 7;
            case 8, 9, 10, 11, 54, Release112Lakes.ICE, 81, Release112BiomePrefix.PACKED_ICE -> false;
            default -> blocksPrecipitation(block);
        };
    }
}
