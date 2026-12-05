package com.cubs.iam.access;

import com.cubs.core.error.CubsException;
import com.cubs.core.error.ErrorCode;
import com.cubs.core.security.AccessRight;
import com.cubs.core.security.ModuleCode;
import com.cubs.core.security.SessionContext;
import com.cubs.iam.audit.AuditAction;
import com.cubs.iam.audit.AuditEvent;
import com.cubs.iam.audit.AuditService;
import com.cubs.iam.domain.AppUser;
import com.cubs.iam.domain.Role;
import com.cubs.iam.domain.RoleAccessControl;
import com.cubs.iam.domain.UserAccessControl;
import com.cubs.iam.repository.AppUserRepository;
import com.cubs.iam.repository.RoleAccessControlRepository;
import com.cubs.iam.repository.UserAccessControlRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Editing the access-control matrix — use case CUBS_11.
 *
 * <h2>Reading of E-1</h2>
 * <p>CUBS_11 states two things that do not quite agree: "the system validates that every
 * <em>selected</em> module keeps at least the View right", and then E-1 words it as "when a
 * module is left without any right". Read literally the second sentence makes it impossible to
 * revoke access to a module, which is the whole purpose of an access-control screen.</p>
 *
 * <p>This implementation enforces the rule that makes both sentences meaningful: a module may
 * have no rights at all (no access), but <strong>Add, Edit or Delete can never be granted
 * without View</strong> — you cannot be allowed to change what you are not allowed to see. The
 * ambiguity is recorded in {@code docs/schema/deviations.md} for the owner to rule on.</p>
 */
@Service
public class AccessControlService {

    private final RoleAccessControlRepository roleRights;
    private final UserAccessControlRepository userRights;
    private final AppUserRepository users;
    private final PermissionService permissions;
    private final AuditService audit;
    private final SessionContext session;
    private final Clock clock;

    public AccessControlService(RoleAccessControlRepository roleRights,
                                UserAccessControlRepository userRights,
                                AppUserRepository users,
                                PermissionService permissions,
                                AuditService audit,
                                SessionContext session,
                                Clock clock) {
        this.roleRights = roleRights;
        this.userRights = userRights;
        this.users = users;
        this.permissions = permissions;
        this.audit = audit;
        this.session = session;
        this.clock = clock;
    }

    /** Every module, with the role's current rights (CUBS_11 step 2). */
    @Transactional(readOnly = true)
    public Map<ModuleCode, AccessRight> roleMatrix(Role role) {
        return permissions.roleRights(role);
    }

    /** Only the modules that carry a per-user override; anything absent is inherited. */
    @Transactional(readOnly = true)
    public Map<ModuleCode, AccessRight> userOverrides(Integer userId) {
        Map<ModuleCode, AccessRight> resolved = new EnumMap<>(ModuleCode.class);
        for (UserAccessControl row : userRights.findByUserIdOrderByModuleAsc(userId)) {
            resolved.put(row.getModule(), row.toRight());
        }
        return resolved;
    }

    @Transactional
    public void saveRole(Role role, Map<ModuleCode, AccessRight> submitted) {
        validate(submitted);

        LocalDateTime now = LocalDateTime.now(clock);
        Integer actorId = session.require().userId();

        Map<ModuleCode, AccessRight> before = permissions.roleRights(role);

        for (ModuleCode module : ModuleCode.values()) {
            AccessRight right = submitted.getOrDefault(module, AccessRight.NONE);
            if (role.isAdmin() && isAdminFloor(module)) {
                right = AccessRight.ALL;
            }
            RoleAccessControl row = roleRights.findByRoleAndModule(role, module)
                    .orElseGet(() -> {
                        RoleAccessControl created = new RoleAccessControl();
                        created.setRole(role);
                        created.setModule(module);
                        created.setCreatedAt(now);
                        return created;
                    });
            row.apply(right);
            row.setUpdatedAt(now);
            roleRights.save(row);
        }

        audit.record(AuditEvent.of(ModuleCode.ACCESS_CONTROL, AuditAction.ACCESS_CONTROL_CHANGED)
                .description("Saved access control for role " + role.label())
                .oldValues(summarise(before))
                .newValues(summarise(permissions.roleRights(role))));
    }

    /**
     * Replaces a user's overrides. An empty map removes every override so the user inherits the
     * role again — which is what CUBS_11 A-1 "Reset Access Control" does.
     */
    @Transactional
    public void saveUserOverrides(Integer userId, Map<ModuleCode, AccessRight> submitted) {
        validate(submitted);

        AppUser user = users.findById(userId)
                .orElseThrow(() -> new CubsException(ErrorCode.UNEXPECTED, "The account no longer exists."));

        Map<ModuleCode, AccessRight> roleMatrix = permissions.roleRights(user.getRole());
        Map<ModuleCode, AccessRight> before = userOverrides(userId);

        userRights.deleteByUserId(userId);

        LocalDateTime now = LocalDateTime.now(clock);
        Integer actorId = session.require().userId();

        for (ModuleCode module : ModuleCode.values()) {
            AccessRight requested = submitted.getOrDefault(module, AccessRight.NONE);
            if (!requested.hasAny()) {
                continue;
            }
            // CUBS_11 rule: an override may never exceed what the role already allows.
            AccessRight allowed = roleMatrix.getOrDefault(module, AccessRight.NONE);
            AccessRight clamped = requested.intersect(allowed);
            if (!clamped.hasAny()) {
                continue;
            }

            UserAccessControl row = new UserAccessControl();
            row.setUserId(userId);
            row.setModule(module);
            row.apply(clamped);
            row.setCreatedAt(now);
            row.setUpdatedAt(now);
            row.setUpdatedBy(actorId);
            userRights.save(row);
        }

        audit.record(AuditEvent.of(ModuleCode.ACCESS_CONTROL, AuditAction.ACCESS_CONTROL_CHANGED)
                .description("Saved access control for user '" + user.getUsername() + "'")
                .oldValues(summarise(before))
                .newValues(summarise(userOverrides(userId))));
    }

    @Transactional
    public void resetUserOverrides(Integer userId) {
        AppUser user = users.findById(userId)
                .orElseThrow(() -> new CubsException(ErrorCode.UNEXPECTED, "The account no longer exists."));

        Map<ModuleCode, AccessRight> before = userOverrides(userId);
        userRights.deleteByUserId(userId);

        audit.record(AuditEvent.of(ModuleCode.ACCESS_CONTROL, AuditAction.ACCESS_CONTROL_RESET)
                .description("Reset access control of '" + user.getUsername() + "' to the role defaults")
                .oldValues(summarise(before))
                .newValues("inherited from role " + user.getRole().label()));
    }

    /**
     * E-1. Add/Edit/Delete without View is rejected; a module with no rights means no access.
     */
    private void validate(Map<ModuleCode, AccessRight> matrix) {
        List<ModuleCode> incoherent = matrix.entrySet().stream()
                .filter(entry -> {
                    AccessRight right = entry.getValue();
                    boolean grantsMore = right.canAdd() || right.canEdit() || right.canDelete();
                    return grantsMore && !right.canView();
                })
                .map(Map.Entry::getKey)
                .sorted()
                .toList();

        if (!incoherent.isEmpty()) {
            throw new CubsException(ErrorCode.ACCESS_CONTROL_INVALID,
                    "Every module must keep at least the View right. Check: " + incoherent);
        }
    }

    private static boolean isAdminFloor(ModuleCode module) {
        return module == ModuleCode.ACCESS_CONTROL || module == ModuleCode.AUDIT_TRAIL;
    }

    private static String summarise(Map<ModuleCode, AccessRight> matrix) {
        StringBuilder summary = new StringBuilder();
        matrix.forEach((module, right) -> {
            if (right.hasAny()) {
                if (!summary.isEmpty()) {
                    summary.append(", ");
                }
                summary.append(module.code()).append('=').append(flags(right));
            }
        });
        return summary.isEmpty() ? "(none)" : summary.toString();
    }

    private static String flags(AccessRight right) {
        return (right.canView() ? "V" : "-")
                + (right.canAdd() ? "A" : "-")
                + (right.canEdit() ? "E" : "-")
                + (right.canDelete() ? "D" : "-");
    }
}
