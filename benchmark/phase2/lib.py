"""Shared helpers for the Phase 2 benchmarks (same method as the Phase 1 Kaggle notebook).

Closed-loop load: N virtual users send requests back to back for `duration` seconds after a
`warmup` that is thrown away. Latencies are in milliseconds. Heavy imports (aiohttp, jwt) are
done lazily so the statistics helpers can be tested without them.
"""
import asyncio
import csv
import os
import statistics
import threading
import time
from dataclasses import dataclass
from pathlib import Path

BASE = os.environ.get("HL_BASE", "http://localhost:8080")
JWT_SECRET = os.environ.get("JWT_SECRET", "heartlink-dev-secret-change-me-please-32b")
RESULTS = Path(os.environ.get("HL_RESULTS") or Path(__file__).parent / "results")   # run_all.py sets HL_RESULTS per session


@dataclass
class Sample:
    t0: float          # start time, perf_counter seconds
    name: str          # scenario/endpoint label
    tag: str           # free label, e.g. "hot" / "cold"
    lat_ms: float
    status: int
    ok: bool


_tokens = {}


def token(uid: int, ttl: int = 6 * 3600) -> str:
    """Self-signed HS256 access token, so BCrypt does not distort the numbers."""
    import jwt
    t = _tokens.get(uid)
    if t is None:
        now = int(time.time())
        t = _tokens[uid] = jwt.encode({"sub": str(uid), "iat": now, "exp": now + ttl},
                                      JWT_SECRET, algorithm="HS256")
    return t


async def call(sess, rec, name, method, path, uid, body=None, ok=(200,), tag="", headers=None):
    h = {"Authorization": "Bearer " + token(uid)}
    if headers:
        h.update(headers)
    t0 = time.perf_counter()
    status, data = -1, b""
    try:
        async with sess.request(method, BASE + path, json=body, headers=h) as r:
            data = await r.read()
            status = r.status
    except Exception:
        pass
    rec.append(Sample(t0, name, tag, (time.perf_counter() - t0) * 1000.0, status, status in ok))
    return status, data


async def closed_loop(n_vu, duration, warmup, worker):
    """Run `worker(sess, rec, rng, i)` in a loop for each virtual user; drop warm-up samples."""
    import random
    import aiohttp
    rec = []
    start = time.perf_counter()
    stop = start + warmup + duration
    conn = aiohttp.TCPConnector(limit=0)
    async with aiohttp.ClientSession(connector=conn) as sess:
        async def vu(i):
            rng = random.Random(1000 + i)
            while time.perf_counter() < stop:
                await worker(sess, rec, rng, i)
        await asyncio.gather(*(vu(i) for i in range(n_vu)))
    cut = start + warmup
    return [s for s in rec if s.t0 >= cut]


def arun(coro):
    """Run a coroutine in its own thread so this also works inside Jupyter."""
    box = {}

    def target():
        try:
            box["v"] = asyncio.run(coro)
        except BaseException as e:  # noqa: BLE001
            box["e"] = e
    th = threading.Thread(target=target)
    th.start()
    th.join()
    if "e" in box:
        raise box["e"]
    return box["v"]


def percentile(sorted_vals, p):
    """Nearest-rank percentile on an already sorted list."""
    if not sorted_vals:
        return float("nan")
    k = max(0, min(len(sorted_vals) - 1, int(-(-p * len(sorted_vals) // 100)) - 1))
    return sorted_vals[k]


def summarize(samples, duration=None):
    """rps (successful requests / duration), p50/p95/p99 of successful requests, error rate."""
    if not samples:
        return dict(rps=0.0, p50=float("nan"), p95=float("nan"), p99=float("nan"), error_rate=0.0, n=0)
    oks = sorted(s.lat_ms for s in samples if s.ok)
    if duration is None:
        duration = max(s.t0 for s in samples) - min(s.t0 for s in samples) or 1.0
    return dict(rps=len(oks) / duration, p50=percentile(oks, 50), p95=percentile(oks, 95),
                p99=percentile(oks, 99), error_rate=1 - len(oks) / len(samples), n=len(samples))


def repeat(fn, times=5):
    """Call fn() `times` times; fn returns a dict of numbers. Returns median and spread per key."""
    runs = [fn() for _ in range(times)]
    out = {}
    for key in runs[0]:
        vals = [r[key] for r in runs]
        out[key] = dict(median=statistics.median(vals), min=min(vals), max=max(vals))
    out["_runs"] = runs
    return out


def save_csv(name, rows):
    """Write a list of dicts to results/<name>.csv."""
    RESULTS.mkdir(parents=True, exist_ok=True)
    if not rows:
        return None
    path = RESULTS / f"{name}.csv"
    with open(path, "w", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=list(rows[0].keys()))
        w.writeheader()
        w.writerows(rows)
    return path
