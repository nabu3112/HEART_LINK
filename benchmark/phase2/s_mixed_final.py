"""Final regression: the mixed workload of Phase 1 (chat reads + swipes on a hot profile + recommendations).

Run once against Phase 1 (git tag phase1) and once against the improved build, then compare the CSV files.
Usage: python s_mixed_final.py [duration_seconds]
"""
import sys
import lib

DURATION = int(sys.argv[1]) if len(sys.argv) > 1 else 30
SWIPERS = list(range(20001, 25001))
CHATTERS = [(30001 + i, 1 + i) for i in range(100)]


async def worker(sess, rec, rng, i):
    kind = i % 7
    if kind < 1:
        uid, match_id = rng.choice(CHATTERS)
        await lib.call(sess, rec, "chat_read", "GET", f"/api/v1/matches/{match_id}/messages?limit=20", uid)
    elif kind < 2:
        await lib.call(sess, rec, "reco", "GET", "/api/v1/recommendations?limit=20", rng.choice(SWIPERS))
    else:
        target = 1 if rng.random() < 0.5 else rng.randint(1, 20000)
        await lib.call(sess, rec, "swipe", "POST", "/api/v1/swipes", rng.choice(SWIPERS),
                       {"target_id": target, "action": rng.choice(["like", "pass"])}, ok=(201, 409, 429, 503))


if __name__ == "__main__":
    samples = lib.arun(lib.closed_loop(56, DURATION, 5, worker))
    rows = []
    for name in ("chat_read", "reco", "swipe"):
        part = [s for s in samples if s.name == name]
        if part:
            r = lib.summarize(part, DURATION)
            rows.append({"endpoint": name, **{k: round(r[k], 3) for k in ("rps", "p50", "p95", "p99")}})
            print(rows[-1])
    lib.save_csv("mixed_final", rows)
