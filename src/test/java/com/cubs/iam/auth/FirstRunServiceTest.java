package com.cubs.iam.auth;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.ErrorCode;
import com.cubs.iam.repository.AppUserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * First-run setup.
 *
 * <p>The test database already holds accounts, so the happy path cannot run here — it is
 * exercised by starting the application against an empty database. What is tested is every rule
 * the screen relies on, plus the guard that keeps this door shut once the system is in use.</p>
 */
@SpringBootTest
@Transactional
class FirstRunServiceTest {

    @Autowired private FirstRunService firstRunService;
    @Autowired private AppUserRepository users;

    @Test
    @DisplayName("Setup is not required once any account exists")
    void setupNotRequiredOnAPopulatedDatabase() {
        assertThat(users.count()).isPositive();
        assertThat(firstRunService.isSetupRequired()).isFalse();
    }

    @Test
    @DisplayName("E-1: the name, username and e-mail are required")
    void requiresEveryIdentityField() {
        assertThatThrownBy(() -> firstRunService.createAdministrator(
                new FirstRunService.Form("", "boss", "boss@cubs.test", "Secret@123", "Secret@123")))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.USER_INCOMPLETE);
    }

    @Test
    @DisplayName("The chosen password must satisfy the password policy")
    void requiresAStrongPassword() {
        assertThatThrownBy(() -> firstRunService.createAdministrator(
                new FirstRunService.Form("Boss", "boss", "boss@cubs.test", "weak", "weak")))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.PASSWORD_POLICY);
    }

    @Test
    @DisplayName("The confirmation must match")
    void requiresMatchingConfirmation() {
        assertThatThrownBy(() -> firstRunService.createAdministrator(
                new FirstRunService.Form("Boss", "boss", "boss@cubs.test", "Secret@123", "Secret@999")))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.PASSWORD_MISMATCH);
    }

    @Test
    @DisplayName("A second administrator cannot be created through this door")
    void refusesOnceSetUp() {
        assertThatThrownBy(() -> firstRunService.createAdministrator(
                new FirstRunService.Form("Second Boss", "boss2", "boss2@cubs.test", "Secret@123", "Secret@123")))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.USER_IN_USE);
    }
}
