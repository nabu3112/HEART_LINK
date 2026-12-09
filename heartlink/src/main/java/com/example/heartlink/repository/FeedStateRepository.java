package com.example.heartlink.repository;

import com.example.heartlink.entity.FeedState;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface FeedStateRepository extends JpaRepository<FeedState, Long> {
    @Query(value = "select scan_from_id from feed_state where user_id = :userId", nativeQuery = true)
    Optional<Long> findScanFrom(@Param("userId") Long userId);

    /** Moves the watermark forward only (never back), safe under concurrent calls. */
    @Modifying
    @Query(value = """
            insert into feed_state (user_id, scan_from_id) values (:userId, :newFrom)
            on conflict (user_id) do update set scan_from_id = excluded.scan_from_id
            where feed_state.scan_from_id < excluded.scan_from_id
            """, nativeQuery = true)
    int advance(@Param("userId") Long userId, @Param("newFrom") long newFrom);
}
