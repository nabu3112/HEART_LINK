import math
import os
import sys

sys.path.insert(0, os.path.dirname(__file__))
import lib  # noqa: E402


def mk(lat, ok=True, t0=0.0):
    return lib.Sample(t0, "x", "", lat, 200 if ok else 500, ok)


def test_summarize_percentiles_and_rps():
    samples = [mk(float(i), t0=i / 100) for i in range(1, 101)]
    r = lib.summarize(samples, duration=2.0)
    assert r["p50"] == 50.0 and r["p95"] == 95.0 and r["p99"] == 99.0
    assert r["rps"] == 50.0 and r["error_rate"] == 0.0


def test_summarize_counts_errors_and_ignores_them_for_latency():
    samples = [mk(10.0), mk(10.0), mk(999.0, ok=False), mk(10.0)]
    r = lib.summarize(samples, duration=1.0)
    assert r["error_rate"] == 0.25 and r["p99"] == 10.0 and r["rps"] == 3.0


def test_summarize_empty():
    assert math.isnan(lib.summarize([])["p95"])


def test_repeat_calls_five_times_and_takes_median():
    calls = []

    def fn():
        calls.append(1)
        return {"v": len(calls)}
    r = lib.repeat(fn)
    assert len(calls) == 5 and r["v"]["median"] == 3 and r["v"]["min"] == 1 and r["v"]["max"] == 5
