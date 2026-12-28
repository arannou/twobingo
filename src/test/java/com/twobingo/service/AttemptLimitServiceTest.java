package com.twobingo.service;

import com.twobingo.service.AttemptLimitService.Action;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class AttemptLimitServiceTest {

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
    private final AttemptLimitService service = new AttemptLimitService(clock);

    private void fail(int times) {
        for (int i = 0; i < times; i++) {
            assertThat(service.tryAttempt(Action.LOGIN, "alice", ADDRESS)).isTrue();
        }
    }

    @Test
    void afterFiveFailures_onlyThisUsernameAndAddressAreBlocked() {
        fail(5);

        assertThat(service.tryAttempt(Action.LOGIN, "alice", ADDRESS)).isFalse();
        assertThat(service.tryAttempt(Action.LOGIN, "alice", "203.0.113.2")).isTrue();
        assertThat(service.tryAttempt(Action.LOGIN, "bob", ADDRESS)).isTrue();
    }

    @Test
    void block_ends15MinutesAfterTheLastFailure_evenWithNewTries() {
        fail(5);
        clock.advance(Duration.ofMinutes(15).minusSeconds(1));
        assertThat(service.tryAttempt(Action.LOGIN, "alice", ADDRESS)).isFalse();

        clock.advance(Duration.ofSeconds(1));

        fail(5);
        assertThat(service.tryAttempt(Action.LOGIN, "alice", ADDRESS)).isFalse();
    }

    @Test
    void reset_startsFromZero() {
        fail(4);
        service.reset(Action.LOGIN, "alice", ADDRESS);

        fail(5);
        assertThat(service.tryAttempt(Action.LOGIN, "alice", ADDRESS)).isFalse();
    }

    @Test
    void counters_areLimitedAndRemovedWhenExpired() {
        for (int i = 0; i < AttemptLimitService.MAX_ENTRIES + 10; i++) {
            service.tryAttempt(Action.LOGIN, "user-" + i, ADDRESS);
        }
        assertThat(service.size(Action.LOGIN)).isEqualTo(AttemptLimitService.MAX_ENTRIES);

        clock.advance(Duration.ofMinutes(15));
        service.tryAttempt(Action.LOGIN, "alice", ADDRESS);
        assertThat(service.size(Action.LOGIN)).isEqualTo(1);
    }

    @Test
    void eachAction_hasItsOwnLimitAndCounters() {
        for (Action action : Action.values()) {
            for (int i = 0; i < action.getMaxAttempts(); i++) {
                assertThat(service.tryAttempt(action, "x", ADDRESS)).as(action + " " + i).isTrue();
            }
            assertThat(service.tryAttempt(action, "x", ADDRESS)).as(action + " blocked").isFalse();
        }
        assertThat(Action.LOGIN.getMaxAttempts()).isEqualTo(5);
        assertThat(Action.REGISTER.getMaxAttempts()).isEqualTo(10);
        assertThat(Action.JOIN.getMaxAttempts()).isEqualTo(3);
    }
}
