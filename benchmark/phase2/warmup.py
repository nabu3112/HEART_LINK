"""Unrecorded warm-up: ~25 s of mixed traffic so the JVM (JIT), connection pool and caches are warm
before the first measured scenario. Without it the first scenario of a session looks slower than the rest.
Usage: python warmup.py [seconds=25]
"""
import sys
import lib

SECONDS = int(sys.argv[1]) if len(sys.argv) > 1 else 25
SWIPERS = list(range(20001, 25001))


async def worker(sess, rec, rng, i):
    kind = i % 4
    if kind == 0:
        await lib.call(sess, rec, "chat", "GET", f"/api/v1/matches/{1 + i % 100}/messages?limit=20", 30001 + i % 100)
    elif kind == 1:
        await lib.call(sess, rec, "reco", "GET", "/api/v1/recommendations?limit=20", rng.choice(SWIPERS))
    else:
        await lib.call(sess, rec, "swipe", "POST", "/api/v1/swipes", rng.choice(SWIPERS),
                       {"target_id": rng.randint(1, 20000), "action": rng.choice(["like", "pass"])},
                       ok=(201, 409, 429, 503))


if __name__ == "__main__":
    samples = lib.arun(lib.closed_loop(24, SECONDS, 0, worker))
    print("warm-up requests:", len(samples))
