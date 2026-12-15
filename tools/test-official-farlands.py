#!/usr/bin/env python3
"""Run fresh 26.3 Far Lands trials and inspect flushed Overworld FULL chunks."""

import argparse
from collections import Counter
from itertools import combinations
import gzip
import hashlib
from io import BytesIO
import json
import os
from pathlib import Path
import queue
import runpy
import shutil
import socket
import statistics
import subprocess
import threading
import time
from zipfile import ZipFile

import nbtlib


OFFICIAL_SHA1 = "33680f5f2ac32864d6d7cf5e56a705fdb3e05f4c"
TARGETS = {
    "near": (3, -2),
    "legal-edge": (1874980, 0),
    "int-edge": (134217727, 0),
    "int-inset": (134217711, 0),
    "extreme": (1800000000000000000000000 // 16, 0),
    "k0": (1808764368955220493860864 // 16, 0),
}
DIMENSION = Path("world/dimensions/minecraft/overworld")
MIN_Y, MAX_Y = -64, 320
AIR = {"minecraft:air", "minecraft:cave_air", "minecraft:void_air"}
LIQUIDS = {"minecraft:water", "minecraft:lava"}
READER = runpy.run_path(str(Path(__file__).with_name("compare-chunk-blockstates.py")))


def sha(data):
    return hashlib.sha256(data).hexdigest()


def flag_args(flags):
    if flags == "off":
        return []
    prefix = "MC_" if flags == "official" else ""
    return [f"-D{prefix}DEBUG_ENABLED=true", f"-D{prefix}DEBUG_ENABLE_FARLANDS=true"]


def relax_chunk_limit(official, output):
    with ZipFile(official) as bundle:
        inner = bundle.read("META-INF/versions/26.3/server-26.3.jar")
    with ZipFile(BytesIO(inner)) as server:
        original = server.read("net/minecraft/world/level/ChunkPos.class")
    # isValid(int,int): replace getstatic MAX_CHUNK_COORDINATE_VALUE with
    # dup/nop/nop so the existing comparison sees the same absMax on both sides.
    old = bytes.fromhex("1a 1b b8 00 28 b2 00 2e a3 00 07")
    new = bytes.fromhex("1a 1b b8 00 28 59 00 00 a3 00 07")
    if original.count(old) != 1:
        raise ValueError("Unexpected official 26.3 ChunkPos.isValid bytecode")
    output.write_bytes(original.replace(old, new))
    return output


def trial(args):
    folder = args.output.resolve()
    folder.mkdir(parents=True)
    x, z = TARGETS[args.target]
    flags = ["-XX:ActiveProcessorCount=4", "-Xmx2G", "-Dmax.bg.threads=1", *flag_args(args.flags)]
    if args.disable_fluid_generation:
        flags.append("-DMC_DEBUG_DISABLE_FLUID_GENERATION=true")
    diagnostic = args.probe
    if diagnostic:
        with socket.socket() as listener:
            listener.bind(("127.0.0.1", 0))
            port = listener.getsockname()[1]
        flags.append(f"-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=127.0.0.1:{port}")
    if args.edition == "clean":
        official = args.server.resolve(strict=True)
        assert hashlib.sha1(official.read_bytes()).hexdigest() == OFFICIAL_SHA1
        command = ["-jar", official.as_posix(), "nogui"]
        artifacts = [official]
        patch = relax_chunk_limit(official, folder / "ChunkPos.class") if diagnostic == "relaxed" else None
        if patch:
            artifacts.append(patch)
    else:
        classpath = args.classpath
        fork = Path(classpath.split(os.pathsep)[0])
        mods = folder / "mods"
        mods.mkdir()
        mod = Path(shutil.copy2(args.mod, mods))
        origin = 0 if args.target == "near" else x
        flags.extend([
            "-Dfarlands.worldgen.parallel=false", "-Dfarlands.terrain.mode=vanilla",
            f"-Dfarlands.testgen={x},{z}", "-Dfarlands.testgen.grid=1",
            f"-Dfarlands.testgen.origin={origin},0,0",
            "-Dfarlands.testgen.isolated=true",
        ])
        if args.mode != "default":
            flags.append(f"-Dfarlands.mode={args.mode}")
        if args.target != "near":
            flags.append("-Dfarlands.testgen.keep=true")
        command = ["-cp", classpath.replace("\\", "/"), "net.fabricmc.loader.impl.launch.knot.KnotServer", "nogui"]
        artifacts = [fork, mod]
    (folder / "eula.txt").write_text("eula=true\n", encoding="ascii")
    (folder / "server.properties").write_text(
        "level-name=world\nlevel-seed=1729\nlevel-type=minecraft:normal\n"
        "generate-structures=false\nserver-ip=127.0.0.1\nserver-port=0\nonline-mode=false\n"
        "view-distance=4\nsimulation-distance=4\nmax-tick-time=-1\nregion-file-compression=deflate\n",
        encoding="ascii",
    )
    (folder / "java.args").write_text("\n".join(f'"{arg}"' for arg in [*flags, *command]), encoding="utf-8")
    log_path = folder / "console.log"
    events = queue.Queue()
    with log_path.open("wb") as log, subprocess.Popen(
        [args.java, "@java.args"], cwd=folder, stdin=subprocess.PIPE,
        stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
    ) as server:
        for artifact in artifacts:
            log.write(f"{artifact.name} SHA-256={sha(artifact.read_bytes())}\n".encode("utf-8"))
        log.flush()

        def collect():
            for line in server.stdout:
                log.write(line)
                log.flush()
                events.put(line.decode("utf-8", errors="replace"))
            events.put(None)

        def send(line):
            server.stdin.write((line + "\n").encode("ascii"))
            server.stdin.flush()

        def wait_for(markers, seconds=120):
            deadline = time.monotonic() + seconds
            while time.monotonic() < deadline:
                try:
                    line = events.get(timeout=deadline - time.monotonic())
                except queue.Empty:
                    break
                if line is None:
                    break
                if any(marker in line for marker in markers):
                    return line.strip()
            raise RuntimeError(f"Missing {markers} in {log_path}")

        reader = threading.Thread(target=collect)
        reader.start()
        try:
            diagnostic_timeout = False
            if args.edition == "clean":
                wait_for(("Done (",))
                if diagnostic:
                    with (folder / "full.log").open("wb") as probe_log:
                        try:
                            result = subprocess.run(
                                [args.java, "--add-modules", "jdk.jdi",
                                 Path(__file__).with_name("OfficialFarlandsFullProbe.java").resolve(),
                                 str(port), str(x), str(z), str(patch) if patch else "-"],
                                cwd=folder, stdout=probe_log, stderr=subprocess.STDOUT,
                                timeout=args.probe_timeout,
                            )
                            marker = f"FULL request exit={result.returncode}"
                        except subprocess.TimeoutExpired:
                            diagnostic_timeout = True
                            marker = f"FULL request exceeded {args.probe_timeout}s"
                else:
                    send(f"forceload add {x * 16} {z * 16}")
                    marker = wait_for(("out of this world", "outside of the world",
                                       "Invalid integer", "Expected integer", "Marked chunk"))
                if not diagnostic_timeout:
                    send("save-all flush")
                    wait_for(("Saved the game",))
                send("stop")
            else:
                marker = wait_for(("[Bench] grid=1 n=1", "POLICY VIOLATION"), 150)
                if "POLICY VIOLATION" not in marker and args.target != "near":
                    send("save-all flush")
                    wait_for(("Saved the game",))
                    send("stop")
            if diagnostic_timeout:
                try:
                    server.wait(timeout=10)
                except subprocess.TimeoutExpired:
                    server.kill()
            code = server.wait(timeout=60)
            (folder / "outcome.json").write_text(json.dumps({
                "target": [x, z], "edition": args.edition, "flags": args.flags,
                "mode": args.mode, "marker": marker, "exit": code, "diagnostic": diagnostic,
                "disable_fluid_generation": args.disable_fluid_generation,
            }, indent=2) + "\n", encoding="utf-8")
            if code and "POLICY VIOLATION" not in marker and not diagnostic_timeout:
                raise RuntimeError(f"Server exited with {code}: {log_path}")
            print(folder, marker, flush=True)
        finally:
            if server.poll() is None:
                try:
                    send("stop")
                    server.wait(timeout=10)
                except (OSError, subprocess.TimeoutExpired):
                    server.kill()
                    server.wait()
            reader.join()


def read_saved(folder, x, z):
    dimension = folder / DIMENSION
    custom = dimension / "farlands_sections" / f"{sha(f'{x}:{z}'.encode())}.g2c"
    if not custom.exists():
        return READER["read_chunk"](dimension / "region", x, z)
    with gzip.open(custom, "rb") as stream:
        if stream.read(4) != b"G2C1":
            raise ValueError(f"Invalid header in {custom}")
        address = []
        for _ in range(2):
            length = int.from_bytes(stream.read(4), "big")
            address.append(int.from_bytes(stream.read(length), "big", signed=True))
        raw = stream.read()
    chunk = nbtlib.File.parse(BytesIO(raw))
    if address != [x, z] or chunk["Status"] != "minecraft:full":
        raise ValueError(f"Wrong address or status in {custom}")
    return raw, chunk


def surface(states):
    height = MAX_Y - MIN_Y
    columns = [
        states[x * height * 16 + z:(x + 1) * height * 16:16]
        for x in range(16) for z in range(16)
    ]
    result = {"distinct_vertical_profiles": len(set(map(tuple, columns)))}
    for name, ignored in (("non_air", AIR), ("non_air_non_fluid", AIR | LIQUIDS)):
        tops = [
            next((y for y in range(MAX_Y - 1, MIN_Y - 1, -1)
                  if column[y - MIN_Y].split("[", 1)[0] not in ignored), MIN_Y - 1)
            for column in columns
        ]
        result[name] = {
            "min": min(tops), "max": max(tops), "stddev": statistics.pstdev(tops),
            "at_ceiling": tops.count(MAX_Y - 1),
            "within_four_of_ceiling": sum(y >= MAX_Y - 4 for y in tops),
            "heights": dict(sorted(Counter(tops).items())),
            "x_neighbor_changes": sum(tops[i] != tops[i + 16] for i in range(240)),
            "z_neighbor_changes": sum(tops[i] != tops[i + 1] for i in range(255) if i % 16 != 15),
            "grid_x_then_z": [tops[i:i + 16] for i in range(0, 256, 16)],
        }
    result["ceiling_materials"] = dict(Counter(column[-1] for column in columns))
    return result


def summarize(args):
    x, z = TARGETS[args.target]
    report = {"chunk": [x, z], "trials": {}, "comparisons": {}}
    snapshots = {}
    for directory in args.trials:
        meta = json.loads((directory / "outcome.json").read_text(encoding="utf-8"))
        if meta["target"] != [x, z]:
            raise ValueError(f"Wrong trial address in {directory}")
        report["trials"][directory.name] = meta
        try:
            raw, chunk = read_saved(directory, x, z)
        except (OSError, ValueError) as error:
            meta["saved_full"] = False
            meta["read_error"] = str(error)
            continue
        settings = nbtlib.load(directory / "world/data/minecraft/world_gen_settings.dat")["data"]
        if int(settings["seed"]) != 1729 or settings["generate_structures"]:
            raise ValueError(f"Unexpected generator settings in {directory}")
        if int(chunk["DataVersion"]) != 5023 or int(chunk["yPos"]) * 16 != MIN_Y:
            raise ValueError(f"Unexpected version or Y range in {directory}")
        states = READER["decode_chunk"](chunk, MIN_Y, MAX_Y)
        height = MAX_Y - MIN_Y
        digest = hashlib.sha256()
        for index, state in enumerate(states):
            dx, yz = divmod(index, height * 16)
            y, dz = divmod(yz, 16)
            digest.update(f"{x * 16 + dx}\t{y + MIN_Y}\t{z * 16 + dz}\t{state}\n".encode("utf-8"))
        (directory / "chunk.nbt").write_bytes(raw)
        meta.update(saved_full=True, nbt_bytes=len(raw), nbt_sha256=sha(raw),
                    block_sha256=digest.hexdigest(), **surface(states))
        if args.baseline_nbt:
            meta["raw_equals_baseline"] = raw == args.baseline_nbt.read_bytes()
        snapshots[directory.name] = (raw, states)
    for (left, (raw, states)), (right, (other_raw, other_states)) in combinations(snapshots.items(), 2):
        differences = READER["differences"](states, other_states, x, z, MIN_Y, MAX_Y)
        report["comparisons"][f"{left} / {right}"] = {"raw_equal": raw == other_raw, **differences}
    args.output.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="command", required=True)
    run = commands.add_parser("run")
    run.add_argument("edition", choices=("clean", "mod"))
    run.add_argument("target", choices=TARGETS)
    run.add_argument("output", type=Path)
    run.add_argument("--java", type=Path, required=True)
    run.add_argument("--flags", choices=("off", "requested", "official"), default="off")
    run.add_argument("--mode", choices=("default", "vanilla", "native"), default="default")
    run.add_argument("--server", type=Path)
    run.add_argument("--mod", type=Path)
    run.add_argument("--classpath")
    run.add_argument("--probe", choices=("direct", "relaxed"),
                     help="Request ordered FULL via loopback JDI, optionally relaxing ChunkPos.isValid")
    run.add_argument("--probe-timeout", type=int, default=180)
    run.add_argument("--disable-fluid-generation", action="store_true",
                     help="Add only the official fluid-generation flag to the official-flag control")
    summary = commands.add_parser("summary")
    summary.add_argument("target", choices=TARGETS)
    summary.add_argument("output", type=Path)
    summary.add_argument("trials", nargs="+", type=Path)
    summary.add_argument("--baseline-nbt", type=Path)
    args = parser.parse_args()
    if args.command == "summary":
        summarize(args)
    else:
        if args.edition == "clean" and not args.server:
            run.error("clean trials require --server")
        if args.edition == "mod" and (not args.classpath or not args.mod or args.probe):
            run.error("mod trials require --classpath and --mod")
        if args.disable_fluid_generation and (args.edition != "clean" or args.flags != "official"):
            run.error("--disable-fluid-generation requires a clean trial with --flags official")
        args.java = args.java.resolve(strict=True)
        trial(args)


if __name__ == "__main__":
    main()
