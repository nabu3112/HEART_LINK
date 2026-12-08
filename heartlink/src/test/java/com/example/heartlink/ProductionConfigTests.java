package com.example.heartlink;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.support.ResourcePropertySource;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The docker profile must not fall back to the development JWT secret or DB password. */
class ProductionConfigTests {
    private StandardEnvironment dockerEnvironment() throws IOException {
        var env = new StandardEnvironment();
        env.getPropertySources().addFirst(new ResourcePropertySource("classpath:application-docker.properties"));
        return env;
    }

    /** Environment.getProperty resolves placeholders strictly, so a missing variable is an error, not a default. */
    @Test
    void dockerProfileHasNoDefaultJwtSecret() throws IOException {
        var env = dockerEnvironment();
        assertThatThrownBy(() -> env.getProperty("app.jwt.secret"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("JWT_SECRET");
    }

    @Test
    void dockerProfileHasNoDefaultDatabasePassword() throws IOException {
        var env = dockerEnvironment();
        assertThatThrownBy(() -> env.getProperty("spring.datasource.password"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("DB_PASSWORD");
    }

    /**
     * @ConfigurationProperties binding keeps an unresolved placeholder as literal text instead of failing, so the
     * application relies on the signing key check: the literal is far shorter than 32 bytes and is rejected.
     */
    @Test
    void anUnsetJwtSecretCannotBecomeASigningKey() throws IOException {
        String literal = Binder.get(dockerEnvironment()).bind("app.jwt.secret", String.class).get();
        assertThat(literal).isEqualTo("${JWT_SECRET}");
        assertThatThrownBy(() -> io.jsonwebtoken.security.Keys.hmacShaKeyFor(literal.getBytes(java.nio.charset.StandardCharsets.UTF_8)))
                .isInstanceOf(io.jsonwebtoken.security.WeakKeyException.class);
    }

    @Test
    void dockerProfileStillPointsAtComposeServices() throws IOException {
        var env = dockerEnvironment();
        assertThat(env.getProperty("spring.datasource.url")).contains("postgres:5432");
    }
}
