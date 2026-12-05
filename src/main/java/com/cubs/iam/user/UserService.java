package com.cubs.iam.user;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.ErrorCode;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.core.security.SignedInUser;
import com.cubs.iam.audit.AuditAction;
import com.cubs.iam.audit.AuditEvent;
import com.cubs.iam.audit.AuditService;
import com.cubs.iam.auth.CredentialDelivery;
import com.cubs.iam.auth.PasswordHasher;
import com.cubs.iam.auth.PasswordPolicy;
import com.cubs.iam.auth.TemporaryPasswords;
import com.cubs.iam.domain.AppUser;
import com.cubs.iam.domain.Role;
import com.cubs.iam.domain.UserStatus;
import com.cubs.iam.repository.AppUserRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Account administration — use case CUBS_07.
 *
 * <p>Two invariants are enforced here that the specification only implies, because violating
 * either would leave the system unusable rather than merely incorrect:</p>
 * <ul>
 *   <li>an administrator cannot deactivate their own account mid-session;</li>
 *   <li>the last active administrator cannot be deactivated or demoted.</li>
 * </ul>
 */
@Service
public class UserService {

    /** CUBS_07 constraint: "the system shall support up to one hundred (100) user accounts". */
    static final int MAX_ACCOUNTS = 100;

    private final AppUserRepository users;
    private final PasswordHasher hasher;
    private final CredentialDelivery delivery;
    private final AuditService audit;
    private final SessionContext session;
    private final Clock clock;

    public UserService(AppUserRepository users,
                       PasswordHasher hasher,
                       CredentialDelivery delivery,
                       AuditService audit,
                       SessionContext session,
                       Clock clock) {
        this.users = users;
        this.hasher = hasher;
        this.delivery = delivery;
        this.audit = audit;
        this.session = session;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<AppUser> search(String text, Role role, UserStatus status) {
        Specification<AppUser> filter = (root, query, cb) -> {
            List<Predicate> conditions = new ArrayList<>();
            if (text != null && !text.isBlank()) {
                String pattern = "%" + text.trim().toLowerCase() + "%";
                conditions.add(cb.or(
                        cb.like(cb.lower(root.get("username")), pattern),
                        cb.like(cb.lower(root.get("fullName")), pattern),
                        cb.like(cb.lower(root.get("email")), pattern)));
            }
            if (role != null) {
                conditions.add(cb.equal(root.get("role"), role));
            }
            if (status != null) {
                conditions.add(cb.equal(root.get("status"), status));
            }
            return conditions.isEmpty()
                    ? cb.conjunction()
                    : cb.and(conditions.toArray(Predicate[]::new));
        };
        return users.findAll(filter, Sort.by("username"));
    }

    @Transactional(readOnly = true)
    public List<AppUser> all() {
        return users.findAll(Sort.by("username"));
    }

    @Transactional
    public AppUser create(UserForm rawForm) {
        UserForm form = rawForm.trimmed();
        validateMandatory(form, true);

        if (users.count() >= MAX_ACCOUNTS) {
            throw new CubsException(ErrorCode.USER_INCOMPLETE,
                    "The system supports up to " + MAX_ACCOUNTS + " user accounts.");
        }
        // E-2: one message covers both collisions, as the specification words it.
        if (users.existsByUsernameIgnoreCase(form.username()) || users.existsByEmailIgnoreCase(form.email())) {
            throw new CubsException(ErrorCode.DUPLICATE_USERNAME);
        }
        requirePasswordPolicy(form.password());

        SignedInUser actor = session.require();
        LocalDateTime now = LocalDateTime.now(clock);

        AppUser user = new AppUser();
        user.setUsername(form.username());
        user.setFullName(form.fullName());
        user.setEmail(form.email());
        user.setContactNumber(form.contactNumber());
        user.setRole(form.role());
        user.setStatus(UserStatus.ACTIVE);
        user.setPasswordHash(hasher.hash(form.password()));
        // The administrator chose this password and sent it, so the holder must replace it.
        user.setMustChangePassword(true);
        user.setCreatedAt(now);
        user.setCreatedBy(actor.userId());
        users.save(user);

        delivery.sendNewAccount(user, form.password());

        audit.record(AuditEvent.of(ModuleCode.USER_MANAGEMENT, AuditAction.USER_CREATED)
                .description("Created account '" + user.getUsername() + "' with role " + form.role().label())
                .newValues("username=" + user.getUsername()
                        + ", role=" + user.getRole()
                        + ", status=" + user.getStatus()));

        return user;
    }

    @Transactional
    public AppUser update(Integer userId, UserForm rawForm) {
        UserForm form = rawForm.trimmed();
        validateMandatory(form, false);

        AppUser user = users.findById(userId)
                .orElseThrow(() -> new CubsException(ErrorCode.UNEXPECTED, "The account no longer exists."));

        if (users.existsByUsernameIgnoreCaseAndUserIdNot(form.username(), userId)
                || users.existsByEmailIgnoreCaseAndUserIdNot(form.email(), userId)) {
            throw new CubsException(ErrorCode.DUPLICATE_USERNAME);
        }
        if (user.getRole() == Role.ADMIN && form.role() != Role.ADMIN) {
            requireAnotherAdmin(userId);
        }

        String before = "username=" + user.getUsername()
                + ", name=" + user.getFullName()
                + ", email=" + user.getEmail()
                + ", role=" + user.getRole();

        user.setUsername(form.username());
        user.setFullName(form.fullName());
        user.setEmail(form.email());
        user.setContactNumber(form.contactNumber());
        user.setRole(form.role());
        user.setUpdatedAt(LocalDateTime.now(clock));
        user.setUpdatedBy(session.require().userId());
        users.save(user);

        audit.record(AuditEvent.of(ModuleCode.USER_MANAGEMENT, AuditAction.USER_UPDATED)
                .description("Updated account '" + user.getUsername() + "'")
                .oldValues(before)
                .newValues("username=" + user.getUsername()
                        + ", name=" + user.getFullName()
                        + ", email=" + user.getEmail()
                        + ", role=" + user.getRole()));

        return user;
    }

    /**
     * CUBS_07 rule: "a user account that is referred to by a sales document or by an audit trail
     * record cannot be deleted, and it is deactivated instead."
     */
    @Transactional
    public void deactivate(Integer userId) {
        SignedInUser actor = session.require();
        if (actor.userId().equals(userId)) {
            throw new CubsException(ErrorCode.USER_IN_USE,
                    "You cannot deactivate the account you are signed in with.");
        }

        AppUser user = users.findById(userId)
                .orElseThrow(() -> new CubsException(ErrorCode.UNEXPECTED, "The account no longer exists."));

        if (user.getStatus() == UserStatus.INACTIVE) {
            return;
        }
        if (user.getRole() == Role.ADMIN) {
            requireAnotherAdmin(userId);
        }

        user.setStatus(UserStatus.INACTIVE);
        user.setUpdatedAt(LocalDateTime.now(clock));
        user.setUpdatedBy(actor.userId());
        users.save(user);

        audit.record(AuditEvent.of(ModuleCode.USER_MANAGEMENT, AuditAction.USER_DEACTIVATED)
                .description("Deactivated account '" + user.getUsername() + "'")
                .oldValues("status=ACTIVE")
                .newValues("status=INACTIVE"));
    }

    /**
     * CUBS_07 A-2: generates a temporary password, stores its hash, and requires a new password
     * at the next sign-in.
     *
     * @return the temporary password, so the dialog can show it to the administrator
     */
    @Transactional
    public String resetPassword(Integer userId) {
        AppUser user = users.findById(userId)
                .orElseThrow(() -> new CubsException(ErrorCode.UNEXPECTED, "The account no longer exists."));

        String temporary = TemporaryPasswords.generate();
        user.setPasswordHash(hasher.hash(temporary));
        user.setMustChangePassword(true);
        user.setFailedLoginCount(0);
        user.setLockedUntil(null);
        user.setUpdatedAt(LocalDateTime.now(clock));
        user.setUpdatedBy(session.require().userId());
        users.save(user);

        delivery.sendTemporaryPassword(user, temporary);

        audit.record(AuditEvent.of(ModuleCode.USER_MANAGEMENT, AuditAction.PASSWORD_RESET)
                .description("Reset the password of '" + user.getUsername() + "'")
                .newValues("must_change_password=TRUE"));

        return temporary;
    }

    @Transactional(readOnly = true)
    public List<AppUser> active() {
        return users.findAll(
                (root, query, cb) -> cb.equal(root.get("status"), UserStatus.ACTIVE),
                Sort.by("username"));
    }

    private void validateMandatory(UserForm form, boolean creating) {
        if (isBlank(form.fullName()) || isBlank(form.username()) || isBlank(form.email()) || form.role() == null) {
            throw new CubsException(ErrorCode.USER_INCOMPLETE);
        }
        if (creating && isBlank(form.password())) {
            throw new CubsException(ErrorCode.USER_INCOMPLETE);
        }
        if (!isBlank(form.contactNumber()) && !form.contactNumber().matches("\\d{8,15}")) {
            throw new CubsException(ErrorCode.USER_INCOMPLETE,
                    "The contact number must be 8 to 15 digits.");
        }
    }

    private void requirePasswordPolicy(String password) {
        List<String> problems = PasswordPolicy.validate(password);
        if (!problems.isEmpty()) {
            throw new CubsException(ErrorCode.PASSWORD_POLICY, String.join(" ", problems));
        }
    }

    private void requireAnotherAdmin(Integer excludingUserId) {
        boolean anotherAdmin = users.findByRole(Role.ADMIN).stream()
                .anyMatch(candidate -> !candidate.getUserId().equals(excludingUserId)
                        && candidate.getStatus() == UserStatus.ACTIVE);
        if (!anotherAdmin) {
            throw new CubsException(ErrorCode.USER_IN_USE,
                    "At least one active administrator must remain.");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
