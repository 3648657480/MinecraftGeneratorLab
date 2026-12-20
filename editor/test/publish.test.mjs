import test from 'node:test';
import assert from 'node:assert/strict';
import { promises as fs } from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { publishLibraryPackage, validateFabric263VersionDirectory } from '../dist/publish.js';

const HASH = 'a'.repeat(64);
const DOC = 'b'.repeat(64);

test('publish is atomic-ish, idempotent for a verified hash, and replaces a corrupt target', async () => {
  const temp = await fs.mkdtemp(path.join(os.tmpdir(), 'generatorlab-publish-'));
  try {
    const version = path.join(temp, 'versions', '26.3-A FarLands');
    await fs.mkdir(version, { recursive: true });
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
    await fs.unlink(path.join(first.packageDir, 'generator.json'));
    assert.equal((await publishLibraryPackage(version, out, manifest)).created, true);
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

test('version validation accepts only Minecraft 26.3 + Fabric Loader 0.19.5 with a version jar', async () => {
  const temp = await fs.mkdtemp(path.join(os.tmpdir(), 'generatorlab-version-'));
  try {
    const bad = path.join(temp, 'not-a-version');
    await fs.mkdir(bad, { recursive: true });
    await assert.rejects(validateFabric263VersionDirectory(bad), /缺少有效版本 JSON/);
    const version = path.join(temp, '26.3-Fabric 0.19.5');
    await fs.mkdir(version, { recursive: true });
    const metadata = {
      id: '26.3-Fabric 0.19.5', clientVersion: '26.3',
      mainClass: 'net.fabricmc.loader.impl.launch.knot.KnotClient',
      libraries: [{ name: 'net.fabricmc:fabric-loader:0.19.5' }],
    };
    await fs.writeFile(path.join(version, '26.3-Fabric 0.19.5.json'), JSON.stringify(metadata));
    await assert.rejects(validateFabric263VersionDirectory(version), /缺少版本 jar/);
    await fs.writeFile(path.join(version, '26.3-Fabric 0.19.5.jar'), 'jar');
    const checked = await validateFabric263VersionDirectory(version);
    assert.equal(checked.versionId, '26.3-Fabric 0.19.5');
    assert.equal(checked.loaderVersion, '0.19.5');
    assert.equal(checked.clientVersion, '26.3');
    await fs.writeFile(path.join(version, '26.3-Fabric 0.19.5.json'),
      JSON.stringify({ ...metadata, clientVersion: '26.2' }));
    await assert.rejects(validateFabric263VersionDirectory(version), /仅支持 Minecraft 26\.3/);
    // A folder/id that merely says 26.3 is not enough: the JSON must carry the MC version.
    await fs.writeFile(path.join(version, '26.3-Fabric 0.19.5.json'),
      JSON.stringify({ id: metadata.id, mainClass: metadata.mainClass, libraries: metadata.libraries }));
    await assert.rejects(validateFabric263VersionDirectory(version), /版本信息缺失或冲突/);
    await fs.writeFile(path.join(version, '26.3-Fabric 0.19.5.json'),
      JSON.stringify({ id: metadata.id, mainClass: metadata.mainClass, libraries: metadata.libraries, inheritsFrom: '26.3' }));
    assert.equal((await validateFabric263VersionDirectory(version)).clientVersion, '26.3');
    // HMCL merged profiles keep the base game version in patches[] (not clientVersion/inheritsFrom).
    await fs.writeFile(path.join(version, '26.3-Fabric 0.19.5.json'),
      JSON.stringify({
        id: metadata.id, mainClass: metadata.mainClass, libraries: metadata.libraries,
        patches: [{ id: 'game', version: '26.3' }, { id: 'fabric', version: '0.19.5' }],
      }));
    assert.equal((await validateFabric263VersionDirectory(version)).clientVersion, '26.3');
    await fs.writeFile(path.join(version, '26.3-Fabric 0.19.5.json'),
      JSON.stringify({
        id: metadata.id, mainClass: metadata.mainClass, libraries: metadata.libraries,
        patches: [{ id: 'game', version: '26.2' }, { id: 'fabric', version: '0.19.5' }],
      }));
    await assert.rejects(validateFabric263VersionDirectory(version), /仅支持 Minecraft 26\.3/);
    await fs.writeFile(path.join(version, '26.3-Fabric 0.19.5.json'),
      JSON.stringify({ ...metadata, libraries: [{ name: 'net.fabricmc:fabric-loader:0.19.4' }] }));
    await assert.rejects(validateFabric263VersionDirectory(version), /仅支持 Fabric Loader 0\.19\.5/);
  } finally {
    await fs.rm(temp, { recursive: true, force: true });
  }
});


test('malicious metadata cannot select an adjacent jar and conflicting profiles are rejected', async () => {
  const temp = await fs.mkdtemp(path.join(os.tmpdir(), 'generatorlab-jar-boundary-'));
  try {
    const dir = path.join(temp, 'A');
    const other = path.join(temp, 'Other');
    await fs.mkdir(dir);
    await fs.mkdir(other);
    const outsideJar = path.join(other, 'Other.jar');
    await fs.writeFile(outsideJar, 'sentinel');
    const metadata = {
      id: '../Other/Other', mainClass: 'net.fabricmc.loader.impl.launch.knot.KnotClient',
      patches: [{ id: 'game', version: '26.3' }, { id: 'fabric', version: '0.19.5' }],
    };
    const json = path.join(dir, 'A.json');
    await fs.writeFile(json, JSON.stringify(metadata));
    await assert.rejects(validateFabric263VersionDirectory(dir), /Unsafe version id/);
    assert.equal(await fs.readFile(outsideJar, 'utf8'), 'sentinel');
    await fs.writeFile(path.join(dir, 'A.jar'), 'local');
    await fs.writeFile(json, '\uFEFF' + JSON.stringify({ ...metadata, id: 'B' }));
    assert.equal((await validateFabric263VersionDirectory(dir)).jar, path.join(dir, 'A.jar'));
    await fs.writeFile(path.join(dir, 'B.jar'), 'ambiguous');
    await assert.rejects(validateFabric263VersionDirectory(dir), /Conflicting version jars/);
    await fs.writeFile(path.join(dir, 'B.json'), JSON.stringify({ ...metadata, id: 'B' }));
    await assert.rejects(validateFabric263VersionDirectory(dir), /Conflicting version JSON/);
  } finally {
    await fs.rm(temp, { recursive: true, force: true });
  }
});
