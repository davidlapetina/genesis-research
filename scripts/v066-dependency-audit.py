#!/usr/bin/env python3
"""Inventory locally resolved dependencies and original package notice files for owner review."""
import hashlib
import json
from pathlib import Path
import re
import sys
import zipfile

root = Path(sys.argv[1])
maven = Path(sys.argv[2]).expanduser()
out = root / "dependency-audit"

artifacts = {
    "jackson-databind": ("com/fasterxml/jackson/core", "2.21.8"),
    "jackson-core": ("com/fasterxml/jackson/core", "2.21.8"),
    "jackson-annotations": ("com/fasterxml/jackson/core", "2.21"),
    "api": ("ai/djl", "0.34.0"),
    "pytorch-engine": ("ai/djl/pytorch", "0.34.0"),
    "pytorch-jni": ("ai/djl/pytorch", "2.7.1-0.34.0"),
    "pytorch-native-cpu": ("ai/djl/pytorch", "2.7.1"),
    "bcprov-jdk18on": ("org/bouncycastle", "1.82"),
    "jna": ("net/java/dev/jna", "5.17.0"),
    "gson": ("com/google/code/gson", "2.13.1"),
    "error_prone_annotations": ("com/google/errorprone", "2.38.0"),
    "commons-codec": ("commons-codec", "1.17.1"),
    "commons-compress": ("org/apache/commons", "1.27.1"),
    "commons-io": ("commons-io", "2.16.1"),
    "slf4j-api": ("org/slf4j", "2.0.17"),
    "junit-jupiter": ("org/junit/jupiter", "5.13.4"),
}


def digest(path):
    chunk = hashlib.sha256()
    with path.open("rb") as f:
        for block in iter(lambda: f.read(1024 * 1024), b""):
            chunk.update(block)
    return chunk.hexdigest()


def inspect(path):
    if not path.is_file():
        return {"artifact": path.name, "missing": True}
    with zipfile.ZipFile(path) as jar:
        notices = [n for n in jar.namelist() if not n.endswith(("/", ".class"))
                   and re.search(r"licen[cs]e|copying|notice", n, re.I)]
        nested = [n for n in jar.namelist() if n.endswith((".dll", ".so", ".dylib", ".jar"))]
        for n in notices:
            data = jar.read(n)
            target = out / "notices" / path.stem / (hashlib.sha256(n.encode()).hexdigest()[:10] + "-" + Path(n).name)
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_bytes(data)
        return {"artifact": path.name, "sha256": digest(path), "noticePaths": notices, "nativeOrNestedPaths": nested}


details = []
for artifact, (group, version) in artifacts.items():
    folder = maven / group / artifact / version
    filename = f"{artifact}-{version}"
    path = folder / (filename + ("-osx-aarch64.jar" if artifact == "pytorch-native-cpu" else ".jar"))
    row = inspect(path)
    row["cachedPOM"] = f"{group}/{artifact}/{version}/{filename}.pom"
    pom = folder / (filename + ".pom")
    if pom.is_file():
        row["pomSHA256"] = digest(pom)
    details.append(row)
bundles = [inspect(root / "final" / name) for name in ("genesis.jar", "learner.jar")]
lean = Path(".lean/elan/toolchains/leanprover--lean4---v4.19.0")
lean_notices = [lean / "LICENSE", *sorted((lean / "LICENSES").glob("*"))]
lean_inventory = {str(p.relative_to(lean)): digest(p) for p in lean_notices if p.is_file()}
for p in lean_notices:
    if p.is_file():
        output = out / "lean" / p.relative_to(lean)
        output.parent.mkdir(parents=True, exist_ok=True)
        output.write_bytes(p.read_bytes())
with (out / "inventory.json").open("x") as f:
    json.dump({"artifacts": details, "shadedResearchBundles": bundles, "leanNotices": lean_inventory,
               "binaryNoticeReview": "pending", "redistributionApproved": False}, f, indent=2, sort_keys=True)
