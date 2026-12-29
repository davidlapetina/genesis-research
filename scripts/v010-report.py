"""Summarize development interventions and authenticate their native proof sources."""
from collections import Counter, defaultdict
from hashlib import file_digest
from pathlib import Path
import json
import sys


def load(path):
    return json.loads(path.read_text())


def sha(path):
    with path.open("rb") as source:
        return file_digest(source, "sha256").hexdigest()


def audit(source, receipt):
    if sha(source) != receipt["sourceSha256"]:
        raise ValueError(f"Native source digest differs for {source}")
    decision = receipt["decision"]
    if decision["status"] == "VERIFIED" and (decision["forbidden"] or decision["axioms"]):
        raise ValueError(f"Forbidden dependency in {source}")


def submissions(root, row):
    verified = 0
    for submission in row["submissions"]:
        receipt = submission["audit"]
        audit(root / submission["certificate"], receipt)
        if submission["status"] != receipt["decision"]["status"]:
            raise ValueError("Submission and native outcome disagree")
        verified += submission["status"] == "VERIFIED"
    if bool(verified) != (row["status"] == "VERIFIED"):
        raise ValueError("Trial and native outcome disagree")


def unpack_invalid(result):
    return Counter(event["failure"] for event in result["trace"] if event["status"] == "INVALID")


def summarize(root):
    registration = load(root / "registration.json")
    if sha(root / "protocol.md") != registration["protocol"] or sha(root / "panel.json") != registration["panel"]:
        raise ValueError("Protocol or panel changed")
    panel = load(root / "panel.json")
    groups, local, cost = defaultdict(Counter), defaultdict(Counter), defaultdict(Counter)
    causes, historical_causes = defaultdict(Counter), defaultdict(Counter)
    aliases = defaultdict(set)
    references = defaultdict(set)
    archived_counts = Counter()
    witnesses = Counter()
    for i, task in enumerate(panel):
        folder = root / f"goal-{i}"
        row = load(folder / "diagnostic.json")
        if row["task"] != task:
            raise ValueError("Diagnostic target does not match the committed panel")
        audit(folder / "teacher/Candidate.lean", row["teacherAudit"])
        if row["teacherAudit"]["decision"]["status"] != "VERIFIED":
            raise ValueError("Development teacher did not independently verify")
        group = task["group"]
        groups[group]["goals"] += 1
        for arm in ("strategy", "operands", "unrestricted", "direct"):
            trial = row[arm]
            submissions(root, trial)
            passed = trial["status"] == "VERIFIED"
            groups[group][arm] += passed
            if arm in ("strategy", "operands"):
                groups[group][arm + "Rescues"] += passed and row["unrestricted"]["status"] != "VERIFIED"
                groups[group][arm + "OracleUses"] += trial["oracleUses"]
                cost[arm]["states"] += trial["inspected"]
                cost[arm]["invalid"] += trial["invalid"]
                cost[arm]["invalidOperands"] += trial["operandInvalid"]
            else:
                cost[arm]["states"] += trial["counters"]["states"]
                cost[arm]["symbolic"] += trial["counters"]["symbolicWork"]
            cost[arm]["nanos"] += trial["nanos"]
        causes[group].update(unpack_invalid(row["unrestricted"]))
        if task["archivedTrace"]:
            archived = load(Path(task["archivedTrace"]))
            archived_counts[group] += archived["status"] == "VERIFIED"
            historical_causes[group].update(unpack_invalid(archived))
        if group == "WITNESS":
            for arm in ("strategy", "operands", "unrestricted", "direct"):
                verified = [s for s in row[arm]["submissions"] if s["status"] == "VERIFIED"]
                witnesses[arm] += sum("EXISTS" in s["program"] or arm == "direct" for s in verified)
        for position in row["positions"]:
            location = position["location"]
            phase = location["phase"].split("/", 1)[0]
            bucket = local[group + "/" + phase]
            bucket["positions"] += 1
            bucket["disagreements"] += position["rank"] != 1
            bucket["immediateInvalid"] += bool(position["rejection"])
            bucket["rankSum"] += position["rank"]
            vector = tuple(position["features"])
            identity = json.dumps([location, task["basis"]], sort_keys=True)
            aliases[vector].add(identity)
            references[vector].add(position["expected"])
    report = {
        "gate": load(root / "diagnostic-gate.json"), "groups": groups, "local": local,
        "cost": cost, "failureCauses": causes, "historicalFailureCauses": historical_causes,
        "historicalOrdinaryVerified": archived_counts, "witnessClosure": witnesses,
        "featureGroups": len(aliases),
        "aliasedExactStates": sum(len(values) > 1 for values in aliases.values()),
        "aliasGroupsWithConflictingTeachers": sum(len(values) > 1 and len(references[key]) > 1 for key, values in aliases.items()),
    }
    if (root / "feasibility/summary.json").is_file():
        report["feasibility"] = load(root / "feasibility/summary.json")
        costs, influences, gain_groups = defaultdict(Counter), Counter(), Counter()
        rebuilt = Counter()
        ambiguous = Counter()
        for i in range(len(panel)):
            folder = root / "feasibility" / f"goal-{i}"
            row = load(folder / "result.json")
            if row["task"] != panel[i]:
                raise ValueError("Feasibility target differs from the committed panel")
            group = panel[i]["group"]
            for arm in ("control", "constrained", "symbolic"):
                trial = row[arm]
                submissions(root, trial)
                if trial["inspected"] > 768 or len(trial["submissions"]) > 4:
                    raise ValueError("Feasibility trial exceeded registered limits")
                for metric in ("inspected", "modelCalls", "operandInvalid", "resolverWork", "nanos"):
                    costs[arm][metric] += trial[metric]
                costs[arm][trial["status"]] += 1
            reconstruction = row["reconstruction"]
            if reconstruction["audit"] is not None:
                audit(folder / "teacher-reconstruction/Candidate.lean", reconstruction["audit"])
                if reconstruction["program"] != panel[i]["program"] or reconstruction["status"] != reconstruction["audit"]["decision"]["status"]:
                    raise ValueError("Reconstruction does not match the exact teacher or the native result")
                rebuilt[group] += reconstruction["status"] == "VERIFIED" and reconstruction["resolved"] > 0
            original = load(root / f"goal-{i}/diagnostic.json")
            independent = row["symbolic"]["status"] == "VERIFIED"
            gained = independent and all(original[arm]["status"] != "VERIFIED" for arm in ("direct", "unrestricted"))
            if gained != row["novelClosure"]:
                raise ValueError("Factorized proof gain differs from paired controls")
            gain_groups[group] += gained
            if independent:
                influences.update(edge["origin"] for edge in row["symbolic"]["path"])
                ambiguous[group] += row["viableAmbiguities"] > 0
        gate = report["feasibility"]["gate"]
        if (sum(rebuilt.values()), sum(gain_groups.values()), sum(ambiguous.values())) != (
            gate["reconstructed"], gate["rewriteGains"] + gate["otherGains"], gate["ambiguousProofs"]
        ):
            raise ValueError("Feasibility gate counts differ from independently audited trials")
        report["feasibility"].update({"costs": costs, "symbolicProofContributions": influences, "pairedGains": gain_groups})
    return report


if __name__ == "__main__":
    print(json.dumps(summarize(Path(sys.argv[1]).resolve()), indent=2, sort_keys=True))
