import test from 'node:test';
import assert from 'node:assert/strict';
import { promises as fs } from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { publishLibraryPackage, validateH1VersionDirectory } from '../dist/publish.js';

const HASH = 'a'.repeat(64);
const DOC = 'b'.repeat(64);

test('publish is atomic-ish, idempotent for a verified hash, and replaces a corrupt target', async () => {
  const temp = await fs.mkdtemp(path.join(os.tmpdir(), 'generatorlab-publish-'));
  try {
    const version = path.join(temp, 'versions', '26.3-A FarLands');
    const out = path.join(temp, 'bundle');
    await fs.mkdir(out, { recursive: true });
    const manifest = { id: 'demo', documentHash: DOC, bundleHash: HASH };
    await fs.writeFile(path.join(out, 'manifest.json'), JSON.stringify(manifest));
    await fs.writeFile(path.join(out, 'generator.json'), '{"id":"demo"}');
    const first = await publishLibraryPackage(version, out, manifest);
    assert.equal(first.created, true);
    assert.equal(await fs.readFile(path.join(first.packageDir, 'generator.json'), 'utf8'), '{"id":"demo"}');
    const second = await publishLibraryPackage(version, out, manifest);
    assert.equal(second.created, false);
    // A corrupt directory at the same hash is moved aside and replaced.
    await fs.writeFile(path.join(first.packageDir, 'manifest.json'), '{corrupt');
    const repaired = await publishLibraryPackage(version, out, manifest);
    assert.equal(repaired.created, true);
    assert.equal(JSON.parse(await fs.readFile(path.join(repaired.packageDir, 'manifest.json'), 'utf8')).bundleHash, HASH);
    const leftovers = (await fs.readdir(path.dirname(repaired.packageDir))).filter((n) => n.startsWith(HASH + '.'));
    assert.deepEqual(leftovers, []);
  } finally {
    await fs.rm(temp, { recursive: true, force: true });
  }
});

test('version validation rejects arbitrary folders and accepts a version with H1 mod evidence', async () => {
  const temp = await fs.mkdtemp(path.join(os.tmpdir(), 'generatorlab-version-'));
  try {
    const bad = path.join(temp, 'not-a-version');
    await fs.mkdir(bad, { recursive: true });
    await assert.rejects(validateH1VersionDirectory(bad), /缺少有效版本 JSON/);
    const version = path.join(temp, '26.3-H1 Test');
    await fs.mkdir(path.join(version, 'mods'), { recursive: true });
    const metadata = { id: '26.3-H1 Test', mainClass: 'net.fabricmc.loader.impl.launch.knot.KnotClient', libraries: [{ name: 'x:y:1' }] };
    await fs.writeFile(path.join(version, '26.3-H1 Test.json'), JSON.stringify(metadata));
    await fs.writeFile(path.join(version, '26.3-H1 Test.jar'), 'jar');
    await assert.rejects(validateH1VersionDirectory(version), /找不到 farlands-g1/);
    await fs.writeFile(path.join(version, 'mods', 'farlands-g1-mod-1.1.0.jar'), 'mod');
    const checked = await validateH1VersionDirectory(version);
    assert.equal(checked.versionId, '26.3-H1 Test');
    assert.match(checked.modJar, /farlands-g1-mod-1\.1\.0\.jar$/);
  } finally {
    await fs.rm(temp, { recursive: true, force: true });
  }
});
