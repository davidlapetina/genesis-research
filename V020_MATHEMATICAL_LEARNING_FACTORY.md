# v0.20 Mathematical Learning Factory

The factory generates typed candidate statements from fresh arithmetic, list and tree operation programs. It certifies source proofs through the pinned Lean verifier, then composes independently proved equalities into larger challenges. It stores a proof-backed teacher only after Lean checks the exact target and its dependencies. The implemented composition generators are sequential rewriting at an overlapping subterm and congruence across separately rewritten argument positions.

The counterfactual holds the exact goal, foundational definitions and 22,000-work allowance fixed. It removes one audited nonfoundational lemma and all available descendants whose transitive audit refers to it. The reduced theory attempts the original goal independently. Restoration checks the same goal again, and the withheld lemma is rechecked as its own declaration with only its audited prerequisites. The archived teacher dependency alone does not count as necessity. A reduced proof using an alternative route is recorded separately.

For the four qualifying cases, a second diagnostic restored just the selected root, without adding the removed descendants back. Lean verified all four original goals and the selected lemma was present in each resulting audit. The same-cap symbolic critic, started from the reduced library and allowed to invent its own remedies, recovered one of the four cases. One critic run exhausted its cap and two remained unresolved. These selected diagnostics do not provide an independent benchmark estimate. [Paired records](runs/v020-factory/independent-audit/rechecks.json) · [Critic and root-only controls](runs/v020-factory/independent-audit/critic-control/full-controls.json)

The Laboratory accepts typed external conjectures in arithmetic, lists and trees. It runs the existing symbolic proof critic, checks intermediate declarations, retries the original goal, and optionally retains verified facts in a separate external territory library. The loopback test confirmed isolated and persistent modes, audited reuse on a later goal, and authentic certificate delivery. External projects are stored outside the factory corpus. Weights remain frozen independently of the knowledge setting.

[Protocol](V020_RESEARCH_PROTOCOL.md) · [Collection adaptation and selected audits](V020_COLLECTION_ADDENDUM.md) · [Research Laboratory](http://127.0.0.1:8100/)

## Reproduction

The preserved parent build artifacts are fingerprinted by the launcher. To reproduce the recorded protocol in a separate workspace directory, use the following engagement stages. This sequence replays the registered experiment and does not authorize an additional research collection.

```bash
bash scripts/v020-study.sh runs/v020-factory-reproduction build
bash scripts/v020-study.sh runs/v020-factory-reproduction reserve
bash scripts/v020-study.sh runs/v020-factory-reproduction collect 1
bash scripts/v020-study.sh runs/v020-factory-reproduction collect 2
bash scripts/v020-study.sh runs/v020-factory-reproduction qualify
bash scripts/v020-study.sh runs/v020-factory-reproduction audit
bash scripts/v020-study.sh runs/v020-factory-reproduction critic-control
python3 scripts/v020-report.py runs/v020-factory-reproduction
```

The versioned candidate, episode and audit records are resumable. Exact target and certificate commitments are required on recheck. The wall-clock estimate can vary by machine, and the reserve stays separate from qualification inputs.
