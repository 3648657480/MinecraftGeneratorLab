import { randomBytes } from 'node:crypto';
import { promises as fs } from 'node:fs';
import path from 'node:path';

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
  const stat = await fs.stat(dir);
  if (!stat.isDirectory()) {
    throw new Error('选择的路径不是目录：' + dir);
  }
  const base = path.basename(dir);
  const names = await fs.readdir(dir);
  const jsonNames = names.filter((name) => name.toLowerCase().endsWith('.json'))
    .sort((a, b) => (a === base + '.json' ? -1 : b === base + '.json' ? 1 : a.localeCompare(b)));
  let version: {
    id?: unknown; mainClass?: unknown; libraries?: unknown;
    clientVersion?: unknown; inheritsFrom?: unknown; patches?: unknown;
  } | null = null;
  let versionJson: string | null = null;
  for (const name of jsonNames) {
    try {
      const parsed = JSON.parse((await fs.readFile(path.join(dir, name), 'utf8')).replace(/^\uFEFF/, ''));
      if (parsed && typeof parsed === 'object' && typeof parsed.id === 'string'
        && typeof parsed.mainClass === 'string' && Array.isArray(parsed.libraries)
        && parsed.libraries.length > 0) {
        version = parsed;
        versionJson = path.join(dir, name);
        break;
      }
    } catch {
      // not a version JSON; keep looking
    }
  }
  if (!version || !versionJson) {
    throw new Error('不是 Minecraft 版本目录：缺少有效版本 JSON（id/mainClass/libraries）' + dir);
  }
  const versionId = String(version.id);
  const mainClass = String(version.mainClass);
  if (!mainClass.startsWith('net.fabricmc.loader.')) {
    throw new Error('不是 Fabric 版本：mainClass=' + mainClass);
  }
  const libraries = version.libraries as Array<{ name?: unknown }>;
  const patches = Array.isArray(version.patches)
    ? (version.patches as Array<{ id?: unknown; version?: unknown }>) : [];
  const gamePatch = patches.find((entry) => entry?.id === 'game' && typeof entry.version === 'string');
  const fabricPatch = patches.find((entry) => entry?.id === 'fabric' && typeof entry.version === 'string');
  const loader = libraries.find((entry) => typeof entry?.name === 'string'
    && entry.name.startsWith('net.fabricmc:fabric-loader:'));
  if (!loader && !fabricPatch) {
    throw new Error('不是 Fabric 版本：版本 JSON 的 libraries 中没有 net.fabricmc:fabric-loader');
  }
  const loaderVersion = loader
    ? (String(loader.name).split(':').pop() ?? '')
    : String(fabricPatch?.version ?? '');
  if (loaderVersion !== '0.19.5') {
    throw new Error('仅支持 Fabric Loader 0.19.5，当前为 ' + (loaderVersion || '未知'));
  }
  let clientVersion = typeof version.clientVersion === 'string' ? version.clientVersion : undefined;
  if (!clientVersion && typeof version.inheritsFrom === 'string') {
    clientVersion = version.inheritsFrom;
  }
  if (!clientVersion) {
    const minecraftLibrary = libraries.find((entry) => typeof entry?.name === 'string'
      && /^(?:com\.mojang|net\.minecraft):minecraft:/.test(entry.name));
    if (minecraftLibrary) {
      clientVersion = String(minecraftLibrary.name).split(':')[2];
    }
  }
  if (!clientVersion && gamePatch) {
    clientVersion = String(gamePatch.version);
  }
  if (clientVersion !== '26.3') {
    throw new Error('仅支持 Minecraft 26.3（需版本 JSON 的 clientVersion、inheritsFrom、libraries 或 HMCL patches(game) 内容为 26.3，'
      + '不会用版本目录/文件名推断），当前为 ' + (clientVersion ?? '未知'));
  }
  const jarCandidates = [path.join(dir, versionId + '.jar'), path.join(dir, base + '.jar')];
  let jar: string | null = null;
  for (const candidate of jarCandidates) {
    try {
      if ((await fs.stat(candidate)).isFile()) {
        jar = candidate;
        break;
      }
    } catch {
      // try next candidate
    }
  }
  if (!jar) {
    throw new Error('不是有效的 Minecraft 版本目录：缺少版本 jar（需要 ' + versionId + '.jar 或 ' + base + '.jar）');
  }
  return { versionId, versionJson, jar, loaderVersion, clientVersion };
}

/** List version-local farlands-g1 mods (used to reject mixed H1/standalone installs). */
export async function findFarlandsMods(versionDir: string): Promise<string[]> {
  try {
    const entries = await fs.readdir(path.join(path.resolve(versionDir), 'mods'));
    return entries.filter((name) => /^farlands.*\.jar$/i.test(name)).map((name) =>
      path.join(path.resolve(versionDir), 'mods', name));
  } catch {
    return [];
  }
}

/** List version-local standalone runtime mods. */
export async function findRuntimeMods(versionDir: string): Promise<string[]> {
  try {
    const entries = await fs.readdir(path.join(path.resolve(versionDir), 'mods'));
    return entries.filter((name) => /^generatorlab-(?:standalone|runtime).*\.jar$/i.test(name))
      .map((name) => path.join(path.resolve(versionDir), 'mods', name));
  } catch {
    return [];
  }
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
): Promise<{ packageDir: string; created: boolean }> {
  if (!/^[a-z][a-z0-9_]{1,31}$/.test(manifest.id)) {
    throw new Error('invalid generator id: ' + manifest.id);
  }
  if (!/^[0-9a-f]{64}$/.test(manifest.bundleHash)) {
    throw new Error('invalid bundleHash: ' + manifest.bundleHash);
  }
  const root = path.join(versionDir, 'generatorlab', 'packages', manifest.id);
  const target = path.join(root, manifest.bundleHash);
  await fs.mkdir(root, { recursive: true });
  try {
    const existing = JSON.parse(await fs.readFile(path.join(target, 'manifest.json'), 'utf8'));
    if (existing.id === manifest.id && existing.documentHash === manifest.documentHash
      && existing.bundleHash === manifest.bundleHash) {
      return { packageDir: target, created: false };
    }
  } catch {
    // missing, partial or mismatching old directory: replace below
  }
  const token = process.pid + '-' + Date.now() + '-' + randomBytes(4).toString('hex');
  const staging = target + '.tmp-' + token;
  const backup = target + '.bak-' + token;
  let movedOld = false;
  try {
    await fs.cp(outDir, staging, { recursive: true });
    const staged = JSON.parse(await fs.readFile(path.join(staging, 'manifest.json'), 'utf8'));
    if (staged.id !== manifest.id || staged.documentHash !== manifest.documentHash
      || staged.bundleHash !== manifest.bundleHash) {
      throw new Error('staged package manifest does not match the compiled manifest');
    }
    try {
      await fs.stat(target);
      await fs.rename(target, backup);
      movedOld = true;
    } catch (error) {
      if ((error as NodeJS.ErrnoException).code !== 'ENOENT') {
        throw error;
      }
    }
    await fs.rename(staging, target);
    if (movedOld) {
      await fs.rm(backup, { recursive: true, force: true });
    }
    return { packageDir: target, created: true };
  } catch (error) {
    if (movedOld) {
      try {
        await fs.rename(backup, target);
      } catch {
        // leave the backup for manual recovery; avoid deleting it
      }
    }
    await fs.rm(staging, { recursive: true, force: true });
    throw error;
  }
}
