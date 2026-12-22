package com.aedstudio.service;

import com.aedstudio.exception.TooManyLoginAttemptsException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("LoginAttemptLimiter")
class LoginAttemptLimiterTest {

    private final MutableClock clock = new MutableClock();

    @Test
    @DisplayName("bloqueia a conta no endereço, sem afetar outros endereços, e libera ao fim da janela")
    void limitsAccountPerAddress() {
        LoginAttemptLimiter limiter = limiter(3, 100);
        for (int i = 0; i < 3; i++) limiter.acquire("10.0.0.1", "Aluno@aed.com");
        clock.advance(Duration.ofMinutes(5));

        TooManyLoginAttemptsException error = assertThrows(TooManyLoginAttemptsException.class,
                () -> limiter.acquire("10.0.0.1", "aluno@aed.com "));
        assertEquals(600, error.getRetryAfterSeconds());
        assertTrue(error.getMessage().contains("10 minutos"));
        assertDoesNotThrow(() -> limiter.acquire("10.0.0.2", "aluno@aed.com"));

        clock.advance(Duration.ofMinutes(10));
        assertDoesNotThrow(() -> limiter.acquire("10.0.0.1", "aluno@aed.com"));
    }

    @Test
    @DisplayName("limita o endereço mesmo quando a conta muda")
    void limitsAddress() {
        LoginAttemptLimiter limiter = limiter(3, 4);
        for (int i = 0; i < 4; i++) limiter.acquire("10.0.0.1", "aluno" + i + "@aed.com");
        assertThrows(TooManyLoginAttemptsException.class, () -> limiter.acquire("10.0.0.1", "outro@aed.com"));
    }

    @Test
    @DisplayName("login correto zera a conta e não consome o limite do endereço")
    void successDoesNotCount() {
        LoginAttemptLimiter limiter = limiter(2, 3);
        for (int i = 0; i < 20; i++) {
            limiter.acquire("10.0.0.1", "aluno@aed.com");
            limiter.succeeded("10.0.0.1", "aluno@aed.com");
        }
        assertDoesNotThrow(() -> limiter.acquire("10.0.0.1", "aluno@aed.com"));
    }

    @Test
    @DisplayName("falha do servidor devolve a tentativa")
    void releaseGivesAttemptBack() {
        LoginAttemptLimiter limiter = limiter(1, 1);
        limiter.acquire("10.0.0.1", "aluno@aed.com");
        limiter.release("10.0.0.1", "aluno@aed.com");
        assertDoesNotThrow(() -> limiter.acquire("10.0.0.1", "aluno@aed.com"));
    }

    @Test
    @DisplayName("a memória usada tem teto")
    void boundsMemory() {
        LoginAttemptLimiter limiter = limiter(3, 100);
        for (int i = 0; i < LoginAttemptLimiter.MAX_TRACKED_KEYS; i++) limiter.acquire("host-" + i, "aluno@aed.com");
        assertEquals(LoginAttemptLimiter.MAX_TRACKED_KEYS, tracked(limiter));

        clock.advance(Duration.ofMinutes(16));
        limiter.acquire("10.0.0.1", "aluno@aed.com");
        assertEquals(2, tracked(limiter));
    }

    private static int tracked(LoginAttemptLimiter limiter) {
        return ((Map<?, ?>) ReflectionTestUtils.getField(limiter, "attemptsByKey")).size();
    }

    private LoginAttemptLimiter limiter(int perAccount, int perAddress) {
        return new LoginAttemptLimiter(perAccount, perAddress, Duration.ofMinutes(15), clock);
    }

    private static final class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-01-01T00:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override public Instant instant() { return now; }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
    }
}
