#!/usr/bin/env python3
"""Compare fresh FULL chunks with the same absolute feature order in two FarLands frames."""

import argparse
import hashlib
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys


NEAR = (3, -2)
FAR = (134217711, 0)
REGION = Path("world/dimensions/minecraft/overworld/region")


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def generate(args, name, chunk, origin):
    run = args.output / name
    (run / "mods").mkdir(parents=True)
    mod = run / "mods" / args.mod.name
    shutil.copy2(args.mod, mod)
    (run / "eula.txt").write_text("eula=true\n", encoding="ascii")
    (run / "server.properties").write_text(
        "level-seed=1729\nlevel-type=minecraft:normal\ngenerate-structures=false\n"
        "server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\n"
        "view-distance=4\nsimulation-distance=4\nmax-tick-time=-1\n"
        "region-file-compression=deflate\n",
        encoding="ascii",
    )
    x, z = chunk
    ox, oz = origin
    flags = [
        "-XX:ActiveProcessorCount=4", "-Xmx2G",
        "-Dfarlands.worldgen.parallel=false", "-Dfarlands.terrain.mode=vanilla",
        f"-Dfarlands.testgen={x},{z}", "-Dfarlands.testgen.grid=1",
        f"-Dfarlands.testgen.origin={ox},0,{oz}",
        "-Dfarlands.testgen.isolated=true",
    ]
    launcher = [
        args.java, *flags, "-cp", args.classpath,
        "net.fabricmc.loader.impl.launch.knot.KnotServer", "nogui",
    ]
    log = run / "console.log"
    with log.open("wb") as stream:
        stream.write(f"{mod.name} SHA-256={digest(mod)}\n".encode("ascii"))
        stream.write(f"Fork SHA-256={args.fork_hash}\n".encode("ascii"))
        stream.flush()
        subprocess.run(launcher, cwd=run, stdin=subprocess.DEVNULL, stdout=stream,
                       stderr=subprocess.STDOUT, timeout=180, check=True)
    output = log.read_text(encoding="utf-8", errors="replace")
    frame = f"[Bench] frame origin=({ox},0,{oz}) absoluteMin=({x * 16},{z * 16})"
    if (frame not in output or args.marker not in output
            or not re.search(r"\[Bench\] grid=1 n=1 .*seed=1729 pathInterp=[1-9]\d*", output)
            or "Stopping server" not in output or output.count("Saving chunks for level") < 3):
        raise RuntimeError(f"missing version, generation or save evidence in {log}")
    if ("isolated frame test: initial spawn search skipped" not in output
            or "[Bench] ordered FEATURES radius=" not in output):
        raise RuntimeError(f"missing evidence of isolated, ordered generation in {log}")
    return run / REGION


def compare(chunk, first, second, output):
    return subprocess.run([
        sys.executable, Path(__file__).with_name("compare-chunk-blockstates.py"),
        first, second, *map(str, chunk), "--output", output,
    ]).returncode


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--java", type=Path, required=True, help="JDK 25 Java executable")
    parser.add_argument("--classpath", required=True,
                        help="absolute server classpath with the matching identity fork and Fabric Loader")
    parser.add_argument("--mod", type=Path, required=True)
    parser.add_argument("--near-baseline", type=Path, required=True,
                        help="region directory for the V2 zero-frame reference at (3,-2), seed 1729")
    parser.add_argument("--output", type=Path, required=True, help="new evidence directory")
    parser.add_argument("--marker", default="absolute-worldgen-seeds-v1")
    args = parser.parse_args()
    args.java = args.java.resolve(strict=True)
    args.mod = args.mod.resolve(strict=True)
    fork = Path(args.classpath.split(os.pathsep, 1)[0])
    args.fork_hash = digest(fork)
    args.output.mkdir(parents=True)
    near_a = generate(args, "near-zero", NEAR, (0, 0))
    near_b = generate(args, "near-shifted", NEAR, (1, 0))
    far_a = generate(args, "far-centered", FAR, FAR)
    far_b = generate(args, "far-shifted", FAR, (FAR[0] - 1, FAR[1]))
    results = [
        compare(NEAR, args.near_baseline, near_a, args.output / "near-baseline"),
        compare(NEAR, near_a, near_b, args.output / "near-frames"),
        compare(FAR, far_a, far_b, args.output / "far-frames"),
    ]
    if results[0] == 0:
        baseline = args.output / "near-baseline"
        if (baseline / "vanilla.nbt").read_bytes() != (baseline / "farlands.nbt").read_bytes():
            print("Near zero-frame NBT differs from the baseline", file=sys.stderr)
            results[0] = 1
    return max(results)


if __name__ == "__main__":
    sys.exit(main())
