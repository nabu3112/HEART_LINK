package com.example.heartlink.recommendation;

import com.example.heartlink.AbstractDbTest;
import com.example.heartlink.common.error.ApiException;
import com.example.heartlink.recommendation.dto.RecommendationResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** R2: cursor + low watermark. Users are created in ascending id order, so ids[0] < ids[1] < ... */
class RecommendationWatermarkTests extends AbstractDbTest {
    @Autowired RecommendationService service;

    private List<Long> createUsers(int n) {
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < n; i++) ids.add(user("u" + i));
        return ids;
    }

    private void swipe(Long swiper, Long target) {
        jdbc.update("insert into swipes(swiper_id, target_id, action, created_at) values (?, ?, 'PASS', now())",
                swiper, target);
    }

    private List<Long> ids(RecommendationResponse response) {
        return response.items().stream().map(RecommendationResponse.Profile::id).toList();
    }

    private long watermark(Long userId) {
        return jdbc.queryForObject("select coalesce(max(scan_from_id), 0) from feed_state where user_id = ?",
                Long.class, userId);
    }

    @Test
    void watermarkSkipsHistoryWithoutCursor() {
        var all = createUsers(40);
        Long me = all.get(30);                      // swipes the first 25 users
        for (int i = 0; i < 25; i++) swipe(me, all.get(i));

        var first = service.list(me, 5, null);
        assertThat(ids(first)).containsExactlyElementsOf(all.subList(25, 30));
        assertThat(watermark(me)).isEqualTo(all.get(25) - 1);   // everything below the first suggestion is swiped

        // a later call without a cursor (app reopened) continues from the watermark and still skips swiped users
        var second = service.list(me, 5, null);
        assertThat(ids(second)).containsExactlyElementsOf(all.subList(25, 30));
    }

    @Test
    void outOfOrderSwipesNeverComeBackAndSelfIsExcluded() {
        var all = createUsers(12);
        Long me = all.get(6);
        for (int index : new int[]{4, 2, 8}) swipe(me, all.get(index));
        service.list(me, 3, null);                   // moves the watermark
        swipe(me, all.get(10));                      // swiped after the watermark moved
        var page = service.list(me, 50, null);
        Set<Long> returned = new HashSet<>(ids(page));
        assertThat(returned).doesNotContain(all.get(4), all.get(2), all.get(8), all.get(10), me);
        assertThat(returned).contains(all.get(0), all.get(1), all.get(3), all.get(5), all.get(7), all.get(9), all.get(11));
    }

    @Test
    void cursorPagesCoverEachProfileExactlyOnce() {
        var all = createUsers(11);
        Long me = all.get(0);
        swipe(me, all.get(3));
        List<Long> seen = new ArrayList<>();
        String cursor = null;
        for (int guard = 0; guard < 10; guard++) {
            var page = service.list(me, 3, cursor);
            seen.addAll(ids(page));
            cursor = page.nextCursor();
            if (cursor == null) break;
        }
        var expected = new ArrayList<>(all.subList(1, 11));
        expected.remove(all.get(3));
        assertThat(seen).containsExactlyElementsOf(expected);
    }

    @Test
    void pagingPastUnswipedProfilesDoesNotAdvanceTheWatermark() {
        var all = createUsers(10);
        Long me = all.get(0);
        var page1 = service.list(me, 3, null);       // returns users 1..3, none swiped
        service.list(me, 3, page1.nextCursor());      // client pages on without swiping
        assertThat(watermark(me)).isEqualTo(all.get(1) - 1);
        assertThat(ids(service.list(me, 3, null))).containsExactlyElementsOf(all.subList(1, 4));
    }

    @Test
    void invalidOrForeignCursorIs400() {
        var all = createUsers(3);
        var page = service.list(all.get(0), 1, null);
        assertThatThrownBy(() -> service.list(all.get(1), 1, page.nextCursor()))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getCode()).isEqualTo("INVALID_CURSOR"));
        assertThatThrownBy(() -> service.list(all.get(0), 1, "not-a-cursor"))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getCode()).isEqualTo("INVALID_CURSOR"));
    }
}
