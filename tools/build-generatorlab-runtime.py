"""Build the generic GeneratorLab vanilla runtime jar.

The Fabric Loom dev rig does not load the API/core jars nested in
generatorlab-standalone as jar-in-jar, so this flattens their classes into the
runtime jar (skipping duplicate mod metadata/manifests). The result is the
generic runtime mod that loads a neutral generator package from
<versionDir>/generatorlab/packages (or -Dfarlands.generatorlab.home).
"""

import io
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "generatorlab-standalone/build/libs/generatorlab-standalone-1.1.0.jar"
OUT = ROOT / "build/generatorlab/v2/runtime/generatorlab-runtime-flat.jar"


def main() -> int:
    src = Path(sys.argv[1]) if len(sys.argv) > 1 else SRC
    out = Path(sys.argv[2]) if len(sys.argv) > 2 else OUT
    out.parent.mkdir(parents=True, exist_ok=True)
    written = set()
    with zipfile.ZipFile(src) as outer, zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as target:
        for info in outer.infolist():
            name = info.filename
            if name.startswith("META-INF/jars/") and name.endswith(".jar"):
                nested = zipfile.ZipFile(io.BytesIO(outer.read(name)))
                for inner in nested.infolist():
                    nested_name = inner.filename
                    if inner.is_dir() or nested_name in (
                        "META-INF/MANIFEST.MF", "module-info.class", "fabric.mod.json"
                    ):
                        continue
                    if nested_name in written:
                        continue
                    target.writestr(nested_name, nested.read(nested_name))
                    written.add(nested_name)
                continue
            if name in written:
                continue
            target.writestr(info, outer.read(name))
            written.add(name)
    print(f"wrote {out} ({out.stat().st_size} bytes)")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
