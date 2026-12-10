"""R4: cost of waiting for a new chat message, polling (Phase 1) vs SSE push.

Phase 1 baseline: 1.000 users polling every 2 s = ~499 req/s and ~0.78 CPU core, and a message waits up to 2 s.
Part A (polling): N users GET /matches/{id}/messages?limit=20 every 2 s; reports req/s.
Part B (push): N users hold /notifications/stream open, a partner posts; reports the delay from POST to
the message.created event.
Usage: python s_r4_chat.py [users=200] [seconds=30]
"""
import asyncio
import sys
import time

import aiohttp
import lib

N = int(sys.argv[1]) if len(sys.argv) > 1 else 200
DURATION = int(sys.argv[2]) if len(sys.argv) > 2 else 30
PAIRS = [(30001 + i, 1 + i) for i in range(N)]       # (user_id, match_id); the partner of uid is uid + 10000


async def polling():
    async def worker(sess, rec, rng, i):
        uid, match_id = PAIRS[i % len(PAIRS)]
        await lib.call(sess, rec, "poll", "GET", f"/api/v1/matches/{match_id}/messages?limit=20", uid)
        await asyncio.sleep(2.0)
    samples = await lib.closed_loop(N, DURATION, 3, worker)
    return len(samples) / DURATION


async def push():
    delays = []
    async with aiohttp.ClientSession(connector=aiohttp.TCPConnector(limit=0),
                                     timeout=aiohttp.ClientTimeout(total=None)) as sess:
        got = {}

        async def listener(uid):
            async with sess.get(lib.BASE + "/api/v1/notifications/stream",
                                headers={"Authorization": "Bearer " + lib.token(uid)}) as r:
                async for line in r.content:
                    if line.startswith(b"event:") and b"message.created" in line:   # Spring writes "event:name" (no space)
                        got[uid] = time.perf_counter()
                        return

        tasks = [asyncio.create_task(listener(uid)) for uid, _ in PAIRS]
        await asyncio.sleep(2)
        rec = []
        for uid, match_id in PAIRS[:50]:
            t0 = time.perf_counter()
            await lib.call(sess, rec, "send", "POST", f"/api/v1/matches/{match_id}/messages", uid + 10000,
                           {"content": "ping"}, ok=(200, 201))
            for _ in range(200):
                if uid in got:
                    delays.append((got[uid] - t0) * 1000.0)
                    break
                await asyncio.sleep(0.01)
        for t in tasks:
            t.cancel()
    delays.sort()
    return delays


if __name__ == "__main__":
    import os
    rps = asyncio.run(polling())
    # Phase 1 has no message.created push: set HL_SKIP_PUSH=1 to measure polling only.
    delays = [] if os.environ.get("HL_SKIP_PUSH") == "1" else asyncio.run(push())
    row = {"users": N, "poll_req_per_s": round(rps, 1),
           "push_delay_p50_ms": round(lib.percentile(delays, 50), 1) if delays else None,
           "push_delay_p95_ms": round(lib.percentile(delays, 95), 1) if delays else None,
           "push_delivered": len(delays)}
    print(row)
    lib.save_csv("r4_chat", [row])
