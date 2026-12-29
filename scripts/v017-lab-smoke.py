#!/usr/bin/env python3
"""Exercise the local Research Laboratory over loopback."""
import json
import re
import sys
import time
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen

host = "http://127.0.0.1:" + sys.argv[1]
for n in range(40):
    try:
        page = urlopen(host, timeout=2).read().decode()
        break
    except URLError:
        if n == 39:
            raise
        time.sleep(0.25)
nonce = re.search(r"const token='([0-9a-f]{48})'", page)[1]


def api(path, body=None):
    if body is None:
        return json.load(urlopen(host + path, timeout=15))
    request = Request(host + path, data=json.dumps(body).encode(), headers={
        "Origin": host, "X-Genesis-Local": nonce, "Content-Type": "application/json"})
    return json.load(urlopen(request, timeout=15))


data = dict(words="SOME_T EQ MF2 V0 U1 U0", environment="observers", profile=[0, 1, 0, 0],
            budget=dict(rounds=3, inspections=2600, candidates=128, searchMillis=1800, nativeMillis=90000),
            mode="directed", seed=172103)
try:
    api("/api/projects", dict(data, words="EQ V7 U0"))
    raise AssertionError("An out-of-scope term was accepted")
except HTTPError as error:
    assert error.code == 400
project = api("/api/projects", data)
path = "/api/projects/" + project["id"]
assert api(path + "/pause", {})["paused"]
assert api(path)["paused"]
assert api(path + "/run", {})["active"]
for n in range(100):
    history = api(path)
    if not history["active"] and history["events"]:
        break
    time.sleep(.2)
else:
    raise RuntimeError("The proof was not committed")
event = history["events"][0]
assert event["status"] == "VERIFIED"
source = urlopen(host + path + "/certificate/0", timeout=10).read()
assert b"GENESIS_AUDIT" in source and event["digest"]
assert len(api(path)["events"]) == 1
print(json.dumps(dict(submitted=project["id"], proofVerified=True, malformedRejected=True, pauseResume=True,
                      certificateRetrieved=True, event=event), indent=2))

if "--discovery" in sys.argv:
    witness = "ALL_U ALL_U ALL_U SOME_T AND EQ U1 U1 V1 MF1 V3 AND EQ U1 U1 U1 U1 U1 U1 U1 U1 U1 U0 MF2 V3 EQ V0 MF0 V3"
    project = api("/api/projects", dict(data, words=witness, profile=[4, 4, 3, 0],
                                       budget=dict(data["budget"], rounds=1)))
    path = "/api/projects/" + project["id"]
    api(path + "/run", {})
    for n in range(100):
        state = api(path)
        if not state["active"] and state["events"]:
            break
        time.sleep(.2)
    else:
        raise RuntimeError("The discovery round was not committed")
    event = state["events"][0]
    assert event["status"] != "VERIFIED" and event["admitted"]
    for fact in event["admitted"]:
        proof = urlopen(host + path + f"/discovery/{fact}", timeout=10).read()
        assert b"GENESIS_AUDIT" in proof and f"theorem c{fact}".encode() in proof
    print(json.dumps(dict(discoveryProject=project["id"], discoveryCertificates=len(event["admitted"]))))
