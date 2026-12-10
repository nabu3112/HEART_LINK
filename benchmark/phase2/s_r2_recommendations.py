"""R2: GET /recommendations latency as the swipe history grows (H = 0 ... 20.000).

Run seed.py first. 8 virtual users, each request picks one of the 16 probe accounts of the level
and asks for 20 profiles WITHOUT a cursor (the app was just reopened), the case the Phase 1 query
handled badly. Phase 1 baseline (Kaggle): 2.038 RPS at H=0 -> 170 RPS at H=20.000.
Also reports EXPLAIN (ANALYZE, BUFFERS) execution time of the new query.
Usage: python s_r2_recommendations.py [duration_seconds]
"""
import json
import os
import sys
from pathlib import Path

import lib

DURATION = int(sys.argv[1]) if len(sys.argv) > 1 else 30
DSN = os.environ.get("HL_DSN", "host=127.0.0.1 port=5432 dbname=heartlink user=postgres password=123456")
PROBES = {int(k): v for k, v in json.loads((Path(__file__).parent / "results" / "probes.json").read_text()).items()}

EXPLAIN = """EXPLAIN (ANALYZE, BUFFERS, FORMAT JSON)
select u.* from users u
where u.id > %s and u.id <> %s
  and not exists (select 1 from swipes s where s.swiper_id = %s and s.target_id = u.id)
order by u.id limit 20"""


# Phase 1 has no feed_state table and always scans from the smallest id; Phase 2 starts at the watermark.
EXPLAIN_FROM_ZERO = EXPLAIN


def sql_ms(uid):
    """Execution time of the recommendation query the running build would use (EXPLAIN ANALYZE).

    Phase 2 build (table feed_state exists): start at the user's watermark. Phase 1 build: start at 0.
    """
    import psycopg2
    conn = psycopg2.connect(DSN)
    try:
        cur = conn.cursor()
        cur.execute("select to_regclass('public.feed_state') is not null")
        if cur.fetchone()[0]:
            cur.execute("select coalesce(max(scan_from_id), 0) from feed_state where user_id = %s", (uid,))
            start = cur.fetchone()[0]
        else:
            start = 0
        cur.execute(EXPLAIN_FROM_ZERO, (start, uid, uid))
        return cur.fetchone()[0][0]["Execution Time"]
    finally:
        conn.close()


def level_run(h):
    ids = PROBES[h]

    async def worker(sess, rec, rng, i):
        await lib.call(sess, rec, "reco", "GET", "/api/v1/recommendations?limit=20", rng.choice(ids))

    def once():
        r = lib.summarize(lib.arun(lib.closed_loop(8, DURATION, 5, worker)), DURATION)
        r["sql_ms"] = sql_ms(ids[0])   # after the run the watermark of ids[0] has moved
        return r
    return lib.repeat(once, 5)


if __name__ == "__main__":
    rows = []
    for h in sorted(PROBES):
        res = level_run(h)
        row = {"H": h}
        for k in ("rps", "p50", "p95", "p99", "sql_ms"):
            row[k + "_median"] = round(res[k]["median"], 3)
        rows.append(row)
        print(row)
    lib.save_csv("r2_recommendations", rows)
