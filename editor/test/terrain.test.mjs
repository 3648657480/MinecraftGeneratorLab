import assert from 'node:assert/strict';
import { promises as fs } from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import test from 'node:test';
import { blockColor, MAX_Y, MIN_Y, parseTerrainPreview, parseTerrainSpawn } from '../dist/terrain-preview.js';
import { terrainParameterizedFlat, terrainStarter, terrainTemplates } from '../dist/terrain.js';
import {
  buildTerrainPack, terrainDocument, terrainDraftFromDocument, validateTerrainView, loadTerrainPackDraft,
  saveTerrainDocumentDraft, readTerrainDocumentDraft,
} from '../dist/terrain-worker.js';

const view = {
  seed: '9007199254740993', chunkX: -1, chunkZ: 2,
  localZ: 9, sliceY: 0, bottomY: -1, topY: 2,
};
const air = 'minecraft:air';
const gold = 'minecraft:gold_block';
const log = 'minecraft:oak_log[axis=x]';

test('terrain build sends one matching comma list and rejects invalid switches before invoking core', async () => {
  const dir = await fs.mkdtemp(path.join(os.tmpdir(), 'glab-switches-'));
  try {
    await fs.writeFile(path.join(dir, 'fixture.json'), JSON.stringify({
      id: 'fixture', mainClass: 'net.fabricmc.loader.impl.launch.knot.KnotClient',
      inheritsFrom: '26.3', libraries: [{ name: 'net.fabricmc:fabric-loader:0.19.5' }],
    }));
    await fs.writeFile(path.join(dir, 'fixture.jar'), '');
    const draft = terrainStarter();
    const calls = [];
    const core = { run: async (args) => {
      calls.push(args);
      return { stdout: `OK terrain-built id=${draft.id} hash=${'a'.repeat(64)} bundleHash=${'b'.repeat(64)} path=test` };
    } };
    for (const switches of [[], ['features'], ['structures'], ['features', 'structures', 'mobs'], ['vanillaDecoration']]) {
      const pack = await buildTerrainPack(core, draft, dir, switches);
      assert.deepEqual(pack.switches, switches);
      const csv = switches.join(',');
      assert.deepEqual(calls.at(-1).slice(6), switches.length ? ['--switch', csv, '--confirm', csv] : []);
    }
    await assert.rejects(buildTerrainPack(core, draft, dir, ['carvers']), /未知地形开关/);
    await assert.rejects(buildTerrainPack(core, draft, dir, ['features', 'features']), /不能重复/);
    assert.equal(calls.length, 5);
  } finally {
    await fs.rm(dir, { recursive: true, force: true });
  }
});

test('terrain document round-trips to an editable draft', () => {
  const starter = terrainStarter();
  const document = JSON.parse(JSON.stringify(terrainDocument(starter)));
  assert.deepEqual(terrainDraftFromDocument(document), starter);
  assert.throws(() => terrainDraftFromDocument({ ...document, schema: 'wrong' }), /generatorlab\.terrain\.document\/1/);
  assert.throws(() => terrainDraftFromDocument({ ...document, source: { ...document.source, files: {} } }), /入口类源码/);
});

test('terrain source templates are distinct valid documents', () => {
  const templates = terrainTemplates();
  assert.ok(templates.length >= 3);
  assert.equal(new Set(templates.map((item) => item.id)).size, templates.length);
  for (const template of templates) {
    const document = terrainDocument(template);
    assert.equal(document.id, template.id);
    assert.equal(document.source.entryClass, template.entryClass);
  }
});

test('parameterized flat template substitutes block and Y safely', () => {
  const custom = terrainParameterizedFlat('minecraft:emerald_block', '7');
  assert.equal(custom.id, 'param_flat_terrain');
  assert.match(custom.code, /SURFACE_BLOCK = "minecraft:emerald_block"/);
  assert.match(custom.code, /LAYER_Y = 7/);
  assert.equal(terrainDocument(custom).id, 'param_flat_terrain');
  const fallback = terrainParameterizedFlat('not-a-block', '999');
  assert.match(fallback.code, /SURFACE_BLOCK = "minecraft:stone"/);
  assert.match(fallback.code, /LAYER_Y = 0/);
});

test('terrain spawn preview parses OK and NONE output', () => {
  assert.deepEqual(parseTerrainSpawn('OK terrain-spawn id=spawn_terrain x=7 y=6 z=9\n'),
    { x: 7, y: 6, z: 9 });
  assert.equal(parseTerrainSpawn('NONE terrain-spawn id=pattern_terrain seed=1729\n'), null);
  assert.throws(() => parseTerrainSpawn('unexpected'), /terrain-spawn/);
});

test('terrain pack document loads back into the editor draft', async () => {
  const dir = await fs.mkdtemp(path.join(os.tmpdir(), 'glab-terrain-pack-'));
  try {
    const starter = terrainStarter();
    await fs.writeFile(path.join(dir, 'terrain-document.json'), JSON.stringify(terrainDocument(starter)), 'utf8');
    assert.deepEqual(await loadTerrainPackDraft(dir), starter);
  } finally {
    await fs.rm(dir, { recursive: true, force: true });
  }
});

test('terrain document save/read on disk round-trips', async () => {
  const dir = await fs.mkdtemp(path.join(os.tmpdir(), 'glab-terrain-doc-'));
  try {
    const starter = terrainStarter();
    const file = path.join(dir, 'saved.terrain.json');
    assert.equal(await saveTerrainDocumentDraft(file, starter), file);
    assert.deepEqual(await readTerrainDocumentDraft(file), starter);
  } finally {
    await fs.rm(dir, { recursive: true, force: true, maxRetries: 10, retryDelay: 100 });
  }
});

function volume() {
  const rows = [];
  for (let y = MAX_Y - 1; y >= MIN_Y; y--) {
    for (let z = 0; z < 16; z++) {
      for (let x = 0; x < 16; x++) {
        let state = air;
        if (x === 7 && z === 9) {
          if (y === 0) state = gold;
          if (y === 319) state = log;
        }
        if (x === 8 && z === 9) {
          if (y === 0) state = gold;
          if (y === 1) state = 'minecraft:cave_air';
        }
        rows.push(`${-16 + x}\t${y}\t${32 + z}\t${state}`);
      }
    }
  }
  return rows;
}

test('terrain preview slices signed coordinates and finds top blocks outside the XY window', () => {
  const data = parseTerrainPreview(volume().join('\r\n') + '\r\n', view);
  const stateAt = (matrix, x, row) => data.palette[matrix.cells[row * matrix.width + x]].state;
  assert.deepEqual([data.x0, data.z0, data.blocks, data.nonAir], [-16, 32, 98304, 3]);
  assert.deepEqual([data.xy.width, data.xy.height], [16, 4]);
  assert.equal(stateAt(data.xy, 7, 2), gold);
  assert.equal(stateAt(data.xy, 7, 1), air);
  assert.equal(stateAt(data.xz, 7, 9), gold);
  assert.equal(stateAt(data.top, 7, 9), log);
  assert.equal(data.topYByColumn[9 * 16 + 7], 319);
  assert.equal(data.topYByColumn[9 * 16 + 8], 0);
  assert.equal(data.topYByColumn[0], null);
});

test('terrain preview rejects incomplete, duplicate and out-of-chunk TSV', () => {
  const rows = volume();
  assert.throws(() => parseTerrainPreview(rows.slice(1).join('\n'), view), /expected 98304 rows/);
  const firstRow = rows[0];
  rows[0] = rows[1];
  assert.throws(() => parseTerrainPreview(rows.join('\n'), view), /duplicate coordinate/);
  rows[0] = firstRow.replace(/^-16/, '-17');
  assert.throws(() => parseTerrainPreview(rows.join('\n'), view), /invalid row 1/);
});

test('terrain colors use block identity, air transparency and deterministic fallback', () => {
  assert.equal(blockColor(air), null);
  assert.equal(blockColor('minecraft:void_air'), null);
  assert.equal(blockColor(log), '#9c7046');
  assert.match(blockColor('example:unmapped'), /^hsl\(/);
  assert.equal(blockColor('example:unmapped[prop=x]'), blockColor('example:unmapped'));
});

test('terrain input preserves signed long seeds and validates document IDs, class paths and slices', () => {
  const draft = terrainStarter();
  const document = terrainDocument(draft);
  assert.equal(document.source.files['generatorlab/testing/PatternTerrain.java'], draft.code);
  assert.equal(validateTerrainView(view).seed, '9007199254740993');
  assert.equal(validateTerrainView({ ...view, seed: '-9223372036854775808' }).seed, '-9223372036854775808');
  assert.throws(() => validateTerrainView({ ...view, seed: '9223372036854775808' }), /Seed/);
  assert.throws(() => validateTerrainView({ ...view, localZ: 16 }), /局部 Z/);
  assert.throws(() => validateTerrainView({ ...view, bottomY: 3 }), /竖直窗口/);
  assert.throws(() => validateTerrainView({ ...view, chunkX: 134217728 }), /Chunk X\/Z/);
  assert.throws(() => terrainDocument({ ...draft, id: '../escape' }), /地形 ID/);
  assert.throws(() => terrainDocument({ ...draft, entryClass: 'a/Path' }), /Java 入口类/);
  assert.throws(() => terrainDocument({ ...draft, entryClass: 'x'.repeat(196) }), /源码路径/);
});
