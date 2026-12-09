package com.example.heartlink;

import com.example.heartlink.common.security.JwtService;
import com.example.heartlink.entity.User;
import com.example.heartlink.repository.UserRepository;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

/**
 * Shared base for Phase 2 integration tests. Opt-in (HEARTLINK_DB_TESTS=true) and uses only the
 * disposable PostgreSQL from docker-compose.test.yml (port 55432). Before every test all tables are
 * emptied, whichever tables the current branch happens to have, so tests do not depend on each other.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:postgresql://localhost:55432/heartlink_test",
        "spring.datasource.username=postgres", "spring.datasource.password=test",
        "spring.jpa.hibernate.ddl-auto=validate", "spring.flyway.enabled=true",
        "app.jwt.secret=phase1-test-secret-at-least-32-bytes-long"
})
public abstract class AbstractDbTest {
    /** Runs before the Spring context is created, and is inherited by every subclass (a class-level condition annotation is not). */
    @BeforeAll
    static void requireOptIn() {
        Assumptions.assumeTrue("true".equals(System.getenv("HEARTLINK_DB_TESTS")),
                "set HEARTLINK_DB_TESTS=true and start docker-compose.test.yml to run database tests");
    }

    @Autowired protected JdbcTemplate jdbc;
    @Autowired protected UserRepository users;
    @Autowired protected JwtService jwt;

    @BeforeEach
    void cleanAllTables() {
        List<String> tables = jdbc.queryForList(
                "select tablename from pg_tables where schemaname = 'public' and tablename <> 'flyway_schema_history'",
                String.class);
        if (!tables.isEmpty()) {
            jdbc.execute("truncate table " + String.join(",", tables) + " restart identity cascade");
        }
    }

    protected Long user(String name) {
        return users.saveAndFlush(User.builder().email(name + "@example.com")
                .name(name).bio("bio").passwordHash("unused-in-token-auth-tests").build()).getId();
    }

    protected String auth(Long id) { return "Bearer " + jwt.issue(id); }

    protected long count(String table) {
        return jdbc.queryForObject("select count(*) from " + table, Long.class);
    }
}
