package com.vince.pos.security;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class LoginThrottleTest {

    private final LoginThrottle throttle = new LoginThrottle();
    private final Instant start = Instant.parse("2026-11-23T09:00:00Z");

    private void fail(String username, int times, Instant at) {
        for (int i = 0; i < times; i++) throttle.recordFailure(username, at);
    }

    @Test
    void fourWrongPasswordsDoNotLock() {
        fail("jane", 4, start);
        assertThat(throttle.isLocked("jane", start)).isFalse();
    }

    @Test
    void theFifthWrongPasswordLocks() {
        fail("jane", 5, start);
        assertThat(throttle.isLocked("jane", start.plusSeconds(1))).isTrue();
    }

    @Test
    void theLockEndsAfterFiveMinutes() {
        fail("jane", 5, start);
        assertThat(throttle.isLocked("jane", start.plusSeconds(4 * 60))).isTrue();
        assertThat(throttle.isLocked("jane", start.plusSeconds(5 * 60 + 1))).isFalse();
    }

    @Test
    void aSuccessfulLoginClearsTheFailures() {
        fail("jane", 4, start);
        throttle.recordSuccess("jane");
        fail("jane", 4, start.plusSeconds(10));
        assertThat(throttle.isLocked("jane", start.plusSeconds(11))).isFalse();
    }

    @Test
    void failuresMoreThanFifteenMinutesApartDoNotAddUp() {
        fail("jane", 4, start);
        fail("jane", 1, start.plusSeconds(16 * 60));
        assertThat(throttle.isLocked("jane", start.plusSeconds(16 * 60 + 1))).isFalse();
    }

    @Test
    void upperCaseAndSpacesDoNotLetSomeoneDodgeTheCount() {
        fail("Jane ", 3, start);
        fail("jane", 2, start);
        assertThat(throttle.isLocked("JANE", start.plusSeconds(1))).isTrue();
    }

    @Test
    void lockingOnePersonDoesNotLockAnother() {
        fail("jane", 5, start);
        assertThat(throttle.isLocked("sam", start.plusSeconds(1))).isFalse();
    }
}