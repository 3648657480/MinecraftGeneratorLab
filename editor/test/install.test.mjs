import test from 'node:test';
import assert from 'node:assert/strict';
import { promises as fs } from 'node:fs';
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
  await fs.writeFile(path.join(dir, name + '.jar'), 'original-minecraft-jar');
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
      const input = await fs.readFile(inputJar);
      await fs.writeFile(outputJar, Buffer.concat([Buffer.from([0x50, 0x4b, 0x03, 0x04]), input]));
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
    assert.equal(await fs.readFile(backup, 'utf8'), 'original-minecraft-jar');
    assert.notEqual(await fs.readFile(first.jar, 'utf8'), 'original-minecraft-jar');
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
  } finally {
    await fs.rm(temp, { recursive: true, force: true });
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
    assert.match(readme, /generator=stdemo/);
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
    // Two runtimes are ambiguous and must also be rejected.
    await fs.writeFile(result.modJar, 'runtime-bytes');
    await fs.writeFile(path.join(versionDir, 'mods', 'generatorlab-standalone-extra.jar'), 'runtime-bytes');
    await assert.rejects(installStandaloneVersion({ versionDir, outDir: other.out, manifest: other.manifest, runtimeJar }),
      /多个 GeneratorLab runtime/);
    await fs.writeFile(path.join(versionDir, 'GENERATORLAB-H1-INSTALL.json'), '{}');
    await assert.rejects(installStandaloneVersion({ versionDir, outDir: out, manifest, runtimeJar }), /已打 H1 补丁/);
  } finally {
    await fs.rm(temp, { recursive: true, force: true });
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
    await fs.rm(temp, { recursive: true, force: true });
  }
});

test('manager lists packages, deletes one package, and refuses built-in noise ids', async () => {
  const temp = await fs.mkdtemp(path.join(os.tmpdir(), 'generatorlab-manage-'));
  try {
    const versionDir = await makeVersion(temp);
    const first = await makeBundle(temp, 'managed');
    const second = await makeBundle(temp, 'fixed_isles', 'd'.repeat(64), 'e'.repeat(64));
    const runtimeJar = path.join(temp, 'generatorlab-standalone-test.jar');
    await fs.writeFile(runtimeJar, 'runtime-bytes');
    await installStandaloneVersion({ versionDir, outDir: first.out, manifest: first.manifest, runtimeJar });
    await installStandaloneVersion({ versionDir, outDir: second.out, manifest: second.manifest, runtimeJar });
    const listed = await listVersionGenerators(versionDir);
    assert.deepEqual(listed.map((entry) => entry.id), ['fixed_isles', 'managed']);
    assert.match(listed[0].bundleHash, /^d{64}$/);
    const removed = await deleteVersionGenerator(versionDir, 'managed', HASH);
    assert.deepEqual(removed.entries.map((entry) => entry.id), ['fixed_isles']);
    await assert.rejects(fs.stat(path.join(versionDir, 'generatorlab', 'packages', 'managed')), /ENOENT/);
    assert.ok(await fs.readFile(path.join(removed.removed, 'manifest.json')).catch(() => null) === null);
    await assert.rejects(deleteVersionGenerator(versionDir, 'pre118', HASH), /内置噪声不可删除/);
    await assert.rejects(deleteVersionGenerator(versionDir, '../evil', HASH), /非法/);
  } finally {
    await fs.rm(temp, { recursive: true, force: true });
  }
});
