package com.example.heartlink.auth;

import com.example.heartlink.auth.dto.LoginRequest;
import com.example.heartlink.auth.dto.RegisterRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** A2: passwords are limited by encoded size, so BCrypt never receives more than 72 bytes (which used to cause HTTP 500). */
class PasswordBytesTests {
    static final jakarta.validation.ValidatorFactory factory = Validation.buildDefaultValidatorFactory();
    static final Validator validator = factory.getValidator();

    @AfterAll
    static void close() { factory.close(); }

    private boolean registerPasswordIsValid(String password) {
        var violations = validator.validate(new RegisterRequest("a@example.com", password, "Name", null));
        return violations.stream().noneMatch(v -> v.getPropertyPath().toString().equals("password"));
    }

    private boolean loginPasswordIsValid(String password) {
        return validator.validate(new LoginRequest("a@example.com", password)).isEmpty();
    }

    @Test
    void exactly72AsciiBytesIsAccepted() {
        assertThat(registerPasswordIsValid("a".repeat(72))).isTrue();
        assertThat(loginPasswordIsValid("a".repeat(72))).isTrue();
    }

    @Test
    void thirtySixTwoByteCharactersAreExactly72BytesAndAccepted() {
        assertThat(registerPasswordIsValid("é".repeat(36))).isTrue();
    }

    @Test
    void thirtySevenTwoByteCharactersAre74BytesAndRejectedEvenThoughShortInCharacters() {
        String password = "é".repeat(37);                 // 37 characters passes @Size(max = 72) but is 74 bytes
        assertThat(registerPasswordIsValid(password)).isFalse();
        assertThat(loginPasswordIsValid(password)).isFalse();
    }

    @Test
    void seventyThreeAsciiBytesAreRejected() {
        assertThat(registerPasswordIsValid("a".repeat(73))).isFalse();
    }
}
