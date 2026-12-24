import { createHash, randomBytes } from 'node:crypto';
import { spawn } from 'node:child_process';
import { constants as fsConstants, promises as fs } from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { jarEntries } from './jar';
import { checkedPath, withVersionLock } from './version-path';
import { deflateRawSync } from 'node:zlib';
import {
  findFarlandsMods,
  findRuntimeMods,
  versionMods,
  publishLibraryPackage,
  validateFabric263VersionDirectory,
  type Fabric263Version,
  type PublishManifest,
} from './publish';

export interface InstallArtifacts {
  version: string;
  patcherJar: string;
  h1ModJar: string;
  runtimeJar: string;
}

export interface PatcherRequest {
  javaExecutable: string;
  patcherJar: string;
  inputJar: string;
  outputJar: string;
}

export type PatcherRunner = (request: PatcherRequest) => Promise<{ stdout: string; stderr: string }>;

export interface H1InstallResult {
  mode: 'h1';
  versionDir: string;
  jar: string;
  backupJar: string;
  patchedNow: boolean;
  alreadyPatched: boolean;
  patchedClasses: number;
  modJar: string;
  packageDir: string;
  readmePath: string;
  disabledMods: string[];
}

export interface StandaloneInstallResult {
  mode: 'standalone';
  versionDir: string;
  modJar: string;
  packageDir: string;
  readmePath: string;
}

export interface ExportZipResult {
  mode: 'export';
  filePath: string;
  entries: string[];
}

const H1_MARKER = 'GENERATORLAB-H1-INSTALL.json';
const H1_README = 'GENERATORLAB-H1-README.md';
const STANDALONE_README = 'GENERATORLAB-STANDALONE-README.md';

const LEGAL_TEXT = [
  '本工具不提供、下载或再分发 Minecraft 游戏本体。Minecraft: Java Edition 需要用户自行合法拥有。',
  '补丁只在本机用户提供的版本 jar 上本地生成；补丁后的客户端仅限个人使用，不得再分发。',
  'Minecraft 是 Mojang Studios / Microsoft 的商标；本项目与 Mojang Studios / Microsoft 无关联、未获其官方认可。',
  '修改客户端前请先备份。请在关闭游戏和启动器的版本完整性校验后使用；一切数据风险由用户自行承担。',
  'Minecraft EULA: https://www.minecraft.net/zh-hans/eula',
].join('\n');

function hash(data: Buffer): string {
  return createHash('sha256').update(data).digest('hex');
}

async function sha256File(file: string): Promise<string> {
  return hash(await fs.readFile(file));
}

async function readGeneratorName(outDir: string, fallbackId: string): Promise<string> {
  try {
    const document = JSON.parse(await fs.readFile(path.join(outDir, 'generator.json'), 'utf8'));
    return typeof document.name === 'string' && document.name.trim() ? document.name.trim() : fallbackId;
  } catch {
    return fallbackId;
  }
}

export interface InstalledGeneratorInfo {
  id: string;
  bundleHash: string;
  name: string;
}

export const BUILTIN_NOISE_IDS = ['pre118', 'post118', 'mc263', 'mc263_debug', 'cwg'] as const;

async function listInstalledGenerators(versionDir: string): Promise<InstalledGeneratorInfo[]> {
  const root = path.join(versionDir, 'generatorlab', 'packages');
  const found: InstalledGeneratorInfo[] = [];
  if (!await checkedPath(root, 'directory', true)) return found;
  for (const id of await fs.readdir(root)) {
    if (!/^[a-z][a-z0-9_]{1,31}$/.test(id)) continue;
    const idDir = path.join(root, id);
    await checkedPath(idDir, 'directory');
    for (const hash of await fs.readdir(idDir)) {
      if (!/^[0-9a-f]{64}$/.test(hash)) continue;
      const packageDir = path.join(idDir, hash);
      await checkedPath(packageDir, 'directory');
      const manifestPath = path.join(packageDir, 'manifest.json');
      const documentPath = path.join(packageDir, 'generator.json');
      if (!await checkedPath(manifestPath, 'file', true) || !await checkedPath(documentPath, 'file', true)) continue;
      try {
        const manifest = JSON.parse(await fs.readFile(manifestPath, 'utf8'));
        const document = JSON.parse(await fs.readFile(documentPath, 'utf8'));
        if (manifest?.id !== id || manifest.bundleHash !== hash || document?.id !== id
          || typeof manifest.documentHash !== 'string' || !/^[0-9a-f]{64}$/.test(manifest.documentHash)) continue;
        const name = typeof document.name === 'string' ? document.name.trim() : '';
        found.push({ id, bundleHash: hash, name: name || id });
      } catch (error) {
        if (!(error instanceof SyntaxError)) throw error;
        // A malformed package can be repaired by publishing the matching bundle.
      }
    }
  }
  return found.sort((a, b) => (a.id + '@' + a.bundleHash).localeCompare(b.id + '@' + b.bundleHash));
}

export async function listVersionGenerators(versionDir: string): Promise<InstalledGeneratorInfo[]> {
  return await listInstalledGenerators(path.resolve(versionDir));
}

export async function deleteVersionGenerator(versionDir: string, id: string, bundleHash: string): Promise<{
  versionDir: string; id: string; bundleHash: string; removed: string; entries: InstalledGeneratorInfo[];
}> {
  const dir = path.resolve(versionDir);
  return withVersionLock(dir, async () => {
    if (!/^[a-z][a-z0-9_]{1,31}$/.test(id) || !/^[0-9a-f]{64}$/.test(bundleHash)) {
      throw new Error('生成器 id/bundleHash 非法，拒绝删除');
    }
    const target = path.join(dir, 'generatorlab', 'packages', id, bundleHash);
    await checkedPath(target, 'directory');
    const entries = await listInstalledGenerators(dir);
    if (!entries.some((entry) => entry.id === id && entry.bundleHash === bundleHash)) {
      throw new Error('This package does not match an installed generator identity: ' + id + '@' + bundleHash);
    }
    const quarantine = path.join(dir, 'generatorlab', 'quarantine');
    await checkedPath(quarantine, 'directory', true);
    await fs.mkdir(quarantine, { recursive: true });
    const removed = path.join(quarantine, id + '@' + bundleHash + '-' + randomToken());
    await checkedPath(removed, 'directory', true);
    await checkedPath(target, 'directory');
    await fs.rename(target, removed);
    return { versionDir: dir, id, bundleHash, removed,
      entries: entries.filter((entry) => entry.id !== id || entry.bundleHash !== bundleHash) };
  });
}

function randomToken(): string {
  return process.pid + '-' + Date.now() + '-' + randomBytes(4).toString('hex');
}

async function writeFileAtomic(target: string, text: string): Promise<void> {
  await checkedPath(target, 'file', true);
  const temp = target + '.tmp-' + randomToken();
  try {
    await fs.writeFile(temp, text, { encoding: 'utf8', flag: 'wx' });
    await fs.rename(temp, target);
  } finally {
    await fs.rm(temp, { force: true });
  }
}

/** Run the real patcher CLI. The user's jar is read-only here; output goes to a temp path. */
export async function runJavaPatcher(request: PatcherRequest): Promise<{ stdout: string; stderr: string }> {
  return await new Promise((resolve, reject) => {
    const child = spawn(request.javaExecutable, [
      '-Dfarlands.wide=true', '-Dfarlands.continuity=true',
      '-jar', request.patcherJar, '--in', request.inputJar, '--out', request.outputJar,
    ], { cwd: path.dirname(request.patcherJar), windowsHide: true });
    let stdout = '';
    let stderr = '';
    child.stdout.setEncoding('utf8');
    child.stderr.setEncoding('utf8');
    child.stdout.on('data', (chunk: string) => { stdout += chunk; });
    child.stderr.on('data', (chunk: string) => { stderr += chunk; });
    const timer = setTimeout(() => {
      child.kill();
      reject(new Error('patcher 超时（10 分钟）'));
    }, 10 * 60 * 1000);
    child.on('error', (error) => {
      clearTimeout(timer);
      reject(new Error('无法启动 Java patcher：' + error.message));
    });
    child.on('close', (code) => {
      clearTimeout(timer);
      if (code === 0) {
        resolve({ stdout, stderr });
      } else {
        reject(new Error((stderr || stdout || 'patcher 退出码 ' + code).trim().slice(-5000)));
      }
    });
  });
}

function parsePatchedClasses(output: string): number {
  const match = output.match(/patched\s+(\d+)\s*:/i);
  if (!match) {
    throw new Error('补丁器输出无法确认是否应用了补丁：' + output.trim().slice(-1000));
  }
  const count = Number(match[1]);
  if (!Number.isFinite(count) || count <= 0) {
    throw new Error('补丁器没有修改任何类，已拒绝继续安装（可能不是受支持的 26.3 客户端）');
  }
  return count;
}

async function validatePatchedJar(file: string, original: string): Promise<void> {
  const readClasses = async (jar: string) => jarEntries(await fs.readFile(jar));
  const patched = await readClasses(file);
  const source = await readClasses(original);
  const changed = new Set<string>();
  for (const [name, read] of source) {
    const output = patched.get(name);
    if (!output && /^META-INF\/[^/]+\.(?:SF|RSA|DSA|EC)$/i.test(name)) continue;
    if (!output) throw new Error('Patched JAR lost entry: ' + name);
    if (!name.endsWith('.class')) continue;
    const bytes = output(16 * 1024 * 1024);
    if (bytes.length < 4 || bytes.readUInt32BE(0) !== 0xcafebabe) throw new Error('Invalid patched class: ' + name);
    if (!bytes.equals(read(16 * 1024 * 1024))) changed.add(name);
  }
  for (const key of ['net/minecraft/world/level/ChunkPos.class', 'net/minecraft/core/SectionPos.class',
    'net/minecraft/world/level/levelgen/Aquifer$NoiseBasedAquifer.class']) {
    if (!changed.has(key)) throw new Error('Patched JAR lacks a wide/continuity change: ' + key);
  }
}

type Rollback = Array<() => Promise<void>>;

export async function installTransaction<T>(directory: string, work: (rollback: Rollback) => Promise<T>): Promise<T> {
  return withVersionLock(directory, async () => {
    const rollback: Rollback = [];
    try {
      return await work(rollback);
    } catch (error) {
      const failures: unknown[] = [];
      for (const undo of rollback.reverse()) {
        try {
          await undo();
        } catch (failure) {
          failures.push(failure);
        }
      }
      if (failures.length) {
        throw new AggregateError([error, ...failures],
          'Install failed and rollback was incomplete: ' + [error, ...failures].map(String).join(' | '));
      }
      throw error;
    }
  });
}

export async function replaceInstallText(target: string, value: string, rollback: Rollback): Promise<void> {
  const previous = await checkedPath(target, 'file', true) ? await fs.readFile(target, 'utf8') : null;
  await writeFileAtomic(target, value);
  rollback.push(async () => {
    await checkedPath(target, 'file');
    if (previous === null) await fs.unlink(target);
    else await writeFileAtomic(target, previous);
  });
}

async function moveAside(source: string, backup: string, rollback: Rollback): Promise<void> {
  await checkedPath(source, 'file');
  if (await checkedPath(backup, 'file', true)) throw new Error('Backup already exists: ' + backup);
  await fs.rename(source, backup);
  rollback.push(async () => {
    await checkedPath(backup, 'file');
    if (await checkedPath(source, 'file', true)) throw new Error('Cannot restore occupied path: ' + source);
    await fs.rename(backup, source);
  });
}

async function uniqueBackupPath(target: string): Promise<string> {
  const first = target + '.before-generatorlab';
  if (!await checkedPath(first, 'file', true)) {
    return first;
  }
  return target + '.before-generatorlab-' + Date.now() + '-' + randomBytes(2).toString('hex');
}

/** Install a mod jar into <version>/mods, backing up colliding copies instead of loading two. */
export async function installModFile(versionDir: string, sourceJar: string, matches: string[], rollback: Rollback): Promise<string> {
  const modsDir = path.join(path.resolve(versionDir), 'mods');
  await checkedPath(modsDir, 'directory', true);
  await fs.mkdir(modsDir, { recursive: true });
  const sourceName = path.basename(sourceJar);
  const target = path.join(modsDir, sourceName);
  const temp = target + '.tmp-' + randomToken();
  try {
    await fs.copyFile(sourceJar, temp, fsConstants.COPYFILE_EXCL);
    for (const existing of matches) {
      if (path.relative(target, existing) === '') continue;
      await moveAside(existing, await uniqueBackupPath(existing), rollback);
    }
    if (await checkedPath(target, 'file', true)) {
      if (await sha256File(target) === await sha256File(temp)) return target;
      if (!matches.some((file) => path.relative(file, target) === '')) {
        throw new Error('Mod destination is occupied by another file: ' + target);
      }
      await moveAside(target, await uniqueBackupPath(target), rollback);
    }
    await fs.rename(temp, target);
    rollback.push(async () => {
      await checkedPath(target, 'file');
      await fs.unlink(target);
    });
  } finally {
    await fs.rm(temp, { force: true });
  }
  return target;
}

/** H1 does not support Fabric API; rename any version-local fabric-api*.jar out of Loader's reach. */
async function disableFabricApiMods(versionDir: string, rollback: Rollback): Promise<string[]> {
  const modsDir = path.join(versionDir, 'mods');
  const mods = await versionMods(versionDir);
  const isApi = ({ file, id }: { file: string; id?: string }) =>
    id ? id === 'fabric-api' : /^fabric-api.*\.jar$/i.test(path.basename(file));
  const api = mods.filter(isApi);
  if (api.length && mods.some((mod) => !isApi(mod) && mod.id !== 'farlands-g1'
    && !(!mod.id && /^farlands-g1-mod.*\.jar$/i.test(path.basename(mod.file))))) {
    throw new Error('Fabric API may be required by other mods. Use a dedicated H1 profile before installing.');
  }
  for (const { file } of api) {
    let target = file + '.disabled';
    if (await checkedPath(target, 'file', true)) target += '-' + randomToken();
    await moveAside(file, target, rollback);
  }
  return (await fs.readdir(modsDir)).filter((entry) => /\.jar\.disabled(?:-.*)?$/i.test(entry))
    .sort().map((entry) => path.join(modsDir, entry));
}

function buildH1Readme(input: {
  version: Fabric263Version; manifest: PublishManifest; displayName: string;
  backupName: string; modName: string; installed: InstalledGeneratorInfo[];
  disabledMods: string[];
}): string {
  const { version, manifest, displayName } = input;
  return [
    '# GeneratorLab H1 使用说明',
    '',
    `生成器：${displayName}（\`${manifest.id}\`）`,
    `bundleHash：${manifest.bundleHash}`,
    `documentHash：${manifest.documentHash}`,
    `已安装版本：${version.versionId}（Minecraft ${version.clientVersion} + Fabric Loader ${version.loaderVersion}）`,
    '',
    '## 已做的修改',
    `- 本地打补丁：\`${path.basename(version.jar)}\`（wide + continuity H1 fork）。`,
    `- 原版客户端备份：\`${input.backupName}\`。`,
    `- H1 模组：\`mods/${input.modName}\`。`,
    `- 生成器包：\`generatorlab/packages/${manifest.id}/${manifest.bundleHash}/\`。`,
    ...input.disabledMods.map((file) => `- 检测到 Fabric API（H1 不需要，说明要求不装），已自动禁用：\`mods/${path.basename(file)}\`。若需恢复，关闭游戏后移除 \`.disabled\` 或完整 \`.disabled-<token>\` 后缀。`),
    '',
    '## 这个版本里已安装的生成器（可放多个）',
    ...input.installed.map((item) => `- \`lab:${item.id}@${item.bundleHash}\` — ${item.name}`),
    '',
    '## 使用方法',
    '请在启动器启用版本隔离，使实际 gameDir 与此版本目录相同。',
    '1. 关闭游戏，在启动器中选择这个版本（Minecraft 26.3 + Fabric Loader 0.19.5）。不要同时装 Fabric API；也不要再装第二个生成器运行时。',
    `2. 创建新世界，在 FarLands 标签页的 noise 选择上面的任意一个 \`lab:...\`（本次安装的是 \`lab:${manifest.id}@${manifest.bundleHash}\`）；一个世界只能选一个。`,
    '3. 也可在世界的 `farlands.properties` 里写：',
    '',
    '   ```properties',
    `   noise=lab:${manifest.id}@${manifest.bundleHash}`,
    '   # exact 生成器在远域使用，portable 生成器不需要',
    '   exact_terrain=true',
    '   ```',
    '',
    '4. 已有世界若已绑定其他生成器则不会被自动替换；请使用新世界。',
    '',
    '## 恢复 / 卸载',
    '保留专用配置、H1 客户端与配套模组。已绑定的世界始终用这个配置打开。',
    '1. 对另一个不再用于 H1 存档的配置执行恢复前，关闭游戏和启动器。',
    `2. 把版本目录里的 \`${input.backupName}\` 恢复为 \`${path.basename(version.jar)}\`。`,
    `3. 删除 \`mods/${input.modName}\` 和生成器包目录（若还要保留其他生成器，只删 \`${manifest.bundleHash}\` 这个 hash）。`,
    `4. 可删除 \`${H1_MARKER}\` 和本文件。请先备份存档。`,
    '',
    '## 法律声明',
    '',
    LEGAL_TEXT,
    '',
  ].join('\n');
}

/** Patch a selected 26.3 + Fabric 0.19.5 version in place (with backup) and install H1 files. */
export async function installH1Version(options: {
  versionDir: string; outDir: string; manifest: PublishManifest;
  h1ModJar: string; patcherJar: string; javaExecutable?: string; runPatcher?: PatcherRunner;
}): Promise<H1InstallResult> {
  return installTransaction(options.versionDir, async (rollback) => {
    const version = await validateFabric263VersionDirectory(options.versionDir);
    const versionDir = path.resolve(options.versionDir);
    await checkedPath(path.join(versionDir, H1_README), 'file', true);
    if (!/^[a-z][a-z0-9_]{1,31}$/.test(options.manifest.id) || !/^[0-9a-f]{64}$/.test(options.manifest.bundleHash)) {
      throw new Error('Invalid generator package identity');
    }
    await checkedPath(path.join(versionDir, 'generatorlab', 'packages', options.manifest.id, options.manifest.bundleHash), 'directory', true);
    const runtimeMods = await findRuntimeMods(versionDir);
    const farlandsMods = await findFarlandsMods(versionDir);
    if (runtimeMods.length > 0) {
      throw new Error('该版本已安装 GeneratorLab 独立 runtime 模组，不能混装 H1；请选择干净的 26.3 Fabric 版本或先移除 mods 里的 runtime jar');
    }
    const markerPath = path.join(versionDir, H1_MARKER);
    let marker: Record<string, unknown> | null = null;
    if (await checkedPath(markerPath, 'file', true)) {
      marker = JSON.parse(await fs.readFile(markerPath, 'utf8'));
      if (!marker) throw new Error('Invalid H1 install marker');
    }
    const currentHash = await sha256File(version.jar);
    let alreadyPatched = false;
    let patchedClasses = 0;
    let backupJar = '';
    if (marker) {
      if (marker.patchedJarSha256 !== currentHash) {
        throw new Error('该版本已有 GeneratorLab H1 安装记录，但版本 jar 的 SHA-256 不匹配。拒绝重复打补丁；请恢复备份或换一个干净版本。');
      }
      if (!['generatorlab.h1-install/1', 'generatorlab.h1-install/2'].includes(String(marker.schema)) || marker.versionId !== version.versionId
        || marker.versionJar !== path.basename(version.jar)
        || marker.backupJar !== path.basename(version.jar) + '.before-generatorlab'
        || typeof marker.originalJarSha256 !== 'string' || !/^[0-9a-f]{64}$/.test(marker.originalJarSha256)
        || typeof marker.patchedClasses !== 'number' || !Number.isSafeInteger(marker.patchedClasses)
        || marker.patchedClasses <= 0) {
        throw new Error('H1 安装记录缺少备份文件名，拒绝继续');
      }
      backupJar = path.join(versionDir, marker.backupJar);
      await checkedPath(backupJar, 'file');
      if (await sha256File(backupJar) !== marker.originalJarSha256) {
        throw new Error('H1 backup SHA-256 mismatch: ' + backupJar);
      }
      if (marker.schema === 'generatorlab.h1-install/2' && (typeof marker.h1ModSha256 !== 'string'
        || typeof marker.patcherSha256 !== 'string'
        || !/^[0-9a-f]{64}$/.test(marker.h1ModSha256) || !/^[0-9a-f]{64}$/.test(marker.patcherSha256))) {
        throw new Error('Invalid H1 artifact hashes in install marker');
      }
      for (const [key, candidate] of [['patcherSha256', options.patcherJar]]) {
        if (marker[key] !== undefined && marker[key] !== await sha256File(candidate)) {
          throw new Error('H1 artifact SHA-256 mismatch: ' + candidate);
        }
      }
      if (marker.schema === 'generatorlab.h1-install/1' && marker.h1ModSha256 === undefined) {
        await validatePatchedJar(version.jar, backupJar);
      }
      if (marker.schema === 'generatorlab.h1-install/2') {
        // Updating the H1 mod jar in an already patched version must not require
        // re-patching the client JAR. The installed mod may be old, missing, or
        // already manually replaced; installModFile() below replaces it atomically.
        if (farlandsMods.length > 1
          || (farlandsMods.length === 1 && path.basename(farlandsMods[0]) !== marker.h1ModJar)) {
          throw new Error('Installed H1 mod does not match the install marker');
        }
      }
      alreadyPatched = true;
      patchedClasses = typeof marker.patchedClasses === 'number' ? marker.patchedClasses : 0;
    } else {
      if (farlandsMods.length > 0) {
        throw new Error('该版本的 mods/ 中已有 farlands 模组，像是已打过 H1 补丁；请选择干净的 Minecraft 26.3 + Fabric 0.19.5 版本');
      }
      const backupPath = version.jar + '.before-generatorlab';
      if (await checkedPath(backupPath, 'file', true)) {
        throw new Error('发现同名备份但没有 GeneratorLab 安装记录，拒绝覆盖：' + backupPath);
      }
      const tempDir = await fs.mkdtemp(path.join(versionDir, '.generatorlab-patch-'));
      const tempJar = path.join(tempDir, 'patched.jar');
      try {
        const runner = options.runPatcher ?? runJavaPatcher;
        const result = await runner({
          javaExecutable: options.javaExecutable ?? process.env.GENERATORLAB_JAVA ?? 'java',
          patcherJar: options.patcherJar,
          inputJar: version.jar,
          outputJar: tempJar,
        });
        patchedClasses = parsePatchedClasses(result.stdout);
        await checkedPath(tempJar, 'file');
        await validatePatchedJar(tempJar, version.jar);
        await checkedPath(version.jar, 'file');
        const originalHash = await sha256File(version.jar);
        if (originalHash !== currentHash) throw new Error('Client JAR changed during patching: ' + version.jar);
        await fs.copyFile(version.jar, backupPath, fsConstants.COPYFILE_EXCL);
        rollback.push(async () => {
          await checkedPath(backupPath, 'file');
          await fs.unlink(backupPath);
        });
        if (await sha256File(backupPath) !== originalHash) throw new Error('H1 backup failed verification: ' + backupPath);
        const patchedJarSha256 = await sha256File(tempJar);
        await fs.rename(tempJar, version.jar);
        rollback.pop();
        rollback.push(async () => {
          await checkedPath(backupPath, 'file');
          await checkedPath(version.jar, 'file');
          const restore = version.jar + '.restore-' + randomToken();
          await fs.copyFile(backupPath, restore, fsConstants.COPYFILE_EXCL);
          await fs.rename(restore, version.jar);
          await fs.unlink(backupPath);
        });
        marker = {
          schema: 'generatorlab.h1-install/2',
          versionId: version.versionId,
          versionJar: path.basename(version.jar),
          backupJar: path.basename(backupPath),
          originalJarSha256: originalHash,
          patchedJarSha256,
          patchedClasses,
          patcherJar: path.basename(options.patcherJar),
          h1ModSha256: await sha256File(options.h1ModJar),
          patcherSha256: await sha256File(options.patcherJar),
          installedAt: new Date().toISOString(),
        };
        backupJar = backupPath;
      } finally {
        await fs.rm(tempDir, { recursive: true, force: true });
      }
    }
    const modJar = await installModFile(versionDir, options.h1ModJar, farlandsMods, rollback);
    const published = await publishLibraryPackage(versionDir, options.outDir, options.manifest, rollback);
    const disabledMods = await disableFabricApiMods(versionDir, rollback);
    const displayName = await readGeneratorName(options.outDir, options.manifest.id);
    const installed = await listInstalledGenerators(versionDir);
    const readmePath = path.join(versionDir, H1_README);
    const readme = buildH1Readme({
      version,
      manifest: options.manifest,
      displayName,
      backupName: path.basename(backupJar),
      modName: path.basename(modJar),
      installed,
      disabledMods,
    });
    await replaceInstallText(readmePath, readme, rollback);
    await replaceInstallText(markerPath, JSON.stringify({
      ...(marker ?? {}),
      generatorId: options.manifest.id,
      documentHash: options.manifest.documentHash,
      bundleHash: options.manifest.bundleHash,
      h1ModJar: path.basename(modJar),
      h1ModSha256: await sha256File(options.h1ModJar),
      patcherSha256: await sha256File(options.patcherJar),
      updatedAt: new Date().toISOString(),
    }, null, 2) + '\n', rollback);
    return { mode: 'h1', versionDir, jar: version.jar, backupJar,
      patchedNow: !alreadyPatched, alreadyPatched, patchedClasses, modJar,
      packageDir: published.packageDir, readmePath, disabledMods };
  });
}

function buildStandaloneReadme(input: {
  version: Fabric263Version; manifest: PublishManifest; displayName: string;
  modName: string; installed: InstalledGeneratorInfo[];
}): string {
  const { version, manifest, displayName } = input;
  return [
    '# GeneratorLab 独立版本使用说明',
    '',
    `生成器：${displayName}（\`${manifest.id}\`）`,
    `bundleHash：${manifest.bundleHash}`,
    `documentHash：${manifest.documentHash}`,
    `已安装版本：${version.versionId}（Minecraft ${version.clientVersion} + Fabric Loader ${version.loaderVersion}）`,
    '',
    '## 已做的修改',
    '- 没有修改 Minecraft jar，也没有打 H1 补丁。',
    `- 通用 runtime 模组：\`mods/${input.modName}\`（只替代主世界 finalDensity，不改其它世界生成阶段）。`,
    `- 生成器包：\`generatorlab/packages/${manifest.id}/${manifest.bundleHash}/\`。`,
    '',
    '## 这个版本里已安装的生成器（可放多个）',
    ...input.installed.map((item) => `- \`lab:${item.id}@${item.bundleHash}\` — ${item.name}`),
    '',
    '## 使用方法',
    '请在启动器启用版本隔离，使实际 gameDir 与此版本目录相同。',
    '1. 关闭游戏，在启动器中选择这个版本（Minecraft 26.3 + Fabric Loader 0.19.5）；不要同时装 farlands-g1（H1）模组。',
    '2. 只安装了一个生成器包时，新建世界的生成器会自动选它并写入世界 marker；世界创建后不要直接换包。',
    '3. 在实际 gameDir 的 config/generatorlab.properties 设置 generator=' + manifest.id + '@' + manifest.bundleHash + '。显式设置优先，多个包时必须先明确选择。',
    '4. 现有世界若已绑定其他生成器，不会被自动替换。',
    '',
    '## 恢复 / 卸载',
    '保留运行时、包和存档的专用启动器配置。已绑定的世界须在保留兼容 runtime 的配置中打开。移出包前先备份包和存档，缺少快照的旧存档仍需要版本库。',
    '',
    '## 法律声明',
    '',
    LEGAL_TEXT,
    '',
  ].join('\n');
}

/** Install the standalone runtime + generator package into an unpatched Fabric version. */
export async function installStandaloneVersion(options: {
  versionDir: string; outDir: string; manifest: PublishManifest; runtimeJar: string;
}): Promise<StandaloneInstallResult> {
  return installTransaction(options.versionDir, async (rollback) => {
    const version = await validateFabric263VersionDirectory(options.versionDir);
    const versionDir = path.resolve(options.versionDir);
    await checkedPath(path.join(versionDir, STANDALONE_README), 'file', true);
    if (!/^[a-z][a-z0-9_]{1,31}$/.test(options.manifest.id) || !/^[0-9a-f]{64}$/.test(options.manifest.bundleHash)) {
      throw new Error('Invalid generator package identity');
    }
    await checkedPath(path.join(versionDir, 'generatorlab', 'packages', options.manifest.id, options.manifest.bundleHash), 'directory', true);
    if (await checkedPath(path.join(versionDir, H1_MARKER), 'file', true) || (await findFarlandsMods(versionDir)).length > 0) {
      throw new Error('该版本已打 H1 补丁或已有 farlands-g1 模组；独立版本请选择未打补丁的 Minecraft 26.3 + Fabric 0.19.5 版本');
    }
    const existingRuntimes = (await findRuntimeMods(versionDir)).sort();
    if (existingRuntimes.length > 1) {
      throw new Error('该版本存在多个 GeneratorLab runtime 模组，无法确认加载哪一个：'
        + existingRuntimes.map((file) => path.basename(file)).join(', ') + '。请只保留一个后重试。');
    }
    let modJar: string;
    if (existingRuntimes.length === 1) {
      const existing = existingRuntimes[0];
      const existingHash = await sha256File(existing);
      const expectedHash = await sha256File(options.runtimeJar);
      if (existingHash !== expectedHash) {
        throw new Error('已有 GeneratorLab runtime 与当前 Lab 附带的 runtime 不兼容（SHA-256 '
          + existingHash.slice(0, 12) + '… ≠ ' + expectedHash.slice(0, 12) + '…）：'
          + path.basename(existing) + '。已拒绝写入生成器包；请用 Lab 附带的 '
          + path.basename(options.runtimeJar) + ' 替换该 runtime（关闭游戏后删除旧 runtime jar 再重试）。');
      }
      modJar = existing;
    } else {
      modJar = await installModFile(versionDir, options.runtimeJar, [], rollback);
    }
    const published = await publishLibraryPackage(versionDir, options.outDir, options.manifest, rollback);
    const displayName = await readGeneratorName(options.outDir, options.manifest.id);
    const installed = await listInstalledGenerators(versionDir);
    const readmePath = path.join(versionDir, STANDALONE_README);
    await replaceInstallText(readmePath, buildStandaloneReadme({
      version,
      manifest: options.manifest,
      displayName,
      modName: path.basename(modJar),
      installed,
    }), rollback);
    return { mode: 'standalone', versionDir, modJar, packageDir: published.packageDir, readmePath };
  });
}

/** Validate a user-selected export target. Any valid writable file path is allowed. */
export async function validateExportPath(target: string): Promise<string> {
  if (typeof target !== 'string' || target.trim() === '') {
    throw new Error('导出路径不能为空');
  }
  const resolved = path.resolve(target);
  if (resolved === path.parse(resolved).root) {
    throw new Error('导出路径不能是磁盘根目录');
  }
  const base = path.basename(resolved);
  if (!base || base === '.' || base === '..' || /[\x00-\x1f]/.test(base)) {
    throw new Error('导出文件名非法：' + target);
  }
  if (process.platform === 'win32') {
    if (/[<>:"/\\|?*]/.test(base) || /[. ]$/.test(base)
      || /^(con|prn|aux|nul|com[1-9]|lpt[1-9])(?:\.|$)/i.test(base)) {
      throw new Error('导出文件名非法（含 Windows 保留名/非法字符）：' + target);
    }
  }
  const parent = path.dirname(resolved);
  let parentStat;
  try {
    parentStat = await fs.stat(parent);
  } catch {
    throw new Error('导出目录不存在：' + parent);
  }
  if (!parentStat.isDirectory()) {
    throw new Error('导出路径的父级不是目录：' + parent);
  }
  try {
    const stat = await fs.stat(resolved);
    if (stat.isDirectory()) {
      throw new Error('导出路径是目录：' + resolved);
    }
  } catch (error) {
    if ((error as NodeJS.ErrnoException).code !== 'ENOENT') {
      throw error;
    }
  }
  await checkedPath(parent, 'directory');
  if (path.extname(base).toLowerCase() !== '.zip') throw new Error('Export filename must end with .zip');
  if (await checkedPath(resolved, 'file', true)) throw new Error('Export file already exists: ' + resolved);
  return resolved;
}

const CRC_TABLE = (() => {
  const table = new Uint32Array(256);
  for (let i = 0; i < 256; i++) {
    let c = i;
    for (let k = 0; k < 8; k++) {
      c = (c & 1) ? (0xedb88320 ^ (c >>> 1)) : (c >>> 1);
    }
    table[i] = c >>> 0;
  }
  return table;
})();

function crc32(data: Buffer): number {
  let crc = 0xffffffff;
  for (const byte of data) {
    crc = CRC_TABLE[(crc ^ byte) & 0xff] ^ (crc >>> 8);
  }
  return (crc ^ 0xffffffff) >>> 0;
}

function dosDateTime(date: Date): { time: number; date: number } {
  const year = Math.max(1980, date.getFullYear());
  return {
    time: ((date.getHours() & 31) << 11) | ((date.getMinutes() & 63) << 5) | (Math.floor(date.getSeconds() / 2) & 31),
    date: (((year - 1980) & 127) << 9) | (((date.getMonth() + 1) & 15) << 5) | (date.getDate() & 31),
  };
}

async function walkFiles(root: string, relative = '', budget = { bytes: 0, files: 0 }):
Promise<Array<{ name: string; data: Buffer }>> {
  const out: Array<{ name: string; data: Buffer }> = [];
  const entries = await fs.readdir(path.join(root, relative), { withFileTypes: true });
  entries.sort((a, b) => a.name.localeCompare(b.name));
  for (const entry of entries) {
    const rel = relative ? relative + '/' + entry.name : entry.name;
    if (entry.isDirectory()) {
      out.push(...await walkFiles(root, rel, budget));
    } else if (entry.isFile()) {
      const file = path.join(root, rel);
      await checkedPath(file, 'file');
      budget.bytes += (await fs.stat(file)).size;
      budget.files++;
      if (budget.bytes > 128 * 1024 * 1024 || budget.files > 65535 || Buffer.byteLength(rel) > 65535) {
        throw new Error('Export exceeds supported ZIP size or entry limits');
      }
      out.push({ name: rel, data: await fs.readFile(file) });
    } else {
      throw new Error('Unexpected export entry: ' + rel);
    }
  }
  return out;
}

export function buildZip(files: Array<{ name: string; data: Buffer }>, now: Date): Buffer {
  const chunks: Buffer[] = [];
  const central: Buffer[] = [];
  let offset = 0;
  const stamp = dosDateTime(now);
  for (const file of files) {
    const name = Buffer.from(file.name, 'utf8');
    const deflated = deflateRawSync(file.data, { level: 6 });
    const method = deflated.length < file.data.length ? 8 : 0;
    const payload = method === 8 ? deflated : file.data;
    const checksum = crc32(file.data);
    const local = Buffer.alloc(30);
    local.writeUInt32LE(0x04034b50, 0);
    local.writeUInt16LE(20, 4);
    local.writeUInt16LE(0x0800, 6);
    local.writeUInt16LE(method, 8);
    local.writeUInt16LE(stamp.time, 10);
    local.writeUInt16LE(stamp.date, 12);
    local.writeUInt32LE(checksum, 14);
    local.writeUInt32LE(payload.length, 18);
    local.writeUInt32LE(file.data.length, 22);
    local.writeUInt16LE(name.length, 26);
    local.writeUInt16LE(0, 28);
    chunks.push(local, name, payload);
    const header = Buffer.alloc(46);
    header.writeUInt32LE(0x02014b50, 0);
    header.writeUInt16LE(20, 4);
    header.writeUInt16LE(20, 6);
    header.writeUInt16LE(0x0800, 8);
    header.writeUInt16LE(method, 10);
    header.writeUInt16LE(stamp.time, 12);
    header.writeUInt16LE(stamp.date, 14);
    header.writeUInt32LE(checksum, 16);
    header.writeUInt32LE(payload.length, 20);
    header.writeUInt32LE(file.data.length, 24);
    header.writeUInt16LE(name.length, 28);
    header.writeUInt16LE(0, 30);
    header.writeUInt16LE(0, 32);
    header.writeUInt16LE(0, 34);
    header.writeUInt16LE(0, 36);
    header.writeUInt32LE(0, 38);
    header.writeUInt32LE(offset, 42);
    central.push(header, name);
    offset += local.length + name.length + payload.length;
  }
  const centralOffset = offset;
  let centralSize = 0;
  for (const part of central) {
    chunks.push(part);
    centralSize += part.length;
  }
  const end = Buffer.alloc(22);
  end.writeUInt32LE(0x06054b50, 0);
  end.writeUInt16LE(0, 4);
  end.writeUInt16LE(0, 6);
  end.writeUInt16LE(files.length, 8);
  end.writeUInt16LE(files.length, 10);
  end.writeUInt32LE(centralSize, 12);
  end.writeUInt32LE(centralOffset, 16);
  end.writeUInt16LE(0, 20);
  chunks.push(end);
  return Buffer.concat(chunks);
}

function buildZipReadme(manifest: PublishManifest, displayName: string, artifacts: InstallArtifacts): string {
  return [
    '# GeneratorLab 导出包',
    '',
    `生成器：${displayName}（\`${manifest.id}\`）`,
    `bundleHash：${manifest.bundleHash}`,
    `documentHash：${manifest.documentHash}`,
    '',
    '## 目录结构',
    `- \`generatorlab/packages/${manifest.id}/${manifest.bundleHash}/\`：neutral 生成器包。`,
    `- \`standalone/mods/${path.basename(artifacts.runtimeJar)}\`：独立 Fabric 版本用 runtime 模组。`,
    `- \`h1/mods/${path.basename(artifacts.h1ModJar)}\`：H1 模组。`,
    `- \`h1/${path.basename(artifacts.patcherJar)}\`：H1 本地补丁器。`,
    '',
    '## 独立版本',
    '合并压缩包的 generatorlab/ 到目标版本目录，保留 generatorlab/packages/' + manifest.id + '/' + manifest.bundleHash + '/ 两层。',
    `把 \`standalone/mods/${path.basename(artifacts.runtimeJar)}\` 复制到该版本的 \`mods/\`。只装一个包时新世界自动选择；多个包写 config/generatorlab.properties。`,
    '',
    '## H1 版本',
    '关闭游戏与启动器，使用专用版本配置并备份存档。以下 PowerShell 命令在解压目录运行，先修改 $client。',
    '',
    '\x60\x60\x60powershell',
    "$client = 'C:\\Minecraft\\versions\\YourProfile\\YourProfile.jar'",
    'if (Test-Path -LiteralPath "$client.before-generatorlab") { throw "Backup already exists" }',
    'Copy-Item -LiteralPath $client -Destination "$client.before-generatorlab" -ErrorAction Stop',
    'Get-FileHash -LiteralPath $client, "$client.before-generatorlab" -Algorithm SHA256',
    "java '-Dfarlands.wide=true' '-Dfarlands.continuity=true' -jar 'h1/" + path.basename(artifacts.patcherJar)
      + "' --in $client --out \"$client.patched\"",
    'if ($LASTEXITCODE -ne 0) { throw "Patcher failed" }',
    'Move-Item -LiteralPath "$client.patched" -Destination $client -Force -ErrorAction Stop',
    '\x60\x60\x60',
    '',
    '保留原始客户端备份、相匹配的模组和专用配置。手动打补丁的配置没有编辑器安装记录。',
    `把 \`h1/mods/${path.basename(artifacts.h1ModJar)}\` 放 mods/，把生成器包放版本目录 generatorlab/packages/，然后在 FarLands 世界选择 \`lab:${manifest.id}@${manifest.bundleHash}\`。`,
    '本压缩包不包含 Minecraft 本体、不得再分发游戏本体或打补丁后的 Minecraft jar。',
    '',
    '## 法律声明',
    '',
    LEGAL_TEXT,
    '',
  ].join('\n');
}

/** Export a portable zip bundle to a user-chosen valid path. */
export async function exportGeneratorZip(options: {
  outDir: string; manifest: PublishManifest; destination: string; artifacts: InstallArtifacts;
}): Promise<ExportZipResult> {
  const destination = await validateExportPath(options.destination);
  if (!/^[a-z][a-z0-9_]{1,31}$/.test(options.manifest.id) || !/^[0-9a-f]{64}$/.test(options.manifest.bundleHash)) {
    throw new Error('Invalid generator package identity');
  }
  const staging = await fs.mkdtemp(path.join(os.tmpdir(), 'generatorlab-exportzip-'));
  const temp = destination + '.tmp-' + randomToken();
  try {
    await fs.cp(options.outDir, path.join(staging, 'generatorlab', 'packages',
      options.manifest.id, options.manifest.bundleHash), { recursive: true });
    await fs.mkdir(path.join(staging, 'standalone', 'mods'), { recursive: true });
    await fs.copyFile(options.artifacts.runtimeJar, path.join(staging, 'standalone', 'mods',
      path.basename(options.artifacts.runtimeJar)));
    await fs.mkdir(path.join(staging, 'h1', 'mods'), { recursive: true });
    await fs.copyFile(options.artifacts.h1ModJar, path.join(staging, 'h1', 'mods',
      path.basename(options.artifacts.h1ModJar)));
    await fs.copyFile(options.artifacts.patcherJar, path.join(staging, 'h1',
      path.basename(options.artifacts.patcherJar)));
    const displayName = await readGeneratorName(options.outDir, options.manifest.id);
    await fs.writeFile(path.join(staging, 'README.md'),
      buildZipReadme(options.manifest, displayName, options.artifacts), 'utf8');
    const files = await walkFiles(staging);
    const zip = buildZip(files, new Date());
    await fs.writeFile(temp, zip, { flag: 'wx' });
    await checkedPath(path.dirname(destination), 'directory');
    await fs.link(temp, destination);
    return { mode: 'export', filePath: destination, entries: files.map((file) => file.name) };
  } finally {
    await fs.rm(temp, { force: true });
    await fs.rm(staging, { recursive: true, force: true });
  }
}
