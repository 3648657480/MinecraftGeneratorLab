import { createHash, randomBytes } from 'node:crypto';
import { spawn } from 'node:child_process';
import { constants as fsConstants, promises as fs } from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { deflateRawSync } from 'node:zlib';
import {
  findFarlandsMods,
  findRuntimeMods,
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

async function exists(file: string): Promise<boolean> {
  try {
    await fs.stat(file);
    return true;
  } catch {
    return false;
  }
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
  try {
    for (const id of await fs.readdir(root)) {
      for (const hash of await fs.readdir(path.join(root, id))) {
        try {
          const manifest = JSON.parse(await fs.readFile(path.join(root, id, hash, 'manifest.json'), 'utf8'));
          const doc = await readGeneratorName(path.join(root, id, hash), manifest.id ?? id);
          found.push({ id: String(manifest.id ?? id), bundleHash: String(manifest.bundleHash ?? hash), name: doc });
        } catch {
          // ignore partial/non-package entries
        }
      }
    }
  } catch {
    // no package directory yet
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
  if ((BUILTIN_NOISE_IDS as readonly string[]).includes(id)) {
    throw new Error('内置噪声不可删除：' + id);
  }
  if (!/^[a-z][a-z0-9_]{1,31}$/.test(id) || !/^[0-9a-f]{64}$/.test(bundleHash)) {
    throw new Error('生成器 id/bundleHash 非法，拒绝删除');
  }
  const packagesRoot = path.join(dir, 'generatorlab', 'packages');
  const target = path.resolve(packagesRoot, id, bundleHash);
  const relative = path.relative(packagesRoot, target);
  if (relative.startsWith('..') || path.isAbsolute(relative)) {
    throw new Error('生成器路径越界，拒绝删除：' + target);
  }
  let stat;
  try {
    stat = await fs.lstat(target);
  } catch {
    throw new Error('生成器包不存在：' + id + '@' + bundleHash);
  }
  if (stat.isSymbolicLink() || !stat.isDirectory()) {
    throw new Error('生成器包不是可删除的普通目录：' + target);
  }
  await fs.rm(target, { recursive: true, force: false });
  try {
    if ((await fs.readdir(path.join(packagesRoot, id))).length === 0) {
      await fs.rmdir(path.join(packagesRoot, id));
    }
  } catch {
    // cleanup of the empty id directory is best-effort
  }
  return { versionDir: dir, id, bundleHash, removed: target, entries: await listInstalledGenerators(dir) };
}

function randomToken(): string {
  return process.pid + '-' + Date.now() + '-' + randomBytes(4).toString('hex');
}

async function writeFileAtomic(target: string, text: string): Promise<void> {
  const temp = target + '.tmp-' + randomToken();
  try {
    await fs.writeFile(temp, text, 'utf8');
    await fs.rename(temp, target);
  } finally {
    await fs.rm(temp, { force: true });
  }
}

async function writeJsonAtomic(target: string, value: unknown): Promise<void> {
  await writeFileAtomic(target, JSON.stringify(value, null, 2) + '\n');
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

async function validateZipHeader(file: string): Promise<void> {
  const fd = await fs.open(file, 'r');
  try {
    const header = Buffer.alloc(4);
    await fd.read(header, 0, 4, 0);
    if (header[0] !== 0x50 || header[1] !== 0x4b) {
      throw new Error('补丁器输出不是有效的 jar/zip：' + file);
    }
  } finally {
    await fd.close();
  }
}

async function uniqueBackupPath(target: string): Promise<string> {
  const first = target + '.before-generatorlab';
  if (!await exists(first)) {
    return first;
  }
  return target + '.before-generatorlab-' + Date.now() + '-' + randomBytes(2).toString('hex');
}

/** Install a mod jar into <version>/mods, backing up colliding copies instead of loading two. */
export async function installModFile(versionDir: string, sourceJar: string, pattern: RegExp): Promise<string> {
  const modsDir = path.join(path.resolve(versionDir), 'mods');
  await fs.mkdir(modsDir, { recursive: true });
  const sourceName = path.basename(sourceJar);
  const target = path.join(modsDir, sourceName);
  for (const entry of await fs.readdir(modsDir)) {
    if (entry === sourceName || !pattern.test(entry)) {
      continue;
    }
    await fs.rename(path.join(modsDir, entry), await uniqueBackupPath(path.join(modsDir, entry)));
  }
  if (await exists(target)) {
    if (await sha256File(target) === await sha256File(sourceJar)) {
      return target;
    }
    await fs.rename(target, await uniqueBackupPath(target));
  }
  const temp = target + '.tmp-' + randomToken();
  try {
    await fs.copyFile(sourceJar, temp);
    await fs.rename(temp, target);
  } finally {
    await fs.rm(temp, { force: true });
  }
  return target;
}

/** H1 does not support Fabric API; rename any version-local fabric-api*.jar out of Loader's reach. */
async function disableFabricApiMods(versionDir: string): Promise<string[]> {
  const modsDir = path.join(path.resolve(versionDir), 'mods');
  let entries: string[];
  try {
    entries = await fs.readdir(modsDir);
  } catch {
    return [];
  }
  for (const entry of entries.sort()) {
    if (!/^fabric-api.*\.jar$/i.test(entry)) {
      continue;
    }
    const source = path.join(modsDir, entry);
    let target = source + '.disabled';
    if (await exists(target)) {
      target = source + '.disabled-' + randomToken();
    }
    await fs.rename(source, target);
  }
  return (await fs.readdir(modsDir)).filter((entry) => /^fabric-api.*\.jar\.disabled(?:-.*)?$/i.test(entry))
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
    ...input.disabledMods.map((file) => `- 检测到 Fabric API（H1 不需要，说明要求不装），已自动禁用：\`mods/${path.basename(file)}\`。若需恢复，关闭游戏后去掉 \`.disabled\` 后缀。`),
    '',
    '## 这个版本里已安装的生成器（可放多个）',
    ...input.installed.map((item) => `- \`lab:${item.id}@${item.bundleHash}\` — ${item.name}`),
    '',
    '## 使用方法',
    '1. 关闭游戏，在启动器中选择这个版本（Minecraft 26.3 + Fabric Loader 0.19.5）。不要同时装 Fabric API；也不要再装第二个生成器运行时。',
    `2. 创建新世界，在 FarLands 标签页的 noise 选择上面的任意一个 \`lab:...\`（本次安装的是 \`lab:${manifest.id}@${manifest.bundleHash}\`）；一个世界只能选一个。`,
    '3. 也可在世界的 `farlands.properties` 里写：',
    '',
    '   ```properties',
    `   noise=lab:${manifest.id}@${manifest.bundleHash}`,
    '   exact_terrain=true   # exact 生成器在远域使用；portable 生成器不需要',
    '   ```',
    '',
    '4. 已有世界若已绑定其他生成器则不会被自动替换；请使用新世界。',
    '',
    '## 恢复 / 卸载',
    `1. 关闭游戏和启动器。`,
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
  const version = await validateFabric263VersionDirectory(options.versionDir);
  const versionDir = path.resolve(options.versionDir);
  const runtimeMods = await findRuntimeMods(versionDir);
  if (runtimeMods.length > 0) {
    throw new Error('该版本已安装 GeneratorLab 独立 runtime 模组，不能混装 H1；请选择干净的 26.3 Fabric 版本或先移除 mods 里的 runtime jar');
  }
  const markerPath = path.join(versionDir, H1_MARKER);
  let marker: Record<string, unknown> | null = null;
  try {
    marker = JSON.parse(await fs.readFile(markerPath, 'utf8'));
  } catch {
    marker = null;
  }
  const currentHash = await sha256File(version.jar);
  let alreadyPatched = false;
  let patchedClasses = 0;
  let backupJar = '';
  if (marker) {
    if (marker.patchedJarSha256 !== currentHash) {
      throw new Error('该版本已有 GeneratorLab H1 安装记录，但版本 jar 的 SHA-256 不匹配。拒绝重复打补丁；请恢复备份或换一个干净版本。');
    }
    if (typeof marker.backupJar !== 'string') {
      throw new Error('H1 安装记录缺少备份文件名，拒绝继续');
    }
    backupJar = path.join(versionDir, marker.backupJar);
    alreadyPatched = true;
    patchedClasses = typeof marker.patchedClasses === 'number' ? marker.patchedClasses : 0;
  } else {
    if ((await findFarlandsMods(versionDir)).length > 0) {
      throw new Error('该版本的 mods/ 中已有 farlands 模组，像是已打过 H1 补丁；请选择干净的 Minecraft 26.3 + Fabric 0.19.5 版本');
    }
    const backupPath = version.jar + '.before-generatorlab';
    if (await exists(backupPath)) {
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
      await validateZipHeader(tempJar);
      const originalHash = await sha256File(version.jar);
      await fs.copyFile(version.jar, backupPath, fsConstants.COPYFILE_EXCL);
      let replaced = false;
      try {
        await fs.rename(tempJar, version.jar);
        replaced = true;
        marker = {
          schema: 'generatorlab.h1-install/1',
          versionId: version.versionId,
          versionJar: path.basename(version.jar),
          backupJar: path.basename(backupPath),
          originalJarSha256: originalHash,
          patchedJarSha256: await sha256File(version.jar),
          patchedClasses,
          h1ModJar: path.basename(options.h1ModJar),
          patcherJar: path.basename(options.patcherJar),
          installedAt: new Date().toISOString(),
        };
        await writeJsonAtomic(markerPath, marker);
      } catch (error) {
        if (replaced) {
          await fs.copyFile(backupPath, version.jar).catch(() => undefined);
        } else {
          await fs.rm(backupPath, { force: true }).catch(() => undefined);
        }
        throw error;
      }
      backupJar = backupPath;
    } finally {
      await fs.rm(tempDir, { recursive: true, force: true });
    }
  }
  const modJar = await installModFile(versionDir, options.h1ModJar, /^farlands-g1-mod.*\.jar$/i);
  const published = await publishLibraryPackage(versionDir, options.outDir, options.manifest);
  const disabledMods = await disableFabricApiMods(versionDir);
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
  await fs.writeFile(readmePath, readme, 'utf8');
  await writeJsonAtomic(markerPath, {
    ...(marker ?? {}),
    generatorId: options.manifest.id,
    documentHash: options.manifest.documentHash,
    bundleHash: options.manifest.bundleHash,
    h1ModJar: path.basename(modJar),
    updatedAt: new Date().toISOString(),
  });
  return { mode: 'h1', versionDir, jar: version.jar, backupJar,
    patchedNow: !alreadyPatched, alreadyPatched, patchedClasses, modJar,
    packageDir: published.packageDir, readmePath, disabledMods };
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
    '1. 关闭游戏，在启动器中选择这个版本（Minecraft 26.3 + Fabric Loader 0.19.5）；不要同时装 farlands-g1（H1）模组。',
    '2. 只安装了一个生成器包时，新建世界的生成器会自动选它并写入世界 marker；世界创建后不要直接换包。',
    '3. 如果版本库里有多个包，先在版本的 `config/generatorlab.properties` 写 `generator=<id>`（本次安装是 `generator=' + manifest.id + '`），再创建新世界。',
    '4. 现有世界若已绑定其他生成器，不会被自动替换。',
    '',
    '## 恢复 / 卸载',
    '关闭游戏，删除上面列出的 runtime 模组 jar 和这个生成器包 hash 目录；然后重新启动。不要删除不是本次安装的其它模组。',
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
  const version = await validateFabric263VersionDirectory(options.versionDir);
  const versionDir = path.resolve(options.versionDir);
  if (await exists(path.join(versionDir, H1_MARKER)) || (await findFarlandsMods(versionDir)).length > 0) {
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
    await fs.mkdir(path.join(versionDir, 'generatorlab', 'packages'), { recursive: true });
    modJar = await installModFile(versionDir, options.runtimeJar, /^generatorlab-(?:standalone|runtime).*\.jar$/i);
  }
  const published = await publishLibraryPackage(versionDir, options.outDir, options.manifest);
  const displayName = await readGeneratorName(options.outDir, options.manifest.id);
  const installed = await listInstalledGenerators(versionDir);
  const readmePath = path.join(versionDir, STANDALONE_README);
  await fs.writeFile(readmePath, buildStandaloneReadme({
    version,
    manifest: options.manifest,
    displayName,
    modName: path.basename(modJar),
    installed,
  }), 'utf8');
  return { mode: 'standalone', versionDir, modJar, packageDir: published.packageDir, readmePath };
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

async function walkFiles(root: string, relative = ''): Promise<Array<{ name: string; data: Buffer }>> {
  const out: Array<{ name: string; data: Buffer }> = [];
  const entries = await fs.readdir(path.join(root, relative), { withFileTypes: true });
  entries.sort((a, b) => a.name.localeCompare(b.name));
  for (const entry of entries) {
    const rel = relative ? relative + '/' + entry.name : entry.name;
    if (entry.isDirectory()) {
      out.push(...await walkFiles(root, rel));
    } else if (entry.isFile()) {
      out.push({ name: rel, data: await fs.readFile(path.join(root, rel)) });
    }
  }
  return out;
}

function buildZip(files: Array<{ name: string; data: Buffer }>, now: Date): Buffer {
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
    `把 \`generatorlab/packages/${manifest.id}/${manifest.bundleHash}/\` 复制到目标 26.3 + Fabric 0.19.5 版本的 \`generatorlab/packages/\`，`,
    `把 \`standalone/mods/${path.basename(artifacts.runtimeJar)}\` 复制到该版本的 \`mods/\`。只装一个包时新世界自动选择；多个包写 config/generatorlab.properties。`,
    '',
    '## H1 版本',
    '参考本包内 README 或编辑器的“H1 启动（就地打补丁）”流程：在本地用 patcher 给 26.3 客户端 jar 打补丁（wide+continuity），',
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
    await fs.writeFile(temp, zip);
    await fs.rename(temp, destination);
    return { mode: 'export', filePath: destination, entries: files.map((file) => file.name) };
  } finally {
    await fs.rm(temp, { force: true });
    await fs.rm(staging, { recursive: true, force: true });
  }
}
