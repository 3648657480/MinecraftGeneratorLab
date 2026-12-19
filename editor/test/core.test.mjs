import test from 'node:test';
import assert from 'node:assert/strict';
import { createRequire } from 'node:module';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const require = createRequire(import.meta.url);
const { CoreBridge } = require('../dist/core.js');
const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..', '..');
const bridge = new CoreBridge(root);

test('Java core exposes three described templates', async () => {
  const templates = await bridge.templates();
  assert.equal(templates.length, 3);
  assert.deepEqual(templates.map((t) => t.id).sort(),
    ['heightfield.fbm', 'island.fbm3d', 'mountain.ridged']);
  for (const template of templates) {
    assert.equal(template.version, 1);
    assert.ok(template.parameters.length >= 7);
    for (const parameter of template.parameters) {
      assert.equal(typeof parameter.defaultValue, 'number');
      assert.ok(parameter.min <= parameter.defaultValue);
      assert.ok(parameter.defaultValue <= parameter.max);
    }
  }
});

test('presets are valid generatorlab.instance/1 files', async () => {
  const presets = await bridge.presets();
  assert.ok(presets.length >= 3);
  for (const preset of presets) {
    assert.equal(preset.instance.schema, 'generatorlab.instance/1');
    assert.match(preset.instance.id, /^[a-z][a-z0-9_]{1,31}$/);
  }
});

test('preview compiles a template instance and is deterministic', async () => {
  const templates = await bridge.templates();
  const template = templates.find((t) => t.id === 'heightfield.fbm');
  assert.ok(template);
  const parameters = Object.fromEntries(template.parameters.map((p) => [p.key, p.defaultValue]));
  const instance = {
    schema: 'generatorlab.instance/1',
    template: template.id,
    templateVersion: template.version,
    id: 'editor_smoke',
    name: 'Editor Smoke',
    parameters,
  };
  const view = {
    seed: 1729, xOrigin: -8, zOrigin: -8, verticalBottomY: 32, sliceY: 64, width: 16, height: 12,
  };
  const first = await bridge.preview(instance, view);
  const second = await bridge.preview(instance, view);
  assert.deepEqual(first, second);
  assert.equal(first.xy.values.length, 16 * 12);
  assert.equal(first.xz.values.length, 16 * 12);
  assert.equal(first.xy.nonFinite, 0);
  assert.match(first.xy.documentHash, /^[0-9a-f]{64}$/);
  assert.ok(first.xy.documentHash === first.xz.documentHash);
});
