package com.velaris.pms.dashboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;

import org.junit.jupiter.api.Test;

import com.velaris.pms.service.BusinessRuleException;

/** Dashboard login without Spring: right and wrong passwords, and the limit on wrong attempts. */
class StaffLoginTests {

    private final StaffLogin login = new StaffLogin("reception", "s3cret-pass", Clock.systemUTC());

    @Test
    void rightNameAndPasswordSignIn() {
        assertThat(login.login("10.0.0.1", "reception", "s3cret-pass")).isEqualTo("reception");
    }

    @Test
    void wrongPasswordIsRefused() {
        assertThatThrownBy(() -> login.login("10.0.0.2", "reception", "wrong"))
                .isInstanceOf(BusinessRuleException.class)
                .hasFieldOrPropertyWithValue("code", "WRONG_LOGIN");
    }

    @Test
    void afterFiveWrongAttemptsEvenTheRightPasswordWaits() {
        for (int i = 0; i < StaffLogin.MAX_FAILURES; i++) {
            assertThatThrownBy(() -> login.login("10.0.0.3", "reception", "guess"))
                    .hasFieldOrPropertyWithValue("code", "WRONG_LOGIN");
        }
        assertThatThrownBy(() -> login.login("10.0.0.3", "reception", "s3cret-pass"))
                .hasFieldOrPropertyWithValue("code", "TOO_MANY_ATTEMPTS");
        assertThat(login.login("10.0.0.4", "reception", "s3cret-pass")).isEqualTo("reception");
    }

    @Test
    void withoutPasswordLoginIsDisabled() {
        assertThat(new StaffLogin("reception", "", Clock.systemUTC()).enabled()).isFalse();
    }
}
