package com.twobingo.service;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class LoginAttemptServiceTest {

    private static final String ADDRESS = "203.0.113.1";

    private static class TestClock extends Clock {
        private Instant now = Instant.parse("2026-12-23T12:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }

    private final TestClock clock = new TestClock();
    private final LoginAttemptService service = new LoginAttemptService(clock);

    private void fail(int times) {
        for (int i = 0; i < times; i++) {
            assertThat(service.tryAttempt("alice", ADDRESS)).isTrue();
        }
    }

    @Test
    void afterTenFailures_onlyThisUsernameAndAddressAreBlocked() {
        fail(10);

        assertThat(service.tryAttempt("alice", ADDRESS)).isFalse();
        assertThat(service.tryAttempt("alice", "203.0.113.2")).isTrue();
        assertThat(service.tryAttempt("bob", ADDRESS)).isTrue();
    }

    @Test
    void block_ends15MinutesAfterTheLastFailure_evenWithNewTries() {
        fail(10);
        clock.advance(Duration.ofMinutes(15).minusSeconds(1));
        assertThat(service.tryAttempt("alice", ADDRESS)).isFalse();

        clock.advance(Duration.ofSeconds(1));

        fail(10);
        assertThat(service.tryAttempt("alice", ADDRESS)).isFalse();
    }

    @Test
    void reset_startsFromZero() {
        fail(9);
        service.reset("alice", ADDRESS);

        fail(10);
        assertThat(service.tryAttempt("alice", ADDRESS)).isFalse();
    }

    @Test
    void counters_areLimitedAndRemovedWhenExpired() {
        for (int i = 0; i < LoginAttemptService.MAX_ENTRIES + 10; i++) {
            service.tryAttempt("user-" + i, ADDRESS);
        }
        assertThat(service.size()).isEqualTo(LoginAttemptService.MAX_ENTRIES);

        clock.advance(Duration.ofMinutes(15));
        service.tryAttempt("alice", ADDRESS);
        assertThat(service.size()).isEqualTo(1);
    }
}
