import { randomBytes } from 'node:crypto';
import { promises as fs } from 'node:fs';
import path from 'node:path';

export interface PublishManifest {
  id: string;
  documentHash: string;
  bundleHash: string;
  [key: string]: unknown;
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
