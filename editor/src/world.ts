import { createHash } from 'node:crypto';
import { jarEntries } from './jar';
import { safeSegment } from './version-path';

export interface WorldProfile {
  schema: 'generatorlab.world/1';
  name: string;
  dimensionId: string;
  dimensionType: {
    minY: number;
    height: number;
    logicalHeight: number;
    ambientLight: number;
    hasSkylight: boolean;
    hasCeiling: boolean;
  };
  noiseSettings: {
    seaLevel: number;
    defaultBlock: string;
    defaultFluid: string;
    disableMobGeneration: boolean;
    biome: string;
  };
}

export function defaultWorldProfile(): WorldProfile {
  return {
    schema: 'generatorlab.world/1',
    name: 'My Dimension',
    dimensionId: 'generatorlab:my_dimension',
    dimensionType: { minY: -64, height: 384, logicalHeight: 384, ambientLight: 0, hasSkylight: true, hasCeiling: false },
    noiseSettings: { seaLevel: 63, defaultBlock: 'minecraft:stone', defaultFluid: 'minecraft:water',
      disableMobGeneration: false, biome: 'minecraft:plains' },
  };
}

type JsonObject = Record<string, unknown>;

function object(value: unknown, field: string): JsonObject {
  if (!value || typeof value !== 'object' || Array.isArray(value)) throw new Error(field + ' must be an object');
  return value as JsonObject;
}

function identifier(value: unknown, field: string, filesystem = false): asserts value is string {
  if (typeof value !== 'string' || !/^[a-z0-9_.-]+:[a-z0-9_./-]+$/.test(value)
    || /\s/.test(value) || (filesystem && !value.split(/[:/]/).every(safeSegment))) {
    throw new Error(field + ' must be a safe namespaced identifier (namespace:path)');
  }
}

function integer(value: unknown, field: string, min: number, max: number, step = 1): number {
  if (typeof value !== 'number' || !Number.isInteger(value) || value < min || value > max || value % step) {
    throw new Error(field + ' must be an integer in [' + min + ', ' + max + ']'
      + (step > 1 ? ' and a multiple of ' + step : ''));
  }
  return value;
}

export function validateWorldProfile(value: unknown): asserts value is WorldProfile {
  const profile = object(value, 'WorldProfile');
  if (profile.schema !== 'generatorlab.world/1') throw new Error('Expected WorldProfile schema generatorlab.world/1');
  if (typeof profile.name !== 'string' || !profile.name.trim()) throw new Error('name must be a non-empty string');
  identifier(profile.dimensionId, 'dimensionId', true);
  const type = object(profile.dimensionType, 'dimensionType');
  const noise = object(profile.noiseSettings, 'noiseSettings');
  // The 26.3 DimensionType codec uses a 12-bit packed Y, reserving 32 values.
  const minY = integer(type.minY, 'minY', -2032, 2031, 16);
  const height = integer(type.height, 'height', 16, 2032 - minY, 16);
  integer(type.logicalHeight, 'logicalHeight', 1, height);
  integer(noise.seaLevel, 'seaLevel', minY, minY + height - 1);
  if (typeof type.ambientLight !== 'number' || !Number.isFinite(type.ambientLight)
    || type.ambientLight < 0 || type.ambientLight > 1) throw new Error('ambientLight must be finite and in [0, 1]');
  for (const [field, flag] of Object.entries({
    hasSkylight: type.hasSkylight, hasCeiling: type.hasCeiling, disableMobGeneration: noise.disableMobGeneration,
  })) {
    if (typeof flag !== 'boolean') throw new Error(field + ' must be a boolean');
  }
  for (const field of ['defaultBlock', 'defaultFluid', 'biome']) identifier(noise[field], field);
}

export const DIMENSIONS_FILE = 'generatorlab-export/dimensions.json';
export const WORLD_README = 'GENERATORLAB-WORLD-README.md';
export const WORLD_README_HEADER = '# GeneratorLab 自定义维度\n';

function json(value: unknown): string {
  return JSON.stringify(value, null, 2) + '\n';
}

export function mergeDimensions(existing: unknown, dimensionId: string): string {
  identifier(dimensionId, 'dimensionId', true);
  const config = existing === undefined ? { schema: 'generatorlab.dimensions/1', dimensions: [] }
    : object(existing, 'dimensions.json');
  if (config.schema !== 'generatorlab.dimensions/1' || !Array.isArray(config.dimensions)) {
    throw new Error('Expected dimensions.json schema generatorlab.dimensions/1 with a dimensions array');
  }
  for (const id of config.dimensions) identifier(id, 'Existing dimension ID');
  return json({ ...config, dimensions: [...new Set([...config.dimensions, dimensionId])] });
}

export interface WorldBases {
  dimensionType: JsonObject;
  noiseSettings: JsonObject;
}

export function readWorldBases(jar: Buffer, dimensionId: string): WorldBases {
  identifier(dimensionId, 'dimensionId', true);
  const entries = jarEntries(jar);
  const read = (name: string) => {
    const entry = entries.get(name);
    if (!entry) throw new Error('Missing 26.3 client JAR entry: ' + name);
    return object(JSON.parse(entry(4 * 1024 * 1024).toString('utf8')), name);
  };
  const version = read('version.json');
  if (version.id !== '26.3' || object(version.pack_version, 'pack_version').data_major !== 121) {
    throw new Error('WorldProfile requires a Minecraft 26.3 client JAR with data pack format 121');
  }
  const [namespace, resource] = dimensionId.split(':');
  const vanillaDimensions = ['minecraft:overworld', 'minecraft:the_nether', 'minecraft:the_end'];
  if (vanillaDimensions.includes(dimensionId)
    || ['dimension', 'dimension_type', 'worldgen/noise_settings'].some((registry) =>
      entries.has(`data/${namespace}/${registry}/${resource}.json`))) {
    throw new Error('dimensionId collides with a built-in Minecraft resource: ' + dimensionId);
  }
  return {
    dimensionType: read('data/minecraft/dimension_type/overworld.json'),
    noiseSettings: read('data/minecraft/worldgen/noise_settings/overworld.json'),
  };
}

export function buildWorldPack(profile: unknown, bases: WorldBases) {
  validateWorldProfile(profile);
  const { dimensionId, dimensionType: type, noiseSettings: noise } = profile;
  const [namespace, resource] = dimensionId.split(':');
  const slug = dimensionId.replace(/[:/]/g, '-').slice(0, 64);
  const suffix = createHash('sha256').update(dimensionId).digest('hex').slice(0, 16);
  const packName = `generatorlab-${slug}-${suffix}`;
  const packPath = 'datapacks/' + packName;
  const registry = packPath + '/data/' + namespace;
  const datapack = {
    [packPath + '/pack.mcmeta']: json({ pack: { description: profile.name, min_format: 121, max_format: 121 } }),
    [registry + '/dimension_type/' + resource + '.json']: json({
      ...bases.dimensionType, min_y: type.minY, height: type.height, logical_height: type.logicalHeight,
      ambient_light: type.ambientLight, has_skylight: type.hasSkylight, has_ceiling: type.hasCeiling,
    }),
    [registry + '/worldgen/noise_settings/' + resource + '.json']: json({
      ...bases.noiseSettings, noise: { ...object(bases.noiseSettings.noise, 'Vanilla noise'), min_y: type.minY, height: type.height },
      sea_level: noise.seaLevel, default_block: noise.defaultBlock, default_fluid: noise.defaultFluid,
      disable_mob_generation: noise.disableMobGeneration,
    }),
    [registry + '/dimension/' + resource + '.json']: json({
      type: dimensionId,
      generator: { type: 'minecraft:noise', settings: dimensionId,
        biome_source: { type: 'minecraft:fixed', biome: noise.biome } },
    }),
  };
  const readme = [
    WORLD_README_HEADER,
    `## \`${dimensionId}\``,
    '',
    '需要 Minecraft 26.3、独立 Fabric 模组 generatorlab_runtime（含 GL3.02 自定义维度注入的构建；Fabric 元数据版本 1.1.0）以及已绑定生成器的世界。',
    '此维度共用该世界当前绑定的 GeneratorLab 生成器。',
    '',
    `1. 退出世界并备份存档。若从 ZIP 安装，将 \`${packPath}/\` 放入世界的 \`datapacks/\`。保留原有数据包。`,
    `2. 将 \`${dimensionId}\` 加入世界的 \`${DIMENSIONS_FILE}\` 的 \`dimensions\` 数组。若该文件不存在，复制 ZIP 内对应文件。保留其他维度 ID。`,
    `3. 重新进入世界或重启服务器。用 \`/execute in ${dimensionId} run tp @s 0 ${noise.seaLevel + 1} 0\` 进入新维度。请先确认目标位置安全。`,
    '',
    `撤销：让玩家离开该维度并退出世界。移除 \`${packPath}/\`，从 \`${DIMENSIONS_FILE}\` 的数组中只删除 \`${dimensionId}\`，然后重新打开世界。维度的区块存档仍保留在 \`dimensions/${namespace}/${resource}/\`。`,
    '',
  ].join('\n');
  return { dimensionId, packName, packPath, datapack, readme };
}
