package com.twobingo.service;

import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Limits the failed logins (TB-24): after {@link #MAX_ATTEMPTS} failures for the same username from the same
 * address, this pair is blocked for {@link #BLOCK_DURATION}. The username is not blocked for other addresses, so
 * nobody can lock out another user on purpose.
 * The counters are in memory: a restart clears them, and several backend instances would not share them.
 */
@Service
public class LoginAttemptService {

    static final int MAX_ATTEMPTS = 10;
    static final Duration BLOCK_DURATION = Duration.ofMinutes(15);

    /** An attacker can send any username: the oldest counters are dropped so they cannot fill the memory. */
    static final int MAX_ENTRIES = 50_000;

    private record Key(String username, String address) {
    }

    private record Attempts(int count, Instant last) {
    }

    private final Clock clock;

    /** Always in the order of the last attempt, the oldest first: a counter is removed then added when it changes. */
    private final Map<Key, Attempts> attemptsByKey = new LinkedHashMap<>();

    public LoginAttemptService(Clock clock) {
        this.clock = clock;
    }

    /**
     * Count an attempt before the password is checked. It is counted first, and not after a failure, so that many
     * requests sent at the same moment cannot pass the limit. {@link #reset} removes it after a success.
     *
     * @return false if this username is blocked for this address: the password must not be checked
     */
    public synchronized boolean tryAttempt(String username, String address) {
        Instant now = clock.instant();
        removeExpired(now);
        Key key = new Key(username, address);
        Attempts previous = attemptsByKey.get(key);
        int count = previous == null ? 0 : previous.count();
        if (count >= MAX_ATTEMPTS) {
            // a refused attempt does not make the waiting time longer
            return false;
        }
        attemptsByKey.remove(key);
        if (attemptsByKey.size() >= MAX_ENTRIES) {
            attemptsByKey.remove(attemptsByKey.keySet().iterator().next());
        }
        attemptsByKey.put(key, new Attempts(count + 1, now));
        return true;
    }

    /** Forget the failed logins after a successful one. */
    public synchronized void reset(String username, String address) {
        attemptsByKey.remove(new Key(username, address));
    }

    synchronized int size() {
        return attemptsByKey.size();
    }

    private void removeExpired(Instant now) {
        Iterator<Attempts> oldestFirst = attemptsByKey.values().iterator();
        while (oldestFirst.hasNext() && !now.isBefore(oldestFirst.next().last().plus(BLOCK_DURATION))) {
            oldestFirst.remove();
        }
    }
}
