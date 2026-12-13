"""Compile and run the three read-only reference adapters with local jars and libraries."""

import argparse
import csv
import hashlib
import json
import os
from pathlib import Path
import subprocess
import zipfile


HERE = Path(__file__).resolve().parent
REFERENCES = {
    "b1.7.3": ("Beta173Reference", "43db9b498cb67058d2e12d394e6507722e71bb45"),
    "1.12.2": ("Release112Reference", "0f275bc1547d01fa5f56ba34bdc87d981ee12daf"),
    "1.16.5": ("Release116Reference", "37fd3c903861eeff3bc24b71eed48f828b5269c8"),
}


def run_reference(version, jar, libraries, metadata, output, seed, points):
    adapter, expected_sha = REFERENCES[version]
    actual_sha = hashlib.sha1(jar.read_bytes()).hexdigest()
    if actual_sha != expected_sha:
        raise ValueError(f"{jar}: expected SHA-1 {expected_sha}, got {actual_sha}")
    paths = [jar]
    if version != "b1.7.3":
        # Obfuscated game classes and these two adapters share the unnamed package.
        # Remove only signing entries from a verified working copy so they can coexist.
        unsigned = output / f"{version}-unsigned.jar"
        with zipfile.ZipFile(jar) as original, zipfile.ZipFile(unsigned, "w") as copy:
            for info in original.infolist():
                name = info.filename.upper()
                if name.startswith("META-INF/") and name.endswith((".SF", ".RSA", ".DSA", ".EC")):
                    continue
                copy.writestr(info, original.read(info))
        paths[0] = unsigned
        profile = json.loads((metadata / f"{version}.json").read_text(encoding="utf-8"))
        if profile["id"] != version or profile["downloads"]["client"]["sha1"] != expected_sha:
            raise ValueError(f"Expected Mojang version metadata for {version}")
        for entry in profile["libraries"]:
            if entry["name"].startswith(("org.lwjgl", "ca.weblite:java-objc-bridge:")):
                continue  # The density adapters do not initialize the client or native libraries.
            artifact = entry.get("downloads", {}).get("artifact")
            if artifact:
                path = libraries / artifact["path"]
                if not path.is_file():
                    raise FileNotFoundError(path)
                if path not in paths:
                    paths.append(path)
    classes = output / version
    classes.mkdir()
    if version == "b1.7.3":
        # Its noise class has the same short name as an unrelated later class.
        source = [HERE.parent / "Pre118Spike.java"]
    else:
        source = []
    classpath = os.pathsep.join(map(str, paths))
    subprocess.run(["javac", "-proc:none", "-cp", classpath, "-d", str(classes), *map(str, source),
                    str(HERE / f"{adapter}.java")], check=True, cwd=output)
    result = subprocess.run(["java", "-cp", str(classes) + os.pathsep + classpath,
                             adapter, str(seed)], input=points, check=True, text=True,
                            stdout=subprocess.PIPE, cwd=output)
    (output / f"{version}.log").write_text(result.stdout, encoding="utf-8")
    return result.stdout.splitlines()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("beta", "release112", "release116", "libraries", "metadata", "scan", "output"):
        parser.add_argument(f"--{name}", type=lambda value: Path(value).resolve(), required=True)
    parser.add_argument("--seed", type=int, default=1729)
    args = parser.parse_args()
    with args.scan.open(newline="", encoding="utf-8-sig") as scan:
        expected_marker = f"pre118-spike-v1 mode=classic seed={args.seed} climate=0.8,0.4"
        if scan.readline().strip() != expected_marker:
            raise ValueError(f"Expected {expected_marker} in the scan")
        rows = list(csv.DictReader(scan))
    columns = {(int(row["x"]), int(row["z"])): int(row["solid_y"]) for row in rows}
    points = "".join(f"{x} {z}\n" for x, z in columns)
    args.output.mkdir(parents=True)
    beta_log = run_reference("b1.7.3", args.beta, args.libraries, args.metadata,
                             args.output, args.seed, points)
    print(*beta_log, sep="\n")
    heights = []
    for version, jar in (("1.12.2", args.release112), ("1.16.5", args.release116)):
        lines = run_reference(version, jar, args.libraries, args.metadata,
                              args.output, args.seed, points)
        marker = f"{version}-reference-v1 seed={args.seed}"
        if marker not in lines:
            raise ValueError(f"Missing reference marker: {marker}")
        data = [tuple(map(int, line.split(","))) for line in lines[lines.index(marker) + 1:]]
        reference = {(x, z): y for x, z, y in data}
        if len(data) != len(columns) or reference.keys() != columns.keys():
            raise ValueError(f"{version}: reference coordinates differ from scan")
        heights.append(reference)
        print(f"{marker} columns={len(reference)}")
    with (args.output / "comparison.csv").open("w", newline="", encoding="utf-8") as report:
        writer = csv.writer(report)
        writer.writerow(("x", "z", "classic_y", "1.12.2_y", "1.16.5_y",
                         "classic_minus_1.12.2", "classic_minus_1.16.5"))
        for (x, z), classic in columns.items():
            y112, y116 = (reference[x, z] for reference in heights)
            writer.writerow((x, z, classic, y112, y116, classic - y112, classic - y116))


if __name__ == "__main__":
    main()
