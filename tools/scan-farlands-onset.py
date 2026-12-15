#!/usr/bin/env python3
"""Compare fresh FULL columns using the G1 26.2 epoch and 26.3 moving-frame testgen."""

import argparse
from concurrent.futures import ThreadPoolExecutor
import hashlib
import json
import math
import os
from pathlib import Path
import queue
import re
import runpy
import shutil
import struct
import subprocess
import threading
import time


K0 = 1808764368955220493860864
ULP = int(math.ulp(float(K0)))
SEED = 1729
REPO_TOOLS = Path(__file__).resolve().parent
UTIL = runpy.run_path(str(REPO_TOOLS / "test-official-farlands.py"))


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def profile_classpath(metadata, fork):
    game = metadata.resolve().parents[2]
    profile = json.loads(metadata.read_text(encoding="utf-8-sig"))
    libraries = []
    for library in profile["libraries"]:
        artifact = library.get("downloads", {}).get("artifact")
        if artifact:
            relative = artifact["path"]
        else:
            group, name, version = library["name"].split(":")
            relative = f"{group.replace('.', '/')}/{name}/{version}/{name}-{version}.jar"
        path = game / "libraries" / relative
        if path.is_file():
            libraries.append(path)
        elif not library.get("rules"):
            raise FileNotFoundError(path)
    return os.pathsep.join(str(path.resolve()) for path in [fork, *libraries])


def run_server(command, folder, ready_markers, hashes):
    args_file = folder / "server.args"
    args_file.write_text("".join(f'"{arg.replace(os.sep, "/")}"\n' for arg in command),
                         encoding="utf-8")
    log = folder / "console.log"
    events = queue.Queue()
    with log.open("wb") as stream, subprocess.Popen(
        [hashes["java"], f"@{args_file}"], cwd=folder, stdin=subprocess.PIPE,
        stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
    ) as process:
        stream.write((json.dumps(hashes) + "\n").encode())
        stream.flush()

        def collect():
            for line in process.stdout:
                stream.write(line)
                stream.flush()
                events.put(line.decode("utf-8", errors="replace"))
            events.put(None)

        def await_markers(markers, seconds):
            pending = set(markers)
            deadline = time.monotonic() + seconds
            while pending and (remaining := deadline - time.monotonic()) > 0:
                try:
                    line = events.get(timeout=remaining)
                except queue.Empty:
                    break
                if line is None:
                    break
                pending = {marker for marker in pending if marker not in line}
            if pending:
                raise RuntimeError(f"{log}: missing {sorted(pending)}")

        def send(line):
            process.stdin.write((line + "\n").encode("ascii"))
            process.stdin.flush()

        reader = threading.Thread(target=collect)
        reader.start()
        try:
            await_markers(ready_markers, 240)
            send("gamerule minecraft:random_tick_speed 0")
            send("save-all flush")
            await_markers(["Saved the game"], 90)
            send("stop")
            if process.wait(timeout=90):
                raise RuntimeError(f"{log}: server exit code {process.returncode}")
        finally:
            if process.poll() is None:
                try:
                    send("stop")
                    process.wait(timeout=10)
                except (OSError, subprocess.TimeoutExpired):
                    process.kill()
                    process.wait()
            reader.join()
            try:
                process.stdin.close()
            except OSError:
                pass


def measure(output, java, fork, mod, classpath, version, x, reference_epoch_shift):
    folder = output / version / str(x)
    (folder / "mods").mkdir(parents=True)
    shutil.copy2(mod, folder / "mods")
    (folder / "eula.txt").write_text("eula=true\n", encoding="ascii")
    (folder / "server.properties").write_text(
        f"level-seed={SEED}\nlevel-type=minecraft:normal\ngenerate-structures=false\n"
        "server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\n"
        "view-distance=4\nsimulation-distance=4\nmax-tick-time=-1\n"
        "region-file-compression=deflate\n", encoding="ascii",
    )
    chunk, column = divmod(x, 16)
    origin = chunk * 16
    flags = ["-XX:ActiveProcessorCount=4", "-Xmx2G", "-Dmax.bg.threads=1"]
    markers = [f"Loading Minecraft {version}", "Done ("]
    if version == "26.2":
        origin += 16 * reference_epoch_shift
        stored_x = -reference_epoch_shift
        (folder / "world").mkdir()
        (folder / "world/farlands.properties").write_text(
            f"epoch_x={origin}\nepoch_z=0\n", encoding="ascii",
        )
        flags += [f"-Dfarlands.testgen={stored_x},0,1", "-Dfarlands.testgen.stop=false"]
        markers += [f"[FarLands-Test] gen OK region ({stored_x},0)+1x1",
                    "[FarLands-G1] EPOCH set to real"]
    else:
        flags += [
            "-Dfarlands.mode=vanilla", "-Dfarlands.terrain.mode=vanilla",
            "-Dfarlands.terrain.cacheKeys=vanilla", "-Dfarlands.worldgen.parallel=false",
            "-Dfarlands.noise.fold=mc262", "-Dfarlands.noise.sampling=mc262",
            f"-Dfarlands.testgen={chunk},0", f"-Dfarlands.testgen.origin={chunk},0,0",
            "-Dfarlands.testgen.grid=1", "-Dfarlands.testgen.keep=true",
            "-Dfarlands.testgen.isolated=true", "-Dfarlands.gen.coordProbe=true",
        ]
        markers += ["testgen-grid-v4", "blended-noise-sampling-v1 mode=mc262",
                    f"absoluteMin=({origin},0)", "grid=1 n=1 "]
        stored_x = chunk
    hashes = {"java": str(java), "fork_sha256": digest(fork), "mod_sha256": digest(mod)}
    run_server([*flags, "-cp", classpath, "net.fabricmc.loader.impl.launch.knot.KnotServer", "nogui"],
               folder, markers, hashes)
    if version == "26.2":
        # The historical G1 epoch stores chunk positions in local coordinates.
        config = (folder / "world/farlands.properties").read_text(encoding="utf-8-sig")
        if f"epoch_x={origin}\n" not in config or "epoch_z=0\n" not in config:
            raise RuntimeError(f"{folder}: unexpected saved epoch")
        runtime = (folder / "console.log").read_text(encoding="utf-8", errors="replace")
        epoch = re.search(r"EPOCH set to real \(([^,]+),([^)]*)\) from farlands.properties", runtime)
        if not epoch or tuple(map(float, epoch.groups())) != (float(origin), 0.0):
            raise RuntimeError(f"{folder}: unexpected runtime epoch")
    raw, nbt = UTIL["read_saved"](folder, stored_x, 0)
    if nbt["Status"] != "minecraft:full":
        raise RuntimeError(f"{folder}: target did not reach FULL")
    settings = UTIL["nbtlib"].load(folder / "world/data/minecraft/world_gen_settings.dat")["data"]
    if int(settings["seed"]) != SEED or settings["generate_structures"]:
        raise RuntimeError(f"{folder}: unexpected saved world settings")
    states = UTIL["READER"]["decode_chunk"](nbt, -64, 320)
    tops = UTIL["surface"](states)["non_air"]
    line = [row[0] for row in tops["grid_x_then_z"]]
    result = {
        "x": x, "z": 0, "x_double_bits": struct.pack(">d", float(x)).hex(), "origin": origin,
        "version": version, "data_version": int(nbt["DataVersion"]),
        "top_y": line[column], "z0_line": line,
        "line_min": min(line), "line_max": max(line),
        "chunk_min": tops["min"], "chunk_max": tops["max"],
        "nbt_sha256": hashlib.sha256(raw).hexdigest(), **hashes,
    }
    (folder / "sample.json").write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")
    print(version, x, result["top_y"], flush=True)
    return result


def probe_bits(output, java, classpath, source, extra_jars, flags):
    work = output / source
    classes = work / "classes"
    classes.mkdir(parents=True)
    manifest = work / "agent.mf"
    manifest.write_text(f"Premain-Class: {source}\n", encoding="ascii")
    agent = work / "agent.jar"
    cp = os.pathsep.join([classpath, *map(str, extra_jars)])
    subprocess.run([java.with_name("javac.exe"), "-proc:none", "-cp", cp,
                    "-d", classes, REPO_TOOLS / f"{source}.java"], check=True)
    subprocess.run([java.with_name("jar.exe"), "cfm", agent, manifest, "-C", classes, "."], check=True)
    log = work / "probe.log"
    with log.open("wb") as stream:
        subprocess.run([java, f"-javaagent:{agent}", *flags, "-cp",
                        str(agent) + os.pathsep + cp, source],
                       cwd=work, stdout=stream, stderr=subprocess.STDOUT, timeout=120, check=True)
    fields = ("x", "z", "foldX", "foldZ", "noise", "blended")
    result = []
    for line in log.read_text(encoding="utf-8", errors="replace").splitlines():
        if line.startswith("seed="):
            row = dict(field.split("=", 1) for field in line.split())
            row.update({f"{field}_bits": "0x" + struct.pack(">d", float.fromhex(row[field])).hex()
                        for field in fields})
            result.append(row)
    if len(result) != 15:
        raise RuntimeError(f"{log}: expected 15 numerical probe rows")
    return result


def sample_numerics(args, output):
    java = args.java.resolve(strict=True)
    asm = args.numeric_asm.resolve(strict=True)
    vanilla = args.numeric_reference.resolve(strict=True)
    mod = args.candidate_mod.resolve(strict=True)
    fork = args.candidate_fork.resolve(strict=True)
    reference = probe_bits(output, java, profile_classpath(args.reference_profile, vanilla),
                           "Reference262", [asm], [])
    candidate = probe_bits(output, java, profile_classpath(args.candidate_profile, fork),
                           "Candidate263", [asm, mod],
                           ["-Dfarlands.noise.sampling=mc262", "-Dfarlands.noise.fold=mc262"])
    result = {
        "reference_jar_sha256": digest(vanilla), "candidate_fork_sha256": digest(fork),
        "candidate_mod_sha256": digest(mod), "reference": reference, "candidate": candidate,
        "matches_before_narrowing": sum(old == new for old, new in zip(reference, candidate, strict=True)),
    }
    (output / "bits.json").write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")


def summarize(rows):
    summary = {}
    for version in sorted({row["version"] for row in rows}):
        samples = sorted((row for row in rows if row["version"] == version), key=lambda row: row["x"])
        first = next((i for i, row in enumerate(samples) if row["top_y"] > 200), None)
        bracket = None
        if first is not None and first > 0:
            low, high = samples[first - 1:first + 1]
            bracket = {
                "low_x": low["x"], "high_x": high["x"],
                "low_top_y": low["top_y"], "high_top_y": high["top_y"],
                "delta_y": high["top_y"] - low["top_y"],
                "double_steps": int(high["x_double_bits"], 16) - int(low["x_double_bits"], 16),
            }
        summary[version] = {
            "first_sample_above_200": samples[first]["x"] if first is not None else None,
            "bracket": bracket,
            "sample_steps_over_200_y": [
                [low["x"], high["x"], high["top_y"] - low["top_y"]]
                for low, high in zip(samples, samples[1:]) if high["top_y"] - low["top_y"] > 200
            ],
            "samples": samples,
        }
    return summary


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--java", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True, help="new evidence directory")
    for prefix in ("reference", "candidate"):
        parser.add_argument(f"--{prefix}-profile", type=Path, required=True)
        parser.add_argument(f"--{prefix}-fork", type=Path, required=True)
        parser.add_argument(f"--{prefix}-mod", type=Path, required=True)
    parser.add_argument("--x", type=int, nargs="+",
                        default=[0, *(10**n for n in range(18, 25)), 13 * 10**23, 15 * 10**23,
                                 17 * 10**23, 1805 * 10**21, K0 - 2 * ULP, K0 - ULP,
                                 K0, K0 + ULP, 2**81])
    parser.add_argument("--workers", type=int, default=2)
    parser.add_argument("--reference-epoch-shift", type=int, default=0,
                        help="shift the reference epoch by this many chunks without moving the target")
    parser.add_argument("--numeric-reference", type=Path,
                        help="run the numerical probe only, using this unpatched 26.2 jar")
    parser.add_argument("--numeric-asm", type=Path,
                        help="ASM and ASM Tree jar, such as the built patcher-cli fat jar")
    args = parser.parse_args()
    if bool(args.numeric_reference) != bool(args.numeric_asm):
        parser.error("--numeric-reference and --numeric-asm must be used together")
    output = args.output.resolve()
    output.mkdir(parents=True)
    if args.numeric_reference:
        sample_numerics(args, output)
        return
    trials = []
    for prefix, version in (("reference", "26.2"), ("candidate", "26.3")):
        fork = getattr(args, f"{prefix}_fork").resolve(strict=True)
        mod = getattr(args, f"{prefix}_mod").resolve(strict=True)
        classpath = profile_classpath(getattr(args, f"{prefix}_profile"), fork)
        trials.extend((output, args.java.resolve(strict=True), fork, mod, classpath, version, x,
                       args.reference_epoch_shift)
                      for x in sorted(set(args.x)))
    with ThreadPoolExecutor(max_workers=args.workers) as executor:
        rows = list(executor.map(lambda trial: measure(*trial), sorted(trials, key=lambda t: t[-2])))
    (output / "curve.json").write_text(json.dumps(summarize(rows), indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
