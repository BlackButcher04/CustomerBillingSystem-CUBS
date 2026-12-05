package com.cubs.iam.auth;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.ErrorCode;
import com.cubs.core.security.SessionContext;
import com.cubs.iam.audit.AuditAction;
import com.cubs.iam.audit.AuditTrailRepository;
import com.cubs.iam.domain.AppUser;
import com.cubs.iam.domain.Role;
import com.cubs.iam.domain.UserStatus;
import com.cubs.iam.repository.AppUserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * CUBS_01, against the real database.
 *
 * <p>Every test runs inside a transaction that is rolled back, so it can create accounts freely
 * without disturbing the seeded data. Usernames are uniquely generated for the same reason.</p>
 */
@SpringBootTest
@Transactional
class AuthServiceTest {

    @Autowired private AuthService authService;
    @Autowired private AppUserRepository users;
    @Autowired private PasswordHasher hasher;
    @Autowired private SessionContext session;
    @Autowired private AuditTrailRepository audit;
    @Autowired private LockoutPolicy lockout;
    @Autowired private Clock clock;

    @BeforeEach
    void clearSession() {
        session.clear();
    }

    @AfterEach
    void release() {
        session.clear();
    }

    // ------------------------------------------------------------------ basic flow

    @Test
    @DisplayName("Correct credentials sign the user in and load the role's rights")
    void signsInWithCorrectCredentials() {
        AppUser user = createUser(Role.ADMIN, UserStatus.ACTIVE, "Secret@123", false);

        LoginResult result = authService.login(user.getUsername(), "Secret@123");

        assertThat(session.isAuthenticated()).isTrue();
        assertThat(result.user().username()).isEqualTo(user.getUsername());
        assertThat(result.user().isAdmin()).isTrue();
        assertThat(result.mustChangePassword()).isFalse();
        assertThat(result.user().rights()).isNotEmpty();
        assertThat(user.getLastLoginAt()).isNotNull();
    }

    @Test
    @DisplayName("A temporary password is reported so the change screen can be forced")
    void reportsPasswordChangeRequired() {
        AppUser user = createUser(Role.USER, UserStatus.ACTIVE, "Temp@1234", true);

        LoginResult result = authService.login(user.getUsername(), "Temp@1234");

        assertThat(result.mustChangePassword()).isTrue();
    }

    @Test
    @DisplayName("Signing in is written to the audit trail")
    void recordsLoginInAuditTrail() {
        AppUser user = createUser(Role.USER, UserStatus.ACTIVE, "Secret@123", false);
        long before = audit.count();

        authService.login(user.getUsername(), "Secret@123");

        assertThat(audit.count()).isEqualTo(before + 1);
        assertThat(latestAction()).isEqualTo(AuditAction.LOGIN.code());
    }

    // ------------------------------------------------------------------ exceptional flows

    @Test
    @DisplayName("E-1: empty username or password is rejected and the counter is not touched")
    void rejectsEmptyCredentialsWithoutCounting() {
        AppUser user = createUser(Role.USER, UserStatus.ACTIVE, "Secret@123", false);

        assertThatThrownBy(() -> authService.login(user.getUsername(), ""))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.EMPTY_CREDENTIALS);

        assertThatThrownBy(() -> authService.login("", "Secret@123"))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.EMPTY_CREDENTIALS);

        assertThat(user.getFailedLoginCount()).isZero();
    }

    @Test
    @DisplayName("E-2: a wrong password is rejected and increments the failed counter")
    void rejectsWrongPasswordAndCounts() {
        AppUser user = createUser(Role.USER, UserStatus.ACTIVE, "Secret@123", false);

        assertThatThrownBy(() -> authService.login(user.getUsername(), "Wrong@123"))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.INVALID_CREDENTIALS);

        assertThat(user.getFailedLoginCount()).isEqualTo(1);
        assertThat(session.isAuthenticated()).isFalse();
    }

    @Test
    @DisplayName("E-2: an unknown username produces the same message as a wrong password")
    void unknownUsernameLooksIdentical() {
        assertThatThrownBy(() -> authService.login("no-such-user-" + UUID.randomUUID(), "Whatever@1"))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.INVALID_CREDENTIALS);
    }

    @Test
    @DisplayName("Five wrong attempts lock the account for the configured window")
    void locksAfterMaxFailedAttempts() {
        AppUser user = createUser(Role.USER, UserStatus.ACTIVE, "Secret@123", false);

        for (int attempt = 1; attempt <= lockout.maxFailedAttempts(); attempt++) {
            assertThatThrownBy(() -> authService.login(user.getUsername(), "Wrong@123"))
                    .isInstanceOf(CubsException.class);
        }

        assertThat(user.getLockedUntil())
                .isNotNull()
                .isAfter(LocalDateTime.now(clock));

        assertThatThrownBy(() -> authService.login(user.getUsername(), "Secret@123"))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.ACCOUNT_LOCKED);
    }

    @Test
    @DisplayName("An inactive account cannot sign in")
    void rejectsInactiveAccount() {
        AppUser user = createUser(Role.USER, UserStatus.INACTIVE, "Secret@123", false);

        assertThatThrownBy(() -> authService.login(user.getUsername(), "Secret@123"))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.ACCOUNT_INACTIVE);
    }

    // ------------------------------------------------------------------ password change

    @Test
    @DisplayName("Changing the password stores a new hash and clears the must-change flag")
    void changesPassword() {
        AppUser user = createUser(Role.USER, UserStatus.ACTIVE, "Temp@1234", true);
        authService.login(user.getUsername(), "Temp@1234");

        authService.changePassword("Fresh@9876", "Fresh@9876");

        assertThat(user.isMustChangePassword()).isFalse();
        assertThat(hasher.matches("Fresh@9876", user.getPasswordHash())).isTrue();
        assertThat(hasher.matches("Temp@1234", user.getPasswordHash())).isFalse();
    }

    @Test
    @DisplayName("A password that breaks the policy is rejected with the reasons")
    void rejectsWeakPassword() {
        AppUser user = createUser(Role.USER, UserStatus.ACTIVE, "Temp@1234", true);
        authService.login(user.getUsername(), "Temp@1234");

        assertThatThrownBy(() -> authService.changePassword("weak", "weak"))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.PASSWORD_POLICY);

        assertThat(user.isMustChangePassword()).isTrue();
    }

    @Test
    @DisplayName("Confirmation must match")
    void rejectsMismatchedConfirmation() {
        AppUser user = createUser(Role.USER, UserStatus.ACTIVE, "Temp@1234", true);
        authService.login(user.getUsername(), "Temp@1234");

        assertThatThrownBy(() -> authService.changePassword("Fresh@9876", "Fresh@9999"))
                .isInstanceOf(CubsException.class)
                .extracting(failure -> ((CubsException) failure).code())
                .isEqualTo(ErrorCode.PASSWORD_MISMATCH);
    }

    @Test
    @DisplayName("Signing out records the action and clears the session")
    void signsOut() {
        AppUser user = createUser(Role.USER, UserStatus.ACTIVE, "Secret@123", false);
        authService.login(user.getUsername(), "Secret@123");

        authService.signOut();

        assertThat(session.isAuthenticated()).isFalse();
        assertThat(latestAction()).isEqualTo(AuditAction.LOGOUT.code());
    }

    // ------------------------------------------------------------------ helpers

    private AppUser createUser(Role role, UserStatus status, String password, boolean mustChange) {
        AppUser user = new AppUser();
        user.setUsername("t-" + UUID.randomUUID().toString().substring(0, 12));
        user.setFullName("Test " + role.label());
        user.setEmail(user.getUsername() + "@cubs.test");
        user.setRole(role);
        user.setStatus(status);
        user.setPasswordHash(hasher.hash(password));
        user.setMustChangePassword(mustChange);
        user.setCreatedAt(LocalDateTime.now(clock));
        return users.saveAndFlush(user);
    }

    private String latestAction() {
        return audit.findTopByOrderByAuditIdDesc()
                .orElseThrow()
                .getActionType();
    }
}
