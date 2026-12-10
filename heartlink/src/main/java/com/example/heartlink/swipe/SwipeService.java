package com.example.heartlink.swipe;

import com.example.heartlink.common.error.ApiException;
import com.example.heartlink.entity.Match;
import com.example.heartlink.entity.Swipe;
import com.example.heartlink.entity.SwipeAction;
import com.example.heartlink.entity.User;
import com.example.heartlink.match.MatchService;
import com.example.heartlink.repository.SwipeRepository;
import com.example.heartlink.repository.UserRepository;
import com.example.heartlink.swipe.dto.SwipeRequest;
import com.example.heartlink.swipe.dto.SwipeResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SwipeService {
    private final UserRepository users;
    private final SwipeRepository swipes;
    private final MatchService matches;
    private final PairLock pairLock;
    private final IdempotencyService idempotency;

    public SwipeService(UserRepository users, SwipeRepository swipes, MatchService matches,
                        PairLock pairLock, IdempotencyService idempotency) {
        this.users = users;
        this.swipes = swipes;
        this.matches = matches;
        this.pairLock = pairLock;
        this.idempotency = idempotency;
    }

    /** Needs its own @Transactional: the call below goes through `this`, so the proxy of the 3-argument method is skipped. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public SwipeResponse swipe(Long userId, SwipeRequest request) {
        return swipe(userId, request, null);
    }

    /**
     * @param idempotencyKey optional client key; a retry with the same key and request returns the first response.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public SwipeResponse swipe(Long userId, SwipeRequest request, String idempotencyKey) {
        Long targetId = request.targetId();
        if (targetId == null || targetId <= 0
                || !("like".equals(request.action()) || "pass".equals(request.action()))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Invalid target_id or action");
        }
        if (userId.equals(targetId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "SELF_SWIPE", "Cannot swipe yourself");
        }
        if (idempotencyKey != null) {
            IdempotencyService.validateKey(idempotencyKey);
        }

        // Serialize only the pair {userId, targetId}. READ_COMMITTED lets the reverse-like query below see the
        // transaction that held the lock before us once it has committed.
        pairLock.acquire(userId, targetId);

        String requestHash = idempotencyKey == null ? null
                : IdempotencyService.hash(targetId + "|" + request.action());
        if (idempotencyKey != null) {
            var replay = idempotency.find(userId, idempotencyKey, requestHash);
            if (replay.isPresent()) {
                return replay.get();
            }
        }

        User swiper = users.findById(userId).orElseThrow(() ->
                new ApiException(HttpStatus.UNAUTHORIZED, "USER_NOT_FOUND", "User does not exist"));
        User target = users.findById(targetId).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "TARGET_NOT_FOUND", "Target user does not exist"));

        if (swipes.existsBySwiperIdAndTargetId(userId, targetId)) {
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_SWIPED", "You have already swiped this user");
        }
        SwipeAction action = "like".equals(request.action()) ? SwipeAction.LIKE : SwipeAction.PASS;
        Swipe swipe = swipes.saveAndFlush(Swipe.builder().swiper(swiper).target(target).action(action).build());

        SwipeResponse.MatchInfo matchInfo = null;
        if (action == SwipeAction.LIKE
                && swipes.existsBySwiperIdAndTargetIdAndAction(targetId, userId, SwipeAction.LIKE)) {
            User first = swiper.getId() < target.getId() ? swiper : target;
            User second = first == swiper ? target : swiper;
            Match match = matches.createForMutualLike(first, second);
            matchInfo = new SwipeResponse.MatchInfo(match.getId(), targetId);
        }
        var response = new SwipeResponse(swipe.getId(), matchInfo != null, matchInfo);
        if (idempotencyKey != null) {
            idempotency.store(userId, idempotencyKey, requestHash, response);
        }
        return response;
    }
}
