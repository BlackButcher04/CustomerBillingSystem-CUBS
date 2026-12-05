package com.cubs.iam.auth;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.ErrorCode;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.core.security.SignedInUser;
import com.cubs.iam.audit.AuditAction;
import com.cubs.iam.audit.AuditEvent;
import com.cubs.iam.audit.AuditService;
import com.cubs.iam.access.PermissionService;
import com.cubs.iam.domain.AppUser;
import com.cubs.iam.domain.UserStatus;
import com.cubs.iam.repository.AppUserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Sign-in, sign-out and password change — use case CUBS_01.
 *
 * <p>Flow order follows CUBS_01 basic flow exactly: validate empty fields first (E-1, no counter
 * change), then verify credentials (E-2, counter changes), then resolve the role's rights and
 * only then create the session.</p>
 */
@Service
public class AuthService {

    /**
     * Authentication events are filed under User Management because the audit trail's module
     * filter must stay meaningful and the schema offers no dedicated sign-in module.
     */
    private static final ModuleCode AUTH_MODULE = ModuleCode.USER_MANAGEMENT;

    private final AppUserRepository users;
    private final PasswordHasher hasher;
    private final LockoutPolicy lockout;
    private final PermissionService permissions;
    private final SessionContext session;
    private final AuditService audit;
    private final Clock clock;

    public AuthService(AppUserRepository users,
                       PasswordHasher hasher,
                       LockoutPolicy lockout,
                       PermissionService permissions,
                       SessionContext session,
                       AuditService audit,
                       Clock clock) {
        this.users = users;
        this.hasher = hasher;
        this.lockout = lockout;
        this.permissions = permissions;
        this.session = session;
        this.audit = audit;
        this.clock = clock;
    }

    /**
     * CUBS_01 basic flow.
     *
     * @throws CubsException with {@link ErrorCode#EMPTY_CREDENTIALS},
     *                       {@link ErrorCode#INVALID_CREDENTIALS},
     *                       {@link ErrorCode#ACCOUNT_LOCKED} or
     *                       {@link ErrorCode#ACCOUNT_INACTIVE}
     */
    @Transactional
    public LoginResult login(String username, String password) {
        String name = username == null ? "" : username.trim();
        String secret = password == null ? "" : password;

        // E-1: empty credentials are rejected before the database is touched, and the failed
        // login counter is explicitly not increased (CUBS_01_03).
        if (name.isEmpty() || secret.isEmpty()) {
            throw new CubsException(ErrorCode.EMPTY_CREDENTIALS);
        }

        AppUser user = users.findByUsernameIgnoreCase(name).orElse(null);
        if (user == null) {
            // E-2. Nothing can be counted because there is no account, but the attempt is
            // still worth recording.
            audit.record(AuditEvent.of(AUTH_MODULE, AuditAction.LOGIN_FAILED)
                    .actor(null, name, null)
                    .description("Sign-in attempted for an unknown username"));
            throw new CubsException(ErrorCode.INVALID_CREDENTIALS);
        }

        LocalDateTime now = LocalDateTime.now(clock);

        if (user.isLockedAt(now)) {
            throw new CubsException(ErrorCode.ACCOUNT_LOCKED, user.getLockedUntil().toString());
        }
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new CubsException(ErrorCode.ACCOUNT_INACTIVE);
        }
        if (!hasher.matches(secret, user.getPasswordHash())) {
            recordFailure(user, now);
            // E-2: the message is deliberately identical to the unknown-username case.
            throw new CubsException(ErrorCode.INVALID_CREDENTIALS);
        }

        user.setFailedLoginCount(0);
        user.setLockedUntil(null);
        user.setLastLoginAt(now);
        users.save(user);

        SignedInUser principal = new SignedInUser(
                user.getUserId(),
                user.getUsername(),
                user.getFullName(),
                user.getRole().name(),
                permissions.effectiveRights(user.getRole(), user.getUserId()));
        session.signIn(principal);

        audit.record(AuditEvent.of(AUTH_MODULE, AuditAction.LOGIN)
                .description("Signed in as " + user.getRole().label()));

        return new LoginResult(principal, user.isMustChangePassword());
    }

    /**
     * Sets a new password for the signed-in user.
     *
     * <p>No current-password field is requested: identity was already proven by the sign-in that
     * created this session, and the forced-change path exists precisely because the user holds a
     * temporary password they should not have to retype.</p>
     */
    @Transactional
    public void changePassword(String newPassword, String confirmPassword) {
        SignedInUser principal = session.require();

        List<String> problems = PasswordPolicy.validate(newPassword);
        if (!problems.isEmpty()) {
            throw new CubsException(ErrorCode.PASSWORD_POLICY, String.join(" ", problems));
        }
        if (!newPassword.equals(confirmPassword)) {
            throw new CubsException(ErrorCode.PASSWORD_MISMATCH);
        }

        AppUser user = users.findById(principal.userId())
                .orElseThrow(() -> new CubsException(ErrorCode.UNEXPECTED, "Account no longer exists"));

        user.setPasswordHash(hasher.hash(newPassword));
        user.setMustChangePassword(false);
        user.setUpdatedAt(LocalDateTime.now(clock));
        user.setUpdatedBy(principal.userId());
        users.save(user);

        audit.record(AuditEvent.of(AUTH_MODULE, AuditAction.PASSWORD_CHANGED)
                .description("Password changed by the account holder"));
    }

    /** Records the sign-out, then drops the session so the next user starts clean. */
    @Transactional
    public void signOut() {
        if (!session.isAuthenticated()) {
            return;
        }
        audit.record(AuditEvent.of(AUTH_MODULE, AuditAction.LOGOUT).description("Signed out"));
        session.clear();
    }

    private void recordFailure(AppUser user, LocalDateTime now) {
        int failures = user.getFailedLoginCount() + 1;

        if (failures >= lockout.maxFailedAttempts()) {
            user.setFailedLoginCount(0);
            user.setLockedUntil(now.plus(lockout.lockDuration()));
        } else {
            user.setFailedLoginCount(failures);
        }
        users.save(user);

        audit.record(AuditEvent.of(AUTH_MODULE, AuditAction.LOGIN_FAILED)
                .actor(user.getUserId(), user.getUsername(), user.getRole().name())
                .description("Incorrect password, attempt " + failures
                        + " of " + lockout.maxFailedAttempts())
                .newValues("failed_login_count=" + user.getFailedLoginCount()
                        + (user.getLockedUntil() == null ? "" : ", locked_until=" + user.getLockedUntil())));
    }
}
