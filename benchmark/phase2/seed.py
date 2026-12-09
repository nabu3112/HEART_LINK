"""Seed a benchmark database like the Phase 1 notebook: N users plus probe accounts with a swipe history.

Usage: python seed.py [n_users]      (env HL_DSN, default points at the local compose database)
Probe groups: 16 accounts for each history size H; every probe has PASSed profiles 1..H, which is
the worst case for the old query (it always scans from the smallest id).
Id layout (n_users = 50.000): 1..40% targets, 40..60% swipers, 60..80% spare, 80..90% probes, 90..100% SSE.
Writes probe ids to results/probes.json so s_r2_recommendations.py can find them.
"""
import json
import os
import sys
from pathlib import Path

DSN = os.environ.get("HL_DSN", "host=127.0.0.1 port=5432 dbname=heartlink user=postgres password=123456")
LEVELS = [0, 100, 1000, 5000, 10000, 20000]
PROBES_PER_LEVEL = 16
HASH = "$2a$10$DuSMEmXqBUBN2MaSDuCix.pqSO30r5FflH..jSf2yTzCgygxHwqva"  # BCrypt of "123456"


def main(n_users=50_000):
    import psycopg2
    conn = psycopg2.connect(DSN)
    conn.autocommit = True
    cur = conn.cursor()
    cur.execute("TRUNCATE users RESTART IDENTITY CASCADE")
    cur.execute("""INSERT INTO users(email, password_hash, name, bio, created_at)
                   SELECT 'u'||g||'@bench.test', %s, 'User '||g, 'bio '||g, now()
                   FROM generate_series(1, %s) g""", (HASH, n_users))
    base = int(n_users * 0.8) + 1
    probes = {}
    for i, h in enumerate(LEVELS):
        ids = list(range(base + i * PROBES_PER_LEVEL, base + (i + 1) * PROBES_PER_LEVEL))
        probes[h] = ids
        if h > 0:
            cur.execute("""INSERT INTO swipes(swiper_id, target_id, action, created_at)
                           SELECT p, t, 'PASS', now()
                           FROM unnest(%s::bigint[]) p CROSS JOIN generate_series(1, %s) t""", (ids, h))
    # 1.000 active matches (id 1..1000) between user 30000+i and 40000+i, 30 messages each; used by
    # the chat scripts (s_r3_mixed, s_r4_chat, s_mixed_final): the partner of uid is uid + 10000.
    cur.execute("""INSERT INTO matches(user_a_id, user_b_id, status, created_at)
                   SELECT 30000 + g, 40000 + g, 'ACTIVE', now() FROM generate_series(1, 1000) g
                   ORDER BY g""")
    cur.execute("""INSERT INTO messages(match_id, sender_id, content, created_at)
                   SELECT m.id, CASE WHEN k % 2 = 0 THEN m.user_a_id ELSE m.user_b_id END,
                          'message ' || k, now() - make_interval(secs => 100 - k)
                   FROM matches m CROSS JOIN generate_series(1, 30) k""")
    cur.execute("ANALYZE")
    out = Path(__file__).parent / "results"
    out.mkdir(exist_ok=True)
    (out / "probes.json").write_text(json.dumps(probes))
    print("users:", n_users, "probe groups:", {h: ids[0] for h, ids in probes.items()})


if __name__ == "__main__":
    main(int(sys.argv[1]) if len(sys.argv) > 1 else 50_000)
