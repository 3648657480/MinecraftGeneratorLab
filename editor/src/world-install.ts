import { randomUUID } from 'node:crypto';
import { promises as fs } from 'node:fs';
import path from 'node:path';
import { buildZip, installTransaction, replaceInstallText, validateExportPath } from './install';
import { validateFabric263VersionDirectory } from './publish';
import { checkedPath } from './version-path';
import {
  buildWorldPack, DIMENSIONS_FILE, mergeDimensions, readWorldBases, validateWorldProfile,
  WORLD_README, WORLD_README_HEADER,
} from './world';

async function generateWorldPack(profile: unknown, versionDir: string) {
  validateWorldProfile(profile);
  const { jar } = await validateFabric263VersionDirectory(versionDir);
  return buildWorldPack(profile, readWorldBases(await fs.readFile(jar), profile.dimensionId));
}

export async function exportWorldZip(profile: unknown, versionDir: string, target: string) {
  const destination = await validateExportPath(target);
  const pack = await generateWorldPack(profile, versionDir);
  const files = Object.entries({
    ...pack.datapack,
    [DIMENSIONS_FILE]: mergeDimensions(undefined, pack.dimensionId),
    [WORLD_README]: pack.readme,
  }).map(([name, contents]) => ({ name, data: Buffer.from(contents) }));
  const temp = path.join(path.dirname(destination), '.generatorlab-export-' + randomUUID());
  try {
    await fs.writeFile(temp, buildZip(files, new Date()), { flag: 'wx' });
    await checkedPath(path.dirname(destination), 'directory');
    await fs.link(temp, destination);
  } finally {
    await fs.rm(temp, { force: true });
  }
  return { filePath: destination, entries: files.map((file) => file.name) };
}

export async function installWorldProfile(profile: unknown, selectedWorld: string) {
  const world = path.resolve(selectedWorld);
  const saves = path.dirname(world);
  if (path.basename(saves) !== 'saves') {
    throw new Error('Select a world inside <versionDir>/saves/<world>');
  }
  const versionDir = path.dirname(saves);
  return installTransaction(world, async (rollback) => {
    await checkedPath(path.join(world, 'level.dat'), 'file');
    const pack = await generateWorldPack(profile, versionDir);
    const packDir = path.join(world, pack.packPath);
    if (await checkedPath(packDir, 'directory', true)) throw new Error('Datapack already exists: ' + packDir);
    const configPath = path.join(world, DIMENSIONS_FILE);
    const existingConfig = await checkedPath(configPath, 'file', true)
      ? JSON.parse(await fs.readFile(configPath, 'utf8')) : undefined;
    const config = mergeDimensions(existingConfig, pack.dimensionId);
    const readmePath = path.join(world, WORLD_README);
    const existingReadme = await checkedPath(readmePath, 'file', true)
      ? await fs.readFile(readmePath, 'utf8') : null;
    if (existingReadme !== null && !existingReadme.startsWith(WORLD_README_HEADER)) {
      throw new Error('World README path is occupied: ' + readmePath);
    }
    const readme = existingReadme
      ? existingReadme.trimEnd() + '\n\n' + pack.readme.slice(WORLD_README_HEADER.length).trimStart()
      : pack.readme;

    for (const directory of [path.dirname(packDir), path.dirname(configPath)]) {
      if (!await checkedPath(directory, 'directory', true)) {
        await fs.mkdir(directory);
        rollback.push(async () => {
          await checkedPath(directory, 'directory');
          await fs.rmdir(directory);
        });
      }
    }

    const staging = await fs.mkdtemp(path.join(world, '.generatorlab-world-'));
    try {
      for (const [file, contents] of Object.entries(pack.datapack)) {
        const target = path.join(staging, file.slice(pack.packPath.length + 1));
        await fs.mkdir(path.dirname(target), { recursive: true });
        await fs.writeFile(target, contents, { flag: 'wx' });
      }
      await replaceInstallText(configPath, config, rollback);
      await replaceInstallText(readmePath, readme, rollback);
      await checkedPath(path.dirname(packDir), 'directory');
      if (await checkedPath(packDir, 'directory', true)) throw new Error('Datapack already exists: ' + packDir);
      await fs.rename(staging, packDir);
    } catch (error) {
      await checkedPath(staging, 'directory');
      await fs.rm(staging, { recursive: true });
      throw error;
    }
    return { worldDir: world, dimensionId: pack.dimensionId, packDir, readmePath };
  });
}
