import { randomUUID } from 'node:crypto';
import { promises as fs } from 'node:fs';
import path from 'node:path';

export function safeSegment(name: string): boolean {
  return !!name && !/[<>:"/\\|?*\x00-\x1f]/.test(name) && !/[ .]$/.test(name)
    && !/^(?:con|prn|aux|nul|com[1-9???]|lpt[1-9???])(?:\.|$)/i.test(name);
}

/** Inspect every component, including the selected directory's ancestors. */
export async function checkedPath(file: string, kind: 'file' | 'directory', optional = false): Promise<boolean> {
  const resolved = path.resolve(file);
  const root = path.parse(resolved).root;
  const parts = resolved.slice(root.length).split(path.sep).filter(Boolean);
  let current = root;
  for (const [index, part] of parts.entries()) {
    if (!safeSegment(part)) throw new Error('Unsafe path component: ' + part);
    current = path.join(current, part);
    const stat = await fs.lstat(current).catch((error: NodeJS.ErrnoException) => {
      if (optional && error.code === 'ENOENT') return null;
      throw error;
    });
    if (!stat) return false;
    const real = await fs.realpath(current);
    if (stat.isSymbolicLink() || path.relative(current, real) !== '') {
      throw new Error('Unexpected link or redirected path: ' + current);
    }
    const isFile = index === parts.length - 1 && kind === 'file';
    if (isFile ? !stat.isFile() : !stat.isDirectory()) {
      throw new Error('Unexpected path type: ' + current);
    }
  }
  return true;
}

const operations = new Map<string, Promise<unknown>>();

export async function withVersionLock<T>(directory: string, work: () => Promise<T>): Promise<T> {
  await checkedPath(directory, 'directory');
  const real = await fs.realpath(directory);
  const key = process.platform === 'win32' ? real.toLowerCase() : real;
  const previous = operations.get(key) ?? Promise.resolve();
  const next = previous.catch(() => undefined).then(async () => {
    await checkedPath(directory, 'directory');
    return work();
  });
  operations.set(key, next);
  try {
    return await next;
  } finally {
    if (operations.get(key) === next) operations.delete(key);
  }
}


export class VersionManagerSession<Owner> {
  private selection?: { owner: Owner; token: string; directory: string };

  select(owner: Owner, directory: string): string {
    const token = randomUUID();
    this.selection = { owner, token, directory };
    return token;
  }

  directory(owner: Owner, token: string): string {
    if (!this.selection || this.selection.owner !== owner || this.selection.token !== token) {
      throw new Error('Invalid or expired version manager session');
    }
    return this.selection.directory;
  }
}
