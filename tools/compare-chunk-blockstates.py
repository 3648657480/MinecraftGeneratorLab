"""Compare modern Anvil FULL chunks. Requires Python 3.10+ and nbtlib.

Example:
    python tools/compare-chunk-blockstates.py vanilla/region farlands/region 3 -2 --output comparison

Pass the dimension's region directory for each save. By default the vertical
range is the standard Overworld interval [-64, 320). Each blockstate dump is
UTF-8 without a BOM and uses LF, with one line of x<TAB>y<TAB>z<TAB>state per
position, sorted by numeric (x, y, z). The SHA-256 covers those exact bytes.
Use saves from the same game version because palettes may omit default properties.
The JSON report includes up to ten differences in the same coordinate order.
Exit codes: 0 for a match, 1 for differences, 2 for unreadable inputs.
"""

import argparse
from collections import Counter
import gzip
import hashlib
from io import BytesIO
import json
from pathlib import Path
import struct
import zlib

import nbtlib


def read_chunk(region_dir, cx, cz, *, expected_status="minecraft:full"):
    region_path = region_dir / f"r.{cx // 32}.{cz // 32}.mca"
    slot = (cx % 32) + 32 * (cz % 32)
    with region_path.open("rb") as region:
        region.seek(slot * 4)
        entry = int.from_bytes(region.read(4), "big")
        offset, sectors = entry >> 8, entry & 255
        if offset < 2 or sectors == 0:
            raise ValueError(f"{region_path}: missing chunk ({cx}, {cz})")
        region.seek(offset * 4096)
        length, compression = struct.unpack(">IB", region.read(5))
        if not 1 <= length <= sectors * 4096 - 4:
            raise ValueError(f"{region_path}: invalid chunk record length {length}")
        payload = region.read(length - 1)
        if len(payload) != length - 1:
            raise ValueError(f"{region_path}: truncated chunk record")
    if compression & 128:
        payload = (region_dir / f"c.{cx}.{cz}.mcc").read_bytes()
        compression &= 127
    decompress = {1: gzip.decompress, 2: zlib.decompress, 3: bytes}.get(compression)
    if decompress is None:
        raise ValueError(f"{region_path}: unsupported region compression {compression}")
    raw = decompress(payload)
    chunk = nbtlib.File.parse(BytesIO(raw))
    if (chunk["xPos"], chunk["zPos"]) != (cx, cz):
        raise ValueError(f"{region_path}: NBT coordinates do not match its region slot")
    if expected_status is not None and chunk["Status"] != expected_status:
        raise ValueError(f"{region_path}: expected {expected_status}, found {chunk['Status']}")
    return raw, chunk


def state_string(entry):
    if isinstance(entry, str):
        return str(entry)
    if set(entry) == {""}:
        # NBT wraps string entries when the palette also contains compounds.
        return state_string(entry[""])
    if "id" in entry:
        name, properties = entry["id"], entry.get("properties", {})
    else:
        name, properties = entry["Name"], entry.get("Properties", {})
    if not properties:
        return str(name)
    values = ",".join(f"{key}={properties[key]}" for key in sorted(properties))
    return f"{name}[{values}]"


def decode_section(storage):
    palette = [state_string(entry) for entry in storage["palette"]]
    if not 1 <= len(palette) <= 4096:
        raise ValueError(f"invalid palette size {len(palette)}")
    if len(palette) == 1:
        return (palette[0],) * 4096
    bits = max(4, (len(palette) - 1).bit_length())
    per_word = 64 // bits
    words = [int(word) for word in storage["data"]]
    if len(words) != (4096 + per_word - 1) // per_word:
        raise ValueError("block_states data length does not match palette")
    mask = (1 << bits) - 1
    indices = [
        (words[index // per_word] >> ((index % per_word) * bits)) & mask
        for index in range(4096)
    ]
    if max(indices) >= len(palette):
        raise ValueError("block_states data references a missing palette entry")
    return tuple(palette[index] for index in indices)


def decode_chunk(chunk, min_y, max_y):
    air_section = ("minecraft:air",) * 4096
    sections = {}
    for tag in chunk["sections"]:
        y = int(tag["Y"])
        if y in sections:
            raise ValueError(f"duplicate section Y={y}")
        sections[y] = decode_section(tag["block_states"]) if "block_states" in tag else air_section
    return [
        sections.get(y // 16, air_section)[(y % 16) * 256 + z * 16 + x]
        for x in range(16)
        for y in range(min_y, max_y)
        for z in range(16)
    ]


def dump_chunk(output, label, region, cx, cz, min_y, max_y):
    raw, chunk = read_chunk(region, cx, cz)
    if int(chunk["yPos"]) * 16 != min_y:
        raise ValueError(f"{label}: min Y does not match NBT yPos")
    states = decode_chunk(chunk, min_y, max_y)
    counts = {y: Counter() for y in range(min_y, max_y)}
    height = max_y - min_y
    digest = hashlib.sha256()
    with (output / f"{label}.tsv").open("wb") as file:
        for index, state in enumerate(states):
            x, yz = divmod(index, height * 16)
            y, z = divmod(yz, 16)
            y += min_y
            line = f"{16 * cx + x}\t{y}\t{16 * cz + z}\t{state}\n".encode("utf-8")
            file.write(line)
            digest.update(line)
            counts[y][state] += 1
    (output / f"{label}.nbt").write_bytes(raw)
    return states, {
        "sha256": digest.hexdigest(),
        "nbt_bytes": len(raw),
        "data_version": int(chunk["DataVersion"]),
        "counts_by_y": counts,
    }


def differences(left, right, cx, cz, min_y, max_y):
    first_differences = []
    by_y = Counter()
    by_state = Counter()
    for index, (vanilla, farlands) in enumerate(zip(left, right, strict=True)):
        if vanilla == farlands:
            continue
        x, yz = divmod(index, (max_y - min_y) * 16)
        y, z = divmod(yz, 16)
        y += min_y
        by_y[y] += 1
        by_state[(vanilla, farlands)] += 1
        if len(first_differences) < 10:
            first_differences.append({
                "position": [cx * 16 + x, y, cz * 16 + z],
                "vanilla": vanilla,
                "farlands": farlands,
            })
    return {
        "different_blocks": sum(by_y.values()),
        "first_difference": first_differences[0] if first_differences else None,
        "first_differences": first_differences,
        "differences_by_y": dict(sorted(by_y.items())),
        "state_changes": [
            {"vanilla": a, "farlands": b, "count": count}
            for (a, b), count in by_state.most_common()
        ],
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("vanilla_region", type=Path)
    parser.add_argument("farlands_region", type=Path)
    parser.add_argument("chunk_x", type=int)
    parser.add_argument("chunk_z", type=int)
    parser.add_argument("--min-y", type=int, default=-64)
    parser.add_argument("--max-y", type=int, default=320, help="exclusive upper bound")
    parser.add_argument("--output", type=Path, required=True, help="new output directory")
    args = parser.parse_args()
    if args.min_y >= args.max_y or args.min_y % 16 or args.max_y % 16:
        parser.error("Y bounds must be increasing multiples of 16")
    try:
        args.output.mkdir(parents=True)
        coordinates = (args.chunk_x, args.chunk_z, args.min_y, args.max_y)
        left, vanilla = dump_chunk(args.output, "vanilla", args.vanilla_region, *coordinates)
        right, farlands = dump_chunk(args.output, "farlands", args.farlands_region, *coordinates)
        if vanilla["data_version"] != farlands["data_version"]:
            raise ValueError("chunk DataVersion differs between inputs")
    except (OSError, ValueError, KeyError, struct.error, zlib.error) as error:
        parser.exit(2, f"{parser.prog}: {error}\n")
    diff = differences(left, right, *coordinates)
    report = {
        "chunk": [args.chunk_x, args.chunk_z],
        "y_range": [args.min_y, args.max_y],
        "blocks_compared": len(left),
        "vanilla": vanilla,
        "farlands": farlands,
        **diff,
    }
    (args.output / "report.json").write_text(
        json.dumps(report, indent=2) + "\n", encoding="utf-8", newline="\n"
    )
    for label, result in (("vanilla", vanilla), ("farlands", farlands)):
        print(f"{label}: sha256={result['sha256']} nbt_bytes={result['nbt_bytes']}")
    print(f"Compared {len(left)} blocks, {diff['different_blocks']} differ.")
    if diff["first_difference"]:
        print(f"First difference: {diff['first_difference']}")
    return int(diff["different_blocks"] != 0)


if __name__ == "__main__":
    raise SystemExit(main())
