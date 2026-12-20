import { inflateRawSync } from 'node:zlib';

/** Read a standard, single-disk JAR central directory without loading any classes. */
export function jarEntries(data: Buffer): Map<string, (limit: number) => Buffer> {
  let end = data.length - 22;
  for (; end >= Math.max(0, data.length - 65557); end--) {
    if (data.readUInt32LE(end) === 0x06054b50 && end + 22 + data.readUInt16LE(end + 20) === data.length) break;
  }
  if (end < Math.max(0, data.length - 65557)) throw new Error('Invalid JAR end record');
  const count = data.readUInt16LE(end + 10);
  let offset = data.readUInt32LE(end + 16);
  if (data.readUInt32LE(end + 4) !== 0 || data.readUInt16LE(end + 8) !== count
    || offset + data.readUInt32LE(end + 12) !== end) throw new Error('Invalid JAR directory');
  const entries = new Map<string, (limit: number) => Buffer>();
  for (let index = 0; index < count; index++) {
    if (offset + 46 > end || data.readUInt32LE(offset) !== 0x02014b50) throw new Error('Invalid JAR entry');
    const nameLength = data.readUInt16LE(offset + 28);
    const name = data.toString('utf8', offset + 46, offset + 46 + nameLength);
    const method = data.readUInt16LE(offset + 10);
    const compressed = data.readUInt32LE(offset + 20);
    const length = data.readUInt32LE(offset + 24);
    const local = data.readUInt32LE(offset + 42);
    if (entries.has(name) || local + 30 > end || data.readUInt32LE(local) !== 0x04034b50) {
      throw new Error('Invalid or duplicate JAR entry: ' + name);
    }
    const start = local + 30 + data.readUInt16LE(local + 26) + data.readUInt16LE(local + 28);
    if (start + compressed > end) throw new Error('Truncated JAR entry: ' + name);
    entries.set(name, (limit) => {
      if (length > limit || (method !== 0 && method !== 8)) throw new Error('Unsupported JAR entry: ' + name);
      const bytes = data.subarray(start, start + compressed);
      const result = method === 0 ? bytes : inflateRawSync(bytes, { maxOutputLength: limit });
      if (result.length !== length) throw new Error('Invalid JAR entry length: ' + name);
      return result;
    });
    offset += 46 + nameLength + data.readUInt16LE(offset + 30) + data.readUInt16LE(offset + 32);
  }
  if (offset !== end) throw new Error('Invalid JAR directory length');
  return entries;
}
