package com.cubs.iam.access;

import com.cubs.core.security.AccessRight;
import com.cubs.core.security.ModuleCode;
import com.cubs.iam.domain.Role;
import com.cubs.iam.domain.RoleAccessControl;
import com.cubs.iam.domain.UserAccessControl;
import com.cubs.iam.repository.RoleAccessControlRepository;
import com.cubs.iam.repository.UserAccessControlRepository;
import org.springframework.stereotype.Service;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Resolves what a user may actually do.
 *
 * <p>Two rules drive this, both from CUBS_11:</p>
 * <ul>
 *   <li>"the access control of a user may not be higher than the access control of the role to
 *       which the user belongs" — a per-user row is <em>intersected</em> with the role right,
 *       so an override can only narrow access;</li>
 *   <li>"the ADMIN role shall always keep the rights to the User Access Control module and to
 *       the Audit Trail module" — enforced here as well as when saving, so a corrupt row
 *       cannot lock administrators out of the two modules they need to fix it.</li>
 * </ul>
 */
@Service
public class PermissionService {

    /** Modules an administrator must never lose, or the system could not be administered. */
    private static final List<ModuleCode> ADMIN_FLOOR =
            List.of(ModuleCode.ACCESS_CONTROL, ModuleCode.AUDIT_TRAIL);

    private final RoleAccessControlRepository roleRights;
    private final UserAccessControlRepository userRights;

    public PermissionService(RoleAccessControlRepository roleRights,
                             UserAccessControlRepository userRights) {
        this.roleRights = roleRights;
        this.userRights = userRights;
    }

    /** The effective rights for a role, before any per-user override. */
    public Map<ModuleCode, AccessRight> roleRights(Role role) {
        Map<ModuleCode, AccessRight> resolved = new EnumMap<>(ModuleCode.class);
        for (ModuleCode module : ModuleCode.values()) {
            resolved.put(module, AccessRight.NONE);
        }
        for (RoleAccessControl row : roleRights.findByRoleOrderByModuleAsc(role)) {
            resolved.put(row.getModule(), row.toRight());
        }
        if (role.isAdmin()) {
            APP_FLOOR(resolved);
        }
        return resolved;
    }

    /** The effective rights for a user: role rights narrowed by that user's own overrides. */
    public Map<ModuleCode, AccessRight> effectiveRights(Role role, Integer userId) {
        Map<ModuleCode, AccessRight> resolved = roleRights(role);

        for (UserAccessControl row : userRights.findByUserIdOrderByModuleAsc(userId)) {
            AccessRight roleRight = resolved.getOrDefault(row.getModule(), AccessRight.NONE);
            resolved.put(row.getModule(), roleRight.intersect(row.toRight()));
        }
        return resolved;
    }

    /** Whether the user has any per-user override at all (drives the "inherited" hint in the UI). */
    public boolean hasOverrides(Integer userId) {
        return userRights.countByUserId(userId) > 0;
    }

    private void APP_FLOOR(Map<ModuleCode, AccessRight> rights) {
        for (ModuleCode module : ADMIN_FLOOR) {
            rights.put(module, AccessRight.ALL);
        }
    }
}
