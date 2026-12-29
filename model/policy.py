"""Small CPU-only PyTorch policy for Genesis' frozen equality action frontiers."""
from __future__ import annotations

import argparse
from collections import Counter
import hashlib
import json
import math
from pathlib import Path
import random
import re
import sys

import torch
from torch import nn
from torch.nn import functional as F

from data import digest, read, rows, write

ARCH = {"version": 1, "vocabulary": 2048, "embedding": 24, "channels": 48,
        "hidden": 80, "actionLength": 80, "contextLength": 192}
MATCH = re.compile(r"[a-f0-9]{64}|v[0-9]+|[A-Za-z_]+|[0-9]+|[^\s]")
BASELINES = ("random", "v02-size-order", "heuristic-interest", "ridge", "neural")


def deterministic(seed):
    torch.set_num_threads(1)
    torch.use_deterministic_algorithms(True)
    torch.manual_seed(seed)


def token_ids(text, width):
    tokens = []
    for token in MATCH.findall(text):
        if len(token) == 64 and re.fullmatch(r"[a-f0-9]{64}", token):
            tokens.append("GENERATED_SYMBOL")
        tokens.append(token)
    tokens = tokens[:width]
    ids = [1 + int.from_bytes(hashlib.blake2b(token.encode(), digest_size=4).digest(), "big") % (ARCH["vocabulary"] - 1)
           for token in tokens]
    return ids + [0] * (width - len(ids))


def features(action, request):
    return [action["nodes"] / 16, action["binders"] / 3, action["concepts"] / 4,
            action["legacyRank"] / max(1, request["width"]),
            action["heuristic"] / 40, request["dependencyDepth"] / 10,
            len(request["context"]) / 32, len(request["dependencies"]) / 100]


def inputs(request):
    if request["version"] != 1:
        raise ValueError("Unsupported Java policy request")
    valid = [item["valid"] for item in request["actions"]]
    if not any(valid):
        raise ValueError("No valid actions")
    action_tokens = [token_ids("Eq U " + action["encoding"], ARCH["actionLength"]) if action["valid"]
                     else [0] * ARCH["actionLength"] for action in request["actions"]]
    structural = [features(a, request)[:3] if a["valid"] else [0., 0., 0.] for a in request["actions"]]
    context = " | ".join(request["context"]) + " : " + " ".join(request["dependencies"][-12:])
    state = [request["dependencyDepth"] / 10, len(request["context"]) / 32, len(request["dependencies"]) / 100]
    return (torch.tensor(action_tokens, dtype=torch.long), torch.tensor(token_ids(context, ARCH["contextLength"])),
            torch.tensor(structural), torch.tensor(state), torch.tensor(valid))


class Encoder(nn.Module):
    def __init__(self):
        super().__init__()
        self.embedding = nn.Embedding(ARCH["vocabulary"], ARCH["embedding"], padding_idx=0)
        self.sequence = nn.Conv1d(ARCH["embedding"], ARCH["channels"], 3, padding=1)

    def forward(self, tokens):
        tokens = tokens.reshape(-1, tokens.shape[-1])
        mask = tokens.ne(0).unsqueeze(1)
        signal = F.gelu(self.sequence(self.embedding(tokens).transpose(1, 2)))
        average = (signal * mask).sum(dim=-1) / mask.sum(dim=-1).clamp(min=1)
        peak = signal.masked_fill(~mask, -1.0e4).amax(dim=-1).masked_fill(~mask.any(dim=-1), 0)
        return torch.cat((average, peak), dim=-1)


class GenesisPolicy(nn.Module):
    def __init__(self):
        super().__init__()
        self.term = Encoder()
        self.context = Encoder()
        self.action = nn.Sequential(nn.Linear(4 * ARCH["channels"] + 6, ARCH["hidden"]), nn.GELU(),
                                    nn.Linear(ARCH["hidden"], ARCH["hidden"]), nn.GELU())
        self.action_heads = nn.Linear(ARCH["hidden"], 6)
        self.value = nn.Sequential(nn.Linear(2 * ARCH["channels"] + ARCH["hidden"] + 3, 32),
                                   nn.GELU(), nn.Linear(32, 1))

    def forward(self, tokens, context, features_, state, valid):
        proof_state = self.context(context)[0]
        count = tokens.shape[0]
        action = self.action(torch.cat((self.term(tokens), proof_state.expand(count, -1), features_,
                                        state.expand(count, -1)), dim=-1))
        raw = self.action_heads(action)
        logits = raw[:, 0].masked_fill(~valid, -torch.inf)
        value = self.value(torch.cat((proof_state, action[valid].mean(dim=0), state)))[0]
        return logits, raw[:, 1:], value


def targets(record):
    mask, values = [], []
    for arc, outcome in zip(record["request"]["actions"], record["outcomes"], strict=True):
        measured = arc["valid"] and outcome["explored"] and outcome["utility"] is not None
        mask.append(measured)
        if not measured:
            values.append([0.] * 5)
            continue
        primary = outcome["primary"]
        downstream = outcome["downstream"]
        steps = primary["steps"] + (downstream["steps"] if downstream else 0)
        values.append([float(primary["proofConstructed"]), float(primary["status"] == "VERIFIED"),
                       math.log1p(steps), float(outcome["reused"]), float(outcome["utility"])])
    return torch.tensor(mask), torch.tensor(values)


def objectives(output, target):
    logits, auxiliary, value = output
    mask, observed = target
    if not mask.any():
        return None
    observed = observed[mask]
    selected = logits[mask]
    differences = observed[:, 4].unsqueeze(1) - observed[:, 4].unsqueeze(0)
    preferred = differences > 1e-8
    rank = F.softplus(-(selected.unsqueeze(1) - selected.unsqueeze(0))[preferred]).mean() if preferred.any() else selected.sum() * 0
    estimate = auxiliary[mask]
    event = F.binary_cross_entropy_with_logits(estimate[:, [0, 1, 3]], observed[:, [0, 1, 3]])
    cost = F.smooth_l1_loss(estimate[:, 2], observed[:, 2])
    utility = F.smooth_l1_loss(estimate[:, 4], observed[:, 4])
    value_loss = F.smooth_l1_loss(value, observed[:, 4].mean())
    return rank + 0.6 * event + 0.18 * cost + 0.45 * utility + 0.25 * value_loss


def read_split(directory, split):
    manifest = read(directory / "dataset.json")
    path = directory / f"{split}.jsonl"
    if manifest["version"] != 1 or manifest["splits"][split]["sha256"] != digest(path):
        raise ValueError(f"Dataset hash or schema mismatch: {path}")
    values = list(rows(path))
    if len(values) != manifest["splits"][split]["states"]:
        raise ValueError("Dataset state count changed")
    return values


def checkpoint(path):
    manifest = read(path / "checkpoint.json")
    weights = path / "weights.pt"
    if manifest["architecture"] != ARCH or manifest["weightsSha256"] != digest(weights):
        raise ValueError("Checkpoint architecture or weight hash mismatch")
    state = torch.load(weights, map_location="cpu", weights_only=True)
    model = GenesisPolicy()
    model.load_state_dict(state["model"])
    model.eval()
    return model, state, manifest


@torch.no_grad()
def metrics(model, records):
    total_loss, top_verified, top_utility, ideal = 0., 0, 0., 0.
    num, observed, unknown = 0, 0, 0
    for b in records:
        output = model(*inputs(b["request"]))
        loss = objectives(output, targets(b))
        if loss is not None:
            total_loss += float(loss)
            observed += 1
        chosen = int(output[0].argmax().item())
        outcome = b["outcomes"][chosen]
        num += 1
        if outcome["utility"] is None:
            unknown += 1
        else:
            top_verified += outcome["primary"]["status"] == "VERIFIED"
            top_utility += outcome["utility"]
        measured = [o["utility"] for o in b["outcomes"] if o["utility"] is not None]
        ideal += max(measured, default=0.)
    return {"states": num, "supervisedStates": observed, "meanLoss": total_loss / observed if observed else None,
            "verifiedFirst": top_verified, "unknown": unknown, "meanChosenUtility": top_utility / (num - unknown)
            if num > unknown else None, "meanOracleUtility": ideal / num if num else None}


def train(dataset, output, epochs, seed, parent):
    deterministic(seed)
    train_data = read_split(dataset, "train")
    validation = read_split(dataset, "validation")
    # Test is deliberately never opened during training.
    if not train_data or epochs < 1:
        raise ValueError("Training requires observed training states and a positive epoch count")
    manifest = read(dataset / "dataset.json")
    fingerprint = digest(dataset / "dataset.json")
    lr = 0.002
    start, history = 0, []
    if parent is not None:
        model, state, old = checkpoint(parent)
        if old["dataset"]["sha256"] != fingerprint or old["configuration"]["seed"] != seed or old["configuration"]["lr"] != lr:
            raise ValueError("Resume must use identical training data, seed, and optimizer configuration")
        start, history = old["epoch"], list(old["metrics"])
    else:
        model = GenesisPolicy()
        state = None
    optimizer = torch.optim.AdamW(model.parameters(), lr=lr)
    if state is not None:
        optimizer.load_state_dict(state["optimizer"])
    encoded = [(inputs(record["request"]), targets(record)) for record in train_data]
    for epoch in range(start, start + epochs):
        model.train()
        order = list(range(len(encoded)))
        random.Random(seed ^ (epoch + 1)).shuffle(order)
        for index in order:
            batch, target = encoded[index]
            optimizer.zero_grad(set_to_none=True)
            loss = objectives(model(*batch), target)
            if loss is None:
                continue
            loss.backward()
            nn.utils.clip_grad_norm_(model.parameters(), 1.)
            optimizer.step()
        model.eval()
        history.append({"epoch": epoch + 1, "train": metrics(model, train_data),
                        "validation": metrics(model, validation) if validation else None})
    output.mkdir()
    artifact = output / "weights.pt"
    torch.save({"model": model.state_dict(), "optimizer": optimizer.state_dict()}, artifact)
    snapshots = sorted({(b["request"]["universe"], b["request"]["snapshot"]) for b in train_data + validation})
    checkpoint_manifest = {
        "version": 1, "architecture": ARCH, "parameters": sum(a.numel() for a in model.parameters()),
        "configuration": {"seed": seed, "lr": lr, "optimizer": "AdamW", "threads": 1, "device": "cpu",
                          "python": sys.version.split()[0], "pytorch": torch.__version__},
        "epoch": start + epochs, "dataset": {"sha256": fingerprint, "training": manifest["splits"]["train"],
                                              "validation": manifest["splits"]["validation"]},
        "corpusSnapshots": snapshots, "parent": None if parent is None else old["weightsSha256"],
        "metrics": history, "weightsSha256": digest(artifact),
        "evaluation": "Unpromoted experimental checkpoint"
    }
    write(output / "checkpoint.json", checkpoint_manifest)
    print(json.dumps({k: checkpoint_manifest[k] for k in ("parameters", "epoch", "weightsSha256")}, sort_keys=True))


def ridge(records):
    x, y = [], []
    for b in records:
        for action, outcome in zip(b["request"]["actions"], b["outcomes"], strict=True):
            if action["valid"] and outcome["utility"] is not None:
                x.append([1.] + features(action, b["request"]))
                y.append(outcome["utility"])
    if not x:
        raise ValueError("Statistical baseline needs observed training labels")
    matrix, target = torch.tensor(x, dtype=torch.float64), torch.tensor(y, dtype=torch.float64)
    return torch.linalg.solve(matrix.T @ matrix + 0.8 * torch.eye(matrix.shape[1], dtype=torch.float64), matrix.T @ target)


def ranker(name, model, linear, request, seed):
    legal = [i for i, a in enumerate(request["actions"]) if a["valid"]]
    if name == "random":
        return random.Random(f"{seed}:{request['id']}").choice(legal)
    if name == "v02-size-order":
        return min(legal, key=lambda i: request["actions"][i]["legacyRank"])
    if name == "heuristic-interest":
        return max(legal, key=lambda i: request["actions"][i]["heuristic"])
    if name == "ridge":
        return max(legal, key=lambda i: float(torch.tensor([1.] + features(request["actions"][i], request), dtype=torch.float64) @ linear))
    with torch.no_grad():
        return int(model(*inputs(request))[0].argmax())


def measures(selected):
    primary = [o["primary"] for o in selected]
    verified = [trial for trial in primary if trial["status"] == "VERIFIED"]
    continuation = [o["downstream"] for o in selected if o["downstream"] is not None]
    followup_verified = [trial for trial in continuation if trial["status"] == "VERIFIED"]
    steps = sum(trial["steps"] for trial in primary + continuation)
    millis = sum(trial["millis"] for trial in primary + continuation)
    good = verified + followup_verified
    utility = [o["utility"] for o in selected if o["utility"] is not None]
    return {
        "states": len(selected), "statusCounts": Counter(trial["status"] for trial in primary),
        "verifiedPrimary": len(verified), "verifiedFollowup": len(followup_verified),
        "proofConstructionRate": sum(t["proofConstructed"] for t in primary) / len(primary),
        "verifiedPrimaryRate": len(verified) / len(primary),
        "uniqueVerifiedEncodings": len({t["canonical"] for t in good}),
        "uniqueStructuralShapes": len({re.sub(r"[a-f0-9]{64}", "symbol", t["canonical"]) for t in good}),
        "successfulGeneralizations": 0, "maxAuditedDependencyDepth": max((t["auditDepth"] for t in good), default=0),
        "downstreamAuditedReuse": sum(o["reused"] for o in selected),
        "steps": steps, "branchMillis": millis, "stepsPerVerified": steps / len(good) if good else None,
        "branchMillisPerVerified": millis / len(good) if good else None,
        "meanObservedUtility": sum(utility) / len(utility) if utility else None,
        "unknownUtility": len(selected) - len(utility),
    }


def evaluate(dataset, path, split, result, selection=None):
    deterministic(0)
    model, _, recorded = checkpoint(path)
    if recorded["dataset"]["sha256"] != digest(dataset / "dataset.json"):
        raise ValueError("Checkpoint is bound to another dataset")
    if split == "test":
        frozen = read(selection) if selection is not None else {}
        if frozen.get("testAccessed") is not False or frozen.get("selectedWeights") != recorded["weightsSha256"]:
            raise ValueError("Locked evaluation requires a frozen validation-only selection for these weights")
    current = read(dataset / "dataset.json")
    train_data = read_split(dataset, "train")
    eval_data = train_data if split == "engineering" else read_split(dataset, split)
    if not eval_data:
        write(result, {"split": split, "status": "UNAVAILABLE", "reason": "No group-isolated states"})
        return
    linear = ridge(train_data)
    scores = {}
    seeds = (17, 71, 443)
    for name in BASELINES:
        scores[name] = []
        for seed in seeds:
            outcomes = [b["outcomes"][ranker(name, model, linear, b["request"], seed)] for b in eval_data]
            if not all(outcome["explored"] for outcome in outcomes):
                raise ValueError("An offered ranking action lacks a counterfactual; benchmark would be unmatched")
            scores[name].append({"seed": seed, **measures(outcomes)})
    label = {"engineering": "A / in-sample diagnostic", "validation": "development validation",
             "test": "C / locked cross-family pilot"}[split]
    write(result, {"version": 1, "split": split, "level": label, "checkpoint": recorded["weightsSha256"],
                   "dataset": recorded["dataset"]["sha256"], "matched": [b["request"]["id"] for b in eval_data],
                   "variants": current["splits"]["train" if split == "engineering" else split]["variants"],
                   "scoreMeaning": "Measured Java choices on identical frozen states and trial budgets",
                   "baselines": scores})


def choose(path, request, output):
    deterministic(0)
    model, _, _ = checkpoint(path)
    state = read(request)
    index = ranker("neural", model, None, state, 0)
    action = state["actions"][index]
    if not action["valid"]:
        raise RuntimeError("Masked action selected")
    write(output, {"version": 1, "request": state["id"], "action": action["id"]})


def compare_checkpoints(first, second):
    deterministic(0)
    _, a, ma = checkpoint(first)
    _, b, mb = checkpoint(second)

    def equal(x, y):
        if isinstance(x, torch.Tensor):
            return isinstance(y, torch.Tensor) and torch.equal(x, y)
        if isinstance(x, dict):
            return x.keys() == y.keys() and all(equal(x[key], y[key]) for key in x)
        if isinstance(x, (list, tuple)):
            return len(x) == len(y) and all(equal(left, right) for left, right in zip(x, y))
        return x == y

    if ma["epoch"] != mb["epoch"] or not equal(a, b) or ma["metrics"] != mb["metrics"]:
        raise ValueError("Uninterrupted and resumed weights, optimizer state, or metrics differ")
    print(json.dumps({"epoch": ma["epoch"], "equalWeights": True, "equalOptimizer": True, "equalMetrics": True}))


def main():
    parser = argparse.ArgumentParser()
    commands = parser.add_subparsers(dest="command", required=True)
    fit = commands.add_parser("train")
    fit.add_argument("dataset", type=Path)
    fit.add_argument("output", type=Path)
    fit.add_argument("--epochs", type=int, required=True)
    fit.add_argument("--seed", type=int, default=404)
    fit.add_argument("--parent", type=Path)
    for name, args in {"choose": ("checkpoint", "request", "output"),
                       "compare-checkpoints": ("first", "second"),
                       "evaluate": ("dataset", "checkpoint", "output")}.items():
        sub = commands.add_parser(name)
        for arg in args:
            sub.add_argument(arg, type=Path)
        if name == "evaluate":
            sub.add_argument("--split", choices=("engineering", "validation", "test"), required=True)
            sub.add_argument("--selection", type=Path)
    args = parser.parse_args()
    if args.command == "train":
        train(args.dataset, args.output, args.epochs, args.seed, args.parent)
    elif args.command == "choose":
        choose(args.checkpoint, args.request, args.output)
    elif args.command == "compare-checkpoints":
        compare_checkpoints(args.first, args.second)
    else:
        evaluate(args.dataset, args.checkpoint, args.split, args.output, args.selection)


if __name__ == "__main__":
    main()
