#!/usr/bin/env python3
"""Check loopback submission, provenance separation and independently verified certificate links."""
import json
import re
import sys
import time
from urllib.error import HTTPError
from urllib.request import Request, urlopen

host = "http://127.0.0.1:" + sys.argv[1]
with urlopen(host,timeout=10) as page:
    token = re.search(r"const token='([0-9a-f]{48})'",page.read().decode())[1]


def api(path, body=None):
    if body is None:
        return json.load(urlopen(host+path,timeout=10))
    return json.load(urlopen(Request(host+path,data=json.dumps(body).encode(),headers={
        "Origin":host,"X-Genesis-Local":token,"Content-Type":"application/json"}),timeout=10))


def project(body, track, outcome=None):
    result = api("/api/projects",body)
    path = "/api/project/"+result["project"]
    assert result["project"].startswith(track+"/")
    for _ in range(120):
        now=api(path)
        if not now["pending"]:
            break
        time.sleep(.2)
    else:
        raise AssertionError("Project did not settle")
    assert now["project"]["provenance"]==track
    assert now["result"]["status"] in ("PROVED","REFUTED","UNRESOLVED") and not now["error"]
    if outcome is not None:
        assert now["result"]["status"]==outcome, now
    for i, attempt in enumerate(now["result"]["attempts"]):
        if attempt["status"]=="VERIFIED":
            assert b"GENESIS_AUDIT" in urlopen(host+path+f"/certificate/{i}",timeout=10).read()
    return dict(id=result["project"],status=now["result"]["status"])


try:
    api("/api/projects",dict(territory="arithmetic",proposition="U.z = U.z\nset_option maxHeartbeats 0"))
    raise AssertionError("Command escaped the proposition grammar")
except HTTPError as exc:
    assert exc.code==400
print(json.dumps(dict(commandRejected=True, outcomes=[
    project(dict(territory="arithmetic",proposition="∀ (a : U), plus a U.z = a"),"external","PROVED"),
    project(dict(territory="arithmetic",proposition="∀ (a : U), U.s a = a"),"external","REFUTED"),
    project(dict(territory="relations",seed=180307),"endogenous"),
]),indent=2))
