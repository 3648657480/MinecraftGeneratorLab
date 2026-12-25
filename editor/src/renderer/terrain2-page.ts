// Terrain v2: a small, deterministic terrain/layout preview. No Java source and
// no Terrain Pack v1 protocol. The editor pages are intentionally only two
// layers: ⑤ Terrain (height field) and ④ World (macro layout plan).

interface TerrainV2State {
  preset: 'flat' | 'rolling' | 'ridge' | 'islands' | 'void';
  seed: string;
  baseHeight: number;
  relief: number;
  scale: number;
  world: { mode: 'free' | 'grid'; cellChunks: number; regionCells: number };
}

const TERRAIN_V2_DEFAULT: TerrainV2State = {
  preset: 'rolling', seed: '1729', baseHeight: 64, relief: 24, scale: 96,
  world: { mode: 'free', cellChunks: 2, regionCells: 4 },
};
let terrainV2State: TerrainV2State = JSON.parse(JSON.stringify(TERRAIN_V2_DEFAULT)) as TerrainV2State;
const TERRAIN_V2_STORAGE = 'generatorlab.terrain-v2';

function tv2Clamp(value: number, min: number, max: number): number {
  return Number.isFinite(value) ? Math.min(max, Math.max(min, value)) : min;
}

function tv2SeedHash(seed: string): number {
  let hash = 2166136261;
  for (let i = 0; i < seed.length; i++) {
    hash ^= seed.charCodeAt(i);
    hash = Math.imul(hash, 16777619);
  }
  return hash | 0;
}

function tv2Hash(x: number, y: number, seed: number): number {
  let n = Math.imul(x | 0, 374761393) ^ Math.imul(y | 0, 668265263) ^ seed;
  n = Math.imul(n ^ (n >>> 13), 1274126177);
  return ((n ^ (n >>> 16)) >>> 0) / 4294967295;
}

function tv2ValueNoise(x: number, z: number, seed: number): number {
  const x0 = Math.floor(x), z0 = Math.floor(z);
  const fx = x - x0, fz = z - z0;
  const u = fx * fx * (3 - 2 * fx), v = fz * fz * (3 - 2 * fz);
  const a = tv2Hash(x0, z0, seed), b = tv2Hash(x0 + 1, z0, seed);
  const c = tv2Hash(x0, z0 + 1, seed), d = tv2Hash(x0 + 1, z0 + 1, seed);
  return (a + (b - a) * u) * (1 - v) + (c + (d - c) * u) * v;
}

function tv2NormalizeState(value: unknown): TerrainV2State {
  const raw = (value && typeof value === 'object' ? value : {}) as Partial<TerrainV2State>;
  const world = (raw.world && typeof raw.world === 'object' ? raw.world : {}) as Partial<TerrainV2State['world']>;
  const preset = ['flat', 'rolling', 'ridge', 'islands', 'void'].includes(String(raw.preset))
    ? raw.preset as TerrainV2State['preset'] : TERRAIN_V2_DEFAULT.preset;
  return {
    preset,
    seed: typeof raw.seed === 'string' && raw.seed.trim() ? raw.seed.trim().slice(0, 32) : TERRAIN_V2_DEFAULT.seed,
    baseHeight: tv2Clamp(Number(raw.baseHeight ?? TERRAIN_V2_DEFAULT.baseHeight), -64, 200),
    relief: tv2Clamp(Number(raw.relief ?? TERRAIN_V2_DEFAULT.relief), 0, 96),
    scale: tv2Clamp(Number(raw.scale ?? TERRAIN_V2_DEFAULT.scale), 8, 512),
    world: {
      mode: world.mode === 'grid' ? 'grid' : 'free',
      cellChunks: Math.round(tv2Clamp(Number(world.cellChunks ?? TERRAIN_V2_DEFAULT.world.cellChunks), 1, 8)),
      regionCells: Math.round(tv2Clamp(Number(world.regionCells ?? TERRAIN_V2_DEFAULT.world.regionCells), 1, 16)),
    },
  };
}

function calculateTerrainV2Height(state: TerrainV2State, x: number, z: number): number | null {
  const seed = tv2SeedHash(state.seed);
  const n = tv2ValueNoise(x / state.scale, z / state.scale, seed);
  if (state.preset === 'void') return null;
  if (state.preset === 'flat') return Math.round(state.baseHeight);
  if (state.preset === 'ridge') {
    return Math.round(state.baseHeight + Math.pow(1 - Math.abs(n * 2 - 1), 1.5) * state.relief);
  }
  if (state.preset === 'islands') {
    const n2 = tv2ValueNoise(x / (state.scale * 0.47) + 31.7, z / (state.scale * 0.47) - 17.3, seed ^ 0x51ed270b);
    const land = (n * 0.7 + n2 * 0.3 - 0.42) * 2.5;
    return Math.round(state.baseHeight + tv2Clamp(land, -1, 1) * state.relief);
  }
  const detail = tv2ValueNoise(x / (state.scale * 0.35) + 7.1, z / (state.scale * 0.35) - 4.9, seed ^ 0x1b873593);
  return Math.round(state.baseHeight + ((n * 0.8 + detail * 0.2) * 2 - 1) * state.relief * 0.5);
}

function tv2EdgeOpen(state: TerrainV2State, x: number, z: number, axis: 'x' | 'z'): boolean {
  const seed = tv2SeedHash(state.seed) ^ (axis === 'x' ? 0x2f6e2b1 : 0x7a1c9e3);
  return tv2Hash(x, z, seed) < 0.64;
}

/** Door state of a cell edge. Opposite cells share the same edge hash. */
function calculateTerrainV2Door(state: TerrainV2State, cx: number, cz: number, direction: 'north' | 'east' | 'south' | 'west'): boolean {
  if (state.world.mode !== 'grid') return true;
  switch (direction) {
    case 'east': return tv2EdgeOpen(state, cx, cz, 'x');
    case 'west': return tv2EdgeOpen(state, cx - 1, cz, 'x');
    case 'south': return tv2EdgeOpen(state, cx, cz, 'z');
    default: return tv2EdgeOpen(state, cx, cz - 1, 'z');
  }
}

function tv2HeightColor(value: number, min: number, max: number): string {
  const t = max <= min ? 0.5 : (value - min) / (max - min);
  if (t < 0.35) return 'rgb(' + Math.round(34 + t * 130) + ',' + Math.round(70 + t * 110) + ',' + Math.round(85 + t * 80) + ')';
  if (t < 0.72) return 'rgb(' + Math.round(64 + t * 90) + ',' + Math.round(110 + t * 45) + ',' + Math.round(64 + t * 20) + ')';
  return 'rgb(' + Math.round(170 + (t - 0.72) * 280) + ',' + Math.round(170 + (t - 0.72) * 280) + ',' + Math.round(150 + (t - 0.72) * 280) + ')';
}

function drawTerrainV2Height(ctx: CanvasRenderingContext2D, state: TerrainV2State, size: number): { min: number; max: number } {
  const cells = 128, scale = size / cells;
  const heights: number[] = [];
  let min = Infinity, max = -Infinity;
  if (state.preset === 'void') {
    ctx.fillStyle = '#101216'; ctx.fillRect(0, 0, size, size);
    return { min: 0, max: 0 };
  }
  for (let j = 0; j < cells; j++) {
    for (let i = 0; i < cells; i++) {
      const h = calculateTerrainV2Height(state, (i - cells / 2) * 6, (j - cells / 2) * 6) ?? 0;
      heights.push(h); min = Math.min(min, h); max = Math.max(max, h);
    }
  }
  for (let j = 0; j < cells; j++) {
    for (let i = 0; i < cells; i++) {
      ctx.fillStyle = tv2HeightColor(heights[j * cells + i], min, max);
      ctx.fillRect(i * scale, j * scale, Math.ceil(scale), Math.ceil(scale));
    }
  }
  return { min, max };
}

function renderTerrainV2Terrain(): void {
  const canvas = byId<HTMLCanvasElement>('tv2-canvas');
  const ctx = canvas.getContext('2d');
  if (!ctx) return;
  const range = drawTerrainV2Height(ctx, terrainV2State, canvas.width);
  const meta = byId<HTMLElement>('tv2-meta');
  if (terrainV2State.preset === 'void') meta.textContent = 'Void · 不生成地形';
  else meta.textContent = 'seed=' + terrainV2State.seed + ' · 基准 ' + terrainV2State.baseHeight
    + ' · 高度 ' + range.min + '..' + range.max + ' · 起伏 ' + terrainV2State.relief;
  byId<HTMLElement>('tv2-canvas').dataset.ready = 'true';
}

function renderTerrainV2World(): void {
  const canvas = byId<HTMLCanvasElement>('wv2-canvas');
  const ctx = canvas.getContext('2d');
  if (!ctx) return;
  const size = canvas.width;
  const world = terrainV2State.world;
  if (world.mode === 'free') {
    drawTerrainV2Height(ctx, terrainV2State, size);
    ctx.fillStyle = 'rgba(0,0,0,0.16)'; ctx.fillRect(0, 0, size, size);
    byId<HTMLElement>('wv2-meta').textContent = '自由布局 · 沿用 ⑤ Terrain 高度场';
    byId<HTMLElement>('wv2-legend').textContent = '没有强制网格；地形形状由 ⑤ Terrain 决定。';
    ctx.fillStyle = 'rgba(255,255,255,0.85)';
    ctx.font = '16px ui-monospace, Consolas, monospace';
    ctx.fillText('Free terrain — height from ⑤ Terrain', 18, 28);
  } else {
    const cells = 16, cell = size / cells;
    const region = Math.max(1, Math.round(world.regionCells));
    const colors = ['#31464a', '#4b3c32', '#393547', '#344733'];
    ctx.fillStyle = '#12161a'; ctx.fillRect(0, 0, size, size);
    for (let cz = 0; cz < cells; cz++) {
      for (let cx = 0; cx < cells; cx++) {
        const theme = Math.floor(tv2Hash(Math.floor(cx / region), Math.floor(cz / region),
          tv2SeedHash(terrainV2State.seed) ^ 0x13579bdf) * colors.length) % colors.length;
        const x = cx * cell, y = cz * cell;
        ctx.fillStyle = colors[theme]; ctx.fillRect(x, y, cell, cell);
        ctx.fillStyle = 'rgba(255,255,255,0.035)'; ctx.fillRect(x + cell / 2 - 1, y + cell / 2 - 1, 3, 3);
        const wall = Math.max(2, Math.round(size / 256));
        const door = 6;
        const horizontal = (open: boolean, yy: number): void => {
          if (open) {
            ctx.fillRect(x, yy, cell / 2 - door, wall); ctx.fillRect(x + cell / 2 + door, yy, cell / 2 - door, wall);
          } else ctx.fillRect(x, yy, cell, wall);
        };
        const vertical = (open: boolean, xx: number): void => {
          if (open) {
            ctx.fillRect(xx, y, wall, cell / 2 - door); ctx.fillRect(xx, y + cell / 2 + door, wall, cell / 2 - door);
          } else ctx.fillRect(xx, y, wall, cell);
        };
        ctx.fillStyle = '#e6d7a0';
        horizontal(calculateTerrainV2Door(terrainV2State, cx, cz, 'north'), y);
        vertical(calculateTerrainV2Door(terrainV2State, cx, cz, 'west'), x);
        horizontal(calculateTerrainV2Door(terrainV2State, cx, cz, 'south'), y + cell - wall);
        vertical(calculateTerrainV2Door(terrainV2State, cx, cz, 'east'), x + cell - wall);
      }
    }
    byId<HTMLElement>('wv2-meta').textContent = '网格 16×16 格 · 每格 ' + world.cellChunks
      + ' 区块 · 区域 ' + region + ' 格 · seed=' + terrainV2State.seed;
    byId<HTMLElement>('wv2-legend').textContent = '区域色块 = 主题 A/B/C/D；深色边 = 墙；缺口 = 门洞（相邻格共用同一门）。';
    ctx.fillStyle = 'rgba(255,255,255,0.82)';
    ctx.font = '15px ui-monospace, Consolas, monospace';
    ctx.fillText('Grid rooms — walls and doors', 16, 26);
  }
  byId<HTMLElement>('wv2-canvas').dataset.ready = 'true';
}

function renderTerrainV2Pages(): void {
  if (!byId<HTMLElement>('tv2-canvas')) return;
  renderTerrainV2Terrain();
  renderTerrainV2World();
}

function syncTerrainV2Inputs(): void {
  const values: Array<[string, string | number]> = [
    ['tv2-preset', terrainV2State.preset], ['tv2-seed', terrainV2State.seed],
    ['tv2-base', terrainV2State.baseHeight], ['tv2-relief', terrainV2State.relief],
    ['tv2-scale', terrainV2State.scale], ['wv2-mode', terrainV2State.world.mode],
    ['wv2-cell', terrainV2State.world.cellChunks], ['wv2-region', terrainV2State.world.regionCells],
  ];
  for (const [id, value] of values) {
    const element = byId<HTMLInputElement | HTMLSelectElement>(id);
    if (element) element.value = String(value);
  }
}

function persistTerrainV2(): void {
  try { localStorage.setItem(TERRAIN_V2_STORAGE, JSON.stringify(terrainV2State)); } catch { /* preview remains usable */ }
}

function readTerrainV2Inputs(): void {
  const numberValue = (id: string): number => Number(byId<HTMLInputElement>(id).value);
  terrainV2State = tv2NormalizeState({
    preset: byId<HTMLSelectElement>('tv2-preset').value,
    seed: byId<HTMLInputElement>('tv2-seed').value,
    baseHeight: numberValue('tv2-base'), relief: numberValue('tv2-relief'), scale: numberValue('tv2-scale'),
    world: { mode: byId<HTMLSelectElement>('wv2-mode').value, cellChunks: numberValue('wv2-cell'), regionCells: numberValue('wv2-region') },
  });
  persistTerrainV2();
  renderTerrainV2Pages();
}

function wireTerrainV2Events(): void {
  try {
    const saved = localStorage.getItem(TERRAIN_V2_STORAGE);
    if (saved) terrainV2State = tv2NormalizeState(JSON.parse(saved));
  } catch { /* use defaults */ }
  syncTerrainV2Inputs();
  for (const id of ['tv2-seed', 'tv2-base', 'tv2-relief', 'tv2-scale', 'wv2-cell', 'wv2-region']) {
    byId<HTMLInputElement>(id).addEventListener('input', readTerrainV2Inputs);
  }
  byId<HTMLSelectElement>('wv2-mode').addEventListener('change', readTerrainV2Inputs);
  byId<HTMLSelectElement>('tv2-preset').addEventListener('change', () => {
    const preset = byId<HTMLSelectElement>('tv2-preset').value as TerrainV2State['preset'];
    const presets: Record<string, [number, number, number]> = {
      flat: [64, 0, 96], rolling: [64, 24, 96], ridge: [48, 48, 128], islands: [40, 56, 80], void: [0, 0, 96],
    };
    const [base, relief, scale] = presets[preset] ?? presets.rolling;
    terrainV2State = tv2NormalizeState({ ...terrainV2State, preset, baseHeight: base, relief, scale });
    syncTerrainV2Inputs(); persistTerrainV2(); renderTerrainV2Pages();
  });
  byId<HTMLButtonElement>('tv2-reset').addEventListener('click', () => {
    terrainV2State = tv2NormalizeState({ ...TERRAIN_V2_DEFAULT, world: terrainV2State.world });
    syncTerrainV2Inputs(); persistTerrainV2(); renderTerrainV2Pages();
  });
  byId<HTMLButtonElement>('wv2-reset').addEventListener('click', () => {
    terrainV2State = tv2NormalizeState({ ...terrainV2State, world: TERRAIN_V2_DEFAULT.world });
    syncTerrainV2Inputs(); persistTerrainV2(); renderTerrainV2Pages();
  });
  renderTerrainV2Pages();
}

if (typeof module !== 'undefined' && module.exports) {
  module.exports = {
    TERRAIN_V2_DEFAULT, tv2NormalizeState, tv2SeedHash, calculateTerrainV2Height, calculateTerrainV2Door,
  };
}
