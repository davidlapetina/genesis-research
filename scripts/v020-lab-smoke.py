#!/usr/bin/env python3
"""Verify the loopback Laboratory and the factory's test-reserve isolation."""
import json
import re
import sys
import time
from urllib.error import HTTPError
from urllib.request import Request, urlopen

host = "http://127.0.0.1:" + sys.argv[1]
body = urlopen(host, timeout=5).read().decode()
token = re.search(r"const token='([0-9a-f]{48})'", body)[1]
results = urlopen(host + "/observatory.html", timeout=5).read().decode()
link = re.search(r'href="([^"]+/withheld-lemma/Candidate[.]lean)"', results)[1]
assert b"GENESIS_AUDIT" in urlopen(host + link, timeout=5).read()

def submit(goal, memory):
    request = Request(host + "/api/submit", data=json.dumps(dict(
        territory="arithmetic", proposition=goal, memory=memory)).encode(),
        headers={"Origin":host, "X-Genesis-Local":token, "Content-Type":"application/json"})
    job=json.load(urlopen(request, timeout=5))["job"]
    for _ in range(120):
        response=json.load(urlopen(host+"/api/jobs/"+job, timeout=5))
        if response["status"]=="FINISHED":
            return response["result"]
        if response["status"]=="ERROR":
            raise RuntimeError(response)
        time.sleep(.15)
    raise RuntimeError("The submitted task did not finish")

for route in ("/reserved.json", "/typed-episodes.json"):
    try:
        urlopen(host+route,timeout=5)
        raise AssertionError("A protected factory route was exposed")
    except HTTPError as error:
        assert error.code==404
seed="∀ (a : U), plus a U.z = a"
isolated=submit(seed,False)
remember=submit(seed,True)
continuation=submit("∀ (a : U), U.s (plus a U.z) = U.s a",True)
assert not isolated["knowledgeEnabled"] and remember["knowledgeEnabled"]
assert all(x["proof"]["outcome"]=="VERIFIED" and not x["weightUpdates"] for x in (isolated,remember,continuation))
assert continuation["proof"]["priorUsed"]
print(json.dumps(dict(programCertificates=True, isolatedSubmission=True, retainedKnowledge=True,
                      subsequentAuditedUse=True, weightUpdates=False, reservesInaccessible=True),indent=2))
