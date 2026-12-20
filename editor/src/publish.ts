import { randomBytes } from 'node:crypto';
import { promises as fs } from 'node:fs';
import path from 'node:path';
import { jarEntries } from './jar';
import { checkedPath, safeSegment } from './version-path';

export interface PublishManifest {
  id: string;
  documentHash: string;
  bundleHash: string;
  [key: string]: unknown;
}

export interface Fabric263Version {
  versionId: string;
  versionJson: string;
  jar: string;
  loaderVersion: string;
  clientVersion: string;
}

/**
 * Validate a Minecraft 26.3 + Fabric Loader 0.19.5 version directory before
 * Lab patches it or writes mods/packages into it.
 */
export async function validateFabric263VersionDirectory(versionDir: string): Promise<Fabric263Version> {
  const dir = path.resolve(versionDir);
  await checkedPath(dir, 'directory');
  const base = path.basename(dir);
  const names = await fs.readdir(dir);
  const jsonNames = names.filter((name) => name.toLowerCase().endsWith('.json'))
    .sort((a, b) => (a === base + '.json' ? -1 : b === base + '.json' ? 1 : a.localeCompare(b)));
  let version: {
    id?: unknown; mainClass?: unknown; libraries?: unknown;
    clientVersion?: unknown; inheritsFrom?: unknown; patches?: unknown; jar?: unknown; gameDir?: unknown;
  } | null = null;
  let versionJson: string | null = null;
  for (const name of jsonNames) {
    await checkedPath(path.join(dir, name), 'file');
    try {
      const parsed = JSON.parse((await fs.readFile(path.join(dir, name), 'utf8')).replace(/^\uFEFF/, ''));
      if (parsed && typeof parsed === 'object' && typeof parsed.id === 'string'
        && typeof parsed.mainClass === 'string') {
        if (version) throw new Error('Conflicting version JSON: ' + name);
        version = parsed;
        versionJson = path.join(dir, name);
      }
    } catch (error) {
      if (!(error instanceof SyntaxError) || name === base + '.json') throw error;
      // Unrelated JSON.
    }
  }
  if (!version || !versionJson) {
    throw new Error('不是 Minecraft 版本目录：缺少有效版本 JSON（id/mainClass/libraries）' + dir);
  }
  const versionId = String(version.id);
  if (!safeSegment(versionId)) throw new Error('Unsafe version id: ' + versionId);
  const mainClass = String(version.mainClass);
  if (!/^net\.fabricmc\.loader\.(?:impl\.)?launch\.knot\.KnotClient$/.test(mainClass)) {
    throw new Error('不是 Fabric 版本：mainClass=' + mainClass);
  }
  const libraries = Array.isArray(version.libraries) ? version.libraries as Array<{ name?: unknown }> : [];
  const patches = Array.isArray(version.patches)
    ? version.patches as Array<{ id?: unknown; version?: unknown }> : [];
  const patchVersions = (id: string) => patches.filter((entry) => entry?.id === id).map((entry) => entry.version);
  const libraryVersions = (pattern: RegExp) => libraries.flatMap((entry) => {
    const match = typeof entry?.name === 'string' ? pattern.exec(entry.name) : null;
    return match ? [match[1]] : [];
  });
  const loaderVersions = [...patchVersions('fabric'), ...libraryVersions(/^net\.fabricmc:fabric-loader:([^:]+)$/)];
  const clientVersions = [version.clientVersion, version.inheritsFrom].filter((value) => value !== undefined)
    .concat(patchVersions('game'), libraryVersions(/^(?:com\.mojang|net\.minecraft):minecraft:([^:]+)$/));
  const loaderVersion = '0.19.5';
  const clientVersion = '26.3';
  if (!loaderVersions.length || loaderVersions.some((value) => value !== loaderVersion)) {
    throw new Error('仅支持 Fabric Loader 0.19.5，版本信息缺失或冲突');
  }
  if (!clientVersions.length || clientVersions.some((value) => value !== clientVersion)) {
    throw new Error('仅支持 Minecraft 26.3，版本信息缺失或冲突');
  }
  if (version.gameDir !== undefined && (typeof version.gameDir !== 'string'
    || path.relative(dir, path.resolve(dir, version.gameDir)) !== '')) {
    throw new Error('This profile declares a different gameDir; use a dedicated version-local game directory.');
  }
  const jarCandidates = [versionId + '.jar', base + '.jar'];
  if (version.jar !== undefined && (typeof version.jar !== 'string' || !safeSegment(version.jar)
    || !jarCandidates.includes(version.jar + '.jar'))) {
    throw new Error('Version JSON refers to a client jar outside the supported local profile');
  }
  const jars: string[] = [];
  for (const name of jarCandidates) {
    if (jars.some((file) => process.platform === 'win32'
      ? path.basename(file).toLowerCase() === name.toLowerCase() : path.basename(file) === name)) continue;
    const candidate = path.join(dir, name);
    if (await checkedPath(candidate, 'file', true)) jars.push(candidate);
  }
  if (jars.length > 1) throw new Error('Conflicting version jars: ' + jars.join(', '));
  const jar = jars[0];
  if (jar && version.jar !== undefined && path.basename(jar) !== version.jar + '.jar') {
    throw new Error('Declared client jar is missing: ' + version.jar);
  }
  if (!jar) {
    throw new Error('不是有效的 Minecraft 版本目录：缺少版本 jar（需要 ' + versionId + '.jar 或 ' + base + '.jar）');
  }
  await validateLauncherGameDir(dir, versionId);
  return { versionId, versionJson, jar, loaderVersion, clientVersion };
}

/** The official launcher defaults to a shared gameDir unless a profile overrides it. */
async function validateLauncherGameDir(directory: string, versionId: string): Promise<void> {
  const versions = path.dirname(directory);
  if (path.basename(versions).toLowerCase() !== 'versions') return;
  const gameRoot = path.dirname(versions);
  for (const name of ['launcher_profiles.json', 'launcher_profiles_microsoft_store.json']) {
    const config = path.join(gameRoot, name);
    if (!await checkedPath(config, 'file', true)) continue;
    const data = JSON.parse((await fs.readFile(config, 'utf8')).replace(/^\uFEFF/, ''));
    for (const profile of Object.values(data.profiles ?? {}) as Array<{ lastVersionId?: string; gameDir?: string }>) {
      if (profile?.lastVersionId !== versionId) continue;
      const effective = profile.gameDir ? path.resolve(gameRoot, profile.gameDir) : gameRoot;
      if (path.relative(directory, effective) !== '') {
        throw new Error('Launcher gameDir differs from selected version directory: ' + effective);
      }
    }
  }
}

export async function versionMods(versionDir: string): Promise<Array<{ file: string; id?: string }>> {
  const mods = path.join(path.resolve(versionDir), 'mods');
  if (!await checkedPath(mods, 'directory', true)) return [];
  const found: Array<{ file: string; id?: string }> = [];
  for (const name of await fs.readdir(mods)) {
    if (!name.toLowerCase().endsWith('.jar')) continue;
    const file = path.join(mods, name);
    await checkedPath(file, 'file');
    const bytes = await fs.readFile(file);
    const metadata = bytes[0] === 0x50 && bytes[1] === 0x4b
      ? jarEntries(bytes).get('fabric.mod.json') : undefined;
    const id = metadata ? JSON.parse(metadata(1024 * 1024).toString('utf8')).id : undefined;
    found.push({ file, id: typeof id === 'string' ? id : undefined });
  }
  return found;
}

export async function findFarlandsMods(versionDir: string): Promise<string[]> {
  return (await versionMods(versionDir)).filter(({ file, id }) =>
    id ? id === 'farlands-g1' : /^farlands.*\.jar$/i.test(path.basename(file))).map(({ file }) => file);
}

export async function findRuntimeMods(versionDir: string): Promise<string[]> {
  return (await versionMods(versionDir)).filter(({ file, id }) =>
    id ? id === 'generatorlab_runtime' : /^generatorlab-(?:standalone|runtime).*\.jar$/i.test(path.basename(file)))
    .map(({ file }) => file);
}

/**
 * Publish a compiled bundle into the immutable H1 version library. Copies to a
 * unique staging directory, verifies its manifest, moves any previous same-hash
 * directory to a backup, then renames staging into place. A verified identical
 * hash is a no-op; a failed rename restores the old package.
 */
export async function publishLibraryPackage(
  versionDir: string,
  outDir: string,
  manifest: PublishManifest,
  rollback?: Array<() => Promise<void>>,
): Promise<{ packageDir: string; created: boolean }> {
  if (!/^[a-z][a-z0-9_]{1,31}$/.test(manifest.id)) {
    throw new Error('invalid generator id: ' + manifest.id);
  }
  if (!/^[0-9a-f]{64}$/.test(manifest.bundleHash)) {
    throw new Error('invalid bundleHash: ' + manifest.bundleHash);
  }
  await checkedPath(versionDir, 'directory');
  await checkedPath(outDir, 'directory');
  const root = path.join(versionDir, 'generatorlab', 'packages', manifest.id);
  const target = path.join(root, manifest.bundleHash);
  await checkedPath(root, 'directory', true);
  const targetExists = await checkedPath(target, 'directory', true);
  await fs.mkdir(root, { recursive: true });
  try {
    await checkedPath(path.join(target, 'manifest.json'), 'file');
    const existing = JSON.parse(await fs.readFile(path.join(target, 'manifest.json'), 'utf8'));
    if (existing.id === manifest.id && existing.documentHash === manifest.documentHash
      && existing.bundleHash === manifest.bundleHash && await sameTree(target, outDir)) {
      return { packageDir: target, created: false };
    }
  } catch {
    // missing, partial or mismatching old directory: replace below
  }
  const token = process.pid + '-' + Date.now() + '-' + randomBytes(4).toString('hex');
  const staging = target + '.tmp-' + token;
  const quarantine = path.join(versionDir, 'generatorlab', 'quarantine');
  const backup = path.join(quarantine, manifest.id + '@' + manifest.bundleHash + '.bak-' + token);
  let movedOld = false;
  try {
    await fs.cp(outDir, staging, { recursive: true, force: false, errorOnExist: true, filter: async (file) => {
      const stat = await fs.lstat(file);
      await checkedPath(file, stat.isDirectory() ? 'directory' : 'file');
      return true;
    } });
    const staged = JSON.parse(await fs.readFile(path.join(staging, 'manifest.json'), 'utf8'));
    if (staged.id !== manifest.id || staged.documentHash !== manifest.documentHash
      || staged.bundleHash !== manifest.bundleHash) {
      throw new Error('staged package manifest does not match the compiled manifest');
    }
    if (targetExists) {
      await checkedPath(target, 'directory');
      await checkedPath(quarantine, 'directory', true);
      await fs.mkdir(quarantine, { recursive: true });
      await fs.rename(target, backup);
      movedOld = true;
    }
    await fs.rename(staging, target);
    rollback?.push(async () => {
      await checkedPath(target, 'directory');
      await checkedPath(staging, 'directory', true);
      await fs.rename(target, staging);
      if (movedOld) await fs.rename(backup, target);
    });
    return { packageDir: target, created: true };
  } catch (error) {
    if (movedOld) {
      try {
        await fs.rename(backup, target);
      } catch (rollbackError) {
        throw new AggregateError([error, rollbackError], 'Package rollback failed, recover from ' + backup);
      }
    }
    await fs.rm(staging, { recursive: true, force: true });
    throw error;
  }
}


async function sameTree(installed: string, compiled: string): Promise<boolean> {
  const entries = await fs.readdir(compiled, { withFileTypes: true });
  if ((await fs.readdir(installed)).length !== entries.length) return false;
  for (const entry of entries) {
    const left = path.join(installed, entry.name);
    const right = path.join(compiled, entry.name);
    if (entry.isDirectory()) {
      await checkedPath(left, 'directory');
      if (!await sameTree(left, right)) return false;
    } else {
      await checkedPath(left, 'file');
      if (!(await fs.readFile(left)).equals(await fs.readFile(right))) return false;
    }
  }
  return true;
}
