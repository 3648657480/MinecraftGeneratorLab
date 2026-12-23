export const MIN_Y = -64;
export const MAX_Y = 320;
const AIR = 'minecraft:air';

export interface TerrainView {
  seed: string;
  chunkX: number;
  chunkZ: number;
  sliceY: number;
  localZ: number;
  bottomY: number;
  topY: number;
}

export interface BlockMatrix {
  width: number;
  height: number;
  cells: number[];
}

const colors: Record<string, string> = {
  'minecraft:gold_block': '#e8ba32',
  'minecraft:lapis_block': '#355dc2',
  'minecraft:diamond_block': '#51e0dd',
  'minecraft:emerald_block': '#32c575',
  'minecraft:oak_log': '#9c7046',
  'minecraft:stone': '#93959d',
  'minecraft:dirt': '#805937',
  'minecraft:grass_block': '#78a84e',
  'minecraft:water': '#397fce',
};

function isAir(state: string): boolean {
  return state === AIR || state === 'minecraft:cave_air' || state === 'minecraft:void_air';
}

export function blockColor(state: string): string | null {
  const block = state.split('[', 1)[0];
  if (isAir(block)) return null;
  if (colors[block]) return colors[block];
  let hash = 0;
  for (const char of block) hash = (Math.imul(hash, 31) + char.charCodeAt(0)) >>> 0;
  return `hsl(${hash % 360}, 55%, 56%)`;
}

export interface TerrainSpawn {
  x: number;
  y: number;
  z: number;
}

export type TerrainPreview = ReturnType<typeof parseTerrainPreview> & { spawn?: TerrainSpawn | null };

export function parseTerrainSpawn(stdout: string): TerrainSpawn | null {
  const text = stdout.trim();
  const ok = /^OK terrain-spawn id=\S+ x=(-?\d+) y=(-?\d+) z=(-?\d+)$/m.exec(text);
  if (ok) return { x: Number(ok[1]), y: Number(ok[2]), z: Number(ok[3]) };
  if (/^NONE terrain-spawn\b/m.test(text)) return null;
  throw new Error('无法读取 terrain-spawn 的输出');
}

/** Slice the full CLI volume. XY rows run down from the highest Y. */
export function parseTerrainPreview(tsv: string, view: TerrainView) {
  const { chunkX, chunkZ, bottomY, topY, sliceY, localZ } = view;
  const x0 = chunkX * 16;
  const z0 = chunkZ * 16;
  const matrix = (height: number): BlockMatrix => ({ width: 16, height, cells: Array(16 * height).fill(0) });
  const xy = matrix(topY - bottomY + 1);
  const xz = matrix(16);
  const top = matrix(16);
  const topYByColumn: Array<number | null> = Array(256).fill(null);
  const seen = new Uint8Array((MAX_Y - MIN_Y) * 256);
  const states = [AIR];
  const indices = new Map([[AIR, 0]]);
  const indexOf = (state: string) => {
    const existing = indices.get(state);
    if (existing !== undefined) return existing;
    const index = states.length;
    states.push(state);
    indices.set(state, index);
    return index;
  };
  const lines = tsv.replace(/\r?\n$/, '').split(/\r?\n/);
  if (lines.length !== seen.length) {
    throw new Error(`terrain-fill TSV: expected ${seen.length} rows, got ${lines.length}`);
  }
  let nonAir = 0;
  for (const [line, record] of lines.entries()) {
    const fields = record.split('\t');
    const [absX, absY, absZ, state] = fields;
    const x = Number(absX) - x0;
    const y = Number(absY);
    const z = Number(absZ) - z0;
    if (fields.length !== 4 || !fields.slice(0, 3).every((field) => /^-?\d+$/.test(field))
      || x < 0 || x >= 16 || z < 0 || z >= 16 || y < MIN_Y || y >= MAX_Y || !state) {
      throw new Error(`terrain-fill TSV: invalid row ${line + 1}`);
    }
    const column = z * 16 + x;
    const offset = (y - MIN_Y) * 256 + column;
    if (seen[offset]) throw new Error(`terrain-fill TSV: duplicate coordinate on row ${line + 1}`);
    seen[offset] = 1;
    if (z === localZ && y >= bottomY && y <= topY) xy.cells[(topY - y) * 16 + x] = indexOf(state);
    if (y === sliceY) xz.cells[column] = indexOf(state);
    if (!isAir(state)) {
      nonAir++;
      const previousY = topYByColumn[column];
      if (previousY === null || y > previousY) {
        // Assign the palette after the scan so hidden states do not inflate the IPC response.
        topYByColumn[column] = y;
        top.cells[column] = line;
      }
    }
  }
  for (const [column, y] of topYByColumn.entries()) {
    if (y !== null) top.cells[column] = indexOf(lines[top.cells[column]].split('\t')[3]);
  }
  return {
    view, x0, z0, minY: MIN_Y, maxYExclusive: MAX_Y, blocks: lines.length, nonAir,
    xy, xz, top, topYByColumn,
    palette: states.map((state) => ({ state, color: blockColor(state) })),
  };
}
