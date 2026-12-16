"""Vẽ biểu đồ so sánh Phase 1 / Phase 2 từ 4 phiên Kaggle (A B B A).
Chạy: python benchmark/kaggle/make_charts.py benchmark/kaggle/results docs/results/charts   (cần pandas, matplotlib)"""
import sys, statistics as st
from pathlib import Path
import pandas as pd
import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
from matplotlib.ticker import FuncFormatter

root, out = Path(sys.argv[1]), Path(sys.argv[2])
out.mkdir(parents=True, exist_ok=True)
S = {"Phase 1": [root / "p1s1", root / "p1s2"], "Phase 2": [root / "p2s1", root / "p2s2"]}
COLOR = {"Phase 1": "#257de0", "Phase 2": "#f47230"}
INK, INK2, GRID = "#191919", "#666666", "#e6e6e6"
plt.rcParams.update({"font.family": "DejaVu Sans", "font.size": 10, "axes.edgecolor": INK2, "axes.labelcolor": INK2,
                     "xtick.color": INK2, "ytick.color": INK2, "axes.spines.top": False, "axes.spines.right": False,
                     "axes.titlesize": 12, "axes.titleweight": "bold", "axes.titlecolor": INK, "axes.titlelocation": "left"})
NOTE = "Nguồn: Kaggle CPU, 2 phiên mỗi bản (A B B A). Cột = trung vị 2 phiên, chấm = từng phiên."

def h(d, name): return pd.read_csv(next((d / "harness").iterdir()) / f"{name}.csv")
def summ(d): return pd.read_csv(d / "summary.csv")
def vals(fn): return {b: [fn(d) for d in ds] for b, ds in S.items()}
med = lambda v: float(st.median(v))
def fmt(v): return f"{v:,.0f}" if abs(v) >= 100 or v == int(v) else (f"{v:.1f}" if abs(v) >= 10 else f"{v:.2g}" if v else "0")

def bars(ax, groups, data, unit, title):
    """groups: tên nhóm; data[group] = {phase: [s1, s2]}"""
    w = 0.36
    for j, ph in enumerate(S):
        xs = [i + (j - 0.5) * w for i in range(len(groups))]
        ms = [med(data[g][ph]) for g in groups]
        ax.bar(xs, ms, w * 0.92, color=COLOR[ph], label=ph, zorder=2)
        for x, g, m in zip(xs, groups, ms):
            ax.scatter([x, x], data[g][ph], s=12, color=INK, zorder=3, linewidths=0)
            ax.text(x, max(data[g][ph] + [m]), fmt(m), ha="center", va="bottom", fontsize=9, color=INK)
    ax.set_xticks(range(len(groups)), groups)
    ax.set_ylabel(unit); ax.set_title(title)
    ax.grid(axis="y", color=GRID, zorder=0); ax.set_axisbelow(True)
    ax.yaxis.set_major_formatter(FuncFormatter(lambda v, _: f"{v:,.0f}" if v >= 10 or v == 0 else f"{v:g}"))
    ax.legend(frameon=False, loc="upper left", bbox_to_anchor=(0, 1.0), ncol=2)
    ax.margins(y=0.15)

def save(fig, name, note=NOTE):
    fig.text(0.01, 0.01, note, fontsize=8, color=INK2)
    fig.tight_layout(rect=(0, 0.04, 1, 1))
    fig.savefig(out / name, dpi=150, facecolor="white"); plt.close(fig)
    print("wrote", out / name)

# ---- R2: RPS gợi ý theo lịch sử quẹt
def s1(d, H, col):
    s = summ(d); return float(s[(s.scenario == "S1_reco_vs_history") & (s.level == H)][col].iloc[0])
levels = [0, 100, 1000, 5000, 10000, 20000]
fig, (a1, a2) = plt.subplots(1, 2, figsize=(11, 4.2))
for ph in S:
    ys = [vals(lambda d, H=H: s1(d, H, "rps"))[ph] for H in levels]
    a1.plot(range(len(levels)), [med(y) for y in ys], color=COLOR[ph], lw=2, marker="o", ms=6, label=ph)
    a1.fill_between(range(len(levels)), [min(y) for y in ys], [max(y) for y in ys], color=COLOR[ph], alpha=0.15, lw=0)
    a1.text(len(levels) - 1 + 0.08, med(ys[-1]), f"{ph}: {med(ys[-1]):,.0f}", color=INK, va="center", fontsize=9)
a1.set_xticks(range(len(levels)), [f"{H:,}" for H in levels]); a1.set_xlim(-0.2, len(levels) + 0.6)
a1.set_xlabel("số hồ sơ người dùng đã quẹt (H)"); a1.set_ylabel("request/giây")
a1.set_title("R2 · GET /recommendations theo lịch sử quẹt"); a1.grid(axis="y", color=GRID); a1.legend(frameon=False)
a1.yaxis.set_major_formatter(FuncFormatter(lambda v, _: f"{v:,.0f}"))
bars(a2, ["H = 0", "H = 20.000"], {f"H = {'0' if H == 0 else '20.000'}": vals(lambda d, H=H: s1(d, H, "db_exec_ms")) for H in (0, 20000)},
     "ms trong PostgreSQL (EXPLAIN ANALYZE)", "R2 · thời gian câu SQL gợi ý")
save(fig, "r2_goi_y_theo_lich_su.png", "Nguồn: Kaggle CPU, 2 phiên mỗi bản (A B B A). Đường = trung vị 2 phiên, dải mờ = khoảng 2 phiên; cột = trung vị, chấm = từng phiên.")

# ---- R1: hồ sơ hot
def r1(d, t, col="rps_median"): x = h(d, "r1_zipf"); return med(x[x.traffic == t][col])
fig, (a1, a2) = plt.subplots(1, 2, figsize=(11, 4.2))
bars(a1, ["đều", "zipf", "dồn 1 hồ sơ hot"], {t: vals(lambda d, k=k: r1(d, k)) for t, k in (("đều", "uniform"), ("zipf", "zipf"), ("dồn 1 hồ sơ hot", "hot"))},
     "lượt quẹt/giây", "R1 · thông lượng POST /swipes")
bars(a2, ["đều", "zipf", "dồn 1 hồ sơ hot"], {t: vals(lambda d, k=k: r1(d, k, "p95_median")) for t, k in (("đều", "uniform"), ("zipf", "zipf"), ("dồn 1 hồ sơ hot", "hot"))},
     "ms (p95)", "R1 · độ trễ p95 POST /swipes")
save(fig, "r1_ho_so_hot.png")

# ---- R3: đọc chat khi swipe dồn
def r3(d, col): return med(h(d, "r3_mixed")[col])
fig, (a1, a2) = plt.subplots(1, 2, figsize=(11, 4.2))
bars(a1, ["chat chạy một mình", "chat + swipe dồn dập"], {"chat chạy một mình": vals(lambda d: r3(d, "chat_alone_p95")), "chat + swipe dồn dập": vals(lambda d: r3(d, "chat_mixed_p95"))},
     "ms (p95)", "R3 · độ trễ p95 đọc chat")
bars(a2, ["đọc chat", "swipe"], {"đọc chat": vals(lambda d: r3(d, "chat_mixed_rps")), "swipe": vals(lambda d: r3(d, "swipe_rps"))},
     "request/giây", "R3 · thông lượng khi chạy cùng lúc")
save(fig, "r3_chat_khi_swipe_don.png")

# ---- R4: đẩy tin nhắn
def r4(d, col):
    x = h(d, "r4_chat")[col].dropna(); return float(x.median()) if len(x) else 0.0
fig, ax = plt.subplots(figsize=(6.5, 4.2))
bars(ax, ["tin nhắn nhận qua SSE (trên 50)"], {"tin nhắn nhận qua SSE (trên 50)": vals(lambda d: r4(d, "push_delivered"))}, "số tin", "R4 · tin nhắn được đẩy qua SSE")
p2d = med(vals(lambda d: r4(d, "push_delay_p50_ms"))["Phase 2"])
ax.text(0.18, 25, f"độ trễ p50\n{p2d:.1f} ms", ha="center", color=INK, fontsize=9)
ax.text(-0.18, 6, "Phase 1 không đẩy\ntin nhắn: phải polling", ha="center", color=INK, fontsize=9)
save(fig, "r4_day_tin_nhan.png")

# ---- R6: bot
def r6(d, col): x = h(d, "r6_bot"); return float(x[x.bot_clients == 16][col].median())
fig, (a1, a2) = plt.subplots(1, 2, figsize=(11, 4.2))
bars(a1, ["người dùng thường\n(không có bot)", "người dùng thường\n(có 16 bot)"],
     {"người dùng thường\n(không có bot)": vals(lambda d: r6(d, "normal_alone_rps")), "người dùng thường\n(có 16 bot)": vals(lambda d: r6(d, "normal_rps"))},
     "request/giây", "R6 · thông lượng của người dùng thường")
bars(a2, ["request của bot bị chặn (429)"], {"request của bot bị chặn (429)": vals(lambda d: 100 * r6(d, "bot_429_share"))}, "% request", "R6 · tỉ lệ request của bot bị chặn")
a2.set_ylim(0, 115)
save(fig, "r6_bot.png")

# ---- A7: mất sự kiện SSE
def s5(d, C): s = pd.read_csv(d / "s5_sse.csv"); return float(s[s.connections == C]["events_lost"].iloc[0])
fig, ax = plt.subplots(figsize=(7.5, 4.2))
bars(ax, ["100 kết nối", "1.000 kết nối", "3.000 kết nối"], {f"{c:,} kết nối".replace(",", "."): vals(lambda d, c=c: s5(d, c)) for c in (100, 1000, 3000)},
     "số sự kiện bị mất", "A7 · sự kiện SSE bị mất")
save(fig, "a7_su_kien_sse_bi_mat.png")

# ---- Tải hỗn hợp
def mixed(d, ep, col): x = h(d, "mixed_final"); return float(x[x.endpoint == ep][col].iloc[0])
eps = [("đọc chat", "chat_read"), ("gợi ý", "reco"), ("quẹt", "swipe")]
fig, (a1, a2) = plt.subplots(1, 2, figsize=(11, 4.2))
bars(a1, [e for e, _ in eps], {e: vals(lambda d, k=k: mixed(d, k, "rps")) for e, k in eps}, "request/giây", "Tải hỗn hợp · thông lượng")
bars(a2, [e for e, _ in eps], {e: vals(lambda d, k=k: mixed(d, k, "p95")) for e, k in eps}, "ms (p95)", "Tải hỗn hợp · độ trễ p95")
save(fig, "tai_hon_hop.png")

# ---- Tổng quan: hệ số cải thiện (>1 = Phase 2 tốt hơn)
def s2(d, c, col): s = summ(d); return float(s[(s.scenario == "S2_swipe_uniform") & (s.level == c)][col].iloc[0])
items = [  # (nhãn, hàm, cao hơn là tốt?)
    ("R2 gợi ý RPS, H=20.000", lambda d: s1(d, 20000, "rps"), True),
    ("R2 gợi ý RPS, H=0", lambda d: s1(d, 0, "rps"), True),
    ("R1 swipe RPS, hồ sơ hot", lambda d: r1(d, "hot"), True),
    ("R1 swipe p95, hồ sơ hot", lambda d: r1(d, "hot", "p95_median"), False),
    ("R1 swipe RPS, phân bố đều", lambda d: r1(d, "uniform"), True),
    ("R3 chat p95 khi swipe dồn", lambda d: r3(d, "chat_mixed_p95"), False),
    ("R6 RPS người thường khi có bot", lambda d: r6(d, "normal_rps"), True),
    ("Hỗn hợp: đọc chat RPS", lambda d: mixed(d, "chat_read", "rps"), True),
    ("Hỗn hợp: gợi ý RPS", lambda d: mixed(d, "reco", "rps"), True),
    ("Hỗn hợp: swipe RPS", lambda d: mixed(d, "swipe", "rps"), True),
    ("S2 swipe RPS, 64 client", lambda d: s2(d, 64, "rps"), True),
]
rows = []
for lab, fn, up in items:
    v = vals(fn); a, b = med(v["Phase 1"]), med(v["Phase 2"])
    rows.append((lab, b / a if up else a / b))
rows.sort(key=lambda r: r[1])
fig, ax = plt.subplots(figsize=(9, 5.2))
ys = range(len(rows))
ax.axvline(1, color=INK2, lw=1)
for y, (lab, f) in zip(ys, rows):
    ax.plot([1, f], [y, y], color="#9dc8f7", lw=2, zorder=1)
    ax.scatter([f], [y], s=48, color=COLOR["Phase 1"], zorder=2, edgecolors="white", linewidths=1.5)
    ax.text(f * (1.06 if f >= 1 else 0.94), y, f"×{f:.2f}", va="center", ha="left" if f >= 1 else "right", fontsize=9, color=INK)
ax.set_xscale("log"); ax.set_xlim(0.4, 6)
from matplotlib.ticker import NullFormatter, NullLocator
ax.xaxis.set_minor_locator(NullLocator()); ax.xaxis.set_minor_formatter(NullFormatter())
ax.set_xticks([0.5, 1, 2, 4], ["×0.5", "×1", "×2", "×4"])
ax.set_yticks(list(ys), [r[0] for r in rows])
ax.text(0.97, len(rows) - 0.2, "Phase 2 kém hơn ←", ha="right", color=INK2, fontsize=9)
ax.text(1.03, len(rows) - 0.2, "→ Phase 2 tốt hơn", ha="left", color=INK2, fontsize=9)
ax.set_ylim(-0.7, len(rows) + 0.3)
ax.grid(axis="x", color=GRID); ax.set_axisbelow(True)
ax.set_title("Tổng quan · hệ số cải thiện của Phase 2")
save(fig, "tong_quan_he_so.png", "Kaggle CPU, trung vị 2 phiên mỗi bản. Thông lượng: Phase 2 / Phase 1; độ trễ p95: Phase 1 / Phase 2. Lớn hơn 1 là Phase 2 tốt hơn.")
