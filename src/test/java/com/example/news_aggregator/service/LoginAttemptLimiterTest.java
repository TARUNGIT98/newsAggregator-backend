package com.example.news_aggregator.service;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoginAttemptLimiterTest {

    private final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-01T12:00:00Z"));
    private final Clock clock = new Clock() {
        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return now.get(); }
    };
    private final LoginAttemptLimiter limiter = new LoginAttemptLimiter(clock);

    private void fail(String account, String address, int times) {
        for (int i = 0; i < times; i++) limiter.begin(account, address);
    }

    @Test
    void attackerFromOneAddressCannotLockTheOwnerOutElsewhere() {
        fail("acct", "6.6.6.6", LoginAttemptLimiter.MAX_PER_ACCOUNT_AND_ADDRESS);
        assertThrows(LoginAttemptLimiter.TooManyAttemptsException.class, () -> limiter.begin("acct", "6.6.6.6"));
        assertDoesNotThrow(() -> limiter.begin("acct", "1.2.3.4").succeeded());
    }

    @Test
    void guessingSpreadOverManyAddressesHitsTheAccountCap() {
        for (int i = 0; i < LoginAttemptLimiter.MAX_PER_ACCOUNT; i++) limiter.begin("acct", "10.0.0." + i);
        assertThrows(LoginAttemptLimiter.TooManyAttemptsException.class, () -> limiter.begin("acct", "10.9.9.9"));
    }

    @Test
    void parallelGuessesAreAllCounted() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(16);
        List<Future<Boolean>> results = new ArrayList<>();
        for (int i = 0; i < 64; i++) {
            results.add(pool.submit(() -> {
                try { limiter.begin("acct", "6.6.6.6"); return true; }
                catch (LoginAttemptLimiter.TooManyAttemptsException e) { return false; }
            }));
        }
        int allowed = 0;
        for (Future<Boolean> r : results) if (r.get()) allowed++;
        pool.shutdown();
        assertEquals(LoginAttemptLimiter.MAX_PER_ACCOUNT_AND_ADDRESS, allowed);
    }

    @Test
    void madeUpEmailsAreNotTrackedPerAccountAndCannotResetLockouts() {
        fail("acct", "6.6.6.6", LoginAttemptLimiter.MAX_PER_ACCOUNT_AND_ADDRESS);
        for (int i = 0; i < 20_000; i++) {
            try { limiter.begin(null, "7.7." + (i / 250) + "." + (i % 250)); } catch (RuntimeException ignored) { }
        }
        assertTrue(limiter.trackedKeys() < 20_100);
        assertThrows(LoginAttemptLimiter.TooManyAttemptsException.class, () -> limiter.begin("acct", "6.6.6.6"));
    }

    @Test
    void lockoutEndsAfterTheWindowAndSuccessTakesTheAttemptBack() {
        fail("acct", "6.6.6.6", LoginAttemptLimiter.MAX_PER_ACCOUNT_AND_ADDRESS);
        now.set(now.get().plus(LoginAttemptLimiter.WINDOW).plus(Duration.ofSeconds(1)));
        for (int i = 0; i < 50; i++) limiter.begin("acct", "6.6.6.6").succeeded();
        assertDoesNotThrow(() -> limiter.begin("acct", "6.6.6.6"));
    }
}
