#!/usr/bin/env python3
"""Verify the frozen interactive agent, proof artifact, and sealed evaluation routes."""
import json
import re
import sys
import time
from urllib.error import HTTPError
from urllib.request import Request, urlopen

host = "http://127.0.0.1:" + sys.argv[1]
html = urlopen(host, timeout=5).read().decode()
token = re.search(r"const token='([0-9a-f]{48})'", html)[1]
observatory=urlopen(host+"/observatory.html",timeout=5).read().decode()
linked=re.search(r'href="(/assessment/[^"]+/Candidate[.]lean)"',observatory)[1]
assert b"GENESIS_AUDIT" in urlopen(host+linked,timeout=5).read()
for route in ("/reserve.json", "/corpus.json"):
    try:
        urlopen(host+route,timeout=5)
        raise AssertionError("Protected route exposed")
    except HTTPError as error:
        assert error.code==404
body = json.dumps(dict(family="list-fold",approach="trained",
                       goal="∀ (xs : Seq) (n : U), frontA xs n = frontB xs n")).encode()
r = Request(host+"/api/projects",data=body,headers={"Origin":host,"X-Genesis-Local":token,"Content-Type":"application/json"})
project=json.load(urlopen(r,timeout=5))["id"]
path=host+"/api/projects/"+project
for _ in range(120):
    result=json.load(urlopen(path,timeout=5))
    if not result["active"]:
        break
    time.sleep(.15)
else:
    raise RuntimeError("The submitted task did not finish")
assert not result["error"] and result["project"]["provenance"]=="external" and not result["project"]["weightUpdates"]
assert result["result"]["status"]=="VERIFIED"
assert len(result["result"]["successfulPath"])>=3 and result["result"]["modelCalls"]>0
assert b"GENESIS_AUDIT" in urlopen(path+"/certificate",timeout=5).read()
print(json.dumps(dict(project=project, verified=True, actions=len(result["result"]["successfulPath"]),
                      modelCalls=result["result"]["modelCalls"], benchmarkCertificate=True,
                      reserveRouteClosed=True),indent=2))
