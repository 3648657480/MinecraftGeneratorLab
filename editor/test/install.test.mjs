import test from 'node:test';
import assert from 'node:assert/strict';
import { promises as fs } from 'node:fs';
import { createHash } from 'node:crypto';
import os from 'node:os';
import path from 'node:path';
import {
  deleteVersionGenerator,
  exportGeneratorZip,
  installH1Version,
  installStandaloneVersion,
  listVersionGenerators,
  validateExportPath,
} from '../dist/install.js';

const HASH = 'a'.repeat(64);
const DOC = 'b'.repeat(64);

function jar(files) {
  const local = [];
  const central = [];
  let offset = 0;
  for (const [name, content] of Object.entries(files)) {
    const filename = Buffer.from(name);
    const data = Buffer.from(content);
    const entry = Buffer.alloc(30);
    entry.writeUInt32LE(0x04034b50);
    entry.writeUInt32LE(data.length, 18);
    entry.writeUInt32LE(data.length, 22);
    entry.writeUInt16LE(filename.length, 26);
    const descriptor = Buffer.alloc(46);
    descriptor.writeUInt32LE(0x02014b50);
    descriptor.writeUInt32LE(data.length, 20);
    descriptor.writeUInt32LE(data.length, 24);
    descriptor.writeUInt16LE(filename.length, 28);
    descriptor.writeUInt32LE(offset, 42);
    local.push(entry, filename, data);
    central.push(descriptor, filename);
    offset += entry.length + filename.length + data.length;
  }
  const end = Buffer.alloc(22);
  end.writeUInt32LE(0x06054b50);
  end.writeUInt16LE(central.length / 2, 8);
  end.writeUInt16LE(central.length / 2, 10);
  end.writeUInt32LE(central.reduce((size, part) => size + part.length, 0), 12);
  end.writeUInt32LE(offset, 16);
  return Buffer.concat([...local, ...central, end]);
}

function clientJar(revision) {
  return jar(Object.fromEntries(['net/minecraft/world/level/ChunkPos', 'net/minecraft/core/SectionPos',
    'net/minecraft/world/level/levelgen/Aquifer$NoiseBasedAquifer'].map(name =>
    [name + '.class', [0xca, 0xfe, 0xba, 0xbe, revision]])));
}

async function makeVersion(root, name = '26.3-Fabric 0.19.5') {
  const dir = path.join(root, 'versions', name);
  await fs.mkdir(path.join(dir, 'mods'), { recursive: true });
  const metadata = {
    id: name,
    clientVersion: '26.3',
    mainClass: 'net.fabricmc.loader.impl.launch.knot.KnotClient',
    libraries: [{ name: 'net.fabricmc:fabric-loader:0.19.5' }],
  };
  await fs.writeFile(path.join(dir, name + '.json'), JSON.stringify(metadata));
  await fs.writeFile(path.join(dir, name + '.jar'), clientJar(1));
  return dir;
}

async function makeBundle(root, id = 'demo', bundleHash = HASH, documentHash = DOC) {
  const out = path.join(root, 'bundle-' + id);
  await fs.mkdir(path.join(out, 'classes'), { recursive: true });
  const manifest = { id, documentHash, bundleHash, classHashes: {} };
  await fs.writeFile(path.join(out, 'manifest.json'), JSON.stringify(manifest));
  await fs.writeFile(path.join(out, 'generator.json'), JSON.stringify({ id, name: 'Demo Generator', schema: 'generatorlab.document/1' }));
  await fs.writeFile(path.join(out, 'classes', 'Demo.class'), Buffer.from([0xca, 0xfe, 0xba, 0xbe]));
  return { out, manifest };
}

test('H1 install backs up the jar, applies a patched jar, installs mod/package/README, and is idempotent', async () => {
  const temp = await fs.mkdtemp(path.join(os.tmpdir(), 'generatorlab-install-h1-'));
  try {
    const versionDir = await makeVersion(temp);
    const { out, manifest } = await makeBundle(temp, 'h1demo');
    await fs.writeFile(path.join(versionDir, 'mods', 'fabric-api-0.170.0+26.3.jar'), 'fabric-api-bytes');
    const h1ModJar = path.join(temp, 'farlands-g1-mod-test.jar');
    const patcherJar = path.join(temp, 'patcher-test.jar');
    await fs.writeFile(h1ModJar, 'h1-mod-bytes');
    await fs.writeFile(patcherJar, 'patcher-bytes');
    let calls = 0;
    const runPatcher = async ({ inputJar, outputJar }) => {
      calls++;
      assert.deepEqual(await fs.readFile(inputJar), clientJar(1));
      await fs.writeFile(outputJar, clientJar(2));
      return { stdout: 'Scanned 7 classes, patched 3:\n', stderr: '' };
    };
    const first = await installH1Version({
      versionDir, outDir: out, manifest, h1ModJar, patcherJar, runPatcher,
    });
    assert.equal(first.mode, 'h1');
    assert.equal(first.patchedNow, true);
    assert.equal(first.alreadyPatched, false);
    assert.equal(first.patchedClasses, 3);
    assert.equal(calls, 1);
    const backup = first.jar + '.before-generatorlab';
    assert.deepEqual(await fs.readFile(backup), clientJar(1));
    assert.deepEqual(await fs.readFile(first.jar), clientJar(2));
    assert.ok((await fs.readFile(first.jar)).subarray(0, 4).equals(Buffer.from([0x50, 0x4b, 0x03, 0x04])));
    assert.ok(await fs.readFile(first.modJar, 'utf8') === 'h1-mod-bytes');
    assert.ok(await fs.readFile(path.join(first.packageDir, 'manifest.json'), 'utf8'));
    assert.equal(first.disabledMods.length, 1);
    assert.match(path.basename(first.disabledMods[0]), /^fabric-api-0\.170\.0\+26\.3\.jar\.disabled$/);
    assert.equal(await fs.readFile(first.disabledMods[0], 'utf8'), 'fabric-api-bytes');
    assert.ok(!(await fs.readdir(path.join(versionDir, 'mods'))).includes('fabric-api-0.170.0+26.3.jar'));
    const readme = await fs.readFile(first.readmePath, 'utf8');
    assert.match(readme, /法律声明/);
    assert.match(readme, /lab:h1demo@/);
    assert.match(readme, /\.before-generatorlab/);
    assert.match(readme, /已自动禁用.*fabric-api-0\.170\.0\+26\.3\.jar\.disabled/);
    const marker = JSON.parse(await fs.readFile(path.join(versionDir, 'GENERATORLAB-H1-INSTALL.json'), 'utf8'));
    assert.equal(marker.patchedJarSha256.length, 64);
    const second = await installH1Version({
      versionDir, outDir: out, manifest, h1ModJar, patcherJar,
      runPatcher: async () => { throw new Error('must not re-patch an already patched version'); },
    });
    assert.equal(second.patchedNow, false);
    assert.equal(second.alreadyPatched, true);
    assert.equal(second.patchedClasses, 3);
    assert.equal(calls, 1);
    const other = await makeBundle(temp, 'h1second', 'c'.repeat(64), 'd'.repeat(64));
    const third = await installH1Version({
      versionDir, outDir: other.out, manifest: other.manifest, h1ModJar, patcherJar,
      runPatcher: async () => { throw new Error('a second generator must not re-patch H1'); },
    });
    assert.equal(third.patchedNow, false);
    assert.equal(third.alreadyPatched, true);
    assert.ok(await fs.readFile(path.join(first.packageDir, 'manifest.json'), 'utf8'));
    assert.ok(await fs.readFile(path.join(third.packageDir, 'manifest.json'), 'utf8'));
    const multiReadme = await fs.readFile(third.readmePath, 'utf8');
    assert.match(multiReadme, /lab:h1demo@/);
    assert.match(multiReadme, /lab:h1second@/);
    assert.doesNotMatch(multiReadme, /exact_terrain=true +#/);
    const request = { versionDir, outDir: out, manifest, h1ModJar, patcherJar, runPatcher };
    const markerPath = path.join(versionDir, 'GENERATORLAB-H1-INSTALL.json');
    const goodMarker = await fs.readFile(markerPath, 'utf8');
    await fs.writeFile(markerPath, JSON.stringify({ ...JSON.parse(goodMarker), backupJar: '../escape.jar' }));
    await assert.rejects(installH1Version(request), /备份文件名/);
    await fs.writeFile(markerPath, goodMarker);
    await fs.writeFile(first.modJar, 'different-mod');
    const repaired = await installH1Version(request);
    assert.equal(repaired.alreadyPatched, true);
    assert.equal(await fs.readFile(first.modJar, 'utf8'), 'h1-mod-bytes');
    const h1ModV2 = path.join(temp, 'farlands-g1-mod-test-v2.jar');
    await fs.writeFile(h1ModV2, 'h1-mod-bytes-v2');
    const upgraded = await installH1Version({ ...request, h1ModJar: h1ModV2 });
    assert.equal(upgraded.alreadyPatched, true);
    assert.equal(await fs.readFile(upgraded.modJar, 'utf8'), 'h1-mod-bytes-v2');
    const upgradedMarker = JSON.parse(await fs.readFile(markerPath, 'utf8'));
    assert.equal(upgradedMarker.h1ModSha256, createHash('sha256').update('h1-mod-bytes-v2').digest('hex'));
    await fs.writeFile(patcherJar, 'different-patcher');
    await assert.rejects(installH1Version({ ...request, h1ModJar: h1ModV2 }), /artifact SHA-256 mismatch/);
    await fs.writeFile(patcherJar, 'patcher-bytes');
    await fs.writeFile(backup, 'corrupt-backup');
    await assert.rejects(installH1Version(request), /backup SHA-256 mismatch/);
    await fs.unlink(backup);
    await assert.rejects(installH1Version(request), /ENOENT/);
    assert.deepEqual(await fs.readFile(first.jar), clientJar(2));
    assert.equal(calls, 1);
  } finally {
    await fs.rm(temp, { recursive: true, force: true, maxRetries: 10, retryDelay: 100 });
  }
});

test('standalone install writes the runtime mod, package and README; rejects an H1-marked version', async () => {
  const temp = await fs.mkdtemp(path.join(os.tmpdir(), 'generatorlab-install-standalone-'));
  try {
    const versionDir = await makeVersion(temp);
    const { out, manifest } = await makeBundle(temp, 'stdemo');
    const runtimeJar = path.join(temp, 'generatorlab-standalone-test.jar');
    await fs.writeFile(runtimeJar, 'runtime-bytes');
    const result = await installStandaloneVersion({ versionDir, outDir: out, manifest, runtimeJar });
    assert.equal(result.mode, 'standalone');
    assert.equal(await fs.readFile(result.modJar, 'utf8'), 'runtime-bytes');
    assert.ok(await fs.readFile(path.join(result.packageDir, 'generator.json'), 'utf8'));
    const readme = await fs.readFile(result.readmePath, 'utf8');
    assert.match(readme, /法律声明/);
    assert.match(readme, new RegExp('generator=stdemo@' + HASH));
    assert.doesNotMatch(readme, /删除.*runtime 模组/);
    assert.ok(!(await fs.readdir(versionDir)).includes('.before-generatorlab'));
    // A second generator in the same version reuses an identical existing runtime.
    const other = await makeBundle(temp, 'stdemo2', 'c'.repeat(64), 'd'.repeat(64));
    const runtimeJar2 = path.join(temp, 'generatorlab-standalone-test2.jar');
    await fs.writeFile(runtimeJar2, 'runtime-bytes');
    const second = await installStandaloneVersion({ versionDir, outDir: other.out, manifest: other.manifest, runtimeJar: runtimeJar2 });
    assert.equal(second.modJar, result.modJar);
    assert.equal(await fs.readFile(second.modJar, 'utf8'), 'runtime-bytes');
    assert.ok(await fs.readFile(path.join(result.packageDir, 'manifest.json'), 'utf8'));
    assert.ok(await fs.readFile(path.join(second.packageDir, 'manifest.json'), 'utf8'));
    const multiReadme = await fs.readFile(second.readmePath, 'utf8');
    assert.match(multiReadme, /lab:stdemo@/);
    assert.match(multiReadme, /lab:stdemo2@/);
    // An incompatible existing runtime is rejected before the package is published.
    await fs.writeFile(result.modJar, 'incompatible-runtime-sentinel');
    const third = await makeBundle(temp, 'stdemo3', 'e'.repeat(64), 'f'.repeat(64));
    await assert.rejects(installStandaloneVersion({ versionDir, outDir: third.out, manifest: third.manifest, runtimeJar }),
      /不兼容/);
    await assert.rejects(fs.stat(path.join(versionDir, 'generatorlab', 'packages', 'stdemo3', 'e'.repeat(64))));
    await fs.unlink(result.modJar);
    await fs.writeFile(path.join(versionDir, 'mods', 'renamed.jar'),
      jar({ 'fabric.mod.json': JSON.stringify({ id: 'generatorlab_runtime' }) }));
    await assert.rejects(installStandaloneVersion({ versionDir, outDir: out, manifest, runtimeJar }), /不兼容/);
    await fs.unlink(path.join(versionDir, 'mods', 'renamed.jar'));
    // Two runtimes are ambiguous and must also be rejected.
    await fs.writeFile(result.modJar, 'runtime-bytes');
    await fs.writeFile(path.join(versionDir, 'mods', 'generatorlab-standalone-extra.jar'), 'runtime-bytes');
    await assert.rejects(installStandaloneVersion({ versionDir, outDir: other.out, manifest: other.manifest, runtimeJar }),
      /多个 GeneratorLab runtime/);
    await fs.writeFile(path.join(versionDir, 'GENERATORLAB-H1-INSTALL.json'), '{}');
    await assert.rejects(installStandaloneVersion({ versionDir, outDir: out, manifest, runtimeJar }), /已打 H1 补丁/);
  } finally {
    await fs.rm(temp, { recursive: true, force: true, maxRetries: 10, retryDelay: 100 });
  }
});

test('export writes a ZIP with all bundle entries and rejects invalid paths', async () => {
  const temp = await fs.mkdtemp(path.join(os.tmpdir(), 'generatorlab-install-zip-'));
  try {
    const { out, manifest } = await makeBundle(temp, 'zipdemo');
    const artifacts = {
      version: 'test', patcherJar: path.join(temp, 'patcher-cli-test.jar'),
      h1ModJar: path.join(temp, 'farlands-g1-mod-test.jar'),
      runtimeJar: path.join(temp, 'generatorlab-standalone-test.jar'),
    };
    for (const file of [artifacts.patcherJar, artifacts.h1ModJar, artifacts.runtimeJar]) {
      await fs.writeFile(file, 'zip-artifact');
    }
    const dest = path.join(temp, 'export.zip');
    const result = await exportGeneratorZip({ outDir: out, manifest, destination: dest, artifacts });
    assert.equal(result.mode, 'export');
    assert.equal(result.filePath, dest);
    const names = result.entries;
    assert.ok(names.includes('README.md'));
    assert.ok(names.includes(`generatorlab/packages/zipdemo/${HASH}/manifest.json`));
    assert.ok(names.includes('standalone/mods/generatorlab-standalone-test.jar'));
    assert.ok(names.includes('h1/mods/farlands-g1-mod-test.jar'));
    assert.ok(names.includes('h1/patcher-cli-test.jar'));
    const zip = await fs.readFile(dest);
    const { jarEntries } = await import('../dist/jar.js');
    const guide = jarEntries(zip).get('README.md')(65536).toString('utf8');
    assert.match(guide, new RegExp('generatorlab/packages/zipdemo/' + HASH));
    assert.match(guide, /Copy-Item -LiteralPath/);
    assert.match(guide, /java .*farlands\.wide=true/);
    assert.match(guide, /Get-FileHash/);
    await assert.rejects(exportGeneratorZip({ outDir: out, manifest, destination: dest, artifacts }), /already exists/);
    await assert.rejects(validateExportPath(path.join(temp, 'export.bin')), /end with/);
    assert.ok(zip.subarray(0, 4).equals(Buffer.from([0x50, 0x4b, 0x03, 0x04])));
    assert.ok(zip.includes(Buffer.from('generatorlab/packages/zipdemo/' + HASH + '/generator.json')));
    await assert.rejects(validateExportPath(''), /不能为空/);
    await assert.rejects(validateExportPath(path.parse(temp).root), /根目录/);
    await assert.rejects(validateExportPath(path.join(temp, 'missing', 'x.zip')), /导出目录不存在/);
    const directory = path.join(temp, 'a-directory');
    await fs.mkdir(directory);
    await assert.rejects(validateExportPath(directory), /是目录/);
    if (process.platform === 'win32') {
      await assert.rejects(validateExportPath(path.join(temp, 'bad<name>.zip')), /文件名非法/);
      await assert.rejects(validateExportPath(path.join(temp, 'CON.zip')), /文件名非法/);
    }
  } finally {
    await fs.rm(temp, { recursive: true, force: true, maxRetries: 10, retryDelay: 100 });
  }
});

test('manager quarantines custom packages even when the id matches a built-in', async () => {
  const temp = await fs.mkdtemp(path.join(os.tmpdir(), 'generatorlab-manage-'));
  try {
    const versionDir = await makeVersion(temp);
    const first = await makeBundle(temp, 'pre118');
    const second = await makeBundle(temp, 'fixed_isles', 'd'.repeat(64), 'e'.repeat(64));
    const runtimeJar = path.join(temp, 'generatorlab-standalone-test.jar');
    await fs.writeFile(runtimeJar, 'runtime-bytes');
    await installStandaloneVersion({ versionDir, outDir: first.out, manifest: first.manifest, runtimeJar });
    await installStandaloneVersion({ versionDir, outDir: second.out, manifest: second.manifest, runtimeJar });
    const packages = path.join(versionDir, 'generatorlab', 'packages');
    const copy = path.join(packages, 'copied', HASH);
    await fs.cp(path.join(packages, 'pre118', HASH), copy, { recursive: true });
    await fs.cp(path.join(packages, 'pre118', HASH), path.join(packages, 'pre118', HASH + '.tmp-test'),
      { recursive: true });
    await assert.rejects(deleteVersionGenerator(versionDir, 'copied', HASH), /installed generator identity/);
    const listed = await listVersionGenerators(versionDir);
    assert.deepEqual(listed.map((entry) => entry.id), ['fixed_isles', 'pre118']);
    assert.match(listed[0].bundleHash, /^d{64}$/);
    const removed = await deleteVersionGenerator(versionDir, 'pre118', HASH);
    assert.deepEqual(removed.entries.map((entry) => entry.id), ['fixed_isles']);
    await assert.rejects(fs.stat(path.join(versionDir, 'generatorlab', 'packages', 'pre118', HASH)), /ENOENT/);
    assert.equal(JSON.parse(await fs.readFile(path.join(removed.removed, 'manifest.json'), 'utf8')).id, 'pre118');
    await assert.rejects(deleteVersionGenerator(versionDir, '../evil', HASH), /非法/);
  } finally {
    await fs.rm(temp, { recursive: true, force: true, maxRetries: 10, retryDelay: 100 });
  }
});


test('junction ancestors, linked version output directories, and forged sessions leave external packages intact', async () => {
  const { VersionManagerSession } = await import('../dist/version-path.js');
  const temp = await fs.mkdtemp(path.join(os.tmpdir(), 'generatorlab-boundary-'));
  const links = [];
  try {
    const versionDir = await makeVersion(temp);
    const external = path.join(temp, 'external');
    await fs.mkdir(path.join(external, HASH), { recursive: true });
    const sentinel = path.join(external, HASH, 'sentinel');
    await fs.writeFile(sentinel, 'untouched');
    const packages = path.join(versionDir, 'generatorlab', 'packages');
    await fs.mkdir(packages, { recursive: true });
    const link = path.join(packages, 'demo');
    await fs.symlink(external, link, process.platform === 'win32' ? 'junction' : 'dir');
    links.push(link);
    const { out, manifest } = await makeBundle(temp);
    const runtimeJar = path.join(temp, 'generatorlab-runtime-test.jar');
    await fs.writeFile(runtimeJar, 'runtime');
    await assert.rejects(deleteVersionGenerator(versionDir, 'demo', HASH), /link or redirected/);
    await assert.rejects(installStandaloneVersion({ versionDir, outDir: out, manifest, runtimeJar }), /link or redirected/);
    assert.deepEqual(await fs.readdir(path.join(versionDir, 'mods')), []);
    const rootLink = path.join(temp, 'linked-version');
    await fs.symlink(versionDir, rootLink, process.platform === 'win32' ? 'junction' : 'dir');
    links.push(rootLink);
    await assert.rejects(listVersionGenerators(rootLink), /link or redirected/);
    const session = new VersionManagerSession();
    const token = session.select('window', versionDir);
    assert.throws(() => session.directory('window', external), /expired/);
    assert.throws(() => session.directory('other-window', token), /expired/);
    assert.equal(session.directory('window', token), versionDir);
    session.select('window', external);
    assert.throws(() => session.directory('window', token), /expired/);
    assert.equal(await fs.readFile(sentinel, 'utf8'), 'untouched');
  } finally {
    for (const link of links) await fs.unlink(link);
    await fs.rm(temp, { recursive: true, force: true, maxRetries: 10, retryDelay: 100 });
  }
});

test('install rolls back the client, mod and package when Fabric API might be required', async () => {
  const temp = await fs.mkdtemp(path.join(os.tmpdir(), 'generatorlab-rollback-'));
  try {
    const versionDir = await makeVersion(temp);
    const { out, manifest } = await makeBundle(temp);
    const h1ModJar = path.join(temp, 'farlands-g1-mod-test.jar');
    const patcherJar = path.join(temp, 'patcher.jar');
    await fs.writeFile(h1ModJar, 'mod');
    await fs.writeFile(patcherJar, 'patcher');
    for (const id of ['fabric-api', 'depends-on-api']) {
      await fs.writeFile(path.join(versionDir, 'mods', id + '.jar'), jar({
        'fabric.mod.json': JSON.stringify({ id, depends: { 'fabric-api': '*' } }),
      }));
    }
    const options = { versionDir, outDir: out, manifest, h1ModJar, patcherJar,
      runPatcher: async ({ outputJar }) => {
        await fs.writeFile(outputJar, clientJar(2));
        return { stdout: 'patched 3:', stderr: '' };
      },
    };
    await assert.rejects(installH1Version({
      ...options,
      runPatcher: async ({ outputJar }) => {
        await fs.writeFile(outputJar, clientJar(1));
        return { stdout: 'patched 3:', stderr: '' };
      },
    }), /lacks a wide\/continuity change/);
    await assert.rejects(installH1Version(options), /may be required/);
    const client = path.join(versionDir, path.basename(versionDir) + '.jar');
    assert.deepEqual(await fs.readFile(client), clientJar(1));
    await assert.rejects(fs.stat(client + '.before-generatorlab'), /ENOENT/);
    assert.deepEqual(await listVersionGenerators(versionDir), []);
    assert.deepEqual((await fs.readdir(path.join(versionDir, 'mods'))).sort(), ['depends-on-api.jar', 'fabric-api.jar']);
    await assert.rejects(fs.stat(path.join(versionDir, 'GENERATORLAB-H1-INSTALL.json')), /ENOENT/);
    await fs.unlink(path.join(versionDir, 'mods', 'depends-on-api.jar'));
    let runs = 0;
    const runPatcher = async (request) => {
      runs++;
      return options.runPatcher(request);
    };
    const results = await Promise.all([installH1Version({ ...options, runPatcher }),
      installH1Version({ ...options, runPatcher })]);
    assert.equal(runs, 1);
    assert.deepEqual(results.map(result => result.patchedNow).sort(), [false, true]);
  } finally {
    await fs.rm(temp, { recursive: true, force: true, maxRetries: 10, retryDelay: 100 });
  }
});


test('installer refuses shared official launcher gameDir and accepts a version-local profile', async () => {
  const temp = await fs.mkdtemp(path.join(os.tmpdir(), 'generatorlab-launcher-'));
  try {
    const versionDir = await makeVersion(temp);
    const config = path.join(temp, 'launcher_profiles.json');
    const { validateFabric263VersionDirectory } = await import('../dist/publish.js');
    const profile = { lastVersionId: path.basename(versionDir) };
    await fs.writeFile(config, JSON.stringify({ profiles: { selected: profile } }));
    await assert.rejects(validateFabric263VersionDirectory(versionDir), /gameDir differs/);
    await fs.writeFile(config, JSON.stringify({ profiles: { selected: { ...profile, gameDir: versionDir } } }));
    assert.equal((await validateFabric263VersionDirectory(versionDir)).versionId, profile.lastVersionId);
  } finally {
    await fs.rm(temp, { recursive: true, force: true, maxRetries: 10, retryDelay: 100 });
  }
});
