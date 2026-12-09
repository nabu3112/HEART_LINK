package com.example.heartlink;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** A3: the schema comes from Flyway, Hibernate only validates it, and the database enforces the rules. */
class MigrationTests extends AbstractDbTest {
    @Autowired Flyway flyway;

    @Test
    void schemaIsManagedByFlywayAndAtLeastAtVersion2() {
        assertThat(flyway.info().current()).isNotNull();
        assertThat(flyway.info().current().getVersion().getMajor().intValue()).isGreaterThanOrEqualTo(2);
    }

    @Test
    void databaseRejectsSelfSwipe() {
        Long a = user("a");
        assertThatThrownBy(() -> jdbc.update(
                "insert into swipes(swiper_id, target_id, action, created_at) values (?, ?, 'LIKE', now())", a, a))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void databaseRejectsUnorderedMatchPair() {
        Long a = user("a");
        Long b = user("b");
        Long low = Math.min(a, b);
        Long high = Math.max(a, b);
        assertThatThrownBy(() -> jdbc.update(
                "insert into matches(user_a_id, user_b_id, status, created_at) values (?, ?, 'ACTIVE', now())", high, low))
                .isInstanceOf(DataIntegrityViolationException.class);
        jdbc.update("insert into matches(user_a_id, user_b_id, status, created_at) values (?, ?, 'ACTIVE', now())", low, high);
        assertThat(count("matches")).isEqualTo(1);
    }
}
