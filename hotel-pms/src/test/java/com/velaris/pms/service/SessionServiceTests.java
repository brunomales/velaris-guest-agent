package com.velaris.pms.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** Conversation memory: verification, failed attempts, lock and reset. Each test uses its own conversation ID. */
@SpringBootTest
class SessionServiceTests {

    @Autowired SessionService sessions;

    @Test
    void messageWithoutIdentityDetailsIsNotCounted() {
        SessionView v = sessions.identify("t-none", null, null, null);
        assertThat(v.attempted()).isFalse();
        assertThat(v.failedAttempts()).isZero();
    }

    @Test
    void successfulVerificationIsRemembered() {
        SessionView v = sessions.identify("t-ok", "204", null, "Muller");
        assertThat(v.verifiedNow()).isTrue();
        assertThat(v.guestFirstName()).isEqualTo("Anna");

        SessionView later = sessions.identify("t-ok", null, null, null);
        assertThat(later.verified()).isTrue();
        assertThat(later.reservationId()).isEqualTo("R001");
    }

    @Test
    void twoFailedAttemptsLockTheConversation() {
        sessions.identify("t-lock", "204", null, "Wrong");
        SessionView second = sessions.identify("t-lock", "204", null, "Wrong");
        assertThat(second.locked()).isTrue();

        // Even correct details are refused while locked
        SessionView third = sessions.identify("t-lock", "204", null, "Müller");
        assertThat(third.verified()).isFalse();
        assertThat(third.locked()).isTrue();
    }

    @Test
    void resetForgetsEverything() {
        sessions.identify("t-reset", "204", null, "Müller");
        sessions.reset("t-reset");
        SessionView v = sessions.get("t-reset");
        assertThat(v.verified()).isFalse();
        assertThat(v.failedAttempts()).isZero();
    }
}
