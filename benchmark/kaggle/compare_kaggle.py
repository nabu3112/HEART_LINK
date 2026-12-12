"""Compare the 4 Kaggle sessions (A B B A). Usage: python compare_kaggle.py <dir with p1s1 p1s2 p2s1 p2s2>"""
import sys, json, statistics as st
from pathlib import Path
import pandas as pd
root = Path(sys.argv[1])
S = {"phase1": [root/"p1s1", root/"p1s2"], "phase2": [root/"p2s1", root/"p2s2"]}
def h(d, name):
    lab = [p for p in (d/"harness").iterdir()][0]
    return pd.read_csv(lab/f"{name}.csv")
def summ(d): return pd.read_csv(d/"summary.csv")
rows = []
def add(label, fn, fmt="{:.1f}", better="high"):
    vals = {}
    for b, ds in S.items():
        vals[b] = [fn(d) for d in ds]
    rows.append((label, vals, fmt, better))
def med(x): return float(st.median(x))
# S1 (notebook) -------------------------------------------------------------
def s1(d, H, col):
    s = summ(d); r = s[(s.scenario=="S1_reco_vs_history") & (s.level==H)]; return float(r[col].iloc[0])
add("S1 RPS H=0 (notebook)", lambda d: s1(d,0,"rps"))
add("S1 RPS H=20000", lambda d: s1(d,20000,"rps"))
add("S1 RPS(H=20000)/RPS(H=0)", lambda d: s1(d,20000,"rps")/s1(d,0,"rps"), "{:.2f}")
add("S1 SQL ms H=20000 (EXPLAIN)", lambda d: s1(d,20000,"db_exec_ms"), "{:.2f}", "low")
add("S1 p95 ms H=20000", lambda d: s1(d,20000,"p95_ms"), "{:.1f}", "low")
# S2
def s2(d, c):
    s = summ(d); r = s[(s.scenario=="S2_swipe_uniform") & (s.level==c)]; return float(r.rps.iloc[0])
for c in (1,16,64): add(f"S2 swipe RPS @{c} clients", lambda d,c=c: s2(d,c))
def s2p(d, c):
    s = summ(d); r = s[(s.scenario=="S2_swipe_uniform") & (s.level==c)]; return float(r.p95_ms.iloc[0])
add("S2 swipe p95 ms @64", lambda d: s2p(d,64), "{:.1f}", "low")
# S4 hot
def s4(d, w, tag, col):
    s = summ(d); r = s[(s.scenario==w) & (s.tag==tag)]; return float(r[col].iloc[0])
add("S4 zipf hot RPS", lambda d: s4(d,"S4_zipf","hot","rps"))
add("S4 zipf hot p95 ms", lambda d: s4(d,"S4_zipf","hot","p95_ms"), "{:.1f}", "low")
# S6
def s6(d, c, name, col):
    s = summ(d); r = s[(s.scenario=="S6_mixed_sessions") & (s.level==c) & (s.name==name)]; return float(r[col].iloc[0])
add("S6 @64 GET /recommendations p95 ms", lambda d: s6(d,64,"GET /recommendations","p95_ms"), "{:.1f}", "low")
add("S6 @64 swipe RPS", lambda d: s6(d,64,"POST /swipes","rps"))
add("S6 @64 swipe p95 ms", lambda d: s6(d,64,"POST /swipes","p95_ms"), "{:.1f}", "low")
# S7
def s7(d, sc, col):
    s = summ(d); r = s[s.scenario==sc]; return float(r[col].iloc[0])
add("S7a chat send spread RPS", lambda d: s7(d,"S7a_send_spread","rps"))
add("S7b chat send hot match RPS", lambda d: s7(d,"S7b_send_hot_match","rps"))
add("S7b chat hot match p95 ms", lambda d: s7(d,"S7b_send_hot_match","p95_ms"), "{:.1f}", "low")
# S5
def s5(d, C, col):
    s = pd.read_csv(d/"s5_sse.csv"); return float(s[s.connections==C][col].iloc[0])
add("S5 SSE events lost @3000 (of 200)", lambda d: s5(d,3000,"events_lost"), "{:.0f}", "low")
# harness
def r1(d, t, col="rps_median"): x = h(d,"r1_zipf"); return med(x[x.traffic==t][col])
add("R1 uniform RPS", lambda d: r1(d,"uniform"))
add("R1 hot RPS", lambda d: r1(d,"hot"))
add("R1 hot/uniform ratio", lambda d: r1(d,"hot")/r1(d,"uniform"), "{:.2f}")
add("R1 hot p95 ms", lambda d: r1(d,"hot","p95_median"), "{:.1f}", "low")
def r2(d, H, col): x = h(d,"r2_recommendations"); return med(x[x.H==H][col])
add("R2 RPS H=0", lambda d: r2(d,0,"rps_median"))
add("R2 RPS H=20000", lambda d: r2(d,20000,"rps_median"))
add("R2 RPS(H=20000)/RPS(H=0)", lambda d: r2(d,20000,"rps_median")/r2(d,0,"rps_median"), "{:.2f}")
add("R2 SQL ms H=20000", lambda d: r2(d,20000,"sql_ms_median"), "{:.2f}", "low")
def r3(d, col): return med(h(d,"r3_mixed")[col])
add("R3 chat p95 ms alone", lambda d: r3(d,"chat_alone_p95"), "{:.1f}", "low")
add("R3 chat p95 ms with swipes", lambda d: r3(d,"chat_mixed_p95"), "{:.1f}", "low")
add("R3 chat p95 with/alone", lambda d: r3(d,"chat_mixed_p95")/r3(d,"chat_alone_p95"), "{:.1f}", "low")
add("R3 chat RPS with swipes", lambda d: r3(d,"chat_mixed_rps"))
add("R3 swipe RPS", lambda d: r3(d,"swipe_rps"))
add("R3 swipe p95 ms", lambda d: r3(d,"swipe_p95"), "{:.1f}", "low")
def r4(d, col):
    x = h(d,"r4_chat")[col].dropna(); return float(x.median()) if len(x) else float("nan")
add("R4 push delay p50 ms", lambda d: r4(d,"push_delay_p50_ms"), "{:.1f}", "low")
add("R4 push delivered (of 50)", lambda d: r4(d,"push_delivered"), "{:.0f}")
def mixed(d, ep, col): x = h(d,"mixed_final"); return float(x[x.endpoint==ep][col].iloc[0])
add("Mixed chat_read RPS", lambda d: mixed(d,"chat_read","rps"))
add("Mixed chat_read p95 ms", lambda d: mixed(d,"chat_read","p95"), "{:.1f}", "low")
add("Mixed reco RPS", lambda d: mixed(d,"reco","rps"))
add("Mixed swipe RPS", lambda d: mixed(d,"swipe","rps"))
add("Mixed swipe p95 ms", lambda d: mixed(d,"swipe","p95"), "{:.1f}", "low")
def r6(d, n, col): x = h(d,"r6_bot"); return float(x[x.bot_clients==n][col].median())
add("R6 bot 429 share @16", lambda d: r6(d,16,"bot_429_share"), "{:.3f}")
add("R6 normal 429 share @16", lambda d: r6(d,16,"normal_429_share"), "{:.3f}", "low")
add("R6 normal p95 ratio @16 (with bot/alone)", lambda d: r6(d,16,"normal_p95_ratio"), "{:.2f}", "low")
add("R6 normal RPS with bot @16", lambda d: r6(d,16,"normal_rps"))
add("R6 normal alone RPS @16", lambda d: r6(d,16,"normal_alone_rps"))
add("R6 normal alone p95 ms @16", lambda d: r6(d,16,"normal_alone_p95"), "{:.1f}", "low")
# render
def rng(v, f): return f"{f.format(min(v))}–{f.format(max(v))}" if min(v)!=max(v) else f.format(v[0])
out = ["| Chỉ số | Phase 1 (s1; s2) | Phase 2 (s1; s2) | Phase 2 / Phase 1 | Khoảng chồng nhau? |", "|---|---|---|---|---|"]
for label, vals, fmt, better in rows:
    p1, p2 = vals["phase1"], vals["phase2"]
    m1, m2 = med(p1), med(p2)
    ratio = (m2/m1) if m1 else float("nan")
    overlap = not (max(p1) < min(p2) or max(p2) < min(p1))
    out.append(f"| {label} | {fmt.format(p1[0])}; {fmt.format(p1[1])} | {fmt.format(p2[0])}; {fmt.format(p2[1])} | {ratio:.2f} | {'có' if overlap else 'KHÔNG'} |")
print("\n".join(out))
