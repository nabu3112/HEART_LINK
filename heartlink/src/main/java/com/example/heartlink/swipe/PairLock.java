package com.example.heartlink.swipe;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lock for one unordered pair of users, held until the surrounding transaction ends.
 * <p>
 * Phase 1 locked both user <em>rows</em> (SELECT ... FOR UPDATE), so A-B and A-C also waited for each other
 * because they share A. The thing that really must be serialized is the pair: A->B and B->A have to see each
 * other's like. A PostgreSQL advisory lock keyed by the normalized pair gives exactly that. Two different pairs
 * may hash to the same key; that only makes them wait for each other (never incorrect), and is very rare.
 */
@Component
public class PairLock {
    private final JdbcTemplate jdbc;

    public PairLock(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void acquire(Long a, Long b) {
        // The key is a long computed here, never user text, so inlining it is safe. execute() avoids mapping the void result.
        jdbc.execute("select pg_advisory_xact_lock(" + pairKey(a, b) + ")");
    }

    /** Symmetric: pairKey(a, b) == pairKey(b, a). */
    public static long pairKey(long a, long b) {
        long low = Math.min(a, b);
        long high = Math.max(a, b);
        long h = low * 0x9E3779B97F4A7C15L;
        h ^= (h >>> 32);
        h += high * 0xC2B2AE3D27D4EB4FL;
        h ^= (h >>> 29);
        return h;
    }
}
