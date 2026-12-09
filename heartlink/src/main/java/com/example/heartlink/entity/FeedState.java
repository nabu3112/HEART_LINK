package com.example.heartlink.entity;

import jakarta.persistence.*;
import lombok.*;

/**
 * Entity: feed_state. Invariant: every user id up to and including scanFromId (except the owner's own id)
 * was already swiped by userId. Swipes are never deleted, so the invariant only ever becomes more true.
 */
@Entity
@Table(name = "feed_state")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class FeedState {
    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(name = "scan_from_id", nullable = false)
    private long scanFromId;
}
