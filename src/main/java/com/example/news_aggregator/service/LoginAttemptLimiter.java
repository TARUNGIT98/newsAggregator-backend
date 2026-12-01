package com.example.news_aggregator.service;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Slows down password guessing: too many failures for one account or one address within
 * the window, and further attempts are refused until the oldest failures age out.
 * In memory, so it resets on restart, which is fine for a single small instance.
 */
@Component
public class LoginAttemptLimiter {

    public static final Duration WINDOW = Duration.ofMinutes(15);
    private static final int MAX_PER_ACCOUNT = 8;
    private static final int MAX_PER_ADDRESS = 30;
    private static final int MAX_TRACKED_KEYS = 10_000;

    private final Map<String, Deque<Instant>> failures = new ConcurrentHashMap<>();
    private final Clock clock;

    public LoginAttemptLimiter() {
        this(Clock.systemUTC());
    }

    LoginAttemptLimiter(Clock clock) {
        this.clock = clock;
    }

    public void check(String account, String address) {
        if (count("a:" + account) >= MAX_PER_ACCOUNT || count("ip:" + address) >= MAX_PER_ADDRESS) {
            throw new TooManyAttemptsException();
        }
    }

    public void recordFailure(String account, String address) {
        if (failures.size() > MAX_TRACKED_KEYS) {
            failures.clear(); // crude cap so a flood of random emails can't grow memory without bound
        }
        add("a:" + account);
        add("ip:" + address);
    }

    public void recordSuccess(String account) {
        failures.remove("a:" + account);
    }

    private void add(String key) {
        Deque<Instant> times = failures.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (times) {
            times.addLast(clock.instant());
        }
    }

    private int count(String key) {
        Deque<Instant> times = failures.get(key);
        if (times == null) {
            return 0;
        }
        Instant cutoff = clock.instant().minus(WINDOW);
        synchronized (times) {
            while (!times.isEmpty() && times.peekFirst().isBefore(cutoff)) {
                times.removeFirst();
            }
            return times.size();
        }
    }

    public static class TooManyAttemptsException extends RuntimeException {
        public TooManyAttemptsException() {
            super("Too many sign-in attempts. Please wait 15 minutes and try again.");
        }
    }
}
