import { promises as fs } from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import type { CoreBridge } from './core';
import type { TerrainDraft } from './terrain';
import { MAX_Y, MIN_Y, parseTerrainPreview, parseTerrainSpawn, type TerrainView } from './terrain-preview';
import { validateFabric263VersionDirectory } from './publish';
import { checkedPath, safeSegment, withVersionLock } from './version-path';

const TIMEOUT_MS = 30000;

export function terrainDocument({ id, name, entryClass, code }: TerrainDraft) {
  if (typeof id !== 'string' || !/^[a-z][a-z0-9_]{1,31}$/.test(id)) {
    throw new Error('地形 ID 必须匹配 [a-z][a-z0-9_]{1,31}');
  }
  if (!safeSegment(id)) throw new Error('地形 ID 不能用作版本库目录名');
  if (typeof name !== 'string' || !name.trim()) throw new Error('请输入地形名称');
  if (typeof entryClass !== 'string' || !/^[A-Za-z_$][\w$]*(\.[A-Za-z_$][\w$]*)*$/.test(entryClass)) {
    throw new Error('请输入有效的 Java 入口类全名');
  }
  const sourcePath = entryClass.replaceAll('.', '/') + '.java';
  if (sourcePath.length > 200) throw new Error('Java 源码路径最多 200 字符');
  if (typeof code !== 'string' || !code.trim() || Buffer.byteLength(code, 'utf8') > 65536) {
    throw new Error('请输入 Java 源码（最多 64 KiB）');
  }
  return {
    schema: 'generatorlab.terrain.document/1', id, name: name.trim(), description: '',
    terrainApi: 1, kind: 'java', source: { entryClass, files: { [sourcePath]: code } },
  };
}

export function validateTerrainView(view: TerrainView): TerrainView {
  const { seed, chunkX, chunkZ, sliceY, localZ, bottomY, topY } = view;
  if (typeof seed !== 'string' || !/^[+-]?\d{1,19}$/.test(seed)
    || BigInt(seed) < -(1n << 63n) || BigInt(seed) >= (1n << 63n)) {
    throw new Error('Seed 必须为有符号 64 位十进制整数');
  }
  const integer = (value: number, min: number, max: number) => Number.isInteger(value) && value >= min && value <= max;
  if (![chunkX, chunkZ].every((coord) => integer(coord, -134217728, 134217727))) {
    throw new Error('Chunk X/Z 必须为整数，且区块内的方块坐标必须在 32 位整数范围内');
  }
  if (!integer(localZ, 0, 15)) throw new Error('XY 切片的局部 Z 必须为 0…15');
  if (![sliceY, bottomY, topY].every((y) => integer(y, MIN_Y, MAX_Y - 1)) || bottomY > topY) {
    throw new Error('Y 必须为 -64…319 的整数，且竖直窗口下限不得高于上限');
  }
  return { seed: BigInt(seed).toString(), chunkX, chunkZ, sliceY, localZ, bottomY, topY };
}

async function withDocument<T>(document: ReturnType<typeof terrainDocument>,
  operation: (file: string, dir: string) => Promise<T>): Promise<T> {
  const dir = await fs.mkdtemp(path.join(os.tmpdir(), 'generatorlab-terrain-'));
  try {
    const file = path.join(dir, 'terrain-document.json');
    await fs.writeFile(file, JSON.stringify(document), 'utf8');
    return await operation(file, dir);
  } finally {
    await fs.rm(dir, { recursive: true, force: true });
  }
}

export async function previewTerrain(core: CoreBridge, draft: TerrainDraft, input: TerrainView) {
  const document = terrainDocument(draft);
  const view = validateTerrainView(input);
  return withDocument(document, async (file, dir) => {
    const output = path.join(dir, 'chunk.tsv');
    await core.run([
      'terrain-fill', file, '--seed', view.seed, '--chunk-x', String(view.chunkX),
      '--chunk-z', String(view.chunkZ), '--min-y', String(MIN_Y), '--max-y', String(MAX_Y),
      '--out', output,
    ], TIMEOUT_MS, 65536);
    // Core emits at most 300 characters of block state per row, plus coordinates.
    if ((await fs.stat(output)).size > 34 * 1024 * 1024) throw new Error('terrain-fill TSV exceeds size limit');
    const preview = parseTerrainPreview(await fs.readFile(output, 'utf8'), view);
    const spawnOutput = await core.run([
      'terrain-spawn', file, '--seed', view.seed, '--min-y', String(MIN_Y), '--max-y', String(MAX_Y),
    ], TIMEOUT_MS, 65536);
    return { ...preview, spawn: parseTerrainSpawn(spawnOutput.stdout) };
  });
}

export interface TerrainBuild {
  id: string;
  hash: string;
  packDir: string;
  switches: string[];
}

export function validateTerrainSwitches(switches: string[]): void {
  const available = ['vanillaDecoration', 'features', 'structures', 'mobs'];
  if (!Array.isArray(switches) || switches.some((name) => !available.includes(name))) {
    throw new Error('未知地形开关');
  }
  if (new Set(switches).size !== switches.length) throw new Error('地形开关不能重复');
}

export async function buildTerrainPack(core: CoreBridge, draft: TerrainDraft, versionDir: string,
                                       switches: string[] = []): Promise<TerrainBuild> {
  const document = terrainDocument(draft);
  validateTerrainSwitches(switches);
  return withVersionLock(versionDir, async () => {
    await validateFabric263VersionDirectory(versionDir);
    const libraryRoot = path.join(versionDir, 'generatorlab', 'terrains', document.id);
    await checkedPath(libraryRoot, 'directory', true);
    return withDocument(document, async (file, dir) => {
      const datapack = path.join(dir, 'datapack');
      await fs.mkdir(datapack);
      await fs.writeFile(path.join(datapack, 'pack.mcmeta'), JSON.stringify({
        pack: { min_format: 121, max_format: 121, description: 'GeneratorLab terrain pack' },
      }), 'utf8');
      const args = ['terrain-pack-build', file, '--datapack', datapack, '--version', versionDir];
      if (switches.length) args.push('--switch', switches.join(','), '--confirm', switches.join(','));
      const { stdout } = await core.run(args, TIMEOUT_MS, 65536);
      const match = /^OK terrain-built id=([a-z0-9_]+) hash=([a-f0-9]{64}) bundleHash=[a-f0-9]{64} path=/m.exec(stdout);
      if (!match || match[1] !== document.id) throw new Error('无法读取 terrain-pack-build 的包 ID 和 hash');
      const [, id, hash] = match;
      return { id, hash, packDir: path.join(libraryRoot, hash), switches: [...switches] };
    });
  });
}

export interface TerrainZipExport {
  id: string;
  hash: string;
  filePath: string;
  entries: number;
}

export async function exportTerrainZip(core: CoreBridge, packDir: string, target: string): Promise<TerrainZipExport> {
  const { stdout } = await core.run(['terrain-pack-export-zip', packDir, '--out', target], 60000, 65536);
  const match = /^OK terrain-pack-export id=([a-z0-9_]+) hash=([a-f0-9]{64}) entries=(\d+) out=/m.exec(stdout);
  if (!match) throw new Error('无法读取 terrain-pack-export 的输出');
  return { id: match[1], hash: match[2], entries: Number(match[3]), filePath: target };
}

export async function importTerrainZip(core: CoreBridge, zip: string, versionDir: string): Promise<TerrainBuild> {
  const stat = await fs.stat(zip);
  if (!stat.isFile() || stat.size > 64 * 1024 * 1024) throw new Error('地形 ZIP 必须为小于 64 MiB 的文件');
  return withVersionLock(versionDir, async () => {
    await validateFabric263VersionDirectory(versionDir);
    const { stdout } = await core.run(['terrain-pack-import-zip', zip, '--version', versionDir], 60000, 65536);
    const match = /^OK terrain-pack-import id=([a-z0-9_]+) hash=([a-f0-9]{64}) path=(.+)$/m.exec(stdout.trim());
    if (!match) throw new Error('无法读取 terrain-pack-import 的输出');
    const packDir = match[3].trim();
    const manifest = JSON.parse(await fs.readFile(path.join(packDir, 'terrain.json'), 'utf8'));
    const switches = Object.entries(manifest.switches ?? {})
      .filter(([, enabled]) => enabled === true).map(([name]) => String(name));
    return { id: match[1], hash: match[2], packDir, switches };
  });
}

export function terrainDraftFromDocument(raw: unknown): TerrainDraft {
  if (!raw || typeof raw !== 'object' || Array.isArray(raw)) throw new Error('地形文档必须是 JSON 对象');
  const doc = raw as Record<string, unknown>;
  if (doc.schema !== 'generatorlab.terrain.document/1' || doc.kind !== 'java' || doc.terrainApi !== 1) {
    throw new Error('不是受支持的 generatorlab.terrain.document/1 Java 地形文档');
  }
  const source = doc.source as Record<string, unknown> | undefined;
  if (!source || typeof source.entryClass !== 'string' || !source.files
    || typeof source.files !== 'object' || Array.isArray(source.files)) {
    throw new Error('地形文档缺少 source.entryClass/files');
  }
  const files = source.files as Record<string, unknown>;
  const pathKey = source.entryClass.replaceAll('.', '/') + '.java';
  const code = files[pathKey];
  if (typeof code !== 'string') throw new Error('地形文档缺少入口类源码 ' + pathKey);
  if (typeof doc.id !== 'string' || typeof doc.name !== 'string') throw new Error('地形文档缺少 id/name');
  const draft: TerrainDraft = { id: doc.id, name: doc.name, entryClass: source.entryClass, code };
  terrainDocument(draft);
  return draft;
}

export async function loadTerrainPackDraft(packDir: string): Promise<TerrainDraft> {
  if (!packDir) throw new Error('缺少地形包目录');
  const file = path.join(packDir, 'terrain-document.json');
  const raw: unknown = JSON.parse(await fs.readFile(file, 'utf8'));
  return terrainDraftFromDocument(raw);
}

export async function saveTerrainDocumentDraft(filePath: string, draft: TerrainDraft): Promise<string> {
  const document = terrainDocument(draft);
  await fs.writeFile(filePath, JSON.stringify(document, null, 2) + '\n', 'utf8');
  return filePath;
}

export async function readTerrainDocumentDraft(filePath: string): Promise<TerrainDraft> {
  const raw: unknown = JSON.parse(await fs.readFile(filePath, 'utf8'));
  return terrainDraftFromDocument(raw);
}
