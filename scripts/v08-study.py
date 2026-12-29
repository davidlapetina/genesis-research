#!/usr/bin/env python3
"""Execute the registered factorial theory-development study using isolated JVM branches."""
from concurrent.futures import ThreadPoolExecutor
from itertools import product
from pathlib import Path
import subprocess
import sys

root = Path(sys.argv[1])
output = root / "trajectories"
output.mkdir()

def run(job):
    seed, arm, mode = job
    label = f"{seed}-{arm}-{mode}"
    with (output / (label + ".log")).open("x") as log:
        subprocess.run(["java", "-Xmx384m", "-cp", str(root / "genesis.jar"), "genesis.Theory08",
                        "run", str(output / label), str(root / "prepared"), str(seed), arm, mode],
                       stdout=log, stderr=subprocess.STDOUT, check=True, timeout=360)

with ThreadPoolExecutor(max_workers=4) as pool:
    list(pool.map(run, product((80811, 80827, 80847), "ABCD", ("fixed", "autonomous"))))
