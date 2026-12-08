package com.example.heartlink.common.health;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;

import javax.sql.DataSource;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class HealthControllerTests {
    @SuppressWarnings("unchecked")
    final ObjectProvider<StringRedisTemplate> noRedis = mock(ObjectProvider.class);

    @Test
    void liveReturnsUpWithoutTouchingTheDatabase() {
        DataSource dataSource = mock(DataSource.class);
        var controller = new HealthController(dataSource, noRedis, false);
        assertThat(controller.live()).containsEntry("status", "UP");
        verifyNoInteractions(dataSource);
    }

    @Test
    void readyReturns503WhenDatabaseFails() throws SQLException {
        DataSource dataSource = mock(DataSource.class);
        when(dataSource.getConnection()).thenThrow(new SQLException("db down"));
        var response = new HealthController(dataSource, noRedis, false).ready();
        assertThat(response.getStatusCode().value()).isEqualTo(503);
        assertThat(response.getBody()).containsEntry("component", "database");
    }
}
