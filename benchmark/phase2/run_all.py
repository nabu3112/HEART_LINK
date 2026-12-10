"""Run the benchmark scenarios against the build that is listening on HL_BASE and keep the CSVs per session.

Usage:
    python run_all.py <label> [--only core|r6|all] [--duration 30]

<label> names one session, e.g. phase1-s1, phase2-s1, phase2-s2, phase1-s2 (the order A B B A, see
docs/experiments/DESIGN.md). Results go to results/<label>/*.csv and results/<label>/meta-<only>.json.

core = R1, R2, R3, R4, mixed. Start the app with rate limiting OFF for these on Phase 2
(--app.ratelimit.enabled=false) so that 429 responses do not hide the effect being measured.
r6   = R6 (bot). Start the Phase 2 app with rate limiting ON (the default). Phase 1 has no limiter.
A warm-up (not recorded) runs first. Every scenario is preceded by seed.py, so each one starts from the same data.
"""
import argparse
import json
import os
import platform
import subprocess
import sys
import time
import urllib.request
from pathlib import Path

HERE = Path(__file__).parent
RESULTS = HERE / "results"
BASE = os.environ.get("HL_BASE", "http://localhost:8080")

# (csv name written by the script, script file, extra arguments before the duration)
CORE = [
    ("r1_zipf", "s_r1_zipf.py", []),
    ("r2_recommendations", "s_r2_recommendations.py", []),
    ("r3_mixed", "s_r3_mixed.py", []),
    ("r4_chat", "s_r4_chat.py", ["200"]),
    ("mixed_final", "s_mixed_final.py", []),
]
R6 = [("r6_bot", "s_r6_bot.py", [])]


def server_answers():
    try:
        urllib.request.urlopen(BASE + "/v3/api-docs", timeout=5)
        return True
    except urllib.error.HTTPError:
        return True          # the server answered, whatever the status
    except Exception:
        return False


def run(cmd, env=None):
    print("$", " ".join(cmd), flush=True)
    return subprocess.run(cmd, cwd=HERE, env=env).returncode


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("label")
    ap.add_argument("--only", choices=["core", "r6", "all"], default="all")
    ap.add_argument("--duration", type=int, default=30)
    a = ap.parse_args()

    if not server_answers():
        sys.exit(f"nothing answers at {BASE}: start the application first")
    out = RESULTS / a.label
    out.mkdir(parents=True, exist_ok=True)
    scenarios = (CORE if a.only in ("core", "all") else []) + (R6 if a.only in ("r6", "all") else [])
    env = dict(os.environ)
    env["HL_RESULTS"] = str(out)        # the scripts write their CSV straight into the session folder
    if a.label.startswith("phase1"):
        env["HL_SKIP_PUSH"] = "1"       # Phase 1 has no message.created push

    failed = []
    started = time.time()
    if run([sys.executable, "seed.py"], env) != 0 or run([sys.executable, "warmup.py"], env) != 0:
        sys.exit("seed or warm-up failed: is the benchmark database up and the application running?")
    for name, script, extra in scenarios:
        if run([sys.executable, "seed.py"], env) != 0:
            sys.exit("seed.py failed: is the benchmark database up?")
        (out / f"{name}.csv").unlink(missing_ok=True)
        # s_r4_chat takes: users seconds; the others take: seconds
        rc = run([sys.executable, script, *extra, str(a.duration)], env)
        if rc != 0 or not (out / f"{name}.csv").exists():
            failed.append(name)
    meta = dict(label=a.label, base=BASE, only=a.only, duration=a.duration, failed=failed,
                minutes=round((time.time() - started) / 60, 1), python=platform.python_version(),
                machine=platform.platform(), finished=time.strftime("%Y-%m-%d %H:%M:%S"))
    (out / f"meta-{a.only}.json").write_text(json.dumps(meta, indent=2), encoding="utf-8")
    print("done:", json.dumps(meta))
    if failed:
        sys.exit("failed scenarios: " + ", ".join(failed))


if __name__ == "__main__":
    main()
