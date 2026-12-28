package com.twobingo.service;

import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Limits the attempts to log in, to register and to join a grid (TB-24). After the maximum number of attempts, the
 * same client is blocked for {@link #BLOCK_DURATION}, counted from the last accepted attempt.
 * The counters are in memory: a restart clears them, and several backend instances would not share them.
 */
@Service
public class AttemptLimitService {

    /** The limited actions, with the number of attempts allowed (decision 2026-12-23). */
    public enum Action {
        /** Failed logins for the same username from the same address: a success resets the counter. */
        LOGIN(5),
        /** All the registrations from the same address, also the successful ones. */
        REGISTER(10),
        /** All the new requests of the same player to join the same grid, also the successful ones. */
        JOIN(3);

        private final int maxAttempts;

        Action(int maxAttempts) {
            this.maxAttempts = maxAttempts;
        }

        public int getMaxAttempts() {
            return maxAttempts;
        }
    }

    static final Duration BLOCK_DURATION = Duration.ofMinutes(15);

    /** Per action. An attacker can send any username: the oldest counters are dropped to protect the memory. */
    static final int MAX_ENTRIES = 50_000;

    private record Attempts(int count, Instant last) {
    }

    private final Clock clock;

    /**
     * One map per action, so that many attempts of an action cannot drop the counters of another one. Each map is in
     * the order of the last attempt, the oldest first: a counter is removed then added when it changes.
     */
    private final Map<Action, Map<List<String>, Attempts>> attemptsByAction = new EnumMap<>(Action.class);

    public AttemptLimitService(Clock clock) {
        this.clock = clock;
        for (Action action : Action.values()) {
            attemptsByAction.put(action, new LinkedHashMap<>());
        }
    }

    /**
     * Count an attempt before the action is done. It is counted first, and not after a failure, so that many
     * requests sent at the same moment cannot pass the limit.
     *
     * @param client who does the action, and on what: for example a username and an address
     * @return false if this client is blocked: the action must be refused
     */
    public synchronized boolean tryAttempt(Action action, String... client) {
        Map<List<String>, Attempts> attempts = attemptsByAction.get(action);
        Instant now = clock.instant();
        removeExpired(attempts, now);
        List<String> key = List.of(client);
        Attempts previous = attempts.get(key);
        int count = previous == null ? 0 : previous.count();
        if (count >= action.getMaxAttempts()) {
            // a refused attempt does not make the waiting time longer
            return false;
        }
        attempts.remove(key);
        if (attempts.size() >= MAX_ENTRIES) {
            attempts.remove(attempts.keySet().iterator().next());
        }
        attempts.put(key, new Attempts(count + 1, now));
        return true;
    }

    /** Forget the attempts of this client. */
    public synchronized void reset(Action action, String... client) {
        attemptsByAction.get(action).remove(List.of(client));
    }

    synchronized int size(Action action) {
        return attemptsByAction.get(action).size();
    }

    private static void removeExpired(Map<List<String>, Attempts> attempts, Instant now) {
        Iterator<Attempts> oldestFirst = attempts.values().iterator();
        while (oldestFirst.hasNext() && !now.isBefore(oldestFirst.next().last().plus(BLOCK_DURATION))) {
            oldestFirst.remove();
        }
    }
}
