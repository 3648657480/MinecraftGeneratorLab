import assert from 'node:assert/strict';
import { promises as fs } from 'node:fs';
import path from 'node:path';
import test from 'node:test';
import { fileURLToPath } from 'node:url';
import { buildZip } from '../dist/install.js';
import { jarEntries } from '../dist/jar.js';
import { exportWorldZip, installWorldProfile } from '../dist/world-install.js';
import {
  buildWorldPack, defaultWorldProfile, DIMENSIONS_FILE, mergeDimensions, readWorldBases,
  validateWorldProfile, WORLD_README,
} from '../dist/world.js';

const bases = {
  dimensionType: { height: 384, attributes: { 'minecraft:test': true } },
  noiseSettings: { noise: { min_y: -64, height: 384 }, noise_router: { final_density: 0.25 }, material_rule: {} },
};
const clientJar = () => buildZip(Object.entries({
  'version.json': { id: '26.3', pack_version: { data_major: 121 } },
  'data/minecraft/dimension_type/overworld.json': bases.dimensionType,
  'data/minecraft/worldgen/noise_settings/overworld.json': bases.noiseSettings,
}).map(([name, value]) => ({ name, data: Buffer.from(JSON.stringify(value)) })), new Date());

test('defaults are valid and independent', () => {
  const profile = defaultWorldProfile();
  validateWorldProfile(profile);
  profile.dimensionType.height = 16;
  assert.equal(defaultWorldProfile().dimensionType.height, 384);
});

test('profile validation rejects unsafe IDs, invalid ranges, and wrong value types', () => {
  for (const dimensionId of ['unqualified', 'ns:/absolute', 'ns:dir//nested', 'ns:../escape',
    'ns:dir/./name', 'ns:windows\\escape', 'ns:con', 'ns:trailing.', 'ns:line\n', '..:valid']) {
    assert.throws(() => validateWorldProfile({ ...defaultWorldProfile(), dimensionId }), /dimensionId/);
  }
  for (const [group, field, value] of [
    ['dimensionType', 'minY', -65], ['dimensionType', 'minY', 2016],
    ['dimensionType', 'height', 0], ['dimensionType', 'height', 385],
    ['dimensionType', 'logicalHeight', 385], ['dimensionType', 'logicalHeight', 0],
    ['dimensionType', 'ambientLight', Infinity], ['dimensionType', 'ambientLight', -1],
    ['dimensionType', 'hasSkylight', 'true'], ['noiseSettings', 'disableMobGeneration', null],
    ['noiseSettings', 'seaLevel', 320], ['noiseSettings', 'seaLevel', -65],
    ['noiseSettings', 'biome', 'Plains'], ['noiseSettings', 'defaultBlock', 'stone'],
    ['noiseSettings', 'defaultFluid', 'minecraft:water:extra'],
  ]) {
    const profile = defaultWorldProfile();
    profile[group][field] = value;
    assert.throws(() => validateWorldProfile(profile), new RegExp(field === 'minY' && value === 2016 ? 'height' : field));
  }
  const profile = defaultWorldProfile();
  Object.assign(profile.dimensionType, { minY: -2032, height: 4064, logicalHeight: 4064 });
  profile.noiseSettings.seaLevel = 2031;
  validateWorldProfile(profile);
  assert.throws(() => validateWorldProfile({ ...profile, schema: 'unknown' }), /schema/);
});

test('26.3 JAR bases and profile overrides produce a complete datapack', () => {
  const profile = defaultWorldProfile();
  profile.dimensionId = 'glab:terrain/nested';
  profile.name = 'Nested terrain';
  Object.assign(profile.dimensionType, {
    minY: -32, height: 256, logicalHeight: 240, ambientLight: 0.5, hasSkylight: false, hasCeiling: true,
  });
  Object.assign(profile.noiseSettings, {
    seaLevel: 80, defaultBlock: 'minecraft:deepslate', defaultFluid: 'minecraft:lava',
    disableMobGeneration: true, biome: 'minecraft:desert',
  });
  const fromJar = readWorldBases(clientJar(), profile.dimensionId);
  assert.deepEqual(fromJar, bases);
  assert.throws(() => readWorldBases(clientJar(), 'minecraft:overworld'), /collides/);
  const pack = buildWorldPack(profile, fromJar);
  const read = (file) => JSON.parse(pack.datapack[pack.packPath + '/' + file]);
  assert.equal(Object.keys(pack.datapack).length, 4);
  assert.deepEqual(read('pack.mcmeta'), { pack: { description: profile.name, min_format: 121, max_format: 121 } });
  assert.deepEqual(read('data/glab/dimension_type/terrain/nested.json'), {
    ...bases.dimensionType, min_y: -32, height: 256, logical_height: 240, ambient_light: 0.5,
    has_skylight: false, has_ceiling: true,
  });
  assert.deepEqual(read('data/glab/worldgen/noise_settings/terrain/nested.json'), {
    ...bases.noiseSettings, noise: { min_y: -32, height: 256 }, sea_level: 80,
    default_block: 'minecraft:deepslate', default_fluid: 'minecraft:lava', disable_mob_generation: true,
  });
  assert.deepEqual(read('data/glab/dimension/terrain/nested.json'), {
    type: profile.dimensionId,
    generator: { type: 'minecraft:noise', settings: profile.dimensionId,
      biome_source: { type: 'minecraft:fixed', biome: 'minecraft:desert' } },
  });
  assert.match(pack.readme, /execute in glab:terrain\/nested run tp/);
  assert.equal(pack.packName, buildWorldPack(profile, bases).packName);
  assert.notEqual(pack.packName, buildWorldPack({ ...profile, dimensionId: 'glab:terrain-nested' }, bases).packName);
});

test('dimensions merge preserves ids and metadata, deduplicates, and rejects malformed input', () => {
  const existing = { schema: 'generatorlab.dimensions/1', dimensions: ['other:dimension'], metadata: true };
  const merged = mergeDimensions(existing, 'glab:nested/a');
  assert.deepEqual(JSON.parse(merged), { ...existing, dimensions: ['other:dimension', 'glab:nested/a'] });
  assert.equal(mergeDimensions(JSON.parse(merged), 'glab:nested/a'), merged);
  assert.throws(() => mergeDimensions(null, 'glab:valid'), /dimensions.json/);
  assert.throws(() => mergeDimensions({ ...existing, dimensions: [4] }, 'glab:valid'), /Existing dimension ID/);
});

test('export and install preserve existing files and roll back a failed pack publication', async (t) => {
  const buildDir = fileURLToPath(new URL('../../build/generatorlab/v3/', import.meta.url));
  await fs.mkdir(buildDir, { recursive: true });
  const version = await fs.mkdtemp(path.join(buildDir, 'world-test-'));
  t.after(() => fs.rm(version, { recursive: true, force: true }));
  await fs.writeFile(path.join(version, 'fixture.json'), JSON.stringify({
    id: 'fixture', mainClass: 'net.fabricmc.loader.impl.launch.knot.KnotClient', inheritsFrom: '26.3',
    libraries: [{ name: 'net.fabricmc:fabric-loader:0.19.5' }],
  }));
  await fs.writeFile(path.join(version, 'fixture.jar'), clientJar());
  const profile = defaultWorldProfile();
  const dest = path.join(version, 'world.zip');
  const exported = await exportWorldZip(profile, version, dest);
  const entries = jarEntries(await fs.readFile(dest));
  assert.deepEqual([...entries.keys()], exported.entries);
  assert.equal(entries.size, 6);
  assert.deepEqual(JSON.parse(entries.get(DIMENSIONS_FILE)(1024)).dimensions, [profile.dimensionId]);
  await assert.rejects(exportWorldZip(profile, version, dest), /already exists/);
  await assert.rejects(installWorldProfile(profile, version), /saves/);

  const world = path.join(version, 'saves', 'world');
  const unrelated = path.join(world, 'datapacks', 'unrelated');
  await fs.mkdir(unrelated, { recursive: true });
  await assert.rejects(installWorldProfile(profile, world), /level.dat/);
  await fs.writeFile(path.join(world, 'level.dat'), 'fixture');
  await fs.writeFile(path.join(unrelated, 'pack.mcmeta'), 'unrelated');
  const config = path.join(world, DIMENSIONS_FILE);
  await fs.mkdir(path.dirname(config));
  const original = mergeDimensions(undefined, 'other:dimension');
  await fs.writeFile(config, original);
  const rename = fs.rename;
  const fake = t.mock.method(fs, 'rename', async (source, destination) => {
    if (path.basename(source).startsWith('.generatorlab-world-')) throw new Error('pack publication failed');
    return rename(source, destination);
  });
  await assert.rejects(installWorldProfile(profile, world), /pack publication failed/);
  fake.mock.restore();
  assert.equal(await fs.readFile(config, 'utf8'), original);
  assert.deepEqual((await fs.readdir(world)).sort(), ['datapacks', 'generatorlab-export', 'level.dat']);
  assert.deepEqual(await fs.readdir(path.dirname(unrelated)), ['unrelated']);

  const installed = await installWorldProfile(profile, world);
  assert.deepEqual(JSON.parse(await fs.readFile(config, 'utf8')).dimensions, ['other:dimension', profile.dimensionId]);
    assert.match(await fs.readFile(path.join(world, WORLD_README), 'utf8'), /generatorlab_runtime（含 GL3\.02/);
  assert.equal(await fs.readFile(path.join(unrelated, 'pack.mcmeta'), 'utf8'), 'unrelated');
  await assert.rejects(installWorldProfile(profile, world), /Datapack already exists/);
  assert.equal(JSON.parse(await fs.readFile(path.join(installed.packDir, 'pack.mcmeta'), 'utf8')).pack.min_format, 121);
});
