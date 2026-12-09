"""R3: p95 of chat reads while 48 clients hammer swipes on one hot profile.

Setup (see README): seeded database with users and 999 active matches with messages.
Compares chat reads alone against chat reads + swipe load. Phase 1 baseline: p95 4.88 ms -> 167.78 ms.
Usage: python s_r3_mixed.py [duration_seconds]
"""
import sys
import lib

DURATION = int(sys.argv[1]) if len(sys.argv) > 1 else 30
HOT_TARGET = 1                       # half of the swipes hit this profile -> lock contention
SWIPERS = list(range(20001, 25001))  # 5.000 swipe accounts
CHATTERS = [(30001 + i, 1 + i) for i in range(100)]  # (user_id, match_id) pairs of seeded chats


async def chat_worker(sess, rec, rng, i):
    uid, match_id = rng.choice(CHATTERS)
    await lib.call(sess, rec, "chat_read", "GET", f"/api/v1/matches/{match_id}/messages?limit=20", uid)


async def swipe_worker(sess, rec, rng, i):
    uid = rng.choice(SWIPERS)
    target = HOT_TARGET if rng.random() < 0.5 else rng.randint(1, 20000)
    await lib.call(sess, rec, "swipe", "POST", "/api/v1/swipes", uid,
                   {"target_id": target, "action": rng.choice(["like", "pass"])},
                   ok=(201, 409))


async def mixed_worker(sess, rec, rng, i):
    # 8 chat readers (i < 8) and 48 swipers, as in the Phase 1 local benchmark
    await (chat_worker if i < 8 else swipe_worker)(sess, rec, rng, i)


def run_once():
    alone = lib.summarize(lib.arun(lib.closed_loop(8, DURATION, 5, chat_worker)), DURATION)
    mixed = lib.arun(lib.closed_loop(56, DURATION, 5, mixed_worker))
    chat = lib.summarize([s for s in mixed if s.name == "chat_read"], DURATION)
    swipes = [s for s in mixed if s.name == "swipe"]
    swipe = lib.summarize(swipes, DURATION)
    rejected = sum(1 for s in swipes if s.status == 503) / max(1, len(swipes))
    return dict(chat_alone_p95=alone["p95"], chat_mixed_p95=chat["p95"], chat_mixed_rps=chat["rps"],
                swipe_rps=swipe["rps"], swipe_p95=swipe["p95"], swipe_rejected=rejected)


if __name__ == "__main__":
    result = lib.repeat(run_once, 5)
    lib.save_csv("r3_mixed", result["_runs"])
    for k, v in result.items():
        if k != "_runs":
            print(f"{k}: median={v['median']:.2f} min={v['min']:.2f} max={v['max']:.2f}")
