"""Compare Phase 1 and Phase 2 sessions collected by run_all.py and print a Markdown report.

Usage: python compare.py [results_dir]          (default: ./results)
Sessions are the sub-directories named <build>-s<N>, e.g. phase1-s1, phase2-s1, phase2-s2, phase1-s2.
Per build: the value of a metric is the median over its sessions; min-max across sessions is shown too.
The pass/fail rules at the end are the acceptance criteria of docs/experiments/DESIGN.md (section 5).
"""
import csv
import re
import statistics
import sys
from pathlib import Path


def rows(path):
    if not path.exists():
        return []
    with open(path, newline="", encoding="utf-8") as f:
        return list(csv.DictReader(f))


def num(x):
    try:
        v = float(x)
    except (TypeError, ValueError):
        return None
    return None if v != v else v


def med(rs, key):
    vals = [num(r.get(key)) for r in rs]
    vals = [v for v in vals if v is not None]
    return statistics.median(vals) if vals else None


def pick(rs, col, val):
    return [r for r in rs if r.get(col) == str(val)]


def session_metrics(d):
    """All metrics of one session directory (a dict name -> number or None)."""
    m = {}
    r1 = rows(d / "r1_zipf.csv")
    if r1:
        u, z, h = (pick(r1, "traffic", t) for t in ("uniform", "zipf", "hot"))
        m["R1 RPS uniform"], m["R1 RPS zipf"], m["R1 RPS hot"] = (med(x, "rps_median") for x in (u, z, h))
        m["R1 p95 hot (ms)"] = med(h, "p95_median")
        if m["R1 RPS uniform"] and m["R1 RPS zipf"]:
            m["R1 zipf/uniform"] = m["R1 RPS zipf"] / m["R1 RPS uniform"]
        if m["R1 RPS uniform"] and m["R1 RPS hot"]:
            m["R1 hot/uniform"] = m["R1 RPS hot"] / m["R1 RPS uniform"]
    r2 = rows(d / "r2_recommendations.csv")
    if r2:
        lo, hi = pick(r2, "H", 0), pick(r2, "H", 20000)
        m["R2 RPS H=0"], m["R2 RPS H=20000"] = med(lo, "rps_median"), med(hi, "rps_median")
        m["R2 p95 H=20000 (ms)"] = med(hi, "p95_median")
        m["R2 SQL H=20000 (ms)"] = med(hi, "sql_ms_median")
        if m["R2 RPS H=0"] and m["R2 RPS H=20000"]:
            m["R2 RPS H=20000 / H=0"] = m["R2 RPS H=20000"] / m["R2 RPS H=0"]
    r3 = rows(d / "r3_mixed.csv")
    if r3:
        m["R3 chat p95 alone (ms)"] = med(r3, "chat_alone_p95")
        m["R3 chat p95 with swipes (ms)"] = med(r3, "chat_mixed_p95")
        m["R3 swipe p95 (ms)"] = med(r3, "swipe_p95")
        m["R3 swipe RPS"] = med(r3, "swipe_rps")
        if m["R3 chat p95 alone (ms)"] and m["R3 chat p95 with swipes (ms)"]:
            m["R3 chat p95 with / alone"] = m["R3 chat p95 with swipes (ms)"] / m["R3 chat p95 alone (ms)"]
    r4 = rows(d / "r4_chat.csv")
    if r4:
        m["R4 polling req/s (200 users)"] = med(r4, "poll_req_per_s")
        m["R4 push delay p50 (ms)"] = med(r4, "push_delay_p50_ms")
        m["R4 push delay p95 (ms)"] = med(r4, "push_delay_p95_ms")
    r6 = rows(d / "r6_bot.csv")
    for lvl in (4, 16):
        rr = pick(r6, "bot_clients", lvl) if r6 and "bot_clients" in r6[0] else (r6 if lvl == 4 else [])
        if not rr:
            continue
        t = f"R6[{lvl} bot clients] "
        m[t + "bot 429 share"] = med(rr, "bot_429_share")
        m[t + "normal 429 share"] = med(rr, "normal_429_share")
        m[t + "normal p95 with bot (ms)"] = med(rr, "normal_p95")
        m[t + "normal RPS with bot"] = med(rr, "normal_rps")
        m[t + "normal p95 alone (ms)"] = med(rr, "normal_alone_p95")
        m[t + "normal RPS alone"] = med(rr, "normal_alone_rps")
        m[t + "normal p95 with / alone"] = med(rr, "normal_p95_ratio")
        if m[t + "normal RPS with bot"] and m[t + "normal RPS alone"]:
            m[t + "normal RPS with / alone"] = m[t + "normal RPS with bot"] / m[t + "normal RPS alone"]
    mx = rows(d / "mixed_final.csv")
    for ep in ("chat_read", "reco", "swipe"):
        e = pick(mx, "endpoint", ep)
        if e:
            m[f"Mixed {ep} p95 (ms)"] = med(e, "p95")
            m[f"Mixed {ep} RPS"] = med(e, "rps")
    return m


def collect(root):
    builds = {}
    for d in sorted(p for p in root.iterdir() if p.is_dir()):
        mt = re.fullmatch(r"(.+)-s\d+", d.name)
        if mt:
            builds.setdefault(mt.group(1), []).append(session_metrics(d))
    return builds


def agg(sessions, key):
    vals = [s[key] for s in sessions if s.get(key) is not None]
    if not vals:
        return None
    return dict(med=statistics.median(vals), lo=min(vals), hi=max(vals), n=len(vals))


def fmt(a):
    if a is None:
        return "n/a"
    f = (lambda v: f"{v:.3g}") if abs(a["med"]) < 1000 else (lambda v: f"{v:,.0f}")
    s = f(a["med"])
    return s + (f" ({f(a['lo'])}-{f(a['hi'])})" if a["n"] > 1 else "")


def overlap(a, b):
    return not (a["hi"] < b["lo"] or b["hi"] < a["lo"])


def verdict(ok):
    return "n/a (thiếu số liệu)" if ok is None else ("ĐẠT" if ok else "KHÔNG ĐẠT")


def main():
    root = Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).parent / "results"
    builds = collect(root)
    if "phase2" not in builds:
        sys.exit("no phase2-s<N> sessions found in " + str(root))
    p1, p2 = builds.get("phase1", []), builds["phase2"]
    keys = []
    for s in p1 + p2:
        keys += [k for k in s if k not in keys]

    print("# So sánh Phase 1 và Phase 2 (cùng máy, cùng dữ liệu, cùng script)\n")
    print(f"Phase 1: {len(p1)} phiên; Phase 2: {len(p2)} phiên. Ô có dạng `median (min-max giữa các phiên)`.\n")
    print("| Chỉ số | Phase 1 | Phase 2 | Phase 2 / Phase 1 | Khoảng dao động chồng nhau? |")
    print("|---|---|---|---|---|")
    for k in keys:
        a, b = agg(p1, k), agg(p2, k)
        ratio = f"{b['med'] / a['med']:.3g}" if a and b and a["med"] else "n/a"
        ov = "n/a" if not (a and b) else ("có" if overlap(a, b) else "không")
        print(f"| {k} | {fmt(a)} | {fmt(b)} | {ratio} | {ov} |")

    def v(build, key):
        a = agg(build, key)
        return a["med"] if a else None

    def both(f):
        try:
            return f()
        except TypeError:
            return None

    print("\n## Kiểm tra tiêu chí chấp nhận (docs/experiments/DESIGN.md, mục 5)\n")
    print("| Giả thuyết | Tiêu chí | Kết quả |")
    print("|---|---|---|")
    checks = [
        ("H1 (R1)", "Phase 2: RPS một hồ sơ hot >= 0,8 x RPS đều, và tỷ lệ này cao hơn Phase 1",
         both(lambda: v(p2, "R1 hot/uniform") >= 0.8 and v(p2, "R1 hot/uniform") > v(p1, "R1 hot/uniform"))),
        ("H2 (R2)", "Phase 2 giữ được >= 0,5 RPS khi H=20.000 so với H=0 và hơn Phase 1; SQL(H=20.000) nhỏ hơn Phase 1",
         both(lambda: v(p2, "R2 RPS H=20000 / H=0") >= 0.5 and v(p2, "R2 RPS H=20000 / H=0") > v(p1, "R2 RPS H=20000 / H=0")
              and v(p2, "R2 SQL H=20000 (ms)") < v(p1, "R2 SQL H=20000 (ms)"))),
        ("H3 (R3)", "p95 chat khi có swipe nóng tăng <= 3 lần so với chạy một mình, và ít hơn Phase 1",
         both(lambda: v(p2, "R3 chat p95 with / alone") <= 3 and v(p2, "R3 chat p95 with / alone") < v(p1, "R3 chat p95 with / alone"))),
        ("H4 (R4)", "Phase 2: p95 độ trễ push <= 100 ms (Phase 1 chờ tới 2.000 ms)",
         both(lambda: v(p2, "R4 push delay p95 (ms)") <= 100)),
        ("H5 (R6)", "Phase 2: bot 16 kết nối bị 429 >= 95%, người dùng thường bị 429 <= 1% ở cả hai mức bot; Phase 1: bot không bị chặn (< 5%)",
         both(lambda: v(p2, "R6[16 bot clients] bot 429 share") >= 0.95
              and v(p2, "R6[4 bot clients] normal 429 share") <= 0.01 and v(p2, "R6[16 bot clients] normal 429 share") <= 0.01
              and (v(p1, "R6[16 bot clients] bot 429 share") is None or v(p1, "R6[16 bot clients] bot 429 share") < 0.05))),
    ]
    for name, rule, ok in checks:
        print(f"| {name} | {rule} | {verdict(ok)} |")


if __name__ == "__main__":
    main()
