#!/usr/bin/env python3
"""Run the registered local symbolic comparison. Output directories are write-once."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import resource
import signal
import subprocess
import time

ROOT = Path(__file__).resolve().parents[1]
PLAN = ROOT / "profiles/v052-experiment.json"
LEAN = ROOT / ".lean/elan/toolchains/leanprover--lean4---v4.19.0/bin/lean"
BASELINE = ROOT / "runs/v052-reference/genesis-051.jar"
MIB = 1024 * 1024
GENERATED = re.compile(r"^(Genesis\.[fct][0-9]+)(?:\.|$)")


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def write(path, value):
    with path.open("x") as output:
        json.dump(value, output, indent=2, sort_keys=True)
        output.write("\n")


def size(path):
    return sum(file.stat().st_size for file in path.rglob("*") if file.is_file())


def processes(root):
    listing = subprocess.check_output(["ps", "-ax", "-o", "pid=,ppid=,rss=,comm="], text=True)
    parsed = [line.strip().split(maxsplit=3) for line in listing.splitlines() if line.strip()]
    descendants = {root}
    rows = []
    for row in parsed:
        if len(row) == 4:
            pid, parent, rss = map(int, row[:3])
            rows.append((pid, parent, rss * 1024, Path(row[3]).name))
    while True:
        latest = descendants | {pid for pid, parent, _, _ in rows if parent in descendants}
        if latest == descendants:
            break
        descendants = latest
    return [row for row in rows if row[0] in descendants]


def command(run, name, arguments, plan):
    start = time.monotonic()
    cap = plan["storageMiBPerRun"] * MIB
    peak = 0
    peak_lean = 0
    reason = None

    def limit_file():
        resource.setrlimit(resource.RLIMIT_FSIZE, (cap, cap))

    with (run / (name + ".json")).open("x") as out, (run / (name + ".stderr")).open("x") as err:
        with subprocess.Popen(arguments, cwd=ROOT, stdout=out, stderr=err, start_new_session=True,
                              preexec_fn=limit_file) as child:
            try:
                while child.poll() is None:
                    elapsed = time.monotonic() - start
                    rows = processes(child.pid)
                    lean = max((rss for _, _, rss, name in rows if name == "lean"), default=0)
                    peak = max(peak, sum(row[2] for row in rows))
                    peak_lean = max(peak_lean, lean)
                    if elapsed >= plan["processSeconds"]:
                        reason = "wall limit"
                    elif lean > plan["leanMiB"] * MIB:
                        reason = "Lean resident memory limit"
                    elif size(run) > cap:
                        reason = "storage limit"
                    if reason is not None:
                        os.killpg(child.pid, signal.SIGKILL)
                        break
                    time.sleep(0.20)
            finally:
                if child.poll() is None:
                    if reason is None:
                        os.killpg(child.pid, signal.SIGKILL)
                    child.wait()
    return {"command": [str(arg) for arg in arguments], "exit": child.returncode,
            "seconds": time.monotonic() - start, "peakSampledProcessTreeBytes": peak,
            "peakSampledLeanRssBytes": peak_lean, "storageBytes": size(run), "limit": reason}


def load_events(export):
    with (export / "experience.jsonl").open() as rows:
        return [r for line in rows if (r := json.loads(line))["decision"] is not None]


def inspect_source(run, rows):
    corpus = (run / "export/Corpus.lean").read_text()
    source = run / "Inspection.lean"
    source.write_text("import Lean\n" + corpus.split("\n", 1)[1] + "\n"
                      + (ROOT / "docs/audit-evidence/Inspect.lean").read_text() + "\n"
                      + "\n".join("#inspect_genesis Genesis." + row["decision"]["action"]["id"]
                                  for row in rows if row["decision"]["outcomes"]["verified"]) + "\n")
    return source


def extract_inspection(path):
    if not path.exists():
        return {}
    inspection = {}
    for line in path.read_text().splitlines():
        try:
            diagnostic = json.loads(line)
        except ValueError:
            continue
        data = diagnostic.get("data", "")
        if data.startswith("AUDIT_INSPECT "):
            row = json.loads(data.removeprefix("AUDIT_INSPECT "))
            inspection[row["name"]] = row
    return inspection


def symbol(name):
    match = GENERATED.match(name)
    return match.group(1) if match else None


def structure(node):
    if isinstance(node, dict):
        return {key: ("generated" if key in {"id", "function", "sort"} else structure(value))
                for key, value in node.items()}
    if isinstance(node, list):
        return [structure(value) for value in node]
    return node


def metrics(run, rows, epochs):
    actions = [row["decision"]["action"] for row in rows]
    admitted = {f'Genesis.{row["decision"]["action"]["id"]}': row for row in rows
                if row["decision"]["outcomes"]["verified"]}
    inspector = extract_inspection(run / "inspect.json")
    kinds, edges_def, edges_thm, edges_trans = {}, set(), set(), set()
    proof_methods, shapes, used_distinct, dependencies, ablations = {}, set(), [], {}, []
    certified = []
    frontier = [{"epoch": epoch, "actions": 0, "typedOffers": 0, "productive": False, "typedProductive": False}
                for epoch in range(1, epochs + 1)]
    for name, row in admitted.items():
        d = row["decision"]
        actionspec = d["action"]
        cs = (actionspec["concept"] or {}).get("shape", {})
        kinds[name] = cs.get("form", "theorem" if actionspec["theorem"] else "definition")
    for row in rows:
        d = row["decision"]
        action = d["action"]
        cs = (action["concept"] or {}).get("shape", {})
        epoch = frontier[row["epoch"] - 1]
        theorem = action["theorem"] is not None or d["category"] != "GENERATED_DEFINITION"
        epoch["actions"] += 1
        epoch["typedOffers"] += action["pass"] == 5
        if not d["outcomes"]["verified"]:
            continue
        name = "Genesis." + action["id"]
        direct = inspector.get(name, {})
        value = set(map(symbol, direct.get("valueRefs", []))) - {None, name}
        types = set(map(symbol, direct.get("typeRefs", []))) - {None, name}
        closure = set(map(symbol, action["verification"]["dependencies"])) - {None, name}
        dependencies[name] = (types | value) & admitted.keys()
        edges_def.update((name, ref) for ref in dependencies[name]
                         if admitted[ref]["decision"]["category"] == "GENERATED_DEFINITION")
        edges_thm.update((name, ref) for ref in value & admitted.keys()
                         if theorem and admitted[ref]["decision"]["category"] != "GENERATED_DEFINITION")
        edges_trans.update((name, ref) for ref in (closure - dependencies[name]) & admitted.keys())
        method = action["method"] or "declaration"
        defeq = direct.get("definitional", False)
        relation_instance = cs.get("statement", {}).get("relation", 0) > 0 if cs.get("form") == "typedClaim" else False
        corpus_instance = method in {"certified-corpus-instance", "certified-corpus-definitional-instance"}
        if cs.get("form") == "provenFamily" or corpus_instance or relation_instance:
            certified.append({"declaration": name, "method": method, "familyCertificates": len(cs.get("instances", []))})
        if theorem:
            proof_methods[method] = 1 + proof_methods.get(method, 0)
            form = (action["theorem"] or {}).get("equation", cs.get("statement", cs.get("equation")))
            shapes.add(json.dumps(structure(form), sort_keys=True))
        distinct = theorem and name in inspector and not defeq and not corpus_instance and not relation_instance
        if distinct:
            epoch["productive"] = True
            epoch["typedProductive"] |= cs.get("form") == "typedClaim"
            for ref in sorted(value & admitted.keys()):
                if kinds[ref] in ("typedClaim", "provenFamily", "generalization", "witness"):
                    used_distinct.append({"declaration": name, "abstraction": ref})
        for item in d["retrieval"]["strategies"]:
            if item.startswith("ablation-without:"):
                ablations.append({"declaration": name, "full": method, "fullSteps": action["proofSteps"],
                                  "without": item, "withheldResultUnresolved": item.rsplit(":", 2)[1] in
                                  ("typed-unproved", "typed-proof-bound")})
    depth = {}
    for name in admitted:
        depth[name] = max((depth[ref] + 1 for ref in dependencies[name] if ref in depth), default=0)
    return {"decisions": len(rows), "uniqueCandidateIds": len({r["decision"]["candidateId"] for r in rows}),
            "uniqueSnapshotIds": len({r["inputSnapshot"] for r in rows}),
            "verified": len(admitted), "uniqueVerifiedDefinitions": sum(
                r["decision"]["category"] == "GENERATED_DEFINITION" for r in admitted.values()),
            "typedTheorems": sum(kind == "typedClaim" for kind in kinds.values()),
            "typedRelations": sum(kind == "typedRelation" for kind in kinds.values()),
            "distinctCrossTypeTheorems": sum(len(set((row["decision"]["action"]["concept"] or {}).get("shape", {})
                  .get("statement", {}).get("sorts", []))) > 1 for row in admitted.values()),
            "normalizedStatementShapes": len(shapes), "proofStrategies": proof_methods,
            "filtered": sum(a["status"] == "REDUNDANCY_FILTERED" for a in actions),
            "repeatedCandidates": sum(not r["decision"]["outcomes"]["firstOccurrence"] for r in rows),
            "crossFiltered": sum(a["method"] == "cross-category-duplicate" for a in actions),
            "counterexamples": sum(a["status"] == "COUNTEREXAMPLE" for a in actions),
            "outcomes": {status: sum(a["status"] == status for a in actions) for status in sorted({a["status"] for a in actions})},
            "frontiers": frontier, "directDefinitionEdges": sorted(edges_def), "directTheoremEdges": sorted(edges_thm),
            "transitiveOnlyEdges": sorted(edges_trans), "maxGeneratedDependencyDepth": max(depth.values(), default=0),
            "certificates": certified, "downstreamAbstractionEdges": used_distinct, "matchedAblations": ablations,
            "nativeVerificationMillis": sum(r["decision"]["costs"]["verificationMillis"] or 0 for r in rows),
            "retrievalNanos": sum(r["decision"]["costs"]["retrievalNanos"] for r in rows),
            "proofSteps": sum(a["proofSteps"] for a in actions),
            "distinctNonDefinitionalTheorems": sum(
                r["decision"]["category"] != "GENERATED_DEFINITION" and name in inspector
                and not inspector[name]["definitional"] and r["decision"]["action"]["method"] not in
                ("certified-corpus-instance", "certified-corpus-definitional-instance")
                and not ((r["decision"]["action"]["concept"] or {}).get("shape", {}).get("form") == "typedClaim"
                    and r["decision"]["action"]["concept"]["shape"]["statement"]["relation"] > 0) for name, r in admitted.items()),
            "nativeInspected": len(inspector)}


def run_arm(root, jar, label, seed, settings, plan):
    run = root / f"{label}-{seed}"
    run.mkdir()
    universe = run / "universe"
    profile = json.loads((ROOT / "profiles/bounded.json").read_text())
    for key, value in plan.get("searchProfileOverrides", {}).items():
        if key == "budget":
            profile["budget"].update(value)
        else:
            profile[key] = value
    profile["budget"]["seed"] = seed
    write(run / "profile.json", profile)
    correction = json.loads((ROOT / "profiles/proof-guided.json").read_text())
    if not settings["baseline"]:
        correction.update(version=2, familyPolicy=8 * settings["structuralLevel"] + settings["retrieval"]
                          + 2 * settings["redundancy"] + 4 * settings["diversity"]
                          + 64 * settings.get("diversityMask", 0))
    write(run / "correction.json", correction)
    core = ["java", f'-Xmx{plan["heapMiB"]}m', "-jar", jar]
    receipts = [command(run, "create", core + ["correct-create", universe, run / "profile.json",
        ROOT / "profiles/correction-concepts.json", run / "correction.json"], plan)]
    for epoch in range(1, plan["epochs"] + 1):
        if receipts[-1]["exit"] != 0:
            break
        receipts.append(command(run, f"epoch-{epoch}", core + ["universe-run", universe], plan))
    if (universe / "checkpoint.json").exists():
        receipts.append(command(run, "export", core + ["universe-export", universe, run / "export"], plan))
    rows = []
    if receipts[-1]["exit"] == 0 and (run / "export/experience.jsonl").exists():
        rows = load_events(run / "export")
        receipts.append(command(run, "inspect", [LEAN, "--trust=0", "--json", inspect_source(run, rows)], plan))
        receipts.append(command(run, "replay", core + ["universe-audit-export", run / "export", run / "replay"], plan))
        receipts.append(command(run, "dataset", core + ["dataset-validate", run / "export"], plan))
    result = metrics(run, rows, plan["epochs"])
    result.update(seed=seed, arm=label, timings=receipts, executableSha256=digest(jar), storageBytes=size(run))
    write(run / "result.json", result)
    print(label, seed, "verified", result["verified"], "typed", result["typedTheorems"], flush=True)
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("jar", type=Path)
    parser.add_argument("output", type=Path)
    parser.add_argument("--arms", default="ABCDEF")
    parser.add_argument("--plan", type=Path, default=PLAN)
    args = parser.parse_args()
    jar = args.jar.resolve(strict=True)
    output = args.output.resolve()
    plan = json.loads(args.plan.read_text())
    output.mkdir()
    write(output / "registration.json", {"plan": plan, "planSha256": digest(args.plan),
          "foundationSha256": digest(ROOT / "lean/Foundation.lean"),
          "auditorSha256": digest(ROOT / "lean/StructuralAuditV2.lean"), "leanSha256": digest(LEAN),
          "executableSha256": digest(jar), "baselineSha256": digest(BASELINE)})
    arms = {}
    for label in args.arms:
        arm = plan["arms"][label]
        if label == "F" and not all(item in arms for item in "ABCDE"):
            raise ValueError("F is evaluated after A–E")
        arms[label] = [run_arm(output, BASELINE if arm["baseline"] else jar, label, seed, arm, plan) for seed in plan["seeds"]]
    write(output / "results.json", {"arms": arms,
          "combinationStatus": "Exploratory if individual benefits are mixed. See the comparative validation report."})


if __name__ == "__main__":
    main()
