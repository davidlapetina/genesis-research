#!/usr/bin/env python3
"""Read the proof repair view, its failed state, an audited proof and the closed-reserve boundary."""
import json
from pathlib import Path
import sys
from urllib.error import HTTPError
from urllib.request import urlopen

host = "http://127.0.0.1:" + sys.argv[1]
run = Path(sys.argv[2]).resolve()
page = urlopen(host, timeout=5).read().decode()
assert "Proof and repair episodes" in page and "Audited dependencies" in page
path = "/lineages/arithmetic-2/persistent/5/episode.json"
state = json.load(urlopen(host + path, timeout=5))
assert state["priorUsed"] and state["outcome"] == "VERIFIED"
source = Path((state["last"] or state["first"])["source"]).relative_to(run)
assert b"GENESIS_AUDIT" in urlopen(host + "/" + source.as_posix(), timeout=5).read()
failed = json.load(urlopen(host + "/lineages/trees-2/critic-withheld/3/episode.json", timeout=5))
assert failed["first"]["status"] != "VERIFIED" and failed["first"]["branches"] and failed["repairUsed"]
try:
    urlopen(host + "/evaluation-reserve.json", timeout=5)
    raise AssertionError("The evaluation route must stay closed")
except HTTPError as error:
    assert error.code == 404
print(json.dumps(dict(episode=True, failedBranches=True, auditedDependency=True,
                      certificate=True, reserveRouteClosed=True), indent=2))
