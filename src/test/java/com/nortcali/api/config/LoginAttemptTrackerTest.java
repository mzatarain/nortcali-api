package com.nortcali.api.config;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

class LoginAttemptTrackerTest {

    private LoginAttemptTracker tracker;

    @BeforeEach
    void setUp() {
        tracker = new LoginAttemptTracker();
        ReflectionTestUtils.setField(tracker, "maxFailures", 3);
        ReflectionTestUtils.setField(tracker, "lockMinutes", 15L);
    }

    @Test
    void bloqueaAlLlegarAlMaximo_yAvisaUnaSolaVez() {
        assertThat(tracker.recordFailure("a@x.com")).isFalse();
        assertThat(tracker.recordFailure("a@x.com")).isFalse();
        assertThat(tracker.isLocked("a@x.com")).isFalse();

        assertThat(tracker.recordFailure("a@x.com")).isTrue();
        assertThat(tracker.isLocked("a@x.com")).isTrue();
    }

    @Test
    void ignoraMayusculasYEspacios() {
        tracker.recordFailure("A@X.com");
        tracker.recordFailure(" a@x.com ");
        tracker.recordFailure("a@x.COM");

        assertThat(tracker.isLocked("a@x.com")).isTrue();
    }

    @Test
    void resetLiberaLaCuenta_yNoAfectaAOtras() {
        tracker.recordFailure("a@x.com");
        tracker.recordFailure("a@x.com");
        tracker.recordFailure("a@x.com");
        tracker.recordFailure("b@x.com");

        tracker.reset("a@x.com");

        assertThat(tracker.isLocked("a@x.com")).isFalse();
        assertThat(tracker.isLocked("b@x.com")).isFalse();
    }
}
