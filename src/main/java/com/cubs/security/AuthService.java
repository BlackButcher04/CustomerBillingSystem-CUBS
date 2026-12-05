package com.cubs.security;

import com.cubs.domain.security.AppUser;
import com.cubs.domain.security.UserStatus;
import com.cubs.repository.AppUserRepository;
import com.cubs.service.AuditService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    public static final int MAX_FAILED_ATTEMPTS = 5;
    public static final Duration LOCK_DURATION = Duration.ofMinutes(15);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final PermissionService permissions;
    private final SessionContext session;
    private final AuditService audit;

    public AuthService(AppUserRepository users,
                       PasswordEncoder passwordEncoder,
                       PermissionService permissions,
                       SessionContext session,
                       AuditService audit) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.permissions = permissions;
        this.session = session;
        this.audit = audit;
    }

    public AppUser login(String username, String password) {
        String candidate = username == null ? "" : username.trim();
        if (candidate.isEmpty() || password == null || password.isEmpty()) {
            throw new AuthException("Username and Password are required.");
        }

        AppUser user = users.findByUsernameIgnoreCase(candidate).orElse(null);
        if (user == null) {
            audit.loginFailure(candidate, "unknown username");
            throw new AuthException("Invalid username or password.");
        }

        if (user.getStatus() == UserStatus.INACTIVE) {
            audit.loginFailure(candidate, "inactive account");
            throw new AuthException("This account is inactive. Please contact the administrator.");
        }

        LocalDateTime now = LocalDateTime.now();
        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(now)) {
            audit.loginFailure(candidate, "account locked");
            throw new AuthException("Account locked. Try again after "
                    + TIME.format(user.getLockedUntil()) + ".");
        }
        if (user.getLockedUntil() != null) {
            // The previous lock has expired; give the account a fresh start.
            user.setLockedUntil(null);
            user.setFailedLoginCount(0);
        }

        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            int failed = user.getFailedLoginCount() + 1;
            user.setFailedLoginCount(failed);

            if (failed >= MAX_FAILED_ATTEMPTS) {
                user.setLockedUntil(now.plus(LOCK_DURATION));
                users.save(user);
                audit.loginFailure(candidate, "locked after " + failed + " failed attempts");
                throw new AuthException("Account locked for 15 minutes after "
                        + MAX_FAILED_ATTEMPTS + " failed attempts.");
            }

            users.save(user);
            audit.loginFailure(candidate, "invalid password");
            throw new AuthException("Invalid username or password.");
        }

        user.setFailedLoginCount(0);
        user.setLockedUntil(null);
        user.setLastLoginAt(now);
        users.save(user);

        session.start(user, permissions.loadFor(user));
        audit.loginSuccess(user);
        log.info("User '{}' signed in as {}", user.getUsername(), user.getRole());
        return user;
    }

    @Transactional
    public void changePassword(String newPassword, String confirmPassword) {
        AppUser user = session.getUser();
        if (user == null) {
            throw new AuthException("Your session has expired. Please sign in again.");
        }
        if (newPassword == null || !newPassword.equals(confirmPassword)) {
            throw new AuthException("The new passwords do not match.");
        }

        List<String> errors = PasswordPolicy.validate(newPassword);
        if (!errors.isEmpty()) {
            throw new AuthException(String.join(" ", errors));
        }

        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.setMustChangePassword(false);
        user.setUpdatedAt(LocalDateTime.now());
        users.save(user);

        audit.passwordChanged(user);
        log.info("User '{}' changed their password", user.getUsername());
    }

    public void logout() {
        AppUser user = session.getUser();
        if (user != null) {
            audit.logout(user);
            log.info("User '{}' signed out", user.getUsername());
        }
        session.clear();
    }
}
