export interface TerrainDraft {
  id: string;
  name: string;
  entryClass: string;
  code: string;
}

export function terrainStarter(): TerrainDraft {
  return {
    id: 'pattern_terrain',
    name: 'Pattern Terrain',
    entryClass: 'generatorlab.testing.PatternTerrain',
    code: `package generatorlab.testing;
import com.generatorlab.api.terrain.*;

public final class PatternTerrain implements TerrainGenerator {
    @Override
    public void generate(TerrainChunk chunk, TerrainWriter out) {
        int baseX = chunk.chunkX() * 16;
        int baseZ = chunk.chunkZ() * 16;
        long parity = Long.hashCode(chunk.seed()) & 1L;
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int wx = baseX + x;
                int wz = baseZ + z;
                out.setBlock(x, 0, z, "minecraft:gold_block");
                if (((wx + wz) & 1L) == parity) {
                    out.setBlock(x, 1, z, "minecraft:lapis_block");
                }
                if (Math.floorMod(wx, 16) == 0 || Math.floorMod(wz, 16) == 0) {
                    out.setBlock(x, 2, z, "minecraft:diamond_block");
                }
            }
        }
        if (((chunk.chunkX() + chunk.chunkZ()) & 1) == 0) {
            out.setBlock(7, 5, 9, "minecraft:oak_log[axis=x]");
        }
    }
}
`,
  };
}
