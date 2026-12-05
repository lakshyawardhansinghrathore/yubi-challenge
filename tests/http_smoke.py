"""Run against a local VoiceGuard server. Creates unique synthetic records."""
import argparse
import concurrent.futures
import json
import statistics
import time
import uuid
from pathlib import Path
from urllib.request import Request, urlopen
from urllib.error import HTTPError

ROOT = Path(__file__).resolve().parents[1]

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--port", type=int, default=8080)
    parser.add_argument("--measure", action="store_true")
    args = parser.parse_args()
    base = f"http://127.0.0.1:{args.port}"
    def http(path, payload=None):
        data = None if payload is None else json.dumps(payload).encode()
        request = Request(base + path, data=data, headers={"Content-Type":"application/json"})
        try:
            with urlopen(request, timeout=30) as resp:
                return resp.status, json.load(resp)
        except HTTPError as exc:
            return exc.code, json.load(exc)

    samples = json.loads((ROOT / "data/batch.json").read_text())
    prefix = "smoke-" + uuid.uuid4().hex[:12]
    for i, call in enumerate(samples):
        call["callId"] = f"{prefix}-{i}"
    assert http("/api/v1/health")[1]["status"] == "UP"
    status, items = http("/api/v1/audits/batch", [*samples, {}])
    assert status == 200 and [x["status"] for x in items] == [201,201,201,400]
    assert [x["verdict"] for x in items[:3]] == ["PASS","FAIL","REVIEW"]
    assert http("/api/v1/audits", samples[0])[0] == 200
    assert http("/api/v1/audits", dict(samples[0], language="fr"))[0] == 409
    report = http("/api/v1/audits/" + samples[1]["callId"])[1]
    assert report["findings"][0]["turnIds"] == [1, 2]
    assert http("/api/v1/audits?q=" + prefix)[1]["total"] == 3
    assert http("/api/v1/metrics")[1]["critical"] >= 1
    assert http("/api/v1/policies")[1]["items"]
    with urlopen(base, timeout=10) as page:
        assert b"VoiceGuard AI" in page.read()
    print("HTTP smoke passed: ordered outcomes, isolation, replay, conflict, evidence, listing, metrics, policies, dashboard")
    if not args.measure:
        return
    def write(i, arm):
        call = dict(samples[i % len(samples)], callId=f"{prefix}-{arm}-{i}")
        start = time.perf_counter()
        status, _ = http("/api/v1/audits", call)
        return (time.perf_counter()-start)*1000, status
    for i in range(20):
        if write(i, "warm")[1] != 201:
            raise RuntimeError("HTTP benchmark warm-up failed")
    rows = []
    for workers in (1,4):
        start = time.perf_counter()
        with concurrent.futures.ThreadPoolExecutor(max_workers=workers) as pool:
            results = list(pool.map(lambda i: write(i,workers), range(100)))
        seconds = time.perf_counter()-start
        times = sorted(ms for ms, _ in results)
        errors = sum(s != 201 for _,s in results)
        rows.append(dict(workers=workers,calls=len(times),seconds=seconds,perSecond=(len(times)-errors)/seconds,
                         meanMs=statistics.mean(times),p50Ms=times[49],p95Ms=times[94],p99Ms=times[98],errors=errors))
    out = ROOT / "benchmarks/http-results.json"
    if any(row["errors"] for row in rows):
        raise SystemExit("HTTP benchmark failed: " + str(rows))
    out.write_text(json.dumps(rows,indent=2)+"\n")
    print(out, rows)

if __name__ == "__main__":
    main()

