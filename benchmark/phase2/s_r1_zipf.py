"""R1: swipe throughput when traffic is skewed (Zipf): a few popular profiles receive most swipes.

Phase 1 baseline: 1.299 RPS (uniform) -> 1.119 RPS (Zipf) with 6 backends waiting on locks;
local report: 1.035 vs 297 RPS at 24 clients on one hot profile (traffic "hot").
Usage: python s_r1_zipf.py [duration_seconds]   (needs users 1..20000 and swiper accounts 20001..25000)
"""
import sys
import lib

DURATION = int(sys.argv[1]) if len(sys.argv) > 1 else 30
SWIPERS = list(range(20001, 25001))
N_TARGETS = 20000


def zipf_target(rng, s=1.2):
    """Rank r gets weight 1/r^s; inverse-CDF by rejection on a small head, uniform tail."""
    if rng.random() < 0.6:                       # 60% of swipes go to the 10 most popular profiles
        return 1 + min(int(rng.paretovariate(s)) - 1, 9)
    return rng.randint(1, N_TARGETS)


HOT_TARGET = 1       # "hot": every swipe goes to one profile, as in the Phase 1 local report (24 clients)


def make_worker(mode):
    async def worker(sess, rec, rng, i):
        uid = rng.choice(SWIPERS)
        target = {"uniform": lambda: rng.randint(1, N_TARGETS), "zipf": lambda: zipf_target(rng),
                  "hot": lambda: HOT_TARGET}[mode]()
        await lib.call(sess, rec, "swipe", "POST", "/api/v1/swipes", uid,
                       {"target_id": target, "action": rng.choice(["like", "pass"])}, ok=(201, 409))
    return worker


if __name__ == "__main__":
    rows = []
    for name in ("uniform", "zipf", "hot"):
        res = lib.repeat(lambda: lib.summarize(lib.arun(lib.closed_loop(24, DURATION, 5, make_worker(name))), DURATION), 5)
        rows.append({"traffic": name, **{k + "_median": round(res[k]["median"], 3) for k in ("rps", "p50", "p95", "p99")}})
        print(rows[-1])
    lib.save_csv("r1_zipf", rows)
