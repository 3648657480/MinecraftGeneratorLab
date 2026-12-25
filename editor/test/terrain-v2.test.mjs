import test from 'node:test';
import assert from 'node:assert/strict';
import { createRequire } from 'node:module';

const require = createRequire(import.meta.url);
const tv2 = require('../dist/renderer/terrain2-page.js');

function state(overrides = {}) {
  return { ...tv2.TERRAIN_V2_DEFAULT, ...overrides, world: { ...tv2.TERRAIN_V2_DEFAULT.world, ...(overrides.world ?? {}) } };
}

test('Terrain v2 heights are deterministic and presets stay distinct', () => {
  const rolling = state({ preset: 'rolling' });
  assert.equal(tv2.calculateTerrainV2Height(rolling, 12, -7), tv2.calculateTerrainV2Height(rolling, 12, -7));
  const different = state({ preset: 'rolling', seed: '1730' });
  assert.notEqual(tv2.calculateTerrainV2Height(rolling, 12, -7), tv2.calculateTerrainV2Height(different, 12, -7));
  assert.equal(tv2.calculateTerrainV2Height(state({ preset: 'flat', baseHeight: 13 }), 100, 200), 13);
  assert.equal(tv2.calculateTerrainV2Height(state({ preset: 'void' }), 100, 200), null);
});

test('Terrain v2 grid doors are shared across neighboring cells', () => {
  const grid = state({ world: { mode: 'grid', cellChunks: 2, regionCells: 4 } });
  for (let z = -3; z <= 3; z++) {
    for (let x = -3; x <= 3; x++) {
      assert.equal(tv2.calculateTerrainV2Door(grid, x, z, 'east'),
        tv2.calculateTerrainV2Door(grid, x + 1, z, 'west'));
      assert.equal(tv2.calculateTerrainV2Door(grid, x, z, 'south'),
        tv2.calculateTerrainV2Door(grid, x, z + 1, 'north'));
    }
  }
  assert.equal(tv2.calculateTerrainV2Door(state(), 0, 0, 'north'), true);
});

test('Terrain v2 normalizes malformed state into bounded values', () => {
  const normalized = tv2.tv2NormalizeState({
    preset: 'nope', seed: '', baseHeight: 999, relief: -3, scale: 1,
    world: { mode: 'weird', cellChunks: 99, regionCells: 0 },
  });
  assert.equal(normalized.preset, 'rolling');
  assert.ok(normalized.baseHeight <= 200);
  assert.ok(normalized.relief >= 0);
  assert.ok(normalized.scale >= 8);
  assert.equal(normalized.world.mode, 'free');
  assert.ok(normalized.world.cellChunks <= 8);
  assert.ok(normalized.world.regionCells >= 1);
});
