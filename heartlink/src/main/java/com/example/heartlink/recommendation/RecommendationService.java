package com.example.heartlink.recommendation;

import com.example.heartlink.common.cursor.OpaqueCursor;
import com.example.heartlink.common.error.ApiException;
import com.example.heartlink.recommendation.dto.RecommendationResponse;
import com.example.heartlink.repository.FeedStateRepository;
import com.example.heartlink.repository.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RecommendationService {
    private final UserRepository userRepository;
    private final FeedStateRepository feedState;

    public RecommendationService(UserRepository userRepository, FeedStateRepository feedState) {
        this.userRepository = userRepository;
        this.feedState = feedState;
    }

    /**
     * Not read-only on purpose: serving a page may advance the user's scan watermark (see FeedState).
     * <p>
     * The query starts after max(cursor, watermark). The watermark may only advance when the query started
     * at the watermark itself: with a client cursor beyond it, the profiles skipped over may still be
     * unswiped, so nothing can be concluded about them.
     */
    @Transactional
    public RecommendationResponse list(Long userId, int limit, String cursor) {
        if (limit < 1 || limit > 50) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_LIMIT", "limit must be between 1 and 50");
        }
        if (!userRepository.existsById(userId)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "USER_NOT_FOUND", "User does not exist");
        }
        long cursorId = cursor == null ? 0 : OpaqueCursor.decode(userId, cursor);
        long watermark = feedState.findScanFrom(userId).orElse(0L);
        long start = Math.max(cursorId, watermark);

        var users = userRepository.findRecommendations(userId, start, PageRequest.of(0, limit));
        if (!users.isEmpty() && cursorId <= watermark) {
            long firstId = users.getFirst().getId();
            // Every id below firstId (other than the user's own) is swiped, because the query skipped none of them.
            feedState.advance(userId, firstId - 1);
        }
        var profiles = users.stream().map(RecommendationResponse.Profile::from).toList();
        String next = users.size() == limit ? OpaqueCursor.encode(userId, users.getLast().getId()) : null;
        return new RecommendationResponse(profiles, next);
    }
}
