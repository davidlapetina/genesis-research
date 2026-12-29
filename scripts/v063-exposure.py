#!/usr/bin/env python3
"""Rebuild a target-only sensitivity registry from the sealed v0.6.2 and v0.5.5 artifacts."""

import argparse
from hashlib import sha256
import json
from pathlib import Path


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("v062", type=Path)
    parser.add_argument("v055_seal", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    targets = set()
    sources = {}

    def read(path):
        contents = path.read_bytes()
        sources[str(path)] = sha256(contents).hexdigest()
        return json.loads(contents)

    for path in sorted((args.v062 / "probes").glob("*/evidence/results.json")):
        for frontier in read(path)["frontiers"]:
            targets.update(row["offer"]["target"] for row in frontier["rows"])
    for path in sorted((args.v062 / "sealed").glob("*/seal.json")):
        seal = read(path)
        if seal["outcomesOpened"]:
            raise ValueError("Unexpected opened reserved target set")
        targets.update(row["fingerprint"] for row in seal["targets"])
    targets.update(read(args.v062 / "historical-exposure.json")["targets"])
    risks = {row["targetDigest"] for rows in read(args.v055_seal)["roles"].values() for row in rows}
    with args.output.open("x", encoding="utf-8") as destination:
        json.dump({"version": 1, "historical": sorted(targets), "curriculumRisks": sorted(risks), "sources": sources},
                  destination, indent=2, sort_keys=True)
        destination.write("\n")


if __name__ == "__main__":
    main()
