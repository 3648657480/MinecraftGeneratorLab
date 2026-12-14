"""Offline comparison against the unmodified 1.12.2 server jar."""

import argparse
from collections import Counter
import csv
import hashlib
import json
import os
from pathlib import Path
import subprocess


HERE = Path(__file__).resolve().parent
SERVER_SHA1 = "886945bfb2b978778c3a0288fd7fab09d315b25f"
SEED = 1729
CENTERS = (-12550824, 0, 12550824)
STAGES = ("base", "surface", "caves", "carved")
HEIGHT = 256


def digest(path, algorithm):
    with path.open("rb") as source:
        return hashlib.file_digest(source, algorithm).hexdigest()


def run_java(output, name, classpath, main, args):
    with (output / "points.txt").open("rb") as points, (
        output / f"{name}.csv"
    ).open("wb") as data, (output / f"{name}.stderr").open("wb") as diagnostics:
        subprocess.run(
            ["java", "-cp", os.pathsep.join(map(str, classpath)), main, *args],
            cwd=output, stdin=points, stdout=data, stderr=diagnostics, check=True,
        )


def read_columns(path, marker, points):
    rows = {}
    with path.open(encoding="ascii", newline="") as source:
        if source.readline().strip() != marker:
            raise ValueError(f"{path}: unexpected run marker")
        for x, z, biome, *stages in csv.reader(source):
            pos = int(x), int(z)
            columns = [tuple(map(int, stage.split())) for stage in stages]
            if pos in rows or len(columns) != len(STAGES) or any(len(c) != HEIGHT for c in columns):
                raise ValueError(f"{path}: invalid or duplicate column {pos}")
            rows[pos] = int(biome), columns
    if list(rows) != points:
        raise ValueError(f"{path}: sample coordinates or order differ")
    return rows


def highest(column):
    return next((y for y in range(HEIGHT - 1, -1, -1) if column[y] & 1), -1)


def compare_window(reference, probe, points, center, details):
    summary = {"columns": len(points), "cells_per_stage": len(points) * HEIGHT}
    if probe is not None:
        summary["biome_columns_equal"] = sum(reference[p][0] == probe[p][0] for p in points)
    for stage_index, stage in enumerate(STAGES):
        heights, deltas, mask_counts, state_counts, state_pairs = (Counter() for _ in range(5))
        masks_by_y = Counter()
        states_by_y = Counter()
        reference_blocks = Counter()
        for p in points:
            expected = reference[p][1][stage_index]
            ref_y = highest(expected)
            heights[ref_y] += 1
            reference_blocks.update(cell >> 1 for cell in expected)
            if probe is None:
                continue
            actual = probe[p][1][stage_index]
            actual_y = highest(actual)
            delta = actual_y - ref_y
            mask_diff = state_diff = 0
            for y, (a, b) in enumerate(zip(expected, actual)):
                if (a ^ b) & 1:
                    mask_diff += 1
                    masks_by_y[y] += 1
                if a >> 1 != b >> 1:
                    state_diff += 1
                    states_by_y[y] += 1
                    state_pairs[f"{a >> 1}->{b >> 1}"] += 1
            deltas[delta] += 1
            mask_counts[mask_diff] += 1
            state_counts[state_diff] += 1
            details.writerow([center, *p, stage, reference[p][0], probe[p][0],
                              ref_y, actual_y, delta, mask_diff, state_diff])
        result = {
            "reference_height_histogram": heights,
            "reference_block_state_counts": reference_blocks,
        }
        if probe is not None:
            result.update(
                height_columns_equal=deltas[0],
                mask_columns_equal=mask_counts[0],
                mask_cells_different=sum(n * count for n, count in mask_counts.items()),
                state_columns_equal=state_counts[0],
                state_cells_different=sum(n * count for n, count in state_counts.items()),
                height_delta_histogram=deltas,
                mask_differences_per_column_histogram=mask_counts,
                mask_differences_by_y=masks_by_y,
                state_differences_per_column_histogram=state_counts,
                state_differences_by_y=states_by_y,
                state_transitions=state_pairs,
            )
        summary[stage] = result
    return summary


def save_json(path, data):
    path.write_text(json.dumps(data, indent=2, sort_keys=True) + "\n", encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--server", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True, help="New directory for this run")
    args = parser.parse_args()
    server, output = args.server.resolve(), args.output.resolve()
    if digest(server, "sha1") != SERVER_SHA1:
        parser.error("server jar SHA-1 does not match Mojang's 1.12.2 server metadata")
    output.mkdir(parents=True, exist_ok=False)
    groups = {
        c: [(c + x, z) for z in (-32, 0, 16, 64, 256) for x in range(-64, 65)]
        for c in CENTERS
    }
    near = {(x, z) for cx, cz in ((0, 0), (3, -2))
            for x in range(cx * 16, cx * 16 + 16) for z in range(cz * 16, cz * 16 + 16)}
    near.update((x, 16) for x in range(-64, 65))
    near.update((x, 32) for x in range(-2, 2))
    groups[0] = sorted(near)
    points = sorted((p for group in groups.values() for p in group),
                    key=lambda p: (p[0] // 16, p[1] // 16, p))
    (output / "points.txt").write_text("".join(f"{x} {z}\n" for x, z in points), encoding="ascii")
    reference_classes, probe_classes = output / "reference-classes", output / "probe-classes"
    subprocess.run(["javac", "-Xlint:all", "-cp", server, "-d", reference_classes,
                    HERE / "Release112Reference.java", HERE / "Release112Server.java"], check=True)
    run_java(output, "server", [reference_classes, server], "Release112Server", [str(SEED)])
    reference = read_columns(output / "server.csv", f"1.12.2-server-carvers-v1 seed={SEED}", points)
    save_json(output / "baseline.json", {
        c: compare_window(reference, None, group, c, None) for c, group in groups.items()
    })

    backend = HERE.parents[2] / "mod/src/main/java/com/farlands/g1/worldgen/pre118"
    sources = ("Release112Terrain", "Release112Biomes", "Release112Simplex",
               "Release112Surface", "Release112Octaves", "Release112Carvers")
    subprocess.run(["javac", "-Xlint:all", "-d", probe_classes,
                    *(backend / f"{name}.java" for name in sources),
                    HERE.parent / "Release112Probe.java"], check=True)
    summary = {"seed": SEED, "server_sha1": SERVER_SHA1, "server_sha256": digest(server, "sha256")}
    modes = ("vanilla-order", "unbranched", "folded", "unfolded")
    vanilla_matches = True
    for mode in modes:
        run_java(output, mode, [probe_classes], "com.farlands.g1.worldgen.pre118.Release112Probe", [mode, str(SEED)])
        probe = read_columns(output / f"{mode}.csv", f"pre118-1122-carvers-v1 mode={mode} seed={SEED}", points)
        with (output / f"{mode}-differences.csv").open("w", encoding="ascii", newline="") as data:
            details = csv.writer(data)
            details.writerow(["center_x", "x", "z", "stage", "reference_biome", "probe_biome",
                              "reference_y", "probe_y", "delta_y", "mask_cells_different", "states_different"])
            summary[mode] = windows = {
                c: compare_window(reference, probe, group, c, details) for c, group in groups.items()
            }
        if mode == "vanilla-order":
            vanilla_matches = probe == reference
        for center, result in windows.items():
            stage = result["carved"]
            print(f"{mode:13} X={center:9} height={stage['height_columns_equal']}/{result['columns']} "
                  f"mask={stage['mask_columns_equal']}/{result['columns']} "
                  f"mask cells different={stage['mask_cells_different']} "
                  f"state cells different={stage['state_cells_different']}", flush=True)
    summary["output_sha256"] = {
        name: digest(output / name, "sha256")
        for name in ("points.txt", "server.csv", *(f"{mode}.csv" for mode in modes))
    }
    save_json(output / "summary.json", summary)
    if not vanilla_matches:
        raise SystemExit("Vanilla-order probe differs from the vanilla server reference")
    near = summary["unfolded"][0]
    if any(near["carved"][metric] * 100 < near["columns"] * 99
           for metric in ("height_columns_equal", "mask_columns_equal")):
        raise SystemExit("Pre118 near-field agreement is below 99%")


if __name__ == "__main__":
    main()
