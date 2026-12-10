package com.example.heartlink.chat;

import com.example.heartlink.AbstractDbTest;
import com.example.heartlink.chat.dto.SendMessageRequest;
import com.example.heartlink.common.error.ApiException;
import com.example.heartlink.event.EventBus;
import com.example.heartlink.event.UserEvent;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** R4: sending a message pushes message.created to the other participant after commit; `after` fetches only new messages. */
class ChatRealtimeTests extends AbstractDbTest {
    @Autowired ChatService chat;
    @MockitoBean EventBus bus;

    private Long match(Long a, Long b) {
        jdbc.update("insert into matches(user_a_id, user_b_id, status, created_at) values (?, ?, 'ACTIVE', now())",
                Math.min(a, b), Math.max(a, b));
        return jdbc.queryForObject("select max(id) from matches", Long.class);
    }

    @Test
    void sendingPublishesMessageCreatedToTheOtherParticipantOnly() {
        Long a = user("a");
        Long b = user("b");
        Long matchId = match(a, b);

        var sent = chat.send(a, matchId, new SendMessageRequest("hello"));

        var captor = ArgumentCaptor.forClass(UserEvent.class);
        verify(bus).publish(captor.capture());
        var event = captor.getValue();
        assertThat(event.userId()).isEqualTo(b);
        assertThat(event.name()).isEqualTo("message.created");
        assertThat(event.eventId()).isEqualTo(sent.id().toString());
        assertThat(event.data()).isEqualTo("{\"match_id\":" + matchId + ",\"message_id\":" + sent.id() + ",\"sender_id\":" + a + "}");
    }

    @Test
    void nothingIsPublishedWhenTheSenderIsRejected() {
        Long a = user("a");
        Long b = user("b");
        Long outsider = user("c");
        Long matchId = match(a, b);

        assertThatThrownBy(() -> chat.send(outsider, matchId, new SendMessageRequest("hi"))).isInstanceOf(ApiException.class);

        verify(bus, never()).publish(any());
    }

    @Test
    void afterReturnsOnlyNewerMessagesOldestFirst() {
        Long a = user("a");
        Long b = user("b");
        Long matchId = match(a, b);
        var m1 = chat.send(a, matchId, new SendMessageRequest("one"));
        var m2 = chat.send(b, matchId, new SendMessageRequest("two"));
        var m3 = chat.send(a, matchId, new SendMessageRequest("three"));

        var page = chat.list(b, matchId, 20, null, m1.id());

        assertThat(page.items()).extracting("id").containsExactly(m2.id(), m3.id());
        assertThat(page.nextBefore()).isNull();
        assertThat(chat.list(b, matchId, 20, null, m3.id()).items()).isEmpty();
    }

    @Test
    void afterTogetherWithBeforeIsRejected() {
        Long a = user("a");
        Long b = user("b");
        Long matchId = match(a, b);
        assertThatThrownBy(() -> chat.list(a, matchId, 20, 5L, 1L)).isInstanceOf(ApiException.class);
    }
}
