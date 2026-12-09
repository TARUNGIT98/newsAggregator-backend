package com.example.news_aggregator.service;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Slows down password guessing. Each sign-in attempt is counted up front (before the password
 * is checked, so parallel guesses can't slip past), against:
 *  - the account from this address: a few tries, so one attacker can't lock the owner out
 *    from everywhere else;
 *  - the account from anywhere: a much higher cap, against guessing spread over many addresses;
 *  - the address: against one source trying many accounts.
 * A successful sign-in takes its attempt back. Unknown emails are not tracked per account
 * (there's nothing to protect), so made-up emails can't flood the table.
 * In memory, so it resets on restart, which is fine for a single small instance.
 */
@Component
public class LoginAttemptLimiter {

    public static final Duration WINDOW = Duration.ofMinutes(15);
    static final int MAX_PER_ACCOUNT_AND_ADDRESS = 8;
    static final int MAX_PER_ACCOUNT = 100;
    static final int MAX_PER_ADDRESS = 30;
    private static final int MAX_TRACKED_KEYS = 50_000;

    private final Map<String, Deque<Instant>> attempts = new HashMap<>();
    private final Clock clock;

    public LoginAttemptLimiter() {
        this(Clock.systemUTC());
    }

    LoginAttemptLimiter(Clock clock) {
        this.clock = clock;
    }

    /** A counted attempt; call {@link #succeeded} on it if the password was right. */
    public final class Attempt {
        private final List<String> keys;
        private final Instant at;

        private Attempt(List<String> keys, Instant at) {
            this.keys = keys;
            this.at = at;
        }

        public void succeeded() {
            synchronized (LoginAttemptLimiter.this) {
                for (String key : keys) {
                    Deque<Instant> times = attempts.get(key);
                    if (times != null) {
                        times.removeLastOccurrence(at);
                        if (times.isEmpty()) attempts.remove(key);
                    }
                }
                // The owner got in from here: forget this address's misses on the account
                if (keys.size() == 3) attempts.remove(keys.get(2));
            }
        }
    }

    /**
     * Checks the limits and counts this attempt in one step.
     * @param account the account's id, or null when no account has that email
     */
    public synchronized Attempt begin(String account, String address) {
        Instant now = clock.instant();
        String ip = "ip:" + address;
        List<String> keys = account == null
                ? List.of(ip)
                : List.of(ip, "a:" + account, "a:" + account + "|" + ip);
        boolean blocked = count(ip, now) >= MAX_PER_ADDRESS
                || (account != null && (count(keys.get(1), now) >= MAX_PER_ACCOUNT
                    || count(keys.get(2), now) >= MAX_PER_ACCOUNT_AND_ADDRESS));
        if (blocked) {
            throw new TooManyAttemptsException();
        }
        if (attempts.size() >= MAX_TRACKED_KEYS) {
            pruneExpired(now);
        }
        for (String key : keys) {
            attempts.computeIfAbsent(key, k -> new ArrayDeque<>()).addLast(now);
        }
        return new Attempt(keys, now);
    }

    private int count(String key, Instant now) {
        Deque<Instant> times = attempts.get(key);
        if (times == null) {
            return 0;
        }
        Instant cutoff = now.minus(WINDOW);
        while (!times.isEmpty() && times.peekFirst().isBefore(cutoff)) {
            times.removeFirst();
        }
        return times.size();
    }

    /** Drops only counters whose attempts have all aged out, so live lockouts are never reset. */
    private void pruneExpired(Instant now) {
        Instant cutoff = now.minus(WINDOW);
        attempts.values().removeIf(times -> times.isEmpty() || times.peekLast().isBefore(cutoff));
    }

    synchronized int trackedKeys() {
        return attempts.size();
    }

    public static class TooManyAttemptsException extends RuntimeException {
        public TooManyAttemptsException() {
            super("Too many sign-in attempts. Please wait 15 minutes and try again.");
        }
    }
}
