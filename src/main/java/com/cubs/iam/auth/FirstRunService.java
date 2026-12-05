package com.cubs.iam.auth;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.ErrorCode;
import com.cubs.core.security.ModuleCode;
import com.cubs.iam.audit.AuditAction;
import com.cubs.iam.audit.AuditEvent;
import com.cubs.iam.audit.AuditService;
import com.cubs.iam.domain.AppUser;
import com.cubs.iam.domain.Role;
import com.cubs.iam.domain.UserStatus;
import com.cubs.iam.repository.AppUserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * First-run setup: creates the very first administrator.
 *
 * <p>Previously a fixed {@code admin}/{@code Admin@123} account was created automatically and the
 * password was published in the README, which is fine for a demo and wrong for anything real —
 * every installation would start with the same known credentials.</p>
 *
 * <p>Now the first administrator is created interactively, with a password the installer chooses,
 * so no default password exists anywhere. The account is not flagged
 * {@code must_change_password}, because the person who set it is the person using it.</p>
 */
@Service
public class FirstRunService {

    /** @param password chosen here, so it must satisfy {@link PasswordPolicy} */
    public record Form(String fullName, String username, String email, String password,
                       String confirmPassword) {
    }

    private final AppUserRepository users;
    private final PasswordHasher hasher;
    private final AuditService audit;
    private final Clock clock;

    public FirstRunService(AppUserRepository users, PasswordHasher hasher,
                           AuditService audit, Clock clock) {
        this.users = users;
        this.hasher = hasher;
        this.audit = audit;
        this.clock = clock;
    }

    /** True only while the database holds no accounts at all. */
    @Transactional(readOnly = true)
    public boolean isSetupRequired() {
        return users.count() == 0;
    }

    @Transactional
    public AppUser createAdministrator(Form rawForm) {
        Form form = trim(rawForm);
        if (isBlank(form.fullName()) || isBlank(form.username()) || isBlank(form.email())) {
            throw new CubsException(ErrorCode.USER_INCOMPLETE);
        }

        List<String> problems = PasswordPolicy.validate(form.password());
        if (!problems.isEmpty()) {
            throw new CubsException(ErrorCode.PASSWORD_POLICY, String.join(" ", problems));
        }
        if (!form.password().equals(form.confirmPassword())) {
            throw new CubsException(ErrorCode.PASSWORD_MISMATCH);
        }

        // Checked last, so the user is told what is wrong with their input before being told the
        // system is already set up. The screen is only reachable on an empty database, but the
        // service refuses anyway: a later administrator must come through Manage User.
        if (!isSetupRequired()) {
            throw new CubsException(ErrorCode.USER_IN_USE,
                    "Accounts already exist. Add administrators through Manage User.");
        }

        AppUser admin = new AppUser();
        admin.setUsername(form.username());
        admin.setFullName(form.fullName());
        admin.setEmail(form.email());
        admin.setRole(Role.ADMIN);
        admin.setStatus(UserStatus.ACTIVE);
        admin.setPasswordHash(hasher.hash(form.password()));
        // Deliberately false: the person configuring the system chose this password.
        admin.setMustChangePassword(false);
        admin.setCreatedAt(LocalDateTime.now(clock));
        users.save(admin);

        audit.record(AuditEvent.of(ModuleCode.USER_MANAGEMENT, AuditAction.USER_CREATED)
                .actor(admin.getUserId(), admin.getUsername(), admin.getRole().name())
                .description("Created the first administrator '" + admin.getUsername()
                        + "' during first-run setup")
                .newValues("username=" + admin.getUsername() + ", role=ADMIN, status=ACTIVE"));

        return admin;
    }

    private static Form trim(Form form) {
        return new Form(trimToNull(form.fullName()), trimToNull(form.username()),
                trimToNull(form.email()), form.password(), form.confirmPassword());
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
