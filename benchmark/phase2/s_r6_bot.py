"""R6: a bot with a valid token vs. normal users.

1. bot: one account swipes as fast as it can (expect most requests to get 429 once its bucket is empty).
2. normal: 5.000 accounts at the Phase 1 rate (expect zero 429, i.e. no false positives).
Normal users are measured twice per run: alone, and at the same time as the bot (the protection effect).
The bot runs with 4 and with 16 client connections (column bot_clients).
Usage: python s_r6_bot.py [duration_seconds]
For the Redis-outage case stop the redis container halfway and check that swipes keep succeeding.
"""
import sys
import lib

DURATION = int(sys.argv[1]) if len(sys.argv) > 1 else 30
BOT = 40001
NORMAL = list(range(20001, 25001))


async def bot_worker(sess, rec, rng, i):
    await lib.call(sess, rec, "bot", "POST", "/api/v1/swipes", BOT,
                   {"target_id": rng.randint(1, 20000), "action": "pass"}, ok=(201, 409, 429))


async def normal_worker(sess, rec, rng, i):
    await lib.call(sess, rec, "normal", "POST", "/api/v1/swipes", rng.choice(NORMAL),
                   {"target_id": rng.randint(1, 20000), "action": rng.choice(["like", "pass"])}, ok=(201, 409, 429))


def run_once(bot_clients):
    """Normal users alone, then normal users WHILE the bot runs (same time), so the effect of the bot on them is measured."""
    import asyncio
    alone = lib.arun(lib.closed_loop(16, DURATION, 5, normal_worker))

    async def together():
        return await asyncio.gather(lib.closed_loop(bot_clients, DURATION, 5, bot_worker),
                                    lib.closed_loop(16, DURATION, 5, normal_worker))
    bot, normal = lib.arun(together())
    share = lambda xs: sum(1 for s in xs if s.status == 429) / max(1, len(xs))  # noqa: E731
    ok = lambda xs: [s for s in xs if s.status in (201, 409)]  # noqa: E731
    alone_stats = lib.summarize(ok(alone), DURATION)
    with_bot = lib.summarize(ok(normal), DURATION)
    return dict(bot_clients=bot_clients, bot_429_share=share(bot), bot_rps=len(bot) / DURATION,
                normal_429_share=share(normal), normal_rps=len(normal) / DURATION, normal_p95=with_bot["p95"],
                normal_alone_rps=len(alone) / DURATION, normal_alone_p95=alone_stats["p95"],
                normal_p95_ratio=with_bot["p95"] / alone_stats["p95"])


BOT_LEVELS = (4, 16)      # a modest bot and an aggressive one (many connections)

if __name__ == "__main__":
    all_runs = []
    for n in BOT_LEVELS:
        result = lib.repeat(lambda n=n: run_once(n), 5)
        all_runs += result["_runs"]
        print(f"--- bot with {n} clients")
        for k, v in result.items():
            if k not in ("_runs", "bot_clients"):
                print(f"{k}: median={v['median']:.3f} min={v['min']:.3f} max={v['max']:.3f}")
    lib.save_csv("r6_bot", all_runs)
